package com.nyakang.nyaterm.core.terminal

/** Parameters are literal shell arguments, never interpolated as executable shell syntax. */
internal object CommandSnippet {
    private val parameter = Regex("\\{\\{([A-Za-z_][A-Za-z0-9_]*)\\}\\}")
    fun parameters(template: String): List<String> = parameter.findAll(template).map { it.groupValues[1] }.distinct().toList()
    fun validTemplate(template: String): Boolean {
        if (parameters(template).isEmpty()) return true
        if ("`" in template || "$" + "(" in template || "<<" in template) return false
        var quote: Char? = null
        var escaped = false
        val starts = parameter.findAll(template).associateBy { it.range.first }
        for (index in template.indices) {
            val character = template[index]
            val match = starts[index]
            if (match != null) {
                if (quote != null || escaped) return false
                if (index > 0 && !template[index - 1].isWhitespace()) return false
                if (match.range.last < template.lastIndex && !template[match.range.last + 1].isWhitespace()) return false
            }
            if (escaped) { escaped = false; continue }
            if (character == '\\' && quote != '\'') { escaped = true; continue }
            if (character == quote) quote = null
            else if (quote == null && character in "\'\"") quote = character
        }
        return quote == null && !escaped
    }
    fun expand(template: String, values: Map<String, String>): String {
        require(validTemplate(template)) { "Placeholders must be standalone, unquoted arguments in simple shell commands" }
        return parameter.replace(template) {
        val value = requireNotNull(values[it.groupValues[1]]) { "Missing parameter" }
        require(value.none { c -> c == '\u0000' || c == '\u001b' })
        "'" + value.replace("'", "'\\''") + "'"
        }
    }
}
