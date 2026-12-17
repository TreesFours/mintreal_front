package com.example.mistreal_mini.data.api

import retrofit2.http.Body
import retrofit2.http.POST

/** Live AI Video Avatar session control — /api/live-avatar. The session's real API key never reaches this client, only the LiveKit room url/token needed to join the video stream directly. */
interface LiveAvatarApiService {

    @POST("api/live-avatar/session/start")
    suspend fun startSession(@Body request: StartAvatarSessionRequest): StartAvatarSessionResponse

    @POST("api/live-avatar/session/turn")
    suspend fun sendTurn(@Body request: AvatarTurnRequest): AvatarTurnResponse

    @POST("api/live-avatar/session/end")
    suspend fun endSession(@Body request: EndAvatarSessionRequest): EndAvatarSessionResponse
}

data class StartAvatarSessionRequest(val deviceId: String)

data class StartAvatarSessionResponse(
    val success: Boolean,
    val sessionId: String? = null,
    val liveKitUrl: String? = null,
    val liveKitToken: String? = null,
    val error: String? = null
)

data class AvatarTurnRequest(val sessionId: String, val text: String)

data class AvatarTurnResponse(
    val success: Boolean,
    val durationMs: Long = 0,
    val error: String? = null
)

data class EndAvatarSessionRequest(val sessionId: String)

data class EndAvatarSessionResponse(val success: Boolean, val error: String? = null)
