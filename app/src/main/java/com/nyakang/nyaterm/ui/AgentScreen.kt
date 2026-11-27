package com.nyakang.nyaterm.ui

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.text.selection.SelectionContainer
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.outlined.Send
import androidx.compose.material.icons.outlined.AddComment
import androidx.compose.material.icons.outlined.AutoAwesome
import androidx.compose.material.icons.outlined.Cancel
import androidx.compose.material.icons.outlined.CheckCircle
import androidx.compose.material.icons.outlined.ErrorOutline
import androidx.compose.material.icons.outlined.Lock
import androidx.compose.material.icons.outlined.PlayArrow
import androidx.compose.material.icons.outlined.Settings
import androidx.compose.material.icons.outlined.StopCircle
import androidx.compose.material.icons.outlined.Terminal
import androidx.compose.material.icons.outlined.WarningAmber
import androidx.compose.material3.AssistChip
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.FilledIconButton
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.OutlinedTextFieldDefaults
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import kotlinx.coroutines.launch
import androidx.compose.foundation.verticalScroll
import androidx.compose.foundation.rememberScrollState
import com.nyakang.nyaterm.core.agent.AgentTerminalContext
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalFocusManager
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.semantics.selected
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.nyakang.nyaterm.R
import com.nyakang.nyaterm.core.agent.AgentCommandProposal
import com.nyakang.nyaterm.core.agent.AgentCommandRisk
import com.nyakang.nyaterm.core.agent.AgentCommandStatus
import com.nyakang.nyaterm.core.agent.AgentMessage
import com.nyakang.nyaterm.core.agent.AgentMessageRole
import com.nyakang.nyaterm.core.agent.AgentProviderSettings
import com.nyakang.nyaterm.core.terminal.TerminalSessionSnapshot
import com.nyakang.nyaterm.core.terminal.TerminalSessionStatus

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
    val runningSessions = remember(sessions) {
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
    val exportLauncher = androidx.activity.compose.rememberLauncherForActivityResult(
        androidx.activity.result.contract.ActivityResultContracts.CreateDocument("text/markdown"),
    ) { uri ->
        val snapshot = pendingExport
        pendingExport = null
        if (uri != null && snapshot != null) scope.launch {
            exportBusy = true
            try {
                kotlinx.coroutines.withContext(kotlinx.coroutines.Dispatchers.IO) {
                    checkNotNull(exportContext.contentResolver.openOutputStream(uri, "wt")).bufferedWriter().use {
                        it.write(exportAgentConversation(snapshot.first, snapshot.second))
                    }
                }
                android.widget.Toast.makeText(exportContext, R.string.agent_history_exported, android.widget.Toast.LENGTH_SHORT).show()
            } catch (e: kotlinx.coroutines.CancellationException) { throw e }
            catch (e: Exception) { exportError = e.message }
            finally { exportBusy = false }
        }
    }
    NyaTermDialog(historyOptions, stringResource(R.string.agent_history_storage), stringResource(R.string.close), stringResource(R.string.close),
        onConfirm = { historyOptions = false }, onDismiss = { historyOptions = false }, showDismissButton = false) {
        NyaTermText(stringResource(R.string.agent_history_hint), role = NyaTermTextRole.BODY_SMALL)
        NyaTermTextButton(stringResource(if (historyEnabled) R.string.agent_history_disable else R.string.agent_history_enable), { agentViewModel.setHistoryEnabled(!historyEnabled) })
        NyaTermText(stringResource(R.string.agent_history_export_hint), role = NyaTermTextRole.BODY_SMALL)
        NyaTermTextButton(stringResource(R.string.agent_history_export), {
            pendingExport = state.sessionLabels[state.selectedSessionId].orEmpty() to state.messages.toList()
            exportError = null
            exportLauncher.launch("nyaterm-conversation-${java.time.LocalDate.now()}.md")
        }, enabled = !exportBusy && state.messages.any { !it.isStreaming })
        exportError?.let { NyaTermText(it, tone = NyaTermTextTone.ERROR) }
        historyError?.let { NyaTermText(it, tone = NyaTermTextTone.ERROR) }
    }
    NyaTermDialog(preview != null, stringResource(R.string.agent_context_preview), stringResource(R.string.agent_send), stringResource(R.string.close),
        onConfirm = {
            val captured = preview ?: return@NyaTermDialog
            preview = null
            if (captured.sessionId == state.selectedSessionId) {
                var first = true
                agentViewModel.send(readTerminal = { id ->
                    if (first && id == captured.sessionId) { first = false; captured } else sessionViewModel.agentContext(id)
                }, executeCommand = sessionViewModel::executeAgentCommand)
            }
        }, onDismiss = { preview = null }, confirmEnabled = selectedSession != null && !state.isBusy) {
        NyaTermText(stringResource(R.string.agent_context_hint), role = NyaTermTextRole.BODY_SMALL)
        SelectionContainer {
            Column(Modifier.heightIn(max = 360.dp).verticalScroll(rememberScrollState())) {
                NyaTermText("${state.provider.baseUrl} · ${state.provider.model}", role = NyaTermTextRole.BODY_SMALL)
                NyaTermText(preview?.destination.orEmpty())
                NyaTermText(preview?.currentDirectory.orEmpty(), role = NyaTermTextRole.CAPTION)
                NyaTermText(preview?.transcript.orEmpty(), role = NyaTermTextRole.BODY_SMALL)
                val outgoing = com.nyakang.nyaterm.core.agent.OpenAiCompatibleAgentClient().historyWindow(
                    state.messages.filterNot { it.isStreaming } + AgentMessage(role = AgentMessageRole.USER, text = state.input.trim()), state.provider.historyMessageCount)
                outgoing.forEach { message ->
                    NyaTermText("${message.role}: ${message.text}", role = NyaTermTextRole.BODY_SMALL)
                    message.command?.let { NyaTermText("${it.command}\n${it.reason}\n${it.output.orEmpty()}", role = NyaTermTextRole.BODY_SMALL) }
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
        onConfirm = { agentViewModel.clearConversation(); confirmClear = false },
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
                    IconButton(
                        onClick = { confirmClear = true },
                        enabled = state.messages.isNotEmpty() && !state.isBusy,
                    ) {
                        NyaTermIcon(
                            imageVector = Icons.Outlined.AddComment,
                            contentDescription = stringResource(R.string.agent_new_chat),
                        )
                    }
                    NyaTermTextButton(stringResource(R.string.agent_history_storage), { historyOptions = true })
                    IconButton(onClick = onOpenSettings) {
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
            modifier = Modifier
                .fillMaxSize()
                .padding(
                    top = contentPadding.calculateTopPadding(),
                    bottom = contentPadding.calculateBottomPadding(),
                ),
        ) {
            if (state.sessionLabels.isNotEmpty()) {
                NyaTermTextField(historySearch, { historySearch = it }, stringResource(R.string.agent_history_search), Modifier.fillMaxWidth().padding(horizontal = 16.dp))
                AgentSessionStrip(
                    labels = state.sessionLabels.filterValues { it.contains(historySearch, ignoreCase = true) },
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
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        NyaTermText(
                            text = selectedSnapshot?.let { sessionStatusText(it) }
                                ?: stringResource(R.string.agent_session_unavailable),
                            role = NyaTermTextRole.CAPTION,
                            tone = NyaTermTextTone.SECONDARY,
                            modifier = Modifier.weight(1f),
                        )
                        if (selectedSnapshot != null) {
                            NyaTermTextButton(stringResource(R.string.session_open_terminal), { onOpenSession(id) })
                        }
                        if (selectedSession == null && selectedSnapshot?.status != TerminalSessionStatus.STARTING &&
                            id in reconnectableSessionIds
                        ) {
                            NyaTermTextButton(stringResource(R.string.session_reconnect), { onReconnect(id) }, enabled = !state.isBusy)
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
                policy = state.provider.commandExecutionPolicy,
                runningSession = selectedSession,
                hasSelectedConversation = state.selectedSessionId != null,
                hasRunningSessions = selectedSession != null,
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
                input = state.input,
                provider = state.provider,
                selectedSession = selectedSession,
                hasSelectedConversation = state.selectedSessionId != null,
                activity = state.activity,
                onInputChange = agentViewModel::setInput,
                onOpenSettings = onOpenSettings,
                onSend = {
                    val id = state.selectedSessionId
                    if (id != null) scope.launch {
                        val terminal = sessionViewModel.agentContext(id)
                        if (agentViewModel.state.value.selectedSessionId == id) preview = terminal?.copy(transcript = terminal.transcript.takeLast(state.provider.terminalContextChars))
                    }
                },
                onCancelThinking = agentViewModel::cancelThinking,
            )
        }
    }
}

@Composable
private fun AgentSessionStrip(
    labels: Map<String, String>,
    runningIds: List<String>,
    selectedSessionId: String?,
    enabled: Boolean,
    onSelect: (String) -> Unit,
) {
    LazyRow(
        modifier = Modifier.fillMaxWidth(),
        contentPadding = PaddingValues(horizontal = 12.dp, vertical = 8.dp),
        horizontalArrangement = Arrangement.spacedBy(8.dp),
    ) {
        items(labels.entries.toList(), key = { it.key }) { (id, label) ->
            AssistChip(
                onClick = { onSelect(id) },
                enabled = enabled,
                modifier = Modifier.widthIn(max = 280.dp).semantics { selected = id == selectedSessionId },
                label = {
                    Text(
                        text = if (id in runningIds) label else stringResource(R.string.agent_session_offline_label, label),
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                    )
                },
                leadingIcon = {
                    Icon(
                        imageVector = Icons.Outlined.Terminal,
                        contentDescription = null,
                        modifier = Modifier.size(18.dp),
                    )
                },
                border = if (id == selectedSessionId) {
                    BorderStroke(1.dp, MaterialTheme.colorScheme.primary)
                } else {
                    null
                },
            )
        }
    }
}

@Composable
private fun AgentConversation(
    modifier: Modifier,
    messages: List<AgentMessage>,
    policy: com.nyakang.nyaterm.core.agent.AgentCommandExecutionPolicy,
    runningSession: TerminalSessionSnapshot?,
    hasSelectedConversation: Boolean,
    hasRunningSessions: Boolean,
    activity: AgentActivity?,
    onSuggestion: (String) -> Unit,
    onApprove: (String) -> Unit,
    onReject: (String) -> Unit,
) {
    val visibleMessages = remember(messages) {
        messages.filter { it.role != AgentMessageRole.TOOL }
    }
    val hasVisibleStreamingReply = visibleMessages.lastOrNull()?.let { message ->
        message.isStreaming && message.text.isNotBlank()
    } == true
    val listState = rememberLazyListState()

    LaunchedEffect(visibleMessages.size, activity) {
        if (visibleMessages.isNotEmpty()) {
            listState.animateScrollToItem(visibleMessages.lastIndex)
        }
    }

    LazyColumn(
        modifier = modifier.fillMaxWidth(),
        state = listState,
        contentPadding = PaddingValues(horizontal = 16.dp, vertical = 12.dp),
        verticalArrangement = Arrangement.spacedBy(16.dp),
    ) {
        if (visibleMessages.isEmpty() && (!hasSelectedConversation || runningSession != null)) {
            item {
                AgentWelcome(
                    hasRunningSessions = hasRunningSessions,
                    policy = policy,
                    runningSession = runningSession,
                    onSuggestion = onSuggestion,
                )
            }
        }

        items(visibleMessages, key = AgentMessage::id) { message ->
            AgentMessageItem(
                message = message,
                commandsEnabled = runningSession != null && activity == null,
                onApprove = onApprove,
                onReject = onReject,
            )
        }

        if (activity == AgentActivity.THINKING && !hasVisibleStreamingReply) {
            item {
                AgentThinkingRow()
            }
        }
    }
}

@Composable
private fun AgentWelcome(
    policy: com.nyakang.nyaterm.core.agent.AgentCommandExecutionPolicy,
    hasRunningSessions: Boolean,
    runningSession: TerminalSessionSnapshot?,
    onSuggestion: (String) -> Unit,
) {
    Column(
        modifier = Modifier
            .fillMaxWidth()
            .padding(top = 28.dp, bottom = 12.dp),
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.spacedBy(12.dp),
    ) {
        Surface(
            shape = CircleShape,
            color = MaterialTheme.colorScheme.primaryContainer,
        ) {
            Icon(
                imageVector = if (hasRunningSessions) {
                    Icons.Outlined.AutoAwesome
                } else {
                    Icons.Outlined.Terminal
                },
                contentDescription = null,
                modifier = Modifier.padding(16.dp).size(30.dp),
                tint = MaterialTheme.colorScheme.onPrimaryContainer,
            )
        }
        Text(
            text = if (hasRunningSessions) {
                stringResource(R.string.agent_welcome_title)
            } else {
                stringResource(R.string.agent_no_session_title)
            },
            style = MaterialTheme.typography.titleLarge,
        )
        Text(
            text = if (hasRunningSessions) {
                stringResource(
                    R.string.agent_welcome_summary,
                    runningSession?.title.orEmpty(),
                )
            } else {
                stringResource(R.string.agent_no_session_summary)
            },
            modifier = Modifier.fillMaxWidth().padding(horizontal = 16.dp),
            textAlign = TextAlign.Center,
            style = MaterialTheme.typography.bodyMedium,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
        )

        if (hasRunningSessions) {
            NyaTermText(
                text = stringResource(R.string.agent_execution_summary),
                tone = NyaTermTextTone.SECONDARY,
                role = NyaTermTextRole.BODY_SMALL,
            )
            NyaTermText(
                text = stringResource(when (policy) {
                    com.nyakang.nyaterm.core.agent.AgentCommandExecutionPolicy.STRICT -> R.string.agent_command_policy_strict_summary
                    com.nyakang.nyaterm.core.agent.AgentCommandExecutionPolicy.BALANCED -> R.string.agent_command_policy_balanced_summary
                    com.nyakang.nyaterm.core.agent.AgentCommandExecutionPolicy.PERMISSIVE -> R.string.agent_command_policy_permissive_summary
                }),
                tone = NyaTermTextTone.SECONDARY,
                role = NyaTermTextRole.BODY_SMALL,
            )
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(top = 8.dp),
                verticalArrangement = Arrangement.spacedBy(8.dp),
            ) {
                AgentSuggestion(
                    text = stringResource(R.string.agent_suggestion_explain),
                    onClick = { onSuggestion(it) },
                )
                AgentSuggestion(
                    text = stringResource(R.string.agent_suggestion_disk),
                    onClick = { onSuggestion(it) },
                )
                AgentSuggestion(
                    text = stringResource(R.string.agent_suggestion_error),
                    onClick = { onSuggestion(it) },
                )
            }
        }
    }
}

@Composable
private fun AgentSuggestion(
    text: String,
    onClick: (String) -> Unit,
) {
    Surface(
        onClick = { onClick(text) },
        modifier = Modifier.fillMaxWidth(),
        shape = RoundedCornerShape(18.dp),
        color = MaterialTheme.colorScheme.surfaceContainerLow,
        border = BorderStroke(
            1.dp,
            MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.6f),
        ),
    ) {
        Row(
            modifier = Modifier.padding(horizontal = 16.dp, vertical = 12.dp),
            horizontalArrangement = Arrangement.spacedBy(10.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Icon(
                imageVector = Icons.Outlined.AutoAwesome,
                contentDescription = null,
                modifier = Modifier.size(18.dp),
                tint = MaterialTheme.colorScheme.primary,
            )
            Text(text = text, style = MaterialTheme.typography.bodyMedium)
        }
    }
}

@Composable
private fun AgentMessageItem(
    message: AgentMessage,
    commandsEnabled: Boolean,
    onApprove: (String) -> Unit,
    onReject: (String) -> Unit,
) {
    when (message.role) {
        AgentMessageRole.USER -> {
            Box(modifier = Modifier.fillMaxWidth()) {
                Surface(
                    modifier = Modifier
                        .align(Alignment.CenterEnd)
                        .widthIn(max = 560.dp),
                    shape = RoundedCornerShape(
                        topStart = 20.dp,
                        topEnd = 20.dp,
                        bottomStart = 20.dp,
                        bottomEnd = 6.dp,
                    ),
                    color = MaterialTheme.colorScheme.primaryContainer,
                ) {
                    SelectionContainer {
                        Text(
                            text = message.text,
                            modifier = Modifier.padding(horizontal = 16.dp, vertical = 12.dp),
                            color = MaterialTheme.colorScheme.onPrimaryContainer,
                            style = MaterialTheme.typography.bodyLarge,
                        )
                    }
                }
            }
        }

        AgentMessageRole.ASSISTANT -> {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(10.dp),
                verticalAlignment = Alignment.Top,
            ) {
                Surface(
                    shape = CircleShape,
                    color = MaterialTheme.colorScheme.secondaryContainer,
                ) {
                    Icon(
                        imageVector = Icons.Outlined.AutoAwesome,
                        contentDescription = null,
                        modifier = Modifier.padding(8.dp).size(18.dp),
                        tint = MaterialTheme.colorScheme.onSecondaryContainer,
                    )
                }
                Column(
                    modifier = Modifier.weight(1f),
                    verticalArrangement = Arrangement.spacedBy(10.dp),
                ) {
                    if (message.text.isNotBlank()) {
                        AgentMarkdown(
                            content = message.text,
                            streaming = message.isStreaming,
                        )
                    }
                    message.command?.let { proposal ->
                        AgentCommandCard(
                            proposal = proposal,
                            enabled = commandsEnabled,
                            onApprove = { onApprove(proposal.id) },
                            onReject = { onReject(proposal.id) },
                        )
                    }
                }
            }
        }

        AgentMessageRole.TOOL -> Unit
    }
}

@Composable
private fun AgentCommandCard(
    proposal: AgentCommandProposal,
    enabled: Boolean,
    onApprove: () -> Unit,
    onReject: () -> Unit,
) {
    val riskColor = when (proposal.risk) {
        AgentCommandRisk.READ_ONLY -> MaterialTheme.colorScheme.primary
        AgentCommandRisk.MUTATING -> MaterialTheme.colorScheme.tertiary
        AgentCommandRisk.DANGEROUS -> MaterialTheme.colorScheme.error
    }
    val riskLabel = when (proposal.risk) {
        AgentCommandRisk.READ_ONLY -> stringResource(R.string.agent_risk_read_only)
        AgentCommandRisk.MUTATING -> stringResource(R.string.agent_risk_mutating)
        AgentCommandRisk.DANGEROUS -> stringResource(R.string.agent_risk_dangerous)
    }

    Surface(
        modifier = Modifier.fillMaxWidth(),
        shape = RoundedCornerShape(18.dp),
        color = MaterialTheme.colorScheme.surfaceContainer,
        border = BorderStroke(
            1.dp,
            MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.65f),
        ),
    ) {
        Column(
            modifier = Modifier.padding(14.dp),
            verticalArrangement = Arrangement.spacedBy(10.dp),
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(8.dp),
            ) {
                Icon(
                    imageVector = if (proposal.risk == AgentCommandRisk.DANGEROUS) {
                        Icons.Outlined.WarningAmber
                    } else {
                        Icons.Outlined.Terminal
                    },
                    contentDescription = null,
                    tint = riskColor,
                    modifier = Modifier.size(20.dp),
                )
                Text(
                    text = stringResource(R.string.agent_command_title),
                    modifier = Modifier.weight(1f),
                    style = MaterialTheme.typography.titleSmall,
                )
                Surface(
                    shape = RoundedCornerShape(50),
                    color = riskColor.copy(alpha = 0.12f),
                ) {
                    Text(
                        text = riskLabel,
                        modifier = Modifier.padding(horizontal = 9.dp, vertical = 4.dp),
                        color = riskColor,
                        style = MaterialTheme.typography.labelSmall,
                    )
                }
            }

            Surface(
                shape = RoundedCornerShape(12.dp),
                color = MaterialTheme.colorScheme.surfaceContainerHighest,
            ) {
                SelectionContainer {
                    Text(
                        text = proposal.command,
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(12.dp),
                        fontFamily = FontFamily.Monospace,
                        style = MaterialTheme.typography.bodyMedium,
                    )
                }
            }

            if (proposal.reason.isNotBlank()) {
                Text(
                    text = proposal.reason,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    style = MaterialTheme.typography.bodySmall,
                )
            }

            when (proposal.status) {
                AgentCommandStatus.PENDING -> {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.End,
                    ) {
                        TextButton(onClick = onReject, enabled = enabled) {
                            Text(stringResource(R.string.agent_reject_command))
                        }
                        TextButton(onClick = onApprove, enabled = enabled) {
                            Icon(
                                imageVector = Icons.Outlined.PlayArrow,
                                contentDescription = null,
                                modifier = Modifier.size(18.dp),
                            )
                            Spacer(modifier = Modifier.size(4.dp))
                            Text(stringResource(R.string.agent_run_command))
                        }
                    }
                }

                AgentCommandStatus.RUNNING -> {
                    AgentCommandStatusRow(
                        icon = null,
                        text = stringResource(R.string.agent_command_running),
                        showProgress = true,
                    )
                }

                AgentCommandStatus.COMPLETED -> {
                    AgentCommandStatusRow(
                        icon = Icons.Outlined.CheckCircle,
                        text = stringResource(R.string.agent_command_completed),
                    )
                    proposal.output?.takeIf(String::isNotBlank)?.let { output ->
                        AgentCommandOutput(output)
                    }
                }

                AgentCommandStatus.REJECTED -> {
                    AgentCommandStatusRow(
                        icon = Icons.Outlined.Cancel,
                        text = stringResource(R.string.agent_command_rejected),
                    )
                }

                AgentCommandStatus.FAILED -> {
                    AgentCommandStatusRow(
                        icon = Icons.Outlined.ErrorOutline,
                        text = stringResource(R.string.agent_command_failed),
                        isError = true,
                    )
                    proposal.output?.takeIf(String::isNotBlank)?.let { output ->
                        AgentCommandOutput(output)
                    }
                }
            }
        }
    }
}

@Composable
private fun AgentCommandStatusRow(
    icon: androidx.compose.ui.graphics.vector.ImageVector?,
    text: String,
    showProgress: Boolean = false,
    isError: Boolean = false,
) {
    val color = if (isError) MaterialTheme.colorScheme.error else MaterialTheme.colorScheme.onSurfaceVariant
    Row(
        horizontalArrangement = Arrangement.spacedBy(8.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        if (showProgress) {
            CircularProgressIndicator(modifier = Modifier.size(16.dp), strokeWidth = 2.dp)
        } else if (icon != null) {
            Icon(
                imageVector = icon,
                contentDescription = null,
                modifier = Modifier.size(18.dp),
                tint = color,
            )
        }
        Text(text = text, color = color, style = MaterialTheme.typography.bodySmall)
    }
}

@Composable
private fun AgentCommandOutput(output: String) {
    Surface(
        shape = RoundedCornerShape(12.dp),
        color = MaterialTheme.colorScheme.surfaceContainerLowest,
    ) {
        SelectionContainer {
            Text(
                text = output,
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(12.dp),
                fontFamily = FontFamily.Monospace,
                style = MaterialTheme.typography.bodySmall,
                maxLines = 14,
                overflow = TextOverflow.Ellipsis,
            )
        }
    }
}

@Composable
private fun AgentThinkingRow() {
    Row(
        horizontalArrangement = Arrangement.spacedBy(10.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        CircularProgressIndicator(modifier = Modifier.size(18.dp), strokeWidth = 2.dp)
        Text(
            text = stringResource(R.string.agent_thinking),
            color = MaterialTheme.colorScheme.onSurfaceVariant,
            style = MaterialTheme.typography.bodyMedium,
        )
    }
}

@Composable
private fun AgentErrorBanner(
    message: String,
    onDismiss: () -> Unit,
) {
    Surface(
        modifier = Modifier
            .fillMaxWidth()
            .padding(horizontal = 12.dp, vertical = 4.dp),
        shape = RoundedCornerShape(14.dp),
        color = MaterialTheme.colorScheme.errorContainer,
    ) {
        Row(
            modifier = Modifier.padding(start = 14.dp, end = 4.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Icon(
                imageVector = Icons.Outlined.ErrorOutline,
                contentDescription = null,
                tint = MaterialTheme.colorScheme.onErrorContainer,
            )
            Text(
                text = message,
                modifier = Modifier
                    .weight(1f)
                    .padding(12.dp),
                color = MaterialTheme.colorScheme.onErrorContainer,
                style = MaterialTheme.typography.bodySmall,
            )
            IconButton(onClick = onDismiss) {
                Icon(
                    imageVector = Icons.Outlined.Cancel,
                    contentDescription = stringResource(R.string.close),
                    tint = MaterialTheme.colorScheme.onErrorContainer,
                )
            }
        }
    }
}

@Composable
private fun AgentComposer(
    input: String,
    provider: AgentProviderSettings,
    selectedSession: TerminalSessionSnapshot?,
    hasSelectedConversation: Boolean,
    activity: AgentActivity?,
    onInputChange: (String) -> Unit,
    onOpenSettings: () -> Unit,
    onSend: () -> Unit,
    onCancelThinking: () -> Unit,
) {
    val focusManager = LocalFocusManager.current
    Surface(
        modifier = Modifier
            .fillMaxWidth()
            .padding(horizontal = 10.dp, vertical = 8.dp),
        shape = RoundedCornerShape(24.dp),
        color = MaterialTheme.colorScheme.surfaceContainerLow,
        tonalElevation = 3.dp,
        border = BorderStroke(
            1.dp,
            MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.55f),
        ),
    ) {
        Column(modifier = Modifier.padding(horizontal = 8.dp, vertical = 6.dp)) {
            OutlinedTextField(
                value = input,
                onValueChange = onInputChange,
                modifier = Modifier
                    .fillMaxWidth()
                    .heightIn(min = 54.dp, max = 150.dp),
                enabled = activity == null && hasSelectedConversation,
                placeholder = {
                    Text(
                        if (selectedSession == null) {
                            stringResource(R.string.agent_input_no_session)
                        } else {
                            stringResource(R.string.agent_input_hint)
                        }
                    )
                },
                minLines = 1,
                maxLines = 5,
                colors = OutlinedTextFieldDefaults.colors(
                    focusedBorderColor = androidx.compose.ui.graphics.Color.Transparent,
                    unfocusedBorderColor = androidx.compose.ui.graphics.Color.Transparent,
                    disabledBorderColor = androidx.compose.ui.graphics.Color.Transparent,
                    focusedContainerColor = androidx.compose.ui.graphics.Color.Transparent,
                    unfocusedContainerColor = androidx.compose.ui.graphics.Color.Transparent,
                    disabledContainerColor = androidx.compose.ui.graphics.Color.Transparent,
                ),
            )
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(8.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                AssistChip(
                    onClick = onOpenSettings,
                    label = {
                        Text(
                            text = provider.model.ifBlank {
                                stringResource(R.string.agent_configure_model)
                            },
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis,
                        )
                    },
                    leadingIcon = {
                        Icon(
                            imageVector = if (provider.hasApiKey) Icons.Outlined.Lock else Icons.Outlined.AutoAwesome,
                            contentDescription = null,
                            modifier = Modifier.size(16.dp),
                        )
                    },
                )
                Spacer(modifier = Modifier.weight(1f))

                when (activity) {
                    AgentActivity.THINKING -> FilledIconButton(onClick = onCancelThinking) {
                        Icon(
                            imageVector = Icons.Outlined.StopCircle,
                            contentDescription = stringResource(R.string.agent_stop),
                        )
                    }

                    AgentActivity.EXECUTING -> FilledIconButton(
                        onClick = {},
                        enabled = false,
                    ) {
                        CircularProgressIndicator(
                            modifier = Modifier.size(20.dp),
                            strokeWidth = 2.dp,
                        )
                    }

                    null -> FilledIconButton(
                        onClick = {
                            focusManager.clearFocus()
                            onSend()
                        },
                        enabled = input.isNotBlank() && selectedSession != null,
                    ) {
                        Icon(
                            imageVector = Icons.AutoMirrored.Outlined.Send,
                            contentDescription = stringResource(R.string.agent_send),
                        )
                    }
                }
            }
        }
    }
}
