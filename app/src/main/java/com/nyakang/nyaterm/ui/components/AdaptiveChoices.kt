package com.nyakang.nyaterm.ui.components

import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.wrapContentWidth
import androidx.compose.material3.AlertDialog as MaterialAlertDialog
import androidx.compose.material3.RadioButton as MaterialRadioButton
import androidx.compose.material3.Text as MaterialText
import androidx.compose.material3.TextButton as MaterialTextButton
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import com.nyakang.nyaterm.ui.theme.LocalUiStyle
import com.nyakang.nyaterm.ui.theme.UiStyle
import top.yukonga.miuix.kmp.basic.RadioButton as MiuixRadioButton
import top.yukonga.miuix.kmp.overlay.OverlayDialog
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
            OverlayDialog(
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
        verticalArrangement = Arrangement.spacedBy(4.dp),
    ) {
        ChoiceDialogItems(
            items = items,
            selectedIndex = selectedIndex,
            onSelected = onSelected,
        )
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.End,
        ) {
            NyaTermTextButton(
                text = dismissLabel,
                onClick = onDismiss,
            )
        }
    }
}

@Composable
internal fun ChoiceDialogItems(
    items: List<String>,
    selectedIndex: Int,
    onSelected: (Int) -> Unit,
) {
    Column(Modifier.heightIn(max = 360.dp).verticalScroll(rememberScrollState())) {
        items.forEachIndexed { index, label ->
            Row(
                modifier =
                    Modifier.fillMaxWidth()
                        .clickable { onSelected(index) }
                        .padding(horizontal = 4.dp, vertical = 8.dp),
                horizontalArrangement = Arrangement.spacedBy(10.dp),
            ) {
                NyaTermRadioButton(
                    selected = index == selectedIndex,
                    onClick = { onSelected(index) },
                )
                NyaTermText(
                    text = label,
                    modifier = Modifier.weight(1f).wrapContentWidth(),
                )
            }
        }
    }
}

@Composable
internal fun NyaTermRadioButton(
    selected: Boolean,
    onClick: () -> Unit,
) {
    if (LocalUiStyle.current == UiStyle.MIUIX) {
        MiuixRadioButton(
            selected = selected,
            onClick = onClick,
        )
    } else {
        MaterialRadioButton(
            selected = selected,
            onClick = onClick,
        )
    }
}
