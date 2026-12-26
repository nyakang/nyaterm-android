package com.nyakang.nyaterm.core.host

import com.nyakang.nyaterm.core.auth.SshAuthConfig
import com.nyakang.nyaterm.core.terminal.TerminalLaunchSpec

enum class HostProtocol {
    SSH,
}

@kotlinx.serialization.Serializable
data class HostProfile(
    val id: String,
    val name: String,
    val hostname: String,
    val port: Int = 22,
    val username: String = "",
    val protocol: HostProtocol = HostProtocol.SSH,
    val category: String? = null,
    val icon: String? = null,
    val iconAutoDetect: Boolean = icon.isNullOrBlank(),
    val jumpHostId: String? = null,
    val tmuxSession: String? = null,
    val startup: StartupScript = StartupScript(),
    val portForwards: List<PortForwardProfile> = emptyList(),
    val auth: SshAuthConfig = SshAuthConfig(),
) {
    init {
        require(tmuxSession == null || tmuxSession.matches(Regex("[A-Za-z0-9_-]{1,64}"))) { "Invalid tmux session name" }
        require(jumpHostId != id) { "A host cannot jump through itself" }
        require(id.isNotBlank()) { "Host id must not be blank" }
        require(name.isNotBlank()) { "Host name must not be blank" }
        require(hostname.isNotBlank()) { "Host hostname must not be blank" }
        require(port in 1..65535) { "Host port must be between 1 and 65535" }
    }

    fun launchSpec(): TerminalLaunchSpec = when (protocol) {
        HostProtocol.SSH -> TerminalLaunchSpec.ssh(
            host = hostname,
            port = port,
            username = username,
        ).copy(
            startup = startup,
            jumpHostId = jumpHostId,
            tmuxSession = tmuxSession,
            portForwards = portForwards,
        )
    }
}
