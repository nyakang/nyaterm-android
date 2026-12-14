package com.nyakang.nyaterm.core.ssh

import com.jcraft.jsch.SocketFactory
import java.io.IOException
import java.net.InetAddress
import java.net.InetSocketAddress
import java.net.Socket

/** Fail over at the TCP layer only. Authentication and host keys still use the original host. */
internal object AddressSocketFactory : SocketFactory {
    override fun createSocket(host: String, port: Int): Socket {
        val addresses = InetAddress.getAllByName(host.removeSurrounding("[", "]"))
        val timeout = (SshConnectionFactory.CONNECT_TIMEOUT_MS / addresses.size).coerceAtLeast(500)
        for ((index, address) in addresses.withIndex()) {
            val socket = Socket()
            try {
                socket.connect(InetSocketAddress(address, port), timeout)
                return socket
            } catch (error: IOException) {
                socket.close()
                if (index == addresses.lastIndex) throw error
            }
        }
        throw java.net.UnknownHostException(host)
    }

    override fun getInputStream(socket: Socket) = socket.getInputStream()
    override fun getOutputStream(socket: Socket) = socket.getOutputStream()
}
