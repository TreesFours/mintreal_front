package com.example.mistreal_mini.ui.player

import android.Manifest
import android.content.pm.PackageManager
import android.os.Build
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.filled.MusicNote
import androidx.compose.material.icons.filled.PlayCircle
import androidx.compose.material.icons.filled.Search
import androidx.compose.material.icons.filled.Settings
import androidx.compose.material.icons.filled.SmartDisplay
import androidx.compose.material3.*
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.core.content.ContextCompat
import androidx.hilt.navigation.compose.hiltViewModel
import coil.compose.AsyncImage
import com.example.mistreal_mini.data.model.SocialPost
import com.example.mistreal_mini.ui.util.VideoPlayer
import com.example.mistreal_mini.ui.util.YoutubePlayerWebView

private fun videoIdOf(post: SocialPost): String? =
    post.sourceUrl?.takeIf { it.startsWith("youtube://") }?.removePrefix("youtube://")

private fun mediaReadPermissions(): Array<String> =
    if (Build.VERSION.SDK_INT >= 33) {
        arrayOf(Manifest.permission.READ_MEDIA_VIDEO, Manifest.permission.READ_MEDIA_AUDIO)
    } else {
        arrayOf(Manifest.permission.READ_EXTERNAL_STORAGE)
    }

// Matches the platform values LocalMediaScanner/InfoRepository.getYoutubeVideos
// already tag each SocialPost with -- one real category per source, so
// "local videos", "local music", and "YouTube" never get mixed into one
// undifferentiated list the way they used to.
private enum class PlayerTab(val label: String, val platform: String) {
    LOCAL_VIDEO("VIDEOS", "local_video"),
    LOCAL_MUSIC("MUSIC", "local_audio"),
    YOUTUBE("YOUTUBE", "youtube")
}

/**
 * Dedicated player screen -- shows everything already on the phone (local
 * video + audio, via MediaStore) alongside the cached curated YouTube set,
 * split into three clearly-separated tabs instead of one mixed list. Same
 * single-screen+callback shape as BrowserScreen, reachable from a button
 * in the Intelligence feed (the only entry point now -- Socials had a
 * second, redundant one, removed).
 */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun PlayerScreen(
    initialVideoId: String? = null,
    onBack: () -> Unit,
    onOpenSettings: () -> Unit,
    viewModel: PlayerViewModel = hiltViewModel()
) {
    val context = LocalContext.current
    var nowPlayingId by remember { mutableStateOf(initialVideoId) }
    var nowPlayingLocalUrl by remember { mutableStateOf<String?>(null) }
    var selectedTab by remember { mutableIntStateOf(if (initialVideoId != null) PlayerTab.YOUTUBE.ordinal else 0) }
    val allVideos = viewModel.filteredVideos
    val isLoading by viewModel.isLoading
    val searchQuery by viewModel.searchQuery

    val requiredPermissions = remember { mediaReadPermissions() }
    var hasMediaPermission by remember {
        mutableStateOf(requiredPermissions.all { ContextCompat.checkSelfPermission(context, it) == PackageManager.PERMISSION_GRANTED })
    }
    val mediaPermissionLauncher = rememberLauncherForActivityResult(ActivityResultContracts.RequestMultiplePermissions()) { results ->
        hasMediaPermission = results.values.all { it }
    }
    LaunchedEffect(Unit) {
        if (!hasMediaPermission) mediaPermissionLauncher.launch(requiredPermissions)
    }
    LaunchedEffect(hasMediaPermission) {
        if (hasMediaPermission) viewModel.loadLocalMedia()
    }

    val isPlaying = nowPlayingId != null || nowPlayingLocalUrl != null

    Scaffold(
        topBar = {
            TopAppBar(
                title = { Text(if (isPlaying) "NOW PLAYING" else "PLAYER") },
                navigationIcon = {
                    IconButton(onClick = {
                        if (isPlaying) {
                            nowPlayingId = null
                            nowPlayingLocalUrl = null
                        } else onBack()
                    }) {
                        Icon(Icons.AutoMirrored.Filled.ArrowBack, contentDescription = "Back")
                    }
                },
                actions = {
                    IconButton(onClick = onOpenSettings) { Icon(Icons.Default.Settings, contentDescription = "Player settings") }
                }
            )
        }
    ) { padding ->
        when {
            nowPlayingId != null -> YoutubePlayerWebView(videoId = nowPlayingId!!, modifier = Modifier.padding(padding).fillMaxSize())
            nowPlayingLocalUrl != null -> VideoPlayer(videoUrl = nowPlayingLocalUrl!!, modifier = Modifier.padding(padding).fillMaxSize())
            else -> Column(modifier = Modifier.padding(padding).fillMaxSize()) {
                if (!hasMediaPermission) {
                    Surface(
                        modifier = Modifier.fillMaxWidth().padding(16.dp),
                        color = MaterialTheme.colorScheme.surfaceVariant,
                        shape = RoundedCornerShape(8.dp)
                    ) {
                        Column(modifier = Modifier.padding(16.dp)) {
                            Text("Grant media access to see videos and music already on this phone here too.", style = MaterialTheme.typography.bodySmall)
                            Spacer(modifier = Modifier.height(8.dp))
                            Button(onClick = { mediaPermissionLauncher.launch(requiredPermissions) }) {
                                Text("Grant Access")
                            }
                        }
                    }
                }
                val isSearchingLive by viewModel.isSearchingLive
                OutlinedTextField(
                    value = searchQuery,
                    onValueChange = { viewModel.onSearchQueryChange(it) },
                    label = { Text("Search videos & music") },
                    leadingIcon = { Icon(Icons.Default.Search, null) },
                    trailingIcon = {
                        // Typing alone only filters what's already loaded
                        // (free). Tapping this also runs a real live
                        // YouTube search (search.list, real quota cost) --
                        // explicit, not on every keystroke.
                        if (isSearchingLive) {
                            CircularProgressIndicator(modifier = Modifier.size(20.dp), strokeWidth = 2.dp)
                        } else if (searchQuery.isNotBlank()) {
                            IconButton(onClick = { viewModel.searchYoutubeLive() }) {
                                Icon(Icons.Default.Search, contentDescription = "Search YouTube live")
                            }
                        }
                    },
                    singleLine = true,
                    keyboardOptions = androidx.compose.foundation.text.KeyboardOptions(imeAction = androidx.compose.ui.text.input.ImeAction.Search),
                    keyboardActions = androidx.compose.foundation.text.KeyboardActions(onSearch = { viewModel.searchYoutubeLive() }),
                    modifier = Modifier.fillMaxWidth().padding(16.dp)
                )
                TabRow(selectedTabIndex = selectedTab) {
                    PlayerTab.entries.forEachIndexed { index, tab ->
                        val count = allVideos.count { it.platform == tab.platform }
                        Tab(
                            selected = selectedTab == index,
                            onClick = { selectedTab = index },
                            text = { Text("${tab.label} ($count)", fontSize = 11.sp) }
                        )
                    }
                }
                val tab = PlayerTab.entries[selectedTab]
                val tabVideos = allVideos.filter { it.platform == tab.platform }
                when {
                    isLoading && tabVideos.isEmpty() -> Box(modifier = Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
                        CircularProgressIndicator()
                    }
                    tabVideos.isEmpty() -> Box(modifier = Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
                        Text(
                            when (tab) {
                                PlayerTab.LOCAL_VIDEO -> "No local videos found on this device."
                                PlayerTab.LOCAL_MUSIC -> "No local music found on this device."
                                PlayerTab.YOUTUBE -> "No cached YouTube videos yet -- check back after the next refresh, or confirm it's enabled under Settings > SOCIAL."
                            },
                            color = Color.Gray,
                            modifier = Modifier.padding(32.dp),
                            style = MaterialTheme.typography.bodyMedium
                        )
                    }
                    else -> LazyColumn(modifier = Modifier.fillMaxSize()) {
                        items(tabVideos, key = { it.id }) { post ->
                            ListItem(
                                leadingContent = {
                                    if (post.imageUrl != null) {
                                        AsyncImage(
                                            model = post.imageUrl,
                                            contentDescription = post.content,
                                            modifier = Modifier.size(64.dp).clip(RoundedCornerShape(8.dp))
                                        )
                                    } else {
                                        Icon(
                                            if (tab == PlayerTab.LOCAL_MUSIC) Icons.Default.MusicNote else Icons.Default.SmartDisplay,
                                            null, modifier = Modifier.size(40.dp)
                                        )
                                    }
                                },
                                headlineContent = { Text(post.content, maxLines = 2, fontWeight = FontWeight.Bold, fontSize = 13.sp) },
                                supportingContent = { Text(post.author, fontSize = 11.sp) },
                                modifier = Modifier.clickable {
                                    val youtubeId = videoIdOf(post)
                                    if (youtubeId != null) {
                                        nowPlayingId = youtubeId
                                    } else if (post.sourceUrl != null) {
                                        nowPlayingLocalUrl = post.sourceUrl
                                    }
                                }
                            )
                        }
                    }
                }
            }
        }
    }
}
