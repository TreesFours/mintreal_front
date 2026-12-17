package com.example.mistreal_mini.data.repository

import com.example.mistreal_mini.data.Resource
import com.example.mistreal_mini.data.api.AvatarTurnRequest
import com.example.mistreal_mini.data.api.EndAvatarSessionRequest
import com.example.mistreal_mini.data.api.LiveAvatarApiService
import com.example.mistreal_mini.data.api.StartAvatarSessionRequest
import com.example.mistreal_mini.data.safeApiCall
import com.example.mistreal_mini.util.DeviceIdProvider
import javax.inject.Inject
import javax.inject.Singleton

data class AvatarSession(val sessionId: String, val liveKitUrl: String, val liveKitToken: String)

@Singleton
class LiveAvatarRepository @Inject constructor(
    private val api: LiveAvatarApiService,
    private val deviceIdProvider: DeviceIdProvider
) {
    suspend fun startSession(): Resource<AvatarSession> = safeApiCall("Failed to start Live Avatar session") {
        val response = api.startSession(StartAvatarSessionRequest(deviceIdProvider.deviceId))
        if (response.success && response.sessionId != null && response.liveKitUrl != null && response.liveKitToken != null) {
            Resource.Success(AvatarSession(response.sessionId, response.liveKitUrl, response.liveKitToken))
        } else {
            Resource.Error(response.error ?: "Failed to start Live Avatar session")
        }
    }

    /** Returns HeyGen's own estimate of how long the avatar will take to finish speaking this turn, in ms. */
    suspend fun sendTurn(sessionId: String, text: String): Resource<Long> = safeApiCall("Failed to send turn") {
        val response = api.sendTurn(AvatarTurnRequest(sessionId, text))
        if (response.success) Resource.Success(response.durationMs) else Resource.Error(response.error ?: "Failed to send turn")
    }

    suspend fun endSession(sessionId: String): Resource<Unit> = safeApiCall("Failed to end session") {
        val response = api.endSession(EndAvatarSessionRequest(sessionId))
        if (response.success) Resource.Success(Unit) else Resource.Error(response.error ?: "Failed to end session")
    }
}
