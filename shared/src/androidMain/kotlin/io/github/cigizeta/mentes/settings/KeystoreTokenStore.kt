package io.github.cigizeta.mentes.settings

import android.content.Context
import android.security.keystore.KeyGenParameterSpec
import android.security.keystore.KeyProperties
import java.security.KeyStore
import java.util.Base64
import javax.crypto.Cipher
import javax.crypto.KeyGenerator
import javax.crypto.SecretKey
import javax.crypto.spec.GCMParameterSpec

private const val KEYSTORE = "AndroidKeyStore"
private const val ALIAS = "mentes-token"
private const val TRANSFORMATION = "AES/GCM/NoPadding"

/**
 * The token encrypted with an AES-GCM key that never leaves the Android
 * Keystore; only the ciphertext and IV sit in private preferences. Used
 * instead of androidx.security:security-crypto, which is deprecated.
 */
class KeystoreTokenStore(context: Context) : TokenStore {
    private val prefs = context.getSharedPreferences("mentes", Context.MODE_PRIVATE)

    override fun load(): String? {
        val data = prefs.getString("token", null) ?: return null
        val iv = prefs.getString("token_iv", null) ?: return null
        return try {
            val cipher = Cipher.getInstance(TRANSFORMATION)
            cipher.init(Cipher.DECRYPT_MODE, key(), GCMParameterSpec(128, Base64.getDecoder().decode(iv)))
            String(cipher.doFinal(Base64.getDecoder().decode(data)), Charsets.UTF_8)
        } catch (e: Exception) {
            // The key is gone (app data restored elsewhere, keystore reset):
            // the ciphertext is useless, so start over.
            clear()
            null
        }
    }

    override fun save(token: String) {
        val cipher = Cipher.getInstance(TRANSFORMATION)
        cipher.init(Cipher.ENCRYPT_MODE, key())
        val data = cipher.doFinal(token.toByteArray(Charsets.UTF_8))
        prefs.edit()
            .putString("token", Base64.getEncoder().encodeToString(data))
            .putString("token_iv", Base64.getEncoder().encodeToString(cipher.iv))
            .apply()
    }

    override fun clear() {
        prefs.edit().remove("token").remove("token_iv").apply()
    }

    private fun key(): SecretKey {
        val keyStore = KeyStore.getInstance(KEYSTORE).apply { load(null) }
        (keyStore.getKey(ALIAS, null) as SecretKey?)?.let { return it }
        val generator = KeyGenerator.getInstance(KeyProperties.KEY_ALGORITHM_AES, KEYSTORE)
        generator.init(
            KeyGenParameterSpec.Builder(ALIAS, KeyProperties.PURPOSE_ENCRYPT or KeyProperties.PURPOSE_DECRYPT)
                .setBlockModes(KeyProperties.BLOCK_MODE_GCM)
                .setEncryptionPaddings(KeyProperties.ENCRYPTION_PADDING_NONE)
                .build(),
        )
        return generator.generateKey()
    }
}
