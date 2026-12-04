package com.ventjournal.app.settings

import android.content.Context
import android.security.keystore.KeyGenParameterSpec
import android.security.keystore.KeyProperties
import android.util.Base64
import java.security.KeyStore
import javax.crypto.Cipher
import javax.crypto.KeyGenerator
import javax.crypto.SecretKey
import javax.crypto.spec.GCMParameterSpec

/** Encrypts/decrypts small secrets. Swappable so tests can run without the Android Keystore. */
interface Crypter {
    fun encrypt(plain: ByteArray): ByteArray
    fun decrypt(sealed: ByteArray): ByteArray
}

/** AES-GCM with a Keystore key that needs no fingerprint (the app is already unlocked when this is used). */
class KeystoreCrypter(private val alias: String = "api_key_key") : Crypter {
    private val ks = KeyStore.getInstance("AndroidKeyStore").apply { load(null) }

    private fun key(): SecretKey = (ks.getKey(alias, null) as SecretKey?) ?: KeyGenerator
        .getInstance(KeyProperties.KEY_ALGORITHM_AES, "AndroidKeyStore").run {
            init(
                KeyGenParameterSpec.Builder(alias, KeyProperties.PURPOSE_ENCRYPT or KeyProperties.PURPOSE_DECRYPT)
                    .setBlockModes(KeyProperties.BLOCK_MODE_GCM)
                    .setEncryptionPaddings(KeyProperties.ENCRYPTION_PADDING_NONE)
                    .setKeySize(256)
                    .build()
            )
            generateKey()
        }

    override fun encrypt(plain: ByteArray): ByteArray {
        val c = Cipher.getInstance("AES/GCM/NoPadding").apply { init(Cipher.ENCRYPT_MODE, key()) }
        return byteArrayOf(c.iv.size.toByte()) + c.iv + c.doFinal(plain)
    }

    override fun decrypt(sealed: ByteArray): ByteArray {
        val n = sealed[0].toInt()
        val c = Cipher.getInstance("AES/GCM/NoPadding")
            .apply { init(Cipher.DECRYPT_MODE, key(), GCMParameterSpec(128, sealed.copyOfRange(1, 1 + n))) }
        return c.doFinal(sealed, 1 + n, sealed.size - 1 - n)
    }
}

class ApiKeyStore(context: Context, private val crypter: Crypter = KeystoreCrypter()) {
    private val prefs = context.getSharedPreferences("settings", Context.MODE_PRIVATE)

    fun get(): String? = prefs.getString(KEY, null)?.let {
        runCatching { String(crypter.decrypt(Base64.decode(it, Base64.NO_WRAP)), Charsets.UTF_8) }.getOrNull()
    }

    fun set(apiKey: String) {
        val sealed = crypter.encrypt(apiKey.trim().toByteArray(Charsets.UTF_8))
        prefs.edit().putString(KEY, Base64.encodeToString(sealed, Base64.NO_WRAP)).apply()
    }

    fun clear() { prefs.edit().remove(KEY).apply() }

    private companion object { const val KEY = "api_key_sealed" }
}
