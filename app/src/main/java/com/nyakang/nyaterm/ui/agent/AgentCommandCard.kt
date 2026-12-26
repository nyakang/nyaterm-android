package com.nyakang.nyaterm.ui.agent

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.selection.SelectionContainer
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.Cancel
import androidx.compose.material.icons.outlined.CheckCircle
import androidx.compose.material.icons.outlined.ErrorOutline
import androidx.compose.material.icons.outlined.PlayArrow
import androidx.compose.material.icons.outlined.Terminal
import androidx.compose.material.icons.outlined.WarningAmber
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.nyakang.nyaterm.R
import com.nyakang.nyaterm.core.agent.AgentCommandProposal
import com.nyakang.nyaterm.core.agent.AgentCommandRisk
import com.nyakang.nyaterm.core.agent.AgentCommandStatus
import com.nyakang.nyaterm.ui.components.NyaTermPrimaryButton
import com.nyakang.nyaterm.ui.components.NyaTermSecondaryButton

@Composable
internal fun AgentCommandCard(
    proposal: AgentCommandProposal,
    enabled: Boolean,
    onApprove: () -> Unit,
    onReject: () -> Unit,
) {
    val riskColor =
        when (proposal.risk) {
            AgentCommandRisk.READ_ONLY -> MaterialTheme.colorScheme.primary
            AgentCommandRisk.MUTATING -> MaterialTheme.colorScheme.tertiary
            AgentCommandRisk.DANGEROUS -> MaterialTheme.colorScheme.error
        }
    val riskLabel =
        when (proposal.risk) {
            AgentCommandRisk.READ_ONLY -> stringResource(R.string.agent_risk_read_only)
            AgentCommandRisk.MUTATING -> stringResource(R.string.agent_risk_mutating)
            AgentCommandRisk.DANGEROUS -> stringResource(R.string.agent_risk_dangerous)
        }

    Surface(
        modifier = Modifier.fillMaxWidth(),
        shape = RoundedCornerShape(18.dp),
        color = MaterialTheme.colorScheme.surfaceContainer,
        border =
            BorderStroke(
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
                    imageVector =
                        if (proposal.risk == AgentCommandRisk.DANGEROUS) {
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
                        modifier = Modifier.fillMaxWidth().padding(12.dp),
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
                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                    ) {
                        NyaTermSecondaryButton(
                            text = stringResource(R.string.agent_reject_command),
                            onClick = onReject,
                            modifier = Modifier.weight(1f),
                            enabled = enabled,
                        )
                        NyaTermPrimaryButton(
                            text = stringResource(R.string.agent_run_command),
                            onClick = onApprove,
                            modifier = Modifier.weight(1f),
                            enabled = enabled,
                            leadingIcon = Icons.Outlined.PlayArrow,
                        )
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
internal fun AgentCommandStatusRow(
    icon: androidx.compose.ui.graphics.vector.ImageVector?,
    text: String,
    showProgress: Boolean = false,
    isError: Boolean = false,
) {
    val color =
        if (isError) MaterialTheme.colorScheme.error else MaterialTheme.colorScheme.onSurfaceVariant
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
internal fun AgentCommandOutput(output: String) {
    Surface(
        shape = RoundedCornerShape(12.dp),
        color = MaterialTheme.colorScheme.surfaceContainerLowest,
    ) {
        SelectionContainer {
            Text(
                text = output,
                modifier = Modifier.fillMaxWidth().padding(12.dp),
                fontFamily = FontFamily.Monospace,
                style = MaterialTheme.typography.bodySmall,
                maxLines = 14,
                overflow = TextOverflow.Ellipsis,
            )
        }
    }
}
