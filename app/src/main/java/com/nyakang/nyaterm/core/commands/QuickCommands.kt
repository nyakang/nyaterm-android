package com.nyakang.nyaterm.core.commands

import java.util.UUID
import kotlinx.serialization.Serializable
import kotlinx.serialization.json.*

/** Keep the original desktop fields, including fields this client does not understand. */
@Serializable
data class QuickCommand(
    val fields: JsonObject,
    val legacyShellParameters: Boolean = false,
    val lastUsedAt: Long = 0,
) {
    val id get() = fields.text("id")
    val label get() = fields.text("label")
    val command get() = fields.text("command")
    val categoryId get() = fields.text("category_id").ifEmpty { null }
    val description get() = fields.text("description")
    val pinned get() = (fields["pinned"] as? JsonPrimitive)?.booleanOrNull == true
    val directSend get() = (fields["direct_send"] as? JsonPrimitive)?.booleanOrNull == true
    val rawSend get() = (fields["raw_send"] as? JsonPrimitive)?.booleanOrNull == true
    val executionMode get() = fields.text("execution_mode").ifEmpty { "execute" }
    val sortOrder get() = (fields["sort_order"] as? JsonPrimitive)?.intOrNull ?: 0
    fun edit(vararg values: Pair<String, JsonElement>): QuickCommand =
        copy(fields = JsonObject(fields + values))

    override fun toString() = "QuickCommand(redacted)"

    companion object {
        fun create(label: String = "", command: String = "") = QuickCommand(buildJsonObject {
            put("id", UUID.randomUUID().toString())
            put("label", label)
            put("command", command)
            put("execution_mode", "append")
            put("created_at", System.currentTimeMillis())
        })
    }
}

@Serializable
data class QuickCommandCategory(val fields: JsonObject) {
    val id get() = fields.text("id")
    val name get() = fields.text("name")
    val parentId get() = fields.text("parent_id").ifEmpty { null }
    val sortOrder get() = (fields["sort_order"] as? JsonPrimitive)?.intOrNull ?: 0
    fun edit(vararg values: Pair<String, JsonElement>) = copy(fields = JsonObject(fields + values))
}

@Serializable
data class QuickCommandLibrary(
    val commands: List<QuickCommand> = emptyList(),
    val categories: List<QuickCommandCategory> = emptyList(),
) {
    fun validate(): QuickCommandLibrary {
        require(commands.all { it.id.isNotBlank() && it.fields["command"] is JsonPrimitive &&
            (it.fields["command"] as JsonPrimitive).isString && it.label.isNotBlank() }) { "Invalid command record" }
        require(categories.all { it.id.isNotBlank() && it.name.isNotBlank() }) { "Invalid category record" }
        require(commands.map { it.id }.distinct().size == commands.size) { "Duplicate command IDs" }
        require(categories.map { it.id }.distinct().size == categories.size) { "Duplicate category IDs" }
        val byId = categories.associateBy { it.id }
        require(commands.all { it.categoryId == null || it.categoryId in byId }) { "Missing command category" }
        categories.forEach { category ->
            val visited = mutableSetOf(category.id)
            var parent = category.parentId
            while (parent != null) {
                require(visited.add(parent)) { "Category cycle" }
                parent = requireNotNull(byId[parent]) { "Missing parent category" }.parentId
            }
        }
        return this
    }

    fun categoryPath(id: String?): String {
        val byId = categories.associateBy { it.id }
        val parts = mutableListOf<String>()
        var current = id
        val seen = mutableSetOf<String>()
        while (current != null && seen.add(current)) {
            val category = byId[current] ?: break
            parts.add(category.name)
            current = category.parentId
        }
        return parts.reversed().joinToString(" / ")
    }

    fun isInCategory(command: QuickCommand, id: String): Boolean {
        var current = command.categoryId
        val seen = mutableSetOf<String>()
        while (current != null && seen.add(current)) {
            if (current == id) return true
            current = categories.firstOrNull { it.id == current }?.parentId
        }
        return false
    }

    /** Selecting a category includes descendants; ancestors are retained for valid references. */
    fun categorySubtree(id: String): Set<String> = categories.filter { category ->
        var current: String? = category.id
        val seen = mutableSetOf<String>()
        while (current != null && seen.add(current)) {
            if (current == id) return@filter true
            current = categories.firstOrNull { it.id == current }?.parentId
        }
        false
    }.map { it.id }.toSet()

    fun selectCategories(ids: Set<String?>, includeDescendants: Boolean = true): QuickCommandLibrary {
        val selected = commands.filter { command ->
            if (!includeDescendants) command.categoryId in ids else
                (command.categoryId == null && null in ids) || ids.filterNotNull().any { isInCategory(command, it) }
        }
        val keep = mutableSetOf<String>()
        fun include(id: String?) {
            var current = id
            while (current != null && keep.add(current)) current = categories.first { it.id == current }.parentId
        }
        categories.forEach { category ->
            var current: String? = category.id
            while (current != null) {
                if (current in ids) { include(category.id); break }
                current = if (includeDescendants) categories.first { it.id == current }.parentId else null
            }
        }
        selected.forEach { include(it.categoryId) }
        return copy(commands = selected, categories = categories.filter { it.id in keep }).validate()
    }

    fun deleteCategory(id: String): QuickCommandLibrary {
        val parent = categories.firstOrNull { it.id == id }?.parentId
        return copy(
            commands = commands.map { if (it.categoryId == id) it.edit("category_id" to JsonNull) else it },
            categories = categories.filterNot { it.id == id }.map {
                if (it.parentId == id) it.edit("parent_id" to (parent?.let(::JsonPrimitive) ?: JsonNull)) else it
            },
        ).validate()
    }

    companion object {
        fun fromDesktop(value: JsonObject): QuickCommandLibrary {
            val commands = value["commands"] as? JsonArray ?: error("Missing commands")
            val categories = value["categories"] as? JsonArray ?: error("Missing categories")
            return QuickCommandLibrary(commands.map { QuickCommand(it.jsonObject) },
                categories.map { QuickCommandCategory(it.jsonObject) }).validate()
        }
    }
}

enum class QuickCommandMergeMode { SKIP_EXISTING, OVERWRITE, KEEP_BOTH }

fun mergeQuickCommands(current: QuickCommandLibrary, incoming: QuickCommandLibrary, mode: QuickCommandMergeMode): QuickCommandLibrary {
    current.validate()
    incoming.validate()
    val categoryIds = incoming.categories.associate { category -> category.id to
        if (mode == QuickCommandMergeMode.KEEP_BOTH && current.categories.any { it.id == category.id }) UUID.randomUUID().toString() else category.id }
    val categories = current.categories.associateBy { it.id }.toMutableMap()
    incoming.categories.forEach { original ->
        val id = categoryIds.getValue(original.id)
        var mapped = original
        if (id != original.id) mapped = mapped.edit("id" to JsonPrimitive(id))
        val parent = original.parentId?.let { categoryIds.getValue(it) }
        if (parent != original.parentId) mapped = mapped.edit("parent_id" to (parent?.let(::JsonPrimitive) ?: JsonNull))
        if (mode != QuickCommandMergeMode.SKIP_EXISTING || id !in categories) categories[id] = mapped
    }
    val commands = current.commands.associateBy { it.id }.toMutableMap()
    incoming.commands.forEach { original ->
        val id = if (mode == QuickCommandMergeMode.KEEP_BOTH && original.id in commands) UUID.randomUUID().toString() else original.id
        var mapped = original
        if (id != original.id) mapped = mapped.edit("id" to JsonPrimitive(id))
        val category = original.categoryId?.let { categoryIds.getValue(it) }
        if (category != original.categoryId) mapped = mapped.edit("category_id" to (category?.let(::JsonPrimitive) ?: JsonNull))
        if (mode != QuickCommandMergeMode.SKIP_EXISTING || id !in commands) commands[id] = mapped
    }
    return QuickCommandLibrary(commands.values.toList(), categories.values.toList()).validate()
}

internal fun JsonObject.text(key: String): String = (get(key) as? JsonPrimitive)?.contentOrNull.orEmpty()
