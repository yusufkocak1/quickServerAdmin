package com.quickserveradmin.ssh

import com.jcraft.jsch.ChannelShell
import com.jcraft.jsch.Session
import com.quickserveradmin.terminal.TerminalEmulator
import com.quickserveradmin.terminal.TerminalKey
import com.quickserveradmin.terminal.TerminalSnapshot
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.launch
import java.io.IOException
import java.io.InputStream
import java.io.InputStreamReader
import java.io.OutputStream
import java.util.concurrent.atomic.AtomicBoolean
import java.util.concurrent.atomic.AtomicLong

class ShellSession(session: Session, cols: Int, rows: Int, private val scope: CoroutineScope) {

    private val channel = session.openChannel("shell") as ChannelShell
    private val writer = Dispatchers.IO.limitedParallelism(1)
    private val renderScheduled = AtomicBoolean(false)
    private val version = AtomicLong()
    private lateinit var output: OutputStream

    val emulator = TerminalEmulator(cols, rows) { send(it) }

    private val _snapshot = MutableStateFlow(emulator.snapshot(0))
    val snapshot: StateFlow<TerminalSnapshot> = _snapshot.asStateFlow()

    private val _closed = MutableStateFlow(false)
    val closed: StateFlow<Boolean> = _closed.asStateFlow()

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
                emulator.feed(buffer, count)
                scheduleRender()
            }
        } catch (_: IOException) {
        } finally {
            _closed.value = true
            scheduleRender()
        }
    }

    private fun scheduleRender() {
        if (!renderScheduled.compareAndSet(false, true)) return
        scope.launch(Dispatchers.Default) {
            delay(16)
            renderScheduled.set(false)
            _snapshot.value = emulator.snapshot(version.incrementAndGet())
        }
    }

    fun send(text: String) {
        if (text.isEmpty() || !::output.isInitialized) return
        scope.launch(writer) {
            try {
                output.write(text.toByteArray(Charsets.UTF_8))
                output.flush()
            } catch (_: IOException) {
            }
        }
    }

    fun sendKey(key: TerminalKey) = send(key.sequence(emulator.applicationCursorKeys))

    fun paste(text: String) {
        val normalized = text.replace("\r\n", "\r").replace('\n', '\r')
        send(if (emulator.bracketedPaste) "\u001b[200~$normalized\u001b[201~" else normalized)
    }

    fun resize(cols: Int, rows: Int) {
        emulator.resize(cols, rows)
        scope.launch(writer) { runCatching { channel.setPtySize(cols, rows, 0, 0) } }
        scheduleRender()
    }

    fun close() {
        runCatching { channel.disconnect() }
        _closed.value = true
    }
}
