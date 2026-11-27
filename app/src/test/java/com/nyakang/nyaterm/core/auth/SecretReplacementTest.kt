package com.nyakang.nyaterm.core.auth

import org.junit.Assert.*
import org.junit.Test

class SecretReplacementTest {
    @Test
    fun failedNewSecretNeverDeletesOldCredential() {
        val secrets = mutableSetOf("old")
        assertThrows(IllegalStateException::class.java) {
            replaceSecret(
                "old",
                { error("keystore failed") },
                { fail("must not commit") },
                { secrets.remove(it) },
            )
        }
        assertEquals(setOf("old"), secrets)
    }

    @Test
    fun failedMetadataKeepsBothPossibleReferencesReadable() {
        val secrets = mutableSetOf("old")
        var reference = "old"
        assertThrows(IllegalStateException::class.java) {
            replaceSecret(
                "old",
                {
                    secrets.add("new")
                    "new"
                },
                {
                    reference = it!! // SharedPreferences can update memory before disk fails.
                    error("disk failed")
                },
                { secrets.remove(it) },
            )
        }
        assertTrue(reference in secrets)
        assertTrue("old" in secrets)
    }

    @Test
    fun oldSecretIsRemovedOnlyAfterMetadataCommit() {
        val events = mutableListOf<String>()
        replaceSecret(
            "old",
            {
                events += "write"
                "new"
            },
            { events += "commit" },
            { events += "delete" },
        )
        assertEquals(listOf("write", "commit", "delete"), events)
    }

    @Test
    fun cleanupFailureDoesNotUndoSuccessfulReplacement() {
        assertEquals("new", replaceSecret("old", { "new" }, {}, { error("cleanup failed") }))
    }
}
