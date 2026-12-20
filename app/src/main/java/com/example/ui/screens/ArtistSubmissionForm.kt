package com.example.ui.screens

import android.net.Uri
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.PickVisualMediaRequest
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.outlined.CheckCircle
import androidx.compose.material.icons.outlined.KeyboardArrowDown
import androidx.compose.material.icons.outlined.MusicNote
import androidx.compose.material.icons.automirrored.outlined.Send
import androidx.compose.material.icons.outlined.Upload
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.DatePicker
import androidx.compose.material3.DatePickerDialog
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.Surface
import androidx.compose.material3.Switch
import androidx.compose.material3.SwitchDefaults
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.rememberDatePickerState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import coil.compose.AsyncImage
import com.example.R
import com.example.data.MediaHelper
import com.example.model.ArtistSubscription
import com.example.model.BbCatalog
import com.example.model.NewSubmissionDraft
import com.example.model.UploadStatus
import com.example.ui.components.formatTime
import com.example.ui.theme.CardBorder
import com.example.ui.theme.DeepCharcoal
import com.example.ui.theme.DropzoneBorder
import com.example.ui.theme.DropzoneSurface
import com.example.ui.theme.ErrorRed
import com.example.ui.theme.FieldLabel
import com.example.ui.theme.InkBlack
import com.example.ui.theme.InputBorder
import com.example.ui.theme.MutedGreyText
import com.example.ui.theme.PureWhite
import com.example.ui.theme.SoftWhite
import com.example.ui.theme.SubtleGreyText
import com.example.ui.theme.SuccessGreen
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale
import java.util.TimeZone
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun ArtistSubmissionFormCard(
  mediaHelper: MediaHelper,
  subscription: ArtistSubscription,
  uploadStatus: UploadStatus,
  onSubmitSong: (NewSubmissionDraft, onSuccess: () -> Unit, onError: (String) -> Unit) -> Unit,
  modifier: Modifier = Modifier,
) {
  val scope = rememberCoroutineScope()

  var title by remember { mutableStateOf("") }
  var artist by remember(subscription.artistName) { mutableStateOf(subscription.artistName) }
  var featured by remember { mutableStateOf("") }
  var genre by remember { mutableStateOf("") }
  var album by remember { mutableStateOf("") }
  var releaseDate by remember { mutableStateOf("") }
  var songwriters by remember { mutableStateOf("") }
  var recordLabel by remember { mutableStateOf("") }
  var isrcCode by remember { mutableStateOf("") }
  var explicitContent by remember { mutableStateOf(false) }
  var notes by remember { mutableStateOf("") }
  var artworkUri by remember { mutableStateOf<String?>(null) }
  var audioUri by remember { mutableStateOf<String?>(null) }
  var audioLabel by remember { mutableStateOf<String?>(null) }
  var audioMeta by remember { mutableStateOf<String?>(null) }
  var formError by remember { mutableStateOf<String?>(null) }
  var formSuccess by remember { mutableStateOf<String?>(null) }
  var showDatePicker by remember { mutableStateOf(false) }

  val imagePicker =
    rememberLauncherForActivityResult(ActivityResultContracts.PickVisualMedia()) { uri ->
      if (uri != null) {
        artworkUri = uri.toString()
        formError = null
      }
    }

  val audioPicker =
    rememberLauncherForActivityResult(ActivityResultContracts.OpenDocument()) { uri ->
      if (uri != null) {
        audioUri = uri.toString()
        audioLabel = "Reading file…"
        audioMeta = null
        formError = null
        formSuccess = null
        scope.launch {
          val (info, durationSec) =
            withContext(Dispatchers.IO) {
              val fileInfo = mediaHelper.queryFileInfo(uri, "song.mp3", "audio/mpeg")
              val dur = mediaHelper.extractAudioDurationSeconds(uri)
              fileInfo to dur
            }
          audioLabel = info.displayName
          val sizeText = MediaHelper.formatFileSize(info.sizeBytes)
          val durText = if (durationSec > 0) formatTime(durationSec) else ""
          audioMeta = listOf(sizeText, durText).filter { it.isNotBlank() }.joinToString(" · ")
          if (info.sizeBytes > BbCatalog.MAX_AUDIO_BYTES) {
            formError = "Audio file is $sizeText. Maximum allowed size is 20 MB."
          }
        }
      }
    }

  Surface(
    modifier = modifier.fillMaxWidth(),
    shape = RoundedCornerShape(20.dp),
    color = PureWhite,
    border = BorderStroke(1.dp, CardBorder),
  ) {
    Column(modifier = Modifier.fillMaxWidth().padding(22.dp)) {
      Text(
        text = stringResource(R.string.artist_submit_heading),
        color = DeepCharcoal,
        fontSize = 20.sp,
        fontWeight = FontWeight.Bold,
      )
      Spacer(modifier = Modifier.height(4.dp))
      Text(
        text = stringResource(R.string.artist_submit_subtitle),
        color = MutedGreyText,
        fontSize = 14.sp,
        lineHeight = 20.sp,
      )

      Spacer(modifier = Modifier.height(20.dp))

      Text(
        text = stringResource(R.string.admin_artwork_label),
        color = FieldLabel,
        fontSize = 13.sp,
        fontWeight = FontWeight.SemiBold,
      )
      Spacer(modifier = Modifier.height(8.dp))

      Box(
        modifier =
          Modifier
            .fillMaxWidth()
            .height(210.dp)
            .clip(RoundedCornerShape(14.dp))
            .background(DropzoneSurface)
            .dashedRoundedBorder(color = DropzoneBorder, strokeWidth = 1.6.dp, cornerRadius = 14.dp)
            .clickable(enabled = !uploadStatus.inProgress) {
              imagePicker.launch(
                PickVisualMediaRequest(ActivityResultContracts.PickVisualMedia.ImageOnly)
              )
            }
            .testTag("submission_artwork_box"),
        contentAlignment = Alignment.Center,
      ) {
        val currentArtwork = artworkUri
        if (currentArtwork != null) {
          AsyncImage(
            model = Uri.parse(currentArtwork),
            contentDescription = stringResource(R.string.admin_artwork_label),
            modifier = Modifier.fillMaxSize().padding(6.dp).clip(RoundedCornerShape(10.dp)),
            contentScale = ContentScale.Crop,
          )
          if (!uploadStatus.inProgress) {
            IconButton(
              onClick = { artworkUri = null },
              modifier = Modifier.align(Alignment.TopEnd).testTag("submission_remove_artwork"),
            ) {
              Box(
                modifier =
                  Modifier
                    .clip(CircleShape)
                    .background(InkBlack.copy(alpha = 0.72f))
                    .padding(6.dp),
                contentAlignment = Alignment.Center,
              ) {
                Icon(
                  imageVector = Icons.Filled.Close,
                  contentDescription = stringResource(R.string.admin_remove_image),
                  tint = PureWhite,
                  modifier = Modifier.size(16.dp),
                )
              }
            }
          }
        } else {
          Column(horizontalAlignment = Alignment.CenterHorizontally) {
            Icon(
              imageVector = Icons.Outlined.MusicNote,
              contentDescription = null,
              tint = MutedGreyText,
              modifier = Modifier.size(32.dp),
            )
            Spacer(modifier = Modifier.height(6.dp))
            Text(
              text = stringResource(R.string.admin_click_to_upload),
              color = MutedGreyText,
              fontSize = 14.sp,
              fontWeight = FontWeight.Medium,
            )
          }
        }
      }

      Spacer(modifier = Modifier.height(16.dp))

      AdminInputField(
        label = stringResource(R.string.admin_field_title),
        value = title,
        placeholder = stringResource(R.string.admin_placeholder_title),
        onValueChange = {
          title = it.take(BbCatalog.MAX_TITLE_LEN)
          formError = null
        },
        enabled = !uploadStatus.inProgress,
        testTag = "submission_title_input",
      )
      Spacer(modifier = Modifier.height(14.dp))
      AdminInputField(
        label = stringResource(R.string.admin_field_artist),
        value = artist,
        placeholder = stringResource(R.string.artist_name_placeholder),
        onValueChange = {
          artist = it.take(BbCatalog.MAX_ARTIST_LEN)
          formError = null
        },
        enabled = !uploadStatus.inProgress,
        testTag = "submission_artist_input",
      )
      Spacer(modifier = Modifier.height(14.dp))
      AdminInputField(
        label = stringResource(R.string.admin_field_featured),
        value = featured,
        placeholder = stringResource(R.string.admin_placeholder_featured),
        onValueChange = { featured = it.take(BbCatalog.MAX_FEATURED_LEN) },
        enabled = !uploadStatus.inProgress,
        testTag = "submission_featured_input",
      )
      Spacer(modifier = Modifier.height(14.dp))
      AdminInputField(
        label = stringResource(R.string.admin_field_genre),
        value = genre,
        placeholder = stringResource(R.string.admin_placeholder_genre),
        onValueChange = { genre = it.take(BbCatalog.MAX_CATEGORY_LEN) },
        enabled = !uploadStatus.inProgress,
        testTag = "submission_genre_input",
      )
      Spacer(modifier = Modifier.height(14.dp))
      AdminInputField(
        label = stringResource(R.string.admin_field_album),
        value = album,
        placeholder = stringResource(R.string.admin_placeholder_album),
        onValueChange = { album = it.take(BbCatalog.MAX_ALBUM_LEN) },
        enabled = !uploadStatus.inProgress,
        testTag = "submission_album_input",
      )
      Spacer(modifier = Modifier.height(14.dp))

      Text(
        text = stringResource(R.string.admin_field_release_date),
        color = FieldLabel,
        fontSize = 13.sp,
        fontWeight = FontWeight.SemiBold,
      )
      Spacer(modifier = Modifier.height(6.dp))
      Row(
        modifier =
          Modifier
            .fillMaxWidth()
            .height(52.dp)
            .clip(RoundedCornerShape(10.dp))
            .border(1.dp, InputBorder, RoundedCornerShape(10.dp))
            .background(PureWhite)
            .clickable(enabled = !uploadStatus.inProgress) { showDatePicker = true }
            .padding(horizontal = 14.dp)
            .testTag("submission_release_date_input"),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.SpaceBetween,
      ) {
        Text(
          text = releaseDate.ifBlank { stringResource(R.string.admin_placeholder_release_date) },
          color = if (releaseDate.isNotBlank()) DeepCharcoal else SubtleGreyText,
          fontSize = 14.sp,
        )
        Icon(
          imageVector = Icons.Outlined.KeyboardArrowDown,
          contentDescription = null,
          tint = MutedGreyText,
          modifier = Modifier.size(20.dp),
        )
      }

      Spacer(modifier = Modifier.height(14.dp))
      AdminInputField(
        label = stringResource(R.string.artist_field_songwriters),
        value = songwriters,
        placeholder = stringResource(R.string.artist_placeholder_songwriters),
        onValueChange = { songwriters = it.take(BbCatalog.MAX_SONGWRITERS_LEN) },
        enabled = !uploadStatus.inProgress,
        testTag = "submission_songwriters_input",
      )
      Spacer(modifier = Modifier.height(14.dp))
      AdminInputField(
        label = stringResource(R.string.artist_field_label),
        value = recordLabel,
        placeholder = stringResource(R.string.artist_placeholder_label),
        onValueChange = { recordLabel = it.take(BbCatalog.MAX_LABEL_LEN) },
        enabled = !uploadStatus.inProgress,
        testTag = "submission_label_input",
      )
      Spacer(modifier = Modifier.height(14.dp))
      AdminInputField(
        label = stringResource(R.string.artist_field_isrc),
        value = isrcCode,
        placeholder = stringResource(R.string.artist_placeholder_isrc),
        onValueChange = { isrcCode = it.take(BbCatalog.MAX_ISRC_LEN) },
        enabled = !uploadStatus.inProgress,
        testTag = "submission_isrc_input",
      )

      Spacer(modifier = Modifier.height(14.dp))
      Row(
        modifier =
          Modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(12.dp))
            .background(SoftWhite)
            .border(1.dp, CardBorder, RoundedCornerShape(12.dp))
            .padding(horizontal = 14.dp, vertical = 10.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.SpaceBetween,
      ) {
        Column(modifier = Modifier.weight(1f).padding(end = 12.dp)) {
          Text(
            text = stringResource(R.string.artist_field_explicit),
            color = DeepCharcoal,
            fontSize = 14.sp,
            fontWeight = FontWeight.SemiBold,
          )
          Text(
            text = stringResource(R.string.artist_explicit_subtitle),
            color = MutedGreyText,
            fontSize = 12.sp,
          )
        }
        Switch(
          checked = explicitContent,
          onCheckedChange = { explicitContent = it },
          enabled = !uploadStatus.inProgress,
          colors = SwitchDefaults.colors(checkedTrackColor = InkBlack),
          modifier = Modifier.testTag("submission_explicit_switch"),
        )
      }

      Spacer(modifier = Modifier.height(14.dp))
      AdminInputField(
        label = stringResource(R.string.artist_field_notes),
        value = notes,
        placeholder = stringResource(R.string.artist_placeholder_notes),
        onValueChange = { notes = it.take(BbCatalog.MAX_DESCRIPTION_LEN) },
        singleLine = false,
        enabled = !uploadStatus.inProgress,
        testTag = "submission_notes_input",
      )

      Spacer(modifier = Modifier.height(18.dp))

      Text(
        text = stringResource(R.string.admin_field_audio),
        color = FieldLabel,
        fontSize = 13.sp,
        fontWeight = FontWeight.SemiBold,
      )
      Spacer(modifier = Modifier.height(8.dp))
      Box(
        modifier =
          Modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(12.dp))
            .background(SoftWhite)
            .dashedRoundedBorder(color = InputBorder, strokeWidth = 1.2.dp, cornerRadius = 12.dp)
            .clickable(enabled = !uploadStatus.inProgress) { audioPicker.launch(arrayOf("audio/*")) }
            .padding(vertical = 16.dp, horizontal = 16.dp)
            .testTag("submission_audio_box"),
        contentAlignment = Alignment.CenterStart,
      ) {
        Row(verticalAlignment = Alignment.CenterVertically) {
          Icon(
            imageVector =
              if (audioUri != null) Icons.Outlined.CheckCircle else Icons.Outlined.Upload,
            contentDescription = null,
            tint = if (audioUri != null) SuccessGreen else MutedGreyText,
            modifier = Modifier.size(20.dp),
          )
          Spacer(modifier = Modifier.width(12.dp))
          Column(modifier = Modifier.weight(1f)) {
            Text(
              text = audioLabel ?: stringResource(R.string.admin_placeholder_audio),
              color = if (audioUri != null) DeepCharcoal else SubtleGreyText,
              fontSize = 14.sp,
              maxLines = 1,
              overflow = TextOverflow.Ellipsis,
            )
            if (!audioMeta.isNullOrBlank()) {
              Text(text = audioMeta!!, color = MutedGreyText, fontSize = 12.sp)
            }
          }
        }
      }
      Spacer(modifier = Modifier.height(6.dp))
      Text(
        text = stringResource(R.string.admin_audio_hint),
        color = MutedGreyText,
        fontSize = 12.sp,
      )

      if (uploadStatus.inProgress) {
        Spacer(modifier = Modifier.height(14.dp))
        LinearProgressIndicator(
          progress = { uploadStatus.progress.coerceIn(0f, 1f) },
          modifier = Modifier.fillMaxWidth().height(6.dp).clip(RoundedCornerShape(50)),
          color = InkBlack,
          trackColor = CardBorder,
        )
        Spacer(modifier = Modifier.height(6.dp))
        Text(
          text = uploadStatus.label.ifBlank { stringResource(R.string.artist_submitting) },
          color = MutedGreyText,
          fontSize = 12.sp,
        )
      }

      if (formError != null) {
        Spacer(modifier = Modifier.height(10.dp))
        Text(text = formError!!, color = ErrorRed, fontSize = 13.sp)
      }
      if (formSuccess != null) {
        Spacer(modifier = Modifier.height(10.dp))
        Text(text = formSuccess!!, color = SuccessGreen, fontSize = 13.sp)
      }

      Spacer(modifier = Modifier.height(22.dp))

      Button(
        onClick = {
          val trimmedTitle = title.trim()
          val trimmedArtist = artist.trim()
          val pickedAudio = audioUri
          if (trimmedTitle.isBlank()) {
            formError = "Please enter a song title."
            return@Button
          }
          if (trimmedArtist.isBlank()) {
            formError = "Please enter the primary artist name."
            return@Button
          }
          if (pickedAudio.isNullOrBlank()) {
            formError = "Please select an audio file to upload."
            return@Button
          }
          formError = null
          formSuccess = null
          onSubmitSong(
            NewSubmissionDraft(
              title = trimmedTitle,
              artist = trimmedArtist,
              featuredArtists = featured.trim(),
              genre = genre.trim(),
              album = album.trim(),
              releaseDate = releaseDate.trim(),
              songwriters = songwriters.trim(),
              recordLabel = recordLabel.trim(),
              isrcCode = isrcCode.trim(),
              explicitContent = explicitContent,
              description = notes.trim(),
              artworkUri = artworkUri,
              audioUri = pickedAudio,
            ),
            {
              formSuccess = "Song submitted for admin review."
              formError = null
              title = ""
              featured = ""
              genre = ""
              album = ""
              releaseDate = ""
              songwriters = ""
              recordLabel = ""
              isrcCode = ""
              explicitContent = false
              notes = ""
              artworkUri = null
              audioUri = null
              audioLabel = null
              audioMeta = null
            },
            { err -> formError = err },
          )
        },
        enabled = !uploadStatus.inProgress,
        modifier = Modifier.fillMaxWidth().height(50.dp).testTag("submit_song_review_button"),
        shape = RoundedCornerShape(50),
        contentPadding = PaddingValues(horizontal = 24.dp, vertical = 12.dp),
        colors = ButtonDefaults.buttonColors(containerColor = InkBlack, contentColor = PureWhite),
      ) {
        Icon(
          imageVector = Icons.AutoMirrored.Outlined.Send,
          contentDescription = null,
          modifier = Modifier.size(18.dp),
        )
        Spacer(modifier = Modifier.width(8.dp))
        Text(
          text =
            stringResource(
              if (uploadStatus.inProgress) R.string.artist_submitting
              else R.string.artist_submit_button
            ),
          fontSize = 15.sp,
          fontWeight = FontWeight.SemiBold,
        )
      }
    }
  }

  if (showDatePicker) {
    val pickerState = rememberDatePickerState()
    DatePickerDialog(
      onDismissRequest = { showDatePicker = false },
      confirmButton = {
        TextButton(
          onClick = {
            pickerState.selectedDateMillis?.let { millis ->
              val fmt =
                SimpleDateFormat("yyyy-MM-dd", Locale.US).apply {
                  timeZone = TimeZone.getTimeZone("UTC")
                }
              releaseDate = fmt.format(Date(millis))
            }
            showDatePicker = false
          }
        ) {
          Text(stringResource(R.string.date_picker_confirm), color = InkBlack)
        }
      },
      dismissButton = {
        Row {
          if (releaseDate.isNotBlank()) {
            TextButton(
              onClick = {
                releaseDate = ""
                showDatePicker = false
              }
            ) {
              Text(stringResource(R.string.date_picker_clear), color = MutedGreyText)
            }
          }
          TextButton(onClick = { showDatePicker = false }) {
            Text(stringResource(R.string.admin_cancel), color = MutedGreyText)
          }
        }
      },
    ) {
      DatePicker(state = pickerState)
    }
  }
}
