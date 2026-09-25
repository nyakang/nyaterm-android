package com.nyakang.nyaterm.core.auth

import org.junit.Assert.assertEquals
import org.junit.Test

class OtpGeneratorTest {
    @Test
    fun hotpMatchesRfc4226Vectors() {
        val secret = "12345678901234567890".toByteArray(Charsets.US_ASCII)
        val expected = listOf(
            "755224",
            "287082",
            "359152",
            "969429",
            "338314",
            "254676",
            "287922",
            "162583",
            "399871",
            "520489",
        )

        expected.forEachIndexed { counter, code ->
            assertEquals(
                code,
                OtpGenerator.hotp(
                    secret = secret,
                    counter = counter.toLong(),
                    algorithm = OtpAlgorithm.SHA1,
                    digits = 6,
                ),
            )
        }
    }

    @Test
    fun totpMatchesRfc6238Sha1Vectors() {
        val otp = ResolvedOtp(
            id = "otp",
            type = OtpType.TOTP,
            secret = "GEZDGNBVGY3TQOJQGEZDGNBVGY3TQOJQ".toByteArray(Charsets.US_ASCII),
            algorithm = OtpAlgorithm.SHA1,
            digits = 8,
            periodSeconds = 30,
            counter = 0,
        )

        assertEquals("94287082", OtpGenerator.generate(otp, nowMillis = 59_000L))
        assertEquals("07081804", OtpGenerator.generate(otp, nowMillis = 1_111_111_109_000L))
    }

    @Test
    fun base32ValidationRejectsInvalidSecret() {
        assertEquals(true, OtpGenerator.isValidBase32("JBSWY3DPEHPK3PXP"))
        assertEquals(false, OtpGenerator.isValidBase32("not-base32!"))
    }
}
