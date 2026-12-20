package com.qbitdash.app.util

import android.security.keystore.KeyGenParameterSpec
import android.security.keystore.KeyProperties
import java.security.KeyStore
import java.util.Base64
import java.util.concurrent.ConcurrentHashMap
import javax.crypto.Cipher
import javax.crypto.KeyGenerator
import javax.crypto.SecretKey
import javax.crypto.spec.GCMParameterSpec

/**
 * Encrypts sensitive strings (PC WebUI passwords & custom auth header values) on-device
 * using an Android Keystore AES-256-GCM key before writing to DataStore.
 *
 * Format: "enc:v1:<base64(12-byte IV)>:<base64(ciphertext + 128-bit GCM auth tag)>"
 *
 * Legacy plaintext values (without the "enc:v1:" prefix) are returned as-is by [decrypt]
 * so existing installations migrate seamlessly on the next settings write.
 */
object SecretCrypto {

    private const val ANDROID_KEYSTORE = "AndroidKeyStore"
    private const val KEY_ALIAS = "qbitdash_server_password_key_v1"
    private const val TRANSFORMATION = "AES/GCM/NoPadding"
    private const val PREFIX = "enc:v1:"
    private const val GCM_TAG_BITS = 128
    private const val MAX_DECRYPT_CACHE_ENTRIES = 128

    @Volatile
    private var cachedKey: SecretKey? = null
    private val keyLock = Any()

    // In-memory cache of ciphertext -> decrypted secret so repeated reads avoid Android Keystore Binder IPC
    private val decryptCache = ConcurrentHashMap<String, String>()

    private fun getOrCreateKey(): SecretKey? {
        cachedKey?.let { return it }
        synchronized(keyLock) {
            cachedKey?.let { return it }
            return runCatching {
                val ks = KeyStore.getInstance(ANDROID_KEYSTORE).apply { load(null) }
                val existing = ks.getKey(KEY_ALIAS, null) as? SecretKey
                if (existing != null) {
                    cachedKey = existing
                    return@runCatching existing
                }

                val keyGen = KeyGenerator.getInstance(KeyProperties.KEY_ALGORITHM_AES, ANDROID_KEYSTORE)
                val spec = KeyGenParameterSpec.Builder(
                    KEY_ALIAS,
                    KeyProperties.PURPOSE_ENCRYPT or KeyProperties.PURPOSE_DECRYPT
                )
                    .setBlockModes(KeyProperties.BLOCK_MODE_GCM)
                    .setEncryptionPaddings(KeyProperties.ENCRYPTION_PADDING_NONE)
                    .setKeySize(256)
                    .setRandomizedEncryptionRequired(true)
                    .build()
                keyGen.init(spec)
                keyGen.generateKey().also { cachedKey = it }
            }.getOrNull()
        }
    }

    fun isEncrypted(value: String): Boolean = value.startsWith(PREFIX)

    fun encrypt(plaintext: String): String {
        if (plaintext.isEmpty()) return ""
        if (plaintext.startsWith(PREFIX)) return plaintext
        val key = getOrCreateKey() ?: return plaintext
        return runCatching {
            val cipher = Cipher.getInstance(TRANSFORMATION)
            cipher.init(Cipher.ENCRYPT_MODE, key)
            val iv = cipher.iv
            val ciphertext = cipher.doFinal(plaintext.toByteArray(Charsets.UTF_8))
            val enc = Base64.getEncoder()
            val encoded = "$PREFIX${enc.encodeToString(iv)}:${enc.encodeToString(ciphertext)}"
            cacheDecrypted(encoded, plaintext)
            encoded
        }.getOrDefault(plaintext)
    }

    fun decrypt(stored: String): String {
        if (stored.isEmpty()) return ""
        if (!stored.startsWith(PREFIX)) {
            // Transparent legacy plaintext migration
            return stored
        }
        decryptCache[stored]?.let { return it }

        val key = getOrCreateKey() ?: return ""
        return runCatching {
            val payload = stored.removePrefix(PREFIX)
            val colonIdx = payload.indexOf(':')
            if (colonIdx <= 0 || colonIdx >= payload.lastIndex) return@runCatching ""
            val dec = Base64.getDecoder()
            val iv = dec.decode(payload.substring(0, colonIdx))
            val ciphertext = dec.decode(payload.substring(colonIdx + 1))
            val cipher = Cipher.getInstance(TRANSFORMATION)
            cipher.init(Cipher.DECRYPT_MODE, key, GCMParameterSpec(GCM_TAG_BITS, iv))
            val plaintext = String(cipher.doFinal(ciphertext), Charsets.UTF_8)
            cacheDecrypted(stored, plaintext)
            plaintext
        }.getOrDefault("")
    }

    private fun cacheDecrypted(ciphertext: String, plaintext: String) {
        if (decryptCache.size >= MAX_DECRYPT_CACHE_ENTRIES) {
            decryptCache.clear()
        }
        decryptCache[ciphertext] = plaintext
    }
}
