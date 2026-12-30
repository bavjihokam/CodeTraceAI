package com.codetrace.ai.engine

import com.codetrace.ai.model.DetectedEvent
import com.codetrace.ai.model.EventTriggerType
import com.codetrace.ai.model.ProjectFile

/**
 * Scans all loaded project files to discover real triggerable events:
 * - App Start / Initial Render
 * - UI Click / Submit / Change handlers (onClick, onSubmit, onChange, setOnClickListener)
 * - Next.js Server Actions ("use server" exported functions)
 * - Next.js / Express API Routes (GET, POST, PUT, DELETE)
 * - React useEffect / Android onCreate lifecycle events
 */
object EventDetector {

    fun detectEvents(files: List<ProjectFile>): List<DetectedEvent> {
        val events = mutableListOf<DetectedEvent>()

        // Always include App Start as the first event
        val entryFile = files.firstOrNull()
        events.add(
            DetectedEvent(
                id = "app_start",
                title = "App Start / Initial Load",
                subtitle = entryFile?.path ?: "Entry point",
                type = EventTriggerType.APP_START,
                filePath = entryFile?.path,
                line = 1,
                handlerName = null
            )
        )

        val seenKeys = mutableSetOf<String>()

        val clickRegex = Regex("""onClick\s*=\s*\{\s*(?:\(\)\s*=>\s*)?([a-zA-Z_]\w*)""")
        val submitRegex = Regex("""onSubmit\s*=\s*\{\s*(?:\([^)]*\)\s*=>\s*)?([a-zA-Z_]\w*)""")
        val actionPropRegex = Regex("""action\s*=\s*\{\s*([a-zA-Z_]\w*)\s*\}""")
        val apiMethodRegex = Regex("""export\s+(?:async\s+)?function\s+(GET|POST|PUT|PATCH|DELETE)\s*\(""")
        val expressRouteRegex = Regex("""(?:app|router)\.(get|post|put|delete)\s*\(\s*["']([^"']+)["']""")
        val serverActionFnRegex = Regex("""export\s+(?:async\s+)?function\s+([a-zA-Z_]\w*)\s*\(""")
        val handlerFnRegex = Regex("""(?:function|const|fun|def)\s+(handle[A-Z]\w*|on[A-Z]\w*)\b""")
        val effectRegex = Regex("""\buseEffect\s*\(""")

        files.forEach { file ->
            val isServerActionFile = file.content.contains("\"use server\"") || file.content.contains("'use server'")
            val isRouteFile = file.name.startsWith("route.")
            val shortFile = file.path.substringAfterLast('/')

            file.content.lines().forEachIndexed { idx, rawLine ->
                val lineNum = idx + 1
                val line = rawLine.trim()

                // 1. onClick={handle...}
                clickRegex.find(line)?.let { m ->
                    val fn = m.groupValues[1]
                    val key = "click:$fn"
                    if (seenKeys.add(key)) {
                        events.add(
                            DetectedEvent(
                                id = key,
                                title = "Click: $fn()",
                                subtitle = "$shortFile:$lineNum",
                                type = EventTriggerType.CLICK,
                                filePath = file.path,
                                line = lineNum,
                                handlerName = fn
                            )
                        )
                    }
                }

                // 2. onSubmit={handle...}
                submitRegex.find(line)?.let { m ->
                    val fn = m.groupValues[1]
                    val key = "submit:$fn"
                    if (seenKeys.add(key)) {
                        events.add(
                            DetectedEvent(
                                id = key,
                                title = "Submit: $fn()",
                                subtitle = "$shortFile:$lineNum",
                                type = EventTriggerType.SUBMIT,
                                filePath = file.path,
                                line = lineNum,
                                handlerName = fn
                            )
                        )
                    }
                }

                // 3. Form action={createOrder}
                actionPropRegex.find(line)?.let { m ->
                    val fn = m.groupValues[1]
                    val key = "action:$fn"
                    if (seenKeys.add(key)) {
                        events.add(
                            DetectedEvent(
                                id = key,
                                title = "Action: $fn()",
                                subtitle = "$shortFile:$lineNum",
                                type = EventTriggerType.ACTION,
                                filePath = file.path,
                                line = lineNum,
                                handlerName = fn
                            )
                        )
                    }
                }

                // 4. Next.js API Route GET/POST/PUT/DELETE
                if (isRouteFile) {
                    apiMethodRegex.find(line)?.let { m ->
                        val method = m.groupValues[1]
                        val routePath = "/" + file.path.substringBeforeLast("/route.").removePrefix("src/").removePrefix("app/")
                        val key = "api:$method:$routePath"
                        if (seenKeys.add(key)) {
                            events.add(
                                DetectedEvent(
                                    id = key,
                                    title = "$method $routePath",
                                    subtitle = "$shortFile:$lineNum",
                                    type = EventTriggerType.API,
                                    filePath = file.path,
                                    line = lineNum,
                                    handlerName = method
                                )
                            )
                        }
                    }
                }

                // 5. Express/Node routes
                expressRouteRegex.find(line)?.let { m ->
                    val method = m.groupValues[1].uppercase()
                    val route = m.groupValues[2]
                    val key = "express:$method:$route"
                    if (seenKeys.add(key)) {
                        events.add(
                            DetectedEvent(
                                id = key,
                                title = "$method $route",
                                subtitle = "$shortFile:$lineNum",
                                type = EventTriggerType.API,
                                filePath = file.path,
                                line = lineNum,
                                handlerName = null
                            )
                        )
                    }
                }

                // 6. Server Action exported functions
                if (isServerActionFile) {
                    serverActionFnRegex.find(line)?.let { m ->
                        val fn = m.groupValues[1]
                        val key = "action:$fn"
                        if (seenKeys.add(key)) {
                            events.add(
                                DetectedEvent(
                                    id = key,
                                    title = "Server Action: $fn()",
                                    subtitle = "$shortFile:$lineNum",
                                    type = EventTriggerType.ACTION,
                                    filePath = file.path,
                                    line = lineNum,
                                    handlerName = fn
                                )
                            )
                        }
                    }
                }

                // 7. handleX / onX handler functions
                handlerFnRegex.find(line)?.let { m ->
                    val fn = m.groupValues[1]
                    val key = "click:$fn"
                    if (seenKeys.add(key)) {
                        events.add(
                            DetectedEvent(
                                id = key,
                                title = "Trigger: $fn()",
                                subtitle = "$shortFile:$lineNum",
                                type = EventTriggerType.CLICK,
                                filePath = file.path,
                                line = lineNum,
                                handlerName = fn
                            )
                        )
                    }
                }

                // 8. useEffect lifecycle
                if (effectRegex.containsMatchIn(line)) {
                    val key = "effect:${file.path}:$lineNum"
                    if (seenKeys.add(key)) {
                        events.add(
                            DetectedEvent(
                                id = key,
                                title = "useEffect ($shortFile)",
                                subtitle = "$shortFile:$lineNum",
                                type = EventTriggerType.LIFECYCLE,
                                filePath = file.path,
                                line = lineNum,
                                handlerName = null
                            )
                        )
                    }
                }
            }
        }

        return events.take(14)
    }
}
