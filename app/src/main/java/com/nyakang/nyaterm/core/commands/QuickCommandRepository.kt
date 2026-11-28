package com.nyakang.nyaterm.core.commands

import android.content.Context
import java.util.UUID
import kotlinx.serialization.encodeToString
import kotlinx.serialization.json.*

/** Called only by the workspace writer queue. A library and migration marker commit together. */
internal class QuickCommandRepository(context: Context) {
    private val preferences = context.getSharedPreferences("nya_quick_commands", Context.MODE_PRIVATE)
    private val legacy = context.getSharedPreferences("terminal_snippets", Context.MODE_PRIVATE)
    private val json = Json { ignoreUnknownKeys = true; encodeDefaults = true }

    fun load(): QuickCommandLibrary {
        val library = preferences.getString("library", null)?.let {
            json.decodeFromString<QuickCommandLibrary>(it).validate()
        } ?: QuickCommandLibrary()
        if (preferences.getBoolean("migrated", false)) return library
        val snippets = json.parseToJsonElement(legacy.getString("items", "[]")!!).jsonArray.map { it.jsonPrimitive.content }
        val migrated = migrateLegacySnippets(library, snippets)
        save(migrated)
        return migrated
    }

    fun save(library: QuickCommandLibrary) {
        library.validate()
        val previous = preferences.getString("library", null)
        val migrated = preferences.getBoolean("migrated", false)
        if (!preferences.edit().putString("library", json.encodeToString(library))
                .putBoolean("migrated", true).commit()) {
            // SharedPreferences changes its memory cache even when disk commit fails.
            preferences.edit().putString("library", previous).putBoolean("migrated", migrated).commit()
            error("Could not persist quick commands")
        }
    }
}

internal fun migrateLegacySnippets(library: QuickCommandLibrary, snippets: List<String>): QuickCommandLibrary {
    val commands = library.commands.associateBy { it.id }.toMutableMap()
    snippets.distinct().filter(String::isNotBlank).forEach { text ->
        val id = UUID.nameUUIDFromBytes(("nyaterm-legacy-snippet:" + text).toByteArray(Charsets.UTF_8)).toString()
        commands.putIfAbsent(id, QuickCommand(buildJsonObject {
            put("id", id)
            put("label", text.lineSequence().firstOrNull { it.isNotBlank() }.orEmpty().take(80))
            put("command", text)
            put("execution_mode", "append")
        }, legacyShellParameters = true))
    }
    return library.copy(commands = commands.values.toList()).validate()
}
