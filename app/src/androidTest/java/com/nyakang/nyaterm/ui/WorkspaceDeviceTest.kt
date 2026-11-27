package com.nyakang.nyaterm.ui

import android.content.Intent
import android.graphics.Bitmap
import android.util.Base64
import android.view.accessibility.AccessibilityNodeInfo
import androidx.activity.compose.setContent
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.systemBars
import androidx.compose.foundation.layout.asPaddingValues
import androidx.compose.runtime.mutableStateOf
import androidx.compose.ui.Modifier
import androidx.compose.ui.test.assertIsNotEnabled
import androidx.compose.ui.test.hasClickAction
import androidx.compose.ui.test.hasSetTextAction
import androidx.compose.ui.test.hasText
import androidx.compose.ui.test.isEnabled
import androidx.compose.ui.test.junit4.createEmptyComposeRule
import androidx.compose.ui.test.onLast
import androidx.compose.ui.test.onNodeWithContentDescription
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performTextReplacement
import androidx.lifecycle.ViewModelProvider
import androidx.test.ext.junit.runners.AndroidJUnit4
import androidx.test.platform.app.InstrumentationRegistry
import com.nyakang.nyaterm.MainActivity
import com.nyakang.nyaterm.NyaTermApplication
import com.nyakang.nyaterm.R
import com.nyakang.nyaterm.core.auth.ResolvedSshAuth
import com.nyakang.nyaterm.core.auth.ResolvedSshIdentity
import com.nyakang.nyaterm.core.auth.clearSensitiveData
import com.nyakang.nyaterm.core.files.FilesConnectionStatus
import com.nyakang.nyaterm.core.host.HostProfile
import com.nyakang.nyaterm.core.terminal.TerminalLaunchSpec
import com.nyakang.nyaterm.core.terminal.TerminalSessionSnapshot
import com.nyakang.nyaterm.core.terminal.TerminalSessionStatus
import kotlinx.coroutines.delay
import kotlinx.coroutines.runBlocking
import org.junit.After
import org.junit.Assert.*
import org.junit.Assume.assumeTrue
import org.junit.Before
import org.junit.Test
import org.junit.Rule
import org.junit.runner.RunWith
import java.io.File

/** Run with scripts/test-file-transfers.py --device SERIAL --workspace --skip-unit. */
@RunWith(AndroidJUnit4::class)
class WorkspaceDeviceTest {
    @get:Rule val compose = createEmptyComposeRule()
    private val instrumentation = InstrumentationRegistry.getInstrumentation()
    private val app get() = instrumentation.targetContext.applicationContext as NyaTermApplication
    private val args get() = InstrumentationRegistry.getArguments()
    private var activity: MainActivity? = null
    private lateinit var terminals: TerminalSessionViewModel
    private val createdSessions = mutableListOf<String>()

    @Before fun setUp() {
        assumeTrue(app.packageName.endsWith(".transferaudit"))
        activity = instrumentation.startActivitySync(
            Intent(app, MainActivity::class.java).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK),
        ) as MainActivity
        onMain { terminals = ViewModelProvider(activity!!)[TerminalSessionViewModel::class.java] }
        // Let NyaTermApp release MainActivity's splash screen before replacing its content.
        runBlocking {
            until("initial application composition") {
                nodes().any { it.text?.toString() == app.getString(R.string.app_name) }
            }
        }
    }

    @After fun tearDown() {
        if (!app.packageName.endsWith(".transferaudit")) return
        onMain {
            createdSessions.forEach(terminals::removeSession)
            app.filesWorkspace.disconnect()
            activity?.finish()
        }
    }

    @Test fun switchingAndDisconnectedDraftsWorkInBothThemes() = runBlocking {
        lateinit var agent: AgentViewModel
        val snapshots = mutableStateOf(listOf(
            TerminalSessionSnapshot("a", "A", TerminalLaunchSpec.ssh("server-a"), status = TerminalSessionStatus.RUNNING),
            TerminalSessionSnapshot("b", "B", TerminalLaunchSpec.ssh("server-b"), status = TerminalSessionStatus.RUNNING),
        ))
        val style = mutableStateOf(UiStyle.MATERIAL)
        onMain {
            agent = ViewModelProvider(activity!!)[AgentViewModel::class.java]
            agent.selectSession("a", "alice@server-a:22")
            agent.setInput("unfinished A")
            activity!!.setContent {
                NyaTermTheme(AppearanceSettings(uiStyle = style.value)) {
                    AgentScreen(
                        WindowInsets.systemBars.asPaddingValues(), snapshots.value, terminals, agent, {},
                        mapOf("a" to "alice@server-a:22", "b" to "bob@server-b:2222"), {}, {}, emptySet(),
                    )
                }
            }
        }
        until { nodes().any { it.text?.toString() == "unfinished A" } }
        clickText("bob@server-b:2222")
        until { agent.state.value.selectedSessionId == "b" }
        onMain { agent.setInput("unfinished B") }
        clickText("alice@server-a:22")
        until { nodes().any { it.text?.toString() == "unfinished A" } }
        onMain {
            snapshots.value = snapshots.value.filter { it.id != "a" }
            style.value = UiStyle.MIUIX
        }
        until { nodes().any { it.text?.toString() == app.getString(R.string.agent_session_offline_summary) } }
        assertEquals("a", agent.state.value.selectedSessionId)
        assertEquals("unfinished A", agent.state.value.input)
        compose.onNodeWithContentDescription(app.getString(R.string.agent_send)).assertIsNotEnabled()
        capture("workspace-agent-offline")
        clickText("bob@server-b:2222")
        until { nodes().any { it.text?.toString() == "unfinished B" } }
    }

    @Test fun reconnectPromptsForPasswordAndTransfersItsOwnCredentialCopy() = runBlocking {
        val visible = mutableStateOf(true)
        var submitted: ResolvedSshIdentity? = null
        val original = ResolvedSshIdentity("tester", ResolvedSshAuth.Password(null, true))
        onMain {
            activity!!.setContent {
                NyaTermTheme(AppearanceSettings(uiStyle = UiStyle.MIUIX)) {
                    Box(Modifier.fillMaxSize()) {
                    if (visible.value) SessionReconnectDialog(
                        host = HostProfile("password-test", "Password test", "localhost"),
                        onResolveIdentity = { original },
                        onConnect = { _, identity -> submitted = identity },
                        onDismiss = { visible.value = false },
                    )
                    }
                }
            }
        }
        until("password field") { nodes().any { it.isEditable && it.isEnabled } }
        compose.onNode(hasSetTextAction() and isEnabled()).performTextReplacement("temporary-test-password")
        clickText(app.getString(R.string.session_reconnect))
        until("password submitted") { submitted != null && !visible.value }
        val password = submitted!!.auth as ResolvedSshAuth.Password
        assertEquals("temporary-test-password", password.secret!!.toString(Charsets.UTF_8))
        assertFalse(password.allowRuntimePrompt)
        submitted!!.clearSensitiveData()
    }

    @Test fun reconnectCreatesNewVerifiedSshSessionAndFilesShowResolvedUser() = runBlocking {
        assumeTrue(args.containsKey("sftpPort"))
        val host = HostProfile("workspace-test", "Workspace server", "127.0.0.1", args.getString("sftpPort")!!.toInt(), "placeholder")
        fun identity() = ResolvedSshIdentity(
            args.getString("sftpUser")!!,
            ResolvedSshAuth.PublicKey(Base64.decode(args.getString("sftpKey"), Base64.DEFAULT), null),
        )
        val first = terminals.createSession(host.launchSpec().copy(username = args.getString("sftpUser")), identity(), host.id)
        createdSessions += first
        until { terminals.hostKeyVerificationRequests.value.isNotEmpty() }
        onMain {
            val request = terminals.hostKeyVerificationRequests.value.single()
            assertEquals(first, request.sessionId)
            terminals.respondHostKeyVerification(request.requestId, true)
        }
        until { terminals.sessions.value.any { it.id == first && it.status == TerminalSessionStatus.RUNNING } }
        onMain { terminals.closeSession(first) }
        until { terminals.sessions.value.any { it.id == first && it.status == TerminalSessionStatus.CLOSED } }
        assertNull(terminals.agentContext(first))

        val visible = mutableStateOf(true)
        var second: String? = null
        onMain {
            activity!!.setContent {
                NyaTermTheme(AppearanceSettings(uiStyle = UiStyle.MATERIAL)) {
                    if (visible.value) SessionReconnectDialog(
                        host, { identity() },
                        onConnect = { target, resolved ->
                            second = terminals.createSession(target.launchSpec().copy(username = resolved.username), resolved, target.id)
                            createdSessions += second!!
                        },
                        onDismiss = { visible.value = false },
                    )
                }
            }
        }
        clickText(app.getString(R.string.session_reconnect))
        until { terminals.sessions.value.any { it.id == second && it.status == TerminalSessionStatus.RUNNING } }
        assertNotEquals(first, second)
        assertEquals(2, terminals.sessions.value.size)
        assertEquals(TerminalSessionStatus.CLOSED, terminals.sessions.value.first { it.id == first }.status)
        assertEquals(args.getString("sftpUser"), terminals.sessions.value.first { it.id == second }.launchSpec.username)
        terminals.controller(second!!)!!.write("printf 'workspace-reconnected\\n'\r")
        until { terminals.agentContext(second!!)?.transcript?.contains("workspace-reconnected") == true }

        onMain { app.filesWorkspace.connect(host, identity()) }
        until { app.filesWorkspace.state.value.status == FilesConnectionStatus.CONNECTED }
        assertEquals(args.getString("sftpUser"), app.filesWorkspace.state.value.connectedUsername)
        onMain {
            activity!!.setContent {
                NyaTermTheme(AppearanceSettings(uiStyle = UiStyle.MATERIAL)) {
                    RemoteFilesScreen(WindowInsets.systemBars.asPaddingValues(), listOf(host), emptyList(), app.filesWorkspace, { identity() }, {}, {}, {})
                }
            }
        }
        val expected = "Workspace server · ${args.getString("sftpUser")}@127.0.0.1:${host.port}"
        until { nodes().any { it.text?.toString() == expected } }
        capture("workspace-files")
        var openedAgent = false
        onMain {
            val terminalSnapshots = terminals.sessions.value
            val terminalController = terminals.controller(second!!)!!
            activity!!.setContent {
                NyaTermTheme(AppearanceSettings(uiStyle = UiStyle.MATERIAL)) {
                    TerminalScreen(
                        padding = WindowInsets.systemBars.asPaddingValues(),
                        session = terminalSnapshots.first { it.id == second },
                        sessions = terminalSnapshots,
                        controller = terminalController,
                        hostName = host.name,
                        onBack = {}, onSwitchSession = {}, onOpenFiles = {},
                        onOpenAgent = { openedAgent = true }, onReconnect = {}, canReconnect = true,
                        terminalSettings = TerminalSettings(), onTerminalTextSizeChange = {},
                        onClose = {}, onDisconnect = {}, onRemove = {},
                    )
                }
            }
        }
        until { nodes().any { it.contentDescription?.toString() == app.getString(R.string.terminal_open_agent) } }
        capture("workspace-terminal")
        compose.onNodeWithContentDescription(app.getString(R.string.terminal_open_agent)).performClick()
        until { openedAgent }
    }

    private fun onMain(block: () -> Unit) = instrumentation.runOnMainSync(block)

    private suspend fun capture(name: String) {
        instrumentation.waitForIdleSync()
        delay(500) // Accessibility can expose nodes before their entry animation has drawn.
        val bitmap = instrumentation.uiAutomation.takeScreenshot() ?: return
        File(app.getExternalFilesDir(null), "$name.png").outputStream().use {
            bitmap.compress(Bitmap.CompressFormat.PNG, 100, it)
        }
        bitmap.recycle()
    }

    private suspend fun until(description: String = "workspace state", condition: suspend () -> Boolean) {
        repeat(150) {
            compose.waitForIdle()
            if (condition()) return
            delay(100)
        }
        capture("workspace-failure")
        fail("Timed out waiting for $description; nodes=" + nodes().map { "${it.text}/${it.contentDescription}/editable=${it.isEditable}" })
    }

    private fun nodes(): List<AccessibilityNodeInfo> {
        val root = instrumentation.uiAutomation.rootInActiveWindow ?: return emptyList()
        fun descendants(node: AccessibilityNodeInfo): List<AccessibilityNodeInfo> =
            listOf(node) + (0 until node.childCount).flatMap { index -> node.getChild(index)?.let(::descendants).orEmpty() }
        return descendants(root)
    }

    private fun clickText(text: String) {
        val matcher = hasText(text) and hasClickAction() and isEnabled()
        compose.waitUntil(15_000) { compose.onAllNodes(matcher).fetchSemanticsNodes().isNotEmpty() }
        compose.onAllNodes(matcher).onLast().performClick()
    }
}
