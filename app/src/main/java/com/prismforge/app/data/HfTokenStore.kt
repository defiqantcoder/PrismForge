package com.prismforge.app.data

import android.content.Context
import android.security.keystore.KeyGenParameterSpec
import android.security.keystore.KeyProperties
import java.io.File
import java.security.KeyStore
import javax.crypto.Cipher
import javax.crypto.KeyGenerator
import javax.crypto.SecretKey
import javax.crypto.spec.GCMParameterSpec

/**
 * Android Keystore (`AES/GCM/NoPadding`) encrypted store for the user's optional
 * BYOK Hugging Face token (`hf_...`).
 *
 * Security guarantees:
 * - Never stores plaintext tokens in DataStore or SharedPreferences.
 * - Never logs token material.
 * - Stores wrapped ciphertext strictly inside app-private `filesDir/secrets/hf_token.bin`
 *   (excluded from backup because `allowBackup="false"` in AndroidManifest.xml).
 */
class HfTokenStore(private val secretsDir: File) {

    constructor(context: Context) : this(File(context.applicationContext.filesDir, SECRETS_DIR))

    private val tokenFile: File
        get() = File(secretsDir, TOKEN_FILE_NAME)

    @Synchronized
    fun hasToken(): Boolean = tokenFile.exists() && tokenFile.length() > 1L

    @Synchronized
    fun saveToken(rawToken: String): Boolean {
        val trimmed = rawToken.trim()
        if (trimmed.isEmpty()) return false
        return runCatching {
            secretsDir.mkdirs()
            val cipher = Cipher.getInstance(TRANSFORMATION)
            cipher.init(Cipher.ENCRYPT_MODE, getOrCreateSecretKey())
            val iv = cipher.iv
            val ciphertext = cipher.doFinal(trimmed.toByteArray(Charsets.UTF_8))

            val tempFile = File(secretsDir, "$TOKEN_FILE_NAME.tmp")
            tempFile.outputStream().use { out ->
                out.write(iv.size)
                out.write(iv)
                out.write(ciphertext)
            }
            if (tokenFile.exists()) tokenFile.delete()
            if (!tempFile.renameTo(tokenFile)) {
                tempFile.copyTo(tokenFile, overwrite = true)
                tempFile.delete()
            }
            true
        }.getOrDefault(false)
    }

    @Synchronized
    fun readToken(): String? {
        if (!hasToken()) return null
        return runCatching {
            val bytes = tokenFile.readBytes()
            val ivLen = bytes[0].toInt() and 0xFF
            if (ivLen <= 0 || bytes.size <= 1 + ivLen) return@runCatching null
            val iv = bytes.copyOfRange(1, 1 + ivLen)
            val ciphertext = bytes.copyOfRange(1 + ivLen, bytes.size)

            val cipher = Cipher.getInstance(TRANSFORMATION)
            cipher.init(Cipher.DECRYPT_MODE, getOrCreateSecretKey(), GCMParameterSpec(GCM_TAG_BITS, iv))
            String(cipher.doFinal(ciphertext), Charsets.UTF_8).takeIf { it.isNotBlank() }
        }.getOrNull()
    }

    @Synchronized
    fun deleteToken(): Boolean {
        if (!tokenFile.exists()) return false
        return runCatching { tokenFile.delete() }.getOrDefault(false)
    }

    private fun getOrCreateSecretKey(): SecretKey {
        val keyStore = KeyStore.getInstance(ANDROID_KEYSTORE).apply { load(null) }
        val existing = keyStore.getKey(KEY_ALIAS, null) as? SecretKey
        if (existing != null) return existing

        val generator = KeyGenerator.getInstance(KeyProperties.KEY_ALGORITHM_AES, ANDROID_KEYSTORE)
        val spec = KeyGenParameterSpec.Builder(
            KEY_ALIAS,
            KeyProperties.PURPOSE_ENCRYPT or KeyProperties.PURPOSE_DECRYPT
        )
            .setBlockModes(KeyProperties.BLOCK_MODE_GCM)
            .setEncryptionPaddings(KeyProperties.ENCRYPTION_PADDING_NONE)
            .setKeySize(256)
            .build()
        generator.init(spec)
        return generator.generateKey()
    }

    companion object {
        private const val ANDROID_KEYSTORE = "AndroidKeyStore"
        private const val KEY_ALIAS = "prismforge_hf_token_key"
        private const val TRANSFORMATION = "AES/GCM/NoPadding"
        private const val GCM_TAG_BITS = 128
        const val SECRETS_DIR = "secrets"
        private const val TOKEN_FILE_NAME = "hf_token.bin"

        /**
         * Pure-Kotlin display masker (e.g., `hf_•••••abcd`). Never leaks middle characters.
         */
        fun maskToken(rawToken: String?): String {
            val token = rawToken?.trim().orEmpty()
            if (token.isEmpty()) return ""
            if (token.length <= 7) {
                return "•••••"
            }
            val prefix = if (token.startsWith("hf_")) "hf_" else token.take(2)
            val suffix = token.takeLast(4)
            return "$prefix•••••$suffix"
        }
    }
}
