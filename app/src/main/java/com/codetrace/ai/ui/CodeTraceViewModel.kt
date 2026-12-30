package com.codetrace.ai.ui

import android.content.Context
import android.net.Uri
import android.provider.DocumentsContract
import com.codetrace.ai.data.SampleProjects
import com.codetrace.ai.data.SavedProjectEntry
import com.codetrace.ai.data.SavedProjectsStore
import com.codetrace.ai.data.SettingsStore
import com.codetrace.ai.engine.AiTraceClient
import com.codetrace.ai.engine.EventDetector
import com.codetrace.ai.engine.LocalTraceEngine
import com.codetrace.ai.engine.VoiceExplainer
import com.codetrace.ai.model.AiConfig
import com.codetrace.ai.model.ChatMessage
import com.codetrace.ai.model.DetectedEvent
import com.codetrace.ai.model.ExecutionTrace
import com.codetrace.ai.model.ExplainLanguage
import com.codetrace.ai.model.ProgrammingLanguage
import com.codetrace.ai.model.ProjectFile
import com.codetrace.ai.model.WorkspaceMode
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

enum class AppTab(val label: String) {
    WORKSPACE("Code"),
    VISUALIZER("Trace"),
    SETTINGS("Settings")
}

data class CodeTraceUiState(
    val activeTab: AppTab = AppTab.WORKSPACE,
    val workspaceMode: WorkspaceMode = WorkspaceMode.SINGLE_EDITOR,
    val selectedLanguage: ProgrammingLanguage = ProgrammingLanguage.JAVASCRIPT,
    val explainLanguage: ExplainLanguage = ExplainLanguage.HINGLISH,
    val editorCode: String = SampleProjects.sampleCodeFor(ProgrammingLanguage.JAVASCRIPT),
    val projectFiles: List<ProjectFile> = emptyList(),
    val activeProjectFilePath: String? = null,
    val loadedFolderLabel: String? = null,
    val savedProjects: List<SavedProjectEntry> = emptyList(),
    val activeSavedProjectId: String? = null,
    val detectedEvents: List<DetectedEvent> = emptyList(),
    val activeEventTitle: String = "App Start / Initial Load",
    val currentTrace: ExecutionTrace? = null,
    val currentStepIndex: Int = 0,
    val isPlaying: Boolean = false,
    val playbackSpeedMs: Long = 1500L,
    val breakpoints: Set<String> = emptySet(),
    val isTracing: Boolean = false,
    val tracingStatus: String? = null,
    val lastAiError: String? = null,
    val chatMessages: List<ChatMessage> = emptyList(),
    val isAskingAi: Boolean = false,
    val isDeepExplaining: Boolean = false,
    val deepExplanationText: String? = null,
    val deepExplanationStepNumber: Int? = null,
    val isSpeaking: Boolean = false,
    val aiConfig: AiConfig = AiConfig(),
    val isTestingConnection: Boolean = false,
    val connectionTestResult: String? = null,
    val availableModels: List<String> = emptyList(),
    val isFetchingModels: Boolean = false,
    val modelsFetchStatus: String? = null,
    val snackbarMessage: String? = null
)

class CodeTraceViewModel(private val appContext: Context) {

    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.Main)
    private val settingsStore = SettingsStore(appContext)
    private val savedProjectsStore = SavedProjectsStore(appContext)
    private val aiClient = AiTraceClient()
    private val voiceExplainer = VoiceExplainer(appContext)
    private var playJob: Job? = null

    private val initialConfig = settingsStore.load()
    private val initialSavedProjects = savedProjectsStore.loadAll()

    private val _uiState = MutableStateFlow(
        CodeTraceUiState(
            explainLanguage = initialConfig.defaultExplainLang,
            aiConfig = initialConfig,
            savedProjects = initialSavedProjects
        )
    )
    val uiState: StateFlow<CodeTraceUiState> = _uiState.asStateFlow()

    init {
        refreshDetectedEvents()
        scope.launch {
            voiceExplainer.isSpeaking.collect { speaking ->
                _uiState.update { it.copy(isSpeaking = speaking) }
            }
        }
    }

    private fun refreshDetectedEvents() {
        val state = _uiState.value
        val files = currentFilesForTrace(state)
        val events = EventDetector.detectEvents(files)
        _uiState.update { it.copy(detectedEvents = events) }
    }

    fun release() {
        pausePlayback()
        voiceExplainer.shutdown()
    }

    fun selectTab(tab: AppTab) {
        if (tab != AppTab.VISUALIZER) pausePlayback()
        _uiState.update { it.copy(activeTab = tab) }
    }

    fun setWorkspaceMode(mode: WorkspaceMode) {
        _uiState.update { it.copy(workspaceMode = mode) }
    }

    fun selectLanguage(language: ProgrammingLanguage) {
        _uiState.update {
            it.copy(
                selectedLanguage = language,
                editorCode = SampleProjects.sampleCodeFor(language)
            )
        }
        refreshDetectedEvents()
    }

    fun updateEditorCode(code: String) {
        _uiState.update { state ->
            if (state.workspaceMode == WorkspaceMode.PROJECT_FOLDER && state.activeProjectFilePath != null) {
                val updatedFiles = state.projectFiles.map { file ->
                    if (file.path == state.activeProjectFilePath) file.copy(content = code) else file
                }
                state.copy(editorCode = code, projectFiles = updatedFiles)
            } else {
                state.copy(editorCode = code)
            }
        }
        refreshDetectedEvents()
    }

    fun toggleExplainLanguage() {
        _uiState.update { state ->
            val next = if (state.explainLanguage == ExplainLanguage.HINGLISH) {
                ExplainLanguage.ENGLISH
            } else {
                ExplainLanguage.HINGLISH
            }
            val updatedConfig = state.aiConfig.copy(defaultExplainLang = next)
            settingsStore.save(updatedConfig)
            state.copy(explainLanguage = next, aiConfig = updatedConfig)
        }
    }

    fun loadDemoNextJsProject() {
        val demo = SampleProjects.demoNextJsProject()
        val demoEntry = SavedProjectEntry(
            id = "demo_nextjs_multifolder",
            name = "Next.js Checkout (4 folders)",
            isDemo = true,
            fileCount = demo.size
        )
        val updatedSaved = savedProjectsStore.saveOrUpdate(demoEntry)
        _uiState.update {
            it.copy(
                workspaceMode = WorkspaceMode.PROJECT_FOLDER,
                selectedLanguage = ProgrammingLanguage.NEXTJS,
                projectFiles = demo,
                activeProjectFilePath = demo.first().path,
                editorCode = demo.first().content,
                loadedFolderLabel = "Demo: Next.js (${demo.size} files, 4 folders)",
                savedProjects = updatedSaved,
                activeSavedProjectId = demoEntry.id,
                snackbarMessage = "Next.js multi-folder project loaded & saved in sidebar!"
            )
        }
        refreshDetectedEvents()
    }

    fun openSavedProject(entry: SavedProjectEntry) {
        if (entry.isDemo) {
            loadDemoNextJsProject()
            return
        }
        val uriStr = entry.treeUri ?: return
        val uri = runCatching { Uri.parse(uriStr) }.getOrNull() ?: return
        loadProjectFromTreeUri(uri, customName = entry.name)
    }

    fun removeSavedProject(id: String) {
        val updated = savedProjectsStore.remove(id)
        _uiState.update {
            it.copy(
                savedProjects = updated,
                activeSavedProjectId = if (it.activeSavedProjectId == id) null else it.activeSavedProjectId
            )
        }
    }

    fun selectProjectFile(path: String) {
        val file = _uiState.value.projectFiles.firstOrNull { it.path == path } ?: return
        _uiState.update {
            it.copy(
                activeProjectFilePath = file.path,
                editorCode = file.content,
                selectedLanguage = file.language
            )
        }
    }

    fun loadProjectFromTreeUri(treeUri: Uri, customName: String? = null) {
        scope.launch {
            _uiState.update { it.copy(isTracing = true, tracingStatus = "Scanning project folders & files...") }
            val folderName = customName ?: extractFolderName(treeUri)
            val files = withContext(Dispatchers.IO) {
                readProjectFilesFromTree(appContext, treeUri)
            }
            if (files.isEmpty()) {
                _uiState.update {
                    it.copy(
                        isTracing = false,
                        tracingStatus = null,
                        snackbarMessage = "Koi supported code file (.js, .jsx, .py, .kt, .java, .cpp) nahi mili."
                    )
                }
            } else {
                val first = files.first()
                val isNextJs = files.any {
                    it.path.contains("app/", ignoreCase = true) ||
                        it.path.contains("pages/", ignoreCase = true) ||
                        it.name.endsWith(".jsx")
                }
                val entry = SavedProjectEntry(
                    id = treeUri.toString(),
                    name = folderName,
                    treeUri = treeUri.toString(),
                    isDemo = false,
                    fileCount = files.size
                )
                val updatedSaved = savedProjectsStore.saveOrUpdate(entry)
                _uiState.update {
                    it.copy(
                        isTracing = false,
                        tracingStatus = null,
                        workspaceMode = WorkspaceMode.PROJECT_FOLDER,
                        projectFiles = files,
                        activeProjectFilePath = first.path,
                        editorCode = first.content,
                        selectedLanguage = if (isNextJs) ProgrammingLanguage.NEXTJS else first.language,
                        loadedFolderLabel = "$folderName (${files.size} files)",
                        savedProjects = updatedSaved,
                        activeSavedProjectId = entry.id,
                        snackbarMessage = "$folderName (${files.size} files) sidebar mein save ho gaya!"
                    )
                }
                refreshDetectedEvents()
            }
        }
    }

    fun runOfflineTrace(triggerEvent: DetectedEvent? = null) {
        pausePlayback()
        voiceExplainer.stop()
        val state = _uiState.value
        val files = currentFilesForTrace(state)
        if (files.isEmpty()) {
            _uiState.update { it.copy(snackbarMessage = "Pehle code likhein ya project folder load karein.") }
            return
        }
        val trace = LocalTraceEngine.trace(
            files = files,
            primaryLanguage = state.selectedLanguage,
            entryFilePath = state.activeProjectFilePath ?: files.first().path,
            triggerEvent = triggerEvent
        )
        _uiState.update {
            it.copy(
                currentTrace = trace,
                currentStepIndex = 0,
                activeTab = AppTab.VISUALIZER,
                activeEventTitle = triggerEvent?.title ?: "App Start / Initial Load",
                deepExplanationText = null,
                deepExplanationStepNumber = null,
                chatMessages = emptyList(),
                snackbarMessage = "Event trace ready (${trace.steps.size} steps)"
            )
        }
    }

    fun runAiTrace(
        triggerEvent: DetectedEvent? = null,
        customEventDescription: String? = null
    ) {
        pausePlayback()
        voiceExplainer.stop()
        val state = _uiState.value
        val files = currentFilesForTrace(state)
        if (files.isEmpty()) {
            _uiState.update { it.copy(snackbarMessage = "Pehle code likhein ya project folder load karein.") }
            return
        }
        val eventLabel = customEventDescription?.trim()?.takeIf { it.isNotEmpty() }
            ?: triggerEvent?.title
            ?: "App Start / Initial Load"

        scope.launch {
            _uiState.update {
                it.copy(
                    isTracing = true,
                    lastAiError = null,
                    tracingStatus = "Event \"$eventLabel\" trace ho raha hai (${state.aiConfig.model})..."
                )
            }
            val result = aiClient.generateExecutionTrace(
                config = state.aiConfig,
                files = files,
                language = state.selectedLanguage,
                entryFilePath = state.activeProjectFilePath ?: files.first().path,
                triggerEvent = triggerEvent,
                customEventDescription = customEventDescription?.trim()?.takeIf { it.isNotEmpty() }
            )
            result.onSuccess { trace ->
                _uiState.update {
                    it.copy(
                        isTracing = false,
                        tracingStatus = null,
                        lastAiError = null,
                        currentTrace = trace,
                        currentStepIndex = 0,
                        activeTab = AppTab.VISUALIZER,
                        activeEventTitle = eventLabel,
                        deepExplanationText = null,
                        deepExplanationStepNumber = null,
                        chatMessages = emptyList(),
                        snackbarMessage = "Event \"$eventLabel\" traced (${trace.steps.size} steps)!"
                    )
                }
            }.onFailure { err ->
                val msg = err.message ?: "Unknown AI error"
                _uiState.update {
                    it.copy(
                        isTracing = false,
                        tracingStatus = null,
                        lastAiError = msg,
                        snackbarMessage = "AI Error: ${msg.take(70)}"
                    )
                }
            }
        }
    }

    fun clearAiError() {
        _uiState.update { it.copy(lastAiError = null) }
    }

    fun nextStep() {
        val trace = _uiState.value.currentTrace ?: return
        val maxIdx = (trace.steps.size - 1).coerceAtLeast(0)
        voiceExplainer.stop()
        _uiState.update {
            it.copy(
                currentStepIndex = (it.currentStepIndex + 1).coerceAtMost(maxIdx),
                deepExplanationText = null,
                deepExplanationStepNumber = null
            )
        }
    }

    fun prevStep() {
        voiceExplainer.stop()
        _uiState.update {
            it.copy(
                currentStepIndex = (it.currentStepIndex - 1).coerceAtLeast(0),
                deepExplanationText = null,
                deepExplanationStepNumber = null
            )
        }
    }

    fun resetSteps() {
        pausePlayback()
        voiceExplainer.stop()
        _uiState.update {
            it.copy(
                currentStepIndex = 0,
                deepExplanationText = null,
                deepExplanationStepNumber = null
            )
        }
    }

    fun jumpToEnd() {
        pausePlayback()
        voiceExplainer.stop()
        val trace = _uiState.value.currentTrace ?: return
        _uiState.update {
            it.copy(
                currentStepIndex = (trace.steps.size - 1).coerceAtLeast(0),
                deepExplanationText = null,
                deepExplanationStepNumber = null
            )
        }
    }

    fun jumpToStep(index: Int) {
        val trace = _uiState.value.currentTrace ?: return
        val safe = index.coerceIn(0, (trace.steps.size - 1).coerceAtLeast(0))
        voiceExplainer.stop()
        _uiState.update {
            it.copy(
                currentStepIndex = safe,
                deepExplanationText = null,
                deepExplanationStepNumber = null
            )
        }
    }

    fun speakCurrentStepQuick() {
        val state = _uiState.value
        if (state.isSpeaking) {
            voiceExplainer.stop()
            return
        }
        val step = state.currentTrace?.steps?.getOrNull(state.currentStepIndex) ?: return
        pausePlayback()
        val textToSpeak = state.deepExplanationText
            ?.takeIf { state.deepExplanationStepNumber == step.stepNumber }
            ?: step.explanation(state.explainLanguage)
        voiceExplainer.speak(textToSpeak, state.explainLanguage)
    }

    fun stopSpeaking() {
        voiceExplainer.stop()
    }

    fun deepExplainAndSpeakCurrentStep() {
        pausePlayback()
        voiceExplainer.stop()
        val state = _uiState.value
        val trace = state.currentTrace ?: return
        val step = trace.steps.getOrNull(state.currentStepIndex) ?: return

        scope.launch {
            _uiState.update {
                it.copy(
                    isDeepExplaining = true,
                    deepExplanationText = null,
                    deepExplanationStepNumber = step.stepNumber
                )
            }
            val result = aiClient.deepExplainStep(
                config = state.aiConfig,
                trace = trace,
                currentStep = step,
                explainLang = state.explainLanguage
            )
            val explanation = result.getOrElse { err ->
                if (state.explainLanguage == ExplainLanguage.HINGLISH) {
                    "Line ${step.line} par ${step.actionTitle} hua. ${step.explanationHinglish} (AI deep mode error: ${err.message?.take(60)})"
                } else {
                    "On line ${step.line}, ${step.actionTitle} executed. ${step.explanationEnglish} (AI deep mode error: ${err.message?.take(60)})"
                }
            }
            _uiState.update {
                it.copy(
                    isDeepExplaining = false,
                    deepExplanationText = explanation,
                    deepExplanationStepNumber = step.stepNumber
                )
            }
            voiceExplainer.speak(explanation, state.explainLanguage)
        }
    }

    fun togglePlayPause() {
        if (_uiState.value.isPlaying) {
            pausePlayback()
        } else {
            startPlayback()
        }
    }

    private fun startPlayback() {
        val trace = _uiState.value.currentTrace ?: return
        if (trace.steps.isEmpty()) return
        if (_uiState.value.currentStepIndex >= trace.steps.lastIndex) {
            _uiState.update { it.copy(currentStepIndex = 0) }
        }
        _uiState.update { it.copy(isPlaying = true) }
        playJob?.cancel()
        playJob = scope.launch {
            while (_uiState.value.isPlaying) {
                delay(_uiState.value.playbackSpeedMs)
                val state = _uiState.value
                val steps = state.currentTrace?.steps ?: break
                if (state.currentStepIndex >= steps.lastIndex) {
                    _uiState.update { it.copy(isPlaying = false) }
                    break
                }
                val nextIdx = state.currentStepIndex + 1
                val nextStep = steps[nextIdx]
                val bpKey = "${nextStep.fileName}:${nextStep.line}"
                _uiState.update { it.copy(currentStepIndex = nextIdx) }
                if (bpKey in state.breakpoints) {
                    _uiState.update {
                        it.copy(
                            isPlaying = false,
                            snackbarMessage = "Breakpoint hit at ${nextStep.fileName}:${nextStep.line}"
                        )
                    }
                    break
                }
            }
        }
    }

    fun pausePlayback() {
        playJob?.cancel()
        playJob = null
        _uiState.update { it.copy(isPlaying = false) }
    }

    fun cyclePlaybackSpeed() {
        _uiState.update { state ->
            val next = when (state.playbackSpeedMs) {
                1500L -> 800L
                800L -> 2500L
                else -> 1500L
            }
            state.copy(playbackSpeedMs = next)
        }
    }

    fun toggleBreakpoint(fileName: String, line: Int) {
        val key = "$fileName:$line"
        _uiState.update { state ->
            val next = if (key in state.breakpoints) state.breakpoints - key else state.breakpoints + key
            state.copy(breakpoints = next)
        }
    }

    fun askAiQuestion(question: String) {
        val trimmed = question.trim()
        if (trimmed.isEmpty()) return
        val state = _uiState.value
        val trace = state.currentTrace ?: return
        val step = trace.steps.getOrNull(state.currentStepIndex) ?: return

        val userMsg = ChatMessage(isUser = true, text = trimmed, stepRef = step.stepNumber)
        _uiState.update { it.copy(chatMessages = it.chatMessages + userMsg, isAskingAi = true) }

        scope.launch {
            val res = aiClient.askAboutStep(
                config = state.aiConfig,
                trace = trace,
                currentStep = step,
                question = trimmed,
                explainLang = state.explainLanguage
            )
            val replyText = res.getOrElse { err ->
                if (state.explainLanguage == ExplainLanguage.HINGLISH) {
                    "AI se connect nahi ho paya (${err.message?.take(60)}). Settings mein FreeLLMAPI ya API Key check karein. Is step par line ${step.line} execute hui: ${step.explanationHinglish}"
                } else {
                    "Could not reach AI (${err.message?.take(60)}). Check Settings. On line ${step.line}: ${step.explanationEnglish}"
                }
            }
            val aiMsg = ChatMessage(isUser = false, text = replyText, stepRef = step.stepNumber)
            _uiState.update { it.copy(chatMessages = it.chatMessages + aiMsg, isAskingAi = false) }
        }
    }

    fun updateAiConfig(newConfig: AiConfig) {
        settingsStore.save(newConfig)
        _uiState.update {
            it.copy(
                aiConfig = newConfig,
                explainLanguage = newConfig.defaultExplainLang,
                snackbarMessage = "Settings saved!"
            )
        }
    }

    fun testAiConnection(config: AiConfig) {
        settingsStore.save(config)
        _uiState.update { it.copy(aiConfig = config, isTestingConnection = true, connectionTestResult = null) }
        scope.launch {
            val res = aiClient.testConnection(config)
            _uiState.update {
                it.copy(
                    isTestingConnection = false,
                    connectionTestResult = res.fold(
                        onSuccess = { msg -> "SUCCESS: $msg" },
                        onFailure = { err -> "ERROR: ${err.message}" }
                    )
                )
            }
        }
    }

    fun fetchModels(baseUrl: String, apiKey: String) {
        if (baseUrl.isBlank()) return
        val needsKey = !baseUrl.contains("127.0.0.1") && !baseUrl.contains("localhost")
        if (needsKey && apiKey.trim().length < 10) return

        scope.launch {
            _uiState.update {
                it.copy(
                    isFetchingModels = true,
                    modelsFetchStatus = "Models fetch ho rahe hain..."
                )
            }
            val res = aiClient.fetchAvailableModels(baseUrl, apiKey)
            res.onSuccess { list ->
                _uiState.update {
                    it.copy(
                        isFetchingModels = false,
                        availableModels = list,
                        modelsFetchStatus = "${list.size} live models mil gaye — neeche se select karein"
                    )
                }
            }.onFailure { err ->
                _uiState.update {
                    it.copy(
                        isFetchingModels = false,
                        modelsFetchStatus = "Models fetch error: ${err.message?.take(70)}"
                    )
                }
            }
        }
    }

    fun clearSnackbar() {
        _uiState.update { it.copy(snackbarMessage = null) }
    }

    private fun currentFilesForTrace(state: CodeTraceUiState): List<ProjectFile> {
        return if (state.workspaceMode == WorkspaceMode.PROJECT_FOLDER && state.projectFiles.isNotEmpty()) {
            state.projectFiles
        } else {
            val code = state.editorCode.trim()
            if (code.isEmpty()) emptyList()
            else listOf(
                ProjectFile(
                    path = state.selectedLanguage.defaultFileName,
                    name = state.selectedLanguage.defaultFileName,
                    content = state.editorCode,
                    language = state.selectedLanguage
                )
            )
        }
    }

    private fun extractFolderName(treeUri: Uri): String {
        val docId = runCatching { DocumentsContract.getTreeDocumentId(treeUri) }.getOrNull().orEmpty()
        return docId.substringAfterLast(':').substringAfterLast('/').ifBlank { "Project Folder" }
    }

    private fun readProjectFilesFromTree(context: Context, treeUri: Uri): List<ProjectFile> {
        val supportedExt = setOf("js", "jsx", "mjs", "cjs", "py", "kt", "java", "cpp", "c", "h", "hpp")
        val ignoreDirs = setOf(
            "node_modules", ".git", ".next", "build", "dist", "out",
            ".gradle", "__pycache__", "public", ".vercel", "coverage"
        )
        val ignoreFiles = setOf(
            "next.config.js", "next.config.mjs", "postcss.config.js", "postcss.config.mjs",
            "tailwind.config.js", "tailwind.config.mjs", "eslint.config.mjs", "eslint.config.js"
        )
        val collected = mutableListOf<ProjectFile>()

        fun walk(parentDocId: String, prefix: String, depth: Int) {
            if (depth > 6 || collected.size >= 45) return
            val childrenUri = DocumentsContract.buildChildDocumentsUriUsingTree(treeUri, parentDocId)
            val projection = arrayOf(
                DocumentsContract.Document.COLUMN_DOCUMENT_ID,
                DocumentsContract.Document.COLUMN_DISPLAY_NAME,
                DocumentsContract.Document.COLUMN_MIME_TYPE
            )
            context.contentResolver.query(childrenUri, projection, null, null, null)?.use { cursor ->
                while (cursor.moveToNext() && collected.size < 45) {
                    val docId = cursor.getString(0) ?: continue
                    val name = cursor.getString(1) ?: continue
                    val mime = cursor.getString(2) ?: ""
                    val relPath = if (prefix.isEmpty()) name else "$prefix/$name"
                    if (mime == DocumentsContract.Document.MIME_TYPE_DIR) {
                        if (name !in ignoreDirs && !name.startsWith(".")) {
                            walk(docId, relPath, depth + 1)
                        }
                    } else {
                        val ext = name.substringAfterLast('.', "").lowercase()
                        if (ext in supportedExt && name.lowercase() !in ignoreFiles) {
                            val fileUri = DocumentsContract.buildDocumentUriUsingTree(treeUri, docId)
                            val content = runCatching {
                                context.contentResolver.openInputStream(fileUri)?.bufferedReader()?.use {
                                    it.readText().take(9000)
                                }
                            }.getOrNull()
                            if (!content.isNullOrBlank()) {
                                collected.add(ProjectFile(path = relPath, name = name, content = content))
                            }
                        }
                    }
                }
            }
        }

        val rootDocId = DocumentsContract.getTreeDocumentId(treeUri)
        walk(rootDocId, "", 0)

        // Prioritize real entry & cross-folder files (Next.js app/page, actions, api/route, components, lib)
        return collected.sortedBy { f ->
            val p = f.path.lowercase()
            when {
                p == "app/page.jsx" || p == "app/page.js" || p == "src/app/page.jsx" || p == "src/app/page.js" -> 0
                p.endsWith("/page.jsx") || p.endsWith("/page.js") || p.endsWith("pages/index.js") || p.endsWith("pages/index.jsx") -> 1
                p.endsWith("main.kt") || p.endsWith("main.py") || p.endsWith("main.java") || p.endsWith("main.cpp") || p == "index.js" -> 2
                p.contains("actions") || p.contains("/api/") -> 3
                p.contains("components/") -> 4
                p.contains("lib/") || p.contains("utils/") -> 5
                else -> 10
            }
        }
    }
}
