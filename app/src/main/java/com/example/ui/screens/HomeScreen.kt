package com.example.ui.screens

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.grid.GridCells
import androidx.compose.foundation.lazy.grid.GridItemSpan
import androidx.compose.foundation.lazy.grid.LazyVerticalGrid
import androidx.compose.foundation.lazy.grid.items
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.Favorite
import androidx.compose.material.icons.filled.GraphicEq
import androidx.compose.material.icons.filled.Pause
import androidx.compose.material.icons.filled.PlayArrow
import androidx.compose.material.icons.outlined.MusicNote
import androidx.compose.material.icons.rounded.Search
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Text
import androidx.compose.material3.minimumInteractiveComponentSize
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.example.R
import com.example.audio.PlaybackState
import com.example.model.AnnouncementItem
import com.example.model.ArtistItem
import com.example.model.SongTrack
import com.example.model.TrackState
import com.example.ui.HomeFilterState
import com.example.ui.UiState
import com.example.ui.components.ArtistAvatar
import com.example.ui.components.HomeAnnouncementBanner
import com.example.ui.components.TrackArtwork
import com.example.ui.theme.CardBorder
import com.example.ui.theme.ChipSurface
import com.example.ui.theme.ChipText
import com.example.ui.theme.DeepCharcoal
import com.example.ui.theme.ErrorRed
import com.example.ui.theme.HeroGradientBottom
import com.example.ui.theme.HeroGradientMid
import com.example.ui.theme.HeroGradientTop
import com.example.ui.theme.InkBlack
import com.example.ui.theme.LikedRed
import com.example.ui.theme.MutedGreyText
import com.example.ui.theme.PureWhite
import com.example.ui.theme.SubtleGreyText
import java.util.Locale

@OptIn(ExperimentalLayoutApi::class)
@Composable
fun HomeScreen(
  tracksState: UiState<List<SongTrack>>,
  allHomeTracks: List<SongTrack>,
  tracks: List<SongTrack>,
  artists: List<ArtistItem>,
  announcements: List<AnnouncementItem>,
  dismissedAnnouncementIds: Set<String>,
  categories: List<String>,
  filterState: HomeFilterState,
  playbackState: PlaybackState,
  trackStates: Map<String, TrackState>,
  onSearchQueryChange: (String) -> Unit,
  onSelectCategory: (String) -> Unit,
  onSelectArtist: (ArtistItem) -> Unit,
  onDismissAnnouncement: (String) -> Unit,
  onPlayAll: () -> Unit,
  onRetry: () -> Unit,
  onTrackClick: (SongTrack) -> Unit,
  onToggleLike: (String) -> Unit,
  modifier: Modifier = Modifier,
) {
  val featuredTrack =
    remember(allHomeTracks) {
      allHomeTracks.firstOrNull { it.artworkData.isNotBlank() || it.artworkUrl.isNotBlank() }
    }
  val visibleAnnouncements =
    remember(announcements, dismissedAnnouncementIds) {
      announcements.filter { it.id !in dismissedAnnouncementIds }
    }

  Box(
    modifier = modifier.fillMaxSize().background(PureWhite),
    contentAlignment = Alignment.TopCenter,
  ) {
    LazyVerticalGrid(
      columns = GridCells.Fixed(2),
      modifier = Modifier.widthIn(max = 720.dp).fillMaxSize(),
      contentPadding =
        PaddingValues(
          start = 16.dp,
          end = 16.dp,
          top = 16.dp,
          bottom = if (playbackState.currentTrack != null) 112.dp else 32.dp,
        ),
      horizontalArrangement = Arrangement.spacedBy(14.dp),
      verticalArrangement = Arrangement.spacedBy(18.dp),
    ) {
      item(span = { GridItemSpan(2) }) {
        HeroBannerCard(
          featuredTrack = featuredTrack,
          canPlayAll = tracks.isNotEmpty(),
          onPlayAll = onPlayAll,
        )
      }

      if (visibleAnnouncements.isNotEmpty()) {
        item(span = { GridItemSpan(2) }) {
          HomeAnnouncementBanner(
            allAnnouncements = announcements,
            visibleAnnouncements = visibleAnnouncements,
            onDismiss = onDismissAnnouncement,
          )
        }
      }

      item(span = { GridItemSpan(2) }) {
        SearchPillField(
          query = filterState.searchQuery,
          onQueryChange = onSearchQueryChange,
        )
      }

      if (categories.size > 1) {
        item(span = { GridItemSpan(2) }) {
          FlowRow(
            horizontalArrangement = Arrangement.spacedBy(8.dp),
            verticalArrangement = Arrangement.spacedBy(4.dp),
          ) {
            categories.forEach { category ->
              val selected = filterState.selectedCategory.equals(category, ignoreCase = true)
              Box(
                modifier =
                  Modifier
                    .minimumInteractiveComponentSize()
                    .clip(RoundedCornerShape(50))
                    .background(if (selected) InkBlack else ChipSurface)
                    .clickable { onSelectCategory(category) }
                    .padding(horizontal = 18.dp, vertical = 10.dp)
                    .testTag("category_chip_${category.lowercase(Locale.US)}"),
                contentAlignment = Alignment.Center,
              ) {
                Text(
                  text = category,
                  color = if (selected) PureWhite else ChipText,
                  fontSize = 13.sp,
                  fontWeight = if (selected) FontWeight.SemiBold else FontWeight.Medium,
                )
              }
            }
          }
        }
      }

      when {
        tracksState is UiState.Loading -> {
          item(span = { GridItemSpan(2) }) {
            Box(
              modifier = Modifier.fillMaxWidth().padding(vertical = 48.dp),
              contentAlignment = Alignment.Center,
            ) {
              CircularProgressIndicator(color = InkBlack, strokeWidth = 2.5.dp)
            }
          }
        }
        tracksState is UiState.Error -> {
          item(span = { GridItemSpan(2) }) {
            Column(
              modifier = Modifier.fillMaxWidth().padding(vertical = 36.dp),
              horizontalAlignment = Alignment.CenterHorizontally,
            ) {
              Text(
                text = tracksState.message,
                color = ErrorRed,
                fontSize = 14.sp,
                textAlign = TextAlign.Center,
              )
              Spacer(modifier = Modifier.height(12.dp))
              OutlinedButton(
                onClick = onRetry,
                modifier = Modifier.testTag("retry_catalog_button"),
              ) {
                Text(text = "Retry", color = InkBlack)
              }
            }
          }
        }
        allHomeTracks.isEmpty() -> {
          item(span = { GridItemSpan(2) }) {
            Column(
              modifier = Modifier.fillMaxWidth().padding(vertical = 40.dp),
              horizontalAlignment = Alignment.CenterHorizontally,
            ) {
              Box(
                modifier = Modifier.size(56.dp).clip(CircleShape).background(ChipSurface),
                contentAlignment = Alignment.Center,
              ) {
                Icon(
                  imageVector = Icons.Outlined.MusicNote,
                  contentDescription = null,
                  tint = MutedGreyText,
                  modifier = Modifier.size(26.dp),
                )
              }
              Spacer(modifier = Modifier.height(12.dp))
              Text(
                text = stringResource(R.string.empty_catalog_title),
                color = DeepCharcoal,
                fontSize = 16.sp,
                fontWeight = FontWeight.SemiBold,
              )
              Spacer(modifier = Modifier.height(4.dp))
              Text(
                text = stringResource(R.string.empty_catalog_subtitle),
                color = MutedGreyText,
                fontSize = 13.sp,
                textAlign = TextAlign.Center,
              )
            }
          }
        }
        tracks.isEmpty() -> {
          item(span = { GridItemSpan(2) }) {
            Column(
              modifier = Modifier.fillMaxWidth().padding(vertical = 32.dp),
              horizontalAlignment = Alignment.CenterHorizontally,
            ) {
              Text(
                text = stringResource(R.string.empty_filter_title),
                color = DeepCharcoal,
                fontSize = 16.sp,
                fontWeight = FontWeight.SemiBold,
              )
              Spacer(modifier = Modifier.height(6.dp))
              Text(
                text = stringResource(R.string.empty_filter_subtitle),
                color = MutedGreyText,
                fontSize = 13.sp,
              )
            }
          }
        }
        else -> {
          items(tracks, key = { it.id }) { track ->
            val isCurrent = playbackState.currentTrack?.id == track.id
            val isPlaying = isCurrent && playbackState.isPlaying
            val isLiked = trackStates[track.id]?.liked == true
            TrackGridCard(
              track = track,
              isCurrent = isCurrent,
              isPlaying = isPlaying,
              isLiked = isLiked,
              onClick = { onTrackClick(track) },
              onToggleLike = { onToggleLike(track.id) },
            )
          }
        }
      }

      if (artists.isNotEmpty()) {
        item(span = { GridItemSpan(2) }) {
          Column(modifier = Modifier.fillMaxWidth().padding(top = 8.dp)) {
            Text(
              text = stringResource(R.string.section_artists),
              color = DeepCharcoal,
              fontSize = 20.sp,
              fontWeight = FontWeight.Bold,
            )
            Spacer(modifier = Modifier.height(14.dp))
            LazyRow(horizontalArrangement = Arrangement.spacedBy(18.dp)) {
              items(artists, key = { it.id }) { artist ->
                val isSelected = filterState.selectedArtist.equals(artist.name, ignoreCase = true)
                ArtistAvatarCard(
                  artist = artist,
                  isSelected = isSelected,
                  onClick = { onSelectArtist(artist) },
                )
              }
            }
          }
        }
      }
    }
  }
}

@Composable
private fun HeroBannerCard(
  featuredTrack: SongTrack?,
  canPlayAll: Boolean,
  onPlayAll: () -> Unit,
) {
  Box(
    modifier =
      Modifier
        .fillMaxWidth()
        .height(296.dp)
        .clip(RoundedCornerShape(22.dp))
        .background(
          Brush.linearGradient(
            colors = listOf(HeroGradientTop, HeroGradientMid, HeroGradientBottom)
          )
        ),
  ) {
    if (featuredTrack != null) {
      TrackArtwork(
        track = featuredTrack,
        modifier = Modifier.fillMaxSize(),
      )
      Box(
        modifier =
          Modifier
            .fillMaxSize()
            .background(
              Brush.verticalGradient(
                colors =
                  listOf(
                    HeroGradientTop.copy(alpha = 0.62f),
                    HeroGradientMid.copy(alpha = 0.78f),
                    HeroGradientBottom.copy(alpha = 0.90f),
                  )
              )
            ),
      )
    }

    Column(
      modifier = Modifier.fillMaxSize().padding(24.dp),
      verticalArrangement = Arrangement.Center,
    ) {
      Text(
        text = stringResource(R.string.hero_welcome),
        color = PureWhite.copy(alpha = 0.85f),
        fontSize = 11.sp,
        fontWeight = FontWeight.Medium,
        letterSpacing = 1.6.sp,
      )
      Spacer(modifier = Modifier.height(6.dp))
      Text(
        text = stringResource(R.string.brand_name_upper),
        color = PureWhite,
        fontSize = 34.sp,
        fontWeight = FontWeight.ExtraBold,
        lineHeight = 38.sp,
      )
      Spacer(modifier = Modifier.height(4.dp))
      Text(
        text = stringResource(R.string.hero_tagline),
        color = PureWhite.copy(alpha = 0.85f),
        fontSize = 12.sp,
        fontWeight = FontWeight.Medium,
        letterSpacing = 1.8.sp,
      )
      Spacer(modifier = Modifier.height(14.dp))
      Text(
        text = stringResource(R.string.hero_subtitle),
        color = PureWhite.copy(alpha = 0.92f),
        fontSize = 14.sp,
        lineHeight = 20.sp,
      )
      Spacer(modifier = Modifier.height(22.dp))
      Button(
        onClick = onPlayAll,
        enabled = canPlayAll,
        modifier = Modifier.height(48.dp).testTag("hero_play_all_button"),
        shape = RoundedCornerShape(50),
        colors =
          ButtonDefaults.buttonColors(
            containerColor = PureWhite,
            contentColor = InkBlack,
            disabledContainerColor = PureWhite.copy(alpha = 0.35f),
            disabledContentColor = InkBlack.copy(alpha = 0.6f),
          ),
        contentPadding = PaddingValues(horizontal = 24.dp, vertical = 12.dp),
      ) {
        Icon(
          imageVector = Icons.Filled.PlayArrow,
          contentDescription = null,
          modifier = Modifier.size(18.dp),
        )
        Spacer(modifier = Modifier.width(8.dp))
        Text(
          text = stringResource(R.string.hero_play_all),
          fontSize = 15.sp,
          fontWeight = FontWeight.Bold,
        )
      }
    }
  }
}

@Composable
private fun SearchPillField(
  query: String,
  onQueryChange: (String) -> Unit,
) {
  Row(
    modifier =
      Modifier
        .fillMaxWidth()
        .height(48.dp)
        .clip(RoundedCornerShape(50))
        .border(1.dp, CardBorder, RoundedCornerShape(50))
        .background(PureWhite)
        .padding(start = 16.dp, end = if (query.isNotEmpty()) 2.dp else 16.dp),
    verticalAlignment = Alignment.CenterVertically,
  ) {
    Icon(
      imageVector = Icons.Rounded.Search,
      contentDescription = stringResource(R.string.search_content_desc),
      tint = SubtleGreyText,
      modifier = Modifier.size(20.dp),
    )
    Spacer(modifier = Modifier.width(10.dp))
    Box(modifier = Modifier.weight(1f), contentAlignment = Alignment.CenterStart) {
      if (query.isEmpty()) {
        Text(
          text = stringResource(R.string.search_placeholder),
          color = SubtleGreyText,
          fontSize = 14.sp,
        )
      }
      BasicTextField(
        value = query,
        onValueChange = onQueryChange,
        singleLine = true,
        textStyle = TextStyle(color = DeepCharcoal, fontSize = 14.sp),
        cursorBrush = SolidColor(InkBlack),
        modifier = Modifier.fillMaxWidth().testTag("search_tracks_input"),
      )
    }
    if (query.isNotEmpty()) {
      IconButton(
        onClick = { onQueryChange("") },
        modifier = Modifier.testTag("clear_search_button"),
      ) {
        Icon(
          imageVector = Icons.Filled.Close,
          contentDescription = stringResource(R.string.clear_search_content_desc),
          tint = MutedGreyText,
          modifier = Modifier.size(18.dp),
        )
      }
    }
  }
}

@Composable
private fun TrackGridCard(
  track: SongTrack,
  isCurrent: Boolean,
  isPlaying: Boolean,
  isLiked: Boolean,
  onClick: () -> Unit,
  onToggleLike: () -> Unit,
) {
  Column(
    modifier =
      Modifier
        .fillMaxWidth()
        .clip(RoundedCornerShape(14.dp))
        .clickable(onClick = onClick)
        .testTag("track_card_${track.id}"),
  ) {
    Box(
      modifier =
        Modifier
          .fillMaxWidth()
          .aspectRatio(1f)
          .clip(RoundedCornerShape(14.dp)),
    ) {
      TrackArtwork(track = track, modifier = Modifier.fillMaxSize())

      if (isCurrent) {
        Box(
          modifier =
            Modifier
              .align(Alignment.BottomEnd)
              .padding(8.dp)
              .clip(RoundedCornerShape(50))
              .background(InkBlack.copy(alpha = 0.85f))
              .padding(horizontal = 8.dp, vertical = 4.dp),
        ) {
          Icon(
            imageVector = if (isPlaying) Icons.Filled.GraphicEq else Icons.Filled.Pause,
            contentDescription =
              stringResource(if (isPlaying) R.string.player_playing else R.string.player_paused),
            tint = PureWhite,
            modifier = Modifier.size(16.dp),
          )
        }
      }

      if (isLiked) {
        IconButton(
          onClick = onToggleLike,
          modifier = Modifier.align(Alignment.TopEnd).testTag("track_like_${track.id}"),
        ) {
          Box(
            modifier =
              Modifier
                .clip(CircleShape)
                .background(InkBlack.copy(alpha = 0.65f))
                .padding(6.dp),
          ) {
            Icon(
              imageVector = Icons.Filled.Favorite,
              contentDescription = stringResource(R.string.player_liked),
              tint = LikedRed,
              modifier = Modifier.size(14.dp),
            )
          }
        }
      }
    }

    Spacer(modifier = Modifier.height(8.dp))

    Text(
      text = track.title,
      color = DeepCharcoal,
      fontSize = 14.sp,
      fontWeight = FontWeight.Bold,
      maxLines = 1,
      overflow = TextOverflow.Ellipsis,
    )
    Text(
      text = track.artist,
      color = MutedGreyText,
      fontSize = 12.sp,
      fontWeight = FontWeight.Normal,
      maxLines = 1,
      overflow = TextOverflow.Ellipsis,
    )
  }
}

@Composable
private fun ArtistAvatarCard(
  artist: ArtistItem,
  isSelected: Boolean,
  onClick: () -> Unit,
) {
  Column(
    horizontalAlignment = Alignment.CenterHorizontally,
    modifier =
      Modifier
        .width(128.dp)
        .clip(RoundedCornerShape(16.dp))
        .clickable(onClick = onClick)
        .padding(vertical = 4.dp)
        .testTag("artist_card_${artist.id}"),
  ) {
    Box(
      modifier =
        Modifier
          .size(116.dp)
          .clip(CircleShape)
          .then(
            if (isSelected) Modifier.border(3.dp, InkBlack, CircleShape)
            else Modifier
          ),
    ) {
      ArtistAvatar(artist = artist, modifier = Modifier.fillMaxSize())
    }
    Spacer(modifier = Modifier.height(10.dp))
    Text(
      text = artist.name,
      color = DeepCharcoal,
      fontSize = 14.sp,
      fontWeight = FontWeight.SemiBold,
      textAlign = TextAlign.Center,
      maxLines = 1,
      overflow = TextOverflow.Ellipsis,
    )
    if (artist.genre.isNotBlank()) {
      Text(
        text = artist.genre,
        color = MutedGreyText,
        fontSize = 12.sp,
        fontWeight = FontWeight.Normal,
        textAlign = TextAlign.Center,
        maxLines = 1,
        overflow = TextOverflow.Ellipsis,
      )
    }
  }
}
