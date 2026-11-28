package com.nyakang.nyaterm.ui.terminal

import androidx.activity.compose.LocalActivity
import androidx.compose.foundation.layout.*
import androidx.compose.runtime.*
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.window.layout.FoldingFeature
import androidx.window.layout.WindowInfoTracker
import androidx.window.layout.WindowLayoutInfo

internal enum class TerminalPaneAxis { SINGLE, ROW, COLUMN }
internal data class TerminalFold(val vertical: Boolean, val start: Float, val end: Float)
internal data class TerminalPanePlan(val axis: TerminalPaneAxis, val first: Float = 0f, val gap: Float = 0f,
    val insetStart: Float = 0f, val insetEnd: Float = 0f, val verticalFold: Boolean = true)

/** Coordinates are dp in the window. A single pane also stays clear of a separating hinge. */
internal fun terminalPanePlan(width: Float, height: Float, fold: TerminalFold?): TerminalPanePlan {
    if (fold != null) {
        val total = if (fold.vertical) width else height
        if (fold.start >= 0 && fold.end >= fold.start && fold.end <= total) {
            val minimum = if (fold.vertical) 320f else 240f
            if (fold.start >= minimum && total - fold.end >= minimum) {
                return TerminalPanePlan(if (fold.vertical) TerminalPaneAxis.ROW else TerminalPaneAxis.COLUMN, fold.start, fold.end - fold.start)
            }
            return if (fold.start >= total - fold.end) TerminalPanePlan(TerminalPaneAxis.SINGLE, insetEnd = total - fold.start, verticalFold = fold.vertical)
            else TerminalPanePlan(TerminalPaneAxis.SINGLE, insetStart = fold.end, verticalFold = fold.vertical)
        }
    }
    return if (width >= 840f) TerminalPanePlan(TerminalPaneAxis.ROW, first = 280f) else TerminalPanePlan(TerminalPaneAxis.SINGLE)
}

@Composable
internal fun TerminalPaneLayout(master: @Composable () -> Unit, detail: @Composable () -> Unit) {
    val activity = LocalActivity.current
    val info = remember(activity) { activity?.let { WindowInfoTracker.getOrCreate(it).windowLayoutInfo(it) } }
    val layout = info?.collectAsStateWithLifecycle<WindowLayoutInfo?>(initialValue = null)?.value
    val folding = layout?.displayFeatures?.filterIsInstance<FoldingFeature>()?.firstOrNull { it.isSeparating }
    val density = LocalDensity.current
    BoxWithConstraints(Modifier.fillMaxSize()) {
        val fold = folding?.let {
            val vertical = it.orientation == FoldingFeature.Orientation.VERTICAL
            with(density) { TerminalFold(vertical, (if (vertical) it.bounds.left else it.bounds.top).toDp().value, (if (vertical) it.bounds.right else it.bounds.bottom).toDp().value) }
        }
        val plan = terminalPanePlan(maxWidth.value, maxHeight.value, fold)
        when (plan.axis) {
            TerminalPaneAxis.ROW -> Row(Modifier.fillMaxSize()) {
                Box(Modifier.width(plan.first.dp).fillMaxHeight()) { master() }
                Spacer(Modifier.width(plan.gap.dp))
                Box(Modifier.weight(1f).fillMaxHeight()) { detail() }
            }
            TerminalPaneAxis.COLUMN -> Column(Modifier.fillMaxSize()) {
                Box(Modifier.height(plan.first.dp).fillMaxWidth()) { master() }
                Spacer(Modifier.height(plan.gap.dp))
                Box(Modifier.weight(1f).fillMaxWidth()) { detail() }
            }
            TerminalPaneAxis.SINGLE -> Box(Modifier.fillMaxSize().then(
                if (plan.verticalFold) Modifier.absolutePadding(left = plan.insetStart.dp, right = plan.insetEnd.dp)
                else Modifier.padding(top = plan.insetStart.dp, bottom = plan.insetEnd.dp)
            )) { detail() }
        }
    }
}
