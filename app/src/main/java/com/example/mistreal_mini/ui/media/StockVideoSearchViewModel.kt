package com.example.mistreal_mini.ui.media

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.example.mistreal_mini.data.Resource
import com.example.mistreal_mini.data.api.StockVideoItem
import com.example.mistreal_mini.data.repository.StockVideoRepository
import dagger.hilt.android.lifecycle.HiltViewModel
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.launch
import javax.inject.Inject

/** Backs the video editor's "search online videos" dialog — a small, self-contained concern, not wired into VideoEditorScreen's own local-state model beyond the Uri it hands back. */
@HiltViewModel
class StockVideoSearchViewModel @Inject constructor(
    private val repository: StockVideoRepository
) : ViewModel() {

    private val _results = MutableStateFlow<List<StockVideoItem>>(emptyList())
    val results = _results.asStateFlow()

    private val _isSearching = MutableStateFlow(false)
    val isSearching = _isSearching.asStateFlow()

    private val _error = MutableStateFlow<String?>(null)
    val error = _error.asStateFlow()

    fun search(query: String) {
        if (query.isBlank()) return
        viewModelScope.launch {
            _isSearching.value = true
            _error.value = null
            when (val result = repository.search(query)) {
                is Resource.Success -> _results.value = result.data ?: emptyList()
                is Resource.Error -> _error.value = result.message ?: "Search failed"
                else -> {}
            }
            _isSearching.value = false
        }
    }
}
