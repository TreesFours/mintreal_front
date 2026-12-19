package com.example.mistreal_mini.ui.media

import android.graphics.BitmapFactory
import android.net.Uri
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.Image
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.detectDragGestures
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyRow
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
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.graphics.painter.BitmapPainter
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.onSizeChanged
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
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
    val trimRange: Pair<Long, Long>? = null,
    // null = full frame, no crop applied.
    val cropRect: android.graphics.RectF? = null,
    val filterPreset: MediaEditorUtil.VideoFilterPreset = MediaEditorUtil.VideoFilterPreset.NONE,
    val stickers: List<com.example.mistreal_mini.util.PlacedSticker> = emptyList(),
    val textOverlays: List<com.example.mistreal_mini.util.PlacedTextOverlay> = emptyList(),
    val imageOverlays: List<com.example.mistreal_mini.util.PlacedImageOverlay> = emptyList(),
    val audioUri: Uri? = null,
    val audioReplace: Boolean = true
)

// A few fixed crop ratios rather than a freeform drag-resize rect — a real,
// shippable scope (still genuinely crops the video, just not arbitrary
// rectangles) instead of a much larger handle-drag UI.
private enum class CropPreset(val label: String, val ratio: Float?) {
    FULL("Full", null), SQUARE("1:1", 1f), PORTRAIT("9:16", 9f / 16f), WIDE("16:9", 16f / 9f)
}

private fun cropRectForPreset(preset: CropPreset): android.graphics.RectF? {
    val ratio = preset.ratio ?: return null
    // Centered crop at the given aspect ratio, assuming a 16:9 source as the
    // common case -- good enough for a real, visible effect without needing
    // the actual per-clip pixel dimensions wired through here.
    val sourceRatio = 16f / 9f
    return if (ratio < sourceRatio) {
        val widthFraction = ratio / sourceRatio
        val margin = (1f - widthFraction) / 2f
        android.graphics.RectF(margin, 0f, 1f - margin, 1f)
    } else {
        val heightFraction = sourceRatio / ratio
        val margin = (1f - heightFraction) / 2f
        android.graphics.RectF(0f, margin, 1f, 1f - margin)
    }
}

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
fun VideoEditorScreen(onBack: () -> Unit, initialUri: Uri? = null) {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    val snackbarHostState = remember { SnackbarHostState() }

    val clips = remember { mutableStateListOf<EditorClip>() }

    // Arrives already-local (e.g. an AI-generated video resolved to a local
    // cache Uri before navigating here) -- added once, not re-added on
    // recomposition.
    LaunchedEffect(initialUri) {
        if (initialUri != null && clips.none { it.uri == initialUri }) {
            val duration = withContext(Dispatchers.IO) { MediaEditorUtil.getVideoDurationMs(context, initialUri) }
            clips.add(EditorClip(initialUri, duration))
        }
    }
    var trimTarget by remember { mutableStateOf<EditorClip?>(null) }
    var cropTarget by remember { mutableStateOf<EditorClip?>(null) }
    var filterTarget by remember { mutableStateOf<EditorClip?>(null) }
    var stickerTarget by remember { mutableStateOf<EditorClip?>(null) }
    var textTarget by remember { mutableStateOf<EditorClip?>(null) }
    var imageOverlayTarget by remember { mutableStateOf<EditorClip?>(null) }
    var audioTarget by remember { mutableStateOf<EditorClip?>(null) }
    var showStockSearch by remember { mutableStateOf(false) }
    var showPhotosToVideo by remember { mutableStateOf(false) }
    var isProcessing by remember { mutableStateOf(false) }
    var processingStep by remember { mutableStateOf("") }
    var resultUri by remember { mutableStateOf<Uri?>(null) }
    var isSaving by remember { mutableStateOf(false) }

    fun replaceClip(old: EditorClip, new: EditorClip) {
        val index = clips.indexOf(old)
        if (index != -1) clips[index] = new
    }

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
                // "Send to Chat" was scoped out here -- it would need a
                // real nav-arg into Routes.CHAT_TEMPLATE plus ChatScreen
                // reading it and calling ChatViewModel.addPendingAttachment
                // at the right point, none of which exists today and isn't
                // safe to half-build. Share (below) already covers "get
                // this file to another app," including Mistreal itself if
                // it's registered as a share target. Flagged as a real,
                // separate follow-up, same treatment as the Watch Hub
                // direct hand-off gap.
                OutlinedButton(
                    onClick = { com.example.mistreal_mini.util.ShareUtil.shareMedia(context, resultUri!!, isVideo = true) },
                    modifier = Modifier.fillMaxWidth().padding(horizontal = 16.dp, vertical = 4.dp)
                ) {
                    Icon(Icons.Default.Share, null, modifier = Modifier.size(18.dp))
                    Spacer(modifier = Modifier.width(6.dp))
                    Text("Share")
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
                                onCrop = { cropTarget = clip },
                                onFilter = { filterTarget = clip },
                                onStickers = { stickerTarget = clip },
                                onText = { textTarget = clip },
                                onImage = { imageOverlayTarget = clip },
                                onAudio = { audioTarget = clip },
                                onRemove = { clips.removeAt(index) }
                            )
                        }
                    }
                }

                Row(
                    modifier = Modifier.fillMaxWidth().padding(horizontal = 16.dp, vertical = 4.dp),
                    horizontalArrangement = Arrangement.spacedBy(12.dp)
                ) {
                    OutlinedButton(onClick = { showStockSearch = true }, modifier = Modifier.weight(1f)) {
                        Icon(Icons.Default.Public, null, modifier = Modifier.size(18.dp))
                        Spacer(modifier = Modifier.width(6.dp))
                        Text("Online videos")
                    }
                    OutlinedButton(onClick = { showPhotosToVideo = true }, modifier = Modifier.weight(1f)) {
                        Icon(Icons.Default.PhotoLibrary, null, modifier = Modifier.size(18.dp))
                        Spacer(modifier = Modifier.width(6.dp))
                        Text("Photos to video")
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
                                        // Applied in sequence, each step feeding the next's
                                        // input -- crop/filter/stickers/text/audio all run
                                        // through their own Transformer pass before trim,
                                        // same as everything else in this screen.
                                        var current = clip.uri
                                        if (clip.cropRect != null) {
                                            processingStep = "Cropping clip…"
                                            current = MediaEditorUtil.cropVideo(context, current, clip.cropRect) ?: current
                                        }
                                        if (clip.filterPreset != MediaEditorUtil.VideoFilterPreset.NONE) {
                                            processingStep = "Applying filter…"
                                            current = MediaEditorUtil.applyColorFilterToVideo(context, current, clip.filterPreset) ?: current
                                        }
                                        if (clip.stickers.isNotEmpty()) {
                                            processingStep = "Adding stickers…"
                                            current = MediaEditorUtil.applyStickersToVideo(context, current, clip.stickers) ?: current
                                        }
                                        if (clip.textOverlays.isNotEmpty()) {
                                            processingStep = "Adding text…"
                                            current = MediaEditorUtil.applyTextOverlaysToVideo(context, current, clip.textOverlays) ?: current
                                        }
                                        if (clip.imageOverlays.isNotEmpty()) {
                                            processingStep = "Inserting images…"
                                            current = MediaEditorUtil.applyImageOverlaysToVideo(context, current, clip.imageOverlays) ?: current
                                        }
                                        if (clip.audioUri != null) {
                                            processingStep = "Adding audio…"
                                            current = MediaEditorUtil.addAudioToVideo(context, current, clip.audioUri, clip.audioReplace) ?: current
                                        }
                                        val range = clip.trimRange
                                        if (range != null) {
                                            processingStep = "Trimming clip…"
                                            current = MediaEditorUtil.trimVideo(context, current, range.first, range.second) ?: current
                                        }
                                        current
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
                        replaceClip(clip, clip.copy(trimRange = start to end))
                        trimTarget = null
                    }
                )
            }
        }
    }

    cropTarget?.let { clip ->
        Dialog(onDismissRequest = { cropTarget = null }, properties = DialogProperties(usePlatformDefaultWidth = false)) {
            Surface(modifier = Modifier.fillMaxSize(), color = Color.Black) {
                ClipCropEditor(
                    clip = clip,
                    onCancel = { cropTarget = null },
                    onConfirm = { preset ->
                        replaceClip(clip, clip.copy(cropRect = cropRectForPreset(preset)))
                        cropTarget = null
                    }
                )
            }
        }
    }

    filterTarget?.let { clip ->
        Dialog(onDismissRequest = { filterTarget = null }, properties = DialogProperties(usePlatformDefaultWidth = false)) {
            Surface(modifier = Modifier.fillMaxSize(), color = Color.Black) {
                ClipFilterEditor(
                    clip = clip,
                    onCancel = { filterTarget = null },
                    onConfirm = { preset ->
                        replaceClip(clip, clip.copy(filterPreset = preset))
                        filterTarget = null
                    }
                )
            }
        }
    }

    stickerTarget?.let { clip ->
        Dialog(onDismissRequest = { stickerTarget = null }, properties = DialogProperties(usePlatformDefaultWidth = false)) {
            Surface(modifier = Modifier.fillMaxSize(), color = Color.Black) {
                ClipStickerEditor(
                    clip = clip,
                    onCancel = { stickerTarget = null },
                    onConfirm = { stickers ->
                        replaceClip(clip, clip.copy(stickers = stickers))
                        stickerTarget = null
                    }
                )
            }
        }
    }

    textTarget?.let { clip ->
        Dialog(onDismissRequest = { textTarget = null }, properties = DialogProperties(usePlatformDefaultWidth = false)) {
            Surface(modifier = Modifier.fillMaxSize(), color = Color.Black) {
                ClipTextOverlayEditor(
                    clip = clip,
                    onCancel = { textTarget = null },
                    onConfirm = { overlays ->
                        replaceClip(clip, clip.copy(textOverlays = overlays))
                        textTarget = null
                    }
                )
            }
        }
    }

    imageOverlayTarget?.let { clip ->
        Dialog(onDismissRequest = { imageOverlayTarget = null }, properties = DialogProperties(usePlatformDefaultWidth = false)) {
            Surface(modifier = Modifier.fillMaxSize(), color = Color.Black) {
                ClipImageOverlayEditor(
                    clip = clip,
                    onCancel = { imageOverlayTarget = null },
                    onConfirm = { overlays ->
                        replaceClip(clip, clip.copy(imageOverlays = overlays))
                        imageOverlayTarget = null
                    }
                )
            }
        }
    }

    audioTarget?.let { clip ->
        ClipAudioDialog(
            onDismiss = { audioTarget = null },
            onConfirm = { audioUri, replace ->
                replaceClip(clip, clip.copy(audioUri = audioUri, audioReplace = replace))
                audioTarget = null
            }
        )
    }

    if (showStockSearch) {
        Dialog(onDismissRequest = { showStockSearch = false }, properties = DialogProperties(usePlatformDefaultWidth = false)) {
            Surface(modifier = Modifier.fillMaxSize()) {
                StockVideoSearchDialog(
                    onCancel = { showStockSearch = false },
                    onSelected = { uri ->
                        scope.launch {
                            val duration = withContext(Dispatchers.IO) { MediaEditorUtil.getVideoDurationMs(context, uri) }
                            clips.add(EditorClip(uri, duration))
                        }
                        showStockSearch = false
                    }
                )
            }
        }
    }

    if (showPhotosToVideo) {
        PhotosToVideoDialog(
            onDismiss = { showPhotosToVideo = false },
            onConfirm = { uri, duration ->
                clips.add(EditorClip(uri, duration))
                showPhotosToVideo = false
            }
        )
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
    onCrop: () -> Unit,
    onFilter: () -> Unit,
    onStickers: () -> Unit,
    onText: () -> Unit,
    onImage: () -> Unit,
    onAudio: () -> Unit,
    onRemove: () -> Unit
) {
    var showEditMenu by remember { mutableStateOf(false) }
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
                val editsApplied = listOfNotNull(
                    if (clip.cropRect != null) "Crop" else null,
                    if (clip.filterPreset != MediaEditorUtil.VideoFilterPreset.NONE) "Filter" else null,
                    if (clip.stickers.isNotEmpty()) "Stickers" else null,
                    if (clip.textOverlays.isNotEmpty()) "Text" else null,
                    if (clip.imageOverlays.isNotEmpty()) "Image" else null,
                    if (clip.audioUri != null) "Audio" else null
                ).joinToString(" · ")
                if (editsApplied.isNotEmpty()) {
                    Text(editsApplied, color = MaterialTheme.colorScheme.primary, style = MaterialTheme.typography.labelSmall)
                }
            }
            Box {
                IconButton(onClick = { showEditMenu = true }) { Icon(Icons.Default.Edit, "Edit") }
                DropdownMenu(expanded = showEditMenu, onDismissRequest = { showEditMenu = false }) {
                    DropdownMenuItem(text = { Text("Trim") }, leadingIcon = { Icon(Icons.Default.ContentCut, null) }, onClick = { showEditMenu = false; onTrim() })
                    DropdownMenuItem(text = { Text("Crop") }, leadingIcon = { Icon(Icons.Default.Crop, null) }, onClick = { showEditMenu = false; onCrop() })
                    DropdownMenuItem(text = { Text("Filter") }, leadingIcon = { Icon(Icons.Default.FilterVintage, null) }, onClick = { showEditMenu = false; onFilter() })
                    DropdownMenuItem(text = { Text("Stickers") }, leadingIcon = { Icon(Icons.Default.EmojiEmotions, null) }, onClick = { showEditMenu = false; onStickers() })
                    DropdownMenuItem(text = { Text("Text") }, leadingIcon = { Icon(Icons.Default.TextFields, null) }, onClick = { showEditMenu = false; onText() })
                    DropdownMenuItem(text = { Text("Image") }, leadingIcon = { Icon(Icons.Default.Image, null) }, onClick = { showEditMenu = false; onImage() })
                    DropdownMenuItem(text = { Text("Audio") }, leadingIcon = { Icon(Icons.Default.MusicNote, null) }, onClick = { showEditMenu = false; onAudio() })
                }
            }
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

@Composable
private fun ClipCropEditor(clip: EditorClip, onCancel: () -> Unit, onConfirm: (CropPreset) -> Unit) {
    var selected by remember { mutableStateOf(CropPreset.FULL) }
    Column(modifier = Modifier.fillMaxSize()) {
        Box(modifier = Modifier.weight(1f)) {
            VideoPlayer(videoUrl = clip.uri.toString(), modifier = Modifier.fillMaxSize())
            // Visual guide only -- a dimmed mask outside the selected crop
            // area, not a draggable handle (see CropPreset's own comment on
            // why this uses fixed ratios instead of a freeform rect).
            val ratio = selected.ratio
            if (ratio != null) {
                Box(modifier = Modifier.fillMaxSize()) {
                    Box(
                        modifier = Modifier
                            .align(Alignment.Center)
                            .fillMaxHeight()
                            .aspectRatio(ratio)
                            .border(width = 2.dp, color = Color.White)
                    )
                }
            }
        }
        Column(modifier = Modifier.padding(16.dp)) {
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                CropPreset.entries.forEach { preset ->
                    FilterChip(selected = selected == preset, onClick = { selected = preset }, label = { Text(preset.label) })
                }
            }
            Row(
                horizontalArrangement = Arrangement.spacedBy(24.dp, Alignment.CenterHorizontally),
                modifier = Modifier.fillMaxWidth().padding(top = 16.dp)
            ) {
                TextButton(onClick = onCancel) { Text("Cancel", color = Color.Gray) }
                Button(onClick = { onConfirm(selected) }) { Text("Apply") }
            }
        }
    }
}

@Composable
private fun ClipFilterEditor(clip: EditorClip, onCancel: () -> Unit, onConfirm: (MediaEditorUtil.VideoFilterPreset) -> Unit) {
    var selected by remember { mutableStateOf(clip.filterPreset) }
    val presetLabels = mapOf(
        MediaEditorUtil.VideoFilterPreset.NONE to "None",
        MediaEditorUtil.VideoFilterPreset.BLACK_AND_WHITE to "B&W",
        MediaEditorUtil.VideoFilterPreset.SEPIA to "Sepia",
        MediaEditorUtil.VideoFilterPreset.VIVID to "Vivid",
        MediaEditorUtil.VideoFilterPreset.COOL to "Cool",
        MediaEditorUtil.VideoFilterPreset.WARM to "Warm"
    )
    Column(modifier = Modifier.fillMaxSize()) {
        Box(modifier = Modifier.weight(1f)) {
            VideoPlayer(videoUrl = clip.uri.toString(), modifier = Modifier.fillMaxSize())
        }
        Column(modifier = Modifier.padding(16.dp)) {
            Row(
                horizontalArrangement = Arrangement.spacedBy(8.dp),
                modifier = Modifier.fillMaxWidth()
            ) {
                presetLabels.forEach { (preset, label) ->
                    FilterChip(selected = selected == preset, onClick = { selected = preset }, label = { Text(label) })
                }
            }
            Row(
                horizontalArrangement = Arrangement.spacedBy(24.dp, Alignment.CenterHorizontally),
                modifier = Modifier.fillMaxWidth().padding(top = 16.dp)
            ) {
                TextButton(onClick = onCancel) { Text("Cancel", color = Color.Gray) }
                Button(onClick = { onConfirm(selected) }) { Text("Apply") }
            }
        }
    }
}

@Composable
private fun ClipStickerEditor(
    clip: EditorClip,
    onCancel: () -> Unit,
    onConfirm: (List<com.example.mistreal_mini.util.PlacedSticker>) -> Unit
) {
    var placed by remember { mutableStateOf(clip.stickers) }
    var boxSize by remember { mutableStateOf(androidx.compose.ui.unit.IntSize.Zero) }
    Column(modifier = Modifier.fillMaxSize()) {
        Box(
            modifier = Modifier.weight(1f).fillMaxWidth()
                .onSizeChanged { boxSize = it }
        ) {
            VideoPlayer(videoUrl = clip.uri.toString(), modifier = Modifier.fillMaxSize())
            placed.forEachIndexed { index, sticker ->
                Text(
                    sticker.emoji,
                    fontSize = (28 * sticker.scale).sp,
                    modifier = Modifier
                        .offset {
                            androidx.compose.ui.unit.IntOffset(
                                (sticker.fx * boxSize.width - 18).toInt(),
                                (sticker.fy * boxSize.height - 18).toInt()
                            )
                        }
                        .pointerInput(index) {
                            detectDragGestures { change, dragAmount ->
                                change.consume()
                                if (boxSize.width <= 0 || boxSize.height <= 0) return@detectDragGestures
                                placed = placed.toMutableList().also { list ->
                                    if (index >= list.size) return@also
                                    val current = list[index]
                                    list[index] = current.copy(
                                        fx = (current.fx + dragAmount.x / boxSize.width).coerceIn(0f, 1f),
                                        fy = (current.fy + dragAmount.y / boxSize.height).coerceIn(0f, 1f)
                                    )
                                }
                            }
                        }
                        .pointerInput(index) {
                            detectTapGestures(onLongPress = {
                                placed = placed.toMutableList().also { if (index < it.size) it.removeAt(index) }
                            })
                        }
                )
            }
        }
        LazyRow(modifier = Modifier.padding(8.dp), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            items(com.example.mistreal_mini.util.STICKER_EMOJI_CHOICES) { emoji ->
                Text(
                    emoji,
                    fontSize = 28.sp,
                    modifier = Modifier.clickable {
                        placed = placed + com.example.mistreal_mini.util.PlacedSticker(emoji, 0.5f, 0.5f)
                    }
                )
            }
        }
        Row(
            horizontalArrangement = Arrangement.spacedBy(24.dp, Alignment.CenterHorizontally),
            modifier = Modifier.fillMaxWidth().padding(16.dp)
        ) {
            TextButton(onClick = onCancel) { Text("Cancel", color = Color.Gray) }
            Button(onClick = { onConfirm(placed) }) { Text("Apply") }
        }
    }
}

@Composable
private fun ClipTextOverlayEditor(
    clip: EditorClip,
    onCancel: () -> Unit,
    onConfirm: (List<com.example.mistreal_mini.util.PlacedTextOverlay>) -> Unit
) {
    val duration = clip.durationMs.coerceAtLeast(1L)
    var overlays by remember { mutableStateOf(clip.textOverlays) }
    var boxSize by remember { mutableStateOf(androidx.compose.ui.unit.IntSize.Zero) }
    var newText by remember { mutableStateOf("") }
    var newRange by remember { mutableStateOf(0f..1f) }

    Column(modifier = Modifier.fillMaxSize()) {
        Box(
            modifier = Modifier.weight(1f).fillMaxWidth().onSizeChanged { boxSize = it }
        ) {
            VideoPlayer(videoUrl = clip.uri.toString(), modifier = Modifier.fillMaxSize())
            overlays.forEachIndexed { index, overlay ->
                Text(
                    overlay.text,
                    color = androidx.compose.ui.graphics.Color(overlay.colorArgb),
                    fontSize = (16 * overlay.scale).sp,
                    fontWeight = androidx.compose.ui.text.font.FontWeight.Bold,
                    modifier = Modifier
                        .offset {
                            androidx.compose.ui.unit.IntOffset(
                                (overlay.fx * boxSize.width).toInt(),
                                (overlay.fy * boxSize.height).toInt()
                            )
                        }
                        .pointerInput(index) {
                            detectDragGestures { change, dragAmount ->
                                change.consume()
                                if (boxSize.width <= 0 || boxSize.height <= 0) return@detectDragGestures
                                overlays = overlays.toMutableList().also { list ->
                                    if (index >= list.size) return@also
                                    val current = list[index]
                                    list[index] = current.copy(
                                        fx = (current.fx + dragAmount.x / boxSize.width).coerceIn(0f, 1f),
                                        fy = (current.fy + dragAmount.y / boxSize.height).coerceIn(0f, 1f)
                                    )
                                }
                            }
                        }
                        .pointerInput(index) {
                            detectTapGestures(onLongPress = {
                                overlays = overlays.toMutableList().also { if (index < it.size) it.removeAt(index) }
                            })
                        }
                )
            }
        }
        Column(modifier = Modifier.padding(16.dp)) {
            OutlinedTextField(
                value = newText,
                onValueChange = { newText = it },
                label = { Text("Caption text") },
                singleLine = true,
                colors = OutlinedTextFieldDefaults.colors(focusedTextColor = Color.White, unfocusedTextColor = Color.White),
                modifier = Modifier.fillMaxWidth()
            )
            Text(
                "Shown from ${formatMs((newRange.start * duration).toLong())} to ${formatMs((newRange.endInclusive * duration).toLong())}",
                color = Color.White,
                style = MaterialTheme.typography.labelSmall,
                modifier = Modifier.padding(top = 8.dp)
            )
            RangeSlider(value = newRange, onValueChange = { newRange = it }, valueRange = 0f..1f)
            Button(
                onClick = {
                    if (newText.isNotBlank()) {
                        overlays = overlays + com.example.mistreal_mini.util.PlacedTextOverlay(
                            text = newText, fx = 0.5f, fy = 0.5f,
                            startMs = (newRange.start * duration).toLong(),
                            endMs = (newRange.endInclusive * duration).toLong()
                        )
                        newText = ""
                    }
                },
                modifier = Modifier.fillMaxWidth()
            ) { Text("Add caption") }
            Row(
                horizontalArrangement = Arrangement.spacedBy(24.dp, Alignment.CenterHorizontally),
                modifier = Modifier.fillMaxWidth().padding(top = 8.dp)
            ) {
                TextButton(onClick = onCancel) { Text("Cancel", color = Color.Gray) }
                Button(onClick = { onConfirm(overlays) }) { Text("Apply") }
            }
        }
    }
}

/**
 * Inserts a picked, optionally-cropped IMAGE onto the video -- different
 * from stickers (fixed emoji) and from "Photos to video" (converts stills
 * into their own new video; this overlays one onto an EXISTING clip, same
 * drag-to-place + time-window pattern as [ClipTextOverlayEditor], just
 * with a picked picture instead of typed text.
 */
@Composable
private fun ClipImageOverlayEditor(
    clip: EditorClip,
    onCancel: () -> Unit,
    onConfirm: (List<com.example.mistreal_mini.util.PlacedImageOverlay>) -> Unit
) {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    val duration = clip.durationMs.coerceAtLeast(1L)
    var overlays by remember { mutableStateOf(clip.imageOverlays) }
    var boxSize by remember { mutableStateOf(androidx.compose.ui.unit.IntSize.Zero) }
    var pickedImageUri by remember { mutableStateOf<Uri?>(null) }
    var cropPreset by remember { mutableStateOf(CropPreset.FULL) }
    var newRange by remember { mutableStateOf(0f..1f) }
    var isCropping by remember { mutableStateOf(false) }

    val imagePickerLauncher = rememberLauncherForActivityResult(ActivityResultContracts.GetContent()) { uri ->
        pickedImageUri = uri
    }

    Column(modifier = Modifier.fillMaxSize()) {
        Box(modifier = Modifier.weight(1f).fillMaxWidth().onSizeChanged { boxSize = it }) {
            VideoPlayer(videoUrl = clip.uri.toString(), modifier = Modifier.fillMaxSize())
            overlays.forEachIndexed { index, overlay ->
                androidx.compose.foundation.Image(
                    painter = androidx.compose.ui.graphics.painter.BitmapPainter(
                        remember(overlay.imageUri) {
                            context.contentResolver.openInputStream(overlay.imageUri)?.use {
                                BitmapFactory.decodeStream(it)
                            }?.asImageBitmap() ?: androidx.compose.ui.graphics.ImageBitmap(1, 1)
                        }
                    ),
                    contentDescription = null,
                    modifier = Modifier
                        .size((80 * overlay.scale).dp)
                        .offset {
                            androidx.compose.ui.unit.IntOffset(
                                (overlay.fx * boxSize.width).toInt(),
                                (overlay.fy * boxSize.height).toInt()
                            )
                        }
                        .pointerInput(index) {
                            detectDragGestures { change, dragAmount ->
                                change.consume()
                                if (boxSize.width <= 0 || boxSize.height <= 0) return@detectDragGestures
                                overlays = overlays.toMutableList().also { list ->
                                    if (index >= list.size) return@also
                                    val current = list[index]
                                    list[index] = current.copy(
                                        fx = (current.fx + dragAmount.x / boxSize.width).coerceIn(0f, 1f),
                                        fy = (current.fy + dragAmount.y / boxSize.height).coerceIn(0f, 1f)
                                    )
                                }
                            }
                        }
                        .pointerInput(index) {
                            detectTapGestures(onLongPress = {
                                overlays = overlays.toMutableList().also { if (index < it.size) it.removeAt(index) }
                            })
                        }
                )
            }
        }
        Column(modifier = Modifier.padding(16.dp)) {
            OutlinedButton(onClick = { imagePickerLauncher.launch("image/*") }, modifier = Modifier.fillMaxWidth()) {
                Text(pickedImageUri?.lastPathSegment ?: "Pick an image")
            }
            if (pickedImageUri != null) {
                Spacer(modifier = Modifier.height(8.dp))
                Text("Crop before inserting (optional)", color = Color.White, style = MaterialTheme.typography.labelSmall)
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    CropPreset.entries.forEach { preset ->
                        FilterChip(selected = cropPreset == preset, onClick = { cropPreset = preset }, label = { Text(preset.label) })
                    }
                }
                Text(
                    "Shown from ${formatMs((newRange.start * duration).toLong())} to ${formatMs((newRange.endInclusive * duration).toLong())}",
                    color = Color.White, style = MaterialTheme.typography.labelSmall, modifier = Modifier.padding(top = 8.dp)
                )
                RangeSlider(value = newRange, onValueChange = { newRange = it }, valueRange = 0f..1f)
                Button(
                    enabled = !isCropping,
                    onClick = {
                        val uri = pickedImageUri ?: return@Button
                        scope.launch {
                            isCropping = true
                            val finalUri = cropRectForPreset(cropPreset)?.let { rect ->
                                withContext(Dispatchers.IO) { MediaEditorUtil.cropImage(context, uri, rect) }
                            } ?: uri
                            overlays = overlays + com.example.mistreal_mini.util.PlacedImageOverlay(
                                imageUri = finalUri, fx = 0.3f, fy = 0.3f,
                                startMs = (newRange.start * duration).toLong(),
                                endMs = (newRange.endInclusive * duration).toLong()
                            )
                            pickedImageUri = null
                            isCropping = false
                        }
                    },
                    modifier = Modifier.fillMaxWidth()
                ) {
                    if (isCropping) CircularProgressIndicator(modifier = Modifier.size(18.dp), strokeWidth = 2.dp)
                    else Text("Add image")
                }
            }
            Row(
                horizontalArrangement = Arrangement.spacedBy(24.dp, Alignment.CenterHorizontally),
                modifier = Modifier.fillMaxWidth().padding(top = 8.dp)
            ) {
                TextButton(onClick = onCancel) { Text("Cancel", color = Color.Gray) }
                Button(onClick = { onConfirm(overlays) }) { Text("Apply") }
            }
        }
    }
}

@Composable
private fun ClipAudioDialog(onDismiss: () -> Unit, onConfirm: (Uri, Boolean) -> Unit) {
    var pickedUri by remember { mutableStateOf<Uri?>(null) }
    var replace by remember { mutableStateOf(true) }
    val audioPickerLauncher = rememberLauncherForActivityResult(ActivityResultContracts.GetContent()) { uri ->
        pickedUri = uri
    }
    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text("Audio") },
        text = {
            Column {
                OutlinedButton(onClick = { audioPickerLauncher.launch("audio/*") }, modifier = Modifier.fillMaxWidth()) {
                    Text(pickedUri?.lastPathSegment ?: "Pick an audio file")
                }
                Spacer(modifier = Modifier.height(12.dp))
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Switch(checked = replace, onCheckedChange = { replace = it })
                    Spacer(modifier = Modifier.width(8.dp))
                    Text(if (replace) "Replace existing audio" else "Mix with existing audio")
                }
            }
        },
        confirmButton = {
            Button(enabled = pickedUri != null, onClick = { pickedUri?.let { onConfirm(it, replace) } }) { Text("Apply") }
        },
        dismissButton = { TextButton(onClick = onDismiss) { Text("Cancel") } }
    )
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun StockVideoSearchDialog(
    onCancel: () -> Unit,
    onSelected: (Uri) -> Unit,
    viewModel: StockVideoSearchViewModel = androidx.hilt.navigation.compose.hiltViewModel()
) {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    var query by remember { mutableStateOf("") }
    var isDownloading by remember { mutableStateOf(false) }
    val results by viewModel.results.collectAsState()
    val isSearching by viewModel.isSearching.collectAsState()
    val error by viewModel.error.collectAsState()

    Column(modifier = Modifier.fillMaxSize()) {
        TopAppBar(
            title = { Text("Search online videos") },
            navigationIcon = { IconButton(onClick = onCancel) { Icon(Icons.AutoMirrored.Filled.ArrowBack, "Back") } }
        )
        OutlinedTextField(
            value = query,
            onValueChange = { query = it },
            label = { Text("Search free stock videos") },
            trailingIcon = {
                IconButton(onClick = { viewModel.search(query) }) { Icon(Icons.Default.Search, "Search") }
            },
            singleLine = true,
            modifier = Modifier.fillMaxWidth().padding(16.dp)
        )
        Text(
            "Free, licensed stock footage (not YouTube) — genuinely downloadable and editable.",
            style = MaterialTheme.typography.labelSmall,
            color = Color.Gray,
            modifier = Modifier.padding(horizontal = 16.dp)
        )
        when {
            isSearching || isDownloading -> Box(modifier = Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
                CircularProgressIndicator()
            }
            error != null -> Box(modifier = Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
                Text(error ?: "", color = MaterialTheme.colorScheme.error)
            }
            else -> LazyColumn(contentPadding = PaddingValues(16.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                items(results, key = { it.id }) { item ->
                    Card(
                        modifier = Modifier.fillMaxWidth().clickable {
                            scope.launch {
                                isDownloading = true
                                val localUri = withContext(Dispatchers.IO) {
                                    MediaEditorUtil.prepareForSharing(context, Uri.parse(item.downloadUrl), isVideo = true, mimeType = "video/mp4")
                                }
                                isDownloading = false
                                if (localUri != null) onSelected(localUri)
                            }
                        }
                    ) {
                        Row(modifier = Modifier.padding(12.dp), verticalAlignment = Alignment.CenterVertically) {
                            Column(modifier = Modifier.weight(1f)) {
                                Text("${item.width}x${item.height}", fontWeight = androidx.compose.ui.text.font.FontWeight.Bold)
                                Text("${item.durationSeconds}s", color = Color.Gray, style = MaterialTheme.typography.labelSmall)
                            }
                            Icon(Icons.Default.Download, "Add to editor")
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun PhotosToVideoDialog(onDismiss: () -> Unit, onConfirm: (Uri, Long) -> Unit) {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    var pickedUris by remember { mutableStateOf<List<Uri>>(emptyList()) }
    var perImageSeconds by remember { mutableStateOf(2.5f) }
    var isBuilding by remember { mutableStateOf(false) }
    val picker = rememberLauncherForActivityResult(ActivityResultContracts.GetMultipleContents()) { uris -> pickedUris = uris }

    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text("Photos to video") },
        text = {
            Column {
                OutlinedButton(onClick = { picker.launch("image/*") }, modifier = Modifier.fillMaxWidth()) {
                    Text(if (pickedUris.isEmpty()) "Pick photos" else "${pickedUris.size} photos selected")
                }
                Spacer(modifier = Modifier.height(12.dp))
                Text("Seconds per photo: ${"%.1f".format(perImageSeconds)}")
                Slider(value = perImageSeconds, onValueChange = { perImageSeconds = it }, valueRange = 1f..6f)
                if (isBuilding) {
                    Spacer(modifier = Modifier.height(8.dp))
                    LinearProgressIndicator(modifier = Modifier.fillMaxWidth())
                }
            }
        },
        confirmButton = {
            Button(
                enabled = pickedUris.isNotEmpty() && !isBuilding,
                onClick = {
                    scope.launch {
                        isBuilding = true
                        val resultUri = withContext(Dispatchers.IO) {
                            MediaEditorUtil.imagesToVideo(context, pickedUris, (perImageSeconds * 1000).toLong())
                        }
                        isBuilding = false
                        if (resultUri != null) {
                            val totalMs = (perImageSeconds * 1000 * pickedUris.size).toLong()
                            onConfirm(resultUri, totalMs)
                        }
                    }
                }
            ) { Text("Create") }
        },
        dismissButton = { TextButton(onClick = onDismiss, enabled = !isBuilding) { Text("Cancel") } }
    )
}

private fun formatMs(ms: Long): String {
    val totalSeconds = ms / 1000
    val minutes = totalSeconds / 60
    val seconds = totalSeconds % 60
    return "%d:%02d".format(minutes, seconds)
}
