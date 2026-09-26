package com.nyakang.nyaterm.ui

import androidx.compose.foundation.background
import androidx.compose.foundation.combinedClickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.interaction.collectIsPressedAsState
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.material3.MaterialTheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.compositeOver
import androidx.compose.ui.unit.dp
import com.nyakang.nyaterm.core.terminal.TerminalKeySequences
import com.nyakang.nyaterm.core.terminal.TerminalSession

@Composable
internal fun TerminalExtraKeysBar(
    controller: TerminalSession,
    palette: NyaTerminalPalette,
    ctrlActive: Boolean,
    altActive: Boolean,
    onCtrlClick: () -> Unit,
    onCtrlLongClick: () -> Unit,
    onAltClick: () -> Unit,
    onAltLongClick: () -> Unit,
    onModifierConsumed: () -> Unit,
    onTerminalInput: () -> Unit,
) {
    val sendRaw: (String) -> Unit = { text ->
        onTerminalInput()
        controller.write(text)
        onModifierConsumed()
    }
    val sendLiteral: (String) -> Unit = { text ->
        sendRaw(TerminalKeySequences.applyModifiers(text, ctrlActive, altActive))
    }
    val sendCursorKey: (String) -> Unit = { suffix ->
        sendRaw(
            TerminalKeySequences.cursor(
                suffix = suffix.single(),
                applicationMode = controller.emulator.isCursorKeysApplicationMode,
                ctrl = ctrlActive,
                alt = altActive,
            )
        )
    }
    val sendHomeEnd: (String) -> Unit = { suffix ->
        sendRaw(
            TerminalKeySequences.homeEnd(
                suffix = suffix.single(),
                ctrl = ctrlActive,
                alt = altActive,
            )
        )
    }
    val sendPage: (Int) -> Unit = { pageCode ->
        sendRaw(TerminalKeySequences.page(pageCode, ctrlActive, altActive))
    }

    // Match Termux's default extra-keys matrix:
    // [['ESC','/',{key:'-',popup:'|'},'HOME','UP','END','PGUP'],
    //  ['TAB','CTRL','ALT','LEFT','DOWN','RIGHT','PGDN']]
    val separatorColor = palette.foreground.copy(alpha = 0.06f)
        .compositeOver(palette.background)
    Column(
        modifier = Modifier
            .fillMaxWidth()
            .background(separatorColor),
        verticalArrangement = Arrangement.spacedBy(1.dp),
    ) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.spacedBy(1.dp),
        ) {
            TerminalExtraKey("ESC", Modifier.weight(1f), palette = palette) { sendRaw("\u001b") }
            TerminalExtraKey("/", Modifier.weight(1f), palette = palette) { sendLiteral("/") }
            TerminalExtraKey(
                label = "―",
                modifier = Modifier.weight(1f),
                palette = palette,
                onClick = { sendLiteral("-") },
                onLongClick = { sendLiteral("|") },
            )
            TerminalExtraKey("HOME", Modifier.weight(1f), palette = palette) { sendHomeEnd("H") }
            TerminalExtraKey("↑", Modifier.weight(1f), palette = palette) { sendCursorKey("A") }
            TerminalExtraKey("END", Modifier.weight(1f), palette = palette) { sendHomeEnd("F") }
            TerminalExtraKey("PGUP", Modifier.weight(1f), palette = palette) { sendPage(5) }
        }
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.spacedBy(1.dp),
        ) {
            TerminalExtraKey("↹", Modifier.weight(1f), palette = palette) { sendLiteral("\t") }
            TerminalExtraKey(
                label = "CTRL",
                modifier = Modifier.weight(1f),
                palette = palette,
                selected = ctrlActive,
                onClick = onCtrlClick,
                onLongClick = onCtrlLongClick,
            )
            TerminalExtraKey(
                label = "ALT",
                modifier = Modifier.weight(1f),
                palette = palette,
                selected = altActive,
                onClick = onAltClick,
                onLongClick = onAltLongClick,
            )
            TerminalExtraKey("←", Modifier.weight(1f), palette = palette) { sendCursorKey("D") }
            TerminalExtraKey("↓", Modifier.weight(1f), palette = palette) { sendCursorKey("B") }
            TerminalExtraKey("→", Modifier.weight(1f), palette = palette) { sendCursorKey("C") }
            TerminalExtraKey("PGDN", Modifier.weight(1f), palette = palette) { sendPage(6) }
        }
    }
}

@Composable
private fun TerminalExtraKey(
    label: String,
    modifier: Modifier = Modifier,
    palette: NyaTerminalPalette,
    selected: Boolean = false,
    onLongClick: (() -> Unit)? = null,
    onClick: () -> Unit,
) {
    val interactionSource = remember { MutableInteractionSource() }
    val pressed by interactionSource.collectIsPressedAsState()
    val background = when {
        selected -> MaterialTheme.colorScheme.primary.copy(alpha = 0.16f)
            .compositeOver(palette.background)
        pressed -> palette.foreground.copy(alpha = 0.10f).compositeOver(palette.background)
        else -> palette.background
    }
    Box(
        modifier = modifier
            .height(33.dp)
            .background(background)
            .combinedClickable(
                interactionSource = interactionSource,
                indication = null,
                onClick = onClick,
                onLongClick = onLongClick,
            ),
        contentAlignment = Alignment.Center,
    ) {
        NyaTermText(
            text = label,
            role = NyaTermTextRole.BODY_SMALL,
            color = when {
                selected -> MaterialTheme.colorScheme.primary
                else -> palette.foreground.copy(alpha = if (pressed) 1f else 0.92f)
            },
            maxLines = 1,
        )
    }
}
