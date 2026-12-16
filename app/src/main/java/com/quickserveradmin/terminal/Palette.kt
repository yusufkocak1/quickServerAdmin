package com.quickserveradmin.terminal

object Palette {
    const val DEFAULT = 1
    const val DEFAULT_FOREGROUND = 0xFFD4D4D4.toInt()
    const val DEFAULT_BACKGROUND = 0xFF0C0C0C.toInt()

    @Volatile
    var foreground = DEFAULT_FOREGROUND

    @Volatile
    var background = DEFAULT_BACKGROUND

    private val ansi = intArrayOf(
        0xFF000000.toInt(), 0xFFCD3131.toInt(), 0xFF0DBC79.toInt(), 0xFFE5E510.toInt(),
        0xFF2472C8.toInt(), 0xFFBC3FBC.toInt(), 0xFF11A8CD.toInt(), 0xFFE5E5E5.toInt(),
        0xFF666666.toInt(), 0xFFF14C4C.toInt(), 0xFF23D18B.toInt(), 0xFFF5F543.toInt(),
        0xFF3B8EEA.toInt(), 0xFFD670D6.toInt(), 0xFF29B8DB.toInt(), 0xFFFFFFFF.toInt(),
    )

    fun indexed(index: Int): Int = when (index) {
        in 0..15 -> ansi[index]
        in 16..231 -> {
            val i = index - 16
            val steps = intArrayOf(0, 95, 135, 175, 215, 255)
            rgb(steps[i / 36], steps[(i / 6) % 6], steps[i % 6])
        }
        in 232..255 -> {
            val level = 8 + (index - 232) * 10
            rgb(level, level, level)
        }
        else -> DEFAULT
    }

    fun rgb(r: Int, g: Int, b: Int): Int =
        (0xFF shl 24) or ((r and 0xFF) shl 16) or ((g and 0xFF) shl 8) or (b and 0xFF)
}
