package com.nyakang.nyaterm.core.host

/** A deliberately small SSH grammar: never execute input or silently ignore options. */
internal object QuickConnect {
    fun parse(input: String): HostProfile {
        val tokens = input.trim().split(Regex("\\s+"))
        require(tokens.isNotEmpty() && tokens.none { it.any { c -> c in "'\";|&`$\\\n\r" } })
        var port = 22
        var user = ""
        var target: String? = null
        var index = if (tokens.first() == "ssh") 1 else 0
        while (index < tokens.size) {
            val token = tokens[index++]
            when (token) {
                "-p" -> port = tokens.getOrNull(index++)?.toIntOrNull() ?: error("Invalid port")
                "-l" -> user = tokens.getOrNull(index++) ?: error("Missing user")
                else -> {
                    require(!token.startsWith('-') && target == null) { "Unsupported SSH option or command" }
                    target = token
                }
            }
        }
        val destination = requireNotNull(target)
        val address = destination.substringAfterLast('@').removeSurrounding("[", "]")
        if ('@' in destination) {
            require(user.isEmpty()) { "Duplicate username" }
            user = destination.substringBeforeLast('@')
            require(user.isNotBlank() && '@' !in user)
        }
        require(address.isNotBlank() && address.all { it.isLetterOrDigit() || it in ".-:_%" } && ' ' !in address)
        require(user.isEmpty() || !user.startsWith("-"))
        require(user.none { it.isWhitespace() || it in ":/" })
        return HostProfile(java.util.UUID.randomUUID().toString(), address, address, port, user)
    }
}
