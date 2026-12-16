package com.quickserveradmin.ssh

import com.jcraft.jsch.JSch
import com.jcraft.jsch.KeyPair
import org.bouncycastle.crypto.params.Ed25519PrivateKeyParameters
import java.io.ByteArrayOutputStream
import java.io.DataOutputStream
import java.security.SecureRandom
import java.util.Base64

object SshKeys {

    const val DEFAULT_COMMENT = "quickserveradmin"

    fun generateEd25519(comment: String = DEFAULT_COMMENT): String {
        val random = SecureRandom()
        val privateKey = Ed25519PrivateKeyParameters(random)
        val seed = privateKey.encoded
        val publicKey = privateKey.generatePublicKey().encoded
        val publicBlob = sshBuffer {
            writeSshString("ssh-ed25519".toByteArray())
            writeSshString(publicKey)
        }
        val check = random.nextInt()
        val privateSection = sshBuffer {
            writeInt(check)
            writeInt(check)
            writeSshString("ssh-ed25519".toByteArray())
            writeSshString(publicKey)
            writeSshString(seed + publicKey)
            writeSshString(comment.toByteArray())
            var pad = 1
            while (size() % 8 != 0) write(pad++)
        }
        val body = sshBuffer {
            write("openssh-key-v1".toByteArray())
            write(0)
            writeSshString("none".toByteArray())
            writeSshString("none".toByteArray())
            writeSshString(ByteArray(0))
            writeInt(1)
            writeSshString(publicBlob)
            writeSshString(privateSection)
        }
        seed.fill(0)
        val encoded = Base64.getEncoder().encodeToString(body).chunked(70).joinToString("\n")
        return "-----BEGIN OPENSSH PRIVATE KEY-----\n$encoded\n-----END OPENSSH PRIVATE KEY-----\n"
    }

    private fun sshBuffer(block: DataOutputStream.() -> Unit): ByteArray {
        val bytes = ByteArrayOutputStream()
        DataOutputStream(bytes).use(block)
        return bytes.toByteArray()
    }

    private fun DataOutputStream.writeSshString(value: ByteArray) {
        writeInt(value.size)
        write(value)
    }

    fun publicKeyOf(privateKey: String, passphrase: String = "", comment: String = DEFAULT_COMMENT): String? {
        if (privateKey.isBlank()) return null
        return try {
            val pair = KeyPair.load(JSch(), privateKey.trim().toByteArray() + '\n'.code.toByte(), null)
            if (pair.isEncrypted && !pair.decrypt(passphrase)) return null
            val out = ByteArrayOutputStream()
            pair.writePublicKey(out, comment)
            pair.dispose()
            out.toString(Charsets.UTF_8.name()).trim()
        } catch (_: Exception) {
            null
        }
    }

    fun installCommand(publicKey: String): String =
        "mkdir -p ~/.ssh && chmod 700 ~/.ssh && echo '$publicKey' >> ~/.ssh/authorized_keys && chmod 600 ~/.ssh/authorized_keys"
}
