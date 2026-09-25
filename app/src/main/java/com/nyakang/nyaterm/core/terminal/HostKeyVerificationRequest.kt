package com.nyakang.nyaterm.core.terminal

data class HostKeyVerificationRequest(
    val requestId: String,
    val sessionId: String,
    val hostIdentifier: String,
    val keyType: String,
    val fingerprintSha256: String,
)
