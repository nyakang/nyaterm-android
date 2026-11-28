package com.nyakang.nyaterm.ui.terminal

import android.content.ClipData
import android.content.ClipboardManager
import android.graphics.Rect
import android.view.ActionMode
import android.view.Menu
import android.view.MenuItem
import android.view.MotionEvent
import android.view.View
import android.view.inputmethod.InputMethodManager
import com.nyakang.nyaterm.R
import com.nyakang.nyaterm.core.terminal.TerminalSession
import com.termux.terminal.WcWidth
import com.termux.view.TerminalRenderer
import kotlin.math.ceil
import kotlin.math.roundToInt

/** Selection geometry, handles and action mode share one owner. */
internal class TerminalSelectionController(
    private val hostView: View,
    private val controllerProvider: () -> TerminalSession?,
    private val rendererProvider: () -> TerminalRenderer,
    private val topRowProvider: () -> Int,
    private val terminalTopOffset: () -> Int,
    private val scrollTranscript: (Int) -> Unit,
    private val scrollToBottom: () -> Unit,
    private val explainProvider: () -> ((String) -> Unit)?,
) {
    private val controller
        get() = controllerProvider()

    private val renderer
        get() = rendererProvider()

    private val topRow
        get() = topRowProvider()

    private val context
        get() = hostView.context

    private val width
        get() = hostView.width

    private val height
        get() = hostView.height

    private val windowToken
        get() = hostView.windowToken

    private val onExplainSelection
        get() = explainProvider()

    private fun invalidate() = hostView.invalidate()

    var selectionActive = false
        private set

    private var selectionStartX = NO_SELECTION
    private var selectionStartY = NO_SELECTION
    private var selectionEndX = NO_SELECTION
    private var selectionEndY = NO_SELECTION
    private var selectionActionMode: ActionMode? = null
    private val selectionHandles by
        lazy(LazyThreadSafetyMode.NONE) {
            TerminalSelectionHandles(
                hostView = hostView,
                pointProvider = ::selectionHandlePoint,
                onHandleMoved = ::updateSelectionHandle,
            )
        }

    fun shiftRows(count: Int) {
        selectionStartY -= count
        selectionEndY -= count
    }

    fun updatePositions() {
        if (selectionActive) selectionHandles.updatePositions()
    }

    fun detach() {
        selectionHandles.hide()
        selectionActionMode?.finish()
    }

    fun startTextSelection(event: MotionEvent) {
        val emulator = controller?.emulator ?: return
        val (column, row) = terminalPosition(event)
        val screen = emulator.screen
        var startX = column
        var endX = column

        if (screen.getSelectedText(column, row, column, row).isNotBlank()) {
            while (
                startX > 0 && screen.getSelectedText(startX - 1, row, startX - 1, row).isNotBlank()
            ) {
                startX--
            }
            while (
                endX < emulator.mColumns - 1 &&
                    screen.getSelectedText(endX + 1, row, endX + 1, row).isNotBlank()
            ) {
                endX++
            }
        }

        selectionStartX = startX
        selectionStartY = row
        selectionEndX = endX
        selectionEndY = row
        normalizeSelectionColumns()
        selectionActive = true
        context
            .getSystemService(InputMethodManager::class.java)
            ?.hideSoftInputFromWindow(windowToken, 0)
        showSelectionActionMode()
        selectionHandles.show()
        invalidate()
    }

    private fun terminalPosition(event: MotionEvent): Pair<Int, Int> {
        val emulator = controller?.emulator ?: return 0 to 0
        val history = emulator.screen.activeTranscriptRows
        val column = (event.x / renderer.fontWidth).toInt().coerceIn(0, emulator.mColumns - 1)
        val row =
            (((event.y - terminalTopOffset()) / renderer.fontLineSpacing.coerceAtLeast(1)).toInt() +
                    topRow)
                .coerceIn(-history, emulator.mRows - 1)
        return column to row
    }

    private fun selectionHandlePoint(isStart: Boolean): TerminalSelectionHandlePoint? {
        val selection = selectionBounds() ?: return null
        val lineHeight = renderer.fontLineSpacing.coerceAtLeast(1)
        val row = if (isStart) selection[0] else selection[1]
        val columnBoundary = if (isStart) selection[2] else selection[3] + 1
        return TerminalSelectionHandlePoint(
            x = columnBoundary * renderer.fontWidth,
            y = (terminalTopOffset() + (row - topRow + 1) * lineHeight).toFloat(),
        )
    }

    private fun updateSelectionHandle(isStart: Boolean, x: Float, y: Float) {
        if (!selectionActive) return
        val emulator = controller?.emulator ?: return
        val history = emulator.screen.activeTranscriptRows
        val lineHeight = renderer.fontLineSpacing.coerceAtLeast(1)

        if (!emulator.isAlternateBufferActive) {
            when {
                y <= terminalTopOffset() + lineHeight * 0.5f && topRow > -history ->
                    scrollTranscript(-1)
                y >= height - lineHeight * 0.5f && topRow < 0 -> scrollTranscript(1)
            }
        }

        val rawColumn =
            if (isStart) {
                (x / renderer.fontWidth).toInt()
            } else {
                ceil(x / renderer.fontWidth).toInt() - 1
            }
        val row =
            (((y - terminalTopOffset()) / lineHeight).toInt() + topRow).coerceIn(
                -history,
                emulator.mRows - 1,
            )
        val column =
            validSelectionColumn(
                row = row,
                column = rawColumn.coerceIn(0, emulator.mColumns - 1),
            )

        if (isStart) {
            val crossesEnd = row > selectionEndY || (row == selectionEndY && column > selectionEndX)
            if (crossesEnd) {
                selectionStartX = selectionEndX
                selectionStartY = selectionEndY
            } else {
                selectionStartX = column
                selectionStartY = row
            }
        } else {
            val crossesStart =
                row < selectionStartY || (row == selectionStartY && column < selectionStartX)
            if (crossesStart) {
                selectionEndX = selectionStartX
                selectionEndY = selectionStartY
            } else {
                selectionEndX = column
                selectionEndY = row
            }
        }

        selectionActionMode?.invalidateContentRect()
        selectionHandles.updatePositions()
        invalidate()
    }

    private fun normalizeSelectionColumns() {
        selectionStartX = validSelectionColumn(selectionStartY, selectionStartX)
        selectionEndX = validSelectionColumn(selectionEndY, selectionEndX)
    }

    private fun validSelectionColumn(row: Int, column: Int): Int {
        val emulator = controller?.emulator ?: return column
        val line = emulator.screen.getSelectedText(0, row, column, row)
        if (line.isEmpty()) return column

        var terminalColumn = 0
        var index = 0
        while (index < line.length) {
            val first = line[index]
            val codePoint =
                if (Character.isHighSurrogate(first) && index + 1 < line.length) {
                    Character.toCodePoint(first, line[++index])
                } else {
                    first.code
                }
            val width = WcWidth.width(codePoint)
            val endColumn = terminalColumn + width
            if (column > terminalColumn && column < endColumn) return endColumn
            if (endColumn == terminalColumn) return terminalColumn
            terminalColumn = endColumn
            index++
        }
        return column
    }

    fun selectionBounds(): IntArray? {
        if (!selectionActive) return null
        val startComesFirst =
            selectionStartY < selectionEndY ||
                (selectionStartY == selectionEndY && selectionStartX <= selectionEndX)
        return if (startComesFirst) {
            intArrayOf(selectionStartY, selectionEndY, selectionStartX, selectionEndX)
        } else {
            intArrayOf(selectionEndY, selectionStartY, selectionEndX, selectionStartX)
        }
    }

    private fun selectedText(): String {
        val emulator = controller?.emulator ?: return ""
        val selection = selectionBounds() ?: return ""
        return emulator.screen.getSelectedText(
            selection[2],
            selection[0],
            selection[3],
            selection[1],
        )
    }

    private fun showSelectionActionMode() {
        if (selectionActionMode != null) return
        selectionActionMode =
            hostView.startActionMode(
                object : ActionMode.Callback2() {
                    override fun onCreateActionMode(mode: ActionMode, menu: Menu): Boolean {
                        menu
                            .add(
                                0,
                                android.R.id.copy,
                                0,
                                context.getString(android.R.string.copy),
                            )
                            .setShowAsAction(MenuItem.SHOW_AS_ACTION_IF_ROOM)
                        menu
                            .add(
                                0,
                                android.R.id.paste,
                                1,
                                context.getString(android.R.string.paste),
                            )
                            .apply {
                                isEnabled =
                                    context
                                        .getSystemService(ClipboardManager::class.java)
                                        ?.hasPrimaryClip() == true
                                setShowAsAction(MenuItem.SHOW_AS_ACTION_IF_ROOM)
                            }
                        menu
                            .add(
                                0,
                                android.R.id.selectAll,
                                2,
                                context.getString(android.R.string.selectAll),
                            )
                            .setShowAsAction(MenuItem.SHOW_AS_ACTION_NEVER)
                        if (onExplainSelection != null)
                            menu
                                .add(
                                    0,
                                    com.nyakang.nyaterm.R.id.terminal_explain_selection,
                                    3,
                                    context.getString(
                                        com.nyakang.nyaterm.R.string.agent_explain_selection
                                    ),
                                )
                                .setShowAsAction(MenuItem.SHOW_AS_ACTION_NEVER)
                        return true
                    }

                    override fun onPrepareActionMode(mode: ActionMode, menu: Menu): Boolean = false

                    override fun onActionItemClicked(mode: ActionMode, item: MenuItem): Boolean {
                        return when (item.itemId) {
                            com.nyakang.nyaterm.R.id.terminal_explain_selection -> {
                                onExplainSelection?.invoke(selectedText())
                                mode.finish()
                                true
                            }
                            android.R.id.copy -> {
                                copySelectedText()
                                mode.finish()
                                true
                            }

                            android.R.id.paste -> {
                                pasteClipboard()
                                mode.finish()
                                true
                            }

                            android.R.id.selectAll -> {
                                selectAllText()
                                true
                            }

                            else -> false
                        }
                    }

                    override fun onDestroyActionMode(mode: ActionMode) {
                        selectionActionMode = null
                        clearTextSelection()
                    }

                    override fun onGetContentRect(mode: ActionMode, view: View, outRect: Rect) {
                        val selection = selectionBounds()
                        if (selection == null || width <= 0 || height <= 0) {
                            super.onGetContentRect(mode, view, outRect)
                            return
                        }
                        val lineHeight = renderer.fontLineSpacing.coerceAtLeast(1)
                        val sameRow = selection[0] == selection[1]
                        val left =
                            if (sameRow) {
                                (selection[2] * renderer.fontWidth).roundToInt()
                            } else {
                                0
                            }
                        val right =
                            if (sameRow) {
                                ((selection[3] + 1) * renderer.fontWidth).roundToInt()
                            } else {
                                width
                            }
                        val top = terminalTopOffset() + (selection[0] - topRow) * lineHeight
                        val bottom = terminalTopOffset() + (selection[1] - topRow + 1) * lineHeight
                        outRect.set(
                            left.coerceIn(0, width),
                            top.coerceIn(0, height - 1),
                            right.coerceIn(1, width),
                            bottom.coerceIn(1, height),
                        )
                    }
                },
                ActionMode.TYPE_FLOATING,
            )
    }

    private fun copySelectedText() {
        val text = selectedText()
        if (text.isEmpty()) return
        context
            .getSystemService(ClipboardManager::class.java)
            ?.setPrimaryClip(ClipData.newPlainText("NyaTerm terminal", text))
    }

    private fun pasteClipboard() {
        val clipboard = context.getSystemService(ClipboardManager::class.java) ?: return
        val clip = clipboard.primaryClip ?: return
        if (clip.itemCount == 0) return
        val text = clip.getItemAt(0).coerceToText(context)?.toString().orEmpty()
        if (text.isEmpty()) return
        scrollToBottom()
        controller?.requestPaste(text)
    }

    private fun selectAllText() {
        val emulator = controller?.emulator ?: return
        selectionStartX = 0
        selectionStartY = -emulator.screen.activeTranscriptRows
        selectionEndX = (emulator.mColumns - 1).coerceAtLeast(0)
        selectionEndY = (emulator.mRows - 1).coerceAtLeast(0)
        selectionActive = true
        selectionActionMode?.invalidateContentRect()
        selectionHandles.updatePositions()
        invalidate()
    }

    fun stopTextSelection() {
        val mode = selectionActionMode
        if (mode != null) {
            mode.finish()
        } else {
            clearTextSelection()
        }
    }

    private fun clearTextSelection() {
        selectionHandles.hide()
        selectionActive = false
        selectionStartX = NO_SELECTION
        selectionStartY = NO_SELECTION
        selectionEndX = NO_SELECTION
        selectionEndY = NO_SELECTION
        invalidate()
    }

    private companion object {
        const val NO_SELECTION = -1
    }
}
