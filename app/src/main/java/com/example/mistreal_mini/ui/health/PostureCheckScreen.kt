package com.example.mistreal_mini.ui.health

import android.Manifest
import android.content.pm.PackageManager
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.camera.core.CameraSelector
import androidx.camera.core.ExperimentalGetImage
import androidx.camera.core.ImageAnalysis
import androidx.camera.core.Preview
import androidx.camera.lifecycle.ProcessCameraProvider
import androidx.camera.view.PreviewView
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.ArrowBack
import androidx.compose.material.icons.filled.Check
import androidx.compose.material.icons.filled.PriorityHigh
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalLifecycleOwner
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.viewinterop.AndroidView
import androidx.core.content.ContextCompat
import androidx.hilt.navigation.compose.hiltViewModel
import kotlinx.coroutines.suspendCancellableCoroutine
import timber.log.Timber
import java.util.concurrent.Executors
import kotlin.coroutines.resume

/**
 * Live posture feedback via the front camera + ML Kit pose detection — see
 * PostureCheckViewModel's doc for exactly what the two checks can and can't
 * actually tell from a single front-facing camera. Not a medical device.
 */
@OptIn(ExperimentalMaterial3Api::class, ExperimentalGetImage::class)
@Composable
fun PostureCheckScreen(
    onBack: () -> Unit,
    viewModel: PostureCheckViewModel = hiltViewModel()
) {
    val context = LocalContext.current
    val lifecycleOwner = LocalLifecycleOwner.current
    val executor = remember { Executors.newSingleThreadExecutor() }

    var hasCameraPermission by remember {
        mutableStateOf(ContextCompat.checkSelfPermission(context, Manifest.permission.CAMERA) == PackageManager.PERMISSION_GRANTED)
    }
    val permissionLauncher = rememberLauncherForActivityResult(ActivityResultContracts.RequestPermission()) { granted ->
        hasCameraPermission = granted
    }
    LaunchedEffect(Unit) {
        if (!hasCameraPermission) permissionLauncher.launch(Manifest.permission.CAMERA)
    }

    val previewView = remember { PreviewView(context) }
    val preview = remember { Preview.Builder().build() }
    val imageAnalysis = remember {
        ImageAnalysis.Builder()
            .setBackpressureStrategy(ImageAnalysis.STRATEGY_KEEP_ONLY_LATEST)
            .build()
            .also { it.setAnalyzer(executor, viewModel::onFrame) }
    }

    LaunchedEffect(hasCameraPermission) {
        if (!hasCameraPermission) return@LaunchedEffect
        val cameraProvider = awaitCameraProvider(context) ?: return@LaunchedEffect
        preview.setSurfaceProvider(previewView.surfaceProvider)
        try {
            cameraProvider.unbindAll()
            cameraProvider.bindToLifecycle(lifecycleOwner, CameraSelector.DEFAULT_FRONT_CAMERA, preview, imageAnalysis)
        } catch (e: Exception) {
            Timber.e(e, "Failed to bind camera for posture check")
        }
    }

    Scaffold(
        topBar = {
            TopAppBar(
                title = { Text("Posture Check") },
                navigationIcon = {
                    IconButton(onClick = onBack) { Icon(Icons.Default.ArrowBack, "Back") }
                }
            )
        }
    ) { padding ->
        Column(modifier = Modifier.padding(padding).fillMaxSize()) {
            if (!hasCameraPermission) {
                Box(modifier = Modifier.fillMaxSize().padding(24.dp), contentAlignment = Alignment.Center) {
                    Column(horizontalAlignment = Alignment.CenterHorizontally) {
                        Text("Camera access is required to check your posture.", textAlign = TextAlign.Center)
                        Spacer(modifier = Modifier.height(16.dp))
                        Button(onClick = { permissionLauncher.launch(Manifest.permission.CAMERA) }) { Text("Grant Camera Access") }
                    }
                }
                return@Column
            }

            Box(modifier = Modifier.fillMaxWidth().weight(1f)) {
                AndroidView(factory = { previewView }, modifier = Modifier.fillMaxSize())
                if (!viewModel.personDetected) {
                    Box(
                        modifier = Modifier
                            .align(Alignment.TopCenter)
                            .padding(16.dp)
                            .background(Color.Black.copy(alpha = 0.6f), RoundedCornerShape(10.dp))
                            .padding(horizontal = 14.dp, vertical = 8.dp)
                    ) {
                        Text("Step back so your shoulders are fully in frame", color = Color.White, style = MaterialTheme.typography.bodySmall)
                    }
                }
            }

            Column(modifier = Modifier.fillMaxWidth().padding(16.dp)) {
                PostureStatusRow(
                    label = "Shoulders",
                    isGood = viewModel.shoulderStatus == ShoulderStatus.LEVEL,
                    isUnknown = viewModel.shoulderStatus == ShoulderStatus.UNKNOWN,
                    text = when (viewModel.shoulderStatus) {
                        ShoulderStatus.LEVEL -> "Level"
                        ShoulderStatus.LEFT_HIGHER -> "Left shoulder is higher"
                        ShoulderStatus.RIGHT_HIGHER -> "Right shoulder is higher"
                        ShoulderStatus.UNKNOWN -> "Checking…"
                    }
                )
                Spacer(modifier = Modifier.height(10.dp))
                PostureStatusRow(
                    label = "Head Position",
                    isGood = viewModel.headStatus == HeadStatus.NEUTRAL,
                    isUnknown = viewModel.headStatus == HeadStatus.UNKNOWN,
                    text = when (viewModel.headStatus) {
                        HeadStatus.NEUTRAL -> "Neutral"
                        HeadStatus.FORWARD -> "Forward head posture detected"
                        HeadStatus.UNKNOWN -> "Checking…"
                    }
                )
                Spacer(modifier = Modifier.height(16.dp))
                DisclaimerText()
            }
        }
    }
}

@Composable
private fun PostureStatusRow(label: String, isGood: Boolean, isUnknown: Boolean, text: String) {
    Row(verticalAlignment = Alignment.CenterVertically) {
        val tint = when {
            isUnknown -> Color.Gray
            isGood -> Color(0xFF4CAF50)
            else -> Color(0xFFFFA726)
        }
        Icon(
            if (isUnknown) Icons.Default.PriorityHigh else if (isGood) Icons.Default.Check else Icons.Default.PriorityHigh,
            null, tint = tint, modifier = Modifier.size(22.dp)
        )
        Spacer(modifier = Modifier.width(10.dp))
        Column {
            Text(label, style = MaterialTheme.typography.labelSmall, color = Color.Gray)
            Text(text, fontWeight = FontWeight.Bold)
        }
    }
}

@Composable
private fun DisclaimerText() {
    Text(
        "Not a medical device. A rough estimate from a single front camera, not a physio-grade assessment — see a professional for real posture concerns.",
        style = MaterialTheme.typography.labelSmall,
        color = Color.Gray,
        textAlign = TextAlign.Center,
        modifier = Modifier.fillMaxWidth()
    )
}

private suspend fun awaitCameraProvider(context: android.content.Context): ProcessCameraProvider? =
    suspendCancellableCoroutine { cont ->
        val future = ProcessCameraProvider.getInstance(context)
        future.addListener({
            try {
                if (cont.isActive) cont.resume(future.get())
            } catch (e: Exception) {
                Timber.e(e, "ProcessCameraProvider unavailable for posture check")
                if (cont.isActive) cont.resume(null)
            }
        }, ContextCompat.getMainExecutor(context))
    }
