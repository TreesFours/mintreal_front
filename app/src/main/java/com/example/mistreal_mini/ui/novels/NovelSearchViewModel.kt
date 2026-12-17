package com.example.mistreal_mini.ui.novels

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.example.mistreal_mini.data.Resource
import com.example.mistreal_mini.data.api.NovelSearchResult
import com.example.mistreal_mini.data.repository.InfoRepository
import dagger.hilt.android.lifecycle.HiltViewModel
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.launch
import javax.inject.Inject

@HiltViewModel
class NovelSearchViewModel @Inject constructor(
    private val infoRepository: InfoRepository
) : ViewModel() {

    private val _results = MutableStateFlow<Resource<List<NovelSearchResult>>>(Resource.Success(emptyList()))
    val results: StateFlow<Resource<List<NovelSearchResult>>> = _results.asStateFlow()

    // Separate from `results` loading state — opening one book shouldn't
    // block/blank out the list the user is still looking at.
    private val _openingWorkKey = MutableStateFlow<String?>(null)
    val openingWorkKey: StateFlow<String?> = _openingWorkKey.asStateFlow()

    private val _openedUrl = MutableStateFlow<String?>(null)
    val openedUrl: StateFlow<String?> = _openedUrl.asStateFlow()

    // Only ever set when the backend confirmed (Archive.org metadata, not
    // assumed) this specific book has a genuinely open, non-lending-
    // restricted PDF -- see getReadableBookUrl's own comment for why most
    // OpenLibrary-linked scans do NOT qualify despite listing a PDF file.
    private val _readablePdf = MutableStateFlow<Pair<String, String>?>(null) // title to pdfUrl
    val readablePdf: StateFlow<Pair<String, String>?> = _readablePdf.asStateFlow()

    fun search(query: String) {
        if (query.isBlank()) {
            _results.value = Resource.Success(emptyList())
            return
        }
        viewModelScope.launch {
            _results.value = Resource.Loading()
            _results.value = infoRepository.searchNovels(query)
        }
    }

    fun openBook(workKey: String, title: String) {
        viewModelScope.launch {
            _openingWorkKey.value = workKey
            when (val result = infoRepository.getNovelReadUrl(workKey)) {
                is Resource.Success -> {
                    val (url, pdfUrl) = result.data ?: (null to null)
                    if (pdfUrl != null) _readablePdf.value = title to pdfUrl else if (url != null) _openedUrl.value = url
                }
                else -> {}
            }
            _openingWorkKey.value = null
        }
    }

    fun consumeOpenedUrl() {
        _openedUrl.value = null
    }

    fun consumeReadablePdf() {
        _readablePdf.value = null
    }
}
