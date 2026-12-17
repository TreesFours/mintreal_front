package com.example.mistreal_mini.ui.watch

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.example.mistreal_mini.data.Resource
import com.example.mistreal_mini.data.api.CameraProfileDto
import com.example.mistreal_mini.data.repository.CameraRepository
import dagger.hilt.android.lifecycle.HiltViewModel
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.launch
import javax.inject.Inject

/**
 * Backs the World Cam picker in WatchHostScreen with the real, moderated
 * camera-submission feed (cameraRoutes.ts) instead of a hardcoded sample
 * list — this repository/API pair already existed, fully built, but was
 * unused by any screen until now.
 */
@HiltViewModel
class CameraPickerViewModel @Inject constructor(
    private val cameraRepository: CameraRepository
) : ViewModel() {

    private val _cameras = MutableStateFlow<List<CameraProfileDto>>(emptyList())
    val cameras: StateFlow<List<CameraProfileDto>> = _cameras.asStateFlow()

    private val _isLoading = MutableStateFlow(true)
    val isLoading: StateFlow<Boolean> = _isLoading.asStateFlow()

    init {
        viewModelScope.launch {
            val result = cameraRepository.getCameras()
            _cameras.value = (result as? Resource.Success)?.data ?: emptyList()
            _isLoading.value = false
        }
    }
}
