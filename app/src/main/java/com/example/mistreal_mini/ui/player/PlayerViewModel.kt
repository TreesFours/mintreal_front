package com.example.mistreal_mini.ui.player

import android.content.Context
import androidx.compose.runtime.State
import androidx.compose.runtime.mutableStateOf
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.example.mistreal_mini.data.local.PreferenceManager
import com.example.mistreal_mini.data.model.SocialPost
import com.example.mistreal_mini.data.repository.InfoRepository
import com.example.mistreal_mini.util.LocalMediaScanner
import dagger.hilt.android.lifecycle.HiltViewModel
import dagger.hilt.android.qualifiers.ApplicationContext
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import javax.inject.Inject

/**
 * Backs the dedicated Player screen -- was previously just a curated-
 * YouTube browser (and before that, merged straight into FeedViewModel's
 * social post list, crowding out real posts). The actual ask was a player
 * that shows everything already on the phone (video + audio), with
 * YouTube as one more source feeding the same list, not the only one.
 * _localMedia and _youtubeVideos are tracked separately and combined into
 * `videos`, so refreshing one source never clobbers the other regardless
 * of call order.
 */
@HiltViewModel
class PlayerViewModel @Inject constructor(
    @ApplicationContext private val context: Context,
    private val infoRepository: InfoRepository,
    private val preferenceManager: PreferenceManager
) : ViewModel() {

    private val _localMedia = mutableStateOf<List<SocialPost>>(emptyList())
    private val _youtubeVideos = mutableStateOf<List<SocialPost>>(emptyList())

    private val _videos = mutableStateOf<List<SocialPost>>(emptyList())
    val videos: State<List<SocialPost>> = _videos

    private fun recombine() {
        _videos.value = _localMedia.value + _youtubeVideos.value
    }

    private val _isLoading = mutableStateOf(false)
    val isLoading: State<Boolean> = _isLoading

    private val _searchQuery = mutableStateOf("")
    val searchQuery: State<String> = _searchQuery

    // Real, user-driven search.list results -- only populated when
    // searchYoutubeLive() is explicitly called (e.g. on search-submit, not
    // per keystroke), since it costs real shared quota
    // (youtubeService.ts). Merged into filteredVideos below, deduped
    // against anything already in the free local/cached set.
    private val _liveYoutubeResults = mutableStateOf<List<SocialPost>>(emptyList())
    private val _isSearchingLive = mutableStateOf(false)
    val isSearchingLive: State<Boolean> = _isSearchingLive

    val filteredVideos: List<SocialPost>
        get() {
            val query = _searchQuery.value.trim()
            if (query.isBlank()) return _videos.value
            // Free, zero-quota first pass over everything already loaded
            // (local media + the cached curated YouTube set).
            val localMatches = _videos.value.filter {
                it.content.contains(query, ignoreCase = true) || it.author.contains(query, ignoreCase = true)
            }
            return (localMatches + _liveYoutubeResults.value).distinctBy { it.id }
        }

    /** Explicit live YouTube search (real search.list call, real quota cost) -- call on search-submit, not on every keystroke. */
    fun searchYoutubeLive() {
        val query = _searchQuery.value.trim()
        if (query.isBlank()) {
            _liveYoutubeResults.value = emptyList()
            return
        }
        viewModelScope.launch {
            _isSearchingLive.value = true
            when (val result = infoRepository.searchYoutubeLive(query)) {
                is com.example.mistreal_mini.data.Resource.Success -> _liveYoutubeResults.value = result.data ?: emptyList()
                else -> {}
            }
            _isSearchingLive.value = false
        }
    }

    init {
        refresh()
    }

    fun refresh() {
        viewModelScope.launch {
            _isLoading.value = true
            _youtubeVideos.value = if (preferenceManager.isYoutubeInPlayerEnabled.first()) {
                infoRepository.getYoutubeVideos()
            } else {
                emptyList()
            }
            recombine()
            _isLoading.value = false
        }
    }

    /** Called once the UI has confirmed media-read permission is actually granted. */
    fun loadLocalMedia() {
        viewModelScope.launch {
            val scanned = withContext(Dispatchers.IO) {
                LocalMediaScanner.scanLocalVideos(context) + LocalMediaScanner.scanLocalAudio(context)
            }
            _localMedia.value = scanned
            recombine()
        }
    }

    fun onSearchQueryChange(query: String) {
        _searchQuery.value = query
    }
}
