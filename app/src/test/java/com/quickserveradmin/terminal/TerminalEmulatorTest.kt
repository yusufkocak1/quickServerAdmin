package com.quickserveradmin.terminal

import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class TerminalEmulatorTest {

    private val responses = mutableListOf<String>()
    private val emulator = TerminalEmulator(10, 4) { responses += it }

    private fun feed(text: String) = emulator.feed(text.toCharArray(), text.length)

    private fun screen() = emulator.snapshot(0).screen.map { it.text.trimEnd() }

    private fun screenWithoutCursor(): List<String> {
        feed("\u001b[?25l")
        return screen()
    }

    @Test
    fun printsTextAndHandlesNewlines() {
        feed("hello\r\nworld")
        assertEquals(listOf("hello", "world", "", ""), screenWithoutCursor())
    }

    @Test
    fun wrapsLongLines() {
        feed("0123456789abc")
        assertEquals(listOf("0123456789", "abc", "", ""), screenWithoutCursor())
    }

    @Test
    fun scrollsIntoScrollback() {
        feed("1\r\n2\r\n3\r\n4\r\n5\r\n6")
        val snapshot = emulator.snapshot(0)
        assertEquals(listOf("1", "2"), snapshot.scrollback.map { it.text })
        feed("\u001b[?25l")
        assertEquals(listOf("3", "4", "5", "6"), screen())
    }

    @Test
    fun positionsCursorAndErases() {
        feed("aaaaaaaaaa\r\nbbbbbbbbbb")
        feed("\u001b[1;4H\u001b[K")
        feed("\u001b[2;3H\u001b[1K")
        assertEquals(listOf("aaa", "   bbbbbbb", "", ""), screenWithoutCursor())
        feed("\u001b[2J")
        assertEquals(listOf("", "", "", ""), screen())
    }

    @Test
    fun alternateScreenRestoresMainContent() {
        feed("main")
        feed("\u001b[?1049h\u001b[H\u001b[2Jfull")
        assertEquals("full", screenWithoutCursor()[0])
        assertTrue(emulator.snapshot(0).scrollback.isEmpty())
        feed("\u001b[?1049l")
        assertEquals("main", screenWithoutCursor()[0])
    }

    @Test
    fun scrollRegionKeepsOutsideLines() {
        feed("top\r\nr1\r\nr2\r\nbottom")
        feed("\u001b[2;3r\u001b[3;1H\nnew")
        assertEquals(listOf("top", "r2", "new", "bottom"), screenWithoutCursor())
    }

    @Test
    fun insertAndDeleteCharacters() {
        feed("abcdef\u001b[1;2H\u001b[2P")
        assertEquals("adef", screenWithoutCursor()[0])
        feed("\u001b[1;2H\u001b[2@XY")
        assertEquals("aXYdef", screen()[0])
    }

    @Test
    fun reportsCursorPosition() {
        feed("\u001b[3;5H\u001b[6n")
        assertEquals(listOf("\u001b[3;5R"), responses)
    }

    @Test
    fun appliesColors() {
        feed("\u001b[31mR\u001b[0m\u001b[38;2;1;2;3mT\u001b[48;5;21mB")
        feed("\u001b[?25l")
        val line = emulator.snapshot(0).screen[0]
        assertEquals("RTB", line.text)
        val styles = line.spanStyles.sortedBy { it.start }
        assertEquals(Palette.indexed(1), styles[0].item.color.toArgbInt())
        assertEquals(Palette.rgb(1, 2, 3), styles[1].item.color.toArgbInt())
        assertEquals(Palette.indexed(21), styles[2].item.background.toArgbInt())
    }

    @Test
    fun translatesLineDrawingCharacters() {
        feed("\u001b(0lqk\u001b(B")
        assertEquals("┌─┐", screenWithoutCursor()[0])
    }

    @Test
    fun tracksApplicationCursorKeys() {
        feed("\u001b[?1h")
        assertEquals("\u001bOA", TerminalKey.UP.sequence(emulator.applicationCursorKeys))
        feed("\u001b[?1l")
        assertEquals("\u001b[A", TerminalKey.UP.sequence(emulator.applicationCursorKeys))
    }

    @Test
    fun resizeKeepsCursorLineVisible() {
        feed("1\r\n2\r\n3\r\n4")
        emulator.resize(5, 2)
        assertEquals(listOf("3", "4"), screenWithoutCursor())
    }

    @Test
    fun handlesSurrogatePairsAndUtf8() {
        feed("çğü 😀")
        assertEquals("çğü 😀", screenWithoutCursor()[0])
    }

    private fun androidx.compose.ui.graphics.Color.toArgbInt(): Int {
        val argb = (value shr 32).toLong()
        return argb.toInt()
    }
}
