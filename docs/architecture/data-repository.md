# data/repository/ — 25 files, the mandatory ViewModel/data boundary

## Purpose

Every ViewModel talks to external data (HTTP, Room, Firebase, Play Billing, raw sockets, hardware sensors, ML Kit) exclusively through one of these 25 Hilt `@Singleton` classes — never directly. Network-backed repositories follow one shape: wrap a suspend Retrofit call in `safeApiCall { }`, translate into `Resource<T>` (Success/Error), attach `deviceId`/`firebaseUid`. Room-backed ones expose `Flow<...>` directly for reactive UI. Three repositories (`CallRepository`, `LiveAiRepository`, `WatchRepository`) bypass Retrofit entirely and hold a raw Socket.IO client. **DataStore preferences live outside this layer entirely** — `PreferenceManager.kt` is injected separately alongside these.

## The 25 repositories, by backing type

**Retrofit-backed**: `AdRepository`, `AdsRepository`, `AiRepository`, `BusinessRepository`, `CameraRepository`, `CloudStorageRepository`, `EmailAccountRepository`, `GameRepository`, `InfoRepository` (god-repository, see Gotchas), `MarketRepository`, `MeetupRepository`, `NeedsRepository`, `ReviewRepository`.

**Room-backed**: `ScribeRepository`, `SkinPhotoRepository`, `SocialFeedCacheRepository`, `VerifiedFaceRepository` (+ML Kit +filesystem).

**Hardware/SDK-backed, not network**: `AuthRepository` (Firebase), `BillingRepository`/`BillingRail` (Play Billing), `SensorRepository` (SensorManager).

**Raw Socket.IO, no Retrofit**: `CallRepository` (`/call`), `LiveAiRepository` (`/live-ai`), `WatchRepository` (`/watch`) — near-identical thin wrappers, each file's own comment calls the others the "symmetric counterpart." Deliberate per-namespace pattern, not copy-paste debt — but means a shared-socket bug fix (reconnect/backoff) has to be applied three times by hand; none delegates to a common base.

**In-memory only, no persistence**: `TacticalRepository` (map pins/circles/polygons/AI blueprints — pure Compose state).

## Data flow highlights

`InfoRepository` has by far the broadest fan-out — `ChatViewModel`, `FeedViewModel`, `DashboardViewModel`, `TacticalMapViewModel`, `SettingsViewModel`, `SubscriptionViewModel`, `GuardianViewModel`, `NovelSearchViewModel`, `CelestialViewModel`, `SkyMeasureViewModel`, `PlayerViewModel`, plus 5+ use-cases and 5+ workers. `AuthRepository` is a dependency of nearly every other repository (Firebase uid/token).

## Gotchas

- **`AiRepository.isTrendPinned()` is genuinely dead** — confirmed by extracting all 248 public/private function names across these 25 files and grepping each across the whole app. `ChatViewModel` collects the Flow instead and checks membership client-side. The only true zero-outside-reference outlier; everything else that looked unused was a legitimately private same-file helper.
- **`TacticalRepository.clearAmbiguousLocations()` is an empty-body no-op, documented as a punt** ("I'll keep it in the ViewModel if possible...") — yet `TacticalMapViewModel.selectAmbiguousLocation()` still calls it believing it has an effect. The *real* clearing happens through a same-named but separate `TacticalMapViewModel.clearAmbiguousLocations()`, wired to the UI's dismiss callback. Harmless today only because the real clearing happens elsewhere — a trap for a future refactor that removes the ViewModel method expecting the repository one to pick up the slack.
- **Confusingly similar "Ad" naming across three unrelated features** — easy to grab the wrong class: `AdRepository` = in-feed promoted ads shown to end users, paid through Mistreal directly; `BusinessRepository.getAdForBusiness()` returns the *same* `AdPayload` type as a business-scoped variant, not a different feature; `BusinessRepository.createAdvert()`/etc. = marketplace classified listings, a completely different model; `AdsRepository` = external social-platform ad *campaigns* (Facebook/Google-style) — unrelated to both of the above.
- **Two "send email" paths, intentionally separate, not duplicative**: `InfoRepository.sendEmail()` relays through the app's own shared Gmail, one-way, no inbox; `EmailAccountRepository.sendEmail()` is the BYOK path (user's own IMAP/SMTP, with inbox read) — explicitly documented as distinct.
- **`InfoRepository` is an unmanaged god-repository** — 669 lines wrapping two Retrofit interfaces across ~15 unrelated feature domains. `InfoApiService` itself is also consumed by 4 *other* repositories, so the mapping isn't 1:1 — `InfoRepository` is just the largest of 5 consumers of one monolithic backend interface. Future feature work should get a dedicated repository/API-service pair rather than appending here.
- **Historical bugs, already fixed, explain odd-looking code if seen again**: a Pager stale-uid race (cold-start/token-refresh timing hid messages until an unrelated UI action forced recomposition — fixed via reactive `flatMapLatest` on the user state); `AuthRepository` used to force-refresh the Firebase token on *every* HTTP request (now cached with a 60s skew); `InfoRepository.verifyPayment()` used to not send `deviceId` at all, so a real Play purchase upgraded nobody; `MarketRepository`'s candle cache key used to omit `interval`, silently serving the wrong granularity; `SensorRepository.hasOrientationSensors()` used to hardcode `true` regardless of real hardware (fixed this session's predecessor); `SocialFeedCacheRepository`'s cache grew unbounded until a 7-day TTL prune was added.

## Open questions

- `BusinessRepository.parseConnectedPlatforms()` is public but only ever called internally, while its sibling `serializeConnectedPlatforms()` is called from the ViewModel. Is there a missing display path that should parse `connectedPlatforms` back into handles, or is this intentionally internal-only?
- Was `TacticalRepository.clearAmbiguousLocations()`'s empty body left deliberately pending a refactor, or simply forgotten? Reads like an unresolved TODO.
- `CloudStorageRepository` and `EmailAccountRepository` both mirror the AI-provider BYOK pattern independently — is there a plan to unify BYOK credential storage across AI/cloud-storage/email, or are 3-4 independently-evolved BYOK paths the intended long-term shape?
- Is `InfoRepository`'s breadth a known, tracked refactor target anywhere, or just organic growth with no plan to split it?
