# Consolidated findings — full architecture mapping pass

All 27 module docs (16 frontend + 11 backend, see `INDEX.md`) are done. This file pulls the findings that matter most across all of them into one place, ranked by how much they should change what we do next. Full detail and file:line citations live in each module doc — this is the synthesis, not a replacement for them.

## 1. A real, live crash — fix first

**Screen recording is fully broken and will crash on tap.** `ScreenRecordService.kt` is a stub (no `MediaProjection`, no actual recording — `startRecording()` just posts a notification) **and it is not declared in `AndroidManifest.xml` at all.** Both call sites (chat's screen-record button, the map's) call `startForegroundService()` directly against this unregistered component with no try/catch. The first real tap throws. (`background-realtime-infra.md`)

## 2. Safety-system findings (Guardian/SOS/meetups)

- **`emergencyRoutes.ts` has almost no server-side auth** — contacts, alerts, safe-zone, SOS preferences all trust a client-supplied `deviceId` with zero Firebase check. This matches the backend's wider "device-anonymous by design" philosophy (confirmed deliberate elsewhere — BYOK keys work the same way so anonymous users keep access), but it's the one domain where the stakes are highest. (`backend-routes-2.md`, `backend-middleware-utils.md`)
- **Safe-zone anti-coercion is enforced only by the official app's UI**, not the server — `PATCH /safe-zone` has no server-side check at all; the server comment admits it can't tell a live GPS fix from a typed one. Confirmed the Android app itself never exposes a manual-entry path, so this holds *as long as nobody uses a modified client or calls the API directly*. (`backend-routes-2.md`, `market-watch-guardian.md`)
- **The automatic SOS path (`HandleDistressUseCase`) doesn't fail closed** — if GPS is unavailable the instant it fires, it silently sends `(0.0, 0.0)` instead of refusing, unlike every other Guardian action which fails closed. A SOS with a bogus location is arguably worse than one that visibly errors. (`market-watch-guardian.md`)
- **Manual panic button (comfort-meet) never passes a meetup ID**, so the backend's automatic silent-meetup sweep can't recognize it as covering the same meetup — a user who panics and then goes silent on the same meetup gets a **second, duplicate** alert, not a missed one. Low-severity but real. (`business.md`, `backend-routes-1.md`)
- **Two backend webhook endpoints do the same job with inconsistent signature-check behavior** when `ZERNIO_WEBHOOK_SECRET` is unset — one fails closed, one fails open. Worth confirming which URL is actually registered with Zernio and killing the other. (`backend-realtime.md`)
- **Insecure hardcoded fallback secrets** if certain env vars are ever unset: the meetup/SOS-response HMAC key, and a literal promo code (`MISTREAL2026`) that unlocks Pro for free. Self-documenting in the code, but worth a one-time check that these env vars are actually set in production. (`backend-routes-1.md`, `backend-routes-2.md`)
- Minor ownership gaps with low real-world exploitability (not reachable through the app's own UI, only via a direct API call with a guessed sequential ID): `adsRoutes.ts` campaign update/delete/analytics, `marketRoutes.ts` alert delete/acknowledge. (`backend-routes-1.md`, `market-watch-guardian.md`)

## 3. Firebase login doesn't actually secure anything server-side

Firebase auth is a real, enforced *client-side* gate (you can't use the app without logging in), but the Firebase identity is never linked to the `deviceId` the backend actually keys almost everything on. Two different Firebase accounts on the same phone would see identical backend data. The Bearer token gets attached to every request, but most routes never check it. This isn't necessarily wrong — it's a deliberate anonymous-usability tradeoff documented in the BYOK code — but worth deciding whether that's still the intended posture now that real money (Stripe/Play Billing) and BYOK provider keys are in play. (`profile-call-auth-misc.md`, `backend-middleware-utils.md`)

## 4. Things that look real but aren't (fake/placeholder data shown to users)

- **Weather**: extended-forecast popup falls back to two hardcoded lines ("Day 1: 29°C / Clear Sky"...) with no indication it's fake. (`dashboard-map.md`)
- **Market**: a large hardcoded fallback quote list (BTC/ETH/GOLD/SILVER/etc, made-up prices) displays whenever the real watchlist call returns empty — exactly where Twelve Data's free-tier commodity gap surfaces as plausible-but-fake numbers. (`market-watch-guardian.md`)
- **Discovery/Market ticker**: `DigitalAssetTicker` is a static marquee, never fetched, purely cosmetic. (`business.md`)
- **Live cams**: both the backend's `liveCamRoutes.ts` and `WatchHostScreen`'s "World Cams" picker are hardcoded placeholder lists, including a non-functional LAN RTSP address. A custom-RTSP input field is offered but nothing non-YouTube ever actually plays. (`backend-routes-3.md`, `market-watch-guardian.md`)
- **Owner Profile**: photo gallery uploads aren't persisted (discarded on screen exit), occupation/location edits have no save call at all, the "Friends" section is actually your connected social platforms relabeled, and the "Reputation Score" star rating is a **random number regenerated every time the screen renders** — none of this touches the backend. (`profile-call-auth-misc.md`)
- **"Register My Face" in onboarding** doesn't register a face — it's a generic fingerprint/PIN prompt with misleading copy; the real face-detection code exists elsewhere in the app, just not wired here. (`profile-call-auth-misc.md`)

## 5. Dead code / half-built features — need a build-or-cut decision

- `EarthCamOverlay.kt` (dashboard) — self-acknowledged dead mock, fake PTZ joystick.
- Map's 4-point "target box" / sniper mode — fully orphaned, no entry point, still running its visual effect every frame.
- `AdSplitScreenHost.kt` — built specifically for the Social feed, never actually mounted.
- Watch Hub's "co-host" feature — fake on both sides (host dialog never triggers; viewer buttons are Toast-only, not wired to any channel).
- Backend `queueService.ts` (BullMQ/Redis) — fully dead, never imported; the one feature that looked like it needed it uses a different mechanism instead.
- A handful of dead preferences: `is_pro`'s setter, `auto_approve_actions`, `social_sync_enabled`, a local `emergency_contacts` copy superseded by the real backend table, `isPersistentSceneModeEnabled` (works, but has no UI switch to toggle it).
- Settings' "Randomize Frequency" dialog — looks like it saves something, is a literal empty stub.
- Two near-duplicate social-platform-linking screens (`SocialAuthScreen` vs `SocialConnectionsScreen`) — only one is reachable; the other might be dead.
- `BrowserSettingsScreen.kt` — superseded by an inlined Settings section, route still registered but nothing navigates to it.

## 6. Confusing-but-intentional (resolved, no action needed — just worth knowing)

- **Three separate "ad" systems** (self-promo ads, external ad campaigns, marketplace classifieds) are deliberately distinct, not a naming collision — the code itself documents this.
- **Two separate email features** (send-only shared account vs. your own real connected IMAP/SMTP account) are deliberately distinct, no merging.
- **Three independent Socket.IO/WebRTC stacks** (call, live-AI, watch) are hand-duplicated on *both* client and server, by apparent design rather than oversight — no shared base class exists anywhere, confirmed at both the signaling layer and the raw WebRTC peer-connection layer.
- The "global most-recently-moved-user" news-personalization bug from an old backlog note is **already fixed** in current code — safe to retire that backlog item.
- God Mode's settings UI does exist (in Settings, not in Chat) — resolves an open question from earlier in this pass.

## 7. One thing already connected back to a real incident

TheSportsDB runs on two overlapping schedules against an already-once-killed shared test key — flagged during this pass as "the next NewsAPI-shaped outage," and very likely the direct cause of `403` sports-fetch errors already seen in this session's own production logs before the mapping pass even started. (`backend-intelligence.md`)

## Questions for you

Numbered to make them easy to answer selectively — no need to go in order:

1. Want me to fix the screen-recording crash now (register the service + wire real `MediaProjection` recording), or is that feature intentionally on hold?
2. On the SOS `(0.0, 0.0)` fallback — should it refuse to fire instead, matching the rest of Guardian's fail-closed behavior?
3. Is Firebase-login-disconnected-from-deviceId the posture you want going forward, now that billing and BYOK keys are live? Or should accounts and deviceId get properly linked at some point?
4. Any of the "looks real but isn't" items (weather/market placeholders, the random reputation score, the fake Owner Profile edits) you didn't know about and want prioritized?
5. For the dead/half-built list — any of these you actually want finished (Watch co-host, the target-box map tool, the duplicate social-linking screen) rather than deleted?
6. Should I kill the Zernio webhook endpoint that isn't actually registered, once we confirm which one Zernio calls?
