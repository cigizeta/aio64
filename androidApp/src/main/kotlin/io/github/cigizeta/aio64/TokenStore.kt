package io.github.cigizeta.aio64

import android.security.keystore.KeyGenParameterSpec
import android.security.keystore.KeyProperties
import io.github.cigizeta.aio64.settings.SecretStore
import java.io.File
import java.security.KeyStore
import javax.crypto.Cipher
import javax.crypto.KeyGenerator
import javax.crypto.SecretKey
import javax.crypto.spec.GCMParameterSpec

/**
 * A token (the Lichess one, or GitHub's), encrypted in the app's private
 * [folder] with a key that never leaves the Android Keystore: a copy of the
 * file alone is useless. The file is the cipher's IV, then the encrypted
 * token. [name] is both the file's and the key's.
 */
class TokenStore(folder: File, private val name: String = "lichess-token") : SecretStore {
    private companion object {
        const val KEYSTORE = "AndroidKeyStore"
        const val TRANSFORMATION = "AES/GCM/NoPadding"
        const val IV_BYTES = 12
        const val TAG_BITS = 128
    }

    private val file = File(folder, "$name.bin")

    /** The token, or null: none stored, or one that cannot be decrypted
     * (the key is gone), which is as good as none. */
    override fun load(): String? = runCatching {
        if (!file.exists()) return null
        val key = KeyStore.getInstance(KEYSTORE).apply { load(null) }.getKey(name, null) as SecretKey
        val bytes = file.readBytes()
        val cipher = Cipher.getInstance(TRANSFORMATION)
        cipher.init(Cipher.DECRYPT_MODE, key, GCMParameterSpec(TAG_BITS, bytes, 0, IV_BYTES))
        cipher.doFinal(bytes, IV_BYTES, bytes.size - IV_BYTES).decodeToString()
    }.getOrNull()

    /** Replaces any stored token, with a new key each time, so a broken old
     * key cannot get in the way. Throws if the token cannot be stored. */
    override fun save(secret: String) {
        val generator = KeyGenerator.getInstance(KeyProperties.KEY_ALGORITHM_AES, KEYSTORE)
        generator.init(
            KeyGenParameterSpec.Builder(name,KeyProperties.PURPOSE_ENCRYPT or KeyProperties.PURPOSE_DECRYPT)
                .setBlockModes(KeyProperties.BLOCK_MODE_GCM)
                .setEncryptionPaddings(KeyProperties.ENCRYPTION_PADDING_NONE)
                .setKeySize(256)
                .build(),
        )
        val cipher = Cipher.getInstance(TRANSFORMATION)
        cipher.init(Cipher.ENCRYPT_MODE, generator.generateKey())
        file.writeBytes(cipher.iv + cipher.doFinal(secret.toByteArray()))
    }

    /** Deletes the token and its key. */
    override fun delete() {
        file.delete()
        runCatching { KeyStore.getInstance(KEYSTORE).apply { load(null) }.deleteEntry(name) }
    }
}
