package com.codetrace.ai.engine

import android.content.Context
import android.speech.tts.TextToSpeech
import android.speech.tts.UtteranceProgressListener
import android.speech.tts.Voice
import com.codetrace.ai.model.ExplainLanguage
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import java.util.Locale

class VoiceExplainer(context: Context) {

    private var tts: TextToSpeech? = null
    private var isReady = false

    private val _isSpeaking = MutableStateFlow(false)
    val isSpeaking: StateFlow<Boolean> = _isSpeaking.asStateFlow()

    init {
        tts = TextToSpeech(context.applicationContext) { status ->
            if (status == TextToSpeech.SUCCESS) {
                isReady = true
                tts?.setPitch(1.0f)
                tts?.setSpeechRate(0.96f)
                tts?.setOnUtteranceProgressListener(object : UtteranceProgressListener() {
                    override fun onStart(utteranceId: String?) {
                        _isSpeaking.value = true
                    }

                    override fun onDone(utteranceId: String?) {
                        _isSpeaking.value = false
                    }

                    @Deprecated("Deprecated in Java")
                    override fun onError(utteranceId: String?) {
                        _isSpeaking.value = false
                    }

                    override fun onError(utteranceId: String?, errorCode: Int) {
                        _isSpeaking.value = false
                    }
                })
            }
        }
    }

    fun speak(text: String, lang: ExplainLanguage) {
        if (!isReady || text.isBlank()) return
        val engine = tts ?: return

        val targetLocale = when (lang) {
            ExplainLanguage.HINGLISH -> Locale.forLanguageTag("hi-IN")
            ExplainLanguage.ENGLISH -> Locale.forLanguageTag("en-IN")
        }

        val bestVoice = pickBestVoice(engine, targetLocale)
        if (bestVoice != null) {
            engine.voice = bestVoice
        } else {
            val res = engine.setLanguage(targetLocale)
            if (res == TextToSpeech.LANG_MISSING_DATA || res == TextToSpeech.LANG_NOT_SUPPORTED) {
                engine.setLanguage(Locale.forLanguageTag("en-IN"))
            }
        }

        engine.setPitch(1.0f)
        engine.setSpeechRate(if (lang == ExplainLanguage.HINGLISH) 0.98f else 0.95f)

        val cleaned = cleanForSpeech(text, lang)
        engine.stop()
        _isSpeaking.value = true
        engine.speak(cleaned, TextToSpeech.QUEUE_FLUSH, null, "codetrace_${System.currentTimeMillis()}")
    }

    private fun pickBestVoice(engine: TextToSpeech, locale: Locale): Voice? {
        val voices = runCatching { engine.voices }.getOrNull() ?: return null
        val matching = voices.filter { v ->
            v.locale.language.equals(locale.language, ignoreCase = true) &&
                (locale.country.isBlank() || v.locale.country.equals(locale.country, ignoreCase = true)) &&
                !v.isNetworkConnectionRequired
        }.ifEmpty {
            voices.filter { v ->
                v.locale.language.equals(locale.language, ignoreCase = true)
            }
        }
        return matching.maxByOrNull { it.quality }
    }

    fun stop() {
        tts?.stop()
        _isSpeaking.value = false
    }

    fun shutdown() {
        tts?.stop()
        tts?.shutdown()
        tts = null
        _isSpeaking.value = false
    }

    private fun cleanForSpeech(raw: String, lang: ExplainLanguage): String {
        val arrowWord = if (lang == ExplainLanguage.HINGLISH) " से " else " to "
        return raw
            .replace("```", " ")
            .replace("`", "")
            .replace("**", "")
            .replace("##", "")
            .replace("#", "")
            .replace("➔", arrowWord)
            .replace("->", arrowWord)
            .replace("==", " equals ")
            .replace("!=", " not equals ")
            .replace(">=", " greater than or equal to ")
            .replace("<=", " less than or equal to ")
            .replace(Regex("\\s+"), " ")
            .trim()
    }
}
