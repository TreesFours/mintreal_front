package com.example.mistreal_mini.ui.dashboard.components

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.pager.VerticalPager
import androidx.compose.foundation.pager.rememberPagerState
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.Place
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.hilt.navigation.compose.hiltViewModel
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.example.mistreal_mini.data.api.CameraProfileDto
import com.example.mistreal_mini.ui.dashboard.CamerasViewModel
import com.example.mistreal_mini.ui.util.CameraStreamPlayer
import kotlinx.coroutines.launch

/**
 * Live-cam discovery feed — a Reels-style full-screen vertical swipe
 * (one camera at a time, swipe up/down for the next/previous), replacing
 * the earlier plain scrollable list. [CameraStreamPlayer] is only ever
 * composed for the page the pager has actually settled on
 * ([VerticalPager]'s own beyond-bounds composition can still pre-compose a
 * neighbor for smooth scrolling, but gating the player itself on
 * `page == pagerState.currentPage` means that neighbor never starts its
 * WebView/ExoPlayer instance) — so at most one YouTube WebView or ExoPlayer
 * is ever alive at a time, not one per visible row like the old list.
 * Only YouTube and HLS streams are ever shown here — the only two formats
 * confirmed playable in this app (see CameraStreamPlayer.kt).
 */
@Composable
fun CamerasTabView(
    snackbarHostState: SnackbarHostState,
    viewModel: CamerasViewModel = hiltViewModel()
) {
    val cameras by viewModel.cameras.collectAsStateWithLifecycle()
    val isLoading by viewModel.isLoading.collectAsStateWithLifecycle()
    var showSubmitDialog by remember { mutableStateOf(false) }
    val coroutineScope = rememberCoroutineScope()

    LaunchedEffect(Unit) { viewModel.loadCameras() }

    LaunchedEffect(Unit) {
        viewModel.errorEvent.collect { error ->
            coroutineScope.launch { snackbarHostState.showSnackbar(error) }
        }
    }

    Box(modifier = Modifier.fillMaxSize().background(Color.Black)) {
        if (isLoading && cameras.isEmpty()) {
            Box(modifier = Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
                CircularProgressIndicator()
            }
        } else if (cameras.isEmpty()) {
            Column(
                modifier = Modifier.fillMaxSize().padding(32.dp),
                horizontalAlignment = Alignment.CenterHorizontally,
                verticalArrangement = Arrangement.Center
            ) {
                Icon(
                    Icons.Default.Place,
                    contentDescription = null,
                    tint = Color.White.copy(alpha = 0.4f),
                    modifier = Modifier.size(40.dp)
                )
                Spacer(modifier = Modifier.height(12.dp))
                Text(
                    "No live cameras yet",
                    color = Color.White,
                    fontWeight = FontWeight.Bold,
                    style = MaterialTheme.typography.titleMedium
                )
                Spacer(modifier = Modifier.height(6.dp))
                Text(
                    "Be the first to submit one below — it goes through a quick review before it shows up here.",
                    color = Color.White.copy(alpha = 0.6f),
                    style = MaterialTheme.typography.bodySmall,
                    textAlign = androidx.compose.ui.text.style.TextAlign.Center
                )
            }
        } else {
            val pagerState = rememberPagerState(pageCount = { cameras.size })
            LaunchedEffect(pagerState.currentPage, cameras.size) {
                viewModel.onPageViewed(pagerState.currentPage)
            }
            VerticalPager(state = pagerState, modifier = Modifier.fillMaxSize()) { page ->
                CameraPage(
                    camera = cameras[page],
                    isActive = page == pagerState.currentPage,
                    position = page + 1,
                    total = cameras.size
                )
            }
        }

        // The dialog hosting this screen already renders its own back
        // button + "WORLD CAMS" title above this Box, so only the one
        // action unique to this screen — submitting a new camera — floats
        // here, not a second redundant title row. Bottom-anchored (was
        // top-right), both to read as the screen's main CTA when the feed
        // is empty and to stay clear of the per-page title/location overlay
        // in CameraPage, which already occupies the bottom-left.
        Button(
            onClick = { showSubmitDialog = true },
            modifier = Modifier.align(Alignment.BottomEnd).padding(16.dp).navigationBarsPadding()
        ) {
            Icon(Icons.Default.Add, contentDescription = null, modifier = Modifier.size(18.dp))
            Spacer(modifier = Modifier.width(4.dp))
            Text("Submit")
        }
    }

    if (showSubmitDialog) {
        SubmitCameraDialog(
            isSubmitting = viewModel.isSubmitting.collectAsStateWithLifecycle().value,
            onDismiss = { showSubmitDialog = false },
            onSubmit = { title, location, streamUrl, streamType ->
                viewModel.submitCamera(title, location, streamUrl, streamType) { success ->
                    if (success) {
                        showSubmitDialog = false
                        coroutineScope.launch { snackbarHostState.showSnackbar("Submitted — it'll appear once reviewed.") }
                    }
                }
            }
        )
    }
}

@Composable
private fun CameraPage(camera: CameraProfileDto, isActive: Boolean, position: Int, total: Int) {
    Box(modifier = Modifier.fillMaxSize()) {
        if (isActive) {
            CameraStreamPlayer(
                streamUrl = camera.streamUrl,
                streamType = camera.streamType,
                modifier = Modifier.fillMaxSize()
            )
        } else {
            // Not yet the settled page — no player instance started here at all.
            Box(modifier = Modifier.fillMaxSize().background(Color.Black))
        }
        Box(
            modifier = Modifier
                .fillMaxWidth()
                .align(Alignment.BottomStart)
                .background(Brush.verticalGradient(listOf(Color.Transparent, Color.Black.copy(alpha = 0.75f))))
                .padding(20.dp)
                .navigationBarsPadding()
        ) {
            Column {
                Text(
                    "$position / $total",
                    color = Color.White.copy(alpha = 0.7f),
                    style = MaterialTheme.typography.labelSmall,
                    fontWeight = FontWeight.Bold
                )
                Spacer(modifier = Modifier.height(4.dp))
                Text(camera.title, color = Color.White, fontWeight = FontWeight.Bold, style = MaterialTheme.typography.titleMedium)
                if (!camera.location.isNullOrBlank()) {
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Icon(Icons.Default.Place, null, tint = Color.White.copy(alpha = 0.8f), modifier = Modifier.size(14.dp))
                        Spacer(modifier = Modifier.width(4.dp))
                        Text(camera.location, color = Color.White.copy(alpha = 0.8f), style = MaterialTheme.typography.labelSmall)
                    }
                }
                // Required by Windy's free-tier terms — this app must credit
                // Windy as the image source wherever one of these is shown.
                if (!camera.attribution.isNullOrBlank()) {
                    Text(
                        "Source: ${camera.attribution}",
                        color = Color.White.copy(alpha = 0.5f),
                        style = MaterialTheme.typography.labelSmall
                    )
                }
            }
        }
    }
}

@Composable
private fun SubmitCameraDialog(
    isSubmitting: Boolean,
    onDismiss: () -> Unit,
    onSubmit: (title: String, location: String?, streamUrl: String, streamType: String) -> Unit
) {
    var title by remember { mutableStateOf("") }
    var location by remember { mutableStateOf("") }
    var streamUrl by remember { mutableStateOf("") }
    var streamType by remember { mutableStateOf("youtube") }

    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text("Submit a Camera") },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                OutlinedTextField(value = title, onValueChange = { title = it }, label = { Text("Title") }, singleLine = true, modifier = Modifier.fillMaxWidth())
                OutlinedTextField(value = location, onValueChange = { location = it }, label = { Text("Location (optional)") }, singleLine = true, modifier = Modifier.fillMaxWidth())
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    FilterChip(selected = streamType == "youtube", onClick = { streamType = "youtube" }, label = { Text("YouTube") })
                    FilterChip(selected = streamType == "hls", onClick = { streamType = "hls" }, label = { Text("HLS (.m3u8)") })
                }
                OutlinedTextField(
                    value = streamUrl, onValueChange = { streamUrl = it },
                    label = { Text(if (streamType == "youtube") "YouTube URL" else "HLS stream URL (.m3u8)") },
                    singleLine = true, modifier = Modifier.fillMaxWidth()
                )
                Text(
                    "Only YouTube and HLS (.m3u8) streams can be played — RTSP and other formats aren't supported.",
                    style = MaterialTheme.typography.labelSmall,
                    color = Color.Gray
                )
            }
        },
        confirmButton = {
            Button(
                enabled = title.isNotBlank() && streamUrl.isNotBlank() && !isSubmitting,
                onClick = { onSubmit(title, location.ifBlank { null }, streamUrl, streamType) }
            ) {
                if (isSubmitting) CircularProgressIndicator(modifier = Modifier.size(16.dp), strokeWidth = 2.dp) else Text("Submit")
            }
        },
        dismissButton = { TextButton(onClick = onDismiss) { Text("Cancel") } }
    )
}
