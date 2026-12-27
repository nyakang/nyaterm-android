package com.nyakang.nyaterm.core.files

import org.junit.Assert.assertEquals
import org.junit.Test

class ScpMetadataTest {
    @Test
    fun parsesRegularFileModeAndPermissions() {
        val mode = parseRemoteLsMode("-rw-r-----")

        assertEquals(0x8000 or 0x1a0, mode)
    }

    @Test
    fun preservesDirectoryAndSymbolicLinkTypes() {
        assertEquals(0x4000 or 0x1ed, parseRemoteLsMode("drwxr-xr-x"))
        assertEquals(0xa000 or 0x1ff, parseRemoteLsMode("lrwxrwxrwx"))
    }
}
