package com.example.mistreal_mini.ui.settings

import androidx.compose.foundation.clickable
import androidx.compose.ui.draw.scale
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.ui.draw.clip
import androidx.compose.foundation.layout.heightIn
import androidx.compose.material3.OutlinedCard
import androidx.compose.material3.ShapeDefaults
import androidx.compose.material3.RadioButton
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalFocusManager
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.hilt.navigation.compose.hiltViewModel
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.example.mistreal_mini.ui.settings.components.AddEmergencyContactDialog
import com.example.mistreal_mini.ui.util.LocalSfxHapticPlayer
import com.example.mistreal_mini.ui.dashboard.components.FlowRow
import kotlinx.coroutines.flow.collectLatest
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.launch
import androidx.compose.foundation.text.selection.SelectionContainer

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun SettingsScreen(
    onBack: () -> Unit,
    // Deep-links a gear button straight to the relevant section instead of
    // landing on a long collapsed list every time -- e.g. Routes.settings(section = "SOCIAL").
    sectionToExpand: String? = null,
    onUpgradeClick: () -> Unit = {}, 
    onConnectionsClick: () -> Unit = {},
    onBusinessHubClick: () -> Unit = {},
    onGuardianAlertsClick: () -> Unit = {},
    onWatchHostClick: () -> Unit = {},
    onWatchViewerClick: () -> Unit = {},
    onMarketClick: () -> Unit = {},
    onGamesClick: () -> Unit = {},
    onHeartRateClick: () -> Unit = {},
    onEmailClick: () -> Unit = {},
    onPendingReviewsClick: () -> Unit = {},
    onMyProfileClick: () -> Unit = {},
    onNeedsClick: () -> Unit = {},
    onAiRenderClick: () -> Unit = {},
    viewModel: SettingsViewModel = hiltViewModel(),
    billingViewModel: com.example.mistreal_mini.ui.subscription.SubscriptionViewModel = hiltViewModel(),
    guardianViewModel: com.example.mistreal_mini.ui.guardian.GuardianViewModel = hiltViewModel()
) {
    val context = LocalContext.current
    val activity = context as? android.app.Activity
    val scope = rememberCoroutineScope()
    val focusManager = LocalFocusManager.current
    val sfx = LocalSfxHapticPlayer.current
    
    var userName by remember { mutableStateOf("") }
    var aiCustomName by remember { mutableStateOf("") }
    var selectedPersona by remember { mutableStateOf("") }
    var selectedAudience by remember { mutableStateOf("None") }
    var customPersonaText by remember { mutableStateOf("") }
    var customAudienceText by remember { mutableStateOf("") }
    var selectedDelay by remember { mutableStateOf("") }
    var customDelayValue by remember { mutableStateOf("15") }
    var customDelayUnit by remember { mutableStateOf("m") }
    var localIntelligenceEnabled by remember { mutableStateOf(false) }
    var ttsEnabled by remember { mutableStateOf(true) }
    var errorNotificationsEnabled by remember { mutableStateOf(true) }
    var callRingtoneEnabled by remember { mutableStateOf(true) }
    var voiceAutoSendOnRelease by remember { mutableStateOf(false) }
    var sttEnabled by remember { mutableStateOf(true) }
    var translationLang by remember { mutableStateOf("English") }
    var selectedTheme by remember { mutableStateOf("auto") }
    var selectedChatInputStyle by remember { mutableStateOf("FLOATING_BAR") }
    var showSocialAuth by remember { mutableStateOf(false) }

    val isSaving by viewModel.isSaving.collectAsStateWithLifecycle()
    val defaultPersonas = listOf("Shadow", "Oracle", "Architect", "Companion", "Standard", "None")
    val defaultAudiences = listOf("None", "General Public", "Tactical & Operations", "Technical / Developer", "Casual & Friendly", "Executive / Professional")
    val customPersonas by viewModel.customPersonas.collectAsStateWithLifecycle()
    var showRandomFreqDialog by remember { mutableStateOf(false) }
    val snackbarHostState = remember { SnackbarHostState() }

    // TTS Reference for loading voices
    val tts = remember { 
        var ttsObj: android.speech.tts.TextToSpeech? = null
        ttsObj = android.speech.tts.TextToSpeech(context) { status ->
            if (status == android.speech.tts.TextToSpeech.SUCCESS) {
                viewModel.loadVoices(ttsObj)
            }
        }
        ttsObj
    }

    LaunchedEffect(Unit) {
        guardianViewModel.fetchSafeZone()
        guardianViewModel.fetchSosPreferences()
        viewModel.fetchPlatforms()
        userName = viewModel.getUserName()
        aiCustomName = viewModel.getAiCustomName()
        selectedPersona = viewModel.getAiPersona()
        selectedAudience = viewModel.getAiAudience()
        localIntelligenceEnabled = viewModel.isLocationEnabled()
        ttsEnabled = viewModel.isTtsEnabled()
        sttEnabled = viewModel.isSttEnabled()
        errorNotificationsEnabled = viewModel.isErrorNotificationsEnabled()
        callRingtoneEnabled = viewModel.isCallRingtoneEnabled()
        voiceAutoSendOnRelease = viewModel.isVoiceAutoSendOnRelease()
        translationLang = viewModel.getDefaultTranslationLang()
        selectedTheme = viewModel.getThemeMode()
        selectedChatInputStyle = viewModel.getChatInputStyle()
        val currentDelay = viewModel.getAutoReplyDelay()
        selectedDelay = when(currentDelay) {
            0 -> "None"
            15 -> "15m"
            60 -> "1h"
            1440 -> "1d"
            else -> {
                customDelayValue = currentDelay.toString()
                customDelayUnit = "m"
                "Custom"
            }
        }
    }

    val locationPermissionLauncher = rememberLauncherForActivityResult(
        ActivityResultContracts.RequestMultiplePermissions()
    ) { permissions ->
        val granted = permissions.values.all { it }
        if (granted) {
            localIntelligenceEnabled = true
            viewModel.setLocationEnabled(true)
            scope.launch { snackbarHostState.showSnackbar("Location Intelligence Secured") }
        } else {
            localIntelligenceEnabled = false
            viewModel.setLocationEnabled(false)
            scope.launch { snackbarHostState.showSnackbar("Location permission required for local data") }
        }
    }

    LaunchedEffect(Unit) {
        viewModel.saveSuccess.collectLatest {
            snackbarHostState.showSnackbar("Changes Secured Successfully")
        }
    }

    LaunchedEffect(Unit) {
        viewModel.errorEvent.collectLatest { error ->
            snackbarHostState.showSnackbar(error)
        }
    }

    LaunchedEffect(Unit) {
        viewModel.closeAppEvent.collectLatest {
            (context as? android.app.Activity)?.finishAndRemoveTask()
        }
    }

    LaunchedEffect(Unit) {
        viewModel.socialConnectUrl.collectLatest { url ->
            if (!url.isNullOrBlank()) {
                val intent = android.content.Intent(android.content.Intent.ACTION_VIEW, android.net.Uri.parse(url))
                context.startActivity(intent)
                viewModel.clearSocialConnectUrl()
            }
        }
    }

    if (showRandomFreqDialog) {
        AlertDialog(
            onDismissRequest = { showRandomFreqDialog = false },
            title = { Text("Randomize Frequency") },
            text = { Text("How often should the AI cycle through personas?") },
            confirmButton = {
                TextButton(onClick = { 
                    viewModel.saveRandomFreq("often")
                    showRandomFreqDialog = false 
                }) { Text("Often (2 Days)") }
            },
            dismissButton = {
                TextButton(onClick = { 
                    viewModel.saveRandomFreq("rarely")
                    showRandomFreqDialog = false 
                }) { Text("Rarely (2+ Days)") }
            }
        )
    }

    if (showSocialAuth) {
        SocialAuthScreen(
            onBack = { showSocialAuth = false },
            onUpgradeClick = onUpgradeClick,
            viewModel = viewModel
        )
    } else {
        Scaffold(
            snackbarHost = { SnackbarHost(snackbarHostState) },
            topBar = {
                TopAppBar(
                    title = { Text("Agent Settings") },
                    navigationIcon = {
                        IconButton(onClick = onBack) {
                            Icon(Icons.Default.ArrowBack, contentDescription = "Back")
                        }
                    }
                )
            },
            modifier = Modifier.pointerInput(Unit) {
                detectTapGestures(onTap = { focusManager.clearFocus() })
            }
        ) { padding ->
            val accordionState = remember { mutableStateOf<String?>(sectionToExpand ?: "TACTICAL IDENTITY") }
            androidx.compose.runtime.CompositionLocalProvider(LocalSettingsAccordionState provides accordionState) {
            SelectionContainer {
                Column(
                    modifier = Modifier
                        .padding(padding)
                        .padding(16.dp)
                        .verticalScroll(rememberScrollState()),
                    verticalArrangement = Arrangement.spacedBy(16.dp)
                ) {
                    // --- SECTION 1: OPERATOR & AI IDENTITY ---
                    SettingsSection(title = "TACTICAL IDENTITY", icon = Icons.Default.Badge) {
                        OutlinedTextField(
                            value = userName,
                            onValueChange = { if (it.length <= 20) userName = it },
                            label = { Text("Operator Handle (You)") },
                            modifier = Modifier.fillMaxWidth(),
                            singleLine = true,
                            supportingText = { Text("${userName.length}/20", textAlign = androidx.compose.ui.text.style.TextAlign.End, modifier = Modifier.fillMaxWidth()) },
                            keyboardOptions = KeyboardOptions(imeAction = ImeAction.Done),
                            keyboardActions = KeyboardActions(onDone = { 
                                viewModel.saveSettings(userName, selectedPersona, selectedAudience, calculateDelayMinutes(selectedDelay, customDelayValue, customDelayUnit), aiCustomName = aiCustomName)
                                focusManager.clearFocus() 
                            })
                        )
                        
                        Spacer(modifier = Modifier.height(16.dp))
                        
                        OutlinedTextField(
                            value = aiCustomName,
                            onValueChange = { if (it.length <= 15) aiCustomName = it },
                            label = { Text("AI Designation (System)") },
                            modifier = Modifier.fillMaxWidth(),
                            singleLine = true,
                            supportingText = { Text("${aiCustomName.length}/15", textAlign = androidx.compose.ui.text.style.TextAlign.End, modifier = Modifier.fillMaxWidth()) },
                            placeholder = { Text("e.g. Shadow AI") },
                            keyboardOptions = KeyboardOptions(imeAction = ImeAction.Done),
                            keyboardActions = KeyboardActions(onDone = { 
                                viewModel.saveSettings(userName, selectedPersona, selectedAudience, calculateDelayMinutes(selectedDelay, customDelayValue, customDelayUnit), aiCustomName = aiCustomName)
                                focusManager.clearFocus() 
                            })
                        )
                    }

                    // --- SECTION 2: VISUAL ENVIRONMENT ---
                    SettingsSection(title = "VISUAL ENVIRONMENT", icon = Icons.Default.Palette) {
                        Text("Current Atmosphere", style = MaterialTheme.typography.labelMedium, color = Color.Gray)
                        Spacer(modifier = Modifier.height(8.dp))
                        
                        Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                            ThemeCard(
                                title = "FIRE", 
                                icon = Icons.Default.Whatshot, 
                                isSelected = selectedTheme == "fire", 
                                onClick = { 
                                    selectedTheme = "fire"
                                    viewModel.setThemeMode("fire") 
                                },
                                modifier = Modifier.weight(1f)
                            )
                            ThemeCard(
                                title = "SAND", 
                                icon = Icons.Default.WbSunny, 
                                isSelected = selectedTheme == "sand", 
                                onClick = { 
                                    selectedTheme = "sand"
                                    viewModel.setThemeMode("sand")
                                },
                                modifier = Modifier.weight(1f)
                            )
                            ThemeCard(
                                title = "AUTO", 
                                icon = Icons.Default.BrightnessAuto, 
                                isSelected = selectedTheme == "auto", 
                                onClick = { 
                                    selectedTheme = "auto"
                                    viewModel.setThemeMode("auto")
                                },
                                modifier = Modifier.weight(1f)
                            )
                        }
                        Spacer(modifier = Modifier.height(8.dp))
                        Text(
                            text = "AUTO mode follows your system-wide Dark/Light mode settings.",
                            style = MaterialTheme.typography.labelSmall,
                            color = Color.Gray
                        )

                        Spacer(modifier = Modifier.height(20.dp))
                        Text("Chat Input Box Style", style = MaterialTheme.typography.labelMedium, color = Color.Gray)
                        Spacer(modifier = Modifier.height(8.dp))
                        // Applies everywhere ChatInputBar is used -- main AI
                        // chat, minichat/trend threads, and human-to-human
                        // social chat -- since they all share this component.
                        Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                            ThemeCard(
                                title = "GLASS",
                                icon = Icons.Default.Window,
                                isSelected = selectedChatInputStyle == "FLOATING_BAR",
                                onClick = {
                                    selectedChatInputStyle = "FLOATING_BAR"
                                    viewModel.setChatInputStyle("FLOATING_BAR")
                                },
                                modifier = Modifier.weight(1f)
                            )
                            ThemeCard(
                                title = "CARPET",
                                icon = Icons.Default.AutoAwesome,
                                isSelected = selectedChatInputStyle == "GLASS_CARPET",
                                onClick = {
                                    selectedChatInputStyle = "GLASS_CARPET"
                                    viewModel.setChatInputStyle("GLASS_CARPET")
                                },
                                modifier = Modifier.weight(1f)
                            )
                            ThemeCard(
                                title = "MINIMAL",
                                icon = Icons.Default.HorizontalRule,
                                isSelected = selectedChatInputStyle == "MINIMAL",
                                onClick = {
                                    selectedChatInputStyle = "MINIMAL"
                                    viewModel.setChatInputStyle("MINIMAL")
                                },
                                modifier = Modifier.weight(1f)
                            )
                        }
                    }

                    // --- SECTION: GOD MODE AI ---
                    SettingsSection(title = "GOD MODE AI", icon = Icons.Default.Bolt) {
                        ProtocolSwitch(
                            title = "God Mode Protocol",
                            desc = "Topmost researcher, zero-mistake fact verification & precision fact pulling.",
                            checked = viewModel.isGodModeEnabled.value,
                            onCheckedChange = { viewModel.setGodModeEnabled(it) }
                        )

                        if (viewModel.isGodModeEnabled.value) {
                            Spacer(modifier = Modifier.height(12.dp))
                            
                            var tempGodTask by remember { mutableStateOf(viewModel.godModeTask.value) }
                            var tempGodStyle by remember { mutableStateOf(viewModel.godModeStyle.value) }

                            OutlinedTextField(
                                value = tempGodTask,
                                onValueChange = { if (it.length <= 300) tempGodTask = it },
                                label = { Text("God Mode Research Task") },
                                placeholder = { Text("e.g. Verify quantum computing benchmarks") },
                                modifier = Modifier.fillMaxWidth(),
                                singleLine = true,
                                keyboardOptions = KeyboardOptions(imeAction = ImeAction.Done),
                                keyboardActions = KeyboardActions(onDone = {
                                    viewModel.setGodModeTask(tempGodTask)
                                    focusManager.clearFocus()
                                }),
                                trailingIcon = {
                                    IconButton(onClick = { viewModel.setGodModeTask(tempGodTask) }) {
                                        Icon(Icons.Default.Check, "Set Task", tint = MaterialTheme.colorScheme.primary)
                                    }
                                }
                            )

                            Spacer(modifier = Modifier.height(8.dp))

                            OutlinedTextField(
                                value = tempGodStyle,
                                onValueChange = { if (it.length <= 100) tempGodStyle = it },
                                label = { Text("Explanation Mode (Mode_Human)") },
                                placeholder = { Text("e.g. baby, expert, concise") },
                                modifier = Modifier.fillMaxWidth(),
                                singleLine = true,
                                supportingText = { Text("e.g. 'baby' explains deep knowledge in simple terms like to a child.", fontSize = 10.sp, color = Color.Gray) },
                                keyboardOptions = KeyboardOptions(imeAction = ImeAction.Done),
                                keyboardActions = KeyboardActions(onDone = {
                                    viewModel.setGodModeStyle(tempGodStyle)
                                    focusManager.clearFocus()
                                }),
                                trailingIcon = {
                                    IconButton(onClick = { viewModel.setGodModeStyle(tempGodStyle) }) {
                                        Icon(Icons.Default.Check, "Set Style", tint = MaterialTheme.colorScheme.primary)
                                    }
                                }
                            )
                        }
                    }

                    // --- SECTION 3: AI MISSION PARAMETERS ---
                    SettingsSection(title = "MISSION PARAMETERS", icon = Icons.Default.Psychology) {
                        ProtocolSwitch(
                            title = "Deep Analysis (High Performance)",
                            desc = "Maximum reasoning depth & exhaustive audit intensity.",
                            checked = viewModel.isDeepAnalysisEnabled.value,
                            onCheckedChange = { viewModel.setDeepAnalysisEnabled(it) }
                        )

                        Spacer(modifier = Modifier.height(16.dp))

                        Text("Current Behavior Protocol", style = MaterialTheme.typography.labelMedium, color = Color.Gray)
                        Spacer(modifier = Modifier.height(8.dp))
                        
                        // Selectable List with Inner Scroll & Delete
                        Surface(
                            modifier = Modifier.fillMaxWidth().heightIn(max = 180.dp),
                            color = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.2f),
                            shape = RoundedCornerShape(12.dp)
                        ) {
                            val allPersonas: List<String> = defaultPersonas + customPersonas + listOf("Random")
                            LazyColumn(modifier = Modifier.padding(4.dp)) {
                                items(allPersonas) { persona ->
                                    ListItem(
                                        headlineContent = { Text(persona, fontWeight = if(persona == selectedPersona) FontWeight.Bold else FontWeight.Normal) },
                                        leadingContent = { 
                                            RadioButton(
                                                selected = (persona == selectedPersona), 
                                                onClick = { 
                                                    selectedPersona = persona
                                                    viewModel.saveSettings(userName, persona, selectedAudience, calculateDelayMinutes(selectedDelay, customDelayValue, customDelayUnit), aiCustomName = aiCustomName)
                                                }
                                            )
                                        },
                                        trailingContent = {
                                            if (persona == "Random" && selectedPersona == "Random") {
                                                IconButton(onClick = { showRandomFreqDialog = true }) {
                                                    Icon(Icons.Default.Settings, null, modifier = Modifier.size(18.dp))
                                                }
                                            }
                                            if (persona in customPersonas) {
                                                IconButton(onClick = { 
                                                    viewModel.deleteCustomPersona(persona)
                                                    if (selectedPersona == persona) selectedPersona = "Standard"
                                                }) {
                                                    Icon(Icons.Default.Delete, null, tint = Color.Red.copy(alpha = 0.6f), modifier = Modifier.size(18.dp))
                                                }
                                            }
                                        },
                                        modifier = Modifier.clickable { 
                                            selectedPersona = persona
                                            viewModel.saveSettings(userName, persona, selectedAudience, calculateDelayMinutes(selectedDelay, customDelayValue, customDelayUnit), aiCustomName = aiCustomName)
                                        },
                                        colors = ListItemDefaults.colors(containerColor = Color.Transparent)
                                    )
                                }
                            }
                        }

                        Spacer(modifier = Modifier.height(16.dp))
                        
                        Column {
                            OutlinedTextField(
                                value = customPersonaText,
                                onValueChange = { customPersonaText = it },
                                label = { Text("Custom Behavior Protocol") },
                                modifier = Modifier.fillMaxWidth(),
                                placeholder = { Text("e.g. Aggressive Researcher") },
                                shape = RoundedCornerShape(12.dp),
                                singleLine = true,
                                keyboardOptions = KeyboardOptions(imeAction = ImeAction.Done),
                                // Mirrors the ADD button next to this field.
                                keyboardActions = KeyboardActions(onDone = {
                                    if (customPersonaText.isNotBlank()) {
                                        viewModel.addCustomPersona(customPersonaText)
                                        selectedPersona = customPersonaText
                                        customPersonaText = ""
                                    }
                                })
                            )
                            
                            Row(
                                modifier = Modifier.fillMaxWidth().padding(top = 8.dp),
                                horizontalArrangement = Arrangement.spacedBy(8.dp)
                            ) {
                                Button(
                                    onClick = {
                                        if (customPersonaText.isNotBlank()) {
                                            viewModel.addCustomPersona(customPersonaText)
                                            selectedPersona = customPersonaText
                                            customPersonaText = ""
                                        }
                                    },
                                    modifier = Modifier.weight(1f),
                                    shape = RoundedCornerShape(8.dp)
                                ) {
                                    Icon(Icons.Default.Add, null, modifier = Modifier.size(18.dp))
                                    Spacer(Modifier.width(8.dp))
                                    Text("ADD")
                                }
                                
                                Button(
                                    onClick = {
                                        if (customPersonaText.isNotBlank()) {
                                            selectedPersona = customPersonaText
                                            viewModel.saveSettings(userName, customPersonaText, selectedAudience, calculateDelayMinutes(selectedDelay, customDelayValue, customDelayUnit), aiCustomName = aiCustomName)
                                        }
                                    },
                                    modifier = Modifier.weight(1f),
                                    shape = RoundedCornerShape(8.dp),
                                    colors = ButtonDefaults.buttonColors(containerColor = MaterialTheme.colorScheme.secondary)
                                ) {
                                    Icon(Icons.Default.Check, null, modifier = Modifier.size(18.dp))
                                    Spacer(Modifier.width(8.dp))
                                    Text("SET")
                                }
                            }
                        }

                        Spacer(modifier = Modifier.height(32.dp))
                        Text("Target Audience Bias", style = MaterialTheme.typography.labelMedium, color = Color.Gray)
                        Spacer(modifier = Modifier.height(8.dp))
                        
                        Surface(
                            modifier = Modifier.fillMaxWidth().heightIn(max = 180.dp),
                            color = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.2f),
                            shape = RoundedCornerShape(12.dp)
                        ) {
                            val customAudiences by viewModel.customAudiences.collectAsStateWithLifecycle()
                            val allAudiences = defaultAudiences + customAudiences
                            LazyColumn(modifier = Modifier.padding(4.dp)) {
                                items(allAudiences) { audience ->
                                    ListItem(
                                        headlineContent = { Text(audience, fontWeight = if(audience == selectedAudience) FontWeight.Bold else FontWeight.Normal) },
                                        leadingContent = { 
                                            RadioButton(
                                                selected = (audience == selectedAudience), 
                                                onClick = { 
                                                    selectedAudience = audience
                                                    viewModel.saveSettings(userName, selectedPersona, audience, calculateDelayMinutes(selectedDelay, customDelayValue, customDelayUnit), aiCustomName = aiCustomName)
                                                }
                                            )
                                        },
                                        trailingContent = {
                                            if (audience in customAudiences) {
                                                IconButton(onClick = { 
                                                    viewModel.deleteCustomAudience(audience)
                                                    if (selectedAudience == audience) selectedAudience = "None"
                                                }) {
                                                    Icon(Icons.Default.Delete, null, tint = Color.Red.copy(alpha = 0.6f), modifier = Modifier.size(18.dp))
                                                }
                                            }
                                        },
                                        modifier = Modifier.clickable { 
                                            selectedAudience = audience
                                            viewModel.saveSettings(userName, selectedPersona, audience, calculateDelayMinutes(selectedDelay, customDelayValue, customDelayUnit), aiCustomName = aiCustomName)
                                        },
                                        colors = ListItemDefaults.colors(containerColor = Color.Transparent)
                                    )
                                }
                            }
                        }
                        
                        Spacer(modifier = Modifier.height(16.dp))
                        
                        Column {
                            OutlinedTextField(
                                value = customAudienceText,
                                onValueChange = { customAudienceText = it },
                                label = { Text("Custom Audience Bias") },
                                modifier = Modifier.fillMaxWidth(),
                                placeholder = { Text("e.g. Deep Space Experts") },
                                shape = RoundedCornerShape(12.dp),
                                singleLine = true,
                                keyboardOptions = KeyboardOptions(imeAction = ImeAction.Done),
                                // Mirrors the ADD button next to this field.
                                keyboardActions = KeyboardActions(onDone = {
                                    if (customAudienceText.isNotBlank()) {
                                        viewModel.addCustomAudience(customAudienceText)
                                        selectedAudience = customAudienceText
                                        customAudienceText = ""
                                    }
                                })
                            )
                            
                            Row(
                                modifier = Modifier.fillMaxWidth().padding(top = 8.dp),
                                horizontalArrangement = Arrangement.spacedBy(8.dp)
                            ) {
                                Button(
                                    onClick = {
                                        if (customAudienceText.isNotBlank()) {
                                            viewModel.addCustomAudience(customAudienceText)
                                            selectedAudience = customAudienceText
                                            customAudienceText = ""
                                        }
                                    },
                                    modifier = Modifier.weight(1f),
                                    shape = RoundedCornerShape(8.dp)
                                ) {
                                    Icon(Icons.Default.Add, null, modifier = Modifier.size(18.dp))
                                    Spacer(Modifier.width(8.dp))
                                    Text("ADD")
                                }
                                
                                Button(
                                    onClick = {
                                        if (customAudienceText.isNotBlank()) {
                                            selectedAudience = customAudienceText
                                            viewModel.saveSettings(userName, selectedPersona, customAudienceText, calculateDelayMinutes(selectedDelay, customDelayValue, customDelayUnit), aiCustomName = aiCustomName)
                                        }
                                    },
                                    modifier = Modifier.weight(1f),
                                    shape = RoundedCornerShape(8.dp),
                                    colors = ButtonDefaults.buttonColors(containerColor = MaterialTheme.colorScheme.secondary)
                                ) {
                                    Icon(Icons.Default.Check, null, modifier = Modifier.size(18.dp))
                                    Spacer(Modifier.width(8.dp))
                                    Text("SET")
                                }
                            }
                        }
                    }

                    // --- SECTION 3: GUARDIAN & PRIVACY ---
                    SettingsSection(title = "GUARDIAN PROTOCOLS", icon = Icons.Default.Security) {
                        // Location Intelligence Switch
                        ProtocolSwitch(
                            title = "Location Intelligence",
                            desc = "Secure local positioning for weather, celestial vectors, and discovery.",
                            checked = localIntelligenceEnabled,
                            onCheckedChange = { enabled ->
                                localIntelligenceEnabled = enabled
                                if (enabled) {
                                    locationPermissionLauncher.launch(
                                        arrayOf(
                                            android.Manifest.permission.ACCESS_FINE_LOCATION,
                                            android.Manifest.permission.ACCESS_COARSE_LOCATION
                                        )
                                    )
                                } else {
                                    viewModel.setLocationEnabled(false)
                                    scope.launch { snackbarHostState.showSnackbar("Location Intelligence Disabled") }
                                }
                            }
                        )

                        Spacer(modifier = Modifier.height(16.dp))
                        HorizontalDivider(modifier = Modifier.padding(vertical = 8.dp), thickness = 0.5.dp, color = MaterialTheme.colorScheme.outlineVariant)

                        // Supportive Truth-Teller
                        ProtocolSwitch(
                            title = "Supportive Truth-Teller",
                            desc = "Honest objective truth paired with empathetic guidance.",
                            checked = viewModel.isSupportiveTruthTellerEnabled.value,
                            onCheckedChange = { viewModel.setSupportiveTruthTellerEnabled(it) }
                        )

                        if (viewModel.isSupportiveTruthTellerEnabled.value) {
                            Spacer(modifier = Modifier.height(8.dp))
                            Column(modifier = Modifier.padding(start = 16.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                                ProtocolSwitch("Wellness Shield", "Stress/Progress Monitoring", viewModel.isWellnessShieldEnabled.value, { viewModel.setWellnessShieldEnabled(it) }, true)
                                ProtocolSwitch("Proactive Nudge", "24h Emotional Check-in", viewModel.isProactiveNudgeEnabled.value, { viewModel.setProactiveNudgeEnabled(it) }, true)
                                ProtocolSwitch("Intelligence Spark", "Contextual Feed Suggestions", viewModel.isIntelligenceSparkEnabled.value, { viewModel.setIntelligenceSparkEnabled(it) }, true)
                            }
                        }

                        HorizontalDivider(modifier = Modifier.padding(vertical = 16.dp), thickness = 0.5.dp, color = MaterialTheme.colorScheme.outlineVariant)

                        // Emergency Contacts — each must confirm/decline via the link sent
                        // to them before they can ever receive real alert content.
                        val emergencyContacts by viewModel.emergencyContacts.collectAsStateWithLifecycle()
                        if (emergencyContacts.isNotEmpty()) {
                            emergencyContacts.forEach { contact ->
                                val statusColor = when (contact.status) {
                                    "confirmed" -> Color(0xFF2E7D32)
                                    "declined" -> Color.Red
                                    else -> Color(0xFFF9A825)
                                }
                                ListItem(
                                    headlineContent = { Text(contact.name) },
                                    supportingContent = {
                                        Text(
                                            "${when (contact.channel) { "email" -> contact.email; "sms" -> contact.phoneNumber; else -> contact.platform }} · ${contact.status.uppercase()}",
                                            fontSize = 10.sp,
                                            color = statusColor,
                                            fontWeight = FontWeight.Bold
                                        )
                                    },
                                    trailingContent = {
                                        IconButton(onClick = { viewModel.removeEmergencyContact(contact) }) {
                                            Icon(Icons.Default.Delete, null, tint = Color.Red.copy(alpha = 0.6f), modifier = Modifier.size(18.dp))
                                        }
                                    },
                                    colors = ListItemDefaults.colors(containerColor = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.2f))
                                )
                            }
                        }
                        
                        var showAddDialog by remember { mutableStateOf(false) }
                        if (showAddDialog) {
                            AddEmergencyContactDialog(
                                viewModel = viewModel,
                                onDismiss = { showAddDialog = false }
                            )
                        }
                        
                        TextButton(onClick = { showAddDialog = true }, modifier = Modifier.fillMaxWidth()) {
                            Icon(Icons.Default.Add, null, modifier = Modifier.size(16.dp))
                            Spacer(modifier = Modifier.width(8.dp))
                            Text("CONFIGURE EMERGENCY NODES")
                        }
                        
                        // Disaster & AI Privacy Switches
                        val isDisasterSharing by viewModel.isDisasterLocationSharingEnabled.collectAsStateWithLifecycle(initialValue = true)
                        val checkInInterval by viewModel.disasterCheckInIntervalHours.collectAsStateWithLifecycle(initialValue = 2)
                        val isAiLocationSharing by viewModel.isLocationSharingAiEnabled.collectAsStateWithLifecycle(initialValue = true)
                        val isAiOrientationSharing by viewModel.isOrientationSharingAiEnabled.collectAsStateWithLifecycle(initialValue = true)
                        
                        ProtocolSwitch(
                            title = "Disaster Live Location Sharing",
                            desc = "Silently transmit GPS location to confirmed contacts during active disasters",
                            checked = isDisasterSharing,
                            onCheckedChange = { viewModel.setDisasterLocationSharingEnabled(it) }
                        )

                        ProtocolSwitch(
                            title = "Share Location with AI",
                            desc = "Include live GPS coordinates in AI prompts for place/weather queries",
                            checked = isAiLocationSharing,
                            onCheckedChange = { viewModel.setLocationSharingAiEnabled(it) }
                        )

                        val isByokCloudBackup by viewModel.isByokCloudBackupEnabled.collectAsStateWithLifecycle(initialValue = false)

                        ProtocolSwitch(
                            title = "Share Compass Heading with AI",
                            desc = "Include compass orientation in AI prompts for directional guidance (e.g. Look behind you)",
                            checked = isAiOrientationSharing,
                            onCheckedChange = { viewModel.setOrientationSharingAiEnabled(it) }
                        )

                        ProtocolSwitch(
                            title = "BYOK Personal Cloud & Email Backup",
                            desc = "Store chat history & AI cache on your personal email/cloud server without populating backend DB",
                            checked = isByokCloudBackup,
                            onCheckedChange = { viewModel.setByokCloudBackupEnabled(it) }
                        )
                        
                        Row(
                            modifier = Modifier.fillMaxWidth().padding(vertical = 8.dp),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Column(modifier = Modifier.weight(1f)) {
                                Text("Disaster Check-In Interval", style = MaterialTheme.typography.labelSmall, fontWeight = FontWeight.Bold)
                                Text("Frequency of safety check-in prompts during active hazards", style = MaterialTheme.typography.bodySmall, color = Color.Gray, fontSize = 10.sp)
                            }
                            Row {
                                listOf(1, 2, 4, 6).forEach { hours ->
                                    val sel = checkInInterval == hours
                                    FilterChip(
                                        selected = sel,
                                        onClick = { viewModel.setDisasterCheckInIntervalHours(hours) },
                                        label = { Text("${hours}h", fontSize = 10.sp, fontWeight = FontWeight.Bold) },
                                        modifier = Modifier.padding(horizontal = 2.dp)
                                    )
                                }
                            }
                        }
                        TextButton(onClick = onGuardianAlertsClick, modifier = Modifier.fillMaxWidth()) {
                            Icon(Icons.Default.History, null, modifier = Modifier.size(16.dp))
                            Spacer(modifier = Modifier.width(8.dp))
                            Text("VIEW ALERT HISTORY")
                        }

                        HorizontalDivider(modifier = Modifier.padding(vertical = 16.dp), thickness = 0.5.dp, color = MaterialTheme.colorScheme.outlineVariant)

                        // Safe zone — required before ANY alert can be
                        // self-resolved (anti-coercion: the "I'm safe" tap
                        // only counts within this location). Always the
                        // device's own live location at save time — there's
                        // deliberately no text field to type a coordinate
                        // into, so it can't be configured remotely.
                        val safeZone by guardianViewModel.safeZone.collectAsStateWithLifecycle()
                        var isSavingSafeZone by remember { mutableStateOf(false) }
                        Text("SAFE ZONE", style = MaterialTheme.typography.labelSmall, fontWeight = FontWeight.Black, color = Color.Gray)
                        Spacer(modifier = Modifier.height(4.dp))
                        Text(
                            "Required to resolve your own SOS alerts. Set it while you're standing at the place you'd call safe — home, etc. You can only resolve an alert from within 1 mile of this spot.",
                            style = MaterialTheme.typography.bodySmall,
                            color = Color.Gray
                        )
                        Spacer(modifier = Modifier.height(8.dp))
                        if (safeZone != null) {
                            Row(verticalAlignment = Alignment.CenterVertically) {
                                Icon(Icons.Default.CheckCircle, null, tint = Color(0xFF2E7D32), modifier = Modifier.size(16.dp))
                                Spacer(modifier = Modifier.width(6.dp))
                                Text("Safe zone configured", color = Color(0xFF2E7D32), fontSize = 12.sp, fontWeight = FontWeight.Bold)
                            }
                            Spacer(modifier = Modifier.height(8.dp))
                        }
                        OutlinedButton(
                            onClick = {
                                isSavingSafeZone = true
                                guardianViewModel.saveSafeZoneHere { success ->
                                    isSavingSafeZone = false
                                    scope.launch {
                                        snackbarHostState.showSnackbar(
                                            if (success) "Safe zone set to your current location." else "Couldn't set safe zone — check location services."
                                        )
                                    }
                                }
                            },
                            modifier = Modifier.fillMaxWidth(),
                            enabled = !isSavingSafeZone,
                            shape = RoundedCornerShape(8.dp)
                        ) {
                            Icon(Icons.Default.MyLocation, null, modifier = Modifier.size(16.dp))
                            Spacer(modifier = Modifier.width(8.dp))
                            Text(if (isSavingSafeZone) "SETTING..." else if (safeZone != null) "UPDATE TO MY CURRENT LOCATION" else "SET SAFE ZONE HERE")
                        }

                        HorizontalDivider(modifier = Modifier.padding(vertical = 16.dp), thickness = 0.5.dp, color = MaterialTheme.colorScheme.outlineVariant)

                        // What to actually collect/share if an alert ever
                        // escalates — the user's own call on the
                        // helping-an-investigation vs. not-over-exposing
                        // tradeoff for their own account. Camera auto-
                        // capture itself isn't wired up yet (no camera
                        // infra in this app to build on safely without a
                        // real device to verify against) — this toggle is
                        // ready for when it is.
                        val sosPreferences by guardianViewModel.sosPreferences.collectAsStateWithLifecycle()
                        Text("SOS DATA COLLECTION", style = MaterialTheme.typography.labelSmall, fontWeight = FontWeight.Black, color = Color.Gray)
                        Spacer(modifier = Modifier.height(4.dp))
                        Text(
                            "What to capture or share if you ever trigger an alert.",
                            style = MaterialTheme.typography.bodySmall,
                            color = Color.Gray
                        )
                        Spacer(modifier = Modifier.height(8.dp))
                        ProtocolSwitch("Camera", "Auto-capture a photo when SOS fires", sosPreferences.camera, { guardianViewModel.setSosPreference(camera = it) })
                        ProtocolSwitch("Microphone", "Record ambient audio when SOS fires", sosPreferences.microphone, { guardianViewModel.setSosPreference(microphone = it) })
                        ProtocolSwitch("Photo in broadcast", "Include a photo of you in the community broadcast, if one exists", sosPreferences.image, { guardianViewModel.setSosPreference(image = it) })
                        ProtocolSwitch("Full location after 30 days", "Let the community broadcast upgrade to your exact last-known location if still unresolved after 30 days", sosPreferences.fullDetailEscalation, { guardianViewModel.setSosPreference(fullDetailEscalation = it) })

                        HorizontalDivider(modifier = Modifier.padding(vertical = 16.dp), thickness = 0.5.dp, color = MaterialTheme.colorScheme.outlineVariant)

                        // Your own escalation timeline — editable anytime,
                        // clamped server-side so it can't be set to
                        // effectively-never-fire or fire-instantly-and-spam.
                        Text("ESCALATION TIMELINE", style = MaterialTheme.typography.labelSmall, fontWeight = FontWeight.Black, color = Color.Gray)
                        Spacer(modifier = Modifier.height(4.dp))
                        Text(
                            "How long a missed meetup goes silent before each stage fires.",
                            style = MaterialTheme.typography.bodySmall,
                            color = Color.Gray
                        )
                        Spacer(modifier = Modifier.height(12.dp))

                        var silentDays by remember(sosPreferences.silentMeetupWindowDays) { mutableFloatStateOf(sosPreferences.silentMeetupWindowDays.toFloat()) }
                        TimelineSlider(
                            label = "Notify friends after",
                            valueDays = silentDays,
                            range = 1f..30f,
                            onValueChange = { silentDays = it },
                            onValueChangeFinished = { guardianViewModel.setSosPreference(silentMeetupWindowDays = silentDays.toInt()) }
                        )

                        Spacer(modifier = Modifier.height(12.dp))
                        var broadcastDays by remember(sosPreferences.communityBroadcastDelayDays) { mutableFloatStateOf(sosPreferences.communityBroadcastDelayDays.toFloat()) }
                        TimelineSlider(
                            label = "Minimal community broadcast after",
                            valueDays = broadcastDays,
                            range = 1f..90f,
                            onValueChange = { broadcastDays = it },
                            onValueChangeFinished = { guardianViewModel.setSosPreference(communityBroadcastDelayDays = broadcastDays.toInt()) }
                        )

                        Spacer(modifier = Modifier.height(12.dp))
                        var fullDetailDays by remember(sosPreferences.fullDetailWindowDays) { mutableFloatStateOf(sosPreferences.fullDetailWindowDays.toFloat()) }
                        TimelineSlider(
                            label = "Full-detail broadcast after",
                            valueDays = fullDetailDays,
                            range = 1f..180f,
                            onValueChange = { fullDetailDays = it },
                            onValueChangeFinished = { guardianViewModel.setSosPreference(fullDetailWindowDays = fullDetailDays.toInt()) }
                        )
                    }

                    // --- SECTION 4a: SOCIAL CHANNELS ---
                    SettingsSection(title = "SOCIAL CHANNELS", icon = Icons.Default.Link) {
                        val connectedPlatforms = viewModel.availablePlatforms.collectAsStateWithLifecycle().value.filter { it.isConnected }
                        if (connectedPlatforms.isNotEmpty()) {
                            Text("ACTIVE SOCIAL CHANNELS", style = MaterialTheme.typography.labelSmall, color = Color.Gray)
                            Surface(
                                modifier = Modifier.fillMaxWidth().heightIn(max = 180.dp),
                                color = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.2f),
                                shape = RoundedCornerShape(8.dp)
                            ) {
                                LazyColumn(modifier = Modifier.padding(4.dp)) {
                                    items(connectedPlatforms) { platform ->
                                        ListItem(
                                            headlineContent = { Text(platform.name) },
                                            leadingContent = { Text(platform.icon, fontSize = 18.sp) },
                                            trailingContent = { 
                                                IconButton(onClick = { viewModel.disconnectSocial(platform.id) }) {
                                                    Icon(Icons.Default.LinkOff, null, tint = Color.Red.copy(alpha = 0.6f), modifier = Modifier.size(20.dp))
                                                }
                                            }
                                        )
                                    }
                                }
                            }
                        }

                        Spacer(modifier = Modifier.height(16.dp))
                        
                        Button(
                            onClick = onConnectionsClick,
                            modifier = Modifier.fillMaxWidth(),
                            shape = RoundedCornerShape(8.dp),
                            colors = ButtonDefaults.buttonColors(containerColor = MaterialTheme.colorScheme.primary.copy(alpha = 0.8f))
                        ) {
                            Icon(Icons.Default.AddLink, null)
                            Spacer(Modifier.width(8.dp))
                            Text("LINK NEW ACCOUNT", fontWeight = FontWeight.Bold)
                        }
                    }

                    // --- SECTION 4b: BUSINESS ---
                    SettingsSection(title = "BUSINESS", icon = Icons.Default.Storefront) {
                        Button(
                            onClick = onBusinessHubClick,
                            modifier = Modifier.fillMaxWidth(),
                            shape = RoundedCornerShape(8.dp),
                            colors = ButtonDefaults.buttonColors(containerColor = MaterialTheme.colorScheme.secondary.copy(alpha = 0.8f))
                        ) {
                            Icon(Icons.Default.Storefront, null)
                            Spacer(Modifier.width(8.dp))
                            Text("BUSINESS HUB", fontWeight = FontWeight.Bold)
                        }
                    }

                    // --- SECTION 4b-1: MARKET ---
                    // Ticker bands + ad slot + category/search over
                    // businesses, native-first with an external fallback.
                    SettingsSection(title = "MARKET", icon = Icons.Default.ShowChart) {
                        Button(
                            onClick = onMarketClick,
                            modifier = Modifier.fillMaxWidth(),
                            shape = RoundedCornerShape(8.dp)
                        ) {
                            Icon(Icons.Default.ShowChart, null)
                            Spacer(Modifier.width(8.dp))
                            Text("OPEN MARKET", fontWeight = FontWeight.Bold)
                        }
                    }

                    // --- SECTION 4b-1c: GAMES ---
                    SettingsSection(title = "GAMES & ARCADE", icon = Icons.Default.SportsEsports) {
                        Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
                            // Featured Games Preview Row
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.spacedBy(8.dp)
                            ) {
                                Card(
                                    modifier = Modifier.weight(1f).height(70.dp).clickable { onGamesClick() },
                                    colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.5f))
                                ) {
                                    Column(
                                        modifier = Modifier.fillMaxSize(),
                                        horizontalAlignment = Alignment.CenterHorizontally,
                                        verticalArrangement = Arrangement.Center
                                    ) {
                                        Text("👾", fontSize = 24.sp)
                                        Text("Retro Arcade", fontSize = 11.sp, fontWeight = FontWeight.Bold)
                                    }
                                }
                                Card(
                                    modifier = Modifier.weight(1f).height(70.dp).clickable { onGamesClick() },
                                    colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.5f))
                                ) {
                                    Column(
                                        modifier = Modifier.fillMaxSize(),
                                        horizontalAlignment = Alignment.CenterHorizontally,
                                        verticalArrangement = Arrangement.Center
                                    ) {
                                        Text("♟️", fontSize = 24.sp)
                                        Text("Chess Master", fontSize = 11.sp, fontWeight = FontWeight.Bold)
                                    }
                                }
                                Card(
                                    modifier = Modifier.weight(1f).height(70.dp).clickable { onGamesClick() },
                                    colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.5f))
                                ) {
                                    Column(
                                        modifier = Modifier.fillMaxSize(),
                                        horizontalAlignment = Alignment.CenterHorizontally,
                                        verticalArrangement = Arrangement.Center
                                    ) {
                                        Text("🐍", fontSize = 24.sp)
                                        Text("Cyber Snake", fontSize = 11.sp, fontWeight = FontWeight.Bold)
                                    }
                                }
                            }

                            Button(
                                onClick = onGamesClick,
                                modifier = Modifier.fillMaxWidth(),
                                shape = RoundedCornerShape(8.dp)
                            ) {
                                Icon(Icons.Default.SportsEsports, null)
                                Spacer(Modifier.width(8.dp))
                                Text("LAUNCH GAME CENTER", fontWeight = FontWeight.Bold)
                            }
                        }
                    }

                    // --- SECTION 4b-1d: HEALTH ---
                    // First of a planned set of camera-based health tools
                    // (heart rate shipped; posture check and a skin-photo
                    // timeline are next) -- none of these are a medical
                    // device, each screen says so directly, not just here.
                    SettingsSection(title = "HEALTH", icon = Icons.Default.Favorite) {
                        Button(
                            onClick = onHeartRateClick,
                            modifier = Modifier.fillMaxWidth(),
                            shape = RoundedCornerShape(8.dp)
                        ) {
                            Icon(Icons.Default.Favorite, null)
                            Spacer(Modifier.width(8.dp))
                            Text("MEASURE HEART RATE", fontWeight = FontWeight.Bold)
                        }
                    }

                    // --- SECTION 4b-1c-2: EMAIL ---
                    // Connect your own account (app password, IMAP/SMTP) and
                    // send/receive as yourself — distinct from the separate
                    // compose-only Email feature elsewhere, which sends from
                    // the app's own shared address with no inbox at all.
                    SettingsSection(title = "EMAIL", icon = Icons.Default.Email) {
                        Button(
                            onClick = onEmailClick,
                            modifier = Modifier.fillMaxWidth(),
                            shape = RoundedCornerShape(8.dp)
                        ) {
                            Icon(Icons.Default.Email, null)
                            Spacer(Modifier.width(8.dp))
                            Text("OPEN EMAIL", fontWeight = FontWeight.Bold)
                        }
                    }

                    // --- SECTION 4b-1b: REVIEWS ---
                    // Every Mistreal user has their own review profile and
                    // timeline, not just business owners — this is the
                    // entry point for YOUR profile; a business page's owner
                    // row is the entry point for someone ELSE's.
                    SettingsSection(title = "REVIEWS", icon = Icons.Default.RateReview) {
                        Button(
                            onClick = onMyProfileClick,
                            modifier = Modifier.fillMaxWidth(),
                            shape = RoundedCornerShape(8.dp)
                        ) {
                            Icon(Icons.Default.AccountCircle, null)
                            Spacer(Modifier.width(8.dp))
                            Text("MY PROFILE", fontWeight = FontWeight.Bold)
                        }
                        Spacer(Modifier.height(8.dp))
                        OutlinedButton(
                            onClick = onPendingReviewsClick,
                            modifier = Modifier.fillMaxWidth(),
                            shape = RoundedCornerShape(8.dp)
                        ) {
                            Icon(Icons.Default.RateReview, null)
                            Spacer(Modifier.width(8.dp))
                            Text("REVIEWS ABOUT YOU")
                        }
                    }

                    // --- SECTION 4b-1c: NEEDS ---
                    // Offer side (skills tagged on your profile — edited
                    // from MY PROFILE above) vs. need side (want-ads posted
                    // here) — distinct from both the Review timeline and
                    // the Community Feed.
                    SettingsSection(title = "NEEDS", icon = Icons.Default.Handyman) {
                        Button(
                            onClick = onNeedsClick,
                            modifier = Modifier.fillMaxWidth(),
                            shape = RoundedCornerShape(8.dp)
                        ) {
                            Icon(Icons.Default.Handyman, null)
                            Spacer(Modifier.width(8.dp))
                            Text("BROWSE / POST NEEDS", fontWeight = FontWeight.Bold)
                        }
                    }

                    // --- SECTION 4b-1b: AI RENDER ---
                    // A discoverable shortcut into Chat pre-set to the
                    // describe-clarify-generate flow (Architecture today,
                    // DOMAIN_CONFIGS in aiService.ts) — not to be confused
                    // with the unrelated Dashboard "Design" tab's floor-plan
                    // text audit, hence "AI Render"/"Concept Render" copy
                    // here rather than bare "Architecture."
                    SettingsSection(title = "AI RENDER", icon = Icons.Default.Architecture) {
                        Button(
                            onClick = onAiRenderClick,
                            modifier = Modifier.fillMaxWidth(),
                            shape = RoundedCornerShape(8.dp)
                        ) {
                            Icon(Icons.Default.Architecture, null)
                            Spacer(Modifier.width(8.dp))
                            Text("CONCEPT RENDER", fontWeight = FontWeight.Bold)
                        }
                    }

                    // --- SECTION 4b-1c: AI TAG ---
                    // Where the "AI" tag gets stamped onto AI-generated
                    // images before they're saved or shared — baked into the
                    // pixels (MediaEditorUtil.stampAiTag), so it's still
                    // there even if the image ends up posted on another app.
                    SettingsSection(title = "AI TAG", icon = Icons.Default.Label) {
                        Text(
                            "Where to place the \"AI\" tag on images the AI generates for you.",
                            style = MaterialTheme.typography.bodySmall,
                            color = Color.Gray
                        )
                        Spacer(modifier = Modifier.height(8.dp))
                        val aiTagPosition by viewModel.aiTagPosition
                        FlowRow(
                            modifier = Modifier.fillMaxWidth(),
                            mainAxisSpacing = 8.dp,
                            crossAxisSpacing = 8.dp
                        ) {
                            listOf("center" to "Center", "top" to "Top", "bottom" to "Bottom", "left" to "Left", "right" to "Right").forEach { (id, label) ->
                                FilterChip(
                                    selected = aiTagPosition == id,
                                    onClick = { viewModel.setAiTagPosition(id) },
                                    label = { Text(label, fontSize = 11.sp) }
                                )
                            }
                        }
                    }

                    // --- SECTION 4b-2: WATCH HUB ---
                    // Live screen-share, internet-relay only for now (Phase 1
                    // of the Watch Hub plan) — Bluetooth/Wi-Fi-Direct and the
                    // Market/Meetup integration points come later.
                    SettingsSection(title = "WATCH HUB", icon = Icons.Default.ScreenShare) {
                        Row(horizontalArrangement = Arrangement.spacedBy(8.dp), modifier = Modifier.fillMaxWidth()) {
                            Button(
                                onClick = onWatchHostClick,
                                modifier = Modifier.weight(1f),
                                shape = RoundedCornerShape(8.dp)
                            ) {
                                Icon(Icons.Default.ScreenShare, null, modifier = Modifier.size(18.dp))
                                Spacer(Modifier.width(6.dp))
                                Text("SHARE SCREEN")
                            }
                            OutlinedButton(
                                onClick = onWatchViewerClick,
                                modifier = Modifier.weight(1f),
                                shape = RoundedCornerShape(8.dp)
                            ) {
                                Icon(Icons.Default.Visibility, null, modifier = Modifier.size(18.dp))
                                Spacer(Modifier.width(6.dp))
                                Text("WATCH")
                            }
                        }
                    }

                    // --- SECTION 4b-3: BROWSER ---
                    // In-app WebView browser (address/search bar, back/forward)
                    // that replaced Chrome Custom Tabs for journal/article
                    // links — this is its proxy config, scoped to just that
                    // one WebView via androidx.webkit's ProxyController, not
                    // a system-wide VPN.
                    SettingsSection(title = "BROWSER", icon = Icons.Default.Public) {
                        Text(
                            "Configure a proxy for the in-app browser used to open journal and article links.",
                            style = MaterialTheme.typography.bodySmall,
                            color = Color.Gray
                        )
                        Spacer(modifier = Modifier.height(8.dp))
                        // Was a button navigating away to a separate,
                        // disconnected screen (Routes.BROWSER_SETTINGS) --
                        // now inline, same ViewModel/logic, actually living
                        // in the consolidated Settings hub.
                        com.example.mistreal_mini.ui.browser.BrowserProxySettingsContent()
                    }

                    // --- SOCIAL (feature options, distinct from SOCIAL CHANNELS'
                    // account linking above) ---
                    SettingsSection(title = "SOCIAL", icon = Icons.Default.VideoLibrary) {
                        Text(
                            "Curated YouTube videos used to show up mixed into the Socials feed itself -- they now live in their own Player screen instead, reached from a button in Socials.",
                            style = MaterialTheme.typography.bodySmall,
                            color = Color.Gray
                        )
                        Spacer(modifier = Modifier.height(12.dp))
                        Row(verticalAlignment = Alignment.CenterVertically, modifier = Modifier.fillMaxWidth()) {
                            Text("Show curated YouTube videos in Player", modifier = Modifier.weight(1f))
                            Switch(
                                checked = viewModel.isYoutubeInPlayerEnabled.value,
                                onCheckedChange = { viewModel.setYoutubeInPlayerEnabled(it) }
                            )
                        }
                    }

                    // --- PLAYER ---
                    SettingsSection(title = "PLAYER", icon = Icons.Default.PlayCircle) {
                        Text(
                            "The Player screen hosts YouTube clips and other video/audio content, reached from Socials and the Intelligence feed. The curated-video toggle for it lives under SOCIAL above, since that's the same content either entry point shows.",
                            style = MaterialTheme.typography.bodySmall,
                            color = Color.Gray
                        )
                    }

                    // --- SKY MEASURE (Celestial AR tool) ---
                    SettingsSection(title = "SKY MEASURE", icon = Icons.Default.Straighten) {
                        Text(
                            "The real angular separation between sky objects is always shown. This controls the relatable \"if you held a ruler up\" distance analogy shown alongside it -- not a real astronomical measurement.",
                            style = MaterialTheme.typography.bodySmall,
                            color = Color.Gray
                        )
                        Spacer(modifier = Modifier.height(12.dp))
                        Text("Unit", style = MaterialTheme.typography.labelSmall, color = Color.Gray)
                        Spacer(modifier = Modifier.height(4.dp))
                        SingleChoiceSegmentedButtonRow(modifier = Modifier.fillMaxWidth()) {
                            listOf("m" to "Meters", "ft" to "Feet", "mi" to "Miles").forEachIndexed { index, (value, label) ->
                                SegmentedButton(
                                    selected = viewModel.skyMeasureUnit.value == value,
                                    onClick = { viewModel.setSkyMeasureUnit(value) },
                                    shape = SegmentedButtonDefaults.itemShape(index = index, count = 3)
                                ) { Text(label) }
                            }
                        }
                        Spacer(modifier = Modifier.height(12.dp))
                        Text(
                            "Scale: 1° ≈ ${viewModel.skyMeasureScalePerDegree.value.toInt()} ${viewModel.skyMeasureUnit.value}",
                            style = MaterialTheme.typography.labelSmall,
                            color = Color.Gray
                        )
                        Slider(
                            value = viewModel.skyMeasureScalePerDegree.value,
                            onValueChange = { viewModel.setSkyMeasureScalePerDegree(it) },
                            valueRange = 1f..100f
                        )
                        Spacer(modifier = Modifier.height(8.dp))
                        Text("Overlay color", style = MaterialTheme.typography.labelSmall, color = Color.Gray)
                        Spacer(modifier = Modifier.height(8.dp))
                        Row(horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                            listOf("#FF00E5FF", "#FFFF5722", "#FF76FF03", "#FFFFEB3B", "#FFFF4081").forEach { hex ->
                                val color = Color(android.graphics.Color.parseColor(hex))
                                Box(
                                    modifier = Modifier
                                        .size(32.dp)
                                        .clip(androidx.compose.foundation.shape.CircleShape)
                                        .background(color)
                                        .border(
                                            width = if (viewModel.skyMeasureColor.value == hex) 3.dp else 0.dp,
                                            color = MaterialTheme.colorScheme.onSurface,
                                            shape = androidx.compose.foundation.shape.CircleShape
                                        )
                                        .clickable { viewModel.setSkyMeasureColor(hex) }
                                )
                            }
                        }
                    }

                    // --- MAP / SURVEY / ARCHITECTURE UNITS ---
                    // Same unit-preference shape as Sky Measure above,
                    // repeated per tool rather than one shared setting --
                    // each of these tools shows its own distance figures
                    // (map measure tool, land survey, building architecture)
                    // and a surveyor working in feet might still want an
                    // architecture plan in meters, so they're independent.
                    SettingsSection(title = "MAP MEASURE UNIT", icon = Icons.Default.Straighten) {
                        SingleChoiceSegmentedButtonRow(modifier = Modifier.fillMaxWidth()) {
                            listOf("m" to "Meters", "ft" to "Feet", "mi" to "Miles", "km" to "Km").forEachIndexed { index, (value, label) ->
                                SegmentedButton(
                                    selected = viewModel.mapMeasureUnit.value == value,
                                    onClick = { viewModel.setMapMeasureUnit(value) },
                                    shape = SegmentedButtonDefaults.itemShape(index = index, count = 4)
                                ) { Text(label) }
                            }
                        }
                    }

                    SettingsSection(title = "SURVEY UNIT", icon = Icons.Default.Straighten) {
                        SingleChoiceSegmentedButtonRow(modifier = Modifier.fillMaxWidth()) {
                            listOf("m" to "Meters", "ft" to "Feet", "mi" to "Miles", "km" to "Km").forEachIndexed { index, (value, label) ->
                                SegmentedButton(
                                    selected = viewModel.surveyUnit.value == value,
                                    onClick = { viewModel.setSurveyUnit(value) },
                                    shape = SegmentedButtonDefaults.itemShape(index = index, count = 4)
                                ) { Text(label) }
                            }
                        }
                    }

                    SettingsSection(title = "ARCHITECTURE UNIT", icon = Icons.Default.Straighten) {
                        SingleChoiceSegmentedButtonRow(modifier = Modifier.fillMaxWidth()) {
                            listOf("m" to "Meters", "ft" to "Feet", "mi" to "Miles", "km" to "Km").forEachIndexed { index, (value, label) ->
                                SegmentedButton(
                                    selected = viewModel.architectureUnit.value == value,
                                    onClick = { viewModel.setArchitectureUnit(value) },
                                    shape = SegmentedButtonDefaults.itemShape(index = index, count = 4)
                                ) { Text(label) }
                            }
                        }
                    }

                    // --- SECTION 4c: COMMUNITY FEED ---
                    // Off by default; the viewer opts into specific platforms to
                    // see other app users' shared posts.
                    SettingsSection(title = "COMMUNITY FEED", icon = Icons.Default.Public) {
                        Text(
                            "See posts other Mistreal users have chosen to share, from these platforms only.",
                            style = MaterialTheme.typography.bodySmall,
                            color = Color.Gray
                        )
                        Spacer(modifier = Modifier.height(8.dp))
                        val communityFeedPlatforms by viewModel.communityFeedPlatforms
                        val allPlatforms = viewModel.availablePlatforms.collectAsStateWithLifecycle().value
                        FlowRow(
                            modifier = Modifier.fillMaxWidth(),
                            mainAxisSpacing = 8.dp,
                            crossAxisSpacing = 8.dp
                        ) {
                            allPlatforms.forEach { platform ->
                                val isSelected = platform.id in communityFeedPlatforms
                                FilterChip(
                                    selected = isSelected,
                                    onClick = { viewModel.toggleCommunityFeedPlatform(platform.id) },
                                    label = { Text(platform.name, fontSize = 11.sp) },
                                    leadingIcon = { Text(platform.icon, fontSize = 12.sp) }
                                )
                            }
                        }
                    }

                    // --- SECTION 4d: MISSION DELAY (GHOST MODE) ---
                    SettingsSection(title = "MISSION DELAY (GHOST MODE)", icon = Icons.Default.Timer) {
                        var showDelayPicker by remember { mutableStateOf(false) }
                        var customDelayInput by remember { mutableStateOf(customDelayValue) }
                        
                        OutlinedCard(modifier = Modifier.fillMaxWidth()) {
                            Column(modifier = Modifier.padding(16.dp)) {
                                Row(verticalAlignment = Alignment.CenterVertically) {
                                    Text(if (selectedDelay == "Custom") "${customDelayInput}m" else selectedDelay, modifier = Modifier.weight(1f))
                                    IconButton(onClick = { showDelayPicker = !showDelayPicker }) {
                                        Icon(if(showDelayPicker) Icons.Default.Close else Icons.Default.Timer, null)
                                    }
                                }
                                
                                if (showDelayPicker) {
                                    Spacer(modifier = Modifier.height(8.dp))
                                    Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                                        val onSetDelay: () -> Unit = {
                                            val mins = customDelayInput.toIntOrNull() ?: 15
                                            viewModel.saveSettings(userName, selectedPersona, selectedAudience, mins, aiCustomName = aiCustomName)
                                            selectedDelay = "Custom"
                                            customDelayValue = customDelayInput
                                            showDelayPicker = false
                                            focusManager.clearFocus()
                                        }
                                        OutlinedTextField(
                                            value = customDelayInput,
                                            onValueChange = { if(it.all { char -> char.isDigit() }) customDelayInput = it },
                                            label = { Text("Minutes") },
                                            modifier = Modifier.weight(1f),
                                            keyboardOptions = KeyboardOptions(keyboardType = androidx.compose.ui.text.input.KeyboardType.Number, imeAction = ImeAction.Done),
                                            keyboardActions = KeyboardActions(onDone = { onSetDelay() }),
                                            singleLine = true,
                                            shape = RoundedCornerShape(8.dp)
                                        )
                                        Button(
                                            onClick = onSetDelay,
                                            shape = RoundedCornerShape(8.dp)
                                        ) {
                                            Text("SET")
                                        }
                                    }
                                    
                                    Spacer(modifier = Modifier.height(8.dp))
                                    Row(horizontalArrangement = Arrangement.spacedBy(4.dp)) {
                                        listOf("None", "15m", "1h", "1d").forEach { preset ->
                                            FilterChip(
                                                selected = selectedDelay == preset,
                                                onClick = { 
                                                    selectedDelay = preset
                                                    val mins = calculateDelayMinutes(preset, "15", "m")
                                                    viewModel.saveSettings(userName, selectedPersona, selectedAudience, mins, aiCustomName = aiCustomName)
                                                    showDelayPicker = false
                                                },
                                                label = { Text(preset) }
                                            )
                                        }
                                    }
                                }
                            }
                        }
                    }

                    // --- SECTION 4e: VOICE & TRANSLATION ---
                    SettingsSection(title = "VOICE & TRANSLATION", icon = Icons.Default.RecordVoiceOver) {
                        var showVoicePicker by remember { mutableStateOf(false) }
                        val selectedVoiceName by viewModel.selectedVoiceName.collectAsStateWithLifecycle()
                        val availableVoices by viewModel.availableVoices.collectAsStateWithLifecycle()

                        OutlinedCard(onClick = { showVoicePicker = true }, modifier = Modifier.fillMaxWidth()) {
                            Row(modifier = Modifier.padding(16.dp), verticalAlignment = Alignment.CenterVertically) {
                                Column(modifier = Modifier.weight(1f)) {
                                    Text("AI Voice", style = MaterialTheme.typography.labelSmall)
                                    Text(selectedVoiceName ?: "System Default", style = MaterialTheme.typography.bodyMedium)
                                }
                                Icon(Icons.Default.RecordVoiceOver, null)
                            }
                        }

                        if (showVoicePicker) {
                            AlertDialog(
                                onDismissRequest = { showVoicePicker = false },
                                title = { Text("Select AI Voice") },
                                text = {
                                    Box(modifier = Modifier.heightIn(max = 300.dp)) {
                                        LazyColumn {
                                            if (availableVoices.isEmpty()) {
                                                item { Text("No tactical voices found.", color = Color.Gray, modifier = Modifier.padding(16.dp)) }
                                            }
                                            items(availableVoices) { voice ->
                                                ListItem(
                                                    headlineContent = { Text(voice.name) },
                                                    supportingContent = { Text(voice.locale.displayName) },
                                                    modifier = Modifier.clickable { 
                                                        viewModel.setSelectedVoice(voice)
                                                        showVoicePicker = false
                                                    },
                                                    trailingContent = {
                                                        if (voice.name == selectedVoiceName) {
                                                            Icon(Icons.Default.Check, null, tint = MaterialTheme.colorScheme.primary)
                                                        }
                                                    }
                                                )
                                            }
                                        }
                                    }
                                },
                                confirmButton = { TextButton(onClick = { showVoicePicker = false }) { Text("Close") } }
                            )
                        }

                        Spacer(modifier = Modifier.height(8.dp))

                        // Voice Changer — same persisted preset applies to both the
                        // human's own voice notes and the AI's spoken-reply voice
                        // notes (ChatViewModel.selectedVoicePreset reads this same
                        // PreferenceManager-backed value).
                        var showVoiceFxPicker by remember { mutableStateOf(false) }
                        val voiceFxPreset by viewModel.voiceFxPreset.collectAsStateWithLifecycle()
                        val voiceFxCustomPitch by viewModel.voiceFxCustomPitch.collectAsStateWithLifecycle()

                        OutlinedCard(onClick = { showVoiceFxPicker = true }, modifier = Modifier.fillMaxWidth()) {
                            Row(modifier = Modifier.padding(16.dp), verticalAlignment = Alignment.CenterVertically) {
                                Column(modifier = Modifier.weight(1f)) {
                                    Text("Voice Changer", style = MaterialTheme.typography.labelSmall)
                                    Text("${voiceFxPreset.emoji} ${voiceFxPreset.displayName}", style = MaterialTheme.typography.bodyMedium)
                                }
                                Icon(Icons.Default.GraphicEq, null)
                            }
                        }

                        if (showVoiceFxPicker) {
                            AlertDialog(
                                onDismissRequest = { showVoiceFxPicker = false },
                                title = { Text("Voice Changer") },
                                text = {
                                    Column {
                                        Text(
                                            "Applied to your own voice notes and to the AI's spoken replies — stays set until you change it here.",
                                            style = MaterialTheme.typography.bodySmall,
                                            color = Color.Gray
                                        )
                                        Spacer(modifier = Modifier.height(8.dp))
                                        com.example.mistreal_mini.util.VoicePreset.entries.forEach { preset ->
                                            ListItem(
                                                headlineContent = { Text("${preset.emoji}  ${preset.displayName}") },
                                                modifier = Modifier.clickable { viewModel.setVoiceFxPreset(preset) },
                                                trailingContent = {
                                                    if (preset == voiceFxPreset) {
                                                        Icon(Icons.Default.Check, null, tint = MaterialTheme.colorScheme.primary)
                                                    }
                                                }
                                            )
                                        }
                                        if (voiceFxPreset == com.example.mistreal_mini.util.VoicePreset.CUSTOM) {
                                            Spacer(modifier = Modifier.height(8.dp))
                                            Text("Custom pitch: ${String.format("%.2f", voiceFxCustomPitch)}x", style = MaterialTheme.typography.labelSmall)
                                            Slider(
                                                value = voiceFxCustomPitch,
                                                onValueChange = { viewModel.setVoiceFxCustomPitch(it) },
                                                valueRange = 0.5f..2.0f
                                            )
                                        }
                                    }
                                },
                                confirmButton = { TextButton(onClick = { showVoiceFxPicker = false }) { Text("Close") } }
                            )
                        }

                        Spacer(modifier = Modifier.height(8.dp))

                        OutlinedCard(modifier = Modifier.fillMaxWidth()) {
                            Row(
                                modifier = Modifier.padding(16.dp).fillMaxWidth(),
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                Column(modifier = Modifier.weight(1f)) {
                                    Text("Speak Out", style = MaterialTheme.typography.labelSmall)
                                    Text(
                                        "AI replies are read aloud as conversational voice notes, not raw text.",
                                        style = MaterialTheme.typography.bodySmall,
                                        color = Color.Gray
                                    )
                                }
                                Switch(
                                    checked = ttsEnabled,
                                    onCheckedChange = {
                                        sfx?.playToggle()
                                        ttsEnabled = it
                                        viewModel.setTtsEnabled(it)
                                    }
                                )
                            }
                        }

                        Spacer(modifier = Modifier.height(8.dp))

                        OutlinedCard(modifier = Modifier.fillMaxWidth()) {
                            Row(
                                modifier = Modifier.padding(16.dp).fillMaxWidth(),
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                Column(modifier = Modifier.weight(1f)) {
                                    Text("Error Notifications", style = MaterialTheme.typography.labelSmall)
                                    Text(
                                        "Shows the exact error when an API call fails, so it can be copied and shared for debugging.",
                                        style = MaterialTheme.typography.bodySmall,
                                        color = Color.Gray
                                    )
                                }
                                Switch(
                                    checked = errorNotificationsEnabled,
                                    onCheckedChange = {
                                        sfx?.playToggle()
                                        errorNotificationsEnabled = it
                                        viewModel.setErrorNotificationsEnabled(it)
                                    }
                                )
                            }
                        }

                        Spacer(modifier = Modifier.height(8.dp))

                        OutlinedCard(modifier = Modifier.fillMaxWidth()) {
                            Row(
                                modifier = Modifier.padding(16.dp).fillMaxWidth(),
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                Column(modifier = Modifier.weight(1f)) {
                                    Text("Call Ringtone", style = MaterialTheme.typography.labelSmall)
                                    Text(
                                        "Plays a ringtone for incoming calls and a ring-back tone while one of yours is ringing.",
                                        style = MaterialTheme.typography.bodySmall,
                                        color = Color.Gray
                                    )
                                }
                                Switch(
                                    checked = callRingtoneEnabled,
                                    onCheckedChange = {
                                        sfx?.playToggle()
                                        callRingtoneEnabled = it
                                        viewModel.setCallRingtoneEnabled(it)
                                    }
                                )
                            }
                        }

                        Spacer(modifier = Modifier.height(8.dp))

                        OutlinedCard(modifier = Modifier.fillMaxWidth()) {
                            Row(
                                modifier = Modifier.padding(16.dp).fillMaxWidth(),
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                Column(modifier = Modifier.weight(1f)) {
                                    Text("Voice Note Auto-Send", style = MaterialTheme.typography.labelSmall)
                                    Text(
                                        "Sends a voice note immediately on release, skipping the play/trim/send preview step.",
                                        style = MaterialTheme.typography.bodySmall,
                                        color = Color.Gray
                                    )
                                }
                                Switch(
                                    checked = voiceAutoSendOnRelease,
                                    onCheckedChange = {
                                        sfx?.playToggle()
                                        voiceAutoSendOnRelease = it
                                        viewModel.setVoiceAutoSendOnRelease(it)
                                    }
                                )
                            }
                        }

                        Spacer(modifier = Modifier.height(8.dp))

                        OutlinedCard(modifier = Modifier.fillMaxWidth()) {
                            Row(
                                modifier = Modifier.padding(16.dp).fillMaxWidth(),
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                Column(modifier = Modifier.weight(1f)) {
                                    Text("Voice Note Autoplay", style = MaterialTheme.typography.labelSmall)
                                    Text(
                                        "AI voice-note replies play automatically. Turn off to only play on tap.",
                                        style = MaterialTheme.typography.bodySmall,
                                        color = Color.Gray
                                    )
                                }
                                Switch(
                                    checked = viewModel.voiceNoteAutoplay.value,
                                    onCheckedChange = { sfx?.playToggle(); viewModel.setVoiceNoteAutoplay(it) }
                                )
                            }
                        }
                    }

                    // --- SECTION 4f: COMMAND DECK ---
                    SettingsSection(title = "COMMAND DECK", icon = Icons.Default.Language) {
                        Button(
                            onClick = { 
                                val url = "https://mistreal-backend.onrender.com"
                                try {
                                    val customTabsIntent = androidx.browser.customtabs.CustomTabsIntent.Builder().build()
                                    customTabsIntent.launchUrl(context, android.net.Uri.parse(url))
                                } catch (e: Exception) {
                                    val intent = android.content.Intent(android.content.Intent.ACTION_VIEW, android.net.Uri.parse(url))
                                    context.startActivity(intent)
                                }
                            },
                            modifier = Modifier.fillMaxWidth().height(48.dp),
                            shape = RoundedCornerShape(8.dp),
                            colors = ButtonDefaults.buttonColors(containerColor = MaterialTheme.colorScheme.tertiary)
                        ) {
                            Icon(Icons.Default.Language, null)
                            Spacer(modifier = Modifier.width(8.dp))
                            Text("EXTERNAL MISSION CONTROL", fontWeight = FontWeight.Bold)
                        }
                    }

                    Spacer(modifier = Modifier.height(24.dp))
                    ByokSettingsSection(viewModel)

                    Spacer(modifier = Modifier.height(24.dp))
                    ByokVideoSettingsSection(viewModel)

                    Spacer(modifier = Modifier.height(24.dp))
                    ByokVoiceSettingsSection(viewModel)

                    Spacer(modifier = Modifier.height(24.dp))
                    MediaGenProviderSection(viewModel, "image_gen", "IMAGE GENERATION PROVIDER", "Our Recommended (Imagen)")

                    Spacer(modifier = Modifier.height(24.dp))
                    MediaGenProviderSection(viewModel, "video_gen", "VIDEO GENERATION PROVIDER", "Our Recommended (Veo)")

                    Spacer(modifier = Modifier.height(24.dp))
                    MediaGenProviderSection(viewModel, "video_avatar", "LIVE AVATAR PROVIDER", "Mistreal Pro (HeyGen)")

                    Spacer(modifier = Modifier.height(24.dp))
                    CloudStorageSettingsSection()

                    Spacer(modifier = Modifier.height(24.dp))
                    MarketAlertsSection(viewModel)

                    Spacer(modifier = Modifier.height(24.dp))
                    BankChannelsSection(viewModel)

                    Spacer(modifier = Modifier.height(24.dp))
                    VerifiedFacesSection(viewModel)

                    // Secure Changes Footer
                    Button(
                        onClick = {
                            viewModel.saveSettings(
                                userName,
                                selectedPersona,
                                selectedAudience,
                                calculateDelayMinutes(selectedDelay, customDelayValue, customDelayUnit),
                                viewModel.guardianEnabled.value,
                                aiCustomName = aiCustomName,
                                aiAutoSendEnabled = viewModel.aiAutoSendEnabled.value
                            )
                        },
                        enabled = !isSaving && userName.length >= 3,
                        modifier = Modifier.fillMaxWidth().height(56.dp),
                        shape = RoundedCornerShape(12.dp)
                    ) {
                        if (isSaving) CircularProgressIndicator(modifier = Modifier.size(24.dp), color = Color.White)
                        else Text("SECURE MISSION SETTINGS", fontWeight = FontWeight.Black)
                    }
                }
            }
            }
        }
    }
}

@Composable
fun ThemeCard(
    title: String,
    icon: androidx.compose.ui.graphics.vector.ImageVector,
    isSelected: Boolean,
    onClick: () -> Unit,
    modifier: Modifier = Modifier
) {
    OutlinedCard(
        onClick = onClick,
        modifier = modifier,
        border = androidx.compose.foundation.BorderStroke(
            width = 1.dp,
            color = if (isSelected) MaterialTheme.colorScheme.primary else Color.Gray.copy(alpha = 0.2f)
        ),
        colors = CardDefaults.cardColors(
            containerColor = if (isSelected) MaterialTheme.colorScheme.primary.copy(alpha = 0.1f) else Color.Transparent
        )
    ) {
        Column(
            modifier = Modifier.padding(12.dp),
            horizontalAlignment = Alignment.CenterHorizontally,
            verticalArrangement = Arrangement.Center
        ) {
            Icon(icon, null, tint = if (isSelected) MaterialTheme.colorScheme.primary else Color.Gray)
            Text(title, style = MaterialTheme.typography.labelSmall, fontWeight = FontWeight.Bold, color = if (isSelected) MaterialTheme.colorScheme.primary else Color.Gray)
        }
    }
}

// One section open at a time, shared across every SettingsSection call in this
// screen — including the ones inside ByokSettingsSection.kt/MediaGenProviderSection,
// since they call this same composable. A CompositionLocal avoids threading an
// expand-state parameter through four separate wrapper functions just for this.
val LocalSettingsAccordionState = compositionLocalOf { mutableStateOf<String?>(null) }

@Composable
fun SettingsSection(title: String, icon: androidx.compose.ui.graphics.vector.ImageVector, content: @Composable ColumnScope.() -> Unit) {
    val expandedState = LocalSettingsAccordionState.current
    val isExpanded = expandedState.value == title

    Column(modifier = Modifier.fillMaxWidth()) {
        Row(
            verticalAlignment = Alignment.CenterVertically,
            modifier = Modifier.fillMaxWidth().clickable {
                expandedState.value = if (isExpanded) null else title
            }
        ) {
            Icon(icon, null, tint = MaterialTheme.colorScheme.primary, modifier = Modifier.size(20.dp))
            Spacer(modifier = Modifier.width(12.dp))
            Text(
                title,
                style = MaterialTheme.typography.labelMedium,
                fontWeight = FontWeight.Black,
                color = MaterialTheme.colorScheme.primary,
                modifier = Modifier.weight(1f)
            )
            Icon(
                imageVector = if (isExpanded) Icons.Default.ExpandLess else Icons.Default.ExpandMore,
                contentDescription = if (isExpanded) "Collapse" else "Expand",
                tint = Color.Gray
            )
        }
        androidx.compose.animation.AnimatedVisibility(
            visible = isExpanded,
            enter = androidx.compose.animation.expandVertically() + androidx.compose.animation.fadeIn(),
            exit = androidx.compose.animation.shrinkVertically() + androidx.compose.animation.fadeOut()
        ) {
            Column {
                Spacer(modifier = Modifier.height(16.dp))
                content()
            }
        }
    }
}

@Composable
fun TimelineSlider(label: String, valueDays: Float, range: ClosedFloatingPointRange<Float>, onValueChange: (Float) -> Unit, onValueChangeFinished: () -> Unit) {
    Column {
        Row(modifier = Modifier.fillMaxWidth()) {
            Text(label, style = MaterialTheme.typography.bodySmall, fontWeight = FontWeight.SemiBold, modifier = Modifier.weight(1f))
            Text("${valueDays.toInt()} day${if (valueDays.toInt() == 1) "" else "s"}", style = MaterialTheme.typography.bodySmall, fontWeight = FontWeight.Bold, color = MaterialTheme.colorScheme.primary)
        }
        Slider(
            value = valueDays,
            onValueChange = onValueChange,
            onValueChangeFinished = onValueChangeFinished,
            valueRange = range,
            steps = (range.endInclusive - range.start).toInt() - 1
        )
    }
}

@Composable
fun ProtocolSwitch(title: String, desc: String, checked: Boolean, onCheckedChange: (Boolean) -> Unit, isSub: Boolean = false) {
    val sfx = LocalSfxHapticPlayer.current
    Row(verticalAlignment = Alignment.CenterVertically, modifier = Modifier.fillMaxWidth()) {
        Column(modifier = Modifier.weight(1f)) {
            Text(title, style = if(isSub) MaterialTheme.typography.bodySmall else MaterialTheme.typography.bodyMedium, fontWeight = FontWeight.SemiBold)
            Text(desc, style = MaterialTheme.typography.labelSmall, color = Color.Gray)
        }
        Switch(
            checked = checked,
            onCheckedChange = { sfx?.playToggle(); onCheckedChange(it) },
            modifier = if(isSub) Modifier.scale(0.7f) else Modifier
        )
    }
}

private fun calculateDelayMinutes(selectedDelay: String, customValue: String, customUnit: String): Int {
    return when(selectedDelay) {
        "None" -> 0
        "15m" -> 15
        "1h" -> 60
        "1d" -> 1440
        "Custom" -> {
            val value = customValue.toIntOrNull() ?: 15
            when(customUnit) {
                "s" -> 0
                "m" -> value
                "h" -> value * 60
                else -> value
            }
        }
        else -> 15
    }
}

