package com.example.mistreal_mini.ui.components

import android.annotation.SuppressLint
import android.webkit.JavascriptInterface
import android.webkit.WebView
import androidx.compose.foundation.layout.*
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.unit.dp
import androidx.compose.ui.viewinterop.AndroidView
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties

/**
 * Full-screen "drop a pin" map, for any flow that needs a lat/lon without
 * the full InteractiveMapView's business/intel/disaster layers (first use:
 * the comfort-meetup location picker). Tap anywhere to place/move the
 * marker, then Confirm. Mirrors DisasterAlertCard's DisasterMiniMap WebView
 * config (same keyless Esri tile layer, same real-baseUrl/userAgent fix
 * for the null-origin DOM-storage gotcha) since that config is the one
 * confirmed working on-device.
 */
@SuppressLint("SetJavaScriptEnabled")
@Composable
fun LocationPickerDialog(
    initialLat: Double? = null,
    initialLon: Double? = null,
    onDismiss: () -> Unit,
    onLocationPicked: (Double, Double) -> Unit
) {
    var pickedCoords by remember {
        mutableStateOf(if (initialLat != null && initialLon != null) initialLat to initialLon else null)
    }

    Dialog(onDismissRequest = onDismiss, properties = DialogProperties(usePlatformDefaultWidth = false)) {
        Surface(modifier = Modifier.fillMaxSize()) {
            Box(modifier = Modifier.fillMaxSize()) {
                AndroidView(
                    modifier = Modifier.fillMaxSize(),
                    factory = { context ->
                        WebView(context).apply {
                            settings.javaScriptEnabled = true
                            settings.domStorageEnabled = true
                            settings.databaseEnabled = true
                            settings.userAgentString = "Mozilla/5.0 (Linux; Android 10; K) AppleWebKit/537.36 (KHTML, like Gecko) Chrome/120.0.0.0 Mobile Safari/537.36 MistrealApp/1.0"
                            addJavascriptInterface(object {
                                @JavascriptInterface
                                fun onMapTapped(lat: Double, lon: Double) {
                                    pickedCoords = lat to lon
                                }
                            }, "LocationPickerBridge")
                            loadDataWithBaseURL(
                                "https://server.arcgisonline.com",
                                getPickerHtml(initialLat, initialLon),
                                "text/html",
                                "UTF-8",
                                null
                            )
                        }
                    }
                )
                Surface(
                    modifier = Modifier
                        .align(Alignment.TopCenter)
                        .padding(16.dp),
                    color = Color(0xCC000000),
                    shape = androidx.compose.foundation.shape.RoundedCornerShape(8.dp)
                ) {
                    Text(
                        "Tap the map to drop a pin",
                        color = Color.White,
                        modifier = Modifier.padding(horizontal = 16.dp, vertical = 8.dp)
                    )
                }
                Row(
                    modifier = Modifier
                        .align(Alignment.BottomCenter)
                        .fillMaxWidth()
                        .padding(16.dp),
                    horizontalArrangement = Arrangement.spacedBy(12.dp)
                ) {
                    Button(
                        onClick = onDismiss,
                        modifier = Modifier.weight(1f),
                        colors = ButtonDefaults.buttonColors(containerColor = Color.Gray)
                    ) { Text("Cancel") }
                    Button(
                        onClick = { pickedCoords?.let { (lat, lon) -> onLocationPicked(lat, lon) } },
                        modifier = Modifier.weight(1f),
                        enabled = pickedCoords != null
                    ) { Text(if (pickedCoords != null) "Confirm Pin" else "Tap to place pin") }
                }
            }
        }
    }
}

private fun getPickerHtml(initialLat: Double?, initialLon: Double?): String {
    val lat = initialLat ?: 0.0
    val lon = initialLon ?: 0.0
    val zoom = if (initialLat != null) 14 else 2
    val hasInitialMarker = initialLat != null && initialLon != null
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
                var map = L.map('map', { zoomControl: true, attributionControl: false }).setView([$lat, $lon], $zoom);
                L.tileLayer('https://server.arcgisonline.com/ArcGIS/rest/services/Canvas/World_Dark_Gray_Base/MapServer/tile/{z}/{y}/{x}', { maxNativeZoom: 16, maxZoom: 18 }).addTo(map);
                var marker = $hasInitialMarker ? L.marker([$lat, $lon]).addTo(map) : null;
                map.on('click', function(e) {
                    if (marker) { marker.setLatLng(e.latlng); }
                    else { marker = L.marker(e.latlng).addTo(map); }
                    LocationPickerBridge.onMapTapped(e.latlng.lat, e.latlng.lng);
                });
            </script>
        </body>
        </html>
    """.trimIndent()
}
