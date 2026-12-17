package com.example.mistreal_mini.ui.liveavatar

import android.Manifest
import android.content.pm.PackageManager
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.*
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.CallEnd
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.unit.dp
import androidx.core.content.ContextCompat
import androidx.hilt.navigation.compose.hiltViewModel
import com.example.mistreal_mini.ui.chat.ChatViewModel
import io.livekit.android.compose.local.RoomScope
import io.livekit.android.compose.state.rememberTracks
import io.livekit.android.compose.ui.VideoTrackView
import kotlinx.coroutines.launch

/**
 * Video-avatar counterpart to LiveAiScreen's turn-based voice chat --
 * same listen -> chat-pipeline loop (ChatViewModel.startAvatarMode, reusing
 * ScribeManager exactly like plain voice mode does), but the reply is sent
 * as TEXT to HeyGen (liveAvatarRoutes.ts) instead of synthesized locally,
 * and the avatar's own voice + lip-synced video plays back via a direct
 * LiveKit WebRTC connection (LiveAvatarViewModel owns that session).
 *
 * Pro-gated server-side (same 'ai_pro' addon as Veo) or BYOK (a saved
 * HeyGen key under the "video_avatar" provider capability) -- a non-Pro,
 * non-BYOK user gets a clear error from session/start rather than a silent
 * failure, surfaced via the snackbar below.
 */
@Composable
fun LiveAvatarScreen(
    onBack: () -> Unit,
    chatViewModel: ChatViewModel = hiltViewModel(),
    avatarViewModel: LiveAvatarViewModel = hiltViewModel()
) {
    val context = LocalContext.current
    var missingPermission by remember { mutableStateOf(false) }
    val session by avatarViewModel.session.collectAsState()
    val isSpeaking by avatarViewModel.isSpeaking.collectAsState()
    val isLoading by chatViewModel.isLoading
    val pendingReply by chatViewModel.pendingAvatarReply.collectAsState()
    val snackbarHostState = remember { SnackbarHostState() }
    val coroutineScope = rememberCoroutineScope()

    val permissionLauncher = rememberLauncherForActivityResult(ActivityResultContracts.RequestPermission()) { granted ->
        if (granted) chatViewModel.startAvatarMode() else missingPermission = true
    }

    LaunchedEffect(Unit) {
        avatarViewModel.start()
        val hasMic = ContextCompat.checkSelfPermission(context, Manifest.permission.RECORD_AUDIO) == PackageManager.PERMISSION_GRANTED
        if (hasMic) chatViewModel.startAvatarMode() else permissionLauncher.launch(Manifest.permission.RECORD_AUDIO)
    }

    // Each chat turn's reply gets forwarded to HeyGen as text (not spoken
    // locally -- see ChatViewModel's isAvatarModeActive branch); the mic
    // only re-arms once the avatar's estimated speaking time elapses.
    LaunchedEffect(pendingReply) {
        val text = pendingReply ?: return@LaunchedEffect
        chatViewModel.consumePendingAvatarReply()
        avatarViewModel.sendTurn(text) { chatViewModel.onAvatarSpeechFinished() }
    }

    LaunchedEffect(Unit) {
        avatarViewModel.errorEvent.collect { error ->
            coroutineScope.launch { snackbarHostState.showSnackbar(error) }
        }
    }

    DisposableEffect(Unit) {
        onDispose {
            chatViewModel.stopAvatarMode()
            avatarViewModel.end()
        }
    }

    Scaffold(snackbarHost = { SnackbarHost(snackbarHostState) }) { padding ->
        Box(modifier = Modifier.padding(padding).fillMaxSize().background(Color.Black)) {
            val currentSession = session
            when {
                missingPermission -> {
                    Column(
                        modifier = Modifier.align(Alignment.Center).padding(24.dp),
                        horizontalAlignment = Alignment.CenterHorizontally
                    ) {
                        Text("Microphone access is required for Live Avatar.", color = Color.White, textAlign = androidx.compose.ui.text.style.TextAlign.Center)
                        Spacer(modifier = Modifier.height(16.dp))
                        Button(onClick = onBack) { Text("Back") }
                    }
                }
                currentSession == null -> {
                    Box(modifier = Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
                        CircularProgressIndicator(color = Color.White)
                    }
                }
                else -> {
                    // audio/video = false: this client only SUBSCRIBES to the
                    // avatar's track, it never publishes its own mic/camera
                    // into this room -- speech input goes through ScribeManager
                    // + the normal chat pipeline instead, same as plain voice mode.
                    RoomScope(
                        url = currentSession.liveKitUrl,
                        token = currentSession.liveKitToken,
                        audio = false,
                        video = false,
                        connect = true
                    ) {
                        val trackRefs by rememberTracks()
                        val avatarTrack = trackRefs.firstOrNull()
                        if (avatarTrack != null) {
                            VideoTrackView(trackReference = avatarTrack, modifier = Modifier.fillMaxSize())
                        } else {
                            Box(modifier = Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
                                CircularProgressIndicator(color = Color.White)
                            }
                        }
                    }

                    val statusText = when {
                        isLoading -> "Thinking…"
                        isSpeaking -> "Speaking…"
                        else -> "Listening…"
                    }
                    Box(
                        modifier = Modifier.align(Alignment.TopCenter).padding(top = 24.dp)
                            .background(Color.Black.copy(alpha = 0.5f), shape = androidx.compose.foundation.shape.RoundedCornerShape(20.dp))
                            .padding(horizontal = 16.dp, vertical = 8.dp)
                    ) {
                        Text(statusText, color = Color.White, style = MaterialTheme.typography.labelLarge)
                    }

                    FloatingActionButton(
                        onClick = { chatViewModel.stopAvatarMode(); avatarViewModel.end(); onBack() },
                        containerColor = MaterialTheme.colorScheme.error,
                        modifier = Modifier.align(Alignment.BottomCenter).padding(32.dp)
                    ) {
                        Icon(Icons.Default.CallEnd, contentDescription = "End video avatar chat")
                    }
                }
            }
        }
    }
}
