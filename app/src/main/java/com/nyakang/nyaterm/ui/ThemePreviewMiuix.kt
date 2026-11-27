package com.nyakang.nyaterm.ui

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalConfiguration
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.nyakang.nyaterm.R
import top.yukonga.miuix.kmp.basic.Text as MiuixText
import top.yukonga.miuix.kmp.theme.MiuixTheme

@Composable
internal fun ThemePreviewCardMiuix(settings: AppearanceSettings) {
    val configuration = LocalConfiguration.current
    val screenRatio = configuration.screenWidthDp.toFloat() / configuration.screenHeightDp.toFloat()
    val colors = MiuixTheme.colorScheme
    val isDark =
        when (settings.themeMode) {
            NyaTermThemeMode.LIGHT,
            NyaTermThemeMode.MONET_LIGHT -> false
            NyaTermThemeMode.DARK,
            NyaTermThemeMode.MONET_DARK,
            NyaTermThemeMode.AMOLED -> true
            else -> isSystemInDarkTheme()
        }

    val bgColor = colors.surface
    val textColor = colors.onBackground
    val accentCardColor =
        when {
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
        modifier = Modifier.fillMaxWidth().padding(top = 12.dp),
        contentAlignment = Alignment.TopCenter,
    ) {
        Box(
            modifier =
                Modifier.fillMaxWidth(0.4f)
                    .aspectRatio(screenRatio)
                    .clip(RoundedCornerShape(20.dp))
                    .background(bgColor)
                    .border(1.dp, colors.outline, RoundedCornerShape(20.dp))
        ) {
            Column {
                Row(
                    modifier =
                        Modifier.height(48.dp).fillMaxWidth().padding(start = 12.dp, top = 24.dp),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    MiuixText(
                        text = stringResource(R.string.app_name),
                        fontSize = 12.sp,
                        color = textColor,
                    )
                }

                Box(
                    modifier =
                        Modifier.fillMaxWidth()
                            .height(45.dp)
                            .padding(horizontal = 8.dp)
                            .clip(RoundedCornerShape(6.dp))
                            .background(accentCardColor)
                )

                BoxWithConstraints(modifier = Modifier.weight(1f)) {
                    val smallCount =
                        when {
                            maxHeight >= 96.dp -> 2
                            maxHeight >= 72.dp -> 1
                            else -> 0
                        }
                    Column(
                        modifier =
                            Modifier.fillMaxSize().padding(horizontal = 8.dp, vertical = 6.dp),
                        verticalArrangement = Arrangement.spacedBy(6.dp),
                    ) {
                        Box(
                            modifier =
                                Modifier.fillMaxWidth()
                                    .weight(1f)
                                    .clip(RoundedCornerShape(6.dp))
                                    .background(cardColor)
                        )
                        repeat(smallCount) {
                            Box(
                                modifier =
                                    Modifier.fillMaxWidth()
                                        .height(12.dp)
                                        .clip(RoundedCornerShape(6.dp))
                                        .background(cardColor)
                            )
                        }
                    }
                }
            }

            if (settings.enableFloatingBottomBar) {
                Row(
                    modifier =
                        Modifier.align(Alignment.BottomCenter)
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
                            modifier =
                                Modifier.size(13.dp)
                                    .clip(RoundedCornerShape(2.dp))
                                    .background(if (it == 0) iconColor else textColor)
                        )
                    }
                }
            } else {
                Column(modifier = Modifier.align(Alignment.BottomCenter).fillMaxWidth()) {
                    Box(
                        modifier =
                            Modifier.fillMaxWidth()
                                .height(0.5.dp)
                                .background(textColor.copy(alpha = 0.1f))
                    )
                    Row(
                        modifier =
                            Modifier.height(36.dp)
                                .fillMaxWidth()
                                .background(navBarColor)
                                .padding(top = 2.dp, bottom = 8.dp),
                        horizontalArrangement = Arrangement.SpaceEvenly,
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        repeat(4) {
                            Box(
                                modifier =
                                    Modifier.size(15.dp)
                                        .clip(RoundedCornerShape(3.dp))
                                        .background(if (it == 0) selectedColor else unselectedColor)
                            )
                        }
                    }
                }
            }
        }
    }
}
