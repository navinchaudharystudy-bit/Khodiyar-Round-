package com.example.util

import android.util.Base64
import java.security.SecureRandom
import javax.crypto.Cipher
import javax.crypto.SecretKey
import javax.crypto.SecretKeyFactory
import javax.crypto.spec.GCMParameterSpec
import javax.crypto.spec.PBEKeySpec
import javax.crypto.spec.SecretKeySpec

data class EncryptedAiKeyPayload(
    val encryptedKey: String,
    val iv: String
)

/**
 * Encrypts and decrypts the shared Gemini API key with AES-256-GCM in memory.
 * Uses a project-scoped derived key so all authorized app devices on the same
 * Firebase project can decrypt the key in memory without storing plaintext keys
 * in Firestore or DataStore.
 */
object AiKeyCryptoHelper {
    private const val TRANSFORMATION = "AES/GCM/NoPadding"
    private const val KEY_ALGORITHM = "AES"
    private const val KDF_ALGORITHM = "PBKDF2WithHmacSHA256"
    private const val KEY_LENGTH_BITS = 256
    private const val GCM_TAG_LENGTH_BITS = 128
    private const val IV_LENGTH_BYTES = 12
    private const val ITERATION_COUNT = 10_000
    private const val LOCAL_PREFIX = "enc_v1:"

    // Non-secret app/project scope context for deterministic cross-device derivation
    private const val SCOPE_ID = "khodiyarroundfieldapp"
    private const val SCOPE_CONTEXT = "girnar-forest-ai-config-v1"
    private val SCOPE_SALT = "gujarat-forest-khodiyar-round-gcm-salt".toByteArray(Charsets.UTF_8)

    private val secureRandom = SecureRandom()

    private val secretKey: SecretKey by lazy {
        val passChars = "$SCOPE_ID|$SCOPE_CONTEXT".toCharArray()
        val keyBytes = try {
            val spec = PBEKeySpec(passChars, SCOPE_SALT, ITERATION_COUNT, KEY_LENGTH_BITS)
            val factory = SecretKeyFactory.getInstance(KDF_ALGORITHM)
            factory.generateSecret(spec).encoded
        } catch (_: Exception) {
            val md = java.security.MessageDigest.getInstance("SHA-256")
            md.update(SCOPE_SALT)
            md.digest("$SCOPE_ID|$SCOPE_CONTEXT".toByteArray(Charsets.UTF_8))
        } finally {
            passChars.fill('\u0000')
        }
        SecretKeySpec(keyBytes, KEY_ALGORITHM)
    }

    fun encrypt(plainApiKey: String): EncryptedAiKeyPayload? {
        val trimmed = plainApiKey.trim()
        if (trimmed.isEmpty()) return null
        return try {
            val ivBytes = ByteArray(IV_LENGTH_BYTES)
            secureRandom.nextBytes(ivBytes)
            val cipher = Cipher.getInstance(TRANSFORMATION)
            cipher.init(Cipher.ENCRYPT_MODE, secretKey, GCMParameterSpec(GCM_TAG_LENGTH_BITS, ivBytes))
            val cipherBytes = cipher.doFinal(trimmed.toByteArray(Charsets.UTF_8))
            EncryptedAiKeyPayload(
                encryptedKey = Base64.encodeToString(cipherBytes, Base64.NO_WRAP),
                iv = Base64.encodeToString(ivBytes, Base64.NO_WRAP)
            )
        } catch (_: Exception) {
            null
        }
    }

    fun decrypt(encryptedKey: String, iv: String): String {
        val encTrimmed = encryptedKey.trim()
        val ivTrimmed = iv.trim()
        if (encTrimmed.isEmpty() || ivTrimmed.isEmpty()) return ""
        return try {
            val cipherBytes = Base64.decode(encTrimmed, Base64.NO_WRAP)
            val ivBytes = Base64.decode(ivTrimmed, Base64.NO_WRAP)
            if (ivBytes.size != IV_LENGTH_BYTES || cipherBytes.isEmpty()) return ""
            val cipher = Cipher.getInstance(TRANSFORMATION)
            cipher.init(Cipher.DECRYPT_MODE, secretKey, GCMParameterSpec(GCM_TAG_LENGTH_BITS, ivBytes))
            val plainBytes = cipher.doFinal(cipherBytes)
            String(plainBytes, Charsets.UTF_8).trim()
        } catch (_: Exception) {
            ""
        }
    }

    fun packForLocalCache(plainApiKey: String): String {
        val payload = encrypt(plainApiKey) ?: return ""
        return "$LOCAL_PREFIX${payload.iv}:${payload.encryptedKey}"
    }

    fun unpackFromLocalCache(storedValue: String): String {
        val trimmed = storedValue.trim()
        if (trimmed.isEmpty()) return ""
        if (!trimmed.startsWith(LOCAL_PREFIX)) {
            // Legacy plaintext entry before migration
            return trimmed
        }
        val body = trimmed.removePrefix(LOCAL_PREFIX)
        val sep = body.indexOf(':')
        if (sep <= 0 || sep >= body.lastIndex) return ""
        val iv = body.substring(0, sep)
        val cipher = body.substring(sep + 1)
        return decrypt(cipher, iv)
    }

    fun isEncryptedLocalEntry(storedValue: String): Boolean {
        return storedValue.trim().startsWith(LOCAL_PREFIX)
    }

    /**
     * Strips any API key query parameter or potential Google API key fragment from error text.
     */
    fun sanitizeErrorMessage(raw: String?): String {
        if (raw.isNullOrBlank()) return ""
        return raw
            .replace(Regex("key=[^&\\s]+", RegexOption.IGNORE_CASE), "key=***")
            .replace(Regex("AIza[0-9A-Za-z_\\-]{20,}"), "AIza***")
    }
}
