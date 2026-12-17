/** 🛡️ AI SYSTEM PROTOCOL 🛡️
 * SOURCE OF TRUTH: master_system_map.artifact.md
 * 
 * 🚀 FUNCTIONAL PIPELINE:
 * [Input]  <- Location data (Coordinates/City Names) and Discovery Categories
 * [Process] <- Renders Hybrid Masked Leaflet map; manages real-time calibration
 * [Output] -> Professional "Satellite Scope" UI; tactical pathfinding via AI
 *
 * ⚠️ MANDATORY: Never delete history. Only ADD updates/fixes to the Master Map table.
 */
package com.example.mistreal_mini.ui.dashboard

import android.app.Activity
import android.content.Intent
import android.net.Uri
import coil.compose.AsyncImage
import android.view.ViewGroup
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.example.mistreal_mini.monitor.PressureLevel
import android.webkit.WebView
import android.webkit.WebViewClient
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.animation.*
import androidx.compose.animation.core.*
import androidx.compose.foundation.ExperimentalFoundationApi
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.gestures.detectVerticalDragGestures
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.AltRoute
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.automirrored.filled.KeyboardArrowLeft
import androidx.compose.material.icons.automirrored.filled.KeyboardArrowRight
import androidx.compose.material.icons.filled.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalFocusManager
import androidx.compose.ui.platform.LocalLifecycleOwner
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.LifecycleEventObserver
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.viewinterop.AndroidView
import androidx.core.content.FileProvider
import com.example.mistreal_mini.data.local.entity.SavedIntelEntity
import com.example.mistreal_mini.ui.chat.ChatViewModel
import com.example.mistreal_mini.ui.chat.components.ChatBubble
import com.example.mistreal_mini.ui.chat.components.ChatInputBar
import com.example.mistreal_mini.ui.chat.components.InteractionMode
import com.example.mistreal_mini.ui.chat.components.TypingIndicator
import com.example.mistreal_mini.ui.chat.components.VoiceRecordingBar
import com.example.mistreal_mini.ui.dashboard.components.*
import com.example.mistreal_mini.util.ScreenshotHelper
import kotlinx.coroutines.launch
import kotlinx.coroutines.delay
import kotlinx.coroutines.withContext
import kotlinx.coroutines.Dispatchers
import java.io.File

// Top-bar tool icons (location/satellite/disaster/AI-render/screenshot/
// collapse) are built into a list and rendered via LazyRow instead of a
// fixed Row — a static row ran out of horizontal room as tools were added.
// A backend-driven version of this list is a later phase; this is the
// local/static version only.
data class MapToolbarIcon(
    val icon: androidx.compose.ui.graphics.vector.ImageVector,
    val label: String,
    val tint: Color,
    val onClick: () -> Unit
)

// A route the user actually computed (not just previewed) -- the source
// of truth for "Start Navigation," since none of the four showRoute(...)
// call sites previously kept any record of which endpoints they used once
// the route was drawn. distanceMeters starts at 0.0 and is filled in once
// onRouteComputed reports OSRM's real estimate.
data class ComputedRoute(
    val start: Triple<Double, Double, String>,
    val dest: Triple<Double, Double, String>,
    val distanceMeters: Double = 0.0
)

// No GeofencingClient/Geofence API anywhere in this app -- this is
// deliberately just arithmetic (reused for the live arrival check during
// navigation tracking), not real geofencing infrastructure.
private fun haversineMeters(lat1: Double, lon1: Double, lat2: Double, lon2: Double): Double {
    val r = 6371000.0
    val dLat = Math.toRadians(lat2 - lat1)
    val dLon = Math.toRadians(lon2 - lon1)
    val a = kotlin.math.sin(dLat / 2).let { it * it } +
        Math.cos(Math.toRadians(lat1)) * Math.cos(Math.toRadians(lat2)) * kotlin.math.sin(dLon / 2).let { it * it }
    return r * 2 * kotlin.math.atan2(kotlin.math.sqrt(a), kotlin.math.sqrt(1 - a))
}

// Perimeter sums consecutive-point haversine distance plus a closing
// segment back to the first point (once there are enough points to treat
// this as a boundary rather than just a line); area is the standard
// shoelace formula on an equirectangular-projected (lat/lon -> local
// meters) copy of the points. Good enough for a plot/room scale -- this
// app already accepts similar precision tradeoffs elsewhere (OSRM routing).
private fun polygonPerimeterAndAreaMeters(points: List<Pair<Double, Double>>): Pair<Double, Double> {
    if (points.size < 2) return 0.0 to 0.0
    var perimeter = 0.0
    for (i in 0 until points.size - 1) {
        perimeter += haversineMeters(points[i].first, points[i].second, points[i + 1].first, points[i + 1].second)
    }
    if (points.size < 3) return perimeter to 0.0
    perimeter += haversineMeters(points.last().first, points.last().second, points.first().first, points.first().second)
    val meanLat = points.map { it.first }.average()
    val metersPerDegLat = 111320.0
    val metersPerDegLon = 111320.0 * kotlin.math.cos(Math.toRadians(meanLat))
    val xy = points.map { (lat, lon) -> (lon * metersPerDegLon) to (lat * metersPerDegLat) }
    var area = 0.0
    for (i in xy.indices) {
        val j = (i + 1) % xy.size
        area += xy[i].first * xy[j].second - xy[j].first * xy[i].second
    }
    return perimeter to (kotlin.math.abs(area) / 2.0)
}

private fun formatMeasure(meters: Double, unit: String): String = when (unit) {
    "ft" -> "${(meters * 3.28084).toInt()} ft"
    "mi" -> "%.2f mi".format(meters / 1609.34)
    "km" -> "%.2f km".format(meters / 1000.0)
    else -> "${meters.toInt()} m"
}

private fun formatArea(squareMeters: Double, unit: String): String = when (unit) {
    "ft" -> "${(squareMeters * 10.7639).toInt()} ft²"
    "mi" -> "%.3f mi²".format(squareMeters / 2_589_988.11)
    "km" -> "%.3f km²".format(squareMeters / 1_000_000.0)
    else -> "${squareMeters.toInt()} m²"
}

private fun unitValueToMeters(value: Double, unit: String): Double = when (unit) {
    "ft" -> value / 3.28084
    "mi" -> value * 1609.34
    "km" -> value * 1000.0
    else -> value
}

// Standard spherical direct-geodesic ("destination point given distance and
// bearing") formula -- lets a point be placed by typed distance+bearing
// instead of only GPS-walk or map-tap, so a floor plan or land boundary can
// be drawn entirely by hand if someone wants. Same precision tolerance as
// haversineMeters/polygonPerimeterAndAreaMeters above -- fine at plot/room
// scale, not survey-grade.
private fun destinationPoint(lat: Double, lon: Double, distanceMeters: Double, bearingDegrees: Double): Pair<Double, Double> {
    val r = 6371000.0
    val bearingRad = Math.toRadians(bearingDegrees)
    val lat1 = Math.toRadians(lat)
    val lon1 = Math.toRadians(lon)
    val lat2 = kotlin.math.asin(
        kotlin.math.sin(lat1) * kotlin.math.cos(distanceMeters / r) +
            kotlin.math.cos(lat1) * kotlin.math.sin(distanceMeters / r) * kotlin.math.cos(bearingRad)
    )
    val lon2 = lon1 + kotlin.math.atan2(
        kotlin.math.sin(bearingRad) * kotlin.math.sin(distanceMeters / r) * kotlin.math.cos(lat1),
        kotlin.math.cos(distanceMeters / r) - kotlin.math.sin(lat1) * kotlin.math.sin(lat2)
    )
    return Math.toDegrees(lat2) to Math.toDegrees(lon2)
}

data class PendingSave(
    val type: String,
    val label: String,
    val latitude: Double,
    val longitude: Double,
    val radius: Double? = null,
    val polylinePoints: List<Pair<Double, Double>>? = null,
    val unit: String? = null
)

// A saved intel thumbnail may be a remote URL (Pexels/Firebase-hosted) —
// the chat attachment pipeline reads via contentResolver, which can't fetch
// a plain http(s) URL, so it's downloaded to a local file first.
private suspend fun downloadToLocalUri(context: android.content.Context, url: String): Uri? {
    return withContext(Dispatchers.IO) {
        try {
            val file = File(context.cacheDir, "intel_discuss_${System.currentTimeMillis()}.jpg")
            java.net.URL(url).openStream().use { input ->
                file.outputStream().use { output -> input.copyTo(output) }
            }
            Uri.fromFile(file)
        } catch (e: Exception) {
            null
        }
    }
}

@OptIn(ExperimentalFoundationApi::class, ExperimentalMaterial3Api::class)
@Composable
fun InteractiveMapView(
    location: String,
    onClose: () -> Unit,
    onOpenAiRender: () -> Unit = {},
    viewModel: ChatViewModel,
    dashboardViewModel: DashboardViewModel,
    mapViewModel: TacticalMapViewModel,
    celestialViewModel: CelestialViewModel,
    snackbarHostState: SnackbarHostState,
    startInSpaceMode: Boolean = false,
    // Disaster marker popups' "View official source" link -- same in-app
    // browser every other link in this app already opens through, matching
    // DisasterAlertCard's identical link on its own separate mini-map.
    onOpenBrowser: (String) -> Unit = {},
    // Business marker popups' "Open Profile" button -- same signature as
    // MarketScreen's own onViewOwnerProfile, navigating via the existing
    // Routes.ownerProfile(...) builder.
    onViewOwnerProfile: (ownerDeviceId: String, ownerName: String?, ownerPhotoUrl: String?, businessId: String?) -> Unit = { _, _, _, _ -> }
) {
    var chatText by remember { mutableStateOf("") }
    var mapSearchQuery by remember { mutableStateOf("") }
    val focusManager = LocalFocusManager.current
    
    // Stable map minichat session key so messages persist across map pans/zooms
    val mapIntelTitle = "MAP_INTEL_SESSION"
    
    val messages = viewModel.messages
    val listState = rememberLazyListState()
    val coroutineScope = rememberCoroutineScope()
    val mapSearchContext = LocalContext.current

    var showSaveDialog by remember { mutableStateOf(false) }

    fun performMapSearch() {
        val query = mapSearchQuery
        if (query.isBlank()) return
        coroutineScope.launch {
            when (mapViewModel.searchCity(query)) {
                is CitySearchResult.Success -> {
                    mapSearchQuery = ""
                    focusManager.clearFocus()
                }
                is CitySearchResult.Ambiguous -> {
                    focusManager.clearFocus()
                }
                is CitySearchResult.NotFound -> {
                    focusManager.clearFocus()
                    android.widget.Toast.makeText(mapSearchContext, "No location found for \"$query\"", android.widget.Toast.LENGTH_SHORT).show()
                }
            }
        }
    }

    var isChatVisible by remember { mutableStateOf(false) }
    var selectedNavTab by remember { mutableIntStateOf(0) }
    var isHudExpanded by remember { mutableStateOf(false) }
    var isTopBarVisible by remember { mutableStateOf(true) }
    // True full-screen: escapes Dashboard's own TopAppBar/TabRow chrome via a
    // platform-width-free Dialog, not just this panel's internal HUD/top-bar
    // toggle above (isTopBarVisible) -- that only hides this panel's own
    // overlay controls, the map was still boxed into the ~98%/95% floating
    // card below even with those hidden.
    var isFullScreen by remember { mutableStateOf(false) }
    var isSatelliteOn by remember { mutableStateOf(false) }
    // USGS/GDACS hazard markers on the main map -- previously this data was
    // only ever shown in the separate, small feed-card mini-maps, never
    // wired onto the big tactical map at all. On by default since it's
    // real, useful situational awareness, not a niche filter like a SCAN
    // category.
    var isDisastersVisible by remember { mutableStateOf(true) }
    // Anonymous crowd-sourced "it's jammed here" markers -- same on-by-default
    // reasoning as disasters, since it's real (if sparse) situational data.
    var isJamsVisible by remember { mutableStateOf(true) }
    var isMapReady by remember { mutableStateOf(false) }
    var isComputingRoute by remember { mutableStateOf(false) }
    var routeInfo by remember { mutableStateOf<String?>(null) }
    // The last route the user actually computed, kept around so "Start
    // Navigation" knows which two endpoints to track between. Set right
    // before each of the four showRoute(...) calls below; distance is
    // filled in once onRouteComputed reports OSRM's real estimate.
    var lastComputedRoute by remember { mutableStateOf<ComputedRoute?>(null) }
    var isNavigating by remember { mutableStateOf(false) }
    var navigationStartedAt by remember { mutableStateOf(0L) }

    val history by mapViewModel.locationHistory.collectAsState()
    val intelLog = mapViewModel.intelLog
    var isDrawMode by remember { mutableStateOf(false) }
    // Unified routing: each endpoint (start, destination) can independently
    // come from a map-marker tap OR the list/search/current-location dialog
    // -- previously these were two disconnected modes the user had to pick
    // between up front. routingStage: null = not routing, 1 = picking the
    // start point, 2 = picking the destination. Confirmed: any two at a
    // time, not a sequential multi-stop chain -- completing a pair
    // immediately starts a fresh one (stage goes back to 1) rather than
    // closing routing mode, until the user explicitly cancels via the FAB.
    var routingStage by remember { mutableStateOf<Int?>(null) }
    var routeStart by remember { mutableStateOf<Triple<Double, Double, String>?>(null) }
    var selectedTravelMode by remember { mutableStateOf("driving") }
    var showPointPickerDialog by remember { mutableStateOf(false) }
    // "Mark a property" measuring tool, redesigned for someone actually
    // standing at the site (a surveyor, or just a user walking a property
    // line) -- "mark here" from live GPS is the primary way to add a
    // point now, tapping the map stays as a secondary/manual option for a
    // corner the user can't physically stand on. rememberSaveable (not
    // plain remember) so a pause -- backgrounding the app, rotating,
    // switching tabs mid-survey -- doesn't lose points already captured;
    // Pair<Double,Double> isn't natively saveable, so points are encoded
    // as "lat,lon" strings for the Bundle and decoded back on restore.
    val measurePointsSaver = androidx.compose.runtime.saveable.listSaver<List<Pair<Double, Double>>, String>(
        save = { list -> list.map { "${it.first},${it.second}" } },
        restore = { saved -> saved.map { s -> val (latStr, lonStr) = s.split(","); latStr.toDouble() to lonStr.toDouble() } }
    )
    var measureMode by rememberSaveable { mutableStateOf(false) }
    var measurePoints by rememberSaveable(stateSaver = measurePointsSaver) { mutableStateOf<List<Pair<Double, Double>>>(emptyList()) }
    var isPaused by rememberSaveable { mutableStateOf(false) }
    // "One mechanism, two scales" -- SURVEY (land/plot) vs ARCHITECTURE
    // (building/room) just changes which unit preference and save-type get
    // used; the drawing mechanism itself is identical either way.
    var measureScale by rememberSaveable { mutableStateOf("SURVEY") }
    // A manually-drawn road/path cutting through a plot -- same point-chain
    // mechanism as the survey outline above, kept as a separate parallel
    // list/layer so it's one more SavedIntelEntity row, not geometry merged
    // into the boundary itself.
    var roadDrawMode by rememberSaveable { mutableStateOf(false) }
    var roadPoints by rememberSaveable(stateSaver = measurePointsSaver) { mutableStateOf<List<Pair<Double, Double>>>(emptyList()) }
    // Manual distance/bearing entry -- a second way to place the next
    // point besides GPS-walk/map-tap, so a shape can be drawn by typed
    // numbers alone.
    var showManualEntry by remember { mutableStateOf(false) }
    var manualDistanceText by remember { mutableStateOf("") }
    var manualBearingText by remember { mutableStateOf("") }
    // Corner-to-corner survey navigation -- null when not doing a
    // multi-corner walk; non-null while LaunchedEffect(isNavigating) below
    // is chaining through measurePoints leg by leg.
    var surveyNavPoints by remember { mutableStateOf<List<Pair<Double, Double>>?>(null) }
    var surveyNavIndex by remember { mutableStateOf(0) }
    var selectedIntelCategories by remember { mutableStateOf(setOf<String>()) }
    var mapVisibleCategories by remember { mutableStateOf<Set<String>?>(null) }
    var mapPendingSave by remember { mutableStateOf<PendingSave?>(null) }
    val savedIntel by mapViewModel.savedIntel.collectAsState()
    val surveyUnit by mapViewModel.surveyUnit.collectAsStateWithLifecycle()
    val architectureUnit by mapViewModel.architectureUnit.collectAsStateWithLifecycle()
    val activeMeasureUnit = if (measureScale == "ARCHITECTURE") architectureUnit else surveyUnit
    
    val isMapLoading = mapViewModel.isMapLoading.value
    val discoveryError = mapViewModel.discoveryError.value
    val tacticalCircle = mapViewModel.tacticalCircle.value
    val isLocationEnabled = mapViewModel.isLocationEnabled.value
    val searchMarker = mapViewModel.searchMarker.value
    val teleportRequest = mapViewModel.teleportRequest.value
    val ghostMarkersRequest = mapViewModel.ghostMarkersRequest.value
    val targetPoints = mapViewModel.targetPoints
    
    var webViewInstance by remember { mutableStateOf<WebView?>(null) }

    // Map chat's camera/screenshot/file attachment handling — previously wired to
    // onScreenshotClick/onCameraClick/onFileClick parameters that DashboardScreen
    // passed in as literal no-ops, so none of these buttons did anything. Handled
    // directly here instead, same real logic as the main ChatScreen.
    val mapChatContext = LocalContext.current
    var mapCameraUri by remember { mutableStateOf<Uri?>(null) }
    val mapCameraLauncher = rememberLauncherForActivityResult(ActivityResultContracts.TakePicture()) { success ->
        if (success && mapCameraUri != null) viewModel.addPendingAttachment(mapCameraUri!!)
    }
    val mapFilePickerLauncher = rememberLauncherForActivityResult(ActivityResultContracts.GetMultipleContents()) { uris ->
        uris.forEach { viewModel.addPendingAttachment(it) }
    }
    // Same fix as ChatScreen.kt's screenRecordLauncher — requests the real
    // screen-capture grant before starting ScreenRecordService instead of
    // starting it with no MediaProjection result data at all.
    val mapScreenRecordLauncher = rememberLauncherForActivityResult(ActivityResultContracts.StartActivityForResult()) { result ->
        val data = result.data
        if (result.resultCode == Activity.RESULT_OK && data != null) {
            viewModel.startScreenRecord()
            val recordIntent = Intent(mapChatContext, com.example.mistreal_mini.service.recording.ScreenRecordService::class.java).apply {
                action = "START"
                putExtra(com.example.mistreal_mini.service.recording.ScreenRecordService.EXTRA_RESULT_CODE, result.resultCode)
                putExtra(com.example.mistreal_mini.service.recording.ScreenRecordService.EXTRA_RESULT_DATA, data)
            }
            mapChatContext.startForegroundService(recordIntent)
        }
    }
    fun captureMapCameraImage() {
        val file = File(mapChatContext.cacheDir, "camera_capture_${System.currentTimeMillis()}.jpg")
        val uri = FileProvider.getUriForFile(mapChatContext, "${mapChatContext.packageName}.fileprovider", file)
        mapCameraUri = uri
        mapCameraLauncher.launch(uri)
    }

    // Separate launcher for Save-to-Intel's own photo capture -- saveIntelItem
    // already accepted a thumbnailUri and already correctly copies it to
    // permanent storage, it just never had a real caller. Same
    // TakePicture+FileProvider+cache-file pattern as captureMapCameraImage
    // above, kept as its own launcher since this one's result needs to land
    // in SaveIntelDialog's own state, not the chat attachment list.
    var intelPhotoUri by remember { mutableStateOf<Uri?>(null) }
    val intelPhotoLauncher = rememberLauncherForActivityResult(ActivityResultContracts.TakePicture()) { success ->
        if (!success) intelPhotoUri = null
    }
    fun captureIntelPhoto() {
        val file = File(mapChatContext.cacheDir, "intel_capture_${System.currentTimeMillis()}.jpg")
        val uri = FileProvider.getUriForFile(mapChatContext, "${mapChatContext.packageName}.fileprovider", file)
        intelPhotoUri = uri
        intelPhotoLauncher.launch(uri)
    }
    // Video/scribe/screen-record on this panel's ChatInputBar were wired to
    // empty lambdas — real on ChatScreen's own ChatInputBar, dead here.
    // Same pattern as the camera capture just above, mirrored exactly.
    var mapVideoUri by remember { mutableStateOf<Uri?>(null) }
    val mapVideoLauncher = rememberLauncherForActivityResult(ActivityResultContracts.CaptureVideo()) { success ->
        if (success && mapVideoUri != null) viewModel.addPendingAttachment(mapVideoUri!!)
    }
    fun captureMapVideo() {
        val file = File(mapChatContext.cacheDir, "camera_capture_${System.currentTimeMillis()}.mp4")
        val uri = FileProvider.getUriForFile(mapChatContext, "${mapChatContext.packageName}.fileprovider", file)
        mapVideoUri = uri
        mapVideoLauncher.launch(uri)
    }
    val isMapChatScribing by viewModel.isScribing
    val mapChatScribeText by viewModel.scribeText.collectAsStateWithLifecycle()
    LaunchedEffect(mapChatScribeText) {
        if (mapChatScribeText.isNotBlank()) chatText = mapChatScribeText
    }

    LaunchedEffect(messages.size) {
        if (messages.isNotEmpty()) {
            listState.animateScrollToItem(messages.size - 1)
        }
    }
    
    LaunchedEffect(Unit) {
        viewModel.loadTrend(mapIntelTitle)
        celestialViewModel.fetchCelestialData()
        mapViewModel.fetchActiveDisasters()
        mapViewModel.fetchActiveJams()
        mapViewModel.fetchTravelModes()
    }

    // SCAN-tab category chips (restaurant/cafe/atm/etc.) used to fail
    // silently — nothing anywhere ever read discoveryError, so a tap that
    // didn't have a focused location yet (or that genuinely hit a backend
    // error) looked exactly like the chip wasn't registering the tap.
    LaunchedEffect(discoveryError) {
        if (discoveryError != null) {
            snackbarHostState.showSnackbar(discoveryError)
            mapViewModel.clearDiscoveryError()
        }
    }

    LaunchedEffect(mapViewModel.mapFocusCoords.value) {
        selectedIntelCategories = emptySet()
        mapVisibleCategories = null
    }

    LaunchedEffect(teleportRequest, isMapReady) {
        if (isMapReady) {
            teleportRequest?.let { (lat, lon, zoom) ->
                webViewInstance?.evaluateJavascript("teleportTo($lat, $lon, $zoom)", null)
                mapViewModel.clearTeleport()
                isHudExpanded = false
            }
        }
    }

    LaunchedEffect(ghostMarkersRequest, isMapReady) {
        if (isMapReady) {
            ghostMarkersRequest?.let { json ->
                webViewInstance?.evaluateJavascript("showGhostMarkers('$json')", null)
                mapViewModel.clearGhostMarkers()
            }
        }
    }

    LaunchedEffect(targetPoints.size, isMapReady) {
        if (isMapReady) {
            val json = com.google.gson.Gson().toJson(targetPoints.map { mapOf("lat" to it.first, "lon" to it.second) })
            webViewInstance?.evaluateJavascript("setTargetBox('$json')", null)
        }
    }

    // measurePoints/roadPoints survive a pause (rememberSaveable) in Kotlin,
    // but the WebView's own JS state doesn't survive a real page reload --
    // either a real process restart, or toggling the fullscreen map view
    // (which destroys and recreates the whole WebView, see the fullscreen
    // FAB's onClick above). Replays whatever was already captured back onto
    // the map once it's ready, so a resumed survey actually looks resumed,
    // not just internally remembered for the eventual save.
    LaunchedEffect(isMapReady) {
        if (isMapReady && measureMode) {
            if (measurePoints.isNotEmpty()) {
                webViewInstance?.evaluateJavascript("setMeasureMode(true, '$activeMeasureUnit'); measureMode = ${!isPaused};", null)
                measurePoints.forEach { (lat, lon) ->
                    webViewInstance?.evaluateJavascript("addMeasurePoint($lat, $lon)", null)
                }
            }
            if (roadPoints.isNotEmpty()) {
                webViewInstance?.evaluateJavascript("isDrawingRoad = $roadDrawMode;", null)
                roadPoints.forEach { (lat, lon) ->
                    webViewInstance?.evaluateJavascript("addRoadPoint($lat, $lon)", null)
                }
            }
        }
    }

    LaunchedEffect(tacticalCircle) {
        if (tacticalCircle == null && targetPoints.isEmpty()) isDrawMode = false
    }

    // Replaces the old fetch-on-every-recomposition logic (which refired on
    // every keystroke/state change with no cancellation of the prior call,
    // and never actually recentered the map). This fetches once when enabled,
    // teleports to it immediately (the "recenter" behavior the button name
    // implies), then keeps polling so the marker reflects real movement —
    // and LaunchedEffect's own cancellation on key change stops it cleanly
    // the moment location tracking is toggled off.
    LaunchedEffect(isLocationEnabled, isMapReady) {
        if (isLocationEnabled && isMapReady) {
            // Previously: permission-denied, no-GPS-fix, and "still waiting"
            // all looked identical — the button just turned on and nothing
            // ever happened, with zero feedback either way. Checked and
            // surfaced explicitly now instead of silently doing nothing.
            if (!mapViewModel.locationHelper.hasLocationPermission()) {
                android.widget.Toast.makeText(mapSearchContext, "Location permission is required for this — enable it in Settings.", android.widget.Toast.LENGTH_LONG).show()
                return@LaunchedEffect
            }
            mapViewModel.resourceMonitor.ensureMonitoring()
            var isFirstFix = true
            var firstFixFailedOnce = false
            while (true) {
                val loc = mapViewModel.locationHelper.getCurrentLocation()
                if (loc != null) {
                    webViewInstance?.evaluateJavascript("updateGpsLocation(${loc.latitude}, ${loc.longitude}, $isFirstFix)", null)
                    if (isFirstFix) {
                        webViewInstance?.evaluateJavascript("teleportTo(${loc.latitude}, ${loc.longitude}, 15)", null)
                        isFirstFix = false
                    }
                } else if (isFirstFix && !firstFixFailedOnce) {
                    // Only once, not every poll — permission is fine here,
                    // this is "GPS hasn't produced a fix yet" (indoors, cold
                    // start, location services off at the OS level).
                    firstFixFailedOnce = true
                    android.widget.Toast.makeText(mapSearchContext, "Couldn't get your location — check that location/GPS is turned on.", android.widget.Toast.LENGTH_SHORT).show()
                }
                // Backs off under battery/thermal/network pressure instead of
                // polling GPS at a fixed rate regardless of device state.
                val interval = when (mapViewModel.resourceMonitor.pressureNow()) {
                    PressureLevel.NONE -> 8_000L
                    PressureLevel.MILD -> 15_000L
                    PressureLevel.MODERATE -> 30_000L
                    PressureLevel.SEVERE -> 60_000L
                }
                delay(interval)
            }
        }
    }

    // A real distance a user actually needs to be considered "arrived" is
    // bigger than a GPS fix's typical error alone — this threshold is
    // arrival detection, not precision positioning.
    val arrivalRadiusMeters = 40.0

    // DisasterMarker is point-only (no radius), so "ahead" is a fixed buffer
    // rather than a real geofence — wide enough that a hazard a few blocks
    // out still triggers a warning before the user is on top of it.
    val disasterWarningRadiusMeters = 500.0

    // Jams are road-level and more localized than a disaster -- a tighter
    // buffer than the disaster warning above.
    val jamWarningRadiusMeters = 300.0

    LaunchedEffect(isNavigating) {
        if (isNavigating) {
            // Declared non-null (not `ComputedRoute?`) so reassigning it
            // leg-by-leg below doesn't lose the smart-cast inside the
            // nested forEach/lambda closures further down.
            var route: ComputedRoute = lastComputedRoute ?: run {
                isNavigating = false
                return@LaunchedEffect
            }
            mapViewModel.resourceMonitor.ensureMonitoring()
            val startedAt = navigationStartedAt
            // Only set for a "Navigate corners" survey walk -- a chain of
            // legs through measurePoints, reusing this same single-leg loop
            // per leg rather than restructuring ComputedRoute into a list.
            val overallStart = route.start
            var accumulatedDistanceMeters = 0.0
            val breadcrumbs = mutableListOf<Triple<Double, Double, Long>>()
            val warnedDisasterIds = mutableSetOf<String>()
            val warnedJamIds = mutableSetOf<String>()
            while (isNavigating) {
                val loc = mapViewModel.locationHelper.getCurrentLocation()
                if (loc != null) {
                    breadcrumbs.add(Triple(loc.latitude, loc.longitude, System.currentTimeMillis()))
                    mapViewModel.disasterMarkers.forEach { disaster ->
                        if (disaster.id !in warnedDisasterIds) {
                            val distToDisaster = haversineMeters(loc.latitude, loc.longitude, disaster.latitude, disaster.longitude)
                            if (distToDisaster < disasterWarningRadiusMeters) {
                                warnedDisasterIds.add(disaster.id)
                                snackbarHostState.showSnackbar("⚠️ ${disaster.type} ahead: ${disaster.title}")
                            }
                        }
                    }
                    mapViewModel.jamMarkers.forEach { jam ->
                        if (jam.cellKey !in warnedJamIds) {
                            val distToJam = haversineMeters(loc.latitude, loc.longitude, jam.latitude, jam.longitude)
                            if (distToJam < jamWarningRadiusMeters) {
                                warnedJamIds.add(jam.cellKey)
                                snackbarHostState.showSnackbar("🚦 Traffic reported ahead (~${jam.reportCount} reports)")
                            }
                        }
                    }
                    val distToDest = haversineMeters(loc.latitude, loc.longitude, route.dest.first, route.dest.second)
                    if (distToDest < arrivalRadiusMeters) {
                        val corners = surveyNavPoints
                        if (corners != null && surveyNavIndex < corners.size - 1) {
                            accumulatedDistanceMeters += route.distanceMeters
                            surveyNavIndex++
                            val legStart = corners[surveyNavIndex - 1]
                            val legDest = corners[surveyNavIndex]
                            val legDistance = haversineMeters(legStart.first, legStart.second, legDest.first, legDest.second)
                            route = ComputedRoute(
                                Triple(legStart.first, legStart.second, "Corner $surveyNavIndex"),
                                Triple(legDest.first, legDest.second, "Corner ${surveyNavIndex + 1}"),
                                legDistance
                            )
                            lastComputedRoute = route
                            webViewInstance?.evaluateJavascript("showRoute(${legStart.first}, ${legStart.second}, ${legDest.first}, ${legDest.second})", null)
                            snackbarHostState.showSnackbar("Corner $surveyNavIndex reached — heading to corner ${surveyNavIndex + 1}.")
                        } else {
                            accumulatedDistanceMeters += route.distanceMeters
                            mapViewModel.saveNavigationHistory(
                                overallStart, route.dest, accumulatedDistanceMeters,
                                startedAt, System.currentTimeMillis(), breadcrumbs, "ARRIVED"
                            )
                            isNavigating = false
                            surveyNavPoints = null
                            snackbarHostState.showSnackbar("Arrived — trip saved to Navigation History.")
                            break
                        }
                    }
                }
                val interval = when (mapViewModel.resourceMonitor.pressureNow()) {
                    PressureLevel.NONE -> 8_000L
                    PressureLevel.MILD -> 15_000L
                    PressureLevel.MODERATE -> 30_000L
                    PressureLevel.SEVERE -> 60_000L
                }
                delay(interval)
            }
            // isNavigating was flipped off by the Cancel icon, not by the
            // arrival branch above (which already saved and broke out).
            if (breadcrumbs.isNotEmpty() && haversineMeters(breadcrumbs.last().first, breadcrumbs.last().second, route.dest.first, route.dest.second) >= arrivalRadiusMeters) {
                mapViewModel.saveNavigationHistory(
                    overallStart, route.dest, accumulatedDistanceMeters + route.distanceMeters,
                    startedAt, System.currentTimeMillis(), breadcrumbs, "CANCELLED"
                )
                surveyNavPoints = null
            }
        }
    }

    // Re-applies whenever either the user's explicit choice or map readiness
    // changes, so a toggle pressed before the WebView finished loading still
    // takes effect once it's actually ready, instead of being silently lost.
    LaunchedEffect(isSatelliteOn, isMapReady) {
        if (isMapReady) {
            webViewInstance?.evaluateJavascript("toggleSatellite($isSatelliteOn)", null)
        }
    }

    // Pushes the chosen travel mode's OSRM profile (and its icon, for the
    // path-following animation) into JS so every showRoute(...) call picks
    // it up -- same re-apply-on-ready reasoning as satellite above.
    LaunchedEffect(selectedTravelMode, isMapReady) {
        if (isMapReady) {
            val mode = mapViewModel.travelModes.find { it.id == selectedTravelMode }
            val profileJs = mode?.osrmProfile?.let { "'$it'" } ?: "null"
            val iconEmoji = when (mode?.iconName) {
                "DirectionsWalk" -> "🚶"
                "Flight" -> "✈️"
                else -> "🚗"
            }
            webViewInstance?.evaluateJavascript("setRouteProfile($profileJs, '$iconEmoji')", null)
        }
    }

    DisposableEffect(Unit) {
        onDispose { viewModel.exitTrend() }
    }

    // WebView has no lifecycle awareness of its own — without this, it keeps
    // running (and rendering) while the Activity is backgrounded (a
    // notification drawer, the recents screen, a permission prompt), and on
    // some devices resumes to a blank black/white surface instead of
    // repainting, since nothing ever told it to pause/resume. configChanges
    // handling orientation (no Activity recreation) makes this worse, not
    // better — the same WebView instance survives a rotation with no resume
    // signal unless this observer provides one.
    val lifecycleOwner = LocalLifecycleOwner.current
    DisposableEffect(lifecycleOwner) {
        val observer = LifecycleEventObserver { _, event ->
            when (event) {
                Lifecycle.Event.ON_RESUME -> webViewInstance?.onResume()
                Lifecycle.Event.ON_PAUSE -> webViewInstance?.onPause()
                else -> {}
            }
        }
        lifecycleOwner.lifecycle.addObserver(observer)
        onDispose {
            lifecycleOwner.lifecycle.removeObserver(observer)
            webViewInstance?.destroy()
        }
    }

    // Was a fixed 340.dp regardless of device screen size -- a short,
    // cramped window for tab content that can run long (the Intel tab's
    // location -> tag -> business dropdowns especially), which read as
    // "doesn't scroll far enough" even though the LazyColumn itself was
    // never actually broken -- it just had almost no visible room to
    // scroll within. Now a share of the real screen height instead.
    val screenHeightDp = androidx.compose.ui.platform.LocalConfiguration.current.screenHeightDp.dp
    // Real drag-gesture sheet (3 anchors), not just a tap-driven animateDpAsState
    // between two fixed values -- same Animatable<Float>-in-px + snap-to-nearest-
    // anchor-on-release pattern CommentsSidePanel.kt already uses elsewhere in
    // this app. collapsedPx keeps the map prioritized when nothing's active;
    // middlePx is the Instagram-style "pushed to middle" default on open;
    // expandedPx is the full size reachable by dragging further.
    val density = androidx.compose.ui.platform.LocalDensity.current
    val collapsedPx = with(density) { 72.dp.toPx() }
    val middlePx = with(density) { (screenHeightDp * 0.55f).toPx() }
    val expandedPx = with(density) { (screenHeightDp * 0.92f).toPx() }
    // Explicit opt-in only -- not a drag endpoint, since dragging already
    // reaches expandedPx. Distinct from the existing isFullScreen (which
    // puts the whole MapCard in a Dialog) -- this is just the HUD sheet
    // itself covering the map.
    val fullscreenPx = with(density) { screenHeightDp.toPx() }
    var isSheetFullscreen by remember { mutableStateOf(false) }
    val hudHeightPx = remember { Animatable(collapsedPx) }
    LaunchedEffect(isHudExpanded) {
        // The title/location header was staying up regardless of the Intel
        // sheet's own state -- on a small screen that's real vertical space
        // the expanded sheet needed, and content at the bottom of the sheet
        // (the EXPLORE/YOU/INTEL/SCAN/TRIPS row) was the one actually
        // getting squeezed out of view. Auto-hides with the sheet instead
        // of needing a separate manual toggle; restores when collapsed.
        isTopBarVisible = !isHudExpanded
        if (isHudExpanded) {
            if (hudHeightPx.value < middlePx) hudHeightPx.animateTo(middlePx, tween(400, easing = FastOutSlowInEasing))
        } else {
            isSheetFullscreen = false
            hudHeightPx.animateTo(collapsedPx, tween(400, easing = FastOutSlowInEasing))
        }
    }
    LaunchedEffect(isSheetFullscreen) {
        if (isSheetFullscreen) {
            hudHeightPx.animateTo(fullscreenPx, tween(300, easing = FastOutSlowInEasing))
        } else if (isHudExpanded && hudHeightPx.value > expandedPx) {
            hudHeightPx.animateTo(expandedPx, tween(300, easing = FastOutSlowInEasing))
        }
    }
    val hudHeight = with(density) { hudHeightPx.value.toDp() }

    // Auto-collapse the sheet back down only while actively marking a shape
    // or navigating, so the map becomes visible again for geographic
    // context once the user stops interacting with the panel itself --
    // doesn't touch measurePoints/roadPoints, just the panel's height.
    var lastSheetInteractionAt by remember { mutableStateOf(0L) }
    LaunchedEffect(measureMode, isNavigating) {
        if (measureMode || isNavigating) {
            lastSheetInteractionAt = System.currentTimeMillis()
            while (measureMode || isNavigating) {
                delay(2000)
                if (hudHeightPx.value > collapsedPx && System.currentTimeMillis() - lastSheetInteractionAt > 8000) {
                    isHudExpanded = false
                }
            }
        }
    }

    // Factored into a local composable so the exact same tree can be placed
    // either inline (the usual ~98%/95% floating card) or inside a
    // platform-width-free Dialog for true full screen, without duplicating
    // the several-hundred-line body for each case. All the state this body
    // reads/writes is declared above in InteractiveMapView's own scope, so
    // it stays correctly shared regardless of which branch below invokes it.
    @Composable
    fun MapCard() {
    Card(
        // The non-fullscreen case is already correctly inset for free --
        // it's embedded in Dashboard's own Scaffold, which already handles
        // system bars. The fullscreen Dialog is its own separate window
        // that does NOT inherit that, so without systemBarsPadding here,
        // top controls sit under the status bar/notch and -- the one users
        // actually noticed -- the bottom HUD's AI chat button sits partly
        // under the system navigation bar, only in fullscreen mode.
        // isSheetFullscreen also needs the real full size here, not just a
        // bigger hudHeightPx target -- fullscreenPx (screenHeightDp.toPx())
        // was animating toward a height this Card's own 0.95f cap could
        // never satisfy, so the "fullscreen" sheet was silently clipped
        // short of its target, squeezing the Intel tab's scrollable area.
        // Still embedded in Dashboard's Scaffold here (unlike the Dialog
        // branch), which already handles system-bar insets, so no extra
        // systemBarsPadding needed.
        modifier = if (isFullScreen) Modifier.fillMaxSize().systemBarsPadding()
            else if (isSheetFullscreen) Modifier.fillMaxSize()
            else Modifier.fillMaxWidth(0.98f).fillMaxHeight(0.95f),
        shape = if (isFullScreen) RoundedCornerShape(0.dp) else RoundedCornerShape(24.dp),
        elevation = CardDefaults.cardElevation(defaultElevation = 24.dp)
    ) {
        Box(modifier = Modifier.fillMaxSize()) {
            Box(
                modifier = Modifier
                    .fillMaxSize()
                    .clickable(
                        interactionSource = remember { androidx.compose.foundation.interaction.MutableInteractionSource() },
                        indication = null,
                        onClick = { isHudExpanded = false }
                    )
            ) {
                // Lets `update` below skip re-pushing pins/discoveryResults into
                // the WebView when nothing actually changed, instead of
                // Gson-serializing and clearing+rebuilding the whole pins
                // layer on every recomposition (including ones triggered by
                // unrelated state like tacticalCircle).
                var lastPushedPinsKey by remember { mutableStateOf<String?>(null) }
                var lastPushedDiscoveryJson by remember { mutableStateOf<String?>(null) }
                var lastPushedBusinessJson by remember { mutableStateOf<String?>(null) }
                var lastPushedDisasterJson by remember { mutableStateOf<String?>(null) }
                var lastPushedJamJson by remember { mutableStateOf<String?>(null) }
                var lastPushedShapesJson by remember { mutableStateOf<String?>(null) }
                var lastPushedBlueprintJson by remember { mutableStateOf<String?>(null) }

                AndroidView(
                    factory = { context ->
                        WebView(context).apply {
                            webViewInstance = this
                            layoutParams = ViewGroup.LayoutParams(
                                ViewGroup.LayoutParams.MATCH_PARENT,
                                ViewGroup.LayoutParams.MATCH_PARENT
                            )
                            settings.javaScriptEnabled = true
                            settings.domStorageEnabled = true
                            settings.databaseEnabled = true
                            settings.userAgentString = "Mozilla/5.0 (Linux; Android 10; K) AppleWebKit/537.36 (KHTML, like Gecko) Chrome/120.0.0.0 Mobile Safari/537.36 MistrealApp/1.0"
                            // JS calls fired before the page (and the CDN-hosted Leaflet
                            // script it loads) finish loading hit undefined functions and
                            // fail silently — this is the root cause behind several
                            // intermittent map issues (routing, satellite, recenter all
                            // depend on JS functions that may not exist yet).
                            webViewClient = object : WebViewClient() {
                                override fun onPageFinished(view: WebView?, url: String?) {
                                    isMapReady = true
                                }
                                // Catches the raw HTTP status/body for a
                                // failed sub-resource (a map tile request,
                                // for instance) directly -- more reliable
                                // than hoping the page's own JS happens to
                                // console.log on a failed image load.
                                override fun onReceivedHttpError(
                                    view: WebView?,
                                    request: android.webkit.WebResourceRequest?,
                                    errorResponse: android.webkit.WebResourceResponse?
                                ) {
                                    timber.log.Timber.tag("MapWebView").w(
                                        "HTTP ${errorResponse?.statusCode} for ${request?.url}"
                                    )
                                }
                            }
                            // No custom WebChromeClient existed before, so
                            // every console.log/console.error the embedded
                            // Leaflet JS ever emitted (tile load failures,
                            // "API key required"-style CDN error bodies,
                            // script exceptions) went nowhere — genuinely
                            // undebuggable without this. Now shows up in
                            // logcat tagged MapWebView.
                            webChromeClient = object : android.webkit.WebChromeClient() {
                                override fun onConsoleMessage(message: android.webkit.ConsoleMessage): Boolean {
                                    timber.log.Timber.tag("MapWebView").d(
                                        "${message.message()} (${message.sourceId()}:${message.lineNumber()})"
                                    )
                                    return true
                                }
                            }

                            addJavascriptInterface(object {
                                @android.webkit.JavascriptInterface
                                fun onMapClick(lat: Double, lon: Double) {
                                    coroutineScope.launch {
                                        isHudExpanded = false
                                    }
                                }
                                @android.webkit.JavascriptInterface
                                fun onMeasurePointAdded(lat: Double, lon: Double) {
                                    coroutineScope.launch {
                                        measurePoints = measurePoints + (lat to lon)
                                    }
                                }
                                @android.webkit.JavascriptInterface
                                fun onRoadPointAdded(lat: Double, lon: Double) {
                                    coroutineScope.launch {
                                        roadPoints = roadPoints + (lat to lon)
                                    }
                                }
                                @android.webkit.JavascriptInterface
                                fun onMapLongClick(lat: Double, lon: Double) {
                                    coroutineScope.launch {
                                        // Was routed into the unrelated 4-point
                                        // target-box feature whenever isDrawMode
                                        // (meant for the circle) was active -- the
                                        // only place anything ever called
                                        // addPointToTarget, with no other entry
                                        // point anywhere in this file. Always just
                                        // drops a pin now; the circle has its own
                                        // dedicated drag/reposition handling below.
                                        mapViewModel.addPin(lat, lon)
                                    }
                                }
                                @android.webkit.JavascriptInterface
                                fun onMapCenterReported(lat: Double, lon: Double) {
                                    coroutineScope.launch {
                                        mapViewModel.startDrawingCircle(lat, lon)
                                    }
                                }
                                // Native L.circle has no built-in drag -- the JS
                                // side (setCircle()) does the actual mousedown/
                                // move/up tracking and only calls this once, on
                                // release, with the new center. Radius is
                                // preserved from whatever it already was.
                                @android.webkit.JavascriptInterface
                                fun onCircleDragged(lat: Double, lon: Double) {
                                    coroutineScope.launch {
                                        mapViewModel.setTacticalCircle(lat, lon, tacticalCircle?.radius ?: 500.0)
                                    }
                                }
                                @android.webkit.JavascriptInterface
                                fun onGhostMarkerSelected(lat: Double, lon: Double, label: String) {
                                    coroutineScope.launch {
                                        mapViewModel.confirmAmbiguousLocation(lat, lon, label)
                                    }
                                }
                                @android.webkit.JavascriptInterface
                                fun onRouteComputed(durationSeconds: Double, distanceMeters: Double) {
                                    coroutineScope.launch {
                                        isComputingRoute = false
                                        val mins = (durationSeconds / 60).toInt()
                                        val km = distanceMeters / 1000.0
                                        routeInfo = "%.1f km · %d min".format(km, mins)
                                        // Fills in the real OSRM distance on whichever
                                        // endpoint pair was just set right before the
                                        // showRoute(...) call that triggered this.
                                        lastComputedRoute = lastComputedRoute?.copy(distanceMeters = distanceMeters)
                                    }
                                }
                                @android.webkit.JavascriptInterface
                                fun onRequestRoute(destLat: Double, destLon: Double) {
                                    coroutineScope.launch {
                                        isComputingRoute = true
                                        val currentLoc = mapViewModel.locationHelper.getCurrentLocation()
                                        if (currentLoc != null) {
                                            lastComputedRoute = ComputedRoute(
                                                Triple(currentLoc.latitude, currentLoc.longitude, "My Location"),
                                                Triple(destLat, destLon, "Destination")
                                            )
                                            webViewInstance?.evaluateJavascript(
                                                "showRoute(${currentLoc.latitude}, ${currentLoc.longitude}, $destLat, $destLon)",
                                                null
                                            )
                                        } else {
                                            val focus = mapViewModel.mapFocusCoords.value
                                            if (focus != null) {
                                                lastComputedRoute = ComputedRoute(
                                                    Triple(focus.first, focus.second, "Map Center"),
                                                    Triple(destLat, destLon, "Destination")
                                                )
                                                webViewInstance?.evaluateJavascript(
                                                    "showRoute(${focus.first}, ${focus.second}, $destLat, $destLon)",
                                                    null
                                                )
                                            } else {
                                                isComputingRoute = false
                                                snackbarHostState.showSnackbar("Turn on location or search a place first to get directions.")
                                            }
                                        }
                                    }
                                }
                                @android.webkit.JavascriptInterface
                                fun onMarkerPicked(lat: Double, lon: Double, label: String) {
                                    coroutineScope.launch {
                                        val start = routeStart
                                        if (start == null) {
                                            routeStart = Triple(lat, lon, label)
                                            routingStage = 2
                                            snackbarHostState.showSnackbar("Start: $label — now tap another marker, or use the list/search button, for the destination.")
                                        } else {
                                            isComputingRoute = true
                                            lastComputedRoute = ComputedRoute(start, Triple(lat, lon, label))
                                            webViewInstance?.evaluateJavascript(
                                                "showRoute(${start.first}, ${start.second}, $lat, $lon)",
                                                null
                                            )
                                            // Any two at a time, not a chain -- reset to
                                            // "picking start" for a fresh pair rather than
                                            // closing routing mode entirely.
                                            routeStart = null
                                            routingStage = 1
                                        }
                                    }
                                }
                                @android.webkit.JavascriptInterface
                                fun onRouteError(message: String) {
                                    coroutineScope.launch {
                                        isComputingRoute = false
                                        routeInfo = null
                                        snackbarHostState.showSnackbar("Route error: $message")
                                    }
                                }
                                @android.webkit.JavascriptInterface
                                fun onViewDisasterSource(url: String) {
                                    coroutineScope.launch { onOpenBrowser(url) }
                                }
                                @android.webkit.JavascriptInterface
                                fun onOpenBusinessProfile(businessId: String, ownerDeviceId: String, ownerName: String, ownerPhotoUrl: String) {
                                    coroutineScope.launch {
                                        if (ownerDeviceId.isBlank()) {
                                            snackbarHostState.showSnackbar("This business has no linked owner profile yet.")
                                        } else {
                                            onViewOwnerProfile(ownerDeviceId, ownerName.ifBlank { null }, ownerPhotoUrl.ifBlank { null }, businessId)
                                        }
                                    }
                                }
                            }, "AndroidMap")

                            loadDataWithBaseURL("https://openstreetmap.org", getMapHtml(), "text/html", "UTF-8", null)
                        }
                    },
                    update = { webView ->
                        if (isMapReady) {
                            mapViewModel.searchMarker.value?.let { entry ->
                                val safeLabel = entry.label.replace("'", "\\'")
                                webView.evaluateJavascript("updateSearchMarker(${entry.latitude}, ${entry.longitude}, '$safeLabel')", null)
                            }

                            tacticalCircle?.let {
                                webView.evaluateJavascript("setCircle(${it.latitude}, ${it.longitude}, ${it.radius})", null)
                                val label = mapViewModel.focusPlaceLabel.value?.replace("'", "\\'")
                                if (label != null) {
                                    webView.evaluateJavascript("showFocusPlaceMarker(${it.latitude}, ${it.longitude}, '$label')", null)
                                } else {
                                    webView.evaluateJavascript("if(focusPlaceMarker) map.removeLayer(focusPlaceMarker);", null)
                                }
                            } ?: webView.evaluateJavascript("if(tacticalCircle) map.removeLayer(tacticalCircle); if(focusPlaceMarker) map.removeLayer(focusPlaceMarker);", null)

                            val pins = if (isDrawMode) emptyList() else mapViewModel.intelLog.filter { it.type == "PIN" }
                            val pinsKey = pins.joinToString(";") { "${it.latitude},${it.longitude},${it.label}" }
                            if (pinsKey != lastPushedPinsKey) {
                                lastPushedPinsKey = pinsKey
                                webView.evaluateJavascript("pins.clearLayers();", null)
                                pins.forEach { pin ->
                                    val safePinLabel = pin.label.replace("'", "\\'")
                                    webView.evaluateJavascript("addTacticalPin(${pin.latitude}, ${pin.longitude}, '$safePinLabel')", null)
                                }
                            }

                            coroutineScope.launch {
                                val center = tacticalCircle?.let { it.latitude to it.longitude }
                                            ?: mapViewModel.mapFocusCoords.value
                                            ?: (0.0 to 0.0)
                                val visible = if (isDrawMode) emptyList() else {
                                    mapVisibleCategories?.let { filter -> mapViewModel.discoveryResults.filter { it.category in filter } }
                                        ?: mapViewModel.discoveryResults
                                }
                                val json = com.google.gson.Gson().toJson(visible).replace("'", "\\'")
                                val renderKey = "$json|${center.first}|${center.second}"
                                if (renderKey != lastPushedDiscoveryJson) {
                                    lastPushedDiscoveryJson = renderKey
                                    webView.evaluateJavascript("renderDiscovery('$json', ${center.first}, ${center.second})", null)
                                }

                                val businessJson = com.google.gson.Gson().toJson(mapViewModel.registeredBusinesses).replace("'", "\\'")
                                if (businessJson != lastPushedBusinessJson) {
                                    lastPushedBusinessJson = businessJson
                                    webView.evaluateJavascript("renderBusinessPins('$businessJson')", null)
                                }

                                val disasterJson = if (isDisastersVisible) com.google.gson.Gson().toJson(mapViewModel.disasterMarkers).replace("'", "\\'") else "[]"
                                if (disasterJson != lastPushedDisasterJson) {
                                    lastPushedDisasterJson = disasterJson
                                    webView.evaluateJavascript("renderDisasters('$disasterJson')", null)
                                }

                                val jamJson = if (isJamsVisible) com.google.gson.Gson().toJson(mapViewModel.jamMarkers).replace("'", "\\'") else "[]"
                                if (jamJson != lastPushedJamJson) {
                                    lastPushedJamJson = jamJson
                                    webView.evaluateJavascript("renderJams('$jamJson')", null)
                                }

                                // Saved property outlines -- an always-on
                                // layer like businessLayer/disasterLayer, not
                                // tied to whichever Intel entry is focused.
                                val shapes = savedIntel.filter { !it.polylineJson.isNullOrBlank() }.mapNotNull { entity ->
                                    try {
                                        val type = object : com.google.gson.reflect.TypeToken<List<Map<String, Double>>>() {}.type
                                        val points: List<Map<String, Double>> = com.google.gson.Gson().fromJson(entity.polylineJson, type)
                                        mapOf("label" to entity.label, "points" to points.map { listOf(it["lat"], it["lon"]) }, "unit" to (entity.unit ?: "ft"))
                                    } catch (e: Exception) { null }
                                }
                                val shapesJson = com.google.gson.Gson().toJson(shapes).replace("'", "\\'")
                                if (shapesJson != lastPushedShapesJson) {
                                    lastPushedShapesJson = shapesJson
                                    webView.evaluateJavascript("renderSavedShapes('$shapesJson')", null)
                                }

                                // AI-generated structural blueprints -- fully
                                // saved/restored since that feature shipped,
                                // but never actually drawn on the map before.
                                val blueprintJson = com.google.gson.Gson().toJson(mapViewModel.aiBlueprints).replace("'", "\\'")
                                if (blueprintJson != lastPushedBlueprintJson) {
                                    lastPushedBlueprintJson = blueprintJson
                                    webView.evaluateJavascript("renderBlueprints('$blueprintJson')", null)
                                }
                            }
                        }
                    },
                    modifier = Modifier.fillMaxSize()
                )
            }

            Column(modifier = Modifier.fillMaxSize()) {
                AnimatedVisibility(
                    visible = isTopBarVisible,
                    enter = slideInVertically(initialOffsetY = { -it }) + fadeIn(),
                    exit = slideOutVertically(targetOffsetY = { -it }) + fadeOut()
                ) {
                    Surface(
                        color = MaterialTheme.colorScheme.surface.copy(alpha = 0.94f),
                        tonalElevation = 8.dp,
                        shape = RoundedCornerShape(bottomStart = 24.dp, bottomEnd = 24.dp)
                    ) {
                        Column(modifier = Modifier.padding(16.dp)) {
                            Row(verticalAlignment = Alignment.CenterVertically) {
                                IconButton(onClick = onClose) { Icon(Icons.AutoMirrored.Filled.ArrowBack, null) }
                                Column(modifier = Modifier.weight(1f, fill = false)) {
                                    // mapViewModel.mapLocation already tracks exactly what
                                    // this header should show -- updated on every search
                                    // (searchCity) and pin tap (addPin/focusOnPin*) -- but
                                    // this header was reading the `location` param instead,
                                    // which is a one-time dashboard-weather string ("BADAGRY")
                                    // that never changes once passed in. Falls back to it only
                                    // before any map-specific location has been set.
                                    val headerLocation = mapViewModel.mapLocation.value ?: location
                                    Text(
                                        headerLocation.uppercase(),
                                        style = MaterialTheme.typography.titleMedium,
                                        fontWeight = FontWeight.Black,
                                        maxLines = 1,
                                        overflow = TextOverflow.Ellipsis
                                    )
                                    Text(
                                        "TACTICAL OVERLAY",
                                        style = MaterialTheme.typography.labelSmall,
                                        color = Color.Gray,
                                        maxLines = 1,
                                        overflow = TextOverflow.Ellipsis
                                    )
                                }
                                IconButton(onClick = { isTopBarVisible = false }) {
                                    Icon(Icons.Default.ExpandLess, "Hide Top Controls", tint = Color.Gray)
                                }
                                val secondaryColor = MaterialTheme.colorScheme.secondary
                                val onSurfaceColor = MaterialTheme.colorScheme.onSurface
                                val toolbarIcons = remember(isLocationEnabled, isSatelliteOn, isDisastersVisible, isJamsVisible, isHudExpanded, secondaryColor, onSurfaceColor) {
                                    buildList {
                                        add(MapToolbarIcon(Icons.Default.MyLocation, "Toggle live location", if (isLocationEnabled) Color(0xFF4CAF50) else Color.Gray) {
                                            val newState = !isLocationEnabled
                                            mapViewModel.toggleLocation(newState)
                                            if (!newState) {
                                                webViewInstance?.evaluateJavascript("if(typeof clearGpsLocation === 'function') clearGpsLocation(); else if(typeof gpsMarker !== 'undefined' && gpsMarker) map.removeLayer(gpsMarker);", null)
                                            }
                                        })
                                        add(MapToolbarIcon(Icons.Default.Satellite, "Toggle satellite view", if (isSatelliteOn) Color(0xFF4CAF50) else Color.Gray) {
                                            isSatelliteOn = !isSatelliteOn
                                            webViewInstance?.evaluateJavascript("toggleSatellite($isSatelliteOn)", null)
                                        })
                                        add(MapToolbarIcon(Icons.Default.Warning, "Toggle disaster markers", if (isDisastersVisible) Color(0xFFF57C00) else Color.Gray) {
                                            // Was relying on an unrelated recomposition to eventually
                                            // notice the state flip inside the AndroidView update
                                            // lambda's coroutineScope.launch{} — that block doesn't
                                            // register as a snapshot read, so toggling off didn't
                                            // reliably push anything and markers stayed stuck visible.
                                            // Push directly here instead, same pattern as satellite above.
                                            isDisastersVisible = !isDisastersVisible
                                            val disasterJson = if (isDisastersVisible) com.google.gson.Gson().toJson(mapViewModel.disasterMarkers).replace("'", "\\'") else "[]"
                                            // Not updating lastPushedDisasterJson here -- that var
                                            // is scoped to the AndroidView update lambda below and
                                            // isn't visible from this composable. Leaving it stale
                                            // just means that lambda's own diff redundantly re-pushes
                                            // the same (already-correct) state next time it runs --
                                            // harmless, since renderDisasters always clears first.
                                            webViewInstance?.evaluateJavascript("renderDisasters('$disasterJson')", null)
                                        })
                                        add(MapToolbarIcon(Icons.Default.Traffic, "Toggle traffic reports", if (isJamsVisible) Color(0xFFFBC02D) else Color.Gray) {
                                            isJamsVisible = !isJamsVisible
                                            val jamJson = if (isJamsVisible) com.google.gson.Gson().toJson(mapViewModel.jamMarkers).replace("'", "\\'") else "[]"
                                            webViewInstance?.evaluateJavascript("renderJams('$jamJson')", null)
                                        })
                                        add(MapToolbarIcon(Icons.Default.Architecture, "AI Render", secondaryColor) {
                                            viewModel.setProvider(ChatViewModel.ARCH_IMAGE_PROVIDER_ID)
                                            onOpenAiRender()
                                        })
                                        add(MapToolbarIcon(Icons.Default.Download, "Save map to gallery", Color.Gray) {
                                            (mapChatContext as? Activity)?.let { activity ->
                                                coroutineScope.launch {
                                                    val uri = ScreenshotHelper.captureAndSave(activity)
                                                    if (uri != null && ScreenshotHelper.saveToGallery(activity, uri) != null) {
                                                        snackbarHostState.showSnackbar("Saved to Photos > Mistreal")
                                                    } else {
                                                        snackbarHostState.showSnackbar("Failed to save to gallery")
                                                    }
                                                }
                                            }
                                        })
                                        if (isHudExpanded) {
                                            add(MapToolbarIcon(Icons.Default.Close, "Collapse HUD", onSurfaceColor) {
                                                isHudExpanded = false
                                            })
                                        }
                                    }
                                }
                                LazyRow(modifier = Modifier.weight(1f, fill = false)) {
                                    items(toolbarIcons) { tool ->
                                        IconButton(onClick = tool.onClick) {
                                            Icon(tool.icon, tool.label, tint = tool.tint)
                                        }
                                    }
                                }
                            }
                            Spacer(modifier = Modifier.height(8.dp))
                            OutlinedTextField(
                                value = mapSearchQuery,
                                onValueChange = { mapSearchQuery = it },
                                modifier = Modifier.fillMaxWidth().height(52.dp),
                                placeholder = { Text("Search coordinates or city...", fontSize = 14.sp) },
                                leadingIcon = { Icon(Icons.Default.Search, null, modifier = Modifier.size(18.dp)) },
                                trailingIcon = {
                                    if (isMapLoading) {
                                        CircularProgressIndicator(modifier = Modifier.size(20.dp), strokeWidth = 2.dp)
                                    } else {
                                        IconButton(onClick = { performMapSearch() }) {
                                            Icon(Icons.Default.Search, "Search", tint = MaterialTheme.colorScheme.primary)
                                        }
                                    }
                                },
                                keyboardOptions = KeyboardOptions(imeAction = ImeAction.Search),
                                keyboardActions = KeyboardActions(onSearch = { performMapSearch() }),
                                singleLine = true,
                                enabled = !isMapLoading,
                                shape = RoundedCornerShape(12.dp)
                            )
                        }
                    }
                }

                Box(modifier = Modifier.fillMaxWidth().padding(16.dp)) {
                    if (!isTopBarVisible) {
                        FloatingActionButton(
                            onClick = { isTopBarVisible = true },
                            containerColor = MaterialTheme.colorScheme.surface.copy(alpha = 0.85f),
                            // Matches every other FAB on this screen (48dp) —
                            // this one was a stray 36dp/20dp, the one visibly
                            // smaller control in an otherwise consistent row.
                            modifier = Modifier.align(Alignment.TopCenter).size(48.dp)
                        ) {
                            Icon(Icons.Default.ExpandMore, "Show Top Controls", tint = MaterialTheme.colorScheme.primary)
                        }
                    }

                    // Was stuck at ~98%/95% of the tab's content area no matter
                    // what (even with the HUD/top-bar hidden above) -- this
                    // escapes the Dashboard's own TopAppBar/TabRow too, via the
                    // isFullScreen Dialog this composable now supports.
                    FloatingActionButton(
                        onClick = {
                            isFullScreen = !isFullScreen
                            // Entering full screen now brings the Intel
                            // sheet up with it in one action instead of
                            // needing a separate tap to expand it too.
                            if (isFullScreen) isHudExpanded = true
                            // This toggle destroys and recreates the whole
                            // map view (MapCard is called from two different
                            // places depending on isFullScreen), which means
                            // a brand new WebView. isMapReady was already
                            // true from the old one and wouldn't otherwise
                            // change value, so the isMapReady-keyed replay
                            // effect below wouldn't re-fire on the new page
                            // -- forcing it back to false here makes sure it
                            // does, once the new WebView's onPageFinished
                            // flips it true again.
                            isMapReady = false
                        },
                        containerColor = MaterialTheme.colorScheme.surface.copy(alpha = 0.85f),
                        modifier = Modifier.align(Alignment.TopEnd).padding(top = 64.dp).size(48.dp)
                    ) {
                        Icon(
                            if (isFullScreen) Icons.Default.CloseFullscreen else Icons.Default.OpenInFull,
                            if (isFullScreen) "Exit Full Screen" else "Full Screen",
                            tint = MaterialTheme.colorScheme.primary
                        )
                    }

                    if (dashboardViewModel.compassSupported.value) {
                        Column(
                            modifier = Modifier.align(Alignment.TopEnd)
                                .background(Color.Black.copy(alpha = 0.7f), RoundedCornerShape(12.dp))
                                .padding(8.dp).clickable { dashboardViewModel.toggleCalibrationWizard(true) },
                            horizontalAlignment = Alignment.CenterHorizontally
                        ) {
                            Icon(Icons.Default.Navigation, null, modifier = Modifier.size(24.dp).graphicsLayer { rotationZ = -dashboardViewModel.bearing.value }, tint = Color.White)
                            Text("${dashboardViewModel.bearing.value.toInt()}°", color = Color.White, fontSize = 10.sp, fontWeight = FontWeight.Bold)
                        }
                    } else {
                        // Was just silently hidden with no explanation --
                        // compassSupported used to be hardcoded true
                        // regardless of real hardware, so this state was
                        // unreachable before; now it reflects a genuine
                        // missing magnetometer/rotation-vector sensor.
                        Row(
                            modifier = Modifier.align(Alignment.TopEnd)
                                .background(Color.Black.copy(alpha = 0.7f), RoundedCornerShape(12.dp))
                                .padding(8.dp)
                                .clickable {
                                    coroutineScope.launch {
                                        snackbarHostState.showSnackbar(
                                            dashboardViewModel.compassUnsupportedReason.value
                                                ?: "Compass not supported on this device."
                                        )
                                    }
                                },
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Icon(Icons.Default.Navigation, null, modifier = Modifier.size(16.dp), tint = Color.Gray)
                            Spacer(modifier = Modifier.width(4.dp))
                            Text("N/A", color = Color.Gray, fontSize = 10.sp, fontWeight = FontWeight.Bold)
                        }
                    }

                    FloatingActionButton(
                        onClick = {
                            isDrawMode = !isDrawMode
                            if (isDrawMode) {
                                // Was fired unconditionally -- if the page
                                // hadn't finished loading yet, reportMapCenter()
                                // didn't exist in it yet and this silently
                                // no-op'd (tap the FAB, nothing happens).
                                if (isMapReady) webViewInstance?.evaluateJavascript("reportMapCenter()", null)
                                // The circle's radius/nudge/save controls render
                                // inside the HUD sheet below -- without this,
                                // they'd be squeezed into the tiny collapsed
                                // strip and look broken.
                                isHudExpanded = true
                            }
                            // Was clearTacticalCircle() here -- toggling the FAB
                            // off was the ONLY way to "exit," and doing so always
                            // destroyed the circle with no way to finish and
                            // keep it. This now just stops the active drawing
                            // interaction; the circle (if any) and its own
                            // radius/save/close row stay visible regardless of
                            // isDrawMode, see the bottom panel below. The row's
                            // own Close/X icon is the real "delete this circle"
                            // action now.
                        },
                        containerColor = if(isDrawMode) MaterialTheme.colorScheme.error else MaterialTheme.colorScheme.tertiary,
                        modifier = Modifier.align(Alignment.TopStart).size(48.dp)
                    ) { Icon(if(isDrawMode) Icons.Default.Close else Icons.Default.Edit, null) }

                    // Starts/cancels routing. While active, the existing "Get
                    // Directions" button on any marker popup resolves the
                    // current endpoint -- see handleMarkerAction in
                    // getMapHtml()'s JS -- and the list/search FAB below
                    // resolves the SAME endpoint through a different source,
                    // instead of being a disconnected second routing mode.
                    FloatingActionButton(
                        onClick = {
                            if (routingStage == null) {
                                routingStage = 1
                                routeStart = null
                                webViewInstance?.evaluateJavascript("setRouteSelectMode(true)", null)
                                // Was just arming an invisible mode and waiting
                                // for a marker-popup tap elsewhere -- confusing
                                // on its own. Now opens the same picker button 3
                                // opens directly, so this button alone is a
                                // complete route-starting action.
                                showPointPickerDialog = true
                            } else {
                                routingStage = null
                                routeStart = null
                                webViewInstance?.evaluateJavascript("setRouteSelectMode(false)", null)
                            }
                        },
                        containerColor = if (routingStage != null) MaterialTheme.colorScheme.error else MaterialTheme.colorScheme.tertiary,
                        modifier = Modifier.align(Alignment.TopStart).padding(top = 112.dp).size(48.dp)
                    ) { Icon(if (routingStage != null) Icons.Default.Close else Icons.Default.AltRoute, "Plan a route") }

                    // The other way to resolve an endpoint -- pick from saved
                    // pins, type a search, or use current location -- for
                    // when it isn't already visible/pinned on the map.
                    // Starts routing mode itself if it wasn't already active.
                    FloatingActionButton(
                        onClick = {
                            if (routingStage == null) {
                                routingStage = 1
                                routeStart = null
                                webViewInstance?.evaluateJavascript("setRouteSelectMode(true)", null)
                            }
                            showPointPickerDialog = true
                        },
                        containerColor = MaterialTheme.colorScheme.tertiary,
                        modifier = Modifier.align(Alignment.TopStart).padding(top = 168.dp).size(48.dp)
                    ) { Icon(Icons.Default.List, "Pick points by list or search") }

                    // "Mark a property" -- tap vertices to trace a footprint,
                    // each segment gets a live real-world length label.
                    // Esri's free imagery runs out of real detail around
                    // z16-17 (confirmed) -- this is an honest measure-and-mark
                    // overlay, not a claim of true survey-grade resolution.
                    FloatingActionButton(
                        onClick = {
                            measureMode = !measureMode
                            measurePoints = emptyList()
                            isPaused = false
                            webViewInstance?.evaluateJavascript("setMeasureMode($measureMode, '$activeMeasureUnit')", null)
                            // The Survey/Architecture control panel renders
                            // inside the HUD sheet below -- without this, it'd
                            // be squeezed into the tiny collapsed strip and
                            // look broken.
                            if (measureMode) isHudExpanded = true
                            coroutineScope.launch {
                                if (measureMode) snackbarHostState.showSnackbar("Walk to each corner and tap \"Mark this spot,\" or tap the map directly if you can't stand there.")
                            }
                        },
                        containerColor = if (measureMode) MaterialTheme.colorScheme.error else MaterialTheme.colorScheme.tertiary,
                        modifier = Modifier.align(Alignment.TopStart).padding(top = 224.dp).size(48.dp)
                    ) { Icon(if (measureMode) Icons.Default.Close else Icons.Default.Straighten, "Mark a property outline") }

                    if (searchMarker != null) {
                        FloatingActionButton(
                            onClick = {
                                coroutineScope.launch {
                                    val loc = mapViewModel.locationHelper.getCurrentLocation()
                                    val focus = mapViewModel.mapFocusCoords.value
                                    val startLat = loc?.latitude ?: focus?.first ?: searchMarker.latitude
                                    val startLon = loc?.longitude ?: focus?.second ?: searchMarker.longitude
                                    val startLabel = if (loc != null) "My Location" else if (focus != null) "Map Center" else "Start"

                                    isComputingRoute = true
                                    routeInfo = null
                                    lastComputedRoute = ComputedRoute(
                                        Triple(startLat, startLon, startLabel),
                                        Triple(searchMarker.latitude, searchMarker.longitude, searchMarker.label)
                                    )
                                    webViewInstance?.evaluateJavascript(
                                        "showRoute($startLat, $startLon, ${searchMarker.latitude}, ${searchMarker.longitude})",
                                        null
                                    )
                                }
                            },
                            containerColor = MaterialTheme.colorScheme.primary,
                            modifier = Modifier.align(Alignment.TopStart).padding(top = 56.dp).size(48.dp)
                        ) {
                            if (isComputingRoute) CircularProgressIndicator(modifier = Modifier.size(20.dp), strokeWidth = 2.dp, color = Color.White)
                            else Icon(Icons.Default.DirectionsWalk, "Get directions")
                        }
                        // Was no way to ever dismiss this — searchMarker only ever got
                        // set, never cleared, so this FAB (and the map pin/popup under
                        // it) stuck around for the rest of the session after the
                        // first-ever search.
                        Icon(
                            Icons.Default.Close, "Dismiss search pin", tint = Color.White,
                            modifier = Modifier
                                .align(Alignment.TopStart)
                                .padding(top = 56.dp + 48.dp, start = 32.dp)
                                .size(18.dp)
                                .background(Color.Black.copy(alpha = 0.6f), CircleShape)
                                .padding(2.dp)
                                .clickable {
                                    mapViewModel.clearSearchMarker()
                                    routeInfo = null
                                    webViewInstance?.evaluateJavascript(
                                        "if(searchMarker) map.removeLayer(searchMarker); clearRoute();", null
                                    )
                                }
                        )
                    }

                    if (isNavigating) {
                        var elapsedLabel by remember { mutableStateOf("0:00") }
                        LaunchedEffect(isNavigating) {
                            while (isNavigating) {
                                val secs = (System.currentTimeMillis() - navigationStartedAt) / 1000
                                elapsedLabel = "%d:%02d".format(secs / 60, secs % 60)
                                delay(1000)
                            }
                        }
                        Row(
                            modifier = Modifier
                                .align(Alignment.TopCenter)
                                .background(Color.Black.copy(alpha = 0.75f), RoundedCornerShape(20.dp))
                                .padding(horizontal = 14.dp, vertical = 8.dp),
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Icon(Icons.Default.Navigation, null, tint = Color(0xFF4CAF50), modifier = Modifier.size(16.dp))
                            Spacer(modifier = Modifier.width(6.dp))
                            Text("Navigating · $elapsedLabel", color = Color.White, fontSize = 12.sp, fontWeight = FontWeight.Bold)
                            Spacer(modifier = Modifier.width(8.dp))
                            Icon(
                                Icons.Default.Traffic, "Report traffic jam", tint = Color(0xFFFBC02D),
                                modifier = Modifier.size(16.dp).clickable {
                                    coroutineScope.launch {
                                        val loc = mapViewModel.locationHelper.getCurrentLocation()
                                        if (loc != null) {
                                            mapViewModel.reportJam(loc.latitude, loc.longitude)
                                            snackbarHostState.showSnackbar("Thanks — reported.")
                                        }
                                    }
                                }
                            )
                            Spacer(modifier = Modifier.width(8.dp))
                            Icon(
                                Icons.Default.Close, "Cancel navigation", tint = Color.White,
                                modifier = Modifier.size(16.dp).clickable { isNavigating = false }
                            )
                        }
                    } else {
                        routeInfo?.let { info ->
                            Row(
                                modifier = Modifier
                                    .align(Alignment.TopCenter)
                                    .background(Color.Black.copy(alpha = 0.75f), RoundedCornerShape(20.dp))
                                    .padding(horizontal = 14.dp, vertical = 8.dp),
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                Icon(Icons.Default.DirectionsWalk, null, tint = Color.White, modifier = Modifier.size(16.dp))
                                Spacer(modifier = Modifier.width(6.dp))
                                Text(info, color = Color.White, fontSize = 12.sp, fontWeight = FontWeight.Bold)
                                if (lastComputedRoute != null) {
                                    Spacer(modifier = Modifier.width(8.dp))
                                    Icon(
                                        Icons.Default.Navigation, "Start navigation", tint = Color(0xFF4CAF50),
                                        modifier = Modifier.size(16.dp).clickable {
                                            navigationStartedAt = System.currentTimeMillis()
                                            isNavigating = true
                                        }
                                    )
                                }
                                Spacer(modifier = Modifier.width(8.dp))
                                Icon(
                                    Icons.Default.Close, "Clear route", tint = Color.White,
                                    modifier = Modifier.size(16.dp).clickable {
                                        routeInfo = null
                                        lastComputedRoute = null
                                        webViewInstance?.evaluateJavascript("clearRoute()", null)
                                    }
                                )
                            }
                        }
                    }
                }

                Spacer(modifier = Modifier.weight(1f))

                // Hidden (not just visually covered) while chat is open — the
                // chat panel's fixed 550dp height always exceeds the HUD's own
                // max height and fully overlaps it, so leaving this mounted
                // and clickable underneath served no purpose and could swallow
                // taps meant for the chat panel above it.
                if (!isChatVisible) {
                Surface(
                    color = MaterialTheme.colorScheme.surface.copy(alpha = 0.96f),
                    tonalElevation = 12.dp,
                    shadowElevation = 8.dp,
                    shape = RoundedCornerShape(topStart = 28.dp, topEnd = 28.dp),
                    modifier = Modifier.height(hudHeight).clickable { isHudExpanded = true }
                ) {
                    Column {
                        // Was tap-to-expand with no visual cue that it's a
                        // sheet at all — the standard Material drag-handle
                        // signals "this panel is interactive" even though
                        // the actual interaction here is tap, not drag.
                        // Drag detector scoped to just this handle region --
                        // not the whole sheet -- so it never fights the tab
                        // content's own LazyColumn scrolling underneath (same
                        // containment approach CommentsSidePanel.kt already
                        // uses elsewhere in this app; there's no
                        // NestedScrollConnection anywhere in this codebase).
                        Box(
                            modifier = Modifier.fillMaxWidth()
                                .pointerInput(Unit) {
                                    detectVerticalDragGestures(
                                        onDragEnd = {
                                            val anchors = listOf(collapsedPx, middlePx, expandedPx)
                                            val nearest = anchors.minByOrNull { kotlin.math.abs(it - hudHeightPx.value) } ?: collapsedPx
                                            coroutineScope.launch { hudHeightPx.animateTo(nearest, tween(200)) }
                                            isHudExpanded = nearest != collapsedPx
                                        },
                                        onVerticalDrag = { change, dragAmount ->
                                            change.consume()
                                            lastSheetInteractionAt = System.currentTimeMillis()
                                            isSheetFullscreen = false
                                            val next = (hudHeightPx.value - dragAmount).coerceIn(collapsedPx, expandedPx)
                                            coroutineScope.launch { hudHeightPx.snapTo(next) }
                                        }
                                    )
                                },
                            contentAlignment = Alignment.TopCenter
                        ) {
                            BottomSheetDefaults.DragHandle()
                        }
                        // Was gated on isDrawMode (showing TargetingControls --
                        // a different, now-fully-disconnected feature -- while
                        // isDrawMode was true, and only revealing this row once
                        // isDrawMode was false). The circle's own controls now
                        // show whenever a circle actually exists, independent
                        // of isDrawMode's toggle state, so they're reachable
                        // the entire time a circle is on the map.
                        if (tacticalCircle != null) {
                            Row(
                                modifier = Modifier.fillMaxWidth().padding(horizontal = 16.dp, vertical = 6.dp),
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                Text("${tacticalCircle.radius.toInt()}m", fontWeight = FontWeight.Black, fontSize = 12.sp, modifier = Modifier.width(56.dp))
                                IconButton(onClick = { mapViewModel.adjustCircleRadius(-200.0) }, modifier = Modifier.size(28.dp)) { Icon(Icons.Default.Remove, null, modifier = Modifier.size(16.dp)) }
                                IconButton(onClick = { mapViewModel.adjustCircleRadius(200.0) }, modifier = Modifier.size(28.dp)) { Icon(Icons.Default.Add, null, modifier = Modifier.size(16.dp)) }
                                // nudgeTacticalCircle already existed, fully
                                // implemented, with zero call sites anywhere --
                                // the math was never wrong, it just had no button.
                                IconButton(onClick = { mapViewModel.nudgeTacticalCircle(0.0) }, modifier = Modifier.size(28.dp)) { Icon(Icons.Default.KeyboardArrowUp, "Nudge north", modifier = Modifier.size(16.dp)) }
                                IconButton(onClick = { mapViewModel.nudgeTacticalCircle(180.0) }, modifier = Modifier.size(28.dp)) { Icon(Icons.Default.KeyboardArrowDown, "Nudge south", modifier = Modifier.size(16.dp)) }
                                IconButton(onClick = { mapViewModel.nudgeTacticalCircle(270.0) }, modifier = Modifier.size(28.dp)) { Icon(Icons.Default.KeyboardArrowLeft, "Nudge west", modifier = Modifier.size(16.dp)) }
                                IconButton(onClick = { mapViewModel.nudgeTacticalCircle(90.0) }, modifier = Modifier.size(28.dp)) { Icon(Icons.Default.KeyboardArrowRight, "Nudge east", modifier = Modifier.size(16.dp)) }
                                Spacer(modifier = Modifier.weight(1f))
                                IconButton(onClick = {
                                    mapPendingSave = PendingSave("CIRCLE", "Circle Focus (${tacticalCircle.radius.toInt()}m)", tacticalCircle.latitude, tacticalCircle.longitude, tacticalCircle.radius)
                                    showSaveDialog = true
                                }, modifier = Modifier.size(28.dp)) { Icon(Icons.Default.BookmarkBorder, "Save", modifier = Modifier.size(18.dp)) }
                                IconButton(onClick = { isDrawMode = false; mapViewModel.clearTacticalCircle() }, modifier = Modifier.size(28.dp)) { Icon(Icons.Default.Close, "Exit Scope", tint = MaterialTheme.colorScheme.error, modifier = Modifier.size(18.dp)) }
                            }
                        }

                        if (measureMode) {
                            Column(modifier = Modifier.fillMaxWidth().padding(horizontal = 16.dp, vertical = 6.dp)) {
                                // "One mechanism, two scales" -- this only
                                // changes which unit preference and save-type
                                // get used, not the drawing mechanism itself.
                                Row(horizontalArrangement = Arrangement.spacedBy(6.dp), modifier = Modifier.padding(bottom = 4.dp)) {
                                    listOf("SURVEY" to "Land/plot", "ARCHITECTURE" to "Room/building").forEach { (scale, _) ->
                                        val sel = measureScale == scale
                                        FilterChip(
                                            selected = sel,
                                            onClick = {
                                                measureScale = scale
                                                webViewInstance?.evaluateJavascript("measureUnit = '$activeMeasureUnit';", null)
                                            },
                                            label = { Text(scale, fontSize = 10.sp) }
                                        )
                                    }
                                    Spacer(modifier = Modifier.weight(1f))
                                    // Road/path drawing layers on top of the
                                    // same session -- its own point list and
                                    // saved row, not geometry merged into the
                                    // boundary/floor outline.
                                    FilterChip(
                                        selected = roadDrawMode,
                                        onClick = {
                                            roadDrawMode = !roadDrawMode
                                            webViewInstance?.evaluateJavascript("isDrawingRoad = $roadDrawMode;", null)
                                        },
                                        label = { Text("ROAD/PATH", fontSize = 10.sp) },
                                        leadingIcon = { Icon(Icons.AutoMirrored.Filled.AltRoute, null, modifier = Modifier.size(14.dp)) }
                                    )
                                }
                                // Orientation matters for land survey (which way
                                // does the boundary run) more than room-to-room
                                // distance, which the unit display already
                                // covers -- Architecture mode skips this.
                                if (measureScale == "SURVEY" && dashboardViewModel.compassSupported.value) {
                                    Text(
                                        "Heading: ${dashboardViewModel.orientation.value} · ${dashboardViewModel.bearing.value.toInt()}°",
                                        fontSize = 10.sp, color = Color.Gray, modifier = Modifier.padding(bottom = 4.dp)
                                    )
                                }
                                val activePoints = if (roadDrawMode) roadPoints else measurePoints
                                Row(verticalAlignment = Alignment.CenterVertically) {
                                    Text(
                                        "${activePoints.size} point(s)" + if (roadDrawMode) " · ROAD" else "" + if (isPaused) " · PAUSED" else "",
                                        fontWeight = FontWeight.Black, fontSize = 12.sp, modifier = Modifier.weight(1f)
                                    )
                                    // Was Kotlin's measurePoints never actually
                                    // getting cleared here, only the JS-side
                                    // visual layer -- Confirm would still save
                                    // whatever points existed before "Clear."
                                    IconButton(
                                        onClick = {
                                            lastSheetInteractionAt = System.currentTimeMillis()
                                            if (roadDrawMode) {
                                                roadPoints = emptyList()
                                                webViewInstance?.evaluateJavascript("roadPoints = []; roadLayer.clearLayers();", null)
                                            } else {
                                                measurePoints = emptyList()
                                                webViewInstance?.evaluateJavascript("setMeasureMode(true, '$activeMeasureUnit')", null)
                                            }
                                        },
                                        modifier = Modifier.size(28.dp)
                                    ) { Icon(Icons.Default.Refresh, "Clear points", modifier = Modifier.size(18.dp)) }
                                    // Pause keeps every point captured so far (now
                                    // actually durable -- rememberSaveable, not
                                    // plain remember) but stops map taps from
                                    // adding more until Resume, for stepping away
                                    // mid-survey without accidentally marking a
                                    // point while just panning/zooming to look around.
                                    IconButton(
                                        onClick = {
                                            lastSheetInteractionAt = System.currentTimeMillis()
                                            isPaused = !isPaused
                                            webViewInstance?.evaluateJavascript("measureMode = ${!isPaused};", null)
                                        },
                                        modifier = Modifier.size(28.dp)
                                    ) { Icon(if (isPaused) Icons.Default.PlayArrow else Icons.Default.Pause, if (isPaused) "Resume" else "Pause", modifier = Modifier.size(18.dp)) }
                                    IconButton(
                                        enabled = activePoints.size >= 2,
                                        onClick = {
                                            lastSheetInteractionAt = System.currentTimeMillis()
                                            val first = activePoints.first()
                                            if (roadDrawMode) {
                                                mapPendingSave = PendingSave(
                                                    "ROAD_LINE", "Road/Path", first.first, first.second,
                                                    polylinePoints = roadPoints, unit = activeMeasureUnit
                                                )
                                            } else {
                                                val surveyType = if (measureScale == "ARCHITECTURE") "ARCH_LINE" else "SURVEY_LINE"
                                                val surveyLabel = if (measureScale == "ARCHITECTURE") "Room/Floor Outline" else "Property Boundary"
                                                mapPendingSave = PendingSave(
                                                    surveyType, surveyLabel, first.first, first.second,
                                                    polylinePoints = measurePoints, unit = activeMeasureUnit
                                                )
                                            }
                                            showSaveDialog = true
                                        },
                                        modifier = Modifier.size(28.dp)
                                    ) { Icon(Icons.Default.BookmarkBorder, "Confirm shape", modifier = Modifier.size(18.dp)) }
                                    IconButton(
                                        onClick = {
                                            lastSheetInteractionAt = System.currentTimeMillis()
                                            measureMode = false
                                            isPaused = false
                                            roadDrawMode = false
                                            measurePoints = emptyList()
                                            roadPoints = emptyList()
                                            surveyNavPoints = null
                                            webViewInstance?.evaluateJavascript("setMeasureMode(false)", null)
                                        },
                                        modifier = Modifier.size(28.dp)
                                    ) { Icon(Icons.Default.Close, "Exit measuring", tint = MaterialTheme.colorScheme.error, modifier = Modifier.size(18.dp)) }
                                }
                                // Tap any marked corner to jump the camera there
                                // -- a quick way to revisit a corner on a large
                                // survey without re-walking the whole thing.
                                if (activePoints.isNotEmpty()) {
                                    LazyRow(horizontalArrangement = Arrangement.spacedBy(6.dp), modifier = Modifier.padding(bottom = 4.dp)) {
                                        itemsIndexed(activePoints) { index, point ->
                                            AssistChip(
                                                onClick = {
                                                    lastSheetInteractionAt = System.currentTimeMillis()
                                                    webViewInstance?.evaluateJavascript("map.panTo([${point.first}, ${point.second}]);", null)
                                                },
                                                label = { Text("${index + 1}", fontSize = 10.sp) },
                                                modifier = Modifier.height(28.dp)
                                            )
                                        }
                                    }
                                }
                                if (!roadDrawMode && measurePoints.size >= 3) {
                                    val (perimeterMeters, areaMeters) = polygonPerimeterAndAreaMeters(measurePoints)
                                    Text(
                                        "Perimeter: ${formatMeasure(perimeterMeters, activeMeasureUnit)} · Area: ${formatArea(areaMeters, activeMeasureUnit)}",
                                        fontSize = 11.sp, color = MaterialTheme.colorScheme.primary, fontWeight = FontWeight.Bold,
                                        modifier = Modifier.padding(bottom = 4.dp)
                                    )
                                }
                                // Primary way to add a point now -- for someone
                                // actually standing at the corner being surveyed,
                                // not someone tapping a map screen from across
                                // town. Map-tap (still wired in the JS click
                                // handler) stays as the secondary/manual option
                                // for a corner that can't be physically stood on.
                                Button(
                                    enabled = !isPaused,
                                    onClick = {
                                        lastSheetInteractionAt = System.currentTimeMillis()
                                        coroutineScope.launch {
                                            val loc = mapViewModel.locationHelper.getCurrentLocation()
                                            if (loc != null) {
                                                if (roadDrawMode) {
                                                    roadPoints = roadPoints + (loc.latitude to loc.longitude)
                                                    webViewInstance?.evaluateJavascript(
                                                        "addRoadPoint(${loc.latitude}, ${loc.longitude}); map.panTo([${loc.latitude}, ${loc.longitude}]);",
                                                        null
                                                    )
                                                } else {
                                                    measurePoints = measurePoints + (loc.latitude to loc.longitude)
                                                    webViewInstance?.evaluateJavascript(
                                                        "addMeasurePoint(${loc.latitude}, ${loc.longitude}); map.panTo([${loc.latitude}, ${loc.longitude}]);",
                                                        null
                                                    )
                                                }
                                            } else {
                                                snackbarHostState.showSnackbar("Couldn't get your location — check location permission and try again.")
                                            }
                                        }
                                    },
                                    modifier = Modifier.fillMaxWidth().padding(top = 4.dp)
                                ) {
                                    Icon(Icons.Default.MyLocation, null, modifier = Modifier.size(16.dp))
                                    Spacer(modifier = Modifier.width(6.dp))
                                    Text("MARK THIS SPOT (MY LOCATION)", fontSize = 11.sp, fontWeight = FontWeight.Bold)
                                }
                                // Second way to place the next point -- typed
                                // distance+bearing projected from the last
                                // marked point, for drawing a shape entirely by
                                // hand (no walking, no map-tapping needed).
                                TextButton(
                                    onClick = { showManualEntry = !showManualEntry },
                                    modifier = Modifier.fillMaxWidth()
                                ) { Text(if (showManualEntry) "Hide manual entry" else "Enter distance/bearing manually", fontSize = 10.sp) }
                                if (showManualEntry) {
                                    Row(horizontalArrangement = Arrangement.spacedBy(6.dp), verticalAlignment = Alignment.CenterVertically) {
                                        OutlinedTextField(
                                            value = manualDistanceText, onValueChange = { manualDistanceText = it },
                                            label = { Text("Dist ($activeMeasureUnit)", fontSize = 9.sp) },
                                            keyboardOptions = androidx.compose.foundation.text.KeyboardOptions(keyboardType = androidx.compose.ui.text.input.KeyboardType.Decimal),
                                            modifier = Modifier.weight(1f), singleLine = true, textStyle = androidx.compose.ui.text.TextStyle(fontSize = 12.sp)
                                        )
                                        OutlinedTextField(
                                            value = manualBearingText, onValueChange = { manualBearingText = it },
                                            label = { Text("Bearing °", fontSize = 9.sp) },
                                            keyboardOptions = androidx.compose.foundation.text.KeyboardOptions(keyboardType = androidx.compose.ui.text.input.KeyboardType.Decimal),
                                            modifier = Modifier.weight(1f), singleLine = true, textStyle = androidx.compose.ui.text.TextStyle(fontSize = 12.sp)
                                        )
                                        IconButton(onClick = {
                                            lastSheetInteractionAt = System.currentTimeMillis()
                                            val distanceValue = manualDistanceText.toDoubleOrNull()
                                            val bearingValue = manualBearingText.toDoubleOrNull()
                                            if (distanceValue != null && bearingValue != null) {
                                                coroutineScope.launch {
                                                    val anchor = activePoints.lastOrNull()
                                                        ?: mapViewModel.mapFocusCoords.value
                                                        ?: mapViewModel.locationHelper.getCurrentLocation()?.let { it.latitude to it.longitude }
                                                    if (anchor != null) {
                                                        val distanceMeters = unitValueToMeters(distanceValue, activeMeasureUnit)
                                                        val (nextLat, nextLon) = destinationPoint(anchor.first, anchor.second, distanceMeters, bearingValue)
                                                        if (roadDrawMode) {
                                                            roadPoints = roadPoints + (nextLat to nextLon)
                                                            webViewInstance?.evaluateJavascript("addRoadPoint($nextLat, $nextLon); map.panTo([$nextLat, $nextLon]);", null)
                                                        } else {
                                                            measurePoints = measurePoints + (nextLat to nextLon)
                                                            webViewInstance?.evaluateJavascript("addMeasurePoint($nextLat, $nextLon); map.panTo([$nextLat, $nextLon]);", null)
                                                        }
                                                        manualDistanceText = ""
                                                        manualBearingText = ""
                                                    } else {
                                                        snackbarHostState.showSnackbar("No starting point yet — mark one first, or enable location.")
                                                    }
                                                }
                                            }
                                        }) { Icon(Icons.Default.Add, "Add point") }
                                    }
                                }
                                // Reuses the single-leg navigation-tracking loop
                                // below, chaining it leg-by-leg through every
                                // marked corner instead of restructuring
                                // ComputedRoute into a list.
                                if (!roadDrawMode && measurePoints.size >= 2) {
                                    TextButton(
                                        onClick = {
                                            lastSheetInteractionAt = System.currentTimeMillis()
                                            surveyNavPoints = measurePoints
                                            surveyNavIndex = 1
                                            lastComputedRoute = ComputedRoute(
                                                Triple(measurePoints[0].first, measurePoints[0].second, "Corner 1"),
                                                Triple(measurePoints[1].first, measurePoints[1].second, "Corner 2"),
                                                haversineMeters(measurePoints[0].first, measurePoints[0].second, measurePoints[1].first, measurePoints[1].second)
                                            )
                                            navigationStartedAt = System.currentTimeMillis()
                                            isNavigating = true
                                        },
                                        modifier = Modifier.fillMaxWidth()
                                    ) { Text("NAVIGATE CORNERS (${measurePoints.size - 1} legs)", fontSize = 10.sp, fontWeight = FontWeight.Bold) }
                                }
                            }
                        }

                        if (intelLog.isNotEmpty()) {
                            LazyRow(modifier = Modifier.fillMaxWidth().padding(horizontal = 16.dp, vertical = 8.dp), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                                items(intelLog, key = { "${it.label}_${it.timestamp}" }) { entry ->
                                    FilterChip(
                                        selected = true,
                                        onClick = { mapViewModel.removeIntelItem(entry) },
                                        label = { Text(entry.label, fontSize = 9.sp) },
                                        trailingIcon = { Icon(Icons.Default.Close, null, modifier = Modifier.size(12.dp)) }
                                    )
                                }
                            }
                        }

                        if (isHudExpanded) {
                            // TACTICAL TABS CONTENT
                            Box(modifier = Modifier.fillMaxWidth().weight(1f).padding(horizontal = 8.dp)) {
                                when (selectedNavTab) {
                                    0 -> ExploreTabView(mapViewModel)
                                    1 -> HistoryTabView(mapViewModel, onOpenBusinessProfile = onViewOwnerProfile)
                                    2 -> IntelTabView(mapViewModel, savedIntel, onDiscussIntel = { intel ->
                                        coroutineScope.launch {
                                            viewModel.loadTrend("Intel: ${intel.label}")
                                            intel.thumbnailPath?.let { path ->
                                                val uri = if (path.startsWith("http")) {
                                                    downloadToLocalUri(mapChatContext, path)
                                                } else {
                                                    Uri.fromFile(File(path))
                                                }
                                                uri?.let { viewModel.addPendingAttachment(it) }
                                            }
                                            val intelContext = buildString {
                                                append("[MAP_INTEL_CONTEXT] Discussing a saved intel pin: \"${intel.label}\" (${intel.type}), ")
                                                append("coordinates ${intel.latitude}, ${intel.longitude}")
                                                intel.radius?.let { append(", radius ${it.toInt()}m") }
                                                if (!intel.discoveryResultsJson.isNullOrBlank()) append(". Nearby points of interest were logged for this area.")
                                                if (!intel.blueprintJson.isNullOrBlank()) append(". An AI-generated structural blueprint exists for this location.")
                                            }
                                            viewModel.sendMessage("$intelContext\n\nGive me a tactical briefing on this location.", trendTitle = "Intel: ${intel.label}")
                                            isChatVisible = true
                                        }
                                    }, onSaveLogEntry = { entry ->
                                        // Pins and searches were only ever
                                        // transiently logged (intelLog) --
                                        // this is the one place that now
                                        // promotes one into the real
                                        // persisted SavedIntelEntity table,
                                        // reusing the exact same dialog
                                        // tactical circles already use.
                                        mapPendingSave = PendingSave(entry.type, entry.label, entry.latitude, entry.longitude, radius = null)
                                        showSaveDialog = true
                                    }, deviceBearing = if (dashboardViewModel.compassSupported.value) dashboardViewModel.bearing.value else null,
                                    onOpenBusinessProfile = onViewOwnerProfile, onOpenSource = onOpenBrowser,
                                    onRenderAsImage = { intel ->
                                        coroutineScope.launch {
                                            try {
                                                val type = object : com.google.gson.reflect.TypeToken<List<Map<String, Double>>>() {}.type
                                                val rawPoints: List<Map<String, Double>> = com.google.gson.Gson().fromJson(intel.polylineJson, type)
                                                val points = rawPoints.mapNotNull { p -> p["lat"]?.let { lat -> p["lon"]?.let { lon -> lat to lon } } }
                                                val unit = intel.unit ?: "ft"
                                                val (perimeterMeters, areaMeters) = polygonPerimeterAndAreaMeters(points)
                                                val dimensions = "${formatMeasure(perimeterMeters, unit)} perimeter, ${formatArea(areaMeters, unit)} area"
                                                val scaleDescription = if (intel.type == "ARCH_LINE") "room/floor plan" else "property boundary survey"

                                                viewModel.loadTrend("Survey: ${intel.label}")
                                                // A shape saved with its own photo flows straight into
                                                // the conversation as an attachment, same as the
                                                // existing "Discuss with AI" intel button does.
                                                intel.thumbnailPath?.let { path ->
                                                    val uri = if (path.startsWith("http")) {
                                                        downloadToLocalUri(mapChatContext, path)
                                                    } else {
                                                        Uri.fromFile(File(path))
                                                    }
                                                    uri?.let { viewModel.addPendingAttachment(it) }
                                                }
                                                // Deliberately NOT an auto-confirmed one-shot render --
                                                // this drops the user into a real conversation (minichat,
                                                // scoped to this shape) where they can refine it by text,
                                                // voice note, or attached photo/video before confirming,
                                                // using the exact same chat input bar every other
                                                // conversation already has. "architectural render" + "to
                                                // scale" below match ARCH_IMAGE_PHRASES so the chat
                                                // auto-routes to the Architectural Render provider.
                                                val context = buildString {
                                                    append("[SURVEY_CONTEXT] Discussing a saved $scaleDescription: \"${intel.label}\". ")
                                                    append("${points.size} marked corners, $dimensions.")
                                                }
                                                viewModel.sendMessage(
                                                    "$context\n\nI'd like an architectural render of this, to scale — ask me anything you need first.",
                                                    trendTitle = "Survey: ${intel.label}"
                                                )
                                                isChatVisible = true
                                            } catch (e: Exception) {
                                                snackbarHostState.showSnackbar("Couldn't read this shape's points.")
                                            }
                                        }
                                    })
                                    3 -> ScanTabView(mapViewModel)
                                    4 -> NavHistoryTabView(mapViewModel)
                                }
                            }
                        }

                        // Collapsed state (72dp) only has room for the drag
                        // handle above -- this row alone needs ~76dp (36dp
                        // buttons + its own 16dp top/bottom padding), so
                        // rendering it unconditionally meant it was already
                        // clipped past the Surface's height at collapsed
                        // size, with its buttons partly/fully cut off and
                        // untappable. Tapping the collapsed sheet still
                        // expands it either way (the whole Surface above is
                        // .clickable { isHudExpanded = true }), so hiding
                        // this nav row while collapsed loses no reachability.
                        if (isHudExpanded) {
                        Row(modifier = Modifier.fillMaxWidth().padding(16.dp), horizontalArrangement = Arrangement.SpaceBetween, verticalAlignment = Alignment.CenterVertically) {
                            Row(
                                modifier = Modifier.background(MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.5f), RoundedCornerShape(12.dp)).padding(4.dp),
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                listOf("EXPLORE", "YOU", "INTEL", "SCAN", "TRIPS").forEachIndexed { index, title ->
                                    val sel = selectedNavTab == index
                                    TextButton(onClick = { selectedNavTab = index; isHudExpanded = true }, colors = ButtonDefaults.textButtonColors(containerColor = if(sel) MaterialTheme.colorScheme.primary else Color.Transparent, contentColor = if(sel) Color.White else MaterialTheme.colorScheme.onSurface), modifier = Modifier.height(36.dp), contentPadding = PaddingValues(horizontal = 10.dp)) { Text(title, fontSize = 9.sp, fontWeight = FontWeight.ExtraBold) }
                                }
                                if (isHudExpanded) {
                                    VerticalDivider(modifier = Modifier.height(20.dp).padding(horizontal = 4.dp), color = Color.Gray.copy(alpha = 0.3f))
                                    // Explicit opt-in only -- dragging already
                                    // reaches expandedPx (92%), this goes the
                                    // rest of the way to fully cover the map,
                                    // for whoever actually wants that.
                                    IconButton(onClick = { isSheetFullscreen = !isSheetFullscreen }, modifier = Modifier.size(32.dp)) {
                                        Icon(
                                            if (isSheetFullscreen) Icons.Default.CloseFullscreen else Icons.Default.OpenInFull,
                                            if (isSheetFullscreen) "Exit fullscreen panel" else "Expand panel to fullscreen",
                                            modifier = Modifier.size(16.dp), tint = Color.Gray
                                        )
                                    }
                                    IconButton(onClick = { isHudExpanded = false }, modifier = Modifier.size(32.dp)) {
                                        Icon(Icons.Default.Close, "Collapse", modifier = Modifier.size(16.dp), tint = Color.Gray)
                                    }
                                }
                            }
                            FloatingActionButton(onClick = { isChatVisible = !isChatVisible }, containerColor = MaterialTheme.colorScheme.primary, modifier = Modifier.size(48.dp)) { Icon(if(isChatVisible) Icons.Default.ExpandMore else Icons.Default.Psychology, null) }
                        }
                        }
                    }
                }
                }
            }

            // Calibration wizard dialog moved to DashboardScreen.kt (hoisted
            // above the tab switch) — previously only reachable from the Map
            // tab's compass icon even though the Intel feed also shows one now;
            // the dialog itself is shared state, not tab-specific.

            if (isChatVisible) {
                Surface(modifier = Modifier.fillMaxWidth().height(550.dp).align(Alignment.BottomCenter).imePadding(), color = MaterialTheme.colorScheme.surface, shape = RoundedCornerShape(topStart = 32.dp, topEnd = 32.dp), tonalElevation = 16.dp) {
                    Column(modifier = Modifier.padding(16.dp)) {
                        Row(verticalAlignment = Alignment.CenterVertically) {
                            Icon(Icons.Default.Psychology, null, tint = MaterialTheme.colorScheme.primary)
                            Text(" AI ANALYSIS", fontWeight = FontWeight.Black)
                            Spacer(modifier = Modifier.weight(1f))
                            IconButton(onClick = { isChatVisible = false }) { Icon(Icons.Default.Close, null) }
                        }
                        LazyColumn(state = listState, modifier = Modifier.weight(1f)) {
                            items(messages, key = { it.id ?: it.hashCode() }) { msg -> ChatBubble(msg, viewModel, {}, { _, _ -> }, snackbarHostState, coroutineScope, onOpenBrowser = onOpenBrowser) }
                            if (viewModel.isLoading.value) item { TypingIndicator() }
                        }
                        val isMapChatRecording by viewModel.isRecording
                        val mapChatRecordedFile by viewModel.recordedFile
                        if (isMapChatRecording || mapChatRecordedFile != null) {
                            VoiceRecordingBar(
                                isRecording = isMapChatRecording,
                                duration = viewModel.recordingDuration.value,
                                recordedFile = mapChatRecordedFile,
                                isPlayingBack = viewModel.isPlayingBack.value,
                                onStopRecording = { viewModel.stopRecording() },
                                onDelete = { viewModel.deleteRecording() },
                                onPlay = { viewModel.playRecording() },
                                onSend = { viewModel.sendVoiceMessage() },
                                onTrim = { startMs, endMs -> viewModel.trimRecording(startMs, endMs) }
                            )
                        } else {
                            ChatInputBar(
                                text = chatText,
                                onTextChange = { chatText = it },
                                inputStyle = viewModel.chatInputStyle.value,
                                onSend = {
                                    val contextParts = mutableListOf("Current map focus: $location.")
                                    val prompt = "MAP_CONTEXT:\n${contextParts.joinToString("\n")}\n\nUser question: $chatText"
                                    viewModel.sendMessage(prompt, trendTitle = mapIntelTitle); chatText = ""
                                    focusManager.clearFocus()
                                },
                                onScreenshotClick = {
                                    (mapChatContext as? Activity)?.let { activity ->
                                        coroutineScope.launch {
                                            ScreenshotHelper.captureAndSave(activity)?.let { viewModel.addPendingAttachment(it) }
                                        }
                                    }
                                },
                                onScreenRecordClick = {
                                    val manager = mapChatContext.getSystemService(android.media.projection.MediaProjectionManager::class.java)
                                    mapScreenRecordLauncher.launch(manager.createScreenCaptureIntent())
                                },
                                onCameraClick = { captureMapCameraImage() },
                                onVideoClick = { captureMapVideo() },
                                onFileClick = { mapFilePickerLauncher.launch("*/*") },
                                onVoiceClick = { viewModel.startRecording() },
                                onScribeClick = {
                                    if (isMapChatScribing) viewModel.stopScribe() else viewModel.startScribe()
                                },
                                isScribing = isMapChatScribing,
                                isLoading = false,
                                pendingAttachments = viewModel.pendingAttachments,
                                onRemoveAttachment = { viewModel.removePendingAttachment(it) }
                            )
                        }
                    }
                }
            }

            if (mapViewModel.ambiguousLocations.isNotEmpty()) {
                AmbiguousLocationDialog(
                    locations = mapViewModel.ambiguousLocations,
                    onSelect = { address -> mapViewModel.selectAmbiguousLocation(address) },
                    onDismiss = { mapViewModel.clearAmbiguousLocations() }
                )
            }

            if (showSaveDialog && mapPendingSave != null) {
                SaveIntelDialog(
                    existingGroups = savedIntel.mapNotNull { it.groupName }.distinct(),
                    photoUri = intelPhotoUri,
                    onCapturePhoto = { captureIntelPhoto() },
                    onRemovePhoto = { intelPhotoUri = null },
                    onConfirm = { groupName: String?, photoUri: Uri? ->
                        mapViewModel.saveIntelItem(
                            mapPendingSave!!.type, mapPendingSave!!.label, mapPendingSave!!.latitude, mapPendingSave!!.longitude,
                            dashboardViewModel.bearing.value, mapPendingSave!!.radius, groupName, thumbnailUri = photoUri,
                            polylinePoints = mapPendingSave!!.polylinePoints, unit = mapPendingSave!!.unit
                        )
                        if (mapPendingSave!!.type == "ROAD_LINE") {
                            // Confirming the road doesn't exit the whole tool
                            // -- the outline it's layered on top of may still
                            // be mid-survey.
                            roadDrawMode = false
                            roadPoints = emptyList()
                            webViewInstance?.evaluateJavascript("isDrawingRoad = false; roadPoints = []; roadLayer.clearLayers();", null)
                        } else if (mapPendingSave!!.polylinePoints != null) {
                            measureMode = false
                            measurePoints = emptyList()
                            webViewInstance?.evaluateJavascript("setMeasureMode(false)", null)
                        }
                        mapPendingSave = null
                        intelPhotoUri = null
                        showSaveDialog = false
                    },
                    onDismiss = {
                        showSaveDialog = false
                        intelPhotoUri = null
                    }
                )
            }

            if (showPointPickerDialog && routingStage != null) {
                val pinOptions = remember(mapViewModel.intelLog, savedIntel) {
                    mapViewModel.intelLog.map { Triple(it.latitude, it.longitude, it.label) } +
                        savedIntel.map { Triple(it.latitude, it.longitude, it.label) }
                }
                com.example.mistreal_mini.ui.components.PointPickerDialog(
                    title = if (routingStage == 1) "Pick start point" else "Pick destination",
                    pinOptions = pinOptions,
                    onUseCurrentLocation = { mapViewModel.locationHelper.getCurrentLocation()?.let { it.latitude to it.longitude } },
                    onDismiss = { showPointPickerDialog = false },
                    onPicked = { lat, lon, label ->
                        // Same two-outcome resolution as the map-tap path
                        // (onMarkerPicked) -- either source can resolve
                        // either stage of the same routing session.
                        val start = routeStart
                        if (start == null) {
                            routeStart = Triple(lat, lon, label)
                            routingStage = 2
                        } else {
                            isComputingRoute = true
                            lastComputedRoute = ComputedRoute(start, Triple(lat, lon, label))
                            webViewInstance?.evaluateJavascript(
                                "showRoute(${start.first}, ${start.second}, $lat, $lon)", null
                            )
                            routeStart = null
                            routingStage = 1
                        }
                        showPointPickerDialog = false
                    },
                    travelModes = mapViewModel.travelModes,
                    selectedTravelModeId = selectedTravelMode,
                    onTravelModeSelected = { selectedTravelMode = it }
                )
            }
        }
    }
    } // end MapCard

    if (isFullScreen) {
        androidx.compose.ui.window.Dialog(
            onDismissRequest = { isFullScreen = false },
            properties = androidx.compose.ui.window.DialogProperties(
                usePlatformDefaultWidth = false,
                dismissOnBackPress = true
            )
        ) {
            MapCard()
        }
    } else {
        MapCard()
    }
}

@Composable
fun SaveIntelDialog(
    existingGroups: List<String>,
    // saveIntelItem already accepted a thumbnailUri and already correctly
    // persists it -- this dialog was the missing piece, there was no way
    // to ever produce a real captured photo instead of the best-effort
    // automatic stock-photo lookup saveIntelItem falls back to.
    photoUri: Uri? = null,
    onCapturePhoto: () -> Unit = {},
    onRemovePhoto: () -> Unit = {},
    onConfirm: (groupName: String?, photoUri: Uri?) -> Unit,
    onDismiss: () -> Unit
) {
    var groupName by remember { mutableStateOf("") }
    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text("Save to Intel") },
        text = {
            Column {
                Text("Leave blank to save individually, or name/pick a group.", style = MaterialTheme.typography.labelSmall, color = Color.Gray)
                Spacer(modifier = Modifier.height(8.dp))
                OutlinedTextField(
                    value = groupName,
                    onValueChange = { groupName = it },
                    placeholder = { Text("Group name (optional)") },
                    modifier = Modifier.fillMaxWidth(),
                    singleLine = true,
                    keyboardOptions = KeyboardOptions(imeAction = ImeAction.Done),
                    keyboardActions = KeyboardActions(onDone = { onConfirm(groupName, photoUri) })
                )
                if (existingGroups.isNotEmpty()) {
                    Spacer(modifier = Modifier.height(8.dp))
                    LazyRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        items(existingGroups, key = { it }) { g ->
                            FilterChip(
                                selected = groupName == g,
                                onClick = { groupName = if (groupName == g) "" else g },
                                label = { Text(g, fontSize = 12.sp) }
                            )
                        }
                    }
                }

                Spacer(modifier = Modifier.height(12.dp))
                if (photoUri != null) {
                    Box(contentAlignment = Alignment.TopEnd) {
                        AsyncImage(
                            model = photoUri,
                            contentDescription = "Captured photo",
                            modifier = Modifier.fillMaxWidth().height(140.dp).clip(RoundedCornerShape(10.dp)),
                            contentScale = androidx.compose.ui.layout.ContentScale.Crop
                        )
                        IconButton(onClick = onRemovePhoto, modifier = Modifier.size(28.dp).padding(4.dp)) {
                            Icon(Icons.Default.Close, "Remove photo", tint = Color.White)
                        }
                    }
                } else {
                    OutlinedButton(onClick = onCapturePhoto, modifier = Modifier.fillMaxWidth()) {
                        Icon(Icons.Default.PhotoCamera, null, modifier = Modifier.size(18.dp))
                        Spacer(modifier = Modifier.width(8.dp))
                        Text("Add a Photo (optional)", fontSize = 13.sp)
                    }
                }
            }
        },
        confirmButton = { TextButton(onClick = { onConfirm(groupName, photoUri) }) { Text("Save") } },
        dismissButton = { TextButton(onClick = onDismiss) { Text("Cancel") } }
    )
}

private fun getMapHtml(): String = """
    <!DOCTYPE html>
    <html>
    <head>
        <meta name="viewport" content="width=device-width, initial-scale=1.0, maximum-scale=1.0, user-scalable=no" />
        <link rel="stylesheet" href="https://unpkg.com/leaflet@1.9.4/dist/leaflet.css" />
        <script src="https://unpkg.com/leaflet@1.9.4/dist/leaflet.js"></script>
        <style>
            #map { height: 100vh; width: 100vw; background: #0F172A; }
            .leaflet-container { background: #0F172A !important; }
            .mask-overlay {
                position: absolute; top: 0; left: 0; width: 100%; height: 100%;
                background: rgba(0, 0, 0, 0.6); pointer-events: none; z-index: 1000;
                transition: opacity 0.5s;
            }
            .mask-hole {
                fill: transparent; stroke: cyan; stroke-width: 2;
                filter: drop-shadow(0 0 5px cyan);
            }
            .tactical-tooltip {
                background: rgba(0, 0, 0, 0.8) !important;
                border: 1px solid cyan !important;
                color: cyan !important;
                font-family: 'monospace' !important;
                font-size: 10px !important;
                border-radius: 4px !important;
                box-shadow: 0 0 5px cyan !important;
            }
        </style>
    </head>
    <body>
        <div id="map"></div>
        <div id="mask" class="mask-overlay" style="opacity: 0;">
            <svg width="100%" height="100%" id="maskSvg">
                <defs>
                    <mask id="holeMask">
                        <rect width="100%" height="100%" fill="white"/>
                        <polygon id="holePolygon" points="" fill="black"/>
                    </mask>
                </defs>
                <rect width="100%" height="100%" fill="rgba(0,0,0,0.7)" mask="url(#holeMask)"/>
            </svg>
        </div>
        <script>
            // zoomControl was off with nothing replacing it — no +/- buttons
            // and whole-level-only zoom steps, which is why this never felt
            // like a real map app. zoomSnap/zoomDelta at 0.5 lets pinch-zoom
            // land on half-steps instead of snapping to the nearest whole
            // level, the same smooth-zoom feel Google Maps has.
            var map = L.map('map', { zoomControl: false, attributionControl: false, zoomSnap: 0.5, zoomDelta: 0.5, minZoom: 2, maxZoom: 19 }).setView([0,0], 2);
            L.control.zoom({ position: 'topright' }).addTo(map);
            // Was hitting tile.openstreetmap.org directly as the primary
            // layer — OSM's own Tile Usage Policy requires a real
            // identifying User-Agent and tight caching for exactly this
            // kind of mass-market mobile-app traffic, neither of which a
            // generic WebView Leaflet instance provides, so OSM's abuse
            // detection blocks it with a 418 ("access blocked"). CartoDB's
            // Voyager tiles were swapped in as the fix for that, but
            // confirmed live on a real device: every tile now comes back
            // with a literal "API KEY REQUIRED — carto.com/basemaps/apikey"
            // watermark baked into the image itself (a real HTTP 200, real
            // image bytes — the kind of failure that's invisible to a
            // status-code check and only shows up by actually looking at
            // the rendered tile). CartoDB's free anonymous basemap tier
            // apparently no longer exists. Esri's ArcGIS tile services are
            // the one provider already proven keyless and working in this
            // exact app (the satellite layer right below already uses
            // server.arcgisonline.com with zero issues) — their dark-canvas
            // base map matches this app's tactical dark theme the Voyager
            // style never did anyway.
            var baseLayer = L.tileLayer('https://server.arcgisonline.com/ArcGIS/rest/services/Canvas/World_Dark_Gray_Base/MapServer/tile/{z}/{y}/{x}', {
                attribution: 'Tiles &copy; Esri',
                maxNativeZoom: 16,
                maxZoom: 20
            }).addTo(map);
            var satLayer = L.tileLayer('https://server.arcgisonline.com/ArcGIS/rest/services/World_Imagery/MapServer/tile/{z}/{y}/{x}', {
                attribution: 'Tiles &copy; Esri',
                // Esri's free World_Imagery service doesn't actually have
                // native tiles at every zoom this map allows (up to 19) in
                // most areas — without maxNativeZoom, Leaflet requests tiles
                // that don't exist past the real coverage depth and gets
                // back blank/error tiles, which looks exactly like
                // "satellite view shows nothing." This tells Leaflet to stop
                // requesting past 17 and instead upscale the deepest real
                // tile it has, so there's always imagery to show.
                maxNativeZoom: 17,
                maxZoom: 19
            });
            // Roads/labels reference overlay -- only shown during property
            // measuring (setMeasureMode below), so a traced boundary can be
            // seen relative to nearby roads. Same keyless Esri service
            // family already proven working for base/satellite above.
            var roadsLayer = L.tileLayer('https://server.arcgisonline.com/ArcGIS/rest/services/Reference/World_Transportation/MapServer/tile/{z}/{y}/{x}', {
                attribution: 'Tiles &copy; Esri',
                maxNativeZoom: 19,
                maxZoom: 20
            });
            var pins = L.layerGroup().addTo(map);
            var ghostMarkers = L.layerGroup().addTo(map);
            var discoveryLayer = L.layerGroup().addTo(map);
            var businessLayer = L.layerGroup().addTo(map);
            var disasterLayer = L.layerGroup().addTo(map);
            var jamLayer = L.layerGroup().addTo(map);
            var measureLayer = L.layerGroup().addTo(map);
            var roadLayer = L.layerGroup().addTo(map);
            var shapesLayer = L.layerGroup().addTo(map);
            var blueprintLayer = L.layerGroup().addTo(map);
            var tacticalCircle, focusPlaceMarker, searchMarker, gpsMarker, routeLine;
            var manualSatelliteOn = false;

            // "Mark a property" tool -- tap to add vertices, each new segment
            // gets its own real-world length label (haversine via Leaflet's
            // own map.distance, converted to feet) as live feedback while
            // drawing. measurePoints is mirrored on the Kotlin side via
            // onMeasurePointAdded so Confirm doesn't need an async query back.
            var measureMode = false;
            var measurePoints = [];
            var measureUnit = 'm';
            var measureClosingLine = null;
            // A manually-drawn road/path, layered on top of the same survey
            // session -- its own point list/layer so it's a separate saved
            // row, not geometry merged into the boundary/floor outline.
            var isDrawingRoad = false;
            var roadPoints = [];
            function formatMeasureDistance(meters, unit) {
                if (unit === 'ft') return (meters * 3.28084).toFixed(0) + ' ft';
                if (unit === 'mi') return (meters / 1609.34).toFixed(2) + ' mi';
                if (unit === 'km') return (meters / 1000).toFixed(2) + ' km';
                return meters.toFixed(0) + ' m';
            }
            function setMeasureMode(enabled, unit) {
                measureMode = enabled;
                measureUnit = unit || 'm';
                measurePoints = [];
                measureLayer.clearLayers();
                measureClosingLine = null;
                isDrawingRoad = false;
                roadPoints = [];
                roadLayer.clearLayers();
                // Roads context only while actually surveying -- not
                // permanently added to the main dark-canvas view.
                if (enabled) { roadsLayer.addTo(map); } else { map.removeLayer(roadsLayer); }
            }
            function addRoadPoint(lat, lon) {
                roadPoints.push([lat, lon]);
                L.circleMarker([lat, lon], { radius: 5, color: '#757575', fillColor: '#757575', fillOpacity: 1 }).addTo(roadLayer);
                if (roadPoints.length > 1) {
                    var p1 = roadPoints[roadPoints.length - 2];
                    var p2 = roadPoints[roadPoints.length - 1];
                    var label = formatMeasureDistance(map.distance(p1, p2), measureUnit);
                    L.polyline([p1, p2], { color: '#757575', weight: 4 })
                        .bindTooltip(label, { permanent: true, className: 'tactical-tooltip' })
                        .addTo(roadLayer);
                }
            }
            function addMeasurePoint(lat, lon) {
                measurePoints.push([lat, lon]);
                L.circleMarker([lat, lon], { radius: 5, color: '#FFD600', fillColor: '#FFD600', fillOpacity: 1 }).addTo(measureLayer);
                if (measurePoints.length > 1) {
                    var p1 = measurePoints[measurePoints.length - 2];
                    var p2 = measurePoints[measurePoints.length - 1];
                    var label = formatMeasureDistance(map.distance(p1, p2), measureUnit);
                    L.polyline([p1, p2], { color: '#FFD600', weight: 3 })
                        .bindTooltip(label, { permanent: true, className: 'tactical-tooltip' })
                        .addTo(measureLayer);
                }
                // Dashed preview of the boundary closing back to the start --
                // only once there are enough points for this to read as a
                // boundary rather than just a line. Redrawn each call since
                // it always needs to point at the latest last point.
                if (measureClosingLine) { measureLayer.removeLayer(measureClosingLine); measureClosingLine = null; }
                if (measurePoints.length > 2) {
                    var first = measurePoints[0];
                    var last = measurePoints[measurePoints.length - 1];
                    measureClosingLine = L.polyline([last, first], { color: '#FFD600', weight: 2, dashArray: '6,6', opacity: 0.6 }).addTo(measureLayer);
                }
            }
            // Saved property outlines (SavedIntelEntity.polylineJson) -- an
            // always-on layer, same as businessLayer/disasterLayer, not tied
            // to whichever entry is currently focused.
            function renderSavedShapes(json) {
                shapesLayer.clearLayers();
                try {
                    var shapes = JSON.parse(json);
                    shapes.forEach(function(s) {
                        var latlngs = s.points.map(function(p) { return [p[0], p[1]]; });
                        if (latlngs.length < 2) return;
                        var poly = L.polygon(latlngs, { color: '#FFD600', weight: 3, fillOpacity: 0.08 }).addTo(shapesLayer);
                        poly.bindTooltip(escapeHtml(s.label), { permanent: false });
                        var shapeUnit = s.unit || 'ft';
                        for (var i = 1; i < latlngs.length; i++) {
                            var label = formatMeasureDistance(map.distance(latlngs[i - 1], latlngs[i]), shapeUnit);
                            L.polyline([latlngs[i - 1], latlngs[i]], { color: '#FFD600', weight: 2, opacity: 0.7 })
                                .bindTooltip(label, { permanent: true, className: 'tactical-tooltip' })
                                .addTo(shapesLayer);
                        }
                    });
                } catch (e) {}
            }
            // AI-generated structural blueprints (chat's [AI_BLUEPRINT: ...]
            // GeoJSON) -- fully saved/restored since the feature shipped, but
            // never actually drawn on the map until now.
            function renderBlueprints(jsonArray) {
                blueprintLayer.clearLayers();
                try {
                    var blueprints = JSON.parse(jsonArray);
                    blueprints.forEach(function(geoJsonStr) {
                        try {
                            L.geoJSON(JSON.parse(geoJsonStr), { style: { color: '#00E5FF', weight: 2, fillOpacity: 0.1 } }).addTo(blueprintLayer);
                        } catch (e) {}
                    });
                } catch (e) {}
            }
            // Pick-any-two-markers routing -- when on, a marker's existing
            // "Get Directions" button picks a route start/end instead of
            // always routing from live GPS. One shared handler so every
            // marker-popup button (discovery, business) only needs one
            // onclick target regardless of mode.
            var routeSelectMode = false;
            function setRouteSelectMode(enabled) { routeSelectMode = enabled; }
            function handleMarkerAction(lat, lon, label) {
                if (routeSelectMode) { AndroidMap.onMarkerPicked(lat, lon, label); }
                else { AndroidMap.onRequestRoute(lat, lon); }
            }

            // Explicit, user-controlled satellite toggle — independent of setTargetBox's
            // own satLayer handling (which exists purely for the target-box visual
            // effect and shouldn't be the only way to see satellite imagery).
            function toggleSatellite(enabled) {
                manualSatelliteOn = enabled;
                if (enabled) { if (!map.hasLayer(satLayer)) satLayer.addTo(map); }
                else { if (map.hasLayer(satLayer)) map.removeLayer(satLayer); }
            }

            // Routing via OSRM's free public demo server — no API key needed, but it's
            // a shared rate-limited evaluation instance, not a production SLA. A
            // dedicated OSRM instance or a paid provider (Mapbox/Google Directions) is
            // the right call if real traffic needs this reliably. routeProfile/
            // routeModeIcon are pushed from Kotlin via setRouteProfile() whenever the
            // user picks a travel mode -- routeProfile null (e.g. "flying") means no
            // real road-network routing makes sense, so this always draws a straight
            // great-circle-ish line rather than attempting an OSRM fetch.
            var routeProfile = 'driving';
            var routeModeIcon = '🚗';
            var travelAnimMarker = null;
            function setRouteProfile(profile, icon) {
                routeProfile = profile || null;
                routeModeIcon = icon || '🚗';
            }
            function straightLineRoute(lat1, lon1, lat2, lon2) {
                if (routeLine) map.removeLayer(routeLine);
                var coords = [[lat1, lon1], [lat2, lon2]];
                routeLine = L.polyline(coords, { color: '#00E5FF', weight: 5, opacity: 0.85, dashArray: '8,8' }).addTo(map);
                var distanceMeters = map.distance([lat1, lon1], [lat2, lon2]);
                animateAlongRoute(coords, function() {
                    map.fitBounds(routeLine.getBounds(), { padding: [40, 40] });
                    AndroidMap.onRouteComputed(0, distanceMeters);
                });
            }
            function showRoute(lat1, lon1, lat2, lon2) {
                if (!routeProfile) { straightLineRoute(lat1, lon1, lat2, lon2); return; }
                var url = 'https://router.project-osrm.org/route/v1/' + routeProfile + '/' + lon1 + ',' + lat1 + ';' + lon2 + ',' + lat2 + '?overview=full&geometries=geojson';
                fetch(url).then(function(r) { return r.json(); }).then(function(data) {
                    if (!data.routes || data.routes.length === 0) { straightLineRoute(lat1, lon1, lat2, lon2); return; }
                    if (routeLine) map.removeLayer(routeLine);
                    var coords = data.routes[0].geometry.coordinates.map(function(c) { return [c[1], c[0]]; });
                    routeLine = L.polyline(coords, { color: '#00E5FF', weight: 5, opacity: 0.85 }).addTo(map);
                    animateAlongRoute(coords, function() {
                        map.fitBounds(routeLine.getBounds(), { padding: [40, 40] });
                        AndroidMap.onRouteComputed(data.routes[0].duration, data.routes[0].distance);
                    });
                // Non-driving profiles are commonly unavailable on OSRM's public
                // demo server -- degrade to a straight line instead of failing
                // outright.
                }).catch(function(e) { straightLineRoute(lat1, lon1, lat2, lon2); });
            }
            function animateAlongRoute(coords, onDone) {
                if (travelAnimMarker) { map.removeLayer(travelAnimMarker); travelAnimMarker = null; }
                if (!coords || coords.length < 2) { onDone(); return; }
                var icon = L.divIcon({
                    html: '<div style="font-size:22px;">' + routeModeIcon + '</div>',
                    className: '', iconSize: [28, 28], iconAnchor: [14, 14]
                });
                travelAnimMarker = L.marker(coords[0], { icon: icon }).addTo(map);
                var durationMs = 1500;
                var startTime = null;
                function step(timestamp) {
                    if (!startTime) startTime = timestamp;
                    var t = Math.min(1, (timestamp - startTime) / durationMs);
                    var idx = Math.min(coords.length - 1, Math.floor(t * (coords.length - 1)));
                    if (travelAnimMarker) travelAnimMarker.setLatLng(coords[idx]);
                    if (t < 1) {
                        requestAnimationFrame(step);
                    } else {
                        if (travelAnimMarker) { map.removeLayer(travelAnimMarker); travelAnimMarker = null; }
                        onDone();
                    }
                }
                requestAnimationFrame(step);
            }

            function clearRoute() {
                if (routeLine) { map.removeLayer(routeLine); routeLine = null; }
            }

            function teleportTo(lat, lon, zoom) {
                map.setView([lat, lon], zoom, { animate: true, duration: 1.5 });
            }

            function showGhostMarkers(json) {
                ghostMarkers.clearLayers();
                var points = JSON.parse(json);
                points.forEach(function(p) {
                    var m = L.marker([p.lat, p.lon], { opacity: 0.6 }).addTo(ghostMarkers);
                    m.on('click', function() { AndroidMap.onGhostMarkerSelected(p.lat, p.lon, p.label); });
                });
            }

            function setTargetBox(jsonPoints) {
                var points = JSON.parse(jsonPoints);
                var mask = document.getElementById('mask');
                if (points.length < 3) {
                    mask.style.opacity = "0";
                    if (!manualSatelliteOn && map.hasLayer(satLayer)) map.removeLayer(satLayer);
                    return;
                }
                
                if(!map.hasLayer(satLayer)) satLayer.addTo(map);
                mask.style.opacity = "1";
                
                var svgPoints = points.map(function(p) {
                    var pixel = map.latLngToContainerPoint([p.lat, p.lon]);
                    return pixel.x + "," + pixel.y;
                }).join(" ");
                
                document.getElementById('holePolygon').setAttribute("points", svgPoints);
            }

            map.on('move', function() {
                var poly = document.getElementById('holePolygon');
                if (poly.getAttribute("points")) {
                   // Redraw logic for mask if needed
                }
            });

            function updateSearchMarker(lat, lon, label) {
                if(searchMarker) map.removeLayer(searchMarker);
                searchMarker = L.marker([lat, lon]).addTo(map);
                if (label && label.trim().length > 0) {
                    searchMarker.bindPopup("<b>" + label + "</b>").openPopup();
                }
                ghostMarkers.clearLayers();
            }
            function addTacticalPin(lat, lon, label) {
                L.marker([lat, lon]).addTo(pins).bindPopup(label);
            }
            function setCircle(lat, lon, radius) {
                if(tacticalCircle) map.removeLayer(tacticalCircle);
                tacticalCircle = L.circle([lat, lon], { radius: radius, color: 'cyan', fillOpacity: 0.2 }).addTo(map);
                // L.circle has no built-in drag support (unlike L.marker) --
                // this tracks it manually: disable the map's own pan while
                // dragging the circle itself, follow the pointer, then
                // report the final center back to Kotlin once on release
                // (not on every move, to avoid flooding the JS bridge).
                tacticalCircle.on('mousedown', function() {
                    map.dragging.disable();
                    function onMove(moveEvent) {
                        tacticalCircle.setLatLng(moveEvent.latlng);
                    }
                    function onUp(upEvent) {
                        map.dragging.enable();
                        map.off('mousemove', onMove);
                        map.off('mouseup', onUp);
                        AndroidMap.onCircleDragged(upEvent.latlng.lat, upEvent.latlng.lng);
                    }
                    map.on('mousemove', onMove);
                    map.on('mouseup', onUp);
                });
            }
            function showFocusPlaceMarker(lat, lon, label) {
                if(focusPlaceMarker) map.removeLayer(focusPlaceMarker);
                focusPlaceMarker = L.marker([lat, lon]).addTo(map);
                if (label && label.trim().length > 0) {
                    focusPlaceMarker.bindPopup("<b>" + label + "</b>").openPopup();
                }
            }
            function updateGpsLocation(lat, lon, center) {
                if(gpsMarker) map.removeLayer(gpsMarker);
                gpsMarker = L.circleMarker([lat, lon], { radius: 8, color: 'green', weight: 3, fillOpacity: 0.8 }).addTo(map);
            }
            function clearGpsLocation() {
                if(gpsMarker) { map.removeLayer(gpsMarker); gpsMarker = null; }
            }
            function reportMapCenter() {
                var center = map.getCenter();
                AndroidMap.onMapCenterReported(center.lat, center.lng);
            }
            map.on('click', function(e) {
                if (measureMode && isDrawingRoad) {
                    addRoadPoint(e.latlng.lat, e.latlng.lng);
                    AndroidMap.onRoadPointAdded(e.latlng.lat, e.latlng.lng);
                } else if (measureMode) {
                    addMeasurePoint(e.latlng.lat, e.latlng.lng);
                    AndroidMap.onMeasurePointAdded(e.latlng.lat, e.latlng.lng);
                } else {
                    AndroidMap.onMapClick(e.latlng.lat, e.latlng.lng);
                }
            });
            map.on('contextmenu', function(e) {
                AndroidMap.onMapLongClick(e.latlng.lat, e.latlng.lng);
            });
            function renderDiscovery(json, cLat, cLon) {
                discoveryLayer.clearLayers();
                try {
                    var results = JSON.parse(json);
                    results.forEach(function(r) {
                        var marker = L.marker([r.latitude, r.longitude]).addTo(discoveryLayer);
                        // Was raw r.name/r.category injected straight into HTML --
                        // any real place name containing &, <, or > (e.g. "AT&T",
                        // "Fish & Chips") rendered broken/cut-off text. escapeHtml
                        // already existed and was already used correctly in
                        // renderBusinessPins right below this function, just never
                        // applied here.
                        marker.bindTooltip(escapeHtml(r.name), { permanent: true, direction: 'top', className: 'tactical-tooltip' });
                        var safeActionLabel = (r.name || "").replace(/'/g, "\\'");
                        var popupContent = "<div style='min-width:140px;'><b>" + escapeHtml(r.name) + "</b><br><small>" + escapeHtml(r.category.toUpperCase()) + "</small>" +
                            "<br><br><button style='background:#00E5FF;color:#000;border:none;padding:5px 10px;border-radius:6px;font-weight:bold;cursor:pointer;width:100%;' onclick=\"handleMarkerAction(" + r.latitude + "," + r.longitude + ",'" + safeActionLabel + "')\">Get Directions</button></div>";
                        marker.bindPopup(popupContent);
                    });
                } catch(e) { console.error("Discovery Parse Error:", e); }
            }
            function escapeHtml(s) {
                return String(s == null ? "" : s).replace(/[&<>"']/g, function(c) {
                    return { "&": "&amp;", "<": "&lt;", ">": "&gt;", '"': "&quot;", "'": "&#39;" }[c];
                });
            }
            // Registered Mistreal businesses, separate from generic
            // discoveryLayer pins — distinct icon/color so a real business
            // doesn't look like a generic OSM place, with enough detail
            // (description/address) in the popup for the AI to explain it.
            function renderBusinessPins(json) {
                businessLayer.clearLayers();
                try {
                    var results = JSON.parse(json);
                    results.forEach(function(r) {
                        var icon = L.divIcon({
                            html: '<div style="background:#FFB300;border:2px solid #fff;border-radius:50%;width:26px;height:26px;display:flex;align-items:center;justify-content:center;font-size:14px;box-shadow:0 1px 4px rgba(0,0,0,0.4);">🏪</div>',
                            className: '', iconSize: [26, 26], iconAnchor: [13, 13]
                        });
                        var marker = L.marker([r.latitude, r.longitude], { icon: icon }).addTo(businessLayer);
                        var desc = r.description ? escapeHtml(r.description) : "";
                        var addr = r.address ? escapeHtml(r.address) : "";
                        var safeActionLabel = (r.name || "").replace(/'/g, "\\'");
                        var safeBizId = (r.businessId || "").replace(/'/g, "\\'");
                        var safeOwnerId = (r.ownerDeviceId || "").replace(/'/g, "\\'");
                        var safeOwnerName = (r.ownerName || "").replace(/'/g, "\\'");
                        var safeOwnerPhoto = (r.ownerPhotoUrl || "").replace(/'/g, "\\'");
                        var popupContent = "<div style='min-width:160px;'><b>" + escapeHtml(r.name) + "</b><br><small>" + escapeHtml((r.category || "").toUpperCase()) + "</small>" +
                            (desc ? "<br><br>" + desc : "") + (addr ? "<br><small>" + addr + "</small>" : "") +
                            "<br><br><button style='background:#FFB300;color:#000;border:none;padding:5px 10px;border-radius:6px;font-weight:bold;cursor:pointer;width:100%;' onclick=\"handleMarkerAction(" + r.latitude + "," + r.longitude + ",'" + safeActionLabel + "')\">Get Directions</button>" +
                            "<br><button style='background:#444;color:#fff;border:none;padding:5px 10px;border-radius:6px;font-weight:bold;cursor:pointer;width:100%;margin-top:4px;' onclick=\"AndroidMap.onOpenBusinessProfile('" + safeBizId + "','" + safeOwnerId + "','" + safeOwnerName + "','" + safeOwnerPhoto + "')\">Open Profile</button></div>";
                        marker.bindPopup(popupContent);
                    });
                } catch(e) { console.error("Business Pin Parse Error:", e); }
            }
            // USGS earthquakes + GDACS hazards -- real data that was already
            // fetched server-side, previously only ever shown in the
            // separate small feed-card mini-maps, never on this main map.
            // Severity colors match DisasterAlertCard's own getDisasterMapHtml
            // exactly, so a hazard marker looks the same everywhere in the app.
            function renderDisasters(json) {
                disasterLayer.clearLayers();
                try {
                    var results = JSON.parse(json);
                    results.forEach(function(r) {
                        var sev = (r.severity || "").toLowerCase();
                        var color = (sev === "severe" || sev === "critical" || sev === "high") ? "#D32F2F"
                            : (sev === "moderate" || sev === "medium") ? "#F57C00" : "#FBC02D";
                        var icon = L.divIcon({
                            html: '<div style="background:' + color + ';border:2px solid #fff;border-radius:50%;width:26px;height:26px;display:flex;align-items:center;justify-content:center;font-size:14px;box-shadow:0 1px 4px rgba(0,0,0,0.5);">⚠️</div>',
                            className: '', iconSize: [26, 26], iconAnchor: [13, 13]
                        });
                        var marker = L.marker([r.latitude, r.longitude], { icon: icon }).addTo(disasterLayer);
                        var detail = "";
                        if (r.magnitude != null) detail += "M" + r.magnitude + " ";
                        if (r.depthKm != null) detail += "· " + r.depthKm + "km depth";
                        var safeUrl = (r.url || "").replace(/'/g, "%27");
                        var popupContent = "<div style='min-width:160px;'><b>" + escapeHtml(r.title) + "</b><br><small>" + escapeHtml((r.severity || "").toUpperCase()) + "</small>" +
                            (detail ? "<br><small>" + escapeHtml(detail) + "</small>" : "") +
                            (safeUrl ? "<br><br><button style='background:" + color + ";color:#fff;border:none;padding:5px 10px;border-radius:6px;font-weight:bold;cursor:pointer;width:100%;' onclick=\"AndroidMap.onViewDisasterSource('" + safeUrl + "')\">View Official Source</button>" : "") +
                            "</div>";
                        marker.bindPopup(popupContent);
                    });
                } catch(e) { console.error("Disaster Marker Parse Error:", e); }
            }

            function renderJams(json) {
                jamLayer.clearLayers();
                try {
                    var results = JSON.parse(json);
                    results.forEach(function(r) {
                        var icon = L.divIcon({
                            html: '<div style="background:#FBC02D;border:2px solid #fff;border-radius:50%;width:24px;height:24px;display:flex;align-items:center;justify-content:center;font-size:13px;box-shadow:0 1px 4px rgba(0,0,0,0.5);">🚦</div>',
                            className: '', iconSize: [24, 24], iconAnchor: [12, 12]
                        });
                        var marker = L.marker([r.latitude, r.longitude], { icon: icon }).addTo(jamLayer);
                        var count = r.reportCount || 0;
                        var popupContent = "<div style='min-width:140px;'><b>Traffic reported</b><br><small>" + count + " driver" + (count === 1 ? "" : "s") + " confirmed</small></div>";
                        marker.bindPopup(popupContent);
                    });
                } catch(e) { console.error("Jam Marker Parse Error:", e); }
            }
        </script>
    </body>
    </html>
""".trimIndent()
