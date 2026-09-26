package com.nyakang.nyaterm.core.files

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test

class RemotePathTest {
    @Test
    fun child_buildsPathsWithoutDoubleSlash() {
        assertEquals("/etc", RemotePath("/").child("etc").value)
        assertEquals("/var/log", RemotePath("/var").child("log").value)
        assertEquals("/home/user/file.txt", RemotePath("/home/user/").child("file.txt").value)
    }

    @Test
    fun parent_stopsAtRoot() {
        assertNull(RemotePath("/").parentOrNull())
        assertEquals("/", RemotePath("/etc").parentOrNull()?.value)
        assertEquals("/var", RemotePath("/var/log/").parentOrNull()?.value)
    }

    @Test
    fun name_returnsLastSegment() {
        assertEquals("/", RemotePath("/").name)
        assertEquals("nginx.conf", RemotePath("/etc/nginx/nginx.conf").name)
        assertEquals("log", RemotePath("/var/log/").name)
    }
}
