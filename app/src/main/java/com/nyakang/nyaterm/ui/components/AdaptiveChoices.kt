package com.nyakang.nyaterm.ui.components

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.selection.selectable
import androidx.compose.foundation.selection.selectableGroup
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Check
import androidx.compose.material3.AlertDialog as MaterialAlertDialog
import androidx.compose.material3.RadioButton as MaterialRadioButton
import androidx.compose.material3.Text as MaterialText
import androidx.compose.material3.TextButton as MaterialTextButton
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import com.nyakang.nyaterm.ui.theme.LocalUiStyle
import com.nyakang.nyaterm.ui.theme.UiStyle
import top.yukonga.miuix.kmp.glass.GlassDialog
import top.yukonga.miuix.kmp.window.WindowDialog as MiuixWindowDialog

@Composable
fun NyaTermSingleChoiceDialog(
    show: Boolean,
    title: String,
    items: List<String>,
    selectedIndex: Int,
    onSelected: (Int) -> Unit,
    onDismiss: () -> Unit,
    dismissLabel: String = "Close",
    useWindowDialog: Boolean = false,
) {
    if (!show) return

    if (LocalUiStyle.current == UiStyle.MIUIX) {
        if (useWindowDialog) {
            MiuixWindowDialog(
                show = true,
                title = title,
                onDismissRequest = onDismiss,
            ) {
                ChoiceDialogContent(
                    items = items,
                    selectedIndex = selectedIndex,
                    onSelected = onSelected,
                    onDismiss = onDismiss,
                    dismissLabel = dismissLabel,
                )
            }
        } else {
            GlassDialog(
                backdrop = LocalGlassBackdrop.current,
                show = true,
                title = title,
                onDismissRequest = onDismiss,
            ) {
                ChoiceDialogContent(
                    items = items,
                    selectedIndex = selectedIndex,
                    onSelected = onSelected,
                    onDismiss = onDismiss,
                    dismissLabel = dismissLabel,
                )
            }
        }
    } else {
        MaterialAlertDialog(
            onDismissRequest = onDismiss,
            title = { MaterialText(title) },
            text = {
                ChoiceDialogItems(
                    items = items,
                    selectedIndex = selectedIndex,
                    onSelected = onSelected,
                )
            },
            confirmButton = {
                MaterialTextButton(onClick = onDismiss) {
                    MaterialText(dismissLabel)
                }
            },
        )
    }
}

@Composable
internal fun ChoiceDialogContent(
    items: List<String>,
    selectedIndex: Int,
    onSelected: (Int) -> Unit,
    onDismiss: () -> Unit,
    dismissLabel: String,
) {
    Column(
        modifier = Modifier.fillMaxWidth(),
        verticalArrangement = Arrangement.spacedBy(16.dp),
    ) {
        ChoiceDialogItems(
            items = items,
            selectedIndex = selectedIndex,
            onSelected = onSelected,
            modifier = Modifier.weight(1f, fill = false),
        )
        NyaTermSecondaryButton(
            text = dismissLabel,
            onClick = onDismiss,
            modifier = Modifier.fillMaxWidth(),
        )
    }
}

@Composable
internal fun ChoiceDialogItems(
    items: List<String>,
    selectedIndex: Int,
    onSelected: (Int) -> Unit,
    modifier: Modifier = Modifier,
) {
    val isMiuix = LocalUiStyle.current == UiStyle.MIUIX
    val accentColor = nyaTermTextColor(NyaTermTextTone.ACCENT)

    Column(
        modifier = modifier
            .fillMaxWidth()
            .heightIn(max = 360.dp)
            .verticalScroll(rememberScrollState())
            .selectableGroup(),
        verticalArrangement = Arrangement.spacedBy(4.dp),
    ) {
        items.forEachIndexed { index, label ->
            val selected = index == selectedIndex
            Row(
                modifier =
                    Modifier.fillMaxWidth()
                        .clip(RoundedCornerShape(12.dp))
                        .background(
                            if (isMiuix && selected) accentColor.copy(alpha = 0.10f)
                            else Color.Transparent,
                        )
                        .selectable(
                            selected = selected,
                            role = Role.RadioButton,
                            onClick = { onSelected(index) },
                        )
                        .heightIn(min = 52.dp)
                        .padding(horizontal = 16.dp, vertical = 12.dp),
                horizontalArrangement = Arrangement.spacedBy(12.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                if (!isMiuix) {
                    MaterialRadioButton(
                        selected = selected,
                        onClick = null,
                    )
                }
                NyaTermText(
                    text = label,
                    modifier = Modifier.weight(1f),
                    tone = if (isMiuix && selected) NyaTermTextTone.ACCENT else NyaTermTextTone.PRIMARY,
                    textAlign = TextAlign.Start,
                )
                if (isMiuix) {
                    if (selected) {
                        NyaTermIcon(
                            imageVector = Icons.Rounded.Check,
                            contentDescription = null,
                            modifier = Modifier.size(24.dp),
                            tone = NyaTermTextTone.ACCENT,
                        )
                    } else {
                        Spacer(Modifier.size(24.dp))
                    }
                }
            }
        }
    }
}
