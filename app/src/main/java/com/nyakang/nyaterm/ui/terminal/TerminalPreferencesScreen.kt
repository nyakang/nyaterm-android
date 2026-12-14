package com.nyakang.nyaterm.ui.terminal

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.*
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.Font
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.nyakang.nyaterm.R
import com.nyakang.nyaterm.ui.components.NyaTermCard
import com.nyakang.nyaterm.ui.components.NyaTermChoicePreference
import com.nyakang.nyaterm.ui.components.NyaTermSwitchPreference
import com.nyakang.nyaterm.ui.components.NyaTermText
import com.nyakang.nyaterm.ui.components.NyaTermTextRole
import com.nyakang.nyaterm.ui.components.NyaTermTextTone
import com.nyakang.nyaterm.ui.components.SettingsPage

@Composable
internal fun TerminalPreferencesScreen(padding: PaddingValues, state: TerminalSettingsState, onBack: () -> Unit) {
    val settings = state.value
    val palette = resolveTerminalPalette(settings.colorMode)
    val font = if (settings.fontFamily == TerminalFontFamily.NYATERM) FontFamily(Font(R.font.jetbrains_mono_nerd_font_mono_regular)) else FontFamily.Monospace
    val colorLabels = TerminalColorMode.entries.map {
        when (it) {
            TerminalColorMode.FOLLOW_APP -> stringResource(R.string.terminal_color_follow_app)
            TerminalColorMode.DARK -> stringResource(R.string.terminal_color_dark)
            TerminalColorMode.LIGHT -> stringResource(R.string.terminal_color_light)
            else -> it.displayName ?: it.persistedValue
        }
    }
    SettingsPage(padding, stringResource(R.string.settings_terminal), onBack) {
        Column(Modifier.fillMaxWidth().clip(RoundedCornerShape(16.dp)).background(palette.background).padding(20.dp)) {
            NyaTermText("user@server:~ $", color = palette.ansi?.get(2) ?: palette.cursor, fontFamily = font, fontSize = settings.textSize.sp)
            NyaTermText("ls -la\nDocuments  projects  scripts", color = palette.foreground, fontFamily = font, fontSize = settings.textSize.sp)
        }
        NyaTermCard(Modifier.fillMaxWidth()) {
            NyaTermChoicePreference(stringResource(R.string.terminal_color_scheme), items = colorLabels,
                selectedIndex = settings.colorMode.ordinal, onSelectedIndexChange = { state.setColorMode(TerminalColorMode.entries[it]) },
                icon = Icons.Rounded.Palette, dismissLabel = stringResource(R.string.close))
            NyaTermChoicePreference(stringResource(R.string.terminal_font_family),
                items = listOf(stringResource(R.string.terminal_font_nyaterm), stringResource(R.string.terminal_font_system)),
                selectedIndex = settings.fontFamily.ordinal, onSelectedIndexChange = { state.setFontFamily(TerminalFontFamily.entries[it]) },
                icon = Icons.Rounded.FontDownload, dismissLabel = stringResource(R.string.close))
            NyaTermChoicePreference(stringResource(R.string.terminal_font_size), items = TERMINAL_TEXT_SIZE_STEPS.map(Int::toString),
                selectedIndex = TERMINAL_TEXT_SIZE_STEPS.indexOf(settings.textSize).coerceAtLeast(0),
                onSelectedIndexChange = { state.setTextSize(TERMINAL_TEXT_SIZE_STEPS[it]) },
                icon = Icons.Rounded.FormatSize, dismissLabel = stringResource(R.string.close))
        }
    }
}

@Composable
internal fun InputPreferencesScreen(padding: PaddingValues, state: TerminalSettingsState, onBack: () -> Unit) {
    val settings = state.value
    SettingsPage(padding, stringResource(R.string.settings_input), onBack) {
        NyaTermCard(Modifier.fillMaxWidth()) {
            NyaTermChoicePreference(stringResource(R.string.qc_opacity),
                items = (0..100 step 5).map { "$it%" }, selectedIndex = settings.commandOpacity / 5,
                onSelectedIndexChange = { state.setCommandOpacity(it * 5) },
                icon = Icons.Rounded.Palette, dismissLabel = stringResource(R.string.close))
            NyaTermSwitchPreference(stringResource(R.string.terminal_extra_keys), checked = settings.showExtraKeys,
                onCheckedChange = state::setShowExtraKeys, icon = Icons.Rounded.Keyboard)
            NyaTermChoicePreference(stringResource(R.string.terminal_key_height),
                items = listOf(stringResource(R.string.terminal_key_height_compact), stringResource(R.string.terminal_key_height_standard), stringResource(R.string.terminal_key_height_comfortable)),
                selectedIndex = settings.extraKeyHeight.ordinal, onSelectedIndexChange = { state.setExtraKeyHeight(TerminalExtraKeyHeight.entries[it]) },
                enabled = settings.showExtraKeys, icon = Icons.Rounded.Height, dismissLabel = stringResource(R.string.close))
            KeyLayoutEditor(state)
            NyaTermSwitchPreference(stringResource(R.string.terminal_haptic_feedback), checked = settings.hapticFeedback,
                onCheckedChange = state::setHapticFeedback, icon = Icons.Rounded.Vibration)
        }
        NyaTermText(stringResource(R.string.terminal_gesture_hint), Modifier.padding(horizontal = 4.dp),
            role = NyaTermTextRole.BODY_SMALL, tone = NyaTermTextTone.SECONDARY)
    }
}
