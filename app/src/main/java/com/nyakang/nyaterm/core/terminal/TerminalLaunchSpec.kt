package com.nyakang.nyaterm.core.terminal

enum class ShellKind {
    SSH
}

data class TerminalLaunchSpec(
    val kind: ShellKind,
    val host: String,
    val port: Int,
    val username: String? = null,
    val jumpHostId: String? = null,
    val startup: com.nyakang.nyaterm.core.host.StartupScript = com.nyakang.nyaterm.core.host.StartupScript(),
    val portForwards: List<com.nyakang.nyaterm.core.host.PortForwardProfile> = emptyList(),
    val tmuxSession: String? = null,
) {
    val destination: String
        get() =
            username?.trim()?.takeIf { it.isNotEmpty() }?.let { "$it@${host.trim()}" }
                ?: host.trim()

    val displayCommand: String
        get() = "ssh -p $port $destination"

    companion object {
        fun ssh(
            host: String,
            port: Int = 22,
            username: String? = null,
        ): TerminalLaunchSpec {
            require(host.isNotBlank()) { "SSH host must not be blank" }
            require(port in 1..65535) { "SSH port must be between 1 and 65535" }
            return TerminalLaunchSpec(
                kind = ShellKind.SSH,
                host = host.trim(),
                port = port,
                username = username?.trim()?.takeIf(String::isNotEmpty),
            )
        }
    }
}

/** Connection coordinates always come from the running session's immutable launch spec. */
internal fun TerminalLaunchSpec.fileHost(id: String, label: String? = null) =
    com.nyakang.nyaterm.core.host.HostProfile(
        id = id,
        name = label ?: destination,
        hostname = host,
        port = port,
        username = username.orEmpty(),
        jumpHostId = jumpHostId,
    )
