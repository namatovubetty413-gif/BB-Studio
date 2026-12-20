package com.example.audio

import android.content.Context
import android.content.Intent
import android.util.Log
import androidx.core.content.ContextCompat
import com.example.R
import com.example.data.AnnouncementRepository
import com.example.data.BbStudiosRepository
import com.example.data.CatalogRepository
import com.example.data.MediaHelper
import com.example.data.SubmissionRepository
import com.example.model.BbCatalog
import com.example.notifications.BbNotificationHelper
import com.google.firebase.Firebase
import com.google.firebase.auth.auth
import com.google.firebase.firestore.FirebaseFirestore
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.launch

/**
 * Process-scoped holder shared between MainActivity/ViewModel and BbPlaybackService so music keeps
 * playing seamlessly when leaving the app and stays in sync with notification controls.
 */
object BbPlaybackController {
  private const val TAG = "BbPlaybackController"

  private val scope = CoroutineScope(SupervisorJob() + Dispatchers.Main.immediate)

  @Volatile private var initialized = false
  private lateinit var appContext: Context
  lateinit var repository: BbStudiosRepository
    private set
  lateinit var catalogRepository: CatalogRepository
    private set
  lateinit var announcementRepository: AnnouncementRepository
    private set
  lateinit var submissionRepository: SubmissionRepository
    private set
  lateinit var notificationHelper: BbNotificationHelper
    private set
  lateinit var player: BbAudioPlayer
    private set

  @Volatile private var errorCallbackOwner: Any? = null
  @Volatile private var errorCallback: ((String) -> Unit)? = null

  fun ensureInitialized(context: Context): BbPlaybackController {
    if (initialized) return this
    synchronized(this) {
      if (initialized) return this
      appContext = context.applicationContext
      val databaseId = appContext.getString(R.string.firestore_database_id)
      val db = FirebaseFirestore.getInstance(databaseId)
      val mediaHelper = MediaHelper(appContext)
      repository = BbStudiosRepository(db)
      catalogRepository = CatalogRepository(db, mediaHelper)
      announcementRepository = AnnouncementRepository(db)
      submissionRepository = SubmissionRepository(db, mediaHelper)
      notificationHelper = BbNotificationHelper(appContext)
      player =
        BbAudioPlayer(
          resolveAudioFile = { track, onProgress ->
            if (track.id.startsWith(BbCatalog.SUBMISSION_ID_PREFIX)) {
              submissionRepository.getOrDownloadSubmissionAudioFile(track, onProgress)
            } else {
              catalogRepository.getOrDownloadAudioFile(track, onProgress)
            }
          },
          onTrackStarted = { track ->
            if (
              Firebase.auth.currentUser != null &&
                !track.id.startsWith(BbCatalog.SUBMISSION_ID_PREFIX)
            ) {
              scope.launch(Dispatchers.IO) {
                repository.recordTrackPlay(track.id)
                catalogRepository.incrementGlobalPlayCount(track.id)
              }
            }
          },
          onPlaybackError = { message ->
            errorCallback?.invoke(message)
          },
        )

      observePlayerForService()
      initialized = true
    }
    return this
  }

  fun attachErrorCallback(owner: Any, callback: (String) -> Unit) {
    errorCallbackOwner = owner
    errorCallback = callback
  }

  fun detachErrorCallback(owner: Any) {
    if (errorCallbackOwner === owner) {
      errorCallbackOwner = null
      errorCallback = null
    }
  }

  fun stopPlaybackAndService(context: Context) {
    if (!initialized) return
    player.stop()
    BbPlaybackService.stopIfRunning(context.applicationContext)
  }

  private fun observePlayerForService() {
    scope.launch {
      var wasActive = false
      player.state.collect { state ->
        val shouldEnsureService =
          state.currentTrack != null && (state.isPlaying || state.isBuffering)
        if (shouldEnsureService && (!wasActive || !BbPlaybackService.isRunning)) {
          startPlaybackService()
        }
        wasActive = shouldEnsureService
      }
    }
  }

  private fun startPlaybackService() {
    val intent =
      Intent(appContext, BbPlaybackService::class.java).apply {
        action = BbPlaybackService.ACTION_SYNC
      }
    try {
      ContextCompat.startForegroundService(appContext, intent)
    } catch (e: Throwable) {
      Log.w(TAG, "Unable to start foreground playback service", e)
    }
  }
}
