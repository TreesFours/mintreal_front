package com.example.mistreal_mini.ui.chat.components

import android.net.Uri
import androidx.compose.animation.core.LinearEasing
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.tween
import androidx.compose.foundation.ExperimentalFoundationApi
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.combinedClickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.Send
import androidx.compose.material.icons.filled.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.drawWithContent
import androidx.compose.ui.draw.scale
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalFocusManager
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties
import coil.compose.AsyncImage
import com.example.mistreal_mini.ui.util.VideoPlayer

enum class ChatInputStyle {
    FLOATING_BAR,
    GLASS_CARPET,
    MINIMAL
}

@OptIn(ExperimentalFoundationApi::class)
@Composable
fun ChatInputBar(
    text: String,
    onTextChange: (String) -> Unit,
    onSend: () -> Unit,
    onScreenshotClick: () -> Unit,
    onScreenRecordClick: () -> Unit,
    onCameraClick: () -> Unit,
    onVideoClick: () -> Unit,
    onArCameraClick: () -> Unit = {},
    onFileClick: () -> Unit,
    onVoiceClick: () -> Unit,
    // Long-press the same mic button to start Conversation Mode (hands-free
    // voice loop) instead of a one-shot recording. No-op default so every
    // other call site is unaffected.
    onVoiceLongPress: () -> Unit = {},
    onScribeClick: () -> Unit,
    isLoading: Boolean,
    isScribing: Boolean = false,
    onClearScribe: () -> Unit = {},
    onSaveScribe: () -> Unit = {},
    onDraftClick: (() -> Unit)? = null,
    // Non-null only inside a human-to-human (social) chat — replaces the
    // Conversation Mode button there; AI chat shows neither.
    onAiVoiceNoteClick: (() -> Unit)? = null,
    pendingAttachments: List<Uri> = emptyList(),
    onRemoveAttachment: (Uri) -> Unit = {},
    onReplaceAttachment: (Uri, Uri) -> Unit = { _, _ -> },
    segmentNotes: Map<Uri, Map<Int, String>> = emptyMap(),
    onSegmentNotesChanged: (Uri, Map<Int, String>) -> Unit = { _, _ -> },
    segmentDrawings: Map<Uri, Map<Int, List<List<Pair<Float, Float>>>>> = emptyMap(),
    onSegmentDrawingsChanged: (Uri, Map<Int, List<List<Pair<Float, Float>>>>) -> Unit = { _, _ -> },
    verifiedFaces: List<Pair<com.example.mistreal_mini.data.local.entity.VerifiedFaceEntity, Uri>> = emptyList(),
    onDetectFacesInVideo: suspend (Uri) -> Pair<android.graphics.Bitmap, List<android.graphics.RectF>>? = { null },
    onMarkFaceTarget: suspend (android.graphics.Bitmap, android.graphics.RectF) -> Uri? = { _, _ -> null },
    isAiEditingVideo: Boolean = false,
    onAiEditVideo: (Uri, Uri?, Uri?, String, (Boolean) -> Unit) -> Unit = { _, _, _, _, cb -> cb(false) },
    isAiEditingImage: Boolean = false,
    onAiEditImage: (Uri, List<Uri>, Boolean, String, (Boolean) -> Unit) -> Unit = { _, _, _, _, cb -> cb(false) },
    isQuickSwapping: Boolean = false,
    onQuickFaceSwap: (Uri, Uri, (Boolean) -> Unit) -> Unit = { _, _, cb -> cb(false) },
    isSynthesizingVoiceOver: Boolean = false,
    onAddVoiceOver: (Uri, String, (Uri?) -> Unit) -> Unit = { _, _, cb -> cb(null) },
    isSceneMode: Boolean = false,
    onToggleSceneMode: (Boolean) -> Unit = {},
    isAutoReplyEnabled: Boolean = false,
    onToggleAutoReply: (Boolean) -> Unit = {},
    // Only ever non-null in a real user-to-user (social) chat — see
    // ChatBubble's "Reply" menu item, which is what sets this.
    replyingTo: com.example.mistreal_mini.data.model.ChatMessage? = null,
    onCancelReply: () -> Unit = {},
    inputStyle: ChatInputStyle = ChatInputStyle.FLOATING_BAR,
    // Set only by ChatScreen's notification-banner "Reply" flow, to focus the
    // text field once the screen navigates back in — every other call site
    // leaves this null and the TextField behaves exactly as before.
    focusRequester: androidx.compose.ui.focus.FocusRequester? = null
) {
    val focusManager = LocalFocusManager.current
    val context = LocalContext.current
    val sfx = com.example.mistreal_mini.ui.util.LocalSfxHapticPlayer.current

    var showMediaTools by remember { mutableStateOf(false) }
    var showCaptureTools by remember { mutableStateOf(false) }
    var previewUri by remember { mutableStateOf<Uri?>(null) }
    var quickPreviewUri by remember { mutableStateOf<Uri?>(null) }
    var showSceneModeWarning by remember { mutableStateOf(false) }

    val canSend = (text.isNotBlank() || pendingAttachments.isNotEmpty()) && !isLoading

    // Three selectable looks (ChatInputStyle, previously declared but never
    // wired to anything -- no call site ever passed a non-default value and
    // nothing branched on it). The actual content below is identical across
    // all three; only the background/border treatment wrapping it changes,
    // factored into InputBarBody so it isn't duplicated three times.
    @Composable
    fun InputBarBody() {
    Column(modifier = Modifier.padding(8.dp).fillMaxWidth()) {
        if (replyingTo != null) {
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(bottom = 4.dp)
                    .clip(RoundedCornerShape(8.dp))
                    .background(MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.5f))
                    .padding(horizontal = 10.dp, vertical = 6.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                Column(modifier = Modifier.weight(1f)) {
                    Text("Replying to", style = MaterialTheme.typography.labelSmall, fontWeight = FontWeight.Bold, color = MaterialTheme.colorScheme.primary)
                    Text(replyingTo.content.take(80), style = MaterialTheme.typography.bodySmall, maxLines = 1)
                }
                IconButton(onClick = onCancelReply, modifier = Modifier.size(24.dp)) {
                    Icon(Icons.Default.Close, "Cancel reply", modifier = Modifier.size(16.dp))
                }
            }
        }
        if (pendingAttachments.isNotEmpty()) {
            LazyRow(
                modifier = Modifier.fillMaxWidth().padding(bottom = 4.dp),
                horizontalArrangement = Arrangement.spacedBy(4.dp)
            ) {
                itemsIndexed(pendingAttachments) { index, uri ->
                    Column(horizontalAlignment = Alignment.CenterHorizontally) {
                        Box(modifier = Modifier.size(44.dp)) {
                                val isImage = context.contentResolver.getType(uri)?.startsWith("image") == true
                                val isVideo = context.contentResolver.getType(uri)?.startsWith("video") == true
                                
                                if (isImage || isVideo) {
                                    Box(
                                        modifier = Modifier.fillMaxSize().combinedClickable(
                                            onClick = { quickPreviewUri = uri },
                                            onLongClick = { previewUri = uri }
                                        )
                                    ) {
                                        AsyncImage(
                                            model = uri,
                                            contentDescription = null,
                                            modifier = Modifier.fillMaxSize().clip(RoundedCornerShape(8.dp)),
                                            contentScale = ContentScale.Crop
                                        )
                                        if (isVideo) {
                                            Icon(Icons.Default.PlayCircle, null, tint = Color.White, modifier = Modifier.align(Alignment.Center).size(24.dp))
                                        }
                                    }
                                } else {
                                    Box(
                                        modifier = Modifier
                                            .fillMaxSize()
                                            .clip(RoundedCornerShape(8.dp))
                                            .background(MaterialTheme.colorScheme.secondaryContainer),
                                        contentAlignment = Alignment.Center
                                    ) {
                                        Icon(Icons.Default.InsertDriveFile, null, tint = MaterialTheme.colorScheme.onSecondaryContainer)
                                    }
                                }
                                IconButton(
                                    onClick = { onRemoveAttachment(uri) },
                                    modifier = Modifier.size(20.dp).align(Alignment.TopEnd).background(Color.Black.copy(alpha = 0.6f), CircleShape)
                                ) {
                                    Icon(Icons.Default.Close, null, tint = Color.White, modifier = Modifier.size(12.dp))
                                }
                            }
                            if (isSceneMode) {
                                val label = when(index) {
                                    0 -> "START"
                                    1 -> "END"
                                    2 -> "CHARACTER"
                                    else -> "EXTRA"
                                }
                                Text(label, style = MaterialTheme.typography.labelSmall, fontSize = 8.sp, color = MaterialTheme.colorScheme.primary)
                            }
                        }
                    }
                }
            }

            if (isSceneMode) {
                Surface(
                    color = MaterialTheme.colorScheme.primaryContainer.copy(alpha = 0.3f),
                    shape = RoundedCornerShape(12.dp),
                    modifier = Modifier.fillMaxWidth().padding(bottom = 8.dp)
                ) {
                    Column(modifier = Modifier.padding(8.dp)) {
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Row(verticalAlignment = Alignment.CenterVertically) {
                                Icon(Icons.Default.AutoAwesome, null, tint = MaterialTheme.colorScheme.primary, modifier = Modifier.size(16.dp))
                                Spacer(modifier = Modifier.width(6.dp))
                                Text(
                                    "VISUAL AI KEYFRAME STUDIO",
                                    style = MaterialTheme.typography.labelSmall,
                                    fontWeight = FontWeight.Black,
                                    color = MaterialTheme.colorScheme.primary
                                )
                            }
                            Text(
                                if (pendingAttachments.size >= 2) "Keyframes Loaded (${pendingAttachments.size})" else "Attach Keyframes",
                                style = MaterialTheme.typography.labelSmall,
                                fontSize = 9.sp,
                                color = Color.Gray
                            )
                        }

                        Spacer(modifier = Modifier.height(6.dp))

                        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                            OutlinedButton(
                                onClick = onCameraClick,
                                modifier = Modifier.height(32.dp),
                                contentPadding = PaddingValues(horizontal = 8.dp, vertical = 2.dp)
                            ) {
                                Icon(Icons.Default.PhotoCamera, null, modifier = Modifier.size(12.dp))
                                Spacer(modifier = Modifier.width(4.dp))
                                Text(
                                    if (pendingAttachments.isEmpty()) "+ Start Scene" else if (pendingAttachments.size == 1) "+ End Scene" else "+ Extra Frame",
                                    fontSize = 10.sp,
                                    fontWeight = FontWeight.Bold
                                )
                            }

                            OutlinedButton(
                                onClick = onVideoClick,
                                modifier = Modifier.height(32.dp),
                                contentPadding = PaddingValues(horizontal = 8.dp, vertical = 2.dp)
                            ) {
                                Icon(Icons.Default.Videocam, null, modifier = Modifier.size(12.dp))
                                Spacer(modifier = Modifier.width(4.dp))
                                Text("Gallery", fontSize = 10.sp, fontWeight = FontWeight.Bold)
                            }
                        }

                        if (pendingAttachments.isEmpty()) {
                            Text(
                                "💡 TIP: Attach Start/End scene frames plus an optional 3rd character photo for max video generation stability.",
                                style = MaterialTheme.typography.labelSmall,
                                fontSize = 9.sp,
                                color = Color.Gray,
                                modifier = Modifier.padding(top = 4.dp)
                            )
                        }
                    }
                }
            }

            if (text.length > 500) {
                Text(
                    "Signal Density High: ${text.length} chars. Consider attaching as file.",
                    style = MaterialTheme.typography.labelSmall,
                    color = MaterialTheme.colorScheme.secondary,
                    modifier = Modifier.padding(bottom = 4.dp)
                )
            }

            Row(
                modifier = Modifier.fillMaxWidth().padding(bottom = 8.dp),
                horizontalArrangement = Arrangement.spacedBy(8.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                val iconTint = MaterialTheme.colorScheme.primary
                
                IconButton(onClick = { showCaptureTools = !showCaptureTools }, modifier = Modifier.size(30.dp)) { 
                    Icon(if(showCaptureTools) Icons.Default.Close else Icons.Default.LensBlur, "Visual Sync", tint = iconTint, modifier = Modifier.size(16.dp)) 
                }
                
                IconButton(onClick = { showMediaTools = !showMediaTools }, modifier = Modifier.size(30.dp)) { 
                    Icon(if(showMediaTools) Icons.Default.Close else Icons.Default.PhotoCamera, "Optic Intel", tint = iconTint, modifier = Modifier.size(16.dp)) 
                }
                
                IconButton(onClick = onFileClick, modifier = Modifier.size(30.dp)) { Icon(Icons.Default.AttachFile, "Data Package", tint = iconTint, modifier = Modifier.size(16.dp)) }
                Box(
                    modifier = Modifier
                        .size(30.dp)
                        .combinedClickable(onClick = onVoiceClick, onLongClick = onVoiceLongPress),
                    contentAlignment = Alignment.Center
                ) {
                    Icon(Icons.Default.Mic, "Voice Protocol (long-press for Conversation Mode)", tint = iconTint, modifier = Modifier.size(16.dp))
                }
                if (onAiVoiceNoteClick != null) {
                    // Was a generic SmartToy icon — this app's established
                    // "AI head" icon is Icons.Default.Psychology (see
                    // AiInsightPopup's header, IntelDetailPopup, etc.), with a
                    // small mic badge to signal "record and send to AI"
                    // specifically, distinct from the plain Mic button above.
                    IconButton(onClick = onAiVoiceNoteClick, modifier = Modifier.size(30.dp)) {
                        Box(modifier = Modifier.size(20.dp)) {
                            Icon(Icons.Default.Psychology, "Voice Note to AI", tint = iconTint, modifier = Modifier.size(16.dp))
                            Icon(
                                Icons.Default.Mic, null, tint = iconTint,
                                modifier = Modifier.size(10.dp).align(Alignment.BottomEnd)
                                    .background(MaterialTheme.colorScheme.surface, CircleShape)
                            )
                        }
                    }
                }
                IconButton(onClick = onScribeClick, modifier = Modifier.size(30.dp)) { Icon(Icons.Default.HistoryEdu, "Scribe Alpha", tint = if (isScribing) Color.Green else iconTint, modifier = Modifier.size(16.dp)) }
                
                if (onDraftClick != null) {
                    IconButton(onClick = onDraftClick) {
                        Icon(Icons.Default.AutoFixHigh, "Draft AI", tint = MaterialTheme.colorScheme.tertiary)
                    }
                }

                Spacer(modifier = Modifier.weight(1f))

                // Ghost Responder (Auto-Reply) Toggle
                Column(horizontalAlignment = Alignment.CenterHorizontally) {
                    Text("GHOST", style = MaterialTheme.typography.labelSmall, fontSize = 7.sp, color = if(isAutoReplyEnabled) Color.Green else Color.Gray)
                    Switch(
                        checked = isAutoReplyEnabled,
                        onCheckedChange = { sfx?.playToggle(); onToggleAutoReply(it) },
                        modifier = Modifier.scale(0.5f).height(24.dp),
                        colors = SwitchDefaults.colors(checkedThumbColor = Color.Green)
                    )
                    Text("Guardian Active", style = MaterialTheme.typography.labelSmall, fontSize = 6.sp, color = Color.Gray)
                }

                IconButton(onClick = { onToggleSceneMode(!isSceneMode) }, modifier = Modifier.size(32.dp)) {
                    Icon(
                        Icons.Default.Movie, 
                        "Scene Mode", 
                        modifier = Modifier.size(18.dp),
                        tint = if (isSceneMode) MaterialTheme.colorScheme.primary else Color.Gray
                    )
                }
            }

            if (isScribing) {
                Row(
                    modifier = Modifier.fillMaxWidth().padding(bottom = 8.dp),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Text("Scribe Active...", style = MaterialTheme.typography.labelSmall, color = Color.Green)
                    Row {
                        TextButton(onClick = onClearScribe) { Text("CLEAR TRANSCRIPT", color = Color.Red, fontSize = 10.sp, fontWeight = FontWeight.Bold) }
                        Spacer(modifier = Modifier.width(8.dp))
                        Button(onClick = onSaveScribe, colors = ButtonDefaults.buttonColors(containerColor = Color.Green.copy(alpha = 0.2f))) { 
                            Text("SAVE & SEND", color = Color.Green, fontSize = 10.sp, fontWeight = FontWeight.Bold) 
                        }
                    }
                }
            }

            if (showMediaTools) {
                MediaToolSelector(
                    onDismiss = { showMediaTools = false },
                    onOpenCamera = { onArCameraClick(); showMediaTools = false }
                )
            }

            if (showCaptureTools) {
                CaptureToolSelector(
                    onDismiss = { showCaptureTools = false },
                    onScreenshot = { onScreenshotClick(); showCaptureTools = false },
                    onScreenRecord = { onScreenRecordClick(); showCaptureTools = false }
                )
            }
            
            if (text.length > 500) {
                Text(
                    "Signal Density High: ${text.length} chars. Consider attaching as file.",
                    style = MaterialTheme.typography.labelSmall,
                    color = MaterialTheme.colorScheme.secondary,
                    modifier = Modifier.padding(bottom = 4.dp)
                )
            }

            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically
            ) {
                TextField(
                    value = text, 
                    onValueChange = { 
                        if (it.length > 2000) {
                            // Automatically convert to attachment if extremely long
                            // For now, just allow it but we could trigger a special "File" state
                            onTextChange(it)
                        } else {
                            onTextChange(it)
                        }
                    }, 
                    modifier = Modifier.weight(1f).let {
                        if (focusRequester != null) it.focusRequester(focusRequester) else it
                    },
                    placeholder = { Text("Enter command...", style = MaterialTheme.typography.bodyMedium, color = Color.Gray) },
                    maxLines = 4,
                    colors = TextFieldDefaults.colors(
                        focusedIndicatorColor = Color.Transparent, 
                        unfocusedIndicatorColor = Color.Transparent,
                        focusedContainerColor = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.3f),
                        unfocusedContainerColor = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.3f)
                    ),
                    shape = RoundedCornerShape(16.dp),
                    textStyle = MaterialTheme.typography.bodyMedium,
                    keyboardOptions = KeyboardOptions(imeAction = ImeAction.Send),
                    keyboardActions = KeyboardActions(onSend = {
                        if (canSend) {
                            if (isSceneMode && pendingAttachments.size < 2) {
                                showSceneModeWarning = true
                            } else {
                                sfx?.playTap()
                                onSend()
                                focusManager.clearFocus()
                            }
                        }
                    })
                )
                Spacer(modifier = Modifier.width(12.dp))
                FloatingActionButton(
                    onClick = {
                        if (canSend) {
                            if (isSceneMode && pendingAttachments.size < 2) {
                                showSceneModeWarning = true
                            } else {
                                sfx?.playTap()
                                onSend()
                                focusManager.clearFocus()
                            }
                        }
                    },
                    modifier = Modifier.size(48.dp),
                    containerColor = if (canSend) MaterialTheme.colorScheme.primary else Color.Gray.copy(alpha = 0.3f),
                    contentColor = if (canSend) MaterialTheme.colorScheme.onPrimary else Color.Gray,
                    shape = CircleShape,
                    elevation = FloatingActionButtonDefaults.elevation(0.dp, 0.dp, 0.dp, 0.dp)
                ) {
                    if (isLoading) {
                        CircularProgressIndicator(modifier = Modifier.size(24.dp), strokeWidth = 2.dp, color = Color.White)
                    } else {
                        Icon(Icons.AutoMirrored.Filled.Send, "Transmit")
                    }
                }
            }
        }
    } // end InputBarBody

    val panelModifier = Modifier.navigationBarsPadding()
    when (inputStyle) {
        ChatInputStyle.GLASS_CARPET -> GlassCarpetInputBackground(modifier = panelModifier) { InputBarBody() }
        ChatInputStyle.MINIMAL -> MinimalInputBackground(modifier = panelModifier) { InputBarBody() }
        ChatInputStyle.FLOATING_BAR -> com.example.mistreal_mini.ui.components.GlassPanel(
            modifier = panelModifier,
            shape = RoundedCornerShape(topStart = 24.dp, topEnd = 24.dp)
        ) { InputBarBody() }
    }

    if (showSceneModeWarning) {
        AlertDialog(
            onDismissRequest = { showSceneModeWarning = false },
            title = { Text("Scene Keyframe Recommendation", fontWeight = FontWeight.Bold) },
            text = {
                Text(
                    "Scene Mode video generation works best when providing at least 2 keyframes (START scene and END scene).\n\nYou currently have ${pendingAttachments.size} keyframe attached. Would you like to proceed anyway or attach another keyframe?",
                    style = MaterialTheme.typography.bodyMedium
                )
            },
            confirmButton = {
                Button(onClick = {
                    showSceneModeWarning = false
                    sfx?.playTap()
                    onSend()
                    focusManager.clearFocus()
                }) {
                    Text("Transmit Anyway")
                }
            },
            dismissButton = {
                OutlinedButton(onClick = { showSceneModeWarning = false }) {
                    Text("+ Add Keyframes")
                }
            }
        )
    }

    if (previewUri != null) {
        val uri = previewUri!!
        val isVideo = context.contentResolver.getType(uri)?.startsWith("video") == true
        AttachmentEditorDialog(
            uri = uri,
            isVideo = isVideo,
            segmentNotes = segmentNotes[uri] ?: emptyMap(),
            onDismiss = { previewUri = null },
            onReplaceAttachment = { newUri ->
                onReplaceAttachment(uri, newUri)
            },
            onDiscardAttachment = { onRemoveAttachment(uri) },
            onSegmentNotesChanged = { notes -> onSegmentNotesChanged(uri, notes) },
            segmentDrawings = segmentDrawings[uri] ?: emptyMap(),
            onSegmentDrawingsChanged = { drawings -> onSegmentDrawingsChanged(uri, drawings) },
            verifiedFaces = verifiedFaces,
            onDetectFacesInVideo = onDetectFacesInVideo,
            onMarkFaceTarget = onMarkFaceTarget,
            isSynthesizingVoiceOver = isSynthesizingVoiceOver,
            onAddVoiceOver = onAddVoiceOver,
            isAiEditingVideo = isAiEditingVideo,
            onAiEditVideo = onAiEditVideo,
            isAiEditingImage = isAiEditingImage,
            onAiEditImage = onAiEditImage,
            isQuickSwapping = isQuickSwapping,
            onQuickFaceSwap = onQuickFaceSwap
        )
    }

    if (quickPreviewUri != null) {
        val uri = quickPreviewUri!!
        val isVideo = context.contentResolver.getType(uri)?.startsWith("video") == true
        QuickPreviewDialog(
            uri = uri,
            isVideo = isVideo,
            onDismiss = { quickPreviewUri = null },
            onOpenEditor = {
                quickPreviewUri = null
                previewUri = uri
            }
        )
    }
}

/**
 * MINIMAL: the plainest possible look — flat translucent fill, no border,
 * no sheen animation, tighter corners. Deliberately cheap to render too
 * (no infinite-transition sheen running), for anyone who just wants the
 * bar to get out of the way visually.
 */
@Composable
private fun MinimalInputBackground(modifier: Modifier = Modifier, content: @Composable () -> Unit) {
    Box(
        modifier = modifier
            .clip(RoundedCornerShape(topStart = 10.dp, topEnd = 10.dp))
            .background(Color.Black.copy(alpha = 0.55f))
    ) {
        content()
    }
}

/**
 * GLASS_CARPET: a warmer, more ornate look than the default FLOATING_BAR —
 * amber/gold gradient tones and a stronger glowing border instead of the
 * default's cool white sheen, meant to read as a "floating carpet" rather
 * than a plain glass bar. Reuses the same sheen-sweep animation technique
 * as the shared GlassPanel, just with different colors, rather than
 * touching GlassPanel itself (which every other screen — AR camera, the
 * bottom nav row, Market's chart dialog — also relies on unchanged).
 */
@Composable
private fun GlassCarpetInputBackground(modifier: Modifier = Modifier, content: @Composable () -> Unit) {
    val sheen by rememberInfiniteTransition(label = "carpet-sheen").animateFloat(
        initialValue = -1f,
        targetValue = 2f,
        animationSpec = infiniteRepeatable(animation = tween(3600, easing = LinearEasing)),
        label = "carpet-sheen-offset"
    )
    val shape = RoundedCornerShape(topStart = 28.dp, topEnd = 28.dp)
    Box(
        modifier = modifier
            .clip(shape)
            .background(Color(0xFF2A1A05).copy(alpha = 0.55f))
            .background(Brush.linearGradient(listOf(Color(0xFFFFC46B).copy(alpha = 0.18f), Color(0xFFFF8A3D).copy(alpha = 0.04f))))
            .drawWithContent {
                drawContent()
                val sweepWidth = size.width * 0.7f
                val x = size.width * sheen
                drawRect(
                    brush = Brush.linearGradient(
                        colors = listOf(Color.Transparent, Color(0xFFFFD28A).copy(alpha = 0.22f), Color.Transparent),
                        start = Offset(x - sweepWidth, 0f),
                        end = Offset(x, size.height)
                    )
                )
            }
            .border(1.dp, Brush.linearGradient(listOf(Color(0xFFFFC46B).copy(alpha = 0.55f), Color(0xFFFFC46B).copy(alpha = 0.08f))), shape)
    ) {
        content()
    }
}

/**
 * The "just let me see what this actually is" step — no toolbar, no edit
 * state, just the image/video full-bleed plus a close button and a way
 * into the real editor (AttachmentEditorDialog) for anyone who decides
 * they want to crop/trim/split/AI-edit after all.
 */
@Composable
private fun QuickPreviewDialog(uri: Uri, isVideo: Boolean, onDismiss: () -> Unit, onOpenEditor: () -> Unit) {
    Dialog(onDismissRequest = onDismiss, properties = DialogProperties(usePlatformDefaultWidth = false)) {
        Box(modifier = Modifier.fillMaxSize().background(Color.Black)) {
            if (isVideo) {
                VideoPlayer(videoUrl = uri.toString(), modifier = Modifier.fillMaxSize())
            } else {
                AsyncImage(
                    model = uri,
                    contentDescription = "Preview",
                    modifier = Modifier.fillMaxSize(),
                    contentScale = ContentScale.Fit
                )
            }
            IconButton(
                onClick = onDismiss,
                modifier = Modifier.align(Alignment.TopStart).padding(16.dp).background(Color.Black.copy(alpha = 0.6f), CircleShape)
            ) {
                Icon(Icons.Default.Close, "Close", tint = Color.White)
            }
            OutlinedButton(
                onClick = onOpenEditor,
                modifier = Modifier.align(Alignment.BottomCenter).padding(24.dp)
            ) {
                Icon(Icons.Default.Edit, null, modifier = Modifier.size(18.dp))
                Spacer(modifier = Modifier.width(6.dp))
                Text("Edit")
            }
        }
    }
}
