# data/local/ — Room database + PreferenceManager

## Purpose

Room (`MistrealDatabase.kt`, version 22, **SQLCipher-encrypted at rest**) holds anything that's a growing list of records: chat/minichat history, location breadcrumbs, map/survey annotations, social contacts + cached feed posts, pin/favorite/delay flags, AI-analysis notes clipped from posts, a seller marketplace catalog, bank deep-links, face-swap registration photos, and the skin-photo timeline.

`PreferenceManager.kt` (DataStore, file `"settings"`) is the single settings surface for everything else — ~50 scalar/small-JSON-string keys: onboarding state, AI persona/identity, voice/TTS/STT toggles, theme, disaster/emergency settings, BYOK cloud-backup, God Mode, browser proxy config, feature flags.

## Entities (13 tables)

`ChatEntity` (chats, composite-indexed), `LocationHistoryEntity`, `SavedIntelEntity` (map pins/circles/property outlines), `SocialContactEntity`, `SocialPostEntity` (feed cache), `PinnedTrendEntity`/`DelayedTrendEntity`/`PinnedGameEntity` (presence-in-table = enabled, by convention), `ScribeNoteEntity`, `BusinessEntity`/`BusinessItemEntity`, `BankLinkEntity`, `VerifiedFaceEntity`, `SkinPhotoEntity`.

## Migration strategy — mixed, and a real risk

Explicit `Migration` objects exist only for v16→21 (`migrations/Migrations.kt`): index-only (16→17), add `revealAt`+`delayed_trends` table (18→19, explicitly written to avoid destructive wipe for chat history), add `replyToId` (19→20), add attachment columns (20→21, fixing a real prior bug where every chat attachment was silently and permanently dropped on re-read).

**For everything else — including the current v21→22 bump that added `SkinPhotoEntity` — there's no explicit migration, so it falls through to `fallbackToDestructiveMigration()`.** That wipes and recreates the **entire database**, not just the new table. Git history confirms a bare v14→v20 jump in one commit with no migration object too. The v21→22 commit message frames `fallbackToDestructiveMigration already configured` as "handled" — but it means any user upgrading across that boundary loses **all** chat history, saved intel, location history, social contacts/posts, bank links, verified faces, business listings — everything, not just an empty new table. This directly contradicts the care taken in the 18→19 and 20→21 migrations, which exist specifically to avoid this exact kind of data loss for far smaller changes.

**This is a real, live risk for the next schema bump, not just history** — any future entity addition needs an explicit `Migration`, not an assumption that "additive = safe to skip."

## PreferenceManager — every key

Onboarding/identity: `is_onboarded`, `user_name`, `ai_persona`, `ai_custom_name`, `ai_audience`, `ai_tag_position`, `custom_personas`, `custom_audiences`.
AI behavior: `auto_reply_delay`, `ai_auto_send_enabled`, `supportive_truth_teller_enabled`, `wellness_shield_enabled`, `proactive_nudge_enabled`, `intelligence_spark_enabled`, `persistent_scene_mode_enabled`, `god_mode_enabled`/`god_mode_task`/`god_mode_style`, `deep_analysis_enabled`.
Voice/audio: `voice_note_autoplay`, `tts_enabled`, `stt_enabled`, `tts_voice_name`, `voice_fx_preset`, `voice_fx_custom_pitch`, `voice_auto_send_on_release`.
Celestial/Sky Measure: `sky_measure_unit`, `sky_measure_scale_per_degree`, `sky_measure_color`.
Location/safety: `location_enabled`, `disaster_location_sharing_enabled`, `disaster_checkin_interval_hours`, `location_sharing_ai_enabled`, `orientation_sharing_ai_enabled`, `guardian_enabled`.
Misc: `is_pro` (**dead, see Gotchas**), `youtube_in_player_enabled`, `social_sync_enabled` (**dead**), `auto_approve_actions` (**dead**), `emergency_contacts` (**orphaned**), `byok_cloud_backup_enabled`, `call_ringtone_enabled`, `error_notifications_enabled`, `default_translation_lang`, `last_weather_briefing_date`, `community_feed_platforms`, `conversation_counter`, `theme_mode`, `chat_input_style`, `last_interaction_time`, `browser_proxy_type`/`host`/`port`.

## Gotchas

- **`is_pro` is read in 7+ places but `setPro()` has zero call sites anywhere in the app**, including `BillingRepository.kt` (which handles the actual Play Billing purchase flow). Every consumer reads a flag that can never become `true` through any code path found. Either an unfinished local-cache wire-up, or Pro status is meant to be entirely server-authoritative and this local flag is vestigial — needs a direct check of `BillingRepository.kt` and the `/api/user/settings` response mapping before assuming either.
- **`emergency_contacts` is orphaned** — a JSON-blob getter/setter with zero other references. Two *unrelated*, differently-sourced `emergencyContacts` properties exist elsewhere (a `SettingsViewModel` in-memory `StateFlow`, and the real Room-backed `SocialContactDao.getEmergencyContacts()` via `SocialContactEntity.isEmergency`) — this PreferenceManager copy looks like a superseded earlier implementation.
- **`social_sync_enabled` and `auto_approve_actions` are fully dead** — defined with both getter and setter, zero references anywhere else. Worth a quick check whether these concepts now live under different names (`god_mode_enabled`, `ai_auto_send_enabled`) before deleting as pure dead code.
- **Unused DAO methods**: `ChatDao.getTrends`, `ChatDao.getUniqueTrendCount`, `DelayedTrendDao.isEnabled`, `ScribeDao.nukeNotes`, `SavedIntelDao.getIntelCount` — defined, zero callers.
- No migration-test infrastructure found (no `MigrationTestHelper` usage) — the v21→22-style mistake has no automated safety net to catch a repeat.

## Open questions

- Is `is_pro` unfinished wiring or intentionally vestigial (server-authoritative elsewhere)?
- Is the orphaned `emergency_contacts` preference safe to delete, or was a future consumer planned?
- Do `social_sync_enabled`/`auto_approve_actions` map to functionality that now exists under a different name?
