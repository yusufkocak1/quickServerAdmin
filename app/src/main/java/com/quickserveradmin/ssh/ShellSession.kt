package com.quickserveradmin.ssh

import com.jcraft.jsch.ChannelShell
import com.jcraft.jsch.Session
import com.quickserveradmin.terminal.TerminalSession
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import java.io.IOException
import java.io.InputStream
import java.io.InputStreamReader
import java.io.OutputStream

class ShellSession(session: Session, cols: Int, rows: Int, scope: CoroutineScope) : TerminalSession(cols, rows, scope) {

    private val channel = session.openChannel("shell") as ChannelShell
    private lateinit var output: OutputStream

    fun start() {
        channel.setPtyType("xterm-256color", emulator.cols, emulator.rows, 0, 0)
        val input = channel.inputStream
        output = channel.outputStream
        channel.connect(10_000)
        scope.launch(Dispatchers.IO) { readLoop(input) }
    }

    private fun readLoop(input: InputStream) {
        val reader = InputStreamReader(input, Charsets.UTF_8)
        val buffer = CharArray(8192)
        try {
            while (true) {
                val count = reader.read(buffer)
                if (count < 0) break
                feed(buffer, count)
            }
        } catch (_: IOException) {
        } finally {
            markClosed()
        }
    }

    override fun write(text: String) {
        if (!::output.isInitialized) return
        output.write(text.toByteArray(Charsets.UTF_8))
        output.flush()
    }

    override suspend fun resizeRemote(cols: Int, rows: Int) {
        channel.setPtySize(cols, rows, 0, 0)
    }

    override fun close() {
        runCatching { channel.disconnect() }
        markClosed()
    }
}
