package com.ventjournal.core.backup

import kotlinx.serialization.Serializable
import kotlinx.serialization.json.Json
import java.nio.ByteBuffer
import java.security.SecureRandom
import javax.crypto.Cipher
import javax.crypto.SecretKeyFactory
import javax.crypto.spec.GCMParameterSpec
import javax.crypto.spec.PBEKeySpec
import javax.crypto.spec.SecretKeySpec

/** One journal entry as stored in a backup file. Kept free of Android/Room types. */
@Serializable
data class BackupEntry(
    val createdAt: Long,
    val text: String,
    val reply: String? = null,
    val repliedAt: Long? = null,
)

enum class BackupError { NotABackup, WrongPasswordOrDamaged }

class BackupException(val error: BackupError, cause: Throwable? = null) : Exception(error.name, cause)

@Serializable
private data class BackupPayload(val version: Int, val entries: List<BackupEntry>)

/**
 * File layout: "VJB1" | 16-byte salt | 12-byte IV | AES-256-GCM ciphertext of the JSON payload.
 * Key = PBKDF2WithHmacSHA256(password, salt, 600,000 iterations, 256 bits).
 */
object BackupCodec {
    private val MAGIC = "VJB1".toByteArray(Charsets.US_ASCII)
    private const val SALT_LEN = 16
    private const val IV_LEN = 12
    private const val ITERATIONS = 600_000
    private const val MIN_PASSWORD = 8
    private val random = SecureRandom()
    private val json = Json { ignoreUnknownKeys = true }

    fun isAcceptablePassword(password: CharArray): Boolean = password.size >= MIN_PASSWORD

    fun encrypt(entries: List<BackupEntry>, password: CharArray): ByteArray {
        val salt = ByteArray(SALT_LEN).also(random::nextBytes)
        val iv = ByteArray(IV_LEN).also(random::nextBytes)
        val plain = json.encodeToString(BackupPayload.serializer(), BackupPayload(1, entries)).toByteArray(Charsets.UTF_8)
        val cipher = Cipher.getInstance("AES/GCM/NoPadding")
        cipher.init(Cipher.ENCRYPT_MODE, deriveKey(password, salt), GCMParameterSpec(128, iv))
        cipher.updateAAD(MAGIC)
        val sealed = cipher.doFinal(plain)
        return ByteBuffer.allocate(MAGIC.size + SALT_LEN + IV_LEN + sealed.size)
            .put(MAGIC).put(salt).put(iv).put(sealed).array()
    }

    fun decrypt(bytes: ByteArray, password: CharArray): Result<List<BackupEntry>> {
        if (bytes.size < MAGIC.size + SALT_LEN + IV_LEN + 16 || !bytes.copyOfRange(0, MAGIC.size).contentEquals(MAGIC)) {
            return Result.failure(BackupException(BackupError.NotABackup))
        }
        return try {
            var pos = MAGIC.size
            val salt = bytes.copyOfRange(pos, pos + SALT_LEN); pos += SALT_LEN
            val iv = bytes.copyOfRange(pos, pos + IV_LEN); pos += IV_LEN
            val cipher = Cipher.getInstance("AES/GCM/NoPadding")
            cipher.init(Cipher.DECRYPT_MODE, deriveKey(password, salt), GCMParameterSpec(128, iv))
            cipher.updateAAD(MAGIC)
            val plain = cipher.doFinal(bytes, pos, bytes.size - pos)
            Result.success(json.decodeFromString(BackupPayload.serializer(), String(plain, Charsets.UTF_8)).entries)
        } catch (e: Exception) {
            Result.failure(BackupException(BackupError.WrongPasswordOrDamaged, e))
        }
    }

    /** Entries from [incoming] not already present in [existing], matched on (createdAt, text). */
    fun newEntries(existing: List<BackupEntry>, incoming: List<BackupEntry>): List<BackupEntry> {
        val seen = existing.mapTo(HashSet()) { it.createdAt to it.text }
        return incoming.filter { seen.add(it.createdAt to it.text) }
    }

    private fun deriveKey(password: CharArray, salt: ByteArray): SecretKeySpec {
        val spec = PBEKeySpec(password, salt, ITERATIONS, 256)
        try {
            val raw = SecretKeyFactory.getInstance("PBKDF2WithHmacSHA256").generateSecret(spec).encoded
            return SecretKeySpec(raw, "AES")
        } finally {
            spec.clearPassword()
        }
    }
}
