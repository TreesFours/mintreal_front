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

    val filteredVideos: List<SocialPost>
        get() {
            val query = _searchQuery.value.trim()
            if (query.isBlank()) return _videos.value
            // Free, zero-quota search over everything already loaded
            // (local media + the cached curated YouTube set) -- live
            // YouTube search.list costs 100 quota units per call against a
            // 10,000/day app-wide cap (youtubeService.ts), so this stays a
            // local filter rather than a live network search.
            return _videos.value.filter {
                it.content.contains(query, ignoreCase = true) || it.author.contains(query, ignoreCase = true)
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
