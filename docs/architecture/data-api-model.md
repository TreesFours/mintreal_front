# data/api/ + data/model/ — the client/server contract

## Purpose

`data/api/` is the entire Retrofit client surface: nine feature-scoped interfaces, each defined in the same file as every DTO it needs (this codebase's convention — no separate `dto/` package). One file, `ErrorNotifyInterceptor.kt`, isn't an endpoint at all: an OkHttp interceptor that posts a local notification with the raw error body on any failed call, gated by a settings toggle, explicitly documented as a single-developer debugging aid.

`data/model/` is a smaller set of plain models shared across UI/repository layers rather than tied to one endpoint: chat messages, social feed primitives, a map search result, and three static lookup tables (brand colors, capability flags, icons) that deliberately mirror the backend's `platformRegistry.ts` so the UI can render before a network round trip completes.

## The Retrofit interfaces, by feature

- **`AdsApiService`** (`api/ad-campaigns/...`) — Zernio Ads integration (connect account, campaigns CRUD, analytics). Can 403 with `ADS_ADDON_REQUIRED`.
- **`AiApiService`** — main chat (`POST api/chat`, multipart), model catalog (`GET api/models`), warmup (`GET api/health`).
- **`AiProviderApiService`** — BYOK key management for three independent slots (text/video/voice) plus saved image/video provider configs and voice cloning. 15 functions total, **all routed through `InfoRepository`**, not a dedicated repository — see Open Questions.
- **`CameraApiService`** — live-cam discovery feed (`api/cameras`); admin approval happens out-of-band via `ADMIN_API_KEY`, no endpoint here.
- **`CloudStorageApiService`** — user WebDAV configs. Password fields are write-only by convention (never returned).
- **`EmailAccountApiService`** — the user's own IMAP/SMTP account (distinct from the backend's transactional email below). Same write-only-secret convention.
- **`InfoApiService`** (1324 lines) — the monolithic "everything else" interface: weather, celestial, news, intel pins, nearby-places discovery, disasters, social sync/feed/posting, user settings/location, app config, Stripe payments, emergency/SOS, transactional email, business registration/search/items, novels, Watch Hub, self-promotion ads + classifieds adverts, meetups, games, bank channels. **78 endpoints**, consumed by five different repositories (`AdRepository`, `MeetupRepository`, `InfoRepository`, `GameRepository`, `BusinessRepository`) — see Open Questions on whether this should ever be split.
- **`MarketApiService`** — stocks/crypto/forex watchlist, candles, symbol search, price alerts.
- **`NeedsApiService`** — skills marketplace / "needs" board.
- **`ReviewApiService`** — peer review/reputation, including review threads and social stats.

Two DTOs are defined in one file but reused by others in the same package without a local redefinition: `GenericSuccessResponse` (home: `MarketApiService.kt`, used by Ads/CloudStorage/EmailAccount/Needs/Review) and `DeviceIdBody` (home: `ReviewApiService.kt`, used by Needs). Editing either without grepping the whole package risks breaking an unrelated sibling interface.

## data/model/ contents

- **`ChatModels.kt`** — `ChatRequest` (dead, see Gotchas), `ChatMessage`, `SocialMetadata`, `ChatResponse`, `GroundingCitation`.
- **`DiscoveryResult.kt`** — the nearby-places search result rendered on the map; consumed by `InfoRepository`/`TacticalMapViewModel`/`TacticalModels`, persisted via `SavedIntelEntity`.
- **`PlatformBrandColors.kt`**, **`PlatformCapabilityRegistry.kt`**, **`PlatformIcons.kt`** — static maps mirroring the backend's `platformRegistry.ts`; must be kept in sync manually (no shared source of truth across the client/server boundary).
- **`SocialModels.kt`** — `SocialPost` (the feed card model), `SocialComment`, `SocialSyncResponse`, `PlatformUpdate`, `PlatformCapabilities`, plus two fully dead classes (`SocialAuth`, `SocialDisconnectRequest`).

## Gotchas (confirmed, not guessed)

- **`InfoApiService.getBusinessItems` is dead** — zero call sites anywhere in the app. `addBusinessItem`/`deleteBusinessItem` are both used; business items are apparently always read back via `getBusinessDetail`'s `items` field instead.
- **`ChatRequest` (data/model/ChatModels.kt) is a dead DTO** — imported in `ChatViewModel.kt` but never instantiated anywhere. The real chat endpoint (`AiApiService.sendMessage`) is multipart `@Part`-by-`@Part`, not a JSON body shaped like this class. Looks like a leftover from before chat became multipart.
- **`SocialAuth`/`SocialDisconnectRequest`** — zero references anywhere outside their own definitions.
- **Gson bypasses Kotlin constructor defaults on deserialization** — a recurring, codebase-wide gotcha explicitly commented in at least 3 places (`AiApiService.AiModelResponse.capabilities`, `AiProviderApiService.hasVoiceClone`, `InfoApiService.AppConfigResponse.addons` and `SocialPlatformResponse.capabilities`): a missing JSON field lands as real `null`, not the Kotlin default, regardless of what the data class declares. Any new DTO with a default value needs to handle this explicitly, not assume the default protects it.
- **`AdsApiService.getCampaignAnalytics`'s `analytics` field is deliberately untyped** (`Map<String, Any?>`) — Zernio's real response shape hasn't been independently verified.
- **`RemoteBusiness.ownerDeviceId`** was added late relative to the backend already serializing it — a reminder this file's DTOs can silently lag the backend's actual response shape.
- **Two historical bugs, now fixed, documented inline**: `MultiPlatformPostRequest` replaced an older per-platform-loop posting pattern that produced disconnected posts with no shared thread; `SocialActionRequest`'s fields used to be nested under an `"action"` sub-object, causing real 400s against the backend's Zod schema, before being flattened.
- No `TODO`/`FIXME` markers anywhere in either directory.

## Open questions

- Why does `AiProviderApiService` exist as its own interface when every function is wrapped by `InfoRepository` rather than a dedicated repository? Planned-and-abandoned split, or deliberate (interface kept separate for discoverability, logic folded into the existing misc repository)?
- Is `InfoApiService`'s monolithic shape deliberate (backend genuinely has one router handling all of it) or an organic-growth refactor target? The five-repository fan-out on the client side suggests real feature boundaries already exist and could map to split interfaces.
- Is `ChatRequest` truly fully dead, or used somewhere this pass didn't reach (tests, a different chat entry point like minichat)? Worth a targeted check before deleting.
