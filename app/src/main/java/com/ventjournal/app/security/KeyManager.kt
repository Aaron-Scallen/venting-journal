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

/**
 * Holds the random database passphrase, wrapped by an Android Keystore key that only works
 * right after a fingerprint or the phone's PIN. The wrapped bytes live in noBackupFilesDir.
 */
class KeyManager(context: Context) {
    private val file = File(context.noBackupFilesDir, "db_key.bin")
    private val keyStore = KeyStore.getInstance(ANDROID_KEYSTORE).apply { load(null) }

    val isSetUp: Boolean get() = file.exists() && keyStore.containsAlias(ALIAS)

    /** A cipher to hand to BiometricPrompt. First run: encrypt mode. Later: decrypt mode with the stored IV. */
    fun cipherForUnwrap(): Cipher {
        val cipher = Cipher.getInstance(TRANSFORMATION)
        if (isSetUp) {
            val stored = file.readBytes()
            val iv = stored.copyOfRange(1, 1 + stored[0].toInt())
            cipher.init(Cipher.DECRYPT_MODE, existingKey(), GCMParameterSpec(128, iv))
        } else {
            file.delete()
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
        file.writeBytes(byteArrayOf(iv.size.toByte()) + iv + wrapped)
        return passphrase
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
        private const val TRANSFORMATION = "AES/GCM/NoPadding"
    }
}
