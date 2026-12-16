package com.quickserveradmin.ssh

import com.jcraft.jsch.JSchException
import com.jcraft.jsch.Session
import java.net.URI

class PortForwarder(private val session: Session) {

    private val forwards = mutableMapOf<String, Int>()

    @Synchronized
    fun localUrlFor(url: String, preferredLocalPort: Int = 0): String {
        val uri = URI(url.trim())
        val scheme = uri.scheme ?: "http"
        val host = uri.host ?: "localhost"
        val port = when {
            uri.port != -1 -> uri.port
            scheme == "https" -> 443
            else -> 80
        }
        val localPort = forwards.getOrPut("$host:$port") { bind(host, port, preferredLocalPort) }
        val path = uri.rawPath.orEmpty()
        val query = uri.rawQuery?.let { "?$it" }.orEmpty()
        val fragment = uri.rawFragment?.let { "#$it" }.orEmpty()
        return "$scheme://127.0.0.1:$localPort$path$query$fragment"
    }

    @Synchronized
    fun forward(localPort: Int, remoteHost: String, remotePort: Int): Int =
        session.setPortForwardingL("127.0.0.1", localPort, remoteHost, remotePort)

    @Synchronized
    fun remove(localPort: Int) {
        runCatching { session.delPortForwardingL("127.0.0.1", localPort) }
        forwards.entries.removeAll { it.value == localPort }
    }

    private fun bind(host: String, port: Int, preferred: Int): Int {
        if (preferred > 0) {
            try {
                return session.setPortForwardingL("127.0.0.1", preferred, host, port)
            } catch (_: JSchException) {
            }
        }
        return session.setPortForwardingL("127.0.0.1", 0, host, port)
    }

    companion object {
        fun stablePortFor(id: String) = 20_000 + Math.floorMod(id.hashCode(), 20_000)
    }
}
