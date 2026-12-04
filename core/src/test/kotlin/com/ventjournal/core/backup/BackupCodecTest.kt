package com.ventjournal.core.backup

import org.junit.Test
import kotlin.test.assertContentEquals
import kotlin.test.assertEquals
import kotlin.test.assertTrue

class BackupCodecTest {
    private val entries = listOf(
        BackupEntry(createdAt = 1_000L, text = "Rough day at work.", reply = null, repliedAt = null),
        BackupEntry(createdAt = 2_000L, text = "Feeling a bit better.", reply = "That's good to hear.", repliedAt = 2_500L),
    )

    @Test fun round_trip_preserves_entries() {
        val bytes = BackupCodec.encrypt(entries, "correct horse".toCharArray())
        val result = BackupCodec.decrypt(bytes, "correct horse".toCharArray())
        assertEquals(entries, result.getOrThrow())
    }

    @Test fun file_starts_with_magic_and_is_not_plaintext() {
        val bytes = BackupCodec.encrypt(entries, "correct horse".toCharArray())
        assertContentEquals("VJB1".toByteArray(Charsets.US_ASCII), bytes.copyOfRange(0, 4))
        assertTrue(!String(bytes, Charsets.ISO_8859_1).contains("Rough day"))
    }

    @Test fun wrong_password_fails() {
        val bytes = BackupCodec.encrypt(entries, "correct horse".toCharArray())
        val result = BackupCodec.decrypt(bytes, "wrong password".toCharArray())
        assertTrue(result.isFailure)
        assertEquals(BackupError.WrongPasswordOrDamaged, (result.exceptionOrNull() as BackupException).error)
    }

    @Test fun truncated_file_fails_cleanly() {
        val bytes = BackupCodec.encrypt(entries, "correct horse".toCharArray())
        val result = BackupCodec.decrypt(bytes.copyOfRange(0, bytes.size / 2), "correct horse".toCharArray())
        assertTrue(result.isFailure)
    }

    @Test fun bad_magic_fails_as_not_a_backup() {
        val result = BackupCodec.decrypt("hello world, not a backup at all".toByteArray(), "x".toCharArray())
        assertEquals(BackupError.NotABackup, (result.exceptionOrNull() as BackupException).error)
    }

    @Test fun tiny_file_fails_as_not_a_backup() {
        val result = BackupCodec.decrypt(ByteArray(2), "x".toCharArray())
        assertEquals(BackupError.NotABackup, (result.exceptionOrNull() as BackupException).error)
    }

    @Test fun two_exports_differ_because_of_random_salt_and_iv() {
        val a = BackupCodec.encrypt(entries, "correct horse".toCharArray())
        val b = BackupCodec.encrypt(entries, "correct horse".toCharArray())
        assertTrue(!a.contentEquals(b))
    }

    @Test fun password_rule_is_at_least_8_characters() {
        assertTrue(!BackupCodec.isAcceptablePassword("1234567".toCharArray()))
        assertTrue(BackupCodec.isAcceptablePassword("12345678".toCharArray()))
    }

    @Test fun merge_skips_duplicates_by_createdAt_and_text() {
        val existing = listOf(entries[0])
        val toAdd = BackupCodec.newEntries(existing = existing, incoming = entries)
        assertEquals(listOf(entries[1]), toAdd)
        assertEquals(emptyList(), BackupCodec.newEntries(existing = entries, incoming = entries))
    }
}
