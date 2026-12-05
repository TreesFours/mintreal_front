package com.example.mistreal_mini.ui.dashboard.components

import android.annotation.SuppressLint
import android.webkit.WebView
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.viewinterop.AndroidView
import com.example.mistreal_mini.data.api.Article

/**
 * Replaces the old plain-text disaster rendering (which, before the type
 * rename in getInterleavedFeed, mistakenly shared SosAlertCard with the
 * unrelated Guardian broadcast feature). Small single-marker Leaflet map —
 * not the full InteractiveMapView, which needs four ViewModels and a GPS
 * loop this card has no business pulling in for one static pin.
 */
@Composable
fun DisasterAlertCard(article: Article, onOpenBrowser: (String) -> Unit = {}) {
    val meta = article.metadata
    Card(
        modifier = Modifier.fillMaxWidth(),
        shape = RoundedCornerShape(12.dp),
        border = BorderStroke(1.5.dp, Color(0xFFD32F2F))
    ) {
        Column {
            if (meta?.latitude != null && meta.longitude != null) {
                DisasterMiniMap(
                    latitude = meta.latitude,
                    longitude = meta.longitude,
                    severity = meta.severity ?: "ALERT",
                    label = article.title
                )
            }
            Column(modifier = Modifier.padding(16.dp)) {
                Row {
                    Text("🌋 HAZARD ALERT", color = Color(0xFFD32F2F), fontWeight = FontWeight.Bold)
                    Spacer(modifier = Modifier.weight(1f))
                    meta?.magnitude?.let { Text("M${it}", fontWeight = FontWeight.Bold, color = Color(0xFFD32F2F)) }
                }
                Spacer(modifier = Modifier.height(4.dp))
                Text(article.title, fontWeight = FontWeight.Bold)
                if (article.description != null) {
                    Spacer(modifier = Modifier.height(4.dp))
                    Text(article.description, style = MaterialTheme.typography.bodySmall, color = Color.Gray)
                }
                // Earthquake-only field (GDACS hazards never carry depth) — shown
                // only when the API actually returned it, not a fixed slot.
                meta?.depthKm?.let {
                    Spacer(modifier = Modifier.height(4.dp))
                    Text("Depth: ${it}km", style = MaterialTheme.typography.bodySmall, color = Color.Gray)
                }
                if (article.url.isNotBlank()) {
                    Spacer(modifier = Modifier.height(8.dp))
                    Text(
                        "View official source →",
                        style = MaterialTheme.typography.labelSmall,
                        fontWeight = FontWeight.Bold,
                        color = MaterialTheme.colorScheme.primary,
                        modifier = Modifier.clickable { onOpenBrowser(article.url) }
                    )
                }
            }
        }
    }
}

@SuppressLint("SetJavaScriptEnabled")
@Composable
private fun DisasterMiniMap(latitude: Double, longitude: Double, severity: String, label: String) {
    AndroidView(
        modifier = Modifier.fillMaxWidth().height(160.dp),
        factory = { context ->
            WebView(context).apply {
                settings.javaScriptEnabled = true
                // Same class of gap as the YouTube player fix earlier this
                // session -- Leaflet's own internal state can depend on
                // localStorage, and this was never set here at all.
                settings.domStorageEnabled = true
                // Matches the main tactical map's WebView config exactly
                // (InteractiveMapView.kt) -- that one is confirmed working
                // on a real device, this one wasn't fully mirrored. databaseEnabled
                // plus a real browser user-agent (some CDN/tile hosts behave
                // differently for WebView's default, oddly-formed UA string).
                settings.databaseEnabled = true
                settings.userAgentString = "Mozilla/5.0 (Linux; Android 10; K) AppleWebKit/537.36 (KHTML, like Gecko) Chrome/120.0.0.0 Mobile Safari/537.36 MistrealApp/1.0"
                // Nothing logged either console messages or failed tile/
                // script loads before -- a genuinely blank map (confirmed
                // by screenshot) and a script error both looked identical
                // from here. Tagged DisasterMiniMap in logcat.
                webChromeClient = object : android.webkit.WebChromeClient() {
                    override fun onConsoleMessage(message: android.webkit.ConsoleMessage): Boolean {
                        timber.log.Timber.tag("DisasterMiniMap").d(
                            "${message.message()} (${message.sourceId()}:${message.lineNumber()})"
                        )
                        return true
                    }
                }
                webViewClient = object : android.webkit.WebViewClient() {
                    override fun onReceivedHttpError(
                        view: WebView?,
                        request: android.webkit.WebResourceRequest?,
                        errorResponse: android.webkit.WebResourceResponse?
                    ) {
                        timber.log.Timber.tag("DisasterMiniMap").w(
                            "HTTP ${errorResponse?.statusCode} for ${request?.url}"
                        )
                    }
                }
                // Was loadDataWithBaseURL(null, ...) -- a null baseUrl gives
                // the loaded page an opaque/null origin, a known WebView
                // gotcha that can silently break DOM storage access and
                // cross-origin resource loading (the CDN script/css, the
                // tile images) on some devices, even with domStorageEnabled
                // set, depending on the WebView provider/version. The main
                // tactical map uses a real https baseUrl and is confirmed
                // working on-device; matching that here instead of guessing
                // this was fine because it "should" still work.
                loadDataWithBaseURL("https://server.arcgisonline.com", getDisasterMapHtml(latitude, longitude, severity, label), "text/html", "UTF-8", null)
            }
        }
    )
}

private fun getDisasterMapHtml(lat: Double, lon: Double, severity: String, label: String): String {
    val markerColor = when (severity.lowercase()) {
        "severe", "critical", "high" -> "#D32F2F"
        "moderate", "medium" -> "#F57C00"
        else -> "#FBC02D"
    }
    // Escape only what can realistically appear in a title/label — this is
    // backend-sourced text (USGS/GDACS), not user input, but still never
    // worth trusting blindly inside an inline <script> string.
    val safeLabel = label.replace("\\", "\\\\").replace("'", "\\'").replace("\n", " ")
    return """
        <!DOCTYPE html>
        <html>
        <head>
            <meta name="viewport" content="width=device-width, initial-scale=1.0, maximum-scale=1.0, user-scalable=no" />
            <link rel="stylesheet" href="https://unpkg.com/leaflet@1.9.4/dist/leaflet.css" />
            <script src="https://unpkg.com/leaflet@1.9.4/dist/leaflet.js"></script>
            <style>
                html, body, #map { height: 100%; width: 100%; margin: 0; background: #0F172A; }
                .leaflet-container { background: #0F172A !important; }
            </style>
        </head>
        <body>
            <div id="map"></div>
            <script>
                var map = L.map('map', { zoomControl: false, attributionControl: false }).setView([$lat, $lon], 6);
                // CartoDB's free anonymous basemap tier no longer exists —
                // confirmed on the tactical map's identical layer, every
                // tile comes back with an "API KEY REQUIRED" watermark
                // baked in instead of real map data (a real HTTP 200, so it
                // never looked like a failure from the outside). Esri's
                // dark-canvas tiles are the same keyless fix used there.
                L.tileLayer('https://server.arcgisonline.com/ArcGIS/rest/services/Canvas/World_Dark_Gray_Base/MapServer/tile/{z}/{y}/{x}', { maxNativeZoom: 16, maxZoom: 18 }).addTo(map);
                var marker = L.circleMarker([$lat, $lon], {
                    radius: 10, color: '$markerColor', fillColor: '$markerColor', fillOpacity: 0.7, weight: 2
                }).addTo(map);
                marker.bindPopup('$safeLabel').openPopup();
            </script>
        </body>
        </html>
    """.trimIndent()
}
