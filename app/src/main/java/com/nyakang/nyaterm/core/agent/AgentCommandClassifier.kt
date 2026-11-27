package com.nyakang.nyaterm.core.agent

object AgentCommandClassifier {
    private val dangerousPatterns =
        listOf(
            Regex(
                """(^|[;&|]\s*)rm\s+(-[^\n]*r[^\n]*f|-[^\n]*f[^\n]*r)\b""",
                RegexOption.IGNORE_CASE,
            ),
            Regex(
                """\b(mkfs|fdisk|parted|wipefs|shutdown|reboot|poweroff|halt)\b""",
                RegexOption.IGNORE_CASE,
            ),
            Regex("""\bdd\s+[^\n]*\bof=/dev/""", RegexOption.IGNORE_CASE),
            Regex("""\b(userdel|groupdel)\b""", RegexOption.IGNORE_CASE),
            Regex("""\bchmod\s+(-R\s+)?777\b""", RegexOption.IGNORE_CASE),
            Regex("""\b(curl|wget)\b[^\n|]*\|\s*(sh|bash|zsh)\b""", RegexOption.IGNORE_CASE),
            Regex("""(^|\s)sudo\s+""", RegexOption.IGNORE_CASE),
            Regex("""\biptables\s+(-F|--flush)\b""", RegexOption.IGNORE_CASE),
        )

    // Commands with execution, output-file or administrative options are deliberately
    // excluded. An unfamiliar form is confirmed by the user, never guessed read-only.
    private val readOnlyCommands =
        setOf(
            "pwd",
            "ls",
            "cat",
            "head",
            "tail",
            "grep",
            "egrep",
            "fgrep",
            "du",
            "df",
            "free",
            "uptime",
            "uname",
            "whoami",
            "id",
            "who",
            "w",
            "ps",
            "pgrep",
            "lsblk",
            "lscpu",
            "lsmem",
            "which",
            "whereis",
        )

    private val sensitiveReadPatterns =
        listOf(
            Regex("""(^|[\s/])\.ssh([/\s]|$)""", RegexOption.IGNORE_CASE),
            Regex("""(^|[\s/])\.env([./\s]|$)""", RegexOption.IGNORE_CASE),
            Regex("""/etc/(shadow|gshadow)(\s|$)""", RegexOption.IGNORE_CASE),
            Regex(
                """(credentials|secrets?)\.(json|ya?ml|toml|ini|conf)(\s|$)""",
                RegexOption.IGNORE_CASE,
            ),
            Regex("""(id_rsa|id_ed25519|\.pem|\.p12|\.pfx)(\s|$)""", RegexOption.IGNORE_CASE),
            Regex("""/proc/[^\s]*/(environ|mem)(\s|$)""", RegexOption.IGNORE_CASE),
        )

    /**
     * Parse only literal arguments. Expansion, redirection and compound commands require
     * confirmation, including under the permissive policy.
     */
    internal fun literalArguments(command: String): List<String>? {
        val words = mutableListOf<String>()
        val word = StringBuilder()
        var quote: Char? = null
        var escaped = false
        var started = false
        for (char in command) {
            if (char.code < 0x20 && char != '\t') return null
            if (char in "$`<>;&|*?{}[]") return null
            if (escaped) {
                word.append(char)
                escaped = false
            } else if (char == '\\' && quote != '\'') {
                escaped = true
                started = true
            } else if (quote != null) {
                if (char == quote) quote = null else word.append(char)
            } else if (char == '\'' || char == '"') {
                quote = char
                started = true
            } else if (char.isWhitespace()) {
                if (started) words.add(word.toString())
                word.clear()
                started = false
            } else {
                word.append(char)
                started = true
            }
        }
        if (quote != null || escaped) return null
        if (started) words.add(word.toString())
        return words.takeIf { it.isNotEmpty() && it.first().isNotBlank() }
    }

    fun classify(command: String): AgentCommandRisk {
        val arguments = literalArguments(command)
        val normalized = arguments?.joinToString(" ") ?: command.trim()
        if (dangerousPatterns.any { it.containsMatchIn(normalized) }) {
            return AgentCommandRisk.DANGEROUS
        }
        if (arguments == null) return AgentCommandRisk.MUTATING
        val first = arguments.first()
        val args = arguments.drop(1)
        val readOnly =
            when {
                first == "tail" ->
                    args.none {
                        it == "--follow" ||
                            it.startsWith("--follow=") ||
                            (it.startsWith("-") && !it.startsWith("--") && ('f' in it || 'F' in it))
                    }
                first in readOnlyCommands -> true
                first in setOf("hostname", "date", "mount", "ifconfig", "dmesg") -> args.isEmpty()
                first == "git" ->
                    args.firstOrNull() == "status" &&
                        args.drop(1).all {
                            it in
                                setOf(
                                    "--short",
                                    "-s",
                                    "--branch",
                                    "-b",
                                    "--porcelain",
                                    "--porcelain=v1",
                                    "--porcelain=v2",
                                )
                        }
                first == "systemctl" ->
                    args.firstOrNull() in
                        setOf("status", "show", "is-active", "is-enabled", "list-units") &&
                        args.drop(1).all {
                            !it.startsWith("-") || it in setOf("--no-pager", "--plain", "--all")
                        }
                else -> false
            }
        return if (readOnly) AgentCommandRisk.READ_ONLY else AgentCommandRisk.MUTATING
    }

    fun canAutoExecute(
        command: String,
        policy: AgentCommandExecutionPolicy,
    ): Boolean {
        if (policy == AgentCommandExecutionPolicy.STRICT) return false
        val risk = classify(command)
        if (
            risk == AgentCommandRisk.DANGEROUS ||
                literalArguments(command) == null ||
                isSensitive(command)
        )
            return false
        return when (policy) {
            AgentCommandExecutionPolicy.STRICT -> false
            AgentCommandExecutionPolicy.BALANCED -> risk == AgentCommandRisk.READ_ONLY
            AgentCommandExecutionPolicy.PERMISSIVE -> true
        }
    }

    private fun exposesProcessEnvironment(arguments: List<String>): Boolean {
        if (arguments.first() != "ps") return false
        // BSD's e modifier prints environments. Long format selectors also
        // expose them; unfamiliar ps forms require explicit approval.
        return arguments.drop(1).any { argument ->
            argument == "--environment" ||
                argument.startsWith("--environ") ||
                argument.contains("environ", ignoreCase = true) ||
                (!argument.startsWith("-") && argument.any(Char::isLetter) && 'e' in argument) ||
                (argument.startsWith("-") &&
                    !argument.startsWith("--") &&
                    'e' in argument &&
                    argument != "-e")
        }
    }

    private fun isSensitive(command: String): Boolean {
        val arguments = literalArguments(command) ?: return true
        val pathsNormalized =
            arguments.joinToString(" ") { argument ->
                if ('/' !in argument) argument
                else {
                    val segments = mutableListOf<String>()
                    for (segment in argument.split('/')) {
                        when (segment) {
                            "",
                            "." -> Unit
                            ".." -> if (segments.isNotEmpty()) segments.removeAt(segments.lastIndex)
                            else -> segments.add(segment)
                        }
                    }
                    (if (argument.startsWith('/')) "/" else "") + segments.joinToString("/")
                }
            }
        return arguments.first() in setOf("env", "printenv") ||
            exposesProcessEnvironment(arguments) ||
            sensitiveReadPatterns.any {
                it.containsMatchIn(arguments.joinToString(" ")) ||
                    it.containsMatchIn(pathsNormalized)
            }
    }
}
