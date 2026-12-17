# ui/health/ — heart rate, posture check, skin photo timeline

## Purpose

**Heart Rate** (`HeartRateScreen.kt`/`HeartRateViewModel.kt`) — camera-based PPG: fingertip over the rear camera + flash for 15s, BPM derived from the brightness-ripple time series. **Posture Check** (`PostureCheckScreen.kt`/`PostureCheckViewModel.kt`) — live front-camera + ML Kit pose detection, real-time shoulder-level and forward-head feedback. **Skin Photo Timeline** (`SkinPhotoTimelineScreen.kt`/`SkinPhotoViewModel.kt`) — dated photo log with label/notes, browse/view/delete, no automated analysis. All three carry explicit "not a medical device" disclaimers.

## Data flow

All three are **genuinely real, not simulated** — the cleanest module found so far relative to other placeholder findings in this app:

- **Heart rate**: CameraX `ImageAnalysis` feeds raw YUV frames in; luma is averaged from real Y-plane bytes; BPM comes from real peak detection with physiological guard rails (BPM 35-220, min 3 peaks, min std-dev) that surface a `LOW_SIGNAL` state rather than fabricate a number on bad signal. Explicitly v1/batch by design — the full 15s window is collected before any peak detection runs, no live/streaming BPM.
- **Posture**: ML Kit's on-device `pose-detection` client computes shoulder-level and forward-head-depth heuristics from real landmark coordinates, debounced over 5 frames.
- **Skin timeline**: real photo capture via the system camera intent → copied to `filesDir/skin_photos/` → Room-persisted (`SkinPhotoEntity`, DB v22, properly registered — not orphaned) → rendered via Coil reading the file directly. No MediaStore, no cloud upload. Comparison is manual (scroll the grid), no image-diff.

None of the three call any backend endpoint. The only non-local touchpoint is reading Firebase Auth's locally cached `uid` to scope Room rows per-user (not a network call). Both camera screens reuse the exact same permission-request pattern as `ArFilterCameraScreen.kt` (check → launcher → auto-request → "Grant Access" fallback button). No `BODY_SENSORS`/`ACTIVITY_RECOGNITION`/Health Connect permissions needed or declared.

**Navigation**: Heart Rate has two entry points — Dashboard → Health Hub, and a Settings shortcut that bypasses the hub directly. Posture Check and Skin Photo Timeline are reachable only via the Health Hub, no secondary shortcut — less discoverable, not dead.

## Gotchas

- No fake/placeholder data found anywhere in this module.
- `HealthToolRow`'s `enabled` parameter defaults true and no call site ever passes false — vestigial flexibility, not a bug.
- `SkinPhotoTimelineScreen`'s inline comment about `FileProvider`'s cache path being the only declared path is confirmed accurate (`file_paths.xml` only declares `cache-path`/`external-path`, both `path="."`), not stale.

## Open questions

- Are the posture heuristic thresholds (forward-head 0.18, shoulder-level 0.12) tuned from real user testing, or initial guesses? No calibration file found.
- Does skin photo capture ever validate lighting/focus consistency for "same spot over time" comparisons? Currently none — pure manual log.
- Could Firebase Auth state ever go stale/null in a way that silently merges a logged-in user's skin photos into the `"guest"` bucket? Not traced in this pass — would need the full sign-in/sign-out lifecycle, out of scope here.
