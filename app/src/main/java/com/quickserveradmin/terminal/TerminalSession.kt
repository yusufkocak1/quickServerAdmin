package com.quickserveradmin.terminal

import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.launch
import java.nio.ByteBuffer
import java.nio.CharBuffer
import java.nio.charset.CodingErrorAction
import java.util.concurrent.atomic.AtomicBoolean
import java.util.concurrent.atomic.AtomicLong

abstract class TerminalSession(cols: Int, rows: Int, protected val scope: CoroutineScope) {

    protected val writer = Dispatchers.IO.limitedParallelism(1)
    private val renderScheduled = AtomicBoolean(false)
    private val version = AtomicLong()
    private val decoder = Charsets.UTF_8.newDecoder()
        .onMalformedInput(CodingErrorAction.REPLACE)
        .onUnmappableCharacter(CodingErrorAction.REPLACE)
    private var pendingBytes = ByteBuffer.allocate(0)

    val emulator = TerminalEmulator(cols, rows) { send(it) }

    private val _snapshot = MutableStateFlow(emulator.snapshot(0))
    val snapshot: StateFlow<TerminalSnapshot> = _snapshot.asStateFlow()

    private val _closed = MutableStateFlow(false)
    val closed: StateFlow<Boolean> = _closed.asStateFlow()

    protected abstract fun write(text: String)

    protected abstract suspend fun resizeRemote(cols: Int, rows: Int)

    abstract fun close()

    protected fun feed(chars: CharArray, count: Int) {
        emulator.feed(chars, count)
        scheduleRender()
    }

    @Synchronized
    protected fun feedBytes(bytes: ByteArray) {
        val input = ByteBuffer.allocate(pendingBytes.remaining() + bytes.size).put(pendingBytes).put(bytes).flip() as ByteBuffer
        val output = CharBuffer.allocate(input.remaining() + 1)
        decoder.decode(input, output, false)
        pendingBytes = input.slice()
        output.flip()
        val chars = CharArray(output.remaining())
        output.get(chars)
        feed(chars, chars.size)
    }

    protected fun markClosed() {
        _closed.value = true
        scheduleRender()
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
        if (text.isEmpty() || _closed.value) return
        scope.launch(writer) { runCatching { write(text) } }
    }

    fun sendKey(key: TerminalKey) = send(key.sequence(emulator.applicationCursorKeys))

    fun paste(text: String) {
        val normalized = text.replace("\r\n", "\r").replace('\n', '\r')
        send(if (emulator.bracketedPaste) "\u001b[200~$normalized\u001b[201~" else normalized)
    }

    fun resize(cols: Int, rows: Int) {
        emulator.resize(cols, rows)
        scope.launch(writer) { runCatching { resizeRemote(cols, rows) } }
        scheduleRender()
    }
}
