# worker/ + service/ + data/webrtc/ + monitor/ — background and realtime infra

## Purpose

WorkManager jobs for periodic/delayed upkeep, foreground services for calling/screen-sharing/voice/recording, the Android-side WebRTC plumbing for Call and Watch, and one app-wide device-pressure signal source (`ResourceMonitor`) several of the above — and some UI ViewModels — read to throttle themselves under battery/thermal/memory/network stress.

## Key files / data flow

**WorkManager catalog** (all registered once in `MainActivity.setupBackgroundWorkers()`, `KEEP` policy):

| Worker | Interval | Constraints |
|---|---|---|
| WeatherAlerts | 1h | network |
| NewsAlerts | 2h | network |
| CelestialTracking | 30min | network |
| TrendHistoryExpiry (the 4-day trend-staleness purge) | 1 day | none |
| SilentPartner | 4h | none |
| SafeHavenCheckin | 30min | none (repeats while a Guardian alert is active) |
| MarketAlerts | 30min | network |
| RevealDelayedReplyWorker | one-shot, `setInitialDelay` | none — ad-hoc, enqueued from `ChatViewModel.scheduleDelayedReveal()` |

No other periodic cleanup/sync job exists beyond this list.

**Foreground services**: `CallService` (symmetric 1:1 call, own WebRTC lifecycle, 45s ring-timeout, pressure-driven capture/bitrate scaling); `WatchHostService` (screen-share host via `MediaProjection`, one `PeerConnection` per viewer, dual signaling — Socket.IO + Bluetooth/Wi-Fi-Direct `NearbyTransport` — local recording, viewer-count capping by pressure); `VoiceService` (TTS "radio mode"); `MistrealFirebaseMessagingService` (the only server-push channel, handles incoming-call/new-DM pushes); `CallDeclineReceiver` (lightweight decline without a foreground-service risk); `ScreenRecordService` — **a stub, see Gotchas**.

**WebRTC peer-connection lifecycle — Call and Watch are independently implemented, confirmed, mirroring the backend's own Socket.IO duplication one level deeper.** Both create their own `EglBase`/`PeerConnectionFactory`, both hardcode the identical single STUN-only config with no TURN server (flagged in-code as a known gap), both independently hand-roll offer/answer/ICE handling and pressure-based capture/bitrate scaling — same shape, separately written, different numeric tables. What they actually share is trivial: a factory-init guard (`WebRtcInitializer`) and no-op observer base classes (`SimpleObservers`) — no shared "PeerConnectionSession" abstraction exists. The STUN URL literal is copy-pasted in both files rather than a shared constant, so a future TURN-server fix needs applying twice.

**`ResourceMonitor`** — `@Singleton`, four signal sources: sticky battery broadcast, `PowerManager` thermal listener (API 29+ only, no fallback below that), `ConnectivityManager.NetworkCallback`, polled `ActivityManager.MemoryInfo` every 20s — collapsed into one `PressureLevel` (NONE/MILD/MODERATE/SEVERE). Consumed by `CallService`, `WatchHostService`, `ComfortMeetViewModel` (ping interval), `WatchViewerViewModel`, and `TacticalMapViewModel` (live-location GPS poll backoff). `ensureMonitoring()` is called redundantly from 5 separate entry points — harmless by design (idempotent guard), but there's no single app-start call site; it's "whoever gets there first."

## Gotchas

- **Dead/broken screen-recording feature — a real, user-facing bug.** `ScreenRecordService` is a pure stub: `startRecording()` only posts a notification, `pause`/`resume` are empty no-ops, there is no `MediaProjection`/`MediaRecorder`/`MediaCodec` anywhere in the file. Worse, **the service is not declared in `AndroidManifest.xml` at all**. Two real call sites — chat's screen-record button and the map's — call `startForegroundService()` directly with this unregistered component and no try/catch, which **will throw at runtime the first time a user actually taps either screen-record button.** The `ScreenRecordingController.kt` comment claiming "ScreenRecordService owns the actual recording logic" is stale/aspirational, not accurate.
- **No TURN server anywhere** — both Call and Watch will fail to connect across symmetric/carrier-grade NAT, a known, unfixed, in-code-flagged gap.
- **`VoiceService` manifest foreground-service-type mismatch** — declared as `microphone|location` but the service never touches either API, pure TTS playback. Over-declared, won't crash, but inconsistent and could trip a Play Store policy review for an unused capability.
- **`CallService`'s 45s ring-timeout is a plain coroutine Job, not WorkManager-backed** — doesn't survive process death, unlike `RevealDelayedReplyWorker`'s equivalent pattern elsewhere in the app. Combined with the backend having no server-side `activeCalls` expiry, nothing cancels a ring if the caller's own process dies right after starting it.
- **No foreground-service restart/retry handling anywhere** — all services return `START_NOT_STICKY` with no `onTaskRemoved` override. If the OS kills a mid-call or mid-screen-share process under memory pressure, there's no code path that resumes or even signals the other party cleanly — the remote side just sees a silent connection drop, since the explicit "call ended"/"host left" message never gets sent.
- Thermal pressure signal is API 29+ only, no fallback below Android Q — devices below that get `PressureLevel` derived purely from battery/memory/network.

## Open questions

- Is `ScreenRecordService`'s missing manifest entry and stub implementation a known/intentional placeholder, or a true regression that should be fixed immediately given the UI actively wires up buttons that will crash on tap?
- Does `WatchViewerViewModel` (just outside this scope's directory boundaries, under `ui/watch/`) duplicate `WatchHostService`'s offer/answer logic the same way Call and Watch duplicate each other? Needs a follow-up check.
- Is `CallService`'s non-WorkManager-backed ring-timeout an intentional simplification, or a gap analogous to the delayed-reply pattern already used elsewhere for "survive process death" actions?
