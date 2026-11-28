package com.nyakang.nyaterm.ui

import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.KeyboardArrowRight
import androidx.compose.material.icons.rounded.*
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.nyakang.nyaterm.R
import top.yukonga.miuix.kmp.basic.Scaffold as MiuixScaffold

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
        NyaTermText(title, Modifier.weight(1f))
        value?.let { NyaTermText(it, Modifier.widthIn(max = 100.dp), tone = NyaTermTextTone.SECONDARY, maxLines = 1, overflow = TextOverflow.Ellipsis) }
        NyaTermIcon(Icons.AutoMirrored.Rounded.KeyboardArrowRight, null, Modifier.size(20.dp), tone = NyaTermTextTone.SECONDARY)
    }
}

@Composable
internal fun SettingsPage(
    padding: PaddingValues,
    title: String,
    onBack: (() -> Unit)? = null,
    content: @Composable ColumnScope.() -> Unit,
) {
    NyaTermSettingsPageFrame(padding, header = { NyaTermPageHeader(title, onBack = onBack) }) { contentPadding ->
        Column(
            Modifier.fillMaxSize().verticalScroll(rememberScrollState()).padding(
                start = 16.dp, end = 16.dp,
                top = contentPadding.calculateTopPadding() + 12.dp,
                bottom = contentPadding.calculateBottomPadding() + 16.dp,
            ),
            verticalArrangement = Arrangement.spacedBy(16.dp),
            content = content,
        )
    }
}

@Composable
internal fun NyaTermSettingsPageFrame(
    padding: PaddingValues,
    header: @Composable () -> Unit,
    content: @Composable (PaddingValues) -> Unit,
) {
    // Detail routes need their own popup host. Keep this transparent container in both
    // styles so switching styles preserves the page's composition and scroll position.
    MiuixScaffold(
        containerColor = Color.Transparent,
        contentWindowInsets = WindowInsets(0, 0, 0, 0),
    ) {
        // NyaTermPageFrame owns the background and caller's system-bar padding.
        NyaTermPageFrame(padding, header = header, content = content)
    }
}

@Composable
internal fun SettingsSectionLabel(title: String) {
    NyaTermText(title, Modifier.padding(start = 4.dp, top = 4.dp), role = NyaTermTextRole.SECTION, tone = NyaTermTextTone.SECONDARY)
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
