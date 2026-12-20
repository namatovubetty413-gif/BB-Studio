package com.example.data

import android.net.Uri
import android.util.Base64
import com.example.model.ArtistItem
import com.example.model.BbCatalog
import com.example.model.NewArtistDraft
import com.example.model.NewTrackDraft
import com.example.model.SongTrack
import com.google.firebase.Firebase
import com.google.firebase.Timestamp
import com.google.firebase.auth.FirebaseAuth
import com.google.firebase.auth.auth
import com.google.firebase.firestore.DocumentSnapshot
import com.google.firebase.firestore.FieldValue
import com.google.firebase.firestore.FirebaseFirestore
import com.google.firebase.firestore.FirebaseFirestoreException
import com.google.firebase.firestore.snapshots
import java.io.BufferedOutputStream
import java.io.File
import java.io.FileOutputStream
import java.util.Locale
import java.util.UUID
import kotlin.math.ceil
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.NonCancellable
import kotlinx.coroutines.async
import kotlinx.coroutines.awaitAll
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.ensureActive
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.catch
import kotlinx.coroutines.flow.emitAll
import kotlinx.coroutines.flow.flow
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.tasks.await
import kotlinx.coroutines.withContext

class CatalogRepository(
  private val db: FirebaseFirestore,
  private val mediaHelper: MediaHelper,
  private val auth: FirebaseAuth = Firebase.auth,
) {
  private fun requireUserId(): String {
    return auth.currentUser?.uid
      ?: throw IllegalStateException("Please sign in with Google to continue.")
  }

  private fun requireAdminId(): String {
    val user = auth.currentUser
      ?: throw IllegalStateException("Please sign in with Google to continue.")
    val isVerifiedAdmin =
      user.email?.trim()?.equals(BbCatalog.ADMIN_EMAIL, ignoreCase = true) == true &&
        user.isEmailVerified
    check(isVerifiedAdmin) { "Only the BB Studios admin can manage the catalogue." }
    return user.uid
  }

  fun observeTracks(includeLegacyForAdmin: Boolean): Flow<List<SongTrack>> = flow {
    val uid = requireUserId()
    val path = "tracks"
    val query =
      if (includeLegacyForAdmin) db.collection(path)
      else db.collection(path).whereEqualTo("visibility", BbCatalog.VISIBILITY_PUBLIC)

    emitAll(
      query
        .snapshots()
        .map { snapshot ->
          snapshot.documents
            .map { parseTrack(it) }
            .sortedWith(
              compareByDescending<SongTrack> { it.sortTimestampMillis }.thenBy { it.title }
            )
        }
        .catch { error ->
          val fsError = unwrapFirestoreError(error)
          if (fsError == null && error is CancellationException) throw error
          val toLog = fsError ?: (error as? Exception)
          if (toLog != null && auth.currentUser?.uid == uid) {
            handleFirestoreError(toLog, OperationType.LIST, path)
          }
          throw error
        }
    )
  }

  fun observeArtists(includeLegacyForAdmin: Boolean): Flow<List<ArtistItem>> = flow {
    val uid = requireUserId()
    val path = "artists"
    val query =
      if (includeLegacyForAdmin) db.collection(path)
      else db.collection(path).whereEqualTo("visibility", BbCatalog.VISIBILITY_PUBLIC)

    emitAll(
      query
        .snapshots()
        .map { snapshot ->
          snapshot.documents
            .map { parseArtist(it) }
            .sortedWith(
              compareByDescending<ArtistItem> { it.sortTimestampMillis }.thenBy { it.name }
            )
        }
        .catch { error ->
          val fsError = unwrapFirestoreError(error)
          if (fsError == null && error is CancellationException) throw error
          val toLog = fsError ?: (error as? Exception)
          if (toLog != null && auth.currentUser?.uid == uid) {
            handleFirestoreError(toLog, OperationType.LIST, path)
          }
          throw error
        }
    )
  }

  suspend fun uploadAndPublishTrack(
    draft: NewTrackDraft,
    onProgress: (Float, String) -> Unit,
  ): Result<SongTrack> =
    withContext(Dispatchers.IO) {
      val uploadedChunkIds = mutableListOf<String>()
      var tempCache: File? = null
      var trackId = ""
      try {
        val adminUid = requireAdminId()
        val title = draft.title.trim().uppercase(Locale.US)
        val artist = draft.artist.trim().ifBlank { "BB Studios" }
        val category = draft.genre.trim().ifBlank { "General" }
        val featured = draft.featuredArtists.trim()
        val album = draft.album.trim()
        val releaseDate = draft.releaseDate.trim()
        val description = draft.description.trim()

        require(title.length in 1..BbCatalog.MAX_TITLE_LEN) {
          "Title must be 1–${BbCatalog.MAX_TITLE_LEN} characters."
        }
        require(artist.length in 1..BbCatalog.MAX_ARTIST_LEN) {
          "Artist must be 1–${BbCatalog.MAX_ARTIST_LEN} characters."
        }
        require(category.length in 1..BbCatalog.MAX_CATEGORY_LEN) {
          "Genre must be 1–${BbCatalog.MAX_CATEGORY_LEN} characters."
        }
        require(featured.length <= BbCatalog.MAX_FEATURED_LEN) { "Featured artists text is too long." }
        require(album.length <= BbCatalog.MAX_ALBUM_LEN) { "Album name is too long." }
        require(releaseDate.length <= BbCatalog.MAX_DATE_LEN) { "Release date is too long." }
        require(description.length <= BbCatalog.MAX_DESCRIPTION_LEN) { "Description is too long." }
        require(draft.audioUri.isNotBlank()) { "Please choose an audio file." }

        val audioUri = Uri.parse(draft.audioUri)
        val audioInfo = mediaHelper.queryFileInfo(audioUri, "track.mp3", "audio/mpeg")
        if (audioInfo.sizeBytes > BbCatalog.MAX_AUDIO_BYTES) {
          throw IllegalArgumentException(
            "Audio file is ${MediaHelper.formatFileSize(audioInfo.sizeBytes)}. Maximum size is 20 MB."
          )
        }

        if (!draft.artworkUri.isNullOrBlank()) {
          onProgress(0.05f, "Preparing artwork…")
        }
        val artworkBase64 = mediaHelper.compressImageToBase64(draft.artworkUri)
        ensureActive()

        trackId = "track_" + UUID.randomUUID().toString().replace("-", "").take(16)
        val finalCache =
          mediaHelper.cachedAudioFile(trackId, audioInfo.displayName, audioInfo.mimeType)
        val uploadingFile = File(mediaHelper.audioCacheDir, "${finalCache.name}.uploading")
        tempCache = uploadingFile

        val estimatedChunks =
          if (audioInfo.sizeBytes > 0L) {
            ceil(audioInfo.sizeBytes.toDouble() / BbCatalog.CHUNK_RAW_BYTES.toDouble())
              .toInt()
              .coerceIn(1, BbCatalog.MAX_AUDIO_CHUNKS)
          } else {
            0
          }

        val input =
          mediaHelper.openInputStream(audioUri)
            ?: throw IllegalArgumentException("Could not open the selected audio file.")

        var chunkIndex = 0
        var totalBytes = 0L
        val chunksCollection = db.collection("tracks").document(trackId).collection("audioChunks")

        input.use { stream ->
          BufferedOutputStream(FileOutputStream(uploadingFile)).use { cacheOut ->
            val buffer = ByteArray(BbCatalog.CHUNK_RAW_BYTES)
            while (true) {
              ensureActive()
              val bytesRead = MediaHelper.readChunkFully(stream, buffer)
              if (bytesRead <= 0) break

              totalBytes += bytesRead
              if (totalBytes > BbCatalog.MAX_AUDIO_BYTES || chunkIndex >= BbCatalog.MAX_AUDIO_CHUNKS) {
                throw IllegalArgumentException("Audio file exceeds the 20 MB maximum size.")
              }

              cacheOut.write(buffer, 0, bytesRead)
              val encoded = Base64.encodeToString(buffer, 0, bytesRead, Base64.NO_WRAP)
              val chunkId = chunkDocumentId(chunkIndex)
              val displayTotal = maxOf(estimatedChunks, chunkIndex + 1)
              val fraction = 0.08f + 0.84f * (chunkIndex.toFloat() / displayTotal.toFloat())
              onProgress(fraction, "Uploading audio (${chunkIndex + 1} / $displayTotal)…")

              val chunkPayload =
                mapOf(
                  "index" to chunkIndex,
                  "data" to encoded,
                  "sizeBytes" to bytesRead,
                  "visibility" to BbCatalog.VISIBILITY_PUBLIC,
                  "createdBy" to adminUid,
                  "createdAt" to FieldValue.serverTimestamp(),
                )
              chunksCollection.document(chunkId).set(chunkPayload).await()
              uploadedChunkIds.add(chunkId)
              chunkIndex++
            }
            cacheOut.flush()
          }
        }

        if (totalBytes <= 0L || chunkIndex <= 0) {
          throw IllegalArgumentException("The selected audio file is empty.")
        }

        onProgress(0.95f, "Publishing track…")
        val durationSeconds = mediaHelper.extractAudioDurationSeconds(uploadingFile)
        moveFile(uploadingFile, finalCache)
        tempCache = null
        mediaHelper.pruneAudioCache()

        val trackPayload =
          mapOf(
            "title" to title,
            "artist" to artist,
            "category" to category,
            "featuredArtists" to featured,
            "album" to album,
            "releaseDate" to releaseDate,
            "description" to description,
            "artworkData" to artworkBase64,
            "audioFileName" to audioInfo.displayName,
            "audioMimeType" to audioInfo.mimeType,
            "audioSizeBytes" to totalBytes,
            "audioChunkCount" to chunkIndex,
            "durationSeconds" to durationSeconds,
            "plays" to 0L,
            "visibility" to BbCatalog.VISIBILITY_PUBLIC,
            "createdBy" to adminUid,
            "createdAt" to FieldValue.serverTimestamp(),
            "updatedAt" to FieldValue.serverTimestamp(),
          )
        db.collection("tracks").document(trackId).set(trackPayload).await()
        onProgress(1f, "Published")

        Result.success(
          SongTrack(
            id = trackId,
            title = title,
            artist = artist,
            category = category,
            featuredArtists = featured,
            album = album,
            releaseDate = releaseDate,
            description = description,
            artworkData = artworkBase64,
            audioFileName = audioInfo.displayName,
            audioMimeType = audioInfo.mimeType,
            audioSizeBytes = totalBytes,
            audioChunkCount = chunkIndex,
            durationSeconds = durationSeconds,
            plays = 0L,
            visibility = BbCatalog.VISIBILITY_PUBLIC,
            createdBy = adminUid,
          )
        )
      } catch (e: Throwable) {
        withContext(NonCancellable) {
          tempCache?.let { runCatching { it.delete() } }
          if (trackId.isNotBlank() && uploadedChunkIds.isNotEmpty()) {
            deleteChunkIdsQuietly(trackId, uploadedChunkIds)
          }
        }
        if (e is CancellationException) throw e
        if (e is Exception) {
          handleFirestoreError(e, OperationType.CREATE, "tracks/$trackId")
        }
        Result.failure(if (e is Exception) e else RuntimeException(e))
      }
    }

  suspend fun deleteTrack(trackId: String): Result<Unit> =
    withContext(Dispatchers.IO) {
      val path = "tracks/$trackId"
      try {
        requireAdminId()
        require(trackId.isNotBlank() && trackId.length <= 128) { "Invalid track ID." }
        val trackRef = db.collection("tracks").document(trackId)
        // Remove the track doc first so all listener devices drop it immediately.
        trackRef.delete().await()
        val chunksSnap = trackRef.collection("audioChunks").get().await()
        for (slice in chunksSnap.documents.chunked(200)) {
          val batch = db.batch()
          slice.forEach { batch.delete(it.reference) }
          batch.commit().await()
        }
        mediaHelper.deleteCachedAudioForTrack(trackId)
        Result.success(Unit)
      } catch (e: CancellationException) {
        throw e
      } catch (e: Exception) {
        handleFirestoreError(e, OperationType.DELETE, path)
        Result.failure(e)
      }
    }

  suspend fun uploadAndAddArtist(
    draft: NewArtistDraft,
    onProgress: (Float, String) -> Unit,
  ): Result<ArtistItem> =
    withContext(Dispatchers.IO) {
      var artistId = ""
      try {
        val adminUid = requireAdminId()
        val name = draft.name.trim()
        val genre = draft.genre.trim().ifBlank { "General" }
        val instagram = draft.instagram.trim()
        val twitter = draft.twitter.trim()
        val spotifyUrl = draft.spotifyUrl.trim()
        val bio = draft.bio.trim()

        require(name.length in 1..BbCatalog.MAX_ARTIST_LEN) {
          "Artist name must be 1–${BbCatalog.MAX_ARTIST_LEN} characters."
        }
        require(genre.length <= BbCatalog.MAX_GENRE_LEN) { "Genre is too long." }
        require(instagram.length <= BbCatalog.MAX_HANDLE_LEN) { "Instagram field is too long." }
        require(twitter.length <= BbCatalog.MAX_HANDLE_LEN) { "Twitter / X field is too long." }
        require(spotifyUrl.length <= BbCatalog.MAX_SPOTIFY_LEN) { "Spotify URL is too long." }
        require(bio.length <= BbCatalog.MAX_BIO_LEN) { "Bio is too long." }

        if (!draft.avatarUri.isNullOrBlank()) {
          onProgress(0.25f, "Preparing artist photo…")
        }
        val avatarBase64 = mediaHelper.compressImageToBase64(draft.avatarUri)
        ensureActive()

        artistId = "artist_" + UUID.randomUUID().toString().replace("-", "").take(16)
        onProgress(0.75f, "Saving artist profile…")
        val payload =
          mapOf(
            "name" to name,
            "genre" to genre,
            "avatarData" to avatarBase64,
            "instagram" to instagram,
            "twitter" to twitter,
            "spotifyUrl" to spotifyUrl,
            "bio" to bio,
            "visibility" to BbCatalog.VISIBILITY_PUBLIC,
            "createdBy" to adminUid,
            "createdAt" to FieldValue.serverTimestamp(),
            "updatedAt" to FieldValue.serverTimestamp(),
          )
        db.collection("artists").document(artistId).set(payload).await()
        onProgress(1f, "Saved")

        Result.success(
          ArtistItem(
            id = artistId,
            name = name,
            genre = genre,
            avatarData = avatarBase64,
            instagram = instagram,
            twitter = twitter,
            spotifyUrl = spotifyUrl,
            bio = bio,
            visibility = BbCatalog.VISIBILITY_PUBLIC,
            createdBy = adminUid,
          )
        )
      } catch (e: CancellationException) {
        throw e
      } catch (e: Exception) {
        handleFirestoreError(e, OperationType.CREATE, "artists/$artistId")
        Result.failure(e)
      }
    }

  suspend fun deleteArtist(artistId: String): Result<Unit> =
    withContext(Dispatchers.IO) {
      val path = "artists/$artistId"
      try {
        requireAdminId()
        require(artistId.isNotBlank() && artistId.length <= 128) { "Invalid artist ID." }
        db.collection("artists").document(artistId).delete().await()
        Result.success(Unit)
      } catch (e: CancellationException) {
        throw e
      } catch (e: Exception) {
        handleFirestoreError(e, OperationType.DELETE, path)
        Result.failure(e)
      }
    }

  suspend fun incrementGlobalPlayCount(trackId: String) {
    val path = "tracks/$trackId"
    try {
      requireUserId()
      if (trackId.isBlank() || trackId.length > 128) return
      db.collection("tracks")
        .document(trackId)
        .update(
          mapOf(
            "plays" to FieldValue.increment(1L),
            "updatedAt" to FieldValue.serverTimestamp(),
          )
        )
        .await()
    } catch (e: CancellationException) {
      throw e
    } catch (e: Exception) {
      handleFirestoreError(e, OperationType.UPDATE, path)
    }
  }

  suspend fun getOrDownloadAudioFile(
    track: SongTrack,
    onProgress: (Float) -> Unit,
  ): Result<File> =
    withContext(Dispatchers.IO) {
      if (track.audioChunkCount <= 0) {
        return@withContext Result.failure(
          IllegalStateException("This track has no uploaded audio file. Ask the admin to re-upload it.")
        )
      }
      val targetFile =
        mediaHelper.cachedAudioFile(track.id, track.audioFileName, track.audioMimeType)
      if (
        targetFile.isFile &&
          targetFile.length() > 0L &&
          (track.audioSizeBytes <= 0L || targetFile.length() == track.audioSizeBytes)
      ) {
        targetFile.setLastModified(System.currentTimeMillis())
        onProgress(1f)
        return@withContext Result.success(targetFile)
      }

      val tmpFile =
        File(mediaHelper.audioCacheDir, "${targetFile.name}.dl.${System.nanoTime()}")
      val chunksRef = db.collection("tracks").document(track.id).collection("audioChunks")
      try {
        requireUserId()
        onProgress(0f)
        BufferedOutputStream(FileOutputStream(tmpFile)).use { out ->
          val total = track.audioChunkCount
          var completed = 0
          var start = 0
          while (start < total) {
            ensureActive()
            val end = minOf(start + DOWNLOAD_BATCH_SIZE, total)
            val snapshots = coroutineScope {
              (start until end)
                .map { idx -> async { chunksRef.document(chunkDocumentId(idx)).get().await() } }
                .awaitAll()
            }
            for ((offset, snap) in snapshots.withIndex()) {
              ensureActive()
              if (!snap.exists()) {
                throw IllegalStateException("Audio data is missing (part ${start + offset + 1}).")
              }
              val encoded =
                snap.getString("data")
                  ?: throw IllegalStateException("Corrupted audio data (part ${start + offset + 1}).")
              val rawBytes = Base64.decode(encoded, Base64.DEFAULT)
              out.write(rawBytes)
              completed++
              onProgress(completed.toFloat() / total.toFloat())
            }
            start = end
          }
          out.flush()
        }

        if (tmpFile.length() <= 0L) {
          throw IllegalStateException("Downloaded audio file was empty.")
        }
        moveFile(tmpFile, targetFile)
        mediaHelper.pruneAudioCache()
        Result.success(targetFile)
      } catch (e: CancellationException) {
        runCatching { tmpFile.delete() }
        throw e
      } catch (e: Exception) {
        runCatching { tmpFile.delete() }
        handleFirestoreError(e, OperationType.GET, "tracks/${track.id}/audioChunks")
        Result.failure(e)
      }
    }

  private suspend fun deleteChunkIdsQuietly(trackId: String, chunkIds: List<String>) {
    try {
      val chunksRef = db.collection("tracks").document(trackId).collection("audioChunks")
      for (slice in chunkIds.chunked(200)) {
        val batch = db.batch()
        slice.forEach { batch.delete(chunksRef.document(it)) }
        batch.commit().await()
      }
    } catch (_: Throwable) {
      // Best-effort cleanup of partially uploaded chunks.
    }
  }

  private fun moveFile(source: File, destination: File) {
    if (destination.exists()) {
      destination.delete()
    }
    if (!source.renameTo(destination)) {
      source.copyTo(destination, overwrite = true)
      source.delete()
    }
  }

  private fun parseTrack(doc: DocumentSnapshot): SongTrack {
    val behavior = DocumentSnapshot.ServerTimestampBehavior.ESTIMATE
    val data = doc.getData(behavior).orEmpty()
    return SongTrack(
      id = doc.id,
      title = (data["title"] as? String).orEmpty(),
      artist = (data["artist"] as? String).orEmpty().ifBlank { "BB Studios" },
      category = (data["category"] as? String).orEmpty().ifBlank { "General" },
      featuredArtists = (data["featuredArtists"] as? String).orEmpty(),
      album = (data["album"] as? String).orEmpty(),
      releaseDate = (data["releaseDate"] as? String).orEmpty(),
      description = (data["description"] as? String).orEmpty(),
      artworkData = (data["artworkData"] as? String).orEmpty(),
      artworkUrl = (data["artworkUrl"] as? String).orEmpty(),
      audioUrl = (data["audioUrl"] as? String).orEmpty(),
      audioFileName = (data["audioFileName"] as? String).orEmpty(),
      audioMimeType = (data["audioMimeType"] as? String).orEmpty(),
      audioSizeBytes = (data["audioSizeBytes"] as? Number)?.toLong() ?: 0L,
      audioChunkCount = (data["audioChunkCount"] as? Number)?.toInt() ?: 0,
      durationSeconds = (data["durationSeconds"] as? Number)?.toInt() ?: 0,
      plays = (data["plays"] as? Number)?.toLong() ?: 0L,
      visibility = (data["visibility"] as? String).orEmpty(),
      createdBy = (data["createdBy"] as? String).orEmpty(),
      createdAt = data["createdAt"] as? Timestamp,
      updatedAt = data["updatedAt"] as? Timestamp,
    )
  }

  private fun parseArtist(doc: DocumentSnapshot): ArtistItem {
    val behavior = DocumentSnapshot.ServerTimestampBehavior.ESTIMATE
    val data = doc.getData(behavior).orEmpty()
    return ArtistItem(
      id = doc.id,
      name = (data["name"] as? String).orEmpty(),
      genre = (data["genre"] as? String).orEmpty(),
      avatarData = (data["avatarData"] as? String).orEmpty(),
      avatarUrl = (data["avatarUrl"] as? String).orEmpty(),
      instagram = (data["instagram"] as? String).orEmpty(),
      twitter = (data["twitter"] as? String).orEmpty(),
      spotifyUrl = (data["spotifyUrl"] as? String).orEmpty(),
      bio = (data["bio"] as? String).orEmpty(),
      visibility = (data["visibility"] as? String).orEmpty(),
      createdBy = (data["createdBy"] as? String).orEmpty(),
      createdAt = data["createdAt"] as? Timestamp,
      updatedAt = data["updatedAt"] as? Timestamp,
    )
  }

  private fun unwrapFirestoreError(error: Throwable): FirebaseFirestoreException? {
    return generateSequence(error) { it.cause }
      .filterIsInstance<FirebaseFirestoreException>()
      .firstOrNull()
  }

  private fun chunkDocumentId(index: Int): String = String.format(Locale.US, "chunk_%03d", index)

  private companion object {
    const val DOWNLOAD_BATCH_SIZE = 3
  }
}
