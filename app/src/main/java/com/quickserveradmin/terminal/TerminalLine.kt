package com.quickserveradmin.terminal

import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.AnnotatedString
import androidx.compose.ui.text.SpanStyle
import androidx.compose.ui.text.font.FontStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextDecoration
import androidx.compose.ui.text.withStyle

internal class TerminalLine(val cols: Int) {
    val codePoints = IntArray(cols) { ' '.code }
    val fg = IntArray(cols) { Palette.DEFAULT }
    val bg = IntArray(cols) { Palette.DEFAULT }
    val flags = IntArray(cols)

    fun clear(from: Int, to: Int, background: Int) {
        for (i in from.coerceAtLeast(0) until to.coerceAtMost(cols)) {
            codePoints[i] = ' '.code
            fg[i] = Palette.DEFAULT
            bg[i] = background
            flags[i] = 0
        }
    }

    fun copyCell(from: Int, to: Int) {
        codePoints[to] = codePoints[from]
        fg[to] = fg[from]
        bg[to] = bg[from]
        flags[to] = flags[from]
    }

    fun resized(newCols: Int): TerminalLine {
        val line = TerminalLine(newCols)
        val count = minOf(cols, newCols)
        codePoints.copyInto(line.codePoints, 0, 0, count)
        fg.copyInto(line.fg, 0, 0, count)
        bg.copyInto(line.bg, 0, 0, count)
        flags.copyInto(line.flags, 0, 0, count)
        return line
    }

    fun toAnnotatedString(cursorCol: Int = -1): AnnotatedString {
        var end = cols
        while (end > 0 && isBlank(end - 1)) end--
        if (cursorCol >= 0) end = maxOf(end, cursorCol + 1).coerceAtMost(cols)

        return androidx.compose.ui.text.buildAnnotatedString {
            var start = 0
            while (start < end) {
                var runEnd = start + 1
                while (runEnd < end && sameStyle(start, runEnd, cursorCol)) runEnd++
                val text = StringBuilder()
                for (i in start until runEnd) text.appendCodePoint(codePoints[i])
                val style = styleAt(start, start == cursorCol)
                if (style == null) append(text.toString()) else withStyle(style) { append(text.toString()) }
                start = runEnd
            }
        }
    }

    private fun isBlank(i: Int) =
        codePoints[i] == ' '.code && bg[i] == Palette.DEFAULT && flags[i] and TerminalEmulator.INVERSE == 0

    private fun sameStyle(a: Int, b: Int, cursorCol: Int) =
        a != cursorCol && b != cursorCol && fg[a] == fg[b] && bg[a] == bg[b] && flags[a] == flags[b]

    private fun styleAt(i: Int, isCursor: Boolean): SpanStyle? {
        val f = flags[i]
        var foreground = fg[i]
        var background = bg[i]
        if ((f and TerminalEmulator.INVERSE != 0) xor isCursor) {
            val resolvedFg = if (foreground == Palette.DEFAULT) Palette.DEFAULT_FOREGROUND else foreground
            val resolvedBg = if (background == Palette.DEFAULT) Palette.DEFAULT_BACKGROUND else background
            foreground = resolvedBg
            background = resolvedFg
        }
        if (foreground == Palette.DEFAULT && background == Palette.DEFAULT && f and STYLE_FLAGS == 0) return null

        val decorations = buildList {
            if (f and TerminalEmulator.UNDERLINE != 0) add(TextDecoration.Underline)
            if (f and TerminalEmulator.STRIKE != 0) add(TextDecoration.LineThrough)
        }
        return SpanStyle(
            color = if (foreground == Palette.DEFAULT) Color.Unspecified else Color(foreground),
            background = if (background == Palette.DEFAULT) Color.Unspecified else Color(background),
            fontWeight = if (f and TerminalEmulator.BOLD != 0) FontWeight.Bold else null,
            fontStyle = if (f and TerminalEmulator.ITALIC != 0) FontStyle.Italic else null,
            textDecoration = if (decorations.isEmpty()) null else TextDecoration.combine(decorations),
        )
    }

    private companion object {
        const val STYLE_FLAGS = TerminalEmulator.BOLD or TerminalEmulator.ITALIC or
            TerminalEmulator.UNDERLINE or TerminalEmulator.STRIKE
    }
}
