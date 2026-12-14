package com.nyakang.nyaterm.core.commands

import com.nyakang.nyaterm.core.terminal.CommandSnippet
import kotlinx.serialization.json.JsonNull

data class QuickCommandVariable(val token: String, val name: String, val default: String, val options: List<String>)
enum class QuickCommandIssue { EMPTY, MODE, SEGMENTED, PAUSE, TEMPLATE }

/** Produces terminal text, not a shell command executed by the Android process. */
object QuickCommandTemplate {
    private val token = Regex("\\{\\{(.*?)\\}\\}", RegexOption.DOT_MATCHES_ALL)

    fun directPayload(command: QuickCommand): ByteArray? {
        if (!command.directSend || issue(command) != null || variables(command).isNotEmpty()) return null
        val text = expand(command, emptyMap())
        return if (text.isEmpty()) null else payload(text, command.executionMode == "execute")
    }

    fun variables(command: QuickCommand): List<QuickCommandVariable> {
        if (command.rawSend) return emptyList()
        if (command.legacyShellParameters) return CommandSnippet.parameters(command.command).map {
            QuickCommandVariable("{{$it}}", it, "", emptyList())
        }
        return token.findAll(command.command).filter { it.groupValues[1].isNotEmpty() }.distinctBy { it.value }.map {
            val content = it.groupValues[1]
            val options = if ('|' in content) content.split('|')[1].split(',').map(String::trim) else emptyList()
            val name = content.substringBefore('|').substringBefore('=').trim()
            val default = if (options.isNotEmpty()) options.first() else if ('=' in content) content.split('=')[1].trim() else ""
            QuickCommandVariable(it.value, name, default, options)
        }.toList()
    }

    fun issue(command: QuickCommand): QuickCommandIssue? {
        if (command.command.isBlank()) return QuickCommandIssue.EMPTY
        if (command.executionMode !in listOf("append", "execute")) return QuickCommandIssue.MODE
        if (command.fields["segmented_send"]?.let { it != JsonNull } == true) return QuickCommandIssue.SEGMENTED
        if (command.rawSend) return null
        if (command.legacyShellParameters) return if (CommandSnippet.validTemplate(command.command)) null else QuickCommandIssue.TEMPLATE
        val remainder = token.replace(command.command, "")
        if ("{{" in remainder || variables(command).any { it.name.isBlank() }) return QuickCommandIssue.TEMPLATE
        return try { decodeEscapes(remainder); null } catch (_: IllegalArgumentException) { QuickCommandIssue.PAUSE }
    }

    fun expand(command: QuickCommand, values: Map<String, String>): String {
        require(issue(command) == null) { "Unsupported command" }
        if (command.rawSend) return command.command
        if (command.legacyShellParameters) return CommandSnippet.expand(command.command, values)
        val definitions = variables(command).associateBy { it.token }
        val result = StringBuilder()
        var start = 0
        token.findAll(command.command).forEach { match ->
            result.append(decodeEscapes(command.command.substring(start, match.range.first)))
            val variable = definitions[match.value]
            result.append(if (variable == null) match.value else requireNotNull(values[variable.name]) { "Missing parameter" })
            start = match.range.last + 1
        }
        result.append(decodeEscapes(command.command.substring(start)))
        return result.toString()
    }

    fun payload(text: String, execute: Boolean): ByteArray {
        require(text.isNotEmpty()) { "Empty command" }
        return (text + if (execute && !text.endsWith('\r') && !text.endsWith('\n')) "\r" else "").toByteArray(Charsets.UTF_8)
    }

    fun visibleControls(text: String): String = buildString {
        text.forEach { c -> when (c) {
            '\n' -> append("␊\n")
            '\r' -> append("␍")
            '\t' -> append("⇥")
            else -> if (c.code < 32 || c.code == 127) append("\\u%04x".format(c.code)) else append(c)
        } }
    }

    private fun decodeEscapes(text: String): String = buildString {
        var i = 0
        while (i < text.length) {
            val c = text[i++]
            if (c != '\\' || i == text.length) { append(c); continue }
            when (val next = text[i++]) {
                'r' -> append('\r')
                'n' -> append('\n')
                't' -> append('\t')
                '\\' -> append('\\')
                'p' -> throw IllegalArgumentException("Pause is not supported")
                else -> { append('\\'); append(next) }
            }
        }
    }
}
