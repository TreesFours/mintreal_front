package com.example.mistreal_mini.ui.health

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.example.mistreal_mini.data.local.entity.SkinPhotoEntity
import com.example.mistreal_mini.data.repository.SkinPhotoRepository
import dagger.hilt.android.lifecycle.HiltViewModel
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch
import javax.inject.Inject

@HiltViewModel
class SkinPhotoViewModel @Inject constructor(
    private val repository: SkinPhotoRepository
) : ViewModel() {

    val photos: StateFlow<List<SkinPhotoEntity>> = repository.getAllPhotos()
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), emptyList())

    fun savePhoto(filePath: String, areaLabel: String?, note: String?) {
        viewModelScope.launch {
            repository.savePhoto(filePath, areaLabel, note)
        }
    }

    fun deletePhoto(photo: SkinPhotoEntity) {
        viewModelScope.launch {
            repository.deletePhoto(photo)
        }
    }
}
