package com.nyakang.nyaterm.ui.terminal

import androidx.compose.ui.graphics.toArgb
import com.nyakang.nyaterm.core.terminal.TerminalSession
import com.termux.terminal.TerminalColors
import com.termux.terminal.TextStyle

internal fun applyTerminalColors(
    activeController: TerminalSession,
    terminalPalette: NyaTerminalPalette,
) {
    val foreground = terminalPalette.foreground.toArgb()
    val background = terminalPalette.background.toArgb()
    val cursor = terminalPalette.cursor.toArgb()
    val colors = activeController.emulator.mColors.mCurrentColors
    colors[TextStyle.COLOR_INDEX_FOREGROUND] = foreground
    colors[TextStyle.COLOR_INDEX_BACKGROUND] = background
    colors[TextStyle.COLOR_INDEX_CURSOR] = cursor
    val defaults = TerminalColors.COLOR_SCHEME.mDefaultColors
    // Snapshot must be taken before the first ANSI override below.
    val termuxAnsi = termuxDefaultAnsiColors
    for (index in 0 until 16) {
        val color = terminalPalette.ansi?.getOrNull(index)?.toArgb() ?: termuxAnsi[index]
        colors[index] = color
        defaults[index] = color
    }
    defaults[TextStyle.COLOR_INDEX_FOREGROUND] = foreground
    defaults[TextStyle.COLOR_INDEX_BACKGROUND] = background
    defaults[TextStyle.COLOR_INDEX_CURSOR] = cursor
}

private val termuxDefaultAnsiColors: IntArray by
    lazy(LazyThreadSafetyMode.NONE) {
        TerminalColors.COLOR_SCHEME.mDefaultColors.copyOfRange(0, 16)
    }
