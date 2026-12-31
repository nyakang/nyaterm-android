package com.nyakang.nyaterm.core.host

import com.nyakang.nyaterm.core.terminal.BindFamily
import com.nyakang.nyaterm.core.terminal.PortForward
import kotlinx.serialization.Serializable

@Serializable
enum class PortForwardFamily {
    IPV4,
    IPV6,
    DUAL,
}

@Serializable
data class PortForwardProfile(
    val enabled: Boolean = true,
    val remote: Boolean = false,
    val listenPort: Int,
    val targetHost: String,
    val targetPort: Int,
    val family: PortForwardFamily = PortForwardFamily.IPV4,
    val publicBind: Boolean = false,
) {
    init {
        require(listenPort in 1..65535 && targetPort in 1..65535)
        require(targetHost.isNotBlank() && targetHost.none {
            it.isWhitespace() || it.isISOControl() || it in "[]"
        })
    }

    internal fun runtime(): PortForward = PortForward(
        remote = remote,
        listenPort = listenPort,
        targetHost = targetHost,
        targetPort = targetPort,
        family = when (family) {
            PortForwardFamily.IPV4 -> BindFamily.IPv4
            PortForwardFamily.IPV6 -> BindFamily.IPv6
            PortForwardFamily.DUAL -> BindFamily.DUAL
        },
        publicBind = publicBind,
    )
}
