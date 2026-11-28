package com.nyakang.nyaterm.ui.commands

import android.content.Context
import androidx.compose.ui.unit.dp
import android.content.ContextWrapper
import android.content.Intent
import android.content.SharedPreferences
import android.graphics.Bitmap
import android.net.Uri
import android.util.Base64
import androidx.activity.compose.setContent
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.asPaddingValues
import androidx.compose.foundation.layout.systemBars
import androidx.compose.runtime.*
import androidx.compose.ui.test.*
import androidx.compose.ui.test.junit4.createEmptyComposeRule
import androidx.lifecycle.ViewModelProvider
import androidx.test.ext.junit.runners.AndroidJUnit4
import androidx.test.platform.app.InstrumentationRegistry
import com.nyakang.nyaterm.MainActivity
import com.nyakang.nyaterm.NyaTermApplication
import com.nyakang.nyaterm.R
import com.nyakang.nyaterm.core.auth.*
import com.nyakang.nyaterm.core.backup.*
import com.nyakang.nyaterm.core.commands.*
import com.nyakang.nyaterm.core.terminal.*
import com.nyakang.nyaterm.ui.terminal.TerminalScreen
import com.nyakang.nyaterm.ui.terminal.TerminalSessionViewModel
import com.nyakang.nyaterm.ui.terminal.TerminalSettings
import com.nyakang.nyaterm.ui.theme.AppearanceSettings
import com.nyakang.nyaterm.ui.theme.NyaTermTheme
import com.nyakang.nyaterm.ui.theme.NyaTermThemeMode
import com.nyakang.nyaterm.ui.theme.SyncSystemBars
import com.nyakang.nyaterm.ui.theme.UiStyle
import com.nyakang.nyaterm.ui.workspace.NyaTermWorkspaceViewModel
import java.io.File
import kotlinx.coroutines.delay
import kotlinx.coroutines.runBlocking
import kotlinx.serialization.json.*
import org.junit.*
import org.junit.Assert.*
import org.junit.Assume.assumeTrue
import org.junit.runner.RunWith

/** Runs only in the disposable audit application via scripts/test-file-transfers.py --commands. */
@RunWith(AndroidJUnit4::class)
class QuickCommandsDeviceTest {
    @get:Rule val compose = createEmptyComposeRule()
    private val instrumentation = InstrumentationRegistry.getInstrumentation()
    private val app get() = instrumentation.targetContext.applicationContext as NyaTermApplication
    private val args get() = InstrumentationRegistry.getArguments()
    private lateinit var activity: MainActivity
    private lateinit var workspace: NyaTermWorkspaceViewModel
    private lateinit var terminals: TerminalSessionViewModel
    private val sessions = mutableListOf<String>()

    @Before fun setup() = runBlocking {
        assumeTrue(app.packageName.endsWith(".transferaudit"))
        activity = instrumentation.startActivitySync(Intent(app, MainActivity::class.java).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)) as MainActivity
        onMain {
            workspace = ViewModelProvider(activity)[NyaTermWorkspaceViewModel::class.java]
            terminals = ViewModelProvider(activity)[TerminalSessionViewModel::class.java]
        }
        workspace.ensureLoaded()
        until { workspace.state.value.hostsReady }
    }

    @After fun cleanup() {
        if (!app.packageName.endsWith(".transferaudit") || !::activity.isInitialized) return
        onMain { sessions.forEach(terminals::removeSession); activity.finish() }
    }

    @Test fun realEncryptedSampleImportsWithoutHostsAndPersistsAcrossRepositoryReload() = runBlocking {
        assumeTrue(args.containsKey("samplePassword"))
        val file = File(app.getExternalFilesDir(null), "commands-sample.nya")
        val beforeHosts = workspace.state.value.hosts
        val library = workspace.previewQuickCommands(Uri.fromFile(file), args.getString("samplePassword")!!)
        assertEquals(58, library.commands.size)
        assertEquals(13, library.categories.size)
        if (args.getString("verifyRestart") == "true") {
            val restored = workspace.state.value.quickCommands.commands.associateBy { it.id }
            assertTrue(library.commands.all { restored[it.id]?.fields == it.fields })
        }
        workspace.importQuickCommands(library, QuickCommandMergeMode.SKIP_EXISTING)
        val first = workspace.state.value.quickCommands
        workspace.importQuickCommands(library, QuickCommandMergeMode.SKIP_EXISTING)
        assertEquals(first, workspace.state.value.quickCommands)
        assertEquals(beforeHosts, workspace.state.value.hosts)
        assertEquals(first, QuickCommandRepository(app).load())
        val copy = File(app.cacheDir, "commands-roundtrip.nyaa")
        try {
            workspace.exportBackup(Uri.fromFile(copy), "disposable-test-password")
            assertEquals(first, workspace.previewQuickCommands(Uri.fromFile(copy), "disposable-test-password"))
        } finally { copy.delete() }
    }

    @Test fun failedDurableWriteLeavesPreviousLibraryIntact() {
        val repository = QuickCommandRepository(app)
        val before = repository.load()
        val failing = object : ContextWrapper(app) {
            override fun getSharedPreferences(name: String, mode: Int): SharedPreferences {
                val actual = app.getSharedPreferences(name, mode)
                return object : SharedPreferences by actual {
                    override fun edit(): SharedPreferences.Editor {
                        val editor = actual.edit()
                        return object : SharedPreferences.Editor by editor {
                            override fun putString(key: String?, value: String?): SharedPreferences.Editor { editor.putString(key, value); return this }
                            override fun putBoolean(key: String?, value: Boolean): SharedPreferences.Editor { editor.putBoolean(key, value); return this }
                            override fun commit(): Boolean = false
                        }
                    }
                }
            }
        }
        assertThrows(IllegalStateException::class.java) { QuickCommandRepository(failing).save(QuickCommandLibrary(listOf(QuickCommand.create("Failed", "pwd")))) }
        assertEquals(before, repository.load())
    }

    @Test fun importManagementAndPreviewWorkInBothStyles() = runBlocking {
        val command = QuickCommand.create("Audit command", "printf '%s\\n' {{value=hello}}").edit("id" to JsonPrimitive("audit-command"), "execution_mode" to JsonPrimitive("execute"))
        val library = QuickCommandLibrary(listOf(command))
        val file = File(app.cacheDir, "synthetic-commands.nyaa")
        file.writeBytes(NyaBackupEncryption.encrypt(AndroidBackupCodec.encode(NyaBackupImportResult(emptyList(), emptyList(), emptyMap(), emptyList(), emptyList(), emptyList(), 0, library)), "synthetic-device-password"))
        try {
            for (style in listOf(UiStyle.MATERIAL, UiStyle.MIUIX)) {
                val importing = mutableStateOf(true)
                onMain {
                    activity.setContent { NyaTermTheme(AppearanceSettings(uiStyle = style, themeMode = if (style == UiStyle.MATERIAL) NyaTermThemeMode.LIGHT else NyaTermThemeMode.DARK)) {
                        val state by workspace.state.collectAsState()
                        if (importing.value) QuickCommandImport(Uri.fromFile(file), state.quickCommands, workspace) { importing.value = false }
                        else QuickCommandsScreen(WindowInsets.systemBars.asPaddingValues(), state.quickCommands, workspace) {}
                    } }
                }
                compose.onAllNodes(hasSetTextAction()).onFirst().performTextReplacement("wrong-password")
                click(app.getString(R.string.qc_decode))
                until("UI wrong-password error") { compose.onAllNodes(hasText(app.getString(R.string.qc_password_error))).fetchSemanticsNodes().isNotEmpty() }
                compose.onAllNodes(hasSetTextAction()).onFirst().performTextReplacement("synthetic-device-password")
                click(app.getString(R.string.qc_decode))
                until("UI import preview") { compose.onAllNodes(hasText(app.getString(R.string.hosts_import_action)) and isEnabled()).fetchSemanticsNodes().isNotEmpty() }
                click(app.getString(R.string.hosts_import_action))
                click(app.getString(R.string.qc_close))
                until("UI import commit") { !importing.value }
                compose.onAllNodes(hasSetTextAction()).onFirst().performTextReplacement("Audit command")
                click("Audit command")
                compose.onNode(hasSetTextAction() and hasText(app.getString(R.string.qc_name))).performTextReplacement("Audit command edited")
                click(app.getString(R.string.save))
                until("UI edited command saved") { workspace.state.value.quickCommands.commands.any { it.id == command.id && it.label == "Audit command edited" } }
                capture("quick-commands-${style.name.lowercase()}")
                // Restore the label for the next style; imported IDs remain stable.
                workspace.saveQuickCommand(command)

                var payload: ByteArray? = null
                val connected = mutableStateOf(false)
                onMain {
                    activity.setContent { NyaTermTheme(AppearanceSettings(uiStyle = style, themeMode = if (style == UiStyle.MATERIAL) NyaTermThemeMode.LIGHT else NyaTermThemeMode.DARK)) {
                        QuickCommandPreview(command, "audit@localhost", connected.value, { payload = it; true }, {}, {})
                    } }
                }
                compose.onNode(hasText(app.getString(R.string.qc_execute)) and hasClickAction()).assertIsNotEnabled()
                onMain { connected.value = true }
                compose.onAllNodes(hasSetTextAction()).onFirst().performTextReplacement("test-value")
                compose.onAllNodes(hasSetTextAction()).onLast().performTextReplacement("printf 'edited-safe-text'")
                capture("quick-command-preview-${style.name.lowercase()}")
                click(app.getString(R.string.qc_execute))
                assertEquals("printf 'edited-safe-text'\r", payload!!.toString(Charsets.UTF_8))
            }
        } finally { file.delete() }
    }

    @Test fun sshSendsStayBoundToTheirTargetAndRejectDisconnectedControllers() = runBlocking {
        assumeTrue(args.containsKey("sftpPort"))
        suspend fun connect(): String {
            val identity = ResolvedSshIdentity(args.getString("sftpUser")!!, ResolvedSshAuth.PublicKey(Base64.decode(args.getString("sftpKey"), Base64.DEFAULT), null))
            val id = terminals.createSession(TerminalLaunchSpec.ssh("127.0.0.1", args.getString("sftpPort")!!.toInt(), identity.username), identity, null)
            sessions += id
            until {
                onMain { terminals.hostKeyVerificationRequests.value.toList().forEach { terminals.respondHostKeyVerification(it.requestId, true) } }
                terminals.sessions.value.any { it.id == id && it.status == TerminalSessionStatus.RUNNING }
            }
            return id
        }
        val first = connect()
        val second = connect()
        val controller = terminals.controller(first)!!
        val other = terminals.controller(second)!!
        val uiCommand = QuickCommand.create("Audit query", "printf 'qc-%s\\\\n' 'ui-target'").edit("execution_mode" to JsonPrimitive("execute"))
        onMain {
            activity.setContent { NyaTermTheme(AppearanceSettings(uiStyle = UiStyle.MIUIX, themeMode = NyaTermThemeMode.LIGHT)) {
                SyncSystemBars(false)
                val active by terminals.sessions.collectAsState()
                TerminalScreen(WindowInsets.systemBars.asPaddingValues(), active.first { it.id == first }, active,
                    controller, "Audit server", {}, {}, {}, {}, onReconnect = {}, canReconnect = false,
                    terminalSettings = TerminalSettings(), onTerminalTextSizeChange = {}, onClose = {}, onDisconnect = {}, onRemove = {},
                    commandLibrary = QuickCommandLibrary(listOf(
                        uiCommand,
                        QuickCommand.create("Kafka consumer groups", "kafka-consumer-groups --list")
                            .edit("description" to JsonPrimitive("List consumer groups and inspect message offsets."), "pinned" to JsonPrimitive(true)),
                        QuickCommand.create("Directory tree", "find . -maxdepth 2")
                            .edit("description" to JsonPrimitive("Show the current directory and its children.")),
                    )), workspace = workspace)
            } }
        }
        val escape = compose.onNodeWithContentDescription("ESC")
        escape.assertHeightIsEqualTo(36.dp)
        controller.write("printf 'key-test:%s\\n' '")
        compose.onNodeWithContentDescription("/").performTouchInput { click() }
        escape.performTouchInput { swipeUp(durationMillis = 180) }
        compose.onNodeWithContentDescription("―").performTouchInput { longClick() }
        controller.write("'\r")
        until { controller.transcriptSnapshot().contains("key-test:/~|") }
        compose.onNodeWithContentDescription("CTRL").performTouchInput { longClick() }
        compose.onNodeWithContentDescription("CTRL •").assertExists().performTouchInput { click() }
        compose.onNodeWithContentDescription("ALT").performTouchInput { longClick() }
        compose.onNodeWithContentDescription("ALT •").assertExists().performTouchInput { click() }
        compose.onNodeWithContentDescription("ALT").assertExists()
        compose.onRoot().performTouchInput { click(center) }
        capture("terminal-extra-keys")
        compose.onNodeWithContentDescription(app.getString(R.string.qc_title)).performClick()
        capture("quick-commands-sheet")
        click("Audit query")
        click(app.getString(R.string.qc_execute))
        until { controller.transcriptSnapshot().contains("qc-ui-target") }
        assertFalse(other.transcriptSnapshot().contains("qc-ui-target"))
        assertFalse(controller.sendQuickCommand(second, "pwd\r".toByteArray()))
        assertTrue(controller.sendQuickCommand(first, QuickCommandTemplate.payload("printf 'qc-%s\\n' 'target-a'", true)))
        until { controller.transcriptSnapshot().contains("qc-target-a") }
        assertFalse(other.transcriptSnapshot().contains("qc-target-a"))
        assertTrue(controller.sendQuickCommand(first, QuickCommandTemplate.payload("printf 'qc-%s\\n' 'append-a'", false)))
        delay(250)
        assertFalse(controller.transcriptSnapshot().contains("qc-append-a"))
        assertTrue(controller.sendQuickCommand(first, "\r".toByteArray()))
        until { controller.transcriptSnapshot().contains("qc-append-a") }
        onMain { terminals.closeSession(first) }
        until { terminals.sessions.value.any { it.id == first && it.status == TerminalSessionStatus.CLOSED } }
        assertFalse(controller.sendQuickCommand(first, "pwd\r".toByteArray()))
        assertTrue(other.sendQuickCommand(second, QuickCommandTemplate.payload("printf 'qc-%s\\n' 'target-b'", true)))
        until { other.transcriptSnapshot().contains("qc-target-b") }
    }

    private fun onMain(block: () -> Unit) = instrumentation.runOnMainSync(block)
    private suspend fun until(description: String = "command state", condition: suspend () -> Boolean) {
        repeat(150) { compose.waitForIdle(); if (condition()) return; delay(100) }
        if (description.startsWith("UI")) capture("quick-commands-failure")
        fail("Timed out waiting for $description")
    }
    private fun click(text: String) {
        val matcher = hasText(text) and hasClickAction() and isEnabled()
        compose.waitUntil(15_000) { compose.onAllNodes(matcher).fetchSemanticsNodes().isNotEmpty() }
        compose.onAllNodes(matcher).onLast().performClick()
    }
    private suspend fun capture(name: String) {
        compose.waitForIdle()
        compose.mainClock.advanceTimeBy(500)
        compose.waitForIdle()
        instrumentation.waitForIdleSync(); delay(500)
        val bitmap = instrumentation.uiAutomation.takeScreenshot() ?: return
        File(app.getExternalFilesDir(null), "$name.png").outputStream().use { bitmap.compress(Bitmap.CompressFormat.PNG, 100, it) }
        bitmap.recycle()
    }
}
