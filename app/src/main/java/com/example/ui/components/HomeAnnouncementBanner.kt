package com.example.ui.components

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.outlined.Campaign
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.minimumInteractiveComponentSize
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.drawWithContent
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.example.R
import com.example.model.AnnouncementItem
import com.example.ui.theme.BodyText
import com.example.ui.theme.CardBorder
import com.example.ui.theme.DeepCharcoal
import com.example.ui.theme.DividerLight
import com.example.ui.theme.InkBlack
import com.example.ui.theme.MutedGreyText
import com.example.ui.theme.PureWhite
import com.example.ui.theme.SoftWhite
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

@Composable
fun HomeAnnouncementBanner(
  allAnnouncements: List<AnnouncementItem>,
  visibleAnnouncements: List<AnnouncementItem>,
  onDismiss: (String) -> Unit,
  modifier: Modifier = Modifier,
) {
  val latest = visibleAnnouncements.firstOrNull() ?: return
  var showAllDialog by remember { mutableStateOf(false) }
  var hasOverflow by remember(latest.id) { mutableStateOf(false) }

  Surface(
    modifier =
      modifier
        .fillMaxWidth()
        .clip(RoundedCornerShape(16.dp))
        .clickable { showAllDialog = true }
        .testTag("home_announcement_banner"),
    shape = RoundedCornerShape(16.dp),
    color = SoftWhite,
    border = BorderStroke(1.dp, CardBorder),
  ) {
    Row(
      modifier =
        Modifier
          .fillMaxWidth()
          .drawWithContent {
            drawContent()
            drawRect(
              color = InkBlack,
              topLeft = Offset.Zero,
              size = Size(4.dp.toPx(), size.height),
            )
          }
          .padding(start = 16.dp, end = 4.dp, top = 12.dp, bottom = 14.dp),
      verticalAlignment = Alignment.Top,
    ) {
      Box(
        modifier =
          Modifier
            .padding(top = 2.dp)
            .size(34.dp)
            .clip(CircleShape)
            .background(InkBlack),
        contentAlignment = Alignment.Center,
      ) {
        Icon(
          imageVector = Icons.Outlined.Campaign,
          contentDescription = null,
          tint = PureWhite,
          modifier = Modifier.size(18.dp),
        )
      }

      Spacer(modifier = Modifier.width(12.dp))

      Column(modifier = Modifier.weight(1f)) {
        Row(
          verticalAlignment = Alignment.CenterVertically,
          horizontalArrangement = Arrangement.spacedBy(8.dp),
        ) {
          Text(
            text = stringResource(R.string.announcement_badge),
            color = InkBlack,
            fontSize = 10.sp,
            fontWeight = FontWeight.Bold,
            letterSpacing = 1.2.sp,
          )
          val dateLabel = formatAnnouncementTimestamp(latest.sortTimestampMillis)
          if (dateLabel.isNotBlank()) {
            Text(
              text = "· $dateLabel",
              color = MutedGreyText,
              fontSize = 11.sp,
              maxLines = 1,
              overflow = TextOverflow.Ellipsis,
            )
          }
        }

        Spacer(modifier = Modifier.height(4.dp))

        Text(
          text = latest.title,
          color = DeepCharcoal,
          fontSize = 15.sp,
          fontWeight = FontWeight.Bold,
          maxLines = 2,
          overflow = TextOverflow.Ellipsis,
        )

        Spacer(modifier = Modifier.height(2.dp))

        Text(
          text = latest.message,
          color = BodyText,
          fontSize = 13.sp,
          lineHeight = 18.sp,
          maxLines = 3,
          overflow = TextOverflow.Ellipsis,
          onTextLayout = { result -> hasOverflow = result.hasVisualOverflow },
        )

        if (allAnnouncements.size > 1 || hasOverflow) {
          Spacer(modifier = Modifier.height(4.dp))
          val linkText =
            if (allAnnouncements.size > 1) "View all (${allAnnouncements.size})" else "Read more"
          Text(
            text = linkText,
            color = InkBlack,
            fontSize = 12.sp,
            fontWeight = FontWeight.SemiBold,
            modifier =
              Modifier
                .minimumInteractiveComponentSize()
                .clickable { showAllDialog = true }
                .padding(vertical = 2.dp)
                .testTag("view_all_announcements_button"),
          )
        }
      }

      IconButton(
        onClick = { onDismiss(latest.id) },
        modifier = Modifier.testTag("dismiss_announcement_button"),
      ) {
        Icon(
          imageVector = Icons.Filled.Close,
          contentDescription = stringResource(R.string.announcement_dismiss_desc),
          tint = MutedGreyText,
          modifier = Modifier.size(18.dp),
        )
      }
    }
  }

  if (showAllDialog) {
    AlertDialog(
      onDismissRequest = { showAllDialog = false },
      containerColor = PureWhite,
      title = {
        Text(
          text = stringResource(R.string.announcement_all_title),
          color = DeepCharcoal,
          fontWeight = FontWeight.Bold,
        )
      },
      text = {
        Column(
          modifier =
            Modifier
              .fillMaxWidth()
              .heightIn(max = 380.dp)
              .verticalScroll(rememberScrollState()),
        ) {
          allAnnouncements.forEachIndexed { index, item ->
            Column(modifier = Modifier.fillMaxWidth().padding(vertical = 10.dp)) {
              Text(
                text = item.title,
                color = DeepCharcoal,
                fontSize = 15.sp,
                fontWeight = FontWeight.Bold,
              )
              val dateLabel = formatAnnouncementTimestamp(item.sortTimestampMillis)
              if (dateLabel.isNotBlank()) {
                Spacer(modifier = Modifier.height(2.dp))
                Text(
                  text = dateLabel,
                  color = MutedGreyText,
                  fontSize = 11.sp,
                )
              }
              Spacer(modifier = Modifier.height(4.dp))
              Text(
                text = item.message,
                color = BodyText,
                fontSize = 13.sp,
                lineHeight = 19.sp,
              )
            }
            if (index < allAnnouncements.lastIndex) {
              HorizontalDivider(color = DividerLight)
            }
          }
        }
      },
      confirmButton = {
        TextButton(onClick = { showAllDialog = false }) {
          Text(
            text = stringResource(R.string.announcement_close),
            color = InkBlack,
            fontWeight = FontWeight.SemiBold,
          )
        }
      },
    )
  }
}

fun formatAnnouncementTimestamp(millis: Long): String {
  if (millis <= 0L) return ""
  return runCatching {
    SimpleDateFormat("MMM d · h:mm a", Locale.getDefault()).format(Date(millis))
  }.getOrDefault("")
}
