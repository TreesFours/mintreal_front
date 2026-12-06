package com.example.mistreal_mini.ui.celestial

import androidx.compose.runtime.State
import androidx.compose.runtime.mutableStateOf
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.example.mistreal_mini.data.Resource
import com.example.mistreal_mini.data.local.PreferenceManager
import com.example.mistreal_mini.data.repository.InfoRepository
import com.example.mistreal_mini.data.repository.SensorRepository
import com.example.mistreal_mini.util.LocationHelper
import dagger.hilt.android.lifecycle.HiltViewModel
import kotlinx.coroutines.launch
import javax.inject.Inject

/** One tapped or anchored point in the sky, in azimuth/elevation degrees. */
data class SkyPoint(val azimuth: Float, val elevation: Float, val label: String)

@HiltViewModel
class SkyMeasureViewModel @Inject constructor(
    private val infoRepository: InfoRepository,
    private val locationHelper: LocationHelper,
    private val sensorRepository: SensorRepository,
    private val preferenceManager: PreferenceManager
) : ViewModel() {

    private val _deviceAzimuth = mutableStateOf(0f)
    val deviceAzimuth: State<Float> = _deviceAzimuth

    private val _devicePitch = mutableStateOf(0f)
    val devicePitch: State<Float> = _devicePitch

    // Only populated in per-body mode (a specific target was opened from a
    // CelestialObjectCard) -- general "any two points" mode never fetches
    // this, since it doesn't need a known body at all.
    private val _anchorPoint = mutableStateOf<SkyPoint?>(null)
    val anchorPoint: State<SkyPoint?> = _anchorPoint

    private val _pointA = mutableStateOf<SkyPoint?>(null)
    val pointA: State<SkyPoint?> = _pointA

    private val _pointB = mutableStateOf<SkyPoint?>(null)
    val pointB: State<SkyPoint?> = _pointB

    val unit = mutableStateOf("m")
    val scalePerDegree = mutableStateOf(10f)
    val colorHex = mutableStateOf("#FF00E5FF")

    init {
        viewModelScope.launch {
            sensorRepository.getOrientationFlow().collect { data ->
                _deviceAzimuth.value = data.bearing
                _devicePitch.value = data.pitch
            }
        }
        viewModelScope.launch { preferenceManager.skyMeasureUnit.collect { unit.value = it } }
        viewModelScope.launch { preferenceManager.skyMeasureScalePerDegree.collect { scalePerDegree.value = it } }
        viewModelScope.launch { preferenceManager.skyMeasureColor.collect { colorHex.value = it } }
    }

    /** Per-body mode: fetch this one body's live position and anchor it as point A. */
    fun loadAnchorBody(bodyId: String, bodyName: String) {
        viewModelScope.launch {
            val loc = locationHelper.getCurrentLocation()
            val result = infoRepository.getCelestialVectors(bodyId, loc?.latitude, loc?.longitude)
            if (result is Resource.Success) {
                val data = result.data
                if (data?.azimuth != null && data.elevation != null) {
                    val point = SkyPoint(data.azimuth.toFloat(), data.elevation.toFloat(), bodyName)
                    _anchorPoint.value = point
                    _pointA.value = point
                }
            }
        }
    }

    /**
     * Converts a tap into an absolute sky position using the device's
     * current pointing direction. Caller passes offsets already in the
     * "positive = right / positive = up" convention (screen-space tap
     * minus center, divided by pixels-per-degree) -- this just adds them
     * onto where the device is currently pointed.
     */
    fun onScreenTap(offsetAzDeg: Float, offsetElDeg: Float) {
        val tapped = SkyPoint(
            azimuth = (_deviceAzimuth.value + offsetAzDeg + 360f) % 360f,
            elevation = _devicePitch.value + offsetElDeg,
            label = "Tapped point"
        )
        when {
            // Per-body mode: anchor stays at point A forever, every tap just
            // replaces point B so the user can keep comparing.
            _anchorPoint.value != null -> _pointB.value = tapped
            _pointA.value == null -> _pointA.value = tapped
            _pointB.value == null -> _pointB.value = tapped
            else -> {
                // Third tap starts a new pair instead of endlessly accumulating.
                _pointA.value = tapped
                _pointB.value = null
            }
        }
    }

    fun reset() {
        if (_anchorPoint.value != null) {
            _pointB.value = null
        } else {
            _pointA.value = null
            _pointB.value = null
        }
    }
}
