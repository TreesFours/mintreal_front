package com.example.mistreal_mini.ui.settings

import androidx.compose.foundation.layout.*
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.CheckCircle
import androidx.compose.material.icons.filled.Delete
import androidx.compose.material.icons.filled.Key
import androidx.compose.material.icons.filled.Mic
import androidx.compose.material.icons.filled.Stop
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.input.PasswordVisualTransformation
import androidx.compose.ui.unit.dp

private val PROVIDER_OPTIONS = listOf(
    "openai" to "OpenAI",
    "anthropic" to "Anthropic",
    "gemini" to "Google Gemini (own key)",
    "openai_compatible" to "Custom (OpenAI-compatible)"
)

/**
 * Bring-your-own-key AI provider configuration. The key is write-only: once
 * saved, only a "configured" status (provider/model) is ever shown back —
 * never the key value itself.
 */
@Composable
fun ByokSettingsSection(viewModel: SettingsViewModel) {
    val status by viewModel.byokStatus.collectAsState()
    val isSaving by viewModel.isSavingByok.collectAsState()

    var providerType by remember { mutableStateOf(PROVIDER_OPTIONS[0].first) }
    var apiKey by remember { mutableStateOf("") }
    var baseUrl by remember { mutableStateOf("") }
    var modelName by remember { mutableStateOf("") }
    var providerMenuExpanded by remember { mutableStateOf(false) }

    val canSaveKey = !isSaving && apiKey.length >= 10
    // Shared by the SAVE KEY button and the model-name field's keyboard Done action.
    val onSaveKey: () -> Unit = {
        viewModel.saveByokKey(providerType, apiKey, baseUrl.ifBlank { null }, modelName.ifBlank { null })
        apiKey = "" // never keep the raw key in on-screen state after submit
    }

    SettingsSection(title = "AI PROVIDER (BRING YOUR OWN KEY)", icon = Icons.Default.Key) {
        if (status?.configured == true) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically
            ) {
                Icon(Icons.Default.CheckCircle, null, tint = Color.Green, modifier = Modifier.size(18.dp))
                Spacer(modifier = Modifier.width(8.dp))
                Column(modifier = Modifier.weight(1f)) {
                    Text(
                        "Configured: ${PROVIDER_OPTIONS.find { it.first == status?.providerType }?.second ?: status?.providerType}",
                        fontWeight = FontWeight.SemiBold
                    )
                    if (!status?.modelName.isNullOrBlank()) {
                        Text(status?.modelName ?: "", style = MaterialTheme.typography.labelSmall, color = Color.Gray)
                    }
                }
                TextButton(onClick = { viewModel.clearByokKey() }, enabled = !isSaving) {
                    Text("REMOVE", color = Color.Red)
                }
            }
        } else {
            Text("Not configured — your chats use the app's built-in models.", style = MaterialTheme.typography.labelSmall, color = Color.Gray)
        }

        Spacer(modifier = Modifier.height(12.dp))

        Box {
            OutlinedButton(onClick = { providerMenuExpanded = true }, modifier = Modifier.fillMaxWidth()) {
                Text(PROVIDER_OPTIONS.find { it.first == providerType }?.second ?: providerType)
            }
            DropdownMenu(expanded = providerMenuExpanded, onDismissRequest = { providerMenuExpanded = false }) {
                PROVIDER_OPTIONS.forEach { (id, label) ->
                    DropdownMenuItem(text = { Text(label) }, onClick = {
                        providerType = id
                        providerMenuExpanded = false
                    })
                }
            }
        }

        Spacer(modifier = Modifier.height(8.dp))

        OutlinedTextField(
            value = apiKey,
            onValueChange = { apiKey = it },
            label = { Text("API Key") },
            visualTransformation = PasswordVisualTransformation(),
            modifier = Modifier.fillMaxWidth(),
            singleLine = true,
            keyboardOptions = KeyboardOptions(imeAction = ImeAction.Next)
        )

        Spacer(modifier = Modifier.height(8.dp))

        if (providerType == "openai_compatible") {
            OutlinedTextField(
                value = baseUrl,
                onValueChange = { baseUrl = it },
                label = { Text("Base URL (e.g. https://api.groq.com/openai/v1)") },
                modifier = Modifier.fillMaxWidth(),
                singleLine = true,
                keyboardOptions = KeyboardOptions(imeAction = ImeAction.Next)
            )
            Spacer(modifier = Modifier.height(8.dp))
        }

        OutlinedTextField(
            value = modelName,
            onValueChange = { modelName = it },
            label = { Text("Model name (optional)") },
            modifier = Modifier.fillMaxWidth(),
            singleLine = true,
            keyboardOptions = KeyboardOptions(imeAction = ImeAction.Done),
            keyboardActions = KeyboardActions(onDone = { if (canSaveKey) onSaveKey() })
        )

        Spacer(modifier = Modifier.height(12.dp))

        Button(
            onClick = onSaveKey,
            enabled = canSaveKey,
            modifier = Modifier.fillMaxWidth(),
            shape = RoundedCornerShape(8.dp)
        ) {
            if (isSaving) CircularProgressIndicator(modifier = Modifier.size(18.dp), color = Color.White)
            else Text("SAVE KEY")
        }

        Spacer(modifier = Modifier.height(16.dp))

        ProtocolSwitch(
            "Let AI auto-send its own drafted social replies",
            "Only applies to confident drafts in a connected DM chat. Off by default.",
            viewModel.aiAutoSendEnabled.value,
            { viewModel.setAiAutoSendEnabled(it) }
        )
    }
}

private val VIDEO_PROVIDER_OPTIONS = listOf(
    "runway" to "Runway",
    "custom" to "Custom (your own endpoint)"
)

/**
 * Separate BYOK slot for video EDITING (background/subject change on an
 * existing recorded video) — distinct from the text provider above. Gemini/
 * Veo don't offer this capability, so it only works once a provider is
 * configured here; the AI Edit button on a video attachment explains this
 * inline too.
 */
@Composable
fun ByokVideoSettingsSection(viewModel: SettingsViewModel) {
    val status by viewModel.byokVideoStatus.collectAsState()
    val isSaving by viewModel.isSavingByokVideo.collectAsState()

    var providerType by remember { mutableStateOf(VIDEO_PROVIDER_OPTIONS[0].first) }
    var apiKey by remember { mutableStateOf("") }
    var baseUrl by remember { mutableStateOf("") }
    var modelName by remember { mutableStateOf("") }
    var providerMenuExpanded by remember { mutableStateOf(false) }

    val canSaveVideoKey = !isSaving && apiKey.length >= 10 && baseUrl.isNotBlank()
    // Shared by the SAVE VIDEO PROVIDER button and the model-name field's keyboard Done action.
    val onSaveVideoKey: () -> Unit = {
        viewModel.saveByokVideoKey(providerType, apiKey, baseUrl.ifBlank { null }, modelName.ifBlank { null })
        apiKey = ""
    }

    SettingsSection(title = "VIDEO EDITING PROVIDER (BRING YOUR OWN KEY)", icon = Icons.Default.Key) {
        Text(
            "Gemini/Veo can generate new video, but can't edit an existing recorded video's background/subject — that needs a dedicated video-editing provider here (e.g. Runway).",
            style = MaterialTheme.typography.labelSmall,
            color = Color.Gray
        )
        Spacer(modifier = Modifier.height(8.dp))

        if (status?.configured == true) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically
            ) {
                Icon(Icons.Default.CheckCircle, null, tint = Color.Green, modifier = Modifier.size(18.dp))
                Spacer(modifier = Modifier.width(8.dp))
                Column(modifier = Modifier.weight(1f)) {
                    Text(
                        "Configured: ${VIDEO_PROVIDER_OPTIONS.find { it.first == status?.providerType }?.second ?: status?.providerType}",
                        fontWeight = FontWeight.SemiBold
                    )
                    if (!status?.modelName.isNullOrBlank()) {
                        Text(status?.modelName ?: "", style = MaterialTheme.typography.labelSmall, color = Color.Gray)
                    }
                }
                TextButton(onClick = { viewModel.clearByokVideoKey() }, enabled = !isSaving) {
                    Text("REMOVE", color = Color.Red)
                }
            }
        } else {
            Text("Not configured — AI video editing is unavailable until you add a provider.", style = MaterialTheme.typography.labelSmall, color = Color.Gray)
        }

        Spacer(modifier = Modifier.height(12.dp))

        Box {
            OutlinedButton(onClick = { providerMenuExpanded = true }, modifier = Modifier.fillMaxWidth()) {
                Text(VIDEO_PROVIDER_OPTIONS.find { it.first == providerType }?.second ?: providerType)
            }
            DropdownMenu(expanded = providerMenuExpanded, onDismissRequest = { providerMenuExpanded = false }) {
                VIDEO_PROVIDER_OPTIONS.forEach { (id, label) ->
                    DropdownMenuItem(text = { Text(label) }, onClick = {
                        providerType = id
                        providerMenuExpanded = false
                    })
                }
            }
        }

        Spacer(modifier = Modifier.height(8.dp))

        OutlinedTextField(
            value = apiKey,
            onValueChange = { apiKey = it },
            label = { Text("API Key") },
            visualTransformation = PasswordVisualTransformation(),
            modifier = Modifier.fillMaxWidth(),
            singleLine = true,
            keyboardOptions = KeyboardOptions(imeAction = ImeAction.Next)
        )

        Spacer(modifier = Modifier.height(8.dp))

        OutlinedTextField(
            value = baseUrl,
            onValueChange = { baseUrl = it },
            label = { Text("Endpoint URL") },
            modifier = Modifier.fillMaxWidth(),
            singleLine = true,
            keyboardOptions = KeyboardOptions(imeAction = ImeAction.Next)
        )

        Spacer(modifier = Modifier.height(8.dp))

        OutlinedTextField(
            value = modelName,
            onValueChange = { modelName = it },
            label = { Text("Model name (optional)") },
            modifier = Modifier.fillMaxWidth(),
            singleLine = true,
            keyboardOptions = KeyboardOptions(imeAction = ImeAction.Done),
            keyboardActions = KeyboardActions(onDone = { if (canSaveVideoKey) onSaveVideoKey() })
        )

        Spacer(modifier = Modifier.height(12.dp))

        Button(
            onClick = onSaveVideoKey,
            enabled = canSaveVideoKey,
            modifier = Modifier.fillMaxWidth(),
            shape = RoundedCornerShape(8.dp)
        ) {
            if (isSaving) CircularProgressIndicator(modifier = Modifier.size(18.dp), color = Color.White)
            else Text("SAVE VIDEO PROVIDER")
        }
    }
}

private val VOICE_PROVIDER_OPTIONS = listOf(
    "elevenlabs" to "ElevenLabs",
    "custom" to "Custom (your own endpoint)"
)

/**
 * Separate BYOK slot for voice CLONING — once a provider key is saved,
 * record one sample and the AI's spoken replies/voice notes can use that
 * cloned voice instead of the built-in TTS voice or a pitch-shift preset
 * (see ChatViewModel's TTS branch). ElevenLabs' endpoint shapes here are
 * from general knowledge of their stable public API, not verified against
 * their live docs this session the way Zernio's were — worth a real test
 * call once a real key is available.
 */
@Composable
fun ByokVoiceSettingsSection(viewModel: SettingsViewModel) {
    val status by viewModel.byokVoiceStatus.collectAsState()
    val isSaving by viewModel.isSavingByokVoice.collectAsState()
    val isRecording by viewModel.isRecordingVoiceSample.collectAsState()
    val hasRecordedSample by viewModel.hasRecordedVoiceSample.collectAsState()
    val isCreatingClone by viewModel.isCreatingVoiceClone.collectAsState()

    var providerType by remember { mutableStateOf(VOICE_PROVIDER_OPTIONS[0].first) }
    var apiKey by remember { mutableStateOf("") }
    var baseUrl by remember { mutableStateOf("") }
    var modelName by remember { mutableStateOf("") }
    var providerMenuExpanded by remember { mutableStateOf(false) }
    var cloneName by remember { mutableStateOf("My Voice") }

    // Base URL only matters for "custom" — ElevenLabs' own endpoint is a
    // sensible server-side default, unlike the video slot which has no
    // single standard provider to default to.
    val canSaveKey = !isSaving && apiKey.length >= 10 && (providerType != "custom" || baseUrl.isNotBlank())
    val onSaveKey: () -> Unit = {
        viewModel.saveByokVoiceKey(providerType, apiKey, baseUrl.ifBlank { null }, modelName.ifBlank { null })
        apiKey = ""
    }

    SettingsSection(title = "VOICE CLONING (BRING YOUR OWN KEY)", icon = Icons.Default.Key) {
        Text(
            "Record a sample once a key is saved, and AI replies/voice notes can speak in that cloned voice instead of the built-in voice presets.",
            style = MaterialTheme.typography.labelSmall,
            color = Color.Gray
        )
        Spacer(modifier = Modifier.height(8.dp))

        if (status?.configured == true) {
            Row(modifier = Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
                Icon(Icons.Default.CheckCircle, null, tint = Color.Green, modifier = Modifier.size(18.dp))
                Spacer(modifier = Modifier.width(8.dp))
                Column(modifier = Modifier.weight(1f)) {
                    Text(
                        "Configured: ${VOICE_PROVIDER_OPTIONS.find { it.first == status?.providerType }?.second ?: status?.providerType}",
                        fontWeight = FontWeight.SemiBold
                    )
                    Text(
                        if (status?.hasVoiceClone == true) "Voice clone ready." else "No voice clone yet — record a sample below.",
                        style = MaterialTheme.typography.labelSmall,
                        color = if (status?.hasVoiceClone == true) Color.Green else Color.Gray
                    )
                }
                TextButton(onClick = { viewModel.clearByokVoiceKey() }, enabled = !isSaving) {
                    Text("REMOVE", color = Color.Red)
                }
            }

            Spacer(modifier = Modifier.height(12.dp))

            // Recording flow only makes sense once a key is actually saved —
            // there's nowhere to upload the sample to otherwise.
            if (!hasRecordedSample) {
                Button(
                    onClick = { if (isRecording) viewModel.stopVoiceSampleRecording() else viewModel.startVoiceSampleRecording() },
                    modifier = Modifier.fillMaxWidth(),
                    colors = ButtonDefaults.buttonColors(containerColor = if (isRecording) Color.Red else MaterialTheme.colorScheme.primary)
                ) {
                    Icon(if (isRecording) Icons.Default.Stop else Icons.Default.Mic, null, modifier = Modifier.size(16.dp))
                    Spacer(modifier = Modifier.width(8.dp))
                    Text(if (isRecording) "Stop Recording" else "Record a Sample (30s+ recommended)")
                }
            } else {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Icon(Icons.Default.CheckCircle, null, tint = Color.Green, modifier = Modifier.size(16.dp))
                    Spacer(modifier = Modifier.width(6.dp))
                    Text("Sample recorded", style = MaterialTheme.typography.labelSmall)
                    Spacer(modifier = Modifier.weight(1f))
                    TextButton(onClick = { viewModel.discardVoiceSample() }, enabled = !isCreatingClone) { Text("Discard") }
                }
                Spacer(modifier = Modifier.height(8.dp))
                OutlinedTextField(
                    value = cloneName,
                    onValueChange = { cloneName = it },
                    label = { Text("Voice name") },
                    modifier = Modifier.fillMaxWidth(),
                    singleLine = true,
                    enabled = !isCreatingClone
                )
                Spacer(modifier = Modifier.height(8.dp))
                Button(
                    onClick = { viewModel.createVoiceClone(cloneName.ifBlank { "My Voice" }) },
                    modifier = Modifier.fillMaxWidth(),
                    enabled = !isCreatingClone,
                    shape = RoundedCornerShape(8.dp)
                ) {
                    if (isCreatingClone) CircularProgressIndicator(modifier = Modifier.size(18.dp), color = Color.White)
                    else Text(if (status?.hasVoiceClone == true) "REPLACE VOICE CLONE" else "CREATE VOICE CLONE")
                }
            }
        } else {
            Text("Not configured — save a provider key below first.", style = MaterialTheme.typography.labelSmall, color = Color.Gray)

            Spacer(modifier = Modifier.height(12.dp))

            Box {
                OutlinedButton(onClick = { providerMenuExpanded = true }, modifier = Modifier.fillMaxWidth()) {
                    Text(VOICE_PROVIDER_OPTIONS.find { it.first == providerType }?.second ?: providerType)
                }
                DropdownMenu(expanded = providerMenuExpanded, onDismissRequest = { providerMenuExpanded = false }) {
                    VOICE_PROVIDER_OPTIONS.forEach { (id, label) ->
                        DropdownMenuItem(text = { Text(label) }, onClick = {
                            providerType = id
                            providerMenuExpanded = false
                        })
                    }
                }
            }

            Spacer(modifier = Modifier.height(8.dp))

            OutlinedTextField(
                value = apiKey,
                onValueChange = { apiKey = it },
                label = { Text("API Key") },
                visualTransformation = PasswordVisualTransformation(),
                modifier = Modifier.fillMaxWidth(),
                singleLine = true,
                keyboardOptions = KeyboardOptions(imeAction = ImeAction.Next)
            )

            Spacer(modifier = Modifier.height(8.dp))

            if (providerType == "custom") {
                OutlinedTextField(
                    value = baseUrl,
                    onValueChange = { baseUrl = it },
                    label = { Text("Endpoint URL") },
                    modifier = Modifier.fillMaxWidth(),
                    singleLine = true,
                    keyboardOptions = KeyboardOptions(imeAction = ImeAction.Next)
                )
                Spacer(modifier = Modifier.height(8.dp))
            }

            OutlinedTextField(
                value = modelName,
                onValueChange = { modelName = it },
                label = { Text("Model name (optional)") },
                modifier = Modifier.fillMaxWidth(),
                singleLine = true,
                keyboardOptions = KeyboardOptions(imeAction = ImeAction.Done),
                keyboardActions = KeyboardActions(onDone = { if (canSaveKey) onSaveKey() })
            )

            Spacer(modifier = Modifier.height(12.dp))

            Button(
                onClick = onSaveKey,
                enabled = canSaveKey,
                modifier = Modifier.fillMaxWidth(),
                shape = RoundedCornerShape(8.dp)
            ) {
                if (isSaving) CircularProgressIndicator(modifier = Modifier.size(18.dp), color = Color.White)
                else Text("SAVE VOICE PROVIDER")
            }
        }
    }
}

/**
 * Image/video GENERATION provider picker — unlike the single-slot BYOK
 * sections above, a user can save SEVERAL providers per capability and pick
 * which is active ("Our Recommended" = Imagen/Veo, or any saved one), rather
 * than one overwritable slot. This closes the gap where generation had no
 * BYOK story at all before.
 */
@Composable
fun MediaGenProviderSection(viewModel: SettingsViewModel, capability: String, title: String, recommendedLabel: String) {
    val response by (when (capability) {
        "image_gen" -> viewModel.imageGenConfigs
        "video_gen" -> viewModel.videoGenConfigs
        else -> viewModel.videoAvatarConfigs
    }).collectAsState()
    val isSaving by viewModel.isSavingMediaProvider.collectAsState()

    var isAdding by remember { mutableStateOf(false) }
    var label by remember { mutableStateOf("") }
    var providerType by remember { mutableStateOf("") }
    var apiKey by remember { mutableStateOf("") }
    var baseUrl by remember { mutableStateOf("") }
    var modelName by remember { mutableStateOf("") }
    var selectMenuExpanded by remember { mutableStateOf(false) }

    val configs = response?.configs ?: emptyList()
    val activeId = response?.activeConfigId
    val activeLabel = if (activeId == null) recommendedLabel else configs.find { it.id == activeId }?.label ?: recommendedLabel

    val canAddConfig = !isSaving && label.isNotBlank() && providerType.isNotBlank() && apiKey.length >= 10 && baseUrl.isNotBlank()
    // Shared by the SAVE button and the model-name field's keyboard Done action.
    val onAddConfig: () -> Unit = {
        viewModel.addMediaProviderConfig(capability, label, providerType, apiKey, baseUrl, modelName.ifBlank { null })
        label = ""; providerType = ""; apiKey = ""; baseUrl = ""; modelName = ""
        isAdding = false
    }

    SettingsSection(title = title, icon = Icons.Default.Key) {
        Box {
            OutlinedButton(onClick = { selectMenuExpanded = true }, modifier = Modifier.fillMaxWidth()) {
                Text(activeLabel)
            }
            DropdownMenu(expanded = selectMenuExpanded, onDismissRequest = { selectMenuExpanded = false }) {
                DropdownMenuItem(
                    text = { Text(recommendedLabel) },
                    onClick = { viewModel.activateMediaProviderConfig(capability, null); selectMenuExpanded = false }
                )
                configs.forEach { config ->
                    DropdownMenuItem(
                        text = { Text(config.label) },
                        onClick = { viewModel.activateMediaProviderConfig(capability, config.id); selectMenuExpanded = false },
                        trailingIcon = {
                            IconButton(onClick = { viewModel.deleteMediaProviderConfig(capability, config.id) }, modifier = Modifier.size(20.dp)) {
                                Icon(Icons.Default.Delete, "Remove", tint = Color.Red, modifier = Modifier.size(16.dp))
                            }
                        }
                    )
                }
            }
        }

        Spacer(modifier = Modifier.height(8.dp))

        if (!isAdding) {
            TextButton(onClick = { isAdding = true }) {
                Icon(Icons.Default.Add, null, modifier = Modifier.size(16.dp))
                Spacer(modifier = Modifier.width(4.dp))
                Text("ADD PROVIDER")
            }
        } else {
            OutlinedTextField(
                value = label, onValueChange = { label = it },
                label = { Text("Name (e.g. \"My OpenAI Key\")") },
                modifier = Modifier.fillMaxWidth(), singleLine = true,
                keyboardOptions = KeyboardOptions(imeAction = ImeAction.Next)
            )
            Spacer(modifier = Modifier.height(8.dp))
            OutlinedTextField(
                value = providerType, onValueChange = { providerType = it },
                label = { Text("Provider type (e.g. openai, stability, runway)") },
                modifier = Modifier.fillMaxWidth(), singleLine = true,
                keyboardOptions = KeyboardOptions(imeAction = ImeAction.Next)
            )
            Spacer(modifier = Modifier.height(8.dp))
            OutlinedTextField(
                value = apiKey, onValueChange = { apiKey = it },
                label = { Text("API Key") },
                visualTransformation = PasswordVisualTransformation(),
                modifier = Modifier.fillMaxWidth(), singleLine = true,
                keyboardOptions = KeyboardOptions(imeAction = ImeAction.Next)
            )
            Spacer(modifier = Modifier.height(8.dp))
            OutlinedTextField(
                value = baseUrl, onValueChange = { baseUrl = it },
                label = { Text("Endpoint URL") },
                modifier = Modifier.fillMaxWidth(), singleLine = true,
                keyboardOptions = KeyboardOptions(imeAction = ImeAction.Next)
            )
            Spacer(modifier = Modifier.height(8.dp))
            OutlinedTextField(
                value = modelName, onValueChange = { modelName = it },
                label = { Text("Model name (optional)") },
                modifier = Modifier.fillMaxWidth(), singleLine = true,
                keyboardOptions = KeyboardOptions(imeAction = ImeAction.Done),
                keyboardActions = KeyboardActions(onDone = { if (canAddConfig) onAddConfig() })
            )
            Spacer(modifier = Modifier.height(8.dp))
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                Button(
                    onClick = onAddConfig,
                    enabled = canAddConfig,
                    shape = RoundedCornerShape(8.dp)
                ) {
                    if (isSaving) CircularProgressIndicator(modifier = Modifier.size(16.dp), color = Color.White)
                    else Text("SAVE")
                }
                TextButton(onClick = { isAdding = false }) { Text("Cancel") }
            }
        }
    }
}
