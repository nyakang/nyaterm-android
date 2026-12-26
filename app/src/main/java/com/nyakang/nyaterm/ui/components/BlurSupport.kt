package com.nyakang.nyaterm.ui.components

import androidx.compose.foundation.layout.Box
import androidx.compose.runtime.Composable
import androidx.compose.runtime.key
import androidx.compose.runtime.staticCompositionLocalOf
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.RectangleShape
import top.yukonga.miuix.kmp.blur.BlendColorEntry
import top.yukonga.miuix.kmp.blur.BlurColors
import top.yukonga.miuix.kmp.blur.LayerBackdrop
import top.yukonga.miuix.kmp.blur.rememberLayerBackdrop
import top.yukonga.miuix.kmp.blur.textureBlur
import top.yukonga.miuix.kmp.material.isRuntimeShaderSupported
import top.yukonga.miuix.kmp.theme.MiuixTheme

val LocalNyaTermBlurEnabled = staticCompositionLocalOf { false }
internal val LocalGlassBackdrop = staticCompositionLocalOf<LayerBackdrop?> { null }

@Composable
fun rememberNyaTermBlurBackdrop(enableBlur: Boolean): LayerBackdrop? {
    // Miuix's blur pipeline uses RuntimeShader (Android 13+), including textureBlur.
    if (!enableBlur || !isRuntimeShaderSupported()) return null
    val surface = MiuixTheme.colorScheme.surface
    // The layer retains its initial clear color when the user changes theme.
    return key(surface) { rememberLayerBackdrop(backgroundColor = surface) }
}

@Composable
fun NyaTermBlurredBar(
    backdrop: LayerBackdrop?,
    modifier: Modifier = Modifier,
    blurActive: Boolean = true,
    content: @Composable () -> Unit,
) {
    Box(
        modifier = if (blurActive && backdrop != null) {
            modifier.textureBlur(
                backdrop = backdrop,
                shape = RectangleShape,
                blurRadius = 25f,
                colors = BlurColors(
                    blendColors = listOf(
                        BlendColorEntry(
                            color = MiuixTheme.colorScheme.surface.copy(alpha = 0.87f),
                        ),
                    ),
                ),
            )
        } else {
            modifier
        },
    ) {
        content()
    }
}
