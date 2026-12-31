package com.nyakang.nyaterm.ui.agent

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.text.selection.SelectionContainer
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.AddComment
import androidx.compose.material.icons.outlined.History
import androidx.compose.material.icons.outlined.Settings
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.PlainTooltip
import androidx.compose.material3.TooltipBox
import androidx.compose.material3.TooltipDefaults
import androidx.compose.material3.rememberTooltipState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.nyakang.nyaterm.R
import com.nyakang.nyaterm.core.agent.AgentMessage
import com.nyakang.nyaterm.core.agent.AgentMessageRole
import com.nyakang.nyaterm.core.agent.AgentTerminalContext
import com.nyakang.nyaterm.core.terminal.TerminalSessionSnapshot
import com.nyakang.nyaterm.core.terminal.TerminalSessionStatus
import com.nyakang.nyaterm.ui.components.NyaTermDialog
import com.nyakang.nyaterm.ui.components.NyaTermIcon
import com.nyakang.nyaterm.ui.components.NyaTermIconButton
import com.nyakang.nyaterm.ui.components.NyaTermPageFrame
import com.nyakang.nyaterm.ui.components.NyaTermPageHeader
import com.nyakang.nyaterm.ui.components.NyaTermSearchField
import com.nyakang.nyaterm.ui.components.NyaTermText
import com.nyakang.nyaterm.ui.components.NyaTermTextButton
import com.nyakang.nyaterm.ui.components.NyaTermTextRole
import com.nyakang.nyaterm.ui.components.NyaTermTextTone
import com.nyakang.nyaterm.ui.sessions.sessionStatusText
import com.nyakang.nyaterm.ui.terminal.TerminalSessionViewModel
import kotlinx.coroutines.launch

@OptIn(ExperimentalMaterial3Api::class)
@Composable
internal fun AgentScreen(
    padding: PaddingValues,
    sessions: List<TerminalSessionSnapshot>,
    sessionViewModel: TerminalSessionViewModel,
    agentViewModel: AgentViewModel,
    onOpenSettings: () -> Unit,
    sessionLabels: Map<String, String>,
    onOpenSession: (String) -> Unit,
    onReconnect: (String) -> Unit,
    reconnectableSessionIds: Set<String>,
) {
    val state by agentViewModel.state.collectAsStateWithLifecycle()
    val runningSessions =
        remember(sessions) {
            sessions.filter { it.status == TerminalSessionStatus.RUNNING }
        }
    val runningIds = remember(runningSessions) { runningSessions.map(TerminalSessionSnapshot::id) }
    val selectedSession = runningSessions.firstOrNull { it.id == state.selectedSessionId }
    val selectedSnapshot = sessions.firstOrNull { it.id == state.selectedSessionId }
    var historySearch by rememberSaveable { mutableStateOf("") }
    var historyOptions by remember { mutableStateOf(false) }
    val historyEnabled by agentViewModel.historyEnabled.collectAsStateWithLifecycle()
    val historyError by agentViewModel.historyError.collectAsStateWithLifecycle()
    var preview by remember(state.selectedSessionId) { mutableStateOf<AgentTerminalContext?>(null) }
    val scope = rememberCoroutineScope()
    val exportContext = androidx.compose.ui.platform.LocalContext.current
    var exportError by remember { mutableStateOf<String?>(null) }
    var exportBusy by remember { mutableStateOf(false) }
    var pendingExport by remember { mutableStateOf<Pair<String, List<AgentMessage>>?>(null) }
    val exportLauncher =
        androidx.activity.compose.rememberLauncherForActivityResult(
            androidx.activity.result.contract.ActivityResultContracts.CreateDocument(
                "text/markdown"
            )
        ) { uri ->
            val snapshot = pendingExport
            pendingExport = null
            if (uri != null && snapshot != null)
                scope.launch {
                    exportBusy = true
                    try {
                        kotlinx.coroutines.withContext(kotlinx.coroutines.Dispatchers.IO) {
                            checkNotNull(exportContext.contentResolver.openOutputStream(uri, "wt"))
                                .bufferedWriter()
                                .use {
                                    it.write(
                                        exportAgentConversation(snapshot.first, snapshot.second)
                                    )
                                }
                        }
                        android.widget.Toast.makeText(
                                exportContext,
                                R.string.agent_history_exported,
                                android.widget.Toast.LENGTH_SHORT,
                            )
                            .show()
                    } catch (e: kotlinx.coroutines.CancellationException) {
                        throw e
                    } catch (e: Exception) {
                        exportError = e.message
                    } finally {
                        exportBusy = false
                    }
                }
        }
    NyaTermDialog(
        historyOptions,
        stringResource(R.string.agent_history_storage),
        stringResource(R.string.close),
        stringResource(R.string.close),
        onConfirm = { historyOptions = false },
        onDismiss = { historyOptions = false },
        showDismissButton = false,
    ) {
        NyaTermText(stringResource(R.string.agent_history_hint), role = NyaTermTextRole.BODY_SMALL)
        NyaTermTextButton(
            stringResource(
                if (historyEnabled) R.string.agent_history_disable
                else R.string.agent_history_enable
            ),
            { agentViewModel.setHistoryEnabled(!historyEnabled) },
        )
        NyaTermText(
            stringResource(R.string.agent_history_export_hint),
            role = NyaTermTextRole.BODY_SMALL,
        )
        NyaTermTextButton(
            stringResource(R.string.agent_history_export),
            {
                pendingExport =
                    state.sessionLabels[state.selectedSessionId].orEmpty() to
                        state.messages.toList()
                exportError = null
                exportLauncher.launch("nyaterm-conversation-${java.time.LocalDate.now()}.md")
            },
            enabled = !exportBusy && state.messages.any { !it.isStreaming },
        )
        exportError?.let { NyaTermText(it, tone = NyaTermTextTone.ERROR) }
        historyError?.let { NyaTermText(it, tone = NyaTermTextTone.ERROR) }
    }
    NyaTermDialog(
        preview != null,
        stringResource(R.string.agent_context_preview),
        stringResource(R.string.agent_send),
        stringResource(R.string.close),
        onConfirm = {
            val captured = preview ?: return@NyaTermDialog
            preview = null
            if (captured.sessionId == state.selectedSessionId) {
                var first = true
                agentViewModel.send(
                    readTerminal = { id ->
                        if (first && id == captured.sessionId) {
                            first = false
                            captured
                        } else sessionViewModel.agentContext(id)
                    },
                    executeCommand = sessionViewModel::executeAgentCommand,
                )
            }
        },
        onDismiss = { preview = null },
        confirmEnabled = selectedSession != null && state.canSend,
    ) {
        NyaTermText(stringResource(R.string.agent_context_hint), role = NyaTermTextRole.BODY_SMALL)
        SelectionContainer {
            Column(Modifier.heightIn(max = 360.dp).verticalScroll(rememberScrollState())) {
                NyaTermText(
                    "${state.provider.baseUrl} · ${state.provider.model}",
                    role = NyaTermTextRole.BODY_SMALL,
                )
                NyaTermText(preview?.destination.orEmpty())
                NyaTermText(preview?.currentDirectory.orEmpty(), role = NyaTermTextRole.CAPTION)
                NyaTermText(preview?.transcript.orEmpty(), role = NyaTermTextRole.BODY_SMALL)
                val outgoing =
                    com.nyakang.nyaterm.core.agent
                        .OpenAiCompatibleAgentClient()
                        .historyWindow(
                            state.messages.filterNot { it.isStreaming } +
                                AgentMessage(
                                    role = AgentMessageRole.USER,
                                    text = state.input.trim(),
                                ),
                            state.provider.historyMessageCount,
                        )
                outgoing.forEach { message ->
                    NyaTermText(
                        "${message.role}: ${message.text}",
                        role = NyaTermTextRole.BODY_SMALL,
                    )
                    message.command?.let {
                        NyaTermText(
                            "${it.command}\n${it.reason}\n${it.output.orEmpty()}",
                            role = NyaTermTextRole.BODY_SMALL,
                        )
                    }
                }
            }
        }
    }
    var confirmClear by rememberSaveable { mutableStateOf(false) }

    LaunchedEffect(runningIds, sessionLabels, state.activity) {
        agentViewModel.ensureSelectedSession(runningIds, sessionLabels)
    }

    NyaTermDialog(
        show = confirmClear,
        title = stringResource(R.string.agent_new_chat),
        confirmLabel = stringResource(R.string.agent_new_chat),
        dismissLabel = stringResource(R.string.close),
        confirmEnabled = !state.isBusy,
        onConfirm = {
            agentViewModel.clearConversation()
            confirmClear = false
        },
        onDismiss = { confirmClear = false },
    ) {
        NyaTermText(stringResource(R.string.agent_clear_chat_summary))
    }

    NyaTermPageFrame(
        padding = padding,
        header = {
            NyaTermPageHeader(
                title = stringResource(R.string.agent_title),
                actions = {
                    NyaTermIconButton(
                        onClick = { confirmClear = true },
                        enabled = state.messages.isNotEmpty() && !state.isBusy,
                    ) {
                        NyaTermIcon(
                            imageVector = Icons.Outlined.AddComment,
                            contentDescription = stringResource(R.string.agent_new_chat),
                        )
                    }
                    TooltipBox(
                        positionProvider = TooltipDefaults.rememberPlainTooltipPositionProvider(),
                        tooltip = { PlainTooltip { NyaTermText(stringResource(R.string.agent_history_storage)) } },
                        state = rememberTooltipState(),
                    ) {
                        NyaTermIconButton(onClick = { historyOptions = true }) {
                            NyaTermIcon(Icons.Outlined.History, stringResource(R.string.agent_history_storage))
                        }
                    }
                    NyaTermIconButton(onClick = onOpenSettings) {
                        NyaTermIcon(
                            imageVector = Icons.Outlined.Settings,
                            contentDescription = stringResource(R.string.agent_settings_title),
                        )
                    }
                },
            )
        },
    ) { contentPadding ->
        Column(
            modifier =
                Modifier.fillMaxSize()
                    .imePadding()
                    .padding(
                        top = contentPadding.calculateTopPadding(),
                        bottom = contentPadding.calculateBottomPadding(),
                    )
        ) {
            if (state.sessionLabels.size > 1 || (state.sessionLabels.isNotEmpty() && state.selectedSessionId == null)) {
                NyaTermSearchField(
                    historySearch,
                    { historySearch = it },
                    stringResource(R.string.agent_history_search),
                    Modifier.fillMaxWidth().padding(horizontal = 16.dp),
                )
                AgentSessionStrip(
                    labels =
                        state.sessionLabels.filterValues {
                            it.contains(historySearch, ignoreCase = true)
                        },
                    runningIds = runningIds,
                    selectedSessionId = state.selectedSessionId,
                    enabled = !state.isBusy,
                    onSelect = { agentViewModel.selectSession(it) },
                )
            }

            state.selectedSessionId?.let { id ->
                Column(modifier = Modifier.fillMaxWidth().padding(horizontal = 16.dp)) {
                    NyaTermText(
                        text = state.sessionLabels[id].orEmpty(),
                        role = NyaTermTextRole.BODY_SMALL,
                        maxLines = 2,
                    )
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                    ) {
                        NyaTermText(
                            text =
                                selectedSnapshot?.let { sessionStatusText(it) }
                                    ?: stringResource(R.string.agent_session_unavailable),
                            role = NyaTermTextRole.CAPTION,
                            tone = NyaTermTextTone.SECONDARY,
                            modifier = Modifier.weight(1f),
                        )
                        if (selectedSnapshot != null) {
                            NyaTermTextButton(
                                stringResource(R.string.session_open_terminal),
                                { onOpenSession(id) },
                            )
                        }
                        if (
                            selectedSession == null &&
                                selectedSnapshot?.status != TerminalSessionStatus.STARTING &&
                                id in reconnectableSessionIds
                        ) {
                            NyaTermTextButton(
                                stringResource(R.string.session_reconnect),
                                { onReconnect(id) },
                                enabled = !state.isBusy,
                            )
                        }
                    }
                    if (selectedSession == null) {
                        NyaTermText(
                            stringResource(R.string.agent_session_offline_summary),
                            role = NyaTermTextRole.BODY_SMALL,
                            tone = NyaTermTextTone.SECONDARY,
                        )
                    }
                }
            }

            AgentConversation(
                modifier = Modifier.weight(1f),
                messages = state.messages,
                runningSession = selectedSession,
                hasSelectedConversation = state.selectedSessionId != null,
                activity = state.activity,
                onSuggestion = agentViewModel::setInput,
                onApprove = { proposalId ->
                    agentViewModel.approveCommand(
                        proposalId = proposalId,
                        executeCommand = sessionViewModel::executeAgentCommand,
                        readTerminal = sessionViewModel::agentContext,
                    )
                },
                onReject = { proposalId ->
                    agentViewModel.rejectCommand(
                        proposalId = proposalId,
                        readTerminal = sessionViewModel::agentContext,
                        executeCommand = sessionViewModel::executeAgentCommand,
                    )
                },
            )

            state.errorMessage?.let { error ->
                AgentErrorBanner(
                    message = error,
                    onDismiss = agentViewModel::dismissError,
                )
            }

            AgentComposer(
                canSend = state.canSend,
                input = state.input,
                provider = state.provider,
                selectedSession = selectedSession,
                hasSelectedConversation = state.selectedSessionId != null,
                activity = state.activity,
                onInputChange = agentViewModel::setInput,
                onOpenSettings = onOpenSettings,
                onSend = {
                    val id = state.selectedSessionId
                    if (id != null)
                        scope.launch {
                            val terminal = sessionViewModel.agentContext(id)
                            if (agentViewModel.state.value.selectedSessionId == id)
                                preview =
                                    terminal?.copy(
                                        transcript =
                                            terminal.transcript.takeLast(
                                                state.provider.terminalContextChars
                                            )
                                    )
                        }
                },
                onCancelThinking = agentViewModel::cancelThinking,
            )
        }
    }
}
