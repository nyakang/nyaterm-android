package com.nyakang.nyaterm.core.ssh

import java.net.InetAddress
import java.net.UnknownHostException
import kotlinx.coroutines.CoroutineStart
import kotlinx.coroutines.async
import kotlinx.coroutines.cancelAndJoin
import kotlinx.coroutines.test.runTest
import org.junit.Assert.*
import org.junit.Test

class LocalNetworkAccessTest {
    @Test
    fun distinguishesPrivateAndLinkLocalFromPublicAndLoopback() {
        for (address in listOf("192.168.1.5", "10.0.0.2", "172.31.0.1", "169.254.1.2",
            "[fe80::1%wlan0]", "fd00::2", "fc00::1")) {
            assertTrue(address, isLocalDestination(address))
        }
        for (address in listOf("172.32.0.1", "8.8.8.8", "127.0.0.1", "::1", "2001:db8::1")) {
            assertFalse(address, isLocalDestination(address))
        }
    }

    @Test
    fun checksDnsResultsButDoesNotResolveMdnsBeforePermission() {
        assertTrue(isLocalDestination("NAS.LOCAL.") { error("unexpected lookup") })
        assertTrue(isLocalDestination("host.example") {
            arrayOf(InetAddress.getByName("10.1.1.1"))
        })
        assertFalse(isLocalDestination("unknown.example") { throw UnknownHostException() })
    }

    @Test
    fun sharesRequestUntilLastWaiterLeavesAndAllowsRetry() = runTest {
        fun connect() = async(start = CoroutineStart.UNDISPATCHED) {
            LocalNetworkRequests.awaitPermission()
        }
        val first = connect()
        val request = LocalNetworkRequests.request.value!!
        val second = connect()
        first.cancelAndJoin()
        assertSame(request, LocalNetworkRequests.request.value)
        request.complete(false)
        assertFalse(second.await())
        assertNull(LocalNetworkRequests.request.value)
        val retry = connect()
        LocalNetworkRequests.request.value!!.complete(true)
        assertTrue(retry.await())
        assertNull(LocalNetworkRequests.request.value)
    }
}
