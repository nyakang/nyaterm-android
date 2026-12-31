package com.nyakang.nyaterm.ui.settings

import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.KeyboardArrowRight
import androidx.compose.material.icons.rounded.*
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import com.nyakang.nyaterm.BuildConfig
import com.nyakang.nyaterm.R
import com.nyakang.nyaterm.ui.components.NyaTermCard
import com.nyakang.nyaterm.ui.components.NyaTermChoicePreference
import com.nyakang.nyaterm.ui.components.NyaTermIcon
import com.nyakang.nyaterm.ui.components.NyaTermText
import com.nyakang.nyaterm.ui.components.NyaTermTextTone
import com.nyakang.nyaterm.ui.components.SettingsPage
import com.nyakang.nyaterm.ui.terminal.TerminalSettingsState
import com.nyakang.nyaterm.ui.theme.AppearanceSettingsState
import com.nyakang.nyaterm.ui.theme.UiStyle

@Composable
fun NyaTermSettingsScreen(
    padding: PaddingValues,
    appearanceState: AppearanceSettingsState,
    terminalSettingsState: TerminalSettingsState,
    onOpenTheme: () -> Unit,
    onOpenSecurity: () -> Unit,
    onOpenCommands: () -> Unit,
    onOpenTerminal: () -> Unit,
    onOpenInput: () -> Unit,
    onOpenAgent: () -> Unit,
    onOpenDiagnostics: () -> Unit = {},
    availableVersion: String? = null,
    onOpenUpdate: () -> Unit = {},
) {
    SettingsPage(padding, stringResource(R.string.settings_title)) {
        NyaTermCard(Modifier.fillMaxWidth()) {
            SettingsDestination(stringResource(R.string.settings_appearance), Icons.Rounded.Palette,
                stringResource(if (appearanceState.value.uiStyle == UiStyle.MIUIX) R.string.interface_style_miuix else R.string.interface_style_material), onOpenTheme)
            SettingsDestination(stringResource(R.string.settings_terminal), Icons.Rounded.Terminal,
                stringResource(R.string.settings_font_value, terminalSettingsState.value.textSize), onOpenTerminal)
            SettingsDestination(stringResource(R.string.settings_input), Icons.Rounded.Keyboard, onClick = onOpenInput)
        }
        NyaTermCard(Modifier.fillMaxWidth()) {
            SettingsDestination(stringResource(R.string.security_auth), Icons.Rounded.Security, onClick = onOpenSecurity)
            SettingsDestination(stringResource(R.string.qc_title), Icons.Rounded.Code, onClick = onOpenCommands)
            SettingsDestination(stringResource(R.string.agent_title), Icons.Rounded.AutoAwesome, onClick = onOpenAgent)
            SettingsDestination(stringResource(R.string.diagnostics_title), Icons.Rounded.BugReport, onClick = onOpenDiagnostics)
        }
        NyaTermCard(Modifier.fillMaxWidth()) {
            SettingsDestination(
                stringResource(R.string.update_title),
                Icons.Rounded.SystemUpdate,
                availableVersion?.let { stringResource(R.string.update_available, it) } ?: BuildConfig.VERSION_NAME,
                onOpenUpdate,
            )
        }
    }
}

@Composable
private fun SettingsDestination(title: String, icon: ImageVector, value: String? = null, onClick: () -> Unit) {
    Row(
        Modifier.fillMaxWidth().clickable(onClick = onClick).heightIn(min = 60.dp).padding(horizontal = 20.dp, vertical = 14.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(16.dp),
    ) {
        NyaTermIcon(icon, null, Modifier.size(24.dp))
        FlowRow(Modifier.weight(1f), horizontalArrangement = Arrangement.SpaceBetween) {
            NyaTermText(title, Modifier.padding(end = 8.dp))
            value?.let { NyaTermText(it, tone = NyaTermTextTone.SECONDARY) }
        }
        NyaTermIcon(Icons.AutoMirrored.Rounded.KeyboardArrowRight, null, Modifier.size(20.dp), tone = NyaTermTextTone.SECONDARY)
    }
}

@Composable
internal fun InterfaceStylePreference(state: AppearanceSettingsState) {
    NyaTermChoicePreference(
        title = stringResource(R.string.interface_style),
        items = listOf(stringResource(R.string.interface_style_miuix), stringResource(R.string.interface_style_material)),
        selectedIndex = state.value.uiStyle.ordinal,
        onSelectedIndexChange = { UiStyle.entries.getOrNull(it)?.let(state::setUiStyle) },
        icon = Icons.Rounded.DisplaySettings,
        dismissLabel = stringResource(R.string.close),
    )
}
