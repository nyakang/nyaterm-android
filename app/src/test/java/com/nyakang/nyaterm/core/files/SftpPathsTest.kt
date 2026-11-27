package com.nyakang.nyaterm.core.files

import com.jcraft.jsch.ChannelSftp
import com.jcraft.jsch.SftpATTRS
import com.jcraft.jsch.SftpException
import org.junit.Assert.*
import org.junit.Test

class SftpPathsTest {
    @Test
    fun literalPathEscapesGlobsAndBackslashesWithoutChangingUnicodeOrSpaces() {
        assertEquals("/资料/a\\*b\\?c\\\\d [1]", RemotePath("/资料/a*b?c\\d [1]").sftpLiteral())
    }

    @Test
    fun publicationPrefersNonReplacingHardlink() {
        val channel = RecordingChannel(hardlink = true, posixRename = true)
        channel.publishNewFile(RemotePath("/temp"), RemotePath("/file*"))
        assertEquals("hardlink:/temp:/file\\*", channel.operation)
    }

    @Test
    fun publicationUsesStandardRenameWhenPosixExtensionIsAbsent() {
        val channel = RecordingChannel(hardlink = false, posixRename = false)
        channel.publishNewFile(RemotePath("/temp"), RemotePath("/file"))
        assertEquals("rename:/temp:/file", channel.operation)
    }

    @Test
    fun posixOnlyServerCannotOverwriteDestination() {
        val channel = RecordingChannel(hardlink = false, posixRename = true)
        assertTrue(runCatching { channel.publishNewFile(RemotePath("/temp"), RemotePath("/file")) }.isFailure)
        assertNull(channel.operation)
    }

    private class RecordingChannel(private val hardlink: Boolean, private val posixRename: Boolean) : ChannelSftp() {
        var operation: String? = null
        override fun lstat(path: String): SftpATTRS = throw SftpException(SSH_FX_NO_SUCH_FILE, "missing")
        override fun getExtension(key: String): String? = when (key) {
            "hardlink@openssh.com" -> if (hardlink) "1" else null
            "posix-rename@openssh.com" -> if (posixRename) "1" else null
            else -> null
        }
        override fun hardlink(from: String, to: String) { operation = "hardlink:$from:$to" }
        override fun rename(from: String, to: String) { operation = "rename:$from:$to" }
    }
}
