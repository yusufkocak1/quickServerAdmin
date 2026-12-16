package com.quickserveradmin.terminal

import androidx.compose.ui.text.AnnotatedString

data class TerminalSnapshot(
    val scrollback: List<AnnotatedString>,
    val screen: List<AnnotatedString>,
    val version: Long,
)

class TerminalEmulator(cols: Int, rows: Int, private val respond: (String) -> Unit) {

    var cols = cols
        private set
    var rows = rows
        private set

    @Volatile
    var applicationCursorKeys = false
        private set

    @Volatile
    var bracketedPaste = false
        private set

    private var mainScreen = blankScreen(cols, rows)
    private var altScreen = blankScreen(cols, rows)
    private var usingAlt = false
    private val screen get() = if (usingAlt) altScreen else mainScreen
    private val scrollback = ArrayDeque<AnnotatedString>()

    private var cursorX = 0
    private var cursorY = 0
    private var wrapPending = false
    private var fg = Palette.DEFAULT
    private var bg = Palette.DEFAULT
    private var flags = 0
    private var scrollTop = 0
    private var scrollBottom = rows - 1
    private var autoWrap = true
    private var cursorVisible = true
    private var originMode = false
    private var g0LineDrawing = false
    private var g1LineDrawing = false
    private var shiftOut = false
    private var lastPrinted = ' '.code
    private var saved = SavedCursor()

    private var state = State.GROUND
    private val params = StringBuilder()
    private var privateMarker: Char? = null
    private var intermediate: Char? = null
    private var highSurrogate: Char? = null

    @Synchronized
    fun feed(buffer: CharArray, length: Int) {
        for (i in 0 until length) {
            val c = buffer[i]
            when {
                Character.isHighSurrogate(c) -> highSurrogate = c
                Character.isLowSurrogate(c) && highSurrogate != null -> {
                    process(Character.toCodePoint(highSurrogate!!, c))
                    highSurrogate = null
                }
                else -> {
                    highSurrogate = null
                    process(c.code)
                }
            }
        }
    }

    @Synchronized
    fun resize(newCols: Int, newRows: Int) {
        if (newCols == cols && newRows == rows) return
        mainScreen = resizeScreen(mainScreen, newCols, newRows, keepHistory = !usingAlt)
        altScreen = resizeScreen(altScreen, newCols, newRows, keepHistory = false)
        if (newRows < rows && cursorY >= newRows) cursorY = newRows - 1
        cols = newCols
        rows = newRows
        cursorX = cursorX.coerceAtMost(cols - 1)
        cursorY = cursorY.coerceIn(0, rows - 1)
        scrollTop = 0
        scrollBottom = rows - 1
        wrapPending = false
    }

    @Synchronized
    fun snapshot(version: Long): TerminalSnapshot {
        val lines = screen
        val screenLines = List(rows) { y ->
            lines[y].toAnnotatedString(if (cursorVisible && y == cursorY) cursorX else -1)
        }
        return TerminalSnapshot(if (usingAlt) emptyList() else scrollback.toList(), screenLines, version)
    }

    private fun resizeScreen(
        lines: Array<TerminalLine>,
        newCols: Int,
        newRows: Int,
        keepHistory: Boolean,
    ): Array<TerminalLine> {
        val shift = if (newRows < rows && cursorY >= newRows) cursorY - newRows + 1 else 0
        if (keepHistory) for (i in 0 until shift) pushScrollback(lines[i])
        return Array(newRows) { y ->
            val source = y + shift
            if (source < lines.size) lines[source].resized(newCols) else TerminalLine(newCols)
        }
    }

    private fun process(c: Int) {
        when (state) {
            State.GROUND -> ground(c)
            State.ESCAPE -> escape(c)
            State.CSI -> csi(c)
            State.OSC -> when (c) {
                0x07 -> state = State.GROUND
                0x1b -> state = State.OSC_ESCAPE
            }
            State.OSC_ESCAPE -> state = if (c == '\\'.code) State.GROUND else State.OSC
            State.DCS -> if (c == 0x1b) state = State.DCS_ESCAPE
            State.DCS_ESCAPE -> state = if (c == '\\'.code) State.GROUND else State.DCS
            State.CHARSET_G0 -> {
                g0LineDrawing = c == '0'.code
                state = State.GROUND
            }
            State.CHARSET_G1 -> {
                g1LineDrawing = c == '0'.code
                state = State.GROUND
            }
            State.IGNORE_ONE -> state = State.GROUND
        }
    }

    private fun ground(c: Int) {
        when (c) {
            0x1b -> state = State.ESCAPE
            '\r'.code -> carriageReturn()
            '\n'.code, 0x0b, 0x0c -> lineFeed()
            0x08 -> {
                if (cursorX > 0) cursorX--
                wrapPending = false
            }
            '\t'.code -> {
                cursorX = ((cursorX / 8) + 1) * 8
                cursorX = cursorX.coerceAtMost(cols - 1)
                wrapPending = false
            }
            0x0e -> shiftOut = true
            0x0f -> shiftOut = false
            0x07, 0x7f -> Unit
            else -> if (c >= 0x20) print(c)
        }
    }

    private fun escape(c: Int) {
        state = State.GROUND
        when (c.toChar()) {
            '[' -> {
                params.clear()
                privateMarker = null
                intermediate = null
                state = State.CSI
            }
            ']' -> state = State.OSC
            'P' -> state = State.DCS
            '(' -> state = State.CHARSET_G0
            ')' -> state = State.CHARSET_G1
            '*', '+', '#', '%' -> state = State.IGNORE_ONE
            '7' -> saveCursor()
            '8' -> restoreCursor()
            'D' -> lineFeed()
            'E' -> {
                carriageReturn()
                lineFeed()
            }
            'M' -> reverseIndex()
            'c' -> reset()
            else -> Unit
        }
    }

    private fun csi(c: Int) {
        when (c) {
            in 0x30..0x3f -> {
                val ch = c.toChar()
                if (ch in "?>=<" && params.isEmpty()) privateMarker = ch else params.append(ch)
            }
            in 0x20..0x2f -> intermediate = c.toChar()
            in 0x40..0x7e -> {
                state = State.GROUND
                dispatchCsi(c.toChar())
            }
            0x1b -> state = State.ESCAPE
            0x18, 0x1a -> state = State.GROUND
            else -> if (c < 0x20) ground(c)
        }
    }

    private fun parsedParams(): List<Int> {
        if (params.isEmpty()) return emptyList()
        return params.split(';', ':').map { it.toIntOrNull() ?: 0 }
    }

    private fun dispatchCsi(final: Char) {
        val p = parsedParams()
        fun arg(index: Int, default: Int = 1) = p.getOrNull(index)?.takeIf { it != 0 } ?: default

        if (intermediate != null) return

        when (final) {
            'A' -> moveCursor(cursorX, cursorY - arg(0))
            'B', 'e' -> moveCursor(cursorX, cursorY + arg(0))
            'C', 'a' -> moveCursor(cursorX + arg(0), cursorY)
            'D' -> moveCursor(cursorX - arg(0), cursorY)
            'E' -> moveCursor(0, cursorY + arg(0))
            'F' -> moveCursor(0, cursorY - arg(0))
            'G', '`' -> moveCursor(arg(0) - 1, cursorY)
            'd' -> moveCursor(cursorX, arg(0) - 1 + if (originMode) scrollTop else 0)
            'H', 'f' -> moveCursor(arg(1) - 1, arg(0) - 1 + if (originMode) scrollTop else 0)
            'J' -> eraseDisplay(p.getOrElse(0) { 0 })
            'K' -> eraseLine(p.getOrElse(0) { 0 })
            'L' -> if (cursorY in scrollTop..scrollBottom) scrollRegionDown(cursorY, scrollBottom, arg(0))
            'M' -> if (cursorY in scrollTop..scrollBottom) scrollRegionUp(cursorY, scrollBottom, arg(0))
            '@' -> insertChars(arg(0))
            'P' -> deleteChars(arg(0))
            'X' -> screen[cursorY].clear(cursorX, cursorX + arg(0), bg)
            'S' -> if (privateMarker == null) scrollRegionUp(scrollTop, scrollBottom, arg(0))
            'T' -> if (privateMarker == null) scrollRegionDown(scrollTop, scrollBottom, arg(0))
            'b' -> repeat(arg(0).coerceAtMost(cols * rows)) { print(lastPrinted) }
            'm' -> if (privateMarker == null) selectGraphicRendition(p)
            'r' -> if (privateMarker == null) setScrollRegion(arg(0), arg(1, rows))
            'h' -> setModes(p, true)
            'l' -> setModes(p, false)
            's' -> if (privateMarker == null) saveCursor()
            'u' -> if (privateMarker == null) restoreCursor()
            'n' -> when (p.getOrElse(0) { 0 }) {
                5 -> respond("\u001b[0n")
                6 -> respond("\u001b[${cursorY + 1};${cursorX + 1}R")
            }
            'c' -> when (privateMarker) {
                null -> respond("\u001b[?62;22c")
                '>' -> respond("\u001b[>1;10;0c")
            }
            else -> Unit
        }
    }

    private fun print(codePoint: Int) {
        if (wrapPending) {
            if (autoWrap) {
                carriageReturn()
                lineFeed()
            }
            wrapPending = false
        }
        val lineDrawing = if (shiftOut) g1LineDrawing else g0LineDrawing
        val mapped = if (lineDrawing) lineDrawingChar(codePoint) else codePoint
        val line = screen[cursorY]
        line.codePoints[cursorX] = mapped
        line.fg[cursorX] = fg
        line.bg[cursorX] = bg
        line.flags[cursorX] = flags
        lastPrinted = mapped
        if (cursorX >= cols - 1) wrapPending = true else cursorX++
    }

    private fun carriageReturn() {
        cursorX = 0
        wrapPending = false
    }

    private fun lineFeed() {
        wrapPending = false
        if (cursorY == scrollBottom) scrollRegionUp(scrollTop, scrollBottom, 1)
        else if (cursorY < rows - 1) cursorY++
    }

    private fun reverseIndex() {
        wrapPending = false
        if (cursorY == scrollTop) scrollRegionDown(scrollTop, scrollBottom, 1)
        else if (cursorY > 0) cursorY--
    }

    private fun moveCursor(x: Int, y: Int) {
        cursorX = x.coerceIn(0, cols - 1)
        cursorY = if (originMode) y.coerceIn(scrollTop, scrollBottom) else y.coerceIn(0, rows - 1)
        wrapPending = false
    }

    private fun scrollRegionUp(top: Int, bottom: Int, count: Int) {
        val lines = screen
        repeat(count.coerceAtMost(bottom - top + 1)) {
            val removed = lines[top]
            if (!usingAlt && top == 0) pushScrollback(removed)
            for (i in top until bottom) lines[i] = lines[i + 1]
            lines[bottom] = TerminalLine(cols).also { it.clear(0, cols, bg) }
        }
    }

    private fun scrollRegionDown(top: Int, bottom: Int, count: Int) {
        val lines = screen
        repeat(count.coerceAtMost(bottom - top + 1)) {
            for (i in bottom downTo top + 1) lines[i] = lines[i - 1]
            lines[top] = TerminalLine(cols).also { it.clear(0, cols, bg) }
        }
    }

    private fun pushScrollback(line: TerminalLine) {
        scrollback.addLast(line.toAnnotatedString())
        while (scrollback.size > MAX_SCROLLBACK) scrollback.removeFirst()
    }

    private fun eraseDisplay(mode: Int) {
        val lines = screen
        when (mode) {
            0 -> {
                lines[cursorY].clear(cursorX, cols, bg)
                for (y in cursorY + 1 until rows) lines[y].clear(0, cols, bg)
            }
            1 -> {
                for (y in 0 until cursorY) lines[y].clear(0, cols, bg)
                lines[cursorY].clear(0, cursorX + 1, bg)
            }
            2 -> lines.forEach { it.clear(0, cols, bg) }
            3 -> scrollback.clear()
        }
    }

    private fun eraseLine(mode: Int) {
        val line = screen[cursorY]
        when (mode) {
            0 -> line.clear(cursorX, cols, bg)
            1 -> line.clear(0, cursorX + 1, bg)
            2 -> line.clear(0, cols, bg)
        }
    }

    private fun insertChars(count: Int) {
        val line = screen[cursorY]
        val n = count.coerceAtMost(cols - cursorX)
        for (i in cols - 1 downTo cursorX + n) line.copyCell(i - n, i)
        line.clear(cursorX, cursorX + n, bg)
    }

    private fun deleteChars(count: Int) {
        val line = screen[cursorY]
        val n = count.coerceAtMost(cols - cursorX)
        for (i in cursorX until cols - n) line.copyCell(i + n, i)
        line.clear(cols - n, cols, bg)
    }

    private fun setScrollRegion(top: Int, bottom: Int) {
        val t = (top - 1).coerceIn(0, rows - 1)
        val b = (bottom - 1).coerceIn(0, rows - 1)
        if (t < b) {
            scrollTop = t
            scrollBottom = b
            moveCursor(0, if (originMode) scrollTop else 0)
        }
    }

    private fun setModes(modes: List<Int>, enabled: Boolean) {
        if (privateMarker != '?') return
        for (mode in modes) when (mode) {
            1 -> applicationCursorKeys = enabled
            6 -> {
                originMode = enabled
                moveCursor(0, if (enabled) scrollTop else 0)
            }
            7 -> autoWrap = enabled
            25 -> cursorVisible = enabled
            47, 1047 -> switchScreen(enabled, clear = mode == 1047)
            1049 -> {
                if (enabled) saveCursor()
                switchScreen(enabled, clear = true)
                if (!enabled) restoreCursor()
            }
            2004 -> bracketedPaste = enabled
        }
    }

    private fun switchScreen(alternate: Boolean, clear: Boolean) {
        if (alternate == usingAlt) return
        usingAlt = alternate
        if (alternate && clear) altScreen.forEach { it.clear(0, cols, Palette.DEFAULT) }
        wrapPending = false
    }

    private fun selectGraphicRendition(p: List<Int>) {
        if (p.isEmpty()) {
            resetAttributes()
            return
        }
        var i = 0
        while (i < p.size) {
            when (val code = p[i]) {
                0 -> resetAttributes()
                1 -> flags = flags or BOLD
                3 -> flags = flags or ITALIC
                4 -> flags = flags or UNDERLINE
                7 -> flags = flags or INVERSE
                9 -> flags = flags or STRIKE
                21, 22 -> flags = flags and BOLD.inv()
                23 -> flags = flags and ITALIC.inv()
                24 -> flags = flags and UNDERLINE.inv()
                27 -> flags = flags and INVERSE.inv()
                29 -> flags = flags and STRIKE.inv()
                in 30..37 -> fg = Palette.indexed(code - 30)
                39 -> fg = Palette.DEFAULT
                in 40..47 -> bg = Palette.indexed(code - 40)
                49 -> bg = Palette.DEFAULT
                in 90..97 -> fg = Palette.indexed(code - 90 + 8)
                in 100..107 -> bg = Palette.indexed(code - 100 + 8)
                38, 48 -> {
                    val (color, consumed) = extendedColor(p, i + 1)
                    if (color != null) {
                        if (code == 38) fg = color else bg = color
                    }
                    i += consumed
                }
            }
            i++
        }
    }

    private fun extendedColor(p: List<Int>, start: Int): Pair<Int?, Int> = when (p.getOrNull(start)) {
        5 -> Pair(p.getOrNull(start + 1)?.let { Palette.indexed(it) }, 2)
        2 -> if (start + 3 < p.size) Pair(Palette.rgb(p[start + 1], p[start + 2], p[start + 3]), 4) else Pair(null, p.size)
        else -> Pair(null, 0)
    }

    private fun resetAttributes() {
        fg = Palette.DEFAULT
        bg = Palette.DEFAULT
        flags = 0
    }

    private fun saveCursor() {
        saved = SavedCursor(cursorX, cursorY, fg, bg, flags, g0LineDrawing, g1LineDrawing, shiftOut, originMode)
    }

    private fun restoreCursor() {
        val s = saved
        cursorX = s.x.coerceIn(0, cols - 1)
        cursorY = s.y.coerceIn(0, rows - 1)
        fg = s.fg
        bg = s.bg
        flags = s.flags
        g0LineDrawing = s.g0LineDrawing
        g1LineDrawing = s.g1LineDrawing
        shiftOut = s.shiftOut
        originMode = s.originMode
        wrapPending = false
    }

    private fun reset() {
        mainScreen = blankScreen(cols, rows)
        altScreen = blankScreen(cols, rows)
        usingAlt = false
        cursorX = 0
        cursorY = 0
        scrollTop = 0
        scrollBottom = rows - 1
        autoWrap = true
        cursorVisible = true
        originMode = false
        applicationCursorKeys = false
        bracketedPaste = false
        g0LineDrawing = false
        g1LineDrawing = false
        shiftOut = false
        resetAttributes()
    }

    private data class SavedCursor(
        val x: Int = 0,
        val y: Int = 0,
        val fg: Int = Palette.DEFAULT,
        val bg: Int = Palette.DEFAULT,
        val flags: Int = 0,
        val g0LineDrawing: Boolean = false,
        val g1LineDrawing: Boolean = false,
        val shiftOut: Boolean = false,
        val originMode: Boolean = false,
    )

    private enum class State { GROUND, ESCAPE, CSI, OSC, OSC_ESCAPE, DCS, DCS_ESCAPE, CHARSET_G0, CHARSET_G1, IGNORE_ONE }

    companion object {
        const val BOLD = 1
        const val ITALIC = 2
        const val UNDERLINE = 4
        const val INVERSE = 8
        const val STRIKE = 16
        private const val MAX_SCROLLBACK = 3000

        private fun blankScreen(cols: Int, rows: Int) = Array(rows) { TerminalLine(cols) }

        private const val LINE_DRAWING = "◆▒␉␌␍␊°±␤␋┘┐┌└┼⎺⎻─⎼⎽├┤┴┬│≤≥π≠£·"

        private fun lineDrawingChar(c: Int): Int =
            if (c in 0x60..0x7e) LINE_DRAWING[c - 0x60].code else c
    }
}
