package com.quickserveradmin.ssh

import com.jcraft.jsch.HostKey
import com.jcraft.jsch.HostKeyRepository
import com.jcraft.jsch.JSch
import com.jcraft.jsch.JSchException
import com.jcraft.jsch.Session
import com.jcraft.jsch.UIKeyboardInteractive
import com.jcraft.jsch.UserInfo
import com.quickserveradmin.data.AuthType
import com.quickserveradmin.data.Server
import java.net.ConnectException
import java.net.NoRouteToHostException
import java.net.SocketTimeoutException
import java.net.UnknownHostException
import java.security.MessageDigest
import java.util.Base64

class HostKeyMismatchException(val expected: String, val actual: String) :
    Exception("Host key changed: expected $expected, got $actual")

class SshConnection(val session: Session, val hostKeyFingerprint: String)

object SshConnector {

    fun connect(server: Server): SshConnection {
        val jsch = JSch()
        val hostKeys = TrustOnFirstUseRepository(server.hostKeyFingerprint)
        jsch.hostKeyRepository = hostKeys

        if (server.authType == AuthType.PRIVATE_KEY) {
            jsch.addIdentity(
                "key",
                server.privateKey.trim().toByteArray() + '\n'.code.toByte(),
                null,
                server.passphrase.takeIf { it.isNotEmpty() }?.toByteArray(),
            )
        }

        val session = jsch.getSession(server.username, server.host, server.port)
        session.setConfig("StrictHostKeyChecking", "yes")
        if (server.authType == AuthType.PASSWORD) {
            session.setPassword(server.password)
            session.userInfo = PasswordUserInfo(server.password)
            session.setConfig("PreferredAuthentications", "password,keyboard-interactive")
        } else {
            session.setConfig("PreferredAuthentications", "publickey")
        }
        session.serverAliveInterval = 15_000
        session.serverAliveCountMax = 4

        try {
            session.connect(15_000)
        } catch (e: JSchException) {
            hostKeys.mismatch?.let { throw HostKeyMismatchException(server.hostKeyFingerprint.orEmpty(), it) }
            throw e
        }
        return SshConnection(session, hostKeys.seen ?: server.hostKeyFingerprint.orEmpty())
    }

    fun describe(error: Throwable): String {
        val root = generateSequence(error) { it.cause }.last()
        return when {
            error is HostKeyMismatchException -> "Sunucu anahtarı değişmiş! Ortadaki adam saldırısı olabilir."
            root is UnknownHostException -> "Sunucu adresi çözümlenemedi."
            root is ConnectException || root is NoRouteToHostException -> "Sunucuya bağlanılamadı."
            root is SocketTimeoutException -> "Bağlantı zaman aşımına uğradı."
            error.message?.contains("Auth fail", ignoreCase = true) == true ||
                error.message?.contains("Auth cancel", ignoreCase = true) == true ||
                error.message?.contains("Too many authentication failures", ignoreCase = true) == true ->
                "Kimlik doğrulama başarısız. Sunucu parolayı veya anahtarı kabul etmedi.\n\n" +
                    "• Parolayı ve kullanıcı adını kontrol edin (başta/sonda boşluk olmasın).\n" +
                    "• root ile giriyorsanız sunucu root'a parolayla girişi kapatmış olabilir " +
                    "(sshd_config: PermitRootLogin prohibit-password)."
            error.message?.contains("invalid privatekey", ignoreCase = true) == true -> "Özel anahtar okunamadı."
            else -> error.message ?: error.javaClass.simpleName
        }
    }

    fun fingerprint(key: ByteArray): String {
        val digest = MessageDigest.getInstance("SHA-256").digest(key)
        return "SHA256:" + Base64.getEncoder().withoutPadding().encodeToString(digest)
    }
}

private class TrustOnFirstUseRepository(private val known: String?) : HostKeyRepository {

    var seen: String? = null
        private set
    var mismatch: String? = null
        private set

    override fun check(host: String?, key: ByteArray): Int {
        val fingerprint = SshConnector.fingerprint(key)
        seen = fingerprint
        return when (known) {
            null, fingerprint -> HostKeyRepository.OK
            else -> {
                mismatch = fingerprint
                HostKeyRepository.CHANGED
            }
        }
    }

    override fun add(hostkey: HostKey?, ui: UserInfo?) = Unit
    override fun remove(host: String?, type: String?) = Unit
    override fun remove(host: String?, type: String?, key: ByteArray?) = Unit
    override fun getKnownHostsRepositoryID(): String = "quickserveradmin"
    override fun getHostKey(): Array<HostKey> = emptyArray()
    override fun getHostKey(host: String?, type: String?): Array<HostKey> = emptyArray()
}

private class PasswordUserInfo(private val password: String) : UserInfo, UIKeyboardInteractive {
    private var passwordPrompted = false
    private var keyboardPrompted = false

    override fun getPassphrase(): String? = null
    override fun getPassword(): String = password
    override fun promptPassword(message: String?): Boolean {
        if (passwordPrompted) return false
        passwordPrompted = true
        return true
    }
    override fun promptPassphrase(message: String?) = false
    override fun promptYesNo(message: String?) = false
    override fun showMessage(message: String?) = Unit
    override fun promptKeyboardInteractive(
        destination: String?,
        name: String?,
        instruction: String?,
        prompt: Array<out String>,
        echo: BooleanArray?,
    ): Array<String>? {
        if (keyboardPrompted) return null
        keyboardPrompted = true
        return Array(prompt.size) { password }
    }
}
