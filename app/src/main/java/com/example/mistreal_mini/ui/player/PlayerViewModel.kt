package com.example.mistreal_mini.ui.player

import androidx.compose.runtime.State
import androidx.compose.runtime.mutableStateOf
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.example.mistreal_mini.data.local.PreferenceManager
import com.example.mistreal_mini.data.model.SocialPost
import com.example.mistreal_mini.data.repository.InfoRepository
import dagger.hilt.android.lifecycle.HiltViewModel
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.launch
import javax.inject.Inject

/**
 * Backs the dedicated Player screen -- was previously merged straight into
 * FeedViewModel's social post list (crowding out real posts, the exact
 * thing flagged as a risk). This fetches the same cached-curated-video
 * endpoint independently, scoped to its own screen instead of the feed.
 */
@HiltViewModel
class PlayerViewModel @Inject constructor(
    private val infoRepository: InfoRepository,
    private val preferenceManager: PreferenceManager
) : ViewModel() {

    private val _videos = mutableStateOf<List<SocialPost>>(emptyList())
    val videos: State<List<SocialPost>> = _videos

    private val _isLoading = mutableStateOf(false)
    val isLoading: State<Boolean> = _isLoading

    private val _searchQuery = mutableStateOf("")
    val searchQuery: State<String> = _searchQuery

    val filteredVideos: List<SocialPost>
        get() {
            val query = _searchQuery.value.trim()
            if (query.isBlank()) return _videos.value
            // Free, zero-quota search -- filters the already-cached curated
            // set (GET /api/feed/youtube) rather than calling YouTube's
            // search.list, which costs 100 quota units per call against a
            // 10,000/day app-wide cap (youtubeService.ts). Live search would
            // need its own backend route and a real cost tradeoff decision.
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
            _videos.value = if (preferenceManager.isYoutubeInPlayerEnabled.first()) {
                infoRepository.getYoutubeVideos()
            } else {
                emptyList()
            }
            _isLoading.value = false
        }
    }

    fun onSearchQueryChange(query: String) {
        _searchQuery.value = query
    }
}
