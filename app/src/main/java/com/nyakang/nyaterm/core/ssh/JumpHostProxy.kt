package com.nyakang.nyaterm.core.ssh

import com.jcraft.jsch.ChannelDirectTCPIP
import com.jcraft.jsch.Proxy
import com.jcraft.jsch.Session
import com.jcraft.jsch.SocketFactory
import java.io.InputStream
import java.io.OutputStream
import java.net.Socket

/** Owns the jump transport; target host-key verification still uses the real target hostname. */
internal class JumpHostProxy(private val jump: Session) : Proxy {
    private var channel: ChannelDirectTCPIP? = null
    private var input: InputStream? = null
    private var output: OutputStream? = null
    override fun connect(factory: SocketFactory?, host: String, port: Int, timeout: Int) {
        val direct = jump.openChannel("direct-tcpip") as ChannelDirectTCPIP
        channel = direct
        try {
            direct.setHost(host); direct.setPort(port)
            direct.setOrgIPAddress("127.0.0.1"); direct.setOrgPort(0)
            input = direct.inputStream; output = direct.outputStream
            direct.connect(timeout)
        } catch (error: Throwable) { close(); throw error }
    }
    override fun getInputStream(): InputStream? = input
    override fun getOutputStream(): OutputStream? = output
    override fun getSocket(): Socket? = null
    override fun close() {
        runCatching { channel?.disconnect() }
        jump.disconnect()
        channel = null; input = null; output = null
    }
}
