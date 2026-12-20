package com.example.ui.screens

import androidx.activity.compose.BackHandler
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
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
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.outlined.Logout
import androidx.compose.material.icons.outlined.AdminPanelSettings
import androidx.compose.material.icons.outlined.MicExternalOn
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Icon
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.material3.Surface
import com.example.model.ArtistSubscription
import com.example.model.UserProfile
import com.example.ui.UiState
import com.example.ui.theme.BodyText
import com.example.ui.theme.CardBorder
import com.example.ui.theme.DeepCharcoal
import com.example.ui.theme.FieldLabel
import com.example.ui.theme.InkBlack
import com.example.ui.theme.MutedGreyText
import com.example.ui.theme.PureWhite
import com.example.ui.theme.SoftWhite
import com.example.ui.theme.SuccessGreen
import com.example.ui.theme.TealButton

import androidx.compose.ui.res.stringResource
import com.example.R

@Composable
fun AccountScreen(
  profileState: UiState<UserProfile?>,
  artistSubscription: ArtistSubscription?,
  fallbackEmail: String,
  isAdmin: Boolean,
  isMutating: Boolean,
  onBackToHome: () -> Unit,
  onNavigateToArtistPortal: () -> Unit,
  onNavigateToAdmin: () -> Unit,
  onUpdateName: (String, String) -> Unit,
  onSignOut: () -> Unit,
  modifier: Modifier = Modifier,
) {
  BackHandler(onBack = onBackToHome)

  var showChangeNameDialog by remember { mutableStateOf(false) }
  var showPasswordDialog by remember { mutableStateOf(false) }

  val profile = (profileState as? UiState.Success)?.data

  Box(
    modifier = modifier.fillMaxSize().background(PureWhite),
    contentAlignment = Alignment.TopCenter,
  ) {
    Column(
      modifier =
        Modifier
          .widthIn(max = 540.dp)
          .fillMaxSize()
          .verticalScroll(rememberScrollState())
          .navigationBarsPadding()
          .padding(horizontal = 24.dp, vertical = 24.dp),
    ) {
      if (profileState is UiState.Loading) {
        Box(
          modifier = Modifier.fillMaxWidth().padding(vertical = 48.dp),
          contentAlignment = Alignment.Center,
        ) {
          CircularProgressIndicator(color = TealButton)
        }
      } else {
        // User profile info lines matching Screenshot 2
        AccountInfoLine(
          label = "Email",
          value = profile?.email?.ifBlank { fallbackEmail } ?: fallbackEmail,
        )
        Spacer(modifier = Modifier.height(10.dp))
        AccountInfoLine(
          label = "First name",
          value = profile?.firstName?.ifBlank { "—" } ?: "—",
        )
        Spacer(modifier = Modifier.height(10.dp))
        AccountInfoLine(
          label = "Last name",
          value = profile?.lastName?.ifBlank { "—" } ?: "—",
        )
        Spacer(modifier = Modifier.height(10.dp))
        AccountInfoLine(
          label = "Registration date",
          value = profile?.registrationDate?.ifBlank { "—" } ?: "—",
        )

        Spacer(modifier = Modifier.height(26.dp))

        // Change name & Change password action buttons
        Row(
          modifier = Modifier.fillMaxWidth(),
          horizontalArrangement = Arrangement.spacedBy(14.dp),
        ) {
          TealActionButton(
            text = "Change\nname",
            enabled = !isMutating,
            onClick = { showChangeNameDialog = true },
            modifier = Modifier.weight(1f).testTag("change_name_button"),
          )
          TealActionButton(
            text = "Change\npassword",
            enabled = !isMutating,
            onClick = { showPasswordDialog = true },
            modifier = Modifier.weight(1f).testTag("change_password_button"),
          )
        }

        Spacer(modifier = Modifier.height(28.dp))

        Surface(
          modifier = Modifier.fillMaxWidth(),
          shape = RoundedCornerShape(16.dp),
          color = SoftWhite,
          border = BorderStroke(1.dp, CardBorder),
        ) {
          Column(modifier = Modifier.fillMaxWidth().padding(18.dp)) {
            Row(verticalAlignment = Alignment.CenterVertically) {
              Icon(
                imageVector = Icons.Outlined.MicExternalOn,
                contentDescription = null,
                tint = InkBlack,
                modifier = Modifier.size(20.dp),
              )
              Spacer(modifier = Modifier.width(8.dp))
              Text(
                text = stringResource(R.string.account_artist_title),
                color = DeepCharcoal,
                fontSize = 17.sp,
                fontWeight = FontWeight.Bold,
              )
            }
            Spacer(modifier = Modifier.height(6.dp))
            if (artistSubscription != null) {
              Text(
                text = stringResource(R.string.account_artist_active_badge),
                color = SuccessGreen,
                fontSize = 11.sp,
                fontWeight = FontWeight.Bold,
                letterSpacing = 0.8.sp,
              )
              Spacer(modifier = Modifier.height(4.dp))
              Text(
                text =
                  "${artistSubscription.artistName} · ${artistSubscription.network} · ${artistSubscription.phoneNumber}",
                color = BodyText,
                fontSize = 13.sp,
              )
            } else {
              Text(
                text = stringResource(R.string.account_artist_subtitle),
                color = MutedGreyText,
                fontSize = 13.sp,
                lineHeight = 19.sp,
              )
            }
            Spacer(modifier = Modifier.height(14.dp))
            Button(
              onClick = onNavigateToArtistPortal,
              modifier = Modifier.fillMaxWidth().height(48.dp).testTag("artist_subscription_button"),
              shape = RoundedCornerShape(12.dp),
              colors =
                ButtonDefaults.buttonColors(
                  containerColor = InkBlack,
                  contentColor = PureWhite,
                ),
            ) {
              Text(
                text =
                  stringResource(
                    if (artistSubscription != null) R.string.account_open_artist_dashboard
                    else R.string.account_become_artist
                  ),
                fontSize = 14.sp,
                fontWeight = FontWeight.SemiBold,
              )
            }
          }
        }

        if (isAdmin) {
          Spacer(modifier = Modifier.height(16.dp))
          Button(
            onClick = onNavigateToAdmin,
            modifier = Modifier.fillMaxWidth().height(50.dp).testTag("admin_portal_button"),
            shape = RoundedCornerShape(12.dp),
            colors =
              ButtonDefaults.buttonColors(
                containerColor = InkBlack,
                contentColor = PureWhite,
              ),
          ) {
            Icon(
              imageVector = Icons.Outlined.AdminPanelSettings,
              contentDescription = null,
              modifier = Modifier.size(20.dp),
            )
            Spacer(modifier = Modifier.width(10.dp))
            Text(
              text = "Open Studio Admin",
              fontSize = 15.sp,
              fontWeight = FontWeight.SemiBold,
            )
          }
        }

        Spacer(modifier = Modifier.height(24.dp))

        // Clean Sign out button
        OutlinedButton(
          onClick = onSignOut,
          modifier = Modifier.fillMaxWidth().height(48.dp).testTag("sign_out_button"),
          shape = RoundedCornerShape(12.dp),
          border = BorderStroke(1.dp, CardBorder),
          colors =
            ButtonDefaults.outlinedButtonColors(
              containerColor = PureWhite,
              contentColor = InkBlack,
            ),
        ) {
          Icon(
            imageVector = Icons.AutoMirrored.Outlined.Logout,
            contentDescription = null,
            modifier = Modifier.size(18.dp),
          )
          Spacer(modifier = Modifier.width(8.dp))
          Text(
            text = "Sign out",
            fontSize = 14.sp,
            fontWeight = FontWeight.SemiBold,
          )
        }
      }
    }
  }

  if (showChangeNameDialog) {
    var first by remember(profile) { mutableStateOf(profile?.firstName ?: "") }
    var last by remember(profile) { mutableStateOf(profile?.lastName ?: "") }
    AlertDialog(
      onDismissRequest = { showChangeNameDialog = false },
      containerColor = PureWhite,
      title = { Text("Change name", fontWeight = FontWeight.Bold, color = DeepCharcoal) },
      text = {
        Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
          OutlinedTextField(
            value = first,
            onValueChange = { first = it },
            label = { Text("First name") },
            singleLine = true,
          )
          OutlinedTextField(
            value = last,
            onValueChange = { last = it },
            label = { Text("Last name") },
            singleLine = true,
          )
        }
      },
      confirmButton = {
        Button(
          onClick = {
            if (first.isNotBlank() && last.isNotBlank()) {
              onUpdateName(first, last)
              showChangeNameDialog = false
            }
          },
          colors =
            ButtonDefaults.buttonColors(containerColor = TealButton, contentColor = PureWhite),
        ) {
          Text("Save")
        }
      },
      dismissButton = {
        TextButton(onClick = { showChangeNameDialog = false }) {
          Text("Cancel", color = MutedGreyText)
        }
      },
    )
  }

  if (showPasswordDialog) {
    AlertDialog(
      onDismissRequest = { showPasswordDialog = false },
      containerColor = PureWhite,
      title = { Text("Password & Security", fontWeight = FontWeight.Bold, color = DeepCharcoal) },
      text = {
        Text(
          text =
            "Your BB Studios account is secured with Google Sign-In. You can manage your password, 2-step verification, and account security directly from your Google Account settings.",
          color = MutedGreyText,
          fontSize = 14.sp,
          lineHeight = 20.sp,
        )
      },
      confirmButton = {
        Button(
          onClick = { showPasswordDialog = false },
          colors =
            ButtonDefaults.buttonColors(containerColor = TealButton, contentColor = PureWhite),
        ) {
          Text("OK")
        }
      },
    )
  }
}

@Composable
private fun AccountInfoLine(label: String, value: String) {
  Column(modifier = Modifier.fillMaxWidth()) {
    Text(
      text = label,
      color = FieldLabel,
      fontSize = 14.sp,
      fontWeight = FontWeight.Normal,
    )
    Spacer(modifier = Modifier.height(2.dp))
    Text(
      text = value,
      color = BodyText,
      fontSize = 15.sp,
      fontWeight = FontWeight.Normal,
    )
  }
}

@Composable
private fun TealActionButton(
  text: String,
  enabled: Boolean,
  onClick: () -> Unit,
  modifier: Modifier = Modifier,
) {
  Button(
    onClick = onClick,
    enabled = enabled,
    modifier = modifier.height(60.dp),
    shape = RoundedCornerShape(24.dp),
    colors =
      ButtonDefaults.buttonColors(
        containerColor = TealButton,
        contentColor = PureWhite,
      ),
    contentPadding = PaddingValues(horizontal = 8.dp, vertical = 6.dp),
  ) {
    Text(
      text = text,
      fontSize = 14.sp,
      fontWeight = FontWeight.Medium,
      textAlign = TextAlign.Center,
      lineHeight = 18.sp,
    )
  }
}
