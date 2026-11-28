package com.nyakang.nyaterm.ui.terminal

enum class TerminalExtraKeyHeight(val persistedValue: String, val dp: Int) {
    COMPACT("compact", 33),
    STANDARD("standard", 36),
    COMFORTABLE("comfortable", 48);

    companion object {
        fun resolve(value: String?, legacyCompact: Boolean): TerminalExtraKeyHeight =
            if (value == null) {
                if (legacyCompact) COMPACT else STANDARD
            } else entries.firstOrNull { it.persistedValue == value } ?: STANDARD
    }
}
