package com.example.mistreal_mini.ui.dashboard.components

import androidx.compose.animation.*
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.example.mistreal_mini.ui.chat.ChatViewModel
import com.example.mistreal_mini.ui.dashboard.CelestialObject
import com.example.mistreal_mini.util.DirectionUtils

// NASA's own Solar System Exploration pages — real imagery/video/facts per
// body, a direct "dig deeper" destination instead of a generic search link.
private val CELESTIAL_LEARN_MORE_URL = mapOf(
    "10" to "https://science.nasa.gov/sun/",
    "199" to "https://science.nasa.gov/mercury/",
    "299" to "https://science.nasa.gov/venus/",
    "399" to "https://science.nasa.gov/earth/",
    "301" to "https://science.nasa.gov/moon/",
    "499" to "https://science.nasa.gov/mars/",
    "599" to "https://science.nasa.gov/jupiter/",
    "699" to "https://science.nasa.gov/saturn/",
    "799" to "https://science.nasa.gov/uranus/",
    "899" to "https://science.nasa.gov/neptune/",
    "999" to "https://science.nasa.gov/dwarf-planets/pluto/"
)

@Composable
fun CelestialLedger(
    trackedObjects: List<CelestialObject>,
    onRefresh: () -> Unit,
    chatViewModel: ChatViewModel,
    onAskAi: (String) -> Unit,
    deviceBearing: Float? = null,
    onOpenSkyMeasure: (bodyId: String?, bodyName: String?) -> Unit = { _, _ -> },
    // Was a Chrome Custom Tab -- the one remaining place in the app that
    // didn't use the shared in-app browser (BrowserScreen.kt's own doc
    // comment already says Custom Tabs was the old pattern being replaced).
    onOpenBrowser: (String) -> Unit = {}
) {
    Column(modifier = Modifier.fillMaxSize()) {
        Row(
            modifier = Modifier.fillMaxWidth().padding(16.dp),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically
        ) {
            Text(
                "CELESTIAL INTEL LEDGER",
                style = MaterialTheme.typography.labelSmall,
                fontWeight = FontWeight.Black,
                color = MaterialTheme.colorScheme.primary
            )
            Row {
                IconButton(onClick = { onOpenSkyMeasure(null, null) }) {
                    Icon(Icons.Default.Straighten, "Measure sky distance", modifier = Modifier.size(18.dp))
                }
                IconButton(onClick = onRefresh) {
                    Icon(Icons.Default.Refresh, "Sync Orbitals", modifier = Modifier.size(18.dp))
                }
            }
        }

        if (trackedObjects.isEmpty()) {
            Box(modifier = Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
                CircularProgressIndicator()
            }
        } else {
            LazyColumn(
                modifier = Modifier.fillMaxSize(),
                contentPadding = PaddingValues(16.dp),
                verticalArrangement = Arrangement.spacedBy(12.dp)
            ) {
                items(trackedObjects, key = { it.id }) { obj ->
                    CelestialObjectCard(
                        obj = obj,
                        deviceBearing = deviceBearing,
                        onAskAi = {
                            val prompt = "ORBITAL_INTERROGATION: Provide a tactical summary for ${obj.name}. Status: ${obj.status}, Earth Dist: ${obj.distEarth}, Sky Position: ${obj.relativeToMoon}. Mention any notable physical data: ${obj.description}"
                            onAskAi(prompt)
                        },
                        onMeasure = { onOpenSkyMeasure(obj.id, obj.name) },
                        onOpenBrowser = onOpenBrowser
                    )
                }
            }
        }
    }
}

fun resolveCelestialIcon(id: String, name: String, category: String? = null): String {
    val nameLower = name.lowercase()
    val catLower = category?.lowercase() ?: ""

    return when {
        id == "10" || nameLower.contains("sun") -> "☀️"
        id == "199" || nameLower.contains("mercury") -> "🟤"
        id == "299" || nameLower.contains("venus") -> "🟡"
        id == "399" || nameLower.contains("earth") -> "🌍"
        id == "301" || nameLower == "moon" -> "🌙"
        id == "499" || nameLower.contains("mars") -> "🔴"
        id == "599" || nameLower.contains("jupiter") -> "🟠" // Orange sphere for Jupiter (NOT Saturn's ringed icon)
        id == "699" || nameLower.contains("saturn") -> "🪐"
        id == "799" || nameLower.contains("uranus") -> "🧊"
        id == "899" || nameLower.contains("neptune") -> "🔵"
        id == "999" || nameLower.contains("pluto") -> "❄️"
        catLower.contains("moon") || catLower.contains("natural_satellite") ||
            id in listOf("401", "402", "501", "502", "503", "504", "606", "801") -> "🌖"
        catLower.contains("asteroid") || catLower.contains("comet") || catLower.contains("neo") ||
            id in listOf("1", "4", "433", "99942") || id.startsWith("neo_") -> "☄️"
        catLower.contains("spacecraft") || catLower.contains("probe") || catLower.contains("satellite") -> "🚀"
        id == "sgr_a_star" || nameLower.contains("black hole") -> "🕳️"
        catLower == "deep_sky" && nameLower.contains("galaxy") -> "🌌"
        else -> "✨"
    }
}

@Composable
fun CelestialObjectCard(
    obj: CelestialObject,
    onAskAi: () -> Unit,
    deviceBearing: Float? = null,
    onMeasure: () -> Unit = {},
    onOpenBrowser: (String) -> Unit = {}
) {
    var isExpanded by remember { mutableStateOf(false) }

    Card(
        modifier = Modifier.fillMaxWidth(),
        shape = RoundedCornerShape(16.dp),
        colors = CardDefaults.cardColors(
            containerColor = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.4f)
        )
    ) {
        Column(modifier = Modifier.padding(16.dp)) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                val icon = resolveCelestialIcon(obj.id, obj.name, obj.type)
                Text(icon, fontSize = 24.sp)
                Spacer(modifier = Modifier.width(16.dp))
                Column(modifier = Modifier.weight(1f)) {
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Text(obj.name.uppercase(), fontWeight = FontWeight.Black, style = MaterialTheme.typography.bodyLarge)
                        if (!obj.isLive) {
                            Spacer(modifier = Modifier.width(8.dp))
                            Surface(
                                color = Color.Gray.copy(alpha = 0.25f),
                                shape = RoundedCornerShape(4.dp)
                            ) {
                                Text(
                                    "UNAVAILABLE",
                                    modifier = Modifier.padding(horizontal = 6.dp, vertical = 2.dp),
                                    style = MaterialTheme.typography.labelSmall,
                                    fontWeight = FontWeight.Black,
                                    fontSize = 9.sp,
                                    color = Color.Gray
                                )
                            }
                        }
                    }
                    Text(
                        text = when {
                            !obj.isLive -> "LIVE TRACKING DOWN — RETRY ON NEXT REFRESH"
                            obj.status == "Visible" -> "VISIBLE IN NIGHT SKY"
                            else -> "BELOW HORIZON"
                        },
                        color = when {
                            !obj.isLive -> Color.Gray
                            obj.status == "Visible" -> Color.Green
                            else -> Color.Gray
                        },
                        style = MaterialTheme.typography.labelSmall,
                        fontWeight = FontWeight.Bold
                    )
                }
                
                IconButton(onClick = onAskAi) {
                    Icon(Icons.Default.Psychology, "AI Interrogate", tint = MaterialTheme.colorScheme.primary)
                }

                // Distinct from the AI button -- opens the live AR sky
                // overlay with THIS body's real position already anchored,
                // more descriptive than the plain-text "visible in the
                // night sky" status above.
                IconButton(onClick = onMeasure) {
                    Icon(Icons.Default.Straighten, "Measure this body", tint = MaterialTheme.colorScheme.primary)
                }
                
                IconButton(onClick = { isExpanded = !isExpanded }) {
                    Icon(if (isExpanded) Icons.Default.ExpandLess else Icons.Default.ExpandMore, null)
                }
            }

            AnimatedVisibility(visible = isExpanded) {
                Column(modifier = Modifier.padding(top = 16.dp)) {
                    HorizontalDivider(thickness = 0.5.dp, color = Color.Gray.copy(alpha = 0.2f))
                    Spacer(modifier = Modifier.height(16.dp))

                    // JPL Horizons (the position/distance data below) has no
                    // imagery of its own — this is a real photo from NASA's
                    // separate Images API, keyed off the body's resolved name.
                    obj.imageUrl?.let { url ->
                        coil.compose.AsyncImage(
                            model = url,
                            contentDescription = obj.name,
                            contentScale = androidx.compose.ui.layout.ContentScale.Crop,
                            modifier = Modifier
                                .fillMaxWidth()
                                .height(160.dp)
                                .clip(RoundedCornerShape(12.dp))
                        )
                        Spacer(modifier = Modifier.height(16.dp))
                    }

                    // Tactical Direction
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Icon(Icons.Default.Navigation, null, 
                             modifier = Modifier.size(14.dp).graphicsLayer { rotationZ = -obj.azimuth },
                             tint = MaterialTheme.colorScheme.primary)
                        Spacer(modifier = Modifier.width(8.dp))
                        Text("DIRECTION: ${obj.orientation} (${obj.azimuth.toInt()}° / ${obj.elevation.toInt()}°)", style = MaterialTheme.typography.bodySmall)
                    }

                    if (deviceBearing != null) {
                        Spacer(modifier = Modifier.height(4.dp))
                        Text(
                            "That's ${DirectionUtils.relativeDirectionLabel(deviceBearing, obj.azimuth)} right now.",
                            style = MaterialTheme.typography.labelSmall,
                            color = MaterialTheme.colorScheme.primary,
                            fontWeight = FontWeight.Bold
                        )
                    }

                    Spacer(modifier = Modifier.height(8.dp))
                    
                    // Sky Guide
                    Surface(
                        color = MaterialTheme.colorScheme.primary.copy(alpha = 0.1f),
                        shape = RoundedCornerShape(4.dp)
                    ) {
                        Text(
                            text = "SKY GUIDE: ${obj.relativeToMoon}",
                            modifier = Modifier.padding(8.dp),
                            style = MaterialTheme.typography.labelSmall,
                            fontWeight = FontWeight.Bold,
                            color = MaterialTheme.colorScheme.primary
                        )
                    }

                    Spacer(modifier = Modifier.height(16.dp))

                    // Distance Deck
                    Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(16.dp)) {
                        InfoStat(label = "DIST TO EARTH", value = obj.distEarth, modifier = Modifier.weight(1f))
                        InfoStat(label = "DIST TO SUN", value = obj.distSun, modifier = Modifier.weight(1f))
                    }

                    Spacer(modifier = Modifier.height(16.dp))

                    // Physical Intel -- JPL Horizons' real structured
                    // physical-body data (mass, radius, rotation, etc.),
                    // not the flattened description text. Falls back to
                    // the plain description only when Horizons genuinely
                    // published nothing structured for this body.
                    Text("PHYSICAL INTEL", style = MaterialTheme.typography.labelSmall, fontWeight = FontWeight.Bold, color = Color.Gray)
                    if (obj.physicalData.isNotEmpty()) {
                        Column(modifier = Modifier.padding(top = 4.dp)) {
                            obj.physicalData.forEach { (label, value) ->
                                Row(modifier = Modifier.fillMaxWidth().padding(vertical = 2.dp)) {
                                    Text(label, style = MaterialTheme.typography.bodySmall, color = Color.Gray, modifier = Modifier.weight(1f))
                                    Text(value, style = MaterialTheme.typography.bodySmall, fontWeight = FontWeight.Bold)
                                }
                            }
                        }
                    } else {
                        Text(
                            text = obj.description.ifBlank { "Synchronizing detailed physical metrics..." },
                            style = MaterialTheme.typography.bodySmall,
                            modifier = Modifier.padding(top = 4.dp),
                            lineHeight = 18.sp
                        )
                    }

                    CELESTIAL_LEARN_MORE_URL[obj.id]?.let { url ->
                        Spacer(modifier = Modifier.height(12.dp))
                        TextButton(
                            onClick = { onOpenBrowser(url) },
                            contentPadding = PaddingValues(0.dp)
                        ) {
                            Icon(Icons.Default.Public, null, modifier = Modifier.size(16.dp))
                            Spacer(modifier = Modifier.width(6.dp))
                            Text("DIG DEEPER — NASA imagery & facts", style = MaterialTheme.typography.labelMedium, fontWeight = FontWeight.Bold)
                        }
                    }
                }
            }
        }
    }
}

@Composable
fun InfoStat(label: String, value: String, modifier: Modifier = Modifier) {
    Column(modifier = modifier) {
        Text(label, style = MaterialTheme.typography.labelSmall, color = Color.Gray, fontSize = 8.sp)
        Text(value, style = MaterialTheme.typography.bodySmall, fontWeight = FontWeight.Bold)
    }
}
