package com.nyakang.nyaterm.ui.components

import androidx.compose.foundation.clickable
import androidx.compose.foundation.combinedClickable
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.selection.toggleable
import androidx.compose.material3.Icon as MaterialIcon
import androidx.compose.material3.ListItem as MaterialListItem
import androidx.compose.material3.ListItemDefaults
import androidx.compose.material3.Text as MaterialText
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.unit.dp
import com.nyakang.nyaterm.ui.theme.LocalUiStyle
import com.nyakang.nyaterm.ui.theme.UiStyle
import top.yukonga.miuix.kmp.basic.BasicComponent as MiuixBasicComponent
import top.yukonga.miuix.kmp.basic.Text as MiuixText
import top.yukonga.miuix.kmp.glass.GlassDropdownPreference
import top.yukonga.miuix.kmp.theme.MiuixTheme

@Composable
fun NyaTermListItem(
    title: String,
    modifier: Modifier = Modifier,
    summary: String? = null,
    icon: ImageVector? = null,
    trailingText: String? = null,
    enabled: Boolean = true,
    onClick: (() -> Unit)? = null,
    onLongClick: (() -> Unit)? = null,
    leadingContent: (@Composable () -> Unit)? = null,
    trailingContent: (@Composable () -> Unit)? = null,
) {
    val interactionModifier =
        when {
            onLongClick != null ->
                Modifier.combinedClickable(
                    enabled = enabled,
                    onClick = onClick ?: {},
                    onLongClick = onLongClick,
                )

            onClick != null -> Modifier.clickable(enabled = enabled, onClick = onClick)
            else -> Modifier
        }
    val componentOnClick = if (onLongClick == null) onClick else null

    if (LocalUiStyle.current == UiStyle.MIUIX) {
        MiuixBasicComponent(
            modifier = modifier.then(interactionModifier),
            title = title,
            summary = summary,
            enabled = enabled,
            onClick = componentOnClick,
            startAction = {
                if (leadingContent != null) {
                    leadingContent()
                } else {
                    icon?.let {
                        NyaTermIcon(
                            imageVector = it,
                            contentDescription = null,
                            modifier = Modifier.padding(end = 6.dp),
                            tint = MiuixTheme.colorScheme.onBackground,
                        )
                    }
                }
            },
            endActions = {
                if (trailingContent != null) {
                    trailingContent()
                } else {
                    trailingText?.let {
                        MiuixText(
                            text = it,
                            color = MiuixTheme.colorScheme.onSurfaceVariantSummary,
                        )
                    }
                }
            },
        )
    } else {
        MaterialListItem(
            modifier = modifier.then(interactionModifier).alpha(if (enabled) 1f else 0.38f),
            colors = ListItemDefaults.colors(containerColor = Color.Transparent),
            headlineContent = { MaterialText(title) },
            supportingContent = summary?.let { value -> { MaterialText(value) } },
            leadingContent =
                when {
                    leadingContent != null -> leadingContent
                    icon != null -> {
                        {
                            MaterialIcon(
                                imageVector = icon,
                                contentDescription = null,
                            )
                        }
                    }
                    else -> null
                },
            trailingContent =
                trailingContent ?: trailingText?.let { value -> { MaterialText(value) } },
        )
    }
}

@Composable
fun NyaTermSwitchPreference(
    title: String,
    summary: String? = null,
    checked: Boolean,
    onCheckedChange: (Boolean) -> Unit,
    icon: ImageVector,
) {
    if (LocalUiStyle.current == UiStyle.MIUIX) {
        top.yukonga.miuix.kmp.preference.SwitchPreference(
            title = title,
            summary = summary,
            checked = checked,
            onCheckedChange = onCheckedChange,
            startAction = {
                NyaTermIcon(
                    imageVector = icon,
                    contentDescription = null,
                    modifier = Modifier.padding(end = 6.dp),
                )
            },
        )
    } else {
        NyaTermListItem(
            title = title,
            summary = summary,
            icon = icon,
            modifier =
                Modifier.toggleable(
                    value = checked,
                    role = androidx.compose.ui.semantics.Role.Switch,
                    onValueChange = onCheckedChange,
                ),
            trailingContent = {
                androidx.compose.material3.Switch(checked = checked, onCheckedChange = null)
            },
        )
    }
}

@Composable
fun NyaTermChoicePreference(
    title: String,
    summary: String? = null,
    items: List<String>,
    selectedIndex: Int,
    onSelectedIndexChange: (Int) -> Unit,
    modifier: Modifier = Modifier,
    icon: ImageVector? = null,
    enabled: Boolean = true,
    dismissLabel: String = "Close",
) {
    if (LocalUiStyle.current == UiStyle.MIUIX) {
        GlassDropdownPreference(
            backdrop = LocalGlassBackdrop.current,
            modifier = modifier,
            title = title,
            summary = summary,
            items = items,
            selectedIndex = selectedIndex,
            enabled = enabled,
            onSelectedIndexChange = onSelectedIndexChange,
            startAction = {
                icon?.let {
                    NyaTermIcon(
                        imageVector = it,
                        contentDescription = null,
                        modifier = Modifier.padding(end = 6.dp),
                        tint = MiuixTheme.colorScheme.onBackground,
                    )
                }
            },
        )
    } else {
        var showDialog by remember { mutableStateOf(false) }
        NyaTermListItem(
            modifier = modifier,
            title = title,
            summary = summary,
            icon = icon,
            trailingText = items.getOrNull(selectedIndex),
            enabled = enabled,
            onClick = { showDialog = true },
        )
        NyaTermSingleChoiceDialog(
            show = showDialog,
            title = title,
            items = items,
            selectedIndex = selectedIndex,
            onSelected = { index ->
                onSelectedIndexChange(index)
                showDialog = false
            },
            onDismiss = { showDialog = false },
            dismissLabel = dismissLabel,
        )
    }
}
