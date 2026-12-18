package com.example.mistreal_mini.ui.dashboard

import android.content.Context
import androidx.compose.runtime.State
import androidx.compose.runtime.mutableStateOf
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.example.mistreal_mini.data.Resource
import com.example.mistreal_mini.data.api.WeatherResponse
import com.example.mistreal_mini.data.repository.AuthRepository
import com.example.mistreal_mini.data.repository.InfoRepository
import com.example.mistreal_mini.data.repository.SensorRepository
import com.example.mistreal_mini.domain.usecase.GetIntelligenceFeedUseCase
import com.example.mistreal_mini.util.LocationHelper
import dagger.hilt.android.lifecycle.HiltViewModel
import dagger.hilt.android.qualifiers.ApplicationContext
import kotlinx.coroutines.launch
import javax.inject.Inject

@HiltViewModel
class DashboardViewModel @Inject constructor(
    @ApplicationContext private val context: Context,
    private val getIntelligenceFeedUseCase: GetIntelligenceFeedUseCase,
    private val infoRepository: InfoRepository,
    private val authRepository: AuthRepository,
    private val sensorRepository: SensorRepository,
    private val preferenceManager: com.example.mistreal_mini.data.local.PreferenceManager,
    val locationHelper: LocationHelper
) : ViewModel() {

    private val _weather = mutableStateOf<WeatherResponse?>(null)
    val weather: State<WeatherResponse?> = _weather

    private val _isLoading = mutableStateOf(false)
    val isLoading: State<Boolean> = _isLoading

    private val _bearing = mutableStateOf(0f)
    val bearing: State<Float> = _bearing

    private val _orientation = mutableStateOf("N")
    val orientation: State<String> = _orientation

    private val _pitch = mutableStateOf(0f)
    val pitch: State<Float> = _pitch

    private val _compassAccuracy = mutableStateOf(0)
    val compassAccuracy: State<Int> = _compassAccuracy

    private val _isCompassCalibrated = mutableStateOf(false)
    val isCompassCalibrated: State<Boolean> = _isCompassCalibrated

    private val _isCalibrationWizardVisible = mutableStateOf(false)
    val isCalibrationWizardVisible: State<Boolean> = _isCalibrationWizardVisible

    private val _calibrationProgress = mutableStateOf(0f)
    val calibrationProgress: State<Float> = _calibrationProgress

    private val _compassSupported = mutableStateOf(true)
    val compassSupported: State<Boolean> = _compassSupported

    private val _compassUnsupportedReason = mutableStateOf<String?>(null)
    val compassUnsupportedReason: State<String?> = _compassUnsupportedReason

    private val _unreadMessagesCount = androidx.compose.runtime.mutableIntStateOf(0)
    val unreadMessagesCount: State<Int> = _unreadMessagesCount

    val currentPersona = preferenceManager.aiPersona

    init {
        _compassSupported.value = sensorRepository.hasOrientationSensors()
        if (!_compassSupported.value) {
            _compassUnsupportedReason.value = "This device doesn't have the sensors (magnetometer/rotation vector) compass direction needs -- that's a hardware limit, not an app bug."
        }
        startSensorCollection()
    }

    private fun startSensorCollection() {
        if (!_compassSupported.value) return
        viewModelScope.launch {
            sensorRepository.getOrientationFlow().collect { data ->
                _bearing.value = data.bearing
                _orientation.value = data.orientation
                _pitch.value = data.pitch
            }
        }
        viewModelScope.launch {
            sensorRepository.getAccuracyFlow().collect { accuracy ->
                _compassAccuracy.value = accuracy
                _isCompassCalibrated.value = accuracy >= android.hardware.SensorManager.SENSOR_STATUS_ACCURACY_MEDIUM
                
                if (_isCalibrationWizardVisible.value) {
                    _calibrationProgress.value = when (accuracy) {
                        android.hardware.SensorManager.SENSOR_STATUS_ACCURACY_HIGH -> 1f
                        android.hardware.SensorManager.SENSOR_STATUS_ACCURACY_MEDIUM -> 0.7f
                        android.hardware.SensorManager.SENSOR_STATUS_ACCURACY_LOW -> 0.4f
                        else -> _calibrationProgress.value
                    }
                }
            }
        }
    }

    fun startSensors() {
        // Lifecycle management is now handled by Flow collection in viewModelScope
    }

    fun stopSensors() {
        // Flows will automatically be cancelled when viewModelScope is cleared
    }

    fun loadDashboardData(deviceId: String?) {
        _isLoading.value = true
        viewModelScope.launch {
            val loc = locationHelper.getCurrentLocation()
            if (deviceId != null) {
                fetchUnreadCount(deviceId)
                
                if (loc != null) {
                    infoRepository.updateUserSettings(
                        deviceId = deviceId,
                        userName = null,
                        aiPersona = null,
                        aiAudience = null,
                        autoReplyDelay = null,
                        guardianEnabled = null
                    )
                    
                    when (val result = getIntelligenceFeedUseCase.getWeather()) {
                        is Resource.Success -> _weather.value = result.data
                        else -> {}
                    }
                }
            }
            _isLoading.value = false
        }
    }

    // WeatherCard was only ever populated once, in loadDashboardData's
    // single LaunchedEffect(Unit) call -- no periodic refresh anywhere, so
    // it could sit stale (including the precipitation ETA) for the entire
    // time the user stayed on the Dashboard. A dedicated function, not just
    // reusing loadDashboardData, since that also flips isLoading and
    // re-pings updateUserSettings -- neither of which a silent background
    // weather refresh should repeat.
    fun refreshWeather() {
        viewModelScope.launch {
            when (val result = getIntelligenceFeedUseCase.getWeather()) {
                is Resource.Success -> _weather.value = result.data
                else -> {}
            }
        }
    }

    fun fetchUnreadCount(deviceId: String) {
        viewModelScope.launch {
            when (val result = infoRepository.getUnreadMessages(deviceId)) {
                is Resource.Success -> {
                    _unreadMessagesCount.intValue = result.data?.size ?: 0
                }
                else -> {}
            }
        }
    }

    fun toggleCalibrationWizard(visible: Boolean) {
        _isCalibrationWizardVisible.value = visible
        if (visible) _calibrationProgress.value = 0f
    }

    // Was resolved via Android's on-device Geocoder (getFromLocationName)
    // then a lat/lon weather call -- Geocoder depends on a device/OEM
    // geocoding backend that isn't guaranteed present everywhere, and this
    // call was never moved off the main thread (viewModelScope.launch
    // defaults to Dispatchers.Main), so a slow/unavailable backend could
    // hang the UI. The backend already had a real city-name weather
    // lookup (getWeatherForCity, OpenWeatherMap q=city / Open-Meteo
    // fallback) that nothing was calling -- using that instead removes the
    // on-device geocoding dependency entirely for this feature.
    suspend fun fetchWeatherSummaryFor(place: String): String? {
        return when (val result = infoRepository.getWeatherForCity(place)) {
            is Resource.Success -> result.data?.summary
            else -> null
        }
    }

    fun searchCityWeather(cityName: String) {
        if (cityName.isBlank()) return
        _isLoading.value = true
        viewModelScope.launch {
            when (val result = infoRepository.getWeatherForCity(cityName)) {
                is Resource.Success -> result.data?.let { _weather.value = it }
                else -> {}
            }
            _isLoading.value = false
        }
    }
}

