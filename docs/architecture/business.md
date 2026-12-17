# ui/business/ — business hub, meetups, comfort meet, ads (14 files)

## Purpose

**Business registration/profile/inventory** (`SellerCommandScreen.kt`, `BusinessViewModel.kt`, `BusinessDetailScreen.kt`) — register a physical/local business (name, category, GPS-verified address, owner photo, per-platform handles), then manage as a seller: logo, inventory items with photos/prices, self-promotion ad launch. `BusinessDetailScreen` is the buyer-facing read view: ad banner, confirmed-meetup trust stats, inventory carousel, testimonials, Share gated on a confirmed meetup. `DiscoverySearchScreen.kt` is the buyer-side marketplace search — proximity+trust-ranked results from a real cross-device backend directory.

**Meetup proposal/confirm** (`MeetupScreens.kt`, `MeetupViewModel.kt`) — `ProposeMeetupDialog` launched from a chat to propose a shared location+time, either `business` (in-person transaction) or `comfort` (personal safety check-in). `MeetupListScreen` lists own meetups, confirms via GPS+proof-photo+outcome+optional review for business type, or routes into `ComfortMeetScreen` for comfort type.

**Comfort-meet proximity check** (`ComfortMeetScreen.kt`, `ComfortMeetViewModel.kt`) — repeatedly pings the backend with live location on an adaptive interval (6s/12s/20s by `ResourceMonitor` pressure) until the server cross-checks both sides and reports confirmed. Hosts a manual "Something's wrong" panic button firing a real Guardian/emergency alert.

**Business advertising** — two genuinely distinct systems share this folder: `AdvertiseScreen`/`CreateAdDialog` (in-house, premium-gated, single rotating self-promotion ad; `AdRepository`/`/api/ads`) vs. `AdsConnectionsScreen`/`AdsViewModel` (external Meta/Google/TikTok ad accounts via Zernio OAuth, real paid campaigns; `AdsRepository`/`/api/ad-campaigns`). A third system, `advertRoutes.ts`/`Advert` (`/api/adverts`, marketplace "flash adverts"), is **not used anywhere in this folder** — it belongs to `ui/market/`.

## Data flow

| ViewModel | Repositories |
|---|---|
| `BusinessViewModel` | `BusinessRepository`, `AdRepository`, `VerifiedFaceRepository`, `PreferenceManager`, `LocationHelper` |
| `MeetupViewModel` | `MeetupRepository`, `LocationHelper`, `DeviceIdProvider` |
| `ComfortMeetViewModel` | `MeetupRepository`, `LocationHelper`, `ResourceMonitor`, `HandleDistressUseCase`, `DeviceIdProvider` |
| `AdsViewModel` | `AdsRepository`, `BusinessRepository` |

**Guardian/panic wiring confirmed correct end-to-end**: `ComfortMeetScreen` → `triggerPanic()` → `HandleDistressUseCase(triggerType="meetup_panic")` → `InfoRepository.fireEmergencyAlert` → backend `EmergencyAlert` row, matching the type union and `emergencyRoutes.ts`'s `notifyConfirmedContacts` — the same trigger type the backend's own `sweepSilentMeetups` escalation uses automatically.

**Real dedup gap**: the backend sweep's duplicate-alert guard matches the literal substring `meetup #<id>` in `distressSignature`, but the manual panic button never passes a meetup ID anywhere — `ComfortMeetScreen` calls `triggerPanic()` with no arguments even though `meetupId` is in scope, and the ViewModel hardcodes a signature with no ID interpolated. Net effect: if a user manually panics on a comfort meet and that same meetup later also goes silent past the auto-sweep's window, the sweep won't recognize the manual alert as covering it and creates a **second, duplicate** `EmergencyAlert`. Contradicts the VM's own doc comment claiming both paths are indistinguishable in the alert feed — true for `triggerType`/UI, not true for backend dedup.

## Gotchas

- **Dead code**: `BusinessHubModels.kt`'s `ConnectedPlatformInfo`/`BusinessHubState` have zero references anywhere (confirmed via full-repo grep); only `BusinessCategories` in the same file is used.
- **Hardcoded placeholder data**: `DiscoverySearchScreen`'s `DigitalAssetTicker` is a scrolling marquee of static, never-fetched crypto/stock prices — cosmetic filler only.
- **"Jumia" naming** (`JumiaCategoryGrid`) — a real African e-commerce company's name, likely a design-reference holdover, harmless but worth renaming.
- **Three "ad" systems clarified, not a collision**: `adRoutes.ts`/`AdRepository` (self-promo), `adsRoutes.ts`/`AdsRepository` (external campaigns), `advertRoutes.ts`/`Advert` (marketplace flash adverts, used only by `ui/market/`) — `index.ts` itself documents the naming-collision risk between the first two.
- **`AdsRepository.deleteCampaign`/`getCampaignAnalytics` are implemented with matching endpoints but never called** — no delete-campaign or analytics UI exists in this folder. Likely half-finished, not confirmed dead elsewhere either.
- **`SellerCommandScreen`'s `onOpenAds` always passes an empty connected-platforms list** rather than the business's real connected accounts — harmless since `AdsConnectionsScreen` re-fetches live on open anyway, but the passed snapshot is always a no-op placeholder.
- **Comfort-meet device-ID pairing is manual/out-of-band** — no way to resolve a chat contact to a Mistreal deviceId, so both sides must verbally share/type their own code. Acknowledged in-code as "the simple, working alternative," a real UX limitation not a bug.
- **Buyer-vote UI silently no-ops for the wrong side** — the up/down "Rate this sale" vote only records if this device is actually the buyer's side; otherwise harmless no-op, invisible to the user firing it.

## Open questions

- Are `AdsRepository.deleteCampaign`/`getCampaignAnalytics` genuinely unfinished UI, or deliberately held back pending the Zernio Ads add-on's reliability?
- Is the manual-panic/auto-sweep `distressSignature` dedup mismatch a known accepted gap, or an oversight worth fixing (e.g. a real `meetupId` passed through to the manual panic path)?
- Is `BusinessHubModels.kt`'s dead state superseded by `BusinessViewModel`'s live StateFlows from a refactor, or forward-looking stubs for unbuilt UI?
