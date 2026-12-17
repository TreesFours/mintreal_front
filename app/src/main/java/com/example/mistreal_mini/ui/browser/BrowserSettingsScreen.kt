package com.example.mistreal_mini.ui.browser

import androidx.compose.foundation.layout.*
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.unit.dp
import androidx.hilt.navigation.compose.hiltViewModel

/**
 * Proxy (SOCKS5/HTTP) for the in-app browser only — applied per-WebView via
 * androidx.webkit's ProxyController (BrowserViewModel.applyProxyFromSettings),
 * not a system-wide VPN. Nothing outside the browser screen is affected.
 */
// Was a standalone screen (Routes.BROWSER_SETTINGS), disconnected from the
// real consolidated Settings hub -- now inlined as SettingsScreen.kt's
// "BROWSER" SettingsSection, same ViewModel/logic, just without the
// Scaffold/TopAppBar chrome a nested section doesn't need. Routes.BROWSER_SETTINGS
// still works (nothing navigates there anymore, but nothing broke either).
@Composable
fun BrowserProxySettingsContent(viewModel: BrowserSettingsViewModel = hiltViewModel()) {
    val settings by viewModel.settings.collectAsState()
    val saveHistoryEnabled by viewModel.saveHistoryEnabled.collectAsState()
    var type by remember { mutableStateOf(settings.type) }
    var host by remember { mutableStateOf(settings.host) }
    var port by remember { mutableStateOf(settings.port.toString()) }
    var hasLoadedOnce by remember { mutableStateOf(false) }

    // Seed the editable fields from stored settings exactly once they arrive
    // (StateFlow starts at the default BrowserProxySettings() before the
    // DataStore read completes) — not on every emission, or the user's own
    // in-progress typing would get clobbered by a redundant re-collection.
    LaunchedEffect(settings, hasLoadedOnce) {
        if (!hasLoadedOnce) {
            type = settings.type
            host = settings.host
            port = settings.port.toString()
            hasLoadedOnce = true
        }
    }

    Column(modifier = Modifier.fillMaxWidth()) {
            // Off by default — nothing is remembered about where you've
            // been unless you turn this on yourself. Turning it off also
            // clears whatever was already saved (see PreferenceManager.
            // setBrowserSaveHistory).
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Column(modifier = Modifier.weight(1f)) {
                    Text("Save browsing history", style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.Bold)
                    Text(
                        "Off by default. Stored only on this device, never sent anywhere.",
                        style = MaterialTheme.typography.bodySmall,
                        color = androidx.compose.ui.graphics.Color.Gray
                    )
                }
                Switch(checked = saveHistoryEnabled, onCheckedChange = { viewModel.setSaveHistory(it) })
            }
            Spacer(modifier = Modifier.height(24.dp))
            HorizontalDivider()
            Spacer(modifier = Modifier.height(24.dp))

            Text("Proxy", style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.Bold)
            Spacer(modifier = Modifier.height(8.dp))
            Text(
                "Routes the in-app browser's traffic through a proxy you control. This only affects the Browser screen — nothing else in the app.",
                style = MaterialTheme.typography.bodySmall,
                color = androidx.compose.ui.graphics.Color.Gray
            )
            Spacer(modifier = Modifier.height(16.dp))

            SingleChoiceSegmentedButtonRow(modifier = Modifier.fillMaxWidth()) {
                listOf("none" to "Off", "http" to "HTTP", "socks5" to "SOCKS5").forEachIndexed { index, (value, label) ->
                    SegmentedButton(
                        selected = type == value,
                        onClick = { type = value },
                        shape = SegmentedButtonDefaults.itemShape(index = index, count = 3)
                    ) { Text(label) }
                }
            }

            if (type != "none") {
                Spacer(modifier = Modifier.height(16.dp))
                OutlinedTextField(
                    value = host,
                    onValueChange = { host = it },
                    label = { Text("Proxy host") },
                    placeholder = { Text("e.g. 10.0.0.5") },
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth()
                )
                Spacer(modifier = Modifier.height(8.dp))
                OutlinedTextField(
                    value = port,
                    onValueChange = { new -> if (new.all { it.isDigit() }) port = new },
                    label = { Text("Port") },
                    singleLine = true,
                    keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
                    modifier = Modifier.fillMaxWidth()
                )
            }

            Spacer(modifier = Modifier.height(24.dp))
            Button(
                onClick = { viewModel.save(type, host, port.toIntOrNull() ?: 1080) },
                enabled = type == "none" || host.isNotBlank(),
                modifier = Modifier.fillMaxWidth()
            ) {
                Text("Save")
            }
    }
}

/** Thin wrapper kept for Routes.BROWSER_SETTINGS -- nothing navigates here anymore (see BrowserScreen's gear button / SettingsScreen's inline BROWSER section), but the route still works if anything else ever needs a full-screen version. */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun BrowserSettingsScreen(onBack: () -> Unit) {
    Scaffold(
        topBar = {
            TopAppBar(
                title = { Text("Browser Settings") },
                navigationIcon = {
                    IconButton(onClick = onBack) { Icon(Icons.AutoMirrored.Filled.ArrowBack, contentDescription = "Back") }
                }
            )
        }
    ) { padding ->
        Column(modifier = Modifier.padding(padding).fillMaxSize().padding(16.dp)) {
            BrowserProxySettingsContent()
        }
    }
}
