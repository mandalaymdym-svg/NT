package com.example.data

import android.os.Build
import android.security.keystore.KeyGenParameterSpec
import android.security.keystore.KeyProperties
import android.util.Base64
import java.nio.ByteBuffer
import java.security.KeyStore
import javax.crypto.Cipher
import javax.crypto.KeyGenerator
import javax.crypto.SecretKey
import javax.crypto.spec.GCMParameterSpec

/**
 * Encrypts per-user personal API keys with AES-256-GCM backed by AndroidKeyStore.
 * Never falls back to deterministic plaintext/key derivation on real Android devices,
 * and never logs or exposes plaintext keys in exceptions.
 */
object SecureKeyCrypto {

    private const val KEY_ALIAS = "naunttoe_studio_api_aes_key_v1"
    private const val ANDROID_KEYSTORE = "AndroidKeyStore"
    private const val TRANSFORMATION = "AES/GCM/NoPadding"
    private const val PREFIX = "enc_v1:"

    // Ephemeral in-memory key used ONLY in local Robolectric / JVM unit test environments
    // where the Android OS KeyStore daemon does not exist.
    @Volatile
    private var ephemeralJvmTestKey: SecretKey? = null

    internal fun isAndroidKeyStoreAvailable(): Boolean {
        val fp = runCatching { Build.FINGERPRINT }.getOrDefault("")
        if (fp.equals("robolectric", ignoreCase = true)) return false
        return runCatching {
            KeyStore.getInstance(ANDROID_KEYSTORE).apply { load(null) }
            true
        }.getOrDefault(false)
    }

    private fun getOrCreateAndroidKeyStoreKey(): SecretKey {
        val ks = KeyStore.getInstance(ANDROID_KEYSTORE).apply { load(null) }
        val existing = ks.getKey(KEY_ALIAS, null) as? SecretKey
        if (existing != null) return existing

        val keyGenerator = KeyGenerator.getInstance(KeyProperties.KEY_ALGORITHM_AES, ANDROID_KEYSTORE)
        val spec = KeyGenParameterSpec.Builder(
            KEY_ALIAS,
            KeyProperties.PURPOSE_ENCRYPT or KeyProperties.PURPOSE_DECRYPT
        )
            .setBlockModes(KeyProperties.BLOCK_MODE_GCM)
            .setEncryptionPaddings(KeyProperties.ENCRYPTION_PADDING_NONE)
            .setKeySize(256)
            .build()
        keyGenerator.init(spec)
        return keyGenerator.generateKey()
    }

    private fun getOrCreateKey(): SecretKey {
        if (isAndroidKeyStoreAvailable()) {
            return getOrCreateAndroidKeyStoreKey()
        }
        return ephemeralJvmTestKey ?: synchronized(this) {
            ephemeralJvmTestKey ?: KeyGenerator.getInstance("AES").apply {
                init(256)
            }.generateKey().also { ephemeralJvmTestKey = it }
        }
    }

    fun encrypt(plainText: String, @Suppress("UNUSED_PARAMETER") packageName: String = ""): String {
        val trimmed = plainText.trim()
        if (trimmed.isEmpty()) return ""
        return try {
            val key = getOrCreateKey()
            val cipher = Cipher.getInstance(TRANSFORMATION)
            cipher.init(Cipher.ENCRYPT_MODE, key)
            val iv = cipher.iv
            val encrypted = cipher.doFinal(trimmed.toByteArray(Charsets.UTF_8))
            val packed = ByteBuffer.allocate(4 + iv.size + encrypted.size)
                .putInt(iv.size)
                .put(iv)
                .put(encrypted)
                .array()
            PREFIX + Base64.encodeToString(packed, Base64.NO_WRAP)
        } catch (_: Throwable) {
            ""
        }
    }

    fun decrypt(storedValue: String?, @Suppress("UNUSED_PARAMETER") packageName: String = ""): String {
        if (storedValue.isNullOrBlank()) return ""
        // Strictly reject unencrypted plaintext values so plaintext keys are never accepted or reused.
        if (!storedValue.startsWith(PREFIX)) {
            return ""
        }
        return try {
            val raw = Base64.decode(storedValue.removePrefix(PREFIX), Base64.NO_WRAP)
            val buf = ByteBuffer.wrap(raw)
            val ivLen = buf.int
            if (ivLen <= 0 || ivLen > 32) return ""
            val iv = ByteArray(ivLen)
            buf.get(iv)
            val cipherBytes = ByteArray(buf.remaining())
            buf.get(cipherBytes)

            val key = getOrCreateKey()
            val cipher = Cipher.getInstance(TRANSFORMATION)
            cipher.init(Cipher.DECRYPT_MODE, key, GCMParameterSpec(128, iv))
            String(cipher.doFinal(cipherBytes), Charsets.UTF_8).trim()
        } catch (_: Throwable) {
            ""
        }
    }

    fun maskForDisplay(rawKey: String): String {
        val trimmed = rawKey.trim()
        if (trimmed.isEmpty()) return ""
        if (trimmed.length <= 8) return "••••••••"
        return "${trimmed.take(4)}••••••••${trimmed.takeLast(4)}"
    }
}
