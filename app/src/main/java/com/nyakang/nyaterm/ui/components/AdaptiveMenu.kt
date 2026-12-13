package com.nyakang.nyaterm.ui.components

import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxScope
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.MaterialTheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.key
import androidx.compose.runtime.mutableStateListOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.runtime.staticCompositionLocalOf
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import com.nyakang.nyaterm.ui.theme.LocalUiStyle
import com.nyakang.nyaterm.ui.theme.UiStyle
import top.yukonga.miuix.kmp.glass.GlassPopupDefaults
import top.yukonga.miuix.kmp.glass.GlassPopupSizing
import top.yukonga.miuix.kmp.glass.GlassTransformPopup
import top.yukonga.miuix.kmp.glass.glassPopupAnchor
import top.yukonga.miuix.kmp.glass.glassPopupAnchorContent
import top.yukonga.miuix.kmp.glass.rememberGlassPopupAnchor

// DropdownMenu handles edge placement, scrolling, focus and enter/exit animations.
@Composable
internal fun NyaTermDropdownMenu(
    expanded: Boolean,
    onDismissRequest: () -> Unit,
    modifier: Modifier = Modifier,
    content: @Composable ColumnScope.() -> Unit,
) {
    val miuix = LocalUiStyle.current == UiStyle.MIUIX
    val fill = if (miuix) GlassPopupDefaults.containerColor() else MaterialTheme.colorScheme.surfaceContainer
    DropdownMenu(
        expanded = expanded,
        onDismissRequest = onDismissRequest,
        modifier = modifier,
        shape = if (miuix) RoundedCornerShape(22.dp) else MaterialTheme.shapes.medium,
        containerColor = fill.copy(alpha = 1f),
        content = content,
    )
}

private typealias MenuLayer = @Composable BoxScope.() -> Unit
private val LocalMenuLayers = staticCompositionLocalOf<MutableList<MenuLayer>?> { null }

// Draw above the pager and outside the recorded backdrop, including during the closing animation.
@Composable
internal fun MenuHost(content: @Composable () -> Unit) {
    val layers = remember { mutableStateListOf<MenuLayer>() }
    Box(Modifier.fillMaxSize()) {
        CompositionLocalProvider(LocalMenuLayers provides layers, content = content)
        layers.forEach { layer -> key(layer) { layer() } }
    }
}

@Composable
internal fun AnchoredMenu(
    radius: Dp,
    icon: @Composable (Modifier) -> Unit,
    button: @Composable (Modifier, () -> Unit, @Composable () -> Unit) -> Unit,
    content: @Composable ColumnScope.(dismiss: () -> Unit) -> Unit,
) {
    var expanded by remember { mutableStateOf(false) }
    val dismiss = { expanded = false }
    val layers = LocalMenuLayers.current
    if (layers == null || LocalUiStyle.current != UiStyle.MIUIX) {
        Box {
            button(Modifier, { expanded = true }) { icon(Modifier) }
            NyaTermDropdownMenu(expanded, dismiss, Modifier.width(220.dp)) { content(dismiss) }
        }
        return
    }

    val anchor = rememberGlassPopupAnchor()
    val layer by rememberUpdatedState<MenuLayer> {
        GlassTransformPopup(
            show = expanded,
            onDismissRequest = dismiss,
            anchor = anchor,
            anchorContent = { icon(Modifier) },
            backdrop = null,
            visuals = GlassPopupDefaults.visuals(
                containerColor = GlassPopupDefaults.containerColor().copy(alpha = 1f),
            ),
            sizing = GlassPopupSizing(minWidth = 220.dp, maxWidth = 220.dp),
        ) { content(dismiss) }
    }
    val entry: MenuLayer = remember { { layer() } }
    DisposableEffect(layers, entry) {
        layers.add(entry)
        onDispose { layers.remove(entry) }
    }
    button(Modifier.glassPopupAnchor(anchor, radius, floating = true), { expanded = !expanded }) {
        icon(Modifier.glassPopupAnchorContent(anchor))
    }
}
