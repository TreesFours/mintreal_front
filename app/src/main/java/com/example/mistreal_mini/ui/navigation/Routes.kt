package com.example.mistreal_mini.ui.navigation

import java.net.URLEncoder

/**
 * Route templates (for NavHost `composable(...)` registration) and builders
 * (for `navController.navigate(...)` call sites) for every destination.
 * Centralizes the encode/decode and query-string construction that used to
 * be hand-built at each call site in MainActivity.kt.
 */
object Routes {
    const val SPLASH = "splash"
    const val BOOT = "boot"
    const val ONBOARDING = "onboarding"
    const val AUTH = "auth"
    const val CHAT_TEMPLATE = "chat?initialProvider={initialProvider}"
    const val SUBSCRIPTION = "subscription"
    const val ARCHIVE = "archive"
    const val CONNECTIONS = "connections"
    const val DASHBOARD = "dashboard"
    const val DASHBOARD_TEMPLATE = "dashboard?startTab={startTab}"
    const val SETTINGS_TEMPLATE = "settings?section={section}"
    const val SETTINGS = "settings"
    const val NEEDS = "needs"
    const val VIDEO_EDITOR = "video_editor"
    const val VIDEO_EDITOR_TEMPLATE = "video_editor?initialUri={initialUri}"
    const val PENDING_REVIEWS = "pending_reviews"
    const val OWNER_PROFILE_TEMPLATE =
        "owner_profile/{revieweeDeviceId}?ownerName={ownerName}&ownerPhotoUrl={ownerPhotoUrl}&businessId={businessId}"
    const val MARKET = "market"
    const val WATCH_HOST_TEMPLATE = "watch_host?contextType={contextType}&contextId={contextId}"
    const val WATCH_HOST_BASE = "watch_host"
    const val WATCH_VIEWER_TEMPLATE = "watch_viewer?sessionId={sessionId}"
    const val WATCH_VIEWER_BASE = "watch_viewer"
    const val GUARDIAN_ALERTS = "guardian_alerts"
    const val BUSINESS_HUB = "business_hub"
    const val BUSINESS_MEETUPS = "business_meetups"
    const val COMFORT_MEET_TEMPLATE = "comfort_meet/{meetupId}"
    const val BUSINESS_DISCOVERY = "business_discovery"
    const val BUSINESS_DETAIL_TEMPLATE = "business_detail/{businessId}"
    const val BUSINESS_SELLER = "business_seller"
    const val BUSINESS_ADVERTISE = "business_advertise"
    const val BUSINESS_ADS_TEMPLATE = "business_ads/{businessId}?connectedAdPlatforms={connectedAdPlatforms}"
    const val GAMES = "games"
    const val HEART_RATE = "heart_rate"
    const val HEALTH_HUB = "health_hub"
    const val POSTURE_CHECK = "posture_check"
    const val SKIN_PHOTO_TIMELINE = "skin_photo_timeline"
    const val LIBRARY_SEARCH = "library_search"
    const val PDF_VIEWER_TEMPLATE = "pdf_viewer?title={title}&pdfUrl={pdfUrl}"
    const val BROWSER_TEMPLATE = "browser?url={url}"
    const val BROWSER_SETTINGS = "browser_settings"
    const val PLAYER_TEMPLATE = "player?videoId={videoId}"
    const val PLAYER_BASE = "player"
    const val SKY_MEASURE_TEMPLATE = "sky_measure?bodyId={bodyId}&bodyName={bodyName}"
    const val SKY_MEASURE_BASE = "sky_measure"
    const val GAME_PLAY_TEMPLATE = "game_play?title={title}&playUrl={playUrl}"
    const val NATIVE_GAME_TEMPLATE = "native_game?title={title}"
    const val CALL_TEMPLATE = "call?calleeDeviceId={calleeDeviceId}&callId={callId}&callerDeviceId={callerDeviceId}"
    const val CALL_BASE = "call"
    const val LIVE_AI = "live_ai"
    const val LIVE_AVATAR = "live_avatar"
    const val EMAIL = "email"
    const val EMAIL_COMPOSE = "email_compose"
    const val EMAIL_MESSAGE_TEMPLATE = "email_message/{uid}"

    private fun encode(s: String) = URLEncoder.encode(s, "UTF-8")

    fun chat(initialProvider: String? = null) =
        if (initialProvider != null) "chat?initialProvider=${encode(initialProvider)}" else "chat"

    // startTab is a name ("intel"/"map"/"reels"/"dispatch"), not a raw index —
    // DashboardScreen's own tab indices shift depending on persona (Architect
    // mode inserts an extra tab before Dispatch), so only DashboardScreen
    // itself should ever translate a name into the real index.
    fun dashboard(startTab: String? = null) =
        if (startTab != null) "dashboard?startTab=${encode(startTab)}" else "dashboard"

    fun browser(url: String? = null) =
        if (url != null) "browser?url=${encode(url)}" else "browser"

    fun videoEditor(initialUri: String? = null) =
        if (initialUri != null) "video_editor?initialUri=${encode(initialUri)}" else "video_editor"

    fun player(videoId: String? = null) =
        if (videoId != null) "player?videoId=${encode(videoId)}" else "player"

    fun skyMeasure(bodyId: String? = null, bodyName: String? = null): String {
        if (bodyId == null) return "sky_measure"
        var route = "sky_measure?bodyId=${encode(bodyId)}"
        bodyName?.let { route += "&bodyName=${encode(it)}" }
        return route
    }

    // section pre-expands the matching SettingsSection (LocalSettingsAccordionState)
    // instead of landing on a long collapsed list -- e.g. settings(section = "BROWSER").
    fun settings(section: String? = null) =
        if (section != null) "settings?section=${encode(section)}" else "settings"

    fun ownerProfile(
        deviceId: String,
        ownerName: String? = null,
        ownerPhotoUrl: String? = null,
        businessId: String? = null
    ): String {
        var route = "owner_profile/${encode(deviceId)}"
        val params = mutableListOf<String>()
        businessId?.let { params += "businessId=${encode(it)}" }
        ownerName?.let { params += "ownerName=${encode(it)}" }
        ownerPhotoUrl?.let { params += "ownerPhotoUrl=${encode(it)}" }
        if (params.isNotEmpty()) route += "?" + params.joinToString("&")
        return route
    }

    fun watchHost(contextType: String = "standalone", contextId: String? = null): String {
        var route = "watch_host?contextType=${encode(contextType)}"
        contextId?.let { route += "&contextId=${encode(it)}" }
        return route
    }

    fun watchViewer(sessionId: String) = "watch_viewer?sessionId=${encode(sessionId)}"

    fun comfortMeet(meetupId: Int) = "comfort_meet/$meetupId"

    fun outgoingCall(calleeDeviceId: String) = "call?calleeDeviceId=${encode(calleeDeviceId)}"

    fun incomingCall(callId: String, callerDeviceId: String) =
        "call?callId=${encode(callId)}&callerDeviceId=${encode(callerDeviceId)}"

    fun businessDetail(businessId: String) = "business_detail/$businessId"

    fun businessAds(businessId: String, connectedAdPlatforms: List<String>) =
        "business_ads/$businessId?connectedAdPlatforms=${encode(connectedAdPlatforms.joinToString(","))}"

    fun gamePlay(title: String, playUrl: String) = "game_play?title=${encode(title)}&playUrl=${encode(playUrl)}"

    fun nativeGame(title: String) = "native_game?title=${encode(title)}"

    fun pdfViewer(title: String, pdfUrl: String) = "pdf_viewer?title=${encode(title)}&pdfUrl=${encode(pdfUrl)}"

    fun emailMessage(uid: Int) = "email_message/$uid"
}
