package com.nyakang.nyaterm.ui

import androidx.activity.compose.LocalActivity
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.setValue
import androidx.compose.ui.platform.LocalContext
import com.nyakang.nyaterm.NyaTermApplication

@Composable
fun NyaTermThemeSettingsScreen(
    appearanceState: AppearanceSettingsState,
    onBack: () -> Unit,
) {
    val context = LocalContext.current
    val activity = LocalActivity.current
    val onPredictiveBackChanged: (Boolean) -> Unit = { enabled ->
        appearanceState.setEnablePredictiveBack(enabled)
        NyaTermApplication.setEnableOnBackInvokedCallback(context.applicationInfo, enabled)
        activity?.recreate()
    }

    if (LocalUiStyle.current == UiStyle.MIUIX) {
        NyaTermThemeSettingsMiuix(
            appearanceState = appearanceState,
            onBack = onBack,
            onPredictiveBackChanged = onPredictiveBackChanged,
        )
    } else {
        NyaTermThemeSettingsMaterial(
            appearanceState = appearanceState,
            onBack = onBack,
            onPredictiveBackChanged = onPredictiveBackChanged,
        )
    }
}

internal fun AppearanceSettings.baseThemeIndex(): Int = when (themeMode) {
    NyaTermThemeMode.LIGHT, NyaTermThemeMode.MONET_LIGHT -> 1
    NyaTermThemeMode.DARK, NyaTermThemeMode.MONET_DARK, NyaTermThemeMode.AMOLED -> 2
    else -> 0
}
