package com.example.mistreal_mini.ui.novels

import android.graphics.Bitmap
import android.graphics.pdf.PdfRenderer
import android.os.ParcelFileDescriptor
import androidx.compose.foundation.Image
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.unit.dp
import com.example.mistreal_mini.util.BookDownloader
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import java.io.File

/**
 * android.graphics.pdf.PdfRenderer is a real, built-in Android API (no new
 * dependency) — renders each page to a Bitmap on demand. Pages render
 * lazily as the LazyColumn scrolls into them, not all at once; a 400-page
 * scan held as 400 full-resolution bitmaps simultaneously would exhaust
 * memory fast.
 */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun PdfViewerScreen(
    title: String,
    pdfUrl: String,
    onBack: () -> Unit
) {
    val context = LocalContext.current
    var downloadedBytes by remember { mutableStateOf(0L) }
    var totalBytes by remember { mutableStateOf(0L) }
    var localFile by remember { mutableStateOf<File?>(null) }
    var pageCount by remember { mutableStateOf(0) }
    var errorMessage by remember { mutableStateOf<String?>(null) }

    LaunchedEffect(pdfUrl) {
        val safeName = title.replace(Regex("[^A-Za-z0-9._-]"), "_").take(80) + ".pdf"
        val file = BookDownloader.downloadForReading(context, pdfUrl, safeName) { downloaded, total ->
            downloadedBytes = downloaded
            totalBytes = total
        }
        if (file == null) {
            errorMessage = "Couldn't download this book — try again."
        } else {
            val count = withContext(Dispatchers.IO) {
                try {
                    ParcelFileDescriptor.open(file, ParcelFileDescriptor.MODE_READ_ONLY).use { pfd ->
                        PdfRenderer(pfd).use { it.pageCount }
                    }
                } catch (e: Exception) {
                    -1
                }
            }
            if (count <= 0) {
                errorMessage = "This file isn't a readable PDF."
            } else {
                localFile = file
                pageCount = count
            }
        }
    }

    Scaffold(
        topBar = {
            TopAppBar(
                title = { Text(title, maxLines = 1) },
                navigationIcon = { IconButton(onClick = onBack) { Icon(Icons.AutoMirrored.Filled.ArrowBack, "Back") } }
            )
        }
    ) { padding ->
        Box(modifier = Modifier.padding(padding).fillMaxSize()) {
            when {
                errorMessage != null -> {
                    Text(errorMessage!!, color = MaterialTheme.colorScheme.error, modifier = Modifier.align(Alignment.Center).padding(24.dp))
                }
                localFile == null -> {
                    Column(modifier = Modifier.align(Alignment.Center), horizontalAlignment = Alignment.CenterHorizontally) {
                        CircularProgressIndicator()
                        Spacer(modifier = Modifier.height(12.dp))
                        if (totalBytes > 0) {
                            val mb = downloadedBytes / 1_000_000
                            val totalMb = totalBytes / 1_000_000
                            Text("Downloading… ${mb}MB / ${totalMb}MB", color = Color.Gray)
                        } else {
                            Text("Downloading…", color = Color.Gray)
                        }
                    }
                }
                else -> PdfPageList(localFile!!, pageCount)
            }
        }
    }
}

@Composable
private fun PdfPageList(file: File, pageCount: Int) {
    val density = LocalDensity.current
    val widthPx = with(density) { 360.dp.roundToPx() }

    LazyColumn(
        modifier = Modifier.fillMaxSize(),
        contentPadding = PaddingValues(12.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp)
    ) {
        items(pageCount, key = { it }) { index ->
            var bitmap by remember(index) { mutableStateOf<Bitmap?>(null) }
            LaunchedEffect(index) {
                bitmap = withContext(Dispatchers.IO) {
                    try {
                        ParcelFileDescriptor.open(file, ParcelFileDescriptor.MODE_READ_ONLY).use { pfd ->
                            PdfRenderer(pfd).use { renderer ->
                                renderer.openPage(index).use { page ->
                                    val height = (widthPx.toFloat() / page.width * page.height).toInt().coerceAtLeast(1)
                                    val bmp = Bitmap.createBitmap(widthPx, height, Bitmap.Config.ARGB_8888)
                                    page.render(bmp, null, null, PdfRenderer.Page.RENDER_MODE_FOR_DISPLAY)
                                    bmp
                                }
                            }
                        }
                    } catch (e: Exception) {
                        null
                    }
                }
            }
            Box(modifier = Modifier.fillMaxWidth(), contentAlignment = Alignment.Center) {
                val bmp = bitmap
                if (bmp != null) {
                    Image(
                        bitmap = bmp.asImageBitmap(),
                        contentDescription = "Page ${index + 1}",
                        modifier = Modifier.fillMaxWidth(),
                        contentScale = ContentScale.FillWidth
                    )
                } else {
                    Box(modifier = Modifier.fillMaxWidth().height(480.dp), contentAlignment = Alignment.Center) {
                        CircularProgressIndicator(modifier = Modifier.size(24.dp))
                    }
                }
            }
        }
    }
}
