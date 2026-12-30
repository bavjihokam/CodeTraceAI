package com.codetrace.ai.ui

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.AccountTree
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.Code
import androidx.compose.material.icons.filled.Description
import androidx.compose.material.icons.filled.Folder
import androidx.compose.material.icons.filled.PlayCircleOutline
import androidx.compose.material.icons.filled.Settings
import androidx.compose.material3.DrawerValue
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.ModalDrawerSheet
import androidx.compose.material3.ModalNavigationDrawer
import androidx.compose.material3.NavigationBar
import androidx.compose.material3.NavigationBarItem
import androidx.compose.material3.NavigationBarItemDefaults
import androidx.compose.material3.Scaffold
import androidx.compose.material3.SnackbarHost
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.rememberDrawerState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.codetrace.ai.ui.screens.SettingsScreen
import com.codetrace.ai.ui.screens.VisualizerScreen
import com.codetrace.ai.ui.screens.WorkspaceScreen
import com.codetrace.ai.ui.theme.TraceColors
import kotlinx.coroutines.launch

@Composable
fun CodeTraceApp(viewModel: CodeTraceViewModel) {
    val state by viewModel.uiState.collectAsState()
    val snackbarHostState = remember { SnackbarHostState() }
    val drawerState = rememberDrawerState(initialValue = DrawerValue.Closed)
    val scope = rememberCoroutineScope()

    LaunchedEffect(state.snackbarMessage) {
        val msg = state.snackbarMessage
        if (!msg.isNullOrBlank()) {
            snackbarHostState.showSnackbar(msg)
            viewModel.clearSnackbar()
        }
    }

    ModalNavigationDrawer(
        drawerState = drawerState,
        drawerContent = {
            ProjectSidebarContent(
                state = state,
                viewModel = viewModel,
                onClose = { scope.launch { drawerState.close() } }
            )
        }
    ) {
        Scaffold(
            modifier = Modifier
                .fillMaxSize()
                .imePadding(),
            containerColor = TraceColors.Background,
            snackbarHost = { SnackbarHost(hostState = snackbarHostState) },
            bottomBar = {
                NavigationBar(containerColor = TraceColors.Surface) {
                    NavigationBarItem(
                        selected = state.activeTab == AppTab.WORKSPACE,
                        onClick = { viewModel.selectTab(AppTab.WORKSPACE) },
                        icon = { Icon(Icons.Default.Code, contentDescription = "Code") },
                        label = { Text("Code") },
                        colors = NavigationBarItemDefaults.colors(
                            selectedIconColor = TraceColors.CyanPrimary,
                            selectedTextColor = TraceColors.CyanPrimary,
                            indicatorColor = TraceColors.CyanPrimary.copy(alpha = 0.16f),
                            unselectedIconColor = TraceColors.TextSecondary,
                            unselectedTextColor = TraceColors.TextSecondary
                        )
                    )
                    NavigationBarItem(
                        selected = state.activeTab == AppTab.VISUALIZER,
                        onClick = { viewModel.selectTab(AppTab.VISUALIZER) },
                        icon = { Icon(Icons.Default.PlayCircleOutline, contentDescription = "Trace") },
                        label = { Text("Trace") },
                        colors = NavigationBarItemDefaults.colors(
                            selectedIconColor = TraceColors.CyanPrimary,
                            selectedTextColor = TraceColors.CyanPrimary,
                            indicatorColor = TraceColors.CyanPrimary.copy(alpha = 0.16f),
                            unselectedIconColor = TraceColors.TextSecondary,
                            unselectedTextColor = TraceColors.TextSecondary
                        )
                    )
                    NavigationBarItem(
                        selected = state.activeTab == AppTab.SETTINGS,
                        onClick = { viewModel.selectTab(AppTab.SETTINGS) },
                        icon = { Icon(Icons.Default.Settings, contentDescription = "Settings") },
                        label = { Text("Settings") },
                        colors = NavigationBarItemDefaults.colors(
                            selectedIconColor = TraceColors.CyanPrimary,
                            selectedTextColor = TraceColors.CyanPrimary,
                            indicatorColor = TraceColors.CyanPrimary.copy(alpha = 0.16f),
                            unselectedIconColor = TraceColors.TextSecondary,
                            unselectedTextColor = TraceColors.TextSecondary
                        )
                    )
                }
            }
        ) { innerPadding ->
            val contentMod = Modifier.padding(innerPadding)
            val openSidebar = { scope.launch { drawerState.open() }; Unit }
            when (state.activeTab) {
                AppTab.WORKSPACE -> WorkspaceScreen(
                    state = state,
                    viewModel = viewModel,
                    onOpenSidebar = openSidebar,
                    modifier = contentMod
                )
                AppTab.VISUALIZER -> VisualizerScreen(
                    state = state,
                    viewModel = viewModel,
                    onOpenSidebar = openSidebar,
                    modifier = contentMod
                )
                AppTab.SETTINGS -> SettingsScreen(
                    state = state,
                    viewModel = viewModel,
                    modifier = contentMod
                )
            }
        }
    }
}

@Composable
private fun ProjectSidebarContent(
    state: CodeTraceUiState,
    viewModel: CodeTraceViewModel,
    onClose: () -> Unit
) {
    ModalDrawerSheet(
        drawerContainerColor = TraceColors.Surface,
        modifier = Modifier
            .width(304.dp)
            .fillMaxHeight()
    ) {
        Column(
            modifier = Modifier
                .fillMaxSize()
                .statusBarsPadding()
                .navigationBarsPadding()
                .verticalScroll(rememberScrollState())
                .padding(16.dp),
            verticalArrangement = Arrangement.spacedBy(14.dp)
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.SpaceBetween
            ) {
                Text(
                    text = "Projects & Stack",
                    fontSize = 18.sp,
                    fontWeight = FontWeight.Bold,
                    color = TraceColors.TextPrimary
                )
                IconButton(onClick = onClose, modifier = Modifier.size(40.dp)) {
                    Icon(Icons.Default.Close, contentDescription = "Close", tint = TraceColors.TextSecondary)
                }
            }

            // 1. Saved Projects Stack (persisted across launches!)
            Text(
                text = "SAVED PROJECTS (${state.savedProjects.size})",
                fontSize = 11.sp,
                fontWeight = FontWeight.Bold,
                color = TraceColors.CyanPrimary
            )
            if (state.savedProjects.isEmpty()) {
                Text(
                    text = "Koi project folder open karein — woh yahan sidebar stack mein save ho jayega.",
                    fontSize = 13.sp,
                    color = TraceColors.TextSecondary
                )
            } else {
                Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    state.savedProjects.forEach { proj ->
                        val isActive = proj.id == state.activeSavedProjectId
                        Surface(
                            shape = RoundedCornerShape(12.dp),
                            color = if (isActive) TraceColors.CyanPrimary.copy(alpha = 0.16f) else TraceColors.SurfaceElevated,
                            border = BorderStroke(
                                1.dp,
                                if (isActive) TraceColors.CyanPrimary else TraceColors.Border
                            ),
                            modifier = Modifier
                                .fillMaxWidth()
                                .clip(RoundedCornerShape(12.dp))
                                .clickable {
                                    viewModel.openSavedProject(proj)
                                    viewModel.selectTab(AppTab.WORKSPACE)
                                    onClose()
                                }
                        ) {
                            Row(
                                modifier = Modifier.padding(horizontal = 12.dp, vertical = 10.dp),
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                Icon(
                                    imageVector = Icons.Default.Folder,
                                    contentDescription = null,
                                    tint = if (isActive) TraceColors.CyanPrimary else TraceColors.AmberHighlight,
                                    modifier = Modifier.size(20.dp)
                                )
                                Spacer(Modifier.width(10.dp))
                                Column(modifier = Modifier.weight(1f)) {
                                    Text(
                                        text = proj.name,
                                        fontSize = 13.sp,
                                        fontWeight = FontWeight.SemiBold,
                                        color = TraceColors.TextPrimary,
                                        maxLines = 1,
                                        overflow = TextOverflow.Ellipsis
                                    )
                                    Text(
                                        text = "${proj.fileCount} files",
                                        fontSize = 11.sp,
                                        color = TraceColors.TextSecondary
                                    )
                                }
                                IconButton(
                                    onClick = { viewModel.removeSavedProject(proj.id) },
                                    modifier = Modifier.size(32.dp)
                                ) {
                                    Icon(
                                        imageVector = Icons.Default.Close,
                                        contentDescription = "Remove",
                                        tint = TraceColors.TextSecondary,
                                        modifier = Modifier.size(16.dp)
                                    )
                                }
                            }
                        }
                    }
                }
            }

            // 2. Current Project Files grouped by Folder
            if (state.projectFiles.isNotEmpty()) {
                HorizontalDivider(color = TraceColors.Border)
                Text(
                    text = "PROJECT FOLDERS & FILES (${state.projectFiles.size})",
                    fontSize = 11.sp,
                    fontWeight = FontWeight.Bold,
                    color = TraceColors.PurpleAi
                )
                val grouped = state.projectFiles.groupBy { file ->
                    if (file.path.contains('/')) file.path.substringBeforeLast('/') else "/"
                }
                Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    grouped.forEach { (folder, filesInFolder) ->
                        Text(
                            text = "📁 $folder",
                            fontSize = 12.sp,
                            fontWeight = FontWeight.Bold,
                            color = TraceColors.AmberHighlight,
                            fontFamily = FontFamily.Monospace
                        )
                        filesInFolder.forEach { file ->
                            val isSel = file.path == state.activeProjectFilePath
                            Surface(
                                shape = RoundedCornerShape(8.dp),
                                color = if (isSel) TraceColors.PurpleAi.copy(alpha = 0.2f) else TraceColors.CodeBg,
                                border = BorderStroke(1.dp, if (isSel) TraceColors.PurpleAi else TraceColors.Border),
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .clip(RoundedCornerShape(8.dp))
                                    .clickable {
                                        viewModel.selectProjectFile(file.path)
                                        viewModel.selectTab(AppTab.WORKSPACE)
                                        onClose()
                                    }
                            ) {
                                Row(
                                    modifier = Modifier.padding(horizontal = 10.dp, vertical = 8.dp),
                                    verticalAlignment = Alignment.CenterVertically,
                                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                                ) {
                                    Icon(
                                        imageVector = Icons.Default.Description,
                                        contentDescription = null,
                                        tint = if (isSel) TraceColors.PurpleAi else TraceColors.TextSecondary,
                                        modifier = Modifier.size(16.dp)
                                    )
                                    Text(
                                        text = file.name,
                                        fontSize = 13.sp,
                                        fontFamily = FontFamily.Monospace,
                                        color = TraceColors.TextPrimary,
                                        maxLines = 1,
                                        overflow = TextOverflow.Ellipsis
                                    )
                                }
                            }
                        }
                    }
                }
            }

            // 3. Live Line-by-Line Jump Stack (quick jump from sidebar!)
            val trace = state.currentTrace
            if (trace != null && trace.steps.isNotEmpty()) {
                HorizontalDivider(color = TraceColors.Border)
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(6.dp)
                ) {
                    Icon(
                        imageVector = Icons.Default.AccountTree,
                        contentDescription = null,
                        tint = TraceColors.GreenSuccess,
                        modifier = Modifier.size(16.dp)
                    )
                    Text(
                        text = "EXECUTION JUMP STACK (${trace.steps.size})",
                        fontSize = 11.sp,
                        fontWeight = FontWeight.Bold,
                        color = TraceColors.GreenSuccess
                    )
                }
                Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                    trace.steps.forEachIndexed { idx, s ->
                        val isCur = idx == state.currentStepIndex
                        Surface(
                            shape = RoundedCornerShape(8.dp),
                            color = if (isCur) TraceColors.GreenSuccess.copy(alpha = 0.2f) else TraceColors.CodeBg,
                            border = BorderStroke(1.dp, if (isCur) TraceColors.GreenSuccess else TraceColors.Border),
                            modifier = Modifier
                                .fillMaxWidth()
                                .clip(RoundedCornerShape(8.dp))
                                .clickable {
                                    viewModel.jumpToStep(idx)
                                    viewModel.selectTab(AppTab.VISUALIZER)
                                    onClose()
                                }
                        ) {
                            Column(modifier = Modifier.padding(horizontal = 10.dp, vertical = 7.dp)) {
                                Text(
                                    text = "#${s.stepNumber} • ${s.jumpType.badge} • ${s.fileName}:${s.line}",
                                    fontSize = 11.sp,
                                    fontFamily = FontFamily.Monospace,
                                    fontWeight = FontWeight.Bold,
                                    color = if (isCur) TraceColors.GreenSuccess else TraceColors.CyanPrimary,
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis
                                )
                                Text(
                                    text = s.actionTitle,
                                    fontSize = 12.sp,
                                    color = TraceColors.TextSecondary,
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis
                                )
                            }
                        }
                    }
                }
            }
            Spacer(Modifier.height(12.dp))
        }
    }
}
