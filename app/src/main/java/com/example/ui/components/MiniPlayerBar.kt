package com.example.ui.components

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Pause
import androidx.compose.material.icons.filled.PlayArrow
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.example.R
import com.example.audio.PlaybackState
import com.example.ui.theme.InkBlack
import com.example.ui.theme.PlayerBorderDark
import com.example.ui.theme.PlayerSubtitleDark
import com.example.ui.theme.PureWhite
import java.util.Locale

@Composable
fun MiniPlayerBar(
  playbackState: PlaybackState,
  onTogglePlayPause: () -> Unit,
  onClick: () -> Unit,
  modifier: Modifier = Modifier,
) {
  val track = playbackState.currentTrack ?: return
  Surface(
    modifier = modifier.clip(RoundedCornerShape(16.dp)).clickable(onClick = onClick),
    shape = RoundedCornerShape(16.dp),
    color = InkBlack,
    shadowElevation = 6.dp,
    border = BorderStroke(1.dp, PlayerBorderDark),
  ) {
    Row(
      modifier = Modifier.fillMaxWidth().padding(horizontal = 12.dp, vertical = 10.dp),
      verticalAlignment = Alignment.CenterVertically,
    ) {
      TrackArtwork(
        track = track,
        modifier = Modifier.size(44.dp).clip(RoundedCornerShape(10.dp)),
      )
      Spacer(modifier = Modifier.width(12.dp))
      Column(modifier = Modifier.weight(1f)) {
        Text(
          text = track.title,
          color = PureWhite,
          fontSize = 14.sp,
          fontWeight = FontWeight.Bold,
          maxLines = 1,
          overflow = TextOverflow.Ellipsis,
        )
        val subtitle =
          when {
            playbackState.isBuffering -> {
              val pct = (playbackState.bufferingProgress * 100).toInt().coerceIn(0, 100)
              if (pct > 0) "${track.artist} • Loading $pct%"
              else "${track.artist} • ${stringResource(R.string.player_loading_audio)}"
            }
            playbackState.errorMessage != null -> playbackState.errorMessage
            else ->
              "${track.artist} • ${formatTime(playbackState.positionSeconds)} / ${formatTime(playbackState.durationSeconds)}"
          }
        Text(
          text = subtitle,
          color = PlayerSubtitleDark,
          fontSize = 11.sp,
          maxLines = 1,
          overflow = TextOverflow.Ellipsis,
        )
      }
      if (playbackState.isBuffering) {
        CircularProgressIndicator(
          modifier = Modifier.padding(12.dp).size(22.dp),
          color = PureWhite,
          strokeWidth = 2.dp,
        )
      } else {
        IconButton(
          onClick = onTogglePlayPause,
          modifier = Modifier.testTag("mini_player_play_pause"),
        ) {
          Icon(
            imageVector = if (playbackState.isPlaying) Icons.Filled.Pause else Icons.Filled.PlayArrow,
            contentDescription =
              stringResource(
                if (playbackState.isPlaying) R.string.player_pause else R.string.player_play
              ),
            tint = PureWhite,
          )
        }
      }
    }
  }
}

fun formatTime(seconds: Int): String {
  val safe = seconds.coerceAtLeast(0)
  val m = safe / 60
  val s = safe % 60
  return String.format(Locale.US, "%d:%02d", m, s)
}
