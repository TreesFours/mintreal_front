package com.example.mistreal_mini.data.local

import android.content.Context
import androidx.datastore.core.DataStore
import androidx.datastore.preferences.core.Preferences
import androidx.datastore.preferences.core.booleanPreferencesKey
import androidx.datastore.preferences.core.edit
import androidx.datastore.preferences.preferencesDataStore
import dagger.hilt.android.qualifiers.ApplicationContext
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.map
import javax.inject.Inject
import javax.inject.Singleton

private val Context.dataStore: DataStore<Preferences> by preferencesDataStore(name = "settings")

@Singleton
class PreferenceManager @Inject constructor(
    @ApplicationContext private val context: Context
) {
    private val ONBOARDED_KEY = booleanPreferencesKey("is_onboarded")
    private val SOCIAL_SYNC_ENABLED_KEY = booleanPreferencesKey("social_sync_enabled")
    private val AUTO_APPROVE_ACTIONS_KEY = booleanPreferencesKey("auto_approve_actions")
    private val USER_NAME_KEY = androidx.datastore.preferences.core.stringPreferencesKey("user_name")
    private val AI_PERSONA_KEY = androidx.datastore.preferences.core.stringPreferencesKey("ai_persona")
    // Where the "AI" tag gets stamped on AI-generated images before they're
    // saved/shared — one of "center", "top", "bottom", "left", "right".
    // Survives the image leaving the app entirely (posted elsewhere), since
    // it's baked into the pixels at save time, not an in-app overlay.
    private val AI_TAG_POSITION_KEY = androidx.datastore.preferences.core.stringPreferencesKey("ai_tag_position")
    private val AI_CUSTOM_NAME_KEY = androidx.datastore.preferences.core.stringPreferencesKey("ai_custom_name")
    private val AI_AUDIENCE_KEY = androidx.datastore.preferences.core.stringPreferencesKey("ai_audience")
    private val AUTO_REPLY_DELAY_KEY = androidx.datastore.preferences.core.intPreferencesKey("auto_reply_delay")
    private val IS_PRO_KEY = booleanPreferencesKey("is_pro")
    private val GUARDIAN_ENABLED_KEY = booleanPreferencesKey("guardian_enabled")
    private val YOUTUBE_IN_PLAYER_ENABLED_KEY = booleanPreferencesKey("youtube_in_player_enabled")
    private val SKY_MEASURE_UNIT_KEY = androidx.datastore.preferences.core.stringPreferencesKey("sky_measure_unit") // "m", "ft", "mi"
    private val SKY_MEASURE_SCALE_KEY = androidx.datastore.preferences.core.floatPreferencesKey("sky_measure_scale_per_degree")
    private val SKY_MEASURE_COLOR_KEY = androidx.datastore.preferences.core.stringPreferencesKey("sky_measure_color") // hex ARGB, e.g. "#FF00E5FF"
    // Same per-tool unit preference shape as Sky Measure above, repeated
    // for the three other distance-displaying tools. "m", "ft", "mi", "km".
    private val MAP_MEASURE_UNIT_KEY = androidx.datastore.preferences.core.stringPreferencesKey("map_measure_unit")
    private val SURVEY_UNIT_KEY = androidx.datastore.preferences.core.stringPreferencesKey("survey_unit")
    private val ARCHITECTURE_UNIT_KEY = androidx.datastore.preferences.core.stringPreferencesKey("architecture_unit")
    private val AI_AUTO_SEND_KEY = booleanPreferencesKey("ai_auto_send_enabled")
    private val VOICE_NOTE_AUTOPLAY_KEY = booleanPreferencesKey("voice_note_autoplay")
    private val EMERGENCY_CONTACTS_KEY = androidx.datastore.preferences.core.stringPreferencesKey("emergency_contacts")
    private val LOCATION_ENABLED_KEY = booleanPreferencesKey("location_enabled")
    private val TTS_ENABLED_KEY = booleanPreferencesKey("tts_enabled")
    // Default false so end users never see raw backend network errors as notifications.
    private val ERROR_NOTIFICATIONS_ENABLED_KEY = booleanPreferencesKey("error_notifications_enabled")
    private val DISASTER_LOCATION_SHARING_ENABLED_KEY = booleanPreferencesKey("disaster_location_sharing_enabled")
    private val DISASTER_CHECKIN_INTERVAL_HOURS_KEY = androidx.datastore.preferences.core.intPreferencesKey("disaster_checkin_interval_hours")
    private val LOCATION_SHARING_AI_KEY = booleanPreferencesKey("location_sharing_ai_enabled")
    private val ORIENTATION_SHARING_AI_KEY = booleanPreferencesKey("orientation_sharing_ai_enabled")
    private val BYOK_CLOUD_BACKUP_ENABLED_KEY = booleanPreferencesKey("byok_cloud_backup_enabled")
    // Default false — the existing play/delete/trim/send preview step stays
    // the default behavior; this is an opt-in fast path for the manual mic
    // button only (hands-free/Conversation Mode already always auto-sends).
    private val VOICE_AUTO_SEND_ON_RELEASE_KEY = booleanPreferencesKey("voice_auto_send_on_release")
    private val CALL_RINGTONE_ENABLED_KEY = booleanPreferencesKey("call_ringtone_enabled")
    private val STT_ENABLED_KEY = booleanPreferencesKey("stt_enabled")
    private val TTS_VOICE_NAME_KEY = androidx.datastore.preferences.core.stringPreferencesKey("tts_voice_name")
    private val VOICE_FX_PRESET_KEY = androidx.datastore.preferences.core.stringPreferencesKey("voice_fx_preset")
    private val VOICE_FX_CUSTOM_PITCH_KEY = androidx.datastore.preferences.core.floatPreferencesKey("voice_fx_custom_pitch")
    private val CUSTOM_PERSONAS_KEY = androidx.datastore.preferences.core.stringPreferencesKey("custom_personas")
    private val CUSTOM_AUDIENCES_KEY = androidx.datastore.preferences.core.stringPreferencesKey("custom_audiences")
    private val RANDOM_PERSONA_FREQ_KEY = androidx.datastore.preferences.core.stringPreferencesKey("random_persona_freq") // "off", "often", "rarely"
    private val LAST_PERSONA_ROTATION_AT_KEY = androidx.datastore.preferences.core.longPreferencesKey("last_persona_rotation_at")
    private val SUPPORTIVE_TRUTH_TELLER_KEY = booleanPreferencesKey("supportive_truth_teller_enabled")
    private val WELLNESS_SHIELD_KEY = booleanPreferencesKey("wellness_shield_enabled")
    private val PROACTIVE_NUDGE_KEY = booleanPreferencesKey("proactive_nudge_enabled")
    private val INTELLIGENCE_SPARK_KEY = booleanPreferencesKey("intelligence_spark_enabled")
    private val PERSISTENT_SCENE_MODE_KEY = booleanPreferencesKey("persistent_scene_mode_enabled")
    private val DEFAULT_TRANSLATION_LANG_KEY = androidx.datastore.preferences.core.stringPreferencesKey("default_translation_lang")
    private val LAST_WEATHER_BRIEFING_DATE_KEY = androidx.datastore.preferences.core.stringPreferencesKey("last_weather_briefing_date")
    private val COMMUNITY_FEED_PLATFORMS_KEY = androidx.datastore.preferences.core.stringPreferencesKey("community_feed_platforms")
    private val CONVERSATION_COUNTER_KEY = androidx.datastore.preferences.core.intPreferencesKey("conversation_counter")
    private val THEME_MODE_KEY = androidx.datastore.preferences.core.stringPreferencesKey("theme_mode") // "fire", "sand", "auto"
    private val CHAT_INPUT_STYLE_KEY = androidx.datastore.preferences.core.stringPreferencesKey("chat_input_style") // "FLOATING_BAR", "GLASS_CARPET", "MINIMAL"
    private val LAST_INTERACTION_TIME_KEY = androidx.datastore.preferences.core.longPreferencesKey("last_interaction_time")
    private val DEEP_ANALYSIS_ENABLED_KEY = booleanPreferencesKey("deep_analysis_enabled")
    private val GOD_MODE_ENABLED_KEY = booleanPreferencesKey("god_mode_enabled")
    private val GOD_MODE_TASK_KEY = androidx.datastore.preferences.core.stringPreferencesKey("god_mode_task")
    private val GOD_MODE_STYLE_KEY = androidx.datastore.preferences.core.stringPreferencesKey("god_mode_style")
    // In-app browser's proxy override — see BrowserSettingsScreen.kt.
    // proxyType is one of "none"/"http"/"socks5"; applied per-WebView via
    // androidx.webkit's ProxyController, not a system-wide VPN.
    private val BROWSER_PROXY_TYPE_KEY = androidx.datastore.preferences.core.stringPreferencesKey("browser_proxy_type")
    private val BROWSER_PROXY_HOST_KEY = androidx.datastore.preferences.core.stringPreferencesKey("browser_proxy_host")
    private val BROWSER_PROXY_PORT_KEY = androidx.datastore.preferences.core.intPreferencesKey("browser_proxy_port")
    // Off by default -- a privacy-respecting default for an in-app browser
    // that's also explicitly meant not to track users; history only ever
    // gets written once the user opts in from Browser Settings.
    private val BROWSER_SAVE_HISTORY_KEY = androidx.datastore.preferences.core.booleanPreferencesKey("browser_save_history")
    // JSON array of {url,title,timestamp} — a plain list, not a Room table;
    // this never needs relational queries, just "most recent first" and an
    // occasional cap-and-trim, so a DB migration wasn't worth the risk this
    // late in adding it.
    private val BROWSER_HISTORY_JSON_KEY = androidx.datastore.preferences.core.stringPreferencesKey("browser_history_json")
    // User-added homepage shortcuts (name+url pairs) -- deliberately NOT
    // pre-seeded with any of the specific sites asked for (sci-hub, "dephi
    // tools," "turbo ai," "geokitten") since several of those names were too
    // garbled to confidently resolve to a real URL, and one (sci-hub)
    // carries real copyright/legal weight that's the user's call to add
    // themselves, not something to silently bake in as a default.
    private val BROWSER_SHORTCUTS_JSON_KEY = androidx.datastore.preferences.core.stringPreferencesKey("browser_shortcuts_json")

    val isOnboarded: Flow<Boolean> = context.dataStore.data
        .map { preferences ->
            preferences[ONBOARDED_KEY] ?: false
        }

    val browserProxyType: Flow<String> = context.dataStore.data
        .map { preferences -> preferences[BROWSER_PROXY_TYPE_KEY] ?: "none" }

    val browserProxyHost: Flow<String> = context.dataStore.data
        .map { preferences -> preferences[BROWSER_PROXY_HOST_KEY] ?: "" }

    val browserProxyPort: Flow<Int> = context.dataStore.data
        .map { preferences -> preferences[BROWSER_PROXY_PORT_KEY] ?: 1080 }

    val browserSaveHistory: Flow<Boolean> = context.dataStore.data
        .map { preferences -> preferences[BROWSER_SAVE_HISTORY_KEY] ?: false }

    val browserHistoryJson: Flow<String> = context.dataStore.data
        .map { preferences -> preferences[BROWSER_HISTORY_JSON_KEY] ?: "[]" }

    val browserShortcutsJson: Flow<String> = context.dataStore.data
        .map { preferences -> preferences[BROWSER_SHORTCUTS_JSON_KEY] ?: "[]" }

    val isPro: Flow<Boolean> = context.dataStore.data
        .map { preferences ->
            preferences[IS_PRO_KEY] ?: false
        }

    // Was "User" — shipped as if the operator had already named themselves.
    // Empty by design now: Tactical Identity's placeholder text ("e.g. Shadow
    // AI" on the AI name field) only ever meant anything if the real value
    // could actually be blank: with a non-empty default, the field always
    // showed that default as real filled-in text, never the hint.
    val userName: Flow<String> = context.dataStore.data
        .map { preferences ->
            preferences[USER_NAME_KEY] ?: ""
        }

    val aiPersona: Flow<String> = context.dataStore.data
        .map { preferences ->
            preferences[AI_PERSONA_KEY] ?: "Shadow"
        }

    // Was "Shadow AI" — same reasoning as userName above. ChatViewModel's
    // IDENTITY_OVERRIDE injection already guards on isNotBlank(), so an empty
    // value here was always handled correctly downstream; the non-empty
    // default was the only thing stopping it from ever actually being used.
    val aiCustomName: Flow<String> = context.dataStore.data
        .map { preferences ->
            preferences[AI_CUSTOM_NAME_KEY] ?: ""
        }

    val aiTagPosition: Flow<String> = context.dataStore.data
        .map { preferences ->
            preferences[AI_TAG_POSITION_KEY] ?: "bottom"
        }

    val aiAudience: Flow<String> = context.dataStore.data
        .map { preferences ->
            preferences[AI_AUDIENCE_KEY] ?: "None"
        }

    val autoReplyDelay: Flow<Int> = context.dataStore.data
        .map { preferences ->
            preferences[AUTO_REPLY_DELAY_KEY] ?: 15
        }

    val isSocialSyncEnabled: Flow<Boolean> = context.dataStore.data
        .map { preferences ->
            preferences[SOCIAL_SYNC_ENABLED_KEY] ?: false
        }

    val isAutoApproveActions: Flow<Boolean> = context.dataStore.data
        .map { preferences ->
            preferences[AUTO_APPROVE_ACTIONS_KEY] ?: false
        }

    val guardianEnabled: Flow<Boolean> = context.dataStore.data
        .map { preferences ->
            preferences[GUARDIAN_ENABLED_KEY] ?: false
        }

    // Local cache only — the real gate for auto-sending AI drafts is the
    // server-confirmed value (fetched via InfoRepository/GET /api/user/settings),
    // since a client-only flag could be bypassed by a stale local cache.
    val aiAutoSendEnabled: Flow<Boolean> = context.dataStore.data
        .map { preferences ->
            preferences[AI_AUTO_SEND_KEY] ?: false
        }

    // WhatsApp-style voice notes: when true, an AI voice-note reply plays as soon as
    // it arrives (and, in hands-free Conversation Mode, resumes listening right after);
    // when false, it just sits in the chat as a bubble until the user taps play.
    val voiceNoteAutoplay: Flow<Boolean> = context.dataStore.data
        .map { preferences ->
            preferences[VOICE_NOTE_AUTOPLAY_KEY] ?: true
        }

    val emergencyContacts: Flow<String> = context.dataStore.data
        .map { preferences ->
            preferences[EMERGENCY_CONTACTS_KEY] ?: "[]"
        }

    val isLocationEnabled: Flow<Boolean> = context.dataStore.data
        .map { preferences ->
            preferences[LOCATION_ENABLED_KEY] ?: false
        }

    val isTtsEnabled: Flow<Boolean> = context.dataStore.data
        .map { preferences ->
            preferences[TTS_ENABLED_KEY] ?: true
        }

    val isSttEnabled: Flow<Boolean> = context.dataStore.data
        .map { preferences ->
            preferences[STT_ENABLED_KEY] ?: true
        }

    val isErrorNotificationsEnabled: Flow<Boolean> = context.dataStore.data
        .map { preferences ->
            preferences[ERROR_NOTIFICATIONS_ENABLED_KEY] ?: false
        }

    val isDisasterLocationSharingEnabled: Flow<Boolean> = context.dataStore.data
        .map { preferences ->
            preferences[DISASTER_LOCATION_SHARING_ENABLED_KEY] ?: true
        }

    val disasterCheckInIntervalHours: Flow<Int> = context.dataStore.data
        .map { preferences ->
            preferences[DISASTER_CHECKIN_INTERVAL_HOURS_KEY] ?: 2
        }

    val isLocationSharingAiEnabled: Flow<Boolean> = context.dataStore.data
        .map { preferences ->
            preferences[LOCATION_SHARING_AI_KEY] ?: true
        }

    val isOrientationSharingAiEnabled: Flow<Boolean> = context.dataStore.data
        .map { preferences ->
            preferences[ORIENTATION_SHARING_AI_KEY] ?: true
        }

    val isByokCloudBackupEnabled: Flow<Boolean> = context.dataStore.data
        .map { preferences ->
            preferences[BYOK_CLOUD_BACKUP_ENABLED_KEY] ?: false
        }

    val isVoiceAutoSendOnRelease: Flow<Boolean> = context.dataStore.data
        .map { preferences ->
            preferences[VOICE_AUTO_SEND_ON_RELEASE_KEY] ?: false
        }

    val isCallRingtoneEnabled: Flow<Boolean> = context.dataStore.data
        .map { preferences ->
            preferences[CALL_RINGTONE_ENABLED_KEY] ?: true
        }

    val ttsVoiceName: Flow<String?> = context.dataStore.data
        .map { preferences ->
            preferences[TTS_VOICE_NAME_KEY]
        }

    /**
     * Persists across app restarts and chat sessions — stays whatever the
     * user last picked until they explicitly change it, applied both to
     * the human's own outgoing voice notes and (see ChatViewModel) the
     * AI's spoken-reply voice notes. Stores [com.example.mistreal_mini.util.VoicePreset]'s
     * enum name; default "NONE" if never set.
     */
    val voiceFxPreset: Flow<String> = context.dataStore.data
        .map { preferences ->
            preferences[VOICE_FX_PRESET_KEY] ?: "NONE"
        }

    /** Pitch multiplier for [com.example.mistreal_mini.util.VoicePreset.CUSTOM], user-adjustable in Settings. 1.0 = unchanged. */
    val voiceFxCustomPitch: Flow<Float> = context.dataStore.data
        .map { preferences ->
            preferences[VOICE_FX_CUSTOM_PITCH_KEY] ?: 1.0f
        }

    val customPersonas: Flow<String> = context.dataStore.data
        .map { preferences ->
            preferences[CUSTOM_PERSONAS_KEY] ?: "[]"
        }

    // "off" (never saved before, default) / "often" (2 days) / "rarely" (2+
    // days), matching the Settings dialog's own labels — this was
    // previously a complete no-op (saveRandomFreq's body was empty).
    val randomPersonaFreq: Flow<String> = context.dataStore.data.map { it[RANDOM_PERSONA_FREQ_KEY] ?: "off" }
    val lastPersonaRotationAt: Flow<Long> = context.dataStore.data.map { it[LAST_PERSONA_ROTATION_AT_KEY] ?: 0L }

    suspend fun setRandomPersonaFreq(freq: String) {
        context.dataStore.edit { it[RANDOM_PERSONA_FREQ_KEY] = freq }
    }

    suspend fun setLastPersonaRotationAt(time: Long) {
        context.dataStore.edit { it[LAST_PERSONA_ROTATION_AT_KEY] = time }
    }

    val customAudiences: Flow<String> = context.dataStore.data
        .map { preferences ->
            preferences[CUSTOM_AUDIENCES_KEY] ?: "[]"
        }

    val isSupportiveTruthTellerEnabled: Flow<Boolean> = context.dataStore.data
        .map { preferences ->
            preferences[SUPPORTIVE_TRUTH_TELLER_KEY] ?: false
        }

    val isWellnessShieldEnabled: Flow<Boolean> = context.dataStore.data
        .map { preferences ->
            preferences[WELLNESS_SHIELD_KEY] ?: false
        }

    val isProactiveNudgeEnabled: Flow<Boolean> = context.dataStore.data
        .map { preferences ->
            preferences[PROACTIVE_NUDGE_KEY] ?: false
        }

    val isIntelligenceSparkEnabled: Flow<Boolean> = context.dataStore.data
        .map { preferences ->
            preferences[INTELLIGENCE_SPARK_KEY] ?: false
        }

    val isPersistentSceneModeEnabled: Flow<Boolean> = context.dataStore.data
        .map { preferences ->
            preferences[PERSISTENT_SCENE_MODE_KEY] ?: false
        }

    val defaultTranslationLang: Flow<String> = context.dataStore.data
        .map { preferences ->
            preferences[DEFAULT_TRANSLATION_LANG_KEY] ?: "English"
        }

    val conversationCounter: Flow<Int> = context.dataStore.data
        .map { preferences ->
            preferences[CONVERSATION_COUNTER_KEY] ?: 0
        }

    val lastWeatherBriefingDate: Flow<String> = context.dataStore.data
        .map { preferences ->
            preferences[LAST_WEATHER_BRIEFING_DATE_KEY] ?: ""
        }

    // Empty by default — Community Feed stays fully off until the user opts
    // into specific platforms.
    val communityFeedPlatforms: Flow<List<String>> = context.dataStore.data
        .map { preferences ->
            preferences[COMMUNITY_FEED_PLATFORMS_KEY]?.split(",")?.filter { it.isNotBlank() } ?: emptyList()
        }

    val themeMode: Flow<String> = context.dataStore.data
        .map { preferences ->
            preferences[THEME_MODE_KEY] ?: "auto"
        }

    // Applies to ChatInputBar everywhere it's used -- main AI chat, minichat/
    // trend threads, and human-to-human social chat all share this one
    // component, so one saved preference covers all of them.
    val chatInputStyle: Flow<String> = context.dataStore.data
        .map { preferences ->
            preferences[CHAT_INPUT_STYLE_KEY] ?: "FLOATING_BAR"
        }

    val lastInteractionTime: Flow<Long> = context.dataStore.data
        .map { preferences ->
            preferences[LAST_INTERACTION_TIME_KEY] ?: System.currentTimeMillis()
        }

    val isDeepAnalysisEnabled: Flow<Boolean> = context.dataStore.data
        .map { preferences ->
            preferences[DEEP_ANALYSIS_ENABLED_KEY] ?: false
        }

    // Curated YouTube videos (GET /api/feed/youtube) used to be merged
    // straight into the Socials feed; now they only ever show up in the
    // dedicated Player screen -- this toggle controls whether PlayerViewModel
    // fetches them at all.
    val isYoutubeInPlayerEnabled: Flow<Boolean> = context.dataStore.data
        .map { preferences ->
            preferences[YOUTUBE_IN_PLAYER_ENABLED_KEY] ?: true
        }

    suspend fun setYoutubeInPlayerEnabled(enabled: Boolean) {
        context.dataStore.edit { preferences ->
            preferences[YOUTUBE_IN_PLAYER_ENABLED_KEY] = enabled
        }
    }

    // Sky-measuring tool (Celestial AR) -- unit/scale/color are purely
    // presentational, there's no "correct" default scale since the distance
    // shown is an analogy, not a physical measurement. 10 units per degree
    // is just a reasonable starting point to tune from.
    val skyMeasureUnit: Flow<String> = context.dataStore.data.map { it[SKY_MEASURE_UNIT_KEY] ?: "m" }
    val skyMeasureScalePerDegree: Flow<Float> = context.dataStore.data.map { it[SKY_MEASURE_SCALE_KEY] ?: 10f }
    val skyMeasureColor: Flow<String> = context.dataStore.data.map { it[SKY_MEASURE_COLOR_KEY] ?: "#FF00E5FF" }

    suspend fun setSkyMeasureUnit(unit: String) {
        context.dataStore.edit { it[SKY_MEASURE_UNIT_KEY] = unit }
    }

    suspend fun setSkyMeasureScalePerDegree(scale: Float) {
        context.dataStore.edit { it[SKY_MEASURE_SCALE_KEY] = scale }
    }

    val mapMeasureUnit: Flow<String> = context.dataStore.data.map { it[MAP_MEASURE_UNIT_KEY] ?: "m" }
    val surveyUnit: Flow<String> = context.dataStore.data.map { it[SURVEY_UNIT_KEY] ?: "m" }
    val architectureUnit: Flow<String> = context.dataStore.data.map { it[ARCHITECTURE_UNIT_KEY] ?: "m" }

    suspend fun setMapMeasureUnit(unit: String) {
        context.dataStore.edit { it[MAP_MEASURE_UNIT_KEY] = unit }
    }

    suspend fun setSurveyUnit(unit: String) {
        context.dataStore.edit { it[SURVEY_UNIT_KEY] = unit }
    }

    suspend fun setArchitectureUnit(unit: String) {
        context.dataStore.edit { it[ARCHITECTURE_UNIT_KEY] = unit }
    }

    suspend fun setSkyMeasureColor(colorHex: String) {
        context.dataStore.edit { it[SKY_MEASURE_COLOR_KEY] = colorHex }
    }

    val isGodModeEnabled: Flow<Boolean> = context.dataStore.data
        .map { preferences ->
            preferences[GOD_MODE_ENABLED_KEY] ?: false
        }

    val godModeTask: Flow<String> = context.dataStore.data
        .map { preferences ->
            preferences[GOD_MODE_TASK_KEY] ?: ""
        }

    val godModeStyle: Flow<String> = context.dataStore.data
        .map { preferences ->
            preferences[GOD_MODE_STYLE_KEY] ?: "Standard"
        }

    suspend fun setBrowserProxy(type: String, host: String, port: Int) {
        context.dataStore.edit { preferences ->
            preferences[BROWSER_PROXY_TYPE_KEY] = type
            preferences[BROWSER_PROXY_HOST_KEY] = host
            preferences[BROWSER_PROXY_PORT_KEY] = port
        }
    }

    suspend fun setBrowserSaveHistory(enabled: Boolean) {
        context.dataStore.edit { preferences -> preferences[BROWSER_SAVE_HISTORY_KEY] = enabled }
        // Turning history off also clears what's already stored -- "stop
        // saving" should mean the existing trail goes away too, not just
        // that no new entries get added from this point on.
        if (!enabled) context.dataStore.edit { preferences -> preferences[BROWSER_HISTORY_JSON_KEY] = "[]" }
    }

    suspend fun setBrowserHistoryJson(json: String) {
        context.dataStore.edit { preferences -> preferences[BROWSER_HISTORY_JSON_KEY] = json }
    }

    suspend fun setBrowserShortcutsJson(json: String) {
        context.dataStore.edit { preferences -> preferences[BROWSER_SHORTCUTS_JSON_KEY] = json }
    }

    suspend fun setOnboarded(onboarded: Boolean) {
        context.dataStore.edit { preferences ->
            preferences[ONBOARDED_KEY] = onboarded
        }
    }

    suspend fun setSocialSyncEnabled(enabled: Boolean) {
        context.dataStore.edit { preferences ->
            preferences[SOCIAL_SYNC_ENABLED_KEY] = enabled
        }
    }

    suspend fun setAutoApproveActions(enabled: Boolean) {
        context.dataStore.edit { preferences ->
            preferences[AUTO_APPROVE_ACTIONS_KEY] = enabled
        }
    }

    suspend fun setUserName(name: String) {
        context.dataStore.edit { preferences ->
            preferences[USER_NAME_KEY] = name
        }
    }

    suspend fun setAiPersona(persona: String) {
        context.dataStore.edit { preferences ->
            preferences[AI_PERSONA_KEY] = persona
        }
    }

    suspend fun setAiTagPosition(position: String) {
        context.dataStore.edit { preferences ->
            preferences[AI_TAG_POSITION_KEY] = position
        }
    }

    suspend fun setAiCustomName(name: String) {
        context.dataStore.edit { preferences ->
            preferences[AI_CUSTOM_NAME_KEY] = name
        }
    }

    suspend fun setAiAudience(audience: String) {
        context.dataStore.edit { preferences ->
            preferences[AI_AUDIENCE_KEY] = audience
        }
    }

    suspend fun setAutoReplyDelay(delayMinutes: Int) {
        context.dataStore.edit { preferences ->
            preferences[AUTO_REPLY_DELAY_KEY] = delayMinutes
        }
    }

    suspend fun setPro(isPro: Boolean) {
        context.dataStore.edit { preferences ->
            preferences[IS_PRO_KEY] = isPro
        }
    }

    suspend fun setGuardianEnabled(enabled: Boolean) {
        context.dataStore.edit { preferences ->
            preferences[GUARDIAN_ENABLED_KEY] = enabled
        }
    }

    suspend fun setAiAutoSendEnabled(enabled: Boolean) {
        context.dataStore.edit { preferences ->
            preferences[AI_AUTO_SEND_KEY] = enabled
        }
    }

    suspend fun setVoiceNoteAutoplay(enabled: Boolean) {
        context.dataStore.edit { preferences ->
            preferences[VOICE_NOTE_AUTOPLAY_KEY] = enabled
        }
    }

    suspend fun setEmergencyContacts(contactsJson: String) {
        context.dataStore.edit { preferences ->
            preferences[EMERGENCY_CONTACTS_KEY] = contactsJson
        }
    }

    suspend fun setLocationEnabled(enabled: Boolean) {
        context.dataStore.edit { preferences ->
            preferences[LOCATION_ENABLED_KEY] = enabled
        }
    }

    suspend fun setTtsEnabled(enabled: Boolean) {
        context.dataStore.edit { preferences ->
            preferences[TTS_ENABLED_KEY] = enabled
        }
    }

    suspend fun setErrorNotificationsEnabled(enabled: Boolean) {
        context.dataStore.edit { preferences ->
            preferences[ERROR_NOTIFICATIONS_ENABLED_KEY] = enabled
        }
    }

    suspend fun setDisasterLocationSharingEnabled(enabled: Boolean) {
        context.dataStore.edit { preferences ->
            preferences[DISASTER_LOCATION_SHARING_ENABLED_KEY] = enabled
        }
    }

    suspend fun setDisasterCheckInIntervalHours(hours: Int) {
        context.dataStore.edit { preferences ->
            preferences[DISASTER_CHECKIN_INTERVAL_HOURS_KEY] = hours
        }
    }

    suspend fun setLocationSharingAiEnabled(enabled: Boolean) {
        context.dataStore.edit { preferences ->
            preferences[LOCATION_SHARING_AI_KEY] = enabled
        }
    }

    suspend fun setOrientationSharingAiEnabled(enabled: Boolean) {
        context.dataStore.edit { preferences ->
            preferences[ORIENTATION_SHARING_AI_KEY] = enabled
        }
    }

    suspend fun setByokCloudBackupEnabled(enabled: Boolean) {
        context.dataStore.edit { preferences ->
            preferences[BYOK_CLOUD_BACKUP_ENABLED_KEY] = enabled
        }
    }

    suspend fun setVoiceAutoSendOnRelease(enabled: Boolean) {
        context.dataStore.edit { preferences ->
            preferences[VOICE_AUTO_SEND_ON_RELEASE_KEY] = enabled
        }
    }

    suspend fun setCallRingtoneEnabled(enabled: Boolean) {
        context.dataStore.edit { preferences ->
            preferences[CALL_RINGTONE_ENABLED_KEY] = enabled
        }
    }

    suspend fun setVoiceFxPreset(presetName: String) {
        context.dataStore.edit { preferences ->
            preferences[VOICE_FX_PRESET_KEY] = presetName
        }
    }

    suspend fun setVoiceFxCustomPitch(pitch: Float) {
        context.dataStore.edit { preferences ->
            preferences[VOICE_FX_CUSTOM_PITCH_KEY] = pitch
        }
    }

    suspend fun setSttEnabled(enabled: Boolean) {
        context.dataStore.edit { preferences ->
            preferences[STT_ENABLED_KEY] = enabled
        }
    }

    suspend fun setTtsVoiceName(voiceName: String) {
        context.dataStore.edit { preferences ->
            preferences[TTS_VOICE_NAME_KEY] = voiceName
        }
    }

    suspend fun setCustomPersonas(json: String) {
        context.dataStore.edit { preferences ->
            preferences[CUSTOM_PERSONAS_KEY] = json
        }
    }

    suspend fun setCustomAudiences(json: String) {
        context.dataStore.edit { preferences ->
            preferences[CUSTOM_AUDIENCES_KEY] = json
        }
    }

    suspend fun setSupportiveTruthTellerEnabled(enabled: Boolean) {
        context.dataStore.edit { preferences ->
            preferences[SUPPORTIVE_TRUTH_TELLER_KEY] = enabled
        }
    }

    suspend fun setWellnessShieldEnabled(enabled: Boolean) {
        context.dataStore.edit { preferences ->
            preferences[WELLNESS_SHIELD_KEY] = enabled
        }
    }

    suspend fun setProactiveNudgeEnabled(enabled: Boolean) {
        context.dataStore.edit { preferences ->
            preferences[PROACTIVE_NUDGE_KEY] = enabled
        }
    }

    suspend fun setIntelligenceSparkEnabled(enabled: Boolean) {
        context.dataStore.edit { preferences ->
            preferences[INTELLIGENCE_SPARK_KEY] = enabled
        }
    }

    suspend fun setPersistentSceneModeEnabled(enabled: Boolean) {
        context.dataStore.edit { preferences ->
            preferences[PERSISTENT_SCENE_MODE_KEY] = enabled
        }
    }

    suspend fun setDefaultTranslationLang(lang: String) {
        context.dataStore.edit { preferences ->
            preferences[DEFAULT_TRANSLATION_LANG_KEY] = lang
        }
    }

    suspend fun setLastWeatherBriefingDate(isoDate: String) {
        context.dataStore.edit { preferences ->
            preferences[LAST_WEATHER_BRIEFING_DATE_KEY] = isoDate
        }
    }

    suspend fun setCommunityFeedPlatforms(platforms: List<String>) {
        context.dataStore.edit { preferences ->
            preferences[COMMUNITY_FEED_PLATFORMS_KEY] = platforms.joinToString(",")
        }
    }

    suspend fun setConversationCounter(count: Int) {
        context.dataStore.edit { preferences ->
            preferences[CONVERSATION_COUNTER_KEY] = count
        }
    }

    suspend fun setThemeMode(mode: String) {
        context.dataStore.edit { preferences ->
            preferences[THEME_MODE_KEY] = mode
        }
    }

    suspend fun setChatInputStyle(style: String) {
        context.dataStore.edit { preferences ->
            preferences[CHAT_INPUT_STYLE_KEY] = style
        }
    }

    suspend fun setLastInteractionTime(time: Long) {
        context.dataStore.edit { preferences ->
            preferences[LAST_INTERACTION_TIME_KEY] = time
        }
    }

    suspend fun setDeepAnalysisEnabled(enabled: Boolean) {
        context.dataStore.edit { preferences ->
            preferences[DEEP_ANALYSIS_ENABLED_KEY] = enabled
        }
    }

    suspend fun setGodModeEnabled(enabled: Boolean) {
        context.dataStore.edit { preferences ->
            preferences[GOD_MODE_ENABLED_KEY] = enabled
        }
    }

    suspend fun setGodModeTask(task: String) {
        context.dataStore.edit { preferences ->
            preferences[GOD_MODE_TASK_KEY] = task
        }
    }

    suspend fun setGodModeStyle(style: String) {
        context.dataStore.edit { preferences ->
            preferences[GOD_MODE_STYLE_KEY] = style
        }
    }
}
