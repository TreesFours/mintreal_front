package com.example.mistreal_mini.data.api

import retrofit2.http.GET
import retrofit2.http.Query

/** Real, licensed, genuinely-downloadable stock video search (Pexels) — the legitimate alternative to YouTube (which never provides a real file) for pulling a video into the editor. */
interface StockVideoApiService {
    @GET("api/videos/stock-search")
    suspend fun searchStockVideos(@Query("q") query: String): StockVideoSearchResponse
}

data class StockVideoItem(
    val id: Int,
    val thumbnailUrl: String? = null,
    val durationSeconds: Int = 0,
    val width: Int = 0,
    val height: Int = 0,
    val downloadUrl: String
)

data class StockVideoSearchResponse(
    val success: Boolean,
    val items: List<StockVideoItem> = emptyList(),
    val error: String? = null
)
