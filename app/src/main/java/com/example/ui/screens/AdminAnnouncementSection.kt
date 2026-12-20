package com.example.ui.screens

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.Campaign
import androidx.compose.material.icons.outlined.Delete
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.example.R
import com.example.model.AnnouncementItem
import com.example.model.BbCatalog
import com.example.model.NewAnnouncementDraft
import com.example.ui.components.formatAnnouncementTimestamp
import com.example.ui.theme.BodyText
import com.example.ui.theme.CardBorder
import com.example.ui.theme.DeepCharcoal
import com.example.ui.theme.DividerLight
import com.example.ui.theme.ErrorRed
import com.example.ui.theme.FieldLabel
import com.example.ui.theme.InkBlack
import com.example.ui.theme.MutedGreyText
import com.example.ui.theme.PureWhite
import com.example.ui.theme.SuccessGreen

@Composable
fun AdminAnnouncementsSection(
  announcements: List<AnnouncementItem>,
  isBroadcasting: Boolean,
  canDelete: Boolean,
  onBroadcastAnnouncement: (NewAnnouncementDraft, onSuccess: () -> Unit, onError: (String) -> Unit) -> Unit,
  onRequestDeleteAnnouncement: (AnnouncementItem) -> Unit,
  modifier: Modifier = Modifier,
) {
  Column(modifier = modifier.fillMaxWidth()) {
    Text(
      text = stringResource(R.string.admin_announcements_heading),
      color = DeepCharcoal,
      fontSize = 24.sp,
      fontWeight = FontWeight.ExtraBold,
    )

    Spacer(modifier = Modifier.height(16.dp))

    BroadcastAnnouncementCard(
      isBroadcasting = isBroadcasting,
      onBroadcastAnnouncement = onBroadcastAnnouncement,
    )

    Spacer(modifier = Modifier.height(24.dp))

    Text(
      text = "Active announcements (${announcements.size})",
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
      if (announcements.isEmpty()) {
        Text(
          text = stringResource(R.string.admin_empty_announcements),
          color = MutedGreyText,
          fontSize = 14.sp,
          modifier = Modifier.fillMaxWidth().padding(20.dp),
        )
      } else {
        Column(modifier = Modifier.fillMaxWidth()) {
          announcements.forEachIndexed { index, item ->
            Row(
              modifier =
                Modifier
                  .fillMaxWidth()
                  .padding(start = 16.dp, end = 6.dp, top = 12.dp, bottom = 12.dp),
              verticalAlignment = Alignment.Top,
            ) {
              Column(modifier = Modifier.weight(1f)) {
                Text(
                  text = item.title,
                  color = DeepCharcoal,
                  fontSize = 15.sp,
                  fontWeight = FontWeight.Bold,
                  maxLines = 2,
                  overflow = TextOverflow.Ellipsis,
                )
                Spacer(modifier = Modifier.height(2.dp))
                Text(
                  text = item.message,
                  color = BodyText,
                  fontSize = 13.sp,
                  lineHeight = 18.sp,
                  maxLines = 3,
                  overflow = TextOverflow.Ellipsis,
                )
                val dateLabel = formatAnnouncementTimestamp(item.sortTimestampMillis)
                if (dateLabel.isNotBlank()) {
                  Spacer(modifier = Modifier.height(4.dp))
                  Text(
                    text = dateLabel,
                    color = MutedGreyText,
                    fontSize = 11.sp,
                  )
                }
              }
              IconButton(
                onClick = { onRequestDeleteAnnouncement(item) },
                enabled = canDelete,
                modifier = Modifier.testTag("delete_announcement_${item.id}"),
              ) {
                Icon(
                  imageVector = Icons.Outlined.Delete,
                  contentDescription = stringResource(R.string.admin_delete_announcement_desc),
                  tint = MutedGreyText,
                  modifier = Modifier.size(20.dp),
                )
              }
            }
            if (index < announcements.lastIndex) {
              HorizontalDivider(thickness = 1.dp, color = DividerLight)
            }
          }
        }
      }
    }
  }
}

@Composable
private fun BroadcastAnnouncementCard(
  isBroadcasting: Boolean,
  onBroadcastAnnouncement: (NewAnnouncementDraft, onSuccess: () -> Unit, onError: (String) -> Unit) -> Unit,
) {
  var title by remember { mutableStateOf("") }
  var message by remember { mutableStateOf("") }
  var formError by remember { mutableStateOf<String?>(null) }
  var formSuccess by remember { mutableStateOf<String?>(null) }

  Surface(
    modifier = Modifier.fillMaxWidth(),
    shape = RoundedCornerShape(20.dp),
    color = PureWhite,
    border = BorderStroke(1.dp, CardBorder),
  ) {
    Column(modifier = Modifier.fillMaxWidth().padding(22.dp)) {
      Text(
        text = stringResource(R.string.admin_broadcast_title),
        color = DeepCharcoal,
        fontSize = 20.sp,
        fontWeight = FontWeight.Bold,
      )
      Spacer(modifier = Modifier.height(4.dp))
      Text(
        text = stringResource(R.string.admin_broadcast_subtitle),
        color = MutedGreyText,
        fontSize = 14.sp,
        lineHeight = 20.sp,
      )

      Spacer(modifier = Modifier.height(18.dp))

      AdminInputField(
        label = stringResource(R.string.admin_announcement_title_label),
        value = title,
        placeholder = stringResource(R.string.admin_announcement_title_placeholder),
        onValueChange = {
          title = it.take(BbCatalog.MAX_ANNOUNCEMENT_TITLE_LEN)
          formError = null
        },
        enabled = !isBroadcasting,
        testTag = "announcement_title_input",
      )

      Spacer(modifier = Modifier.height(14.dp))

      AdminInputField(
        label = stringResource(R.string.admin_announcement_message_label),
        value = message,
        placeholder = stringResource(R.string.admin_announcement_message_placeholder),
        onValueChange = {
          message = it.take(BbCatalog.MAX_ANNOUNCEMENT_MESSAGE_LEN)
          formError = null
        },
        singleLine = false,
        enabled = !isBroadcasting,
        testTag = "announcement_message_input",
      )

      if (formError != null) {
        Spacer(modifier = Modifier.height(10.dp))
        Text(text = formError!!, color = ErrorRed, fontSize = 13.sp)
      }
      if (formSuccess != null) {
        Spacer(modifier = Modifier.height(10.dp))
        Text(text = formSuccess!!, color = SuccessGreen, fontSize = 13.sp)
      }

      Spacer(modifier = Modifier.height(20.dp))

      Button(
        onClick = {
          val cleanTitle = title.trim()
          val cleanMessage = message.trim()
          when {
            cleanTitle.isBlank() -> {
              formError = "Please enter an announcement title."
              return@Button
            }
            cleanMessage.isBlank() -> {
              formError = "Please enter an announcement message."
              return@Button
            }
          }
          formError = null
          formSuccess = null
          onBroadcastAnnouncement(
            NewAnnouncementDraft(title = cleanTitle, message = cleanMessage),
            {
              formSuccess = "Announcement broadcast to all listeners."
              formError = null
              title = ""
              message = ""
            },
            { err -> formError = err },
          )
        },
        enabled = !isBroadcasting,
        modifier = Modifier.height(48.dp).testTag("broadcast_announcement_button"),
        shape = RoundedCornerShape(50),
        contentPadding = PaddingValues(horizontal = 24.dp, vertical = 12.dp),
        colors =
          ButtonDefaults.buttonColors(
            containerColor = InkBlack,
            contentColor = PureWhite,
          ),
      ) {
        if (isBroadcasting) {
          CircularProgressIndicator(
            modifier = Modifier.size(16.dp),
            color = PureWhite,
            strokeWidth = 2.dp,
          )
        } else {
          Icon(
            imageVector = Icons.Outlined.Campaign,
            contentDescription = null,
            modifier = Modifier.size(18.dp),
          )
        }
        Spacer(modifier = Modifier.width(8.dp))
        Text(
          text =
            stringResource(
              if (isBroadcasting) R.string.admin_broadcasting
              else R.string.admin_broadcast_button
            ),
          fontSize = 14.sp,
          fontWeight = FontWeight.SemiBold,
        )
      }
    }
  }
}
