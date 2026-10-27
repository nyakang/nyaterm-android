package com.nyakang.nyaterm.ui

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.DisplaySettings
import androidx.compose.material.icons.rounded.Palette
import androidx.compose.material.icons.rounded.Security
import androidx.compose.material.icons.rounded.Terminal
import androidx.compose.material.icons.rounded.Vibration
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import com.nyakang.nyaterm.R

@Composable
fun NyaTermSettingsScreen(
    padding: PaddingValues,
    appearanceState: AppearanceSettingsState,
    terminalSettingsState: TerminalSettingsState,
    onOpenTheme: () -> Unit,
    onOpenSecurity: () -> Unit,
) {
    val settings = appearanceState.value
    val terminalSettings = terminalSettingsState.value
    val uiStyleLabels = listOf(
        stringResource(R.string.interface_style_miuix),
        stringResource(R.string.interface_style_material),
    )
    val terminalTextSizes = TERMINAL_TEXT_SIZE_STEPS
    val followAppLabel = stringResource(R.string.terminal_color_follow_app)
    val darkLabel = stringResource(R.string.terminal_color_dark)
    val lightLabel = stringResource(R.string.terminal_color_light)
    val terminalColorModeLabels = TerminalColorMode.entries.map { mode ->
        when (mode) {
            TerminalColorMode.FOLLOW_APP -> followAppLabel
            TerminalColorMode.DARK -> darkLabel
            TerminalColorMode.LIGHT -> lightLabel
            else -> mode.displayName ?: mode.persistedValue
        }
    }
    val terminalFontFamilyLabels = listOf(
        stringResource(R.string.terminal_font_nyaterm),
        stringResource(R.string.terminal_font_system),
    )
    val themeSummary = when (settings.themeMode) {
        NyaTermThemeMode.SYSTEM -> stringResource(R.string.theme_system)
        NyaTermThemeMode.LIGHT -> stringResource(R.string.theme_light)
        NyaTermThemeMode.DARK -> stringResource(R.string.theme_dark)
        NyaTermThemeMode.AMOLED -> stringResource(R.string.theme_amoled)
        NyaTermThemeMode.MONET_SYSTEM -> stringResource(R.string.theme_system)
        NyaTermThemeMode.MONET_LIGHT -> stringResource(R.string.theme_light)
        NyaTermThemeMode.MONET_DARK -> stringResource(R.string.theme_dark)
    }

    NyaTermPageFrame(
        padding = padding,
        header = {
            NyaTermPageHeader(title = stringResource(R.string.settings_title))
        },
    ) { contentPadding ->
        Column(
            modifier = Modifier
                .fillMaxSize()
                .verticalScroll(rememberScrollState())
                .padding(
                    start = 16.dp,
                    top = contentPadding.calculateTopPadding() + 12.dp,
                    end = 16.dp,
                    bottom = contentPadding.calculateBottomPadding() + 12.dp,
                ),
            verticalArrangement = Arrangement.spacedBy(12.dp),
        ) {
            NyaTermCard(modifier = Modifier.fillMaxWidth()) {
                NyaTermChoicePreference(
                    title = stringResource(R.string.interface_style),
                    summary = stringResource(R.string.interface_style_summary),
                    items = uiStyleLabels,
                    selectedIndex = settings.uiStyle.ordinal,
                    icon = Icons.Rounded.DisplaySettings,
                    dismissLabel = stringResource(R.string.close),
                    onSelectedIndexChange = { index ->
                        UiStyle.entries.getOrNull(index)?.let(appearanceState::setUiStyle)
                    },
                )
                NyaTermListItem(
                    title = stringResource(R.string.theme),
                    summary = stringResource(R.string.theme_summary),
                    icon = Icons.Rounded.Palette,
                    trailingText = themeSummary,
                    onClick = onOpenTheme,
                )
            }

            NyaTermCard(modifier = Modifier.fillMaxWidth()) {
                NyaTermListItem(
                    title = stringResource(R.string.security_auth),
                    summary = stringResource(R.string.security_auth_summary),
                    icon = Icons.Rounded.Security,
                    onClick = onOpenSecurity,
                )
            }

            NyaTermCard(modifier = Modifier.fillMaxWidth()) {
                NyaTermChoicePreference(
                    title = stringResource(R.string.terminal_color_scheme),
                    summary = stringResource(R.string.terminal_color_scheme_summary),
                    items = terminalColorModeLabels,
                    selectedIndex = TerminalColorMode.entries.indexOf(terminalSettings.colorMode)
                        .coerceAtLeast(0),
                    icon = Icons.Rounded.Palette,
                    dismissLabel = stringResource(R.string.close),
                    onSelectedIndexChange = { index ->
                        TerminalColorMode.entries.getOrNull(index)?.let(terminalSettingsState::setColorMode)
                    },
                )
                NyaTermChoicePreference(
                    title = stringResource(R.string.terminal_font_size),
                    summary = stringResource(R.string.terminal_font_size_summary),
                    items = terminalTextSizes.map(Int::toString),
                    selectedIndex = terminalTextSizes.indexOf(terminalSettings.textSize).coerceAtLeast(0),
                    icon = Icons.Rounded.Terminal,
                    dismissLabel = stringResource(R.string.close),
                    onSelectedIndexChange = { index ->
                        terminalTextSizes.getOrNull(index)?.let(terminalSettingsState::setTextSize)
                    },
                )
                NyaTermChoicePreference(
                    title = stringResource(R.string.terminal_font_family),
                    summary = stringResource(R.string.terminal_font_family_summary),
                    items = terminalFontFamilyLabels,
                    selectedIndex = TerminalFontFamily.entries.indexOf(terminalSettings.fontFamily)
                        .coerceAtLeast(0),
                    icon = Icons.Rounded.Terminal,
                    dismissLabel = stringResource(R.string.close),
                    onSelectedIndexChange = { index ->
                        TerminalFontFamily.entries.getOrNull(index)
                            ?.let(terminalSettingsState::setFontFamily)
                    },
                )
                NyaTermChoicePreference(
                    title = stringResource(R.string.terminal_extra_keys),
                    summary = stringResource(R.string.terminal_extra_keys_summary),
                    items = listOf(
                        stringResource(R.string.on),
                        stringResource(R.string.off),
                    ),
                    selectedIndex = if (terminalSettings.showExtraKeys) 0 else 1,
                    icon = Icons.Rounded.Terminal,
                    dismissLabel = stringResource(R.string.close),
                    onSelectedIndexChange = { terminalSettingsState.setShowExtraKeys(it == 0) },
                )
                NyaTermChoicePreference(
                    title = stringResource(R.string.terminal_haptic_feedback),
                    summary = stringResource(R.string.terminal_haptic_feedback_summary),
                    items = listOf(
                        stringResource(R.string.on),
                        stringResource(R.string.off),
                    ),
                    selectedIndex = if (terminalSettings.hapticFeedback) 0 else 1,
                    icon = Icons.Rounded.Vibration,
                    dismissLabel = stringResource(R.string.close),
                    onSelectedIndexChange = { terminalSettingsState.setHapticFeedback(it == 0) },
                )
                NyaTermListItem(
                    title = stringResource(R.string.terminal_backend),
                    summary = stringResource(R.string.terminal_backend_summary),
                    icon = Icons.Rounded.Terminal,
                )
            }
        }
    }
}
