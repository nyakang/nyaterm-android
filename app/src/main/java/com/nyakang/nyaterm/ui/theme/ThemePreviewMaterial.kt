package com.nyakang.nyaterm.ui.theme

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import com.nyakang.nyaterm.R
import com.nyakang.nyaterm.ui.components.NyaTermText
import com.nyakang.nyaterm.ui.components.NyaTermTextRole

@Composable
internal fun ThemePreviewCardMaterial(settings: AppearanceSettings, rail: Boolean) {
    val colors = MaterialTheme.colorScheme

    Box(
        modifier = Modifier.fillMaxWidth(),
        contentAlignment = Alignment.TopCenter,
    ) {
        Box(
            modifier = Modifier
                .width(if (rail) 240.dp else 112.dp)
                .height(if (rail) 140.dp else 180.dp)
                .clip(RoundedCornerShape(20.dp))
                .background(colors.surfaceContainer)
                .border(1.dp, colors.outlineVariant, RoundedCornerShape(20.dp)),
        ) {
            Column(Modifier.padding(start = if (rail) 32.dp else 0.dp, bottom = if (rail) 0.dp else 36.dp)) {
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
            }
            PreviewNavigation(settings, rail, colors.surfaceContainerHigh, colors.primary, colors.onSurfaceVariant)
        }
    }
}

@Composable
internal fun BoxScope.PreviewNavigation(
    settings: AppearanceSettings,
    rail: Boolean,
    background: Color,
    selected: Color,
    inactive: Color,
) {
    val floating = settings.enableFloatingBottomBar
    val rounded = rail || floating || settings.uiStyle == UiStyle.MIUIX
    val bar = Modifier.align(if (rail) Alignment.CenterStart else Alignment.BottomCenter)
        .padding(if (rounded) 6.dp else 0.dp)
        .then(if (rail) Modifier.width(24.dp).fillMaxHeight() else Modifier.height(26.dp).fillMaxWidth())
        .clip(RoundedCornerShape(if (rounded) 14.dp else 0.dp))
        .background(background)
        .padding(if (floating && !rail) 3.dp else 0.dp)
    if (rail) {
        Column(bar, horizontalAlignment = Alignment.CenterHorizontally) {
            repeat(5) { PreviewIcon(Modifier.weight(1f), it, selected, inactive) }
        }
    } else {
        Row(bar, verticalAlignment = Alignment.CenterVertically) {
            repeat(5) { PreviewIcon(Modifier.weight(1f), it, selected, inactive) }
        }
    }
}

@Composable
private fun PreviewIcon(modifier: Modifier, index: Int, selected: Color, inactive: Color) {
    Box(modifier, contentAlignment = Alignment.Center) {
        Box(
            Modifier.size(18.dp)
                .background(if (index == 0) selected.copy(alpha = 0.16f) else Color.Transparent, RoundedCornerShape(50)),
            contentAlignment = Alignment.Center,
        ) {
            Box(Modifier.size(10.dp).background(if (index == 0) selected else inactive, RoundedCornerShape(3.dp)))
        }
    }
}
