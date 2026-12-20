package com.example.ui

import android.util.Log
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.example.audio.BbAudioPlayer
import com.example.audio.BbPlaybackController
import com.example.audio.PlaybackState
import com.example.data.AnnouncementRepository
import com.example.data.BbStudiosRepository
import com.example.data.CatalogRepository
import com.example.data.SubmissionRepository
import com.example.model.AnnouncementItem
import com.example.model.ArtistItem
import com.example.model.ArtistSubscription
import com.example.model.BbCatalog
import com.example.model.NewAnnouncementDraft
import com.example.model.NewArtistDraft
import com.example.model.NewSubmissionDraft
import com.example.model.NewTrackDraft
import com.example.model.SongSubmission
import com.example.model.SongTrack
import com.example.model.TrackState
import com.example.model.UploadStatus
import com.example.model.UserProfile
import com.example.notifications.CatalogUpdateNotifier
import com.google.firebase.auth.FirebaseUser
import com.google.firebase.firestore.FirebaseFirestoreException
import java.util.Locale
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.catch
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.flatMapLatest
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch

sealed interface UiState<out T> {
  data object Loading : UiState<Nothing>
  data class Success<T>(val data: T) : UiState<T>
  data class Error(val message: String) : UiState<Nothing>
}

enum class AppDestination {
  HOME,
  ACCOUNT,
  ADMIN,
  AI_STUDIO,
  SPOTIFY,
  ARTIST_PORTAL,
}

data class HomeFilterState(
  val searchQuery: String = "",
  val selectedCategory: String = "All",
  val selectedArtist: String? = null,
)

@OptIn(ExperimentalCoroutinesApi::class)
class BbStudiosViewModel(
  private val repository: BbStudiosRepository,
  private val catalogRepository: CatalogRepository,
  private val announcementRepository: AnnouncementRepository,
  private val submissionRepository: SubmissionRepository,
  private val updateNotifier: CatalogUpdateNotifier,
  private val audioPlayer: BbAudioPlayer,
  private val currentUserId: String,
  private val firebaseUser: FirebaseUser?,
) : ViewModel() {

  val isAdmin: Boolean =
    firebaseUser?.email?.trim()?.equals(BbCatalog.ADMIN_EMAIL, ignoreCase = true) == true &&
      firebaseUser.isEmailVerified

  private val _destination = MutableStateFlow(AppDestination.HOME)
  val destination: StateFlow<AppDestination> = _destination.asStateFlow()

  private val _filterState = MutableStateFlow(HomeFilterState())
  val filterState: StateFlow<HomeFilterState> = _filterState.asStateFlow()

  private val _feedbackMessage = MutableStateFlow<String?>(null)
  val feedbackMessage: StateFlow<String?> = _feedbackMessage.asStateFlow()

  private val _isMutating = MutableStateFlow(false)
  val isMutating: StateFlow<Boolean> = _isMutating.asStateFlow()

  private val _trackUploadStatus = MutableStateFlow(UploadStatus())
  val trackUploadStatus: StateFlow<UploadStatus> = _trackUploadStatus.asStateFlow()

  private val _artistUploadStatus = MutableStateFlow(UploadStatus())
  val artistUploadStatus: StateFlow<UploadStatus> = _artistUploadStatus.asStateFlow()

  private val _isBroadcastingAnnouncement = MutableStateFlow(false)
  val isBroadcastingAnnouncement: StateFlow<Boolean> = _isBroadcastingAnnouncement.asStateFlow()

  private val _submissionUploadStatus = MutableStateFlow(UploadStatus())
  val submissionUploadStatus: StateFlow<UploadStatus> = _submissionUploadStatus.asStateFlow()

  private val _approvalUploadStatus = MutableStateFlow(UploadStatus())
  val approvalUploadStatus: StateFlow<UploadStatus> = _approvalUploadStatus.asStateFlow()

  private val _approvingSubmissionId = MutableStateFlow<String?>(null)
  val approvingSubmissionId: StateFlow<String?> = _approvingSubmissionId.asStateFlow()

  private val _dismissedAnnouncementIds = MutableStateFlow<Set<String>>(emptySet())
  val dismissedAnnouncementIds: StateFlow<Set<String>> = _dismissedAnnouncementIds.asStateFlow()

  private val catalogReloadTrigger = MutableStateFlow(0)

  val tracksState: StateFlow<UiState<List<SongTrack>>> =
    catalogReloadTrigger
      .flatMapLatest {
        catalogRepository
          .observeTracks(includeLegacyForAdmin = isAdmin)
          .map<List<SongTrack>, UiState<List<SongTrack>>> { UiState.Success(it) }
          .catch { error ->
            val root = rethrowIfPureCancellation(error)
            Log.w(TAG, "Error observing tracks", root)
            emit(UiState.Error(friendlyFirestoreMessage(root, "Failed to load tracks.")))
          }
      }
      .stateIn(
        scope = viewModelScope,
        started = SharingStarted.WhileSubscribed(STOP_TIMEOUT_MILLIS),
        initialValue = UiState.Loading,
      )

  val artistsState: StateFlow<UiState<List<ArtistItem>>> =
    catalogReloadTrigger
      .flatMapLatest {
        catalogRepository
          .observeArtists(includeLegacyForAdmin = isAdmin)
          .map<List<ArtistItem>, UiState<List<ArtistItem>>> { UiState.Success(it) }
          .catch { error ->
            val root = rethrowIfPureCancellation(error)
            Log.w(TAG, "Error observing artists", root)
            emit(UiState.Error(friendlyFirestoreMessage(root, "Failed to load artists.")))
          }
      }
      .stateIn(
        scope = viewModelScope,
        started = SharingStarted.WhileSubscribed(STOP_TIMEOUT_MILLIS),
        initialValue = UiState.Loading,
      )

  val adminTracks: StateFlow<List<SongTrack>> =
    tracksState
      .map { (it as? UiState.Success)?.data.orEmpty() }
      .stateIn(viewModelScope, SharingStarted.WhileSubscribed(STOP_TIMEOUT_MILLIS), emptyList())

  val adminArtists: StateFlow<List<ArtistItem>> =
    artistsState
      .map { (it as? UiState.Success)?.data.orEmpty() }
      .stateIn(viewModelScope, SharingStarted.WhileSubscribed(STOP_TIMEOUT_MILLIS), emptyList())

  val homeTracks: StateFlow<List<SongTrack>> =
    tracksState
      .map { state ->
        if (state is UiState.Success) {
          state.data.filter { it.visibility == BbCatalog.VISIBILITY_PUBLIC && it.hasPlayableAudio }
        } else {
          emptyList()
        }
      }
      .stateIn(viewModelScope, SharingStarted.WhileSubscribed(STOP_TIMEOUT_MILLIS), emptyList())

  val announcementsState: StateFlow<UiState<List<AnnouncementItem>>> =
    catalogReloadTrigger
      .flatMapLatest {
        announcementRepository
          .observeAnnouncements(includeAllForAdmin = isAdmin)
          .map<List<AnnouncementItem>, UiState<List<AnnouncementItem>>> { UiState.Success(it) }
          .catch { error ->
            val root = rethrowIfPureCancellation(error)
            Log.w(TAG, "Error observing announcements", root)
            emit(UiState.Error(friendlyFirestoreMessage(root, "Failed to load announcements.")))
          }
      }
      .stateIn(
        scope = viewModelScope,
        started = SharingStarted.WhileSubscribed(STOP_TIMEOUT_MILLIS),
        initialValue = UiState.Loading,
      )

  val adminAnnouncements: StateFlow<List<AnnouncementItem>> =
    announcementsState
      .map { (it as? UiState.Success)?.data.orEmpty() }
      .stateIn(viewModelScope, SharingStarted.WhileSubscribed(STOP_TIMEOUT_MILLIS), emptyList())

  val homeAnnouncements: StateFlow<List<AnnouncementItem>> =
    announcementsState
      .map { state ->
        if (state is UiState.Success) {
          state.data.filter { it.visibility == BbCatalog.VISIBILITY_PUBLIC }
        } else {
          emptyList()
        }
      }
      .stateIn(viewModelScope, SharingStarted.WhileSubscribed(STOP_TIMEOUT_MILLIS), emptyList())

  val homeArtists: StateFlow<List<ArtistItem>> =
    artistsState
      .map { state ->
        if (state is UiState.Success) {
          state.data.filter { it.visibility == BbCatalog.VISIBILITY_PUBLIC }
        } else {
          emptyList()
        }
      }
      .stateIn(viewModelScope, SharingStarted.WhileSubscribed(STOP_TIMEOUT_MILLIS), emptyList())

  val categories: StateFlow<List<String>> =
    homeTracks
      .map { list ->
        val distinct =
          list
            .map { it.category.trim() }
            .filter { it.isNotBlank() }
            .distinctBy { it.lowercase(Locale.US) }
        listOf("All") + distinct
      }
      .stateIn(viewModelScope, SharingStarted.WhileSubscribed(STOP_TIMEOUT_MILLIS), listOf("All"))

  val filteredTracks: StateFlow<List<SongTrack>> =
    _filterState
      .combine(homeTracks) { filter, tracksList ->
        val q = filter.searchQuery.trim()
        tracksList.filter { track ->
          val matchesCategory =
            filter.selectedCategory.equals("All", ignoreCase = true) ||
              track.category.equals(filter.selectedCategory, ignoreCase = true)
          val matchesArtist =
            filter.selectedArtist == null ||
              track.artist.contains(filter.selectedArtist, ignoreCase = true) ||
              track.featuredArtists.contains(filter.selectedArtist, ignoreCase = true)
          val matchesQuery =
            q.isEmpty() ||
              track.title.contains(q, ignoreCase = true) ||
              track.artist.contains(q, ignoreCase = true) ||
              track.featuredArtists.contains(q, ignoreCase = true) ||
              track.album.contains(q, ignoreCase = true)
          matchesCategory && matchesArtist && matchesQuery
        }
      }
      .stateIn(viewModelScope, SharingStarted.WhileSubscribed(STOP_TIMEOUT_MILLIS), emptyList())

  val playbackState: StateFlow<PlaybackState> = audioPlayer.state

  val profileState: StateFlow<UiState<UserProfile?>> =
    repository
      .observeProfile(currentUserId)
      .map<UserProfile?, UiState<UserProfile?>> { UiState.Success(it) }
      .catch { error ->
        val root = rethrowIfPureCancellation(error)
        Log.w(TAG, "Error observing profile", root)
        emit(UiState.Error(friendlyFirestoreMessage(root, "Failed to load profile.")))
      }
      .stateIn(
        scope = viewModelScope,
        started = SharingStarted.WhileSubscribed(STOP_TIMEOUT_MILLIS),
        initialValue = UiState.Loading,
      )

  val trackStatesMap: StateFlow<Map<String, TrackState>> =
    repository
      .observeTrackStates(currentUserId)
      .catch { error ->
        val root = rethrowIfPureCancellation(error)
        Log.w(TAG, "Error observing trackStates", root)
        emit(emptyMap())
      }
      .stateIn(
        scope = viewModelScope,
        started = SharingStarted.WhileSubscribed(STOP_TIMEOUT_MILLIS),
        initialValue = emptyMap(),
      )

  val artistSubscriptionState: StateFlow<UiState<ArtistSubscription?>> =
    submissionRepository
      .observeArtistSubscription(currentUserId)
      .map<ArtistSubscription?, UiState<ArtistSubscription?>> { UiState.Success(it) }
      .catch { error ->
        val root = rethrowIfPureCancellation(error)
        Log.w(TAG, "Error observing artist subscription", root)
        emit(UiState.Error(friendlyFirestoreMessage(root, "Failed to load artist account.")))
      }
      .stateIn(
        scope = viewModelScope,
        started = SharingStarted.WhileSubscribed(STOP_TIMEOUT_MILLIS),
        initialValue = UiState.Loading,
      )

  val mySubmissions: StateFlow<List<SongSubmission>> =
    submissionRepository
      .observeMySubmissions(currentUserId)
      .catch { error ->
        val root = rethrowIfPureCancellation(error)
        Log.w(TAG, "Error observing my submissions", root)
        emit(emptyList())
      }
      .stateIn(viewModelScope, SharingStarted.WhileSubscribed(STOP_TIMEOUT_MILLIS), emptyList())

  val adminSubmissions: StateFlow<List<SongSubmission>> =
    if (isAdmin) {
      submissionRepository
        .observeAllSubmissions()
        .catch { error ->
          val root = rethrowIfPureCancellation(error)
          Log.w(TAG, "Error observing admin submissions", root)
          emit(emptyList())
        }
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(STOP_TIMEOUT_MILLIS), emptyList())
    } else {
      MutableStateFlow(emptyList())
    }

  init {
    BbPlaybackController.attachErrorCallback(this) { msg -> _feedbackMessage.value = msg }
    if (firebaseUser != null) {
      viewModelScope.launch {
        repository.ensureUserProfile(firebaseUser).onFailure { err ->
          _feedbackMessage.value =
            friendlyFirestoreMessage(err, "Failed to initialize account data.")
        }
      }
    }
    viewModelScope.launch {
      tracksState.collect { state ->
        if (state is UiState.Success) {
          audioPlayer.syncCatalog(state.data)
          updateNotifier.onTracksSnapshot(state.data)
        }
      }
    }
    viewModelScope.launch {
      artistsState.collect { state ->
        if (state is UiState.Success) {
          updateNotifier.onArtistsSnapshot(state.data)
        }
      }
    }
    viewModelScope.launch {
      announcementsState.collect { state ->
        if (state is UiState.Success) {
          updateNotifier.onAnnouncementsSnapshot(state.data)
        }
      }
    }
  }

  fun retryCatalog() {
    catalogReloadTrigger.update { it + 1 }
  }

  fun navigateTo(destination: AppDestination) {
    if (destination == AppDestination.ADMIN && !isAdmin) {
      _destination.value = AppDestination.HOME
      return
    }
    _destination.value = destination
  }

  fun updateSearchQuery(query: String) {
    _filterState.update { it.copy(searchQuery = query) }
  }

  fun selectCategory(category: String) {
    _filterState.update { it.copy(selectedCategory = category, selectedArtist = null) }
  }

  fun selectArtist(artist: ArtistItem) {
    val current = _filterState.value.selectedArtist
    val nextArtist = if (current.equals(artist.name, ignoreCase = true)) null else artist.name
    _filterState.update { it.copy(selectedArtist = nextArtist, selectedCategory = "All") }
  }

  fun playTrack(track: SongTrack) {
    val queue = filteredTracks.value.ifEmpty { homeTracks.value }
    audioPlayer.playTrack(track, queue)
  }

  fun playAll() {
    val queue = filteredTracks.value.ifEmpty { homeTracks.value }
    audioPlayer.playAll(queue)
  }

  fun togglePlayPause() = audioPlayer.togglePlayPause()

  fun seekTo(seconds: Int) = audioPlayer.seekTo(seconds)

  fun nextTrack() = audioPlayer.next()

  fun previousTrack() = audioPlayer.previous()

  fun stopPlayback() = audioPlayer.stop()

  fun reportPlaybackError(message: String) {
    _feedbackMessage.value = message
  }

  fun recordTrackPlay(trackId: String) {
    viewModelScope.launch {
      repository.recordTrackPlay(trackId)
      catalogRepository.incrementGlobalPlayCount(trackId)
    }
  }

  fun toggleLike(trackId: String) {
    val currentlyLiked = trackStatesMap.value[trackId]?.liked ?: false
    viewModelScope.launch {
      repository.toggleTrackLike(trackId, !currentlyLiked).onFailure { err ->
        _feedbackMessage.value = friendlyFirestoreMessage(err, "Failed to update favorite.")
      }
    }
  }

  fun publishTrack(
    draft: NewTrackDraft,
    onSuccess: () -> Unit,
    onError: (String) -> Unit,
  ) {
    if (!isAdmin || _trackUploadStatus.value.inProgress) return
    viewModelScope.launch {
      _trackUploadStatus.value = UploadStatus(inProgress = true, progress = 0.02f, label = "Starting upload…")
      val result =
        catalogRepository.uploadAndPublishTrack(draft) { progress, label ->
          _trackUploadStatus.value = UploadStatus(inProgress = true, progress = progress, label = label)
        }
      _trackUploadStatus.value = UploadStatus()
      result
        .onSuccess { track ->
          _feedbackMessage.value = "Published '${track.title}' for all users."
          onSuccess()
        }
        .onFailure { err ->
          val msg = friendlyFirestoreMessage(err, "Failed to publish track.")
          _feedbackMessage.value = msg
          onError(msg)
        }
    }
  }

  fun deleteTrack(trackId: String) {
    if (!isAdmin) return
    if (playbackState.value.currentTrack?.id == trackId) {
      audioPlayer.stop()
    }
    viewModelScope.launch {
      _isMutating.value = true
      catalogRepository
        .deleteTrack(trackId)
        .onSuccess { _feedbackMessage.value = "Track deleted for all users." }
        .onFailure { err ->
          _feedbackMessage.value = friendlyFirestoreMessage(err, "Failed to delete track.")
        }
      _isMutating.value = false
    }
  }

  fun addArtist(
    draft: NewArtistDraft,
    onSuccess: () -> Unit,
    onError: (String) -> Unit,
  ) {
    if (!isAdmin || _artistUploadStatus.value.inProgress) return
    viewModelScope.launch {
      _artistUploadStatus.value = UploadStatus(inProgress = true, progress = 0.1f, label = "Saving artist…")
      val result =
        catalogRepository.uploadAndAddArtist(draft) { progress, label ->
          _artistUploadStatus.value = UploadStatus(inProgress = true, progress = progress, label = label)
        }
      _artistUploadStatus.value = UploadStatus()
      result
        .onSuccess { artist ->
          _feedbackMessage.value = "Added '${artist.name}' for all users."
          onSuccess()
        }
        .onFailure { err ->
          val msg = friendlyFirestoreMessage(err, "Failed to add artist.")
          _feedbackMessage.value = msg
          onError(msg)
        }
    }
  }

  fun deleteArtist(artistId: String) {
    if (!isAdmin) return
    viewModelScope.launch {
      _isMutating.value = true
      catalogRepository
        .deleteArtist(artistId)
        .onSuccess { _feedbackMessage.value = "Artist removed for all users." }
        .onFailure { err ->
          _feedbackMessage.value = friendlyFirestoreMessage(err, "Failed to delete artist.")
        }
      _isMutating.value = false
    }
  }

  fun updateName(firstName: String, lastName: String) {
    viewModelScope.launch {
      _isMutating.value = true
      val result = repository.updateProfileName(firstName, lastName)
      _isMutating.value = false
      result
        .onSuccess { _feedbackMessage.value = "Name updated." }
        .onFailure { err ->
          _feedbackMessage.value = friendlyFirestoreMessage(err, "Failed to update name.")
        }
    }
  }

  fun dismissAnnouncement(announcementId: String) {
    _dismissedAnnouncementIds.update { it + announcementId }
  }

  fun broadcastAnnouncement(
    draft: NewAnnouncementDraft,
    onSuccess: () -> Unit,
    onError: (String) -> Unit,
  ) {
    if (!isAdmin || _isBroadcastingAnnouncement.value) return
    viewModelScope.launch {
      _isBroadcastingAnnouncement.value = true
      val result = announcementRepository.broadcastAnnouncement(draft)
      _isBroadcastingAnnouncement.value = false
      result
        .onSuccess {
          _feedbackMessage.value = "Announcement broadcast to all users."
          onSuccess()
        }
        .onFailure { err ->
          val msg = friendlyFirestoreMessage(err, "Failed to broadcast announcement.")
          _feedbackMessage.value = msg
          onError(msg)
        }
    }
  }

  fun deleteAnnouncement(announcementId: String) {
    if (!isAdmin) return
    viewModelScope.launch {
      _isMutating.value = true
      announcementRepository
        .deleteAnnouncement(announcementId)
        .onSuccess { _feedbackMessage.value = "Announcement removed for all users." }
        .onFailure { err ->
          _feedbackMessage.value = friendlyFirestoreMessage(err, "Failed to delete announcement.")
        }
      _isMutating.value = false
    }
  }

  fun activateArtistAccount(
    artistName: String,
    network: String,
    phoneNumber: String,
    onSuccess: () -> Unit,
    onError: (String) -> Unit,
  ) {
    viewModelScope.launch {
      _isMutating.value = true
      val result = submissionRepository.saveArtistSubscription(artistName, network, phoneNumber)
      _isMutating.value = false
      result
        .onSuccess {
          _feedbackMessage.value = "Artist account activated."
          onSuccess()
        }
        .onFailure { err ->
          val msg = friendlyFirestoreMessage(err, "Failed to activate artist account.")
          _feedbackMessage.value = msg
          onError(msg)
        }
    }
  }

  fun submitSongForReview(
    draft: NewSubmissionDraft,
    artistSubscription: ArtistSubscription,
    onSuccess: () -> Unit,
    onError: (String) -> Unit,
  ) {
    if (_submissionUploadStatus.value.inProgress) return
    viewModelScope.launch {
      _submissionUploadStatus.value =
        UploadStatus(inProgress = true, progress = 0.02f, label = "Preparing submission…")
      val result =
        submissionRepository.submitSongForReview(
          draft = draft,
          artistSubscription = artistSubscription,
          userEmail = firebaseUser?.email.orEmpty(),
        ) { progress, label ->
          _submissionUploadStatus.value =
            UploadStatus(inProgress = true, progress = progress, label = label)
        }
      _submissionUploadStatus.value = UploadStatus()
      result
        .onSuccess { sub ->
          _feedbackMessage.value = "'${sub.title}' submitted for admin review."
          onSuccess()
        }
        .onFailure { err ->
          val msg = friendlyFirestoreMessage(err, "Failed to submit song for review.")
          _feedbackMessage.value = msg
          onError(msg)
        }
    }
  }

  fun previewSubmission(submission: SongSubmission) {
    val previewTrack = submission.toPreviewTrack()
    audioPlayer.playTrack(previewTrack, listOf(previewTrack))
  }

  fun approveSubmission(submission: SongSubmission) {
    if (!isAdmin || _approvingSubmissionId.value != null) return
    viewModelScope.launch {
      _approvingSubmissionId.value = submission.id
      _approvalUploadStatus.value =
        UploadStatus(inProgress = true, progress = 0.05f, label = "Publishing '${submission.title}'…")
      val result =
        submissionRepository.approveAndPublishSubmission(submission) { progress, label ->
          _approvalUploadStatus.value =
            UploadStatus(inProgress = true, progress = progress, label = label)
        }
      _approvingSubmissionId.value = null
      _approvalUploadStatus.value = UploadStatus()
      result
        .onSuccess { track ->
          _feedbackMessage.value = "'${track.title}' is now live for all listeners."
        }
        .onFailure { err ->
          _feedbackMessage.value = friendlyFirestoreMessage(err, "Failed to publish submission.")
        }
    }
  }

  fun rejectSubmission(submissionId: String, reviewNote: String) {
    if (!isAdmin) return
    viewModelScope.launch {
      _isMutating.value = true
      submissionRepository
        .rejectSubmission(submissionId, reviewNote)
        .onSuccess { _feedbackMessage.value = "Submission marked as rejected." }
        .onFailure { err ->
          _feedbackMessage.value = friendlyFirestoreMessage(err, "Failed to update submission.")
        }
      _isMutating.value = false
    }
  }

  fun deleteSubmission(submission: SongSubmission) {
    if (playbackState.value.currentTrack?.id == submission.id) {
      audioPlayer.stop()
    }
    viewModelScope.launch {
      _isMutating.value = true
      submissionRepository
        .deleteSubmission(submission)
        .onSuccess { _feedbackMessage.value = "Submission removed." }
        .onFailure { err ->
          _feedbackMessage.value = friendlyFirestoreMessage(err, "Failed to remove submission.")
        }
      _isMutating.value = false
    }
  }

  fun clearFeedback() {
    _feedbackMessage.value = null
  }

  override fun onCleared() {
    super.onCleared()
    BbPlaybackController.detachErrorCallback(this)
  }

  private fun rethrowIfPureCancellation(error: Throwable): Throwable {
    val firestoreError =
      generateSequence(error) { it.cause }
        .filterIsInstance<FirebaseFirestoreException>()
        .firstOrNull()
    if (firestoreError == null && error is CancellationException) throw error
    return firestoreError ?: error
  }

  private fun friendlyFirestoreMessage(error: Throwable, fallback: String): String {
    val msg = error.message.orEmpty()
    return when {
      msg.contains("Quota exceeded", ignoreCase = true) ->
        "Daily cloud quota reached. Please try again tomorrow."
      msg.contains("PERMISSION_DENIED", ignoreCase = true) ||
        msg.contains("Missing or insufficient permissions", ignoreCase = true) ->
        "Permission denied. Make sure you are signed in with the right account."
      error is IllegalArgumentException || error is IllegalStateException ->
        msg.ifBlank { fallback }
      else -> error.localizedMessage?.takeIf { it.isNotBlank() } ?: fallback
    }
  }

  private companion object {
    const val TAG = "BbStudiosVM"
    const val STOP_TIMEOUT_MILLIS = 5000L
  }
}
