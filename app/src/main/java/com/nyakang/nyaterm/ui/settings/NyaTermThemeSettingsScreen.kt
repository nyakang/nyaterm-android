package com.nyakang.nyaterm.ui.settings

import android.os.Build
import androidx.activity.compose.LocalActivity
import androidx.compose.foundation.layout.*
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.MenuOpen
import androidx.compose.material.icons.rounded.*
import androidx.compose.material3.Slider
import androidx.compose.runtime.*
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalWindowInfo
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import com.nyakang.nyaterm.NyaTermApplication
import com.nyakang.nyaterm.R
import com.nyakang.nyaterm.ui.components.NavigationMode
import com.nyakang.nyaterm.ui.components.NyaTermCard
import com.nyakang.nyaterm.ui.components.NyaTermChoicePreference
import com.nyakang.nyaterm.ui.components.NyaTermListItem
import com.nyakang.nyaterm.ui.components.NyaTermSwitchPreference
import com.nyakang.nyaterm.ui.components.SettingsPage
import com.nyakang.nyaterm.ui.components.SettingsSectionLabel
import com.nyakang.nyaterm.ui.components.navigationMode
import com.nyakang.nyaterm.ui.theme.AppearanceSettings
import com.nyakang.nyaterm.ui.theme.AppearanceSettingsState
import com.nyakang.nyaterm.ui.theme.LocalUiStyle
import com.nyakang.nyaterm.ui.theme.NyaTermThemeMode
import com.nyakang.nyaterm.ui.theme.PaletteStyle
import com.nyakang.nyaterm.ui.theme.ThemePreviewCardMaterial
import com.nyakang.nyaterm.ui.theme.ThemePreviewCardMiuix
import com.nyakang.nyaterm.ui.theme.UiStyle
import com.nyakang.nyaterm.ui.theme.nyaTermKeyColorOptions
import com.nyakang.nyaterm.ui.theme.supportedColorSpecs
import com.nyakang.nyaterm.ui.theme.themeKeyColorLabels
import kotlin.math.roundToInt

@Composable
fun NyaTermThemeSettingsScreen(appearanceState: AppearanceSettingsState, onBack: () -> Unit) {
    val context = LocalContext.current
    val activity = LocalActivity.current
    val settings = appearanceState.value
    val close = stringResource(R.string.close)
    SettingsPage(WindowInsets.systemBars.asPaddingValues(), stringResource(R.string.settings_appearance), onBack) {
        NyaTermCard(Modifier.fillMaxWidth()) { InterfaceStylePreference(appearanceState) }
        val rail = navigationMode(LocalWindowInfo.current.containerDpSize.width) != NavigationMode.Bottom
        if (LocalUiStyle.current == UiStyle.MIUIX) {
            ThemePreviewCardMiuix(settings, rail)
        } else {
            ThemePreviewCardMaterial(settings, rail)
        }
        SettingsSectionLabel(stringResource(R.string.theme))
        NyaTermCard(Modifier.fillMaxWidth()) {
            NyaTermChoicePreference(stringResource(R.string.theme),
                items = listOf(stringResource(R.string.theme_system), stringResource(R.string.theme_light), stringResource(R.string.theme_dark)),
                selectedIndex = settings.baseThemeIndex(),
                onSelectedIndexChange = { appearanceState.setThemeMode(when (it) { 1 -> NyaTermThemeMode.LIGHT; 2 -> NyaTermThemeMode.DARK; else -> NyaTermThemeMode.SYSTEM }) },
                icon = Icons.Rounded.Palette, dismissLabel = close)
            if (settings.baseThemeIndex() == 2) {
                NyaTermSwitchPreference(stringResource(R.string.theme_amoled), checked = settings.themeMode == NyaTermThemeMode.AMOLED,
                    onCheckedChange = { appearanceState.setThemeMode(if (it) NyaTermThemeMode.AMOLED else NyaTermThemeMode.DARK) }, icon = Icons.Rounded.Brightness1)
            }
        }
        SettingsSectionLabel(stringResource(R.string.settings_colors))
        NyaTermCard(Modifier.fillMaxWidth()) {
            NyaTermSwitchPreference(stringResource(R.string.theme_monet), checked = settings.monetEnabled,
                onCheckedChange = appearanceState::setMonetEnabled, icon = Icons.Rounded.Wallpaper)
            if (settings.monetEnabled) {
                NyaTermChoicePreference(stringResource(R.string.theme_key_color), items = themeKeyColorLabels(),
                    selectedIndex = nyaTermKeyColorOptions.indexOf(settings.keyColor).coerceAtLeast(0),
                    onSelectedIndexChange = { appearanceState.setKeyColor(nyaTermKeyColorOptions[it]) }, icon = Icons.Rounded.Colorize, dismissLabel = close)
                if (settings.keyColor != 0) {
                    NyaTermChoicePreference(stringResource(R.string.theme_palette_style), items = PaletteStyle.entries.map { it.name },
                        selectedIndex = settings.paletteStyle.ordinal, onSelectedIndexChange = { appearanceState.setPaletteStyle(PaletteStyle.entries[it]) }, icon = Icons.Rounded.Style, dismissLabel = close)
                    NyaTermChoicePreference(stringResource(R.string.theme_color_spec), items = supportedColorSpecs.map { it.name },
                        selectedIndex = supportedColorSpecs.indexOf(settings.colorSpec).coerceAtLeast(0),
                        onSelectedIndexChange = { appearanceState.setColorSpec(supportedColorSpecs[it]) }, icon = Icons.Rounded.DesignServices, dismissLabel = close)
                }
            }
        }
        SettingsSectionLabel(stringResource(R.string.settings_interface_motion))
        NyaTermCard(Modifier.fillMaxWidth()) {
            if (LocalUiStyle.current == UiStyle.MIUIX && Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
                NyaTermSwitchPreference(stringResource(R.string.theme_blur), checked = settings.enableBlur,
                    onCheckedChange = appearanceState::setEnableBlur, icon = Icons.Rounded.BlurOn)
            }
            NyaTermSwitchPreference(stringResource(R.string.theme_floating_bottom_bar), checked = settings.enableFloatingBottomBar,
                onCheckedChange = appearanceState::setEnableFloatingBottomBar, icon = Icons.Rounded.CallToAction)
            if (LocalUiStyle.current == UiStyle.MIUIX && settings.enableFloatingBottomBar && Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
                NyaTermSwitchPreference(stringResource(R.string.theme_liquid_glass), checked = settings.enableFloatingBottomBarBlur,
                    onCheckedChange = appearanceState::setEnableFloatingBottomBarBlur, icon = Icons.Rounded.WaterDrop)
            }
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.UPSIDE_DOWN_CAKE) {
                NyaTermSwitchPreference(stringResource(R.string.theme_predictive_back), checked = settings.enablePredictiveBack,
                    onCheckedChange = {
                        appearanceState.setEnablePredictiveBack(it)
                        NyaTermApplication.setEnableOnBackInvokedCallback(context.applicationInfo, it)
                        activity?.recreate()
                    }, icon = Icons.AutoMirrored.Rounded.MenuOpen)
            }
            var scale by remember(settings.pageScale) { mutableFloatStateOf(settings.pageScale) }
            NyaTermListItem(stringResource(R.string.theme_page_scale), icon = Icons.Rounded.AspectRatio,
                trailingText = "${(scale * 100).roundToInt()}%")
            if (LocalUiStyle.current == UiStyle.MIUIX) {
                top.yukonga.miuix.kmp.basic.Slider(value = scale, onValueChange = { scale = it },
                    onValueChangeFinished = { appearanceState.setPageScale(scale) }, valueRange = 0.8f..1.1f,
                    showKeyPoints = true, keyPoints = listOf(0.8f, 0.9f, 1f, 1.1f), magnetThreshold = 0.01f,
                    modifier = Modifier.fillMaxWidth().padding(horizontal = 20.dp).padding(bottom = 12.dp))
            } else {
                Slider(value = scale, onValueChange = { scale = it }, onValueChangeFinished = { appearanceState.setPageScale(scale) },
                    valueRange = 0.8f..1.1f, steps = 2, modifier = Modifier.fillMaxWidth().padding(horizontal = 20.dp))
            }
        }
    }
}

internal fun AppearanceSettings.baseThemeIndex(): Int = when (themeMode) {
    NyaTermThemeMode.LIGHT, NyaTermThemeMode.MONET_LIGHT -> 1
    NyaTermThemeMode.DARK, NyaTermThemeMode.MONET_DARK, NyaTermThemeMode.AMOLED -> 2
    else -> 0
}
