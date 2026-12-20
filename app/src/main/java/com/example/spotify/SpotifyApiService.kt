package com.example.spotify

import retrofit2.http.Field
import retrofit2.http.FormUrlEncoded
import retrofit2.http.GET
import retrofit2.http.Header
import retrofit2.http.POST
import retrofit2.http.Query

interface SpotifyAuthService {
  @FormUrlEncoded
  @POST("api/token")
  suspend fun getToken(
    @Header("Authorization") authorization: String,
    @Field("grant_type") grantType: String = "client_credentials",
  ): SpotifyTokenResponse
}

interface SpotifyApiService {
  @GET("v1/search")
  suspend fun searchTracks(
    @Header("Authorization") authorization: String,
    @Query("q") query: String,
    @Query("type") type: String = "track",
    @Query("limit") limit: Int = 20,
  ): SpotifySearchResponse
}
