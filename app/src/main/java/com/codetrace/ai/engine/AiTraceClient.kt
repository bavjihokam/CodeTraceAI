package com.codetrace.ai.engine

import com.codetrace.ai.model.AiConfig
import com.codetrace.ai.model.DetectedEvent
import com.codetrace.ai.model.EventTriggerType
import com.codetrace.ai.model.ExecutionTrace
import com.codetrace.ai.model.ExplainLanguage
import com.codetrace.ai.model.JumpType
import com.codetrace.ai.model.ProgrammingLanguage
import com.codetrace.ai.model.ProjectFile
import com.codetrace.ai.model.StackFrame
import com.codetrace.ai.model.TraceStep
import com.codetrace.ai.model.VariableState
import com.google.gson.Gson
import com.google.gson.JsonArray
import com.google.gson.JsonObject
import com.google.gson.JsonParser
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import okhttp3.MediaType.Companion.toMediaType
import okhttp3.OkHttpClient
import okhttp3.Request
import okhttp3.RequestBody.Companion.toRequestBody
import java.util.concurrent.TimeUnit

class AiTraceClient {

    private val client = OkHttpClient.Builder()
        .connectTimeout(20, TimeUnit.SECONDS)
        .readTimeout(90, TimeUnit.SECONDS)
        .writeTimeout(30, TimeUnit.SECONDS)
        .build()

    private val gson = Gson()
    private val jsonMedia = "application/json; charset=utf-8".toMediaType()

    suspend fun testConnection(config: AiConfig): Result<String> = withContext(Dispatchers.IO) {
        runCatching {
            val start = System.currentTimeMillis()
            val reply = sendChatCompletion(
                config = config,
                systemPrompt = "You are a connectivity test. Reply with OK.",
                userPrompt = "Reply OK",
                maxTokens = 128
            )
            val ms = System.currentTimeMillis() - start
            "Connected (${ms}ms): ${reply.take(40)}"
        }
    }

    suspend fun fetchAvailableModels(baseUrl: String, apiKey: String): Result<List<String>> =
        withContext(Dispatchers.IO) {
            runCatching {
                val trimmedUrl = baseUrl.trim()
                val trimmedKey = apiKey.trim()
                val isGemini = trimmedUrl.contains("generativelanguage.googleapis.com", ignoreCase = true)

                val reqBuilder = if (isGemini) {
                    val url = "https://generativelanguage.googleapis.com/v1beta/models?pageSize=100&key=$trimmedKey"
                    Request.Builder().url(url).get()
                } else {
                    val modelsUrl = when {
                        trimmedUrl.endsWith("/chat/completions") ->
                            trimmedUrl.removeSuffix("/chat/completions") + "/models"
                        trimmedUrl.endsWith("/v1") -> "$trimmedUrl/models"
                        else -> trimmedUrl.trimEnd('/') + "/models"
                    }
                    Request.Builder().url(modelsUrl).get().apply {
                        if (trimmedKey.isNotBlank()) {
                            header("Authorization", "Bearer $trimmedKey")
                        }
                    }
                }

                client.newCall(reqBuilder.build()).execute().use { response ->
                    val respBody = response.body?.string().orEmpty()
                    if (!response.isSuccessful) {
                        throw IllegalStateException(extractCleanError(response.code, respBody))
                    }
                    val root = JsonParser.parseString(respBody).asJsonObject
                    val models = mutableListOf<String>()

                    if (isGemini) {
                        root.getAsJsonArray("models")?.forEach { el ->
                            val obj = el.asJsonObject
                            val name = obj.get("name")?.asString?.removePrefix("models/") ?: return@forEach
                            val methods = obj.getAsJsonArray("supportedGenerationMethods")
                                ?.mapNotNull { it.asString } ?: emptyList()
                            val lower = name.lowercase()
                            val isExcluded = lower.contains("embedding") ||
                                lower.contains("imagen") ||
                                lower.contains("image") ||
                                lower.contains("nano-banana") ||
                                lower.contains("veo") ||
                                lower.contains("aqa") ||
                                lower.contains("tts") ||
                                lower.contains("robotics")
                            if ("generateContent" in methods && !isExcluded) {
                                models.add(name)
                            }
                        }
                        // Put verified fast Free-Tier Gemini models at the very top, followed by Pro/Ultra models
                        val topWorking = listOf(
                            "gemini-3.1-flash-lite",
                            "gemini-flash-lite-latest",
                            "gemini-3-flash-preview",
                            "gemini-flash-latest"
                        )
                        models.sortWith(
                            compareBy<String> { name ->
                                val idx = topWorking.indexOf(name)
                                if (idx >= 0) idx else 100
                            }
                                .thenByDescending { extractVersionScore(it) }
                                .thenByDescending { it.contains("pro", ignoreCase = true) || it.contains("ultra", ignoreCase = true) }
                                .thenBy { it }
                        )
                    } else {
                        root.getAsJsonArray("data")?.forEach { el ->
                            val id = el.asJsonObject.get("id")?.asString
                            if (!id.isNullOrBlank()) models.add(id)
                        }
                    }

                    if (models.isEmpty()) {
                        throw IllegalStateException("No models returned by provider")
                    }
                    models.distinct()
                }
            }
        }

    suspend fun generateExecutionTrace(
        config: AiConfig,
        files: List<ProjectFile>,
        language: ProgrammingLanguage,
        entryFilePath: String? = null,
        triggerEvent: DetectedEvent? = null,
        customEventDescription: String? = null
    ): Result<ExecutionTrace> = withContext(Dispatchers.IO) {
        runCatching {
            val effectiveEntry = triggerEvent?.filePath ?: entryFilePath
            val selectedFiles = selectConnectedFiles(files, effectiveEntry, maxFiles = 14)
            val folderTreeSummary = files.joinToString("\n") { "- ${it.path}" }
            val filesPayload = buildString {
                appendLine("=== PROJECT FILE MAP (${files.size} files) ===")
                appendLine(folderTreeSummary)
                appendLine()
                selectedFiles.forEach { file ->
                    appendLine("=== FILE: ${file.path} ===")
                    file.content.lines().take(120).forEachIndexed { idx, line ->
                        appendLine("${idx + 1}: $line")
                    }
                    appendLine()
                }
            }

            val isMultiFile = selectedFiles.size > 1
            val multiFileRule = if (isMultiFile) {
                """
                CRITICAL MULTI-FILE / MULTI-FOLDER PROJECT RULE:
                - This project has ${selectedFiles.size} source files across folders! DO NOT stop inside a single file!
                - Whenever the code imports/calls a component, helper, Server Action, API route (e.g. fetch('/api/...')), or DB function located in ANOTHER file or folder, you MUST JUMP directly into that target file and line with jumpType = "CROSS_FILE_CALL".
                - After that target file finishes or returns, JUMP BACK to the caller file and line with jumpType = "RETURN".
                - Visit MULTIPLE files/folders following the real call graph!
                """.trimIndent()
            } else {
                "- Trace the real runtime jump flow inside this file (skip function declarations until called, jump into called functions, unroll loops, jump back on return)."
            }

            val eventInstruction = when {
                !customEventDescription.isNullOrBlank() -> """
                    EVENT-DRIVEN EXECUTION TRIGGER:
                    - The app is ALREADY running. The user just triggered this event: "$customEventDescription"
                    - Step 1 (jumpType = "ENTRY") MUST start at the EXACT event handler / listener / route line in the project that responds to "$customEventDescription".
                    - Do NOT re-run initial app boot unless required — trace ONLY the exact chain of lines, files, folders, API/Action calls, and state updates triggered AFTER this event!
                    - In step 1's jumpLabel, write: "EVENT: $customEventDescription -> <file>:<line>".
                """.trimIndent()

                triggerEvent != null && triggerEvent.type != EventTriggerType.APP_START -> """
                    EVENT-DRIVEN EXECUTION TRIGGER:
                    - The app is ALREADY running. The user just triggered event: "${triggerEvent.title}" (${triggerEvent.type.badge}) at ${triggerEvent.filePath ?: "project"}:${triggerEvent.line ?: 1} (handler: ${triggerEvent.handlerName ?: "auto"}).
                    - Step 1 (jumpType = "ENTRY") MUST start directly at that event handler (${triggerEvent.filePath}:${triggerEvent.line})!
                    - Trace ONLY the exact runtime chain of lines, cross-file/cross-folder jumps, Server Actions, API routes, DB calls, and UI state updates that execute AFTER this event fires!
                    - In step 1's jumpLabel, write: "EVENT: ${triggerEvent.title} -> ${triggerEvent.filePath}:${triggerEvent.line}".
                """.trimIndent()

                else -> """
                    EVENT-DRIVEN EXECUTION TRIGGER:
                    - Event: APP START / INITIAL LOAD starting at ${effectiveEntry ?: selectedFiles.first().path}.
                    - Trace the initial startup/render flow until the app is ready and waiting for user interaction.
                """.trimIndent()
            }

            val systemPrompt = """
                You are CodeTrace AI, an exact EVENT-DRIVEN RUNTIME EXECUTION JUMP FLOW simulator and teacher.
                CRITICAL: Do NOT read files linearly top-to-bottom! Follow the ACTUAL runtime jump order:
                $eventInstruction
                - When a function/component/action/API route is called in the same file OR another file/folder, JUMP directly to that exact file & line (jumpType = "CALL" or "CROSS_FILE_CALL").
                - When a loop repeats, JUMP BACK to the loop header (jumpType = "LOOP_BACK").
                - When an if/else branch is skipped, mark jumpType = "BRANCH".
                - When a function returns, JUMP BACK to the caller's file & line (jumpType = "RETURN").
                $multiFileRule
                Return ONLY valid JSON (no markdown fences) with this exact schema:
                {
                  "title": "Short event flow title e.g. Event: Click Place Order",
                  "summaryHinglish": "2 sentence overall event jump flow summary in simple Hinglish",
                  "summaryEnglish": "2 sentence overall event jump flow summary in clear English",
                  "steps": [
                    {
                      "stepNumber": 1,
                      "fileName": "exact file path from === FILE: ... ===",
                      "line": 12,
                      "codeLine": "exact code on that line",
                      "jumpType": "ENTRY | NEXT | CALL | CROSS_FILE_CALL | LOOP_BACK | BRANCH | RETURN",
                      "fromFile": "previous exact file path or null on step 1",
                      "fromLine": 11,
                      "jumpLabel": "EVENT: Click handlePlaceOrder -> components/CartPanel.jsx:14",
                      "actionTitle": "Short 2-4 word label",
                      "explanationHinglish": "Simple Hinglish explanation of WHY this line ran after the event and WHAT happened",
                      "explanationEnglish": "Clear English explanation of WHY this line ran after the event and WHAT happened",
                      "changeSummary": "short diff like payable: 650 -> 550 or null",
                      "variables": [
                        {"name": "payable", "value": "550", "type": "number", "changed": true, "previousValue": "650"}
                      ],
                      "callStack": [
                        {"functionName": "handlePlaceOrder", "fileName": "components/CartPanel.jsx", "line": 14}
                      ],
                      "consoleOutput": ["all console outputs printed so far"]
                    }
                  ]
                }
                Rules:
                - Produce 10 to 32 accurate runtime steps showing true jumps across lines, files, and folders triggered by this event.
                - fileName MUST match one of the exact paths in === FILE: ... ===.
                - Line numbers MUST match the numbered lines in the input.
                - Always provide BOTH explanationHinglish and explanationEnglish for every step.
                - Return raw JSON only.
            """.trimIndent()

            val userPrompt = """
                Language/Framework: ${language.displayName}
                Triggered Event: ${customEventDescription ?: triggerEvent?.title ?: "App Start"}
                Entry File: ${effectiveEntry ?: selectedFiles.first().path}
                Trace the REAL execution flow triggered by this event across files and folders:

                $filesPayload
            """.trimIndent()

            val rawText = sendChatCompletion(
                config = config,
                systemPrompt = systemPrompt,
                userPrompt = userPrompt,
                maxTokens = 8192,
                jsonMode = true
            )

            parseTraceJson(rawText, files, language, config.model.ifBlank { config.presetName })
        }
    }

    private fun selectConnectedFiles(
        allFiles: List<ProjectFile>,
        entryFilePath: String?,
        maxFiles: Int
    ): List<ProjectFile> {
        if (allFiles.size <= maxFiles) return allFiles
        val entry = allFiles.firstOrNull { it.path == entryFilePath } ?: allFiles.first()
        val chosen = linkedMapOf<String, ProjectFile>()
        val queue = ArrayDeque<ProjectFile>()
        chosen[entry.path] = entry
        queue.add(entry)

        val importRegex = Regex("""(?:from|require\s*\()\s*["']([^"']+)["']""")
        val apiRegex = Regex("""["'](/api/[^"']+)["']""")

        while (queue.isNotEmpty() && chosen.size < maxFiles) {
            val cur = queue.removeFirst()
            val refs = mutableListOf<String>()
            importRegex.findAll(cur.content).forEach { refs.add(it.groupValues[1]) }
            apiRegex.findAll(cur.content).forEach { refs.add(it.groupValues[1]) }

            for (ref in refs) {
                if (chosen.size >= maxFiles) break
                val cleanRef = ref
                    .removePrefix("@/")
                    .removePrefix("~/")
                    .removePrefix("./")
                    .replace("../", "")
                    .trimStart('/')
                    .substringBefore("?")
                if (cleanRef.isBlank()) continue
                val matched = allFiles.firstOrNull { f ->
                    val fp = f.path.lowercase()
                    val target = cleanRef.lowercase()
                    fp.endsWith(target) ||
                        fp.endsWith("$target.js") ||
                        fp.endsWith("$target.jsx") ||
                        fp.endsWith("$target/route.js") ||
                        fp.endsWith("$target/route.jsx") ||
                        fp.endsWith("$target/index.js") ||
                        fp.endsWith("$target/page.jsx") ||
                        f.name.substringBeforeLast('.').equals(target.substringAfterLast('/'), ignoreCase = true)
                }
                if (matched != null && matched.path !in chosen) {
                    chosen[matched.path] = matched
                    queue.add(matched)
                }
            }
        }

        // Fill remaining slots with highest-priority project files
        for (f in allFiles) {
            if (chosen.size >= maxFiles) break
            if (f.path !in chosen) chosen[f.path] = f
        }
        return chosen.values.toList()
    }

    suspend fun askAboutStep(
        config: AiConfig,
        trace: ExecutionTrace,
        currentStep: TraceStep,
        question: String,
        explainLang: ExplainLanguage
    ): Result<String> = withContext(Dispatchers.IO) {
        runCatching {
            val langInstruction = if (explainLang == ExplainLanguage.HINGLISH) {
                "Answer in simple, friendly Hinglish (Hindi written in English script + technical terms)."
            } else {
                "Answer in clear, concise English."
            }
            val varsText = currentStep.variables.joinToString(", ") { "${it.name}=${it.value}" }
            val stackText = currentStep.callStack.joinToString(" -> ") { "${it.functionName}(${it.fileName}:${it.line})" }

            val systemPrompt = """
                You are CodeTrace AI, an interactive code execution flow tutor.
                $langInstruction
                Keep answers practical, concise (3-6 lines), and directly tied to why execution jumped to this exact line.
            """.trimIndent()

            val userPrompt = """
                Project: ${trace.title} (${trace.language.displayName})
                Current Step: #${currentStep.stepNumber} of ${trace.steps.size}
                Jump: ${currentStep.jumpType.badge} (${currentStep.jumpLabel ?: "sequential"})
                File: ${currentStep.fileName}, Line ${currentStep.line}
                Code: ${currentStep.codeLine}
                Variables right now: $varsText
                Call Stack: $stackText
                Console so far: ${currentStep.consoleOutput.joinToString(" | ")}

                User Question: $question
            """.trimIndent()

            sendChatCompletion(
                config = config,
                systemPrompt = systemPrompt,
                userPrompt = userPrompt,
                maxTokens = 1024
            )
        }
    }

    suspend fun deepExplainStep(
        config: AiConfig,
        trace: ExecutionTrace,
        currentStep: TraceStep,
        explainLang: ExplainLanguage
    ): Result<String> = withContext(Dispatchers.IO) {
        runCatching {
            val activeFile = trace.files.firstOrNull { it.path == currentStep.fileName }
            val numberedSnippet = activeFile?.content?.lines()?.mapIndexed { idx, line ->
                val ln = idx + 1
                if (ln in (currentStep.line - 4)..(currentStep.line + 4)) {
                    val marker = if (ln == currentStep.line) ">>>" else "   "
                    "$marker $ln: $line"
                } else null
            }?.filterNotNull()?.joinToString("\n") ?: currentStep.codeLine

            val varsText = currentStep.variables.joinToString(", ") {
                if (it.changed && it.previousValue != null) {
                    "${it.name}: ${it.previousValue} -> ${it.value} (CHANGED)"
                } else {
                    "${it.name} = ${it.value}"
                }
            }.ifBlank { "None yet" }

            val stackText = currentStep.callStack.joinToString(" -> ") {
                "${it.functionName}(${it.fileName}:${it.line})"
            }.ifBlank { "main" }

            val langRule = if (explainLang == ExplainLanguage.HINGLISH) {
                "Explain in natural, everyday spoken Hindi written in Devanagari script (देवनागरी हिंदी), mixing common English coding words naturally (like function, variable, loop, return, line, jump, array, value) — bilkul waise jaise ek friendly Indian coding YouTuber bolkar samjhata hai. NEVER use Romanized Hinglish because this will be spoken by a Hindi (hi-IN) Text-to-Speech voice, and Devanagari makes the Hindi accent 100% natural! Avoid markdown bullets or symbols."
            } else {
                "Explain in natural, warm, spoken English like a personal coding mentor talking aloud. Avoid markdown symbols or tables because this text will be spoken aloud via Text-to-Speech."
            }

            val systemPrompt = """
                You are CodeTrace AI Voice Mentor.
                $langRule
                Give a DEEP, crystal-clear explanation of the exact paused line in 4 short spoken paragraphs:
                1. Why control jumped to this exact line (${currentStep.jumpType.badge}: ${currentStep.jumpLabel ?: "step"}).
                2. What this exact line of code is doing internally (syntax + logic).
                3. How variables / memory / call stack changed right here.
                4. What will happen next and one practical tip so the learner truly understands it.
                Keep total length around 110-160 words so it is pleasant and complete to listen to.
            """.trimIndent()

            val userPrompt = """
                Project: ${trace.title} (${trace.language.displayName})
                Step ${currentStep.stepNumber} of ${trace.steps.size}
                File: ${currentStep.fileName}, Line ${currentStep.line}
                Jump Flow: ${currentStep.jumpType.badge} (${currentStep.jumpLabel ?: "sequential"})
                Surrounding Code:
                $numberedSnippet

                Variables right now: $varsText
                Call Stack: $stackText
                Console output so far: ${currentStep.consoleOutput.joinToString(" | ").ifBlank { "empty" }}

                Please deep explain this exact paused line so I can listen and understand completely.
            """.trimIndent()

            sendChatCompletion(
                config = config,
                systemPrompt = systemPrompt,
                userPrompt = userPrompt,
                maxTokens = 2048
            )
        }
    }

    private fun sendChatCompletion(
        config: AiConfig,
        systemPrompt: String,
        userPrompt: String,
        maxTokens: Int,
        jsonMode: Boolean = false
    ): String {
        val isGemini = config.baseUrl.contains("generativelanguage.googleapis.com", ignoreCase = true)
        val primaryModel = config.model.ifBlank { "gemini-3.1-flash-lite" }
        val candidates = if (isGemini) {
            listOf(primaryModel, "gemini-3.1-flash-lite", "gemini-3-flash-preview").distinct()
        } else {
            listOf(primaryModel)
        }

        var lastError: Exception? = null
        for (modelId in candidates) {
            try {
                return executeSingleCompletion(
                    config = config.copy(model = modelId),
                    systemPrompt = systemPrompt,
                    userPrompt = userPrompt,
                    maxTokens = maxTokens,
                    jsonMode = jsonMode
                )
            } catch (e: Exception) {
                lastError = e
                val msg = e.message.orEmpty()
                val isRetryableModelErr = msg.contains("HTTP 404") || msg.contains("HTTP 429") || msg.contains("HTTP 503")
                if (!isRetryableModelErr || modelId == candidates.last()) {
                    throw e
                }
            }
        }
        throw lastError ?: IllegalStateException("AI request failed")
    }

    private fun executeSingleCompletion(
        config: AiConfig,
        systemPrompt: String,
        userPrompt: String,
        maxTokens: Int,
        jsonMode: Boolean = false
    ): String {
        val isGemini = config.baseUrl.contains("generativelanguage.googleapis.com", ignoreCase = true)
        val bodyObj = JsonObject().apply {
            addProperty("model", config.model.ifBlank { "gemini-3.1-flash-lite" })
            addProperty("temperature", 0.2)
            if (isGemini) {
                // Prevent Gemini thinking models from consuming the output token budget and truncating JSON
                addProperty("reasoning_effort", "low")
            } else {
                addProperty("max_tokens", maxTokens)
            }
            if (jsonMode) {
                add("response_format", JsonObject().apply {
                    addProperty("type", "json_object")
                })
            }
            val messages = JsonArray().apply {
                add(JsonObject().apply {
                    addProperty("role", "system")
                    addProperty("content", systemPrompt)
                })
                add(JsonObject().apply {
                    addProperty("role", "user")
                    addProperty("content", userPrompt)
                })
            }
            add("messages", messages)
        }

        val reqBuilder = Request.Builder()
            .url(config.baseUrl.trim())
            .post(gson.toJson(bodyObj).toRequestBody(jsonMedia))
            .header("Content-Type", "application/json")

        if (config.apiKey.isNotBlank()) {
            reqBuilder.header("Authorization", "Bearer ${config.apiKey.trim()}")
        }

        client.newCall(reqBuilder.build()).execute().use { response ->
            val respBody = response.body?.string().orEmpty()
            if (!response.isSuccessful) {
                throw IllegalStateException(extractCleanError(response.code, respBody))
            }
            val root = JsonParser.parseString(respBody).asJsonObject
            val choices = root.getAsJsonArray("choices")
            if (choices == null || choices.size() == 0) {
                throw IllegalStateException("Empty AI response choices")
            }
            val choice0 = choices[0].asJsonObject
            val msg = choice0.getAsJsonObject("message")
            val contentEl = msg?.get("content")
            val content = if (contentEl != null && !contentEl.isJsonNull) contentEl.asString.trim() else ""
            if (content.isBlank()) {
                val finishReason = choice0.get("finish_reason")?.asString ?: "unknown"
                throw IllegalStateException("AI returned empty content (finish_reason=$finishReason). Try another model from dropdown.")
            }
            return content
        }
    }

    private fun extractVersionScore(modelName: String): Double {
        val m = Regex("""(\d+(?:\.\d+)?)""").find(modelName)
        return m?.groupValues?.get(1)?.toDoubleOrNull() ?: 0.0
    }

    private fun extractCleanError(httpCode: Int, body: String): String {
        val parsedMsg = runCatching {
            val el = JsonParser.parseString(body)
            val errObj = when {
                el.isJsonArray && el.asJsonArray.size() > 0 ->
                    el.asJsonArray[0].asJsonObject.getAsJsonObject("error")
                el.isJsonObject ->
                    el.asJsonObject.getAsJsonObject("error")
                else -> null
            }
            errObj?.get("message")?.asString
        }.getOrNull()
        return if (!parsedMsg.isNullOrBlank()) {
            "HTTP $httpCode: $parsedMsg"
        } else {
            "HTTP $httpCode: ${body.take(220)}"
        }
    }

    private fun parseTraceJson(
        raw: String,
        files: List<ProjectFile>,
        language: ProgrammingLanguage,
        engineLabel: String
    ): ExecutionTrace {
        val cleaned = extractJsonObject(raw)
        val obj = JsonParser.parseString(cleaned).asJsonObject
        val title = obj.str("title", files.firstOrNull()?.name ?: "Code Trace")
        val summaryHi = obj.str("summaryHinglish", "Execution jump flow complete.")
        val summaryEn = obj.str("summaryEnglish", "Execution jump flow complete.")

        val stepsArr = obj.getAsJsonArray("steps") ?: JsonArray()
        val parsedSteps = mutableListOf<TraceStep>()

        var prevFile: String? = null
        var prevLine: Int? = null

        stepsArr.forEachIndexed { index, el ->
            val s = el.asJsonObject
            val vars = mutableListOf<VariableState>()
            s.getAsJsonArray("variables")?.forEach { vEl ->
                val v = vEl.asJsonObject
                vars.add(
                    VariableState(
                        name = v.str("name", "?"),
                        value = v.str("value", ""),
                        type = v.str("type", ""),
                        changed = v.bool("changed", false),
                        previousValue = v.nullableStr("previousValue")
                    )
                )
            }

            val stack = mutableListOf<StackFrame>()
            s.getAsJsonArray("callStack")?.forEach { fEl ->
                val f = fEl.asJsonObject
                stack.add(
                    StackFrame(
                        functionName = f.str("functionName", "main"),
                        fileName = f.str("fileName", files.firstOrNull()?.path ?: "main"),
                        line = f.int("line", 1)
                    )
                )
            }

            val console = mutableListOf<String>()
            s.getAsJsonArray("consoleOutput")?.forEach { cEl ->
                if (!cEl.isJsonNull) console.add(cEl.asString)
            }

            val fileName = s.str("fileName", files.firstOrNull()?.path ?: "main")
            val line = s.int("line", 1)
            val rawJump = s.nullableStr("jumpType")
            val inferredJump = when {
                rawJump != null -> JumpType.fromString(rawJump)
                index == 0 -> JumpType.ENTRY
                prevFile != null && prevFile != fileName -> JumpType.CROSS_FILE_CALL
                prevLine != null && line < prevLine -> JumpType.LOOP_BACK
                else -> JumpType.NEXT
            }
            val fromF = s.nullableStr("fromFile") ?: prevFile
            val fromL = s.nullableInt("fromLine") ?: prevLine
            val jumpLabel = s.nullableStr("jumpLabel") ?: if (fromF != null && fromL != null) {
                "${fromF.substringAfterLast('/')}:$fromL -> ${fileName.substringAfterLast('/')}:$line"
            } else {
                "Start at ${fileName.substringAfterLast('/')}:$line"
            }

            parsedSteps.add(
                TraceStep(
                    stepNumber = s.int("stepNumber", index + 1),
                    fileName = fileName,
                    line = line,
                    codeLine = s.str("codeLine", ""),
                    actionTitle = s.str("actionTitle", "Step ${index + 1}"),
                    explanationHinglish = s.str("explanationHinglish", s.str("explanationEnglish", "")),
                    explanationEnglish = s.str("explanationEnglish", s.str("explanationHinglish", "")),
                    variables = vars,
                    callStack = stack,
                    consoleOutput = console,
                    changeSummary = s.nullableStr("changeSummary"),
                    jumpType = inferredJump,
                    fromFile = fromF,
                    fromLine = fromL,
                    jumpLabel = jumpLabel
                )
            )
            prevFile = fileName
            prevLine = line
        }

        if (parsedSteps.isEmpty()) {
            throw IllegalStateException("AI returned 0 trace steps")
        }

        return ExecutionTrace(
            title = title,
            language = language,
            files = files,
            steps = parsedSteps,
            summaryHinglish = summaryHi,
            summaryEnglish = summaryEn,
            engineUsed = "AI ($engineLabel)"
        )
    }

    private fun extractJsonObject(raw: String): String {
        val trimmed = raw.trim()
            .removePrefix("```json")
            .removePrefix("```")
            .removeSuffix("```")
            .trim()
        val firstBrace = trimmed.indexOf('{')
        val lastBrace = trimmed.lastIndexOf('}')
        if (firstBrace >= 0 && lastBrace > firstBrace) {
            return trimmed.substring(firstBrace, lastBrace + 1)
        }
        return trimmed
    }

    private fun JsonObject.str(key: String, default: String): String {
        val el = get(key) ?: return default
        return if (el.isJsonNull) default else el.asString
    }

    private fun JsonObject.nullableStr(key: String): String? {
        val el = get(key) ?: return null
        return if (el.isJsonNull) null else el.asString.takeIf { it.isNotBlank() && it != "null" }
    }

    private fun JsonObject.int(key: String, default: Int): Int {
        val el = get(key) ?: return default
        return if (el.isJsonNull) default else runCatching { el.asInt }.getOrDefault(default)
    }

    private fun JsonObject.nullableInt(key: String): Int? {
        val el = get(key) ?: return null
        return if (el.isJsonNull) null else runCatching { el.asInt }.getOrNull()
    }

    private fun JsonObject.bool(key: String, default: Boolean): Boolean {
        val el = get(key) ?: return default
        return if (el.isJsonNull) default else runCatching { el.asBoolean }.getOrDefault(default)
    }
}
