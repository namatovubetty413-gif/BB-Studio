package com.example.ui.screens

import android.net.Uri
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.PickVisualMediaRequest
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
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
import androidx.compose.material.icons.outlined.Upload
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.OutlinedTextFieldDefaults
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.drawWithContent
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.PathEffect
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import coil.compose.AsyncImage
import com.example.R
import com.example.model.BbCatalog
import com.example.model.NewArtistDraft
import com.example.model.UploadStatus
import com.example.ui.theme.CardBorder
import com.example.ui.theme.DeepCharcoal
import com.example.ui.theme.ErrorRed
import com.example.ui.theme.FieldLabel
import com.example.ui.theme.InkBlack
import com.example.ui.theme.InputBorder
import com.example.ui.theme.MutedGreyText
import com.example.ui.theme.PureWhite
import com.example.ui.theme.SoftWhite
import com.example.ui.theme.SubtleGreyText
import com.example.ui.theme.SuccessGreen

@Composable
fun AddArtistCard(
  uploadStatus: UploadStatus,
  onAddArtist: (NewArtistDraft, onSuccess: () -> Unit, onError: (String) -> Unit) -> Unit,
  modifier: Modifier = Modifier,
) {
  var name by remember { mutableStateOf("") }
  var genre by remember { mutableStateOf("") }
  var instagram by remember { mutableStateOf("") }
  var twitter by remember { mutableStateOf("") }
  var spotifyUrl by remember { mutableStateOf("") }
  var bio by remember { mutableStateOf("") }
  var avatarUri by remember { mutableStateOf<String?>(null) }
  var formError by remember { mutableStateOf<String?>(null) }
  var formSuccess by remember { mutableStateOf<String?>(null) }

  val photoPicker =
    rememberLauncherForActivityResult(ActivityResultContracts.PickVisualMedia()) { uri ->
      if (uri != null) {
        avatarUri = uri.toString()
        formError = null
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
        text = stringResource(R.string.admin_add_artist_title),
        color = DeepCharcoal,
        fontSize = 20.sp,
        fontWeight = FontWeight.Bold,
      )
      Spacer(modifier = Modifier.height(4.dp))
      Text(
        text = stringResource(R.string.admin_add_artist_subtitle),
        color = MutedGreyText,
        fontSize = 14.sp,
      )

      Spacer(modifier = Modifier.height(20.dp))

      Text(
        text = stringResource(R.string.admin_photo_label),
        color = FieldLabel,
        fontSize = 13.sp,
        fontWeight = FontWeight.SemiBold,
      )
      Spacer(modifier = Modifier.height(12.dp))

      Box(modifier = Modifier.fillMaxWidth(), contentAlignment = Alignment.Center) {
        Box(modifier = Modifier.size(220.dp)) {
          Box(
            modifier =
              Modifier
                .fillMaxSize()
                .clip(CircleShape)
                .background(SoftWhite)
                .dashedCircleBorder(color = InputBorder, strokeWidth = 1.6.dp)
                .clickable(enabled = !uploadStatus.inProgress) {
                  photoPicker.launch(
                    PickVisualMediaRequest(ActivityResultContracts.PickVisualMedia.ImageOnly)
                  )
                }
                .testTag("upload_artist_photo"),
            contentAlignment = Alignment.Center,
          ) {
            val currentAvatar = avatarUri
            if (currentAvatar != null) {
              AsyncImage(
                model = Uri.parse(currentAvatar),
                contentDescription = stringResource(R.string.admin_photo_label),
                modifier = Modifier.fillMaxSize().padding(6.dp).clip(CircleShape),
                contentScale = ContentScale.Crop,
              )
              if (!uploadStatus.inProgress) {
                Box(
                  modifier =
                    Modifier
                      .align(Alignment.BottomCenter)
                      .padding(bottom = 14.dp)
                      .clip(RoundedCornerShape(50))
                      .background(InkBlack.copy(alpha = 0.72f))
                      .padding(horizontal = 12.dp, vertical = 5.dp),
                ) {
                  Text(
                    text = stringResource(R.string.admin_change_image),
                    color = PureWhite,
                    fontSize = 11.sp,
                    fontWeight = FontWeight.Medium,
                  )
                }
              }
            } else {
              Column(horizontalAlignment = Alignment.CenterHorizontally) {
                Icon(
                  imageVector = Icons.Outlined.Upload,
                  contentDescription = null,
                  tint = MutedGreyText,
                  modifier = Modifier.size(28.dp),
                )
                Spacer(modifier = Modifier.height(6.dp))
                Text(
                  text = stringResource(R.string.admin_upload_short),
                  color = MutedGreyText,
                  fontSize = 13.sp,
                  fontWeight = FontWeight.Medium,
                )
              }
            }
          }

          if (avatarUri != null && !uploadStatus.inProgress) {
            IconButton(
              onClick = { avatarUri = null },
              modifier = Modifier.align(Alignment.TopEnd).testTag("remove_artist_photo_button"),
            ) {
              Box(
                modifier = Modifier.clip(CircleShape).background(InkBlack.copy(alpha = 0.78f)).padding(6.dp),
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
        }
      }

      Spacer(modifier = Modifier.height(20.dp))

      AdminInputField(
        label = stringResource(R.string.admin_field_name),
        value = name,
        placeholder = stringResource(R.string.admin_placeholder_name),
        onValueChange = {
          name = it.take(BbCatalog.MAX_ARTIST_LEN)
          formError = null
        },
        enabled = !uploadStatus.inProgress,
        testTag = "artist_name_input",
      )
      Spacer(modifier = Modifier.height(14.dp))
      AdminInputField(
        label = stringResource(R.string.admin_field_genre),
        value = genre,
        placeholder = stringResource(R.string.admin_placeholder_genre),
        onValueChange = { genre = it.take(BbCatalog.MAX_GENRE_LEN) },
        enabled = !uploadStatus.inProgress,
        testTag = "artist_genre_input",
      )
      Spacer(modifier = Modifier.height(14.dp))
      AdminInputField(
        label = stringResource(R.string.admin_field_instagram),
        value = instagram,
        placeholder = stringResource(R.string.admin_placeholder_handle),
        onValueChange = { instagram = it.take(BbCatalog.MAX_HANDLE_LEN) },
        enabled = !uploadStatus.inProgress,
        testTag = "artist_instagram_input",
      )
      Spacer(modifier = Modifier.height(14.dp))
      AdminInputField(
        label = stringResource(R.string.admin_field_twitter),
        value = twitter,
        placeholder = stringResource(R.string.admin_placeholder_handle),
        onValueChange = { twitter = it.take(BbCatalog.MAX_HANDLE_LEN) },
        enabled = !uploadStatus.inProgress,
        testTag = "artist_twitter_input",
      )
      Spacer(modifier = Modifier.height(14.dp))
      AdminInputField(
        label = stringResource(R.string.admin_field_spotify),
        value = spotifyUrl,
        placeholder = stringResource(R.string.admin_placeholder_spotify),
        onValueChange = { spotifyUrl = it.take(BbCatalog.MAX_SPOTIFY_LEN) },
        enabled = !uploadStatus.inProgress,
        testTag = "artist_spotify_input",
      )
      Spacer(modifier = Modifier.height(14.dp))
      AdminInputField(
        label = stringResource(R.string.admin_field_bio),
        value = bio,
        placeholder = stringResource(R.string.admin_placeholder_bio),
        onValueChange = { bio = it.take(BbCatalog.MAX_BIO_LEN) },
        singleLine = false,
        enabled = !uploadStatus.inProgress,
        testTag = "artist_bio_input",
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
          text = uploadStatus.label.ifBlank { stringResource(R.string.admin_saving) },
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
          val trimmed = name.trim()
          if (trimmed.isBlank()) {
            formError = "Please enter an artist name."
            return@Button
          }
          formError = null
          formSuccess = null
          onAddArtist(
            NewArtistDraft(
              name = trimmed,
              genre = genre.trim(),
              instagram = instagram.trim(),
              twitter = twitter.trim(),
              spotifyUrl = spotifyUrl.trim(),
              bio = bio.trim(),
              avatarUri = avatarUri,
            ),
            {
              formSuccess = "Artist profile saved for all users."
              formError = null
              name = ""
              genre = ""
              instagram = ""
              twitter = ""
              spotifyUrl = ""
              bio = ""
              avatarUri = null
            },
            { err -> formError = err },
          )
        },
        enabled = !uploadStatus.inProgress,
        modifier = Modifier.height(48.dp).testTag("add_artist_button"),
        shape = RoundedCornerShape(50),
        contentPadding = PaddingValues(horizontal = 24.dp, vertical = 12.dp),
        colors =
          ButtonDefaults.buttonColors(
            containerColor = InkBlack,
            contentColor = PureWhite,
          ),
      ) {
        Icon(
          imageVector = Icons.Outlined.Upload,
          contentDescription = null,
          modifier = Modifier.size(18.dp),
        )
        Spacer(modifier = Modifier.width(8.dp))
        Text(
          text =
            stringResource(
              if (uploadStatus.inProgress) R.string.admin_saving
              else R.string.admin_add_artist_button
            ),
          fontSize = 14.sp,
          fontWeight = FontWeight.SemiBold,
        )
      }
    }
  }
}

@Composable
internal fun AdminInputField(
  label: String,
  value: String,
  placeholder: String,
  onValueChange: (String) -> Unit,
  testTag: String,
  singleLine: Boolean = true,
  enabled: Boolean = true,
) {
  Column(modifier = Modifier.fillMaxWidth()) {
    Text(
      text = label,
      color = FieldLabel,
      fontSize = 13.sp,
      fontWeight = FontWeight.SemiBold,
    )
    Spacer(modifier = Modifier.height(6.dp))
    OutlinedTextField(
      value = value,
      onValueChange = onValueChange,
      enabled = enabled,
      placeholder = {
        Text(text = placeholder, color = SubtleGreyText, fontSize = 14.sp)
      },
      singleLine = singleLine,
      minLines = if (singleLine) 1 else 3,
      shape = RoundedCornerShape(10.dp),
      colors =
        OutlinedTextFieldDefaults.colors(
          focusedBorderColor = InkBlack,
          unfocusedBorderColor = InputBorder,
          focusedContainerColor = PureWhite,
          unfocusedContainerColor = PureWhite,
          cursorColor = InkBlack,
          focusedTextColor = DeepCharcoal,
          unfocusedTextColor = DeepCharcoal,
        ),
      modifier = Modifier.fillMaxWidth().testTag(testTag),
    )
  }
}

internal fun Modifier.dashedRoundedBorder(
  color: Color,
  strokeWidth: Dp = 1.5.dp,
  cornerRadius: Dp = 14.dp,
  dashLength: Dp = 5.dp,
  gapLength: Dp = 4.dp,
): Modifier =
  this.drawWithContent {
    drawContent()
    val strokePx = strokeWidth.toPx()
    val inset = strokePx / 2f
    drawRoundRect(
      color = color,
      topLeft = Offset(inset, inset),
      size = Size(size.width - strokePx, size.height - strokePx),
      cornerRadius = CornerRadius(cornerRadius.toPx(), cornerRadius.toPx()),
      style =
        Stroke(
          width = strokePx,
          pathEffect = PathEffect.dashPathEffect(floatArrayOf(dashLength.toPx(), gapLength.toPx()), 0f),
        ),
    )
  }

internal fun Modifier.dashedCircleBorder(
  color: Color,
  strokeWidth: Dp = 1.5.dp,
  dashLength: Dp = 5.dp,
  gapLength: Dp = 4.dp,
): Modifier =
  this.drawWithContent {
    drawContent()
    val strokePx = strokeWidth.toPx()
    val radius = (size.minDimension - strokePx) / 2f
    drawCircle(
      color = color,
      radius = radius,
      center = Offset(size.width / 2f, size.height / 2f),
      style =
        Stroke(
          width = strokePx,
          pathEffect = PathEffect.dashPathEffect(floatArrayOf(dashLength.toPx(), gapLength.toPx()), 0f),
        ),
    )
  }
