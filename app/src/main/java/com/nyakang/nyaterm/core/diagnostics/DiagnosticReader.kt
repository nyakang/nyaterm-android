package com.nyakang.nyaterm.core.diagnostics

import java.io.File
import java.io.RandomAccessFile
import kotlinx.serialization.json.*

/** Reverse traversal keeps pagination bounded and shows recent events first, without loading files. */
internal fun visitDiagnosticEntries(file: File, visit: (JsonObject) -> Boolean) {
    if (!file.isFile) return
    RandomAccessFile(file, "r").use { input ->
        val block = ByteArray(4096)
        val reversedLine = ByteArray(16 * 1024)
        var count = 0
        var oversized = false
        var position = input.length()
        while (position > 0) {
            val size = minOf(block.size.toLong(), position).toInt()
            position -= size
            input.seek(position)
            input.readFully(block, 0, size)
            for (index in size - 1 downTo 0) {
                if (block[index] == 10.toByte()) {
                    if (!oversized && count > 0) decodeReversedLine(reversedLine, count)?.let { if (!visit(it)) return }
                    count = 0
                    oversized = false
                } else if (count < reversedLine.size) {
                    reversedLine[count++] = block[index]
                } else oversized = true
            }
        }
        if (!oversized && count > 0) decodeReversedLine(reversedLine, count)?.let { if (!visit(it)) return }
    }
}

private fun decodeReversedLine(bytes: ByteArray, size: Int): JsonObject? = try {
    Json.parseToJsonElement(ByteArray(size) { bytes[size - it - 1] }.toString(Charsets.UTF_8)).jsonObject.takeIf { entry ->
        entry["time"]?.jsonPrimitive?.longOrNull != null &&
            entry["level"]?.jsonPrimitive?.content in DiagnosticLevel.entries.map { it.name } &&
            entry["module"]?.jsonPrimitive?.content in DiagnosticModule.entries.map { it.name } &&
            entry["event"]?.jsonPrimitive?.isString == true
    }
} catch (_: Exception) { null }
