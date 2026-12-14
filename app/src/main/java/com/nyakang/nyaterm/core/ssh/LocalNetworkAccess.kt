package com.nyakang.nyaterm.core.ssh

import android.Manifest
import android.content.Context
import android.content.pm.PackageManager
import android.os.Build
import com.nyakang.nyaterm.R
import java.net.Inet6Address
import java.net.InetAddress
import java.net.UnknownHostException
import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.withTimeoutOrNull

// Called on the SSH transport's IO dispatcher, before JSch opens the socket.
internal suspend fun requireLocalNetworkAccess(context: Context, host: String) {
    if (Build.VERSION.SDK_INT < Build.VERSION_CODES.CINNAMON_BUN ||
        context.checkSelfPermission(Manifest.permission.ACCESS_LOCAL_NETWORK) ==
            PackageManager.PERMISSION_GRANTED ||
        !isLocalDestination(host)
    ) return

    if (!LocalNetworkRequests.awaitPermission()) {
        throw SecurityException(context.getString(R.string.local_network_required))
    }
}

internal fun isLocalDestination(
    host: String,
    resolve: (String) -> Array<InetAddress> = InetAddress::getAllByName,
): Boolean {
    // Android also protects mDNS resolution itself.
    if (host.trimEnd('.').endsWith(".local", ignoreCase = true)) return true
    val addresses = try {
        resolve(host.removeSurrounding("[", "]").substringBefore('%'))
    } catch (_: UnknownHostException) {
        return false
    }
    return addresses.any {
        it.isSiteLocalAddress || it.isLinkLocalAddress ||
            (it is Inet6Address && (it.address[0].toInt() and 0xfe) == 0xfc)
    }
}

// Concurrent terminal and file connections share one system prompt.
internal object LocalNetworkRequests {
    private val pending = MutableStateFlow<CompletableDeferred<Boolean>?>(null)
    val request = pending.asStateFlow()
    private var waiters = 0

    suspend fun awaitPermission(): Boolean {
        val result = synchronized(this) {
            waiters++
            pending.value ?: CompletableDeferred<Boolean>().also { pending.value = it }
        }
        try {
            return withTimeoutOrNull(120_000L) { result.await() } ?: false
        } finally {
            synchronized(this) {
                if (--waiters == 0) pending.value = null
            }
        }
    }
}
