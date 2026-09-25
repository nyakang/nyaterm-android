package com.nyakang.nyaterm.core.terminal

import com.jcraft.jsch.UIKeyboardInteractive
import com.jcraft.jsch.UserInfo
import com.nyakang.nyaterm.core.auth.OtpGenerator
import com.nyakang.nyaterm.core.auth.ResolvedOtp

internal class SshInteractiveAuth(
    private val username: String,
    private val password: ByteArray?,
    private val otp: ResolvedOtp?,
    private val hostKeyRepository: TofuHostKeyRepository,
    private val onHostKeyVerification: (com.nyakang.nyaterm.core.auth.KnownHostRecord) -> Boolean,
) : UserInfo, UIKeyboardInteractive {
    var otpUsed: Boolean = false
        private set

    override fun getPassword(): String? =
        password?.let { String(it, Charsets.UTF_8) }

    override fun promptPassword(message: String?): Boolean = password != null

    override fun getPassphrase(): String? = null

    override fun promptPassphrase(message: String?): Boolean = false

    override fun promptYesNo(message: String?): Boolean {
        val candidate = hostKeyRepository.pendingCandidate() ?: return false
        val accepted = onHostKeyVerification(candidate)
        if (accepted) {
            hostKeyRepository.approvePending(candidate)
        } else {
            hostKeyRepository.rejectPending(candidate)
        }
        return accepted
    }

    override fun showMessage(message: String?) = Unit

    override fun promptKeyboardInteractive(
        destination: String?,
        name: String?,
        instruction: String?,
        prompt: Array<out String>?,
        echo: BooleanArray?,
    ): Array<String>? {
        val prompts = prompt ?: return null
        val responses = ArrayList<String>(prompts.size)
        prompts.forEachIndexed { index, rawPrompt ->
            val normalized = rawPrompt.lowercase()
            val response = when {
                isOtpPrompt(normalized) && otp != null -> {
                    otpUsed = true
                    OtpGenerator.generate(otp)
                }
                isPasswordPrompt(normalized) && password != null ->
                    String(password, Charsets.UTF_8)
                isUsernamePrompt(normalized) -> username
                echo?.getOrNull(index) == true -> ""
                else -> return null
            }
            responses += response
        }
        return responses.toTypedArray()
    }

    private fun isOtpPrompt(prompt: String): Boolean =
        OTP_PROMPT_MARKERS.any(prompt::contains)

    private fun isPasswordPrompt(prompt: String): Boolean =
        PASSWORD_PROMPT_MARKERS.any(prompt::contains)

    private fun isUsernamePrompt(prompt: String): Boolean =
        USERNAME_PROMPT_MARKERS.any(prompt::contains)

    private companion object {
        val OTP_PROMPT_MARKERS = listOf(
            "verification code",
            "verification token",
            "one-time",
            "one time",
            "otp",
            "totp",
            "hotp",
            "passcode",
            "authenticator",
            "security code",
        )
        val PASSWORD_PROMPT_MARKERS = listOf(
            "password",
            "passphrase",
        )
        val USERNAME_PROMPT_MARKERS = listOf(
            "username",
            "user name",
            "login name",
        )
    }
}
