package com.codetrace.ai.ui.screens

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.ArrowDropDown
import androidx.compose.material.icons.filled.CheckCircle
import androidx.compose.material.icons.filled.ErrorOutline
import androidx.compose.material.icons.filled.Refresh
import androidx.compose.material.icons.filled.Save
import androidx.compose.material.icons.filled.Visibility
import androidx.compose.material.icons.filled.VisibilityOff
import androidx.compose.material.icons.filled.WifiTethering
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.FilterChip
import androidx.compose.material3.FilterChipDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.OutlinedTextFieldDefaults
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.PasswordVisualTransformation
import androidx.compose.ui.text.input.VisualTransformation
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import kotlinx.coroutines.delay
import com.codetrace.ai.model.AiConfig
import com.codetrace.ai.model.ExplainLanguage
import com.codetrace.ai.ui.CodeTraceUiState
import com.codetrace.ai.ui.CodeTraceViewModel
import com.codetrace.ai.ui.theme.TraceColors

private data class AiPreset(
    val name: String,
    val url: String,
    val defaultModel: String
)

private val presets = listOf(
    AiPreset("Google Gemini (Free)", "https://generativelanguage.googleapis.com/v1beta/openai/chat/completions", "gemini-3.1-flash-lite"),
    AiPreset("Groq (Free)", "https://api.groq.com/openai/v1/chat/completions", "llama-3.3-70b-versatile"),
    AiPreset("OpenRouter (Free)", "https://openrouter.ai/api/v1/chat/completions", "meta-llama/llama-3.3-70b-instruct:free"),
    AiPreset("FreeLLMAPI (Local)", "http://127.0.0.1:3001/v1/chat/completions", "auto"),
    AiPreset("Ollama (Local)", "http://127.0.0.1:11434/v1/chat/completions", "qwen2.5-coder:7b")
)

@Composable
fun SettingsScreen(
    state: CodeTraceUiState,
    viewModel: CodeTraceViewModel,
    modifier: Modifier = Modifier
) {
    var presetName by remember(state.aiConfig) { mutableStateOf(state.aiConfig.presetName) }
    var baseUrl by remember(state.aiConfig) { mutableStateOf(state.aiConfig.baseUrl) }
    var apiKey by remember(state.aiConfig) { mutableStateOf(state.aiConfig.apiKey) }
    var model by remember(state.aiConfig) { mutableStateOf(state.aiConfig.model) }
    var defaultLang by remember(state.aiConfig) { mutableStateOf(state.aiConfig.defaultExplainLang) }
    var showApiKey by remember { mutableStateOf(false) }
    var modelDropdownExpanded by remember { mutableStateOf(false) }

    // Automatically fetch live models when user enters/pastes API key or changes endpoint
    LaunchedEffect(baseUrl, apiKey) {
        val trimmedKey = apiKey.trim()
        val isLocal = baseUrl.contains("127.0.0.1") || baseUrl.contains("localhost")
        if (baseUrl.isNotBlank() && (trimmedKey.length >= 15 || isLocal)) {
            delay(650)
            viewModel.fetchModels(baseUrl, trimmedKey)
        }
    }

    // Auto-pick first valid live model if current model isn't in the fetched list
    LaunchedEffect(state.availableModels) {
        if (state.availableModels.isNotEmpty() && model !in state.availableModels) {
            model = state.availableModels.first()
        }
    }

    Column(
        modifier = modifier
            .fillMaxSize()
            .verticalScroll(rememberScrollState())
            .padding(16.dp),
        verticalArrangement = Arrangement.spacedBy(16.dp)
    ) {
        Text(
            text = "AI & Engine Settings",
            fontSize = 20.sp,
            fontWeight = FontWeight.Bold,
            color = TraceColors.TextPrimary
        )

        // Presets Card
        Surface(
            shape = RoundedCornerShape(16.dp),
            color = TraceColors.Surface,
            border = BorderStroke(1.dp, TraceColors.Border),
            modifier = Modifier.fillMaxWidth()
        ) {
            Column(
                modifier = Modifier.padding(16.dp),
                verticalArrangement = Arrangement.spacedBy(12.dp)
            ) {
                Text(
                    text = "100% Free AI Provider Preset",
                    fontSize = 15.sp,
                    fontWeight = FontWeight.SemiBold,
                    color = TraceColors.TextPrimary
                )
                Text(
                    text = "Google Gemini (Free) preset select karke apni free Google AI Studio API key paste karein — direct fast HTTPS, koi local gateway error nahi.",
                    fontSize = 13.sp,
                    color = TraceColors.TextSecondary
                )

                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .horizontalScroll(rememberScrollState()),
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    presets.forEach { p ->
                        val selected = presetName == p.name
                        FilterChip(
                            selected = selected,
                            onClick = {
                                presetName = p.name
                                baseUrl = p.url
                                model = p.defaultModel
                            },
                            label = { Text(p.name, fontSize = 13.sp) },
                            colors = FilterChipDefaults.filterChipColors(
                                selectedContainerColor = TraceColors.CyanPrimary.copy(alpha = 0.2f),
                                selectedLabelColor = TraceColors.CyanPrimary,
                                containerColor = TraceColors.SurfaceElevated,
                                labelColor = TraceColors.TextSecondary
                            )
                        )
                    }
                }

                val fieldColors = OutlinedTextFieldDefaults.colors(
                    focusedBorderColor = TraceColors.CyanPrimary,
                    unfocusedBorderColor = TraceColors.Border,
                    focusedTextColor = TraceColors.TextPrimary,
                    unfocusedTextColor = TraceColors.TextPrimary,
                    focusedLabelColor = TraceColors.CyanPrimary,
                    unfocusedLabelColor = TraceColors.TextSecondary
                )

                OutlinedTextField(
                    value = baseUrl,
                    onValueChange = { baseUrl = it },
                    label = { Text("Chat Completions Endpoint URL") },
                    singleLine = true,
                    colors = fieldColors,
                    modifier = Modifier.fillMaxWidth()
                )

                OutlinedTextField(
                    value = apiKey,
                    onValueChange = { apiKey = it },
                    label = { Text("Gemini / Provider API Key") },
                    singleLine = true,
                    visualTransformation = if (showApiKey) VisualTransformation.None else PasswordVisualTransformation(),
                    trailingIcon = {
                        IconButton(onClick = { showApiKey = !showApiKey }) {
                            Icon(
                                imageVector = if (showApiKey) Icons.Default.VisibilityOff else Icons.Default.Visibility,
                                contentDescription = if (showApiKey) "Hide key" else "Show key",
                                tint = TraceColors.TextSecondary
                            )
                        }
                    },
                    colors = fieldColors,
                    modifier = Modifier.fillMaxWidth()
                )

                // Model Dropdown Selector + Refresh
                Text(
                    text = "Select AI Model (${state.availableModels.size} fetched)",
                    fontSize = 13.sp,
                    fontWeight = FontWeight.SemiBold,
                    color = TraceColors.TextSecondary
                )

                Box(modifier = Modifier.fillMaxWidth()) {
                    Surface(
                        shape = RoundedCornerShape(12.dp),
                        color = TraceColors.SurfaceElevated,
                        border = BorderStroke(
                            1.dp,
                            if (modelDropdownExpanded) TraceColors.CyanPrimary else TraceColors.Border
                        ),
                        modifier = Modifier
                            .fillMaxWidth()
                            .height(54.dp)
                            .clip(RoundedCornerShape(12.dp))
                            .clickable {
                                if (state.availableModels.isEmpty() && !state.isFetchingModels) {
                                    viewModel.fetchModels(baseUrl, apiKey)
                                } else {
                                    modelDropdownExpanded = true
                                }
                            }
                    ) {
                        Row(
                            modifier = Modifier
                                .fillMaxSize()
                                .padding(horizontal = 14.dp),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.SpaceBetween
                        ) {
                            Column(modifier = Modifier.weight(1f)) {
                                Text(
                                    text = model.ifBlank { "Tap to fetch models" },
                                    fontSize = 14.sp,
                                    fontFamily = FontFamily.Monospace,
                                    fontWeight = FontWeight.SemiBold,
                                    color = TraceColors.TextPrimary,
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis
                                )
                            }
                            Row(verticalAlignment = Alignment.CenterVertically) {
                                if (state.isFetchingModels) {
                                    CircularProgressIndicator(
                                        modifier = Modifier.size(18.dp),
                                        strokeWidth = 2.dp,
                                        color = TraceColors.CyanPrimary
                                    )
                                } else {
                                    IconButton(
                                        onClick = { viewModel.fetchModels(baseUrl, apiKey) },
                                        modifier = Modifier.size(36.dp)
                                    ) {
                                        Icon(
                                            imageVector = Icons.Default.Refresh,
                                            contentDescription = "Refresh Models",
                                            tint = TraceColors.CyanPrimary,
                                            modifier = Modifier.size(20.dp)
                                        )
                                    }
                                }
                                Icon(
                                    imageVector = Icons.Default.ArrowDropDown,
                                    contentDescription = "Open Model Dropdown",
                                    tint = TraceColors.TextPrimary,
                                    modifier = Modifier.size(24.dp)
                                )
                            }
                        }
                    }

                    DropdownMenu(
                        expanded = modelDropdownExpanded && state.availableModels.isNotEmpty(),
                        onDismissRequest = { modelDropdownExpanded = false },
                        modifier = Modifier
                            .fillMaxWidth(0.86f)
                            .heightIn(max = 320.dp)
                            .background(TraceColors.SurfaceElevated)
                    ) {
                        state.availableModels.forEach { mId ->
                            val isSel = mId == model
                            val badge = when {
                                mId in setOf("gemini-3.1-flash-lite", "gemini-flash-lite-latest", "gemini-3-flash-preview", "gemini-flash-latest") -> "FREE ✓"
                                mId.contains("ultra", ignoreCase = true) -> "ULTRA"
                                mId.contains("pro", ignoreCase = true) -> "PRO"
                                mId.contains("thinking", ignoreCase = true) -> "THINK"
                                mId.contains("flash", ignoreCase = true) -> "FLASH"
                                else -> null
                            }
                            val badgeColor = when (badge) {
                                "FREE ✓" -> TraceColors.GreenSuccess
                                "PRO", "ULTRA" -> TraceColors.PurpleAi
                                "THINK" -> TraceColors.AmberHighlight
                                else -> TraceColors.CyanPrimary
                            }
                            DropdownMenuItem(
                                text = {
                                    Row(
                                        modifier = Modifier.fillMaxWidth(),
                                        verticalAlignment = Alignment.CenterVertically,
                                        horizontalArrangement = Arrangement.SpaceBetween
                                    ) {
                                        Text(
                                            text = mId,
                                            fontSize = 13.sp,
                                            fontFamily = FontFamily.Monospace,
                                            fontWeight = if (isSel) FontWeight.Bold else FontWeight.Normal,
                                            color = if (isSel) TraceColors.GreenSuccess else TraceColors.TextPrimary,
                                            maxLines = 1,
                                            overflow = TextOverflow.Ellipsis,
                                            modifier = Modifier.weight(1f)
                                        )
                                        if (badge != null) {
                                            Spacer(Modifier.width(8.dp))
                                            Surface(
                                                shape = RoundedCornerShape(4.dp),
                                                color = badgeColor.copy(alpha = 0.2f)
                                            ) {
                                                Text(
                                                    text = badge,
                                                    fontSize = 10.sp,
                                                    fontWeight = FontWeight.Bold,
                                                    color = badgeColor,
                                                    modifier = Modifier.padding(horizontal = 6.dp, vertical = 2.dp)
                                                )
                                            }
                                        }
                                    }
                                },
                                onClick = {
                                    model = mId
                                    modelDropdownExpanded = false
                                }
                            )
                        }
                    }
                }

                if (!state.modelsFetchStatus.isNullOrBlank()) {
                    Text(
                        text = state.modelsFetchStatus,
                        fontSize = 12.sp,
                        color = if (state.modelsFetchStatus.startsWith("Models fetch error")) {
                            TraceColors.AmberHighlight
                        } else {
                            TraceColors.GreenSuccess
                        }
                    )
                }

                // Manual override option
                OutlinedTextField(
                    value = model,
                    onValueChange = { model = it },
                    label = { Text("Custom Model ID (editable)") },
                    singleLine = true,
                    colors = fieldColors,
                    modifier = Modifier.fillMaxWidth()
                )
            }
        }

        // Explanation Language Preference
        Surface(
            shape = RoundedCornerShape(16.dp),
            color = TraceColors.Surface,
            border = BorderStroke(1.dp, TraceColors.Border),
            modifier = Modifier.fillMaxWidth()
        ) {
            Column(
                modifier = Modifier.padding(16.dp),
                verticalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                Text(
                    text = "Default Explanation Language",
                    fontSize = 15.sp,
                    fontWeight = FontWeight.SemiBold,
                    color = TraceColors.TextPrimary
                )
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    ExplainLanguage.entries.forEach { lang ->
                        FilterChip(
                            selected = defaultLang == lang,
                            onClick = { defaultLang = lang },
                            label = { Text(lang.label, fontSize = 14.sp) },
                            colors = FilterChipDefaults.filterChipColors(
                                selectedContainerColor = TraceColors.PurpleAi.copy(alpha = 0.2f),
                                selectedLabelColor = TraceColors.PurpleAi,
                                containerColor = TraceColors.SurfaceElevated,
                                labelColor = TraceColors.TextSecondary
                            )
                        )
                    }
                }
            }
        }

        // Test Result Banner
        if (!state.connectionTestResult.isNullOrBlank()) {
            val isOk = state.connectionTestResult.startsWith("SUCCESS")
            Surface(
                shape = RoundedCornerShape(12.dp),
                color = if (isOk) TraceColors.GreenSuccess.copy(alpha = 0.16f) else TraceColors.RedError.copy(alpha = 0.16f),
                border = BorderStroke(1.dp, if (isOk) TraceColors.GreenSuccess else TraceColors.RedError),
                modifier = Modifier.fillMaxWidth()
            ) {
                Row(
                    modifier = Modifier.padding(12.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    Icon(
                        imageVector = if (isOk) Icons.Default.CheckCircle else Icons.Default.ErrorOutline,
                        contentDescription = null,
                        tint = if (isOk) TraceColors.GreenSuccess else TraceColors.RedError,
                        modifier = Modifier.size(18.dp)
                    )
                    Text(
                        text = state.connectionTestResult,
                        fontSize = 13.sp,
                        color = TraceColors.TextPrimary
                    )
                }
            }
        }

        // Action Buttons
        val currentDraft = AiConfig(
            presetName = presetName,
            baseUrl = baseUrl,
            apiKey = apiKey,
            model = model,
            defaultExplainLang = defaultLang
        )

        Button(
            onClick = { viewModel.updateAiConfig(currentDraft) },
            modifier = Modifier
                .fillMaxWidth()
                .height(48.dp),
            shape = RoundedCornerShape(12.dp),
            colors = ButtonDefaults.buttonColors(
                containerColor = TraceColors.CyanPrimary,
                contentColor = TraceColors.Background
            )
        ) {
            Icon(Icons.Default.Save, contentDescription = null, modifier = Modifier.size(18.dp))
            Spacer(Modifier.width(8.dp))
            Text("Save Settings", fontSize = 15.sp, fontWeight = FontWeight.Bold)
        }

        OutlinedButton(
            onClick = { viewModel.testAiConnection(currentDraft) },
            enabled = !state.isTestingConnection,
            modifier = Modifier
                .fillMaxWidth()
                .height(48.dp),
            shape = RoundedCornerShape(12.dp),
            border = BorderStroke(1.dp, TraceColors.PurpleAi)
        ) {
            if (state.isTestingConnection) {
                CircularProgressIndicator(modifier = Modifier.size(18.dp), strokeWidth = 2.dp, color = TraceColors.PurpleAi)
                Spacer(Modifier.width(8.dp))
                Text("Testing Connection...", color = TraceColors.PurpleAi)
            } else {
                Icon(Icons.Default.WifiTethering, contentDescription = null, tint = TraceColors.PurpleAi, modifier = Modifier.size(18.dp))
                Spacer(Modifier.width(8.dp))
                Text("Test AI Connection", color = TraceColors.PurpleAi, fontWeight = FontWeight.SemiBold)
            }
        }

        Spacer(Modifier.height(16.dp))
    }
}
