package com.example.ui.components

import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.AutoAwesome
import androidx.compose.material.icons.outlined.Home
import androidx.compose.material.icons.outlined.LibraryMusic
import androidx.compose.material.icons.outlined.MicExternalOn
import androidx.compose.material.icons.outlined.Person
import androidx.compose.material.icons.outlined.Upload
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.Text
import androidx.compose.material3.minimumInteractiveComponentSize
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.example.R
import com.example.ui.AppDestination
import com.example.ui.theme.ChipSurface
import com.example.ui.theme.ChipText
import com.example.ui.theme.DividerLight
import com.example.ui.theme.InkBlack
import com.example.ui.theme.MutedGreyText
import com.example.ui.theme.PureWhite

@Composable
fun BbStudiosTopBar(
  activeDestination: AppDestination,
  isAdmin: Boolean,
  onHomeClick: () -> Unit,
  onAdminClick: () -> Unit,
  onAiClick: () -> Unit,
  onSpotifyClick: () -> Unit,
  onArtistClick: () -> Unit,
  onAccountClick: () -> Unit,
  modifier: Modifier = Modifier,
) {
  Column(
    modifier = modifier.fillMaxWidth().background(PureWhite).statusBarsPadding(),
  ) {
    Row(
      modifier = Modifier.fillMaxWidth().height(58.dp).padding(horizontal = 16.dp),
      verticalAlignment = Alignment.CenterVertically,
      horizontalArrangement = Arrangement.SpaceBetween,
    ) {
      Row(
        verticalAlignment = Alignment.CenterVertically,
        modifier =
          Modifier
            .clip(RoundedCornerShape(10.dp))
            .clickable(onClick = onHomeClick)
            .padding(end = 8.dp),
      ) {
        BbStudiosLogoMark(modifier = Modifier.size(36.dp))
        Spacer(modifier = Modifier.width(10.dp))
        Column {
          Text(
            text = stringResource(R.string.brand_name_upper),
            color = InkBlack,
            fontSize = 15.sp,
            fontWeight = FontWeight.ExtraBold,
            lineHeight = 18.sp,
          )
          Text(
            text = stringResource(R.string.brand_tagline_upper),
            color = MutedGreyText,
            fontSize = 10.sp,
            fontWeight = FontWeight.Normal,
            letterSpacing = 1.8.sp,
            lineHeight = 12.sp,
          )
        }
      }

      val accountActive = activeDestination == AppDestination.ACCOUNT
      IconButton(
        onClick = onAccountClick,
        modifier =
          Modifier
            .clip(RoundedCornerShape(20.dp))
            .background(if (accountActive) InkBlack else ChipSurface)
            .testTag("nav_account_button"),
      ) {
        Icon(
          imageVector = Icons.Outlined.Person,
          contentDescription = stringResource(R.string.nav_account),
          tint = if (accountActive) PureWhite else InkBlack,
          modifier = Modifier.size(20.dp),
        )
      }
    }

    Row(
      modifier =
        Modifier
          .fillMaxWidth()
          .horizontalScroll(rememberScrollState())
          .padding(horizontal = 16.dp, vertical = 4.dp),
      horizontalArrangement = Arrangement.spacedBy(8.dp),
      verticalAlignment = Alignment.CenterVertically,
    ) {
      TopNavPill(
        label = stringResource(R.string.nav_home),
        icon = Icons.Outlined.Home,
        selected = activeDestination == AppDestination.HOME,
        onClick = onHomeClick,
        tag = "nav_home_button",
      )
      TopNavPill(
        label = stringResource(R.string.nav_spotify),
        icon = Icons.Outlined.LibraryMusic,
        selected = activeDestination == AppDestination.SPOTIFY,
        onClick = onSpotifyClick,
        tag = "nav_spotify_button",
      )
      TopNavPill(
        label = stringResource(R.string.nav_ai_studio),
        icon = Icons.Outlined.AutoAwesome,
        selected = activeDestination == AppDestination.AI_STUDIO,
        onClick = onAiClick,
        tag = "nav_ai_button",
      )
      TopNavPill(
        label = stringResource(R.string.nav_artist),
        icon = Icons.Outlined.MicExternalOn,
        selected = activeDestination == AppDestination.ARTIST_PORTAL,
        onClick = onArtistClick,
        tag = "nav_artist_button",
      )
      if (isAdmin) {
        TopNavPill(
          label = stringResource(R.string.nav_admin_short),
          icon = Icons.Outlined.Upload,
          selected = activeDestination == AppDestination.ADMIN,
          onClick = onAdminClick,
          tag = "nav_admin_button",
        )
      }
    }

    HorizontalDivider(thickness = 1.dp, color = DividerLight)
  }
}

@Composable
private fun TopNavPill(
  label: String,
  icon: ImageVector,
  selected: Boolean,
  onClick: () -> Unit,
  tag: String,
) {
  Row(
    modifier =
      Modifier
        .minimumInteractiveComponentSize()
        .clip(RoundedCornerShape(50))
        .background(if (selected) InkBlack else ChipSurface)
        .clickable(onClick = onClick)
        .padding(horizontal = 14.dp, vertical = 8.dp)
        .testTag(tag),
    verticalAlignment = Alignment.CenterVertically,
  ) {
    Icon(
      imageVector = icon,
      contentDescription = null,
      tint = if (selected) PureWhite else ChipText,
      modifier = Modifier.size(16.dp),
    )
    Spacer(modifier = Modifier.width(6.dp))
    Text(
      text = label,
      color = if (selected) PureWhite else ChipText,
      fontSize = 13.sp,
      fontWeight = if (selected) FontWeight.SemiBold else FontWeight.Medium,
      maxLines = 1,
    )
  }
}
