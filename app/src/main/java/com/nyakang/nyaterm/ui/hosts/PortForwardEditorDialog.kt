package com.nyakang.nyaterm.ui.hosts

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.Settings
import androidx.compose.material.icons.outlined.SwapHoriz
import com.nyakang.nyaterm.R
import com.nyakang.nyaterm.core.host.PortForwardFamily
import com.nyakang.nyaterm.core.host.PortForwardProfile
import com.nyakang.nyaterm.ui.components.NyaTermDialog
import com.nyakang.nyaterm.ui.components.NyaTermListItem
import com.nyakang.nyaterm.ui.components.NyaTermSingleChoiceDialog
import com.nyakang.nyaterm.ui.components.NyaTermSwitchPreference
import com.nyakang.nyaterm.ui.components.NyaTermText
import com.nyakang.nyaterm.ui.components.NyaTermTextButton
import com.nyakang.nyaterm.ui.components.NyaTermTextField

@Composable
internal fun PortForwardEditorDialog(
    show: Boolean,
    rules: List<PortForwardProfile>,
    onRulesChanged: (List<PortForwardProfile>) -> Unit,
    onDismiss: () -> Unit,
) {
    var remote by remember(show) { mutableStateOf(false) }
    var publicBind by remember(show) { mutableStateOf(false) }
    var family by remember(show) { mutableStateOf(PortForwardFamily.IPV4) }
    var listenPort by remember(show) { mutableStateOf("") }
    var targetHost by remember(show) { mutableStateOf("") }
    var targetPort by remember(show) { mutableStateOf("") }
    var familyDialog by remember(show) { mutableStateOf(false) }
    var error by remember(show) { mutableStateOf<String?>(null) }

    val familyLabels = listOf(
        stringResource(R.string.host_forward_ipv4),
        stringResource(R.string.host_forward_ipv6),
        stringResource(R.string.host_forward_dual),
    )
    NyaTermSingleChoiceDialog(
        show = familyDialog,
        title = stringResource(R.string.host_forward_family),
        items = familyLabels,
        selectedIndex = family.ordinal,
        onSelected = { index ->
            family = PortForwardFamily.entries[index]
            familyDialog = false
        },
        onDismiss = { familyDialog = false },
        dismissLabel = stringResource(R.string.close),
    )

    fun addRule() {
        val listen = listenPort.toIntOrNull()
        val target = targetPort.toIntOrNull()
        try {
            require(listen in 1..65535 && target in 1..65535) { "Port must be between 1 and 65535" }
            require(targetHost.isNotBlank()) { "Target host is required" }
            val rule = PortForwardProfile(
                remote = remote,
                listenPort = listen!!,
                targetHost = targetHost.trim(),
                targetPort = target!!,
                family = family,
                publicBind = publicBind,
            )
            require(rules.none { it.remote == rule.remote && it.listenPort == rule.listenPort }) {
                "The listen port is already used"
            }
            onRulesChanged(rules + rule)
            listenPort = ""
            targetHost = ""
            targetPort = ""
            error = null
        } catch (failure: Exception) {
            error = failure.message ?: failure.javaClass.simpleName
        }
    }

    NyaTermDialog(
        show = show,
        title = stringResource(R.string.host_forward_saved_title),
        confirmLabel = stringResource(R.string.close),
        dismissLabel = stringResource(R.string.close),
        onConfirm = onDismiss,
        onDismiss = onDismiss,
        showDismissButton = false,
    ) {
        Column(
            modifier = Modifier.heightIn(max = 520.dp).verticalScroll(rememberScrollState()),
            verticalArrangement = Arrangement.spacedBy(12.dp),
        ) {
            rules.forEachIndexed { index, rule ->
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(4.dp),
                ) {
                    NyaTermListItem(
                        title = ruleLabel(rule),
                        summary = if (rule.enabled) stringResource(R.string.host_forward_enabled) else stringResource(R.string.host_forward_disabled),
                        modifier = Modifier.weight(1f),
                        onClick = {
                            onRulesChanged(rules.toMutableList().also { it[index] = rule.copy(enabled = !rule.enabled) })
                        },
                    )
                    NyaTermTextButton(
                        text = stringResource(R.string.delete),
                        onClick = { onRulesChanged(rules.filterIndexed { itemIndex, _ -> itemIndex != index }) },
                    )
                }
            }
            NyaTermText(stringResource(R.string.host_forward_add_hint))
            NyaTermSwitchPreference(
                title = stringResource(R.string.host_forward_remote),
                checked = remote,
                onCheckedChange = { remote = it },
                icon = Icons.Outlined.SwapHoriz,
            )
            NyaTermSwitchPreference(
                title = stringResource(R.string.host_forward_public),
                summary = stringResource(R.string.forward_warning),
                checked = publicBind,
                onCheckedChange = { publicBind = it },
                icon = Icons.Outlined.Settings,
            )
            NyaTermListItem(
                title = stringResource(R.string.host_forward_family),
                trailingText = familyLabels[family.ordinal],
                onClick = { familyDialog = true },
            )
            NyaTermTextField(
                value = listenPort,
                onValueChange = { listenPort = it },
                label = stringResource(R.string.host_forward_listen_port),
                numeric = true,
                modifier = Modifier.fillMaxWidth(),
            )
            NyaTermTextField(
                value = targetHost,
                onValueChange = { targetHost = it },
                label = stringResource(R.string.host_forward_target_host),
                modifier = Modifier.fillMaxWidth(),
            )
            NyaTermTextField(
                value = targetPort,
                onValueChange = { targetPort = it },
                label = stringResource(R.string.host_forward_target_port),
                numeric = true,
                modifier = Modifier.fillMaxWidth(),
            )
            error?.let { NyaTermText(it, tone = com.nyakang.nyaterm.ui.components.NyaTermTextTone.ERROR) }
            NyaTermTextButton(
                text = stringResource(R.string.host_forward_add),
                onClick = ::addRule,
                modifier = Modifier.padding(top = 4.dp),
            )
        }
    }
}

private fun ruleLabel(rule: PortForwardProfile): String = buildString {
    append(if (rule.remote) "R" else "L")
    append(' ')
    append(rule.listenPort)
    append(" → ")
    append(rule.targetHost)
    append(':')
    append(rule.targetPort)
}
