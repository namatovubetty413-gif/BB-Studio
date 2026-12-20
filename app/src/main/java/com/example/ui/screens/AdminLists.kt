package com.example.ui.screens

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.Delete
import androidx.compose.material3.HorizontalDivider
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
import com.example.model.ArtistItem
import com.example.model.SongTrack
import com.example.ui.components.ArtistAvatar
import com.example.ui.components.TrackArtwork
import com.example.ui.theme.CardBorder
import com.example.ui.theme.DeepCharcoal
import com.example.ui.theme.DividerLight
import com.example.ui.theme.FieldLabel
import com.example.ui.theme.MutedGreyText
import com.example.ui.theme.PureWhite
import com.example.ui.theme.WarningAmber

@Composable
fun ArtistProfilesListSection(
  artists: List<ArtistItem>,
  enabled: Boolean,
  onRequestDeleteArtist: (ArtistItem) -> Unit,
  modifier: Modifier = Modifier,
) {
  Column(modifier = modifier.fillMaxWidth()) {
    Text(
      text = "Artist profiles (${artists.size})",
      color = FieldLabel,
      fontSize = 18.sp,
      fontWeight = FontWeight.SemiBold,
    )
    Spacer(modifier = Modifier.height(12.dp))
    Surface(
      modifier = Modifier.fillMaxWidth(),
      shape = RoundedCornerShape(18.dp),
      color = PureWhite,
      border = BorderStroke(1.dp, CardBorder),
    ) {
      if (artists.isEmpty()) {
        Text(
          text = stringResource(R.string.admin_empty_artists),
          color = MutedGreyText,
          fontSize = 14.sp,
          modifier = Modifier.fillMaxWidth().padding(20.dp),
        )
      } else {
        Column(modifier = Modifier.fillMaxWidth()) {
          artists.forEachIndexed { index, artist ->
            Row(
              modifier =
                Modifier
                  .fillMaxWidth()
                  .padding(start = 16.dp, end = 6.dp, top = 12.dp, bottom = 12.dp),
              verticalAlignment = Alignment.CenterVertically,
            ) {
              ArtistAvatar(
                artist = artist,
                compact = true,
                modifier = Modifier.size(48.dp).clip(CircleShape),
              )
              Spacer(modifier = Modifier.width(14.dp))
              Column(modifier = Modifier.weight(1f)) {
                Text(
                  text = artist.name,
                  color = DeepCharcoal,
                  fontSize = 15.sp,
                  fontWeight = FontWeight.Bold,
                  maxLines = 1,
                  overflow = TextOverflow.Ellipsis,
                )
                if (artist.genre.isNotBlank()) {
                  Spacer(modifier = Modifier.height(2.dp))
                  Text(
                    text = artist.genre,
                    color = MutedGreyText,
                    fontSize = 12.sp,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                  )
                }
              }
              IconButton(
                onClick = { onRequestDeleteArtist(artist) },
                enabled = enabled,
                modifier = Modifier.testTag("delete_artist_${artist.id}"),
              ) {
                Icon(
                  imageVector = Icons.Outlined.Delete,
                  contentDescription = stringResource(R.string.admin_delete_artist_desc),
                  tint = MutedGreyText,
                  modifier = Modifier.size(20.dp),
                )
              }
            }
            if (index < artists.lastIndex) {
              HorizontalDivider(thickness = 1.dp, color = DividerLight)
            }
          }
        }
      }
    }
  }
}

@Composable
fun AllTracksListSection(
  tracks: List<SongTrack>,
  enabled: Boolean,
  onPlayTrack: (SongTrack) -> Unit,
  onRequestDeleteTrack: (SongTrack) -> Unit,
  modifier: Modifier = Modifier,
) {
  Column(modifier = modifier.fillMaxWidth()) {
    Text(
      text = "All tracks (${tracks.size})",
      color = DeepCharcoal,
      fontSize = 20.sp,
      fontWeight = FontWeight.Bold,
    )
    Spacer(modifier = Modifier.height(12.dp))
    Surface(
      modifier = Modifier.fillMaxWidth(),
      shape = RoundedCornerShape(18.dp),
      color = PureWhite,
      border = BorderStroke(1.dp, CardBorder),
    ) {
      if (tracks.isEmpty()) {
        Text(
          text = stringResource(R.string.admin_empty_tracks),
          color = MutedGreyText,
          fontSize = 14.sp,
          modifier = Modifier.fillMaxWidth().padding(20.dp),
        )
      } else {
        Column(modifier = Modifier.fillMaxWidth()) {
          tracks.forEachIndexed { index, track ->
            Row(
              modifier =
                Modifier
                  .fillMaxWidth()
                  .clickable(enabled = track.hasPlayableAudio) { onPlayTrack(track) }
                  .padding(start = 16.dp, end = 6.dp, top = 12.dp, bottom = 12.dp)
                  .testTag("admin_track_row_${track.id}"),
              verticalAlignment = Alignment.CenterVertically,
            ) {
              TrackArtwork(
                track = track,
                modifier = Modifier.size(52.dp).clip(RoundedCornerShape(8.dp)),
              )
              Spacer(modifier = Modifier.width(14.dp))
              Column(modifier = Modifier.weight(1f)) {
                Text(
                  text = track.title,
                  color = DeepCharcoal,
                  fontSize = 14.sp,
                  fontWeight = FontWeight.Bold,
                  maxLines = 1,
                  overflow = TextOverflow.Ellipsis,
                )
                Spacer(modifier = Modifier.height(2.dp))
                Text(
                  text = "${track.artist} · ${track.category} · ${track.plays} plays",
                  color = MutedGreyText,
                  fontSize = 12.sp,
                  maxLines = 1,
                  overflow = TextOverflow.Ellipsis,
                )
                if (!track.hasPlayableAudio) {
                  Spacer(modifier = Modifier.height(2.dp))
                  Text(
                    text = stringResource(R.string.admin_legacy_no_audio),
                    color = WarningAmber,
                    fontSize = 11.sp,
                    fontWeight = FontWeight.Medium,
                  )
                }
              }
              IconButton(
                onClick = { onRequestDeleteTrack(track) },
                enabled = enabled,
                modifier = Modifier.testTag("delete_track_${track.id}"),
              ) {
                Icon(
                  imageVector = Icons.Outlined.Delete,
                  contentDescription = stringResource(R.string.admin_delete_track_desc),
                  tint = MutedGreyText,
                  modifier = Modifier.size(20.dp),
                )
              }
            }
            if (index < tracks.lastIndex) {
              HorizontalDivider(thickness = 1.dp, color = DividerLight)
            }
          }
        }
      }
    }
  }
}
