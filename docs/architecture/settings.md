# ui/settings/ — the consolidated settings hub (~15 files)

## Purpose

One giant accordion screen (`SettingsScreen.kt`) plus extracted sections covering: identity/behavior (operator name, AI persona, Ghost Mode delay), visual/UX (theme, chat input style), God Mode AI, Mission Parameters, Guardian/Privacy (location intel, safe zone, SOS data collection, emergency contacts), Social (channel linking, Community Feed opt-in, YouTube-in-Player), thin nav buttons to Business/Market/Games/Health/Email/Reviews/Needs/AI Render, AI Tag placement, Watch Hub, an embedded Browser proxy, Sky Measure config, Voice & Translation, Command Deck, BYOK sections (text/video/voice keys + media-gen provider configs + cloud storage), Market Watch & Alerts, bank channel deep-links, Verified Faces registration.

## Key files

`SettingsScreen.kt` — the main accordion, defines shared `SettingsSection`/`ProtocolSwitch`/`ThemeCard`/`TimelineSlider` composables. `SettingsViewModel.kt` — backs nearly every control, ~25 state mirrors of `PreferenceManager` flows plus backend-synced state (BYOK statuses, media configs, market data, emergency contacts, bank channels, verified faces). `ByokSettingsSection.kt`, `CloudStorageSettingsSection.kt`+`CloudStorageViewModel.kt`, `MarketAlertsSection.kt`, `BankChannelsSection.kt`, `VerifiedFacesSection.kt`, `CandlestickChart.kt` (pure renderer). `SocialAuthScreen.kt`/`SocialConnectionsScreen.kt` — two near-duplicate platform-linking UIs driving the same ViewModel state; only `SocialAuthScreen` is wired inline — see Gotchas.

## Data flow

Standard pattern throughout: `PreferenceManager` exposes a Flow getter + suspend setter; `SettingsViewModel` collects it into local state and exposes a setter that updates local state and persists. `aiAudience`/`autoReplyDelay` are the one exception — saved indirectly inside `UpdateUserSettingsUseCase` as a side effect of the backend settings call, not directly from `saveSettings()`.

**God Mode UI — resolved, closing an open question from the ui/chat mapping pass**: Settings has a full "GOD MODE AI" section with a real switch plus two text fields (task/style) with save buttons. `ui/chat` legitimately has no UI for this — it's configured here, not there.

## Gotchas

**Newly confirmed dead preferences (no UI, no downstream reader at all)**:
- `social_sync_enabled` — zero callers anywhere outside `PreferenceManager.kt`.
- `emergency_contacts`/`setEmergencyContacts` — zero callers; the real emergency-contacts list is entirely backend-synced, this local copy is vestigial, likely pre-dating the backend sync.
- `is_pro`/`setPro` — confirmed again: read in several places, setter has zero callers.
- `auto_approve_actions` — confirmed again (matches the ui/chat finding): no UI here either, fully dead on both ends.

**Preferences with a real, live downstream reader but NO Settings UI control at all** — the inverse of a no-op switch; here the pipe works but the dial doesn't exist:
- `isPersistentSceneModeEnabled` — fully plumbed into `SettingsViewModel` and genuinely read by `ChatViewModel` to drive scene-mode behavior, but no switch anywhere in `SettingsScreen.kt` to set it.
- `stt_enabled` — loaded into local state (clear scaffolding for a toggle) and genuinely gates speech-to-text input in `ChatViewModel`, but the "VOICE & TRANSLATION" section never renders a switch for it — invisible to the user, can't be turned off/on.
- `default_translation_lang` — same pattern: loaded, genuinely used by `ChatViewModel`/`ChatScreen`/`AiInsightPopup` to pick the Translate target language, but no language picker exists anywhere in "VOICE & TRANSLATION" despite that section's name promising one.

**Confirmed no-op UI control (the "reaction picker" pattern, recurring elsewhere in this app)**: the "Randomize Frequency" dialog (triggered from the random-persona row's gear icon) calls `saveRandomFreq()`, which is a literal empty stub (`// Logic to be implemented in PreferenceManager or a worker`). The dialog closes and feels like it saved something; nothing is persisted anywhere.

**Near-duplicate screens**: `SocialAuthScreen.kt` and `SocialConnectionsScreen.kt` are two independently-written, nearly-identical platform-linking UIs (grid-card vs. list-row) both driving the same ViewModel state. Only `SocialAuthScreen` is wired inline into the main Settings flow — whether `SocialConnectionsScreen` is dead or reached from elsewhere couldn't be confirmed from this module alone.

## Open questions

- Where does `onConnectionsClick` actually navigate — `SocialConnectionsScreen`, or somewhere else? If unused, that file is dead code (needs a routes/nav-graph lookup to confirm).
- Is `emergency_contacts` in `PreferenceManager` safe to delete, or a planned offline fallback that was never finished?
- Were the STT toggle and translation-language picker simply forgotten, or deliberately removed at some point, leaving their dead local-state loads behind? Worth a git-blame check on those `SettingsScreen.kt` lines.
- Is `social_sync_enabled` a fully-ripped-out feature, or one never finished on the consuming side?
