# ui/browser/ + ui/email/ + ui/novels/ + ui/games/

## Purpose

**Browser** — a real in-app WebView browser (address bar, back/forward/reload, search-or-URL resolution) that replaced Chrome Custom Tabs as the app's general outbound-link surface, plus a per-WebView-instance SOCKS5/HTTP proxy feature (not system-wide). **Email** — the BYOK "connect your real IMAP/SMTP account" feature: connect, inbox, message detail, compose-via-real-account — explicitly distinct from a separate send-only feature living elsewhere. **Novels** — a searchable ebook-lookup tool against OpenLibrary (search books/authors/subjects, open an Archive.org scan or the OpenLibrary page in the in-app browser) — explicitly NOT the dashboard feed's passive daily "novel" item. **Games** — a mini-games catalog/player: grid with category filter/favorites, a dedicated play screen loading each game's resolved `playUrl` in its own embedded WebView with a small ad strip docked beneath.

## Data flow

**Browser consistency — not fully consistent; two more exceptions found beyond the already-known CelestialLedger NASA link.** `NovelSearchScreen` correctly routes through the in-app browser like every proper call site. But within this module group: `GameAdStrip`'s sponsored-ad click fires `ACTION_VIEW` directly to the system browser, and any game `playUrl` starting with a Play Store listing URL is handed to a system `ACTION_VIEW` intent instead of the in-app browser or the game WebView (Play Store listings don't render in an embedded WebView). The "in-app browser is the single surface" invariant now has three known exceptions (NASA, ads, Play Store links), none formally documented as policy.

**Email dual-flow confirmed genuinely separate, no merging** — real-account flow (`ui/email/`, `EmailAccountViewModel`→`EmailAccountRepository`→`/api/email-account/*`, IMAP-verified/password-stored/real inbox) vs. shared-sender flow (`ui/chat/EmailController.kt`, owned by `ChatViewModel`, surfaced only as a minichat drawer category, hits `/api/email/*`, explicitly send-only/no-inbox-sync). No shared ViewModel, repository, or screen between the two — mirrors the two-separate-Settings-screens pattern found elsewhere in this app.

**Novels confirmed NOT the dashboard feed's novel reader** — a separate, user-initiated active-search tool reached via its own route from the dashboard's bottom toolbar, hitting distinct backend endpoints (`/api/novels/search`, `/api/novels/read-url`) unrelated to whatever single `Article.type=="novel"` item the backend happens to pick for the passive feed that day.

**Games `playUrl` rendering does NOT reuse the browser module's WebView component** — `GamePlayScreen` builds its own separate WebView inline, independent of `BrowserViewModel`'s proxy pipeline (games are never proxied even if the user configured a browser proxy), with different config: forced hardware layer, zoom disabled, no navigation chrome, an https-only guard that refuses non-https URLs outright. It does add a `GameAdStrip` the browser doesn't have.

## Gotchas

- **`BrowserSettingsScreen.kt` is dead-but-functional** — by its own comment, superseded by an inlined Settings-hub section; its route is still registered in `MainActivity.kt` but nothing navigates to it anymore.
- **Proxy silently doesn't apply to games** — a user who configured a browser proxy would reasonably expect it to cover embedded games too; no such coverage exists and no messaging says so.
- **`GamesViewModel.loadGames(category)` is effectively dead for its intended purpose** — accepts a category param, called once with `null` at init; the category chip filter in the UI is actually done client-side on the already-fetched full list. The server-side category-query capability goes unused.
- **`NovelSearchViewModel.openBook`'s error branch silently swallows failures** — tapping a book that fails to resolve a read URL just quietly clears the loading spinner with no error message.
- Email account connect/compose screens have no explicit active-account guard — relies on the FAB only rendering when an account exists, an implicit rather than explicit contract (harmless in practice, no other nav path in).

## Open questions

- Is `BrowserSettingsScreen.kt`/its route meant to be deleted now that Settings-hub inlining is complete, or kept as an intentional fallback?
- Should `GamePlayScreen` eventually route through `BrowserViewModel`'s proxy pipeline, or is proxy-free intentional because games are "trusted" content?
- The growing count of in-app-browser exceptions (NASA, Play Store links, ad clicks) — worth documenting as policy rather than three independent ad-hoc decisions?
- Is `NovelSearchViewModel.openBook`'s silent failure intended UX, or an oversight that should surface an error message?
