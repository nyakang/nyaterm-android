package com.nyakang.nyaterm.core.auth

import java.nio.ByteBuffer
import javax.crypto.Mac
import javax.crypto.spec.SecretKeySpec

object OtpGenerator {
    fun generate(
        otp: ResolvedOtp,
        nowMillis: Long = System.currentTimeMillis(),
    ): String {
        val counter = when (otp.type) {
            OtpType.TOTP -> (nowMillis / 1000L) / otp.periodSeconds
            OtpType.HOTP -> otp.counter
        }
        return hotp(
            secret = decodeBase32(String(otp.secret, Charsets.US_ASCII)),
            counter = counter,
            algorithm = otp.algorithm,
            digits = otp.digits,
        )
    }

    fun isValidBase32(value: String): Boolean =
        runCatching { decodeBase32(value) }.isSuccess

    internal fun hotp(
        secret: ByteArray,
        counter: Long,
        algorithm: OtpAlgorithm,
        digits: Int,
    ): String {
        require(digits in 6..8)
        val mac = Mac.getInstance(
            when (algorithm) {
                OtpAlgorithm.SHA1 -> "HmacSHA1"
                OtpAlgorithm.SHA256 -> "HmacSHA256"
                OtpAlgorithm.SHA512 -> "HmacSHA512"
            }
        )
        mac.init(SecretKeySpec(secret, mac.algorithm))
        val digest = mac.doFinal(ByteBuffer.allocate(Long.SIZE_BYTES).putLong(counter).array())
        val offset = digest.last().toInt() and 0x0f
        val binary = ((digest[offset].toInt() and 0x7f) shl 24) or
            ((digest[offset + 1].toInt() and 0xff) shl 16) or
            ((digest[offset + 2].toInt() and 0xff) shl 8) or
            (digest[offset + 3].toInt() and 0xff)
        val modulus = when (digits) {
            6 -> 1_000_000
            7 -> 10_000_000
            else -> 100_000_000
        }
        return (binary % modulus).toString().padStart(digits, '0')
    }

    internal fun decodeBase32(value: String): ByteArray {
        val normalized = value
            .uppercase()
            .filterNot { it.isWhitespace() || it == '-' || it == '=' }
        require(normalized.isNotEmpty()) { "OTP secret is empty" }

        val output = ArrayList<Byte>((normalized.length * 5 + 7) / 8)
        var buffer = 0
        var bits = 0
        normalized.forEach { char ->
            val digit = BASE32_ALPHABET.indexOf(char)
            require(digit >= 0) { "OTP secret is not valid Base32" }
            buffer = (buffer shl 5) or digit
            bits += 5
            if (bits >= 8) {
                bits -= 8
                output += ((buffer shr bits) and 0xff).toByte()
                buffer = buffer and ((1 shl bits) - 1)
            }
        }
        return output.toByteArray()
    }

    private const val BASE32_ALPHABET = "ABCDEFGHIJKLMNOPQRSTUVWXYZ234567"
}
