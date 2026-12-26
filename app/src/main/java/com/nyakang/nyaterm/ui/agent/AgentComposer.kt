package com.nyakang.nyaterm.ui.agent

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.input.TextFieldLineLimits
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.outlined.Send
import androidx.compose.material.icons.outlined.AutoAwesome
import androidx.compose.material.icons.outlined.Cancel
import androidx.compose.material.icons.outlined.ErrorOutline
import androidx.compose.material.icons.outlined.Lock
import androidx.compose.material.icons.outlined.StopCircle
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.FilledIconButton
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.OutlinedTextFieldDefaults
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalFocusManager
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import com.nyakang.nyaterm.R
import com.nyakang.nyaterm.core.agent.AgentProviderSettings
import com.nyakang.nyaterm.core.terminal.TerminalSessionSnapshot
import com.nyakang.nyaterm.ui.components.NyaTermIcon
import com.nyakang.nyaterm.ui.components.NyaTermIconButton
import com.nyakang.nyaterm.ui.components.NyaTermSecondaryButton
import com.nyakang.nyaterm.ui.components.controlledField
import com.nyakang.nyaterm.ui.theme.LocalUiStyle
import com.nyakang.nyaterm.ui.theme.UiStyle

@Composable
internal fun AgentThinkingRow() {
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
internal fun AgentErrorBanner(
    message: String,
    onDismiss: () -> Unit,
) {
    Surface(
        modifier = Modifier.fillMaxWidth().padding(horizontal = 12.dp, vertical = 4.dp),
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
                modifier = Modifier.weight(1f).padding(12.dp),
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
internal fun AgentComposer(
    canSend: Boolean,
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
        modifier = Modifier.fillMaxWidth().padding(horizontal = 10.dp, vertical = 8.dp),
        shape = RoundedCornerShape(24.dp),
        color = MaterialTheme.colorScheme.surfaceContainerLow,
        tonalElevation = 3.dp,
        border =
            BorderStroke(
                1.dp,
                MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.55f),
            ),
    ) {
        Column(modifier = Modifier.padding(horizontal = 8.dp, vertical = 6.dp)) {
            OutlinedTextField(
                state = controlledField(input, onInputChange),
                modifier = Modifier.fillMaxWidth().heightIn(min = 54.dp, max = 150.dp),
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
                lineLimits = TextFieldLineLimits.MultiLine(maxHeightInLines = 5),
                colors =
                    OutlinedTextFieldDefaults.colors(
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
                NyaTermSecondaryButton(
                    text = provider.model.ifBlank { stringResource(R.string.agent_configure_model) },
                    onClick = onOpenSettings,
                    leadingIcon = if (provider.hasApiKey) Icons.Outlined.Lock else Icons.Outlined.AutoAwesome,
                    modifier = Modifier.widthIn(max = 260.dp),
                    maxLines = 1,
                )
                Spacer(modifier = Modifier.weight(1f))

                when (activity) {
                    AgentActivity.THINKING ->
                        AgentActionIconButton(
                            onClick = onCancelThinking,
                            enabled = true,
                            icon = Icons.Outlined.StopCircle,
                            contentDescription = stringResource(R.string.agent_stop),
                        )

                    AgentActivity.EXECUTING ->
                        AgentActionIconButton(
                            onClick = {},
                            enabled = false,
                            icon = Icons.Outlined.StopCircle,
                            contentDescription = stringResource(R.string.agent_stop),
                        ) {
                            CircularProgressIndicator(
                                modifier = Modifier.size(20.dp),
                                strokeWidth = 2.dp,
                            )
                        }

                    null ->
                        AgentActionIconButton(
                            onClick = {
                                focusManager.clearFocus()
                                onSend()
                            },
                            enabled = canSend && input.isNotBlank() && selectedSession != null,
                            icon = Icons.AutoMirrored.Outlined.Send,
                            contentDescription = stringResource(R.string.agent_send),
                        )
                }
            }
        }
    }
}

@Composable
private fun AgentActionIconButton(
    onClick: () -> Unit,
    enabled: Boolean,
    icon: androidx.compose.ui.graphics.vector.ImageVector,
    contentDescription: String,
    content: (@Composable () -> Unit)? = null,
) {
    if (LocalUiStyle.current == UiStyle.MIUIX) {
        NyaTermIconButton(onClick = onClick, enabled = enabled) {
            if (content != null) {
                content()
            } else {
                NyaTermIcon(icon, contentDescription)
            }
        }
    } else {
        FilledIconButton(onClick = onClick, enabled = enabled) {
            if (content != null) {
                content()
            } else {
                Icon(icon, contentDescription)
            }
        }
    }
}
