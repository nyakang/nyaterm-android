package com.nyakang.nyaterm.core.files

import org.junit.Assert.*
import org.junit.Test

class DirectoryListingTest {
    private fun entry(name: String, directory: Boolean = false, size: Long = 0) = RemoteFileEntry(name, RemotePath("/$name"), directory, false, size, size, 0)
    @Test fun directoryFirstAndCaseInsensitiveFilter() {
        val entries = listOf(entry("alpha", size = 10), entry("ALP", true), entry("beta", size = 20))
        assertEquals(listOf("ALP", "alpha"), filterDirectory(entries, "alp", DirectorySort.SIZE).map { it.name })
        assertEquals(listOf("ALP", "beta", "alpha"), filterDirectory(entries, "", DirectorySort.MODIFIED).map { it.name })
    }
    @Test fun previewIsBoundedAndIncludesDeletions() {
        assertTrue(lineDiffPreview("one\ntwo", "one").contains("− 2: two"))
        assertTrue(lineDiffPreview((1..1000).joinToString("\n"), "", 10).lines().size <= 12)
    }
}
