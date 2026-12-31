package com.nyakang.nyaterm.ui.terminal

import androidx.compose.foundation.*
import androidx.compose.foundation.gestures.detectDragGestures
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.ExpandLess
import androidx.compose.material.icons.rounded.ExpandMore
import androidx.compose.material.icons.rounded.Keyboard
import androidx.compose.material3.MaterialTheme
import androidx.compose.runtime.*
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import com.nyakang.nyaterm.R
import com.nyakang.nyaterm.ui.components.*
import kotlin.math.roundToInt

internal const val DEFAULT_LAYOUT = "ESC / - HOME ↑ END PGUP\nTAB CTRL ALT ← ↓ → PGDN"
internal val availableKeys = DEFAULT_LAYOUT.split(' ', '\n') +
    (1..12).map { "F$it" } + listOf("DEL", "INS", "SHIFT", "ENTER", "BS", "|", "~", "\\", "_", ":", "$", "*", "&", "^", ".", "+", "=", "?", "@")

internal fun decodeLayout(layout: String): List<List<String>> =
    layout.lines().map { it.split(' ') }.takeIf { rows ->
        rows.size in 1..5 && rows.all { row -> row.size in 1..8 && row.all { it in availableKeys } }
    } ?: DEFAULT_LAYOUT.lines().map { it.split(' ') }

@Composable
internal fun KeyLayoutEditor(state: TerminalSettingsState) {
    val settings = state.value
    val delays = listOf(200, 300, 400, 500, 600, 800)
    val rates = listOf(30, 45, 60, 90, 120, 200)
    NyaTermChoicePreference(stringResource(R.string.key_repeat_delay), items = delays.map { "$it ms" },
        selectedIndex = delays.indexOf(settings.repeatDelay), onSelectedIndexChange = {
            state.updateKeys(settings.copy(repeatDelay = delays[it]))
        }, icon = Icons.Rounded.Keyboard, dismissLabel = stringResource(R.string.close))
    NyaTermChoicePreference(stringResource(R.string.key_repeat_rate), items = rates.map { "$it ms" },
        selectedIndex = rates.indexOf(settings.repeatRate), onSelectedIndexChange = {
            state.updateKeys(settings.copy(repeatRate = rates[it]))
        }, icon = Icons.Rounded.Keyboard, dismissLabel = stringResource(R.string.close))
    var expanded by remember { mutableStateOf(false) }
    NyaTermListItem(
        title = stringResource(R.string.key_layout),
        icon = Icons.Rounded.Keyboard,
        onClick = { expanded = !expanded },
        trailingContent = {
            NyaTermIcon(if (expanded) Icons.Rounded.ExpandLess else Icons.Rounded.ExpandMore, null)
        },
    )
    if (!expanded) return
    val rows = decodeLayout(settings.layout)
    var selected by remember { mutableIntStateOf(0) }
    fun save(newRows: List<List<String>>) {
        val layout = newRows.filter { it.isNotEmpty() }.joinToString("\n") { it.joinToString(" ") }
        if (layout.isNotEmpty()) {
            selected = selected.coerceAtMost(layout.lines().size - 1)
            state.updateKeys(settings.copy(layout = layout))
        }
    }
    Column(
        Modifier.padding(horizontal = 12.dp, vertical = 8.dp),
        verticalArrangement = Arrangement.spacedBy(8.dp),
    ) {
        NyaTermText(stringResource(R.string.key_hint), role = NyaTermTextRole.BODY_SMALL, tone = NyaTermTextTone.SECONDARY)
        rows.forEachIndexed { index, row ->
            Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(4.dp)) {
                NyaTermFilterChip("${index + 1}", selected == index, { selected = index })
                row.forEachIndexed { i, label ->
                    Box(Modifier.weight(1f).height(48.dp)
                        .clip(RoundedCornerShape(8.dp))
                        .background(if (selected == index) MaterialTheme.colorScheme.primary.copy(alpha = 0.16f) else MaterialTheme.colorScheme.surface)
                        .pointerInput(settings.layout) {
                            var dx = 0f
                            detectDragGestures(onDragStart = { dx = 0f }, onDragEnd = {
                                val dest = (i + (dx / size.width.coerceAtLeast(1)).roundToInt()).coerceIn(row.indices)
                                val keys = row.toMutableList()
                                keys.add(dest, keys.removeAt(i))
                                save(rows.toMutableList().apply { set(index, keys) })
                            }) { change, distance -> change.consume(); dx += distance.x }
                        }.clickable {
                            save(rows.toMutableList().apply { set(index, row.filterIndexed { j, _ -> j != i }) })
                        }, contentAlignment = androidx.compose.ui.Alignment.Center) {
                        NyaTermText(label, role = NyaTermTextRole.CAPTION)
                    }
                }
            }
        }
        if (rows.size < 5) NyaTermFilterChip("+", selected == rows.size, { selected = rows.size })
        Row(Modifier.horizontalScroll(rememberScrollState()), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            availableKeys.forEach { label ->
                NyaTermTextButton(label, {
                    val updated = rows.toMutableList()
                    if (selected == rows.size) updated.add(listOf(label)) else updated[selected] = updated[selected] + label
                    save(updated)
                }, enabled = (rows.getOrNull(selected)?.size ?: 0) < 8)
            }
        }
        NyaTermTextButton(stringResource(R.string.key_reset), {
            selected = 0
            state.updateKeys(settings.copy(layout = DEFAULT_LAYOUT))
        }, Modifier.fillMaxWidth())
    }
}
