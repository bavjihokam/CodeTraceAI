package com.codetrace.ai.ui.screens

import android.content.Intent
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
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
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.AutoAwesome
import androidx.compose.material.icons.filled.Bolt
import androidx.compose.material.icons.filled.Code
import androidx.compose.material.icons.filled.Description
import androidx.compose.material.icons.filled.FolderOpen
import androidx.compose.material.icons.filled.Menu
import androidx.compose.material.icons.filled.PlayArrow
import androidx.compose.material.icons.filled.Translate
import androidx.compose.material3.IconButton
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.FilterChip
import androidx.compose.material3.FilterChipDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.codetrace.ai.model.ProgrammingLanguage
import com.codetrace.ai.model.WorkspaceMode
import com.codetrace.ai.ui.CodeTraceUiState
import com.codetrace.ai.ui.CodeTraceViewModel
import com.codetrace.ai.ui.theme.TraceColors

@Composable
fun WorkspaceScreen(
    state: CodeTraceUiState,
    viewModel: CodeTraceViewModel,
    onOpenSidebar: () -> Unit = {},
    modifier: Modifier = Modifier
) {
    val context = LocalContext.current
    val folderLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.OpenDocumentTree()
    ) { uri ->
        if (uri != null) {
            runCatching {
                context.contentResolver.takePersistableUriPermission(
                    uri,
                    Intent.FLAG_GRANT_READ_URI_PERMISSION
                )
            }
            viewModel.loadProjectFromTreeUri(uri)
        }
    }

    Column(
        modifier = modifier
            .fillMaxSize()
            .verticalScroll(rememberScrollState())
            .padding(horizontal = 16.dp, vertical = 16.dp),
        verticalArrangement = Arrangement.spacedBy(16.dp)
    ) {
        // Header Row: Sidebar Menu + Title + Hinglish/English Toggle
        Row(
            modifier = Modifier.fillMaxWidth(),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.SpaceBetween
        ) {
            Row(
                verticalAlignment = Alignment.CenterVertically,
                modifier = Modifier.weight(1f)
            ) {
                IconButton(
                    onClick = onOpenSidebar,
                    modifier = Modifier.size(44.dp)
                ) {
                    Icon(
                        imageVector = Icons.Default.Menu,
                        contentDescription = "Open Saved Projects Sidebar",
                        tint = TraceColors.CyanPrimary
                    )
                }
                Spacer(Modifier.width(4.dp))
                Column {
                    Text(
                        text = "CodeTrace AI",
                        fontSize = 20.sp,
                        fontWeight = FontWeight.Bold,
                        color = TraceColors.TextPrimary
                    )
                    Text(
                        text = "Cross-folder jump flow + AI voice",
                        fontSize = 12.sp,
                        color = TraceColors.TextSecondary
                    )
                }
            }
            Surface(
                shape = RoundedCornerShape(12.dp),
                color = TraceColors.SurfaceElevated,
                border = BorderStroke(1.dp, TraceColors.PurpleAi.copy(alpha = 0.6f)),
                modifier = Modifier
                    .height(48.dp)
                    .clip(RoundedCornerShape(12.dp))
                    .clickable { viewModel.toggleExplainLanguage() }
            ) {
                Row(
                    modifier = Modifier.padding(horizontal = 12.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(6.dp)
                ) {
                    Icon(
                        imageVector = Icons.Default.Translate,
                        contentDescription = "Language",
                        tint = TraceColors.PurpleAi,
                        modifier = Modifier.size(18.dp)
                    )
                    Text(
                        text = state.explainLanguage.label,
                        fontSize = 14.sp,
                        fontWeight = FontWeight.SemiBold,
                        color = TraceColors.TextPrimary
                    )
                }
            }
        }

        // Mode Switcher: Single Code Editor vs Project Folder
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            ModeButton(
                label = "Single Editor",
                icon = Icons.Default.Code,
                selected = state.workspaceMode == WorkspaceMode.SINGLE_EDITOR,
                onClick = { viewModel.setWorkspaceMode(WorkspaceMode.SINGLE_EDITOR) },
                modifier = Modifier.weight(1f)
            )
            ModeButton(
                label = "Project Folder",
                icon = Icons.Default.FolderOpen,
                selected = state.workspaceMode == WorkspaceMode.PROJECT_FOLDER,
                onClick = { viewModel.setWorkspaceMode(WorkspaceMode.PROJECT_FOLDER) },
                modifier = Modifier.weight(1f)
            )
        }

        // Language Chips Row
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .horizontalScroll(rememberScrollState()),
            horizontalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            ProgrammingLanguage.entries.forEach { lang ->
                val selected = state.selectedLanguage == lang
                FilterChip(
                    selected = selected,
                    onClick = { viewModel.selectLanguage(lang) },
                    label = {
                        Text(
                            text = lang.shortName,
                            fontSize = 14.sp,
                            fontWeight = if (selected) FontWeight.SemiBold else FontWeight.Normal
                        )
                    },
                    colors = FilterChipDefaults.filterChipColors(
                        selectedContainerColor = TraceColors.CyanPrimary.copy(alpha = 0.2f),
                        selectedLabelColor = TraceColors.CyanPrimary,
                        containerColor = TraceColors.Surface,
                        labelColor = TraceColors.TextSecondary
                    ),
                    border = FilterChipDefaults.filterChipBorder(
                        enabled = true,
                        selected = selected,
                        borderColor = TraceColors.Border,
                        selectedBorderColor = TraceColors.CyanPrimary
                    )
                )
            }
        }

        // Project Folder Controls (visible in Project Folder mode)
        if (state.workspaceMode == WorkspaceMode.PROJECT_FOLDER) {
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
                        text = state.loadedFolderLabel ?: "Apne phone se koi code folder open karein ya Next.js demo load karein",
                        fontSize = 14.sp,
                        color = TraceColors.TextPrimary,
                        fontWeight = FontWeight.Medium
                    )
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        OutlinedButton(
                            onClick = { folderLauncher.launch(null) },
                            modifier = Modifier
                                .weight(1f)
                                .height(48.dp),
                            shape = RoundedCornerShape(12.dp),
                            contentPadding = androidx.compose.foundation.layout.PaddingValues(horizontal = 8.dp),
                            border = BorderStroke(1.dp, TraceColors.CyanPrimary)
                        ) {
                            Icon(
                                imageVector = Icons.Default.FolderOpen,
                                contentDescription = null,
                                tint = TraceColors.CyanPrimary,
                                modifier = Modifier.size(18.dp)
                            )
                            Spacer(Modifier.width(6.dp))
                            Text("Open Folder", color = TraceColors.CyanPrimary, fontSize = 13.sp, maxLines = 1)
                        }
                        OutlinedButton(
                            onClick = { viewModel.loadDemoNextJsProject() },
                            modifier = Modifier
                                .weight(1f)
                                .height(48.dp),
                            shape = RoundedCornerShape(12.dp),
                            contentPadding = androidx.compose.foundation.layout.PaddingValues(horizontal = 8.dp),
                            border = BorderStroke(1.dp, TraceColors.PurpleAi)
                        ) {
                            Text("Demo Next.js", color = TraceColors.PurpleAi, fontSize = 13.sp, maxLines = 1)
                        }
                    }

                    if (state.projectFiles.isNotEmpty()) {
                        Text(
                            text = "Project Files (${state.projectFiles.size})",
                            fontSize = 12.sp,
                            color = TraceColors.TextSecondary,
                            fontWeight = FontWeight.SemiBold
                        )
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .horizontalScroll(rememberScrollState()),
                            horizontalArrangement = Arrangement.spacedBy(8.dp)
                        ) {
                            state.projectFiles.forEach { file ->
                                val active = file.path == state.activeProjectFilePath
                                Surface(
                                    shape = RoundedCornerShape(10.dp),
                                    color = if (active) TraceColors.CyanPrimary.copy(alpha = 0.2f) else TraceColors.SurfaceElevated,
                                    border = BorderStroke(
                                        1.dp,
                                        if (active) TraceColors.CyanPrimary else TraceColors.Border
                                    ),
                                    modifier = Modifier
                                        .height(40.dp)
                                        .clip(RoundedCornerShape(10.dp))
                                        .clickable { viewModel.selectProjectFile(file.path) }
                                ) {
                                    Row(
                                        modifier = Modifier.padding(horizontal = 12.dp),
                                        verticalAlignment = Alignment.CenterVertically,
                                        horizontalArrangement = Arrangement.spacedBy(6.dp)
                                    ) {
                                        Icon(
                                            imageVector = Icons.Default.Description,
                                            contentDescription = null,
                                            tint = if (active) TraceColors.CyanPrimary else TraceColors.TextSecondary,
                                            modifier = Modifier.size(16.dp)
                                        )
                                        Text(
                                            text = file.path,
                                            fontSize = 12.sp,
                                            color = if (active) TraceColors.TextPrimary else TraceColors.TextSecondary,
                                            maxLines = 1,
                                            overflow = TextOverflow.Ellipsis
                                        )
                                    }
                                }
                            }
                        }
                    }
                }
            }
        }

        // Code Editor Card
        Surface(
            shape = RoundedCornerShape(16.dp),
            color = TraceColors.CodeBg,
            border = BorderStroke(1.dp, TraceColors.Border),
            modifier = Modifier.fillMaxWidth()
        ) {
            Column {
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .background(TraceColors.Surface)
                        .padding(horizontal = 16.dp, vertical = 10.dp),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Text(
                        text = state.activeProjectFilePath ?: state.selectedLanguage.defaultFileName,
                        fontSize = 14.sp,
                        fontWeight = FontWeight.SemiBold,
                        color = TraceColors.CyanPrimary,
                        fontFamily = FontFamily.Monospace
                    )
                    Text(
                        text = "${state.editorCode.lines().size} lines",
                        fontSize = 12.sp,
                        color = TraceColors.TextSecondary
                    )
                }

                val lines = state.editorCode.lines()
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .heightIn(min = 220.dp, max = 340.dp)
                        .verticalScroll(rememberScrollState())
                        .padding(12.dp)
                ) {
                    // Line number gutter
                    Column(
                        modifier = Modifier.padding(end = 12.dp),
                        horizontalAlignment = Alignment.End
                    ) {
                        lines.indices.forEach { idx ->
                            Text(
                                text = "${idx + 1}",
                                fontSize = 13.sp,
                                lineHeight = 20.sp,
                                fontFamily = FontFamily.Monospace,
                                color = TraceColors.TextSecondary.copy(alpha = 0.6f)
                            )
                        }
                    }
                    // Editable code field
                    BasicTextField(
                        value = state.editorCode,
                        onValueChange = { viewModel.updateEditorCode(it) },
                        textStyle = TextStyle(
                            color = TraceColors.TextPrimary,
                            fontSize = 13.sp,
                            lineHeight = 20.sp,
                            fontFamily = FontFamily.Monospace
                        ),
                        cursorBrush = SolidColor(TraceColors.CyanPrimary),
                        modifier = Modifier
                            .weight(1f)
                            .horizontalScroll(rememberScrollState())
                    )
                }
            }
        }

        // Loading indicator if tracing
        if (state.isTracing) {
            Surface(
                shape = RoundedCornerShape(12.dp),
                color = TraceColors.SurfaceElevated,
                border = BorderStroke(1.dp, TraceColors.PurpleAi.copy(alpha = 0.5f)),
                modifier = Modifier.fillMaxWidth()
            ) {
                Row(
                    modifier = Modifier.padding(16.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(12.dp)
                ) {
                    CircularProgressIndicator(
                        modifier = Modifier.size(22.dp),
                        color = TraceColors.PurpleAi,
                        strokeWidth = 2.5.dp
                    )
                    Text(
                        text = state.tracingStatus ?: "Tracing...",
                        fontSize = 14.sp,
                        color = TraceColors.TextPrimary
                    )
                }
            }
        }

        // Clear AI Error Banner (if AI trace failed)
        if (!state.lastAiError.isNullOrBlank()) {
            Surface(
                shape = RoundedCornerShape(12.dp),
                color = TraceColors.RedError.copy(alpha = 0.16f),
                border = BorderStroke(1.dp, TraceColors.RedError),
                modifier = Modifier.fillMaxWidth()
            ) {
                Column(
                    modifier = Modifier.padding(12.dp),
                    verticalArrangement = Arrangement.spacedBy(6.dp)
                ) {
                    Text(
                        text = "AI Trace Error",
                        fontSize = 13.sp,
                        fontWeight = FontWeight.Bold,
                        color = TraceColors.RedError
                    )
                    Text(
                        text = state.lastAiError,
                        fontSize = 13.sp,
                        color = TraceColors.TextPrimary
                    )
                }
            }
        }

        // Detected Events Quick Trigger Strip
        if (state.detectedEvents.size > 1) {
            Surface(
                shape = RoundedCornerShape(14.dp),
                color = TraceColors.Surface,
                border = BorderStroke(1.dp, TraceColors.AmberHighlight.copy(alpha = 0.5f)),
                modifier = Modifier.fillMaxWidth()
            ) {
                Column(
                    modifier = Modifier.padding(12.dp),
                    verticalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(6.dp)
                    ) {
                        Icon(
                            imageVector = Icons.Default.Bolt,
                            contentDescription = null,
                            tint = TraceColors.AmberHighlight,
                            modifier = Modifier.size(18.dp)
                        )
                        Text(
                            text = "Detected Events (${state.detectedEvents.size}) — Tap to Trace",
                            fontSize = 13.sp,
                            fontWeight = FontWeight.Bold,
                            color = TraceColors.TextPrimary
                        )
                    }
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .horizontalScroll(rememberScrollState()),
                        horizontalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        state.detectedEvents.forEach { ev ->
                            FilterChip(
                                selected = false,
                                enabled = !state.isTracing,
                                onClick = { viewModel.runAiTrace(triggerEvent = ev) },
                                label = { Text(ev.title, fontSize = 12.sp) },
                                colors = FilterChipDefaults.filterChipColors(
                                    containerColor = TraceColors.SurfaceElevated,
                                    labelColor = TraceColors.TextPrimary
                                ),
                                border = FilterChipDefaults.filterChipBorder(
                                    enabled = true,
                                    selected = false,
                                    borderColor = TraceColors.AmberHighlight.copy(alpha = 0.5f)
                                )
                            )
                        }
                    }
                }
            }
        }

        // Primary CTA: Trace Line-by-Line with AI
        Button(
            onClick = { viewModel.runAiTrace() },
            enabled = !state.isTracing,
            modifier = Modifier
                .fillMaxWidth()
                .height(52.dp),
            shape = RoundedCornerShape(14.dp),
            colors = ButtonDefaults.buttonColors(
                containerColor = TraceColors.CyanPrimary,
                contentColor = TraceColors.Background
            )
        ) {
            Icon(
                imageVector = Icons.Default.AutoAwesome,
                contentDescription = null,
                modifier = Modifier.size(20.dp)
            )
            Spacer(Modifier.width(8.dp))
            Text(
                text = "Trace Line-by-Line with AI",
                fontSize = 16.sp,
                fontWeight = FontWeight.Bold
            )
        }

        // Secondary CTA: Quick Offline Trace
        OutlinedButton(
            onClick = { viewModel.runOfflineTrace() },
            enabled = !state.isTracing,
            modifier = Modifier
                .fillMaxWidth()
                .height(48.dp),
            shape = RoundedCornerShape(14.dp),
            border = BorderStroke(1.dp, TraceColors.Border)
        ) {
            Icon(
                imageVector = Icons.Default.PlayArrow,
                contentDescription = null,
                tint = TraceColors.GreenSuccess,
                modifier = Modifier.size(20.dp)
            )
            Spacer(Modifier.width(8.dp))
            Text(
                text = "Quick Offline Trace (Instant)",
                fontSize = 14.sp,
                fontWeight = FontWeight.SemiBold,
                color = TraceColors.TextPrimary
            )
        }

        Spacer(Modifier.height(8.dp))
    }
}

@Composable
private fun ModeButton(
    label: String,
    icon: androidx.compose.ui.graphics.vector.ImageVector,
    selected: Boolean,
    onClick: () -> Unit,
    modifier: Modifier = Modifier
) {
    Surface(
        shape = RoundedCornerShape(12.dp),
        color = if (selected) TraceColors.SurfaceElevated else TraceColors.Surface,
        border = BorderStroke(
            width = if (selected) 1.5.dp else 1.dp,
            color = if (selected) TraceColors.CyanPrimary else TraceColors.Border
        ),
        modifier = modifier
            .height(48.dp)
            .clip(RoundedCornerShape(12.dp))
            .clickable { onClick() }
    ) {
        Row(
            modifier = Modifier.padding(horizontal = 12.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.Center
        ) {
            Icon(
                imageVector = icon,
                contentDescription = null,
                tint = if (selected) TraceColors.CyanPrimary else TraceColors.TextSecondary,
                modifier = Modifier.size(18.dp)
            )
            Spacer(Modifier.width(8.dp))
            Text(
                text = label,
                fontSize = 14.sp,
                fontWeight = if (selected) FontWeight.SemiBold else FontWeight.Normal,
                color = if (selected) TraceColors.TextPrimary else TraceColors.TextSecondary
            )
        }
    }
}
