package com.nyakang.nyaterm.core.auth

import android.content.Context
import android.security.keystore.KeyGenParameterSpec
import android.security.keystore.KeyProperties
import android.util.Base64
import java.security.KeyStore
import java.security.SecureRandom
import javax.crypto.Cipher
import javax.crypto.KeyGenerator
import javax.crypto.SecretKey
import javax.crypto.spec.GCMParameterSpec

internal class AppMasterKeyManager(context: Context) {
    private val preferences = context.applicationContext.getSharedPreferences(
        PREFERENCES_NAME,
        Context.MODE_PRIVATE,
    )

    fun getOrCreateMasterKey(): ByteArray {
        synchronized(masterKeyLock) {
        val encoded = preferences.getString(KEY_WRAPPED_MASTER_KEY, null)
        if (encoded != null) {
            return unwrap(Base64.decode(encoded, Base64.NO_WRAP))
        }

        val masterKey = ByteArray(MASTER_KEY_BYTES).also(SecureRandom()::nextBytes)
        val wrapped = wrap(masterKey)
        check(preferences.edit()
            .putString(KEY_WRAPPED_MASTER_KEY, Base64.encodeToString(wrapped, Base64.NO_WRAP))
            .commit()) { "Could not persist master key" }
        return masterKey
        }
    }

    private fun wrap(masterKey: ByteArray): ByteArray {
        val cipher = Cipher.getInstance(TRANSFORMATION)
        cipher.init(Cipher.ENCRYPT_MODE, getOrCreateWrappingKey())
        val ciphertext = cipher.doFinal(masterKey)
        return cipher.iv + ciphertext
    }

    private fun unwrap(payload: ByteArray): ByteArray {
        require(payload.size > IV_BYTES + TAG_BYTES) { "Wrapped master key is malformed" }
        val cipher = Cipher.getInstance(TRANSFORMATION)
        cipher.init(
            Cipher.DECRYPT_MODE,
            getOrCreateWrappingKey(),
            GCMParameterSpec(TAG_BITS, payload, 0, IV_BYTES),
        )
        return cipher.doFinal(payload, IV_BYTES, payload.size - IV_BYTES).also {
            require(it.size == MASTER_KEY_BYTES) { "Unexpected master key size" }
        }
    }

    private fun getOrCreateWrappingKey(): SecretKey {
        val keyStore = KeyStore.getInstance(ANDROID_KEYSTORE).apply { load(null) }
        (keyStore.getKey(KEYSTORE_ALIAS, null) as? SecretKey)?.let { return it }

        val generator = KeyGenerator.getInstance(
            KeyProperties.KEY_ALGORITHM_AES,
            ANDROID_KEYSTORE,
        )
        generator.init(
            KeyGenParameterSpec.Builder(
                KEYSTORE_ALIAS,
                KeyProperties.PURPOSE_ENCRYPT or KeyProperties.PURPOSE_DECRYPT,
            )
                .setBlockModes(KeyProperties.BLOCK_MODE_GCM)
                .setEncryptionPaddings(KeyProperties.ENCRYPTION_PADDING_NONE)
                .setRandomizedEncryptionRequired(true)
                .build()
        )
        return generator.generateKey()
    }

    private companion object {
        val masterKeyLock = Any()
        const val PREFERENCES_NAME = "nya_auth_crypto"
        const val KEY_WRAPPED_MASTER_KEY = "wrapped_master_key"
        const val KEYSTORE_ALIAS = "nyaterm_auth_wrap_v1"
        const val ANDROID_KEYSTORE = "AndroidKeyStore"
        const val TRANSFORMATION = "AES/GCM/NoPadding"
        const val MASTER_KEY_BYTES = 32
        const val IV_BYTES = 12
        const val TAG_BYTES = 16
        const val TAG_BITS = 128
    }
}
