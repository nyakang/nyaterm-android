package com.nyakang.nyaterm.ui

import androidx.compose.material3.MaterialTheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.Immutable
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.luminance

enum class TerminalColorMode(val persistedValue: String) {
    FOLLOW_APP("follow_app"),
    DARK("dark"),
    LIGHT("light");

    companion object {
        fun fromPersistedValue(value: String?): TerminalColorMode =
            entries.firstOrNull { it.persistedValue == value } ?: FOLLOW_APP
    }
}

@Immutable
internal data class NyaTerminalPalette(
    val background: Color,
    val foreground: Color,
    val cursor: Color,
    val isDark: Boolean,
)

internal val DarkTerminalPalette = NyaTerminalPalette(
    background = Color.Black,
    foreground = Color(0xFFF2F2F2),
    cursor = Color(0xFFF2F2F2),
    isDark = true,
)

internal val LightTerminalPalette = NyaTerminalPalette(
    background = Color(0xFFFAFAFA),
    foreground = Color(0xFF202124),
    cursor = Color(0xFF202124),
    isDark = false,
)

@Composable
internal fun resolveTerminalPalette(mode: TerminalColorMode): NyaTerminalPalette {
    val appIsDark = MaterialTheme.colorScheme.background.luminance() < 0.5f
    val useDark = when (mode) {
        TerminalColorMode.FOLLOW_APP -> appIsDark
        TerminalColorMode.DARK -> true
        TerminalColorMode.LIGHT -> false
    }

    return if (useDark) DarkTerminalPalette else LightTerminalPalette
}
