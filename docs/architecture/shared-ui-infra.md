# ui/components/ + ui/util/ + ui/theme/ + ui/navigation/ — shared presentational infra

## Purpose

**`ui/navigation/`** — one file, `Routes.kt`: ~48 route-string templates/builders (explicitly replacing hand-built encode/decode that used to live in `MainActivity.kt`). Not the nav graph itself. **`ui/components/`** — a small genuinely-reusable set: `GlassPanel` (frosted-glass surface), two map-pin-picker dialogs, one animated icon. **`ui/util/`** — the app's one real shared media player (`VideoPlayer.kt`), a YouTube IFrame wrapper, an AI-drafting popup/bubble pair reused by three features, assorted single-purpose dialogs. **`ui/theme/`** — Material3 ColorScheme/Typography; thin, no custom Shapes, Typography only overrides `bodyLarge`.

## Data flow

**Navigation graph lives entirely in `MainActivity.kt`** (41 `composable()` registrations, confirmed the only file besides `Routes.kt` referencing `composable(`/`NavHost(`) — screens only call `navController.navigate(Routes.xxx(...))`; the graph wiring and argument extraction are fully centralized, not spread across feature modules.

**`VideoPlayer`/`FeedVideoPlayer` are confirmed the single real shared media player** — grep for `ExoPlayer.Builder` across the whole app returns only these two instantiations. `VideoPlayer()` is called from Player's local-video tab, the dashboard ad host, and three places in chat (input bar, bubble, attachment editor); `FeedVideoPlayer()` from the dashboard social feed and Watch Hub's host screen. Exactly matches the "ExoPlayer-based, handles audio-only fine despite the name" description from the Player doc — one function, multiple call sites, no duplication.

**The AI-drafting trio** (`AiInsightPopup`/`AiReplyBubble`/`QuickVoiceAskDialog`) is reused across Market, Dashboard, and Chat — `AiInsightPopup` by all three, the other two only from Dashboard. `QuickVoiceAskDialog` deliberately keeps its own separate `VoiceRecorder` instance so it can't collide with a recording already happening elsewhere — a documented intentional parallel implementation, not duplication debt.

## Gotchas

- **WebView is NOT centralized the way VideoPlayer is** — 7 files independently instantiate/configure `WebView`: browser, location picker, YouTube wrapper, game player, the tactical map, the disaster-alert mini-map, and the dead EarthCamOverlay. The code's own comments admit this is hand-copied convention, not shared infrastructure — each new WebView's config comment cross-references "the config that fixed this exact bug" in an earlier one, exactly the same pattern already flagged for the backend's three-way Socket.IO duplication.
- **Theme coverage is thin and routinely bypassed** — no custom `Shapes` object exists at all; hardcoded `Color(0x...)` literals appear in 35+ files outside `ui/theme/`, including inside some of the "shared" files themselves (`NukeIcon.kt`, `GlassPanel.kt`'s raw `Color.White`/`Color.Black` alphas). The base ColorScheme is a floor, not an enforced ceiling.
- **Four genuinely dead color constants**: `Purple80`/`PurpleGrey80`/`Purple40`/`PurpleGrey40` in `Color.kt` — leftover Compose-template stock colors with zero references anywhere in `ui/theme/` or elsewhere (`Pink80`/`Pink40` from the same block ARE used, as `tertiary`).
- Inconsistent import style at several call sites (fully-qualified inline references instead of plain imports) — cosmetic, signals later/different-pass additions without normalizing.
- No dead components found otherwise — every file in all four packages has at least one confirmed external caller.

## Open questions

- Should WebView configuration eventually be factored into one shared config helper, given it's now been independently copy-pasted into 3-4 places each citing the others' bugfixes?
- Are the four orphaned Purple/PurpleGrey constants safe to delete, or intentionally kept as a reference palette?
- Does any module outside this pass's scope have its own local ExoPlayer/WebView wrapper duplicating these shared ones? A whole-repo grep found none, but worth re-confirming once remaining modules are mapped.
