package com.nyakang.nyaterm.ui.terminal

import android.text.InputType
import android.view.KeyEvent
import android.view.View
import android.view.inputmethod.BaseInputConnection
import android.view.inputmethod.EditorInfo
import android.view.inputmethod.InputConnection
import com.nyakang.nyaterm.core.terminal.TerminalKeySequences
import com.nyakang.nyaterm.core.terminal.TerminalSession

/** Keyboard and IME state is independent of terminal rendering and selection. */
internal class TerminalInputController(
    private val hostView: View,
    private val sessionProvider: () -> TerminalSession?,
    private val scrollToBottom: () -> Unit,
) {
    private val controller
        get() = sessionProvider()

    private var softCtrlActive = false
    private var softAltActive = false
    private var onSoftModifierConsumed: () -> Unit = {}

    fun setSoftModifiers(
        ctrlActive: Boolean,
        altActive: Boolean,
        onConsumed: () -> Unit,
    ) {
        softCtrlActive = ctrlActive
        softAltActive = altActive
        onSoftModifierConsumed = onConsumed
    }

    fun createInputConnection(outAttrs: EditorInfo): InputConnection {
        // A terminal is not a password field. HyperOS/Xiaomi input methods use
        // visible-password input attributes as a signal to switch to their
        // security keyboard. Termux defaults to TYPE_NULL for terminal input.
        outAttrs.inputType = InputType.TYPE_NULL
        outAttrs.imeOptions = EditorInfo.IME_FLAG_NO_FULLSCREEN

        return object : BaseInputConnection(hostView, true) {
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
                return hostView.dispatchKeyEvent(event)
            }

            private fun flushEditableToTerminal() {
                val editable = editable ?: return
                if (editable.isEmpty()) return
                writeCommittedText(editable.toString())
                editable.clear()
            }
        }
    }

    fun onKeyDown(keyCode: Int, event: KeyEvent): Boolean {
        val session = controller ?: return false
        val emulator = session.emulator

        val sequence =
            when (keyCode) {
                KeyEvent.KEYCODE_ENTER -> "\r"
                KeyEvent.KEYCODE_DEL -> "\u007f"
                KeyEvent.KEYCODE_FORWARD_DEL -> "\u001b[3~"
                KeyEvent.KEYCODE_TAB -> "\t"
                KeyEvent.KEYCODE_ESCAPE -> "\u001b"
                KeyEvent.KEYCODE_DPAD_UP ->
                    TerminalKeySequences.cursor('A', emulator.isCursorKeysApplicationMode)
                KeyEvent.KEYCODE_DPAD_DOWN ->
                    TerminalKeySequences.cursor('B', emulator.isCursorKeysApplicationMode)
                KeyEvent.KEYCODE_DPAD_RIGHT ->
                    TerminalKeySequences.cursor('C', emulator.isCursorKeysApplicationMode)
                KeyEvent.KEYCODE_DPAD_LEFT ->
                    TerminalKeySequences.cursor('D', emulator.isCursorKeysApplicationMode)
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
        return false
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
}
