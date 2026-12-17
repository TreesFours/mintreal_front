package com.example.mistreal_mini.ui.components

import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.DirectionsCar
import androidx.compose.material.icons.filled.DirectionsWalk
import androidx.compose.material.icons.filled.Flight
import androidx.compose.material.icons.filled.MyLocation
import androidx.compose.material.icons.filled.PinDrop
import androidx.compose.material.icons.filled.Search
import androidx.compose.material3.*
import androidx.compose.ui.graphics.vector.ImageVector
import com.example.mistreal_mini.data.api.TravelModeDefinition
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import kotlinx.coroutines.launch

/**
 * The other way to supply a routing endpoint, alongside tapping a marker
 * directly on the map (InteractiveMapView's routeSelectMode) -- for when
 * one or both points aren't already visible/pinned on screen. Three
 * sources for a single (lat, lon, label): a saved/logged pin, a typed
 * search, or the device's current location.
 */
private fun iconForTravelMode(iconName: String): ImageVector = when (iconName) {
    "DirectionsWalk" -> Icons.Default.DirectionsWalk
    "Flight" -> Icons.Default.Flight
    else -> Icons.Default.DirectionsCar
}

@Composable
fun PointPickerDialog(
    title: String,
    pinOptions: List<Triple<Double, Double, String>>,
    onUseCurrentLocation: suspend () -> Pair<Double, Double>?,
    onDismiss: () -> Unit,
    onPicked: (lat: Double, lon: Double, label: String) -> Unit,
    // Catalog comes from the backend (travelModeCatalog.ts via /api/config)
    // so this picker renders whatever's listed there, not a hardcoded set.
    travelModes: List<TravelModeDefinition> = emptyList(),
    selectedTravelModeId: String? = null,
    onTravelModeSelected: (String) -> Unit = {}
) {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    var searchText by remember { mutableStateOf("") }
    var isSearching by remember { mutableStateOf(false) }
    var isLocating by remember { mutableStateOf(false) }
    var searchError by remember { mutableStateOf<String?>(null) }

    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text(title) },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                if (travelModes.isNotEmpty()) {
                    Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                        travelModes.forEach { mode ->
                            FilterChip(
                                selected = mode.id == selectedTravelModeId,
                                onClick = { onTravelModeSelected(mode.id) },
                                label = { Text(mode.label, fontSize = 11.sp) },
                                leadingIcon = { Icon(iconForTravelMode(mode.iconName), null, modifier = Modifier.size(16.dp)) }
                            )
                        }
                    }
                }
                Row(verticalAlignment = Alignment.CenterVertically) {
                    OutlinedTextField(
                        value = searchText,
                        onValueChange = { searchText = it; searchError = null },
                        label = { Text("Search a place") },
                        singleLine = true,
                        modifier = Modifier.weight(1f)
                    )
                    IconButton(
                        onClick = {
                            if (searchText.isBlank()) return@IconButton
                            isSearching = true
                            searchError = null
                            scope.launch {
                                val result = try {
                                    android.location.Geocoder(context).getFromLocationName(searchText, 1)
                                } catch (e: Exception) { null }
                                isSearching = false
                                val addr = result?.firstOrNull()
                                if (addr != null) {
                                    onPicked(addr.latitude, addr.longitude, searchText)
                                } else {
                                    searchError = "Couldn't find that place."
                                }
                            }
                        }
                    ) {
                        if (isSearching) CircularProgressIndicator(modifier = Modifier.size(18.dp))
                        else Icon(Icons.Default.Search, "Search")
                    }
                }
                searchError?.let { Text(it, color = Color(0xFFD32F2F), style = MaterialTheme.typography.labelSmall) }

                Button(
                    onClick = {
                        isLocating = true
                        scope.launch {
                            val loc = onUseCurrentLocation()
                            isLocating = false
                            if (loc != null) onPicked(loc.first, loc.second, "My Location")
                            else searchError = "Couldn't get your current location."
                        }
                    },
                    modifier = Modifier.fillMaxWidth()
                ) {
                    if (isLocating) CircularProgressIndicator(modifier = Modifier.size(18.dp), color = Color.White)
                    else {
                        Icon(Icons.Default.MyLocation, null, modifier = Modifier.size(18.dp))
                        Spacer(modifier = Modifier.width(8.dp))
                        Text("Use my current location")
                    }
                }

                if (pinOptions.isNotEmpty()) {
                    HorizontalDivider()
                    Text("OR PICK A SAVED PIN", style = MaterialTheme.typography.labelSmall, color = Color.Gray, fontWeight = FontWeight.Bold)
                    LazyColumn(modifier = Modifier.heightIn(max = 240.dp)) {
                        items(pinOptions, key = { "${it.first}_${it.second}_${it.third}" }) { (lat, lon, label) ->
                            ListItem(
                                headlineContent = { Text(label, style = MaterialTheme.typography.bodyMedium) },
                                leadingContent = { Icon(Icons.Default.PinDrop, null, modifier = Modifier.size(18.dp)) },
                                modifier = Modifier.clickable { onPicked(lat, lon, label) }
                            )
                        }
                    }
                }
            }
        },
        confirmButton = {},
        dismissButton = { TextButton(onClick = onDismiss) { Text("Cancel") } }
    )
}
