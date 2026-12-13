package com.nyakang.nyaterm.ui.theme

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.nyakang.nyaterm.R
import top.yukonga.miuix.kmp.basic.Text as MiuixText
import top.yukonga.miuix.kmp.theme.MiuixTheme

@Composable
internal fun ThemePreviewCardMiuix(settings: AppearanceSettings) {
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
    val cardColor = colors.surfaceContainer
    val navBarColor = colors.surfaceContainer.copy(alpha = if (settings.enableBlur) 0.86f else 1f)
    val iconColor = colors.primary
    val unselectedColor = colors.onSurfaceContainer.copy(alpha = 0.5f)

    Box(
        modifier = Modifier.fillMaxWidth(),
        contentAlignment = Alignment.TopCenter,
    ) {
        Box(
            modifier =
                Modifier.width(100.dp)
                    .height(180.dp)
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

            Row(
                modifier = Modifier.align(Alignment.BottomCenter)
                    .padding(bottom = 8.dp)
                    .height(30.dp)
                    .clip(RoundedCornerShape(15.dp))
                    .background(navBarColor)
                    .border(0.5.dp, textColor.copy(alpha = 0.1f), RoundedCornerShape(15.dp))
                    .padding(horizontal = 6.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                repeat(5) { index ->
                    Box(
                        Modifier.size(24.dp).clip(RoundedCornerShape(12.dp))
                            .background(if (index == 0) colors.primaryContainer else Color.Transparent),
                        contentAlignment = Alignment.Center,
                    ) {
                        Box(Modifier.size(12.dp).clip(RoundedCornerShape(3.dp))
                            .background(if (index == 0) iconColor else unselectedColor))
                    }
                }
            }
        }
    }
}
