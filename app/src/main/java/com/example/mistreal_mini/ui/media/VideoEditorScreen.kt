package com.example.mistreal_mini.ui.media

import android.net.Uri
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.filled.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.unit.dp
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties
import com.example.mistreal_mini.ui.util.VideoPlayer
import com.example.mistreal_mini.util.MediaEditorUtil
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

private data class EditorClip(
    val uri: Uri,
    val durationMs: Long,
    // null = use the whole clip; otherwise [start, end] within durationMs.
    val trimRange: Pair<Long, Long>? = null
)

/**
 * Reachable from the Intelligence feed's own top row (next to the player
 * icon), standalone from chat/camera attachment editing — real multi-clip
 * combine on top of what already existed scattered through the chat
 * attachment editor (trim, crop, stickers, audio mux). No crossfade/
 * transition between clips yet (noted inline below, a real separate
 * piece of work) and no AI-assist step yet (there's no initial-prompt
 * nav arg into Chat to hand off to honestly, so this version doesn't
 * pretend to have one).
 */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun VideoEditorScreen(onBack: () -> Unit) {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    val snackbarHostState = remember { SnackbarHostState() }

    val clips = remember { mutableStateListOf<EditorClip>() }
    var trimTarget by remember { mutableStateOf<EditorClip?>(null) }
    var isProcessing by remember { mutableStateOf(false) }
    var processingStep by remember { mutableStateOf("") }
    var resultUri by remember { mutableStateOf<Uri?>(null) }
    var isSaving by remember { mutableStateOf(false) }

    val pickerLauncher = rememberLauncherForActivityResult(ActivityResultContracts.GetMultipleContents()) { uris ->
        scope.launch {
            uris.forEach { uri ->
                val duration = withContext(Dispatchers.IO) { MediaEditorUtil.getVideoDurationMs(context, uri) }
                clips.add(EditorClip(uri, duration))
            }
        }
    }

    Scaffold(
        topBar = {
            TopAppBar(
                title = { Text("Video Editor") },
                navigationIcon = { IconButton(onClick = onBack) { Icon(Icons.AutoMirrored.Filled.ArrowBack, "Back") } }
            )
        },
        snackbarHost = { SnackbarHost(snackbarHostState) }
    ) { padding ->
        Column(modifier = Modifier.padding(padding).fillMaxSize()) {
            if (resultUri != null) {
                Box(modifier = Modifier.weight(1f).fillMaxWidth()) {
                    VideoPlayer(videoUrl = resultUri.toString(), modifier = Modifier.fillMaxSize())
                }
                Row(
                    modifier = Modifier.fillMaxWidth().padding(16.dp),
                    horizontalArrangement = Arrangement.spacedBy(12.dp)
                ) {
                    OutlinedButton(onClick = { resultUri = null }, modifier = Modifier.weight(1f)) {
                        Text("Edit again")
                    }
                    Button(
                        onClick = {
                            scope.launch {
                                isSaving = true
                                val saved = MediaEditorUtil.saveToGallery(context, resultUri!!, isVideo = true)
                                isSaving = false
                                snackbarHostState.showSnackbar(if (saved != null) "Saved to gallery." else "Couldn't save — try again.")
                            }
                        },
                        enabled = !isSaving,
                        modifier = Modifier.weight(1f)
                    ) {
                        if (isSaving) CircularProgressIndicator(modifier = Modifier.size(18.dp), strokeWidth = 2.dp)
                        else Text("Save to gallery")
                    }
                }
            } else {
                if (clips.isEmpty()) {
                    Box(modifier = Modifier.weight(1f).fillMaxWidth(), contentAlignment = Alignment.Center) {
                        Column(horizontalAlignment = Alignment.CenterHorizontally) {
                            Icon(Icons.Default.VideoLibrary, null, modifier = Modifier.size(48.dp), tint = Color.Gray)
                            Spacer(modifier = Modifier.height(12.dp))
                            Text("Pick clips to trim and combine", color = Color.Gray)
                        }
                    }
                } else {
                    LazyColumn(
                        modifier = Modifier.weight(1f).fillMaxWidth(),
                        contentPadding = PaddingValues(16.dp),
                        verticalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        items(clips, key = { it.uri }) { clip ->
                            val index = clips.indexOf(clip)
                            ClipRow(
                                clip = clip,
                                position = index + 1,
                                canMoveUp = index > 0,
                                canMoveDown = index < clips.size - 1,
                                onMoveUp = { clips.removeAt(index); clips.add(index - 1, clip) },
                                onMoveDown = { clips.removeAt(index); clips.add(index + 1, clip) },
                                onTrim = { trimTarget = clip },
                                onRemove = { clips.removeAt(index) }
                            )
                        }
                    }
                }

                Row(
                    modifier = Modifier.fillMaxWidth().padding(16.dp),
                    horizontalArrangement = Arrangement.spacedBy(12.dp)
                ) {
                    OutlinedButton(onClick = { pickerLauncher.launch("video/*") }, modifier = Modifier.weight(1f)) {
                        Icon(Icons.Default.Add, null, modifier = Modifier.size(18.dp))
                        Spacer(modifier = Modifier.width(6.dp))
                        Text("Add clips")
                    }
                    Button(
                        onClick = {
                            scope.launch {
                                isProcessing = true
                                try {
                                    val orderedUris = clips.map { clip ->
                                        val range = clip.trimRange
                                        if (range != null) {
                                            processingStep = "Trimming clip…"
                                            MediaEditorUtil.trimVideo(context, clip.uri, range.first, range.second) ?: clip.uri
                                        } else clip.uri
                                    }
                                    processingStep = "Combining…"
                                    val combined = MediaEditorUtil.combineVideos(context, orderedUris)
                                    if (combined != null) {
                                        resultUri = combined
                                    } else {
                                        snackbarHostState.showSnackbar("Couldn't combine these clips — try again.")
                                    }
                                } finally {
                                    isProcessing = false
                                    processingStep = ""
                                }
                            }
                        },
                        enabled = clips.isNotEmpty() && !isProcessing,
                        modifier = Modifier.weight(1f)
                    ) {
                        if (isProcessing) {
                            CircularProgressIndicator(modifier = Modifier.size(18.dp), strokeWidth = 2.dp, color = Color.White)
                        } else {
                            Text(if (clips.size > 1) "Combine" else "Export")
                        }
                    }
                }
                if (isProcessing && processingStep.isNotEmpty()) {
                    Text(
                        processingStep,
                        color = Color.Gray,
                        style = MaterialTheme.typography.labelSmall,
                        modifier = Modifier.padding(horizontal = 16.dp, vertical = 4.dp)
                    )
                }
            }
        }
    }

    trimTarget?.let { clip ->
        Dialog(onDismissRequest = { trimTarget = null }, properties = DialogProperties(usePlatformDefaultWidth = false)) {
            Surface(modifier = Modifier.fillMaxSize(), color = Color.Black) {
                ClipTrimEditor(
                    clip = clip,
                    onCancel = { trimTarget = null },
                    onConfirm = { start, end ->
                        val index = clips.indexOf(clip)
                        if (index != -1) clips[index] = clip.copy(trimRange = start to end)
                        trimTarget = null
                    }
                )
            }
        }
    }
}

@Composable
private fun ClipRow(
    clip: EditorClip,
    position: Int,
    canMoveUp: Boolean,
    canMoveDown: Boolean,
    onMoveUp: () -> Unit,
    onMoveDown: () -> Unit,
    onTrim: () -> Unit,
    onRemove: () -> Unit
) {
    Card(shape = RoundedCornerShape(12.dp)) {
        Row(
            modifier = Modifier.fillMaxWidth().padding(12.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            Column(horizontalAlignment = Alignment.CenterHorizontally) {
                IconButton(onClick = onMoveUp, enabled = canMoveUp, modifier = Modifier.size(32.dp)) {
                    Icon(Icons.Default.KeyboardArrowUp, "Move up")
                }
                IconButton(onClick = onMoveDown, enabled = canMoveDown, modifier = Modifier.size(32.dp)) {
                    Icon(Icons.Default.KeyboardArrowDown, "Move down")
                }
            }
            Spacer(modifier = Modifier.width(8.dp))
            Column(modifier = Modifier.weight(1f)) {
                Text("Clip $position", fontWeight = androidx.compose.ui.text.font.FontWeight.Bold, style = MaterialTheme.typography.bodyMedium)
                val range = clip.trimRange
                val label = if (range != null) {
                    "${formatMs(range.second - range.first)} (trimmed from ${formatMs(clip.durationMs)})"
                } else {
                    formatMs(clip.durationMs)
                }
                Text(label, color = Color.Gray, style = MaterialTheme.typography.labelSmall)
            }
            IconButton(onClick = onTrim) { Icon(Icons.Default.ContentCut, "Trim") }
            IconButton(onClick = onRemove) { Icon(Icons.Default.Delete, "Remove", tint = MaterialTheme.colorScheme.error) }
        }
    }
}

@Composable
private fun ClipTrimEditor(clip: EditorClip, onCancel: () -> Unit, onConfirm: (Long, Long) -> Unit) {
    val duration = clip.durationMs.coerceAtLeast(1L)
    val initial = clip.trimRange?.let { (it.first.toFloat() / duration)..(it.second.toFloat() / duration) } ?: 0f..1f
    var range by remember { mutableStateOf(initial) }

    Column(modifier = Modifier.fillMaxSize()) {
        Box(modifier = Modifier.weight(1f)) {
            VideoPlayer(videoUrl = clip.uri.toString(), modifier = Modifier.fillMaxSize())
        }
        Column(modifier = Modifier.padding(16.dp)) {
            Text(
                "${formatMs((range.start * duration).toLong())} – ${formatMs((range.endInclusive * duration).toLong())} / ${formatMs(duration)}",
                color = Color.White
            )
            RangeSlider(value = range, onValueChange = { range = it }, valueRange = 0f..1f)
            Row(
                horizontalArrangement = Arrangement.spacedBy(24.dp, Alignment.CenterHorizontally),
                modifier = Modifier.fillMaxWidth().padding(top = 8.dp)
            ) {
                TextButton(onClick = onCancel) { Text("Cancel", color = Color.Gray) }
                Button(onClick = { onConfirm((range.start * duration).toLong(), (range.endInclusive * duration).toLong()) }) {
                    Text("Apply")
                }
            }
        }
    }
}

private fun formatMs(ms: Long): String {
    val totalSeconds = ms / 1000
    val minutes = totalSeconds / 60
    val seconds = totalSeconds % 60
    return "%d:%02d".format(minutes, seconds)
}
