package com.example.mistreal_mini.data.repository

import com.example.mistreal_mini.data.Resource
import com.example.mistreal_mini.data.api.StockVideoApiService
import com.example.mistreal_mini.data.api.StockVideoItem
import com.example.mistreal_mini.data.safeApiCall
import javax.inject.Inject
import javax.inject.Singleton

@Singleton
class StockVideoRepository @Inject constructor(
    private val api: StockVideoApiService
) {
    suspend fun search(query: String): Resource<List<StockVideoItem>> = safeApiCall("Online video search error") {
        val response = api.searchStockVideos(query)
        if (response.success) Resource.Success(response.items) else Resource.Error(response.error ?: "Search failed")
    }
}
