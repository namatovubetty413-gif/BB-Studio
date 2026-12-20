package com.example.ui.components

import android.util.Base64
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.MusicNote
import androidx.compose.material.icons.outlined.Person
import androidx.compose.material3.Icon
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import coil.compose.AsyncImage
import coil.request.ImageRequest
import com.example.model.ArtistItem
import com.example.model.SongTrack
import com.example.ui.theme.CardBorder
import com.example.ui.theme.ChipSurface
import com.example.ui.theme.DeepCharcoal
import com.example.ui.theme.InkBlack
import com.example.ui.theme.MutedGreyText
import com.example.ui.theme.PlayerBorderDark
import com.example.ui.theme.PlayerSubtitleDark
import com.example.ui.theme.PlayerSurfaceDark
import com.example.ui.theme.PureWhite

@Composable
fun BbStudiosLogoMark(modifier: Modifier = Modifier) {
  Box(
    modifier = modifier.background(InkBlack, RoundedCornerShape(50)),
    contentAlignment = Alignment.Center,
  ) {
    Canvas(modifier = Modifier.fillMaxSize().padding(6.dp)) {
      val radius = size.minDimension / 2f
      val center = Offset(size.width / 2f, size.height / 2f)
      drawCircle(
        color = PureWhite,
        radius = radius * 0.92f,
        center = center,
        style = Stroke(width = 2.dp.toPx()),
      )
      drawArc(
        color = PureWhite,
        startAngle = 210f,
        sweepAngle = 70f,
        useCenter = false,
        style = Stroke(width = 1.8.dp.toPx(), cap = StrokeCap.Round),
        topLeft = Offset(center.x - radius * 0.62f, center.y - radius * 0.62f),
        size = Size(radius * 1.24f, radius * 1.24f),
      )
      drawArc(
        color = PureWhite,
        startAngle = 30f,
        sweepAngle = 70f,
        useCenter = false,
        style = Stroke(width = 1.8.dp.toPx(), cap = StrokeCap.Round),
        topLeft = Offset(center.x - radius * 0.62f, center.y - radius * 0.62f),
        size = Size(radius * 1.24f, radius * 1.24f),
      )
      drawCircle(
        color = PureWhite,
        radius = radius * 0.24f,
        center = center,
        style = Stroke(width = 2.dp.toPx()),
      )
      drawCircle(
        color = PureWhite,
        radius = radius * 0.08f,
        center = center,
      )
    }
  }
}

@Composable
fun TrackArtwork(
  track: SongTrack,
  modifier: Modifier = Modifier,
) {
  val cacheKey =
    remember(track.id, track.artworkData.length, track.artworkData.hashCode()) {
      "track_${track.id}_${track.artworkData.length}_${track.artworkData.hashCode()}"
    }
  EncodedMediaImage(
    base64Data = track.artworkData,
    imageUrl = track.artworkUrl,
    cacheKey = cacheKey,
    contentDescription = "${track.title} by ${track.artist}",
    modifier = modifier,
    placeholder = {
      Box(
        modifier =
          modifier.background(
            Brush.linearGradient(colors = listOf(PlayerBorderDark, PlayerSurfaceDark))
          ),
        contentAlignment = Alignment.Center,
      ) {
        Icon(
          imageVector = Icons.Outlined.MusicNote,
          contentDescription = null,
          tint = PlayerSubtitleDark,
          modifier = Modifier.size(32.dp),
        )
      }
    },
  )
}

@Composable
fun ArtistAvatar(
  artist: ArtistItem,
  modifier: Modifier = Modifier,
  compact: Boolean = false,
) {
  val cacheKey =
    remember(artist.id, artist.avatarData.length, artist.avatarData.hashCode()) {
      "artist_${artist.id}_${artist.avatarData.length}_${artist.avatarData.hashCode()}"
    }
  EncodedMediaImage(
    base64Data = artist.avatarData,
    imageUrl = artist.avatarUrl,
    cacheKey = cacheKey,
    contentDescription = artist.name,
    modifier = modifier,
    placeholder = {
      Box(
        modifier =
          modifier.background(
            Brush.linearGradient(colors = listOf(ChipSurface, CardBorder))
          ),
        contentAlignment = Alignment.Center,
      ) {
        val initial = artist.name.trim().firstOrNull()?.uppercaseChar()
        if (initial != null) {
          Text(
            text = initial.toString(),
            color = DeepCharcoal,
            fontSize = if (compact) 18.sp else 36.sp,
            fontWeight = FontWeight.Bold,
          )
        } else {
          Icon(
            imageVector = Icons.Outlined.Person,
            contentDescription = null,
            tint = MutedGreyText,
            modifier = Modifier.size(if (compact) 22.dp else 40.dp),
          )
        }
      }
    },
  )
}

@Composable
private fun EncodedMediaImage(
  base64Data: String,
  imageUrl: String,
  cacheKey: String,
  contentDescription: String,
  modifier: Modifier,
  placeholder: @Composable () -> Unit,
) {
  val context = LocalContext.current
  val decodedBytes =
    remember(cacheKey) {
      if (base64Data.isBlank()) null
      else runCatching { Base64.decode(base64Data, Base64.DEFAULT) }.getOrNull()
    }

  when {
    decodedBytes != null && decodedBytes.isNotEmpty() -> {
      val request =
        remember(cacheKey, context) {
          ImageRequest.Builder(context)
            .data(decodedBytes)
            .memoryCacheKey(cacheKey)
            .crossfade(true)
            .build()
        }
      AsyncImage(
        model = request,
        contentDescription = contentDescription,
        modifier = modifier,
        contentScale = ContentScale.Crop,
      )
    }
    imageUrl.isNotBlank() -> {
      AsyncImage(
        model = imageUrl,
        contentDescription = contentDescription,
        modifier = modifier,
        contentScale = ContentScale.Crop,
      )
    }
    else -> placeholder()
  }
}
