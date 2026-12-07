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
import androidx.compose.material.icons.filled.PlayCircle
import androidx.compose.material.icons.filled.Search
import androidx.compose.material.icons.filled.Settings
import androidx.compose.material3.*
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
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

/**
 * Dedicated player screen -- shows everything already on the phone (local
 * video + audio, via MediaStore) alongside the cached curated YouTube set,
 * one unified list. Same single-screen+callback shape as BrowserScreen,
 * reachable from a button in Socials and the Intelligence feed, not
 * injected into either feed itself.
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
    val videos = viewModel.filteredVideos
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
                OutlinedTextField(
                    value = searchQuery,
                    onValueChange = { viewModel.onSearchQueryChange(it) },
                    label = { Text("Search videos & music") },
                    leadingIcon = { Icon(Icons.Default.Search, null) },
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth().padding(16.dp)
                )
                when {
                    isLoading && videos.isEmpty() -> Box(modifier = Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
                        CircularProgressIndicator()
                    }
                    videos.isEmpty() -> Box(modifier = Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
                        Text("No videos found.", color = Color.Gray)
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
                                supportingContent = { Text("${post.platformDisplayName ?: post.platform} • ${post.author}", fontSize = 11.sp) },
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
