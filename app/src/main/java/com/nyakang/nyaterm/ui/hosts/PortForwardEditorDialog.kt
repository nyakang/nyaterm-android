package com.nyakang.nyaterm.ui.hosts

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.setValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import com.nyakang.nyaterm.R
import com.nyakang.nyaterm.ui.components.NyaTermTextTone
import com.nyakang.nyaterm.ui.tunnels.ForwardDraft
import com.nyakang.nyaterm.ui.tunnels.ForwardFields
import com.nyakang.nyaterm.core.host.PortForwardProfile
import com.nyakang.nyaterm.ui.components.NyaTermDialog
import com.nyakang.nyaterm.ui.components.NyaTermListItem
import com.nyakang.nyaterm.ui.components.NyaTermText
import com.nyakang.nyaterm.ui.components.NyaTermTextButton

@Composable
internal fun PortForwardEditorDialog(
    show: Boolean,
    rules: List<PortForwardProfile>,
    onRulesChanged: (List<PortForwardProfile>) -> Unit,
    onDismiss: () -> Unit,
) {
    var draft by remember(show) { mutableStateOf(ForwardDraft()) }
    var error by remember(show) { mutableStateOf<Int?>(null) }

    fun addRule() {
        val rule = draft.profile(enabled = true)
        when {
            rule == null -> error = R.string.tunnel_invalid
            rules.any { it.runtime().conflicts(rule.runtime()) } -> error = R.string.tunnel_conflict
            else -> {
                onRulesChanged(rules + rule)
                draft = ForwardDraft()
                error = null
            }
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
                        title = rule.runtime().label,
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
            ForwardFields(draft)
            error?.let { NyaTermText(stringResource(it), tone = NyaTermTextTone.ERROR) }
            NyaTermTextButton(
                text = stringResource(R.string.host_forward_add),
                onClick = ::addRule,
                modifier = Modifier.padding(top = 4.dp),
            )
        }
    }
}
