package com.example.mistreal_mini.ui.health

import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.ArrowBack
import androidx.compose.material.icons.filled.Favorite
import androidx.compose.material.icons.filled.Straighten
import androidx.compose.material.icons.filled.PhotoCamera
import androidx.compose.material3.*
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp

/**
 * One entry point for every camera-based health tool — heart rate shipped
 * first, posture checking and a skin-photo timeline are built the same way
 * (their own screen, reached from here) rather than each needing a new
 * top-bar icon of its own.
 */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun HealthHubScreen(
    onBack: () -> Unit,
    onHeartRateClick: () -> Unit,
    onPostureCheckClick: () -> Unit,
    onSkinPhotoTimelineClick: () -> Unit
) {
    Scaffold(
        topBar = {
            TopAppBar(
                title = { Text("Health Tools") },
                navigationIcon = {
                    IconButton(onClick = onBack) { Icon(Icons.Default.ArrowBack, "Back") }
                }
            )
        }
    ) { padding ->
        Column(modifier = Modifier.padding(padding).fillMaxSize().padding(16.dp)) {
            Text(
                "None of these are medical devices — rough estimates from your phone's camera, not diagnostic tools.",
                style = MaterialTheme.typography.bodySmall,
                color = Color.Gray
            )
            Spacer(modifier = Modifier.height(16.dp))

            HealthToolRow(
                icon = Icons.Default.Favorite,
                tint = Color(0xFFE53935),
                title = "Heart Rate",
                subtitle = "Fingertip over the camera + flash, 15 seconds.",
                onClick = onHeartRateClick
            )
            Spacer(modifier = Modifier.height(10.dp))
            HealthToolRow(
                icon = Icons.Default.Straighten,
                tint = Color(0xFF42A5F5),
                title = "Posture Check",
                subtitle = "Live camera feedback on shoulder level and forward head posture.",
                onClick = onPostureCheckClick
            )
            Spacer(modifier = Modifier.height(10.dp))
            HealthToolRow(
                icon = Icons.Default.PhotoCamera,
                tint = Color(0xFFAB47BC),
                title = "Skin Photo Timeline",
                subtitle = "Log a photo of the same spot over time to compare.",
                onClick = onSkinPhotoTimelineClick
            )
        }
    }
}

@Composable
private fun HealthToolRow(
    icon: ImageVector,
    tint: Color,
    title: String,
    subtitle: String,
    enabled: Boolean = true,
    onClick: () -> Unit
) {
    Card(
        modifier = Modifier.fillMaxWidth().clickable(enabled = enabled, onClick = onClick),
        shape = RoundedCornerShape(12.dp),
        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = if (enabled) 0.5f else 0.25f))
    ) {
        Row(modifier = Modifier.padding(16.dp).fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
            Icon(icon, null, tint = tint, modifier = Modifier.size(28.dp))
            Spacer(modifier = Modifier.width(16.dp))
            Column {
                Text(title, fontWeight = FontWeight.Bold)
                Text(subtitle, style = MaterialTheme.typography.labelSmall, color = Color.Gray)
            }
        }
    }
}
