package com.example.notifications

import android.content.Context
import android.content.SharedPreferences
import com.example.model.AnnouncementItem
import com.example.model.ArtistItem
import com.example.model.BbCatalog
import com.example.model.SongTrack

/**
 * Computes real-time Firestore snapshot deltas for tracks, artists, and announcements and posts
 * Android notifications via BbNotificationHelper. Persists seen IDs per user so fresh launches do
 * not spam existing content, while returning users still receive catch-up alerts and live changes
 * alert immediately while the app is open or running in the background.
 */
class CatalogUpdateNotifier(
  context: Context,
  userId: String,
  private val notifier: BbNotificationHelper,
) {
  private val prefs: SharedPreferences =
    context.applicationContext.getSharedPreferences(
      "bb_catalog_seen_${userId.take(48)}",
      Context.MODE_PRIVATE,
    )

  private var lastTracks: Map<String, SongTrack>? = null
  private var lastArtistIds: Set<String>? = null
  private var lastAnnouncementIds: Set<String>? = null
  private val notifiedEvents = mutableSetOf<String>()

  fun onTracksSnapshot(rawTracks: List<SongTrack>) {
    val live =
      rawTracks.filter { it.visibility == BbCatalog.VISIBILITY_PUBLIC && it.hasPlayableAudio }
    val currentMap = live.associateBy { it.id }
    val currentIds = currentMap.keys
    val previous = lastTracks

    if (previous == null) {
      if (prefs.getBoolean(KEY_TRACKS_BASELINED, false)) {
        val seen = prefs.getStringSet(KEY_TRACK_IDS, emptySet()).orEmpty()
        val added = live.filter { it.id !in seen }
        dispatchAddedTracks(added)
      }
    } else {
      val added = live.filter { it.id !in previous }
      val removed = previous.values.filter { it.id !in currentMap }
      dispatchAddedTracks(added)
      dispatchRemovedTracks(removed)
    }

    lastTracks = currentMap
    saveBaseline(KEY_TRACKS_BASELINED, KEY_TRACK_IDS, currentIds)
  }

  fun onArtistsSnapshot(rawArtists: List<ArtistItem>) {
    val live = rawArtists.filter { it.visibility == BbCatalog.VISIBILITY_PUBLIC }
    val currentIds = live.map { it.id }.toSet()
    val previous = lastArtistIds

    if (previous == null) {
      if (prefs.getBoolean(KEY_ARTISTS_BASELINED, false)) {
        val seen = prefs.getStringSet(KEY_ARTIST_IDS, emptySet()).orEmpty()
        dispatchAddedArtists(live.filter { it.id !in seen })
      }
    } else {
      dispatchAddedArtists(live.filter { it.id !in previous })
    }

    lastArtistIds = currentIds
    saveBaseline(KEY_ARTISTS_BASELINED, KEY_ARTIST_IDS, currentIds)
  }

  fun onAnnouncementsSnapshot(rawAnnouncements: List<AnnouncementItem>) {
    val live = rawAnnouncements.filter { it.visibility == BbCatalog.VISIBILITY_PUBLIC }
    val currentIds = live.map { it.id }.toSet()
    val previous = lastAnnouncementIds

    if (previous == null) {
      if (prefs.getBoolean(KEY_ANN_BASELINED, false)) {
        val seen = prefs.getStringSet(KEY_ANN_IDS, emptySet()).orEmpty()
        dispatchAddedAnnouncements(live.filter { it.id !in seen })
      }
    } else {
      dispatchAddedAnnouncements(live.filter { it.id !in previous })
    }

    lastAnnouncementIds = currentIds
    saveBaseline(KEY_ANN_BASELINED, KEY_ANN_IDS, currentIds)
  }

  private fun dispatchAddedTracks(added: List<SongTrack>) {
    val fresh = added.filter { notifiedEvents.add("track_add_${it.id}") }
    if (fresh.isEmpty()) return
    if (fresh.size > 2) {
      notifier.notifyMultipleNewTracks(fresh.size)
    } else {
      fresh.forEach { notifier.notifyNewTrack(it) }
    }
  }

  private fun dispatchRemovedTracks(removed: List<SongTrack>) {
    val fresh = removed.filter { notifiedEvents.add("track_del_${it.id}") }
    if (fresh.isEmpty()) return
    if (fresh.size > 2) {
      notifier.postUpdateNotification(
        title = "Catalog updated",
        body = "${fresh.size} tracks were removed from BB Studios.",
        expandable = false,
      )
    } else {
      fresh.forEach { notifier.notifyTrackDeleted(it) }
    }
  }

  private fun dispatchAddedArtists(added: List<ArtistItem>) {
    val fresh = added.filter { notifiedEvents.add("artist_add_${it.id}") }
    if (fresh.isEmpty()) return
    if (fresh.size > 2) {
      notifier.postUpdateNotification(
        title = "New artists on BB Studios",
        body = "${fresh.size} new artist profiles were added.",
        expandable = false,
      )
    } else {
      fresh.forEach { notifier.notifyNewArtist(it) }
    }
  }

  private fun dispatchAddedAnnouncements(added: List<AnnouncementItem>) {
    val fresh = added.filter { notifiedEvents.add("ann_add_${it.id}") }
    if (fresh.isEmpty()) return
    if (fresh.size > 2) {
      notifier.postUpdateNotification(
        title = "New BB Studios announcements",
        body = "${fresh.size} new announcements were posted. Open the app to read them.",
        expandable = false,
      )
    } else {
      fresh.forEach { notifier.notifyAnnouncement(it) }
    }
  }

  private fun saveBaseline(flagKey: String, idsKey: String, ids: Set<String>) {
    prefs
      .edit()
      .putBoolean(flagKey, true)
      .putStringSet(idsKey, HashSet(ids))
      .apply()
  }

  private companion object {
    const val KEY_TRACKS_BASELINED = "has_tracks_baseline"
    const val KEY_TRACK_IDS = "known_track_ids"
    const val KEY_ARTISTS_BASELINED = "has_artists_baseline"
    const val KEY_ARTIST_IDS = "known_artist_ids"
    const val KEY_ANN_BASELINED = "has_announcements_baseline"
    const val KEY_ANN_IDS = "known_announcement_ids"
  }
}
