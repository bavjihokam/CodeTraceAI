package com.codetrace.ai.engine

import com.codetrace.ai.model.DetectedEvent
import com.codetrace.ai.model.EventTriggerType
import com.codetrace.ai.model.ExecutionTrace
import com.codetrace.ai.model.JumpType
import com.codetrace.ai.model.ProgrammingLanguage
import com.codetrace.ai.model.ProjectFile
import com.codetrace.ai.model.StackFrame
import com.codetrace.ai.model.TraceStep
import com.codetrace.ai.model.VariableState

/**
 * Real Runtime Jump-Order Execution Engine (Offline).
 * Unlike linear top-to-bottom readers, this engine:
 *  1. Indexes all functions across all project files (with start/end lines & params).
 *  2. Starts at the REAL entry point (main(), Next.js default export, or top-level code outside functions).
 *  3. Jumps into functions when called (same-file CALL or cross-file CROSS_FILE_CALL) and JUMPS BACK on RETURN.
 *  4. Unrolls real loops with LOOP_BACK jumps and evaluates if/else branches with BRANCH jumps.
 */
object LocalTraceEngine {

    private data class FunctionDef(
        val name: String,
        val file: ProjectFile,
        val startLine: Int,     // 1-based header line
        val bodyStartLine: Int, // 1-based first body line
        val endLine: Int,       // 1-based closing line
        val params: List<String>,
        val isPython: Boolean,
        val isDefaultExport: Boolean
    )

    fun trace(
        files: List<ProjectFile>,
        primaryLanguage: ProgrammingLanguage,
        entryFilePath: String? = null,
        triggerEvent: DetectedEvent? = null
    ): ExecutionTrace {
        if (files.isEmpty()) {
            return ExecutionTrace(
                title = "Empty Project",
                language = primaryLanguage,
                files = emptyList(),
                steps = emptyList(),
                summaryHinglish = "Koi code file nahi mili.",
                summaryEnglish = "No source files found.",
                engineUsed = "Runtime Jump Engine"
            )
        }

        val entryFile = files.firstOrNull { it.path == entryFilePath } ?: files.first()
        val functions = indexAllFunctions(files)
        val funcByName = functions.associateBy { it.name }

        val steps = mutableListOf<TraceStep>()
        val console = mutableListOf<String>()
        val callStack = mutableListOf<StackFrame>()
        val maxSteps = 75
        var prevFile: String? = null
        var prevLine: Int? = null

        fun shortFile(path: String): String = path.substringAfterLast('/')

        fun snapshotScope(
            scope: Map<String, String>,
            changedKey: String? = null,
            prevVal: String? = null
        ): List<VariableState> = scope.entries.map { (k, v) ->
            VariableState(
                name = k,
                value = v,
                type = inferType(v),
                changed = k == changedKey,
                previousValue = if (k == changedKey) prevVal else null
            )
        }

        fun record(
            file: ProjectFile,
            lineNum: Int,
            rawLine: String,
            jumpType: JumpType,
            actionTitle: String,
            hinglish: String,
            english: String,
            scope: Map<String, String>,
            changedKey: String? = null,
            prevVal: String? = null,
            changeSummary: String? = null,
            customJumpLabel: String? = null
        ) {
            if (steps.size >= maxSteps) return
            if (callStack.isNotEmpty()) {
                val top = callStack.last()
                callStack[callStack.lastIndex] = top.copy(fileName = file.path, line = lineNum)
            }
            val fromF = prevFile
            val fromL = prevLine
            val label = customJumpLabel ?: if (fromF != null && fromL != null) {
                "${shortFile(fromF)}:$fromL ➔ ${shortFile(file.path)}:$lineNum"
            } else {
                "Entry: ${shortFile(file.path)}:$lineNum"
            }
            steps.add(
                TraceStep(
                    stepNumber = steps.size + 1,
                    fileName = file.path,
                    line = lineNum,
                    codeLine = rawLine.trim(),
                    actionTitle = actionTitle,
                    explanationHinglish = hinglish,
                    explanationEnglish = english,
                    variables = snapshotScope(scope, changedKey, prevVal),
                    callStack = callStack.toList(),
                    consoleOutput = console.toList(),
                    changeSummary = changeSummary,
                    jumpType = jumpType,
                    fromFile = fromF,
                    fromLine = fromL,
                    jumpLabel = label
                )
            )
            prevFile = file.path
            prevLine = lineNum
        }

        // Execute a range of lines inside a file with real loops, branches, and function jumps.
        // Returns the returned value if a `return` statement ran, else null.
        fun executeRange(
            file: ProjectFile,
            startLine: Int,
            endLine: Int,
            scope: LinkedHashMap<String, String>,
            skipRanges: List<IntRange> = emptyList(),
            isPython: Boolean = file.language == ProgrammingLanguage.PYTHON,
            firstJumpType: JumpType = JumpType.NEXT,
            firstJumpNote: String? = null
        ): String? {
            val lines = file.content.lines()
            var lineIdx = (startLine - 1).coerceAtLeast(0)
            val maxIdx = (endLine - 1).coerceAtMost(lines.lastIndex)
            var pendingJump: JumpType = firstJumpType
            var pendingLabel: String? = firstJumpNote

            fun consumeJump(): Pair<JumpType, String?> {
                val res = pendingJump to pendingLabel
                pendingJump = JumpType.NEXT
                pendingLabel = null
                return res
            }

            while (lineIdx <= maxIdx && steps.size < maxSteps) {
                val lineNum = lineIdx + 1
                if (skipRanges.any { lineNum in it }) {
                    lineIdx++
                    continue
                }
                val raw = lines[lineIdx]
                val trimmed = raw.trim()
                if (isIgnorableLine(trimmed)) {
                    lineIdx++
                    continue
                }

                // 1. FOR LOOP (JS / Java / C++ / Kotlin / Python)
                if (trimmed.startsWith("for ") || trimmed.startsWith("for(")) {
                    val blockEnd = findBlockEnd(lines, lineIdx, isPython)
                    val pyFor = Regex("""^for\s+([a-zA-Z_]\w*)\s+in\s+([a-zA-Z_]\w*)\s*:$""").find(trimmed)
                    val cFor = Regex("""^for\s*\(\s*(?:let|var|int)?\s*([a-zA-Z_]\w*)\s*=\s*([^;]+);\s*([^;]+);\s*([^)]+)\)""").find(trimmed)

                    if (pyFor != null) {
                        val iterVar = pyFor.groupValues[1]
                        val listExpr = pyFor.groupValues[2]
                        val listVal = scope[listExpr] ?: listExpr
                        val elements = parseArrayElements(listVal)
                        var iterCount = 0
                        for (el in elements) {
                            if (steps.size >= maxSteps) break
                            iterCount++
                            val old = scope[iterVar]
                            scope[iterVar] = el
                            val jt = if (iterCount == 1) consumeJump().first else JumpType.LOOP_BACK
                            val jLabel = if (iterCount == 1) null else "${shortFile(file.path)}:${prevLine ?: lineNum} ➔ ${shortFile(file.path)}:$lineNum (loop #$iterCount: $iterVar=$el)"
                            record(
                                file = file, lineNum = lineNum, rawLine = raw,
                                jumpType = jt,
                                actionTitle = "Loop #$iterCount ($iterVar = $el)",
                                hinglish = if (iterCount == 1) {
                                    "For loop start hua: `$iterVar` ki pehli value `$el` set hui (list `$listExpr` se)."
                                } else {
                                    "Control wapas Line $lineNum par LOOP JUMP hua! Agla element `$iterVar = $el` uthaya."
                                },
                                english = if (iterCount == 1) {
                                    "Started `for` loop with `$iterVar = $el` from `$listExpr`."
                                } else {
                                    "Jumped back to line $lineNum for iteration #$iterCount (`$iterVar = $el`)."
                                },
                                scope = scope,
                                changedKey = iterVar,
                                prevVal = old,
                                changeSummary = "$iterVar = $el",
                                customJumpLabel = jLabel
                            )
                            val ret = executeRange(file, lineNum + 1, blockEnd, scope, isPython = true)
                            if (ret != null) return ret
                        }
                        lineIdx = blockEnd
                        continue
                    } else if (cFor != null) {
                        val iterVar = cFor.groupValues[1]
                        val initVal = evalExpr(cFor.groupValues[2], scope).toIntOrNull() ?: 0
                        val condExpr = cFor.groupValues[3].trim()
                        val updateExpr = cFor.groupValues[4].trim()

                        scope[iterVar] = initVal.toString()
                        var guard = 0
                        while (guard < 12 && steps.size < maxSteps) {
                            guard++
                            val condOk = evalCondition(condExpr, scope)
                            val jt = if (guard == 1) consumeJump().first else JumpType.LOOP_BACK
                            val curI = scope[iterVar] ?: "?"
                            if (!condOk) {
                                record(
                                    file = file, lineNum = lineNum, rawLine = raw,
                                    jumpType = JumpType.BRANCH,
                                    actionTitle = "Loop Exit ($iterVar = $curI)",
                                    hinglish = "Loop condition `$condExpr` ab FALSE ho gayi (`$iterVar = $curI`) — control loop ke bahar jump karega.",
                                    english = "Loop condition `$condExpr` is now FALSE (`$iterVar = $curI`) — exiting loop.",
                                    scope = scope,
                                    customJumpLabel = "${shortFile(file.path)}:${prevLine ?: lineNum} ➔ ${shortFile(file.path)}:$lineNum (exit loop)"
                                )
                                break
                            }
                            record(
                                file = file, lineNum = lineNum, rawLine = raw,
                                jumpType = jt,
                                actionTitle = "Loop #$guard ($iterVar = $curI)",
                                hinglish = if (guard == 1) {
                                    "Loop start hua: `$iterVar = $curI`, condition `$condExpr` TRUE hai — loop body mein enter karenge."
                                } else {
                                    "Control wapas Line $lineNum par LOOP JUMP hua! `$iterVar` badh kar `$curI` hua aur condition TRUE hai."
                                },
                                english = if (guard == 1) {
                                    "Loop initialized with `$iterVar = $curI`; `$condExpr` is TRUE, entering body."
                                } else {
                                    "Jumped back to line $lineNum: `$iterVar` updated to `$curI` and `$condExpr` is TRUE."
                                },
                                scope = scope,
                                changedKey = iterVar,
                                changeSummary = "$iterVar = $curI",
                                customJumpLabel = if (guard == 1) null else "${shortFile(file.path)}:${prevLine ?: lineNum} ➔ ${shortFile(file.path)}:$lineNum (loop $iterVar=$curI)"
                            )
                            val ret = executeRange(file, lineNum + 1, blockEnd - 1, scope, isPython = false)
                            if (ret != null) return ret

                            // Apply loop increment
                            val curNum = scope[iterVar]?.toIntOrNull() ?: 0
                            val nextNum = when {
                                updateExpr.contains("++") -> curNum + 1
                                updateExpr.contains("--") -> curNum - 1
                                else -> curNum + 1
                            }
                            scope[iterVar] = nextNum.toString()
                        }
                        lineIdx = blockEnd
                        continue
                    }
                }

                // 2. IF / ELSE BRANCHING
                if (trimmed.startsWith("if ") || trimmed.startsWith("if(")) {
                    val condStr = if (isPython) {
                        trimmed.removePrefix("if").substringBefore(":").trim()
                    } else {
                        trimmed.substringAfter("(", "").substringBeforeLast(")", "").trim()
                    }
                    val condTrue = evalCondition(condStr, scope)
                    val ifEnd = findBlockEnd(lines, lineIdx, isPython)
                    val (jt, jl) = consumeJump()

                    record(
                        file = file, lineNum = lineNum, rawLine = raw,
                        jumpType = if (jt == JumpType.NEXT) JumpType.BRANCH else jt,
                        actionTitle = if (condTrue) "Condition TRUE" else "Condition FALSE (Skip)",
                        hinglish = if (condTrue) {
                            "Condition `$condStr` TRUE nikli — control `if` block ke andar jayega."
                        } else {
                            "Condition `$condStr` FALSE nikli — `if` block skip karke aage jump karega."
                        },
                        english = if (condTrue) {
                            "Condition `$condStr` evaluated to TRUE — entering `if` block."
                        } else {
                            "Condition `$condStr` evaluated to FALSE — skipping `if` block."
                        },
                        scope = scope,
                        customJumpLabel = jl
                    )

                    // Check if there is an else block right after ifEnd
                    val hasElse = (!isPython && ifEnd <= lines.size && lines[ifEnd - 1].trim().contains("else")) ||
                        (ifEnd < lines.size && lines[ifEnd].trim().startsWith("else"))
                    val elseHeaderIdx = if (!isPython && ifEnd <= lines.size && lines[ifEnd - 1].trim().contains("else")) {
                        ifEnd - 1
                    } else if (hasElse) {
                        ifEnd
                    } else {
                        -1
                    }
                    val elseEnd = if (elseHeaderIdx >= 0) findBlockEnd(lines, elseHeaderIdx, isPython) else ifEnd

                    if (condTrue) {
                        val bodyEndLine = if (isPython) ifEnd else (ifEnd - 1)
                        val ret = executeRange(file, lineNum + 1, bodyEndLine, scope, isPython = isPython)
                        if (ret != null) return ret
                        lineIdx = elseEnd
                    } else if (elseHeaderIdx >= 0) {
                        val elseBodyEnd = if (isPython) elseEnd else (elseEnd - 1)
                        val ret = executeRange(
                            file, elseHeaderIdx + 2, elseBodyEnd, scope,
                            isPython = isPython,
                            firstJumpType = JumpType.BRANCH,
                            firstJumpNote = "${shortFile(file.path)}:$lineNum ➔ ${shortFile(file.path)}:${elseHeaderIdx + 2} (else branch)"
                        )
                        if (ret != null) return ret
                        lineIdx = elseEnd
                    } else {
                        lineIdx = ifEnd
                    }
                    continue
                }

                // 3. CONSOLE / PRINT
                if (trimmed.contains("console.log(") ||
                    trimmed.startsWith("print(") ||
                    trimmed.startsWith("println(") ||
                    trimmed.contains("System.out.println(") ||
                    trimmed.startsWith("cout")
                ) {
                    val printed = extractPrintText(trimmed, scope)
                    console.add(printed)
                    val (jt, jl) = consumeJump()
                    record(
                        file = file, lineNum = lineNum, rawLine = raw,
                        jumpType = jt,
                        actionTitle = "Console Output",
                        hinglish = "Console par print hua: `$printed`.",
                        english = "Printed to console: `$printed`.",
                        scope = scope,
                        changeSummary = "stdout: $printed",
                        customJumpLabel = jl
                    )
                    lineIdx++
                    continue
                }

                // 4. RETURN STATEMENT
                if (trimmed.startsWith("return")) {
                    val expr = trimmed.removePrefix("return").trim().removeSuffix(";")
                    val retVal = if (expr.isEmpty()) "void" else evalExpr(expr, scope)
                    val (jt, jl) = consumeJump()
                    record(
                        file = file, lineNum = lineNum, rawLine = raw,
                        jumpType = jt,
                        actionTitle = "Return $retVal",
                        hinglish = "Function yahan se value `$retVal` return kar raha hai — ab control wapas caller line par JUMP BACK karega.",
                        english = "Returning `$retVal` — control will jump back to the caller.",
                        scope = scope,
                        changeSummary = "return $retVal",
                        customJumpLabel = jl
                    )
                    return retVal
                }

                // 5. VARIABLE ASSIGNMENT / FUNCTION CALL JUMP
                if (trimmed.contains("=") && !trimmed.contains("==")) {
                    val lhsRaw = trimmed.substringBefore("=").trim()
                    val rhsRaw = trimmed.substringAfter("=").trim().removeSuffix(";")
                    val varName = cleanVarName(lhsRaw)

                    // Detect if RHS invokes a known function in the same or another file
                    val calledDef = findCalledFunction(rhsRaw, funcByName)
                    if (calledDef != null && callStack.size < 6) {
                        val argStrings = extractCallArgs(rhsRaw, calledDef.name)
                        val evaluatedArgs = argStrings.map { evalExpr(it, scope) }
                        val (jt, jl) = consumeJump()
                        val isCrossFile = calledDef.file.path != file.path

                        // Step A: Record caller line BEFORE jumping
                        record(
                            file = file, lineNum = lineNum, rawLine = raw,
                            jumpType = jt,
                            actionTitle = "Calling ${calledDef.name}()",
                            hinglish = "Line $lineNum par `${calledDef.name}(${evaluatedArgs.joinToString(", ")})` call hua — ab control ${if (isCrossFile) "doosri file `${shortFile(calledDef.file.path)}` Line ${calledDef.startLine}" else "Line ${calledDef.startLine}"} par JUMP karega!",
                            english = "Calling `${calledDef.name}(${evaluatedArgs.joinToString(", ")})` on line $lineNum — jumping to ${shortFile(calledDef.file.path)}:${calledDef.startLine}.",
                            scope = scope,
                            customJumpLabel = jl
                        )

                        // Step B: Jump into target function with bound parameters
                        val childScope = LinkedHashMap<String, String>()
                        calledDef.params.forEachIndexed { idx, pName ->
                            childScope[pName] = evaluatedArgs.getOrElse(idx) { "undefined" }
                        }
                        callStack.add(StackFrame(calledDef.name, calledDef.file.path, calledDef.startLine))

                        val jumpKind = if (isCrossFile) JumpType.CROSS_FILE_CALL else JumpType.CALL
                        val targetHeader = calledDef.file.content.lines().getOrElse(calledDef.startLine - 1) { "" }
                        val paramSummary = childScope.entries.joinToString(", ") { "${it.key}=${it.value}" }

                        record(
                            file = calledDef.file,
                            lineNum = calledDef.startLine,
                            rawLine = targetHeader,
                            jumpType = jumpKind,
                            actionTitle = if (isCrossFile) "File Jump ➔ ${calledDef.name}()" else "Jumped ➔ ${calledDef.name}()",
                            hinglish = if (isCrossFile) {
                                "Control `${shortFile(file.path)}:$lineNum` se JUMP hokar `${shortFile(calledDef.file.path)}:${calledDef.startLine}` mein aaya! Parameters mile: `$paramSummary`."
                            } else {
                                "Control Line $lineNum se JUMP hokar `${calledDef.name}()` (Line ${calledDef.startLine}) par aaya! Parameters: `$paramSummary`."
                            },
                            english = "Jumped from `${shortFile(file.path)}:$lineNum` into `${calledDef.name}()` at `${shortFile(calledDef.file.path)}:${calledDef.startLine}` with `$paramSummary`.",
                            scope = childScope,
                            changeSummary = paramSummary.ifBlank { null },
                            customJumpLabel = "${shortFile(file.path)}:$lineNum ➔ ${shortFile(calledDef.file.path)}:${calledDef.startLine} (${calledDef.name})"
                        )

                        // Execute target function body
                        val bodyEnd = if (calledDef.isPython) calledDef.endLine else (calledDef.endLine - 1)
                        val returnedVal = executeRange(
                            file = calledDef.file,
                            startLine = calledDef.bodyStartLine,
                            endLine = bodyEnd,
                            scope = childScope,
                            isPython = calledDef.isPython
                        ) ?: "undefined"

                        if (callStack.size > 1) callStack.removeAt(callStack.lastIndex)

                        // Step C: JUMP BACK to caller line and store returned value!
                        val prevVal = scope[varName]
                        if (varName.isNotEmpty()) {
                            scope[varName] = returnedVal
                        }
                        record(
                            file = file,
                            lineNum = lineNum,
                            rawLine = raw,
                            jumpType = JumpType.RETURN,
                            actionTitle = "Returned ➔ $varName = $returnedVal",
                            hinglish = "Control `${calledDef.name}()` se wapas `${shortFile(file.path)}:$lineNum` par JUMP BACK hua aur returned value `$returnedVal` ko `$varName` mein store kiya.",
                            english = "Returned from `${calledDef.name}()` back to `${shortFile(file.path)}:$lineNum` and stored `$returnedVal` in `$varName`.",
                            scope = scope,
                            changedKey = varName.ifEmpty { null },
                            prevVal = prevVal,
                            changeSummary = if (varName.isNotEmpty()) "$varName = $returnedVal" else "returned $returnedVal",
                            customJumpLabel = "${shortFile(calledDef.file.path)}:${prevLine ?: calledDef.endLine} ➔ ${shortFile(file.path)}:$lineNum (return $returnedVal)"
                        )
                        lineIdx++
                        continue
                    }

                    // Normal assignment (no function jump)
                    val prevVal = scope[varName]
                    val newVal = evalExpr(rhsRaw, scope)
                    val (jt, jl) = consumeJump()
                    if (varName.isNotEmpty()) {
                        scope[varName] = newVal
                        val changeText = if (prevVal == null) "$varName = $newVal" else "$varName: $prevVal ➔ $newVal"
                        record(
                            file = file, lineNum = lineNum, rawLine = raw,
                            jumpType = jt,
                            actionTitle = if (prevVal == null) "Init $varName" else "Update $varName",
                            hinglish = if (prevVal == null) {
                                "Variable `$varName` bana aur usme `$newVal` store hua."
                            } else {
                                "Variable `$varName` ki value `$prevVal` se badal kar `$newVal` ho gayi."
                            },
                            english = if (prevVal == null) {
                                "Initialized `$varName` to `$newVal`."
                            } else {
                                "Updated `$varName` from `$prevVal` to `$newVal`."
                            },
                            scope = scope,
                            changedKey = varName,
                            prevVal = prevVal,
                            changeSummary = changeText,
                            customJumpLabel = jl
                        )
                    }
                    lineIdx++
                    continue
                }

                // Fallback executable line
                val (jt, jl) = consumeJump()
                record(
                    file = file, lineNum = lineNum, rawLine = raw,
                    jumpType = jt,
                    actionTitle = "Execute Line $lineNum",
                    hinglish = "Line $lineNum execute hui: `$trimmed`.",
                    english = "Executed line $lineNum: `$trimmed`.",
                    scope = scope,
                    customJumpLabel = jl
                )
                lineIdx++
            }
            return null
        }

        // Determine REAL entry point (either specific Triggered Event handler OR App Start!)
        val eventHandlerFn = if (triggerEvent != null && triggerEvent.type != EventTriggerType.APP_START) {
            triggerEvent.handlerName?.let { hName ->
                functions.firstOrNull { it.name == hName }
            }
        } else null

        val entryFunctions = functions.filter { it.file.path == entryFile.path }
        val mainFn = eventHandlerFn
            ?: entryFunctions.firstOrNull { it.name == "main" }
            ?: entryFunctions.firstOrNull { it.isDefaultExport }

        val rootScope = LinkedHashMap<String, String>()
        if (eventHandlerFn != null) {
            // Seed realistic initial state for event handler simulation
            rootScope["payable"] = "650"
            rootScope["userId"] = "\"user_42\""
            rootScope["amount"] = "650"
        }
        if (mainFn != null) {
            callStack.add(StackFrame(mainFn.name, mainFn.file.path, mainFn.startLine))
            val header = mainFn.file.content.lines().getOrElse(mainFn.startLine - 1) { "" }
            val isEventEntry = eventHandlerFn != null
            record(
                file = mainFn.file,
                lineNum = mainFn.startLine,
                rawLine = header,
                jumpType = JumpType.ENTRY,
                actionTitle = if (isEventEntry) "Event: ${triggerEvent?.title ?: mainFn.name}" else "Entry: ${mainFn.name}()",
                hinglish = if (isEventEntry) {
                    "Event `${triggerEvent?.title}` trigger hua! Control seedha `${shortFile(mainFn.file.path)}` Line ${mainFn.startLine} (`${mainFn.name}()`) par jump hua."
                } else {
                    "Project execution `${shortFile(mainFn.file.path)}` ke entry function `${mainFn.name}()` (Line ${mainFn.startLine}) se START hua."
                },
                english = if (isEventEntry) {
                    "Event `${triggerEvent?.title}` fired! Control jumped straight to `${shortFile(mainFn.file.path)}:${mainFn.startLine}` (`${mainFn.name}()`)."
                } else {
                    "Execution starts at entry function `${mainFn.name}()` (${shortFile(mainFn.file.path)}:${mainFn.startLine})."
                },
                scope = rootScope,
                customJumpLabel = if (isEventEntry) {
                    "EVENT: ${triggerEvent?.title} ➔ ${shortFile(mainFn.file.path)}:${mainFn.startLine}"
                } else {
                    "START ➔ ${shortFile(mainFn.file.path)}:${mainFn.startLine} (${mainFn.name})"
                }
            )
            val bodyEnd = if (mainFn.isPython) mainFn.endLine else (mainFn.endLine - 1)
            executeRange(
                file = mainFn.file,
                startLine = mainFn.bodyStartLine,
                endLine = bodyEnd,
                scope = rootScope,
                isPython = mainFn.isPython
            )
        } else {
            // Start at top-level statements OUTSIDE function definitions (real JS / Python runtime order!)
            val fnRanges = entryFunctions.map { it.startLine..it.endLine }
            callStack.add(StackFrame("top-level", entryFile.path, 1))
            executeRange(
                file = entryFile,
                startLine = 1,
                endLine = entryFile.content.lines().size,
                scope = rootScope,
                skipRanges = fnRanges,
                isPython = entryFile.language == ProgrammingLanguage.PYTHON,
                firstJumpType = JumpType.ENTRY
            )
        }

        val jumpCount = steps.count { it.jumpType.isKeyJump }
        return ExecutionTrace(
            title = if (files.size > 1) "${entryFile.name} (+${files.size - 1} files)" else entryFile.name,
            language = primaryLanguage,
            files = files,
            steps = steps,
            summaryHinglish = "Real Runtime Jump Engine ne ${steps.size} steps aur $jumpCount key jumps trace kiye.",
            summaryEnglish = "Real Runtime Jump Engine traced ${steps.size} steps with $jumpCount key execution jumps.",
            engineUsed = "Runtime Jump Engine"
        )
    }

    private fun indexAllFunctions(files: List<ProjectFile>): List<FunctionDef> {
        val result = mutableListOf<FunctionDef>()
        val jsKtJavaCpp = Regex("""^(?:export\s+)?(default\s+)?(?:async\s+)?(?:public\s+|private\s+|protected\s+)?(?:static\s+)?(?:function|fun|int|void|double|float|String|boolean)\s+([a-zA-Z_]\w*)\s*\(([^)]*)\)""")
        val pyDef = Regex("""^def\s+([a-zA-Z_]\w*)\s*\(([^)]*)\)\s*:$""")

        files.forEach { file ->
            val lines = file.content.lines()
            val isPy = file.language == ProgrammingLanguage.PYTHON
            lines.forEachIndexed { idx, raw ->
                val trimmed = raw.trim()
                if (isPy) {
                    val m = pyDef.find(trimmed)
                    if (m != null) {
                        val name = m.groupValues[1]
                        val params = parseParams(m.groupValues[2])
                        val endLine = findBlockEnd(lines, idx, true)
                        result.add(
                            FunctionDef(
                                name = name,
                                file = file,
                                startLine = idx + 1,
                                bodyStartLine = idx + 2,
                                endLine = endLine,
                                params = params,
                                isPython = true,
                                isDefaultExport = false
                            )
                        )
                    }
                } else {
                    val m = jsKtJavaCpp.find(trimmed)
                    if (m != null) {
                        val isDefExport = m.groupValues[1].isNotBlank()
                        val name = m.groupValues[2]
                        if (name !in setOf("if", "for", "while", "switch", "catch")) {
                            val params = parseParams(m.groupValues[3])
                            val endLine = findBlockEnd(lines, idx, false)
                            result.add(
                                FunctionDef(
                                    name = name,
                                    file = file,
                                    startLine = idx + 1,
                                    bodyStartLine = idx + 2,
                                    endLine = endLine,
                                    params = params,
                                    isPython = false,
                                    isDefaultExport = isDefExport
                                )
                            )
                        }
                    }
                }
            }
        }
        return result
    }

    private fun parseParams(raw: String): List<String> {
        if (raw.isBlank()) return emptyList()
        return raw.split(",").mapNotNull { part ->
            val clean = part.trim()
                .substringBefore("=")
                .substringBefore(":")
                .trim()
                .substringAfterLast(" ")
                .trim()
            clean.takeIf { it.matches(Regex("[a-zA-Z_]\\w*")) }
        }
    }

    private fun findBlockEnd(lines: List<String>, headerIdx: Int, isPython: Boolean): Int {
        if (isPython) {
            val baseIndent = lines[headerIdx].takeWhile { it == ' ' || it == '\t' }.length
            var endIdx = headerIdx
            for (i in (headerIdx + 1) until lines.size) {
                val l = lines[i]
                if (l.trim().isEmpty()) continue
                val indent = l.takeWhile { it == ' ' || it == '\t' }.length
                if (indent > baseIndent) {
                    endIdx = i
                } else {
                    break
                }
            }
            return endIdx + 1
        } else {
            var depth = 0
            var seenBrace = false
            for (i in headerIdx until lines.size) {
                for (ch in lines[i]) {
                    if (ch == '{') {
                        depth++
                        seenBrace = true
                    } else if (ch == '}') {
                        depth--
                        if (seenBrace && depth <= 0) return i + 1
                    }
                }
            }
            return lines.size
        }
    }

    private fun isIgnorableLine(trimmed: String): Boolean =
        trimmed.isEmpty() ||
            trimmed.startsWith("//") ||
            trimmed.startsWith("#") ||
            trimmed.startsWith("/*") ||
            trimmed.startsWith("*") ||
            trimmed == "{" ||
            trimmed == "}" ||
            trimmed == "};" ||
            trimmed.startsWith("import ") ||
            trimmed.startsWith("from ") ||
            trimmed.startsWith("\"use ") ||
            trimmed.startsWith("'use ") ||
            trimmed.startsWith("using namespace") ||
            trimmed.startsWith("public class")

    private fun cleanVarName(lhsRaw: String): String {
        return lhsRaw
            .removePrefix("const ")
            .removePrefix("let ")
            .removePrefix("var ")
            .removePrefix("val ")
            .removePrefix("int ")
            .removePrefix("double ")
            .removePrefix("float ")
            .removePrefix("String ")
            .removePrefix("boolean ")
            .trim()
            .substringBefore(":")
            .trim()
            .takeIf { it.matches(Regex("[a-zA-Z_]\\w*")) } ?: ""
    }

    private fun findCalledFunction(rhs: String, funcByName: Map<String, FunctionDef>): FunctionDef? {
        return funcByName.values.firstOrNull { fn ->
            Regex("""\b${Regex.escape(fn.name)}\s*\(""").containsMatchIn(rhs)
        }
    }

    private fun extractCallArgs(rhs: String, fnName: String): List<String> {
        val startIdx = rhs.indexOf("$fnName(")
        if (startIdx < 0) return emptyList()
        val after = rhs.substring(startIdx + fnName.length + 1)
        var depth = 0
        var end = after.length
        for (i in after.indices) {
            when (after[i]) {
                '(', '[' -> depth++
                ')' -> if (depth == 0) { end = i; break } else depth--
                ']' -> if (depth > 0) depth--
            }
        }
        val inside = after.substring(0, end).trim()
        if (inside.isEmpty()) return emptyList()
        val args = mutableListOf<String>()
        val cur = StringBuilder()
        var bracketDepth = 0
        for (ch in inside) {
            when (ch) {
                '[', '(', '{' -> { bracketDepth++; cur.append(ch) }
                ']', ')', '}' -> { bracketDepth--; cur.append(ch) }
                ',' -> if (bracketDepth == 0) {
                    args.add(cur.toString().trim())
                    cur.clear()
                } else cur.append(ch)
                else -> cur.append(ch)
            }
        }
        if (cur.isNotEmpty()) args.add(cur.toString().trim())
        return args
    }

    private fun parseArrayElements(raw: String): List<String> {
        val clean = raw.trim()
        if (!clean.startsWith("[") || !clean.endsWith("]")) return emptyList()
        val inner = clean.substring(1, clean.length - 1).trim()
        if (inner.isEmpty()) return emptyList()
        return inner.split(",").map { it.trim() }
    }

    private fun evalCondition(cond: String, scope: Map<String, String>): Boolean {
        val c = cond.trim()
        val ops = listOf(">=", "<=", "==", "!=", ">", "<")
        for (op in ops) {
            val idx = c.indexOf(op)
            if (idx > 0) {
                val leftStr = evalExpr(c.substring(0, idx), scope)
                val rightStr = evalExpr(c.substring(idx + op.length), scope)
                val l = leftStr.toDoubleOrNull()
                val r = rightStr.toDoubleOrNull()
                if (l != null && r != null) {
                    return when (op) {
                        ">=" -> l >= r
                        "<=" -> l <= r
                        "==" -> l == r
                        "!=" -> l != r
                        ">" -> l > r
                        "<" -> l < r
                        else -> false
                    }
                }
                return when (op) {
                    "==" -> leftStr == rightStr
                    "!=" -> leftStr != rightStr
                    else -> false
                }
            }
        }
        return scope[c] == "true"
    }

    private fun evalExpr(rawExpr: String, scope: Map<String, String>): String {
        val clean = rawExpr.trim().removePrefix("await ").trim().removeSuffix(";")
        if (clean.isEmpty()) return "undefined"

        // Ternary: cond ? a : b
        val qIdx = clean.indexOf('?')
        val cIdx = clean.indexOf(':', qIdx + 1)
        if (qIdx > 0 && cIdx > qIdx) {
            val condPart = clean.substring(0, qIdx).trim()
            val truePart = clean.substring(qIdx + 1, cIdx).trim()
            val falsePart = clean.substring(cIdx + 1).trim()
            return if (evalCondition(condPart, scope)) evalExpr(truePart, scope) else evalExpr(falsePart, scope)
        }

        // Object literal shorthand expansion: { orderId, userId, amount, paid: true }
        if (clean.startsWith("{") && clean.endsWith("}")) {
            val inner = clean.substring(1, clean.length - 1).trim()
            val expanded = inner.split(",").joinToString(", ") { entry ->
                val e = entry.trim()
                if (e.contains(":")) {
                    val k = e.substringBefore(":").trim()
                    val v = evalExpr(e.substringAfter(":").trim(), scope)
                    "$k: $v"
                } else {
                    val v = scope[e] ?: e
                    "$e: $v"
                }
            }
            return "{ $expanded }"
        }

        // Array literal
        if (clean.startsWith("[") && clean.endsWith("]")) return clean

        // Quoted string literal
        if ((clean.startsWith("\"") && clean.endsWith("\"") && clean.count { it == '"' } == 2) ||
            (clean.startsWith("'") && clean.endsWith("'") && clean.count { it == '\'' } == 2)
        ) {
            return clean
        }

        // Direct variable lookup
        if (scope.containsKey(clean)) return scope[clean]!!

        // Array length: arr.length or len(arr)
        if (clean.endsWith(".length")) {
            val arrName = clean.removeSuffix(".length").trim()
            val arrVal = scope[arrName]
            if (arrVal != null) return parseArrayElements(arrVal).size.toString()
        }
        val lenMatch = Regex("""^len\(([a-zA-Z_]\w*)\)$""").find(clean)
        if (lenMatch != null) {
            val arrVal = scope[lenMatch.groupValues[1]]
            if (arrVal != null) return parseArrayElements(arrVal).size.toString()
        }

        // Array indexing: arr[i]
        val idxMatch = Regex("""^([a-zA-Z_]\w*)\[([^\]]+)]$""").find(clean)
        if (idxMatch != null) {
            val arrVal = scope[idxMatch.groupValues[1]]
            val idxVal = evalExpr(idxMatch.groupValues[2], scope).toIntOrNull()
            if (arrVal != null && idxVal != null) {
                return parseArrayElements(arrVal).getOrElse(idxVal) { "undefined" }
            }
        }

        // Chained binary math / string concat: handle + / - / * / / / %
        val modMatch = Regex("""^(.+?)\s*%\s*(.+)$""").find(clean)
        if (modMatch != null) {
            val l = evalExpr(modMatch.groupValues[1], scope).toIntOrNull()
            val r = evalExpr(modMatch.groupValues[2], scope).toIntOrNull()
            if (l != null && r != null && r != 0) return (l % r).toString()
        }

        // Handle salary * 20 / 100 (left-to-right for * and /)
        val multiOp = Regex("""^([a-zA-Z0-9_.\[\]]+)\s*\*\s*([a-zA-Z0-9_.\[\]]+)\s*/\s*([a-zA-Z0-9_.\[\]]+)$""").find(clean)
        if (multiOp != null) {
            val a = evalExpr(multiOp.groupValues[1], scope).toDoubleOrNull()
            val b = evalExpr(multiOp.groupValues[2], scope).toDoubleOrNull()
            val c = evalExpr(multiOp.groupValues[3], scope).toDoubleOrNull()
            if (a != null && b != null && c != null && c != 0.0) {
                return formatNumber(a * b / c)
            }
        }

        // Binary arithmetic or string concatenation
        for (op in listOf("+", "-", "*", "/")) {
            val idx = clean.lastIndexOf(" $op ")
            if (idx > 0) {
                val lStr = evalExpr(clean.substring(0, idx), scope)
                val rStr = evalExpr(clean.substring(idx + 3), scope)
                val lNum = lStr.toDoubleOrNull()
                val rNum = rStr.toDoubleOrNull()
                if (lNum != null && rNum != null) {
                    val res = when (op) {
                        "+" -> lNum + rNum
                        "-" -> lNum - rNum
                        "*" -> lNum * rNum
                        "/" -> if (rNum != 0.0) lNum / rNum else Double.NaN
                        else -> Double.NaN
                    }
                    if (!res.isNaN()) return formatNumber(res)
                } else if (op == "+") {
                    val lClean = lStr.trim('"').trim('\'')
                    val rClean = rStr.trim('"').trim('\'')
                    return "\"$lClean$rClean\""
                }
            }
        }

        return clean.take(48)
    }

    private fun formatNumber(v: Double): String {
        return if (v % 1.0 == 0.0) v.toLong().toString() else String.format("%.2f", v).trimEnd('0').trimEnd('.')
    }

    private fun inferType(value: String): String {
        val v = value.trim()
        return when {
            v == "true" || v == "false" -> "bool"
            v.startsWith("[") && v.endsWith("]") -> "array"
            v.startsWith("{") && v.endsWith("}") -> "object"
            v.startsWith("\"") || v.startsWith("'") -> "string"
            v.toIntOrNull() != null -> "int"
            v.toDoubleOrNull() != null -> "number"
            else -> "expr"
        }
    }

    private fun extractPrintText(line: String, scope: Map<String, String>): String {
        val inside = line.substringAfter("(", "").substringBeforeLast(")", "").trim()
        if (inside.isEmpty()) {
            val parts = line.substringAfter("<<", "").split("<<").map { it.trim() }.filter { it != "endl" }
            return parts.joinToString("") { part ->
                if (part.startsWith("\"") && part.endsWith("\"")) part.substring(1, part.length - 1)
                else (scope[part] ?: part).trim('"')
            }
        }
        val parts = inside.split(",", "+").map { part ->
            val p = part.trim()
            if ((p.startsWith("\"") && p.endsWith("\"")) || (p.startsWith("'") && p.endsWith("'"))) {
                p.substring(1, p.length - 1)
            } else {
                (scope[p] ?: p).trim('"')
            }
        }
        return parts.joinToString(" ").replace(Regex("\\s+"), " ").trim()
    }
}
