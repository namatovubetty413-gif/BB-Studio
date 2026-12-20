package com.example.notifications

import android.Manifest
import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.os.Build
import android.util.Log
import androidx.core.app.NotificationCompat
import androidx.core.app.NotificationManagerCompat
import androidx.core.content.ContextCompat
import com.example.MainActivity
import com.example.R
import com.example.model.AnnouncementItem
import com.example.model.ArtistItem
import com.example.model.SongTrack
import java.util.concurrent.atomic.AtomicInteger

class BbNotificationHelper(context: Context) {
  private val appContext = context.applicationContext
  private val notificationIdSeq = AtomicInteger(2000)

  init {
    ensureChannels(appContext)
  }

  fun notifyNewTrack(track: SongTrack) {
    val prefix = appContext.getString(R.string.notif_new_song_prefix)
    val subtitle =
      buildString {
        append(track.artist)
        if (track.category.isNotBlank()) {
          append(" · ")
          append(track.category)
        }
      }
    postUpdateNotification(
      title = "$prefix: ${track.title}",
      body = subtitle,
      expandable = false,
    )
  }

  fun notifyMultipleNewTracks(count: Int) {
    postUpdateNotification(
      title = appContext.getString(R.string.app_name),
      body = "$count new songs were published on BB Studios.",
      expandable = false,
    )
  }

  fun notifyTrackDeleted(track: SongTrack) {
    postUpdateNotification(
      title = appContext.getString(R.string.notif_track_removed_title),
      body = "${track.title} by ${track.artist} was removed from BB Studios.",
      expandable = false,
    )
  }

  fun notifyNewArtist(artist: ArtistItem) {
    val prefix = appContext.getString(R.string.notif_new_artist_prefix)
    val body =
      artist.genre.ifBlank { appContext.getString(R.string.notif_new_artist_default_body) }
    postUpdateNotification(
      title = "$prefix: ${artist.name}",
      body = body,
      expandable = false,
    )
  }

  fun notifyAnnouncement(announcement: AnnouncementItem) {
    postUpdateNotification(
      title = announcement.title,
      body = announcement.message,
      expandable = true,
    )
  }

  fun postUpdateNotification(title: String, body: String, expandable: Boolean) {
    if (!canPostNotifications(appContext)) return
    ensureChannels(appContext)
    val builder =
      NotificationCompat.Builder(appContext, CHANNEL_UPDATES)
        .setSmallIcon(R.drawable.ic_stat_bb_studios)
        .setContentTitle(title)
        .setContentText(body)
        .setContentIntent(createOpenAppPendingIntent(appContext, REQUEST_OPEN_FROM_UPDATE))
        .setAutoCancel(true)
        .setPriority(NotificationCompat.PRIORITY_DEFAULT)
        .setCategory(NotificationCompat.CATEGORY_SOCIAL)
        .setVisibility(NotificationCompat.VISIBILITY_PUBLIC)

    if (expandable) {
      builder.setStyle(NotificationCompat.BigTextStyle().bigText(body))
    }

    try {
      NotificationManagerCompat.from(appContext)
        .notify(notificationIdSeq.getAndIncrement(), builder.build())
    } catch (e: SecurityException) {
      Log.w(TAG, "Notification permission missing when posting update", e)
    } catch (e: Throwable) {
      Log.w(TAG, "Failed to post update notification", e)
    }
  }

  companion object {
    private const val TAG = "BbNotifications"
    const val CHANNEL_PLAYBACK = "bb_studios_playback"
    const val CHANNEL_UPDATES = "bb_studios_updates"
    const val MEDIA_NOTIFICATION_ID = 1001
    private const val REQUEST_OPEN_FROM_UPDATE = 101

    fun canPostNotifications(context: Context): Boolean {
      return if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
        ContextCompat.checkSelfPermission(context, Manifest.permission.POST_NOTIFICATIONS) ==
          PackageManager.PERMISSION_GRANTED
      } else {
        NotificationManagerCompat.from(context).areNotificationsEnabled()
      }
    }

    fun ensureChannels(context: Context) {
      if (Build.VERSION.SDK_INT < Build.VERSION_CODES.O) return
      val manager = context.getSystemService(NotificationManager::class.java) ?: return

      val playbackChannel =
        NotificationChannel(
            CHANNEL_PLAYBACK,
            context.getString(R.string.notif_channel_playback_name),
            NotificationManager.IMPORTANCE_LOW,
          )
          .apply {
            description = context.getString(R.string.notif_channel_playback_desc)
            setShowBadge(false)
            setSound(null, null)
            enableVibration(false)
            lockscreenVisibility = android.app.Notification.VISIBILITY_PUBLIC
          }

      val updatesChannel =
        NotificationChannel(
            CHANNEL_UPDATES,
            context.getString(R.string.notif_channel_updates_name),
            NotificationManager.IMPORTANCE_DEFAULT,
          )
          .apply {
            description = context.getString(R.string.notif_channel_updates_desc)
            setShowBadge(true)
            lockscreenVisibility = android.app.Notification.VISIBILITY_PUBLIC
          }

      manager.createNotificationChannel(playbackChannel)
      manager.createNotificationChannel(updatesChannel)
    }

    fun createOpenAppPendingIntent(context: Context, requestCode: Int): PendingIntent {
      val intent =
        Intent(context, MainActivity::class.java).apply {
          flags = Intent.FLAG_ACTIVITY_SINGLE_TOP or Intent.FLAG_ACTIVITY_CLEAR_TOP
        }
      return PendingIntent.getActivity(
        context,
        requestCode,
        intent,
        PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE,
      )
    }
  }
}
