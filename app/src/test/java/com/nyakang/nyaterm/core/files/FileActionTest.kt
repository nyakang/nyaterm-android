package com.nyakang.nyaterm.core.files

import org.junit.Assert.*
import org.junit.Test

class FileActionTest {
    @Test fun actionMustBelongToLiveConnectionAndVisibleDirectory() {
        val root = RemotePath("/")
        val entry = RemoteFileEntry("a", root.child("a"), false, false, 1, 0, 0)
        val state = FilesUiState(status = FilesConnectionStatus.CONNECTED, currentPath = root, entries = listOf(entry))
        assertTrue(isCurrentFileAction(1, 1, root, state, true, entry))
        assertFalse(isCurrentFileAction(1, 2, root, state, true, entry))
        assertFalse(isCurrentFileAction(1, 1, root, state, false, entry))
        assertFalse(isCurrentFileAction(1, 1, root, state.copy(status = FilesConnectionStatus.FAILED), true, entry))
        assertFalse(isCurrentFileAction(1, 1, root, state.copy(currentPath = RemotePath("/other")), true, entry))
        assertFalse(isCurrentFileAction(1, 1, root, state.copy(entries = emptyList()), true, entry))
    }
}
