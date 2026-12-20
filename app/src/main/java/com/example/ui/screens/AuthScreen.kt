package com.example.ui.screens

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.credentials.CredentialManager
import com.example.R
import com.example.auth.onGoogleSignInClicked
import com.example.ui.components.BbStudiosLogoMark
import com.example.ui.theme.CardBorder
import com.example.ui.theme.DeepCharcoal
import com.example.ui.theme.ErrorRed
import com.example.ui.theme.GoogleBlue
import com.example.ui.theme.GoogleGreen
import com.example.ui.theme.GoogleRed
import com.example.ui.theme.GoogleYellow
import com.example.ui.theme.InkBlack
import com.example.ui.theme.InputBorder
import com.example.ui.theme.MutedGreyText
import com.example.ui.theme.PureWhite
import com.example.ui.theme.SubtleGreyText

@Composable
fun AuthScreen(
  onAuthSuccess: () -> Unit,
  modifier: Modifier = Modifier,
  onBeforeSignIn: () -> Unit = {},
) {
  val context = LocalContext.current
  val scope = rememberCoroutineScope()
  val credentialManager = remember(context) { CredentialManager.create(context) }

  var isLoading by remember { mutableStateOf(false) }
  var errorMessage by remember { mutableStateOf<String?>(null) }

  fun launchGoogleSignIn() {
    onBeforeSignIn()
    isLoading = true
    errorMessage = null
    onGoogleSignInClicked(
      context = context,
      credentialManager = credentialManager,
      onAuthSuccess = {
        isLoading = false
        onAuthSuccess()
      },
      onAuthError = { msg ->
        isLoading = false
        errorMessage = msg
      },
      scope = scope,
      onAuthCancelled = { detail ->
        isLoading = false
        val normalized = detail?.trim().orEmpty()
        errorMessage =
          if (normalized.isNotEmpty() && !normalized.contains("cancelled by the user", ignoreCase = true) && !normalized.contains("canceled by the user", ignoreCase = true)) {
            context.getString(R.string.auth_sign_in_failed_detail, normalized)
          } else {
            context.getString(R.string.auth_sign_in_cancelled)
          }
      },
    )
  }

  val logoDesc = stringResource(R.string.app_name)
  val signingInDesc = stringResource(R.string.auth_signing_in)

  Box(
    modifier =
      modifier
        .fillMaxSize()
        .background(PureWhite)
        .statusBarsPadding()
        .navigationBarsPadding(),
    contentAlignment = Alignment.Center,
  ) {
    Column(
      modifier =
        Modifier
          .widthIn(max = 440.dp)
          .fillMaxWidth()
          .verticalScroll(rememberScrollState())
          .padding(horizontal = 24.dp, vertical = 32.dp),
      horizontalAlignment = Alignment.CenterHorizontally,
    ) {
      BbStudiosLogoMark(
        modifier =
          Modifier
            .size(64.dp)
            .semantics { contentDescription = logoDesc },
      )

      Spacer(modifier = Modifier.height(20.dp))

      Text(
        text = stringResource(R.string.brand_tagline_upper),
        color = SubtleGreyText,
        fontSize = 11.sp,
        fontWeight = FontWeight.Medium,
        letterSpacing = 3.sp,
      )

      Spacer(modifier = Modifier.height(6.dp))

      Text(
        text = stringResource(R.string.auth_title),
        color = DeepCharcoal,
        fontSize = 26.sp,
        fontWeight = FontWeight.ExtraBold,
        textAlign = TextAlign.Center,
      )

      Spacer(modifier = Modifier.height(8.dp))

      Text(
        text = stringResource(R.string.auth_subtitle),
        color = MutedGreyText,
        fontSize = 15.sp,
        lineHeight = 22.sp,
        textAlign = TextAlign.Center,
      )

      Spacer(modifier = Modifier.height(32.dp))

      Surface(
        modifier = Modifier.fillMaxWidth(),
        shape = RoundedCornerShape(20.dp),
        color = PureWhite,
        border = BorderStroke(1.dp, CardBorder),
      ) {
        Column(
          modifier = Modifier.fillMaxWidth().padding(22.dp),
          horizontalAlignment = Alignment.CenterHorizontally,
        ) {
          OutlinedButton(
            onClick = { launchGoogleSignIn() },
            enabled = !isLoading,
            modifier =
              Modifier
                .fillMaxWidth()
                .height(52.dp)
                .testTag("continue_with_google_button"),
            shape = RoundedCornerShape(12.dp),
            border = BorderStroke(1.dp, InputBorder),
            colors =
              ButtonDefaults.outlinedButtonColors(
                containerColor = PureWhite,
                contentColor = DeepCharcoal,
              ),
            contentPadding = PaddingValues(horizontal = 16.dp),
          ) {
            if (isLoading) {
              CircularProgressIndicator(
                modifier =
                  Modifier
                    .size(20.dp)
                    .semantics { contentDescription = signingInDesc },
                color = InkBlack,
                strokeWidth = 2.dp,
              )
            } else {
              GoogleGLogo(modifier = Modifier.size(18.dp))
              Spacer(modifier = Modifier.width(12.dp))
              Text(
                text = stringResource(R.string.auth_continue_with_google),
                fontSize = 15.sp,
                fontWeight = FontWeight.SemiBold,
                color = DeepCharcoal,
              )
            }
          }

          if (errorMessage != null) {
            Spacer(modifier = Modifier.height(14.dp))
            Text(
              text = errorMessage!!,
              color = ErrorRed,
              fontSize = 13.sp,
              lineHeight = 18.sp,
              textAlign = TextAlign.Center,
            )
          }

          Spacer(modifier = Modifier.height(14.dp))

          Text(
            text = stringResource(R.string.auth_google_note),
            color = MutedGreyText,
            fontSize = 12.sp,
            lineHeight = 18.sp,
            textAlign = TextAlign.Center,
          )
        }
      }
    }
  }
}

@Composable
private fun GoogleGLogo(modifier: Modifier = Modifier) {
  Canvas(modifier = modifier) {
    val strokeWidth = size.minDimension * 0.2f
    val inset = strokeWidth / 2f
    val arcSize = Size(size.width - strokeWidth, size.height - strokeWidth)
    val topLeft = Offset(inset, inset)

    drawArc(
      color = GoogleRed,
      startAngle = 215f,
      sweepAngle = 105f,
      useCenter = false,
      topLeft = topLeft,
      size = arcSize,
      style = Stroke(width = strokeWidth, cap = StrokeCap.Butt),
    )
    drawArc(
      color = GoogleYellow,
      startAngle = 145f,
      sweepAngle = 70f,
      useCenter = false,
      topLeft = topLeft,
      size = arcSize,
      style = Stroke(width = strokeWidth, cap = StrokeCap.Butt),
    )
    drawArc(
      color = GoogleGreen,
      startAngle = 45f,
      sweepAngle = 100f,
      useCenter = false,
      topLeft = topLeft,
      size = arcSize,
      style = Stroke(width = strokeWidth, cap = StrokeCap.Butt),
    )
    drawArc(
      color = GoogleBlue,
      startAngle = -5f,
      sweepAngle = 55f,
      useCenter = false,
      topLeft = topLeft,
      size = arcSize,
      style = Stroke(width = strokeWidth, cap = StrokeCap.Butt),
    )
    drawLine(
      color = GoogleBlue,
      start = Offset(size.width * 0.52f, size.height * 0.5f),
      end = Offset(size.width - inset, size.height * 0.5f),
      strokeWidth = strokeWidth,
    )
  }
}
