package com.quickserveradmin.terminal

enum class TerminalKey(val label: String) {
    ESCAPE("ESC"),
    TAB("TAB"),
    UP("↑"),
    DOWN("↓"),
    LEFT("←"),
    RIGHT("→"),
    HOME("HOME"),
    END("END"),
    PAGE_UP("PGUP"),
    PAGE_DOWN("PGDN"),
    DELETE("DEL"),
    ENTER("⏎"),
    BACKSPACE("⌫");

    fun sequence(applicationCursorKeys: Boolean): String {
        val prefix = if (applicationCursorKeys) "\u001bO" else "\u001b["
        return when (this) {
            ESCAPE -> "\u001b"
            TAB -> "\t"
            UP -> prefix + "A"
            DOWN -> prefix + "B"
            RIGHT -> prefix + "C"
            LEFT -> prefix + "D"
            HOME -> prefix + "H"
            END -> prefix + "F"
            PAGE_UP -> "\u001b[5~"
            PAGE_DOWN -> "\u001b[6~"
            DELETE -> "\u001b[3~"
            ENTER -> "\r"
            BACKSPACE -> "\u007f"
        }
    }
}

fun controlCharacter(c: Char): String? {
    val upper = c.uppercaseChar()
    return when {
        upper in '@'..'_' -> (upper.code - 64).toChar().toString()
        c == ' ' -> "\u0000"
        c == '?' -> "\u007f"
        else -> null
    }
}
