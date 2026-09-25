package com.nyakang.nyaterm.core.terminal

internal object TerminalKeySequences {
    fun applyModifiers(
        text: String,
        ctrl: Boolean,
        alt: Boolean,
    ): String {
        if (text.isEmpty()) return text

        val firstCodePoint = text.codePointAt(0)
        val firstLength = Character.charCount(firstCodePoint)
        val firstText = if (ctrl) {
            controlCodePoint(firstCodePoint)
                ?.let { String(Character.toChars(it)) }
                ?: text.substring(0, firstLength)
        } else {
            text.substring(0, firstLength)
        }
        val modifiedFirst = if (alt) "\u001b$firstText" else firstText

        return if (firstLength < text.length) {
            modifiedFirst + text.substring(firstLength)
        } else {
            modifiedFirst
        }
    }

    fun controlCodePoint(codePoint: Int): Int? {
        val normalized = when (codePoint) {
            in 'a'.code..'z'.code -> codePoint - 'a'.code + 'A'.code
            else -> codePoint
        }
        return when {
            normalized == '/'.code -> 0x1f
            normalized in '@'.code..'_'.code -> normalized xor 0x40
            normalized == '?'.code -> 0x7f
            else -> null
        }
    }

    fun cursor(
        suffix: Char,
        applicationMode: Boolean,
        ctrl: Boolean = false,
        alt: Boolean = false,
    ): String {
        val modifier = modifierParameter(ctrl, alt)
        return if (modifier != null) {
            "\u001b[1;${modifier}$suffix"
        } else {
            (if (applicationMode) "\u001bO" else "\u001b[") + suffix
        }
    }

    fun homeEnd(
        suffix: Char,
        ctrl: Boolean = false,
        alt: Boolean = false,
    ): String {
        val modifier = modifierParameter(ctrl, alt)
        return if (modifier != null) {
            "\u001b[1;${modifier}$suffix"
        } else {
            "\u001b[$suffix"
        }
    }

    fun page(
        pageCode: Int,
        ctrl: Boolean = false,
        alt: Boolean = false,
    ): String {
        val modifier = modifierParameter(ctrl, alt)
        return if (modifier != null) {
            "\u001b[${pageCode};${modifier}~"
        } else {
            "\u001b[${pageCode}~"
        }
    }

    private fun modifierParameter(ctrl: Boolean, alt: Boolean): Int? = when {
        ctrl && alt -> 7
        ctrl -> 5
        alt -> 3
        else -> null
    }
}
