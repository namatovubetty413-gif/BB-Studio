package com.example.ui

import android.util.Log
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.google.firebase.Firebase
import com.google.firebase.ai.GenerativeModel
import com.google.firebase.ai.ai
import com.google.firebase.ai.type.QuotaExceededException
import com.google.firebase.ai.type.RequestTimeoutException
import com.google.firebase.ai.type.ServerException
import com.google.firebase.ai.type.ThinkingLevel
import com.google.firebase.ai.type.content
import com.google.firebase.ai.type.generationConfig
import com.google.firebase.ai.type.thinkingConfig
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Job
import kotlinx.coroutines.TimeoutCancellationException
import kotlinx.coroutines.currentCoroutineContext
import kotlinx.coroutines.ensureActive
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.launch
import kotlinx.coroutines.withTimeout

sealed interface AiStudioUiState {
  data object Idle : AiStudioUiState
  data object Loading : AiStudioUiState
  data class Streaming(val text: String) : AiStudioUiState
  data class Success(val text: String) : AiStudioUiState
  data class Error(val message: String) : AiStudioUiState
}

class AiMusicViewModel : ViewModel() {
  private fun createModel(modelName: String, level: ThinkingLevel): GenerativeModel =
    Firebase.ai.generativeModel(
      modelName = modelName,
      generationConfig =
        generationConfig {
          thinkingConfig = thinkingConfig { thinkingLevel = level }
        },
      systemInstruction =
        content {
          text(
            "You are an expert music producer and songwriter for BB Studios. " +
              "Write original, structured, radio-ready song lyrics (with verse/chorus/bridge headers), " +
              "a matching tempo/key and chord progression, and brief studio production notes. " +
              "Keep responses clean, concise, and ready to perform."
          )
        },
    )

  private val primaryModel by lazy {
    // gemini-4-hydrogen defaults to HIGH and rejects MINIMAL with HTTP 400; LOW keeps latency fast.
    createModel("gemini-4-hydrogen", ThinkingLevel.LOW)
  }

  private val fallbackModel by lazy {
    createModel("gemini-3.5-flash-lite", ThinkingLevel.MINIMAL)
  }

  private val _uiState = MutableStateFlow<AiStudioUiState>(AiStudioUiState.Idle)
  val uiState: StateFlow<AiStudioUiState> = _uiState.asStateFlow()

  private var generationJob: Job? = null

  private fun isTransientAiFailure(e: Exception): Boolean {
    if (e is RequestTimeoutException || e is QuotaExceededException) {
      return true
    }
    if (e is ServerException) {
      val message = e.message.orEmpty().lowercase()
      if ("app check" in message || NON_TRANSIENT_HTTP_STATUS_REGEX.containsMatchIn(message)) {
        return false
      }
      return TRANSIENT_HTTP_STATUS_REGEX.containsMatchIn(message) ||
        TRANSIENT_SERVER_ERROR_PHRASES.any { phrase -> phrase in message }
    }
    return false
  }

  private suspend fun <T> runWithFallback(block: suspend (GenerativeModel) -> T): T {
    try {
      return withTimeout(PRIMARY_TIMEOUT_MS) { block(primaryModel) }
    } catch (e: TimeoutCancellationException) {
      currentCoroutineContext().ensureActive()
      Log.w(TAG, "Primary model timed out after ${PRIMARY_TIMEOUT_MS}ms; falling back", e)
    } catch (e: CancellationException) {
      throw e
    } catch (e: Exception) {
      if (!isTransientAiFailure(e)) {
        throw e
      }
      Log.w(TAG, "Primary model hit transient error; falling back", e)
    }
    return withTimeout(FALLBACK_TIMEOUT_MS) { block(fallbackModel) }
  }

  fun generateSongContent(prompt: String) {
    val trimmed = prompt.trim()
    if (trimmed.isEmpty()) return
    generationJob?.cancel()
    generationJob =
      viewModelScope.launch {
        try {
          val fullText =
            runWithFallback { model ->
              _uiState.value = AiStudioUiState.Loading
              val accumulated = StringBuilder()
              model.generateContentStream(trimmed).collect { chunk ->
                val delta = chunk.text
                if (!delta.isNullOrEmpty()) {
                  accumulated.append(delta)
                  _uiState.value = AiStudioUiState.Streaming(accumulated.toString())
                }
              }
              accumulated.toString()
            }
          if (fullText.isNotBlank()) {
            _uiState.value = AiStudioUiState.Success(fullText)
          } else {
            _uiState.value = AiStudioUiState.Error("No response was returned. Please try again.")
          }
        } catch (e: TimeoutCancellationException) {
          Log.e(TAG, "Generation timed out after fallback attempt", e)
          _uiState.value = AiStudioUiState.Error("Generation timed out. Please try again.")
        } catch (e: CancellationException) {
          throw e
        } catch (e: Exception) {
          Log.e(TAG, "Generation failed", e)
          _uiState.value =
            AiStudioUiState.Error(e.localizedMessage ?: "Generation failed. Please try again.")
        }
      }
  }

  private companion object {
    const val TAG = "AiMusicVM"
    const val PRIMARY_TIMEOUT_MS = 25_000L
    const val FALLBACK_TIMEOUT_MS = 35_000L
    val TRANSIENT_HTTP_STATUS_REGEX = Regex("\\b(?:429|503|504)\\b")
    val NON_TRANSIENT_HTTP_STATUS_REGEX = Regex("\\b(?:400|401|403)\\b")
    val TRANSIENT_SERVER_ERROR_PHRASES =
      listOf(
        "unavailable",
        "overloaded",
        "high demand",
        "resource exhausted",
        "resource_exhausted",
        "quota",
        "rate limit",
        "too many requests",
        "deadline exceeded",
      )
  }
}
