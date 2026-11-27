package com.nyakang.nyaterm.ui

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.AutoAwesome
import androidx.compose.material.icons.outlined.Terminal
import androidx.compose.material3.AssistChip
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.selected
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.nyakang.nyaterm.R
import com.nyakang.nyaterm.core.agent.AgentMessage
import com.nyakang.nyaterm.core.agent.AgentMessageRole
import com.nyakang.nyaterm.core.terminal.TerminalSessionSnapshot

@Composable
internal fun AgentSessionStrip(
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
                modifier =
                    Modifier.widthIn(max = 280.dp).semantics { selected = id == selectedSessionId },
                label = {
                    Text(
                        text =
                            if (id in runningIds) label
                            else stringResource(R.string.agent_session_offline_label, label),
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
                border =
                    if (id == selectedSessionId) {
                        BorderStroke(1.dp, MaterialTheme.colorScheme.primary)
                    } else {
                        null
                    },
            )
        }
    }
}

@Composable
internal fun AgentConversation(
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
    val visibleMessages =
        remember(messages) {
            messages.filter { it.role != AgentMessageRole.TOOL }
        }
    val hasVisibleStreamingReply =
        visibleMessages.lastOrNull()?.let { message ->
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
internal fun AgentWelcome(
    policy: com.nyakang.nyaterm.core.agent.AgentCommandExecutionPolicy,
    hasRunningSessions: Boolean,
    runningSession: TerminalSessionSnapshot?,
    onSuggestion: (String) -> Unit,
) {
    Column(
        modifier = Modifier.fillMaxWidth().padding(top = 28.dp, bottom = 12.dp),
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.spacedBy(12.dp),
    ) {
        Surface(
            shape = CircleShape,
            color = MaterialTheme.colorScheme.primaryContainer,
        ) {
            Icon(
                imageVector =
                    if (hasRunningSessions) {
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
            text =
                if (hasRunningSessions) {
                    stringResource(R.string.agent_welcome_title)
                } else {
                    stringResource(R.string.agent_no_session_title)
                },
            style = MaterialTheme.typography.titleLarge,
        )
        Text(
            text =
                if (hasRunningSessions) {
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
                text =
                    stringResource(
                        when (policy) {
                            com.nyakang.nyaterm.core.agent.AgentCommandExecutionPolicy.STRICT ->
                                R.string.agent_command_policy_strict_summary
                            com.nyakang.nyaterm.core.agent.AgentCommandExecutionPolicy.BALANCED ->
                                R.string.agent_command_policy_balanced_summary
                            com.nyakang.nyaterm.core.agent.AgentCommandExecutionPolicy.PERMISSIVE ->
                                R.string.agent_command_policy_permissive_summary
                        }
                    ),
                tone = NyaTermTextTone.SECONDARY,
                role = NyaTermTextRole.BODY_SMALL,
            )
            Column(
                modifier = Modifier.fillMaxWidth().padding(top = 8.dp),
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
internal fun AgentSuggestion(
    text: String,
    onClick: (String) -> Unit,
) {
    Surface(
        onClick = { onClick(text) },
        modifier = Modifier.fillMaxWidth(),
        shape = RoundedCornerShape(18.dp),
        color = MaterialTheme.colorScheme.surfaceContainerLow,
        border =
            BorderStroke(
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
