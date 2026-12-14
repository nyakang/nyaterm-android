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

    fun extra(key: String, application: Boolean, ctrl: Boolean, alt: Boolean, shift: Boolean): String {
        val arrows = "↑↓→←"
        val fn = key.removePrefix("F").toIntOrNull()
        val code = when (key) {
            "INS" -> 2
            "DEL" -> 3
            "PGUP" -> 5
            "PGDN" -> 6
            else -> if (fn != null && fn in 5..12) listOf(15, 17, 18, 19, 20, 21, 23, 24)[fn - 5] else null
        }
        val mod = (modifierParameter(ctrl, alt) ?: 1) + if (shift) 1 else 0
        if (code != null) return if (mod == 1) page(code) else "\u001b[$code;${mod}~"
        val suffix = when {
            key in arrows -> "ABCD"[arrows.indexOf(key)]
            key == "HOME" -> 'H'
            key == "END" -> 'F'
            fn != null && fn in 1..4 -> "PQRS"[fn - 1]
            else -> null
        }
        if (suffix != null) {
            if (mod != 1) return "\u001b[1;$mod$suffix"
            return cursor(suffix, fn != null || (key in arrows && application))
        }
        if (key == "TAB" && shift) return "\u001b[Z"
        val literal = when (key) {
            "ESC" -> "\u001b"
            "TAB" -> "\t"
            "ENTER" -> "\r"
            "BS" -> "\u007f"
            else -> if (shift) key.uppercase() else key
        }
        return applyModifiers(literal, ctrl, alt)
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
