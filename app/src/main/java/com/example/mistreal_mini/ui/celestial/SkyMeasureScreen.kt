package com.example.mistreal_mini.ui.celestial

import android.Manifest
import android.content.pm.PackageManager
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.camera.core.CameraSelector
import androidx.camera.core.Preview
import androidx.camera.lifecycle.ProcessCameraProvider
import androidx.camera.view.PreviewView
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.layout.*
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.filled.Refresh
import androidx.compose.material.icons.filled.Settings
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.onGloballyPositioned
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalLifecycleOwner
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.viewinterop.AndroidView
import androidx.core.content.ContextCompat
import androidx.hilt.navigation.compose.hiltViewModel
import timber.log.Timber
import kotlin.coroutines.resume
import kotlin.coroutines.suspendCoroutine

/**
 * AR sky measuring tool. Device orientation (azimuth/pitch, SensorRepository)
 * plus a simple pinhole-camera projection (SkyMeasureOverlay) stands in for
 * real computer-vision star tracking -- good enough to show a relative
 * angle/analogy-distance between two sky points without needing plate-
 * solving or any external star-catalog matching.
 */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun SkyMeasureScreen(
    targetBodyId: String? = null,
    targetBodyName: String? = null,
    onBack: () -> Unit,
    onOpenSettings: () -> Unit,
    viewModel: SkyMeasureViewModel = hiltViewModel()
) {
    val context = LocalContext.current
    val lifecycleOwner = LocalLifecycleOwner.current

    LaunchedEffect(targetBodyId) {
        if (targetBodyId != null) viewModel.loadAnchorBody(targetBodyId, targetBodyName ?: targetBodyId)
    }

    var hasCameraPermission by remember {
        mutableStateOf(ContextCompat.checkSelfPermission(context, Manifest.permission.CAMERA) == PackageManager.PERMISSION_GRANTED)
    }
    val permissionLauncher = rememberLauncherForActivityResult(ActivityResultContracts.RequestPermission()) { granted ->
        hasCameraPermission = granted
    }
    LaunchedEffect(Unit) {
        if (!hasCameraPermission) permissionLauncher.launch(Manifest.permission.CAMERA)
    }

    val deviceAzimuth by viewModel.deviceAzimuth
    val devicePitch by viewModel.devicePitch
    val anchorPoint by viewModel.anchorPoint
    val pointA by viewModel.pointA
    val pointB by viewModel.pointB

    Scaffold(
        topBar = {
            TopAppBar(
                title = { Text(if (targetBodyId != null) "MEASURE: ${targetBodyName?.uppercase() ?: targetBodyId}" else "SKY MEASURE") },
                navigationIcon = {
                    IconButton(onClick = onBack) { Icon(Icons.AutoMirrored.Filled.ArrowBack, contentDescription = "Back") }
                },
                actions = {
                    IconButton(onClick = { viewModel.reset() }) { Icon(Icons.Default.Refresh, contentDescription = "Reset points") }
                    IconButton(onClick = onOpenSettings) { Icon(Icons.Default.Settings, contentDescription = "Sky measure settings") }
                }
            )
        }
    ) { padding ->
        Box(modifier = Modifier.padding(padding).fillMaxSize()) {
            if (!hasCameraPermission) {
                Column(
                    modifier = Modifier.fillMaxSize(),
                    horizontalAlignment = Alignment.CenterHorizontally,
                    verticalArrangement = Arrangement.Center
                ) {
                    Text("Camera access is needed to align the sky overlay.")
                    Spacer(modifier = Modifier.height(12.dp))
                    Button(onClick = { permissionLauncher.launch(Manifest.permission.CAMERA) }) {
                        Text("Grant Camera Access")
                    }
                }
                return@Box
            }

            val previewView = remember { PreviewView(context) }
            val preview = remember { Preview.Builder().build() }

            LaunchedEffect(Unit) {
                val cameraProvider = awaitCameraProviderForSkyMeasure(context) ?: return@LaunchedEffect
                preview.setSurfaceProvider(previewView.surfaceProvider)
                try {
                    cameraProvider.unbindAll()
                    cameraProvider.bindToLifecycle(lifecycleOwner, CameraSelector.DEFAULT_BACK_CAMERA, preview)
                } catch (e: Exception) {
                    Timber.e(e, "Failed to bind camera for sky measuring")
                }
            }

            var canvasWidthPx by remember { mutableFloatStateOf(0f) }
            var canvasHeightPx by remember { mutableFloatStateOf(0f) }

            AndroidView(
                factory = { previewView },
                modifier = Modifier.fillMaxSize()
            )

            SkyMeasureOverlay(
                deviceAzimuth = deviceAzimuth,
                devicePitch = devicePitch,
                anchorPoint = anchorPoint,
                pointA = pointA,
                pointB = pointB,
                accentColorHex = viewModel.colorHex.value,
                unit = viewModel.unit.value,
                scalePerDegree = viewModel.scalePerDegree.value,
                modifier = Modifier
                    .fillMaxSize()
                    .onGloballyPositioned { coordinates ->
                        canvasWidthPx = coordinates.size.width.toFloat()
                        canvasHeightPx = coordinates.size.height.toFloat()
                    }
                    .pointerInput(Unit) {
                        detectTapGestures { tapOffset ->
                            if (canvasWidthPx <= 0f) return@detectTapGestures
                            val pxPerDegree = canvasWidthPx / ASSUMED_HORIZONTAL_FOV_DEGREES
                            val offsetAz = (tapOffset.x - canvasWidthPx / 2f) / pxPerDegree
                            val offsetEl = (canvasHeightPx / 2f - tapOffset.y) / pxPerDegree
                            viewModel.onScreenTap(offsetAz, offsetEl)
                        }
                    }
            )

            Text(
                "Tap the sky to mark a point. ${if (targetBodyId != null) "The highlighted reticle is $targetBodyName's real position." else "Tap twice to measure between two points."}",
                modifier = Modifier.align(Alignment.BottomCenter).padding(16.dp),
                fontSize = 12.sp,
                color = Color.White
            )
        }
    }
}

private suspend fun awaitCameraProviderForSkyMeasure(context: android.content.Context): ProcessCameraProvider? =
    suspendCoroutine { cont ->
        val future = ProcessCameraProvider.getInstance(context)
        future.addListener({
            try {
                cont.resume(future.get())
            } catch (e: Exception) {
                Timber.e(e, "ProcessCameraProvider unavailable for sky measuring")
                cont.resume(null)
            }
        }, ContextCompat.getMainExecutor(context))
    }
