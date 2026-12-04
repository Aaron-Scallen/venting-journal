package com.ventjournal.app.security

import android.content.Context
import android.security.keystore.KeyGenParameterSpec
import android.security.keystore.KeyProperties
import java.io.File
import java.security.KeyStore
import java.security.SecureRandom
import javax.crypto.Cipher
import javax.crypto.KeyGenerator
import javax.crypto.SecretKey
import javax.crypto.spec.GCMParameterSpec

/** Where the journal's lock stands before an unlock attempt. */
enum class KeyState {
    FirstRun, Ready, KeyLost;

    companion object {
        fun of(keyFileExists: Boolean, keyAliasExists: Boolean, databaseExists: Boolean): KeyState = when {
            keyFileExists && keyAliasExists -> Ready
            !databaseExists -> FirstRun          // nothing to lose: safe to (re)create the lock
            else -> KeyLost                      // a journal exists but its lock is gone: never silently reset
        }
    }
}

class KeyLostException : Exception("The journal's lock key is gone")

object KeyFile {
    /** Write via temp file + rename so a crash never leaves a half-written key. */
    fun writeAtomically(target: File, bytes: ByteArray) {
        val tmp = File(target.parentFile, target.name + ".tmp")
        tmp.writeBytes(bytes)
        if (!tmp.renameTo(target)) { target.delete(); check(tmp.renameTo(target)) { "could not save key" } }
    }
}

/**
 * Holds the random database passphrase, wrapped by an Android Keystore key that only works
 * right after a fingerprint or the phone's PIN. The wrapped bytes live in noBackupFilesDir.
 */
class KeyManager(private val context: Context) {
    private val file = File(context.noBackupFilesDir, "db_key.bin")
    private val keyStore = KeyStore.getInstance(ANDROID_KEYSTORE).apply { load(null) }

    fun state(): KeyState = KeyState.of(
        keyFileExists = file.exists(),
        keyAliasExists = keyStore.containsAlias(ALIAS),
        databaseExists = context.getDatabasePath(DB_NAME).exists(),
    )

    /** A cipher to hand to BiometricPrompt. First run: encrypt mode. Later: decrypt mode with the stored IV. */
    fun cipherForUnwrap(): Cipher {
        val cipher = Cipher.getInstance(TRANSFORMATION)
        val state = state()
        if (state == KeyState.KeyLost) throw KeyLostException()
        if (state == KeyState.Ready) {
            val stored = file.readBytes()
            val iv = stored.copyOfRange(1, 1 + stored[0].toInt())
            cipher.init(Cipher.DECRYPT_MODE, existingKey(), GCMParameterSpec(128, iv))
        } else {
            file.delete() // FirstRun: only leftovers with no journal behind them
            cipher.init(Cipher.ENCRYPT_MODE, createKey())
        }
        return cipher
    }

    /** Given the cipher BiometricPrompt authenticated, return the database passphrase (creating it on first run). */
    fun unwrapPassphrase(authenticated: Cipher): ByteArray {
        if (file.exists()) {
            val stored = file.readBytes()
            val ivLen = stored[0].toInt()
            return authenticated.doFinal(stored, 1 + ivLen, stored.size - 1 - ivLen)
        }
        val passphrase = ByteArray(32).also { SecureRandom().nextBytes(it) }
        val wrapped = authenticated.doFinal(passphrase)
        val iv = authenticated.iv
        KeyFile.writeAtomically(file, byteArrayOf(iv.size.toByte()) + iv + wrapped)
        return passphrase
    }

    /** Deletes the journal and its lock. Only after Aaron confirms, when the lock is lost. */
    fun startFresh() {
        listOf("", "-wal", "-shm", "-journal").forEach { context.getDatabasePath(DB_NAME + it).delete() }
        file.delete()
        if (keyStore.containsAlias(ALIAS)) keyStore.deleteEntry(ALIAS)
    }

    private fun existingKey(): SecretKey = keyStore.getKey(ALIAS, null) as SecretKey

    private fun createKey(): SecretKey {
        val spec = KeyGenParameterSpec.Builder(ALIAS, KeyProperties.PURPOSE_ENCRYPT or KeyProperties.PURPOSE_DECRYPT)
            .setBlockModes(KeyProperties.BLOCK_MODE_GCM)
            .setEncryptionPaddings(KeyProperties.ENCRYPTION_PADDING_NONE)
            .setKeySize(256)
            .setUserAuthenticationRequired(true)
            .setUserAuthenticationParameters(0, KeyProperties.AUTH_BIOMETRIC_STRONG or KeyProperties.AUTH_DEVICE_CREDENTIAL)
            // Adding a new fingerprint must never lock Aaron out of his own entries.
            .setInvalidatedByBiometricEnrollment(false)
            .build()
        return KeyGenerator.getInstance(KeyProperties.KEY_ALGORITHM_AES, ANDROID_KEYSTORE).run {
            init(spec); generateKey()
        }
    }

    companion object {
        private const val ANDROID_KEYSTORE = "AndroidKeyStore"
        private const val ALIAS = "journal_db_key"
        const val DB_NAME = "journal.db"
        private const val TRANSFORMATION = "AES/GCM/NoPadding"
    }
}
