package com.nyakang.nyaterm.ui.terminal

import androidx.compose.material3.MaterialTheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.Immutable
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.luminance

enum class TerminalColorMode(
    val persistedValue: String,
    /** Proper-noun scheme name; null for modes that use localized labels. */
    val displayName: String? = null,
) {
    FOLLOW_APP("follow_app"),
    DARK("dark"),
    LIGHT("light"),
    CATPPUCCIN_MOCHA("catppuccin_mocha", "Catppuccin Mocha"),
    CATPPUCCIN_LATTE("catppuccin_latte", "Catppuccin Latte"),
    TOKYO_NIGHT("tokyo_night", "Tokyo Night"),
    DRACULA("dracula", "Dracula"),
    NORD("nord", "Nord"),
    GRUVBOX_DARK("gruvbox_dark", "Gruvbox Dark"),
    ONE_DARK("one_dark", "One Dark"),
    SOLARIZED_LIGHT("solarized_light", "Solarized Light");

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
    /**
     * ANSI colors 0–15. Null keeps the Termux built-in defaults so the original
     * dark/light palettes render exactly as before.
     */
    val ansi: List<Color>? = null,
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

private fun ansi(vararg colors: Long): List<Color> {
    require(colors.size == 16) { "ANSI palette needs 16 colors" }
    return colors.map { Color(it) }
}

private val CatppuccinMochaPalette = NyaTerminalPalette(
    background = Color(0xFF1E1E2E),
    foreground = Color(0xFFCDD6F4),
    cursor = Color(0xFFF5E0DC),
    isDark = true,
    ansi = ansi(
        0xFF45475A, 0xFFF38BA8, 0xFFA6E3A1, 0xFFF9E2AF,
        0xFF89B4FA, 0xFFF5C2E7, 0xFF94E2D5, 0xFFBAC2DE,
        0xFF585B70, 0xFFF38BA8, 0xFFA6E3A1, 0xFFF9E2AF,
        0xFF89B4FA, 0xFFF5C2E7, 0xFF94E2D5, 0xFFA6ADC8,
    ),
)

private val CatppuccinLattePalette = NyaTerminalPalette(
    background = Color(0xFFEFF1F5),
    foreground = Color(0xFF4C4F69),
    cursor = Color(0xFFDC8A78),
    isDark = false,
    ansi = ansi(
        0xFF5C5F77, 0xFFD20F39, 0xFF40A02B, 0xFFDF8E1D,
        0xFF1E66F5, 0xFFEA76CB, 0xFF179299, 0xFFACB0BE,
        0xFF6C6F85, 0xFFD20F39, 0xFF40A02B, 0xFFDF8E1D,
        0xFF1E66F5, 0xFFEA76CB, 0xFF179299, 0xFFBCC0CC,
    ),
)

private val TokyoNightPalette = NyaTerminalPalette(
    background = Color(0xFF1A1B26),
    foreground = Color(0xFFC0CAF5),
    cursor = Color(0xFFC0CAF5),
    isDark = true,
    ansi = ansi(
        0xFF15161E, 0xFFF7768E, 0xFF9ECE6A, 0xFFE0AF68,
        0xFF7AA2F7, 0xFFBB9AF7, 0xFF7DCFFF, 0xFFA9B1D6,
        0xFF414868, 0xFFF7768E, 0xFF9ECE6A, 0xFFE0AF68,
        0xFF7AA2F7, 0xFFBB9AF7, 0xFF7DCFFF, 0xFFC0CAF5,
    ),
)

private val DraculaPalette = NyaTerminalPalette(
    background = Color(0xFF282A36),
    foreground = Color(0xFFF8F8F2),
    cursor = Color(0xFFF8F8F2),
    isDark = true,
    ansi = ansi(
        0xFF21222C, 0xFFFF5555, 0xFF50FA7B, 0xFFF1FA8C,
        0xFFBD93F9, 0xFFFF79C6, 0xFF8BE9FD, 0xFFF8F8F2,
        0xFF6272A4, 0xFFFF6E6E, 0xFF69FF94, 0xFFFFFFA5,
        0xFFD6ACFF, 0xFFFF92DF, 0xFFA4FFFF, 0xFFFFFFFF,
    ),
)

private val NordPalette = NyaTerminalPalette(
    background = Color(0xFF2E3440),
    foreground = Color(0xFFD8DEE9),
    cursor = Color(0xFFD8DEE9),
    isDark = true,
    ansi = ansi(
        0xFF3B4252, 0xFFBF616A, 0xFFA3BE8C, 0xFFEBCB8B,
        0xFF81A1C1, 0xFFB48EAD, 0xFF88C0D0, 0xFFE5E9F0,
        0xFF4C566A, 0xFFBF616A, 0xFFA3BE8C, 0xFFEBCB8B,
        0xFF81A1C1, 0xFFB48EAD, 0xFF8FBCBB, 0xFFECEFF4,
    ),
)

private val GruvboxDarkPalette = NyaTerminalPalette(
    background = Color(0xFF282828),
    foreground = Color(0xFFEBDBB2),
    cursor = Color(0xFFEBDBB2),
    isDark = true,
    ansi = ansi(
        0xFF282828, 0xFFCC241D, 0xFF98971A, 0xFFD79921,
        0xFF458588, 0xFFB16286, 0xFF689D6A, 0xFFA89984,
        0xFF928374, 0xFFFB4934, 0xFFB8BB26, 0xFFFABD2F,
        0xFF83A598, 0xFFD3869B, 0xFF8EC07C, 0xFFEBDBB2,
    ),
)

private val OneDarkPalette = NyaTerminalPalette(
    background = Color(0xFF282C34),
    foreground = Color(0xFFABB2BF),
    cursor = Color(0xFF528BFF),
    isDark = true,
    ansi = ansi(
        0xFF282C34, 0xFFE06C75, 0xFF98C379, 0xFFE5C07B,
        0xFF61AFEF, 0xFFC678DD, 0xFF56B6C2, 0xFFABB2BF,
        0xFF5C6370, 0xFFE06C75, 0xFF98C379, 0xFFE5C07B,
        0xFF61AFEF, 0xFFC678DD, 0xFF56B6C2, 0xFFFFFFFF,
    ),
)

private val SolarizedLightPalette = NyaTerminalPalette(
    background = Color(0xFFFDF6E3),
    foreground = Color(0xFF657B83),
    cursor = Color(0xFF586E75),
    isDark = false,
    ansi = ansi(
        0xFF073642, 0xFFDC322F, 0xFF859900, 0xFFB58900,
        0xFF268BD2, 0xFFD33682, 0xFF2AA198, 0xFFEEE8D5,
        0xFF002B36, 0xFFCB4B16, 0xFF586E75, 0xFF657B83,
        0xFF839496, 0xFF6C71C4, 0xFF93A1A1, 0xFFFDF6E3,
    ),
)

@Composable
internal fun resolveTerminalPalette(mode: TerminalColorMode): NyaTerminalPalette {
    val appIsDark = MaterialTheme.colorScheme.background.luminance() < 0.5f
    return when (mode) {
        TerminalColorMode.FOLLOW_APP -> if (appIsDark) DarkTerminalPalette else LightTerminalPalette
        TerminalColorMode.DARK -> DarkTerminalPalette
        TerminalColorMode.LIGHT -> LightTerminalPalette
        TerminalColorMode.CATPPUCCIN_MOCHA -> CatppuccinMochaPalette
        TerminalColorMode.CATPPUCCIN_LATTE -> CatppuccinLattePalette
        TerminalColorMode.TOKYO_NIGHT -> TokyoNightPalette
        TerminalColorMode.DRACULA -> DraculaPalette
        TerminalColorMode.NORD -> NordPalette
        TerminalColorMode.GRUVBOX_DARK -> GruvboxDarkPalette
        TerminalColorMode.ONE_DARK -> OneDarkPalette
        TerminalColorMode.SOLARIZED_LIGHT -> SolarizedLightPalette
    }
}
