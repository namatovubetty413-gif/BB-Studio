package com.example.spotify

import android.util.Base64
import com.example.BuildConfig
import java.util.concurrent.TimeUnit
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import okhttp3.OkHttpClient
import okhttp3.logging.HttpLoggingInterceptor
import retrofit2.HttpException
import retrofit2.Retrofit
import retrofit2.converter.moshi.MoshiConverterFactory

class SpotifyMissingCredentialsException :
  IllegalStateException(
    "Spotify credentials are not configured. Add SPOTIFY_CLIENT_ID and SPOTIFY_CLIENT_SECRET in the AI Studio Secrets panel."
  )

class SpotifyRepository {
  private val httpClient: OkHttpClient by lazy {
    val logging =
      HttpLoggingInterceptor().apply {
        redactHeader("Authorization")
        // Never log bodies so client credentials and access tokens are never written to logcat.
        level =
          if (BuildConfig.DEBUG) HttpLoggingInterceptor.Level.BASIC
          else HttpLoggingInterceptor.Level.NONE
      }
    OkHttpClient.Builder()
      .connectTimeout(15, TimeUnit.SECONDS)
      .readTimeout(20, TimeUnit.SECONDS)
      .addInterceptor(logging)
      .build()
  }

  private val authService: SpotifyAuthService by lazy {
    Retrofit.Builder()
      .baseUrl("https://accounts.spotify.com/")
      .client(httpClient)
      .addConverterFactory(MoshiConverterFactory.create())
      .build()
      .create(SpotifyAuthService::class.java)
  }

  private val apiService: SpotifyApiService by lazy {
    Retrofit.Builder()
      .baseUrl("https://api.spotify.com/")
      .client(httpClient)
      .addConverterFactory(MoshiConverterFactory.create())
      .build()
      .create(SpotifyApiService::class.java)
  }

  private val tokenMutex = Mutex()
  private var cachedToken: String? = null
  private var tokenExpiryTime: Long = 0L

  fun hasConfiguredCredentials(): Boolean {
    val clientId = BuildConfig.SPOTIFY_CLIENT_ID.trim()
    val clientSecret = BuildConfig.SPOTIFY_CLIENT_SECRET.trim()
    return clientId.isNotEmpty() &&
      clientId != PLACEHOLDER_CLIENT_ID &&
      clientSecret.isNotEmpty() &&
      clientSecret != PLACEHOLDER_CLIENT_SECRET
  }

  private suspend fun getAccessToken(forceRefresh: Boolean = false): String =
    tokenMutex.withLock {
      val now = System.currentTimeMillis()
      val current = cachedToken
      if (!forceRefresh && !current.isNullOrBlank() && now < tokenExpiryTime) {
        return current
      }

      if (!hasConfiguredCredentials()) {
        throw SpotifyMissingCredentialsException()
      }

      val clientId = BuildConfig.SPOTIFY_CLIENT_ID.trim()
      val clientSecret = BuildConfig.SPOTIFY_CLIENT_SECRET.trim()
      val encoded =
        Base64.encodeToString("$clientId:$clientSecret".toByteArray(Charsets.UTF_8), Base64.NO_WRAP)
      val response = authService.getToken("Basic $encoded")
      cachedToken = response.accessToken
      tokenExpiryTime = System.currentTimeMillis() + (response.expiresIn.toLong() * 1000L) - 30_000L
      response.accessToken
    }

  suspend fun searchTracks(query: String): Result<List<SpotifyTrack>> {
    val trimmed = query.trim()
    if (trimmed.isEmpty()) return Result.success(emptyList())
    return try {
      val token = getAccessToken()
      val response = apiService.searchTracks("Bearer $token", trimmed)
      Result.success(response.tracks?.items.orEmpty())
    } catch (e: CancellationException) {
      throw e
    } catch (e: HttpException) {
      if (e.code() == 401) {
        try {
          val refreshed = getAccessToken(forceRefresh = true)
          val response = apiService.searchTracks("Bearer $refreshed", trimmed)
          return Result.success(response.tracks?.items.orEmpty())
        } catch (retryCancel: CancellationException) {
          throw retryCancel
        } catch (_: Exception) {
          // Fall through to error reporting below
        }
      }
      val bodyText =
        try {
          e.response()?.errorBody()?.string()?.trim()
        } catch (_: Exception) {
          null
        }
      val message =
        when {
          !bodyText.isNullOrBlank() && bodyText.contains("Active premium subscription required", ignoreCase = true) ->
            "Active Spotify Premium subscription required for the Spotify Developer account that owns this app (developer.spotify.com). When subscription status changes, Spotify can take a few hours to enable search."
          !bodyText.isNullOrBlank() -> bodyText
          e.code() == 403 ->
            "Spotify 403: Forbidden. Spotify requires an active Premium subscription on the developer account that created this app."
          else -> "Spotify request failed (HTTP ${e.code()})."
        }
      cachedToken = null
      Result.failure(Exception(message))
    } catch (e: Exception) {
      Result.failure(e)
    }
  }

  private companion object {
    const val PLACEHOLDER_CLIENT_ID = "YOUR_SPOTIFY_CLIENT_ID"
    const val PLACEHOLDER_CLIENT_SECRET = "YOUR_SPOTIFY_CLIENT_SECRET"
  }
}
