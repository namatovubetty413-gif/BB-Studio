package com.example.spotify

import androidx.annotation.Keep
import com.squareup.moshi.Json
import com.squareup.moshi.JsonClass

@Keep
@JsonClass(generateAdapter = true)
data class SpotifyTokenResponse(
  @Json(name = "access_token") val accessToken: String,
  @Json(name = "token_type") val tokenType: String,
  @Json(name = "expires_in") val expiresIn: Int,
)

@Keep
@JsonClass(generateAdapter = true)
data class SpotifySearchResponse(
  @Json(name = "tracks") val tracks: SpotifyTracksPage?,
)

@Keep
@JsonClass(generateAdapter = true)
data class SpotifyTracksPage(
  @Json(name = "items") val items: List<SpotifyTrack>?,
)

@Keep
@JsonClass(generateAdapter = true)
data class SpotifyTrack(
  @Json(name = "id") val id: String,
  @Json(name = "name") val name: String,
  @Json(name = "artists") val artists: List<SpotifyArtist>?,
  @Json(name = "album") val album: SpotifyAlbum?,
  @Json(name = "duration_ms") val durationMs: Int?,
  @Json(name = "preview_url") val previewUrl: String?,
  @Json(name = "external_urls") val externalUrls: Map<String, String>?,
)

@Keep
@JsonClass(generateAdapter = true)
data class SpotifyArtist(
  @Json(name = "name") val name: String,
)

@Keep
@JsonClass(generateAdapter = true)
data class SpotifyAlbum(
  @Json(name = "name") val name: String,
  @Json(name = "images") val images: List<SpotifyImage>?,
)

@Keep
@JsonClass(generateAdapter = true)
data class SpotifyImage(
  @Json(name = "url") val url: String,
)
