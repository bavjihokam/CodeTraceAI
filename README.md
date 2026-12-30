# CodeTrace AI (v3.0.0)

Native Android (Kotlin + Jetpack Compose) **Event-Driven Line-by-Line Runtime Jump Flow Visualizer & AI Voice Mentor**.

## Key Features
- **Event-Driven Execution Flow (`EventDetector`)**: Auto-detects `App Start`, UI `onClick` / `onSubmit` handlers, Next.js `"use server"` actions, `route.js` API routes (`GET/POST/PUT/DELETE`), and `useEffect` hooks — plus custom event triggers right inside the Code & Trace screens.
- **Cross-File & Cross-Folder Runtime Jump Tracing**: Traces real runtime execution order (not linear top-to-bottom), tracking `ENTRY`, `CALL`, `CROSS_FILE_CALL`, `LOOP_BACK`, `BRANCH`, and `RETURN` jumps across folders (`app/`, `components/`, `app/actions/`, `lib/`).
- **Persistent Sidebar (`Projects & Stack`)**: Saves opened project folders (via Android Storage Access Framework persistable URIs), displays folder-grouped project files, and shows the live line-by-line jump stack.
- **AI Deep Explain & Natural Hindi Voice Mentor**: Pause on any executed line to get a deep AI explanation spoken aloud via Android TTS in natural Hindi (`hi-IN`) or English (`en-IN`).
- **Live Model Fetch & Dropdown**: Supports Google Gemini (default `gemini-3.1-flash-lite` with live model dropdown & automatic fallback), Groq, OpenRouter, FreeLLMAPI, and local Ollama.
- **Multi-Language Support**: JavaScript / Node.js, Next.js (App Router), Python, Kotlin, Java, and C / C++.

## Build
```bash
gradle assembleDebug
```
