package com.nyakang.nyaterm.ui.terminal

import android.content.Context
import android.graphics.Canvas
import android.graphics.Paint
import android.graphics.Typeface
import android.util.TypedValue
import android.view.GestureDetector
import android.view.HapticFeedbackConstants
import android.view.InputDevice
import android.view.KeyEvent
import android.view.MotionEvent
import android.view.ScaleGestureDetector
import android.view.View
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
import com.termux.view.TerminalRenderer
import kotlin.math.abs
import kotlin.math.ceil
import kotlin.math.roundToInt

internal class NyaRemoteTerminalView(context: Context) : View(context) {
    private var controller: TerminalSession? = null
    private var terminalPalette = DarkTerminalPalette
    private var paletteController: TerminalSession? = null
    private var terminalTextSize = DEFAULT_TERMINAL_TEXT_SIZE
    private var terminalFontFamily = TerminalFontFamily.NYATERM
    private var terminalTypeface = resolveTerminalTypeface(terminalFontFamily)
    private var renderer = TerminalRenderer(textSizePixels(terminalTextSize), terminalTypeface)
    private val fontMetricsPaint =
        Paint(Paint.ANTI_ALIAS_FLAG).apply {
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
    private var onTextSizeChange: (Int) -> Unit = {}
    private var onScrolledAwayFromBottomChanged: (Boolean) -> Unit = {}
    private var lastReportedScrolledAwayFromBottom = false
    private var lastScrollToBottomRequest = 0
    private var scaleTextSize = terminalTextSize.toFloat()
    var onExplainSelection: ((String) -> Unit)? = null
    private val inputController = TerminalInputController(this, { controller }, ::scrollToBottom)
    private val selectionController =
        TerminalSelectionController(
            this,
            { controller },
            { renderer },
            { topRow },
            ::terminalTopOffset,
            ::scrollTranscript,
            ::scrollToBottom,
            { onExplainSelection },
        )
    private val selectionActive
        get() = selectionController.selectionActive

    private val scaleGestureDetector =
        ScaleGestureDetector(
            context,
            object : ScaleGestureDetector.SimpleOnScaleGestureListener() {
                override fun onScaleBegin(detector: ScaleGestureDetector): Boolean {
                    if (selectionActive) selectionController.stopTextSelection()
                    scroller.forceFinished(true)
                    scaleTextSize = terminalTextSize.toFloat()
                    return true
                }

                override fun onScale(detector: ScaleGestureDetector): Boolean {
                    scaleTextSize *= detector.scaleFactor
                    val target =
                        (scaleTextSize / TERMINAL_TEXT_SIZE_STEP)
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

    private val gestureDetector =
        GestureDetector(
            context,
            object : GestureDetector.SimpleOnGestureListener() {
                override fun onDown(e: MotionEvent): Boolean {
                    if (!scroller.isFinished) scroller.forceFinished(true)
                    scrollRemainder = 0f
                    return true
                }

                override fun onSingleTapUp(e: MotionEvent): Boolean {
                    if (selectionActive) {
                        selectionController.stopTextSelection()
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
                    selectionController.startTextSelection(e)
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
        selectionController.stopTextSelection()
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

    fun setSoftModifiers(ctrlActive: Boolean, altActive: Boolean, onConsumed: () -> Unit) =
        inputController.setSoftModifiers(ctrlActive, altActive, onConsumed)

    private fun applyTerminalPalette() {
        val active = controller ?: return
        applyTerminalColors(active, terminalPalette)
        paletteController = active
    }

    override fun onAttachedToWindow() {
        super.onAttachedToWindow()
        controller?.attachToView(this)
        requestFocus()
        post {
            context.getSystemService(InputMethodManager::class.java)?.restartInput(this)
        }
    }

    override fun onDetachedFromWindow() {
        selectionController.detach()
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
                    if (selectionActive) selectionController.stopTextSelection()
                    topRow = -history
                } else {
                    topRow -= scrollCounter
                    if (selectionActive) {
                        selectionController.shiftRows(scrollCounter)
                    }
                }
            }
            emulator.clearScrollCounter()
        }
        topRow = topRow.coerceIn(-history, 0)
        reportScrollbackState()

        val selection = selectionController.selectionBounds()
        renderer.render(
            emulator,
            canvas,
            topRow,
            selection?.get(0) ?: NO_SELECTION,
            selection?.get(1) ?: NO_SELECTION,
            selection?.get(2) ?: NO_SELECTION,
            selection?.get(3) ?: NO_SELECTION,
        )
        selectionController.updatePositions()
    }

    override fun onSizeChanged(w: Int, h: Int, oldw: Int, oldh: Int) {
        super.onSizeChanged(w, h, oldw, oldh)
        updateTerminalSize()
    }

    override fun onCheckIsTextEditor(): Boolean = true

    override fun onCreateInputConnection(outAttrs: EditorInfo): InputConnection =
        inputController.createInputConnection(outAttrs)

    override fun onKeyDown(keyCode: Int, event: KeyEvent): Boolean =
        inputController.onKeyDown(keyCode, event) || super.onKeyDown(keyCode, event)

    override fun onTouchEvent(event: MotionEvent): Boolean {
        if (event.actionMasked == MotionEvent.ACTION_DOWN) {
            requestFocus()
        }

        val scaleHandled = scaleGestureDetector.onTouchEvent(event)
        val gestureHandled = gestureDetector.onTouchEvent(event)

        if (
            event.actionMasked == MotionEvent.ACTION_UP ||
                event.actionMasked == MotionEvent.ACTION_CANCEL
        ) {
            scrollRemainder = 0f
        }
        return scaleHandled || gestureHandled || super.onTouchEvent(event)
    }

    override fun performClick(): Boolean {
        super.performClick()
        requestFocus()
        context
            .getSystemService(InputMethodManager::class.java)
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
                    val column =
                        (x / renderer.fontWidth).toInt().coerceIn(0, emulator.mColumns - 1) + 1
                    val row =
                        (((y - terminalTopOffset()) / renderer.fontLineSpacing.coerceAtLeast(1))
                                .toInt())
                            .coerceIn(0, emulator.mRows - 1) + 1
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
        val rows =
            ((height - terminalTopOffset()) / cellHeight).coerceAtLeast(MIN_TERMINAL_DIMENSION)
        session.resize(columns, rows, cellWidth, cellHeight)
    }

    private fun terminalTopOffset(): Int =
        terminalLineHeight() + ceil(fontMetricsPaint.ascent().toDouble()).toInt()

    private fun terminalLineHeight(): Int = renderer.fontLineSpacing.coerceAtLeast(1)

    private fun textSizePixels(textSizeSp: Int): Int =
        TypedValue.applyDimension(
                TypedValue.COMPLEX_UNIT_SP,
                textSizeSp.toFloat(),
                resources.displayMetrics,
            )
            .roundToInt()
            .coerceAtLeast(1)

    private fun resolveTerminalTypeface(fontFamily: TerminalFontFamily): Typeface =
        when (fontFamily) {
            TerminalFontFamily.NYATERM ->
                runCatching {
                        resources.getFont(R.font.jetbrains_mono_nerd_font_mono_regular)
                    }
                    .getOrDefault(Typeface.MONOSPACE)
            TerminalFontFamily.SYSTEM -> Typeface.MONOSPACE
        }

    private companion object {
        const val NO_SELECTION = -1
        const val MIN_TERMINAL_DIMENSION = 4
        const val TERMUX_FLING_SCALE = 0.25f
        const val MOUSE_WHEEL_ROWS = 3
        const val TERMINAL_TEXT_SIZE_STEP = 2
    }
}

/**
 * Termux's built-in ANSI 0–15 colors, captured before any palette overrides them.
 * [TerminalColors.COLOR_SCHEME] is process-global, so this lets palettes without custom ANSI colors
 * restore the originals.
 */
