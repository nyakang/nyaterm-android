package com.nyakang.nyaterm.core.terminal

import com.jcraft.jsch.JSch
import com.nyakang.nyaterm.core.host.PortForwardFamily
import com.nyakang.nyaterm.core.host.PortForwardProfile
import com.nyakang.nyaterm.core.ssh.AddressSocketFactory
import java.net.ServerSocket
import java.net.Socket
import org.junit.Assert.*
import org.junit.Assume.assumeNotNull
import org.junit.Test

class ForwardIntegrationTest {
    @Test fun savedLocalAndRemoteListenersReachOpenSshForEveryFamily() {
        val port = System.getenv("NYATERM_SFTP_TEST_PORT")
        val key = System.getenv("NYATERM_SFTP_TEST_IDENTITY")
        assumeNotNull(port, key)
        val session = JSch().apply { addIdentity(key) }
            .getSession(System.getProperty("user.name"), "127.0.0.1", port!!.toInt())
        session.setConfig("StrictHostKeyChecking", "no")
        session.setSocketFactory(AddressSocketFactory)
        session.connect(5000)
        try {
            for (remote in listOf(false, true)) for (family in PortForwardFamily.entries) {
                val listen = ServerSocket(0).use { it.localPort }
                val rule = PortForwardProfile(
                    remote = remote, listenPort = listen, targetHost = "localhost",
                    targetPort = port.toInt(), family = family,
                ).runtime()
                rule.bind(session)
                val addresses = when (family) {
                    PortForwardFamily.IPV4 -> listOf("127.0.0.1")
                    PortForwardFamily.IPV6 -> listOf("::1")
                    PortForwardFamily.DUAL -> listOf("127.0.0.1", "::1")
                }
                for (host in addresses) {
                    Socket(host, listen).use {
                        it.soTimeout = 5000
                        assertEquals("SSH-", it.getInputStream().readNBytes(4).decodeToString())
                    }
                }
                rule.addresses.forEach { rule.remove(session, it) }
            }
        } finally {
            session.disconnect()
        }
    }
}
