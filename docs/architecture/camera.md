# ui/camera/ — AR filter camera (4 files + util/ar/ support pipeline)

## Purpose

A live Snapchat/Instagram-style AR camera: CameraX preview + ML Kit face tracking driving anchored emoji stickers, an optional AI FaceSwap live warp against a "verified face" identity, a photo/video shutter (tap = photo, hold = video), and an optional voice-changer baked into recorded video audio. **Only entry point**: the chat composer (`ChatScreen.kt`'s `showArCamera` toggle) — captured media returns as a pending chat attachment, never saved to the gallery.

## Key files

`ArFilterCameraScreen.kt` — the screen: CameraX bind (`Preview`+`ImageAnalysis`+`ImageCapture`+`VideoCapture`, with a fallback bind that drops `ImageAnalysis`/live face tracking if the full combination throws on a given device's HAL), the permission pattern (camera required, mic optional — same "Grant Access" pattern reused across the app), shutter gesture, FaceSwap/VoiceFx picker dialogs, sticker carousel. `ArCameraViewModel.kt` — drives `FaceTracker.analyze` per frame, prepares a swap target once per selection, bakes stills/video with the active filter. `ArStickerCatalog.kt` — 41-entry sticker catalog, all with functional anchor/tint — none are stubs. `ArStickerOverlay.kt` — live Compose Canvas overlay (not GL): draws the FaceSwap warp, then sticker/tint.

Supporting pipeline in `util/ar/`: `FaceTracker.kt` (two ML Kit clients — FAST-mode sparse landmarks for sticker anchoring, ACCURATE-mode full-contour mesh only once a swap target is live), `FaceMesh.kt`/`DelaunayTriangulator.kt`/`FaceSwapCompositor.kt` (per-triangle affine warp + feathered edge), `FrameMapper.kt` (ML Kit coordinate space → screen space), `StickerBitmapRenderer.kt`/`VideoFilterBaker.kt` (still/video baking via Media3 Transformer), `FaceSmoother.kt`.

## Data flow

**Uses real ML Kit face tracking** (not orientation-only like Sky Measure) — continuous per-frame detection via the `ImageAnalysis` analyzer, since filters/FaceSwap need real landmarks and dense contour meshes.

**FaceSwap shares its core rendering mechanism with the chat module's face-swap, confirmed by the code's own doc comment** ("reducing 'two separate face-swap systems' to one shared mechanism"): `ChatViewModel.quickFaceSwap` calls `FaceSwapImageUtil.swapFaceInImage` using the same injected `FaceTracker` singleton and the identical `DelaunayTriangulator`/`FaceSwapCompositor` classes this camera module uses. Three ML Kit client instances exist total app-wide (`FaceTracker.fastDetector`, `FaceTracker.meshDetector`, and `VerifiedFaceRepository`'s separate one-shot `FaceGuard` used only for registration-time "exactly one clear face" gating) — but the triangulated-warp math itself is one shared mechanism, not duplicated.

**Save/output**: photos/videos go to `context.cacheDir`, exposed via `FileProvider`, baked in-place with the active filter, then handed directly to `ChatViewModel.addPendingAttachment` as an in-memory attachment. **This is not the MediaStore/gallery pattern** used elsewhere in the app (skin timeline, local media scanner, screenshots) — AR camera output never becomes a gallery entry, only a chat attachment.

**Backend**: none. Entirely on-device — ML Kit detection, CPU triangulated warp, Media3 Transformer muxing. No Retrofit/OkHttp/BYOK reference anywhere in `ui/camera` or `util/ar`.

## Gotchas

- **No `ResourceMonitor` integration** — unlike comfort-meet's ping-interval adaptation, the Watch/Call services, and the tactical map, this screen runs continuous ML Kit inference plus a Media3 re-encode pass on every recorded video with zero thermal/battery backoff. The only continuous-loop camera-adjacent feature in the app found without this hookup.
- **"Smooth Skin" sticker is intentionally inert in the live preview** — it only applies once a still is captured or video is baked. Not a stub, but a likely user-facing surprise if untested live.
- **Video-bake path is explicitly self-documented as the least-verified piece of the whole AR camera** — both `ArFilterCameraScreen.kt` and `VideoFilterBaker.kt` directly flag that baked filters in saved video have never been confirmed against a real recorded clip.
- **Video face detection is sampled at ~10fps (`DETECTION_STEP_US = 100_000L`), not per-frame** — fast head motion will visibly lag the real face in baked video.
- No dead code found in `ui/camera/` itself.

## Open questions

- Is the missing `ResourceMonitor` hookup deliberate for this module, or an oversight given every other continuous-loop camera/call/watch feature has it?
- Is "no gallery save, only chat attachment" the intended product behavior, or a gap if users expect a normal camera-app save?
- Does the video-bake path actually work correctly on a real device? Flagged by the code itself as unverified — worth a real on-device test pass.
