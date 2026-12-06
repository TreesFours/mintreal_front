package com.example.mistreal_mini.ui.dashboard

import androidx.compose.runtime.mutableStateListOf
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.example.mistreal_mini.data.Resource
import com.example.mistreal_mini.data.api.CelestialVectorResponse
import com.example.mistreal_mini.data.repository.InfoRepository
import com.example.mistreal_mini.util.DeepSkyCatalog
import com.example.mistreal_mini.util.LocationHelper
import dagger.hilt.android.lifecycle.HiltViewModel
import kotlinx.coroutines.Job
import kotlinx.coroutines.delay
import kotlinx.coroutines.isActive
import kotlinx.coroutines.launch
import javax.inject.Inject

@HiltViewModel
class CelestialViewModel @Inject constructor(
    private val infoRepository: InfoRepository,
    private val locationHelper: LocationHelper
) : ViewModel() {

    private val _celestialPositions = mutableStateListOf<CelestialVectorResponse>()
    val celestialPositions: List<CelestialVectorResponse> = _celestialPositions

    private val _trackedObjects = mutableStateListOf<CelestialObject>()
    val trackedObjects: List<CelestialObject> = _trackedObjects

    private var autoRefreshJob: Job? = null

    fun fetchCelestialData() {
        viewModelScope.launch { refreshOnce() }
    }

    // Called from the Celestial/Orbital screen's lifecycle so positions genuinely
    // update while it's open, instead of only on a manual refresh tap — one
    // fetch cycle (11 sequential JPL Horizons calls) is slow enough that we wait
    // for it to finish before scheduling the next, rather than firing on a raw timer.
    fun startAutoRefresh() {
        if (autoRefreshJob?.isActive == true) return
        autoRefreshJob = viewModelScope.launch {
            while (isActive) {
                refreshOnce()
                delay(60_000)
            }
        }
    }

    fun stopAutoRefresh() {
        autoRefreshJob?.cancel()
        autoRefreshJob = null
    }

    private suspend fun refreshOnce() {
        val loc = locationHelper.getCurrentLocation()
        // Earth/Uranus/Neptune/Pluto were already being fetched by a separate
        // 30-min background worker (CelestialWorker) but the results were
        // discarded rather than ever stored/surfaced — tracking them here
        // directly instead, alongside the original seven bodies.
        // resolveCelestialIcon (CelestialLedger.kt) already special-cases
        // every one of these moon ids — the UI was ready for this list to
        // grow, it just never actually had these in it.
        val bodies = listOf(
            "10", "199", "299", "399", "499", "599", "699", "799", "899", "301", "999", // Sun, Merc, Venus, Earth, Mars, Jup, Sat, Uranus, Neptune, Moon, Pluto
            "401", "402", // Mars: Phobos, Deimos
            "501", "502", "503", "504", // Jupiter: Io, Europa, Ganymede, Callisto
            "606", // Saturn: Titan
            "801" // Neptune: Triton
        )
        _celestialPositions.clear()
        bodies.forEach { body ->
            val result = infoRepository.getCelestialVectors(body, loc?.latitude, loc?.longitude)
            // The backend returns HTTP 200 even when JPL Horizons is down (so Retrofit
            // never throws), with success:false and every numeric field null — check
            // that flag explicitly rather than trusting the Resource wrapper alone,
            // otherwise a failed body would render with fabricated-looking defaults.
            val data = (result as? Resource.Success)?.data
            if (data?.success == true) {
                _celestialPositions.add(data)
            } else {
                _celestialPositions.add(
                    CelestialVectorResponse(
                        success = false,
                        body = body,
                        name = BODY_NAMES[body] ?: body,
                        status = "Unavailable"
                    )
                )
            }
        }
        updateTrackedObjects(loc?.latitude, loc?.longitude)
    }

    override fun onCleared() {
        super.onCleared()
        stopAutoRefresh()
    }

    private fun updateTrackedObjects(lat: Double?, lon: Double?) {
        _trackedObjects.clear()
        _celestialPositions.forEach { pos ->
            _trackedObjects.add(
                CelestialObject(
                    id = pos.body,
                    name = pos.name ?: pos.body,
                    type = when {
                        pos.body == "301" -> "SATELLITE"
                        pos.body == "10" -> "STAR"
                        pos.body in MOON_BODY_IDS -> "MOON"
                        else -> "PLANET"
                    },
                    azimuth = pos.azimuth?.toFloat() ?: 0f,
                    elevation = pos.elevation?.toFloat() ?: 0f,
                    status = pos.status ?: "Unavailable",
                    orientation = pos.orientation ?: "N/A",
                    distEarth = pos.distEarth ?: "N/A",
                    distSun = pos.distSun ?: "N/A",
                    description = pos.description ?: "Live position data is temporarily unavailable.",
                    relativeToMoon = pos.relativeToMoon ?: "",
                    isLive = pos.success,
                    imageUrl = pos.imageUrl,
                    physicalData = pos.physicalData ?: emptyMap()
                )
            )
        }

        // Deep-sky objects: no JPL data exists for these (it's solar-system
        // only), so their live alt/az is computed directly here instead of
        // fetched -- see DeepSkyCatalog's own doc comment.
        val observerLat = lat ?: 51.5074
        val observerLon = lon ?: -0.1278
        DeepSkyCatalog.objects.forEach { dso ->
            val (elevation, azimuth) = DeepSkyCatalog.computeAltAz(dso.raHours, dso.decDegrees, observerLat, observerLon)
            _trackedObjects.add(
                CelestialObject(
                    id = dso.id,
                    name = dso.name,
                    type = "DEEP_SKY",
                    azimuth = azimuth,
                    elevation = elevation,
                    status = if (elevation > 0) "Visible" else "Below Horizon",
                    orientation = DeepSkyCatalog.compassLabel(azimuth),
                    distEarth = dso.distEarth,
                    distSun = "N/A",
                    description = dso.description,
                    relativeToMoon = "",
                    isLive = true,
                    imageUrl = null,
                    physicalData = mapOf("Category" to dso.category.replace("_", " "))
                )
            )
        }
    }

    companion object {
        private val MOON_BODY_IDS = setOf("401", "402", "501", "502", "503", "504", "606", "801")
        private val BODY_NAMES = mapOf(
            "10" to "Sun", "199" to "Mercury", "299" to "Venus", "399" to "Earth",
            "499" to "Mars", "599" to "Jupiter", "699" to "Saturn", "799" to "Uranus",
            "899" to "Neptune", "301" to "Moon", "999" to "Pluto",
            "401" to "Phobos", "402" to "Deimos",
            "501" to "Io", "502" to "Europa", "503" to "Ganymede", "504" to "Callisto",
            "606" to "Titan", "801" to "Triton"
        )
    }
}

data class CelestialObject(
    val id: String,
    val name: String,
    val type: String,
    val azimuth: Float,
    val elevation: Float,
    val status: String,
    val orientation: String,
    val distEarth: String,
    val distSun: String,
    val description: String,
    val relativeToMoon: String,
    val isLive: Boolean = true,
    val imageUrl: String? = null,
    val physicalData: Map<String, String> = emptyMap()
)
