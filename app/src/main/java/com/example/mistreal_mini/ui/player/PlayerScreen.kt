package com.example.mistreal_mini.ui.player

import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.filled.PlayCircle
import androidx.compose.material.icons.filled.Search
import androidx.compose.material.icons.filled.Settings
import androidx.compose.material3.*
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.hilt.navigation.compose.hiltViewModel
import coil.compose.AsyncImage
import com.example.mistreal_mini.data.model.SocialPost
import com.example.mistreal_mini.ui.util.YoutubePlayerWebView

private fun videoIdOf(post: SocialPost): String? =
    post.sourceUrl?.takeIf { it.startsWith("youtube://") }?.removePrefix("youtube://")

/**
 * Dedicated player screen -- the videos here used to be merged straight
 * into the Socials feed as plain SocialPost rows, at real risk of crowding
 * out actual social posts. This is its own destination (same single-screen
 * +callback shape as BrowserScreen) instead, reachable from a button in
 * Socials and the Intelligence feed, not injected into either feed itself.
 */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun PlayerScreen(
    initialVideoId: String? = null,
    onBack: () -> Unit,
    onOpenSettings: () -> Unit,
    viewModel: PlayerViewModel = hiltViewModel()
) {
    var nowPlayingId by remember { mutableStateOf(initialVideoId) }
    val videos = viewModel.filteredVideos
    val isLoading by viewModel.isLoading
    val searchQuery by viewModel.searchQuery

    Scaffold(
        topBar = {
            TopAppBar(
                title = { Text(if (nowPlayingId != null) "NOW PLAYING" else "PLAYER") },
                navigationIcon = {
                    IconButton(onClick = { if (nowPlayingId != null) nowPlayingId = null else onBack() }) {
                        Icon(Icons.AutoMirrored.Filled.ArrowBack, contentDescription = "Back")
                    }
                },
                actions = {
                    IconButton(onClick = onOpenSettings) { Icon(Icons.Default.Settings, contentDescription = "Player settings") }
                }
            )
        }
    ) { padding ->
        if (nowPlayingId != null) {
            YoutubePlayerWebView(videoId = nowPlayingId!!, modifier = Modifier.padding(padding).fillMaxSize())
        } else {
            Column(modifier = Modifier.padding(padding).fillMaxSize()) {
                OutlinedTextField(
                    value = searchQuery,
                    onValueChange = { viewModel.onSearchQueryChange(it) },
                    label = { Text("Search videos") },
                    leadingIcon = { Icon(Icons.Default.Search, null) },
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth().padding(16.dp)
                )
                when {
                    isLoading && videos.isEmpty() -> Box(modifier = Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
                        CircularProgressIndicator()
                    }
                    videos.isEmpty() -> Box(modifier = Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
                        Text("No videos found.", color = androidx.compose.ui.graphics.Color.Gray)
                    }
                    else -> LazyColumn(modifier = Modifier.fillMaxSize()) {
                        items(videos, key = { it.id }) { post ->
                            ListItem(
                                leadingContent = {
                                    if (post.imageUrl != null) {
                                        AsyncImage(
                                            model = post.imageUrl,
                                            contentDescription = post.content,
                                            modifier = Modifier.size(64.dp).clip(RoundedCornerShape(8.dp))
                                        )
                                    } else {
                                        Icon(Icons.Default.PlayCircle, null, modifier = Modifier.size(40.dp))
                                    }
                                },
                                headlineContent = { Text(post.content, maxLines = 2, fontWeight = FontWeight.Bold, fontSize = 13.sp) },
                                supportingContent = { Text(post.author, fontSize = 11.sp) },
                                modifier = Modifier.clickable { videoIdOf(post)?.let { nowPlayingId = it } }
                            )
                        }
                    }
                }
            }
        }
    }
}
