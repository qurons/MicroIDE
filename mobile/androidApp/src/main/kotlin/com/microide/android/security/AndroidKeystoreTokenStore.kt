package com.microide.android.security

import android.content.Context
import android.security.keystore.KeyGenParameterSpec
import android.security.keystore.KeyProperties
import android.util.Base64
import com.microide.core.common.security.AuthTokens
import com.microide.core.common.security.SecureTokenStore
import java.security.KeyStore
import javax.crypto.Cipher
import javax.crypto.KeyGenerator
import javax.crypto.SecretKey
import javax.crypto.spec.GCMParameterSpec

/**
 * Android Keystore-backed [SecureTokenStore] (MI-150, MASVS-STORAGE-1).
 *
 * Uses a hardware/Keystore-managed AES-256-GCM key (`AndroidKeyStore`) with a fresh random 12-byte IV per
 * save; only base64-encoded ciphertext + IV are persisted in `MODE_PRIVATE` SharedPreferences (excluded from
 * backup via `android:allowBackup="false"` and `data_extraction_rules.xml`). Zero external dependencies.
 */
class AndroidKeystoreTokenStore(context: Context) : SecureTokenStore {

    private val prefs = context.applicationContext.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)

    override fun read(): AuthTokens? {
        val raw = prefs.getString(KEY_PAYLOAD, null) ?: return null
        return runCatching {
            val parts = raw.split(':')
            if (parts.size != 2) return null
            val iv = Base64.decode(parts[0], Base64.NO_WRAP)
            val cipherBytes = Base64.decode(parts[1], Base64.NO_WRAP)
            val cipher = Cipher.getInstance(TRANSFORMATION)
            cipher.init(Cipher.DECRYPT_MODE, getOrCreateKey(), GCMParameterSpec(GCM_TAG_BITS, iv))
            val plain = cipher.doFinal(cipherBytes).decodeToString()
            val sep = plain.indexOf('\n')
            if (sep <= 0) return null
            AuthTokens(plain.substring(0, sep), plain.substring(sep + 1))
        }.getOrNull()
    }

    override fun save(tokens: AuthTokens) {
        val cipher = Cipher.getInstance(TRANSFORMATION)
        cipher.init(Cipher.ENCRYPT_MODE, getOrCreateKey())
        val payload = "${tokens.accessToken}\n${tokens.refreshToken}".encodeToByteArray()
        val encrypted = cipher.doFinal(payload)
        val encoded = Base64.encodeToString(cipher.iv, Base64.NO_WRAP) + ":" +
            Base64.encodeToString(encrypted, Base64.NO_WRAP)
        prefs.edit().putString(KEY_PAYLOAD, encoded).apply()
    }

    override fun clear() {
        prefs.edit().remove(KEY_PAYLOAD).apply()
    }

    private fun getOrCreateKey(): SecretKey {
        val keyStore = KeyStore.getInstance(ANDROID_KEYSTORE).apply { load(null) }
        (keyStore.getKey(KEY_ALIAS, null) as? SecretKey)?.let { return it }
        val generator = KeyGenerator.getInstance(KeyProperties.KEY_ALGORITHM_AES, ANDROID_KEYSTORE)
        val spec = KeyGenParameterSpec.Builder(
            KEY_ALIAS,
            KeyProperties.PURPOSE_ENCRYPT or KeyProperties.PURPOSE_DECRYPT,
        )
            .setBlockModes(KeyProperties.BLOCK_MODE_GCM)
            .setEncryptionPaddings(KeyProperties.ENCRYPTION_PADDING_NONE)
            .setKeySize(256)
            .build()
        generator.init(spec)
        return generator.generateKey()
    }

    private companion object {
        const val ANDROID_KEYSTORE = "AndroidKeyStore"
        const val KEY_ALIAS = "microide_auth_tokens_aes_gcm"
        const val PREFS_NAME = "microide_secure_tokens"
        const val KEY_PAYLOAD = "tokens_v1"
        const val TRANSFORMATION = "AES/GCM/NoPadding"
        const val GCM_TAG_BITS = 128
    }
}
