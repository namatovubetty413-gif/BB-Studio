package com.example.data

import android.net.Uri
import android.util.Base64
import com.example.model.ArtistSubscription
import com.example.model.BbCatalog
import com.example.model.NewSubmissionDraft
import com.example.model.SongSubmission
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

class SubmissionRepository(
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
    check(isVerifiedAdmin) { "Only the BB Studios admin can review and publish submissions." }
    return user.uid
  }

  fun observeArtistSubscription(userId: String): Flow<ArtistSubscription?> = flow {
    val uid = requireUserId()
    check(uid == userId) { "Refusing cross-user artist profile observation" }
    val path = "users/$uid/artistAccount/$PROFILE_DOC_ID"
    emitAll(
      db.collection("users")
        .document(uid)
        .collection("artistAccount")
        .document(PROFILE_DOC_ID)
        .snapshots()
        .map { snapshot ->
          if (!snapshot.exists()) null
          else
            snapshot.toObject(
              ArtistSubscription::class.java,
              DocumentSnapshot.ServerTimestampBehavior.ESTIMATE,
            )
        }
        .catch { error ->
          val fsError = unwrapFirestoreError(error)
          if (fsError == null && error is CancellationException) throw error
          val toLog = fsError ?: (error as? Exception)
          if (toLog != null && auth.currentUser?.uid == uid) {
            handleFirestoreError(toLog, OperationType.GET, path)
          }
          throw error
        }
    )
  }

  suspend fun saveArtistSubscription(
    artistName: String,
    network: String,
    phoneNumber: String,
  ): Result<Unit> =
    withContext(Dispatchers.IO) {
      var path = "users/unauthenticated/artistAccount/$PROFILE_DOC_ID"
      try {
        val uid = requireUserId()
        path = "users/$uid/artistAccount/$PROFILE_DOC_ID"

        val cleanName = artistName.trim()
        val cleanNetwork =
          when {
            network.equals(BbCatalog.NETWORK_MTN, ignoreCase = true) -> BbCatalog.NETWORK_MTN
            network.equals(BbCatalog.NETWORK_AIRTEL, ignoreCase = true) -> BbCatalog.NETWORK_AIRTEL
            else -> throw IllegalArgumentException("Please select MTN or Airtel.")
          }
        val cleanPhone = phoneNumber.trim().replace(Regex("\\s+"), " ")
        val digitsOnly = cleanPhone.filter { it.isDigit() }

        require(cleanName.length in 1..BbCatalog.MAX_ARTIST_LEN) {
          "Artist name must be 1–${BbCatalog.MAX_ARTIST_LEN} characters."
        }
        require(digitsOnly.length in 9..15 && cleanPhone.matches(PHONE_REGEX)) {
          "Please enter a valid mobile number (9–15 digits)."
        }

        val ref =
          db.collection("users")
            .document(uid)
            .collection("artistAccount")
            .document(PROFILE_DOC_ID)
        val snap = ref.get().await()
        if (snap.exists()) {
          ref
            .update(
              mapOf(
                "artistName" to cleanName,
                "network" to cleanNetwork,
                "phoneNumber" to cleanPhone,
                "updatedAt" to FieldValue.serverTimestamp(),
              )
            )
            .await()
        } else {
          ref
            .set(
              mapOf(
                "userId" to uid,
                "artistName" to cleanName,
                "network" to cleanNetwork,
                "phoneNumber" to cleanPhone,
                "status" to BbCatalog.SUBSCRIPTION_ACTIVE,
                "billingMode" to BbCatalog.BILLING_PREVIEW_NO_CHARGE,
                "createdAt" to FieldValue.serverTimestamp(),
                "updatedAt" to FieldValue.serverTimestamp(),
              )
            )
            .await()
        }
        Result.success(Unit)
      } catch (e: CancellationException) {
        throw e
      } catch (e: Exception) {
        handleFirestoreError(e, OperationType.WRITE, path)
        Result.failure(e)
      }
    }

  fun observeMySubmissions(userId: String): Flow<List<SongSubmission>> = flow {
    val uid = requireUserId()
    check(uid == userId) { "Refusing cross-user submissions observation" }
    val path = "submissions"
    emitAll(
      db.collection(path)
        .whereEqualTo("submitterId", uid)
        .snapshots()
        .map { snapshot ->
          snapshot.documents
            .map { parseSubmission(it) }
            .sortedWith(compareByDescending<SongSubmission> { it.sortTimestampMillis }.thenBy { it.title })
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

  fun observeAllSubmissions(): Flow<List<SongSubmission>> = flow {
    val uid = requireAdminId()
    val path = "submissions"
    emitAll(
      db.collection(path)
        .snapshots()
        .map { snapshot ->
          snapshot.documents
            .map { parseSubmission(it) }
            .sortedWith(
              compareBy<SongSubmission> { statusSortOrder(it.status) }
                .thenByDescending { it.sortTimestampMillis }
                .thenBy { it.title }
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

  suspend fun submitSongForReview(
    draft: NewSubmissionDraft,
    artistSubscription: ArtistSubscription,
    userEmail: String,
    onProgress: (Float, String) -> Unit,
  ): Result<SongSubmission> =
    withContext(Dispatchers.IO) {
      val uploadedChunkIds = mutableListOf<String>()
      var tempCache: File? = null
      var submissionId = ""
      try {
        val uid = requireUserId()
        val title = draft.title.trim().uppercase(Locale.US)
        val artist = draft.artist.trim().ifBlank { artistSubscription.artistName.trim() }
        val featured = draft.featuredArtists.trim()
        val category = draft.genre.trim().ifBlank { "General" }
        val album = draft.album.trim()
        val releaseDate = draft.releaseDate.trim()
        val songwriters = draft.songwriters.trim()
        val recordLabel = draft.recordLabel.trim()
        val isrcCode = draft.isrcCode.trim()
        val description = draft.description.trim()

        require(title.length in 1..BbCatalog.MAX_TITLE_LEN) {
          "Song title must be 1–${BbCatalog.MAX_TITLE_LEN} characters."
        }
        require(artist.length in 1..BbCatalog.MAX_ARTIST_LEN) {
          "Artist name must be 1–${BbCatalog.MAX_ARTIST_LEN} characters."
        }
        require(category.length in 1..BbCatalog.MAX_CATEGORY_LEN) {
          "Genre must be 1–${BbCatalog.MAX_CATEGORY_LEN} characters."
        }
        require(featured.length <= BbCatalog.MAX_FEATURED_LEN) { "Featured artists text is too long." }
        require(album.length <= BbCatalog.MAX_ALBUM_LEN) { "Album title is too long." }
        require(releaseDate.length <= BbCatalog.MAX_DATE_LEN) { "Release date is too long." }
        require(songwriters.length <= BbCatalog.MAX_SONGWRITERS_LEN) { "Songwriters field is too long." }
        require(recordLabel.length <= BbCatalog.MAX_LABEL_LEN) { "Record label / copyright is too long." }
        require(isrcCode.length <= BbCatalog.MAX_ISRC_LEN) { "ISRC / catalog code is too long." }
        require(description.length <= BbCatalog.MAX_DESCRIPTION_LEN) { "Notes are too long." }
        require(draft.audioUri.isNotBlank()) { "Please select an audio file to submit." }

        val audioUri = Uri.parse(draft.audioUri)
        val audioInfo = mediaHelper.queryFileInfo(audioUri, "submission.mp3", "audio/mpeg")
        if (audioInfo.sizeBytes > BbCatalog.MAX_AUDIO_BYTES) {
          throw IllegalArgumentException(
            "Audio file is ${MediaHelper.formatFileSize(audioInfo.sizeBytes)}. Maximum size is 20 MB."
          )
        }

        if (!draft.artworkUri.isNullOrBlank()) {
          onProgress(0.05f, "Preparing cover artwork…")
        }
        val artworkBase64 = mediaHelper.compressImageToBase64(draft.artworkUri)
        ensureActive()

        submissionId =
          BbCatalog.SUBMISSION_ID_PREFIX + UUID.randomUUID().toString().replace("-", "").take(16)
        val finalCache =
          mediaHelper.cachedAudioFile(submissionId, audioInfo.displayName, audioInfo.mimeType)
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
        val chunksCollection =
          db.collection("submissions").document(submissionId).collection("audioChunks")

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
              onProgress(fraction, "Uploading song (${chunkIndex + 1} / $displayTotal)…")

              val chunkPayload =
                mapOf(
                  "index" to chunkIndex,
                  "data" to encoded,
                  "sizeBytes" to bytesRead,
                  "submitterId" to uid,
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

        onProgress(0.94f, "Submitting for admin review…")
        val durationSeconds = mediaHelper.extractAudioDurationSeconds(uploadingFile)
        moveFile(uploadingFile, finalCache)
        tempCache = null
        mediaHelper.pruneAudioCache()

        val payload =
          mapOf(
            "submitterId" to uid,
            "submitterEmail" to userEmail.take(200),
            "submitterPhone" to artistSubscription.phoneNumber.take(BbCatalog.MAX_PHONE_LEN),
            "submitterNetwork" to artistSubscription.network,
            "title" to title,
            "artist" to artist,
            "featuredArtists" to featured,
            "category" to category,
            "album" to album,
            "releaseDate" to releaseDate,
            "songwriters" to songwriters,
            "recordLabel" to recordLabel,
            "isrcCode" to isrcCode,
            "explicitContent" to draft.explicitContent,
            "description" to description,
            "artworkData" to artworkBase64,
            "audioFileName" to audioInfo.displayName.take(BbCatalog.MAX_FILENAME_LEN),
            "audioMimeType" to audioInfo.mimeType.take(BbCatalog.MAX_MIME_LEN),
            "audioSizeBytes" to totalBytes,
            "audioChunkCount" to chunkIndex,
            "durationSeconds" to durationSeconds,
            "status" to BbCatalog.SUBMISSION_PENDING,
            "reviewNote" to "",
            "publishedTrackId" to "",
            "createdAt" to FieldValue.serverTimestamp(),
            "updatedAt" to FieldValue.serverTimestamp(),
          )
        db.collection("submissions").document(submissionId).set(payload).await()
        onProgress(1f, "Submitted")

        Result.success(
          SongSubmission(
            id = submissionId,
            submitterId = uid,
            submitterEmail = userEmail,
            submitterPhone = artistSubscription.phoneNumber,
            submitterNetwork = artistSubscription.network,
            title = title,
            artist = artist,
            featuredArtists = featured,
            category = category,
            album = album,
            releaseDate = releaseDate,
            songwriters = songwriters,
            recordLabel = recordLabel,
            isrcCode = isrcCode,
            explicitContent = draft.explicitContent,
            description = description,
            artworkData = artworkBase64,
            audioFileName = audioInfo.displayName,
            audioMimeType = audioInfo.mimeType,
            audioSizeBytes = totalBytes,
            audioChunkCount = chunkIndex,
            durationSeconds = durationSeconds,
            status = BbCatalog.SUBMISSION_PENDING,
          )
        )
      } catch (e: Throwable) {
        withContext(NonCancellable) {
          tempCache?.let { runCatching { it.delete() } }
          if (submissionId.isNotBlank() && uploadedChunkIds.isNotEmpty()) {
            deleteSubmissionChunksQuietly(submissionId, uploadedChunkIds)
          }
        }
        if (e is CancellationException) throw e
        if (e is Exception) {
          handleFirestoreError(e, OperationType.CREATE, "submissions/$submissionId")
        }
        Result.failure(if (e is Exception) e else RuntimeException(e))
      }
    }

  suspend fun approveAndPublishSubmission(
    submission: SongSubmission,
    onProgress: (Float, String) -> Unit = { _, _ -> },
  ): Result<SongTrack> =
    withContext(Dispatchers.IO) {
      val createdChunkIds = mutableListOf<String>()
      var newTrackId = ""
      try {
        val adminUid = requireAdminId()
        require(submission.id.isNotBlank() && submission.audioChunkCount > 0) {
          "Submission audio is missing."
        }
        newTrackId = "track_" + UUID.randomUUID().toString().replace("-", "").take(16)
        val sourceChunksRef =
          db.collection("submissions").document(submission.id).collection("audioChunks")
        val targetChunksRef =
          db.collection("tracks").document(newTrackId).collection("audioChunks")

        val total = submission.audioChunkCount
        for (index in 0 until total) {
          ensureActive()
          val chunkId = chunkDocumentId(index)
          onProgress(
            0.05f + 0.8f * (index.toFloat() / total.toFloat()),
            "Publishing audio (${index + 1} / $total)…",
          )
          val snap = sourceChunksRef.document(chunkId).get().await()
          if (!snap.exists()) {
            throw IllegalStateException("Audio chunk ${index + 1} is missing from submission.")
          }
          val encoded =
            snap.getString("data")
              ?: throw IllegalStateException("Audio chunk ${index + 1} is corrupted.")
          val sizeBytes = (snap.getLong("sizeBytes") ?: 0L).toInt()
          if (sizeBytes <= 0) {
            throw IllegalStateException("Audio chunk ${index + 1} has invalid size.")
          }
          val targetChunk =
            mapOf(
              "index" to index,
              "data" to encoded,
              "sizeBytes" to sizeBytes,
              "visibility" to BbCatalog.VISIBILITY_PUBLIC,
              "createdBy" to adminUid,
              "createdAt" to FieldValue.serverTimestamp(),
            )
          targetChunksRef.document(chunkId).set(targetChunk).await()
          createdChunkIds.add(chunkId)
        }

        onProgress(0.92f, "Going live…")
        val combinedDescription = buildDistributionDescription(submission)
        val trackPayload =
          mapOf(
            "title" to submission.title.trim().take(BbCatalog.MAX_TITLE_LEN),
            "artist" to submission.artist.trim().ifBlank { "BB Studios" }.take(BbCatalog.MAX_ARTIST_LEN),
            "category" to submission.category.trim().ifBlank { "General" }.take(BbCatalog.MAX_CATEGORY_LEN),
            "featuredArtists" to submission.featuredArtists.trim().take(BbCatalog.MAX_FEATURED_LEN),
            "album" to submission.album.trim().take(BbCatalog.MAX_ALBUM_LEN),
            "releaseDate" to submission.releaseDate.trim().take(BbCatalog.MAX_DATE_LEN),
            "description" to combinedDescription,
            "artworkData" to submission.artworkData,
            "audioFileName" to submission.audioFileName.take(BbCatalog.MAX_FILENAME_LEN),
            "audioMimeType" to submission.audioMimeType.take(BbCatalog.MAX_MIME_LEN),
            "audioSizeBytes" to submission.audioSizeBytes,
            "audioChunkCount" to submission.audioChunkCount,
            "durationSeconds" to submission.durationSeconds,
            "plays" to 0L,
            "visibility" to BbCatalog.VISIBILITY_PUBLIC,
            "createdBy" to adminUid,
            "createdAt" to FieldValue.serverTimestamp(),
            "updatedAt" to FieldValue.serverTimestamp(),
          )
        db.collection("tracks").document(newTrackId).set(trackPayload).await()

        db.collection("submissions")
          .document(submission.id)
          .update(
            mapOf(
              "status" to BbCatalog.SUBMISSION_APPROVED,
              "reviewNote" to "",
              "publishedTrackId" to newTrackId,
              "updatedAt" to FieldValue.serverTimestamp(),
            )
          )
          .await()

        onProgress(1f, "Live")
        Result.success(
          SongTrack(
            id = newTrackId,
            title = submission.title,
            artist = submission.artist,
            category = submission.category,
            featuredArtists = submission.featuredArtists,
            album = submission.album,
            releaseDate = submission.releaseDate,
            description = combinedDescription,
            artworkData = submission.artworkData,
            audioFileName = submission.audioFileName,
            audioMimeType = submission.audioMimeType,
            audioSizeBytes = submission.audioSizeBytes,
            audioChunkCount = submission.audioChunkCount,
            durationSeconds = submission.durationSeconds,
            plays = 0L,
            visibility = BbCatalog.VISIBILITY_PUBLIC,
            createdBy = adminUid,
          )
        )
      } catch (e: Throwable) {
        withContext(NonCancellable) {
          if (newTrackId.isNotBlank() && createdChunkIds.isNotEmpty()) {
            deleteTrackChunksQuietly(newTrackId, createdChunkIds)
          }
        }
        if (e is CancellationException) throw e
        if (e is Exception) {
          handleFirestoreError(e, OperationType.WRITE, "submissions/${submission.id}")
        }
        Result.failure(if (e is Exception) e else RuntimeException(e))
      }
    }

  suspend fun rejectSubmission(submissionId: String, reviewNote: String): Result<Unit> =
    withContext(Dispatchers.IO) {
      val path = "submissions/$submissionId"
      try {
        requireAdminId()
        require(submissionId.isNotBlank() && submissionId.length <= 128) { "Invalid submission ID." }
        val cleanNote = reviewNote.trim().take(BbCatalog.MAX_REVIEW_NOTE_LEN)
        db.collection("submissions")
          .document(submissionId)
          .update(
            mapOf(
              "status" to BbCatalog.SUBMISSION_REJECTED,
              "reviewNote" to cleanNote,
              "publishedTrackId" to "",
              "updatedAt" to FieldValue.serverTimestamp(),
            )
          )
          .await()
        Result.success(Unit)
      } catch (e: CancellationException) {
        throw e
      } catch (e: Exception) {
        handleFirestoreError(e, OperationType.UPDATE, path)
        Result.failure(e)
      }
    }

  suspend fun deleteSubmission(submission: SongSubmission): Result<Unit> =
    withContext(Dispatchers.IO) {
      val path = "submissions/${submission.id}"
      try {
        requireUserId()
        require(submission.id.isNotBlank() && submission.id.length <= 128) { "Invalid submission ID." }
        val subRef = db.collection("submissions").document(submission.id)
        val chunkIds = (0 until submission.audioChunkCount).map { chunkDocumentId(it) }
        if (chunkIds.isNotEmpty()) {
          deleteSubmissionChunksQuietly(submission.id, chunkIds)
        }
        subRef.delete().await()
        mediaHelper.deleteCachedAudioForTrack(submission.id)
        Result.success(Unit)
      } catch (e: CancellationException) {
        throw e
      } catch (e: Exception) {
        handleFirestoreError(e, OperationType.DELETE, path)
        Result.failure(e)
      }
    }

  suspend fun getOrDownloadSubmissionAudioFile(
    submissionTrack: SongTrack,
    onProgress: (Float) -> Unit,
  ): Result<File> =
    withContext(Dispatchers.IO) {
      if (submissionTrack.audioChunkCount <= 0) {
        return@withContext Result.failure(IllegalStateException("Submission has no audio file."))
      }
      val targetFile =
        mediaHelper.cachedAudioFile(
          submissionTrack.id,
          submissionTrack.audioFileName,
          submissionTrack.audioMimeType,
        )
      if (
        targetFile.isFile &&
          targetFile.length() > 0L &&
          (submissionTrack.audioSizeBytes <= 0L || targetFile.length() == submissionTrack.audioSizeBytes)
      ) {
        targetFile.setLastModified(System.currentTimeMillis())
        onProgress(1f)
        return@withContext Result.success(targetFile)
      }

      val tmpFile =
        File(mediaHelper.audioCacheDir, "${targetFile.name}.dl.${System.nanoTime()}")
      val chunksRef =
        db.collection("submissions").document(submissionTrack.id).collection("audioChunks")
      try {
        requireUserId()
        onProgress(0f)
        BufferedOutputStream(FileOutputStream(tmpFile)).use { out ->
          val total = submissionTrack.audioChunkCount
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
              out.write(Base64.decode(encoded, Base64.DEFAULT))
              completed++
              onProgress(completed.toFloat() / total.toFloat())
            }
            start = end
          }
          out.flush()
        }
        moveFile(tmpFile, targetFile)
        mediaHelper.pruneAudioCache()
        Result.success(targetFile)
      } catch (e: CancellationException) {
        runCatching { tmpFile.delete() }
        throw e
      } catch (e: Exception) {
        runCatching { tmpFile.delete() }
        handleFirestoreError(e, OperationType.GET, "submissions/${submissionTrack.id}/audioChunks")
        Result.failure(e)
      }
    }

  private fun buildDistributionDescription(sub: SongSubmission): String {
    val lines = mutableListOf<String>()
    if (sub.description.isNotBlank()) lines.add(sub.description.trim())
    if (sub.songwriters.isNotBlank()) lines.add("Credits: ${sub.songwriters.trim()}")
    if (sub.recordLabel.isNotBlank()) lines.add("Label/©: ${sub.recordLabel.trim()}")
    if (sub.isrcCode.isNotBlank()) lines.add("ISRC: ${sub.isrcCode.trim()}")
    if (sub.explicitContent) lines.add("Explicit Content")
    return lines.joinToString("\n").take(BbCatalog.MAX_DESCRIPTION_LEN)
  }

  private suspend fun deleteSubmissionChunksQuietly(submissionId: String, chunkIds: List<String>) {
    try {
      val chunksRef = db.collection("submissions").document(submissionId).collection("audioChunks")
      for (slice in chunkIds.chunked(200)) {
        val batch = db.batch()
        slice.forEach { batch.delete(chunksRef.document(it)) }
        batch.commit().await()
      }
    } catch (_: Throwable) {
      // Best-effort cleanup of audio chunks.
    }
  }

  private suspend fun deleteTrackChunksQuietly(trackId: String, chunkIds: List<String>) {
    try {
      val chunksRef = db.collection("tracks").document(trackId).collection("audioChunks")
      for (slice in chunkIds.chunked(200)) {
        val batch = db.batch()
        slice.forEach { batch.delete(chunksRef.document(it)) }
        batch.commit().await()
      }
    } catch (_: Throwable) {
      // Best-effort rollback of track chunks.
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

  private fun parseSubmission(doc: DocumentSnapshot): SongSubmission {
    val behavior = DocumentSnapshot.ServerTimestampBehavior.ESTIMATE
    val data = doc.getData(behavior).orEmpty()
    return SongSubmission(
      id = doc.id,
      submitterId = (data["submitterId"] as? String).orEmpty(),
      submitterEmail = (data["submitterEmail"] as? String).orEmpty(),
      submitterPhone = (data["submitterPhone"] as? String).orEmpty(),
      submitterNetwork = (data["submitterNetwork"] as? String).orEmpty(),
      title = (data["title"] as? String).orEmpty(),
      artist = (data["artist"] as? String).orEmpty(),
      featuredArtists = (data["featuredArtists"] as? String).orEmpty(),
      category = (data["category"] as? String).orEmpty().ifBlank { "General" },
      album = (data["album"] as? String).orEmpty(),
      releaseDate = (data["releaseDate"] as? String).orEmpty(),
      songwriters = (data["songwriters"] as? String).orEmpty(),
      recordLabel = (data["recordLabel"] as? String).orEmpty(),
      isrcCode = (data["isrcCode"] as? String).orEmpty(),
      explicitContent = (data["explicitContent"] as? Boolean) ?: false,
      description = (data["description"] as? String).orEmpty(),
      artworkData = (data["artworkData"] as? String).orEmpty(),
      audioFileName = (data["audioFileName"] as? String).orEmpty(),
      audioMimeType = (data["audioMimeType"] as? String).orEmpty(),
      audioSizeBytes = (data["audioSizeBytes"] as? Number)?.toLong() ?: 0L,
      audioChunkCount = (data["audioChunkCount"] as? Number)?.toInt() ?: 0,
      durationSeconds = (data["durationSeconds"] as? Number)?.toInt() ?: 0,
      status = (data["status"] as? String).orEmpty().ifBlank { BbCatalog.SUBMISSION_PENDING },
      reviewNote = (data["reviewNote"] as? String).orEmpty(),
      publishedTrackId = (data["publishedTrackId"] as? String).orEmpty(),
      createdAt = data["createdAt"] as? Timestamp,
      updatedAt = data["updatedAt"] as? Timestamp,
    )
  }

  private fun statusSortOrder(status: String): Int =
    when (status) {
      BbCatalog.SUBMISSION_PENDING -> 0
      BbCatalog.SUBMISSION_REJECTED -> 1
      BbCatalog.SUBMISSION_APPROVED -> 2
      else -> 3
    }

  private fun unwrapFirestoreError(error: Throwable): FirebaseFirestoreException? {
    return generateSequence(error) { it.cause }
      .filterIsInstance<FirebaseFirestoreException>()
      .firstOrNull()
  }

  private fun chunkDocumentId(index: Int): String = String.format(Locale.US, "chunk_%03d", index)

  private companion object {
    const val PROFILE_DOC_ID = "profile"
    const val DOWNLOAD_BATCH_SIZE = 3
    val PHONE_REGEX = Regex("^\\+?[0-9\\s\\-]{9,20}$")
  }
}
