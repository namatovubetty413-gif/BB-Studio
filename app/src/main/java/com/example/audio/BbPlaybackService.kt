package com.example.audio

import android.app.Notification
import android.app.NotificationManager
import android.app.PendingIntent
import android.app.Service
import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import android.content.IntentFilter
import android.content.pm.ServiceInfo
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.graphics.drawable.Icon
import android.media.AudioAttributes
import android.media.AudioFocusRequest
import android.media.AudioManager
import android.media.MediaMetadata
import android.media.session.MediaSession
import android.media.session.PlaybackState as PlatformPlaybackState
import android.os.Build
import android.os.IBinder
import android.os.SystemClock
import android.util.Base64
import android.util.Log
import androidx.core.content.ContextCompat
import com.example.R
import com.example.model.SongTrack
import com.example.notifications.BbNotificationHelper
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.cancel
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

/**
 * Foreground mediaPlayback service that binds BbAudioPlayer to a system MediaSession and
 * MediaStyle notification so playback continues when backgrounded with lock-screen and shade
 * controls (previous, play/pause, next, seek).
 */
class BbPlaybackService : Service() {
  private val serviceScope = CoroutineScope(SupervisorJob() + Dispatchers.Main.immediate)

  private lateinit var controller: BbPlaybackController
  private lateinit var notificationManager: NotificationManager
  private lateinit var audioManager: AudioManager
  private lateinit var mediaSession: MediaSession

  private var stateJob: Job? = null
  private var artworkJob: Job? = null
  private var cachedArtTrackId: String? = null
  private var cachedArtBitmap: Bitmap? = null
  private var lastMetadataTrackId: String? = null
  private var lastMetadataDuration: Int = -1
  private var lastSignature: NotificationSignature? = null
  private var isInForeground = false
  private var noisyRegistered = false
  private var hasAudioFocus = false
  private var resumeOnFocusGain = false
  private var focusRequest: AudioFocusRequest? = null

  private data class NotificationSignature(
    val trackId: String,
    val isPlaying: Boolean,
    val isBuffering: Boolean,
    val durationSeconds: Int,
    val queueSize: Int,
    val seekRevision: Long,
    val errorMessage: String?,
  )

  private val noisyReceiver =
    object : BroadcastReceiver() {
      override fun onReceive(context: Context?, intent: Intent?) {
        if (intent?.action == AudioManager.ACTION_AUDIO_BECOMING_NOISY) {
          resumeOnFocusGain = false
          controller.player.pause()
        }
      }
    }

  private val audioFocusListener =
    AudioManager.OnAudioFocusChangeListener { focusChange ->
      when (focusChange) {
        AudioManager.AUDIOFOCUS_LOSS -> {
          resumeOnFocusGain = false
          hasAudioFocus = false
          controller.player.pause()
        }
        AudioManager.AUDIOFOCUS_LOSS_TRANSIENT,
        AudioManager.AUDIOFOCUS_LOSS_TRANSIENT_CAN_DUCK -> {
          if (controller.player.state.value.isPlaying) {
            resumeOnFocusGain = true
            controller.player.pause()
          }
        }
        AudioManager.AUDIOFOCUS_GAIN -> {
          hasAudioFocus = true
          if (resumeOnFocusGain) {
            resumeOnFocusGain = false
            controller.player.play()
          }
        }
      }
    }

  override fun onCreate() {
    super.onCreate()
    isRunning = true
    controller = BbPlaybackController.ensureInitialized(this)
    notificationManager = getSystemService(NotificationManager::class.java)
    audioManager = getSystemService(AudioManager::class.java)
    BbNotificationHelper.ensureChannels(this)

    val playbackPlayer = controller.player
    mediaSession =
      MediaSession(this, SESSION_TAG).apply {
        setSessionActivity(
          BbNotificationHelper.createOpenAppPendingIntent(this@BbPlaybackService, REQUEST_OPEN_APP)
        )
        setCallback(
          object : MediaSession.Callback() {
            override fun onPlay() {
              resumeOnFocusGain = false
              playbackPlayer.play()
            }

            override fun onPause() {
              resumeOnFocusGain = false
              playbackPlayer.pause()
            }

            override fun onSkipToNext() {
              resumeOnFocusGain = false
              playbackPlayer.next()
            }

            override fun onSkipToPrevious() {
              resumeOnFocusGain = false
              playbackPlayer.previous()
            }

            override fun onSeekTo(pos: Long) {
              playbackPlayer.seekTo((pos / 1000L).toInt().coerceAtLeast(0))
            }

            override fun onStop() {
              resumeOnFocusGain = false
              playbackPlayer.stop()
            }
          }
        )
      }

    stateJob =
      serviceScope.launch {
        controller.player.state.collect { state -> handlePlaybackState(state) }
      }
  }

  override fun onStartCommand(intent: Intent?, flags: Int, startId: Int): Int {
    when (intent?.action) {
      ACTION_PLAY -> {
        resumeOnFocusGain = false
        controller.player.play()
      }
      ACTION_PAUSE -> {
        resumeOnFocusGain = false
        controller.player.pause()
      }
      ACTION_TOGGLE_PLAY_PAUSE -> {
        resumeOnFocusGain = false
        controller.player.togglePlayPause()
      }
      ACTION_NEXT -> {
        resumeOnFocusGain = false
        controller.player.next()
      }
      ACTION_PREV -> {
        resumeOnFocusGain = false
        controller.player.previous()
      }
      ACTION_STOP -> {
        resumeOnFocusGain = false
        controller.player.stop()
      }
      else -> Unit
    }

    val current = controller.player.state.value
    if (current.currentTrack == null) {
      if (intent?.action == ACTION_SYNC) {
        // Guard against ForegroundServiceDidNotStartInTimeException when started via
        // startForegroundService just as playback stopped.
        promoteForegroundSafe(buildPlaceholderNotification())
      }
      tearDownAndStop()
      return START_NOT_STICKY
    }

    if (current.isPlaying || current.isBuffering) {
      promoteForegroundSafe(buildMediaNotification(current, current.currentTrack, cachedArtBitmap))
    }
    return START_NOT_STICKY
  }

  override fun onTaskRemoved(rootIntent: Intent?) {
    super.onTaskRemoved(rootIntent)
    val state = controller.player.state.value
    if (!state.isPlaying && !state.isBuffering) {
      controller.player.stop()
      tearDownAndStop()
    }
  }

  override fun onBind(intent: Intent?): IBinder? = null

  override fun onDestroy() {
    isRunning = false
    stateJob?.cancel()
    artworkJob?.cancel()
    unregisterNoisyReceiver()
    abandonAudioFocus()
    runCatching {
      mediaSession.isActive = false
      mediaSession.release()
    }
    serviceScope.cancel()
    super.onDestroy()
  }

  private fun handlePlaybackState(state: PlaybackState) {
    val track = state.currentTrack
    if (track == null) {
      tearDownAndStop()
      return
    }

    if (state.isPlaying || state.isBuffering) {
      registerNoisyReceiver()
      if (state.isPlaying) {
        requestAudioFocus()
      }
    } else {
      unregisterNoisyReceiver()
      if (!resumeOnFocusGain) {
        abandonAudioFocus()
      }
    }

    val signature =
      NotificationSignature(
        trackId = track.id,
        isPlaying = state.isPlaying,
        isBuffering = state.isBuffering,
        durationSeconds = state.durationSeconds,
        queueSize = state.queue.size,
        seekRevision = state.seekRevision,
        errorMessage = state.errorMessage,
      )
    if (signature == lastSignature) return
    lastSignature = signature

    if (cachedArtTrackId != track.id) {
      cachedArtTrackId = track.id
      cachedArtBitmap = null
      decodeArtworkAsync(track)
    }

    mediaSession.isActive = true
    updateSessionMetadata(track, state.durationSeconds, cachedArtBitmap)
    updateSessionPlaybackState(state)

    val notification = buildMediaNotification(state, track, cachedArtBitmap)
    if (state.isPlaying || state.isBuffering) {
      promoteForegroundSafe(notification)
    } else {
      if (isInForeground) {
        stopForeground(STOP_FOREGROUND_DETACH)
        isInForeground = false
      }
      postNotificationSafe(notification)
    }
  }

  private fun decodeArtworkAsync(track: SongTrack) {
    artworkJob?.cancel()
    val raw = track.artworkData
    if (raw.isBlank()) return
    artworkJob =
      serviceScope.launch {
        val bitmap =
          withContext(Dispatchers.Default) {
            runCatching {
              val bytes = Base64.decode(raw, Base64.DEFAULT)
              BitmapFactory.decodeByteArray(bytes, 0, bytes.size)
            }.getOrNull()
          } ?: return@launch

        if (cachedArtTrackId != track.id) return@launch
        cachedArtBitmap = bitmap
        lastMetadataTrackId = null
        val latest = controller.player.state.value
        val activeTrack = latest.currentTrack
        if (activeTrack != null && activeTrack.id == track.id) {
          updateSessionMetadata(activeTrack, latest.durationSeconds, bitmap)
          postNotificationSafe(buildMediaNotification(latest, activeTrack, bitmap))
        }
      }
  }

  private fun updateSessionMetadata(track: SongTrack, durationSeconds: Int, artwork: Bitmap?) {
    val resolvedDuration = maxOf(durationSeconds, track.durationSeconds).coerceAtLeast(0)
    if (lastMetadataTrackId == track.id && lastMetadataDuration == resolvedDuration) return
    lastMetadataTrackId = track.id
    lastMetadataDuration = resolvedDuration

    val builder =
      MediaMetadata.Builder()
        .putString(MediaMetadata.METADATA_KEY_MEDIA_ID, track.id)
        .putString(MediaMetadata.METADATA_KEY_TITLE, track.title)
        .putString(MediaMetadata.METADATA_KEY_ARTIST, track.artist)
        .putString(
          MediaMetadata.METADATA_KEY_ALBUM,
          track.album.ifBlank { getString(R.string.app_name) },
        )
        .putLong(MediaMetadata.METADATA_KEY_DURATION, resolvedDuration * 1000L)
    if (artwork != null) {
      builder.putBitmap(MediaMetadata.METADATA_KEY_ALBUM_ART, artwork)
    }
    mediaSession.setMetadata(builder.build())
  }

  private fun updateSessionPlaybackState(state: PlaybackState) {
    val platformState =
      when {
        state.isBuffering -> PlatformPlaybackState.STATE_BUFFERING
        state.isPlaying -> PlatformPlaybackState.STATE_PLAYING
        state.errorMessage != null -> PlatformPlaybackState.STATE_ERROR
        else -> PlatformPlaybackState.STATE_PAUSED
      }
    var actions =
      PlatformPlaybackState.ACTION_PLAY_PAUSE or
        PlatformPlaybackState.ACTION_STOP or
        PlatformPlaybackState.ACTION_SKIP_TO_PREVIOUS
    actions =
      actions or
        if (state.isPlaying) PlatformPlaybackState.ACTION_PAUSE
        else PlatformPlaybackState.ACTION_PLAY
    if (state.queue.size > 1) {
      actions = actions or PlatformPlaybackState.ACTION_SKIP_TO_NEXT
    }
    if (state.durationSeconds > 0 && !state.isBuffering) {
      actions = actions or PlatformPlaybackState.ACTION_SEEK_TO
    }

    val builder =
      PlatformPlaybackState.Builder()
        .setActions(actions)
        .setState(
          platformState,
          state.positionSeconds * 1000L,
          if (state.isPlaying) 1f else 0f,
          SystemClock.elapsedRealtime(),
        )
    if (state.errorMessage != null) {
      builder.setErrorMessage(state.errorMessage)
    }
    mediaSession.setPlaybackState(builder.build())
  }

  @Suppress("DEPRECATION")
  private fun buildMediaNotification(
    state: PlaybackState,
    track: SongTrack,
    artwork: Bitmap?,
  ): Notification {
    val builder =
      if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
        Notification.Builder(this, BbNotificationHelper.CHANNEL_PLAYBACK)
      } else {
        Notification.Builder(this)
      }

    val playPauseIcon =
      if (state.isPlaying || state.isBuffering) R.drawable.ic_notif_pause
      else R.drawable.ic_notif_play
    val playPauseLabel =
      getString(
        if (state.isPlaying || state.isBuffering) R.string.notif_action_pause
        else R.string.notif_action_play
      )

    val prevAction =
      Notification.Action.Builder(
          Icon.createWithResource(this, R.drawable.ic_notif_previous),
          getString(R.string.notif_action_previous),
          servicePendingIntent(ACTION_PREV, REQUEST_PREV),
        )
        .build()

    val playPauseAction =
      Notification.Action.Builder(
          Icon.createWithResource(this, playPauseIcon),
          playPauseLabel,
          servicePendingIntent(ACTION_TOGGLE_PLAY_PAUSE, REQUEST_PLAY_PAUSE),
        )
        .build()

    val nextAction =
      Notification.Action.Builder(
          Icon.createWithResource(this, R.drawable.ic_notif_next),
          getString(R.string.notif_action_next),
          servicePendingIntent(ACTION_NEXT, REQUEST_NEXT),
        )
        .build()

    val subtitle =
      if (state.isBuffering) getString(R.string.player_loading_audio) else track.artist

    val style =
      Notification.MediaStyle()
        .setMediaSession(mediaSession.sessionToken)
        .setShowActionsInCompactView(0, 1, 2)

    builder
      .setSmallIcon(R.drawable.ic_stat_bb_studios)
      .setContentTitle(track.title)
      .setContentText(subtitle)
      .setSubText(getString(R.string.app_name))
      .setContentIntent(
        BbNotificationHelper.createOpenAppPendingIntent(this, REQUEST_OPEN_APP)
      )
      .setDeleteIntent(servicePendingIntent(ACTION_STOP, REQUEST_STOP))
      .setVisibility(Notification.VISIBILITY_PUBLIC)
      .setOnlyAlertOnce(true)
      .setOngoing(state.isPlaying || state.isBuffering)
      .setShowWhen(false)
      .addAction(prevAction)
      .addAction(playPauseAction)
      .addAction(nextAction)
      .setStyle(style)

    if (artwork != null) {
      builder.setLargeIcon(artwork)
    }

    return builder.build()
  }

  @Suppress("DEPRECATION")
  private fun buildPlaceholderNotification(): Notification {
    val builder =
      if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
        Notification.Builder(this, BbNotificationHelper.CHANNEL_PLAYBACK)
      } else {
        Notification.Builder(this)
      }
    return builder
      .setSmallIcon(R.drawable.ic_stat_bb_studios)
      .setContentTitle(getString(R.string.app_name))
      .setContentText(getString(R.string.player_loading_audio))
      .setOnlyAlertOnce(true)
      .setShowWhen(false)
      .build()
  }

  private fun servicePendingIntent(action: String, requestCode: Int): PendingIntent {
    val intent = Intent(this, BbPlaybackService::class.java).apply { this.action = action }
    return PendingIntent.getService(
      this,
      requestCode,
      intent,
      PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE,
    )
  }

  private fun promoteForegroundSafe(notification: Notification) {
    try {
      if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
        startForeground(
          BbNotificationHelper.MEDIA_NOTIFICATION_ID,
          notification,
          ServiceInfo.FOREGROUND_SERVICE_TYPE_MEDIA_PLAYBACK,
        )
      } else {
        startForeground(BbNotificationHelper.MEDIA_NOTIFICATION_ID, notification)
      }
      isInForeground = true
    } catch (e: Throwable) {
      Log.w(TAG, "Unable to promote playback service to foreground", e)
      isInForeground = false
      postNotificationSafe(notification)
    }
  }

  private fun postNotificationSafe(notification: Notification) {
    if (!BbNotificationHelper.canPostNotifications(this)) return
    try {
      notificationManager.notify(BbNotificationHelper.MEDIA_NOTIFICATION_ID, notification)
    } catch (e: Throwable) {
      Log.w(TAG, "Failed to update playback notification", e)
    }
  }

  private fun tearDownAndStop() {
    lastSignature = null
    lastMetadataTrackId = null
    cachedArtTrackId = null
    cachedArtBitmap = null
    unregisterNoisyReceiver()
    abandonAudioFocus()
    runCatching { mediaSession.isActive = false }
    if (isInForeground) {
      stopForeground(STOP_FOREGROUND_REMOVE)
      isInForeground = false
    } else {
      notificationManager.cancel(BbNotificationHelper.MEDIA_NOTIFICATION_ID)
    }
    stopSelf()
  }

  private fun registerNoisyReceiver() {
    if (noisyRegistered) return
    ContextCompat.registerReceiver(
      this,
      noisyReceiver,
      IntentFilter(AudioManager.ACTION_AUDIO_BECOMING_NOISY),
      ContextCompat.RECEIVER_NOT_EXPORTED,
    )
    noisyRegistered = true
  }

  private fun unregisterNoisyReceiver() {
    if (!noisyRegistered) return
    runCatching { unregisterReceiver(noisyReceiver) }
    noisyRegistered = false
  }

  @Suppress("DEPRECATION")
  private fun requestAudioFocus() {
    if (hasAudioFocus) return
    val result =
      if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
        val req =
          AudioFocusRequest.Builder(AudioManager.AUDIOFOCUS_GAIN)
            .setAudioAttributes(
              AudioAttributes.Builder()
                .setUsage(AudioAttributes.USAGE_MEDIA)
                .setContentType(AudioAttributes.CONTENT_TYPE_MUSIC)
                .build()
            )
            .setOnAudioFocusChangeListener(audioFocusListener)
            .build()
        focusRequest = req
        audioManager.requestAudioFocus(req)
      } else {
        audioManager.requestAudioFocus(
          audioFocusListener,
          AudioManager.STREAM_MUSIC,
          AudioManager.AUDIOFOCUS_GAIN,
        )
      }
    hasAudioFocus = result == AudioManager.AUDIOFOCUS_REQUEST_GRANTED
  }

  @Suppress("DEPRECATION")
  private fun abandonAudioFocus() {
    if (!hasAudioFocus) return
    if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
      focusRequest?.let { audioManager.abandonAudioFocusRequest(it) }
      focusRequest = null
    } else {
      audioManager.abandonAudioFocus(audioFocusListener)
    }
    hasAudioFocus = false
  }

  companion object {
    private const val TAG = "BbPlaybackService"
    private const val SESSION_TAG = "BbStudiosMediaSession"
    private const val REQUEST_OPEN_APP = 10
    private const val REQUEST_PREV = 11
    private const val REQUEST_PLAY_PAUSE = 12
    private const val REQUEST_NEXT = 13
    private const val REQUEST_STOP = 14

    const val ACTION_SYNC = "com.aistudio.bbstudios.action.SYNC"
    const val ACTION_PLAY = "com.aistudio.bbstudios.action.PLAY"
    const val ACTION_PAUSE = "com.aistudio.bbstudios.action.PAUSE"
    const val ACTION_TOGGLE_PLAY_PAUSE = "com.aistudio.bbstudios.action.TOGGLE_PLAY_PAUSE"
    const val ACTION_NEXT = "com.aistudio.bbstudios.action.NEXT"
    const val ACTION_PREV = "com.aistudio.bbstudios.action.PREV"
    const val ACTION_STOP = "com.aistudio.bbstudios.action.STOP"

    @Volatile
    var isRunning: Boolean = false
      private set

    fun stopIfRunning(context: Context) {
      if (!isRunning) return
      runCatching { context.stopService(Intent(context, BbPlaybackService::class.java)) }
    }
  }
}
