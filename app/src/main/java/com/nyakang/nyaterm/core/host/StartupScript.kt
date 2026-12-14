package com.nyakang.nyaterm.core.host

import kotlinx.serialization.Serializable

@Serializable
data class StartupScript(
    val enabled: Boolean = false,
    val text: String = "",
    val delaySeconds: Int = 0,
    val onReconnect: Boolean = false,
    val separate: Boolean = false,
) {
    init {
        require(delaySeconds in 0..60 && (!enabled || text.isNotBlank()) && '\u0000' !in text)
    }

    fun terminalBytes() = (text.replace("\r\n", "\n").replace('\n', '\r').trimEnd('\r') + "\r").encodeToByteArray()

    override fun toString() = "StartupScript(redacted)"
}
