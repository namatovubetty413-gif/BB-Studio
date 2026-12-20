package com.example.ui.screens

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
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
import androidx.compose.material.icons.outlined.CheckCircle
import androidx.compose.material.icons.outlined.Close
import androidx.compose.material.icons.outlined.Delete
import androidx.compose.material.icons.outlined.MusicNote
import androidx.compose.material.icons.outlined.PlayArrow
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.OutlinedButton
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
import com.example.data.MediaHelper
import com.example.model.BbCatalog
import com.example.model.SongSubmission
import com.example.model.UploadStatus
import com.example.ui.components.TrackArtwork
import com.example.ui.components.formatAnnouncementTimestamp
import com.example.ui.components.formatTime
import com.example.ui.theme.BodyText
import com.example.ui.theme.CardBorder
import com.example.ui.theme.ChipSurface
import com.example.ui.theme.DeepCharcoal
import com.example.ui.theme.DividerLight
import com.example.ui.theme.ErrorRed
import com.example.ui.theme.InkBlack
import com.example.ui.theme.MutedGreyText
import com.example.ui.theme.PureWhite
import com.example.ui.theme.SoftWhite
import com.example.ui.theme.SubtleGreyText
import com.example.ui.theme.SuccessGreen
import com.example.ui.theme.WarningAmber

@Composable
fun AdminSubmissionsSection(
  submissions: List<SongSubmission>,
  approvingSubmissionId: String?,
  approvalUploadStatus: UploadStatus,
  canMutate: Boolean,
  onPreviewSubmission: (SongSubmission) -> Unit,
  onApproveSubmission: (SongSubmission) -> Unit,
  onRequestRejectSubmission: (SongSubmission) -> Unit,
  onRequestDeleteSubmission: (SongSubmission) -> Unit,
  modifier: Modifier = Modifier,
) {
  val pendingCount = submissions.count { it.status == BbCatalog.SUBMISSION_PENDING }

  Column(modifier = modifier.fillMaxWidth()) {
    Row(
      modifier = Modifier.fillMaxWidth(),
      verticalAlignment = Alignment.CenterVertically,
      horizontalArrangement = Arrangement.SpaceBetween,
    ) {
      Text(
        text = stringResource(R.string.admin_submissions_heading),
        color = DeepCharcoal,
        fontSize = 24.sp,
        fontWeight = FontWeight.ExtraBold,
      )
      if (pendingCount > 0) {
        Box(
          modifier =
            Modifier
              .clip(RoundedCornerShape(50))
              .background(WarningAmber.copy(alpha = 0.16f))
              .padding(horizontal = 10.dp, vertical = 4.dp),
        ) {
          Text(
            text = "$pendingCount pending",
            color = WarningAmber,
            fontSize = 12.sp,
            fontWeight = FontWeight.Bold,
          )
        }
      }
    }

    Spacer(modifier = Modifier.height(14.dp))

    Surface(
      modifier = Modifier.fillMaxWidth(),
      shape = RoundedCornerShape(20.dp),
      color = PureWhite,
      border = BorderStroke(1.dp, CardBorder),
    ) {
      if (submissions.isEmpty()) {
        Row(
          modifier = Modifier.fillMaxWidth().padding(20.dp),
          verticalAlignment = Alignment.CenterVertically,
        ) {
          Icon(
            imageVector = Icons.Outlined.MusicNote,
            contentDescription = null,
            tint = SubtleGreyText,
            modifier = Modifier.size(20.dp),
          )
          Spacer(modifier = Modifier.width(10.dp))
          Text(
            text = stringResource(R.string.admin_submissions_empty),
            color = MutedGreyText,
            fontSize = 14.sp,
          )
        }
      } else {
        Column(modifier = Modifier.fillMaxWidth()) {
          submissions.forEachIndexed { index, sub ->
            val isApprovingThis = approvingSubmissionId == sub.id
            SubmissionReviewRow(
              submission = sub,
              isApproving = isApprovingThis,
              approvalProgress = if (isApprovingThis) approvalUploadStatus else null,
              enabled = canMutate && approvingSubmissionId == null,
              onPreview = { onPreviewSubmission(sub) },
              onApprove = { onApproveSubmission(sub) },
              onReject = { onRequestRejectSubmission(sub) },
              onDelete = { onRequestDeleteSubmission(sub) },
            )
            if (index < submissions.lastIndex) {
              HorizontalDivider(thickness = 1.dp, color = DividerLight)
            }
          }
        }
      }
    }
  }
}

@Composable
private fun SubmissionReviewRow(
  submission: SongSubmission,
  isApproving: Boolean,
  approvalProgress: UploadStatus?,
  enabled: Boolean,
  onPreview: () -> Unit,
  onApprove: () -> Unit,
  onReject: () -> Unit,
  onDelete: () -> Unit,
) {
  val (statusLabel, statusColor) =
    when (submission.status) {
      BbCatalog.SUBMISSION_APPROVED ->
        stringResource(R.string.artist_status_approved) to SuccessGreen
      BbCatalog.SUBMISSION_REJECTED ->
        stringResource(R.string.artist_status_rejected) to ErrorRed
      else -> stringResource(R.string.artist_status_pending) to WarningAmber
    }

  Column(modifier = Modifier.fillMaxWidth().padding(16.dp)) {
    Row(
      modifier = Modifier.fillMaxWidth(),
      verticalAlignment = Alignment.Top,
    ) {
      TrackArtwork(
        track = submission.toPreviewTrack(),
        modifier = Modifier.size(60.dp).clip(RoundedCornerShape(10.dp)),
      )
      Spacer(modifier = Modifier.width(12.dp))
      Column(modifier = Modifier.weight(1f)) {
        Row(
          verticalAlignment = Alignment.CenterVertically,
          horizontalArrangement = Arrangement.spacedBy(8.dp),
        ) {
          Text(
            text = submission.title,
            color = DeepCharcoal,
            fontSize = 15.sp,
            fontWeight = FontWeight.Bold,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
            modifier = Modifier.weight(1f, fill = false),
          )
          if (submission.explicitContent) {
            Box(
              modifier =
                Modifier
                  .clip(RoundedCornerShape(4.dp))
                  .background(InkBlack)
                  .padding(horizontal = 5.dp, vertical = 1.dp),
            ) {
              Text("E", color = PureWhite, fontSize = 10.sp, fontWeight = FontWeight.Bold)
            }
          }
        }
        val artistLine =
          if (submission.featuredArtists.isNotBlank()) {
            "${submission.artist} feat. ${submission.featuredArtists}"
          } else {
            submission.artist
          }
        Text(
          text = artistLine,
          color = BodyText,
          fontSize = 13.sp,
          maxLines = 1,
          overflow = TextOverflow.Ellipsis,
        )
        val audioMeta =
          listOfNotNull(
            submission.category.takeIf { it.isNotBlank() },
            submission.album.takeIf { it.isNotBlank() },
            if (submission.durationSeconds > 0) formatTime(submission.durationSeconds) else null,
            if (submission.audioSizeBytes > 0L) MediaHelper.formatFileSize(submission.audioSizeBytes)
            else null,
          ).joinToString(" · ")
        if (audioMeta.isNotBlank()) {
          Text(
            text = audioMeta,
            color = MutedGreyText,
            fontSize = 12.sp,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
          )
        }
        Spacer(modifier = Modifier.height(6.dp))
        Row(
          verticalAlignment = Alignment.CenterVertically,
          horizontalArrangement = Arrangement.spacedBy(8.dp),
        ) {
          Box(
            modifier =
              Modifier
                .clip(RoundedCornerShape(50))
                .background(statusColor.copy(alpha = 0.14f))
                .padding(horizontal = 9.dp, vertical = 2.dp),
          ) {
            Text(
              text = statusLabel,
              color = statusColor,
              fontSize = 11.sp,
              fontWeight = FontWeight.SemiBold,
            )
          }
          val dateLabel = formatAnnouncementTimestamp(submission.sortTimestampMillis)
          if (dateLabel.isNotBlank()) {
            Text(text = dateLabel, color = SubtleGreyText, fontSize = 11.sp)
          }
        }
      }
      IconButton(
        onClick = onDelete,
        enabled = enabled,
        modifier = Modifier.testTag("delete_submission_${submission.id}"),
      ) {
        Icon(
          imageVector = Icons.Outlined.Delete,
          contentDescription = stringResource(R.string.admin_delete_submission_desc),
          tint = MutedGreyText,
          modifier = Modifier.size(20.dp),
        )
      }
    }

    Spacer(modifier = Modifier.height(10.dp))

    Surface(
      modifier = Modifier.fillMaxWidth(),
      shape = RoundedCornerShape(12.dp),
      color = SoftWhite,
      border = BorderStroke(1.dp, CardBorder),
    ) {
      Column(
        modifier = Modifier.fillMaxWidth().padding(12.dp),
        verticalArrangement = Arrangement.spacedBy(3.dp),
      ) {
        Text(
          text = "Artist contact: ${submission.submitterNetwork} · ${submission.submitterPhone}",
          color = BodyText,
          fontSize = 12.sp,
          fontWeight = FontWeight.Medium,
        )
        if (submission.submitterEmail.isNotBlank()) {
          Text(
            text = "Email: ${submission.submitterEmail}",
            color = MutedGreyText,
            fontSize = 12.sp,
          )
        }
        if (submission.releaseDate.isNotBlank()) {
          Text(
            text = "Release date: ${submission.releaseDate}",
            color = MutedGreyText,
            fontSize = 12.sp,
          )
        }
        if (submission.songwriters.isNotBlank()) {
          Text(
            text = "Credits: ${submission.songwriters}",
            color = MutedGreyText,
            fontSize = 12.sp,
          )
        }
        if (submission.recordLabel.isNotBlank()) {
          Text(
            text = "Label / ©: ${submission.recordLabel}",
            color = MutedGreyText,
            fontSize = 12.sp,
          )
        }
        if (submission.isrcCode.isNotBlank()) {
          Text(
            text = "ISRC: ${submission.isrcCode}",
            color = MutedGreyText,
            fontSize = 12.sp,
          )
        }
        if (submission.description.isNotBlank()) {
          Text(
            text = "Notes: ${submission.description}",
            color = BodyText,
            fontSize = 12.sp,
            lineHeight = 17.sp,
          )
        }
        if (submission.reviewNote.isNotBlank()) {
          Text(
            text = "Review note: ${submission.reviewNote}",
            color = ErrorRed,
            fontSize = 12.sp,
            lineHeight = 17.sp,
          )
        }
      }
    }

    if (isApproving && approvalProgress != null) {
      Spacer(modifier = Modifier.height(10.dp))
      LinearProgressIndicator(
        progress = { approvalProgress.progress.coerceIn(0f, 1f) },
        modifier = Modifier.fillMaxWidth().height(6.dp).clip(RoundedCornerShape(50)),
        color = InkBlack,
        trackColor = CardBorder,
      )
      Spacer(modifier = Modifier.height(4.dp))
      Text(
        text = approvalProgress.label.ifBlank { stringResource(R.string.admin_submission_publishing) },
        color = MutedGreyText,
        fontSize = 12.sp,
      )
    }

    Spacer(modifier = Modifier.height(12.dp))

    Row(
      modifier = Modifier.fillMaxWidth(),
      horizontalArrangement = Arrangement.spacedBy(8.dp),
      verticalAlignment = Alignment.CenterVertically,
    ) {
      OutlinedButton(
        onClick = onPreview,
        enabled = !isApproving,
        modifier = Modifier.height(48.dp).testTag("preview_submission_${submission.id}"),
        shape = RoundedCornerShape(50),
        contentPadding = PaddingValues(horizontal = 14.dp),
        border = BorderStroke(1.dp, CardBorder),
        colors = ButtonDefaults.outlinedButtonColors(contentColor = InkBlack, containerColor = ChipSurface),
      ) {
        Icon(
          imageVector = Icons.Outlined.PlayArrow,
          contentDescription = null,
          modifier = Modifier.size(18.dp),
        )
        Spacer(modifier = Modifier.width(4.dp))
        Text(
          text = stringResource(R.string.admin_submission_preview),
          fontSize = 13.sp,
          fontWeight = FontWeight.SemiBold,
        )
      }

      if (submission.status == BbCatalog.SUBMISSION_PENDING) {
        OutlinedButton(
          onClick = onReject,
          enabled = enabled,
          modifier = Modifier.height(48.dp).testTag("reject_submission_${submission.id}"),
          shape = RoundedCornerShape(50),
          contentPadding = PaddingValues(horizontal = 14.dp),
          border = BorderStroke(1.dp, ErrorRed.copy(alpha = 0.4f)),
          colors = ButtonDefaults.outlinedButtonColors(contentColor = ErrorRed),
        ) {
          Icon(
            imageVector = Icons.Outlined.Close,
            contentDescription = null,
            modifier = Modifier.size(16.dp),
          )
          Spacer(modifier = Modifier.width(4.dp))
          Text(
            text = stringResource(R.string.admin_submission_reject),
            fontSize = 13.sp,
            fontWeight = FontWeight.SemiBold,
          )
        }
      }

      if (submission.status != BbCatalog.SUBMISSION_APPROVED) {
        Button(
          onClick = onApprove,
          enabled = enabled || isApproving,
          modifier =
            Modifier
              .weight(1f)
              .height(48.dp)
              .testTag("approve_submission_${submission.id}"),
          shape = RoundedCornerShape(50),
          contentPadding = PaddingValues(horizontal = 12.dp),
          colors = ButtonDefaults.buttonColors(containerColor = InkBlack, contentColor = PureWhite),
        ) {
          Icon(
            imageVector = Icons.Outlined.CheckCircle,
            contentDescription = null,
            modifier = Modifier.size(16.dp),
          )
          Spacer(modifier = Modifier.width(6.dp))
          Text(
            text =
              stringResource(
                if (isApproving) R.string.admin_submission_publishing
                else R.string.admin_submission_approve
              ),
            fontSize = 12.sp,
            fontWeight = FontWeight.SemiBold,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
          )
        }
      }
    }
  }
}
