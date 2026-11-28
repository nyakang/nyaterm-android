package com.nyakang.nyaterm.ui.terminal

import android.view.HapticFeedbackConstants
import androidx.compose.ui.semantics.*
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.staticCompositionLocalOf
import androidx.compose.ui.res.stringResource
import com.nyakang.nyaterm.R
import com.nyakang.nyaterm.ui.components.NyaTermText
import com.nyakang.nyaterm.ui.components.NyaTermTextRole

import androidx.compose.foundation.background
import androidx.compose.foundation.gestures.awaitEachGesture
import androidx.compose.foundation.gestures.awaitFirstDown
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.MaterialTheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.compositeOver
import androidx.compose.ui.input.pointer.AwaitPointerEventScope
import androidx.compose.ui.input.pointer.PointerId
import androidx.compose.ui.input.pointer.changedToUpIgnoreConsumed
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalView
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.nyakang.nyaterm.core.terminal.TerminalKeySequences
import com.nyakang.nyaterm.core.terminal.TerminalSession

private val LocalKeyHeight = staticCompositionLocalOf { TerminalExtraKeyHeight.STANDARD }

@Composable
internal fun TerminalExtraKeysBar(
    controller: TerminalSession,
    palette: NyaTerminalPalette,
    keyHeight: TerminalExtraKeyHeight,
    ctrlLocked: Boolean,
    altLocked: Boolean,
    ctrlActive: Boolean,
    altActive: Boolean,
    hapticFeedback: Boolean,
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
    // Swipe-up secondaries are deliberately left off the arrow keys so fast
    // history navigation never inserts stray characters.
    val separatorColor = palette.foreground.copy(alpha = 0.06f)
        .compositeOver(palette.background)
    CompositionLocalProvider(LocalKeyHeight provides keyHeight) {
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
            TerminalExtraKey(
                label = "ESC",
                modifier = Modifier.weight(1f),
                palette = palette,
                hapticFeedback = hapticFeedback,
                swipeUpLabel = "~",
                onSwipeUp = { sendLiteral("~") },
                onClick = { sendRaw("\u001b") },
            )
            TerminalExtraKey(
                label = "/",
                modifier = Modifier.weight(1f),
                palette = palette,
                hapticFeedback = hapticFeedback,
                swipeUpLabel = "\\",
                onSwipeUp = { sendLiteral("\\") },
                onClick = { sendLiteral("/") },
            )
            TerminalExtraKey(
                label = "―",
                modifier = Modifier.weight(1f),
                palette = palette,
                hapticFeedback = hapticFeedback,
                swipeUpLabel = "_",
                onSwipeUp = { sendLiteral("_") },
                onClick = { sendLiteral("-") },
                onLongClick = { sendLiteral("|") },
            )
            TerminalExtraKey(
                label = "HOME",
                modifier = Modifier.weight(1f),
                palette = palette,
                hapticFeedback = hapticFeedback,
                swipeUpLabel = "^",
                onSwipeUp = { sendLiteral("^") },
                onClick = { sendHomeEnd("H") },
            )
            TerminalExtraKey("↑", Modifier.weight(1f), palette, hapticFeedback) { sendCursorKey("A") }
            TerminalExtraKey(
                label = "END",
                modifier = Modifier.weight(1f),
                palette = palette,
                hapticFeedback = hapticFeedback,
                swipeUpLabel = "$",
                onSwipeUp = { sendLiteral("$") },
                onClick = { sendHomeEnd("F") },
            )
            TerminalExtraKey(
                label = "PGUP",
                modifier = Modifier.weight(1f),
                palette = palette,
                hapticFeedback = hapticFeedback,
                swipeUpLabel = "*",
                onSwipeUp = { sendLiteral("*") },
                onClick = { sendPage(5) },
            )
        }
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.spacedBy(1.dp),
        ) {
            TerminalExtraKey(
                label = "↹",
                modifier = Modifier.weight(1f),
                palette = palette,
                hapticFeedback = hapticFeedback,
                swipeUpLabel = ":",
                onSwipeUp = { sendLiteral(":") },
                onClick = { sendLiteral("\t") },
            )
            TerminalExtraKey(
                label = if (ctrlLocked) "CTRL •" else "CTRL",
                modifier = Modifier.weight(1f),
                palette = palette,
                hapticFeedback = hapticFeedback,
                selected = ctrlActive,
                onClick = onCtrlClick,
                onLongClick = onCtrlLongClick,
            )
            TerminalExtraKey(
                label = if (altLocked) "ALT •" else "ALT",
                modifier = Modifier.weight(1f),
                palette = palette,
                hapticFeedback = hapticFeedback,
                selected = altActive,
                onClick = onAltClick,
                onLongClick = onAltLongClick,
            )
            TerminalExtraKey("←", Modifier.weight(1f), palette, hapticFeedback) { sendCursorKey("D") }
            TerminalExtraKey("↓", Modifier.weight(1f), palette, hapticFeedback) { sendCursorKey("B") }
            TerminalExtraKey("→", Modifier.weight(1f), palette, hapticFeedback) { sendCursorKey("C") }
            TerminalExtraKey(
                label = "PGDN",
                modifier = Modifier.weight(1f),
                palette = palette,
                hapticFeedback = hapticFeedback,
                swipeUpLabel = "&",
                onSwipeUp = { sendLiteral("&") },
                onClick = { sendPage(6) },
            )
        }
    }
    }
}

@Composable
private fun TerminalExtraKey(
    label: String,
    modifier: Modifier = Modifier,
    palette: NyaTerminalPalette,
    hapticFeedback: Boolean,
    selected: Boolean = false,
    swipeUpLabel: String? = null,
    onSwipeUp: (() -> Unit)? = null,
    onLongClick: (() -> Unit)? = null,
    onClick: () -> Unit,
) {
    val keyHeight = LocalKeyHeight.current
    val activeDescription = stringResource(if (label.endsWith("•")) R.string.terminal_key_locked else if (selected) R.string.terminal_key_active else R.string.terminal_key_inactive)
    val longPressLabel = stringResource(R.string.terminal_key_long_press)
    val view = LocalView.current
    var pressed by remember { mutableStateOf(false) }
    var swipeArmed by remember { mutableStateOf(false) }
    val currentOnClick by rememberUpdatedState(onClick)
    val currentOnLongClick by rememberUpdatedState(onLongClick)
    val currentOnSwipeUp by rememberUpdatedState(onSwipeUp)
    val currentHaptic by rememberUpdatedState(hapticFeedback)
    val swipeThresholdPx = with(LocalDensity.current) {
        SWIPE_UP_THRESHOLD.toPx()
    }

    fun haptic(constant: Int) {
        if (currentHaptic) view.performHapticFeedback(constant)
    }

    val background = when {
        swipeArmed -> MaterialTheme.colorScheme.primary.copy(alpha = 0.22f)
            .compositeOver(palette.background)
        selected -> MaterialTheme.colorScheme.primary.copy(alpha = 0.16f)
            .compositeOver(palette.background)
        pressed -> palette.foreground.copy(alpha = 0.10f).compositeOver(palette.background)
        else -> palette.background
    }
    Box(
        modifier = modifier
            .height(keyHeight.dp.dp)
            .semantics {
                role = Role.Button
                contentDescription = label
                this.selected = selected
                if (label.startsWith("CTRL") || label.startsWith("ALT")) stateDescription = activeDescription
                onClick { currentOnClick(); true }
                if (onLongClick != null) onLongClick(label = longPressLabel) { currentOnLongClick?.invoke(); true }
                if (onSwipeUp != null) customActions = listOf(CustomAccessibilityAction(swipeUpLabel.orEmpty()) { currentOnSwipeUp?.invoke(); true })
            }
            .background(background)
            .pointerInput(swipeThresholdPx) {
                awaitEachGesture {
                    val down = awaitFirstDown()
                    down.consume()
                    pressed = true
                    swipeArmed = false
                    val canSwipe = currentOnSwipeUp != null
                    val onArmed: (Boolean) -> Unit = { armed ->
                        if (armed != swipeArmed) {
                            swipeArmed = armed
                            if (armed) haptic(HapticFeedbackConstants.CLOCK_TICK)
                        }
                    }
                    var longPressed = false
                    val releasedBeforeTimeout = withTimeoutOrNull(
                        viewConfiguration.longPressTimeoutMillis,
                    ) {
                        trackKeyPointer(down.id, down.position, canSwipe, swipeThresholdPx, onArmed)
                    } != null
                    if (!releasedBeforeTimeout) {
                        val longClick = currentOnLongClick
                        if (!swipeArmed && longClick != null) {
                            longPressed = true
                            haptic(HapticFeedbackConstants.LONG_PRESS)
                            longClick()
                        }
                        // Keep tracking so a late swipe or release still resolves.
                        trackKeyPointer(down.id, down.position, canSwipe && !longPressed, swipeThresholdPx, onArmed)
                    }
                    pressed = false
                    val swipe = currentOnSwipeUp
                    when {
                        swipeArmed && swipe != null -> {
                            haptic(HapticFeedbackConstants.KEYBOARD_TAP)
                            swipe()
                        }
                        !longPressed -> {
                            haptic(HapticFeedbackConstants.KEYBOARD_TAP)
                            currentOnClick()
                        }
                    }
                    swipeArmed = false
                }
            },
        contentAlignment = Alignment.Center,
    ) {
        NyaTermText(
            text = if (swipeArmed && swipeUpLabel != null) swipeUpLabel else label,
            role = NyaTermTextRole.BODY_SMALL,
            color = when {
                swipeArmed || selected -> MaterialTheme.colorScheme.primary
                else -> palette.foreground.copy(alpha = if (pressed) 1f else 0.92f)
            },
            maxLines = 1,
        )
        if (swipeUpLabel != null && !swipeArmed) {
            NyaTermText(
                text = swipeUpLabel,
                modifier = Modifier
                    .align(Alignment.TopEnd)
                    .padding(top = 1.dp, end = 4.dp),
                role = NyaTermTextRole.CAPTION,
                color = palette.foreground.copy(alpha = 0.38f),
                fontSize = 9.sp,
                lineHeight = 10.sp,
                maxLines = 1,
            )
        }
    }
}

/**
 * Follows [pointerId] until it is released, reporting whether the pointer has
 * travelled far enough upward to arm the swipe-up secondary key.
 * Returns `true` once the pointer is up (or gone).
 */
private suspend fun AwaitPointerEventScope.trackKeyPointer(
    pointerId: PointerId,
    origin: Offset,
    canSwipe: Boolean,
    swipeThresholdPx: Float,
    onArmed: (Boolean) -> Unit,
): Boolean {
    while (true) {
        val event = awaitPointerEvent()
        val change = event.changes.firstOrNull { it.id == pointerId } ?: return true
        if (change.changedToUpIgnoreConsumed()) {
            change.consume()
            return true
        }
        if (canSwipe) {
            onArmed(origin.y - change.position.y > swipeThresholdPx)
        }
        change.consume()
    }
}

private val SWIPE_UP_THRESHOLD = 14.dp
