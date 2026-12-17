# ui/player/ + ui/celestial/ — Player screen, Sky Measure (built this session)

Written directly, not via research agent — both built this session, so this reflects first-hand knowledge rather than a cold read.

## ui/player/ — PlayerScreen.kt + PlayerViewModel.kt

**Purpose**: a dedicated media player showing everything already on the phone (local video + music, via MediaStore) alongside a cached curated YouTube set, split into three explicit tabs (`PlayerTab` enum: `LOCAL_VIDEO`/`LOCAL_MUSIC`/`YOUTUBE`) rather than one mixed list. Replaced an earlier version that was YouTube-only and merged curated videos directly into the Socials feed.

**PlayerViewModel**: tracks `_localMedia` and `_youtubeVideos` as *separate* backing lists, recombined into one `videos` state on every refresh of either — so refreshing one source never clobbers the other. `loadLocalMedia()` runs `LocalMediaScanner.scanLocalVideos`/`scanLocalAudio` on `Dispatchers.IO`, called once the UI confirms media-read permission is actually granted (the ViewModel itself doesn't check permissions). `filteredVideos` applies a free, local-only text filter over `content`/`author` — no live YouTube search (that costs real quota, flagged explicitly rather than built).

**PlayerScreen**: requests `READ_MEDIA_VIDEO`+`READ_MEDIA_AUDIO` (API 33+) or `READ_EXTERNAL_STORAGE` (below), reusing the exact permission-request pattern from `ArFilterCameraScreen.kt`. Tap routing: a YouTube entry (`sourceUrl` starting with `"youtube://"`) opens `YoutubePlayerWebView`; anything else with a `sourceUrl` opens `VideoPlayer` (ExoPlayer-based, handles audio-only media fine despite the name).

**`util/LocalMediaScanner.kt`**: plain MediaStore `ContentResolver.query` against `Video.Media.EXTERNAL_CONTENT_URI` and `Audio.Media.EXTERNAL_CONTENT_URI`, mapped into `SocialPost` (reusing the existing feed-card model so both sources render through the same list/tap-handling code). Audio query is **not** filtered to `IS_MUSIC != 0` — that filter was tried and removed, since many real audio files (voice recordings, anything without full ID3 tagging) never get that flag set by the system's media scanner and were being silently excluded.

**Entry point**: one button, in the Intelligence feed's top bar (`FeedComponents.kt`). A second button used to also exist in Socials — removed, since it was the same destination via a confusing second door.

**Known gap**: on one real-device test, the YouTube tab showed zero videos despite the backend confirmed serving real cached data (`GET /api/feed/youtube` curl-verified with real results) and the client-side tap/search code tracing clean end to end. Root cause not found — needs a live logcat capture during an actual tap to pin down (device-specific WebView behavior is the leading suspect, not a logic bug).

## ui/celestial/ — SkyMeasureScreen.kt + SkyMeasureViewModel.kt + SkyMeasureOverlay.kt

**Purpose**: an AR-style tool, reached from the Celestial ledger, for measuring the apparent angular separation between two points in the sky (a tracked body, or any point the user taps/aims at) — plus a "relatable distance" analogy derived from that angle via a user-configurable scale, explicitly never presented as a real astronomical distance (there is no real linear distance between two sky objects at different distances from Earth — only the angle is physically meaningful).

**SkyMeasureScreen**: CameraX `Preview` only (back camera, no ML Kit/`ImageAnalysis` — positioning comes from device orientation sensors, not frame analysis, same bring-up pattern as `ArFilterCameraScreen.kt` minus its face-tracking pipeline).

**SkyMeasureOverlay**: a Compose `Canvas` over the live preview, drawing reticles for tracked points via a simple pinhole-camera projection (device azimuth/pitch vs. the point's azimuth/elevation, projected through an assumed fixed ~65° horizontal FOV — not real per-device Camera2 lens calibration; stated plainly as a known v1 approximation). **Fixed this session**: labels were originally drawn at a fixed offset from the point's screen position with no bounds checking, so a point near any screen edge (or a long measurement label) could render partially or fully off-canvas. `clampedTextPosition` now measures the actual text width and clamps so the full label always stays visible.

**`util/SkyMath.kt`**: `angularSeparation` (great-circle angle between two az/el pairs), `formatAngular` (degrees + arcminutes string), `relatableDistance` (angle × user-set scale, explicitly labeled "(analogy)" in the UI).

**Device pitch**: `SensorRepository`'s rotation-matrix math was already computing pitch every frame; it was just discarded before this feature needed it — now exposed on `OrientationData`/`DashboardViewModel` alongside the existing bearing.

**Two entry points**, per design: a general "tap any two points" button in `CelestialLedger`'s top bar, and a per-body button on each `CelestialObjectCard` that pre-anchors that body's real live position so the user only has to tap the second point.

**Deep-sky objects** (`util/DeepSkyCatalog.kt`, consumed by `CelestialViewModel`, not `ui/celestial/` itself, but directly related): JPL Horizons (everything else Celestial tracks) is solar-system-only — no black holes/galaxies/nebulae. A short hardcoded catalog (Sagittarius A*, Andromeda Galaxy, Orion Nebula, Pleiades, Ring Nebula) with fixed RA/Dec computes live alt/az via standard spherical astronomy math (Greenwich Mean Sidereal Time + hour-angle conversion) — no network call, no API key, reuses the exact same `CelestialObject`/`CelestialObjectCard` UI including the Sky Measure buttons with zero extra wiring.

## Settings

New "SKY MEASURE" section (unit: m/ft/mi, scale-per-degree slider, overlay color swatches) and the Player's "SOCIAL" section toggle (`isYoutubeInPlayerEnabled`) both follow the same `SettingsSection`/`PreferenceManager` flow+setter pattern as every other section in `ui/settings/`.
