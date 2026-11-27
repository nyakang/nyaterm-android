package com.nyakang.nyaterm.core.auth

import android.content.Context
import android.util.Base64
import java.security.SecureRandom
import java.util.UUID
import javax.crypto.Cipher
import javax.crypto.spec.GCMParameterSpec
import javax.crypto.spec.SecretKeySpec
import org.json.JSONObject

class SecretStore internal constructor(
    context: Context,
    preferencesName: String = PREFERENCES_NAME,
) : SecretReader {
    private val appContext = context.applicationContext
    private val preferences = appContext.getSharedPreferences(
        preferencesName,
        Context.MODE_PRIVATE,
    )
    private val masterKeyManager = AppMasterKeyManager(appContext)

    fun put(type: SecretType, value: ByteArray, id: String = UUID.randomUUID().toString()): String {
        require(id.isNotBlank()) { "Secret id must not be blank" }
        val nonce = ByteArray(IV_BYTES).also(SecureRandom()::nextBytes)
        val ciphertext = encrypt(id, type, nonce, value)
        val payload = JSONObject()
            .put("version", FORMAT_VERSION)
            .put("type", type.name)
            .put("nonce", Base64.encodeToString(nonce, Base64.NO_WRAP))
            .put("ciphertext", Base64.encodeToString(ciphertext, Base64.NO_WRAP))
            .toString()
        check(preferences.edit().putString(id, payload).commit()) { "Could not persist secret" }
        return id
    }

    override fun read(id: String, expectedType: SecretType?): ByteArray? {
        val raw = preferences.getString(id, null) ?: return null
        return runCatching {
            val payload = JSONObject(raw)
            require(payload.getInt("version") == FORMAT_VERSION)
            val type = SecretType.valueOf(payload.getString("type"))
            require(expectedType == null || type == expectedType)
            val nonce = Base64.decode(payload.getString("nonce"), Base64.NO_WRAP)
            val ciphertext = Base64.decode(payload.getString("ciphertext"), Base64.NO_WRAP)
            decrypt(id, type, nonce, ciphertext)
        }.getOrNull()
    }

    fun delete(id: String) {
        preferences.edit().remove(id).commit()
    }

    fun clear() {
        preferences.edit().clear().commit()
    }

    private fun encrypt(
        id: String,
        type: SecretType,
        nonce: ByteArray,
        plaintext: ByteArray,
    ): ByteArray {
        val cipher = Cipher.getInstance(TRANSFORMATION)
        cipher.init(
            Cipher.ENCRYPT_MODE,
            SecretKeySpec(masterKeyManager.getOrCreateMasterKey(), "AES"),
            GCMParameterSpec(TAG_BITS, nonce),
        )
        cipher.updateAAD(aad(id, type))
        return cipher.doFinal(plaintext)
    }

    private fun decrypt(
        id: String,
        type: SecretType,
        nonce: ByteArray,
        ciphertext: ByteArray,
    ): ByteArray {
        require(nonce.size == IV_BYTES)
        val cipher = Cipher.getInstance(TRANSFORMATION)
        cipher.init(
            Cipher.DECRYPT_MODE,
            SecretKeySpec(masterKeyManager.getOrCreateMasterKey(), "AES"),
            GCMParameterSpec(TAG_BITS, nonce),
        )
        cipher.updateAAD(aad(id, type))
        return cipher.doFinal(ciphertext)
    }

    private fun aad(id: String, type: SecretType): ByteArray =
        "$FORMAT_VERSION|${type.name}|$id".toByteArray(Charsets.UTF_8)

    private companion object {
        const val PREFERENCES_NAME = "nya_auth_secrets"
        const val FORMAT_VERSION = 1
        const val TRANSFORMATION = "AES/GCM/NoPadding"
        const val IV_BYTES = 12
        const val TAG_BITS = 128
    }
}
