package com.example.ui.screens

import androidx.activity.compose.BackHandler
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
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.CheckCircle
import androidx.compose.material.icons.outlined.Delete
import androidx.compose.material.icons.outlined.Edit
import androidx.compose.material.icons.outlined.MusicNote
import androidx.compose.material.icons.outlined.PhoneAndroid
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.OutlinedTextFieldDefaults
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.example.R
import com.example.data.MediaHelper
import com.example.model.ArtistSubscription
import com.example.model.BbCatalog
import com.example.model.NewSubmissionDraft
import com.example.model.SongSubmission
import com.example.model.UploadStatus
import com.example.ui.UiState
import com.example.ui.components.TrackArtwork
import com.example.ui.components.formatAnnouncementTimestamp
import com.example.ui.theme.BodyText
import com.example.ui.theme.CardBorder
import com.example.ui.theme.ChipSurface
import com.example.ui.theme.DeepCharcoal
import com.example.ui.theme.DividerLight
import com.example.ui.theme.ErrorRed
import com.example.ui.theme.FieldLabel
import com.example.ui.theme.InkBlack
import com.example.ui.theme.InputBorder
import com.example.ui.theme.MutedGreyText
import com.example.ui.theme.PureWhite
import com.example.ui.theme.SoftWhite
import com.example.ui.theme.SubtleGreyText
import com.example.ui.theme.SuccessGreen
import com.example.ui.theme.WarningAmber

@Composable
fun ArtistDashboardScreen(
  subscriptionState: UiState<ArtistSubscription?>,
  mySubmissions: List<SongSubmission>,
  uploadStatus: UploadStatus,
  isMutating: Boolean,
  hasMiniPlayer: Boolean,
  onBackToHome: () -> Unit,
  onActivateArtist: (
    artistName: String,
    network: String,
    phoneNumber: String,
    onSuccess: () -> Unit,
    onError: (String) -> Unit,
  ) -> Unit,
  onSubmitSong: (
    draft: NewSubmissionDraft,
    subscription: ArtistSubscription,
    onSuccess: () -> Unit,
    onError: (String) -> Unit,
  ) -> Unit,
  onWithdrawSubmission: (SongSubmission) -> Unit,
  modifier: Modifier = Modifier,
) {
  BackHandler(onBack = onBackToHome)

  val context = LocalContext.current
  val mediaHelper = remember(context) { MediaHelper(context.applicationContext) }

  var isEditingDetails by remember { mutableStateOf(false) }
  var pendingWithdraw by remember { mutableStateOf<SongSubmission?>(null) }

  val subscription = (subscriptionState as? UiState.Success)?.data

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
        text = stringResource(R.string.artist_portal_title),
        color = DeepCharcoal,
        fontSize = 30.sp,
        fontWeight = FontWeight.ExtraBold,
      )
      Spacer(modifier = Modifier.height(4.dp))
      Text(
        text = stringResource(R.string.artist_portal_subtitle),
        color = MutedGreyText,
        fontSize = 15.sp,
        lineHeight = 21.sp,
      )

      Spacer(modifier = Modifier.height(22.dp))

      when {
        subscriptionState is UiState.Loading -> {
          Box(
            modifier = Modifier.fillMaxWidth().padding(vertical = 48.dp),
            contentAlignment = Alignment.Center,
          ) {
            CircularProgressIndicator(color = InkBlack, strokeWidth = 2.5.dp)
          }
        }
        subscriptionState is UiState.Error -> {
          Surface(
            modifier = Modifier.fillMaxWidth(),
            shape = RoundedCornerShape(16.dp),
            color = SoftWhite,
            border = BorderStroke(1.dp, ErrorRed.copy(alpha = 0.35f)),
          ) {
            Text(
              text = subscriptionState.message,
              color = ErrorRed,
              fontSize = 14.sp,
              modifier = Modifier.padding(16.dp),
            )
          }
        }
        subscription == null || isEditingDetails -> {
          ArtistSubscriptionSetupCard(
            initial = subscription,
            isMutating = isMutating,
            showCancel = subscription != null,
            onCancel = { isEditingDetails = false },
            onSubmit = { name, network, phone, onErr ->
              onActivateArtist(
                name,
                network,
                phone,
                { isEditingDetails = false },
                onErr,
              )
            },
          )
        }
        else -> {
          ActiveArtistSummaryCard(
            subscription = subscription,
            onEditDetails = { isEditingDetails = true },
          )

          Spacer(modifier = Modifier.height(24.dp))

          ArtistSubmissionFormCard(
            mediaHelper = mediaHelper,
            subscription = subscription,
            uploadStatus = uploadStatus,
            onSubmitSong = { draft, onSuccess, onError ->
              onSubmitSong(draft, subscription, onSuccess, onError)
            },
          )

          Spacer(modifier = Modifier.height(30.dp))

          MySubmissionsListSection(
            submissions = mySubmissions,
            enabled = !isMutating && !uploadStatus.inProgress,
            onRequestWithdraw = { pendingWithdraw = it },
          )
        }
      }
    }
  }

  pendingWithdraw?.let { submission ->
    AlertDialog(
      onDismissRequest = { pendingWithdraw = null },
      containerColor = PureWhite,
      title = {
        Text(
          text = stringResource(R.string.artist_withdraw_title),
          color = DeepCharcoal,
          fontWeight = FontWeight.Bold,
        )
      },
      text = {
        Text(
          text = "\"${submission.title}\": ${stringResource(R.string.artist_withdraw_message)}",
          color = MutedGreyText,
          fontSize = 14.sp,
        )
      },
      confirmButton = {
        Button(
          onClick = {
            pendingWithdraw = null
            onWithdrawSubmission(submission)
          },
          colors = ButtonDefaults.buttonColors(containerColor = ErrorRed, contentColor = PureWhite),
        ) {
          Text(stringResource(R.string.admin_delete_confirm))
        }
      },
      dismissButton = {
        TextButton(onClick = { pendingWithdraw = null }) {
          Text(stringResource(R.string.admin_cancel), color = MutedGreyText)
        }
      },
    )
  }
}

@Composable
private fun ArtistSubscriptionSetupCard(
  initial: ArtistSubscription?,
  isMutating: Boolean,
  showCancel: Boolean,
  onCancel: () -> Unit,
  onSubmit: (artistName: String, network: String, phoneNumber: String, onError: (String) -> Unit) -> Unit,
) {
  var selectedNetwork by remember(initial) {
    mutableStateOf(initial?.network?.ifBlank { BbCatalog.NETWORK_MTN } ?: BbCatalog.NETWORK_MTN)
  }
  var phoneNumber by remember(initial) { mutableStateOf(initial?.phoneNumber.orEmpty()) }
  var artistName by remember(initial) { mutableStateOf(initial?.artistName.orEmpty()) }
  var formError by remember { mutableStateOf<String?>(null) }

  Surface(
    modifier = Modifier.fillMaxWidth(),
    shape = RoundedCornerShape(20.dp),
    color = PureWhite,
    border = BorderStroke(1.dp, CardBorder),
  ) {
    Column(modifier = Modifier.fillMaxWidth().padding(22.dp)) {
      Text(
        text = stringResource(R.string.artist_setup_heading),
        color = DeepCharcoal,
        fontSize = 20.sp,
        fontWeight = FontWeight.Bold,
      )
      Spacer(modifier = Modifier.height(4.dp))
      Text(
        text = stringResource(R.string.artist_setup_subtitle),
        color = MutedGreyText,
        fontSize = 14.sp,
        lineHeight = 20.sp,
      )

      Spacer(modifier = Modifier.height(20.dp))

      Text(
        text = stringResource(R.string.artist_network_label),
        color = FieldLabel,
        fontSize = 13.sp,
        fontWeight = FontWeight.SemiBold,
      )
      Spacer(modifier = Modifier.height(8.dp))

      Row(
        modifier = Modifier.fillMaxWidth(),
        horizontalArrangement = Arrangement.spacedBy(12.dp),
      ) {
        NetworkOptionChip(
          label = stringResource(R.string.artist_network_mtn),
          selected = selectedNetwork == BbCatalog.NETWORK_MTN,
          accentColor = WarningAmber,
          enabled = !isMutating,
          onClick = {
            selectedNetwork = BbCatalog.NETWORK_MTN
            formError = null
          },
          modifier = Modifier.weight(1f).testTag("network_mtn_button"),
        )
        NetworkOptionChip(
          label = stringResource(R.string.artist_network_airtel),
          selected = selectedNetwork == BbCatalog.NETWORK_AIRTEL,
          accentColor = ErrorRed,
          enabled = !isMutating,
          onClick = {
            selectedNetwork = BbCatalog.NETWORK_AIRTEL
            formError = null
          },
          modifier = Modifier.weight(1f).testTag("network_airtel_button"),
        )
      }

      Spacer(modifier = Modifier.height(18.dp))

      Text(
        text = stringResource(R.string.artist_phone_label),
        color = FieldLabel,
        fontSize = 13.sp,
        fontWeight = FontWeight.SemiBold,
      )
      Spacer(modifier = Modifier.height(6.dp))
      OutlinedTextField(
        value = phoneNumber,
        onValueChange = { raw ->
          val filtered = raw.filter { it.isDigit() || it == '+' || it == ' ' || it == '-' }
          phoneNumber = filtered.take(BbCatalog.MAX_PHONE_LEN)
          formError = null
        },
        placeholder = {
          Text(
            text = stringResource(R.string.artist_phone_placeholder),
            color = SubtleGreyText,
            fontSize = 14.sp,
          )
        },
        leadingIcon = {
          Icon(
            imageVector = Icons.Outlined.PhoneAndroid,
            contentDescription = null,
            tint = MutedGreyText,
            modifier = Modifier.size(18.dp),
          )
        },
        singleLine = true,
        enabled = !isMutating,
        keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Phone),
        shape = RoundedCornerShape(10.dp),
        colors =
          OutlinedTextFieldDefaults.colors(
            focusedBorderColor = InkBlack,
            unfocusedBorderColor = InputBorder,
            cursorColor = InkBlack,
            focusedTextColor = DeepCharcoal,
            unfocusedTextColor = DeepCharcoal,
            focusedContainerColor = PureWhite,
            unfocusedContainerColor = PureWhite,
          ),
        modifier = Modifier.fillMaxWidth().testTag("artist_phone_input"),
      )

      // Clear confirmation line showing selected network and phone number right below the input
      if (phoneNumber.isNotBlank()) {
        Spacer(modifier = Modifier.height(8.dp))
        Surface(
          modifier = Modifier.fillMaxWidth(),
          shape = RoundedCornerShape(10.dp),
          color = SoftWhite,
          border = BorderStroke(1.dp, CardBorder),
        ) {
          Row(
            modifier = Modifier.fillMaxWidth().padding(horizontal = 12.dp, vertical = 10.dp),
            verticalAlignment = Alignment.CenterVertically,
          ) {
            Box(
              modifier =
                Modifier
                  .size(8.dp)
                  .clip(CircleShape)
                  .background(
                    if (selectedNetwork == BbCatalog.NETWORK_MTN) WarningAmber else ErrorRed
                  ),
            )
            Spacer(modifier = Modifier.width(8.dp))
            Text(
              text = stringResource(R.string.artist_phone_preview_label) + ": ",
              color = MutedGreyText,
              fontSize = 13.sp,
            )
            Text(
              text = "$selectedNetwork · ${phoneNumber.trim()}",
              color = DeepCharcoal,
              fontSize = 13.sp,
              fontWeight = FontWeight.SemiBold,
              maxLines = 1,
              overflow = TextOverflow.Ellipsis,
            )
          }
        }
      }

      Spacer(modifier = Modifier.height(16.dp))

      AdminInputField(
        label = stringResource(R.string.artist_name_label),
        value = artistName,
        placeholder = stringResource(R.string.artist_name_placeholder),
        onValueChange = {
          artistName = it.take(BbCatalog.MAX_ARTIST_LEN)
          formError = null
        },
        enabled = !isMutating,
        testTag = "artist_name_setup_input",
      )

      Spacer(modifier = Modifier.height(16.dp))

      Surface(
        modifier = Modifier.fillMaxWidth(),
        shape = RoundedCornerShape(12.dp),
        color = ChipSurface,
      ) {
        Text(
          text = stringResource(R.string.artist_preview_billing_note),
          color = BodyText,
          fontSize = 13.sp,
          lineHeight = 19.sp,
          modifier = Modifier.padding(14.dp),
        )
      }

      if (formError != null) {
        Spacer(modifier = Modifier.height(12.dp))
        Text(text = formError!!, color = ErrorRed, fontSize = 13.sp)
      }

      Spacer(modifier = Modifier.height(20.dp))

      Button(
        onClick = {
          val cleanPhone = phoneNumber.trim()
          val digits = cleanPhone.filter { it.isDigit() }
          val cleanName = artistName.trim()
          when {
            digits.length !in 9..15 -> {
              formError = "Please enter a valid mobile number (9–15 digits)."
              return@Button
            }
            cleanName.isBlank() -> {
              formError = "Please enter your artist or full name."
              return@Button
            }
          }
          formError = null
          onSubmit(cleanName, selectedNetwork, cleanPhone) { err -> formError = err }
        },
        enabled = !isMutating,
        modifier = Modifier.fillMaxWidth().height(50.dp).testTag("activate_artist_button"),
        shape = RoundedCornerShape(50),
        colors = ButtonDefaults.buttonColors(containerColor = InkBlack, contentColor = PureWhite),
      ) {
        if (isMutating) {
          CircularProgressIndicator(
            color = PureWhite,
            modifier = Modifier.size(18.dp),
            strokeWidth = 2.dp,
          )
          Spacer(modifier = Modifier.width(8.dp))
          Text(
            text = stringResource(R.string.artist_activating),
            fontSize = 14.sp,
            fontWeight = FontWeight.SemiBold,
          )
        } else {
          Text(
            text =
              stringResource(
                if (initial == null) R.string.artist_activate_button
                else R.string.artist_save_details_button
              ),
            fontSize = 15.sp,
            fontWeight = FontWeight.SemiBold,
          )
        }
      }

      if (showCancel) {
        Spacer(modifier = Modifier.height(8.dp))
        TextButton(
          onClick = onCancel,
          modifier = Modifier.fillMaxWidth().height(48.dp),
        ) {
          Text(stringResource(R.string.admin_cancel), color = MutedGreyText)
        }
      }
    }
  }
}

@Composable
private fun NetworkOptionChip(
  label: String,
  selected: Boolean,
  accentColor: androidx.compose.ui.graphics.Color,
  enabled: Boolean,
  onClick: () -> Unit,
  modifier: Modifier = Modifier,
) {
  Row(
    modifier =
      modifier
        .height(50.dp)
        .clip(RoundedCornerShape(12.dp))
        .background(if (selected) PureWhite else SoftWhite)
        .border(
          width = if (selected) 2.dp else 1.dp,
          color = if (selected) accentColor else InputBorder,
          shape = RoundedCornerShape(12.dp),
        )
        .clickable(enabled = enabled, onClick = onClick)
        .padding(horizontal = 14.dp),
    verticalAlignment = Alignment.CenterVertically,
    horizontalArrangement = Arrangement.Center,
  ) {
    Box(
      modifier =
        Modifier
          .size(10.dp)
          .clip(CircleShape)
          .background(if (selected) accentColor else SubtleGreyText),
    )
    Spacer(modifier = Modifier.width(8.dp))
    Text(
      text = label,
      color = if (selected) DeepCharcoal else MutedGreyText,
      fontSize = 15.sp,
      fontWeight = if (selected) FontWeight.Bold else FontWeight.Medium,
    )
  }
}

@Composable
private fun ActiveArtistSummaryCard(
  subscription: ArtistSubscription,
  onEditDetails: () -> Unit,
) {
  Surface(
    modifier = Modifier.fillMaxWidth(),
    shape = RoundedCornerShape(20.dp),
    color = SoftWhite,
    border = BorderStroke(1.dp, CardBorder),
  ) {
    Row(
      modifier = Modifier.fillMaxWidth().padding(18.dp),
      verticalAlignment = Alignment.CenterVertically,
    ) {
      Box(
        modifier =
          Modifier
            .size(48.dp)
            .clip(CircleShape)
            .background(InkBlack),
        contentAlignment = Alignment.Center,
      ) {
        Icon(
          imageVector = Icons.Outlined.CheckCircle,
          contentDescription = null,
          tint = PureWhite,
          modifier = Modifier.size(24.dp),
        )
      }
      Spacer(modifier = Modifier.width(14.dp))
      Column(modifier = Modifier.weight(1f)) {
        Text(
          text = subscription.artistName,
          color = DeepCharcoal,
          fontSize = 18.sp,
          fontWeight = FontWeight.Bold,
          maxLines = 1,
          overflow = TextOverflow.Ellipsis,
        )
        Spacer(modifier = Modifier.height(2.dp))
        Text(
          text = "${subscription.network} · ${subscription.phoneNumber}",
          color = MutedGreyText,
          fontSize = 13.sp,
          maxLines = 1,
          overflow = TextOverflow.Ellipsis,
        )
        Spacer(modifier = Modifier.height(6.dp))
        Box(
          modifier =
            Modifier
              .clip(RoundedCornerShape(50))
              .background(SuccessGreen.copy(alpha = 0.14f))
              .padding(horizontal = 10.dp, vertical = 3.dp),
        ) {
          Text(
            text = stringResource(R.string.artist_billing_badge),
            color = SuccessGreen,
            fontSize = 11.sp,
            fontWeight = FontWeight.SemiBold,
          )
        }
      }
      IconButton(
        onClick = onEditDetails,
        modifier = Modifier.testTag("edit_artist_details_button"),
      ) {
        Icon(
          imageVector = Icons.Outlined.Edit,
          contentDescription = stringResource(R.string.account_edit_artist_details),
          tint = InkBlack,
          modifier = Modifier.size(20.dp),
        )
      }
    }
  }
}

@Composable
private fun MySubmissionsListSection(
  submissions: List<SongSubmission>,
  enabled: Boolean,
  onRequestWithdraw: (SongSubmission) -> Unit,
) {
  Column(modifier = Modifier.fillMaxWidth()) {
    Text(
      text = "${stringResource(R.string.artist_my_submissions_heading)} (${submissions.size})",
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
            text = stringResource(R.string.artist_empty_submissions),
            color = MutedGreyText,
            fontSize = 14.sp,
          )
        }
      } else {
        Column(modifier = Modifier.fillMaxWidth()) {
          submissions.forEachIndexed { index, item ->
            val (badgeText, badgeColor) =
              when (item.status) {
                BbCatalog.SUBMISSION_APPROVED ->
                  stringResource(R.string.artist_status_approved) to SuccessGreen
                BbCatalog.SUBMISSION_REJECTED ->
                  stringResource(R.string.artist_status_rejected) to ErrorRed
                else -> stringResource(R.string.artist_status_pending) to WarningAmber
              }
            Row(
              modifier =
                Modifier
                  .fillMaxWidth()
                  .padding(start = 16.dp, end = 6.dp, top = 14.dp, bottom = 14.dp),
              verticalAlignment = Alignment.Top,
            ) {
              TrackArtwork(
                track = item.toPreviewTrack(),
                modifier = Modifier.size(52.dp).clip(RoundedCornerShape(10.dp)),
              )
              Spacer(modifier = Modifier.width(12.dp))
              Column(modifier = Modifier.weight(1f)) {
                Text(
                  text = item.title,
                  color = DeepCharcoal,
                  fontSize = 15.sp,
                  fontWeight = FontWeight.Bold,
                  maxLines = 1,
                  overflow = TextOverflow.Ellipsis,
                )
                Text(
                  text = "${item.artist} · ${item.category}",
                  color = MutedGreyText,
                  fontSize = 13.sp,
                  maxLines = 1,
                  overflow = TextOverflow.Ellipsis,
                )
                Spacer(modifier = Modifier.height(6.dp))
                Row(
                  verticalAlignment = Alignment.CenterVertically,
                  horizontalArrangement = Arrangement.spacedBy(8.dp),
                ) {
                  Box(
                    modifier =
                      Modifier
                        .clip(RoundedCornerShape(50))
                        .background(badgeColor.copy(alpha = 0.14f))
                        .padding(horizontal = 9.dp, vertical = 2.dp),
                  ) {
                    Text(
                      text = badgeText,
                      color = badgeColor,
                      fontSize = 11.sp,
                      fontWeight = FontWeight.SemiBold,
                    )
                  }
                  val dateLabel = formatAnnouncementTimestamp(item.sortTimestampMillis)
                  if (dateLabel.isNotBlank()) {
                    Text(text = dateLabel, color = SubtleGreyText, fontSize = 11.sp)
                  }
                }
                if (item.reviewNote.isNotBlank()) {
                  Spacer(modifier = Modifier.height(6.dp))
                  Text(
                    text = "Admin note: ${item.reviewNote}",
                    color = BodyText,
                    fontSize = 12.sp,
                    lineHeight = 17.sp,
                  )
                }
              }
              if (item.status != BbCatalog.SUBMISSION_APPROVED) {
                IconButton(
                  onClick = { onRequestWithdraw(item) },
                  enabled = enabled,
                  modifier = Modifier.testTag("withdraw_submission_${item.id}"),
                ) {
                  Icon(
                    imageVector = Icons.Outlined.Delete,
                    contentDescription = stringResource(R.string.artist_withdraw_desc),
                    tint = MutedGreyText,
                    modifier = Modifier.size(20.dp),
                  )
                }
              }
            }
            if (index < submissions.lastIndex) {
              HorizontalDivider(thickness = 1.dp, color = DividerLight)
            }
          }
        }
      }
    }
  }
}
