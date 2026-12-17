# ui/market/ + ui/watch/ + ui/guardian/

## Purpose

**Market** — "Market Hub": auto-scrolling ticker ribbons (crypto/forex/commodities) + on-demand symbol search/chart with AI analysis, a Businesses-vs-Marketplace toggle, a holiday "flash advert" bar, a sponsored ad slot. Just two files: `MarketScreen.kt`, `MarketViewModel.kt`. **Watch** — screencast broadcasting: a host side capturing the device screen (or a picked video/photo/"world cam") via `MediaProjection`+WebRTC, and a viewer side joining by code/nearby-discovery/directory, rendering the remote track, with local recording. **Guardian** — surprisingly thin: just `GuardianViewModel.kt` (safe-zone, SOS preferences, alert fetch/resolve) and `AlertHistoryScreen.kt` (own past alerts + resolve). The safe-zone *input* UI and SOS-preference toggles actually live in `ui/settings/`; SOS *creation* and the `nearby-sos` community feed live entirely outside this folder too — see Gotchas.

## Data flow

**Market ownership-check gap resolved — matches the backend finding, but not exploitable through the app's own UI.** The client's `deleteAlert`/`acknowledgeAlert` calls send only the numeric alert id, no deviceId — matching the backend's missing-ownership-check gap exactly, because the client simply never constructs an ownership-bearing request for these two calls. In practice the app only ever acts on IDs it just pulled from its own deviceId-scoped `getAlerts()` list, so the app's own UI can't target someone else's alert — but the wire-level request is exactly as unauthenticated as the backend gap describes if hit directly, since the ids are small sequential ints. Confirmed: the third "ad" system (`advertRoutes.ts`/`Advert`) is consumed exclusively by `ui/market/`, zero references in `ui/business/`.

**Watch's dead-mock-code question resolved — confirmed present, a sibling of dashboard's `EarthCamOverlay.kt`.** `WatchHostScreen.kt` hardcodes a `sampleEarthCams` list (4 YouTube URLs + one fake local RTSP address) — the exact Android-side hardcoded-camera-list pattern the backend's new `cameraRoutes.ts` was built to replace, still unreplaced here. Not fully inert like the dashboard version: YouTube entries actually load and broadcast; non-YouTube/RTSP selections (including a custom-RTSP text field the picker itself offers) show "Can't play this stream" — accepted as input, never playable.

**Guardian's safe-zone anti-coercion gap is actually closed on the client side.** `GuardianViewModel.saveSafeZoneHere()` always pulls a live GPS fix and fails if it's null — no text field exists anywhere to hand-type coordinates. `resolveAlert()` is likewise fail-closed on missing location. So the backend's "server can't tell a live fix from a typed one" assumption is upheld in practice, because the client genuinely has no typed-coordinate path into either call.

**SOS creation lives in `domain/usecase/HandleDistressUseCase.kt`, not `ui/guardian/`** — invoked from `ComfortMeetViewModel`, `ChatViewModel`, and `MainActivity`. It does **not** fail closed the way the rest of Guardian does: it defaults to `(0.0, 0.0)` if GPS is unavailable at fire time, rather than refusing — inconsistent with `saveSafeZoneHere`/`resolveAlert`'s fail-closed pattern, and arguably worse (a SOS firing with a bogus location vs. one that visibly fails). The `nearby-sos` community feed is likewise wired up but displayed in `ui/dashboard/`, not `ui/guardian/` — `AlertHistoryScreen` only shows the device's own history.

## Gotchas

- `MarketViewModel.DEFAULT_MARKET_QUOTES` is a large hardcoded fallback list (BTC/ETH/GOLD/SILVER/CRUDE OIL/S&P 500, made-up prices) shown whenever `getWatchlist()` returns empty — exactly where the backend's "Twelve Data free tier returns nothing for commodities" limitation surfaces to the user as plausible-looking but stale/fake prices, with no indicator it's fallback data.
- Watch's co-host flow is fully fake on both sides: the host's "Approve/Deny co-host" dialog is driven by a state var nothing ever sets non-null (unreachable); the viewer's "Request Co-Host"/"Push Media" buttons are Toast-only, not wired to any signaling channel — a second instance of the "looks real, does nothing" UI pattern already found in dashboard's `EarthCamOverlay.kt`.
- `ui/guardian/` itself is misleadingly thin as a module — most of what "Guardian" actually is (safe-zone config UI, SOS toggles, SOS trigger, nearby-sos feed) lives in `ui/settings/`, `domain/usecase/`, `ui/business/`, `ui/chat/`, and `ui/dashboard/` instead.

## Open questions

- Does the server-side alert delete/acknowledge ownership gap matter in practice given ids are small sequential ints reachable only via direct API calls, not through this client?
- Is `HandleDistressUseCase`'s silent `(0.0, 0.0)` default on missing GPS intentional ("fire something rather than nothing"), or an oversight that should fail closed like the rest of Guardian?
- Is the World Cam/RTSP picker accepting unplayable URLs planned for future `cameraRoutes.ts` integration, or stale UI nobody pruned after the YouTube-only overlay was built?
