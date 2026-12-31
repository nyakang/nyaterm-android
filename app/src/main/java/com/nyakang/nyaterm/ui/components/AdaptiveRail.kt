package com.nyakang.nyaterm.ui.components

import androidx.compose.animation.animateContentSize
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.selection.selectable
import androidx.compose.foundation.selection.selectableGroup
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.MenuOpen
import androidx.compose.material.icons.filled.Menu
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import com.nyakang.nyaterm.R
import com.nyakang.nyaterm.ui.theme.LocalUiStyle
import com.nyakang.nyaterm.ui.theme.UiStyle
import kotlinx.coroutines.launch
import top.yukonga.miuix.kmp.glass.GlassCard
import top.yukonga.miuix.kmp.glass.GlassIconButton

internal enum class NavigationMode { Bottom, Compact, Expandable }

internal fun navigationMode(width: Dp) = when {
    width < 600.dp -> NavigationMode.Bottom
    width < 840.dp -> NavigationMode.Compact
    else -> NavigationMode.Expandable
}

@Composable
internal fun NyaTermRail(
    mode: NavigationMode,
    items: List<NyaTermNavigationItem>,
    selected: Int,
    select: (Int) -> Unit,
) {
    val expandable = mode == NavigationMode.Expandable
    if (LocalUiStyle.current == UiStyle.MIUIX) {
        var expanded by rememberSaveable(expandable) { mutableStateOf(false) }
        GlassCard(
            modifier = Modifier.windowInsetsPadding(WindowInsets.safeDrawing.only(
                WindowInsetsSides.Vertical + WindowInsetsSides.Start
            )).padding(8.dp).animateContentSize(),
            insideMargin = PaddingValues(4.dp),
            cornerRadius = 30.dp,
        ) {
            Column(
                Modifier.width(if (expanded) 196.dp else 60.dp)
                    .verticalScroll(rememberScrollState()).selectableGroup(),
                horizontalAlignment = Alignment.CenterHorizontally,
            ) {
                if (expandable) {
                    GlassIconButton(onClick = { expanded = !expanded }) { RailToggleIcon(expanded) }
                }
                items.forEachIndexed { index, item ->
                    Row(
                        Modifier.fillMaxWidth().heightIn(min = 56.dp).clip(CircleShape)
                            .background(if (selected == index) MaterialTheme.colorScheme.primary.copy(alpha = 0.12f) else Color.Transparent)
                            .selectable(selected == index, role = Role.Tab) { select(index) },
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = if (expanded) Arrangement.Start else Arrangement.Center,
                    ) {
                        val tone = if (selected == index) NyaTermTextTone.ACCENT else NyaTermTextTone.PRIMARY
                        NavigationIcon(item, Modifier.padding(horizontal = 16.dp)) {
                            NyaTermIcon(item.icon, if (expanded) null else item.label, Modifier.size(24.dp), tone)
                        }
                        if (expanded) NyaTermText(item.label, Modifier.padding(end = 12.dp), tone = tone, maxLines = 1, overflow = TextOverflow.Ellipsis)
                    }
                }
            }
        }
    } else {
        key(expandable) {
            val state = rememberWideNavigationRailState(initialValue = WideNavigationRailValue.Collapsed)
            val scope = rememberCoroutineScope()
            val expanded = state.targetValue == WideNavigationRailValue.Expanded
            WideNavigationRail(
                state = state,
                header = {
                    if (expandable) {
                        IconButton(onClick = {
                            scope.launch { if (expanded) state.collapse() else state.expand() }
                        }) { RailToggleIcon(expanded) }
                    }
                },
            ) {
                items.forEachIndexed { index, item ->
                    WideNavigationRailItem(
                        railExpanded = expanded,
                        selected = selected == index,
                        onClick = { select(index) },
                        icon = { NavigationIcon(item) { Icon(item.icon, null) } },
                        label = { Text(item.label) },
                    )
                }
            }
        }
    }
}

@Composable
private fun RailToggleIcon(expanded: Boolean) {
    NyaTermIcon(
        if (expanded) Icons.AutoMirrored.Filled.MenuOpen else Icons.Filled.Menu,
        stringResource(if (expanded) R.string.nav_collapse else R.string.nav_expand),
    )
}
