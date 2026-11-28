package com.nyakang.nyaterm.ui.files.editor

import android.content.Intent
import android.graphics.Bitmap
import android.view.View
import android.view.ViewGroup
import android.view.inputmethod.EditorInfo
import android.util.Base64
import androidx.activity.compose.setContent
import androidx.compose.runtime.*
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.test.ext.junit.runners.AndroidJUnit4
import androidx.test.platform.app.InstrumentationRegistry
import com.nyakang.nyaterm.MainActivity
import com.nyakang.nyaterm.NyaTermApplication
import com.nyakang.nyaterm.core.auth.ResolvedSshAuth
import com.nyakang.nyaterm.core.auth.ResolvedSshIdentity
import com.nyakang.nyaterm.core.files.*
import com.nyakang.nyaterm.core.host.HostProfile
import com.nyakang.nyaterm.ui.theme.AppearanceSettings
import com.nyakang.nyaterm.ui.theme.NyaTermTheme
import com.nyakang.nyaterm.ui.theme.NyaTermThemeMode
import com.nyakang.nyaterm.ui.theme.UiStyle
import io.github.rosemoe.sora.widget.CodeEditor
import io.github.rosemoe.sora.widget.EditorSearcher
import io.github.rosemoe.sora.langs.textmate.TextMateLanguage
import io.github.rosemoe.sora.langs.textmate.TextMateColorScheme
import io.github.rosemoe.sora.langs.textmate.registry.ThemeRegistry
import kotlinx.coroutines.*
import java.io.File
import org.junit.*
import org.junit.Assert.*
import org.junit.Assume.assumeTrue
import org.junit.runner.RunWith

/** Only runs in the disposable audit application created by scripts/test-file-transfers.py. */
@RunWith(AndroidJUnit4::class)
class RemoteEditorDeviceTest {
    private val instrumentation = InstrumentationRegistry.getInstrumentation()
    private val app get() = instrumentation.targetContext.applicationContext as NyaTermApplication
    private val args get() = InstrumentationRegistry.getArguments()
    private var activity: MainActivity? = null
    private val workspace get() = app.filesWorkspace
    private val editor get() = workspace.editor

    @Before fun setUp() {
        assumeTrue(app.packageName.endsWith(".transferaudit"))
        activity = instrumentation.startActivitySync(Intent(app, MainActivity::class.java).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)) as MainActivity
        EditorLanguages.prepare(app)
    }
    @After fun tearDown() {
        if (!app.packageName.endsWith(".transferaudit")) return
        onMain { workspace.disconnect(); activity?.finish() }
    }

    @Test fun grammarsChineseCompositionUndoAndSearchWork() = runBlocking {
        lateinit var view: CodeEditor
        onMain {
            view = CodeEditor(activity!!)
            activity!!.setContentView(view)
            ThemeRegistry.getInstance().setTheme("light")
            view.colorScheme = TextMateColorScheme.create(ThemeRegistry.getInstance())
        }
        val samples = mapOf("a.sh" to "echo \"中文\"", "a.json" to "{\"name\": \"中文\"}",
            "a.yaml" to "# comment\nname: \"中文\"", "a.xml" to "<item name=\"中文\"/>", "a.js" to "const name = \"中文\";")
        for ((path, sample) in samples) {
            onMain {
                view.setEditorLanguage(TextMateLanguage.create(EditorLanguages.scope(path)!!, false))
                view.setText(sample + "\r\n")
                assertEquals(sample + "\r\n", view.text.toString())
            }
            try {
                withTimeout(5000) {
                    while (true) {
                        val reader = view.styles?.spans?.read()
                        val colors = sample.lines().indices.flatMap { line -> reader?.getSpansOnLine(line).orEmpty().map { io.github.rosemoe.sora.lang.styling.TextStyle.getForegroundColorId(it.style) } }.toSet()
                        if (colors.size > 1) break
                        delay(50)
                    }
                }
            } catch (e: Exception) {
                throw AssertionError("No syntax spans for $path; styles=${view.styles}; spans=${view.styles?.spans?.read()?.getSpansOnLine(0)}", e)
            }
        }
        onMain {
            view.setText("")
            view.requestFocus()
        }
        until { view.isEditable && view.width > 0 && view.height > 0 }
        onMain {
            val input = view.onCreateInputConnection(EditorInfo())!!
            input.setComposingText("中", 1)
            input.commitText("中文", 1)
            input.finishComposingText()
            assertEquals("中文", view.text.toString())
            // Start a fresh undo group after validating the IME composition transaction.
            view.setUndoEnabled(false)
            view.setUndoEnabled(true)
            view.insertText(" value", 6)
            view.undo()
            assertEquals("中文", view.text.toString())
            view.redo()
            assertEquals("中文 value", view.text.toString())
            view.searcher.search("value", EditorSearcher.SearchOptions(false, false))
        }
        until { view.searcher.matchedPositionCount == 1 }
        onMain {
            view.searcher.gotoNext()
            view.searcher.replaceCurrentMatch("配置")
            assertEquals("中文 配置", view.text.toString())
            view.release()
        }
    }

    @Test fun composeThemeRecreationDraftAndRemoteSaveRoundTrip() = runBlocking {
        assumeTrue(args.containsKey("sftpPort"))
        connect()
        lateinit var target: EditorTarget
        lateinit var id: String
        onMain {
            target = workspace.editorTarget(RemotePath(args.getString("remoteDirectory")!!).child("editor.yaml"))
            id = editor.open(target)
        }
        until { !editor.state.value.loading }
        assertNull(editor.state.value.error)
        val settings = mutableStateOf(AppearanceSettings(uiStyle = UiStyle.MATERIAL, themeMode = NyaTermThemeMode.LIGHT))
        val generation = mutableIntStateOf(0)
        onMain {
            activity!!.setContent {
                NyaTermTheme(settings.value) {
                    key(generation.intValue) { RemoteEditorScreen(id, editor, {}) }
                }
            }
        }
        until { findEditor(activity!!.window.decorView) != null }
        lateinit var original: CodeEditor
        lateinit var text: String
        onMain {
            original = findEditor(activity!!.window.decorView)!!
            original.setSelection(0, 0)
            original.insertText("# 中文\r\n", 6)
            text = original.text.toString()
        }
        until { editor.state.value.dirty }
        onMain { settings.value = settings.value.copy(themeMode = NyaTermThemeMode.DARK) }
        instrumentation.waitForIdleSync()
        onMain {
            assertSame(original, findEditor(activity!!.window.decorView))
            assertEquals(text, original.text.toString())
            settings.value = settings.value.copy(uiStyle = UiStyle.MIUIX)
            generation.intValue++
        }
        until { findEditor(activity!!.window.decorView)?.let { it !== original } == true }
        onMain { assertEquals(text, findEditor(activity!!.window.decorView)!!.text.toString()); editor.requestClose() }
        assertTrue(editor.state.value.closeRequested)
        onMain { editor.cancelDialog(); editor.flush() }
        until { editor.drafts.value.any { it.target == target } }
        until { findEditor(activity!!.window.decorView)?.let { it.isEditable && it.height > 100 } == true }
        val drawn = CompletableDeferred<Unit>()
        onMain { findEditor(activity!!.window.decorView)!!.postOnAnimation { findEditor(activity!!.window.decorView)!!.postOnAnimation { drawn.complete(Unit) } } }
        withTimeout(5000) { drawn.await() }
        instrumentation.waitForIdleSync()
        instrumentation.uiAutomation.takeScreenshot()?.let { bitmap ->
            File(app.getExternalFilesDir(null), "editor.png").outputStream().use { bitmap.compress(Bitmap.CompressFormat.PNG, 100, it) }
            bitmap.recycle()
        }
        onMain { editor.save() }
        until { !editor.state.value.saving }
        assertNull(editor.state.value.error)
        assertFalse(editor.state.value.dirty)
        val saved = workspace.editorConnection(target).readEditorSnapshot(RemotePath(target.path))
        assertEquals(text, EditorTextCodec.decode(saved.bytes).text)
        assertTrue(editor.drafts.value.none { it.target == target })
        onMain { editor.edit(text + "draft", 0, 0, 0); editor.close(true) }
        until { editor.state.value.exitReady }
        val draft = editor.drafts.value.single { it.target == target }
        lateinit var recovered: RemoteEditorController
        onMain { workspace.disconnect(); recovered = RemoteEditorController(app, workspace); recovered.recoverRoute(draft.id) }
        until { !recovered.state.value.loading }
        assertEquals(text + "draft", recovered.state.value.document!!.text)
        assertTrue(recovered.state.value.dirty)
        onMain { recovered.close(false) }
        until { recovered.state.value.exitReady }
        onMain { recovered.dispose() }
    }

    @Test fun twoMiBTypingCoalescesSnapshotsAndFlushesLastEdit() = runBlocking {
        val content = "0123456789abcdef\n".repeat((EDITOR_MAX_BYTES - 4096) / 17)
        val base = content.toByteArray()
        val seed = EditorDraft("performance-test", EditorTarget("offline", "offline", 22, "test", "/large.txt"),
            content, false, EditorBaseline(editorDigest(base), base.size.toLong(), 1, 33188, 0, 0))
        val report = mutableListOf<String>()
        for (coalesced in listOf(false, true)) {
            val directory = File(app.cacheDir, "editor-perf-$coalesced")
            lateinit var controller: RemoteEditorController
            lateinit var view: CodeEditor
            var copies = 0
            onMain {
                controller = RemoteEditorController(workspace, directory)
                controller.restore(seed)
                view = CodeEditor(activity!!)
                activity!!.setContentView(view)
                view.setText(content)
                view.setSelection(view.lineCount - 1, 0)
                controller.attachSnapshot(seed.id, view) {
                    copies++
                    EditorContentSnapshot(view.text.toString(), view.cursor.left, view.offsetX, view.offsetY)
                }
                view.subscribeEvent(io.github.rosemoe.sora.event.ContentChangeEvent::class.java) { _, _ ->
                    if (coalesced) controller.contentChanged(view)
                    else {
                        copies++
                        controller.edit(view.text.toString(), view.cursor.left, view.offsetX, view.offsetY)
                    }
                }
                val started = android.os.Debug.threadCpuTimeNanos()
                repeat(30) { view.insertText("x", 1) }
                val cpuMs = (android.os.Debug.threadCpuTimeNanos() - started) / 1_000_000.0
                assertEquals(if (coalesced) 0 else 30, copies)
                assertTrue(controller.state.value.dirty)
                controller.flush()
                assertEquals(if (coalesced) 1 else 30, copies)
                assertEquals(view.text.toString(), controller.state.value.document!!.text)
                report += "coalesced=$coalesced edits=30 chars=${content.length} snapshots=$copies inputCpuMs=$cpuMs"
                controller.detachSnapshot(view)
                view.release()
            }
            until { controller.state.value.persistedVersion == controller.state.value.editVersion }
            onMain { controller.dispose() }
            directory.deleteRecursively()
        }
        val message = report.joinToString("\n", postfix = "\n")
        File(app.getExternalFilesDir(null), "editor-performance.txt").writeText(message)
        instrumentation.sendStatus(0, android.os.Bundle().apply { putString("stream", message) })
    }

    @Test fun staleFileActionCannotOpenEditorAfterDisconnectOrReconnect() = runBlocking {
        assumeTrue(args.containsKey("sftpPort"))
        connect()
        val version = workspace.connectionVersion
        val directory = workspace.state.value.currentPath
        val entry = workspace.state.value.entries.first { it.name == "editor.yaml" }
        onMain {
            workspace.disconnect()
            assertNull(workspace.openEditor(entry, version, directory))
            assertNotNull(workspace.state.value.errorMessage)
        }
        connect()
        onMain {
            assertNull(workspace.openEditor(entry, version, directory))
            assertTrue(workspace.state.value.status == FilesConnectionStatus.CONNECTED)
        }
    }

    private suspend fun connect() {
        val username = args.getString("sftpUser") ?: "root"
        val host = HostProfile("editor-test", "Editor test", "127.0.0.1", args.getString("sftpPort")!!.toInt(), username)
        val identity = ResolvedSshIdentity(username, ResolvedSshAuth.PublicKey(Base64.decode(args.getString("sftpKey"), Base64.DEFAULT), null))
        onMain { workspace.connect(host, identity, RemotePath(args.getString("remoteDirectory")!!)) }
        until {
            workspace.state.value.hostKeyVerification?.let { onMain { workspace.respondHostKeyVerification(true) } }
            check(workspace.state.value.status != FilesConnectionStatus.FAILED) { workspace.state.value.errorMessage.orEmpty() }
            workspace.state.value.status == FilesConnectionStatus.CONNECTED
        }
    }
    private fun findEditor(view: View): CodeEditor? {
        if (view is CodeEditor) return view
        if (view is ViewGroup) for (i in 0 until view.childCount) findEditor(view.getChildAt(i))?.let { return it }
        return null
    }
    private fun onMain(action: () -> Unit) = instrumentation.runOnMainSync(action)
    private suspend fun until(predicate: () -> Boolean) = withTimeout(30_000) { while (!predicate()) delay(50) }
}
