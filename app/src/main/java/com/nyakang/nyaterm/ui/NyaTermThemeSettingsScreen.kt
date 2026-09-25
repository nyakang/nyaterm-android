package com.nyakang.nyaterm.ui

import android.annotation.SuppressLint
import android.os.Build
import androidx.activity.compose.LocalActivity
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawing
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.windowInsetsPadding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.ArrowBack
import androidx.compose.material.icons.automirrored.rounded.MenuOpen
import androidx.compose.material.icons.rounded.AspectRatio
import androidx.compose.material.icons.rounded.BlurOn
import androidx.compose.material.icons.rounded.Brightness1
import androidx.compose.material.icons.rounded.CallToAction
import androidx.compose.material.icons.rounded.Colorize
import androidx.compose.material.icons.rounded.DesignServices
import androidx.compose.material.icons.rounded.Style
import androidx.compose.material.icons.rounded.Wallpaper
import androidx.compose.material.icons.rounded.WaterDrop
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
import androidx.compose.ui.input.nestedscroll.nestedScroll
import androidx.compose.ui.platform.LocalConfiguration
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.materialkolor.PaletteStyle
import com.materialkolor.dynamiccolor.ColorSpec
import com.nyakang.nyaterm.NyaTermApplication
import com.nyakang.nyaterm.R
import kotlin.math.roundToInt
import top.yukonga.miuix.kmp.basic.Card as MiuixCard
import top.yukonga.miuix.kmp.basic.Icon as MiuixIcon
import top.yukonga.miuix.kmp.basic.IconButton as MiuixIconButton
import top.yukonga.miuix.kmp.basic.MiuixScrollBehavior
import top.yukonga.miuix.kmp.basic.Scaffold as MiuixScaffold
import top.yukonga.miuix.kmp.basic.Slider as MiuixSlider
import top.yukonga.miuix.kmp.basic.SliderDefaults as MiuixSliderDefaults
import top.yukonga.miuix.kmp.basic.TabRow as MiuixTabRow
import top.yukonga.miuix.kmp.basic.Text as MiuixText
import top.yukonga.miuix.kmp.basic.TopAppBar as MiuixTopAppBar
import top.yukonga.miuix.kmp.preference.ArrowPreference
import top.yukonga.miuix.kmp.preference.OverlayDropdownPreference
import top.yukonga.miuix.kmp.preference.SwitchPreference
import top.yukonga.miuix.kmp.blur.layerBackdrop
import top.yukonga.miuix.kmp.theme.MiuixTheme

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

@Composable
private fun NyaTermThemeSettingsMiuix(
    appearanceState: AppearanceSettingsState,
    onBack: () -> Unit,
    onPredictiveBackChanged: (Boolean) -> Unit,
) {
    val scrollBehavior = MiuixScrollBehavior()
    val settings = appearanceState.value
    val paletteStyles = PaletteStyle.entries
    val colorSpecs = ColorSpec.SpecVersion.entries
    val blurBackdrop = rememberNyaTermBlurBackdrop(settings.enableBlur)
    val barColor = if (blurBackdrop != null) Color.Transparent else MiuixTheme.colorScheme.surface

    MiuixScaffold(
        topBar = {
            NyaTermBlurredBar(blurBackdrop) {
                MiuixTopAppBar(
                    title = stringResource(R.string.theme_settings_title),
                    color = barColor,
                    navigationIcon = {
                        MiuixIconButton(onClick = onBack) {
                            MiuixIcon(
                                imageVector = Icons.AutoMirrored.Rounded.ArrowBack,
                                contentDescription = stringResource(R.string.back),
                                tint = MiuixTheme.colorScheme.onBackground,
                            )
                        }
                    },
                    scrollBehavior = scrollBehavior,
                )
            }
        },
        popupHost = { },
    ) { innerPadding ->
        Box(
            modifier = Modifier
                .fillMaxSize()
                .then(if (blurBackdrop != null) Modifier.layerBackdrop(blurBackdrop) else Modifier),
        ) {
            LazyColumn(
                modifier = Modifier
                    .fillMaxHeight()
                    .nestedScroll(scrollBehavior.nestedScrollConnection)
                    .padding(horizontal = 12.dp),
                contentPadding = innerPadding,
            ) {
                item {
                Spacer(modifier = Modifier.height(32.dp))
                ThemePreviewCardMiuix(settings)
                Spacer(modifier = Modifier.height(72.dp))

                MiuixTabRow(
                    tabs = listOf(
                        stringResource(R.string.theme_system),
                        stringResource(R.string.theme_light),
                        stringResource(R.string.theme_dark),
                    ),
                    selectedTabIndex = settings.baseThemeIndex(),
                    onTabSelected = { index ->
                        appearanceState.setThemeMode(
                            when (index) {
                                1 -> NyaTermThemeMode.LIGHT
                                2 -> NyaTermThemeMode.DARK
                                else -> NyaTermThemeMode.SYSTEM
                            },
                        )
                    },
                )

                MiuixCard(
                    modifier = Modifier
                        .padding(top = 12.dp)
                        .fillMaxWidth(),
                ) {
                    SwitchPreference(
                        title = stringResource(R.string.theme_monet),
                        startAction = {
                            MiuixIcon(
                                imageVector = Icons.Rounded.Wallpaper,
                                contentDescription = null,
                                modifier = Modifier.padding(end = 6.dp),
                                tint = MiuixTheme.colorScheme.onBackground,
                            )
                        },
                        checked = settings.monetEnabled,
                        onCheckedChange = appearanceState::setMonetEnabled,
                    )

                    AnimatedVisibility(visible = settings.monetEnabled) {
                        Column {
                            OverlayDropdownPreference(
                                title = stringResource(R.string.theme_key_color),
                                items = themeKeyColorLabels(),
                                selectedIndex = nyaTermKeyColorOptions
                                    .indexOf(settings.keyColor)
                                    .coerceAtLeast(0),
                                startAction = {
                                    MiuixIcon(
                                        imageVector = Icons.Rounded.Colorize,
                                        contentDescription = null,
                                        modifier = Modifier.padding(end = 6.dp),
                                        tint = MiuixTheme.colorScheme.onBackground,
                                    )
                                },
                                onSelectedIndexChange = { index ->
                                    nyaTermKeyColorOptions.getOrNull(index)
                                        ?.let(appearanceState::setKeyColor)
                                },
                            )

                            AnimatedVisibility(visible = settings.keyColor != 0) {
                                Column {
                                    OverlayDropdownPreference(
                                        title = stringResource(R.string.theme_palette_style),
                                        items = paletteStyles.map { it.name },
                                        selectedIndex = paletteStyles
                                            .indexOf(settings.paletteStyle)
                                            .coerceAtLeast(0),
                                        startAction = {
                                            MiuixIcon(
                                                imageVector = Icons.Rounded.Style,
                                                contentDescription = null,
                                                modifier = Modifier.padding(end = 6.dp),
                                                tint = MiuixTheme.colorScheme.onBackground,
                                            )
                                        },
                                        onSelectedIndexChange = { index ->
                                            paletteStyles.getOrNull(index)
                                                ?.let(appearanceState::setPaletteStyle)
                                        },
                                    )
                                    OverlayDropdownPreference(
                                        title = stringResource(R.string.theme_color_spec),
                                        items = colorSpecs.map { it.name },
                                        selectedIndex = colorSpecs
                                            .indexOf(settings.colorSpec)
                                            .coerceAtLeast(0),
                                        startAction = {
                                            MiuixIcon(
                                                imageVector = Icons.Rounded.DesignServices,
                                                contentDescription = null,
                                                modifier = Modifier.padding(end = 6.dp),
                                                tint = MiuixTheme.colorScheme.onBackground,
                                            )
                                        },
                                        onSelectedIndexChange = { index ->
                                            colorSpecs.getOrNull(index)
                                                ?.let(appearanceState::setColorSpec)
                                        },
                                    )
                                }
                            }
                        }
                    }
                }

                MiuixCard(
                    modifier = Modifier
                        .padding(top = 12.dp)
                        .fillMaxWidth(),
                ) {
                    if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
                        SwitchPreference(
                            title = stringResource(R.string.theme_blur),
                            summary = stringResource(R.string.theme_blur_summary),
                            startAction = {
                                MiuixIcon(
                                    imageVector = Icons.Rounded.BlurOn,
                                    contentDescription = null,
                                    modifier = Modifier.padding(end = 6.dp),
                                    tint = MiuixTheme.colorScheme.onBackground,
                                )
                            },
                            checked = settings.enableBlur,
                            onCheckedChange = appearanceState::setEnableBlur,
                        )
                    }
                    SwitchPreference(
                        title = stringResource(R.string.theme_floating_bottom_bar),
                        summary = stringResource(R.string.theme_floating_bottom_bar_summary),
                        startAction = {
                            MiuixIcon(
                                imageVector = Icons.Rounded.CallToAction,
                                contentDescription = null,
                                modifier = Modifier.padding(end = 6.dp),
                                tint = MiuixTheme.colorScheme.onBackground,
                            )
                        },
                        checked = settings.enableFloatingBottomBar,
                        onCheckedChange = appearanceState::setEnableFloatingBottomBar,
                    )
                    AnimatedVisibility(
                        visible = settings.enableFloatingBottomBar &&
                            Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU,
                    ) {
                        SwitchPreference(
                            title = stringResource(R.string.theme_liquid_glass),
                            summary = stringResource(R.string.theme_liquid_glass_summary),
                            startAction = {
                                MiuixIcon(
                                    imageVector = Icons.Rounded.WaterDrop,
                                    contentDescription = null,
                                    modifier = Modifier.padding(end = 6.dp),
                                    tint = MiuixTheme.colorScheme.onBackground,
                                )
                            },
                            checked = settings.enableFloatingBottomBarBlur,
                            onCheckedChange = appearanceState::setEnableFloatingBottomBarBlur,
                        )
                    }
                }

                if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.UPSIDE_DOWN_CAKE) {
                    MiuixCard(
                        modifier = Modifier
                            .padding(top = 12.dp)
                            .fillMaxWidth(),
                    ) {
                        SwitchPreference(
                            title = stringResource(R.string.theme_predictive_back),
                            summary = stringResource(R.string.theme_predictive_back_summary),
                            startAction = {
                                MiuixIcon(
                                    imageVector = Icons.AutoMirrored.Rounded.MenuOpen,
                                    contentDescription = null,
                                    modifier = Modifier.padding(end = 6.dp),
                                    tint = MiuixTheme.colorScheme.onBackground,
                                )
                            },
                            checked = settings.enablePredictiveBack,
                            onCheckedChange = onPredictiveBackChanged,
                        )
                    }
                }

                MiuixCard(
                    modifier = Modifier
                        .padding(top = 12.dp)
                        .fillMaxWidth(),
                ) {
                    var sliderValue by remember(settings.pageScale) {
                        mutableFloatStateOf(settings.pageScale)
                    }
                    ArrowPreference(
                        title = stringResource(R.string.theme_page_scale),
                        summary = stringResource(R.string.theme_page_scale_summary),
                        startAction = {
                            MiuixIcon(
                                imageVector = Icons.Rounded.AspectRatio,
                                contentDescription = null,
                                modifier = Modifier.padding(end = 6.dp),
                                tint = MiuixTheme.colorScheme.onBackground,
                            )
                        },
                        endActions = {
                            MiuixText(
                                text = "${(sliderValue * 100).roundToInt()}%",
                                color = MiuixTheme.colorScheme.onSurfaceVariantActions,
                            )
                        },
                        onClick = { },
                        bottomAction = {
                            MiuixSlider(
                                value = sliderValue,
                                onValueChange = { sliderValue = it },
                                onValueChangeFinished = {
                                    appearanceState.setPageScale(sliderValue)
                                },
                                valueRange = 0.8f..1.1f,
                                showKeyPoints = true,
                                keyPoints = listOf(0.8f, 0.9f, 1f, 1.1f),
                                magnetThreshold = 0.01f,
                                hapticEffect = MiuixSliderDefaults.SliderHapticEffect.Step,
                            )
                        },
                    )
                }

                Spacer(modifier = Modifier.height(16.dp))
            }
        }
        }
    }
}

@SuppressLint("ConfigurationScreenWidthHeight")
@Composable
private fun ThemePreviewCardMiuix(settings: AppearanceSettings) {
    val configuration = LocalConfiguration.current
    val screenRatio =
        configuration.screenWidthDp.toFloat() / configuration.screenHeightDp.toFloat()
    val colors = MiuixTheme.colorScheme
    val isDark = when (settings.themeMode) {
        NyaTermThemeMode.LIGHT, NyaTermThemeMode.MONET_LIGHT -> false
        NyaTermThemeMode.DARK,
        NyaTermThemeMode.MONET_DARK,
        NyaTermThemeMode.AMOLED -> true
        else -> isSystemInDarkTheme()
    }

    val bgColor = colors.surface
    val textColor = colors.onBackground
    val accentCardColor = when {
        settings.monetEnabled -> colors.primaryContainer
        isDark -> Color(0xFF1A3825)
        else -> Color(0xFFDFFAE4)
    }
    val cardColor = colors.surfaceVariant
    val navBarColor = colors.surface
    val iconColor = colors.primary
    val selectedColor = colors.onSurfaceContainer
    val unselectedColor = colors.onSurfaceContainer.copy(alpha = 0.5f)

    Box(
        modifier = Modifier
            .fillMaxWidth()
            .padding(top = 12.dp),
        contentAlignment = Alignment.TopCenter,
    ) {
        Box(
            modifier = Modifier
                .fillMaxWidth(0.4f)
                .aspectRatio(screenRatio)
                .clip(RoundedCornerShape(20.dp))
                .background(bgColor)
                .border(1.dp, colors.outline, RoundedCornerShape(20.dp)),
        ) {
            Column {
                Row(
                    modifier = Modifier
                        .height(48.dp)
                        .fillMaxWidth()
                        .padding(start = 12.dp, top = 24.dp),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    MiuixText(
                        text = stringResource(R.string.app_name),
                        fontSize = 12.sp,
                        color = textColor,
                    )
                }

                Box(
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(45.dp)
                        .padding(horizontal = 8.dp)
                        .clip(RoundedCornerShape(6.dp))
                        .background(accentCardColor),
                )

                BoxWithConstraints(modifier = Modifier.weight(1f)) {
                    val smallCount = when {
                        maxHeight >= 96.dp -> 2
                        maxHeight >= 72.dp -> 1
                        else -> 0
                    }
                    Column(
                        modifier = Modifier
                            .fillMaxSize()
                            .padding(horizontal = 8.dp, vertical = 6.dp),
                        verticalArrangement = Arrangement.spacedBy(6.dp),
                    ) {
                        Box(
                            modifier = Modifier
                                .fillMaxWidth()
                                .weight(1f)
                                .clip(RoundedCornerShape(6.dp))
                                .background(cardColor),
                        )
                        repeat(smallCount) {
                            Box(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .height(12.dp)
                                    .clip(RoundedCornerShape(6.dp))
                                    .background(cardColor),
                            )
                        }
                    }
                }
            }

            if (settings.enableFloatingBottomBar) {
                Row(
                    modifier = Modifier
                        .align(Alignment.BottomCenter)
                        .padding(bottom = 8.dp)
                        .height(28.dp)
                        .clip(RoundedCornerShape(14.dp))
                        .background(navBarColor)
                        .border(
                            0.5.dp,
                            textColor.copy(alpha = 0.1f),
                            RoundedCornerShape(14.dp),
                        )
                        .padding(horizontal = 12.dp),
                    horizontalArrangement = Arrangement.spacedBy(10.dp),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    repeat(4) {
                        Box(
                            modifier = Modifier
                                .size(13.dp)
                                .clip(RoundedCornerShape(2.dp))
                                .background(if (it == 0) iconColor else textColor),
                        )
                    }
                }
            } else {
                Column(
                    modifier = Modifier
                        .align(Alignment.BottomCenter)
                        .fillMaxWidth(),
                ) {
                    Box(
                        modifier = Modifier
                            .fillMaxWidth()
                            .height(0.5.dp)
                            .background(textColor.copy(alpha = 0.1f)),
                    )
                    Row(
                        modifier = Modifier
                            .height(36.dp)
                            .fillMaxWidth()
                            .background(navBarColor)
                            .padding(top = 2.dp, bottom = 8.dp),
                        horizontalArrangement = Arrangement.SpaceEvenly,
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        repeat(4) {
                            Box(
                                modifier = Modifier
                                    .size(15.dp)
                                    .clip(RoundedCornerShape(3.dp))
                                    .background(
                                        if (it == 0) selectedColor else unselectedColor,
                                    ),
                            )
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun NyaTermThemeSettingsMaterial(
    appearanceState: AppearanceSettingsState,
    onBack: () -> Unit,
    onPredictiveBackChanged: (Boolean) -> Unit,
) {
    val settings = appearanceState.value
    val modeIndex = settings.baseThemeIndex()

    Column(
        modifier = Modifier
            .fillMaxSize()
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

@Composable
private fun themeKeyColorLabels() = listOf(
    stringResource(R.string.theme_color_default),
    stringResource(R.string.theme_color_red),
    stringResource(R.string.theme_color_pink),
    stringResource(R.string.theme_color_purple),
    stringResource(R.string.theme_color_deep_purple),
    stringResource(R.string.theme_color_indigo),
    stringResource(R.string.theme_color_blue),
    stringResource(R.string.theme_color_cyan),
    stringResource(R.string.theme_color_teal),
    stringResource(R.string.theme_color_green),
    stringResource(R.string.theme_color_yellow),
    stringResource(R.string.theme_color_amber),
    stringResource(R.string.theme_color_orange),
    stringResource(R.string.theme_color_brown),
    stringResource(R.string.theme_color_blue_grey),
    stringResource(R.string.theme_color_sakura),
)

private fun AppearanceSettings.baseThemeIndex(): Int = when (themeMode) {
    NyaTermThemeMode.LIGHT, NyaTermThemeMode.MONET_LIGHT -> 1
    NyaTermThemeMode.DARK, NyaTermThemeMode.MONET_DARK, NyaTermThemeMode.AMOLED -> 2
    else -> 0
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
