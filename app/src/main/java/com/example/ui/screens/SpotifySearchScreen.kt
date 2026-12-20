package com.example.ui.screens

import android.content.Intent
import android.net.Uri
import androidx.activity.compose.BackHandler
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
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
import androidx.compose.foundation.lazy.grid.GridCells
import androidx.compose.foundation.lazy.grid.GridItemSpan
import androidx.compose.foundation.lazy.grid.LazyVerticalGrid
import androidx.compose.foundation.lazy.grid.items
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.OpenInNew
import androidx.compose.material.icons.filled.Search
import androidx.compose.material.icons.outlined.MusicNote
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Icon
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalFocusManager
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewmodel.compose.viewModel
import coil.compose.AsyncImage
import com.example.R
import com.example.spotify.SpotifyTrack
import com.example.ui.SpotifySearchViewModel
import com.example.ui.UiState
import com.example.ui.theme.CardBorder
import com.example.ui.theme.ChipSurface
import com.example.ui.theme.DeepCharcoal
import com.example.ui.theme.ErrorRed
import com.example.ui.theme.InkBlack
import com.example.ui.theme.MutedGreyText
import com.example.ui.theme.PureWhite
import com.example.ui.theme.SubtleGreyText

@Composable
fun SpotifySearchScreen(
  onBackToHome: () -> Unit,
  hasMiniPlayer: Boolean,
  modifier: Modifier = Modifier,
  viewModel: SpotifySearchViewModel = viewModel(),
) {
  BackHandler(onBack = onBackToHome)

  val context = LocalContext.current
  val focusManager = LocalFocusManager.current
  val uiState by viewModel.uiState.collectAsStateWithLifecycle()
  val isMissingCredentials by viewModel.isMissingCredentials.collectAsStateWithLifecycle()
  val query by viewModel.searchQuery.collectAsStateWithLifecycle()

  fun runSearch() {
    focusManager.clearFocus()
    viewModel.search(query)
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
          bottom = if (hasMiniPlayer) 112.dp else 32.dp,
        ),
      horizontalArrangement = Arrangement.spacedBy(14.dp),
      verticalArrangement = Arrangement.spacedBy(18.dp),
    ) {
      item(span = { GridItemSpan(2) }) {
        Column(modifier = Modifier.fillMaxWidth()) {
          Text(
            text = stringResource(R.string.spotify_title),
            color = DeepCharcoal,
            fontSize = 26.sp,
            fontWeight = FontWeight.ExtraBold,
          )
          Spacer(modifier = Modifier.height(4.dp))
          Text(
            text = stringResource(R.string.spotify_subtitle),
            color = MutedGreyText,
            fontSize = 14.sp,
            lineHeight = 20.sp,
          )
          Spacer(modifier = Modifier.height(16.dp))

          SpotifySearchPillField(
            query = query,
            onQueryChange = viewModel::updateQuery,
            onSearch = ::runSearch,
          )
        }
      }

      when (val state = uiState) {
        is UiState.Loading -> {
          item(span = { GridItemSpan(2) }) {
            Box(
              modifier = Modifier.fillMaxWidth().padding(vertical = 48.dp),
              contentAlignment = Alignment.Center,
            ) {
              CircularProgressIndicator(color = InkBlack, strokeWidth = 2.5.dp)
            }
          }
        }
        is UiState.Error -> {
          item(span = { GridItemSpan(2) }) {
            Column(
              modifier = Modifier.fillMaxWidth().padding(vertical = 32.dp, horizontal = 12.dp),
              horizontalAlignment = Alignment.CenterHorizontally,
            ) {
              Text(
                text = state.message,
                color = ErrorRed,
                fontSize = 14.sp,
                textAlign = TextAlign.Center,
              )
              if (isMissingCredentials) {
                Spacer(modifier = Modifier.height(10.dp))
                Text(
                  text = stringResource(R.string.spotify_missing_keys_hint),
                  color = MutedGreyText,
                  fontSize = 13.sp,
                  lineHeight = 19.sp,
                  textAlign = TextAlign.Center,
                )
              }
              Spacer(modifier = Modifier.height(16.dp))
              OutlinedButton(
                onClick = ::runSearch,
                modifier = Modifier.height(48.dp).testTag("spotify_retry_button"),
                shape = RoundedCornerShape(50),
              ) {
                Text(
                  text = stringResource(R.string.spotify_retry),
                  color = InkBlack,
                  fontWeight = FontWeight.SemiBold,
                )
              }
            }
          }
        }
        is UiState.Success -> {
          val tracks = state.data
          if (tracks.isEmpty()) {
            item(span = { GridItemSpan(2) }) {
              Box(
                modifier = Modifier.fillMaxWidth().padding(vertical = 48.dp),
                contentAlignment = Alignment.Center,
              ) {
                Text(
                  text = stringResource(R.string.spotify_empty),
                  color = MutedGreyText,
                  fontSize = 14.sp,
                  textAlign = TextAlign.Center,
                )
              }
            }
          } else {
            items(tracks, key = { it.id }) { track ->
              SpotifyTrackCard(
                track = track,
                onClick = {
                  val candidate = track.externalUrls?.get("spotify")?.trim().orEmpty()
                  val safeUrl =
                    if (candidate.startsWith("https://open.spotify.com/")) {
                      candidate
                    } else {
                      "https://open.spotify.com/track/${Uri.encode(track.id)}"
                    }
                  runCatching {
                    context.startActivity(Intent(Intent.ACTION_VIEW, Uri.parse(safeUrl)))
                  }
                },
              )
            }
          }
        }
      }
    }
  }
}

@Composable
private fun SpotifySearchPillField(
  query: String,
  onQueryChange: (String) -> Unit,
  onSearch: () -> Unit,
) {
  Row(
    modifier =
      Modifier
        .fillMaxWidth()
        .height(52.dp)
        .clip(RoundedCornerShape(50))
        .border(1.dp, CardBorder, RoundedCornerShape(50))
        .background(PureWhite)
        .padding(start = 16.dp, end = 2.dp),
    verticalAlignment = Alignment.CenterVertically,
  ) {
    Icon(
      imageVector = Icons.Default.Search,
      contentDescription = null,
      tint = SubtleGreyText,
      modifier = Modifier.size(20.dp),
    )
    Spacer(modifier = Modifier.width(10.dp))
    Box(modifier = Modifier.weight(1f), contentAlignment = Alignment.CenterStart) {
      if (query.isEmpty()) {
        Text(
          text = stringResource(R.string.spotify_search_placeholder),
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
        keyboardOptions = KeyboardOptions(imeAction = ImeAction.Search),
        keyboardActions = KeyboardActions(onSearch = { onSearch() }),
        modifier = Modifier.fillMaxWidth().testTag("spotify_search_input"),
      )
    }
    Spacer(modifier = Modifier.width(6.dp))
    Button(
      onClick = onSearch,
      enabled = query.isNotBlank(),
      modifier = Modifier.height(48.dp).testTag("spotify_search_button"),
      shape = RoundedCornerShape(50),
      colors = ButtonDefaults.buttonColors(containerColor = InkBlack, contentColor = PureWhite),
      contentPadding = PaddingValues(horizontal = 18.dp),
    ) {
      Text(
        text = stringResource(R.string.spotify_search_button),
        fontSize = 13.sp,
        fontWeight = FontWeight.Bold,
      )
    }
  }
}

@Composable
private fun SpotifyTrackCard(
  track: SpotifyTrack,
  onClick: () -> Unit,
) {
  val imageUrl = track.album?.images?.firstOrNull()?.url.orEmpty()
  val artistNames = track.artists?.joinToString(", ") { it.name }.orEmpty()

  Column(
    modifier =
      Modifier
        .fillMaxWidth()
        .clip(RoundedCornerShape(14.dp))
        .clickable(onClick = onClick)
        .testTag("spotify_track_${track.id}"),
  ) {
    Box(
      modifier =
        Modifier
          .fillMaxWidth()
          .aspectRatio(1f)
          .clip(RoundedCornerShape(14.dp))
          .background(ChipSurface),
      contentAlignment = Alignment.Center,
    ) {
      if (imageUrl.isNotBlank()) {
        AsyncImage(
          model = imageUrl,
          contentDescription = track.name,
          contentScale = ContentScale.Crop,
          modifier = Modifier.fillMaxSize(),
        )
      } else {
        Icon(
          imageVector = Icons.Outlined.MusicNote,
          contentDescription = null,
          tint = MutedGreyText,
          modifier = Modifier.size(36.dp),
        )
      }
      Box(
        modifier =
          Modifier
            .align(Alignment.BottomEnd)
            .padding(8.dp)
            .clip(CircleShape)
            .background(InkBlack.copy(alpha = 0.85f))
            .padding(8.dp),
      ) {
        Icon(
          imageVector = Icons.AutoMirrored.Filled.OpenInNew,
          contentDescription = stringResource(R.string.spotify_open_desc),
          tint = PureWhite,
          modifier = Modifier.size(16.dp),
        )
      }
    }

    Spacer(modifier = Modifier.height(8.dp))

    Text(
      text = track.name,
      color = DeepCharcoal,
      fontSize = 14.sp,
      fontWeight = FontWeight.Bold,
      maxLines = 1,
      overflow = TextOverflow.Ellipsis,
    )
    Text(
      text = artistNames,
      color = MutedGreyText,
      fontSize = 12.sp,
      maxLines = 1,
      overflow = TextOverflow.Ellipsis,
    )
  }
}
