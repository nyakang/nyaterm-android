package com.nyakang.nyaterm.ui.agent

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.selection.SelectionContainer
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.AutoAwesome
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import com.nyakang.nyaterm.core.agent.AgentMessage
import com.nyakang.nyaterm.core.agent.AgentMessageRole

@Composable
internal fun AgentMessageItem(
    message: AgentMessage,
    commandsEnabled: Boolean,
    onApprove: (String) -> Unit,
    onReject: (String) -> Unit,
) {
    when (message.role) {
        AgentMessageRole.USER -> {
            Box(modifier = Modifier.fillMaxWidth()) {
                Surface(
                    modifier = Modifier.align(Alignment.CenterEnd).widthIn(max = 560.dp),
                    shape =
                        RoundedCornerShape(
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
