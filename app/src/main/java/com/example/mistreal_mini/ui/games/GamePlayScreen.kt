package com.example.mistreal_mini.ui.games

import android.annotation.SuppressLint
import android.view.ViewGroup
import android.webkit.WebResourceError
import android.webkit.WebResourceRequest
import android.webkit.WebSettings
import android.webkit.WebView
import android.webkit.WebViewClient
import androidx.compose.foundation.layout.*
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.ArrowBack
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import androidx.compose.ui.viewinterop.AndroidView
import com.example.mistreal_mini.ui.games.components.GameAdStrip

/**
 * These are third-party pages (or our own self-hosted ones) the app doesn't
 * fully control — no addJavascriptInterface bridge for v1, unlike the
 * Leaflet map's own trusted HTML. domStorageEnabled is new precedent here:
 * neither existing WebView use case needed it, but most browser games rely
 * on localStorage for save state.
 */
@SuppressLint("SetJavaScriptEnabled")
@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun GamePlayScreen(
    title: String,
    playUrl: String,
    onBack: () -> Unit,
    onOpenBrowser: (String) -> Unit = {}
) {
    var isLoading by remember { mutableStateOf(true) }
    // Was silently invisible before: a failed load (offline, the third-party
    // site down, a render crash) left the WebView blank forever with no
    // onReceivedError override to catch it — looked indistinguishable from
    // "the game is just a dead screen." Only flags main-frame failures
    // (isForMainFrame) so a blocked tracker/ad sub-request inside the page
    // doesn't falsely mark the whole game as failed.
    var loadError by remember { mutableStateOf<String?>(null) }

    Scaffold(
        topBar = {
            TopAppBar(
                title = { Text(title) },
                navigationIcon = {
                    IconButton(onClick = onBack) { Icon(Icons.Default.ArrowBack, contentDescription = "Back") }
                }
            )
        }
    ) { padding ->
        Column(modifier = Modifier.padding(padding).fillMaxSize()) {
            Box(modifier = Modifier.weight(1f).fillMaxWidth()) {
                if (playUrl.startsWith("https://")) {
                    var webViewRef by remember { mutableStateOf<WebView?>(null) }
                    AndroidView(
                        factory = { context ->
                            WebView(context).apply {
                                layoutParams = ViewGroup.LayoutParams(
                                    ViewGroup.LayoutParams.MATCH_PARENT,
                                    ViewGroup.LayoutParams.MATCH_PARENT
                                )
                                // Explicitly forcing LAYER_TYPE_HARDWARE here (rather than
                                // leaving the WebView's own default, which is already
                                // hardware-accelerated) is a known footgun on some
                                // Chromium WebView/GPU driver combos: it can disrupt the
                                // compositing path for a WebGL <canvas> specifically,
                                // leaving the page/UI rendering fine while the canvas
                                // itself stays black -- exactly Airforce Assault's symptom
                                // (HUD renders, 3D viewport doesn't). Removed.
                                settings.javaScriptEnabled = true
                                settings.domStorageEnabled = true
                                settings.cacheMode = WebSettings.LOAD_DEFAULT
                                settings.setSupportZoom(false)
                                webViewClient = object : WebViewClient() {
                                    override fun onPageFinished(view: WebView?, url: String?) {
                                        isLoading = false
                                    }
                                    override fun onReceivedError(view: WebView?, request: WebResourceRequest?, error: WebResourceError?) {
                                        if (request?.isForMainFrame == true) {
                                            isLoading = false
                                            loadError = "Couldn't load this game (${error?.description ?: "no connection"})."
                                        }
                                    }
                                }
                                webViewRef = this
                                loadUrl(playUrl)
                            }
                        },
                        modifier = Modifier.fillMaxSize()
                    )
                    if (loadError != null) {
                        Column(
                            modifier = Modifier.fillMaxSize().padding(24.dp),
                            horizontalAlignment = androidx.compose.ui.Alignment.CenterHorizontally,
                            verticalArrangement = Arrangement.Center
                        ) {
                            Text(loadError ?: "", textAlign = androidx.compose.ui.text.style.TextAlign.Center)
                            Spacer(modifier = Modifier.height(12.dp))
                            Button(onClick = {
                                loadError = null
                                isLoading = true
                                webViewRef?.reload()
                            }) { Text("Retry") }
                        }
                    }
                } else {
                    Text(
                        "This game's link isn't secure and can't be opened.",
                        modifier = Modifier.align(androidx.compose.ui.Alignment.Center).padding(24.dp)
                    )
                }
                if (isLoading) {
                    CircularProgressIndicator(modifier = Modifier.align(androidx.compose.ui.Alignment.Center))
                }
            }
            GameAdStrip(modifier = Modifier.padding(8.dp), onOpenBrowser = onOpenBrowser)
        }
    }
}
