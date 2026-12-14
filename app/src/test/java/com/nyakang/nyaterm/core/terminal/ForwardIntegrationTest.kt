package com.nyakang.nyaterm.core.terminal

import com.jcraft.jsch.JSch
import com.nyakang.nyaterm.core.ssh.AddressSocketFactory
import java.net.ServerSocket
import java.net.Socket
import org.junit.Assert.*
import org.junit.Assume.assumeNotNull
import org.junit.Test

class ForwardIntegrationTest {
    @Test fun bothListenersReachOpenSsh() {
        val port = System.getenv("NYATERM_SFTP_TEST_PORT")
        val key = System.getenv("NYATERM_SFTP_TEST_IDENTITY")
        assumeNotNull(port, key)
        val session = JSch().apply { addIdentity(key) }
            .getSession(System.getProperty("user.name"), "127.0.0.1", port!!.toInt())
        session.setConfig("StrictHostKeyChecking", "no")
        session.setSocketFactory(AddressSocketFactory)
        session.connect(5000)
        try {
            for (remote in listOf(false, true)) {
                val listen = ServerSocket(0).use { it.localPort }
                val rule = PortForward(remote, listen, "localhost", port.toInt(), BindFamily.DUAL)
                rule.bind(session)
                for (host in listOf("127.0.0.1", "::1")) {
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
