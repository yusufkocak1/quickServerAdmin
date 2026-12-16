package com.quickserveradmin.data

import org.junit.Assert.assertArrayEquals
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.fail
import org.junit.Test

class BackupCodecTest {

    private val data = BackupData(
        createdAt = 1_700_000_000_000,
        servers = listOf(
            Server(
                id = "a", name = "Üretim sunucusu", host = "10.0.0.1", username = "root", password = "çok-gizli-ş",
                shortcuts = listOf(Shortcut(name = "Portainer", type = ShortcutType.PORTAINER, url = "https://x:9443", password = "ptr_123")),
                monitoring = MonitoringSettings(enabled = true, diskThresholdPercent = 85),
                portForwards = listOf(PortForwardRule(name = "DB", localPort = 15432, remotePort = 5432)),
            ),
        ),
        snippets = listOf(Snippet(name = "Disk", command = "df -h")),
    )

    @Test
    fun roundTripsAllData() {
        val encrypted = BackupCodec.encrypt(data, "Parola123!".toCharArray())
        assertEquals(data, BackupCodec.decrypt(encrypted, "Parola123!".toCharArray()))
    }

    @Test
    fun doesNotLeakSecretsInCiphertext() {
        val text = String(BackupCodec.encrypt(data, "Parola123!".toCharArray()), Charsets.ISO_8859_1)
        assertFalse(text.contains("ptr_123"))
        assertFalse(text.contains("10.0.0.1"))
    }

    @Test
    fun rejectsWrongPasswordAndTampering() {
        val encrypted = BackupCodec.encrypt(data, "Parola123!".toCharArray())
        expect<BackupPasswordException> { BackupCodec.decrypt(encrypted, "yanlis".toCharArray()) }
        val tampered = encrypted.copyOf().also { it[it.size - 5] = (it[it.size - 5].toInt() xor 1).toByte() }
        expect<BackupPasswordException> { BackupCodec.decrypt(tampered, "Parola123!".toCharArray()) }
        expect<BackupFormatException> { BackupCodec.decrypt("hello".toByteArray(), "x".toCharArray()) }
    }

    @Test
    fun usesFreshSaltAndIvEachTime() {
        val first = BackupCodec.encrypt(data, "p".toCharArray())
        val second = BackupCodec.encrypt(data, "p".toCharArray())
        assertFalse(first.contentEquals(second))
        assertArrayEquals("QSABK1".toByteArray(), first.copyOfRange(0, 6))
    }

    @Test
    fun mergeReplacesSameIdsAndAppendsNewOnes() {
        val existing = listOf(Server(id = "a", name = "Eski", host = "h", username = "u"), Server(id = "b", name = "B", host = "h", username = "u"))
        val incoming = listOf(Server(id = "a", name = "Yeni", host = "h", username = "u"), Server(id = "c", name = "C", host = "h", username = "u"))
        assertEquals(listOf("Yeni", "B", "C"), BackupCodec.merge(existing, incoming).map { it.name })
    }

    private inline fun <reified T : Throwable> expect(block: () -> Unit) {
        try {
            block()
            fail("expected ${T::class.simpleName}")
        } catch (e: Throwable) {
            if (e !is T) throw e
        }
    }
}
