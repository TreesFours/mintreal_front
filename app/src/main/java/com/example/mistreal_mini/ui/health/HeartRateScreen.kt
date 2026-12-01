package com.example.mistreal_mini.ui.health

import android.Manifest
import android.content.pm.PackageManager
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.camera.core.CameraSelector
import androidx.camera.core.ImageAnalysis
import androidx.camera.core.Preview
import androidx.camera.lifecycle.ProcessCameraProvider
import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.animation.core.RepeatMode
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.tween
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.ArrowBack
import androidx.compose.material.icons.filled.Favorite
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
import androidx.compose.ui.unit.sp
import androidx.core.content.ContextCompat
import androidx.hilt.navigation.compose.hiltViewModel
import kotlinx.coroutines.suspendCancellableCoroutine
import timber.log.Timber
import java.util.concurrent.Executors
import kotlin.coroutines.resume

/**
 * Camera + flash heart rate reader — see HeartRateViewModel's doc for the
 * actual technique (photoplethysmography via the flash + rear lens). Not a
 * medical device; the disclaimer here is load-bearing, not decoration.
 */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun HeartRateScreen(
    onBack: () -> Unit,
    viewModel: HeartRateViewModel = hiltViewModel()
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

    val imageAnalysis = remember {
        ImageAnalysis.Builder()
            .setBackpressureStrategy(ImageAnalysis.STRATEGY_KEEP_ONLY_LATEST)
            .build()
            .also { it.setAnalyzer(executor, viewModel::onFrame) }
    }

    var camera by remember { mutableStateOf<androidx.camera.core.Camera?>(null) }

    DisposableEffect(hasCameraPermission) {
        onDispose {
            camera?.cameraControl?.enableTorch(false)
        }
    }

    LaunchedEffect(hasCameraPermission) {
        if (!hasCameraPermission) return@LaunchedEffect
        val cameraProvider = awaitCameraProvider(context) ?: return@LaunchedEffect
        val preview = Preview.Builder().build()
        try {
            cameraProvider.unbindAll()
            camera = cameraProvider.bindToLifecycle(
                lifecycleOwner, CameraSelector.DEFAULT_BACK_CAMERA, preview, imageAnalysis
            )
        } catch (e: Exception) {
            Timber.e(e, "Failed to bind camera for heart rate reading")
        }
    }

    // Torch only needs to be on while actually measuring -- no reason to
    // blind the user or drain the battery while they're just reading the
    // instructions on the idle screen.
    LaunchedEffect(viewModel.state) {
        camera?.cameraControl?.enableTorch(viewModel.state == HeartRateState.MEASURING)
    }

    Scaffold(
        topBar = {
            TopAppBar(
                title = { Text("Heart Rate") },
                navigationIcon = {
                    IconButton(onClick = onBack) { Icon(Icons.Default.ArrowBack, "Back") }
                }
            )
        }
    ) { padding ->
        Column(
            modifier = Modifier.padding(padding).fillMaxSize().padding(24.dp),
            horizontalAlignment = Alignment.CenterHorizontally,
            verticalArrangement = Arrangement.Center
        ) {
            if (!hasCameraPermission) {
                Text("Camera access is required to read your pulse.", textAlign = TextAlign.Center)
                Spacer(modifier = Modifier.height(16.dp))
                Button(onClick = { permissionLauncher.launch(Manifest.permission.CAMERA) }) { Text("Grant Camera Access") }
                return@Column
            }

            when (viewModel.state) {
                HeartRateState.IDLE -> {
                    PulseIcon(animated = false)
                    Spacer(modifier = Modifier.height(24.dp))
                    Text(
                        "Cover the rear camera and flash completely with your fingertip, press gently but don't squeeze, and hold still for 15 seconds.",
                        textAlign = TextAlign.Center,
                        style = MaterialTheme.typography.bodyMedium
                    )
                    Spacer(modifier = Modifier.height(24.dp))
                    Button(onClick = { viewModel.startMeasurement() }) {
                        Icon(Icons.Default.Favorite, null, modifier = Modifier.size(18.dp))
                        Spacer(modifier = Modifier.width(8.dp))
                        Text("Start Measuring")
                    }
                }

                HeartRateState.MEASURING -> {
                    PulseIcon(animated = true)
                    Spacer(modifier = Modifier.height(24.dp))
                    val progress = (viewModel.elapsedMs.toFloat() / HeartRateViewModel.MEASUREMENT_DURATION_MS).coerceIn(0f, 1f)
                    LinearProgressIndicator(progress = { progress }, modifier = Modifier.fillMaxWidth(0.7f))
                    Spacer(modifier = Modifier.height(12.dp))
                    Text("Hold still… ${((HeartRateViewModel.MEASUREMENT_DURATION_MS - viewModel.elapsedMs) / 1000 + 1).coerceAtLeast(0)}s", style = MaterialTheme.typography.bodyMedium)
                    Spacer(modifier = Modifier.height(16.dp))
                    TextButton(onClick = { viewModel.cancelMeasurement() }) { Text("Cancel") }
                }

                HeartRateState.RESULT -> {
                    Text(
                        "${viewModel.resultBpm}",
                        fontSize = 72.sp,
                        fontWeight = FontWeight.Black,
                        color = MaterialTheme.colorScheme.primary
                    )
                    Text("BPM", style = MaterialTheme.typography.labelLarge, color = Color.Gray)
                    Spacer(modifier = Modifier.height(24.dp))
                    Button(onClick = { viewModel.reset() }) { Text("Measure Again") }
                    Spacer(modifier = Modifier.height(24.dp))
                    DisclaimerText()
                }

                HeartRateState.LOW_SIGNAL -> {
                    Text("Couldn't get a clean reading.", fontWeight = FontWeight.Bold)
                    Spacer(modifier = Modifier.height(8.dp))
                    Text(
                        "Make sure your fingertip fully covers both the camera lens and the flash, press gently, and keep your hand still.",
                        textAlign = TextAlign.Center,
                        style = MaterialTheme.typography.bodyMedium,
                        color = Color.Gray
                    )
                    Spacer(modifier = Modifier.height(24.dp))
                    Button(onClick = { viewModel.reset() }) { Text("Try Again") }
                }
            }

            if (viewModel.state == HeartRateState.IDLE) {
                Spacer(modifier = Modifier.height(32.dp))
                DisclaimerText()
            }
        }
    }
}

@Composable
private fun PulseIcon(animated: Boolean) {
    val scale by rememberInfiniteTransitionScale(animated)
    Box(
        modifier = Modifier
            .size((80 * scale).dp)
            .clip(CircleShape)
            .background(Color(0xFFE53935).copy(alpha = 0.15f)),
        contentAlignment = Alignment.Center
    ) {
        Icon(
            Icons.Default.Favorite,
            contentDescription = null,
            tint = Color(0xFFE53935),
            modifier = Modifier.size(48.dp)
        )
    }
}

@Composable
private fun rememberInfiniteTransitionScale(animated: Boolean): State<Float> {
    val transition = rememberInfiniteTransition(label = "pulse")
    return transition.animateFloat(
        initialValue = 1f,
        targetValue = if (animated) 1.25f else 1f,
        animationSpec = infiniteRepeatable(
            animation = tween(600, easing = FastOutSlowInEasing),
            repeatMode = RepeatMode.Reverse
        ),
        label = "pulse-scale"
    )
}

@Composable
private fun DisclaimerText() {
    Text(
        "Not a medical device. This is a rough estimate using your phone's camera, not a diagnostic tool — see a doctor for real medical concerns.",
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
                Timber.e(e, "ProcessCameraProvider unavailable for heart rate reading")
                if (cont.isActive) cont.resume(null)
            }
        }, ContextCompat.getMainExecutor(context))
    }
