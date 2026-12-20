package com.example.ui.screens

import androidx.activity.compose.BackHandler
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.example.R
import com.example.data.MediaHelper
import com.example.model.AnnouncementItem
import com.example.model.ArtistItem
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.material3.OutlinedTextField
import com.example.model.BbCatalog
import com.example.model.NewAnnouncementDraft
import com.example.model.NewArtistDraft
import com.example.model.NewTrackDraft
import com.example.model.SongSubmission
import com.example.model.SongTrack
import com.example.model.UploadStatus
import com.example.ui.theme.DeepCharcoal
import com.example.ui.theme.ErrorRed
import com.example.ui.theme.InkBlack
import com.example.ui.theme.MutedGreyText
import com.example.ui.theme.PureWhite

@Composable
fun StudioAdminScreen(
  tracks: List<SongTrack>,
  artists: List<ArtistItem>,
  announcements: List<AnnouncementItem>,
  submissions: List<SongSubmission>,
  approvingSubmissionId: String?,
  approvalUploadStatus: UploadStatus,
  trackUploadStatus: UploadStatus,
  artistUploadStatus: UploadStatus,
  isBroadcastingAnnouncement: Boolean,
  isMutating: Boolean,
  hasMiniPlayer: Boolean,
  onBackToHome: () -> Unit,
  onPublishTrack: (NewTrackDraft, onSuccess: () -> Unit, onError: (String) -> Unit) -> Unit,
  onPlayTrack: (SongTrack) -> Unit,
  onDeleteTrack: (String) -> Unit,
  onAddArtist: (NewArtistDraft, onSuccess: () -> Unit, onError: (String) -> Unit) -> Unit,
  onDeleteArtist: (String) -> Unit,
  onBroadcastAnnouncement: (NewAnnouncementDraft, onSuccess: () -> Unit, onError: (String) -> Unit) -> Unit,
  onDeleteAnnouncement: (String) -> Unit,
  onPreviewSubmission: (SongSubmission) -> Unit,
  onApproveSubmission: (SongSubmission) -> Unit,
  onRejectSubmission: (String, String) -> Unit,
  onDeleteSubmission: (SongSubmission) -> Unit,
  modifier: Modifier = Modifier,
) {
  BackHandler(onBack = onBackToHome)

  val context = LocalContext.current
  val mediaHelper = remember(context) { MediaHelper(context.applicationContext) }

  var pendingDeleteTrack by remember { mutableStateOf<SongTrack?>(null) }
  var pendingDeleteArtist by remember { mutableStateOf<ArtistItem?>(null) }
  var pendingDeleteAnnouncement by remember { mutableStateOf<AnnouncementItem?>(null) }
  var pendingRejectSubmission by remember { mutableStateOf<SongSubmission?>(null) }
  var pendingDeleteSubmission by remember { mutableStateOf<SongSubmission?>(null) }

  val canMutate =
    !isMutating &&
      !trackUploadStatus.inProgress &&
      !artistUploadStatus.inProgress &&
      !isBroadcastingAnnouncement &&
      approvingSubmissionId == null

  Box(
    modifier = modifier.fillMaxSize().background(PureWhite),
    contentAlignment = Alignment.TopCenter,
  ) {
    Column(
      modifier =
        Modifier
          .widthIn(max = 680.dp)
          .fillMaxSize()
          .verticalScroll(rememberScrollState())
          .navigationBarsPadding()
          .padding(
            start = 20.dp,
            end = 20.dp,
            top = 24.dp,
            bottom = if (hasMiniPlayer) 112.dp else 40.dp,
          ),
    ) {
      Text(
        text = stringResource(R.string.admin_title),
        color = DeepCharcoal,
        fontSize = 30.sp,
        fontWeight = FontWeight.ExtraBold,
      )
      Spacer(modifier = Modifier.height(4.dp))
      Text(
        text = stringResource(R.string.admin_subtitle),
        color = MutedGreyText,
        fontSize = 15.sp,
      )

      Spacer(modifier = Modifier.height(24.dp))

      AdminSubmissionsSection(
        submissions = submissions,
        approvingSubmissionId = approvingSubmissionId,
        approvalUploadStatus = approvalUploadStatus,
        canMutate = canMutate,
        onPreviewSubmission = onPreviewSubmission,
        onApproveSubmission = onApproveSubmission,
        onRequestRejectSubmission = { pendingRejectSubmission = it },
        onRequestDeleteSubmission = { pendingDeleteSubmission = it },
      )

      Spacer(modifier = Modifier.height(32.dp))

      UploadTrackCard(
        mediaHelper = mediaHelper,
        uploadStatus = trackUploadStatus,
        onPublishTrack = onPublishTrack,
      )

      Spacer(modifier = Modifier.height(32.dp))

      AdminAnnouncementsSection(
        announcements = announcements,
        isBroadcasting = isBroadcastingAnnouncement,
        canDelete = canMutate,
        onBroadcastAnnouncement = onBroadcastAnnouncement,
        onRequestDeleteAnnouncement = { pendingDeleteAnnouncement = it },
      )

      Spacer(modifier = Modifier.height(32.dp))

      Text(
        text = stringResource(R.string.admin_artists_heading),
        color = DeepCharcoal,
        fontSize = 24.sp,
        fontWeight = FontWeight.ExtraBold,
      )

      Spacer(modifier = Modifier.height(16.dp))

      AddArtistCard(
        uploadStatus = artistUploadStatus,
        onAddArtist = onAddArtist,
      )

      Spacer(modifier = Modifier.height(30.dp))

      ArtistProfilesListSection(
        artists = artists,
        enabled = canMutate,
        onRequestDeleteArtist = { pendingDeleteArtist = it },
      )

      Spacer(modifier = Modifier.height(30.dp))

      AllTracksListSection(
        tracks = tracks,
        enabled = canMutate,
        onPlayTrack = onPlayTrack,
        onRequestDeleteTrack = { pendingDeleteTrack = it },
      )
    }
  }

  pendingDeleteTrack?.let { track ->
    AlertDialog(
      onDismissRequest = { pendingDeleteTrack = null },
      containerColor = PureWhite,
      title = {
        Text(
          text = stringResource(R.string.admin_delete_track_title),
          color = DeepCharcoal,
          fontWeight = FontWeight.Bold,
        )
      },
      text = {
        Text(
          text = "\"${track.title}\": ${stringResource(R.string.admin_delete_track_message)}",
          color = MutedGreyText,
          fontSize = 14.sp,
        )
      },
      confirmButton = {
        Button(
          onClick = {
            pendingDeleteTrack = null
            onDeleteTrack(track.id)
          },
          colors = ButtonDefaults.buttonColors(containerColor = ErrorRed, contentColor = PureWhite),
        ) {
          Text(stringResource(R.string.admin_delete_confirm))
        }
      },
      dismissButton = {
        TextButton(onClick = { pendingDeleteTrack = null }) {
          Text(stringResource(R.string.admin_cancel), color = MutedGreyText)
        }
      },
    )
  }

  pendingDeleteArtist?.let { artist ->
    AlertDialog(
      onDismissRequest = { pendingDeleteArtist = null },
      containerColor = PureWhite,
      title = {
        Text(
          text = stringResource(R.string.admin_delete_artist_title),
          color = DeepCharcoal,
          fontWeight = FontWeight.Bold,
        )
      },
      text = {
        Text(
          text = "\"${artist.name}\": ${stringResource(R.string.admin_delete_artist_message)}",
          color = MutedGreyText,
          fontSize = 14.sp,
        )
      },
      confirmButton = {
        Button(
          onClick = {
            pendingDeleteArtist = null
            onDeleteArtist(artist.id)
          },
          colors = ButtonDefaults.buttonColors(containerColor = ErrorRed, contentColor = PureWhite),
        ) {
          Text(stringResource(R.string.admin_delete_confirm))
        }
      },
      dismissButton = {
        TextButton(onClick = { pendingDeleteArtist = null }) {
          Text(stringResource(R.string.admin_cancel), color = MutedGreyText)
        }
      },
    )
  }

  pendingDeleteAnnouncement?.let { announcement ->
    AlertDialog(
      onDismissRequest = { pendingDeleteAnnouncement = null },
      containerColor = PureWhite,
      title = {
        Text(
          text = stringResource(R.string.admin_delete_announcement_title),
          color = DeepCharcoal,
          fontWeight = FontWeight.Bold,
        )
      },
      text = {
        Text(
          text = "\"${announcement.title}\": ${stringResource(R.string.admin_delete_announcement_message)}",
          color = MutedGreyText,
          fontSize = 14.sp,
        )
      },
      confirmButton = {
        Button(
          onClick = {
            pendingDeleteAnnouncement = null
            onDeleteAnnouncement(announcement.id)
          },
          colors = ButtonDefaults.buttonColors(containerColor = ErrorRed, contentColor = PureWhite),
        ) {
          Text(stringResource(R.string.admin_delete_confirm))
        }
      },
      dismissButton = {
        TextButton(onClick = { pendingDeleteAnnouncement = null }) {
          Text(stringResource(R.string.admin_cancel), color = MutedGreyText)
        }
      },
    )
  }

  pendingRejectSubmission?.let { submission ->
    var reason by remember(submission.id) { mutableStateOf("") }
    AlertDialog(
      onDismissRequest = { pendingRejectSubmission = null },
      containerColor = PureWhite,
      title = {
        Text(
          text = stringResource(R.string.admin_reject_dialog_title),
          color = DeepCharcoal,
          fontWeight = FontWeight.Bold,
        )
      },
      text = {
        Column {
          Text(
            text = "\"${submission.title}\" by ${submission.artist}",
            color = MutedGreyText,
            fontSize = 13.sp,
          )
          Spacer(modifier = Modifier.height(12.dp))
          OutlinedTextField(
            value = reason,
            onValueChange = { reason = it.take(BbCatalog.MAX_REVIEW_NOTE_LEN) },
            label = { Text(stringResource(R.string.admin_reject_reason_label)) },
            placeholder = { Text(stringResource(R.string.admin_reject_reason_placeholder)) },
            minLines = 2,
            maxLines = 4,
            modifier = Modifier.fillMaxWidth(),
          )
        }
      },
      confirmButton = {
        Button(
          onClick = {
            pendingRejectSubmission = null
            onRejectSubmission(submission.id, reason)
          },
          colors = ButtonDefaults.buttonColors(containerColor = InkBlack, contentColor = PureWhite),
        ) {
          Text(stringResource(R.string.admin_submission_reject))
        }
      },
      dismissButton = {
        TextButton(onClick = { pendingRejectSubmission = null }) {
          Text(stringResource(R.string.admin_cancel), color = MutedGreyText)
        }
      },
    )
  }

  pendingDeleteSubmission?.let { submission ->
    AlertDialog(
      onDismissRequest = { pendingDeleteSubmission = null },
      containerColor = PureWhite,
      title = {
        Text(
          text = stringResource(R.string.admin_delete_submission_title),
          color = DeepCharcoal,
          fontWeight = FontWeight.Bold,
        )
      },
      text = {
        Text(
          text = "\"${submission.title}\": ${stringResource(R.string.admin_delete_submission_message)}",
          color = MutedGreyText,
          fontSize = 14.sp,
        )
      },
      confirmButton = {
        Button(
          onClick = {
            pendingDeleteSubmission = null
            onDeleteSubmission(submission)
          },
          colors = ButtonDefaults.buttonColors(containerColor = ErrorRed, contentColor = PureWhite),
        ) {
          Text(stringResource(R.string.admin_delete_confirm))
        }
      },
      dismissButton = {
        TextButton(onClick = { pendingDeleteSubmission = null }) {
          Text(stringResource(R.string.admin_cancel), color = MutedGreyText)
        }
      },
    )
  }
}
