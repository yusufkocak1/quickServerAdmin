package com.quickserveradmin.portainer

import com.quickserveradmin.terminal.TerminalSession
import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.delay
import kotlinx.coroutines.withTimeout
import kotlinx.coroutines.withTimeoutOrNull
import okhttp3.Response
import okhttp3.WebSocket
import okhttp3.WebSocketListener
import okio.ByteString

class ContainerExecSession(
    private val client: PortainerClient,
    private val endpointId: Int,
    private val containerId: String,
    cols: Int,
    rows: Int,
    scope: CoroutineScope,
) : TerminalSession(cols, rows, scope) {

    @Volatile
    private var socket: WebSocket? = null

    @Volatile
    private var execId: String? = null

    private val firstOutput = CompletableDeferred<Unit>()

    suspend fun start() {
        val id = client.createExec(endpointId, containerId, SHELL_COMMAND)
        execId = id
        val opened = CompletableDeferred<Unit>()
        socket = client.openExecSocket(endpointId, id, object : WebSocketListener() {
            override fun onOpen(webSocket: WebSocket, response: Response) {
                opened.complete(Unit)
            }

            override fun onMessage(webSocket: WebSocket, text: String) {
                firstOutput.complete(Unit)
                feed(text.toCharArray(), text.length)
            }

            override fun onMessage(webSocket: WebSocket, bytes: ByteString) {
                firstOutput.complete(Unit)
                feedBytes(bytes.toByteArray())
            }

            override fun onClosing(webSocket: WebSocket, code: Int, reason: String) {
                webSocket.close(1000, null)
                markClosed()
            }

            override fun onClosed(webSocket: WebSocket, code: Int, reason: String) {
                markClosed()
            }

            override fun onFailure(webSocket: WebSocket, t: Throwable, response: Response?) {
                val error = when (response?.code) {
                    401, 403 -> PortainerException("Portainer konteyner terminaline erişim izni vermedi.", response.code)
                    null -> PortainerException("Konteyner terminali açılamadı: ${t.message}")
                    else -> PortainerException("Konteyner terminali açılamadı (HTTP ${response.code}).", response.code)
                }
                opened.completeExceptionally(error)
                markClosed()
            }
        })
        withTimeout(15_000) { opened.await() }
        runCatching { client.resizeExec(endpointId, id, emulator.cols, emulator.rows) }
        withTimeoutOrNull(3_000) { firstOutput.await() }
        delay(200)
    }

    override fun write(text: String) {
        socket?.send(text)
    }

    override suspend fun resizeRemote(cols: Int, rows: Int) {
        val id = execId ?: return
        client.resizeExec(endpointId, id, cols, rows)
    }

    override fun close() {
        socket?.close(1000, null)
        markClosed()
    }

    private companion object {
        val SHELL_COMMAND = listOf("sh", "-c", "if command -v bash >/dev/null 2>&1; then exec bash; else exec sh; fi")
    }
}
