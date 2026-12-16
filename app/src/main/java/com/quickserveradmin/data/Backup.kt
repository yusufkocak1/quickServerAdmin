package com.quickserveradmin.data

import kotlinx.serialization.Serializable
import kotlinx.serialization.encodeToString
import kotlinx.serialization.json.Json
import java.security.SecureRandom
import javax.crypto.AEADBadTagException
import javax.crypto.Cipher
import javax.crypto.SecretKeyFactory
import javax.crypto.spec.GCMParameterSpec
import javax.crypto.spec.PBEKeySpec
import javax.crypto.spec.SecretKeySpec

@Serializable
data class BackupData(
    val version: Int = 1,
    val createdAt: Long,
    val servers: List<Server>,
    val snippets: List<Snippet>,
)

class BackupPasswordException : Exception("Parola yanlış ya da dosya bozulmuş.")

class BackupFormatException : Exception("Bu dosya bir QuickServerAdmin yedeği değil.")

object BackupCodec {

    private val MAGIC = "QSABK1".toByteArray()
    private const val SALT_SIZE = 16
    private const val IV_SIZE = 12
    private const val ITERATIONS = 210_000
    private val json = Json { ignoreUnknownKeys = true; encodeDefaults = true }

    fun encrypt(data: BackupData, password: CharArray): ByteArray {
        val random = SecureRandom()
        val salt = ByteArray(SALT_SIZE).also(random::nextBytes)
        val iv = ByteArray(IV_SIZE).also(random::nextBytes)
        val cipher = Cipher.getInstance("AES/GCM/NoPadding")
        cipher.init(Cipher.ENCRYPT_MODE, deriveKey(password, salt), GCMParameterSpec(128, iv))
        cipher.updateAAD(MAGIC)
        val encrypted = cipher.doFinal(json.encodeToString(data).toByteArray(Charsets.UTF_8))
        return MAGIC + salt + iv + encrypted
    }

    fun decrypt(bytes: ByteArray, password: CharArray): BackupData {
        if (bytes.size < MAGIC.size + SALT_SIZE + IV_SIZE + 16 || !bytes.copyOfRange(0, MAGIC.size).contentEquals(MAGIC)) {
            throw BackupFormatException()
        }
        var offset = MAGIC.size
        val salt = bytes.copyOfRange(offset, offset + SALT_SIZE).also { offset += SALT_SIZE }
        val iv = bytes.copyOfRange(offset, offset + IV_SIZE).also { offset += IV_SIZE }
        val cipher = Cipher.getInstance("AES/GCM/NoPadding")
        cipher.init(Cipher.DECRYPT_MODE, deriveKey(password, salt), GCMParameterSpec(128, iv))
        cipher.updateAAD(MAGIC)
        val plain = try {
            cipher.doFinal(bytes, offset, bytes.size - offset)
        } catch (_: AEADBadTagException) {
            throw BackupPasswordException()
        }
        return json.decodeFromString(String(plain, Charsets.UTF_8))
    }

    fun merge(existing: List<Server>, incoming: List<Server>): List<Server> {
        val byId = incoming.associateBy { it.id }
        return existing.map { byId[it.id] ?: it } + incoming.filter { server -> existing.none { it.id == server.id } }
    }

    private fun deriveKey(password: CharArray, salt: ByteArray): SecretKeySpec {
        val spec = PBEKeySpec(password, salt, ITERATIONS, 256)
        val key = SecretKeyFactory.getInstance("PBKDF2WithHmacSHA256").generateSecret(spec).encoded
        spec.clearPassword()
        return SecretKeySpec(key, "AES")
    }
}
