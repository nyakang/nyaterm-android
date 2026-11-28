package com.nyakang.nyaterm.ui.terminal

import android.annotation.SuppressLint
import android.graphics.Canvas
import android.graphics.drawable.Drawable
import android.view.Gravity
import android.view.MotionEvent
import android.view.View
import android.view.WindowManager
import android.widget.PopupWindow
import com.nyakang.nyaterm.R
import kotlin.math.roundToInt

internal data class TerminalSelectionHandlePoint(
    val x: Float,
    val y: Float,
)

internal class TerminalSelectionHandles(
    private val hostView: View,
    private val pointProvider: (isStart: Boolean) -> TerminalSelectionHandlePoint?,
    private val onHandleMoved: (isStart: Boolean, x: Float, y: Float) -> Unit,
) {
    private val startHandle = TerminalSelectionHandleView(
        hostView = hostView,
        isStart = true,
        drawable = checkNotNull(
            hostView.context.getDrawable(R.drawable.terminal_text_select_handle_left_material),
        ),
        hotspotFraction = 0.75f,
        onHandleMoved = onHandleMoved,
    )
    private val endHandle = TerminalSelectionHandleView(
        hostView = hostView,
        isStart = false,
        drawable = checkNotNull(
            hostView.context.getDrawable(R.drawable.terminal_text_select_handle_right_material),
        ),
        hotspotFraction = 0.25f,
        onHandleMoved = onHandleMoved,
    )

    fun show() {
        updatePositions()
    }

    fun hide() {
        startHandle.hide()
        endHandle.hide()
    }

    fun updatePositions() {
        val start = pointProvider(true)
        val end = pointProvider(false)
        if (start == null || end == null) {
            hide()
            return
        }
        startHandle.positionAt(start.x, start.y)
        endHandle.positionAt(end.x, end.y)
    }
}

@SuppressLint("ViewConstructor", "ClickableViewAccessibility")
private class TerminalSelectionHandleView(
    private val hostView: View,
    private val isStart: Boolean,
    private val drawable: Drawable,
    hotspotFraction: Float,
    private val onHandleMoved: (isStart: Boolean, x: Float, y: Float) -> Unit,
) : View(hostView.context) {
    private val handleWidth = drawable.intrinsicWidth.coerceAtLeast(1)
    private val handleHeight = drawable.intrinsicHeight.coerceAtLeast(1)
    private val hotspotX = handleWidth * hotspotFraction
    private val touchOffsetY = -handleHeight * 0.3f
    private val hostLocation = IntArray(2)
    private var popup: PopupWindow? = null
    private var pointX = 0f
    private var pointY = 0f
    private var dragging = false
    private var touchToAnchorX = 0f
    private var touchToAnchorY = 0f

    init {
        isClickable = true
    }

    fun positionAt(x: Float, y: Float) {
        pointX = x
        pointY = y

        if (!dragging && (x < 0f || x > hostView.width || y < 0f || y > hostView.height)) {
            hide()
            return
        }

        val popup = ensurePopup()
        hostView.getLocationInWindow(hostLocation)
        val windowX = (hostLocation[0] + pointX - hotspotX).roundToInt()
        val windowY = (hostLocation[1] + pointY).roundToInt()
        if (popup.isShowing) {
            popup.update(windowX, windowY, handleWidth, handleHeight)
        } else if (hostView.windowToken != null) {
            popup.showAtLocation(hostView, Gravity.NO_GRAVITY, windowX, windowY)
        }
    }

    fun hide() {
        dragging = false
        popup?.dismiss()
    }

    private fun ensurePopup(): PopupWindow {
        popup?.let { return it }
        return PopupWindow(
            hostView.context,
            null,
            android.R.attr.textSelectHandleWindowStyle,
        ).apply {
            isSplitTouchEnabled = true
            isClippingEnabled = false
            width = handleWidth
            height = handleHeight
            setBackgroundDrawable(null)
            animationStyle = 0
            windowLayoutType = WindowManager.LayoutParams.TYPE_APPLICATION_SUB_PANEL
            contentView = this@TerminalSelectionHandleView
        }.also { popup = it }
    }

    override fun onDraw(canvas: Canvas) {
        super.onDraw(canvas)
        drawable.setBounds(0, 0, handleWidth, handleHeight)
        drawable.draw(canvas)
    }

    override fun onMeasure(widthMeasureSpec: Int, heightMeasureSpec: Int) {
        setMeasuredDimension(handleWidth, handleHeight)
    }

    override fun onTouchEvent(event: MotionEvent): Boolean {
        when (event.actionMasked) {
            MotionEvent.ACTION_DOWN -> {
                hostView.getLocationOnScreen(hostLocation)
                val anchorRawX = hostLocation[0] + pointX
                val anchorRawY = hostLocation[1] + pointY
                touchToAnchorX = event.rawX - anchorRawX
                touchToAnchorY = event.rawY - anchorRawY
                dragging = true
                return true
            }

            MotionEvent.ACTION_MOVE -> {
                hostView.getLocationOnScreen(hostLocation)
                val localX = event.rawX - touchToAnchorX - hostLocation[0]
                val localY =
                    event.rawY - touchToAnchorY - hostLocation[1] + touchOffsetY
                onHandleMoved(isStart, localX, localY)
                return true
            }

            MotionEvent.ACTION_UP -> {
                dragging = false
                performClick()
                return true
            }

            MotionEvent.ACTION_CANCEL -> {
                dragging = false
                return true
            }
        }
        return true
    }

    override fun performClick(): Boolean {
        super.performClick()
        return true
    }
}
