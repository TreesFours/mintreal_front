# domain/ + di/ + notifications/ + MainActivity/MistrealApp

## Purpose

The cross-cutting glue: `domain/usecase/` holds the 5 business operations shared across multiple ViewModels; `di/` wires framework singletons every repository depends on; `notifications/` + `util/NotificationChannels.kt` handle FCM plus a separate in-app "you navigated away" banner system; `MainActivity.kt`/`MistrealApp.kt` own the process boot sequence, the single NavHost, and the app's three app-wide blocking/floating UI surfaces (hardware-SOS dialog, Guardian active-alert dialog, reply banner).

## Key files

**Use cases, all 5 confirmed live, none dead**: `SendMessageUseCase.kt` (God Mode/Shadow-persona prompt-wrapping, Architectural Render provider bypass). `HandleDistressUseCase.kt` — the shared SOS path, with **four** call sites, not two: chat's audio-spike auto-trigger, chat's manual SOS button, comfort-meet's panic button, and `MainActivity`'s triple-volume-button hardware trigger (`triggerType="hardware_key"`) — a genuinely new finding, one more SOS entry point than previously known. `GetIntelligenceFeedUseCase.kt` — weather fallback when location is disabled hardcodes London coordinates, silently wrong for non-UK users. `SyncSocialsUseCase.kt` — thin pass-through. `UpdateUserSettingsUseCase.kt` — Settings only.

**DI**: only 4 Hilt modules, and none of them bind repositories or use cases — those are plain `@Inject constructor()` classes with `@Singleton` directly on the class (confirmed for `TacticalRepository` and 20+ others). `AppModule.kt` (SQLCipher Room DB + DAOs, FirebaseAuth), `NetworkModule.kt` (OkHttp with cert pinning, 3-interceptor chain, Retrofit, 10 API service singletons — all with live consumers, nothing dead), `MonitorModule.kt`/`SensorModule.kt` (thin system-service wrappers). No dead-feature DI bindings found.

**Notifications — four genuinely separate mechanisms, no shared abstraction**:
1. FCM (`MistrealFirebaseMessagingService`) — the only server-initiated channel, by its own doc comment. Handles exactly two data-message types, `incoming_call` and `new_dm`; anything else is logged and silently dropped.
2. `NotificationBannerCenter` — in-memory, fed by both real FCM (`new_dm`) and a pure in-process "AI reply arrived while user navigated away" detection in `ChatViewModel` — not a push at all.
3. Guardian/SOS — pure HTTP polling (fetched once at auth, re-checked every 30 min by a worker), rendered as a blocking dialog — no FCM or socket involvement whatsoever.
4. Local-only system notifications: API-error notifications and each WorkManager job's own ad-hoc channel.

Only two channel IDs are actually pre-defined centrally (`CALL_CHANNEL_ID`, `DM_CHANNEL_ID`); every other channel (errors, price alerts, weather, news, Safe Haven, screen recording) is a locally-scoped string literal created lazily at first use, not centralized at app boot.

## Data flow

**Incoming-call flow**: FCM data message → full-screen-intent notification with call-id extras → tap → `MainActivity.onNewIntent` → navigate to `CallScreen`. **New-DM flow**: FCM → both an in-app banner post (works if foregrounded) and an unconditional system notification (works if backgrounded) → either tap routes to `ChatViewModel.switchChat` + chat. **AI-reply-while-away flow** (not FCM): `ChatViewModel` posts to the same `NotificationBannerCenter` → `ReplyBannerOverlay` → tap → `restoreAiTarget` + navigate to chat.

**Correction to an earlier assumption**: the Records/Archive screen's `onTrendClick` is a plain manual tap on a row in an in-app list — not a notification deep link at all. The actual notification-adjacent "reopen a specific conversation" path is the AI-reply banner tap described above.

## Gotchas

- **A real cross-module finding: the premise that SOS evidence, Zernio webhook events, and Ghost Responder replies push FCM notifications does not hold on the Android side.** `onMessageReceived` handles exactly two data-message types; anything else the backend might send is silently logged and dropped. SOS/Guardian alerts are HTTP-polled, not pushed. If the backend is in fact sending FCM pushes for those other event types (as the backend-side services suggest it might), the Android client currently discards them on arrival — worth flagging as a possible real gap, not just a documentation mismatch, to whoever maintains the backend push logic.
- **Four independent, inconsistent notification mechanisms with no shared abstraction** — a new "push this event to the user" feature has at least four existing patterns to choose from, and picking the wrong one (e.g. assuming the FCM service will forward something it doesn't handle) will silently no-op.
- **Timber logging was completely dead on every build until recently** — a `BuildConfig.DEBUG` check against a class that doesn't exist (the buildConfig feature isn't enabled) always failed silently. Now planted unconditionally, even in release builds — explicitly marked in-code as "revisit before a real release build." Foundational enough (every `Timber.*` call app-wide) to flag even though it's outside a literal file-list match.
- Notification channel sound is locked in permanently on first creation on a given device — if the DM/Call sound config is ever revised, existing installs won't pick up the change (a real Android platform constraint, not a code bug).
- All runtime permissions are requested in one batch at `MainActivity.onCreate` — no per-feature re-prompt wiring visible at this layer; a user who denies once and later needs e.g. RECORD_AUDIO for a specific feature depends entirely on that feature's own screen-level handling.

## Open questions

- Does the backend actually send FCM pushes for SOS evidence/Zernio webhooks/Ghost Responder replies, and if so, is the Android gap above a known/accepted limitation (because Guardian polling papers over the SOS case specifically), or an unnoticed bug?
- Is there a plan to unify the four notification paths, or is the fragmentation acceptable given how different in severity/urgency they are (call > SOS > DM > background alert)?
- Did the away-detection banner and the FCM new-DM banner converging on the same `NotificationBannerCenter` sealed class happen by intentional design, or by both independently needing "show something over the NavHost"?
