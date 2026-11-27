package com.nyakang.nyaterm.core.terminal

internal data class PortForward(val remote: Boolean, val listenPort: Int, val targetHost: String, val targetPort: Int) {
    init {
        require(listenPort in 1..65535 && targetPort in 1..65535)
        require(targetHost.isNotBlank() && targetHost.none { it.isWhitespace() || it.isISOControl() })
    }
    val label: String get() = "${if (remote) "R" else "L"} 127.0.0.1:$listenPort → $targetHost:$targetPort"
}
