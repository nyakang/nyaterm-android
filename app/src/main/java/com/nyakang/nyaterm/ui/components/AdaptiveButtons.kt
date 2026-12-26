package com.nyakang.nyaterm.ui.components

import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.selection.selectable
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.Add
import androidx.compose.material3.Button as MaterialButton
import androidx.compose.material3.FilterChip
import androidx.compose.material3.Icon as MaterialIcon
import androidx.compose.material3.IconButton as MaterialIconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton as MaterialOutlinedButton
import androidx.compose.material3.Text as MaterialText
import androidx.compose.material3.TextButton as MaterialTextButton
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.shadow
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.disabled
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.nyakang.nyaterm.ui.theme.LocalUiStyle
import com.nyakang.nyaterm.ui.theme.UiStyle
import top.yukonga.miuix.kmp.basic.Button as MiuixButton
import top.yukonga.miuix.kmp.basic.ButtonDefaults as MiuixButtonDefaults
import top.yukonga.miuix.kmp.basic.IconButton as MiuixIconButton
import top.yukonga.miuix.kmp.basic.Text as MiuixText
import top.yukonga.miuix.kmp.basic.TextButton as MiuixTextButton
import top.yukonga.miuix.kmp.glass.GlassIconButton
import top.yukonga.miuix.kmp.theme.LocalContentColor as MiuixContentColor
import top.yukonga.miuix.kmp.theme.MiuixTheme

@Composable
fun NyaTermPrimaryButton(
    text: String,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
    enabled: Boolean = true,
    leadingIcon: ImageVector? = null,
) {
    if (LocalUiStyle.current == UiStyle.MIUIX) {
        MiuixButton(
            onClick = onClick,
            modifier = modifier,
            enabled = enabled,
            colors = MiuixButtonDefaults.buttonColorsPrimary(),
        ) { ButtonContent(text, leadingIcon) }
    } else {
        MaterialButton(onClick = onClick, modifier = modifier, enabled = enabled) {
            ButtonContent(text, leadingIcon)
        }
    }
}

@Composable
fun NyaTermSecondaryButton(
    text: String,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
    enabled: Boolean = true,
    leadingIcon: ImageVector? = null,
    maxLines: Int = Int.MAX_VALUE,
) {
    if (LocalUiStyle.current == UiStyle.MIUIX) {
        MiuixButton(
            onClick = onClick,
            modifier = modifier,
            enabled = enabled,
            colors = MiuixButtonDefaults.buttonColors(),
        ) { ButtonContent(text, leadingIcon, maxLines) }
    } else {
        MaterialOutlinedButton(onClick = onClick, modifier = modifier, enabled = enabled) {
            ButtonContent(text, leadingIcon, maxLines)
        }
    }
}

@Composable
private fun ButtonContent(text: String, leadingIcon: ImageVector?, maxLines: Int = Int.MAX_VALUE) {
    val miuix = LocalUiStyle.current == UiStyle.MIUIX
    Row(
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(8.dp, Alignment.CenterHorizontally),
    ) {
        leadingIcon?.let {
            val color = if (miuix) MiuixContentColor.current else androidx.compose.material3.LocalContentColor.current
            NyaTermIcon(it, null, Modifier.size(18.dp), tint = color)
        }
        if (miuix) {
            MiuixText(text, textAlign = TextAlign.Center, maxLines = maxLines, overflow = TextOverflow.Ellipsis)
        } else {
            MaterialText(text, textAlign = TextAlign.Center, maxLines = maxLines, overflow = TextOverflow.Ellipsis)
        }
    }
}

@Composable
internal fun NyaTermFilterChip(
    text: String,
    selected: Boolean,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
    enabled: Boolean = true,
    leadingIcon: ImageVector? = null,
) {
    if (LocalUiStyle.current == UiStyle.MIUIX) {
        val colors = MiuixTheme.colorScheme
        Row(
            modifier = modifier
                .alpha(if (enabled) 1f else 0.38f)
                .clip(CircleShape)
                .background(if (selected) colors.primary.copy(alpha = 0.16f) else colors.surfaceContainer)
                .selectable(selected, enabled = enabled, role = Role.Button, onClick = onClick)
                .heightIn(min = 40.dp)
                .padding(horizontal = 14.dp, vertical = 8.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(8.dp),
        ) {
            leadingIcon?.let {
                NyaTermIcon(it, null, Modifier.size(18.dp),
                    tone = if (selected) NyaTermTextTone.ACCENT else NyaTermTextTone.SECONDARY)
            }
            NyaTermText(text, role = NyaTermTextRole.BODY_SMALL, maxLines = 1, overflow = TextOverflow.Ellipsis)
        }
    } else {
        FilterChip(
            selected = selected,
            onClick = onClick,
            enabled = enabled,
            modifier = modifier,
            label = { MaterialText(text, maxLines = 1, overflow = TextOverflow.Ellipsis) },
            leadingIcon = leadingIcon?.let { icon ->
                { MaterialIcon(icon, null, Modifier.size(18.dp)) }
            },
        )
    }
}

internal val FabSize = 56.dp

@Composable
internal fun NyaTermFab(
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
    enabled: Boolean = true,
    content: @Composable () -> Unit,
) {
    // NyaTermTheme maps these colors to the active Miuix palette too.
    val colors = MaterialTheme.colorScheme
    Box(
        modifier = modifier
            .size(FabSize)
            .shadow(if (enabled) 8.dp else 0.dp, CircleShape)
            .clip(CircleShape)
            .background(if (enabled) colors.primary else colors.surfaceContainerHighest)
            .clickable(enabled = enabled, role = Role.Button, onClick = onClick),
        contentAlignment = Alignment.Center,
    ) { content() }
}

@Composable
internal fun NyaTermAddIcon(description: String, modifier: Modifier = Modifier, enabled: Boolean = true) {
    val colors = MaterialTheme.colorScheme
    NyaTermIcon(
        Icons.Outlined.Add, description, modifier.size(28.dp),
        tint = if (enabled) colors.onPrimary else colors.onSurface.copy(alpha = 0.38f),
    )
}

@Composable
fun NyaTermTextButton(
    text: String,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
    enabled: Boolean = true,
) {
    if (LocalUiStyle.current == UiStyle.MIUIX) {
        MiuixTextButton(text = text, onClick = onClick, modifier = modifier, enabled = enabled)
    } else {
        MaterialTextButton(onClick = onClick, modifier = modifier, enabled = enabled) {
            MaterialText(text)
        }
    }
}

@Composable
internal fun NyaTermIconButton(
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
    enabled: Boolean = true,
    embedded: Boolean = false,
    content: @Composable () -> Unit,
) {
    // NyaTermIcon has its own tint. Dim the whole control when unavailable.
    val buttonModifier = modifier
        .semantics(mergeDescendants = true) {
            if (!enabled) disabled()
        }
        .then(if (enabled) Modifier else Modifier.alpha(0.38f))
    if (LocalUiStyle.current == UiStyle.MATERIAL) {
        MaterialIconButton(onClick = onClick, modifier = buttonModifier, enabled = enabled, content = content)
    } else if (embedded || !enabled) {
        // GlassIconButton has no disabled state. Avoid nesting glass inside input fields.
        MiuixIconButton(
            onClick = onClick,
            modifier = buttonModifier.size(if (embedded) 48.dp else 44.dp),
            backgroundColor = if (embedded) Color.Transparent else MiuixTheme.colorScheme.surfaceContainerHighest,
            enabled = enabled,
            content = content,
        )
    } else {
        GlassIconButton(onClick = onClick, modifier = modifier, backdrop = LocalGlassBackdrop.current, content = content)
    }
}
