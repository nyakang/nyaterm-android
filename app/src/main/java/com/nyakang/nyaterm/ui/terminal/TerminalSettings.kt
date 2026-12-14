package com.nyakang.nyaterm.ui.terminal

import android.content.Context
import android.content.SharedPreferences
import androidx.compose.runtime.Composable
import androidx.compose.runtime.Stable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.platform.LocalContext

data class TerminalSettings(
    val layout: String = DEFAULT_LAYOUT,
    val repeatDelay: Int = 400,
    val repeatRate: Int = 60,
    val commandOpacity: Int = 100,
    val textSize: Int = DEFAULT_TERMINAL_TEXT_SIZE,
    val showExtraKeys: Boolean = true,
    val colorMode: TerminalColorMode = TerminalColorMode.FOLLOW_APP,
    val fontFamily: TerminalFontFamily = TerminalFontFamily.NYATERM,
    val extraKeyHeight: TerminalExtraKeyHeight = TerminalExtraKeyHeight.STANDARD,
    val hapticFeedback: Boolean = true,
)

enum class TerminalFontFamily(
    val persistedValue: String,
) {
    NYATERM("nyaterm"),
    SYSTEM("system"),
    ;

    companion object {
        fun fromPersistedValue(value: String?): TerminalFontFamily =
            entries.firstOrNull { it.persistedValue == value } ?: NYATERM
    }
}

@Stable
class TerminalSettingsState internal constructor(
    private val preferences: SharedPreferences,
) {
    var value by mutableStateOf(
        TerminalSettings(
            layout = preferences.getString("key_layout", null) ?: DEFAULT_LAYOUT,
            repeatDelay = preferences.getInt("key_delay", 400).coerceIn(200, 800),
            repeatRate = preferences.getInt("key_rate", 60).coerceIn(30, 200),
            commandOpacity = preferences.getInt("command_opacity", 100).coerceIn(0, 100),
            textSize = preferences.getInt(KEY_TEXT_SIZE, DEFAULT_TERMINAL_TEXT_SIZE)
                .coerceIn(MIN_TERMINAL_TEXT_SIZE, MAX_TERMINAL_TEXT_SIZE),
            showExtraKeys = preferences.getBoolean(KEY_SHOW_EXTRA_KEYS, true),
            colorMode = TerminalColorMode.fromPersistedValue(
                preferences.getString(KEY_COLOR_MODE, TerminalColorMode.FOLLOW_APP.persistedValue),
            ),
            fontFamily = TerminalFontFamily.fromPersistedValue(
                preferences.getString(KEY_FONT_FAMILY, TerminalFontFamily.NYATERM.persistedValue),
            ),
            extraKeyHeight = TerminalExtraKeyHeight.resolve(
                preferences.getString("extra_key_height", null),
                preferences.getBoolean("compact_extra_keys", false),
            ),
            hapticFeedback = preferences.getBoolean(KEY_HAPTIC_FEEDBACK, true),
        ),
    )
        private set

    internal fun updateKeys(settings: TerminalSettings) {
        preferences.edit().putString("key_layout", settings.layout)
            .putInt("key_delay", settings.repeatDelay).putInt("key_rate", settings.repeatRate).apply()
        value = settings
    }

    fun setCommandOpacity(percent: Int) {
        require(percent in 0..100)
        preferences.edit().putInt("command_opacity", percent).apply()
        value = value.copy(commandOpacity = percent)
    }

    fun setTextSize(textSize: Int) {
        val normalized = textSize.coerceIn(MIN_TERMINAL_TEXT_SIZE, MAX_TERMINAL_TEXT_SIZE)
        if (normalized == value.textSize) return
        preferences.edit().putInt(KEY_TEXT_SIZE, normalized).apply()
        value = value.copy(textSize = normalized)
    }

    fun setShowExtraKeys(show: Boolean) {
        if (show == value.showExtraKeys) return
        preferences.edit().putBoolean(KEY_SHOW_EXTRA_KEYS, show).apply()
        value = value.copy(showExtraKeys = show)
    }

    fun setColorMode(mode: TerminalColorMode) {
        if (mode == value.colorMode) return
        preferences.edit().putString(KEY_COLOR_MODE, mode.persistedValue).apply()
        value = value.copy(colorMode = mode)
    }

    fun setFontFamily(fontFamily: TerminalFontFamily) {
        if (fontFamily == value.fontFamily) return
        preferences.edit().putString(KEY_FONT_FAMILY, fontFamily.persistedValue).apply()
        value = value.copy(fontFamily = fontFamily)
    }

    fun setExtraKeyHeight(height: TerminalExtraKeyHeight) {
        preferences.edit().putString("extra_key_height", height.persistedValue).apply()
        value = value.copy(extraKeyHeight = height)
    }

    fun setHapticFeedback(enabled: Boolean) {
        if (enabled == value.hapticFeedback) return
        preferences.edit().putBoolean(KEY_HAPTIC_FEEDBACK, enabled).apply()
        value = value.copy(hapticFeedback = enabled)
    }

    private companion object {
        const val KEY_HAPTIC_FEEDBACK = "haptic_feedback"
        const val KEY_TEXT_SIZE = "text_size"
        const val KEY_SHOW_EXTRA_KEYS = "show_extra_keys"
        const val KEY_COLOR_MODE = "color_mode"
        const val KEY_FONT_FAMILY = "font_family"
    }
}

@Composable
fun rememberTerminalSettingsState(): TerminalSettingsState {
    val context = LocalContext.current.applicationContext
    return remember(context) {
        TerminalSettingsState(
            context.getSharedPreferences("nyaterm_terminal", Context.MODE_PRIVATE),
        )
    }
}

internal const val DEFAULT_TERMINAL_TEXT_SIZE = 14
internal const val TERMINAL_TEXT_SIZE_STEP = 1
internal const val MIN_TERMINAL_TEXT_SIZE = 5
internal const val MAX_TERMINAL_TEXT_SIZE = 32
internal val TERMINAL_TEXT_SIZE_STEPS = (MIN_TERMINAL_TEXT_SIZE..MAX_TERMINAL_TEXT_SIZE step TERMINAL_TEXT_SIZE_STEP).toList()
