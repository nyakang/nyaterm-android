package com.nyakang.nyaterm.core.terminal

import com.jcraft.jsch.Session
import com.nyakang.nyaterm.core.host.PortForwardProfile
import com.nyakang.nyaterm.core.host.PortForwardFamily
import com.nyakang.nyaterm.core.ssh.AddressSocketFactory

internal enum class BindFamily { IPv4, IPv6, DUAL }

internal data class PortForward(
    val remote: Boolean,
    val listenPort: Int,
    val targetHost: String,
    val targetPort: Int,
    val family: BindFamily = BindFamily.IPv4,
    val publicBind: Boolean = false,
) {
    init {
        require(listenPort in 1..65535 && targetPort in 1..65535)
        require(targetHost.isNotBlank() && targetHost.none { it.isWhitespace() || it.isISOControl() || it in "[]" })
    }

    // Remote forwarding uses the SSH server's localhost/wildcard request for both families.
    val addresses get() = when (family) {
        BindFamily.IPv4 -> listOf(if (publicBind) "0.0.0.0" else "127.0.0.1")
        BindFamily.IPv6 -> listOf(if (publicBind) "::" else "::1")
        BindFamily.DUAL -> when {
            remote -> listOf(if (publicBind) "*" else "localhost")
            publicBind -> listOf("::") // Android wildcard sockets accept IPv4-mapped connections.
            else -> listOf("127.0.0.1", "::1")
        }
    }

    fun profile() = PortForwardProfile(
        remote = remote,
        listenPort = listenPort,
        targetHost = targetHost,
        targetPort = targetPort,
        family = when (family) {
            BindFamily.IPv4 -> PortForwardFamily.IPV4
            BindFamily.IPv6 -> PortForwardFamily.IPV6
            BindFamily.DUAL -> PortForwardFamily.DUAL
        },
        publicBind = publicBind,
    )

    fun conflicts(other: PortForward) = remote == other.remote && listenPort == other.listenPort &&
        (family == other.family || BindFamily.DUAL in listOf(family, other.family))

    private fun display(host: String) = if (':' in host) "[$host]" else host
    val label get() = "${if (remote) "R" else "L"} $route"
    val route get() = "${addresses.joinToString("+") { display(it) }}:$listenPort → ${display(targetHost)}:$targetPort"

    fun bind(session: Session) {
        val bound = mutableListOf<String>()
        try {
            for (address in addresses) {
                if (remote) session.setPortForwardingR(address, listenPort, targetHost, targetPort, AddressSocketFactory)
                else session.setPortForwardingL(address, listenPort, targetHost, targetPort)
                bound += address
            }
        } catch (e: Exception) {
            bound.forEach { runCatching { remove(session, it) }.onFailure(e::addSuppressed) }
            throw e
        }
    }

    fun remove(session: Session, address: String) {
        if (remote) session.delPortForwardingR(address, listenPort)
        else session.delPortForwardingL(address, listenPort)
    }
}
