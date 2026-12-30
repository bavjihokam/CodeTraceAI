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
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.Send
import androidx.compose.material.icons.automirrored.filled.VolumeUp
import androidx.compose.material.icons.filled.AccountTree
import androidx.compose.material.icons.filled.ArrowDownward
import androidx.compose.material.icons.filled.AutoAwesome
import androidx.compose.material.icons.filled.Bolt
import androidx.compose.material.icons.filled.FastForward
import androidx.compose.material.icons.filled.FastRewind
import androidx.compose.material.icons.filled.Menu
import androidx.compose.material.icons.filled.Pause
import androidx.compose.material.icons.filled.PlayArrow
import androidx.compose.material.icons.filled.RecordVoiceOver
import androidx.compose.material.icons.filled.SkipNext
import androidx.compose.material.icons.filled.SkipPrevious
import androidx.compose.material.icons.filled.Speed
import androidx.compose.material.icons.filled.StopCircle
import androidx.compose.material.icons.filled.Translate
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.FilterChip
import androidx.compose.material3.FilterChipDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.OutlinedTextFieldDefaults
import androidx.compose.material3.ScrollableTabRow
import androidx.compose.material3.Slider
import androidx.compose.material3.SliderDefaults
import androidx.compose.material3.Surface
import androidx.compose.material3.Tab
import androidx.compose.material3.TabRowDefaults
import androidx.compose.material3.TabRowDefaults.tabIndicatorOffset
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.codetrace.ai.model.DetectedEvent
import com.codetrace.ai.model.EventTriggerType
import com.codetrace.ai.model.ExecutionTrace
import com.codetrace.ai.model.ExplainLanguage
import com.codetrace.ai.model.JumpType
import com.codetrace.ai.model.TraceStep
import com.codetrace.ai.ui.AppTab
import com.codetrace.ai.ui.CodeTraceUiState
import com.codetrace.ai.ui.CodeTraceViewModel
import com.codetrace.ai.ui.theme.TraceColors

@Composable
fun VisualizerScreen(
    state: CodeTraceUiState,
    viewModel: CodeTraceViewModel,
    onOpenSidebar: () -> Unit = {},
    modifier: Modifier = Modifier
) {
    val trace = state.currentTrace
    if (trace == null || trace.steps.isEmpty()) {
        EmptyTraceState(
            onGoToEditor = { viewModel.selectTab(AppTab.WORKSPACE) },
            onQuickDemo = {
                viewModel.loadDemoNextJsProject()
                viewModel.runOfflineTrace()
            },
            modifier = modifier
        )
        return
    }

    val step = trace.steps.getOrElse(state.currentStepIndex) { trace.steps.first() }
    var selectedInspectorTab by remember { mutableIntStateOf(0) } // 0 = Jump Flow (default!)
    val speedLabel = when (state.playbackSpeedMs) {
        800L -> "2x"
        2500L -> "0.5x"
        else -> "1x"
    }

    Column(modifier = modifier.fillMaxSize()) {
        Column(
            modifier = Modifier
                .weight(1f)
                .verticalScroll(rememberScrollState())
                .padding(horizontal = 16.dp, vertical = 12.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            // Top Status Bar
            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.SpaceBetween
            ) {
                IconButton(
                    onClick = onOpenSidebar,
                    modifier = Modifier.size(40.dp)
                ) {
                    Icon(
                        imageVector = Icons.Default.Menu,
                        contentDescription = "Open Sidebar Stack",
                        tint = TraceColors.CyanPrimary
                    )
                }
                Column(modifier = Modifier.weight(1f).padding(start = 4.dp)) {
                    Text(
                        text = step.fileName,
                        fontSize = 15.sp,
                        fontWeight = FontWeight.Bold,
                        color = TraceColors.CyanPrimary,
                        fontFamily = FontFamily.Monospace,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                    Text(
                        text = "Step ${state.currentStepIndex + 1} / ${trace.steps.size} • ${trace.engineUsed}",
                        fontSize = 12.sp,
                        color = TraceColors.TextSecondary,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                }

                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    Surface(
                        shape = RoundedCornerShape(10.dp),
                        color = TraceColors.SurfaceElevated,
                        border = BorderStroke(1.dp, TraceColors.Border),
                        modifier = Modifier
                            .height(40.dp)
                            .clip(RoundedCornerShape(10.dp))
                            .clickable { viewModel.cyclePlaybackSpeed() }
                    ) {
                        Row(
                            modifier = Modifier.padding(horizontal = 10.dp),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(4.dp)
                        ) {
                            Icon(
                                imageVector = Icons.Default.Speed,
                                contentDescription = "Speed",
                                tint = TraceColors.AmberHighlight,
                                modifier = Modifier.size(16.dp)
                            )
                            Text(speedLabel, fontSize = 13.sp, color = TraceColors.TextPrimary, fontWeight = FontWeight.SemiBold)
                        }
                    }

                    Surface(
                        shape = RoundedCornerShape(10.dp),
                        color = TraceColors.SurfaceElevated,
                        border = BorderStroke(1.dp, TraceColors.PurpleAi.copy(alpha = 0.6f)),
                        modifier = Modifier
                            .height(40.dp)
                            .clip(RoundedCornerShape(10.dp))
                            .clickable { viewModel.toggleExplainLanguage() }
                    ) {
                        Row(
                            modifier = Modifier.padding(horizontal = 10.dp),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(4.dp)
                        ) {
                            Icon(
                                imageVector = Icons.Default.Translate,
                                contentDescription = "Toggle Language",
                                tint = TraceColors.PurpleAi,
                                modifier = Modifier.size(16.dp)
                            )
                            Text(
                                text = state.explainLanguage.label,
                                fontSize = 13.sp,
                                color = TraceColors.TextPrimary,
                                fontWeight = FontWeight.SemiBold
                            )
                        }
                    }
                }
            }

            // LIVE JUMP BANNER: Shows exact From File:Line -> To File:Line jump!
            JumpBanner(step = step)

            // INTERACTIVE EVENT TRIGGER BAR: Trigger next click / action / API / custom event right here!
            EventTriggerStrip(
                events = state.detectedEvents,
                activeEventTitle = state.activeEventTitle,
                isTracing = state.isTracing,
                tracingStatus = state.tracingStatus,
                onTriggerEvent = { ev -> viewModel.runAiTrace(triggerEvent = ev) },
                onTriggerCustom = { text -> viewModel.runAiTrace(customEventDescription = text) }
            )

            // Auto-Scrolling Code Window
            CodeExecutionCard(
                trace = trace,
                currentStep = step,
                executedLines = trace.steps
                    .take(state.currentStepIndex)
                    .filter { it.fileName == step.fileName }
                    .map { it.line }
                    .toSet(),
                breakpoints = state.breakpoints,
                onToggleBreakpoint = { line -> viewModel.toggleBreakpoint(step.fileName, line) }
            )

            // AI Step Explanation + Deep Voice Mentor Card
            AiExplanationCard(
                step = step,
                explainLang = state.explainLanguage,
                isDeepExplaining = state.isDeepExplaining,
                deepExplanationText = state.deepExplanationText
                    ?.takeIf { state.deepExplanationStepNumber == step.stepNumber },
                isSpeaking = state.isSpeaking,
                onSpeakQuick = { viewModel.speakCurrentStepQuick() },
                onDeepExplainSpeak = { viewModel.deepExplainAndSpeakCurrentStep() },
                onStopSpeaking = { viewModel.stopSpeaking() }
            )

            // Inspector Tabs: Jump Flow | Variables | Stack | Console | Ask AI
            Surface(
                shape = RoundedCornerShape(16.dp),
                color = TraceColors.Surface,
                border = BorderStroke(1.dp, TraceColors.Border),
                modifier = Modifier.fillMaxWidth()
            ) {
                Column {
                    val tabs = listOf("Jump Flow", "Variables", "Stack", "Console", "Ask AI")
                    ScrollableTabRow(
                        selectedTabIndex = selectedInspectorTab,
                        edgePadding = 8.dp,
                        containerColor = TraceColors.SurfaceElevated,
                        contentColor = TraceColors.CyanPrimary,
                        indicator = { tabPositions ->
                            TabRowDefaults.SecondaryIndicator(
                                modifier = Modifier.tabIndicatorOffset(tabPositions[selectedInspectorTab]),
                                color = TraceColors.CyanPrimary
                            )
                        }
                    ) {
                        tabs.forEachIndexed { idx, title ->
                            Tab(
                                selected = selectedInspectorTab == idx,
                                onClick = { selectedInspectorTab = idx },
                                text = {
                                    Text(
                                        text = title,
                                        fontSize = 13.sp,
                                        fontWeight = if (selectedInspectorTab == idx) FontWeight.Bold else FontWeight.Normal,
                                        maxLines = 1
                                    )
                                }
                            )
                        }
                    }

                    Box(modifier = Modifier.padding(16.dp)) {
                        when (selectedInspectorTab) {
                            0 -> JumpFlowPanel(
                                trace = trace,
                                currentIndex = state.currentStepIndex,
                                onSelectStep = { viewModel.jumpToStep(it) }
                            )
                            1 -> VariablesPanel(step)
                            2 -> CallStackPanel(step)
                            3 -> ConsolePanel(step)
                            4 -> AskAiPanel(state, viewModel)
                        }
                    }
                }
            }
        }

        // Sticky Playback Control Bar
        PlaybackControlBar(
            currentIndex = state.currentStepIndex,
            totalSteps = trace.steps.size,
            isPlaying = state.isPlaying,
            onReset = { viewModel.resetSteps() },
            onPrev = { viewModel.prevStep() },
            onPlayPause = { viewModel.togglePlayPause() },
            onNext = { viewModel.nextStep() },
            onEnd = { viewModel.jumpToEnd() },
            onScrub = { viewModel.jumpToStep(it) }
        )
    }
}

private fun jumpColor(type: JumpType): Color = when (type) {
    JumpType.ENTRY -> TraceColors.CyanPrimary
    JumpType.CROSS_FILE_CALL -> TraceColors.PurpleAi
    JumpType.CALL -> TraceColors.CyanPrimary
    JumpType.LOOP_BACK -> TraceColors.AmberHighlight
    JumpType.BRANCH -> Color(0xFFEC4899)
    JumpType.RETURN -> TraceColors.GreenSuccess
    JumpType.NEXT -> TraceColors.TextSecondary
}

@Composable
private fun EventTriggerStrip(
    events: List<DetectedEvent>,
    activeEventTitle: String,
    isTracing: Boolean,
    tracingStatus: String?,
    onTriggerEvent: (DetectedEvent) -> Unit,
    onTriggerCustom: (String) -> Unit
) {
    var showCustomInput by remember { mutableStateOf(false) }
    var customEventText by remember { mutableStateOf("") }

    Surface(
        shape = RoundedCornerShape(14.dp),
        color = TraceColors.Surface,
        border = BorderStroke(1.dp, TraceColors.AmberHighlight.copy(alpha = 0.55f)),
        modifier = Modifier.fillMaxWidth()
    ) {
        Column(
            modifier = Modifier.padding(12.dp),
            verticalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.SpaceBetween
            ) {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(6.dp),
                    modifier = Modifier.weight(1f)
                ) {
                    Icon(
                        imageVector = Icons.Default.Bolt,
                        contentDescription = null,
                        tint = TraceColors.AmberHighlight,
                        modifier = Modifier.size(18.dp)
                    )
                    Text(
                        text = "Trigger Event (Next Flow)",
                        fontSize = 13.sp,
                        fontWeight = FontWeight.Bold,
                        color = TraceColors.TextPrimary
                    )
                }
                Surface(
                    shape = RoundedCornerShape(8.dp),
                    color = TraceColors.SurfaceElevated,
                    border = BorderStroke(1.dp, TraceColors.CyanPrimary.copy(alpha = 0.5f)),
                    modifier = Modifier
                        .clip(RoundedCornerShape(8.dp))
                        .clickable { showCustomInput = !showCustomInput }
                ) {
                    Text(
                        text = if (showCustomInput) "Hide Custom" else "+ Custom Event",
                        fontSize = 11.sp,
                        fontWeight = FontWeight.SemiBold,
                        color = TraceColors.CyanPrimary,
                        modifier = Modifier.padding(horizontal = 8.dp, vertical = 4.dp)
                    )
                }
            }

            if (isTracing) {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    CircularProgressIndicator(
                        modifier = Modifier.size(16.dp),
                        strokeWidth = 2.dp,
                        color = TraceColors.AmberHighlight
                    )
                    Text(
                        text = tracingStatus ?: "Tracing event...",
                        fontSize = 12.sp,
                        color = TraceColors.AmberHighlight
                    )
                }
            } else {
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .horizontalScroll(rememberScrollState()),
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    events.forEach { ev ->
                        val isActive = ev.title == activeEventTitle
                        val chipAccent = when (ev.type) {
                            EventTriggerType.APP_START -> TraceColors.CyanPrimary
                            EventTriggerType.CLICK -> TraceColors.AmberHighlight
                            EventTriggerType.SUBMIT -> TraceColors.PurpleAi
                            EventTriggerType.API -> TraceColors.GreenSuccess
                            EventTriggerType.ACTION -> Color(0xFFEC4899)
                            else -> TraceColors.CyanPrimary
                        }
                        FilterChip(
                            selected = isActive,
                            onClick = { onTriggerEvent(ev) },
                            label = {
                                Text(
                                    text = "${ev.type.badge}: ${ev.title.removePrefix("Click: ").removePrefix("Server Action: ")}",
                                    fontSize = 12.sp,
                                    fontWeight = if (isActive) FontWeight.Bold else FontWeight.Medium
                                )
                            },
                            colors = FilterChipDefaults.filterChipColors(
                                selectedContainerColor = chipAccent.copy(alpha = 0.24f),
                                selectedLabelColor = chipAccent,
                                containerColor = TraceColors.SurfaceElevated,
                                labelColor = TraceColors.TextPrimary
                            ),
                            border = FilterChipDefaults.filterChipBorder(
                                enabled = true,
                                selected = isActive,
                                borderColor = TraceColors.Border,
                                selectedBorderColor = chipAccent
                            )
                        )
                    }
                }
            }

            if (showCustomInput) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    OutlinedTextField(
                        value = customEventText,
                        onValueChange = { customEventText = it },
                        placeholder = { Text("e.g. User clicks Pay Now button", fontSize = 13.sp) },
                        singleLine = true,
                        modifier = Modifier.weight(1f),
                        colors = OutlinedTextFieldDefaults.colors(
                            focusedBorderColor = TraceColors.AmberHighlight,
                            unfocusedBorderColor = TraceColors.Border,
                            focusedTextColor = TraceColors.TextPrimary,
                            unfocusedTextColor = TraceColors.TextPrimary
                        )
                    )
                    IconButton(
                        onClick = {
                            if (customEventText.isNotBlank()) {
                                onTriggerCustom(customEventText)
                                customEventText = ""
                                showCustomInput = false
                            }
                        },
                        enabled = !isTracing && customEventText.isNotBlank(),
                        modifier = Modifier
                            .size(48.dp)
                            .clip(RoundedCornerShape(12.dp))
                            .background(TraceColors.AmberHighlight)
                    ) {
                        Icon(Icons.Default.Bolt, contentDescription = "Trigger", tint = TraceColors.Background)
                    }
                }
            }
        }
    }
}

@Composable
private fun JumpBanner(step: TraceStep) {
    val accent = jumpColor(step.jumpType)
    Surface(
        shape = RoundedCornerShape(12.dp),
        color = accent.copy(alpha = 0.14f),
        border = BorderStroke(1.dp, accent.copy(alpha = 0.7f)),
        modifier = Modifier.fillMaxWidth()
    ) {
        Row(
            modifier = Modifier.padding(horizontal = 12.dp, vertical = 10.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(10.dp)
        ) {
            Surface(
                shape = RoundedCornerShape(6.dp),
                color = accent
            ) {
                Text(
                    text = step.jumpType.badge,
                    fontSize = 11.sp,
                    fontWeight = FontWeight.ExtraBold,
                    color = TraceColors.Background,
                    modifier = Modifier.padding(horizontal = 8.dp, vertical = 3.dp)
                )
            }
            Text(
                text = step.jumpLabel ?: "${step.fileName}:${step.line}",
                fontSize = 13.sp,
                fontFamily = FontFamily.Monospace,
                fontWeight = FontWeight.SemiBold,
                color = TraceColors.TextPrimary,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
                modifier = Modifier.weight(1f)
            )
        }
    }
}

@Composable
private fun JumpFlowPanel(
    trace: ExecutionTrace,
    currentIndex: Int,
    onSelectStep: (Int) -> Unit
) {
    var jumpsOnly by remember { mutableStateOf(true) }

    val indexedSteps = trace.steps.mapIndexed { idx, s -> idx to s }
    val filtered = if (jumpsOnly) {
        indexedSteps.filter { (idx, s) -> s.jumpType.isKeyJump || idx == currentIndex }
    } else {
        indexedSteps
    }

    Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.SpaceBetween
        ) {
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(6.dp)
            ) {
                Icon(
                    imageVector = Icons.Default.AccountTree,
                    contentDescription = null,
                    tint = TraceColors.CyanPrimary,
                    modifier = Modifier.size(18.dp)
                )
                Text(
                    text = "Execution Jump Map",
                    fontSize = 14.sp,
                    fontWeight = FontWeight.Bold,
                    color = TraceColors.TextPrimary
                )
            }
            Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                FilterChip(
                    selected = jumpsOnly,
                    onClick = { jumpsOnly = true },
                    label = { Text("Jumps Only", fontSize = 12.sp) },
                    colors = FilterChipDefaults.filterChipColors(
                        selectedContainerColor = TraceColors.PurpleAi.copy(alpha = 0.22f),
                        selectedLabelColor = TraceColors.PurpleAi
                    )
                )
                FilterChip(
                    selected = !jumpsOnly,
                    onClick = { jumpsOnly = false },
                    label = { Text("All (${trace.steps.size})", fontSize = 12.sp) },
                    colors = FilterChipDefaults.filterChipColors(
                        selectedContainerColor = TraceColors.CyanPrimary.copy(alpha = 0.22f),
                        selectedLabelColor = TraceColors.CyanPrimary
                    )
                )
            }
        }

        Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
            filtered.forEachIndexed { listPos, (stepIdx, s) ->
                val isCurrent = stepIdx == currentIndex
                val accent = jumpColor(s.jumpType)
                Surface(
                    shape = RoundedCornerShape(12.dp),
                    color = if (isCurrent) accent.copy(alpha = 0.22f) else TraceColors.CodeBg,
                    border = BorderStroke(
                        width = if (isCurrent) 1.5.dp else 1.dp,
                        color = if (isCurrent) accent else TraceColors.Border
                    ),
                    modifier = Modifier
                        .fillMaxWidth()
                        .clip(RoundedCornerShape(12.dp))
                        .clickable { onSelectStep(stepIdx) }
                ) {
                    Column(
                        modifier = Modifier.padding(horizontal = 12.dp, vertical = 10.dp),
                        verticalArrangement = Arrangement.spacedBy(4.dp)
                    ) {
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.SpaceBetween
                        ) {
                            Row(
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(8.dp)
                            ) {
                                Text(
                                    text = "#${s.stepNumber}",
                                    fontSize = 12.sp,
                                    fontFamily = FontFamily.Monospace,
                                    fontWeight = FontWeight.Bold,
                                    color = accent
                                )
                                Surface(
                                    shape = RoundedCornerShape(4.dp),
                                    color = accent.copy(alpha = 0.2f)
                                ) {
                                    Text(
                                        text = s.jumpType.badge,
                                        fontSize = 10.sp,
                                        fontWeight = FontWeight.Bold,
                                        color = accent,
                                        modifier = Modifier.padding(horizontal = 6.dp, vertical = 2.dp)
                                    )
                                }
                                Text(
                                    text = s.actionTitle,
                                    fontSize = 13.sp,
                                    fontWeight = FontWeight.SemiBold,
                                    color = TraceColors.TextPrimary,
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis
                                )
                            }
                        }
                        Text(
                            text = s.jumpLabel ?: "${s.fileName}:${s.line}",
                            fontSize = 12.sp,
                            fontFamily = FontFamily.Monospace,
                            color = TraceColors.TextSecondary,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis
                        )
                    }
                }
                if (listPos < filtered.lastIndex) {
                    Box(
                        modifier = Modifier.fillMaxWidth(),
                        contentAlignment = Alignment.Center
                    ) {
                        Icon(
                            imageVector = Icons.Default.ArrowDownward,
                            contentDescription = null,
                            tint = TraceColors.Border,
                            modifier = Modifier.size(16.dp)
                        )
                    }
                }
            }
        }
    }
}

@Composable
private fun CodeExecutionCard(
    trace: ExecutionTrace,
    currentStep: TraceStep,
    executedLines: Set<Int>,
    breakpoints: Set<String>,
    onToggleBreakpoint: (Int) -> Unit
) {
    val activeFile = trace.files.firstOrNull { it.path == currentStep.fileName }
        ?: trace.files.firstOrNull()
    val lines = activeFile?.content?.lines() ?: listOf(currentStep.codeLine)
    val listState = rememberLazyListState()

    LaunchedEffect(currentStep.fileName, currentStep.line) {
        val target = (currentStep.line - 2).coerceIn(0, (lines.size - 1).coerceAtLeast(0))
        listState.animateScrollToItem(target)
    }

    Surface(
        shape = RoundedCornerShape(16.dp),
        color = TraceColors.CodeBg,
        border = BorderStroke(1.dp, TraceColors.Border),
        modifier = Modifier.fillMaxWidth()
    ) {
        LazyColumn(
            state = listState,
            modifier = Modifier
                .fillMaxWidth()
                .heightIn(min = 160.dp, max = 250.dp)
                .padding(vertical = 8.dp)
        ) {
            itemsIndexed(lines) { idx, lineText ->
                val lineNum = idx + 1
                val isCurrent = lineNum == currentStep.line
                val wasExecuted = lineNum in executedLines
                val hasBp = "${currentStep.fileName}:$lineNum" in breakpoints

                val rowBg = when {
                    isCurrent -> TraceColors.ActiveLineBg
                    wasExecuted -> TraceColors.ExecutedLineBg
                    else -> Color.Transparent
                }

                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .background(rowBg)
                        .padding(horizontal = 8.dp, vertical = 3.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Row(
                        modifier = Modifier
                            .width(46.dp)
                            .clickable { onToggleBreakpoint(lineNum) },
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.End
                    ) {
                        if (hasBp) {
                            Box(
                                modifier = Modifier
                                    .size(8.dp)
                                    .clip(CircleShape)
                                    .background(TraceColors.RedError)
                            )
                            Spacer(Modifier.width(4.dp))
                        } else if (isCurrent) {
                            Text(
                                text = "▶",
                                fontSize = 11.sp,
                                color = TraceColors.AmberHighlight
                            )
                            Spacer(Modifier.width(2.dp))
                        }
                        Text(
                            text = "$lineNum",
                            fontSize = 12.sp,
                            fontFamily = FontFamily.Monospace,
                            color = if (isCurrent) TraceColors.AmberHighlight else TraceColors.TextSecondary
                        )
                    }

                    Spacer(Modifier.width(10.dp))

                    Text(
                        text = lineText.ifEmpty { " " },
                        fontSize = 13.sp,
                        fontFamily = FontFamily.Monospace,
                        fontWeight = if (isCurrent) FontWeight.Bold else FontWeight.Normal,
                        color = if (isCurrent) TraceColors.TextPrimary else TraceColors.TextPrimary.copy(alpha = 0.85f),
                        modifier = Modifier
                            .weight(1f)
                            .horizontalScroll(rememberScrollState()),
                        maxLines = 1
                    )
                }
            }
        }
    }
}

@Composable
private fun AiExplanationCard(
    step: TraceStep,
    explainLang: ExplainLanguage,
    isDeepExplaining: Boolean,
    deepExplanationText: String?,
    isSpeaking: Boolean,
    onSpeakQuick: () -> Unit,
    onDeepExplainSpeak: () -> Unit,
    onStopSpeaking: () -> Unit
) {
    Surface(
        shape = RoundedCornerShape(16.dp),
        color = TraceColors.SurfaceElevated,
        border = BorderStroke(1.dp, TraceColors.PurpleAi.copy(alpha = 0.65f)),
        modifier = Modifier.fillMaxWidth()
    ) {
        Column(
            modifier = Modifier.padding(16.dp),
            verticalArrangement = Arrangement.spacedBy(10.dp)
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.SpaceBetween
            ) {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                    modifier = Modifier.weight(1f)
                ) {
                    Icon(
                        imageVector = Icons.Default.AutoAwesome,
                        contentDescription = null,
                        tint = TraceColors.PurpleAi,
                        modifier = Modifier.size(18.dp)
                    )
                    Text(
                        text = step.actionTitle,
                        fontSize = 15.sp,
                        fontWeight = FontWeight.Bold,
                        color = TraceColors.TextPrimary,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                }
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(6.dp)
                ) {
                    Text(
                        text = "Line ${step.line}",
                        fontSize = 12.sp,
                        fontWeight = FontWeight.SemiBold,
                        color = TraceColors.AmberHighlight
                    )
                    IconButton(
                        onClick = if (isSpeaking) onStopSpeaking else onSpeakQuick,
                        modifier = Modifier.size(36.dp)
                    ) {
                        Icon(
                            imageVector = if (isSpeaking) Icons.Default.StopCircle else Icons.AutoMirrored.Filled.VolumeUp,
                            contentDescription = if (isSpeaking) "Stop Voice" else "Speak Explanation",
                            tint = if (isSpeaking) TraceColors.RedError else TraceColors.CyanPrimary,
                            modifier = Modifier.size(22.dp)
                        )
                    }
                }
            }

            Text(
                text = step.explanation(explainLang),
                fontSize = 15.sp,
                lineHeight = 22.sp,
                color = TraceColors.TextPrimary
            )

            if (!step.changeSummary.isNullOrBlank()) {
                Surface(
                    shape = RoundedCornerShape(8.dp),
                    color = TraceColors.GreenSuccess.copy(alpha = 0.16f),
                    border = BorderStroke(1.dp, TraceColors.GreenSuccess.copy(alpha = 0.5f))
                ) {
                    Text(
                        text = "Change: ${step.changeSummary}",
                        fontSize = 13.sp,
                        fontFamily = FontFamily.Monospace,
                        fontWeight = FontWeight.SemiBold,
                        color = TraceColors.GreenSuccess,
                        modifier = Modifier.padding(horizontal = 10.dp, vertical = 6.dp)
                    )
                }
            }

            // Deep Explain & Speak Button (Bolkar Samjhao)
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                Button(
                    onClick = onDeepExplainSpeak,
                    enabled = !isDeepExplaining,
                    modifier = Modifier
                        .weight(1f)
                        .height(48.dp),
                    shape = RoundedCornerShape(12.dp),
                    colors = ButtonDefaults.buttonColors(
                        containerColor = TraceColors.PurpleAi,
                        contentColor = Color.White
                    )
                ) {
                    if (isDeepExplaining) {
                        CircularProgressIndicator(
                            modifier = Modifier.size(18.dp),
                            strokeWidth = 2.dp,
                            color = Color.White
                        )
                        Spacer(Modifier.width(8.dp))
                        Text(
                            text = if (explainLang == ExplainLanguage.HINGLISH) "AI deeply samjha raha hai..." else "AI analyzing deeply...",
                            fontSize = 14.sp,
                            fontWeight = FontWeight.SemiBold
                        )
                    } else {
                        Icon(
                            imageVector = Icons.Default.RecordVoiceOver,
                            contentDescription = null,
                            modifier = Modifier.size(20.dp)
                        )
                        Spacer(Modifier.width(8.dp))
                        Text(
                            text = if (explainLang == ExplainLanguage.HINGLISH) "Deep Explain (Bolkar Samjhao)" else "Deep Explain & Speak",
                            fontSize = 14.sp,
                            fontWeight = FontWeight.Bold
                        )
                    }
                }

                if (isSpeaking) {
                    Button(
                        onClick = onStopSpeaking,
                        modifier = Modifier.height(48.dp),
                        shape = RoundedCornerShape(12.dp),
                        colors = ButtonDefaults.buttonColors(
                            containerColor = TraceColors.RedError,
                            contentColor = Color.White
                        )
                    ) {
                        Icon(Icons.Default.StopCircle, contentDescription = "Stop", modifier = Modifier.size(20.dp))
                        Spacer(Modifier.width(4.dp))
                        Text("Stop", fontSize = 14.sp, fontWeight = FontWeight.Bold)
                    }
                }
            }

            // Deep Explanation Expanded Transcript
            if (!deepExplanationText.isNullOrBlank()) {
                Surface(
                    shape = RoundedCornerShape(12.dp),
                    color = TraceColors.CodeBg,
                    border = BorderStroke(1.dp, TraceColors.CyanPrimary.copy(alpha = 0.6f)),
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Column(
                        modifier = Modifier.padding(12.dp),
                        verticalArrangement = Arrangement.spacedBy(6.dp)
                    ) {
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(6.dp)
                        ) {
                            Icon(
                                imageVector = Icons.Default.RecordVoiceOver,
                                contentDescription = null,
                                tint = TraceColors.CyanPrimary,
                                modifier = Modifier.size(16.dp)
                            )
                            Text(
                                text = if (isSpeaking) "AI Voice Mentor (Speaking...)" else "AI Deep Explanation",
                                fontSize = 12.sp,
                                fontWeight = FontWeight.Bold,
                                color = TraceColors.CyanPrimary
                            )
                        }
                        Text(
                            text = deepExplanationText,
                            fontSize = 14.sp,
                            lineHeight = 21.sp,
                            color = TraceColors.TextPrimary
                        )
                    }
                }
            }
        }
    }
}

@Composable
private fun VariablesPanel(step: TraceStep) {
    if (step.variables.isEmpty()) {
        Text(
            text = "Abhi is step par koi variable memory mein nahi hai.",
            fontSize = 14.sp,
            color = TraceColors.TextSecondary
        )
        return
    }
    Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
        step.variables.forEach { v ->
            Surface(
                shape = RoundedCornerShape(10.dp),
                color = if (v.changed) TraceColors.GreenSuccess.copy(alpha = 0.14f) else TraceColors.CodeBg,
                border = BorderStroke(
                    1.dp,
                    if (v.changed) TraceColors.GreenSuccess.copy(alpha = 0.6f) else TraceColors.Border
                ),
                modifier = Modifier.fillMaxWidth()
            ) {
                Row(
                    modifier = Modifier.padding(horizontal = 12.dp, vertical = 10.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.SpaceBetween
                ) {
                    Column(modifier = Modifier.weight(1f)) {
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(8.dp)
                        ) {
                            Text(
                                text = v.name,
                                fontSize = 14.sp,
                                fontFamily = FontFamily.Monospace,
                                fontWeight = FontWeight.Bold,
                                color = TraceColors.CyanPrimary
                            )
                            if (v.type.isNotBlank()) {
                                Text(
                                    text = v.type,
                                    fontSize = 11.sp,
                                    color = TraceColors.TextSecondary
                                )
                            }
                            if (v.changed) {
                                Text(
                                    text = "UPDATED",
                                    fontSize = 10.sp,
                                    fontWeight = FontWeight.Bold,
                                    color = TraceColors.GreenSuccess
                                )
                            }
                        }
                        if (v.changed && !v.previousValue.isNullOrBlank()) {
                            Text(
                                text = "was: ${v.previousValue}",
                                fontSize = 12.sp,
                                fontFamily = FontFamily.Monospace,
                                color = TraceColors.TextSecondary
                            )
                        }
                    }
                    Text(
                        text = v.value,
                        fontSize = 14.sp,
                        fontFamily = FontFamily.Monospace,
                        fontWeight = FontWeight.SemiBold,
                        color = if (v.changed) TraceColors.GreenSuccess else TraceColors.TextPrimary
                    )
                }
            }
        }
    }
}

@Composable
private fun CallStackPanel(step: TraceStep) {
    if (step.callStack.isEmpty()) {
        Text("Call stack empty.", fontSize = 14.sp, color = TraceColors.TextSecondary)
        return
    }
    Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
        step.callStack.reversed().forEachIndexed { idx, frame ->
            Surface(
                shape = RoundedCornerShape(10.dp),
                color = if (idx == 0) TraceColors.CyanPrimary.copy(alpha = 0.14f) else TraceColors.CodeBg,
                border = BorderStroke(1.dp, if (idx == 0) TraceColors.CyanPrimary else TraceColors.Border),
                modifier = Modifier.fillMaxWidth()
            ) {
                Row(
                    modifier = Modifier.padding(12.dp),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Text(
                        text = "${frame.functionName}()",
                        fontSize = 14.sp,
                        fontFamily = FontFamily.Monospace,
                        fontWeight = FontWeight.Bold,
                        color = TraceColors.TextPrimary
                    )
                    Text(
                        text = "${frame.fileName}:${frame.line}",
                        fontSize = 12.sp,
                        fontFamily = FontFamily.Monospace,
                        color = TraceColors.TextSecondary
                    )
                }
            }
        }
    }
}

@Composable
private fun ConsolePanel(step: TraceStep) {
    if (step.consoleOutput.isEmpty()) {
        Text(
            text = "Abhi tak koi console output print nahi hua.",
            fontSize = 14.sp,
            color = TraceColors.TextSecondary
        )
        return
    }
    Surface(
        shape = RoundedCornerShape(10.dp),
        color = TraceColors.CodeBg,
        border = BorderStroke(1.dp, TraceColors.Border),
        modifier = Modifier.fillMaxWidth()
    ) {
        Column(
            modifier = Modifier.padding(12.dp),
            verticalArrangement = Arrangement.spacedBy(6.dp)
        ) {
            step.consoleOutput.forEach { out ->
                Text(
                    text = "> $out",
                    fontSize = 13.sp,
                    fontFamily = FontFamily.Monospace,
                    color = TraceColors.GreenSuccess
                )
            }
        }
    }
}

@Composable
private fun AskAiPanel(
    state: CodeTraceUiState,
    viewModel: CodeTraceViewModel
) {
    var input by remember { mutableStateOf("") }

    Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
        Text(
            text = if (state.explainLanguage == ExplainLanguage.HINGLISH) {
                "Is jump/step ke baare mein AI se kuch bhi poocho:"
            } else {
                "Ask AI anything about this execution jump:"
            },
            fontSize = 13.sp,
            color = TraceColors.TextSecondary
        )

        Row(
            modifier = Modifier
                .fillMaxWidth()
                .horizontalScroll(rememberScrollState()),
            horizontalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            val quickQs = if (state.explainLanguage == ExplainLanguage.HINGLISH) {
                listOf("Yahan kyun jump hua?", "Variable kaise badla?", "Koi bug hai kya?")
            } else {
                listOf("Why did it jump here?", "Explain variables here", "Any potential bug?")
            }
            quickQs.forEach { q ->
                Surface(
                    shape = RoundedCornerShape(20.dp),
                    color = TraceColors.SurfaceElevated,
                    border = BorderStroke(1.dp, TraceColors.Border),
                    modifier = Modifier
                        .clip(RoundedCornerShape(20.dp))
                        .clickable { viewModel.askAiQuestion(q) }
                ) {
                    Text(
                        text = q,
                        fontSize = 12.sp,
                        color = TraceColors.CyanPrimary,
                        modifier = Modifier.padding(horizontal = 12.dp, vertical = 8.dp)
                    )
                }
            }
        }

        state.chatMessages.forEach { msg ->
            Surface(
                shape = RoundedCornerShape(12.dp),
                color = if (msg.isUser) TraceColors.CyanPrimary.copy(alpha = 0.16f) else TraceColors.CodeBg,
                border = BorderStroke(
                    1.dp,
                    if (msg.isUser) TraceColors.CyanPrimary.copy(alpha = 0.5f) else TraceColors.Border
                ),
                modifier = Modifier.fillMaxWidth()
            ) {
                Column(modifier = Modifier.padding(12.dp)) {
                    Text(
                        text = if (msg.isUser) "You (Step ${msg.stepRef ?: "-"})" else "CodeTrace AI",
                        fontSize = 11.sp,
                        fontWeight = FontWeight.Bold,
                        color = if (msg.isUser) TraceColors.CyanPrimary else TraceColors.PurpleAi
                    )
                    Spacer(Modifier.height(4.dp))
                    Text(
                        text = msg.text,
                        fontSize = 14.sp,
                        lineHeight = 20.sp,
                        color = TraceColors.TextPrimary
                    )
                }
            }
        }

        if (state.isAskingAi) {
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                CircularProgressIndicator(modifier = Modifier.size(18.dp), strokeWidth = 2.dp, color = TraceColors.PurpleAi)
                Text("AI soch raha hai...", fontSize = 13.sp, color = TraceColors.TextSecondary)
            }
        }

        Row(
            modifier = Modifier.fillMaxWidth(),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            OutlinedTextField(
                value = input,
                onValueChange = { input = it },
                placeholder = { Text("Ask about this jump...", fontSize = 14.sp) },
                modifier = Modifier.weight(1f),
                singleLine = true,
                colors = OutlinedTextFieldDefaults.colors(
                    focusedBorderColor = TraceColors.PurpleAi,
                    unfocusedBorderColor = TraceColors.Border,
                    focusedTextColor = TraceColors.TextPrimary,
                    unfocusedTextColor = TraceColors.TextPrimary
                )
            )
            IconButton(
                onClick = {
                    if (input.isNotBlank()) {
                        viewModel.askAiQuestion(input)
                        input = ""
                    }
                },
                enabled = !state.isAskingAi && input.isNotBlank(),
                modifier = Modifier
                    .size(48.dp)
                    .clip(RoundedCornerShape(12.dp))
                    .background(TraceColors.PurpleAi)
            ) {
                Icon(Icons.AutoMirrored.Filled.Send, contentDescription = "Send", tint = Color.White)
            }
        }
    }
}

@Composable
private fun PlaybackControlBar(
    currentIndex: Int,
    totalSteps: Int,
    isPlaying: Boolean,
    onReset: () -> Unit,
    onPrev: () -> Unit,
    onPlayPause: () -> Unit,
    onNext: () -> Unit,
    onEnd: () -> Unit,
    onScrub: (Int) -> Unit
) {
    Surface(
        color = TraceColors.Surface,
        border = BorderStroke(1.dp, TraceColors.Border),
        modifier = Modifier.fillMaxWidth()
    ) {
        Column(
            modifier = Modifier.padding(horizontal = 16.dp, vertical = 8.dp),
            verticalArrangement = Arrangement.spacedBy(4.dp)
        ) {
            if (totalSteps > 1) {
                Slider(
                    value = currentIndex.toFloat(),
                    onValueChange = { onScrub(it.toInt()) },
                    valueRange = 0f..(totalSteps - 1).toFloat(),
                    steps = (totalSteps - 2).coerceAtLeast(0),
                    colors = SliderDefaults.colors(
                        thumbColor = TraceColors.CyanPrimary,
                        activeTrackColor = TraceColors.CyanPrimary,
                        inactiveTrackColor = TraceColors.Border
                    ),
                    modifier = Modifier.height(28.dp)
                )
            }

            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceEvenly,
                verticalAlignment = Alignment.CenterVertically
            ) {
                IconButton(onClick = onReset, modifier = Modifier.size(48.dp)) {
                    Icon(Icons.Default.SkipPrevious, contentDescription = "Reset", tint = TraceColors.TextPrimary)
                }
                IconButton(onClick = onPrev, enabled = currentIndex > 0, modifier = Modifier.size(48.dp)) {
                    Icon(
                        Icons.Default.FastRewind,
                        contentDescription = "Previous Step",
                        tint = if (currentIndex > 0) TraceColors.TextPrimary else TraceColors.TextSecondary.copy(alpha = 0.4f)
                    )
                }
                IconButton(
                    onClick = onPlayPause,
                    modifier = Modifier
                        .size(52.dp)
                        .clip(CircleShape)
                        .background(TraceColors.CyanPrimary)
                ) {
                    Icon(
                        imageVector = if (isPlaying) Icons.Default.Pause else Icons.Default.PlayArrow,
                        contentDescription = if (isPlaying) "Pause" else "Play",
                        tint = TraceColors.Background,
                        modifier = Modifier.size(28.dp)
                    )
                }
                IconButton(onClick = onNext, enabled = currentIndex < totalSteps - 1, modifier = Modifier.size(48.dp)) {
                    Icon(
                        Icons.Default.FastForward,
                        contentDescription = "Next Step",
                        tint = if (currentIndex < totalSteps - 1) TraceColors.TextPrimary else TraceColors.TextSecondary.copy(alpha = 0.4f)
                    )
                }
                IconButton(onClick = onEnd, modifier = Modifier.size(48.dp)) {
                    Icon(Icons.Default.SkipNext, contentDescription = "Jump to End", tint = TraceColors.TextPrimary)
                }
            }
        }
    }
}

@Composable
private fun EmptyTraceState(
    onGoToEditor: () -> Unit,
    onQuickDemo: () -> Unit,
    modifier: Modifier = Modifier
) {
    Column(
        modifier = modifier
            .fillMaxSize()
            .padding(24.dp),
        verticalArrangement = Arrangement.Center,
        horizontalAlignment = Alignment.CenterHorizontally
    ) {
        Icon(
            imageVector = Icons.Default.AccountTree,
            contentDescription = null,
            tint = TraceColors.CyanPrimary,
            modifier = Modifier.size(48.dp)
        )
        Spacer(Modifier.height(16.dp))
        Text(
            text = "Abhi koi execution jump flow active nahi hai",
            fontSize = 18.sp,
            fontWeight = FontWeight.Bold,
            color = TraceColors.TextPrimary
        )
        Spacer(Modifier.height(8.dp))
        Text(
            text = "Code tab mein apna code paste karein ya project folder load karke real jump flow start karein.",
            fontSize = 14.sp,
            color = TraceColors.TextSecondary
        )
        Spacer(Modifier.height(24.dp))
        Button(
            onClick = onQuickDemo,
            modifier = Modifier
                .fillMaxWidth()
                .height(48.dp),
            shape = RoundedCornerShape(12.dp),
            colors = ButtonDefaults.buttonColors(
                containerColor = TraceColors.CyanPrimary,
                contentColor = TraceColors.Background
            )
        ) {
            Text("Run Next.js Cross-File Jump Demo", fontWeight = FontWeight.Bold)
        }
        Spacer(Modifier.height(12.dp))
        Button(
            onClick = onGoToEditor,
            modifier = Modifier
                .fillMaxWidth()
                .height(48.dp),
            shape = RoundedCornerShape(12.dp),
            colors = ButtonDefaults.buttonColors(
                containerColor = TraceColors.SurfaceElevated,
                contentColor = TraceColors.TextPrimary
            )
        ) {
            Text("Open Code Editor")
        }
    }
}
