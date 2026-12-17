# ui/dashboard/ — the Dashboard, tactical map, Celestial, and social feed (27 files)

The single largest and most complex module in the app. This doc is long because the module is long — don't skim the Gotchas section, several are real, reproducible bugs.

## Purpose, by sub-feature

**Main Dashboard/Intelligence feed** (`DashboardScreen.kt`, `DashboardViewModel.kt`, `FeedViewModel.kt`, `FeedComponents.kt`) — one screen owning a tab row (INTEL/MAP/DESIGN-Architect-only/SOCIAL/COMMS), a top bar, and several full-screen dialogs. `DashboardViewModel` owns sensor/compass state and weather (refreshed once + every 15 min). `FeedViewModel` owns the feed content itself: news/wiki/novel/journal/sports, Guardian SOS broadcasts, synced social updates, the user's own multi-platform posts + aggregated comments.

**Tactical map** (`InteractiveMapView.kt`, `TacticalMapViewModel.kt`, `TacticalModels.kt`, `MapComponents.kt`, `MapTabComponents.kt`, `MapOverlayComponents.kt` — the last is dead) — Leaflet-in-WebView with ~8 independent interaction modes stacked as FABs. `TacticalMapViewModel` is backed by the singleton `TacticalRepository` for its core state (survives ViewModel recreation) plus its own non-durable state for discovery/businesses/disasters/Room-backed saved intel and history.

**Celestial/Orbital** (`CelestialViewModel.kt`, `CelestialLedger.kt`) — 19 solar-system bodies from JPL Horizons (one sequential call each) plus a deep-sky catalog computed client-side. Auto-refreshes every 60s only while the ledger screen is open.

**Social feed pager** (`components/social/*`) — `HorizontalPager` of `SocialPost`s, reel-style media body or card-style text body, floating action rail, draggable `CommentsSidePanel` with nested replies, `TimelineMiniMap` thumbnail strip (name is misleading — it's not a geographic map).

**Dispatch/broadcast composer** (`dispatch/DispatchCenterView.kt`) and an **ad overlay host** (`ads/AdSplitScreenHost.kt`, built but never mounted — see Gotchas).

## The map's interaction modes — one table

| Mode | State | Entry point | Backend or client-only |
|---|---|---|---|
| Pin drop/pan | `IntelLogEntry` via `TacticalRepository` | Map tap/long-press | Client pin; label via Android `Geocoder`, not backend |
| Circle draw | `isDrawMode`, `tacticalCircle` | FAB | Client-only haversine math; drives the SCAN tab's origin |
| Route-select (tap two markers) | `routeSelectMode`, `routeStartPoint` | FAB | **Real external backend**: OSRM's public demo server — "not a production SLA" per its own comment |
| Point-picker (list/search routing) | `pointPickerStage` | FAB → `PointPickerDialog` | Same OSRM backend |
| Measure/property tool | `measureMode`, `measurePoints` (rememberSaveable), `isPaused` | FAB | Client-only haversine; "mark this spot" uses a live GPS fix |
| Scan tags | `scanGroups`/`discoveryResults`/`registeredBusinesses` | SCAN tab chips | Real backend: Geoapify/OSM + Mistreal's own business search, in parallel |
| Disaster layer | `isDisastersVisible`, `disasterMarkers` | Top-bar icon | Real backend: USGS + GDACS |
| Satellite toggle | `isSatelliteOn` | Top-bar icon | Client-only Esri tile swap |
| Live location | `isLocationEnabled` | Top-bar icon | Real GPS, battery/thermal-aware polling backoff |
| 4-point "target box" | `targetPoints` | **No entry point exists** | Dead — see Gotchas #3 |
| Sniper mode | `isSniperModeActive` | **No entry point exists** | Dead — see Gotchas #4 |

**JS↔Kotlin bridge verified clean**: every `evaluateJavascript` call was cross-checked against JS function definitions and every `AndroidMap.*` JS call against the 12 `@JavascriptInterface` methods — all match, no orphaned calls either direction. Base tile layer is Esri `World_Dark_Gray_Base` (keyless — chosen after direct OSM tiles got HTTP 418'd and CartoDB's "free" tier turned out to bake an "API KEY REQUIRED" watermark into every tile, both documented inline).

## Data flow

`TacticalMapViewModel`'s core state (`intelLog`, `tacticalCircle`, `tacticalPolygon`, `aiBlueprints`, `selectedPins`, `focusPlaceLabel`, `searchMarker`, `targetPoints`) are pass-through properties onto the injected `@Singleton TacticalRepository` — these survive ViewModel recreation. Everything else (discovery results, registered businesses, disaster markers, Room-backed saved intel/history, scan groups) lives directly on the ViewModel and doesn't. This split looks accidental, not designed (see Open Questions).

`InteractiveMapView` reads ViewModel state as Compose `State` and pushes into the WebView via `evaluateJavascript` inside the `AndroidView` `update` lambda, with manual "last pushed" key-diffing to avoid re-serializing on every unrelated recomposition. The WebView talks back exclusively through one `AndroidMap` interface object — no second bridge, no `postMessage` channel.

`TacticalMapViewModel`/`CelestialViewModel` are independent of each other except both getting triggered from the same `LaunchedEffect(Unit)`; `DashboardViewModel.bearing`/`compassSupported` is the one shared cross-cutting source of device-orientation truth across Map/Intel/Celestial. `FeedViewModel` has zero direct coupling to the map/celestial view models — they only meet inside `DashboardScreen`'s composable body.

`SavedIntelEntity`/`LocationHistoryEntity` are scoped per-`userId`, falling back to the literal string `"anonymous"` when logged out — meaning every logged-out session on a device shares the same saved-intel/history rows, not isolated per-device (see Open Questions).

## Gotchas — ranked by impact

1. **`AmbiguousLocationDialog` selection is broken — confirmed, reproducible.** Picking a city from the "multiple matches" dialog calls `TacticalMapViewModel.selectAmbiguousLocation()`, whose last line calls `TacticalRepository.clearAmbiguousLocations()` — a **literal no-op**, empty body, with its own comment admitting it was never implemented. The real list gating dialog visibility (`ambiguousLocations`, a separate ViewModel field) is never touched by this function. Net effect: **the dialog never closes and the map never recenters** when you tap a choice — the sibling path (tapping a ghost-marker on the map itself) does correctly teleport the map; this one doesn't. The only way out is the unrelated Cancel button. **Anyone who searches a city name with multiple matches hits this.**
2. **Two dead-looking category-filter state vars that do nothing**: `selectedIntelCategories` is declared, reset on focus change, never read anywhere. `mapVisibleCategories` is declared, reset to `null`, read exactly once inside a `?.let` that can never execute since nothing ever assigns it non-null. Discovery rendering always uses the unfiltered list — the category-filter plumbing that looks present does nothing.
3. **The 4-point "target box" feature is fully orphaned but still wired end-to-end.** The JS mask/hole-punch effect and Kotlin state push on every recomposition, but `addPointToTarget` has zero callers — a prior fix repointed long-press to always drop a plain pin instead. `targetPoints` can never become non-empty through any UI path. `TargetingControls` (its "N/4 points" UI) is correspondingly dead too.
4. **Sniper mode is dead state** — reset to `false` in one place, no toggle UI anywhere, no reader anywhere. A remnant of the dead `MapOverlayComponents.kt`'s `MapToolSidebar`, which had a real sniper-mode toggle that got dropped when the map UI was rewritten inline, leaving the ViewModel-side state behind.
5. **Two entirely dead files**: `MapOverlayComponents.kt` (191 lines — `MapTopBar`/`MapToolSidebar`/`MapBottomHUD`) and `SocialComponents.kt` (113 lines — `SocialIntelView`/`SocialPostItem`), zero callers each, both superseded by newer inline/separate equivalents.
6. **`DispatchCenterView`'s `shareToCommunity` toggle is unreachable** — the backend plumbing genuinely supports "post to real platforms AND the community feed," but the screen declares the state var, never surfaces a switch for it, and hardcodes `false` at the actual call site.
7. **Hardcoded placeholder weather shown as real** — `WeatherDetailPopup`'s extended forecast falls back to two literal hardcoded lines ("Day 1: 29°C / Clear Sky", "Day 2: 27°C / Partial Cloud") whenever the real forecast array is short, with no indication to the user these aren't real.
8. **`CelestialLedger`'s NASA link is the one surviving Custom-Tabs call** in a module where every other outbound link was deliberately migrated to the in-app browser (documented inline at several other sites) — inconsistent, and `CelestialLedger` doesn't even have an `onOpenBrowser` param to fix it with.
9. **The reaction picker is cosmetic only** — 9 distinct emoji reactions, every single one calls the same `onLikeClick()` with no reaction type ever recorded or sent anywhere.
10. **A user's own posted comment doesn't appear locally** — `onSendComment` posts to the backend but never mutates the local post's comment list; it won't show until a full feed resync happens to pull it back.
11. Minor: `NewsItem`'s "pinned" icon branch resolves to the identical icon in both cases — only tint color differs, reads like an unfinished filled/outline distinction.
12. **`EarthCamOverlay.kt` is known-dead mock code**, already self-acknowledged in a `DashboardScreen.kt` comment — fake stream URLs, a fake PTZ joystick, a drone-IP field with no real connection logic. Pending a build-or-delete decision, not currently reachable.
13. **`AdSplitScreenHost.kt` was built specifically to wrap the Social feed but never wired in** — `DashboardScreen` renders `SocialPagerView` directly, unwrapped. The underlying `AdHostViewModel` is real and correctly used elsewhere (Market, Seller, Games) — only this wrapper is dead.

## Open questions

1. Is the ambiguous-location dialog bug (#1) already known, or newly surfaced here? It's a clean, reproducible break hit by anyone whose city search returns multiple matches.
2. Is `TacticalRepository` vs. `TacticalMapViewModel`'s split of "what's durable" intentional, or should more state move into the repository for consistency?
3. Build or delete `EarthCamOverlay.kt`?
4. Re-wire an entry point for the target-box/sniper-mode features (the mask/hole-punch visual is distinctive), or strip the dead code?
5. Should `shareToCommunity` get a real toggle, or should the parameter be removed from the backend-facing calls if "both at once" isn't actually wanted?
6. Is the reaction picker meant to eventually record distinct reactions, or is "9 emoji, all mean like" the intended final behavior?
7. Is anonymous-user data sharing (saved intel/history keyed to the literal string "anonymous" when logged out) intentional, or should it be device-scoped instead?
