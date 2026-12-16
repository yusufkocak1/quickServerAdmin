package com.quickserveradmin.ssh

import com.jcraft.jsch.ChannelExec
import com.jcraft.jsch.Session
import java.io.ByteArrayOutputStream

data class CommandResult(val exitCode: Int, val stdout: String, val stderr: String) {
    val isSuccess: Boolean get() = exitCode == 0
}

object RemoteCommand {

    fun run(session: Session, command: String, stdin: String? = null, timeoutMillis: Long = 30_000): CommandResult {
        val channel = session.openChannel("exec") as ChannelExec
        channel.setCommand(command)
        val stdout = ByteArrayOutputStream()
        val stderr = ByteArrayOutputStream()
        channel.setErrStream(stderr, true)
        val output = channel.inputStream
        val input = channel.outputStream
        channel.connect(10_000)
        try {
            if (stdin != null) input.write(stdin.toByteArray())
            input.close()
            val deadline = System.currentTimeMillis() + timeoutMillis
            val buffer = ByteArray(8192)
            while (true) {
                while (output.available() > 0) {
                    val read = output.read(buffer)
                    if (read < 0) break
                    stdout.write(buffer, 0, read)
                }
                if (channel.isClosed && output.available() == 0) break
                if (System.currentTimeMillis() > deadline) throw IllegalStateException("Komut zaman aşımına uğradı: $command")
                Thread.sleep(30)
            }
            return CommandResult(channel.exitStatus, stdout.toString(Charsets.UTF_8.name()), stderr.toString(Charsets.UTF_8.name()))
        } finally {
            channel.disconnect()
        }
    }

    fun quote(value: String): String = "'" + value.replace("'", "'\\''") + "'"
}

class Privileged(private val session: Session, private val isRoot: Boolean, private val sudoPassword: String?) {

    fun run(command: String, timeoutMillis: Long = 30_000): CommandResult = when {
        isRoot -> RemoteCommand.run(session, command, timeoutMillis = timeoutMillis)
        sudoPassword != null -> RemoteCommand.run(session, "sudo -S -p '' $command", stdin = sudoPassword + "\n", timeoutMillis = timeoutMillis)
        else -> RemoteCommand.run(session, "sudo -n $command", timeoutMillis = timeoutMillis)
    }

    companion object {
        fun describeFailure(result: CommandResult): String {
            val error = result.stderr.ifBlank { result.stdout }.trim()
            return when {
                error.contains("a password is required", ignoreCase = true) ->
                    "Bu işlem root yetkisi istiyor. Root ile bağlan ya da kullanıcı için şifresiz sudo (NOPASSWD) tanımla."
                error.contains("incorrect password", ignoreCase = true) || error.contains("Sorry, try again", ignoreCase = true) ->
                    "sudo parolayı kabul etmedi."
                error.contains("not in the sudoers", ignoreCase = true) ->
                    "Bu kullanıcının sudo yetkisi yok."
                error.isNotBlank() -> error.lines().first()
                else -> "Komut başarısız oldu (çıkış kodu ${result.exitCode})."
            }
        }
    }
}
