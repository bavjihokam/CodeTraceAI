package com.codetrace.ai.model

enum class ProgrammingLanguage(
    val displayName: String,
    val shortName: String,
    val defaultFileName: String,
    val extensions: List<String>
) {
    JAVASCRIPT("JavaScript / Node.js", "JS", "index.js", listOf("js", "mjs", "cjs")),
    NEXTJS("Next.js (App Router)", "Next.js", "app/page.jsx", listOf("jsx", "js")),
    PYTHON("Python", "Python", "main.py", listOf("py")),
    KOTLIN("Kotlin", "Kotlin", "Main.kt", listOf("kt", "kts")),
    JAVA("Java", "Java", "Main.java", listOf("java")),
    CPP("C / C++", "C++", "main.cpp", listOf("cpp", "cc", "c", "h", "hpp"));

    companion object {
        fun fromFileName(name: String): ProgrammingLanguage {
            val ext = name.substringAfterLast('.', "").lowercase()
            return entries.firstOrNull { ext in it.extensions } ?: JAVASCRIPT
        }
    }
}

enum class ExplainLanguage(val label: String) {
    HINGLISH("Hinglish"),
    ENGLISH("English")
}

enum class WorkspaceMode {
    SINGLE_EDITOR,
    PROJECT_FOLDER
}

enum class JumpType(val badge: String, val isKeyJump: Boolean) {
    ENTRY("START", true),
    NEXT("NEXT", false),
    CALL("CALL JUMP", true),
    CROSS_FILE_CALL("FILE JUMP", true),
    LOOP_BACK("LOOP JUMP", true),
    BRANCH("BRANCH", true),
    RETURN("RETURN JUMP", true);

    companion object {
        fun fromString(raw: String?): JumpType {
            return entries.firstOrNull { it.name.equals(raw?.trim(), ignoreCase = true) } ?: NEXT
        }
    }
}

enum class EventTriggerType(val badge: String) {
    APP_START("APP START"),
    CLICK("CLICK"),
    SUBMIT("SUBMIT"),
    API("API"),
    ACTION("ACTION"),
    LIFECYCLE("EFFECT"),
    CUSTOM("EVENT")
}

data class DetectedEvent(
    val id: String,
    val title: String,
    val subtitle: String,
    val type: EventTriggerType,
    val filePath: String? = null,
    val line: Int? = null,
    val handlerName: String? = null
)

data class ProjectFile(
    val path: String,
    val name: String,
    val content: String,
    val language: ProgrammingLanguage = ProgrammingLanguage.fromFileName(name)
)

data class VariableState(
    val name: String,
    val value: String,
    val type: String = "",
    val changed: Boolean = false,
    val previousValue: String? = null
)

data class StackFrame(
    val functionName: String,
    val fileName: String,
    val line: Int
)

data class TraceStep(
    val stepNumber: Int,
    val fileName: String,
    val line: Int,
    val codeLine: String,
    val actionTitle: String,
    val explanationHinglish: String,
    val explanationEnglish: String,
    val variables: List<VariableState> = emptyList(),
    val callStack: List<StackFrame> = emptyList(),
    val consoleOutput: List<String> = emptyList(),
    val changeSummary: String? = null,
    val jumpType: JumpType = JumpType.NEXT,
    val fromFile: String? = null,
    val fromLine: Int? = null,
    val jumpLabel: String? = null
) {
    fun explanation(lang: ExplainLanguage): String =
        if (lang == ExplainLanguage.HINGLISH) explanationHinglish else explanationEnglish
}

data class ExecutionTrace(
    val title: String,
    val language: ProgrammingLanguage,
    val files: List<ProjectFile>,
    val steps: List<TraceStep>,
    val summaryHinglish: String,
    val summaryEnglish: String,
    val engineUsed: String
)

data class ChatMessage(
    val id: Long = System.nanoTime(),
    val isUser: Boolean,
    val text: String,
    val stepRef: Int? = null
)

data class AiConfig(
    val presetName: String = "Google Gemini (Free)",
    val baseUrl: String = "https://generativelanguage.googleapis.com/v1beta/openai/chat/completions",
    val apiKey: String = "",
    val model: String = "gemini-3.1-flash-lite",
    val defaultExplainLang: ExplainLanguage = ExplainLanguage.HINGLISH
)
