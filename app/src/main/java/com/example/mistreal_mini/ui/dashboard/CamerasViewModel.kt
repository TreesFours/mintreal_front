package com.example.mistreal_mini.ui.dashboard

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.example.mistreal_mini.data.Resource
import com.example.mistreal_mini.data.api.CameraProfileDto
import com.example.mistreal_mini.data.repository.CameraRepository
import dagger.hilt.android.lifecycle.HiltViewModel
import kotlinx.coroutines.flow.MutableSharedFlow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.asSharedFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch
import javax.inject.Inject

/** Backs the Dashboard's "Cameras" tab — the live-cam discovery feed. User-submitted (moderated) cameras load first, then real public webcams (Windy) page in ~10 at a time as the user scrolls. */
@HiltViewModel
class CamerasViewModel @Inject constructor(
    private val cameraRepository: CameraRepository
) : ViewModel() {

    private companion object {
        const val WEBCAM_PAGE_SIZE = 10
        // Start fetching the next page once the user is this many items
        // from the end of what's already loaded — not only when they hit
        // the literal last item, so the next page is ready before they get there.
        const val LOAD_MORE_THRESHOLD = 3
    }

    private val userCameras = MutableStateFlow<List<CameraProfileDto>>(emptyList())
    private val webcams = MutableStateFlow<List<CameraProfileDto>>(emptyList())
    val cameras = combine(userCameras, webcams) { user, windy -> user + windy }
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), emptyList())

    private val _isLoading = MutableStateFlow(false)
    val isLoading = _isLoading.asStateFlow()

    private val _isSubmitting = MutableStateFlow(false)
    val isSubmitting = _isSubmitting.asStateFlow()

    private val _errorEvent = MutableSharedFlow<String>()
    val errorEvent = _errorEvent.asSharedFlow()

    private var webcamOffset = 0
    private var webcamTotal = Int.MAX_VALUE
    private var isLoadingMoreWebcams = false

    fun loadCameras() {
        viewModelScope.launch {
            _isLoading.value = true
            when (val result = cameraRepository.getCameras()) {
                is Resource.Success -> userCameras.value = result.data ?: emptyList()
                is Resource.Error -> _errorEvent.emit(result.message ?: "Failed to load cameras")
                else -> {}
            }
            _isLoading.value = false
            loadMoreWebcams()
        }
    }

    /** Call as the user approaches the end of the currently-loaded pager pages. No-ops if a load is already in flight or the full Windy total has already loaded. */
    fun onPageViewed(page: Int) {
        if (page >= cameras.value.size - LOAD_MORE_THRESHOLD) {
            loadMoreWebcams()
        }
    }

    private fun loadMoreWebcams() {
        if (isLoadingMoreWebcams || webcamOffset >= webcamTotal) return
        isLoadingMoreWebcams = true
        viewModelScope.launch {
            when (val result = cameraRepository.getWebcams(webcamOffset, WEBCAM_PAGE_SIZE)) {
                is Resource.Success -> {
                    val page = result.data
                    if (page != null) {
                        webcams.value = webcams.value + page.webcams
                        webcamOffset += page.webcams.size
                        webcamTotal = page.total
                    }
                }
                is Resource.Error -> { /* Public webcams are a bonus on top of user-submitted ones — a failed page load shouldn't surface as an error toast on every empty-queue load. */ }
                else -> {}
            }
            isLoadingMoreWebcams = false
        }
    }

    fun submitCamera(title: String, location: String?, streamUrl: String, streamType: String, onResult: (Boolean) -> Unit) {
        viewModelScope.launch {
            _isSubmitting.value = true
            val result = cameraRepository.submitCamera(title, location, streamUrl, streamType)
            _isSubmitting.value = false
            if (result is Resource.Success) {
                onResult(true)
            } else {
                _errorEvent.emit((result as? Resource.Error)?.message ?: "Failed to submit camera")
                onResult(false)
            }
        }
    }
}
