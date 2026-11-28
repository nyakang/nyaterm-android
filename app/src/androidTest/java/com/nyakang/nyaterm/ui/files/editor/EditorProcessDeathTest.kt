package com.nyakang.nyaterm.ui.files.editor

import androidx.test.ext.junit.runners.AndroidJUnit4
import androidx.test.platform.app.InstrumentationRegistry
import com.nyakang.nyaterm.NyaTermApplication
import com.nyakang.nyaterm.core.files.*
import java.io.File
import java.util.UUID
import kotlinx.coroutines.*
import org.junit.Assert.*
import org.junit.Assume.assumeTrue
import org.junit.Test
import org.junit.runner.RunWith

/** Invoked in two separate app processes, with adb force-stop between the two methods. */
@RunWith(AndroidJUnit4::class)
class EditorProcessDeathTest {
    private val instrumentation = InstrumentationRegistry.getInstrumentation()
    private val app get() = instrumentation.targetContext.applicationContext as NyaTermApplication
    private val marker get() = File(app.noBackupFilesDir, "editor-process-test-id")
    @Test fun prepareDraft() = runBlocking {
        assumeTrue(app.packageName.endsWith(".transferaudit"))
        val id = UUID.randomUUID().toString()
        val original = "original".toByteArray()
        val seed = EditorDraft(id, EditorTarget("process-test", "offline.invalid", 22, "test", "/config.yaml"),
            "original", false, EditorBaseline(editorDigest(original), original.size.toLong(), 1, 33152, 1000, 1000))
        instrumentation.runOnMainSync {
            app.filesWorkspace.editor.restore(seed)
            app.filesWorkspace.editor.edit("未保存草稿\r\n", 3, 0, 0)
            app.filesWorkspace.editor.flush()
        }
        withTimeout(5000) { while (app.filesWorkspace.editor.drafts.value.none { it.id == id }) delay(25) }
        marker.writeText(id)
    }
    @Test fun recoverDraft() = runBlocking {
        assumeTrue(app.packageName.endsWith(".transferaudit"))
        assertTrue("prepareDraft must run in an earlier process", marker.isFile)
        val id = marker.readText()
        val controller = app.filesWorkspace.editor
        instrumentation.runOnMainSync { controller.recoverRoute(id) }
        withTimeout(5000) { while (controller.state.value.loading) delay(25) }
        assertEquals("未保存草稿\r\n", controller.state.value.document!!.text)
        assertEquals(3, controller.state.value.document!!.selection)
        assertTrue(controller.state.value.dirty)
        assertEquals(FilesConnectionStatus.DISCONNECTED, app.filesWorkspace.state.value.status)
        instrumentation.runOnMainSync { controller.close(false) }
        withTimeout(5000) { while (!controller.state.value.exitReady) delay(25) }
        assertTrue(marker.delete())
    }
}
