package com.codetrace.ai.data

import android.content.Context
import com.codetrace.ai.model.AiConfig
import com.codetrace.ai.model.ExplainLanguage

class SettingsStore(context: Context) {
    private val prefs = context.getSharedPreferences("codetrace_settings", Context.MODE_PRIVATE)

    fun load(): AiConfig {
        val langName = prefs.getString("explain_lang", ExplainLanguage.HINGLISH.name)
            ?: ExplainLanguage.HINGLISH.name
        val lang = runCatching { ExplainLanguage.valueOf(langName) }.getOrDefault(ExplainLanguage.HINGLISH)
        return AiConfig(
            presetName = prefs.getString("preset_name", "Google Gemini (Free)") ?: "Google Gemini (Free)",
            baseUrl = prefs.getString(
                "base_url",
                "https://generativelanguage.googleapis.com/v1beta/openai/chat/completions"
            ) ?: "https://generativelanguage.googleapis.com/v1beta/openai/chat/completions",
            apiKey = prefs.getString("api_key", "") ?: "",
            model = prefs.getString("model", "gemini-3.1-flash-lite") ?: "gemini-3.1-flash-lite",
            defaultExplainLang = lang
        )
    }

    fun save(config: AiConfig) {
        prefs.edit()
            .putString("preset_name", config.presetName)
            .putString("base_url", config.baseUrl)
            .putString("api_key", config.apiKey)
            .putString("model", config.model)
            .putString("explain_lang", config.defaultExplainLang.name)
            .apply()
    }
}
