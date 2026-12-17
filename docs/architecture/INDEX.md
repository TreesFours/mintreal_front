# Mistreal Architecture Map

A from-the-ground-up map of both repos (Android frontend here, Node backend in `backend/docs/architecture/`), written because repeated work on this project kept re-discovering things that were already built, already fixed, or secretly entangled with something else. Each file below covers one module: what it does, the real data flow, what's live vs. dead/placeholder, and anything confusing enough to be worth a direct question.

Status key: ✅ done · 🔄 in progress · ⬜ not started

**Mapping pass complete (27/27).** See [`FINDINGS.md`](FINDINGS.md) for the consolidated, ranked findings and the open questions from this pass.

## Frontend (this repo)

| Module | File | Status |
|---|---|---|
| data/api + data/model (DTOs, Retrofit contract) | `data-api-model.md` | ✅ |
| data/repository | `data-repository.md` | ✅ |
| data/local (Room + DataStore) | `data-local.md` | ✅ |
| ui/dashboard (Dashboard, tactical map, Intel/Scan, Celestial VM, social feed) | `dashboard-map.md` | ✅ |
| ui/player + ui/celestial (Player screen, Sky Measure) | `player-celestial.md` | ✅ |
| ui/business (business hub, meetups, comfort meet, ads) | `business.md` | ✅ |
| ui/chat (AI chat, minichat, social chat UI) | `chat.md` | ✅ |
| ui/settings | `settings.md` | ✅ |
| ui/health (heart rate, posture, skin timeline) | `health.md` | ✅ |
| ui/camera (AR filters) | `camera.md` | ✅ |
| ui/market + ui/watch + ui/guardian | `market-watch-guardian.md` | ✅ |
| ui/browser + ui/email + ui/novels + ui/games | `browser-email-novels-games.md` | ✅ |
| ui/profile + ui/call + ui/auth + ui/subscription + ui/onboarding + ui/boot + ui/splash | `profile-call-auth-misc.md` | ✅ |
| ui/components + ui/util + ui/theme + ui/navigation | `shared-ui-infra.md` | ✅ |
| domain + di + notifications + MainActivity/MistrealApp | `app-wiring.md` | ✅ |
| worker + service + data/webrtc + data/worker | `background-realtime-infra.md` | ✅ |

## Backend (`backend/`)

| Module | File | Status |
|---|---|---|
| index.ts (bootstrap + inline routes + workers) | `backend-index.md` | ✅ |
| services: aiService + ai/ provider adapters + astroService | `backend-ai-services.md` | ✅ |
| services: socialService + socialPlatforms/ + youtubeService | `backend-social.md` | ✅ |
| services: commerce (ads, addons, market data, banks, stripe, Google Play, cloud storage, email account) | `backend-commerce.md` | ✅ |
| services: intelligence (news, weather, disasters, holidays, discovery, location photos) | `backend-intelligence.md` | ✅ |
| services: realtime (call/watch/liveAI/liveCam signaling, queue, webhooks) | `backend-realtime.md` | ✅ |
| routes group 1 (business, market, ads, advert, meetup) | `backend-routes-1.md` | ✅ |
| routes group 2 (social, emergency, user, review, need, email) | `backend-routes-2.md` | ✅ |
| routes group 3 (game, liveCam, webhook, camera, cloudStorage, aiProvider) | `backend-routes-3.md` | ✅ |
| models (31 Sequelize model files) | `backend-models.md` | ✅ |
| middleware + utils + types | `backend-middleware-utils.md` | ✅ |

## Reading order for a newcomer

1. `data-api-model.md` + `backend-index.md` together — the actual client/server contract.
2. `data-repository.md` + `data-local.md` — how the Android app holds and fetches state.
3. `dashboard-map.md` — the single most complex and most bug-prone module.
4. Everything else, roughly in the order listed above.
