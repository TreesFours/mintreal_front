package com.example.mistreal_mini.ui.liveai

import android.Manifest
import android.content.pm.PackageManager
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.layout.*
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.CallEnd
import androidx.compose.material.icons.filled.Mic
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.unit.dp
import androidx.core.content.ContextCompat
import androidx.hilt.navigation.compose.hiltViewModel
import com.example.mistreal_mini.ui.chat.ChatViewModel

/**
 * Turn-based voice conversation with the AI -- record -> on-device transcribe
 * -> send through the normal chat pipeline -> hear the reply -> auto-resume
 * listening. Replaces the old raw-audio relay to Gemini's Live API (removed
 * along with liveAiRelayService.ts/the old LiveAiViewModel) -- OpenRouter has
 * no bidirectional-audio-streaming API at all, for any model, so this is a
 * genuine back-and-forth, just turn-based instead of truly real-time.
 *
 * No live camera feed here (the old screen's CameraX/sendVideoFrame pipeline
 * was specifically for Gemini Live's video channel, which has no equivalent
 * on the new path) -- a photo can still be discussed through the normal chat
 * attach flow if needed, just not as a continuous video stream.
 */
@Composable
fun LiveAiScreen(onBack: () -> Unit, viewModel: ChatViewModel = hiltViewModel()) {
    val context = LocalContext.current
    var missingPermission by remember { mutableStateOf(false) }
    val isLiveVoiceModeActive by viewModel.isLiveVoiceModeActive
    val isLoading by viewModel.isLoading
    val scribeText by viewModel.scribeText.collectAsState()

    val permissionLauncher = rememberLauncherForActivityResult(ActivityResultContracts.RequestPermission()) { granted ->
        if (granted) viewModel.startLiveVoiceMode() else missingPermission = true
    }

    LaunchedEffect(Unit) {
        val hasMic = ContextCompat.checkSelfPermission(context, Manifest.permission.RECORD_AUDIO) == PackageManager.PERMISSION_GRANTED
        if (hasMic) viewModel.startLiveVoiceMode() else permissionLauncher.launch(Manifest.permission.RECORD_AUDIO)
    }

    // Leaving this screen always ends the session -- same "no backgroundable
    // mode" behavior the old Live AI screen had.
    DisposableEffect(Unit) {
        onDispose { viewModel.stopLiveVoiceMode() }
    }

    Scaffold { padding ->
        Box(modifier = Modifier.padding(padding).fillMaxSize()) {
            if (missingPermission) {
                Column(
                    modifier = Modifier.align(Alignment.Center).padding(24.dp),
                    horizontalAlignment = Alignment.CenterHorizontally
                ) {
                    Text("Microphone access is required for voice chat.", textAlign = androidx.compose.ui.text.style.TextAlign.Center)
                    Spacer(modifier = Modifier.height(16.dp))
                    Button(onClick = onBack) { Text("Back") }
                }
            } else {
                Column(
                    modifier = Modifier.align(Alignment.Center).padding(24.dp),
                    horizontalAlignment = Alignment.CenterHorizontally
                ) {
                    // No separate "AI is speaking right now" signal exists --
                    // ChatViewModel doesn't track TTS playback state, just
                    // whether a chat request is in flight. "Listening…" also
                    // covers the brief window where the reply is actually
                    // playing, since the mic itself only re-activates once
                    // onVoiceNotePlaybackFinished() fires.
                    val statusText = when {
                        isLoading -> "Thinking…"
                        isLiveVoiceModeActive -> "Listening…"
                        else -> "Starting…"
                    }
                    Icon(Icons.Default.Mic, null, modifier = Modifier.size(64.dp), tint = MaterialTheme.colorScheme.primary)
                    Spacer(modifier = Modifier.height(16.dp))
                    Text(statusText, style = MaterialTheme.typography.titleMedium)
                    if (scribeText.isNotBlank() && !isLoading) {
                        Spacer(modifier = Modifier.height(12.dp))
                        Text(scribeText, style = MaterialTheme.typography.bodyMedium, textAlign = androidx.compose.ui.text.style.TextAlign.Center)
                    }
                }
                FloatingActionButton(
                    onClick = { viewModel.stopLiveVoiceMode(); onBack() },
                    containerColor = MaterialTheme.colorScheme.error,
                    modifier = Modifier.align(Alignment.BottomCenter).padding(32.dp)
                ) {
                    Icon(Icons.Default.CallEnd, contentDescription = "End voice chat")
                }
            }
        }
    }
}
