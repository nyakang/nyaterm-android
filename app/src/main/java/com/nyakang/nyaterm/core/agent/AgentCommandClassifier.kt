package com.nyakang.nyaterm.core.agent

object AgentCommandClassifier {
    private val dangerousPatterns = listOf(
        Regex("""(^|[;&|]\s*)rm\s+(-[^\n]*r[^\n]*f|-[^\n]*f[^\n]*r)\b""", RegexOption.IGNORE_CASE),
        Regex("""\b(mkfs|fdisk|parted|wipefs|shutdown|reboot|poweroff|halt)\b""", RegexOption.IGNORE_CASE),
        Regex("""\bdd\s+[^\n]*\bof=/dev/""", RegexOption.IGNORE_CASE),
        Regex("""\b(userdel|groupdel)\b""", RegexOption.IGNORE_CASE),
        Regex("""\bchmod\s+(-R\s+)?777\b""", RegexOption.IGNORE_CASE),
        Regex("""\b(curl|wget)\b[^\n|]*\|\s*(sh|bash|zsh)\b""", RegexOption.IGNORE_CASE),
        Regex("""(^|\s)sudo\s+""", RegexOption.IGNORE_CASE),
        Regex("""\biptables\s+(-F|--flush)\b""", RegexOption.IGNORE_CASE),
    )

    private val readOnlyCommands = setOf(
        "pwd", "ls", "ll", "la", "cat", "head", "tail", "less", "more",
        "grep", "egrep", "fgrep", "rg", "find", "locate", "which", "whereis",
        "stat", "file", "du", "df", "free", "uptime", "uname", "hostname",
        "whoami", "id", "who", "w", "date", "env", "printenv", "ps", "pgrep",
        "lsof", "ss", "netstat", "ip", "ifconfig", "mount", "lsblk", "lscpu",
        "lsmem", "journalctl", "dmesg",
    )

    private val shellControlPattern = Regex(
        """(?:;|&&|\|\||\||\n|\$\(|\x60)"""
    )

    fun classify(command: String): AgentCommandRisk {
        val normalized = command.trim()
        if (dangerousPatterns.any { it.containsMatchIn(normalized) }) {
            return AgentCommandRisk.DANGEROUS
        }
        if (
            normalized.contains('>') ||
            normalized.contains("<<") ||
            shellControlPattern.containsMatchIn(normalized)
        ) {
            return AgentCommandRisk.MUTATING
        }

        val first = normalized
            .substringBefore(' ')
            .substringBefore('\t')
            .lowercase()

        if (first in readOnlyCommands) {
            return AgentCommandRisk.READ_ONLY
        }

        if (first == "git") {
            val subcommand = normalized.removePrefix(first).trim().substringBefore(' ').lowercase()
            return if (subcommand in setOf("status", "log", "diff", "show", "branch", "remote")) {
                AgentCommandRisk.READ_ONLY
            } else {
                AgentCommandRisk.MUTATING
            }
        }

        if (first == "docker" || first == "podman") {
            val subcommand = normalized.removePrefix(first).trim().substringBefore(' ').lowercase()
            return if (subcommand in setOf("ps", "images", "logs", "inspect", "stats", "info", "version")) {
                AgentCommandRisk.READ_ONLY
            } else {
                AgentCommandRisk.MUTATING
            }
        }

        if (first == "systemctl") {
            val subcommand = normalized.removePrefix(first).trim().substringBefore(' ').lowercase()
            return if (subcommand in setOf("status", "show", "is-active", "is-enabled", "list-units")) {
                AgentCommandRisk.READ_ONLY
            } else {
                AgentCommandRisk.MUTATING
            }
        }

        return AgentCommandRisk.MUTATING
    }
}
