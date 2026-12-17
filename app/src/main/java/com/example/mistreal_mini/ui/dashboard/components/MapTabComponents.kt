package com.example.mistreal_mini.ui.dashboard.components

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.*
import androidx.compose.material3.*
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.ui.draw.clip
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import coil.compose.AsyncImage
import com.example.mistreal_mini.data.api.DisasterMarker
import com.example.mistreal_mini.data.local.entity.SavedIntelEntity
import com.example.mistreal_mini.ui.dashboard.IntelLogEntry
import com.example.mistreal_mini.ui.dashboard.ScanResultGroup
import com.example.mistreal_mini.ui.dashboard.TacticalMapViewModel
import com.example.mistreal_mini.util.DirectionUtils

@Composable
fun ExploreTabView(viewModel: TacticalMapViewModel) {
    val results = viewModel.discoveryResults
    if (results.isEmpty()) {
        Box(modifier = Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
            Text("No tactical leads discovered in this sector.", color = Color.Gray, fontSize = 12.sp)
        }
    } else {
        LazyColumn(modifier = Modifier.fillMaxSize()) {
            items(results, key = { "${it.name}_${it.latitude}_${it.longitude}" }) { res ->
                // Geoapify/OSM discovery data never carries a photo — fetched
                // separately (Google Places/Pexels) only for rows that
                // actually render, not all results up front.
                androidx.compose.runtime.LaunchedEffect(res) { viewModel.loadDiscoveryPhoto(res) }
                val photoUrl = viewModel.discoveryPhotos["${res.name}_${res.latitude}_${res.longitude}"]
                ListItem(
                    leadingContent = {
                        if (photoUrl != null) {
                            AsyncImage(
                                model = photoUrl,
                                contentDescription = null,
                                contentScale = androidx.compose.ui.layout.ContentScale.Crop,
                                modifier = Modifier.size(44.dp).clip(RoundedCornerShape(8.dp))
                            )
                        } else {
                            Box(
                                modifier = Modifier.size(44.dp).clip(RoundedCornerShape(8.dp)).background(MaterialTheme.colorScheme.surfaceVariant),
                                contentAlignment = Alignment.Center
                            ) {
                                Icon(Icons.Default.Place, null, tint = Color.Gray, modifier = Modifier.size(20.dp))
                            }
                        }
                    },
                    headlineContent = { Text(res.name, fontWeight = FontWeight.Bold, fontSize = 14.sp) },
                    supportingContent = { Text(res.category.uppercase(), fontSize = 10.sp, color = MaterialTheme.colorScheme.primary) },
                    trailingContent = {
                        IconButton(onClick = { viewModel.viewPlace(res.latitude, res.longitude, res.name) }) {
                            Icon(Icons.Default.MyLocation, null, modifier = Modifier.size(18.dp))
                        }
                    },
                    modifier = Modifier.clickable { viewModel.viewPlace(res.latitude, res.longitude, res.name) }
                )
            }
        }
    }
}

@Composable
fun HistoryTabView(
    viewModel: TacticalMapViewModel,
    onOpenBusinessProfile: (ownerDeviceId: String, ownerName: String?, ownerPhotoUrl: String?, businessId: String?) -> Unit = { _, _, _, _ -> }
) {
    val history by viewModel.locationHistory.collectAsStateWithLifecycle()

    // "Main location" = wherever the user actually is right now, not a
    // saved address -- a fresh one-shot fetch, same pattern IntelTabView
    // already uses for its relative-direction feature.
    var userLoc by remember { mutableStateOf<Pair<Double, Double>?>(null) }
    LaunchedEffect(Unit) {
        userLoc = viewModel.locationHelper.getCurrentLocation()?.let { it.latitude to it.longitude }
    }
    val nearbyGroups = userLoc?.let { (uLat, uLon) ->
        val out = FloatArray(1)
        viewModel.scanGroups.filter { group ->
            android.location.Location.distanceBetween(uLat, uLon, group.originLat, group.originLon, out)
            out[0] <= 50f
        }
    } ?: emptyList()

    LazyColumn(modifier = Modifier.fillMaxSize()) {
        item {
            Text("AROUND YOU RIGHT NOW", style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.primary, modifier = Modifier.padding(8.dp))
            if (nearbyGroups.isEmpty()) {
                Box(modifier = Modifier.fillMaxWidth().height(60.dp), contentAlignment = Alignment.Center) {
                    Text("Scan around your current location from the SCAN tab to see tags here.", color = Color.Gray, fontSize = 11.sp)
                }
            } else {
                LocationScanDropdown(
                    groups = nearbyGroups,
                    onOpenBusinessProfile = onOpenBusinessProfile,
                    onViewOnMap = { lat, lon, label -> viewModel.viewPlace(lat, lon, label) }
                )
            }
        }

        if (history.isEmpty()) {
            item {
                Box(modifier = Modifier.fillMaxWidth().height(100.dp), contentAlignment = Alignment.Center) {
                    Text("No recent mission deployments.", color = Color.Gray, fontSize = 12.sp)
                }
            }
        } else {
            item {
                Text("PAST DEPLOYMENTS", style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.secondary, modifier = Modifier.padding(8.dp))
            }
            items(history, key = { it.id }) { entry ->
                ListItem(
                    headlineContent = { Text(entry.cityName.uppercase(), fontWeight = FontWeight.Black, fontSize = 13.sp) },
                    supportingContent = { Text("DEPLOYED: ${java.text.SimpleDateFormat("MMM dd, HH:mm").format(java.util.Date(entry.timestamp))}", fontSize = 9.sp) },
                    trailingContent = {
                        IconButton(onClick = { viewModel.deleteLocationHistoryEntry(entry.id) }) {
                            Icon(Icons.Default.Delete, null, tint = Color.Red.copy(alpha = 0.6f), modifier = Modifier.size(16.dp))
                        }
                    },
                    modifier = Modifier.clickable { viewModel.focusOnHistoryEntry(entry) }
                )
            }
        }
    }
}

private fun formatTripDistance(meters: Double, unit: String): String = when (unit) {
    "ft" -> "${(meters * 3.28084).toInt()} ft"
    "mi" -> String.format("%.1f mi", meters / 1609.34)
    "km" -> String.format("%.1f km", meters / 1000.0)
    else -> "${meters.toInt()} m"
}

private fun formatTripDuration(seconds: Long): String {
    val m = seconds / 60
    val s = seconds % 60
    return "%d:%02d".format(m, s)
}

@Composable
fun NavHistoryTabView(viewModel: TacticalMapViewModel) {
    val trips by viewModel.navigationHistory.collectAsStateWithLifecycle()
    val unit by viewModel.mapMeasureUnit.collectAsStateWithLifecycle()

    LazyColumn(modifier = Modifier.fillMaxSize()) {
        if (trips.isEmpty()) {
            item {
                Box(modifier = Modifier.fillMaxWidth().height(100.dp), contentAlignment = Alignment.Center) {
                    Text("No trips yet — start navigation from a route to save one here.", color = Color.Gray, fontSize = 12.sp)
                }
            }
        } else {
            items(trips, key = { it.id }) { entry ->
                val arrived = entry.outcome == "ARRIVED"
                ListItem(
                    headlineContent = { Text("${entry.startLabel} → ${entry.destLabel}", fontWeight = FontWeight.Black, fontSize = 13.sp) },
                    supportingContent = {
                        Text(
                            "${java.text.SimpleDateFormat("MMM dd, HH:mm").format(java.util.Date(entry.timestamp))} · " +
                                "${formatTripDuration(entry.durationSeconds)} · ${formatTripDistance(entry.distanceMeters, unit)} · " +
                                entry.outcome,
                            fontSize = 9.sp,
                            color = if (arrived) MaterialTheme.colorScheme.primary else Color.Gray
                        )
                    },
                    trailingContent = {
                        IconButton(onClick = { viewModel.deleteNavigationHistoryEntry(entry.id) }) {
                            Icon(Icons.Default.Delete, null, tint = Color.Red.copy(alpha = 0.6f), modifier = Modifier.size(16.dp))
                        }
                    },
                    modifier = Modifier.clickable { viewModel.focusOnNavigationHistoryEntry(entry) }
                )
            }
        }
    }
}

@Composable
fun IntelTabView(
    viewModel: TacticalMapViewModel,
    savedIntel: List<SavedIntelEntity>,
    onDiscussIntel: (SavedIntelEntity) -> Unit = {},
    // Pins and searches were already logged here (intelLog), but nothing
    // ever promoted a log entry into the real persisted SavedIntelEntity
    // table -- only tactical circles could ever be saved. This opens the
    // same SaveIntelDialog circles already use.
    onSaveLogEntry: (IntelLogEntry) -> Unit = {},
    deviceBearing: Float? = null,
    onOpenBusinessProfile: (ownerDeviceId: String, ownerName: String?, ownerPhotoUrl: String?, businessId: String?) -> Unit = { _, _, _, _ -> },
    onOpenSource: (String) -> Unit = {},
    onRenderAsImage: (SavedIntelEntity) -> Unit = {}
) {
    // One-shot fetch, not a live watch -- good enough for "roughly this way"
    // on a static list; the full compass/route features elsewhere already
    // do their own live fetch per-action instead of holding a continuous
    // location state anywhere in the view models.
    var userLoc by remember { mutableStateOf<Pair<Double, Double>?>(null) }
    LaunchedEffect(Unit) {
        userLoc = viewModel.locationHelper.getCurrentLocation()?.let { it.latitude to it.longitude }
    }
    fun relativeDirectionTo(lat: Double, lon: Double): String? {
        val (uLat, uLon) = userLoc ?: return null
        val bearing = deviceBearing ?: return null
        val targetAzimuth = DirectionUtils.bearingBetween(uLat, uLon, lat, lon)
        return DirectionUtils.relativeDirectionLabel(bearing, targetAzimuth)
    }

    var subTab by remember { mutableStateOf(0) } // 0 = SCAN, 1 = DISASTERS

    Column(modifier = Modifier.fillMaxSize()) {
        Row(modifier = Modifier.fillMaxWidth().padding(horizontal = 8.dp, vertical = 4.dp)) {
            listOf("SCAN", "DISASTERS").forEachIndexed { index, title ->
                val sel = subTab == index
                TextButton(
                    onClick = { subTab = index },
                    colors = ButtonDefaults.textButtonColors(
                        containerColor = if (sel) MaterialTheme.colorScheme.primary else Color.Transparent,
                        contentColor = if (sel) Color.White else MaterialTheme.colorScheme.onSurface
                    ),
                    contentPadding = PaddingValues(horizontal = 12.dp, vertical = 4.dp),
                    modifier = Modifier.padding(end = 8.dp)
                ) { Text(title, fontSize = 10.sp, fontWeight = FontWeight.ExtraBold) }
            }
        }

        if (subTab == 1) {
            DisasterIntelList(
                disasters = viewModel.disasterMarkers,
                onViewOnMap = { lat, lon, label -> viewModel.viewPlace(lat, lon, label) },
                onOpenSource = onOpenSource
            )
            return@Column
        }

    LazyColumn(modifier = Modifier.fillMaxSize()) {
        item {
            Text("SCANNED LOCATIONS", style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.primary, modifier = Modifier.padding(8.dp))
            LocationScanDropdown(
                groups = viewModel.scanGroups,
                onOpenBusinessProfile = onOpenBusinessProfile,
                onViewOnMap = { lat, lon, label -> viewModel.viewPlace(lat, lon, label) }
            )
        }
        if (savedIntel.isNotEmpty()) {
            item {
                Text("SAVED INTEL ASSETS", style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.primary, modifier = Modifier.padding(8.dp))
            }
            items(savedIntel, key = { it.id }) { intel ->
                ListItem(
                    leadingContent = {
                        if (intel.thumbnailPath != null) {
                            AsyncImage(
                                model = intel.thumbnailPath,
                                contentDescription = intel.label,
                                modifier = Modifier.size(40.dp).clip(RoundedCornerShape(6.dp))
                            )
                        } else {
                            Icon(Icons.Default.PinDrop, null, modifier = Modifier.size(24.dp), tint = Color.Gray)
                        }
                    },
                    headlineContent = { Text(intel.label.uppercase(), fontWeight = FontWeight.Bold, fontSize = 13.sp) },
                    supportingContent = {
                        val direction = relativeDirectionTo(intel.latitude, intel.longitude)
                        Text(
                            "${intel.type} • ${intel.groupName ?: "Individual"}" + (direction?.let { " • $it" } ?: ""),
                            fontSize = 10.sp
                        )
                    },
                    trailingContent = {
                        Row {
                            if (intel.type == "SURVEY_LINE" || intel.type == "ARCH_LINE") {
                                IconButton(onClick = { onRenderAsImage(intel) }) {
                                    Icon(Icons.Default.Architecture, "Discuss & Render with AI", tint = MaterialTheme.colorScheme.secondary, modifier = Modifier.size(18.dp))
                                }
                            }
                            IconButton(onClick = { onDiscussIntel(intel) }) {
                                Icon(Icons.Default.Psychology, "Discuss with AI", tint = MaterialTheme.colorScheme.primary, modifier = Modifier.size(18.dp))
                            }
                            IconButton(onClick = { viewModel.deleteSavedIntel(intel.id) }) {
                                Icon(Icons.Default.Delete, null, tint = Color.Red.copy(alpha = 0.6f), modifier = Modifier.size(16.dp))
                            }
                        }
                    },
                    modifier = Modifier.clickable { viewModel.focusOnSavedIntel(intel) }
                )
            }
        }
        
        val log = viewModel.intelLog
        if (log.isNotEmpty()) {
            item {
                Text("RECENT TACTICAL LOG", style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.secondary, modifier = Modifier.padding(8.dp))
            }
            items(log, key = { "${it.label}_${it.timestamp}" }) { entry ->
                ListItem(
                    headlineContent = { Text(entry.label, fontSize = 12.sp) },
                    supportingContent = {
                        val direction = relativeDirectionTo(entry.latitude, entry.longitude)
                        Text(
                            entry.type + (direction?.let { " • $it" } ?: ""),
                            fontSize = 9.sp,
                            color = Color.Gray
                        )
                    },
                    trailingContent = {
                        Row {
                            // Was a dead-ish re-add (addPin on a row that
                            // already came from addPin/a search) -- now the
                            // one real way to persist a pin or search result,
                            // previously only possible for tactical circles.
                            IconButton(onClick = { onSaveLogEntry(entry) }) {
                                Icon(Icons.Default.BookmarkBorder, "Save to Intel", tint = MaterialTheme.colorScheme.primary, modifier = Modifier.size(18.dp))
                            }
                            IconButton(onClick = { viewModel.removeIntelItem(entry) }) {
                                Icon(Icons.Default.Close, null, modifier = Modifier.size(14.dp))
                            }
                        }
                    },
                    modifier = Modifier.clickable { viewModel.focusOnLogEntry(entry) }
                )
            }
        }
        
        if (savedIntel.isEmpty() && log.isEmpty()) {
            item {
                Box(modifier = Modifier.fillMaxWidth().height(100.dp), contentAlignment = Alignment.Center) {
                    Text("Intelligence ledger is empty.", color = Color.Gray, fontSize = 12.sp)
                }
            }
        }
    }
    }
}

/** Location -> tag -> hits, expandable at each level. Lives inside IntelTabView's outer LazyColumn as a single item, not a nested lazy container. */
@Composable
private fun LocationScanDropdown(
    groups: List<ScanResultGroup>,
    onOpenBusinessProfile: (ownerDeviceId: String, ownerName: String?, ownerPhotoUrl: String?, businessId: String?) -> Unit,
    onViewOnMap: (lat: Double, lon: Double, label: String) -> Unit
) {
    val byLocation = groups.groupBy { it.originLabel }
    if (byLocation.isEmpty()) {
        Box(modifier = Modifier.fillMaxWidth().height(70.dp), contentAlignment = Alignment.Center) {
            Text("No scans yet. Pick a location, then a tag from SCAN.", color = Color.Gray, fontSize = 11.sp)
        }
        return
    }
    Column(modifier = Modifier.fillMaxWidth()) {
        byLocation.forEach { (location, locGroups) ->
            var expanded by remember(location) { mutableStateOf(false) }
            ListItem(
                headlineContent = { Text(location.uppercase(), fontWeight = FontWeight.Bold, fontSize = 13.sp) },
                supportingContent = { Text("${locGroups.size} tag(s) scanned here", fontSize = 10.sp, color = Color.Gray) },
                leadingContent = { Icon(Icons.Default.PinDrop, null, modifier = Modifier.size(20.dp)) },
                trailingContent = { Icon(if (expanded) Icons.Default.ExpandLess else Icons.Default.ExpandMore, null) },
                modifier = Modifier.clickable { expanded = !expanded }
            )
            AnimatedVisibility(visible = expanded) {
                Column(modifier = Modifier.padding(start = 20.dp)) {
                    locGroups.forEach { group ->
                        var tagExpanded by remember(location, group.category) { mutableStateOf(false) }
                        val hits = group.registeredBusinesses.size + group.discoveryResults.size
                        ListItem(
                            headlineContent = { Text(group.category.uppercase(), fontSize = 12.sp, fontWeight = FontWeight.SemiBold) },
                            supportingContent = { Text("$hits found", fontSize = 9.sp, color = Color.Gray) },
                            trailingContent = {
                                Icon(if (tagExpanded) Icons.Default.ExpandLess else Icons.Default.ExpandMore, null, modifier = Modifier.size(16.dp))
                            },
                            modifier = Modifier.clickable { tagExpanded = !tagExpanded }
                        )
                        AnimatedVisibility(visible = tagExpanded) {
                            Column(modifier = Modifier.padding(start = 20.dp)) {
                                group.registeredBusinesses.forEach { biz ->
                                    ListItem(
                                        headlineContent = { Text(biz.name, fontSize = 11.sp) },
                                        supportingContent = { Text("Registered business", fontSize = 9.sp, color = MaterialTheme.colorScheme.primary) },
                                        modifier = Modifier.clickable {
                                            val ownerId = biz.ownerDeviceId
                                            if (!ownerId.isNullOrBlank()) {
                                                onOpenBusinessProfile(ownerId, biz.ownerName, biz.ownerPhotoUrl, biz.businessId)
                                            } else {
                                                biz.latitude?.let { lat -> biz.longitude?.let { lon -> onViewOnMap(lat, lon, biz.name) } }
                                            }
                                        }
                                    )
                                }
                                group.discoveryResults.forEach { res ->
                                    ListItem(
                                        headlineContent = { Text(res.name, fontSize = 11.sp) },
                                        supportingContent = { Text(res.address, fontSize = 9.sp, color = Color.Gray) },
                                        modifier = Modifier.clickable { onViewOnMap(res.latitude, res.longitude, res.name) }
                                    )
                                }
                            }
                        }
                    }
                }
            }
        }
    }
}

/** Mirrors DisasterAlertCard's content (severity color, magnitude/depth, source link) but as a scrollable Intel list instead of requiring the map. */
@Composable
private fun DisasterIntelList(
    disasters: List<DisasterMarker>,
    onViewOnMap: (Double, Double, String) -> Unit,
    onOpenSource: (String) -> Unit
) {
    if (disasters.isEmpty()) {
        Box(modifier = Modifier.fillMaxWidth().height(100.dp), contentAlignment = Alignment.Center) {
            Text("No active hazards reported.", color = Color.Gray, fontSize = 12.sp)
        }
        return
    }
    LazyColumn(modifier = Modifier.fillMaxSize()) {
        items(disasters, key = { it.id }) { disaster ->
            var expanded by remember(disaster.id) { mutableStateOf(false) }
            val severityColor = when (disaster.severity.lowercase()) {
                "severe", "critical", "high" -> Color(0xFFD32F2F)
                "moderate", "medium" -> Color(0xFFF57C00)
                else -> Color(0xFFFBC02D)
            }
            ListItem(
                headlineContent = { Text(disaster.title, fontWeight = FontWeight.Bold, fontSize = 13.sp) },
                supportingContent = { Text(disaster.locationName, fontSize = 10.sp, color = Color.Gray) },
                leadingContent = { Icon(Icons.Default.Warning, null, tint = severityColor, modifier = Modifier.size(20.dp)) },
                trailingContent = { Icon(if (expanded) Icons.Default.ExpandLess else Icons.Default.ExpandMore, null) },
                modifier = Modifier.clickable { expanded = !expanded }
            )
            AnimatedVisibility(visible = expanded) {
                Column(modifier = Modifier.padding(start = 20.dp, bottom = 8.dp)) {
                    Text("Severity: ${disaster.severity.uppercase()}", fontSize = 10.sp, color = severityColor, fontWeight = FontWeight.Bold)
                    disaster.magnitude?.let { Text("Magnitude: M$it", fontSize = 10.sp, color = Color.Gray) }
                    disaster.depthKm?.let { Text("Depth: ${it}km", fontSize = 10.sp, color = Color.Gray) }
                    Row(modifier = Modifier.padding(top = 4.dp)) {
                        Text(
                            "View on map",
                            fontSize = 10.sp, fontWeight = FontWeight.Bold, color = MaterialTheme.colorScheme.primary,
                            modifier = Modifier.clickable { onViewOnMap(disaster.latitude, disaster.longitude, disaster.title) }
                        )
                        Spacer(modifier = Modifier.width(16.dp))
                        if (disaster.url.isNotBlank()) {
                            Text(
                                "Official source →",
                                fontSize = 10.sp, fontWeight = FontWeight.Bold, color = MaterialTheme.colorScheme.primary,
                                modifier = Modifier.clickable { onOpenSource(disaster.url) }
                            )
                        }
                    }
                }
            }
        }
    }
}

@Composable
fun TargetingControls(
    points: List<Pair<Double, Double>>,
    onClear: () -> Unit,
    onExit: () -> Unit
) {
    Row(
        modifier = Modifier.fillMaxWidth().padding(16.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.SpaceBetween
    ) {
        Column {
            Text("TARGETING MODE", style = MaterialTheme.typography.labelSmall, color = Color.Cyan, fontWeight = FontWeight.Bold)
            Text("${points.size}/4 POINTS SET", style = MaterialTheme.typography.bodySmall, color = Color.Gray)
        }
        Row {
            IconButton(onClick = onClear) { Icon(Icons.Default.Refresh, "Clear", tint = Color.Yellow) }
            IconButton(onClick = onExit) { Icon(Icons.Default.Close, "Exit", tint = Color.Red) }
        }
    }
}

@Composable
fun ScanTabView(viewModel: TacticalMapViewModel) {
    val categories = listOf("restaurant", "cafe", "atm", "hospital", "police", "pharmacy", "gas_station", "government")
    // Was "is this category active ANYWHERE" (viewModel.discoveryResults
    // globally) -- scanning "restaurant" at one pin then another merged
    // both into the same list, and clearing one cleared both. Now scoped
    // to the one location a scan would actually center on right now.
    val originLabel = viewModel.currentScanOriginLabel()
    val activeCategoriesHere = viewModel.scanGroups
        .filter { it.originLabel == originLabel }
        .map { it.category.lowercase() }
        .toSet()

    Column(
        modifier = Modifier
            .fillMaxSize()
            .padding(8.dp)
            .padding(bottom = 72.dp)
    ) {
        Text(
            if (originLabel != null) "SCANNING AROUND: ${originLabel.uppercase()}" else "SELECT SCAN FREQUENCY",
            style = MaterialTheme.typography.labelSmall,
            color = Color.Gray
        )
        // Was silent otherwise -- tapping a tag with no location focused
        // yet only ever showed a transient snackbar (easy to miss, and
        // easy to miss entirely if the user never successfully focused a
        // location in the first place, e.g. because of the circle-draw
        // bugs elsewhere on this map). This stays visible the whole time
        // the precondition isn't met, instead of relying on a toast.
        if (originLabel == null) {
            Surface(
                modifier = Modifier.fillMaxWidth().padding(top = 8.dp),
                color = MaterialTheme.colorScheme.errorContainer,
                shape = RoundedCornerShape(8.dp)
            ) {
                Text(
                    "No location focused yet -- search a place, drop a pin, or draw a circle on the map first, then tags below will actually scan.",
                    modifier = Modifier.padding(10.dp),
                    style = MaterialTheme.typography.labelSmall,
                    color = MaterialTheme.colorScheme.onErrorContainer
                )
            }
        }
        Spacer(modifier = Modifier.height(8.dp))
        FlowRow(
            modifier = Modifier.fillMaxWidth(),
            mainAxisSpacing = 8.dp,
            crossAxisSpacing = 8.dp
        ) {
            categories.forEach { cat ->
                val isSelected = activeCategoriesHere.contains(cat)
                FilterChip(
                    selected = isSelected,
                    onClick = {
                        if (isSelected && originLabel != null) {
                            viewModel.clearDiscoveryCategory(cat, originLabel)
                        } else {
                            viewModel.fetchDiscoveryData(cat)
                        }
                    },
                    label = { Text(cat.uppercase(), fontSize = 10.sp, fontWeight = FontWeight.Bold) },
                    leadingIcon = { Icon(Icons.Default.Radar, null, modifier = Modifier.size(14.dp)) },
                    colors = FilterChipDefaults.filterChipColors(
                        selectedContainerColor = MaterialTheme.colorScheme.primary,
                        selectedLabelColor = Color.White
                    )
                )
            }
        }
        Spacer(modifier = Modifier.height(16.dp))
        Button(
            onClick = { viewModel.clearAllDiscoveryData() },
            modifier = Modifier.fillMaxWidth(),
            colors = ButtonDefaults.buttonColors(containerColor = MaterialTheme.colorScheme.error.copy(alpha = 0.7f))
        ) {
            Text("CLEAR ALL TACTICAL DATA", fontSize = 10.sp, fontWeight = FontWeight.Bold)
        }
    }
}

@Composable
fun FlowRow(
    modifier: Modifier = Modifier,
    mainAxisSpacing: androidx.compose.ui.unit.Dp = 0.dp,
    crossAxisSpacing: androidx.compose.ui.unit.Dp = 0.dp,
    content: @Composable () -> Unit
) {
    androidx.compose.ui.layout.Layout(content = content, modifier = modifier) { measurables, constraints ->
        val itemConstraints = constraints.copy(minWidth = 0, minHeight = 0)
        val placeables = measurables.map { it.measure(itemConstraints) }
        val mainSpacingPx = mainAxisSpacing.roundToPx()
        val crossSpacingPx = crossAxisSpacing.roundToPx()

        var xPosition = 0
        var yPosition = 0
        var maxY = 0
        val positions = ArrayList<Pair<Int, Int>>(placeables.size)

        placeables.forEach { placeable ->
            if (xPosition > 0 && xPosition + placeable.width > constraints.maxWidth) {
                xPosition = 0
                yPosition += maxY + crossSpacingPx
                maxY = 0
            }
            positions.add(xPosition to yPosition)
            xPosition += placeable.width + mainSpacingPx
            maxY = maxOf(maxY, placeable.height)
        }
        val contentHeight = yPosition + maxY

        layout(constraints.maxWidth, contentHeight.coerceIn(constraints.minHeight, constraints.maxHeight)) {
            placeables.forEachIndexed { index, placeable ->
                val (x, y) = positions[index]
                placeable.placeRelative(x, y)
            }
        }
    }
}
