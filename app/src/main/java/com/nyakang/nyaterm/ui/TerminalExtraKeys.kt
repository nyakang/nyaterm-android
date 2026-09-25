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
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.compositeOver
import androidx.compose.ui.unit.dp
import com.nyakang.nyaterm.core.terminal.TerminalSession

@Composable
internal fun TerminalExtraKeysBar(
    controller: TerminalSession,
    ctrlActive: Boolean,
    altActive: Boolean,
    onCtrlClick: () -> Unit,
    onCtrlLongClick: () -> Unit,
    onAltClick: () -> Unit,
    onAltLongClick: () -> Unit,
    onModifierConsumed: () -> Unit,
    onTerminalInput: () -> Unit,
) {
    val modifierCode = when {
        ctrlActive && altActive -> 7
        ctrlActive -> 5
        altActive -> 3
        else -> null
    }
    val sendRaw: (String) -> Unit = { text ->
        onTerminalInput()
        controller.write(text)
        onModifierConsumed()
    }
    val sendLiteral: (String) -> Unit = { text ->
        var output = text
        if (ctrlActive && text.isNotEmpty()) {
            val codePoint = text.codePointAt(0)
            val controlCodePoint = when (codePoint) {
                '/'.code, '_'.code -> 0x1f
                '?'.code -> 0x7f
                in 'a'.code..'z'.code -> (codePoint - 'a'.code + 'A'.code) xor 0x40
                in '@'.code..'_'.code -> codePoint xor 0x40
                else -> null
            }
            if (controlCodePoint != null) {
                output = controlCodePoint.toChar().toString()
            }
        }
        if (altActive) output = "\u001b$output"
        sendRaw(output)
    }
    val sendCursorKey: (String) -> Unit = { suffix ->
        val sequence = if (modifierCode != null) {
            "\u001b[1;${modifierCode}$suffix"
        } else {
            val prefix = if (controller.emulator.isCursorKeysApplicationMode) "\u001bO" else "\u001b["
            prefix + suffix
        }
        sendRaw(sequence)
    }
    val sendHomeEnd: (String) -> Unit = { suffix ->
        val sequence = if (modifierCode != null) {
            "\u001b[1;${modifierCode}$suffix"
        } else {
            "\u001b[$suffix"
        }
        sendRaw(sequence)
    }
    val sendPage: (Int) -> Unit = { pageCode ->
        val sequence = if (modifierCode != null) {
            "\u001b[$pageCode;${modifierCode}~"
        } else {
            "\u001b[$pageCode~"
        }
        sendRaw(sequence)
    }

    // Match Termux's default extra-keys matrix:
    // [['ESC','/',{key:'-',popup:'|'},'HOME','UP','END','PGUP'],
    //  ['TAB','CTRL','ALT','LEFT','DOWN','RIGHT','PGDN']]
    val separatorColor = Color.White.copy(alpha = 0.055f)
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
            TerminalExtraKey("ESC", Modifier.weight(1f)) { sendRaw("\u001b") }
            TerminalExtraKey("/", Modifier.weight(1f)) { sendLiteral("/") }
            TerminalExtraKey(
                label = "―",
                modifier = Modifier.weight(1f),
                onClick = { sendLiteral("-") },
                onLongClick = { sendLiteral("|") },
            )
            TerminalExtraKey("HOME", Modifier.weight(1f)) { sendHomeEnd("H") }
            TerminalExtraKey("↑", Modifier.weight(1f)) { sendCursorKey("A") }
            TerminalExtraKey("END", Modifier.weight(1f)) { sendHomeEnd("F") }
            TerminalExtraKey("PGUP", Modifier.weight(1f)) { sendPage(5) }
        }
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.spacedBy(1.dp),
        ) {
            TerminalExtraKey("↹", Modifier.weight(1f)) { sendLiteral("\t") }
            TerminalExtraKey(
                label = "CTRL",
                modifier = Modifier.weight(1f),
                selected = ctrlActive,
                onClick = onCtrlClick,
                onLongClick = onCtrlLongClick,
            )
            TerminalExtraKey(
                label = "ALT",
                modifier = Modifier.weight(1f),
                selected = altActive,
                onClick = onAltClick,
                onLongClick = onAltLongClick,
            )
            TerminalExtraKey("←", Modifier.weight(1f)) { sendCursorKey("D") }
            TerminalExtraKey("↓", Modifier.weight(1f)) { sendCursorKey("B") }
            TerminalExtraKey("→", Modifier.weight(1f)) { sendCursorKey("C") }
            TerminalExtraKey("PGDN", Modifier.weight(1f)) { sendPage(6) }
        }
    }
}

@Composable
private fun TerminalExtraKey(
    label: String,
    modifier: Modifier = Modifier,
    selected: Boolean = false,
    onLongClick: (() -> Unit)? = null,
    onClick: () -> Unit,
) {
    val interactionSource = remember { MutableInteractionSource() }
    val pressed by interactionSource.collectIsPressedAsState()
    val background = when {
        selected -> MaterialTheme.colorScheme.primary.copy(alpha = 0.16f).compositeOver(Color.Black)
        pressed -> Color.White.copy(alpha = 0.10f).compositeOver(Color.Black)
        else -> Color.Black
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
                else -> Color.White.copy(alpha = if (pressed) 1f else 0.92f)
            },
            maxLines = 1,
        )
    }
}
