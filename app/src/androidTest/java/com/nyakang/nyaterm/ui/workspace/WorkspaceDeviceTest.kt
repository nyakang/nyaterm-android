package com.nyakang.nyaterm.ui.workspace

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
import androidx.compose.ui.test.performSemanticsAction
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
import com.nyakang.nyaterm.core.host.PortForwardProfile
import com.nyakang.nyaterm.core.workspace.editSavedForward
import com.nyakang.nyaterm.ui.tunnels.TunnelsScreen
import com.nyakang.nyaterm.core.terminal.TerminalLaunchSpec
import com.nyakang.nyaterm.core.terminal.TerminalSessionSnapshot
import com.nyakang.nyaterm.core.terminal.TerminalSessionStatus
import com.nyakang.nyaterm.ui.agent.AgentArchive
import com.nyakang.nyaterm.ui.agent.AgentConversationSnapshot
import com.nyakang.nyaterm.ui.agent.AgentHistoryStore
import com.nyakang.nyaterm.ui.agent.AgentScreen
import com.nyakang.nyaterm.ui.agent.AgentViewModel
import com.nyakang.nyaterm.ui.components.NyaTermAppShell
import com.nyakang.nyaterm.ui.files.RemoteFilesScreen
import com.nyakang.nyaterm.ui.hosts.HostsScreen
import com.nyakang.nyaterm.ui.sessions.SessionReconnectDialog
import com.nyakang.nyaterm.ui.terminal.TerminalScreen
import com.nyakang.nyaterm.ui.terminal.TerminalSessionViewModel
import com.nyakang.nyaterm.ui.terminal.TerminalSettings
import com.nyakang.nyaterm.ui.theme.AppearanceSettings
import com.nyakang.nyaterm.ui.theme.NyaTermTheme
import com.nyakang.nyaterm.ui.theme.UiStyle
import kotlinx.coroutines.delay
import kotlinx.coroutines.async
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.runBlocking
import kotlinx.coroutines.withContext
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

    @Test fun encryptedBackupRoundTripAndFailedInstallPreserveCredentials() = runBlocking {
        val hosts = com.nyakang.nyaterm.core.host.HostRepository(app)
        val auth = com.nyakang.nyaterm.core.auth.AuthRepository(app)
        val secrets = com.nyakang.nyaterm.core.auth.SecretStore(app)
        val secretId = secrets.put(com.nyakang.nyaterm.core.auth.SecretType.ACCOUNT_PASSWORD, "backup-device-secret".toByteArray())
        val account = com.nyakang.nyaterm.core.auth.SavedAccount("backup-account", "Backup account", "alice", secretId)
        auth.replaceAccounts(listOf(account))
        val host = HostProfile("backup-host", "Backup server", "example.org", username = "alice",
            auth = com.nyakang.nyaterm.core.auth.SshAuthConfig(accountId = account.id, passwordSource = com.nyakang.nyaterm.core.auth.PasswordSource.ACCOUNT))
        hosts.saveImportedSnapshot(listOf(host), listOf("work"))
        val file = File(app.cacheDir, "roundtrip.nyaa")
        try {
            com.nyakang.nyaterm.core.backup.NyaBackupExporter(app).export(android.net.Uri.fromFile(file), "device backup password")
            assertFalse(file.readText().contains("backup-device-secret"))
            val decoded = com.nyakang.nyaterm.core.backup.NyaBackupImporter(app).importHosts(android.net.Uri.fromFile(file), "device backup password")
            assertEquals("backup-device-secret", decoded.accounts.single().password)
            assertEquals(host.name, decoded.hosts.single().name)
            val prepared = com.nyakang.nyaterm.core.backup.prepareBackupImport(decoded, listOf(host), com.nyakang.nyaterm.core.backup.BackupMergeMode.KEEP_BOTH)
            val installer = com.nyakang.nyaterm.core.backup.NyaBackupAuthInstaller(auth, secrets)
            try { installer.install(prepared, true) { throw IllegalStateException("simulated storage failure") }; fail("Expected failure") }
            catch (expected: IllegalStateException) { assertEquals("simulated storage failure", expected.message) }
            assertEquals(listOf(account), auth.loadAccounts())
            assertEquals("backup-device-secret", secrets.read(secretId)!!.toString(Charsets.UTF_8))
            val installed = installer.install(prepared, true) { hosts.saveImportedSnapshot(listOf(host) + it, listOf("work")) }
            assertEquals(2, hosts.load().size)
            assertNotEquals(host.id, installed.hosts.single().id)
            assertEquals(2, auth.loadAccounts().size)
            val resolved = com.nyakang.nyaterm.core.auth.SshAuthResolver(auth, secrets).resolve(installed.hosts.single())
            try { assertEquals("backup-device-secret", (resolved.auth as ResolvedSshAuth.Password).secret!!.toString(Charsets.UTF_8)) }
            finally { resolved.clearSensitiveData() }
        } finally { file.delete(); hosts.save(emptyList()); auth.clear(); secrets.clear() }
    }

    @Test fun encryptedHistoryRestoresReadOnlyAndDisablingDeletesArchive() {
        val store = AgentHistoryStore(app)
        try {
            store.enabled = true
            val proposal = com.nyakang.nyaterm.core.agent.AgentMessage(role = com.nyakang.nyaterm.core.agent.AgentMessageRole.ASSISTANT, text = "sensitive-history-output",
                command = com.nyakang.nyaterm.core.agent.AgentCommandProposal(command = "touch /tmp/test", reason = "test", risk = com.nyakang.nyaterm.core.agent.AgentCommandRisk.MUTATING))
            store.save(AgentArchive(mapOf("old-session" to AgentConversationSnapshot(input = "draft", messages = listOf(proposal))), mapOf("old-session" to "alice@host"), "old-session"))
            assertFalse(File(app.noBackupFilesDir, "agent-history.enc").readText().contains("sensitive-history-output"))
            val restored = AgentHistoryStore(app).load()
            assertEquals("draft", restored.conversations.getValue("old-session").input)
            assertEquals(com.nyakang.nyaterm.core.agent.AgentCommandStatus.REJECTED, restored.conversations.getValue("old-session").messages.single().command!!.status)
            store.enabled = false
            assertFalse(File(app.noBackupFilesDir, "agent-history.enc").exists())
        } finally { store.enabled = false }
    }

    @Test fun jumpHostForwardingTmuxRecoveryAndPastePreview() = runBlocking {
        assumeTrue(args.containsKey("sftpPort"))
        val port = args.getString("sftpPort")!!.toInt()
        val user = args.getString("sftpUser")!!
        val hosts = com.nyakang.nyaterm.core.host.HostRepository(app)
        val auth = com.nyakang.nyaterm.core.auth.AuthRepository(app)
        val secrets = com.nyakang.nyaterm.core.auth.SecretStore(app)
        val keyBytes = Base64.decode(args.getString("sftpKey"), Base64.DEFAULT)
        val keyId = secrets.put(com.nyakang.nyaterm.core.auth.SecretType.PRIVATE_KEY, keyBytes)
        auth.replaceKeys(listOf(com.nyakang.nyaterm.core.auth.SshKey("jump-key", "Jump key", keyId)))
        val jump = HostProfile("jump-test", "Jump", "127.0.0.1", port, user,
            auth = com.nyakang.nyaterm.core.auth.SshAuthConfig(mode = com.nyakang.nyaterm.core.auth.SshAuthMode.PUBLIC_KEY, keyId = "jump-key"))
        val tmux = "nyaterm_audit_${System.currentTimeMillis()}"
        val listen = java.net.ServerSocket(0).use { it.localPort }
        val preset = PortForwardProfile(listenPort = listen, targetHost = "127.0.0.1", targetPort = port)
        val target = HostProfile("target-test", "Target", "localhost", port, user, jumpHostId = jump.id,
            tmuxSession = tmux, portForwards = listOf(preset))
        hosts.saveImportedSnapshot(listOf(jump, target), emptyList())
        com.nyakang.nyaterm.core.auth.KnownHostRepository(app).clear()
        fun identity() = ResolvedSshIdentity(user, ResolvedSshAuth.PublicKey(keyBytes.copyOf(), null))
        val verified = mutableSetOf<String>()
        suspend fun connect(): String {
            val id = terminals.createSession(target.launchSpec(), identity(), target.id)
            createdSessions += id
            until("jump and target connection") {
                terminals.hostKeyVerificationRequests.value.forEach { request ->
                    verified += request.hostIdentifier
                    onMain { terminals.respondHostKeyVerification(request.requestId, true) }
                }
                val snapshot = terminals.sessions.value.firstOrNull { it.id == id }
                assertNotEquals(snapshot?.errorMessage, TerminalSessionStatus.FAILED, snapshot?.status)
                snapshot?.status == TerminalSessionStatus.RUNNING
            }
            return id
        }
        var controller: com.nyakang.nyaterm.core.terminal.TerminalSession? = null
        try {
            val first = connect()
            controller = terminals.controller(first)!!
            assertEquals(2, verified.size)
            until("tmux started") { runCatching { controller!!.executeAgentCommand("tmux has-session -t '$tmux' 2>/dev/null && printf tmux-ready").contains("tmux-ready") }.getOrDefault(false) }
            val before = controller!!.executeAgentCommand("tmux display-message -p -t '$tmux' '#{pane_pid}'")
            val local = preset.runtime()
            assertTrue(controller!!.portForwards.value.getValue(local).running)
            val snapshot = terminals.sessions.value.first { it.id == first }
            onMain {
                activity!!.setContent {
                    NyaTermTheme(AppearanceSettings(uiStyle = UiStyle.MIUIX)) {
                        NyaTermAppShell("", emptyList(), 0, {}, showTopBar = false, showBottomBar = false) { padding ->
                            TunnelsScreen(padding, listOf(target), listOf(snapshot), emptyMap(), terminals,
                                onUpdate = { _, _ -> error("Runtime actions must not edit presets") },
                                onResolveIdentity = { error("Reuse the live session") })
                        }
                    }
                }
            }
            clickText(app.getString(R.string.tunnel_stop))
            until("stopped preset") { controller!!.portForwards.value[local]?.running == false }
            clickText(app.getString(R.string.tunnel_start))
            until("restarted preset") { controller!!.portForwards.value[local]?.running == true }
            java.net.Socket("127.0.0.1", listen).use { socket ->
                socket.soTimeout = 5000
                assertTrue(socket.getInputStream().bufferedReader().readLine().startsWith("SSH-"))
            }
            controller!!.removePortForward(local)
            assertTrue(controller!!.portForwards.value.isEmpty())
            assertTrue(runCatching { java.net.Socket().use { it.connect(java.net.InetSocketAddress("127.0.0.1", listen), 1000) } }.isFailure)

            java.net.ServerSocket(0, 1, java.net.InetAddress.getByName("127.0.0.1")).use { server ->
                server.soTimeout = 10000
                val remotePort = controller!!.executeAgentCommand("python3 -c \"import socket; s=socket.socket(); s.bind(('127.0.0.1',0)); print(s.getsockname()[1]); s.close()\"").trim().toInt()
                val remote = com.nyakang.nyaterm.core.terminal.PortForward(true, remotePort, "127.0.0.1", server.localPort)
                controller!!.addPortForward(remote)
                val response = async(Dispatchers.IO) { server.accept().use { it.getOutputStream().write("remote-forward-ok".toByteArray()) } }
                val output = controller!!.executeAgentCommand("python3 -c \"import socket; s=socket.create_connection(('127.0.0.1',$remotePort),5); print(s.recv(100).decode()); s.close()\"")
                assertEquals("remote-forward-ok", output.trim())
                response.await()
                controller!!.removePortForward(remote)
            }
            val terminalController = controller!!
            onMain {
                activity!!.setContent { NyaTermTheme(AppearanceSettings(uiStyle = UiStyle.MIUIX)) {
                    TerminalScreen(WindowInsets.systemBars.asPaddingValues(), snapshot, listOf(snapshot), terminalController, "Jump target",
                        {}, {}, {}, {}, onReconnect = {}, canReconnect = true, terminalSettings = TerminalSettings(),
                        onTerminalTextSizeChange = {}, onClose = {}, onDisconnect = {}, onRemove = {})
                } }
                terminalController.requestPaste("printf paste-preview-marker")
            }
            until("paste preview") { nodes().any { it.text?.toString() == app.getString(R.string.terminal_preview_paste) } }
            assertEquals("printf paste-preview-marker", terminalController.pendingPaste.value)
            clickText(app.getString(R.string.close))
            assertNull(terminalController.pendingPaste.value)
            onMain { terminals.closeSession(first) }
            val second = connect()
            controller = terminals.controller(second)!!
            until("tmux recovery") { controller!!.executeAgentCommand("tmux display-message -p -t '$tmux' '#{pane_pid}'") == before }
        } finally {
            runCatching { controller?.executeAgentCommand("tmux kill-session -t '$tmux'") }
            keyBytes.fill(0); hosts.save(emptyList()); auth.clear(); secrets.clear()
            com.nyakang.nyaterm.core.auth.KnownHostRepository(app).clear()
        }
    }

    @Test fun tunnelCreationEditingAndRemovalWorkInBothThemes() = runBlocking {
        for (style in listOf(UiStyle.MATERIAL, UiStyle.MIUIX)) {
            val hosts = mutableStateOf(listOf(HostProfile("alpha", "Alpha", "alpha.example")))
            onMain {
                activity!!.setContent {
                    NyaTermTheme(AppearanceSettings(uiStyle = style)) {
                        NyaTermAppShell("", emptyList(), 0, {}, showTopBar = false, showBottomBar = false) { padding ->
                            TunnelsScreen(padding, hosts.value, emptyList(), emptyMap(), terminals,
                                onUpdate = { old, new -> hosts.value = editSavedForward(hosts.value, old, new) },
                                onResolveIdentity = { error("not used") })
                        }
                    }
                }
            }
            compose.onNodeWithContentDescription(app.getString(R.string.tunnel_new)).performClick()
            compose.waitUntil(10_000) { compose.onAllNodes(hasSetTextAction()).fetchSemanticsNodes().size == 3 }
            compose.onAllNodes(hasSetTextAction())[0].performTextReplacement("8080")
            compose.onAllNodes(hasSetTextAction())[2].performTextReplacement("80")
            clickText(app.getString(R.string.save))
            until("saved tunnel") { hosts.value.single().portForwards.singleOrNull()?.listenPort == 8080 }
            capture("workspace-tunnels-${style.name.lowercase()}")
            clickText(app.getString(R.string.hosts_edit))
            compose.waitUntil(10_000) { compose.onAllNodes(hasSetTextAction()).fetchSemanticsNodes().size == 3 }
            compose.onAllNodes(hasSetTextAction())[2].performTextReplacement("81")
            clickText(app.getString(R.string.save))
            until("edited tunnel") { hosts.value.single().portForwards.single().targetPort == 81 }
            clickText(app.getString(R.string.delete))
            compose.waitUntil(10_000) {
                compose.onAllNodes(hasText(app.getString(R.string.tunnel_delete))).fetchSemanticsNodes().isNotEmpty()
            }
            clickText(app.getString(R.string.delete))
            until("removed tunnel") { hosts.value.single().portForwards.isEmpty() }
        }
    }

    @Test fun hostListAndQuickConnectWorkInBothThemes() = runBlocking {
        for (style in listOf(UiStyle.MATERIAL, UiStyle.MIUIX)) {
            val hosts = mutableStateOf(listOf(
                HostProfile("alpha", "Alpha", "alpha.example"),
                HostProfile("bravo", "Bravo", "bravo.example"),
            ))
            var connected: HostProfile? = null
            onMain {
                activity!!.setContent {
                    NyaTermTheme(AppearanceSettings(uiStyle = style)) {
                        NyaTermAppShell("", emptyList(), 0, {}, showTopBar = false, showBottomBar = false) { padding ->
                            HostsScreen(
                                padding, hosts.value, emptyList(), emptyList(), emptyList(), emptyList(), true,
                                onOpenHost = { host, identity -> connected = host; identity.clearSensitiveData() },
                                onSaveHost = { host -> hosts.value = hosts.value.map { if (it.id == host.id) host else it } },
                                onAddKey = { _, _, _ -> false }, onSaveHostFromEditor = { _, _ -> },
                                onReplaceHosts = { hosts.value = it }, onImportBackup = { _, _ -> error("not used") },
                                onApplyBackup = { _, _ -> }, onExportBackup = { _, _ -> }, onReplaceCategories = {},
                                onResolveHostIdentity = { host -> ResolvedSshIdentity(host.username, ResolvedSshAuth.None) }, onOpenSecurity = {}, onOpenTunnels = {},
                            )
                        }
                    }
                }
            }
            until("host cards") { nodes().any { it.text?.toString() == "Alpha" } }
            compose.onNode(hasText("Bravo") and hasClickAction()).assertExists()
            compose.onNodeWithContentDescription(app.getString(R.string.hosts_add)).performClick()
            clickText(app.getString(R.string.quick_connect))
            compose.onAllNodes(hasSetTextAction()).onLast().performTextReplacement("ssh -p 2222 alice@quick.example")
            clickText(app.getString(R.string.hosts_connect_action))
            until { connected != null }
            assertEquals("quick.example", connected!!.hostname)
            assertEquals("alice", connected!!.username)
            assertEquals(2222, connected!!.port)
            assertEquals(2, hosts.value.size)
            capture("workspace-hosts-${style.name.lowercase()}")
        }
    }

    @Test fun terminalExitOverflowAndCloseKeepTheirFinalStatus() = runBlocking {
        assumeTrue(args.containsKey("sftpPort"))
        suspend fun connected(): String {
            val user = args.getString("sftpUser")!!
            val spec = TerminalLaunchSpec.ssh("127.0.0.1", args.getString("sftpPort")!!.toInt(), user)
            val identity = ResolvedSshIdentity(user,
                ResolvedSshAuth.PublicKey(Base64.decode(args.getString("sftpKey"), Base64.DEFAULT), null))
            val id = withContext(Dispatchers.Main) { terminals.createSession(spec, identity) }
            createdSessions += id
            until("terminal connection") {
                terminals.hostKeyVerificationRequests.value.forEach { request ->
                    onMain { terminals.respondHostKeyVerification(request.requestId, true) }
                }
                val session = terminals.sessions.value.firstOrNull { it.id == id }
                assertNotEquals(session?.errorMessage, TerminalSessionStatus.FAILED, session?.status)
                session?.status == TerminalSessionStatus.RUNNING
            }
            return id
        }
        val exited = connected()
        val first = terminals.controller(exited)!!
        onMain { first.write("printf 'final-%s\\n' 'output-marker'; exit\n") }
        until("natural exit") { terminals.sessions.value.first { it.id == exited }.status == TerminalSessionStatus.EXITED }
        until("last output rendered") { first.transcriptSnapshot().contains("final-output-marker") }
        onMain {
            repeat(20) { first.write(ByteArray(64 * 1024)) }
            assertFalse(first.sendQuickCommand(exited, "echo ignored".toByteArray()))
        }
        val overflow = connected()
        val second = terminals.controller(overflow)!!
        onMain { assertFalse(second.sendQuickCommand(overflow, ByteArray(1024 * 1024 + 1))) }
        until("input overflow") { terminals.sessions.value.first { it.id == overflow }.status == TerminalSessionStatus.FAILED }
        assertEquals(app.getString(com.nyakang.nyaterm.R.string.terminal_input_overflow),
            terminals.sessions.value.first { it.id == overflow }.errorMessage)
        val closed = connected()
        onMain { terminals.closeSession(closed) }
        until { terminals.sessions.value.first { it.id == closed }.status == TerminalSessionStatus.CLOSED }
        delay(250)
        assertEquals(TerminalSessionStatus.FAILED, terminals.sessions.value.first { it.id == overflow }.status)
        assertEquals(TerminalSessionStatus.EXITED, terminals.sessions.value.first { it.id == exited }.status)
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
