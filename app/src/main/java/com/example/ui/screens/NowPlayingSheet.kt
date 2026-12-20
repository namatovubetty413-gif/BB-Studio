package com.example.ui.screens

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Favorite
import androidx.compose.material.icons.filled.FavoriteBorder
import androidx.compose.material.icons.filled.Pause
import androidx.compose.material.icons.filled.PlayArrow
import androidx.compose.material.icons.filled.SkipNext
import androidx.compose.material.icons.filled.SkipPrevious
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.Slider
import androidx.compose.material3.SliderDefaults
import androidx.compose.material3.Text
import androidx.compose.material3.rememberModalBottomSheetState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.example.R
import com.example.audio.PlaybackState
import com.example.ui.components.TrackArtwork
import com.example.ui.components.formatTime
import com.example.ui.theme.CardBorder
import com.example.ui.theme.DeepCharcoal
import com.example.ui.theme.ErrorRed
import com.example.ui.theme.InkBlack
import com.example.ui.theme.LikedRed
import com.example.ui.theme.MutedGreyText
import com.example.ui.theme.PureWhite

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun NowPlayingSheet(
  playbackState: PlaybackState,
  isLiked: Boolean,
  playCount: Long,
  onDismiss: () -> Unit,
  onTogglePlayPause: () -> Unit,
  onSeek: (Int) -> Unit,
  onNext: () -> Unit,
  onPrevious: () -> Unit,
  onToggleLike: () -> Unit,
) {
  val track = playbackState.currentTrack ?: return
  val sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true)
  var dragPosition by remember(track.id) { mutableStateOf<Float?>(null) }

  ModalBottomSheet(
    onDismissRequest = onDismiss,
    sheetState = sheetState,
    containerColor = PureWhite,
  ) {
    Column(
      modifier =
        Modifier
          .widthIn(max = 520.dp)
          .fillMaxWidth()
          .navigationBarsPadding()
          .padding(horizontal = 24.dp, vertical = 12.dp),
      horizontalAlignment = Alignment.CenterHorizontally,
    ) {
      TrackArtwork(
        track = track,
        modifier =
          Modifier
            .fillMaxWidth(0.78f)
            .aspectRatio(1f)
            .clip(RoundedCornerShape(18.dp)),
      )

      Spacer(modifier = Modifier.height(22.dp))

      Row(
        modifier = Modifier.fillMaxWidth(),
        horizontalArrangement = Arrangement.SpaceBetween,
        verticalAlignment = Alignment.CenterVertically,
      ) {
        Column(modifier = Modifier.weight(1f)) {
          Text(
            text = track.title,
            color = DeepCharcoal,
            fontSize = 22.sp,
            fontWeight = FontWeight.ExtraBold,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
          )
          val artistLine =
            if (track.featuredArtists.isNotBlank()) {
              "${track.artist} ft. ${track.featuredArtists}"
            } else {
              track.artist
            }
          Text(
            text = "$artistLine • ${track.category} • $playCount plays",
            color = MutedGreyText,
            fontSize = 13.sp,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
          )
        }
        IconButton(
          onClick = onToggleLike,
          modifier = Modifier.testTag("now_playing_like_button"),
        ) {
          Icon(
            imageVector = if (isLiked) Icons.Filled.Favorite else Icons.Filled.FavoriteBorder,
            contentDescription = stringResource(R.string.player_favorite),
            tint = if (isLiked) LikedRed else MutedGreyText,
          )
        }
      }

      if (playbackState.isBuffering) {
        Spacer(modifier = Modifier.height(10.dp))
        val pct = (playbackState.bufferingProgress * 100).toInt().coerceIn(0, 100)
        Text(
          text =
            if (pct > 0) "Loading audio… $pct%"
            else stringResource(R.string.player_loading_audio),
          color = MutedGreyText,
          fontSize = 12.sp,
        )
      } else if (playbackState.errorMessage != null) {
        Spacer(modifier = Modifier.height(10.dp))
        Text(
          text = playbackState.errorMessage,
          color = ErrorRed,
          fontSize = 12.sp,
          textAlign = TextAlign.Center,
        )
      }

      Spacer(modifier = Modifier.height(8.dp))

      val duration = playbackState.durationSeconds.coerceAtLeast(0)
      val sliderMax = duration.coerceAtLeast(1).toFloat()
      val displayedPos = (dragPosition ?: playbackState.positionSeconds.toFloat()).coerceIn(0f, sliderMax)

      Slider(
        value = displayedPos,
        onValueChange = { dragPosition = it },
        onValueChangeFinished = {
          dragPosition?.let { onSeek(it.toInt()) }
          dragPosition = null
        },
        enabled = !playbackState.isBuffering && duration > 0,
        valueRange = 0f..sliderMax,
        colors =
          SliderDefaults.colors(
            thumbColor = InkBlack,
            activeTrackColor = InkBlack,
            inactiveTrackColor = CardBorder,
          ),
      )

      Row(
        modifier = Modifier.fillMaxWidth(),
        horizontalArrangement = Arrangement.SpaceBetween,
      ) {
        Text(
          text = formatTime(displayedPos.toInt()),
          color = MutedGreyText,
          fontSize = 12.sp,
        )
        Text(
          text = formatTime(duration),
          color = MutedGreyText,
          fontSize = 12.sp,
        )
      }

      Spacer(modifier = Modifier.height(12.dp))

      Row(
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(24.dp),
      ) {
        IconButton(
          onClick = onPrevious,
          modifier = Modifier.size(48.dp).testTag("now_playing_previous"),
        ) {
          Icon(
            imageVector = Icons.Filled.SkipPrevious,
            contentDescription = stringResource(R.string.player_previous),
            tint = DeepCharcoal,
            modifier = Modifier.size(32.dp),
          )
        }
        IconButton(
          onClick = onTogglePlayPause,
          enabled = !playbackState.isBuffering,
          modifier =
            Modifier
              .size(64.dp)
              .clip(CircleShape)
              .background(InkBlack)
              .testTag("now_playing_play_pause"),
        ) {
          if (playbackState.isBuffering) {
            CircularProgressIndicator(
              modifier = Modifier.size(26.dp),
              color = PureWhite,
              strokeWidth = 2.5.dp,
            )
          } else {
            Icon(
              imageVector = if (playbackState.isPlaying) Icons.Filled.Pause else Icons.Filled.PlayArrow,
              contentDescription =
                stringResource(
                  if (playbackState.isPlaying) R.string.player_pause else R.string.player_play
                ),
              tint = PureWhite,
              modifier = Modifier.size(32.dp),
            )
          }
        }
        IconButton(
          onClick = onNext,
          modifier = Modifier.size(48.dp).testTag("now_playing_next"),
        ) {
          Icon(
            imageVector = Icons.Filled.SkipNext,
            contentDescription = stringResource(R.string.player_next),
            tint = DeepCharcoal,
            modifier = Modifier.size(32.dp),
          )
        }
      }

      Spacer(modifier = Modifier.height(16.dp))
    }
  }
}
