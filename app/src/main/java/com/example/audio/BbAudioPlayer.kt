package com.example.audio

import android.media.AudioAttributes
import android.media.MediaPlayer
import android.util.Log
import com.example.model.SongTrack
import java.io.File
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.cancel
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.isActive
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

data class PlaybackState(
  val currentTrack: SongTrack? = null,
  val queue: List<SongTrack> = emptyList(),
  val queueIndex: Int = 0,
  val isPlaying: Boolean = false,
  val isBuffering: Boolean = false,
  val bufferingProgress: Float = 0f,
  val positionSeconds: Int = 0,
  val durationSeconds: Int = 0,
  val errorMessage: String? = null,
  val seekRevision: Long = 0L,
)

class BbAudioPlayer(
  private val resolveAudioFile: suspend (SongTrack, (Float) -> Unit) -> Result<File>,
  private val onTrackStarted: (SongTrack) -> Unit = {},
  private val onPlaybackError: (String) -> Unit = {},
) {
  private val scope = CoroutineScope(SupervisorJob() + Dispatchers.Main.immediate)
  private var loadJob: Job? = null
  private var progressJob: Job? = null
  private var mediaPlayer: MediaPlayer? = null
  private var isPrepared: Boolean = false
  @Volatile private var sessionCounter: Long = 0L

  private val _state = MutableStateFlow(PlaybackState())
  val state: StateFlow<PlaybackState> = _state.asStateFlow()

  fun playTrack(track: SongTrack, queue: List<SongTrack>) {
    val effectiveQueue = if (queue.any { it.id == track.id }) queue else listOf(track) + queue
    val index = effectiveQueue.indexOfFirst { it.id == track.id }.coerceAtLeast(0)
    val current = _state.value
    if (current.currentTrack?.id == track.id && (isPrepared || current.isBuffering)) {
      _state.update { it.copy(currentTrack = track, queue = effectiveQueue, queueIndex = index) }
      if (!current.isPlaying && !current.isBuffering) {
        togglePlayPause()
      }
      return
    }
    startPlaybackAt(effectiveQueue, index, startSec = 0)
  }

  fun playAll(tracks: List<SongTrack>) {
    val playable = tracks.filter { it.hasPlayableAudio }
    if (playable.isEmpty()) {
      val msg = "No playable tracks available yet."
      _state.update { it.copy(errorMessage = msg) }
      onPlaybackError(msg)
      return
    }
    startPlaybackAt(playable, index = 0, startSec = 0)
  }

  fun syncCatalog(liveTracks: List<SongTrack>) {
    val current = _state.value
    val active = current.currentTrack ?: return
    if (active.id.startsWith(com.example.model.BbCatalog.SUBMISSION_ID_PREFIX)) {
      return
    }
    val updatedById = liveTracks.associateBy { it.id }
    val freshActive = updatedById[active.id]
    if (freshActive == null) {
      stop()
      return
    }
    val updatedQueue = current.queue.mapNotNull { updatedById[it.id] }.ifEmpty { listOf(freshActive) }
    val updatedIndex = updatedQueue.indexOfFirst { it.id == freshActive.id }.coerceAtLeast(0)
    _state.update {
      it.copy(
        currentTrack = freshActive,
        queue = updatedQueue,
        queueIndex = updatedIndex,
      )
    }
  }

  fun play() {
    val current = _state.value
    if (current.currentTrack == null || current.isPlaying || current.isBuffering) return
    togglePlayPause()
  }

  fun togglePlayPause() {
    val current = _state.value
    val track = current.currentTrack ?: return
    if (current.isBuffering) return
    if (current.isPlaying) {
      pause()
      return
    }
    val mp = mediaPlayer
    if (mp != null && isPrepared) {
      try {
        val durSec = (mp.duration / 1000).coerceAtLeast(current.durationSeconds)
        if (durSec > 0 && current.positionSeconds >= durSec) {
          mp.seekTo(0)
          _state.update { it.copy(positionSeconds = 0) }
        }
        mp.start()
        _state.update { it.copy(isPlaying = true, errorMessage = null, durationSeconds = durSec) }
        startProgressPolling(mp, durSec)
        return
      } catch (e: Throwable) {
        Log.e(TAG, "Failed to resume MediaPlayer", e)
      }
    }
    val safeQueue = current.queue.ifEmpty { listOf(track) }
    val safeIndex = current.queueIndex.coerceIn(0, safeQueue.lastIndex)
    startPlaybackAt(safeQueue, safeIndex, startSec = 0)
  }

  fun seekTo(seconds: Int) {
    val current = _state.value
    if (current.isBuffering || current.durationSeconds <= 0) return
    val clamped = seconds.coerceIn(0, current.durationSeconds)
    val mp = mediaPlayer
    if (mp != null && isPrepared) {
      try {
        mp.seekTo(clamped * 1000)
        _state.update { it.copy(positionSeconds = clamped, seekRevision = it.seekRevision + 1L) }
      } catch (e: Throwable) {
        Log.e(TAG, "Failed to seek MediaPlayer", e)
      }
    }
  }

  fun next() {
    val current = _state.value
    if (current.queue.isEmpty()) return
    val nextIndex = (current.queueIndex + 1) % current.queue.size
    startPlaybackAt(current.queue, nextIndex, startSec = 0)
  }

  fun previous() {
    val current = _state.value
    if (current.queue.isEmpty()) return
    val prevIndex =
      if (current.positionSeconds > 3) current.queueIndex
      else if (current.queueIndex - 1 < 0) current.queue.lastIndex else current.queueIndex - 1
    startPlaybackAt(current.queue, prevIndex, startSec = 0)
  }

  fun pause() {
    progressJob?.cancel()
    progressJob = null
    try {
      val mp = mediaPlayer
      if (mp != null && isPrepared && mp.isPlaying) {
        mp.pause()
      }
    } catch (_: Throwable) {}
    _state.update { it.copy(isPlaying = false) }
  }

  fun stop() {
    sessionCounter++
    loadJob?.cancel()
    loadJob = null
    progressJob?.cancel()
    progressJob = null
    releaseMediaPlayer()
    _state.value = PlaybackState()
  }

  fun release() {
    stop()
    scope.cancel()
  }

  private fun startPlaybackAt(queue: List<SongTrack>, index: Int, startSec: Int) {
    val sessionId = ++sessionCounter
    loadJob?.cancel()
    progressJob?.cancel()
    progressJob = null
    releaseMediaPlayer()

    val safeIndex = index.coerceIn(0, queue.lastIndex)
    val track = queue[safeIndex]

    if (!track.hasPlayableAudio) {
      val msg = "This track has no uploaded audio file. Ask the admin to re-upload it."
      _state.value =
        PlaybackState(
          currentTrack = track,
          queue = queue,
          queueIndex = safeIndex,
          isPlaying = false,
          isBuffering = false,
          durationSeconds = track.durationSeconds,
          errorMessage = msg,
        )
      onPlaybackError(msg)
      return
    }

    _state.value =
      PlaybackState(
        currentTrack = track,
        queue = queue,
        queueIndex = safeIndex,
        isPlaying = false,
        isBuffering = true,
        bufferingProgress = 0f,
        positionSeconds = startSec.coerceAtLeast(0),
        durationSeconds = track.durationSeconds,
        errorMessage = null,
      )

    loadJob =
      scope.launch {
        var preparedPlayer: MediaPlayer? = null
        try {
          val localFile: File? =
            if (track.audioChunkCount > 0) {
              val result =
                resolveAudioFile(track) { progress ->
                  if (sessionId == sessionCounter) {
                    _state.update { it.copy(bufferingProgress = progress.coerceIn(0f, 1f)) }
                  }
                }
              result.getOrElse { throw it }
            } else {
              null
            }

          if (sessionId != sessionCounter) return@launch

          val mp =
            withContext(Dispatchers.IO) {
              MediaPlayer().apply {
                setAudioAttributes(
                  AudioAttributes.Builder()
                    .setUsage(AudioAttributes.USAGE_MEDIA)
                    .setContentType(AudioAttributes.CONTENT_TYPE_MUSIC)
                    .build()
                )
                if (localFile != null) {
                  setDataSource(localFile.absolutePath)
                } else {
                  setDataSource(track.audioUrl)
                }
                prepare()
              }
            }

          if (sessionId != sessionCounter) {
            runCatching { mp.release() }
            return@launch
          }

          preparedPlayer = mp
          mediaPlayer = mp
          isPrepared = true

          val durSec =
            if (mp.duration > 0) (mp.duration / 1000).coerceAtLeast(1)
            else track.durationSeconds.coerceAtLeast(0)
          val clampedStart = startSec.coerceIn(0, durSec)
          if (clampedStart > 0) {
            mp.seekTo(clampedStart * 1000)
          }

          mp.setOnCompletionListener {
            scope.launch {
              if (sessionId != sessionCounter || !_state.value.isPlaying) return@launch
              progressJob?.cancel()
              progressJob = null
              val latest = _state.value
              if (latest.queue.size > 1 && latest.queueIndex < latest.queue.lastIndex) {
                startPlaybackAt(latest.queue, latest.queueIndex + 1, startSec = 0)
              } else {
                runCatching { mp.seekTo(0) }
                _state.update { it.copy(isPlaying = false, positionSeconds = 0) }
              }
            }
          }

          mp.setOnErrorListener { _, what, extra ->
            Log.e(TAG, "MediaPlayer error what=$what extra=$extra for track=${track.id}")
            scope.launch {
              if (sessionId != sessionCounter) return@launch
              progressJob?.cancel()
              progressJob = null
              releaseMediaPlayer()
              val msg = "Could not play this audio file."
              _state.update {
                it.copy(isPlaying = false, isBuffering = false, errorMessage = msg)
              }
              onPlaybackError(msg)
            }
            true
          }

          mp.start()
          _state.update {
            it.copy(
              isPlaying = true,
              isBuffering = false,
              bufferingProgress = 1f,
              positionSeconds = clampedStart,
              durationSeconds = durSec,
              errorMessage = null,
            )
          }
          if (clampedStart == 0) {
            onTrackStarted(track)
          }
          startProgressPolling(mp, durSec)
        } catch (e: CancellationException) {
          if (preparedPlayer != null && preparedPlayer !== mediaPlayer) {
            runCatching { preparedPlayer.release() }
          }
          throw e
        } catch (e: Throwable) {
          Log.e(TAG, "Failed to load/play track=${track.id}", e)
          if (sessionId != sessionCounter) return@launch
          releaseMediaPlayer()
          val msg = e.message?.takeIf { it.isNotBlank() } ?: "Could not play this audio file."
          _state.update {
            it.copy(
              isPlaying = false,
              isBuffering = false,
              errorMessage = msg,
            )
          }
          onPlaybackError(msg)
        }
      }
  }

  private fun startProgressPolling(mp: MediaPlayer, durationSeconds: Int) {
    progressJob?.cancel()
    progressJob =
      scope.launch {
        while (isActive && mediaPlayer === mp && isPrepared) {
          val playing = runCatching { mp.isPlaying }.getOrDefault(false)
          if (!playing) break
          val posSec =
            runCatching { (mp.currentPosition / 1000).coerceAtLeast(0) }.getOrDefault(0)
          val capped = if (durationSeconds > 0) posSec.coerceAtMost(durationSeconds) else posSec
          _state.update { it.copy(positionSeconds = capped) }
          delay(350L)
        }
      }
  }

  private fun releaseMediaPlayer() {
    isPrepared = false
    val mp = mediaPlayer
    mediaPlayer = null
    if (mp != null) {
      runCatching {
        if (mp.isPlaying) mp.stop()
      }
      runCatching { mp.reset() }
      runCatching { mp.release() }
    }
  }

  private companion object {
    const val TAG = "BbAudioPlayer"
  }
}
