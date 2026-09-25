package com.nyakang.nyaterm.ui

import android.app.Activity
import android.content.Context
import android.content.SharedPreferences
import android.view.WindowInsetsController
import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.material3.ColorScheme
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.dynamicDarkColorScheme
import androidx.compose.material3.dynamicLightColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.Stable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.staticCompositionLocalOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import com.materialkolor.PaletteStyle
import com.materialkolor.dynamiccolor.ColorSpec
import com.materialkolor.rememberDynamicColorScheme
import top.yukonga.miuix.kmp.theme.ColorSchemeMode
import top.yukonga.miuix.kmp.theme.MiuixTheme
import top.yukonga.miuix.kmp.theme.ThemeColorSpec
import top.yukonga.miuix.kmp.theme.ThemeController
import top.yukonga.miuix.kmp.theme.ThemePaletteStyle

enum class UiStyle(val persistedValue: String) {
    MIUIX("miuix"),
    MATERIAL("material");

    companion object {
        fun fromPersistedValue(value: String?): UiStyle =
            entries.firstOrNull { it.persistedValue == value } ?: MIUIX
    }
}

val LocalUiStyle = staticCompositionLocalOf { UiStyle.MIUIX }

enum class NyaTermThemeMode(val persistedValue: Int) {
    SYSTEM(0),
    LIGHT(1),
    DARK(2),
    MONET_SYSTEM(3),
    MONET_LIGHT(4),
    MONET_DARK(5),
    AMOLED(6);

    val isSystem: Boolean get() = this == SYSTEM || this == MONET_SYSTEM
    val isDark: Boolean get() = this == DARK || this == MONET_DARK || this == AMOLED
    val isMonet: Boolean get() = persistedValue in 3..5
    val isAmoled: Boolean get() = this == AMOLED
    val baseMode: NyaTermThemeMode
        get() = when (this) {
            MONET_SYSTEM -> SYSTEM
            MONET_LIGHT -> LIGHT
            MONET_DARK -> DARK
            else -> this
        }

    companion object {
        fun fromPersistedValue(value: Int): NyaTermThemeMode =
            entries.firstOrNull { it.persistedValue == value } ?: SYSTEM
    }
}

val nyaTermKeyColorOptions = listOf(
    0,
    0xFFF44336.toInt(),
    0xFFE91E63.toInt(),
    0xFF9C27B0.toInt(),
    0xFF673AB7.toInt(),
    0xFF3F51B5.toInt(),
    0xFF2196F3.toInt(),
    0xFF00BCD4.toInt(),
    0xFF009688.toInt(),
    0xFF4FAF50.toInt(),
    0xFFFFEB3B.toInt(),
    0xFFFFC107.toInt(),
    0xFFFF9800.toInt(),
    0xFF795548.toInt(),
    0xFF607D8F.toInt(),
    0xFFFF9CA8.toInt(),
)

data class AppearanceSettings(
    val uiStyle: UiStyle = UiStyle.MIUIX,
    val themeMode: NyaTermThemeMode = NyaTermThemeMode.SYSTEM,
    val monetEnabled: Boolean = false,
    val keyColor: Int = 0,
    val paletteStyle: PaletteStyle = PaletteStyle.TonalSpot,
    val colorSpec: ColorSpec.SpecVersion = ColorSpec.SpecVersion.SPEC_2025,
    val enableBlur: Boolean = false,
    val enablePredictiveBack: Boolean = false,
    val enableFloatingBottomBar: Boolean = false,
    val enableFloatingBottomBarBlur: Boolean = false,
    val pageScale: Float = 1f,
)

@Stable
class AppearanceSettingsState internal constructor(
    private val preferences: SharedPreferences,
) {
    private val persistedThemeMode = NyaTermThemeMode.fromPersistedValue(
        preferences.getInt(KEY_THEME_MODE, NyaTermThemeMode.SYSTEM.persistedValue),
    )

    var value by mutableStateOf(
        AppearanceSettings(
            uiStyle = UiStyle.fromPersistedValue(
                preferences.getString(KEY_UI_STYLE, UiStyle.MIUIX.persistedValue),
            ),
            themeMode = persistedThemeMode.baseMode,
            monetEnabled = preferences.getBoolean(KEY_MONET_ENABLED, persistedThemeMode.isMonet),
            keyColor = preferences.getInt(KEY_KEY_COLOR, 0),
            paletteStyle = preferences.getString(KEY_PALETTE_STYLE, PaletteStyle.TonalSpot.name)
                ?.let { runCatching { PaletteStyle.valueOf(it) }.getOrNull() }
                ?: PaletteStyle.TonalSpot,
            colorSpec = preferences.getString(KEY_COLOR_SPEC, ColorSpec.SpecVersion.SPEC_2025.name)
                ?.let { runCatching { ColorSpec.SpecVersion.valueOf(it) }.getOrNull() }
                ?: ColorSpec.SpecVersion.SPEC_2025,
            enableBlur = preferences.getBoolean(KEY_ENABLE_BLUR, false),
            enablePredictiveBack = preferences.getBoolean(KEY_ENABLE_PREDICTIVE_BACK, false),
            enableFloatingBottomBar = preferences.getBoolean(KEY_FLOATING_BOTTOM_BAR, false),
            enableFloatingBottomBarBlur = preferences.getBoolean(KEY_FLOATING_BOTTOM_BAR_BLUR, false),
            pageScale = preferences.getFloat(KEY_PAGE_SCALE, 1f).coerceIn(0.8f, 1.1f),
        ),
    )
        private set

    fun setUiStyle(style: UiStyle) {
        if (style == value.uiStyle) return
        val nextThemeMode = if (
            style == UiStyle.MIUIX &&
            value.themeMode == NyaTermThemeMode.AMOLED
        ) {
            NyaTermThemeMode.DARK
        } else {
            value.themeMode
        }
        preferences.edit()
            .putString(KEY_UI_STYLE, style.persistedValue)
            .putInt(KEY_THEME_MODE, nextThemeMode.persistedValue)
            .apply()
        value = value.copy(
            uiStyle = style,
            themeMode = nextThemeMode,
        )
    }

    fun setThemeMode(mode: NyaTermThemeMode) {
        val baseMode = mode.baseMode
        val disableMonet = baseMode == NyaTermThemeMode.AMOLED
        if (baseMode == value.themeMode && (!disableMonet || !value.monetEnabled)) return
        preferences.edit()
            .putInt(KEY_THEME_MODE, baseMode.persistedValue)
            .apply {
                if (disableMonet) putBoolean(KEY_MONET_ENABLED, false)
            }
            .apply()
        value = value.copy(
            themeMode = baseMode,
            monetEnabled = if (disableMonet) false else value.monetEnabled,
        )
    }

    fun setMonetEnabled(enabled: Boolean) {
        val nextMode = if (enabled && value.themeMode == NyaTermThemeMode.AMOLED) {
            NyaTermThemeMode.DARK
        } else {
            value.themeMode
        }
        if (enabled == value.monetEnabled && nextMode == value.themeMode) return
        preferences.edit()
            .putBoolean(KEY_MONET_ENABLED, enabled)
            .putInt(KEY_THEME_MODE, nextMode.persistedValue)
            .apply()
        value = value.copy(themeMode = nextMode, monetEnabled = enabled)
    }

    fun setKeyColor(color: Int) {
        if (color == value.keyColor) return
        preferences.edit().putInt(KEY_KEY_COLOR, color).apply()
        value = value.copy(keyColor = color)
    }

    fun setPaletteStyle(style: PaletteStyle) {
        if (style == value.paletteStyle) return
        preferences.edit().putString(KEY_PALETTE_STYLE, style.name).apply()
        value = value.copy(paletteStyle = style)
    }

    fun setColorSpec(spec: ColorSpec.SpecVersion) {
        if (spec == value.colorSpec) return
        preferences.edit().putString(KEY_COLOR_SPEC, spec.name).apply()
        value = value.copy(colorSpec = spec)
    }

    fun setEnableBlur(enabled: Boolean) {
        if (enabled == value.enableBlur) return
        preferences.edit().putBoolean(KEY_ENABLE_BLUR, enabled).apply()
        value = value.copy(enableBlur = enabled)
    }

    fun setEnablePredictiveBack(enabled: Boolean) {
        if (enabled == value.enablePredictiveBack) return
        preferences.edit().putBoolean(KEY_ENABLE_PREDICTIVE_BACK, enabled).apply()
        value = value.copy(enablePredictiveBack = enabled)
    }


    fun setEnableFloatingBottomBar(enabled: Boolean) {
        if (enabled == value.enableFloatingBottomBar) return
        preferences.edit().putBoolean(KEY_FLOATING_BOTTOM_BAR, enabled).apply()
        value = value.copy(enableFloatingBottomBar = enabled)
    }

    fun setEnableFloatingBottomBarBlur(enabled: Boolean) {
        if (enabled == value.enableFloatingBottomBarBlur) return
        preferences.edit().putBoolean(KEY_FLOATING_BOTTOM_BAR_BLUR, enabled).apply()
        value = value.copy(enableFloatingBottomBarBlur = enabled)
    }

    fun setPageScale(scale: Float) {
        val normalized = scale.coerceIn(0.8f, 1.1f)
        if (normalized == value.pageScale) return
        preferences.edit().putFloat(KEY_PAGE_SCALE, normalized).apply()
        value = value.copy(pageScale = normalized)
    }

    private companion object {
        const val KEY_UI_STYLE = "ui_style"
        const val KEY_THEME_MODE = "theme_mode"
        const val KEY_MONET_ENABLED = "miuix_monet"
        const val KEY_KEY_COLOR = "key_color"
        const val KEY_PALETTE_STYLE = "color_style"
        const val KEY_COLOR_SPEC = "color_spec"
        const val KEY_ENABLE_BLUR = "enable_blur"
        const val KEY_ENABLE_PREDICTIVE_BACK = "enable_predictive_back"
        const val KEY_FLOATING_BOTTOM_BAR = "enable_floating_bottom_bar"
        const val KEY_FLOATING_BOTTOM_BAR_BLUR = "enable_floating_bottom_bar_blur"
        const val KEY_PAGE_SCALE = "page_scale"
    }
}

@Composable
fun rememberAppearanceSettingsState(): AppearanceSettingsState {
    val context = LocalContext.current.applicationContext
    return remember(context) {
        AppearanceSettingsState(
            context.getSharedPreferences("nyaterm_appearance", Context.MODE_PRIVATE),
        )
    }
}

private val PaletteStyle.supportsSpec2025: Boolean
    get() = this == PaletteStyle.TonalSpot ||
        this == PaletteStyle.Neutral ||
        this == PaletteStyle.Vibrant ||
        this == PaletteStyle.Expressive

private fun ColorSpec.SpecVersion.effectiveFor(style: PaletteStyle): ColorSpec.SpecVersion =
    if (this == ColorSpec.SpecVersion.SPEC_2025 && !style.supportsSpec2025) {
        ColorSpec.SpecVersion.SPEC_2021
    } else {
        this
    }

private fun ColorScheme.withAmoledBackground(enabled: Boolean): ColorScheme =
    if (!enabled) {
        this
    } else {
        copy(
            background = Color.Black,
            surface = Color.Black,
            surfaceDim = Color.Black,
            surfaceContainerLowest = Color.Black,
            surfaceContainerLow = Color.Black,
            surfaceContainer = Color.Black,
            surfaceContainerHigh = Color.Black,
            surfaceContainerHighest = Color.Black,
        )
    }

@Composable
private fun rememberNyaTermMaterialColorScheme(
    settings: AppearanceSettings,
    dark: Boolean,
    seedOverride: Color? = null,
    amoled: Boolean = settings.themeMode.isAmoled,
): ColorScheme {
    val context = LocalContext.current
    val seed = seedOverride ?: when {
        settings.monetEnabled && settings.keyColor != 0 -> Color(settings.keyColor)
        settings.monetEnabled ->
            if (dark) dynamicDarkColorScheme(context).primary else dynamicLightColorScheme(context).primary
        else -> Color(0xFF2196F3)
    }

    return rememberDynamicColorScheme(
        seedColor = seed,
        isDark = dark,
        isAmoled = amoled,
        style = settings.paletteStyle,
        specVersion = settings.colorSpec.effectiveFor(settings.paletteStyle),
    ).withAmoledBackground(amoled)
}

@Composable
private fun SyncSystemBars(dark: Boolean) {
    val context = LocalContext.current
    LaunchedEffect(context, dark) {
        val window = (context as? Activity)?.window ?: return@LaunchedEffect
        val controller = window.insetsController ?: return@LaunchedEffect
        val mask = WindowInsetsController.APPEARANCE_LIGHT_STATUS_BARS or
            WindowInsetsController.APPEARANCE_LIGHT_NAVIGATION_BARS
        controller.setSystemBarsAppearance(if (dark) 0 else mask, mask)
    }
}

@Composable
fun NyaTermTheme(
    settings: AppearanceSettings,
    content: @Composable () -> Unit,
) {
    val context = LocalContext.current
    val systemDark = isSystemInDarkTheme()
    val dark = settings.themeMode.isDark || (settings.themeMode.isSystem && systemDark)

    CompositionLocalProvider(LocalUiStyle provides settings.uiStyle) {
        if (settings.uiStyle == UiStyle.MIUIX) {
            val miuixPaletteStyle = runCatching {
                ThemePaletteStyle.valueOf(settings.paletteStyle.name)
            }.getOrDefault(ThemePaletteStyle.TonalSpot)
            val effectiveSpec = settings.colorSpec.effectiveFor(settings.paletteStyle)
            val miuixColorSpec = if (effectiveSpec == ColorSpec.SpecVersion.SPEC_2025) {
                ThemeColorSpec.Spec2025
            } else {
                ThemeColorSpec.Spec2021
            }
            val resolvedKeyColor = when {
                settings.monetEnabled && settings.keyColor != 0 -> Color(settings.keyColor)
                settings.monetEnabled ->
                    if (dark) dynamicDarkColorScheme(context).primary
                    else dynamicLightColorScheme(context).primary
                else -> null
            }
            val miuixMode = when {
                settings.monetEnabled -> when (settings.themeMode) {
                    NyaTermThemeMode.SYSTEM -> ColorSchemeMode.MonetSystem
                    NyaTermThemeMode.LIGHT -> ColorSchemeMode.MonetLight
                    NyaTermThemeMode.DARK,
                    NyaTermThemeMode.AMOLED,
                    NyaTermThemeMode.MONET_SYSTEM,
                    NyaTermThemeMode.MONET_LIGHT,
                    NyaTermThemeMode.MONET_DARK,
                    -> ColorSchemeMode.MonetDark
                }

                else -> when (settings.themeMode) {
                    NyaTermThemeMode.SYSTEM -> ColorSchemeMode.System
                    NyaTermThemeMode.LIGHT -> ColorSchemeMode.Light
                    NyaTermThemeMode.DARK -> ColorSchemeMode.Dark
                    NyaTermThemeMode.AMOLED,
                    NyaTermThemeMode.MONET_DARK,
                    -> ColorSchemeMode.Dark
                    NyaTermThemeMode.MONET_SYSTEM -> ColorSchemeMode.System
                    NyaTermThemeMode.MONET_LIGHT -> ColorSchemeMode.Light
                }
            }

            MiuixTheme(
                controller = ThemeController(
                    colorSchemeMode = miuixMode,
                    keyColor = resolvedKeyColor,
                    isDark = dark,
                    paletteStyle = miuixPaletteStyle,
                    colorSpec = miuixColorSpec,
                ),
            ) {
                // NyaTerm intentionally uses a small number of Material components even in Miuix mode
                // (terminal fields, custom search/FAB, etc.). Seed their palette from Miuix's resolved
                // primary color so both component families always share one accent color.
                val generatedMaterialScheme = rememberNyaTermMaterialColorScheme(
                    settings = settings,
                    dark = dark,
                    seedOverride = MiuixTheme.colorScheme.primary,
                    amoled = false,
                )
                val miuixColors = MiuixTheme.colorScheme
                val materialScheme = generatedMaterialScheme.copy(
                    primary = miuixColors.primary,
                    onPrimary = miuixColors.onPrimary,
                    primaryContainer = miuixColors.primaryContainer,
                    onPrimaryContainer = miuixColors.onPrimaryContainer,
                    inversePrimary = miuixColors.primaryVariant,
                    secondary = miuixColors.secondary,
                    onSecondary = miuixColors.onSecondary,
                    secondaryContainer = miuixColors.secondaryContainer,
                    onSecondaryContainer = miuixColors.onSecondaryContainer,
                    tertiary = miuixColors.tertiaryContainerVariant,
                    onTertiary = miuixColors.tertiaryContainer,
                    tertiaryContainer = miuixColors.tertiaryContainer,
                    onTertiaryContainer = miuixColors.onTertiaryContainer,
                    background = miuixColors.background,
                    onBackground = miuixColors.onBackground,
                    surface = miuixColors.surface,
                    onSurface = miuixColors.onSurface,
                    surfaceVariant = miuixColors.surfaceVariant,
                    onSurfaceVariant = miuixColors.onSurfaceVariantSummary,
                    surfaceTint = miuixColors.primary,
                    inverseSurface = miuixColors.disabledOnSurface,
                    inverseOnSurface = miuixColors.surfaceContainer,
                    error = miuixColors.error,
                    onError = miuixColors.onError,
                    errorContainer = miuixColors.errorContainer,
                    onErrorContainer = miuixColors.onErrorContainer,
                    outline = miuixColors.outline,
                    outlineVariant = miuixColors.dividerLine,
                    scrim = miuixColors.windowDimming,
                    surfaceBright = miuixColors.surface,
                    surfaceDim = miuixColors.surface,
                    surfaceContainer = miuixColors.surfaceContainer,
                    surfaceContainerHigh = miuixColors.surfaceContainerHigh,
                    surfaceContainerHighest = miuixColors.surfaceContainerHighest,
                    surfaceContainerLow = miuixColors.surfaceContainer,
                    surfaceContainerLowest = miuixColors.surfaceContainer,
                )
                MaterialTheme(colorScheme = materialScheme) {
                    SyncSystemBars(dark)
                    content()
                }
            }
        } else {
            val materialScheme = rememberNyaTermMaterialColorScheme(
                settings = settings,
                dark = dark,
            )
            MaterialTheme(colorScheme = materialScheme) {
                SyncSystemBars(dark)
                content()
            }
        }
    }
}
