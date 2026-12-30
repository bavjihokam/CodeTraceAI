package com.codetrace.ai.data

import android.content.Context
import com.google.gson.Gson
import com.google.gson.reflect.TypeToken

data class SavedProjectEntry(
    val id: String,
    val name: String,
    val treeUri: String? = null,
    val isDemo: Boolean = false,
    val fileCount: Int = 0,
    val lastOpenedMs: Long = System.currentTimeMillis()
)

class SavedProjectsStore(context: Context) {
    private val prefs = context.getSharedPreferences("codetrace_saved_projects", Context.MODE_PRIVATE)
    private val gson = Gson()

    fun loadAll(): List<SavedProjectEntry> {
        val raw = prefs.getString("projects_json", null) ?: return emptyList()
        return runCatching {
            val type = object : TypeToken<List<SavedProjectEntry>>() {}.type
            gson.fromJson<List<SavedProjectEntry>>(raw, type) ?: emptyList()
        }.getOrDefault(emptyList())
            .sortedByDescending { it.lastOpenedMs }
    }

    fun saveOrUpdate(entry: SavedProjectEntry): List<SavedProjectEntry> {
        val current = loadAll().filterNot { it.id == entry.id }.toMutableList()
        current.add(0, entry.copy(lastOpenedMs = System.currentTimeMillis()))
        val trimmed = current.take(15)
        prefs.edit().putString("projects_json", gson.toJson(trimmed)).apply()
        return trimmed
    }

    fun remove(id: String): List<SavedProjectEntry> {
        val updated = loadAll().filterNot { it.id == id }
        prefs.edit().putString("projects_json", gson.toJson(updated)).apply()
        return updated
    }
}
