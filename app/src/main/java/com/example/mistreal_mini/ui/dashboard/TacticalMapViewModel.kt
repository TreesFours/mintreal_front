package com.example.mistreal_mini.ui.dashboard

import android.content.Context
import android.location.Address
import android.location.Geocoder
import android.location.Location
import android.net.Uri
import androidx.compose.runtime.State
import androidx.compose.runtime.mutableStateListOf
import androidx.compose.runtime.mutableStateMapOf
import androidx.compose.runtime.mutableStateOf
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.example.mistreal_mini.data.Resource
import com.example.mistreal_mini.data.local.PreferenceManager
import com.example.mistreal_mini.data.local.dao.LocationHistoryDao
import com.example.mistreal_mini.data.local.dao.NavigationHistoryDao
import com.example.mistreal_mini.data.local.dao.SavedIntelDao
import com.example.mistreal_mini.data.local.entity.LocationHistoryEntity
import com.example.mistreal_mini.data.local.entity.NavigationHistoryEntity
import com.example.mistreal_mini.data.local.entity.SavedIntelEntity
import com.example.mistreal_mini.data.model.DiscoveryResult
import com.example.mistreal_mini.data.api.RemoteBusiness
import com.example.mistreal_mini.data.repository.AuthRepository
import com.example.mistreal_mini.data.repository.BusinessRepository
import com.example.mistreal_mini.data.repository.CloudStorageRepository
import com.example.mistreal_mini.data.repository.InfoRepository
import com.example.mistreal_mini.data.repository.TacticalRepository
import com.example.mistreal_mini.monitor.ResourceMonitor
import com.example.mistreal_mini.util.DeviceIdProvider
import com.example.mistreal_mini.util.LocationHelper
import com.google.gson.Gson
import com.google.gson.reflect.TypeToken
import dagger.hilt.android.lifecycle.HiltViewModel
import dagger.hilt.android.qualifiers.ApplicationContext
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.flatMapLatest
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import timber.log.Timber
import java.io.File
import java.io.FileOutputStream
import javax.inject.Inject

@HiltViewModel
class TacticalMapViewModel @Inject constructor(
    @ApplicationContext private val context: Context,
    private val infoRepository: InfoRepository,
    private val businessRepository: BusinessRepository,
    private val authRepository: AuthRepository,
    private val tacticalRepository: TacticalRepository,
    val locationHelper: LocationHelper,
    val resourceMonitor: ResourceMonitor,
    private val locationHistoryDao: LocationHistoryDao,
    private val savedIntelDao: SavedIntelDao,
    private val navigationHistoryDao: NavigationHistoryDao,
    private val preferenceManager: PreferenceManager,
    private val deviceIdProvider: DeviceIdProvider,
    private val cloudStorageRepository: CloudStorageRepository
) : ViewModel() {

    private val _mapLocation = mutableStateOf<String?>(null)
    val mapLocation: State<String?> = _mapLocation

    private val _mapFocusCoords = mutableStateOf<Pair<Double, Double>?>(null)
    val mapFocusCoords: State<Pair<Double, Double>?> = _mapFocusCoords

    private val _ambiguousLocations = mutableStateListOf<Address>()
    val ambiguousLocations: List<Address> = _ambiguousLocations

    private val _isMapLoading = mutableStateOf(false)
    val isMapLoading: State<Boolean> = _isMapLoading

    private val _discoveryResults = mutableStateListOf<DiscoveryResult>()
    val discoveryResults: List<DiscoveryResult> = _discoveryResults

    // Registered Mistreal businesses near the scan point — previously the
    // map only ever rendered generic OSM/Overpass discovery pins
    // (fetchDiscoveryData below), with zero awareness of this app's own
    // business directory, so a business the owner registered in-app simply
    // never appeared on this map no matter what. Rendered as a separate,
    // distinctly-styled pin layer (see InteractiveMapView's
    // renderBusinessPins) with enough detail (description/address) for the
    // AI to actually explain what's there, not just a name.
    private val _registeredBusinesses = mutableStateListOf<RemoteBusiness>()
    val registeredBusinesses: List<RemoteBusiness> = _registeredBusinesses

    private val _discoveryError = mutableStateOf<String?>(null)
    val discoveryError: State<String?> = _discoveryError

    // location+tag -> that scan's own results, so the Intel tab can show
    // "this pin found these businesses for this tag" instead of one global
    // merged list. Keyed by "$originLabel::$category". _discoveryResults /
    // _registeredBusinesses above are left untouched -- they're still what
    // the map itself renders (every scanned location overlaid together is
    // fine there); this is purely an organizational view over the same data.
    private val _scanGroups = mutableStateMapOf<String, ScanResultGroup>()
    val scanGroups: List<ScanResultGroup> get() = _scanGroups.values.toList()

    fun clearDiscoveryError() {
        _discoveryError.value = null
    }

    // USGS earthquakes + GDACS hazards -- real data, already fetched
    // server-side, just never wired onto the main tactical map before (only
    // ever shown in the separate, small feed-card mini-maps). Fetched once
    // on map-ready, not tied to a scan category like discoveryResults above.
    private val _disasterMarkers = mutableStateListOf<com.example.mistreal_mini.data.api.DisasterMarker>()
    val disasterMarkers: List<com.example.mistreal_mini.data.api.DisasterMarker> = _disasterMarkers

    fun fetchActiveDisasters() {
        viewModelScope.launch {
            val result = infoRepository.getActiveDisasters()
            if (result is Resource.Success) {
                _disasterMarkers.clear()
                _disasterMarkers.addAll(result.data.orEmpty())
            }
        }
    }

    // Anonymous crowd-sourced "it's jammed here" signal -- the backend only
    // returns an aggregate once 2+ distinct devices report the same cell,
    // with device identity stripped. Mirrors the disaster-marker pipeline.
    private val _jamMarkers = mutableStateListOf<com.example.mistreal_mini.data.api.JamMarker>()
    val jamMarkers: List<com.example.mistreal_mini.data.api.JamMarker> = _jamMarkers

    fun fetchActiveJams() {
        viewModelScope.launch {
            val result = infoRepository.getActiveJams()
            if (result is Resource.Success) {
                _jamMarkers.clear()
                _jamMarkers.addAll(result.data.orEmpty())
            }
        }
    }

    // Backend-served so the picker renders whatever the catalog lists
    // without an app update; a sensible client-side default in case the
    // fetch fails, so the mode picker is never empty.
    private val _travelModes = mutableStateListOf(
        com.example.mistreal_mini.data.api.TravelModeDefinition("driving", "Drive", "driving", "DirectionsCar"),
        com.example.mistreal_mini.data.api.TravelModeDefinition("walking", "Walk", "foot", "DirectionsWalk"),
        com.example.mistreal_mini.data.api.TravelModeDefinition("flying", "Fly", null, "Flight")
    )
    val travelModes: List<com.example.mistreal_mini.data.api.TravelModeDefinition> = _travelModes

    fun fetchTravelModes() {
        viewModelScope.launch {
            val result = infoRepository.getAppConfig()
            if (result is Resource.Success) {
                val modes = result.data?.travelModes
                if (!modes.isNullOrEmpty()) {
                    _travelModes.clear()
                    _travelModes.addAll(modes)
                }
            }
        }
    }

    fun reportJam(lat: Double, lon: Double) {
        viewModelScope.launch {
            infoRepository.reportJam(deviceIdProvider.deviceId, lat, lon)
        }
    }

    // SCAN-tab results (restaurant/cafe/etc.) come from Geoapify/OSM data,
    // which never carries a photo — a real image needs its own lookup via
    // the same Google Places/Pexels pipeline already used for saved intel
    // entries. Loaded lazily per result (as each row actually composes),
    // not all 25 at once up front, and cached here so re-scrolling a row
    // back into view never re-fires the network call.
    private val _discoveryPhotos = mutableStateMapOf<String, String?>()
    val discoveryPhotos: Map<String, String?> = _discoveryPhotos

    fun loadDiscoveryPhoto(result: DiscoveryResult) {
        val key = "${result.name}_${result.latitude}_${result.longitude}"
        if (_discoveryPhotos.containsKey(key)) return
        _discoveryPhotos[key] = null
        viewModelScope.launch {
            val photoUrl = try {
                infoRepository.getLocationPhoto(result.name, result.latitude, result.longitude)
            } catch (e: Exception) {
                null
            }
            if (photoUrl != null) _discoveryPhotos[key] = photoUrl
        }
    }

    val intelLog = tacticalRepository.intelLog
    val tacticalCircle = tacticalRepository.tacticalCircle
    val tacticalPolygon = tacticalRepository.tacticalPolygon
    val aiBlueprints = tacticalRepository.aiBlueprints
    val selectedPins = tacticalRepository.selectedPins
    val focusPlaceLabel = tacticalRepository.focusPlaceLabel
    val searchMarker = tacticalRepository.searchMarker
    val targetPoints = tacticalRepository.targetPoints

    private val _teleportRequest = mutableStateOf<Triple<Double, Double, Int>?>(null)
    val teleportRequest: State<Triple<Double, Double, Int>?> = _teleportRequest

    private val _ghostMarkersRequest = mutableStateOf<String?>(null)
    val ghostMarkersRequest: State<String?> = _ghostMarkersRequest

    private val _isSniperModeActive = mutableStateOf(false)
    val isSniperModeActive: State<Boolean> = _isSniperModeActive

    private val _suggestedCircleRadius = mutableStateOf(500.0)

    private val userId: String
        get() = authRepository.currentUser?.uid ?: "anonymous"

    @OptIn(kotlinx.coroutines.ExperimentalCoroutinesApi::class)
    val locationHistory = authRepository.userState
        .flatMapLatest { user ->
            locationHistoryDao.getLocationHistory(user?.uid ?: "anonymous")
        }
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), emptyList())

    @OptIn(kotlinx.coroutines.ExperimentalCoroutinesApi::class)
    val savedIntel = authRepository.userState
        .flatMapLatest { user ->
            savedIntelDao.getAll(user?.uid ?: "anonymous")
        }
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), emptyList())

    @OptIn(kotlinx.coroutines.ExperimentalCoroutinesApi::class)
    val navigationHistory = authRepository.userState
        .flatMapLatest { user ->
            navigationHistoryDao.getAll(user?.uid ?: "anonymous")
        }
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), emptyList())

    val mapMeasureUnit = preferenceManager.mapMeasureUnit
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), "m")

    val surveyUnit = preferenceManager.surveyUnit
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), "m")

    val architectureUnit = preferenceManager.architectureUnit
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), "m")

    suspend fun searchCity(cityName: String): CitySearchResult = withContext(Dispatchers.IO) {
        _isMapLoading.value = true
        _ambiguousLocations.clear()

        val geocoder = Geocoder(context)

        val addresses = try {
            val global = geocoder.getFromLocationName(cityName, 10)
            if (!global.isNullOrEmpty()) {
                global
            } else {
                val currentGps = locationHelper.getCurrentLocation()
                if (currentGps != null) {
                    geocoder.getFromLocationName(cityName, 10,
                        currentGps.latitude - 2.0, currentGps.longitude - 2.0,
                        currentGps.latitude + 2.0, currentGps.longitude + 2.0)
                } else null
            }
        } catch (e: Exception) {
            Timber.e("Geocoding failed for $cityName: ${e.message}")
            null
        }

        val result = if (addresses != null && addresses.size > 1) {
            _ambiguousLocations.addAll(addresses)
            val ghosts = addresses.map { addr ->
                val city = addr.locality ?: addr.adminArea ?: "Unknown"
                mapOf("lat" to addr.latitude, "lon" to addr.longitude, "label" to city)
            }
            _ghostMarkersRequest.value = Gson().toJson(ghosts)
            CitySearchResult.Ambiguous
        } else if (addresses != null && addresses.isNotEmpty()) {
            val addr = addresses[0]
            val city = addr.locality ?: addr.adminArea ?: "Unknown"
            val country = addr.countryName ?: ""
            val fullLabel = "${city.uppercase()}, $country"

            _mapLocation.value = fullLabel
            _mapFocusCoords.value = addr.latitude to addr.longitude
            _discoveryResults.clear()
            _registeredBusinesses.clear()
            clearTacticalCircle()
            
            // Precision Zoom Logic
            val zoom = if (addr.thoroughfare != null || addr.featureName != null) 17 else if (addr.locality != null) 14 else 10
            _teleportRequest.value = Triple(addr.latitude, addr.longitude, zoom)

            val isPrecise = addr.subLocality != null || addr.thoroughfare != null || addr.featureName != null || addr.subAdminArea != null
            _suggestedCircleRadius.value = if (isPrecise) 500.0 else 5000.0

            val entry = IntelLogEntry(fullLabel, addr.latitude, addr.longitude, "SEARCH", System.currentTimeMillis())
            tacticalRepository.setSearchMarker(entry)
            addToIntelLog(entry)
            
            // Persist location history entry so the "YOU" tab displays past deployments
            viewModelScope.launch {
                locationHistoryDao.insertLocation(
                    LocationHistoryEntity(
                        userId = userId,
                        cityName = fullLabel,
                        latitude = addr.latitude,
                        longitude = addr.longitude,
                        timestamp = System.currentTimeMillis()
                    )
                )
            }
            CitySearchResult.Success
        } else {
            Timber.w("🔍 No location found for query: $cityName")
            CitySearchResult.NotFound
        }
        _isMapLoading.value = false
        return@withContext result
    }

    fun deleteLocationHistoryEntry(id: Long) {
        viewModelScope.launch { locationHistoryDao.deleteLocation(id) }
    }

    fun clearLocationHistory() {
        viewModelScope.launch { locationHistoryDao.nukeHistory(userId) }
    }

    fun focusOnHistoryEntry(entry: LocationHistoryEntity) {
        _mapLocation.value = entry.cityName.uppercase()
        _mapFocusCoords.value = entry.latitude to entry.longitude
        _suggestedCircleRadius.value = 500.0
        addToIntelLog(IntelLogEntry(entry.cityName.uppercase(), entry.latitude, entry.longitude, "SEARCH", System.currentTimeMillis()))
    }

    fun deleteNavigationHistoryEntry(id: Long) {
        viewModelScope.launch { navigationHistoryDao.deleteById(id) }
    }

    fun focusOnNavigationHistoryEntry(entry: NavigationHistoryEntity) {
        viewPlace(entry.destLat, entry.destLon, entry.destLabel)
    }

    fun saveIntelItem(
        type: String, label: String, lat: Double, lon: Double, bearing: Float, radius: Double? = null,
        groupName: String? = null, thumbnailUri: Uri? = null,
        polylinePoints: List<Pair<Double, Double>>? = null, unit: String? = null
    ) {
        viewModelScope.launch {
            val resultsJson = if (_discoveryResults.isNotEmpty()) Gson().toJson(_discoveryResults) else null
            val blueprintJson = if (aiBlueprints.isNotEmpty()) Gson().toJson(aiBlueprints) else null
            // Finally gives these fields a real producer -- they existed on
            // SavedIntelEntity since it was added but nothing ever wrote to
            // them before the property-measuring tool.
            val polylineJson = polylinePoints?.let { points ->
                Gson().toJson(points.map { mapOf("lat" to it.first, "lon" to it.second) })
            }
            
            var permanentPath: String? = null
            thumbnailUri?.let { uri ->
                try {
                    val inputStream = context.contentResolver.openInputStream(uri)
                    val fileName = "intel_thumb_${System.currentTimeMillis()}.png"
                    val file = File(context.filesDir, fileName)
                    inputStream?.use { input ->
                        FileOutputStream(file).use { output ->
                            input.copyTo(output)
                        }
                    }
                    permanentPath = file.absolutePath
                } catch (e: Exception) {
                    Timber.e(e, "Failed to persist thumbnail")
                }
            }

            // No explicit screenshot was given (the normal case, since the one
            // call site never passes thumbnailUri) — fetch a representative
            // photo for the location instead. Already a stable public URL
            // (CDN or our own Firebase-hosted copy), so it's stored as-is;
            // AsyncImage displays a remote URL the same as a local path.
            if (permanentPath == null) {
                permanentPath = infoRepository.getLocationPhoto(label, lat, lon)
            }

            savedIntelDao.insert(
                SavedIntelEntity(
                    userId = userId,
                    groupName = groupName?.takeIf { it.isNotBlank() },
                    type = type,
                    label = label,
                    latitude = lat,
                    longitude = lon,
                    radius = radius,
                    bearing = bearing,
                    discoveryResultsJson = resultsJson,
                    blueprintJson = blueprintJson,
                    polylineJson = polylineJson,
                    unit = unit,
                    thumbnailPath = permanentPath
                )
            )
        }
    }

    /**
     * A completed or cancelled navigation session -- distinct from
     * saveIntelItem (user-curated pins/shapes). breadcrumbs is the raw
     * (lat, lon, timestampMillis) trail collected during tracking.
     */
    fun saveNavigationHistory(
        start: Triple<Double, Double, String>,
        dest: Triple<Double, Double, String>,
        distanceMeters: Double,
        startedAt: Long,
        endedAt: Long,
        breadcrumbs: List<Triple<Double, Double, Long>>,
        outcome: String
    ) {
        viewModelScope.launch {
            val pathJson = if (breadcrumbs.isNotEmpty()) {
                Gson().toJson(breadcrumbs.map { mapOf("lat" to it.first, "lon" to it.second, "timestamp" to it.third) })
            } else null
            navigationHistoryDao.insert(
                NavigationHistoryEntity(
                    userId = userId,
                    startLat = start.first, startLon = start.second, startLabel = start.third,
                    destLat = dest.first, destLon = dest.second, destLabel = dest.third,
                    startedAt = startedAt,
                    endedAt = endedAt,
                    durationSeconds = (endedAt - startedAt) / 1000,
                    distanceMeters = distanceMeters,
                    pathJson = pathJson,
                    outcome = outcome
                )
            )
            // Personal-cloud backup, sync-as-you-go -- deliberately NOT
            // routed through the media pipeline's Firebase fallback (see
            // cloudStorageRoutes.ts's backup-json comment); if there's no
            // active personal-cloud account this just errors out silently,
            // which is correct for a toggle whose whole point is "without
            // populating backend DB."
            if (preferenceManager.isByokCloudBackupEnabled.first()) {
                val trips = navigationHistoryDao.getAll(userId).first()
                cloudStorageRepository.backupJson("/mistreal-backup/navigation_history.json", trips)
            }
        }
    }

    fun deleteSavedIntel(id: Long) {
        viewModelScope.launch { savedIntelDao.deleteById(id) }
    }

    fun deleteSavedGroup(groupName: String) {
        viewModelScope.launch { savedIntelDao.deleteGroup(groupName) }
    }

    fun focusOnSavedIntel(entity: SavedIntelEntity) {
        _mapLocation.value = entity.label
        _mapFocusCoords.value = entity.latitude to entity.longitude
        _suggestedCircleRadius.value = entity.radius ?: 500.0
        if (entity.type == "CIRCLE" && entity.radius != null) {
            setTacticalCircle(entity.latitude, entity.longitude, entity.radius)
        }
        entity.discoveryResultsJson?.let { json ->
            try {
                val type = object : TypeToken<List<DiscoveryResult>>() {}.type
                val results = Gson().fromJson<List<DiscoveryResult>>(json, type)
                _discoveryResults.clear()
                _discoveryResults.addAll(results)
            } catch (e: Exception) {
                Timber.e("Failed to restore saved discovery results: ${e.message}")
            }
        }
        tacticalRepository.clearTacticalCircle() // Clear before restoring
        entity.blueprintJson?.let { json ->
            try {
                val type = object : TypeToken<List<String>>() {}.type
                val blueprints = Gson().fromJson<List<String>>(json, type)
                blueprints.forEach { tacticalRepository.addAiBlueprint(it) }
            } catch (e: Exception) {
                Timber.e("Failed to restore saved blueprint results: ${e.message}")
            }
        }
    }

    fun removeIntelItem(entry: IntelLogEntry) {
        tacticalRepository.removeIntelItem(entry)
    }

    // Search from the drawn tactical circle — its own center/radius, not
    // _mapFocusCoords, which can diverge from it (e.g. a circle averaged
    // from several selected pins never updates _mapFocusCoords). This is
    // what makes the scan actually reflect "what's being checked."
    private fun resolveScanOrigin(): Pair<Double, Double>? {
        val circle = tacticalCircle.value
        return circle?.let { it.latitude to it.longitude } ?: _mapFocusCoords.value
    }

    /** Human label for whatever location a scan right now would center on, or null if nothing's focused yet. */
    fun currentScanOriginLabel(): String? {
        val coords = resolveScanOrigin() ?: return null
        return _mapLocation.value ?: "Pin (%.4f, %.4f)".format(coords.first, coords.second)
    }

    fun fetchDiscoveryData(category: String) {
        val coords = resolveScanOrigin()
        if (coords == null) {
            // Was a silent no-op — tapping a SCAN chip (restaurant/cafe/etc.)
            // before ever focusing the map on a location did nothing at all,
            // with no feedback, which reads exactly like "the tag isn't
            // clicking right."
            _discoveryError.value = "Tap a location on the map first, then pick a category to scan around it."
            return
        }
        val originLabel = _mapLocation.value ?: "Pin (%.4f, %.4f)".format(coords.first, coords.second)
        val groupKey = "$originLabel::$category"
        val circle = tacticalCircle.value
        val radius = circle?.radius ?: 2000.0
        _isMapLoading.value = true
        _discoveryError.value = null
        // Independent of the Overpass discovery call below — a failure in
        // one (e.g. Overpass mirrors all down) shouldn't also hide
        // registered businesses, and vice versa.
        viewModelScope.launch {
            when (val result = businessRepository.searchBusinessesRemote("All", "", coords.first, coords.second)) {
                is Resource.Success -> {
                    val newBusinesses = (result.data ?: emptyList()).filter { rb ->
                        !_registeredBusinesses.any { it.businessId == rb.businessId }
                    }
                    _registeredBusinesses.addAll(newBusinesses)
                    val existing = _scanGroups[groupKey]
                    val merged = (existing?.registeredBusinesses.orEmpty() + newBusinesses).distinctBy { it.businessId }
                    _scanGroups[groupKey] = (existing ?: ScanResultGroup(coords.first, coords.second, originLabel, category))
                        .copy(registeredBusinesses = merged)
                }
                is Resource.Error -> Timber.e("Registered business fetch for map error: ${result.message}")
                else -> {}
            }
        }
        viewModelScope.launch {
            when (val result = infoRepository.getNearbyPlaces(coords.first, coords.second, radius, category)) {
                is Resource.Success -> {
                    val newResults = result.data?.filter { nr ->
                        !_discoveryResults.any { dr -> dr.name == nr.name && dr.category == nr.category }
                    } ?: emptyList()
                    _discoveryResults.addAll(newResults)
                    val existing = _scanGroups[groupKey]
                    val merged = (existing?.discoveryResults.orEmpty() + newResults).distinctBy { it.name }
                    _scanGroups[groupKey] = (existing ?: ScanResultGroup(coords.first, coords.second, originLabel, category))
                        .copy(discoveryResults = merged)
                }
                is Resource.Error -> {
                    _discoveryError.value = result.message
                    Timber.e("Discovery fetch error: ${result.message}")
                }
                else -> {}
            }
            _isMapLoading.value = false
        }
    }

    /**
     * Was global (`category` alone) -- deselecting "restaurant" at one pin
     * wiped every pin's restaurant results, because the old flat list had
     * no idea which location a result came from. Now scoped to exactly the
     * one location+tag group being cleared.
     */
    fun clearDiscoveryCategory(category: String, originLabel: String) {
        val key = "$originLabel::$category"
        val group = _scanGroups.remove(key) ?: return
        _discoveryResults.removeAll { dr -> group.discoveryResults.any { it.name == dr.name && it.category == dr.category } }
        _registeredBusinesses.removeAll { rb -> group.registeredBusinesses.any { it.businessId == rb.businessId } }
    }

    fun clearAllDiscoveryData() {
        _discoveryResults.clear()
        _registeredBusinesses.clear()
        _scanGroups.clear()
    }

    fun selectAmbiguousLocation(address: Address) {
        val city = address.locality ?: address.adminArea ?: "Unknown"
        val country = address.countryName ?: ""
        val fullLabel = "${city.uppercase()}, $country"

        _mapLocation.value = fullLabel
        _mapFocusCoords.value = address.latitude to address.longitude
        _discoveryResults.clear()
        _registeredBusinesses.clear()
        clearTacticalCircle()
        _suggestedCircleRadius.value = 5000.0

        val entry = IntelLogEntry(fullLabel, address.latitude, address.longitude, "SEARCH", System.currentTimeMillis())
        tacticalRepository.setSearchMarker(entry)
        addToIntelLog(entry)
        // Was calling a dead no-op on tacticalRepository instead of clearing
        // this ViewModel's own _ambiguousLocations — the dialog's visibility
        // guard reads that list, so it never actually closed. Also missing
        // the teleport request confirmAmbiguousLocation() already does
        // correctly, so the map camera never recentered either.
        _ambiguousLocations.clear()
        _teleportRequest.value = Triple(address.latitude, address.longitude, 15)
    }

    fun setTacticalCircle(lat: Double, lon: Double, radius: Double) {
        tacticalRepository.setTacticalCircle(lat, lon, radius)
    }

    fun adjustCircleRadius(delta: Double) {
        val current = tacticalCircle.value ?: return
        val newRadius = (current.radius + delta).coerceIn(200.0, 5000.0)
        tacticalRepository.setTacticalCircle(current.latitude, current.longitude, newRadius)
    }

    fun viewPlace(lat: Double, lon: Double, label: String, radius: Double = 200.0) {
        tacticalRepository.setFocusPlaceLabel(label)
        setTacticalCircle(lat, lon, radius)
        _teleportRequest.value = Triple(lat, lon, 16)
    }

    fun clearTacticalCircle() {
        tacticalRepository.clearTacticalCircle()
        _isSniperModeActive.value = false
    }

    /** Was never callable before — searchMarker only ever got SET, never cleared, so the "Get directions" FAB stayed visible for the rest of the session after the first-ever search. */
    fun clearSearchMarker() {
        tacticalRepository.setSearchMarker(null)
    }

    fun onTacticalShapeCompleted(type: String, pointsJson: String) {
        if (type == "POLYGON") {
            tacticalRepository.setTacticalPolygon(pointsJson)
        }
    }

    fun addAiBlueprint(geoJson: String) {
        tacticalRepository.addAiBlueprint(geoJson)
    }

    fun toggleSniperMode(active: Boolean) {
        _isSniperModeActive.value = active
    }

    fun nudgeTacticalCircle(bearingDegrees: Double, meters: Double = 30.0) {
        val current = tacticalCircle.value ?: return
        val latRad = Math.toRadians(current.latitude)
        val bearingRad = Math.toRadians(bearingDegrees)
        val metersPerDegreeLat = 111320.0
        val metersPerDegreeLon = 111320.0 * Math.cos(latRad)
        val newLat = current.latitude + (meters * Math.cos(bearingRad)) / metersPerDegreeLat
        val newLon = current.longitude + (meters * Math.sin(bearingRad)) / metersPerDegreeLon
        setTacticalCircle(newLat, newLon, current.radius)
    }

    fun startDrawingCircle(fallbackLat: Double? = null, fallbackLon: Double? = null) {
        viewModelScope.launch {
            val pins = selectedPins.toList()
            if (pins.isNotEmpty()) {
                if (pins.size == 1) {
                    setTacticalCircle(pins[0].latitude, pins[0].longitude, _suggestedCircleRadius.value)
                } else {
                    val centerLat = pins.map { it.latitude }.average()
                    val centerLon = pins.map { it.longitude }.average()
                    val out = FloatArray(1)
                    val maxDist = pins.maxOf { pin ->
                        Location.distanceBetween(centerLat, centerLon, pin.latitude, pin.longitude, out)
                        out[0].toDouble()
                    }
                    if (maxDist <= 5000.0) {
                        setTacticalCircle(centerLat, centerLon, maxDist.coerceAtLeast(200.0))
                    } else {
                        val last = pins.last()
                        setTacticalCircle(last.latitude, last.longitude, _suggestedCircleRadius.value)
                    }
                }
                return@launch
            }

            val focus = _mapFocusCoords.value
                ?: locationHelper.getCurrentLocation()?.let { it.latitude to it.longitude }
                ?: fallbackLat?.let { lat -> fallbackLon?.let { lon -> lat to lon } }
            focus?.let { (lat, lon) -> setTacticalCircle(lat, lon, _suggestedCircleRadius.value) }
        }
    }

    fun addPin(lat: Double, lon: Double, customLabel: String? = null) {
        viewModelScope.launch {
            val addresses = try {
                Geocoder(context).getFromLocation(lat, lon, 1)
            } catch (e: Exception) { null }
            
            val preciseLabel = customLabel ?: addresses?.firstOrNull()?.let { addr ->
                listOfNotNull(addr.thoroughfare, addr.subLocality, addr.locality).distinct().joinToString(", ")
            } ?: "$lat, $lon"

            val entry = IntelLogEntry(preciseLabel, lat, lon, "PIN", System.currentTimeMillis())
            tacticalRepository.setSearchMarker(entry)
            tacticalRepository.addPin(lat, lon, preciseLabel)
            
            _mapLocation.value = preciseLabel.uppercase()
            _mapFocusCoords.value = lat to lon
        }
    }

    // Tapping a RECENT TACTICAL LOG row previously called addPin(), which
    // re-geocodes and creates a brand-new duplicate pin/log entry every
    // single tap -- this just re-centers the map on the entry that's
    // already there, no side effects.
    fun focusOnLogEntry(entry: IntelLogEntry) {
        _mapLocation.value = entry.label.uppercase()
        _mapFocusCoords.value = entry.latitude to entry.longitude
        _teleportRequest.value = Triple(entry.latitude, entry.longitude, 15)
    }

    fun clearAmbiguousLocations() {
        _ambiguousLocations.clear()
    }

    private val _isLocationEnabled = mutableStateOf(false)
    val isLocationEnabled: State<Boolean> = _isLocationEnabled

    fun toggleLocation(enabled: Boolean) {
        _isLocationEnabled.value = enabled
    }

    fun addPointToTarget(lat: Double, lon: Double) {
        tacticalRepository.addTargetPoint(lat, lon)
    }

    fun clearTargetBox() {
        tacticalRepository.clearTargetBox()
    }

    fun confirmAmbiguousLocation(lat: Double, lon: Double, label: String) {
        val entry = IntelLogEntry(label.uppercase(), lat, lon, "SEARCH", System.currentTimeMillis())
        tacticalRepository.setSearchMarker(entry)
        _mapLocation.value = label.uppercase()
        _mapFocusCoords.value = lat to lon
        _teleportRequest.value = Triple(lat, lon, 15)
        _ambiguousLocations.clear()
        _ghostMarkersRequest.value = null
        addToIntelLog(entry)
        viewModelScope.launch {
            locationHistoryDao.insertLocation(
                LocationHistoryEntity(
                    userId = userId,
                    cityName = label.uppercase(),
                    latitude = lat,
                    longitude = lon,
                    timestamp = System.currentTimeMillis()
                )
            )
        }
    }

    fun clearTeleport() {
        _teleportRequest.value = null
    }

    fun clearGhostMarkers() {
        _ghostMarkersRequest.value = null
    }

    fun addToIntelLog(entry: IntelLogEntry) {
        tacticalRepository.addToIntelLog(entry)
    }
}
