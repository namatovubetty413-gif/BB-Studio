package com.example.ui.screens

import android.content.ClipData
import android.content.ClipboardManager
import android.content.Context
import android.widget.Toast
import androidx.activity.compose.BackHandler
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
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
import androidx.compose.foundation.text.selection.SelectionContainer
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.AutoAwesome
import androidx.compose.material.icons.outlined.ContentCopy
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.OutlinedTextFieldDefaults
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalFocusManager
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewmodel.compose.viewModel
import com.example.R
import com.example.ui.AiMusicViewModel
import com.example.ui.AiStudioUiState
import com.example.ui.theme.CardBorder
import com.example.ui.theme.DeepCharcoal
import com.example.ui.theme.ErrorRed
import com.example.ui.theme.InkBlack
import com.example.ui.theme.InputBorder
import com.example.ui.theme.MutedGreyText
import com.example.ui.theme.PureWhite
import com.example.ui.theme.SoftWhite
import com.example.ui.theme.SubtleGreyText

@Composable
fun AiAssistantScreen(
  onBackToHome: () -> Unit,
  hasMiniPlayer: Boolean,
  modifier: Modifier = Modifier,
  viewModel: AiMusicViewModel = viewModel(),
) {
  BackHandler(onBack = onBackToHome)

  val context = LocalContext.current
  val focusManager = LocalFocusManager.current
  var promptText by rememberSaveable { mutableStateOf("") }
  val uiState by viewModel.uiState.collectAsStateWithLifecycle()
  val isBusy = uiState is AiStudioUiState.Loading || uiState is AiStudioUiState.Streaming
  val copiedLabel = stringResource(R.string.ai_copied)
  val draftLabel = stringResource(R.string.ai_result_title)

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
            top = 20.dp,
            bottom = if (hasMiniPlayer) 112.dp else 40.dp,
          ),
    ) {
      Text(
        text = stringResource(R.string.ai_title),
        color = DeepCharcoal,
        fontSize = 26.sp,
        fontWeight = FontWeight.ExtraBold,
      )
      Spacer(modifier = Modifier.height(4.dp))
      Text(
        text = stringResource(R.string.ai_subtitle),
        color = MutedGreyText,
        fontSize = 14.sp,
        lineHeight = 20.sp,
      )

      Spacer(modifier = Modifier.height(20.dp))

      OutlinedTextField(
        value = promptText,
        onValueChange = { promptText = it },
        label = { Text(stringResource(R.string.ai_prompt_label)) },
        placeholder = {
          Text(
            text = stringResource(R.string.ai_prompt_placeholder),
            color = SubtleGreyText,
          )
        },
        modifier = Modifier.fillMaxWidth().testTag("ai_prompt_input"),
        shape = RoundedCornerShape(14.dp),
        minLines = 3,
        maxLines = 6,
        colors =
          OutlinedTextFieldDefaults.colors(
            focusedBorderColor = InkBlack,
            unfocusedBorderColor = InputBorder,
            focusedLabelColor = InkBlack,
            cursorColor = InkBlack,
            focusedTextColor = DeepCharcoal,
            unfocusedTextColor = DeepCharcoal,
          ),
      )

      Spacer(modifier = Modifier.height(14.dp))

      Button(
        onClick = {
          focusManager.clearFocus()
          viewModel.generateSongContent(promptText)
        },
        enabled = !isBusy && promptText.isNotBlank(),
        modifier = Modifier.fillMaxWidth().height(50.dp).testTag("ai_generate_button"),
        shape = RoundedCornerShape(50),
        colors = ButtonDefaults.buttonColors(containerColor = InkBlack, contentColor = PureWhite),
      ) {
        if (isBusy) {
          CircularProgressIndicator(
            color = PureWhite,
            modifier = Modifier.size(18.dp),
            strokeWidth = 2.dp,
          )
          Spacer(modifier = Modifier.width(10.dp))
          Text(
            text = stringResource(R.string.ai_generating),
            fontSize = 15.sp,
            fontWeight = FontWeight.Bold,
          )
        } else {
          Icon(
            imageVector = Icons.Outlined.AutoAwesome,
            contentDescription = null,
            modifier = Modifier.size(18.dp),
          )
          Spacer(modifier = Modifier.width(8.dp))
          Text(
            text = stringResource(R.string.ai_generate_button),
            fontSize = 15.sp,
            fontWeight = FontWeight.Bold,
          )
        }
      }

      Spacer(modifier = Modifier.height(24.dp))

      when (val state = uiState) {
        is AiStudioUiState.Idle -> Unit
        is AiStudioUiState.Loading -> {
          Box(
            modifier = Modifier.fillMaxWidth().padding(vertical = 36.dp),
            contentAlignment = Alignment.Center,
          ) {
            CircularProgressIndicator(color = InkBlack, strokeWidth = 2.5.dp)
          }
        }
        is AiStudioUiState.Error -> {
          Surface(
            modifier = Modifier.fillMaxWidth(),
            shape = RoundedCornerShape(14.dp),
            color = SoftWhite,
            border = BorderStroke(1.dp, ErrorRed.copy(alpha = 0.35f)),
          ) {
            Text(
              text = state.message,
              color = ErrorRed,
              fontSize = 14.sp,
              lineHeight = 20.sp,
              modifier = Modifier.padding(16.dp),
            )
          }
        }
        is AiStudioUiState.Streaming,
        is AiStudioUiState.Success -> {
          val text =
            when (state) {
              is AiStudioUiState.Streaming -> state.text
              is AiStudioUiState.Success -> state.text
              else -> ""
            }
          val isComplete = state is AiStudioUiState.Success
          Surface(
            modifier = Modifier.fillMaxWidth(),
            shape = RoundedCornerShape(16.dp),
            color = SoftWhite,
            border = BorderStroke(1.dp, CardBorder),
          ) {
            Column(modifier = Modifier.fillMaxWidth().padding(16.dp)) {
              Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically,
              ) {
                Text(
                  text = draftLabel,
                  color = DeepCharcoal,
                  fontSize = 16.sp,
                  fontWeight = FontWeight.Bold,
                )
                if (isComplete) {
                  IconButton(
                    onClick = {
                      val clipboard =
                        context.getSystemService(Context.CLIPBOARD_SERVICE) as? ClipboardManager
                      clipboard?.setPrimaryClip(ClipData.newPlainText(draftLabel, text))
                      Toast.makeText(context, copiedLabel, Toast.LENGTH_SHORT).show()
                    },
                    modifier = Modifier.testTag("ai_copy_button"),
                  ) {
                    Icon(
                      imageVector = Icons.Outlined.ContentCopy,
                      contentDescription = stringResource(R.string.ai_copy_desc),
                      tint = InkBlack,
                      modifier = Modifier.size(20.dp),
                    )
                  }
                }
              }
              Spacer(modifier = Modifier.height(6.dp))
              SelectionContainer {
                Text(
                  text = text,
                  color = DeepCharcoal,
                  fontSize = 14.sp,
                  lineHeight = 22.sp,
                )
              }
            }
          }
        }
      }
    }
  }
}
