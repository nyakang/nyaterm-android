package com.nyakang.nyaterm.ui

import android.content.ClipData
import android.content.ClipboardManager
import android.content.Context
import android.graphics.Canvas
import android.graphics.Paint
import android.graphics.Rect
import android.graphics.Typeface
import android.text.InputType
import android.util.TypedValue
import android.view.ActionMode
import android.view.GestureDetector
import android.view.HapticFeedbackConstants
import android.view.InputDevice
import android.view.KeyEvent
import android.view.Menu
import android.view.MenuItem
import android.view.MotionEvent
import android.view.ScaleGestureDetector
import android.view.View
import android.view.inputmethod.BaseInputConnection
import android.view.inputmethod.EditorInfo
import android.view.inputmethod.InputConnection
import android.view.inputmethod.InputMethodManager
import android.widget.Scroller
import androidx.compose.ui.graphics.toArgb
import com.nyakang.nyaterm.R
import com.nyakang.nyaterm.core.terminal.TerminalKeySequences
import com.nyakang.nyaterm.core.terminal.TerminalSession
import com.termux.terminal.TerminalColors
import com.termux.terminal.TerminalEmulator
import com.termux.terminal.TextStyle
import com.termux.terminal.WcWidth
import com.termux.view.TerminalRenderer
import kotlin.math.abs
import kotlin.math.ceil
import kotlin.math.roundToInt

internal class NyaRemoteTerminalView(
    context: Context,
) : View(context) {
    private var controller: TerminalSession? = null
    private var terminalPalette = DarkTerminalPalette
    private var paletteController: TerminalSession? = null
    private var terminalTextSize = DEFAULT_TERMINAL_TEXT_SIZE
    private var terminalFontFamily = TerminalFontFamily.NYATERM
    private var terminalTypeface = resolveTerminalTypeface(terminalFontFamily)
    private var renderer = TerminalRenderer(textSizePixels(terminalTextSize), terminalTypeface)
    private val fontMetricsPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        typeface = terminalTypeface
        textSize = textSizePixels(terminalTextSize).toFloat()
    }
    private var topRow = 0
    private var scrollRemainder = 0f
    private val scroller = Scroller(context)
    private var flingLastY = 0
    private var flingAnchorX = 0f
    private var flingAnchorY = 0f
    private var flingUsesInteractiveBuffer = false
    private var softCtrlActive = false
    private var softAltActive = false
    private var onSoftModifierConsumed: () -> Unit = {}
    private var onTextSizeChange: (Int) -> Unit = {}
    private var onScrolledAwayFromBottomChanged: (Boolean) -> Unit = {}
    private var lastReportedScrolledAwayFromBottom = false
    private var lastScrollToBottomRequest = 0
    private var scaleTextSize = terminalTextSize.toFloat()
    var onExplainSelection: ((String) -> Unit)? = null
    private var selectionActive = false
    private var selectionStartX = NO_SELECTION
    private var selectionStartY = NO_SELECTION
    private var selectionEndX = NO_SELECTION
    private var selectionEndY = NO_SELECTION
    private var selectionActionMode: ActionMode? = null
    private val selectionHandles by lazy(LazyThreadSafetyMode.NONE) {
        TerminalSelectionHandles(
            hostView = this,
            pointProvider = ::selectionHandlePoint,
            onHandleMoved = ::updateSelectionHandle,
        )
    }

    private val scaleGestureDetector = ScaleGestureDetector(
        context,
        object : ScaleGestureDetector.SimpleOnScaleGestureListener() {
            override fun onScaleBegin(detector: ScaleGestureDetector): Boolean {
                if (selectionActive) stopTextSelection()
                scroller.forceFinished(true)
                scaleTextSize = terminalTextSize.toFloat()
                return true
            }

            override fun onScale(detector: ScaleGestureDetector): Boolean {
                scaleTextSize *= detector.scaleFactor
                val target = (scaleTextSize / TERMINAL_TEXT_SIZE_STEP)
                    .roundToInt()
                    .times(TERMINAL_TEXT_SIZE_STEP)
                    .coerceIn(MIN_TERMINAL_TEXT_SIZE, MAX_TERMINAL_TEXT_SIZE)
                setTerminalTextSize(target)
                return true
            }

            override fun onScaleEnd(detector: ScaleGestureDetector) {
                onTextSizeChange(terminalTextSize)
            }
        },
    )

    private val gestureDetector = GestureDetector(
        context,
        object : GestureDetector.SimpleOnGestureListener() {
            override fun onDown(e: MotionEvent): Boolean {
                if (!scroller.isFinished) scroller.forceFinished(true)
                scrollRemainder = 0f
                return true
            }

            override fun onSingleTapUp(e: MotionEvent): Boolean {
                if (selectionActive) {
                    stopTextSelection()
                    return true
                }
                return performClick()
            }

            override fun onScroll(
                e1: MotionEvent?,
                e2: MotionEvent,
                distanceX: Float,
                distanceY: Float,
            ): Boolean {
                if (selectionActive || scaleGestureDetector.isInProgress) return true
                scrollByPixels(distanceY, e2.x, e2.y)
                return true
            }

            override fun onFling(
                e1: MotionEvent?,
                e2: MotionEvent,
                velocityX: Float,
                velocityY: Float,
            ): Boolean {
                if (selectionActive || scaleGestureDetector.isInProgress) return true
                startFling(velocityY, e2.x, e2.y)
                return true
            }

            override fun onLongPress(e: MotionEvent) {
                if (scaleGestureDetector.isInProgress) return
                performHapticFeedback(HapticFeedbackConstants.LONG_PRESS)
                startTextSelection(e)
            }
        },
    )

    init {
        isFocusable = true
        isFocusableInTouchMode = true
        setBackgroundColor(DarkTerminalPalette.background.toArgb())
        isVerticalScrollBarEnabled = true
        importantForAutofill = IMPORTANT_FOR_AUTOFILL_NO
    }

    fun attach(newController: TerminalSession) {
        if (controller === newController) return
        stopTextSelection()
        scroller.forceFinished(true)
        controller?.detachFromView(this)
        controller = newController
        paletteController = null
        applyTerminalPalette()
        newController.attachToView(this)
        topRow = 0
        scrollRemainder = 0f
        if (lastReportedScrolledAwayFromBottom) {
            lastReportedScrolledAwayFromBottom = false
            onScrolledAwayFromBottomChanged(false)
        }
        updateTerminalSize()
        invalidate()
    }

    fun setTerminalTextSize(textSize: Int) {
        val normalized = textSize.coerceIn(MIN_TERMINAL_TEXT_SIZE, MAX_TERMINAL_TEXT_SIZE)
        if (normalized == terminalTextSize) return
        terminalTextSize = normalized
        val textSizePixels = textSizePixels(terminalTextSize)
        renderer = TerminalRenderer(textSizePixels, terminalTypeface)
        fontMetricsPaint.textSize = textSizePixels.toFloat()
        updateTerminalSize()
        invalidate()
    }

    fun setTerminalFontFamily(fontFamily: TerminalFontFamily) {
        if (fontFamily == terminalFontFamily) return
        terminalFontFamily = fontFamily
        terminalTypeface = resolveTerminalTypeface(fontFamily)
        val textSizePixels = textSizePixels(terminalTextSize)
        renderer = TerminalRenderer(textSizePixels, terminalTypeface)
        fontMetricsPaint.typeface = terminalTypeface
        fontMetricsPaint.textSize = textSizePixels.toFloat()
        updateTerminalSize()
        invalidate()
    }

    fun setTerminalPalette(palette: NyaTerminalPalette) {
        val changed = terminalPalette != palette
        terminalPalette = palette
        setBackgroundColor(palette.background.toArgb())
        if (changed || paletteController !== controller) {
            applyTerminalPalette()
            invalidate()
        }
    }

    fun setOnTextSizeChange(onChange: (Int) -> Unit) {
        onTextSizeChange = onChange
    }

    fun setOnScrolledAwayFromBottomChanged(onChange: (Boolean) -> Unit) {
        onScrolledAwayFromBottomChanged = onChange
    }

    fun requestScrollToBottom(request: Int) {
        if (request == lastScrollToBottomRequest) return
        lastScrollToBottomRequest = request
        scrollToBottom()
    }

    fun setSoftModifiers(
        ctrlActive: Boolean,
        altActive: Boolean,
        onConsumed: () -> Unit,
    ) {
        softCtrlActive = ctrlActive
        softAltActive = altActive
        onSoftModifierConsumed = onConsumed
    }

    private fun applyTerminalPalette() {
        val activeController = controller ?: return
        val foreground = terminalPalette.foreground.toArgb()
        val background = terminalPalette.background.toArgb()
        val cursor = terminalPalette.cursor.toArgb()
        val colors = activeController.emulator.mColors.mCurrentColors
        colors[TextStyle.COLOR_INDEX_FOREGROUND] = foreground
        colors[TextStyle.COLOR_INDEX_BACKGROUND] = background
        colors[TextStyle.COLOR_INDEX_CURSOR] = cursor
        val defaults = TerminalColors.COLOR_SCHEME.mDefaultColors
        // Snapshot must be taken before the first ANSI override below.
        val termuxAnsi = termuxDefaultAnsiColors
        for (index in 0 until ANSI_COLOR_COUNT) {
            val color = terminalPalette.ansi?.getOrNull(index)?.toArgb() ?: termuxAnsi[index]
            colors[index] = color
            defaults[index] = color
        }
        defaults[TextStyle.COLOR_INDEX_FOREGROUND] = foreground
        defaults[TextStyle.COLOR_INDEX_BACKGROUND] = background
        defaults[TextStyle.COLOR_INDEX_CURSOR] = cursor
        paletteController = activeController
    }

    override fun onAttachedToWindow() {
        super.onAttachedToWindow()
        controller?.attachToView(this)
        requestFocus()
        post {
            context.getSystemService(InputMethodManager::class.java)
                ?.restartInput(this)
        }
    }

    override fun onDetachedFromWindow() {
        selectionHandles.hide()
        selectionActionMode?.finish()
        controller?.detachFromView(this)
        super.onDetachedFromWindow()
    }

    override fun onDraw(canvas: Canvas) {
        super.onDraw(canvas)
        val emulator = controller?.emulator ?: return
        val history = emulator.screen.activeTranscriptRows
        val scrollCounter = emulator.getScrollCounter()
        if (scrollCounter > 0) {
            if (selectionActive || topRow != 0) {
                if (-topRow + scrollCounter > history) {
                    if (selectionActive) stopTextSelection()
                    topRow = -history
                } else {
                    topRow -= scrollCounter
                    if (selectionActive) {
                        selectionStartY -= scrollCounter
                        selectionEndY -= scrollCounter
                    }
                }
            }
            emulator.clearScrollCounter()
        }
        topRow = topRow.coerceIn(-history, 0)
        reportScrollbackState()

        val selection = selectionBounds()
        renderer.render(
            emulator,
            canvas,
            topRow,
            selection?.get(0) ?: NO_SELECTION,
            selection?.get(1) ?: NO_SELECTION,
            selection?.get(2) ?: NO_SELECTION,
            selection?.get(3) ?: NO_SELECTION,
        )
        if (selectionActive) selectionHandles.updatePositions()
    }

    override fun onSizeChanged(w: Int, h: Int, oldw: Int, oldh: Int) {
        super.onSizeChanged(w, h, oldw, oldh)
        updateTerminalSize()
    }

    override fun onCheckIsTextEditor(): Boolean = true

    override fun onCreateInputConnection(outAttrs: EditorInfo): InputConnection {
        // A terminal is not a password field. HyperOS/Xiaomi input methods use
        // visible-password input attributes as a signal to switch to their
        // security keyboard. Termux defaults to TYPE_NULL for terminal input.
        outAttrs.inputType = InputType.TYPE_NULL
        outAttrs.imeOptions = EditorInfo.IME_FLAG_NO_FULLSCREEN

        return object : BaseInputConnection(this, true) {
            override fun commitText(text: CharSequence?, newCursorPosition: Int): Boolean {
                super.commitText(text, newCursorPosition)
                flushEditableToTerminal()
                return true
            }

            override fun setComposingText(text: CharSequence?, newCursorPosition: Int): Boolean {
                // Keep composition inside the IME. This preserves CJK
                // composition while only committed text is sent to SSH.
                return super.setComposingText(text, newCursorPosition)
            }

            override fun finishComposingText(): Boolean {
                super.finishComposingText()
                flushEditableToTerminal()
                return true
            }

            override fun deleteSurroundingText(beforeLength: Int, afterLength: Int): Boolean {
                scrollToBottom()
                repeat(beforeLength.coerceAtLeast(0)) {
                    controller?.write(byteArrayOf(0x7f))
                }
                return super.deleteSurroundingText(beforeLength, afterLength)
            }

            override fun performEditorAction(actionCode: Int): Boolean {
                scrollToBottom()
                controller?.write("\r")
                return true
            }

            override fun sendKeyEvent(event: KeyEvent): Boolean {
                return this@NyaRemoteTerminalView.dispatchKeyEvent(event)
            }

            private fun flushEditableToTerminal() {
                val editable = editable ?: return
                if (editable.isEmpty()) return
                writeCommittedText(editable.toString())
                editable.clear()
            }
        }
    }

    override fun onKeyDown(keyCode: Int, event: KeyEvent): Boolean {
        val session = controller ?: return super.onKeyDown(keyCode, event)
        val emulator = session.emulator

        val sequence = when (keyCode) {
            KeyEvent.KEYCODE_ENTER -> "\r"
            KeyEvent.KEYCODE_DEL -> "\u007f"
            KeyEvent.KEYCODE_FORWARD_DEL -> "\u001b[3~"
            KeyEvent.KEYCODE_TAB -> "\t"
            KeyEvent.KEYCODE_ESCAPE -> "\u001b"
            KeyEvent.KEYCODE_DPAD_UP -> TerminalKeySequences.cursor('A', emulator.isCursorKeysApplicationMode)
            KeyEvent.KEYCODE_DPAD_DOWN -> TerminalKeySequences.cursor('B', emulator.isCursorKeysApplicationMode)
            KeyEvent.KEYCODE_DPAD_RIGHT -> TerminalKeySequences.cursor('C', emulator.isCursorKeysApplicationMode)
            KeyEvent.KEYCODE_DPAD_LEFT -> TerminalKeySequences.cursor('D', emulator.isCursorKeysApplicationMode)
            KeyEvent.KEYCODE_MOVE_HOME -> TerminalKeySequences.homeEnd('H')
            KeyEvent.KEYCODE_MOVE_END -> TerminalKeySequences.homeEnd('F')
            KeyEvent.KEYCODE_PAGE_UP -> TerminalKeySequences.page(5)
            KeyEvent.KEYCODE_PAGE_DOWN -> TerminalKeySequences.page(6)
            else -> null
        }
        if (sequence != null) {
            scrollToBottom()
            session.write(sequence)
            return true
        }

        if (event.isCtrlPressed && keyCode in KeyEvent.KEYCODE_A..KeyEvent.KEYCODE_Z) {
            val letter = 'A'.code + (keyCode - KeyEvent.KEYCODE_A)
            TerminalKeySequences.controlCodePoint(letter)?.let { controlCode ->
                scrollToBottom()
                session.write(byteArrayOf(controlCode.toByte()))
                return true
            }
        }

        val codePoint = event.unicodeChar
        if (codePoint != 0) {
            val text = String(Character.toChars(codePoint))
            if (softCtrlActive || softAltActive) {
                writeCommittedText(text)
            } else {
                scrollToBottom()
                session.write(if (event.isAltPressed) "\u001b$text" else text)
            }
            return true
        }
        return super.onKeyDown(keyCode, event)
    }

    private fun writeCommittedText(text: String) {
        val session = controller ?: return
        if (text.isEmpty()) return
        scrollToBottom()
        if (!softCtrlActive && !softAltActive) {
            session.write(text)
            return
        }

        session.write(TerminalKeySequences.applyModifiers(text, softCtrlActive, softAltActive))
        consumeSoftModifiers()
    }

    private fun consumeSoftModifiers() {
        if (!softCtrlActive && !softAltActive) return
        softCtrlActive = false
        softAltActive = false
        onSoftModifierConsumed()
    }

    private fun startTextSelection(event: MotionEvent) {
        val emulator = controller?.emulator ?: return
        val (column, row) = terminalPosition(event)
        val screen = emulator.screen
        var startX = column
        var endX = column

        if (screen.getSelectedText(column, row, column, row).isNotBlank()) {
            while (
                startX > 0 &&
                screen.getSelectedText(startX - 1, row, startX - 1, row).isNotBlank()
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
        context.getSystemService(InputMethodManager::class.java)
            ?.hideSoftInputFromWindow(windowToken, 0)
        showSelectionActionMode()
        selectionHandles.show()
        invalidate()
    }

    private fun terminalPosition(event: MotionEvent): Pair<Int, Int> {
        val emulator = controller?.emulator ?: return 0 to 0
        val history = emulator.screen.activeTranscriptRows
        val column = (event.x / renderer.fontWidth)
            .toInt()
            .coerceIn(0, emulator.mColumns - 1)
        val row = (
            ((event.y - terminalTopOffset()) /
                renderer.fontLineSpacing.coerceAtLeast(1)).toInt() + topRow
        )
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
            y = (
                terminalTopOffset() +
                    (row - topRow + 1) * lineHeight
            ).toFloat(),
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
                y >= height - lineHeight * 0.5f && topRow < 0 ->
                    scrollTranscript(1)
            }
        }

        val rawColumn = if (isStart) {
            (x / renderer.fontWidth).toInt()
        } else {
            ceil(x / renderer.fontWidth).toInt() - 1
        }
        val row = (
            ((y - terminalTopOffset()) / lineHeight).toInt() + topRow
        ).coerceIn(-history, emulator.mRows - 1)
        val column = validSelectionColumn(
            row = row,
            column = rawColumn.coerceIn(0, emulator.mColumns - 1),
        )

        if (isStart) {
            val crossesEnd =
                row > selectionEndY ||
                    (row == selectionEndY && column > selectionEndX)
            if (crossesEnd) {
                selectionStartX = selectionEndX
                selectionStartY = selectionEndY
            } else {
                selectionStartX = column
                selectionStartY = row
            }
        } else {
            val crossesStart =
                row < selectionStartY ||
                    (row == selectionStartY && column < selectionStartX)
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
            val codePoint = if (Character.isHighSurrogate(first) && index + 1 < line.length) {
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

    private fun selectionBounds(): IntArray? {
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
        selectionActionMode = startActionMode(
            object : ActionMode.Callback2() {
                override fun onCreateActionMode(mode: ActionMode, menu: Menu): Boolean {
                    menu.add(
                        0,
                        android.R.id.copy,
                        0,
                        context.getString(android.R.string.copy),
                    ).setShowAsAction(MenuItem.SHOW_AS_ACTION_IF_ROOM)
                    menu.add(
                        0,
                        android.R.id.paste,
                        1,
                        context.getString(android.R.string.paste),
                    ).apply {
                        isEnabled = context.getSystemService(ClipboardManager::class.java)
                            ?.hasPrimaryClip() == true
                        setShowAsAction(MenuItem.SHOW_AS_ACTION_IF_ROOM)
                    }
                    menu.add(
                        0,
                        android.R.id.selectAll,
                        2,
                        context.getString(android.R.string.selectAll),
                    ).setShowAsAction(MenuItem.SHOW_AS_ACTION_NEVER)
                    if (onExplainSelection != null) menu.add(0, com.nyakang.nyaterm.R.id.terminal_explain_selection, 3, context.getString(com.nyakang.nyaterm.R.string.agent_explain_selection))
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
                    val left = if (sameRow) {
                        (selection[2] * renderer.fontWidth).roundToInt()
                    } else {
                        0
                    }
                    val right = if (sameRow) {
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
        context.getSystemService(ClipboardManager::class.java)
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

    private fun stopTextSelection() {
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

    override fun onTouchEvent(event: MotionEvent): Boolean {
        if (event.actionMasked == MotionEvent.ACTION_DOWN) {
            requestFocus()
        }

        val scaleHandled = scaleGestureDetector.onTouchEvent(event)
        val gestureHandled = gestureDetector.onTouchEvent(event)

        if (event.actionMasked == MotionEvent.ACTION_UP || event.actionMasked == MotionEvent.ACTION_CANCEL) {
            scrollRemainder = 0f
        }
        return scaleHandled || gestureHandled || super.onTouchEvent(event)
    }

    override fun performClick(): Boolean {
        super.performClick()
        requestFocus()
        context.getSystemService(InputMethodManager::class.java)
            ?.showSoftInput(this, InputMethodManager.SHOW_IMPLICIT)
        return true
    }

    override fun computeScroll() {
        if (!scroller.computeScrollOffset()) return
        val nextY = scroller.currY
        if (flingUsesInteractiveBuffer) {
            val deltaRows = nextY - flingLastY
            if (deltaRows != 0) {
                scrollRows(deltaRows, flingAnchorX, flingAnchorY)
            }
        } else {
            val emulator = controller?.emulator
            if (emulator != null) {
                val history = emulator.screen.activeTranscriptRows
                val nextTopRow = nextY.coerceIn(-history, 0)
                if (nextTopRow != topRow) {
                    topRow = nextTopRow
                    reportScrollbackState()
                    awakenScrollBars()
                    invalidate()
                }
            }
        }
        flingLastY = nextY
        postInvalidateOnAnimation()
    }

    override fun onGenericMotionEvent(event: MotionEvent): Boolean {
        if (
            event.action == MotionEvent.ACTION_SCROLL &&
            event.isFromSource(InputDevice.SOURCE_MOUSE)
        ) {
            val axis = event.getAxisValue(MotionEvent.AXIS_VSCROLL)
            if (axis != 0f) {
                scrollRows(if (axis > 0f) -MOUSE_WHEEL_ROWS else MOUSE_WHEEL_ROWS, event.x, event.y)
                return true
            }
        }
        return super.onGenericMotionEvent(event)
    }

    override fun computeVerticalScrollRange(): Int {
        val emulator = controller?.emulator ?: return 1
        return emulator.screen.activeRows
    }

    override fun computeVerticalScrollExtent(): Int {
        return controller?.emulator?.mRows ?: 1
    }

    override fun computeVerticalScrollOffset(): Int {
        val emulator = controller?.emulator ?: return 0
        return emulator.screen.activeRows + topRow - emulator.mRows
    }

    private fun scrollByPixels(distanceY: Float, x: Float, y: Float) {
        val lineHeight = renderer.fontLineSpacing.coerceAtLeast(1).toFloat()
        val distance = distanceY + scrollRemainder
        val rows = (distance / lineHeight).toInt()
        scrollRemainder = distance - rows * lineHeight
        if (rows != 0) {
            scrollRows(rows, x, y)
        }
    }

    private fun startFling(velocityY: Float, x: Float, y: Float) {
        val emulator = controller?.emulator ?: return
        val history = emulator.screen.activeTranscriptRows
        val interactiveBuffer = emulator.isMouseTrackingActive || emulator.isAlternateBufferActive
        if (!interactiveBuffer && history <= 0) return
        val flingVelocity = -(velocityY * TERMUX_FLING_SCALE).toInt()
        if (flingVelocity == 0) return
        scroller.forceFinished(true)
        flingAnchorX = x
        flingAnchorY = y
        flingUsesInteractiveBuffer = interactiveBuffer

        if (interactiveBuffer) {
            val range = (emulator.mRows / 2).coerceAtLeast(1)
            flingLastY = 0
            scroller.fling(
                0,
                0,
                0,
                flingVelocity,
                0,
                0,
                -range,
                range,
            )
        } else {
            flingLastY = topRow
            scroller.fling(
                0,
                topRow,
                0,
                flingVelocity,
                0,
                0,
                -history,
                0,
            )
        }
        postInvalidateOnAnimation()
    }

    private fun scrollRows(rowsDown: Int, x: Float, y: Float) {
        if (rowsDown == 0) return
        val session = controller ?: return
        val emulator = session.emulator
        val up = rowsDown < 0
        val amount = abs(rowsDown)
        if (!emulator.isMouseTrackingActive && !emulator.isAlternateBufferActive) {
            scrollTranscript(if (up) -amount else amount)
            return
        }
        repeat(amount) {
            when {
                emulator.isMouseTrackingActive -> {
                    val column = (x / renderer.fontWidth)
                        .toInt()
                        .coerceIn(0, emulator.mColumns - 1) + 1
                    val row = (
                        ((y - terminalTopOffset()) /
                            renderer.fontLineSpacing.coerceAtLeast(1)).toInt()
                    ).coerceIn(0, emulator.mRows - 1) + 1
                    emulator.sendMouseEvent(
                        if (up) TerminalEmulator.MOUSE_WHEELUP_BUTTON
                        else TerminalEmulator.MOUSE_WHEELDOWN_BUTTON,
                        column,
                        row,
                        true,
                    )
                }

                emulator.isAlternateBufferActive -> {
                    session.write(
                        TerminalKeySequences.cursor(
                            suffix = if (up) 'A' else 'B',
                            applicationMode = emulator.isCursorKeysApplicationMode,
                        )
                    )
                }
            }
        }
    }

    private fun scrollTranscript(deltaRows: Int) {
        val emulator = controller?.emulator ?: return
        val history = emulator.screen.activeTranscriptRows
        val nextTopRow = (topRow + deltaRows).coerceIn(-history, 0)
        if (nextTopRow == topRow) return
        topRow = nextTopRow
        reportScrollbackState()
        awakenScrollBars()
        invalidate()
    }

    private fun scrollToBottom() {
        if (topRow == 0 && scroller.isFinished) {
            reportScrollbackState()
            return
        }
        scroller.forceFinished(true)
        scrollRemainder = 0f
        topRow = 0
        reportScrollbackState()
        awakenScrollBars()
        invalidate()
    }

    private fun reportScrollbackState() {
        val scrolledAway = topRow != 0
        if (scrolledAway == lastReportedScrolledAwayFromBottom) return
        lastReportedScrolledAwayFromBottom = scrolledAway
        onScrolledAwayFromBottomChanged(scrolledAway)
    }

    private fun updateTerminalSize() {
        if (width <= 0 || height <= 0) return
        val session = controller ?: return
        val cellWidth = renderer.fontWidth.toInt().coerceAtLeast(1)
        val cellHeight = terminalLineHeight()
        val columns = (width / cellWidth).coerceAtLeast(MIN_TERMINAL_DIMENSION)
        val rows = ((height - terminalTopOffset()) / cellHeight)
            .coerceAtLeast(MIN_TERMINAL_DIMENSION)
        session.resize(columns, rows, cellWidth, cellHeight)
    }

    private fun terminalTopOffset(): Int =
        terminalLineHeight() + ceil(fontMetricsPaint.ascent().toDouble()).toInt()

    private fun terminalLineHeight(): Int =
        renderer.fontLineSpacing.coerceAtLeast(1)

    private fun textSizePixels(textSizeSp: Int): Int =
        TypedValue.applyDimension(
            TypedValue.COMPLEX_UNIT_SP,
            textSizeSp.toFloat(),
            resources.displayMetrics,
        ).roundToInt().coerceAtLeast(1)

    private fun resolveTerminalTypeface(fontFamily: TerminalFontFamily): Typeface =
        when (fontFamily) {
            TerminalFontFamily.NYATERM -> runCatching {
                resources.getFont(R.font.jetbrains_mono_nerd_font_mono_regular)
            }.getOrDefault(Typeface.MONOSPACE)
            TerminalFontFamily.SYSTEM -> Typeface.MONOSPACE
        }

    private companion object {
        const val NO_SELECTION = -1
        const val MIN_TERMINAL_DIMENSION = 4
        const val TERMUX_FLING_SCALE = 0.25f
        const val MOUSE_WHEEL_ROWS = 3
        const val TERMINAL_TEXT_SIZE_STEP = 2
        const val ANSI_COLOR_COUNT = 16
    }
}

/**
 * Termux's built-in ANSI 0–15 colors, captured before any palette overrides them.
 * [TerminalColors.COLOR_SCHEME] is process-global, so this lets palettes without
 * custom ANSI colors restore the originals.
 */
private val termuxDefaultAnsiColors: IntArray by lazy(LazyThreadSafetyMode.NONE) {
    TerminalColors.COLOR_SCHEME.mDefaultColors.copyOfRange(0, 16)
}
