package com.nyakang.nyaterm.ui

import android.annotation.SuppressLint
import android.os.Build
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawing
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.windowInsetsPadding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.ArrowBack
import androidx.compose.material.icons.automirrored.rounded.MenuOpen
import androidx.compose.material.icons.rounded.AspectRatio
import androidx.compose.material.icons.rounded.Brightness1
import androidx.compose.material.icons.rounded.CallToAction
import androidx.compose.material.icons.rounded.Wallpaper
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Slider as MaterialSlider
import androidx.compose.material3.Switch as MaterialSwitch
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.LocalConfiguration
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.nyakang.nyaterm.R
import kotlin.math.roundToInt

@Composable
internal fun NyaTermThemeSettingsMaterial(
    appearanceState: AppearanceSettingsState,
    onBack: () -> Unit,
    onPredictiveBackChanged: (Boolean) -> Unit,
) {
    val settings = appearanceState.value
    val modeIndex = settings.baseThemeIndex()

    Column(
        modifier = Modifier
            .fillMaxSize()
            .background(MaterialTheme.colorScheme.background)
            .windowInsetsPadding(WindowInsets.safeDrawing)
            .verticalScroll(rememberScrollState())
            .padding(horizontal = 20.dp)
            .padding(bottom = 28.dp),
    ) {
        Box(
            modifier = Modifier
                .size(56.dp)
                .clip(RoundedCornerShape(28.dp))
                .clickable(onClick = onBack),
            contentAlignment = Alignment.Center,
        ) {
            NyaTermIcon(
                imageVector = Icons.AutoMirrored.Rounded.ArrowBack,
                contentDescription = stringResource(R.string.back),
                modifier = Modifier.size(30.dp),
            )
        }
        Spacer(modifier = Modifier.height(16.dp))
        NyaTermText(
            text = stringResource(R.string.theme_settings_title),
            role = NyaTermTextRole.TITLE,
            fontSize = 36.sp,
            lineHeight = 42.sp,
        )

        Spacer(modifier = Modifier.height(30.dp))
        ThemePreviewCardMaterial(settings)

        Spacer(modifier = Modifier.height(42.dp))
        ThemeModeSelectorMaterial(modeIndex) { index ->
            appearanceState.setThemeMode(
                when (index) {
                    1 -> NyaTermThemeMode.LIGHT
                    2 -> NyaTermThemeMode.DARK
                    else -> NyaTermThemeMode.SYSTEM
                },
            )
        }

        Spacer(modifier = Modifier.height(18.dp))
        ThemeSwitchCardMaterial(
            title = stringResource(R.string.theme_monet),
            summary = stringResource(R.string.theme_monet_summary),
            icon = Icons.Rounded.Wallpaper,
            checked = settings.monetEnabled,
            onCheckedChange = appearanceState::setMonetEnabled,
        )

        if (modeIndex == 2) {
            Spacer(modifier = Modifier.height(18.dp))
            ThemeSwitchCardMaterial(
                title = stringResource(R.string.theme_amoled),
                summary = stringResource(R.string.theme_amoled_summary),
                icon = Icons.Rounded.Brightness1,
                checked = settings.themeMode == NyaTermThemeMode.AMOLED,
                onCheckedChange = { enabled ->
                    appearanceState.setThemeMode(
                        if (enabled) NyaTermThemeMode.AMOLED else NyaTermThemeMode.DARK,
                    )
                },
            )
        }

        Spacer(modifier = Modifier.height(18.dp))
        NyaTermCard(modifier = Modifier.fillMaxWidth()) {
            ThemeSwitchItemMaterial(
                title = stringResource(R.string.theme_floating_bottom_bar),
                summary = stringResource(R.string.theme_floating_bottom_bar_summary),
                icon = Icons.Rounded.CallToAction,
                checked = settings.enableFloatingBottomBar,
                onCheckedChange = appearanceState::setEnableFloatingBottomBar,
            )
            ThemeScaleItemMaterial(
                value = settings.pageScale,
                onValueChangeFinished = appearanceState::setPageScale,
            )
        }

        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.UPSIDE_DOWN_CAKE) {
            Spacer(modifier = Modifier.height(18.dp))
            ThemeSwitchCardMaterial(
                title = stringResource(R.string.theme_predictive_back),
                summary = stringResource(R.string.theme_predictive_back_summary),
                icon = Icons.AutoMirrored.Rounded.MenuOpen,
                checked = settings.enablePredictiveBack,
                onCheckedChange = onPredictiveBackChanged,
            )
        }
    }
}

@SuppressLint("ConfigurationScreenWidthHeight")
@Composable
private fun ThemePreviewCardMaterial(settings: AppearanceSettings) {
    val configuration = LocalConfiguration.current
    val ratio =
        configuration.screenWidthDp.toFloat() / configuration.screenHeightDp.toFloat()
    val colors = MaterialTheme.colorScheme

    Box(
        modifier = Modifier.fillMaxWidth(),
        contentAlignment = Alignment.TopCenter,
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth(0.4f)
                .aspectRatio(ratio)
                .clip(RoundedCornerShape(20.dp))
                .background(colors.surfaceContainer)
                .border(1.dp, colors.outlineVariant, RoundedCornerShape(20.dp)),
        ) {
            Row(
                modifier = Modifier
                    .height(48.dp)
                    .fillMaxWidth()
                    .padding(start = 12.dp, top = 16.dp, bottom = 8.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                NyaTermText(
                    text = stringResource(R.string.app_name),
                    role = NyaTermTextRole.BODY_SMALL,
                )
            }
            Box(
                modifier = Modifier
                    .padding(horizontal = 6.dp)
                    .fillMaxWidth()
                    .height(40.dp)
                    .clip(RoundedCornerShape(8.dp))
                    .background(colors.secondaryContainer),
            )
            Box(
                modifier = Modifier
                    .padding(horizontal = 6.dp, vertical = 6.dp)
                    .fillMaxWidth()
                    .weight(1f)
                    .clip(RoundedCornerShape(8.dp))
                    .background(colors.surfaceBright),
            )
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .height(40.dp)
                    .background(colors.surfaceContainer)
                    .padding(horizontal = 8.dp),
                horizontalArrangement = Arrangement.SpaceEvenly,
                verticalAlignment = Alignment.CenterVertically,
            ) {
                repeat(4) {
                    Box(
                        modifier = Modifier
                            .size(15.dp)
                            .clip(RoundedCornerShape(3.dp))
                            .background(
                                if (it == 0) colors.primary
                                else colors.onSurface.copy(alpha = 0.45f),
                            ),
                    )
                }
            }
        }
    }
}

@Composable
private fun ThemeModeSelectorMaterial(
    selectedIndex: Int,
    onSelected: (Int) -> Unit,
) {
    val labels = listOf(
        stringResource(R.string.theme_system),
        stringResource(R.string.theme_light),
        stringResource(R.string.theme_dark),
    )
    Row(
        modifier = Modifier.fillMaxWidth(),
        horizontalArrangement = Arrangement.spacedBy(10.dp),
    ) {
        labels.forEachIndexed { index, label ->
            val selected = selectedIndex == index
            Box(
                modifier = Modifier
                    .weight(1f)
                    .height(56.dp)
                    .clip(RoundedCornerShape(18.dp))
                    .background(
                        if (selected) MaterialTheme.colorScheme.surfaceContainerHigh
                        else Color.Transparent,
                    )
                    .border(
                        width = if (selected) 0.dp else 1.dp,
                        color = if (selected) Color.Transparent else MaterialTheme.colorScheme.outline,
                        shape = RoundedCornerShape(18.dp),
                    )
                    .clickable { onSelected(index) },
                contentAlignment = Alignment.Center,
            ) {
                NyaTermText(
                    text = label,
                    tone = if (selected) NyaTermTextTone.PRIMARY else NyaTermTextTone.SECONDARY,
                )
            }
        }
    }
}

@Composable
private fun ThemeSwitchCardMaterial(
    title: String,
    summary: String,
    icon: ImageVector,
    checked: Boolean,
    onCheckedChange: (Boolean) -> Unit,
) {
    NyaTermCard(modifier = Modifier.fillMaxWidth()) {
        ThemeSwitchItemMaterial(title, summary, icon, checked, onCheckedChange)
    }
}

@Composable
private fun ThemeSwitchItemMaterial(
    title: String,
    summary: String,
    icon: ImageVector,
    checked: Boolean,
    onCheckedChange: (Boolean) -> Unit,
) {
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .padding(horizontal = 18.dp, vertical = 18.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(14.dp),
    ) {
        NyaTermIcon(
            imageVector = icon,
            contentDescription = null,
            modifier = Modifier.size(28.dp),
        )
        Column(modifier = Modifier.weight(1f)) {
            NyaTermText(text = title, role = NyaTermTextRole.TITLE)
            NyaTermText(
                text = summary,
                role = NyaTermTextRole.BODY_SMALL,
                tone = NyaTermTextTone.SECONDARY,
            )
        }
        MaterialSwitch(
            checked = checked,
            onCheckedChange = onCheckedChange,
        )
    }
}

@Composable
private fun ThemeScaleItemMaterial(
    value: Float,
    onValueChangeFinished: (Float) -> Unit,
) {
    var sliderValue by remember(value) { mutableFloatStateOf(value) }
    Column(
        modifier = Modifier
            .fillMaxWidth()
            .padding(horizontal = 18.dp, vertical = 18.dp),
    ) {
        Row(
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(14.dp),
        ) {
            NyaTermIcon(
                imageVector = Icons.Rounded.AspectRatio,
                contentDescription = null,
                modifier = Modifier.size(28.dp),
            )
            Column(modifier = Modifier.weight(1f)) {
                NyaTermText(
                    text = stringResource(R.string.theme_page_scale),
                    role = NyaTermTextRole.TITLE,
                )
                NyaTermText(
                    text = stringResource(R.string.theme_page_scale_summary),
                    role = NyaTermTextRole.BODY_SMALL,
                    tone = NyaTermTextTone.SECONDARY,
                )
            }
            NyaTermText(
                text = "${(sliderValue * 100).roundToInt()}%",
                tone = NyaTermTextTone.SECONDARY,
            )
        }
        MaterialSlider(
            value = sliderValue,
            onValueChange = { sliderValue = it },
            onValueChangeFinished = { onValueChangeFinished(sliderValue) },
            valueRange = 0.8f..1.1f,
            steps = 2,
            modifier = Modifier
                .fillMaxWidth()
                .padding(top = 8.dp),
        )
    }
}
