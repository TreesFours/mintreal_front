package com.example.mistreal_mini.ui.health

import android.net.Uri
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.grid.GridCells
import androidx.compose.foundation.lazy.grid.LazyVerticalGrid
import androidx.compose.foundation.lazy.grid.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.ArrowBack
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.Delete
import androidx.compose.material.icons.filled.PhotoCamera
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.window.Dialog
import androidx.core.content.FileProvider
import androidx.hilt.navigation.compose.hiltViewModel
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import coil.compose.AsyncImage
import com.example.mistreal_mini.data.local.entity.SkinPhotoEntity
import java.io.File
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

/**
 * A non-diagnostic photo log over time, not a skin-condition analyzer —
 * just lets a photo of the same spot be compared side by side across
 * dates. Capture goes through a cache file (the only path FileProvider's
 * file_paths.xml actually declares) and is then copied into the app's own
 * filesDir for permanent storage, since cache can be cleared by the OS at
 * any time and this timeline needs to survive that.
 */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun SkinPhotoTimelineScreen(
    onBack: () -> Unit,
    viewModel: SkinPhotoViewModel = hiltViewModel()
) {
    val context = LocalContext.current
    val photos by viewModel.photos.collectAsStateWithLifecycle()
    var pendingCaptureUri by remember { mutableStateOf<Uri?>(null) }
    var pendingCaptureFile by remember { mutableStateOf<File?>(null) }
    var showLabelDialog by remember { mutableStateOf(false) }
    var selectedPhoto by remember { mutableStateOf<SkinPhotoEntity?>(null) }

    val cameraLauncher = rememberLauncherForActivityResult(ActivityResultContracts.TakePicture()) { success ->
        if (success) {
            showLabelDialog = true
        } else {
            pendingCaptureUri = null
            pendingCaptureFile = null
        }
    }

    fun launchCapture() {
        val cacheFile = File(context.cacheDir, "skin_capture_${System.currentTimeMillis()}.jpg")
        val uri = FileProvider.getUriForFile(context, "${context.packageName}.fileprovider", cacheFile)
        pendingCaptureFile = cacheFile
        pendingCaptureUri = uri
        cameraLauncher.launch(uri)
    }

    Scaffold(
        topBar = {
            TopAppBar(
                title = { Text("Skin Photo Timeline") },
                navigationIcon = {
                    IconButton(onClick = onBack) { Icon(Icons.Default.ArrowBack, "Back") }
                }
            )
        },
        floatingActionButton = {
            FloatingActionButton(onClick = { launchCapture() }) {
                Icon(Icons.Default.Add, "Take Photo")
            }
        }
    ) { padding ->
        Column(modifier = Modifier.padding(padding).fillMaxSize()) {
            Text(
                "Not a diagnostic tool — just a timeline to compare the same spot across dates. See a doctor for anything that concerns you.",
                style = MaterialTheme.typography.labelSmall,
                color = Color.Gray,
                modifier = Modifier.padding(16.dp)
            )

            if (photos.isEmpty()) {
                Box(modifier = Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
                    Column(horizontalAlignment = Alignment.CenterHorizontally) {
                        Icon(Icons.Default.PhotoCamera, null, tint = Color.Gray, modifier = Modifier.size(40.dp))
                        Spacer(modifier = Modifier.height(12.dp))
                        Text("No photos yet — tap + to take your first one.", color = Color.Gray, textAlign = TextAlign.Center)
                    }
                }
            } else {
                LazyVerticalGrid(
                    columns = GridCells.Fixed(2),
                    contentPadding = PaddingValues(12.dp),
                    horizontalArrangement = Arrangement.spacedBy(10.dp),
                    verticalArrangement = Arrangement.spacedBy(10.dp)
                ) {
                    items(photos, key = { it.id }) { photo ->
                        SkinPhotoThumb(photo = photo, onClick = { selectedPhoto = photo })
                    }
                }
            }
        }
    }

    if (showLabelDialog && pendingCaptureFile != null) {
        SaveSkinPhotoDialog(
            onDismiss = {
                pendingCaptureFile?.delete()
                pendingCaptureFile = null
                pendingCaptureUri = null
                showLabelDialog = false
            },
            onSave = { areaLabel, note ->
                val cacheFile = pendingCaptureFile!!
                val permanentDir = File(context.filesDir, "skin_photos").apply { mkdirs() }
                val permanentFile = File(permanentDir, cacheFile.name)
                cacheFile.copyTo(permanentFile, overwrite = true)
                cacheFile.delete()
                viewModel.savePhoto(permanentFile.absolutePath, areaLabel.ifBlank { null }, note.ifBlank { null })
                pendingCaptureFile = null
                pendingCaptureUri = null
                showLabelDialog = false
            }
        )
    }

    if (selectedPhoto != null) {
        SkinPhotoDetailDialog(
            photo = selectedPhoto!!,
            onDismiss = { selectedPhoto = null },
            onDelete = {
                viewModel.deletePhoto(selectedPhoto!!)
                selectedPhoto = null
            }
        )
    }
}

@Composable
private fun SkinPhotoThumb(photo: SkinPhotoEntity, onClick: () -> Unit) {
    val dateText = remember(photo.timestamp) {
        SimpleDateFormat("MMM d, yyyy", Locale.getDefault()).format(Date(photo.timestamp))
    }
    Column(modifier = Modifier.clickable { onClick() }) {
        AsyncImage(
            model = File(photo.filePath),
            contentDescription = photo.areaLabel,
            modifier = Modifier.fillMaxWidth().height(140.dp).clip(RoundedCornerShape(12.dp)),
            contentScale = ContentScale.Crop
        )
        Spacer(modifier = Modifier.height(4.dp))
        Text(photo.areaLabel ?: dateText, fontWeight = FontWeight.Bold, style = MaterialTheme.typography.labelSmall, maxLines = 1)
        Text(dateText, style = MaterialTheme.typography.labelSmall, color = Color.Gray)
    }
}

@Composable
private fun SaveSkinPhotoDialog(onDismiss: () -> Unit, onSave: (areaLabel: String, note: String) -> Unit) {
    var areaLabel by remember { mutableStateOf("") }
    var note by remember { mutableStateOf("") }
    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text("Save Photo") },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                OutlinedTextField(
                    value = areaLabel, onValueChange = { areaLabel = it },
                    label = { Text("Area (optional, e.g. \"left forearm\")") },
                    singleLine = true, modifier = Modifier.fillMaxWidth()
                )
                OutlinedTextField(
                    value = note, onValueChange = { note = it },
                    label = { Text("Note (optional)") },
                    modifier = Modifier.fillMaxWidth()
                )
            }
        },
        confirmButton = { Button(onClick = { onSave(areaLabel, note) }) { Text("Save") } },
        dismissButton = { TextButton(onClick = onDismiss) { Text("Discard") } }
    )
}

@Composable
private fun SkinPhotoDetailDialog(photo: SkinPhotoEntity, onDismiss: () -> Unit, onDelete: () -> Unit) {
    val dateText = remember(photo.timestamp) {
        SimpleDateFormat("MMMM d, yyyy 'at' h:mm a", Locale.getDefault()).format(Date(photo.timestamp))
    }
    Dialog(onDismissRequest = onDismiss) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .clip(RoundedCornerShape(20.dp))
                .background(MaterialTheme.colorScheme.surface)
                .padding(16.dp)
        ) {
            Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween, verticalAlignment = Alignment.CenterVertically) {
                Text(photo.areaLabel ?: "Photo", fontWeight = FontWeight.Bold, style = MaterialTheme.typography.titleMedium)
                Row {
                    IconButton(onClick = onDelete) { Icon(Icons.Default.Delete, "Delete", tint = Color.Red.copy(alpha = 0.7f)) }
                    IconButton(onClick = onDismiss) { Icon(Icons.Default.Close, "Close") }
                }
            }
            AsyncImage(
                model = File(photo.filePath),
                contentDescription = photo.areaLabel,
                modifier = Modifier.fillMaxWidth().height(320.dp).clip(RoundedCornerShape(12.dp)),
                contentScale = ContentScale.Fit
            )
            Spacer(modifier = Modifier.height(8.dp))
            Text(dateText, style = MaterialTheme.typography.bodySmall, color = Color.Gray)
            if (!photo.note.isNullOrBlank()) {
                Spacer(modifier = Modifier.height(4.dp))
                Text(photo.note, style = MaterialTheme.typography.bodyMedium)
            }
        }
    }
}
