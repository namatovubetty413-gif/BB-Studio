package com.example.model

import androidx.annotation.Keep
import com.google.firebase.Timestamp
import com.google.firebase.firestore.DocumentId
import com.google.firebase.firestore.Exclude
import com.google.firebase.firestore.IgnoreExtraProperties
import com.google.firebase.firestore.ServerTimestamp

@Keep
@IgnoreExtraProperties
data class UserProfile(
  val userId: String = "",
  val email: String = "",
  val firstName: String = "",
  val lastName: String = "",
  val registrationDate: String = "",
  @ServerTimestamp val createdAt: Timestamp? = null,
  @ServerTimestamp val updatedAt: Timestamp? = null,
)

@Keep
@IgnoreExtraProperties
data class TrackState(
  @DocumentId val id: String = "",
  val userId: String = "",
  val trackId: String = "",
  val liked: Boolean = false,
  val playCount: Long = 0L,
  @ServerTimestamp val createdAt: Timestamp? = null,
  @ServerTimestamp val updatedAt: Timestamp? = null,
)

@Keep
@IgnoreExtraProperties
data class SongTrack(
  @DocumentId val id: String = "",
  val title: String = "",
  val artist: String = "",
  val category: String = "General",
  val featuredArtists: String = "",
  val album: String = "",
  val releaseDate: String = "",
  val description: String = "",
  val artworkData: String = "",
  val artworkUrl: String = "",
  val audioUrl: String = "",
  val audioFileName: String = "",
  val audioMimeType: String = "",
  val audioSizeBytes: Long = 0L,
  val audioChunkCount: Int = 0,
  val durationSeconds: Int = 0,
  val plays: Long = 0L,
  val visibility: String = BbCatalog.VISIBILITY_PUBLIC,
  val createdBy: String = "",
  val createdAt: Timestamp? = null,
  val updatedAt: Timestamp? = null,
) {
  @get:Exclude
  val hasPlayableAudio: Boolean
    get() = audioChunkCount > 0 || audioUrl.startsWith("https://")

  @get:Exclude
  val sortTimestampMillis: Long
    get() = createdAt?.toDate()?.time ?: updatedAt?.toDate()?.time ?: 0L
}

@Keep
@IgnoreExtraProperties
data class ArtistItem(
  @DocumentId val id: String = "",
  val name: String = "",
  val genre: String = "",
  val avatarData: String = "",
  val avatarUrl: String = "",
  val instagram: String = "",
  val twitter: String = "",
  val spotifyUrl: String = "",
  val bio: String = "",
  val visibility: String = BbCatalog.VISIBILITY_PUBLIC,
  val createdBy: String = "",
  val createdAt: Timestamp? = null,
  val updatedAt: Timestamp? = null,
) {
  @get:Exclude
  val sortTimestampMillis: Long
    get() = createdAt?.toDate()?.time ?: updatedAt?.toDate()?.time ?: 0L
}

data class NewTrackDraft(
  val title: String,
  val artist: String,
  val featuredArtists: String,
  val genre: String,
  val album: String,
  val releaseDate: String,
  val description: String,
  val artworkUri: String?,
  val audioUri: String,
)

data class NewArtistDraft(
  val name: String,
  val genre: String,
  val instagram: String,
  val twitter: String,
  val spotifyUrl: String,
  val bio: String,
  val avatarUri: String?,
)

@Keep
@IgnoreExtraProperties
data class AnnouncementItem(
  @DocumentId val id: String = "",
  val title: String = "",
  val message: String = "",
  val visibility: String = BbCatalog.VISIBILITY_PUBLIC,
  val createdBy: String = "",
  val createdAt: Timestamp? = null,
  val updatedAt: Timestamp? = null,
) {
  @get:Exclude
  val sortTimestampMillis: Long
    get() = createdAt?.toDate()?.time ?: updatedAt?.toDate()?.time ?: 0L
}

data class NewAnnouncementDraft(
  val title: String,
  val message: String,
)

@Keep
@IgnoreExtraProperties
data class ArtistSubscription(
  val userId: String = "",
  val artistName: String = "",
  val network: String = BbCatalog.NETWORK_MTN,
  val phoneNumber: String = "",
  val status: String = BbCatalog.SUBSCRIPTION_ACTIVE,
  val billingMode: String = BbCatalog.BILLING_PREVIEW_NO_CHARGE,
  val createdAt: Timestamp? = null,
  val updatedAt: Timestamp? = null,
)

@Keep
@IgnoreExtraProperties
data class SongSubmission(
  @DocumentId val id: String = "",
  val submitterId: String = "",
  val submitterEmail: String = "",
  val submitterPhone: String = "",
  val submitterNetwork: String = "",
  val title: String = "",
  val artist: String = "",
  val featuredArtists: String = "",
  val category: String = "General",
  val album: String = "",
  val releaseDate: String = "",
  val songwriters: String = "",
  val recordLabel: String = "",
  val isrcCode: String = "",
  val explicitContent: Boolean = false,
  val description: String = "",
  val artworkData: String = "",
  val audioFileName: String = "",
  val audioMimeType: String = "",
  val audioSizeBytes: Long = 0L,
  val audioChunkCount: Int = 0,
  val durationSeconds: Int = 0,
  val status: String = BbCatalog.SUBMISSION_PENDING,
  val reviewNote: String = "",
  val publishedTrackId: String = "",
  val createdAt: Timestamp? = null,
  val updatedAt: Timestamp? = null,
) {
  @get:Exclude
  val sortTimestampMillis: Long
    get() = createdAt?.toDate()?.time ?: updatedAt?.toDate()?.time ?: 0L

  @get:Exclude
  val isPreviewTrack: Boolean
    get() = id.startsWith(BbCatalog.SUBMISSION_ID_PREFIX)

  @Exclude
  fun toPreviewTrack(): SongTrack =
    SongTrack(
      id = id,
      title = title,
      artist = artist,
      category = category,
      featuredArtists = featuredArtists,
      album = album,
      releaseDate = releaseDate,
      description = description,
      artworkData = artworkData,
      audioFileName = audioFileName,
      audioMimeType = audioMimeType,
      audioSizeBytes = audioSizeBytes,
      audioChunkCount = audioChunkCount,
      durationSeconds = durationSeconds,
      plays = 0L,
      visibility = BbCatalog.VISIBILITY_PUBLIC,
      createdBy = submitterId,
      createdAt = createdAt,
      updatedAt = updatedAt,
    )
}

data class NewSubmissionDraft(
  val title: String,
  val artist: String,
  val featuredArtists: String,
  val genre: String,
  val album: String,
  val releaseDate: String,
  val songwriters: String,
  val recordLabel: String,
  val isrcCode: String,
  val explicitContent: Boolean,
  val description: String,
  val artworkUri: String?,
  val audioUri: String,
)

data class UploadStatus(
  val inProgress: Boolean = false,
  val progress: Float = 0f,
  val label: String = "",
)

object BbCatalog {
  const val ADMIN_EMAIL = "blessingsserumaga@gmail.com"
  const val VISIBILITY_PUBLIC = "public"
  const val SUBMISSION_ID_PREFIX = "sub_"

  const val NETWORK_MTN = "MTN"
  const val NETWORK_AIRTEL = "Airtel"
  const val SUBSCRIPTION_ACTIVE = "active"
  const val BILLING_PREVIEW_NO_CHARGE = "preview_no_charge"

  const val SUBMISSION_PENDING = "pending"
  const val SUBMISSION_APPROVED = "approved"
  const val SUBMISSION_REJECTED = "rejected"

  const val CHUNK_RAW_BYTES = 512 * 1024
  const val MAX_AUDIO_BYTES = 20L * 1024 * 1024
  const val MAX_AUDIO_CHUNKS = 40
  const val MAX_IMAGE_RAW_BYTES = 180 * 1024
  const val MAX_IMAGE_DIMENSION = 480
  const val MAX_CACHE_BYTES = 150L * 1024 * 1024

  const val MAX_TITLE_LEN = 120
  const val MAX_ARTIST_LEN = 120
  const val MAX_CATEGORY_LEN = 60
  const val MAX_FEATURED_LEN = 200
  const val MAX_ALBUM_LEN = 120
  const val MAX_DATE_LEN = 30
  const val MAX_DESCRIPTION_LEN = 1000
  const val MAX_SONGWRITERS_LEN = 300
  const val MAX_LABEL_LEN = 120
  const val MAX_ISRC_LEN = 40
  const val MAX_PHONE_LEN = 20
  const val MAX_REVIEW_NOTE_LEN = 500
  const val MAX_GENRE_LEN = 80
  const val MAX_HANDLE_LEN = 200
  const val MAX_SPOTIFY_LEN = 300
  const val MAX_BIO_LEN = 1000
  const val MAX_FILENAME_LEN = 200
  const val MAX_MIME_LEN = 100
  const val MAX_ANNOUNCEMENT_TITLE_LEN = 120
  const val MAX_ANNOUNCEMENT_MESSAGE_LEN = 1000
}

