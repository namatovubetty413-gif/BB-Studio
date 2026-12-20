package com.example.ui

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.example.spotify.SpotifyMissingCredentialsException
import com.example.spotify.SpotifyRepository
import com.example.spotify.SpotifyTrack
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Job
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.launch

class SpotifySearchViewModel
@JvmOverloads
constructor(
  private val repository: SpotifyRepository = SpotifyRepository(),
) : ViewModel() {
  private val _uiState = MutableStateFlow<UiState<List<SpotifyTrack>>>(UiState.Success(emptyList()))
  val uiState: StateFlow<UiState<List<SpotifyTrack>>> = _uiState.asStateFlow()

  private val _isMissingCredentials = MutableStateFlow(!repository.hasConfiguredCredentials())
  val isMissingCredentials: StateFlow<Boolean> = _isMissingCredentials.asStateFlow()

  private val _searchQuery = MutableStateFlow(DEFAULT_QUERY)
  val searchQuery: StateFlow<String> = _searchQuery.asStateFlow()

  private var searchJob: Job? = null

  init {
    if (repository.hasConfiguredCredentials()) {
      search(DEFAULT_QUERY)
    } else {
      _uiState.value =
        UiState.Error("Spotify API credentials are not configured yet.")
    }
  }

  fun updateQuery(query: String) {
    _searchQuery.value = query
  }

  fun search(query: String = _searchQuery.value) {
    val trimmed = query.trim()
    if (trimmed.isEmpty()) return
    _searchQuery.value = query
    searchJob?.cancel()
    searchJob =
      viewModelScope.launch {
        _uiState.value = UiState.Loading
        try {
          val result = repository.searchTracks(trimmed)
          result
            .onSuccess { tracks ->
              _isMissingCredentials.value = false
              _uiState.value = UiState.Success(tracks)
            }
            .onFailure { err ->
              _isMissingCredentials.value = err is SpotifyMissingCredentialsException
              _uiState.value =
                UiState.Error(err.localizedMessage ?: "Failed to search Spotify catalog.")
            }
        } catch (e: CancellationException) {
          throw e
        }
      }
  }

  private companion object {
    const val DEFAULT_QUERY = "Afrobeats"
  }
}
