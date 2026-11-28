package com.nyakang.nyaterm.core.auth

import android.content.Context
import com.nyakang.nyaterm.core.diagnostics.*
import org.json.JSONArray
import org.json.JSONObject

class AuthRepository(context: Context) : AuthMetadataSource, OtpCounterStore {
    private val preferences =
        context.applicationContext.getSharedPreferences(
            PREFERENCES_NAME,
            Context.MODE_PRIVATE,
        )

    /** A synchronous commit also waits for preceding apply() writes to this file. */
    internal fun flushImportedMetadata() {
        check(preferences.edit().commit()) { "Could not persist imported authentication metadata" }
    }

    fun loadAccounts(): List<SavedAccount> {
        val raw = preferences.getString(KEY_ACCOUNTS, null) ?: return emptyList()
        return runCatching {
                val array = JSONArray(raw)
                buildList {
                    for (index in 0 until array.length()) {
                        val item = array.getJSONObject(index)
                        add(
                            SavedAccount(
                                id = item.getString("id"),
                                name = item.getString("name"),
                                username = item.optString("username"),
                                passwordSecretId = item.optNullableString("passwordSecretId"),
                            )
                        )
                    }
                }
            }
            .onFailure { Diagnostics.record(DiagnosticEvent.LOAD_FAILED, error = it) }
            .getOrDefault(emptyList())
    }

    fun loadKeys(): List<SshKey> {
        val raw = preferences.getString(KEY_KEYS, null) ?: return emptyList()
        return runCatching {
                val array = JSONArray(raw)
                buildList {
                    for (index in 0 until array.length()) {
                        val item = array.getJSONObject(index)
                        add(
                            SshKey(
                                id = item.getString("id"),
                                name = item.getString("name"),
                                privateKeySecretId = item.getString("privateKeySecretId"),
                                passphraseSecretId = item.optNullableString("passphraseSecretId"),
                                certificateSecretId = item.optNullableString("certificateSecretId"),
                                publicKey = item.optNullableString("publicKey"),
                                fingerprintSha256 = item.optNullableString("fingerprintSha256"),
                            )
                        )
                    }
                }
            }
            .onFailure { Diagnostics.record(DiagnosticEvent.LOAD_FAILED, error = it) }
            .getOrDefault(emptyList())
    }

    fun loadOtpAccounts(): List<OtpAccount> {
        val raw = preferences.getString(KEY_OTP, null) ?: return emptyList()
        return runCatching {
                val array = JSONArray(raw)
                buildList {
                    for (index in 0 until array.length()) {
                        val item = array.getJSONObject(index)
                        add(
                            OtpAccount(
                                id = item.getString("id"),
                                type = enumValueOrDefault(item.optString("type"), OtpType.TOTP),
                                issuer = item.optString("issuer"),
                                username = item.optString("username"),
                                secretId = item.getString("secretId"),
                                algorithm =
                                    enumValueOrDefault(
                                        item.optString("algorithm"),
                                        OtpAlgorithm.SHA1,
                                    ),
                                digits = item.optInt("digits", 6).coerceIn(6, 8),
                                periodSeconds =
                                    item.optLong("periodSeconds", 30L).coerceAtLeast(1L),
                                counter = item.optLong("counter", 0L).coerceAtLeast(0L),
                            )
                        )
                    }
                }
            }
            .onFailure { Diagnostics.record(DiagnosticEvent.LOAD_FAILED, error = it) }
            .getOrDefault(emptyList())
    }

    override fun findAccount(id: String?): SavedAccount? = id?.let { accountId ->
        loadAccounts().firstOrNull { it.id == accountId }
    }

    override fun findKey(id: String?): SshKey? = id?.let { keyId ->
        loadKeys().firstOrNull { it.id == keyId }
    }

    override fun findOtp(id: String?): OtpAccount? = id?.let { otpId ->
        loadOtpAccounts().firstOrNull { it.id == otpId }
    }

    fun replaceAccounts(accounts: List<SavedAccount>) {
        val array = JSONArray()
        accounts.forEach { account ->
            array.put(
                JSONObject()
                    .put("id", account.id)
                    .put("name", account.name)
                    .put("username", account.username)
                    .putNullable("passwordSecretId", account.passwordSecretId)
            )
        }
        check(preferences.edit().putString(KEY_ACCOUNTS, array.toString()).commit()) {
            "Could not persist authentication metadata"
        }
    }

    fun replaceKeys(keys: List<SshKey>) {
        val array = JSONArray()
        keys.forEach { key ->
            array.put(
                JSONObject()
                    .put("id", key.id)
                    .put("name", key.name)
                    .put("privateKeySecretId", key.privateKeySecretId)
                    .putNullable("passphraseSecretId", key.passphraseSecretId)
                    .putNullable("certificateSecretId", key.certificateSecretId)
                    .putNullable("publicKey", key.publicKey)
                    .putNullable("fingerprintSha256", key.fingerprintSha256)
            )
        }
        check(preferences.edit().putString(KEY_KEYS, array.toString()).commit()) {
            "Could not persist authentication metadata"
        }
    }

    fun replaceOtpAccounts(entries: List<OtpAccount>) {
        val array = JSONArray()
        entries.forEach { entry ->
            array.put(
                JSONObject()
                    .put("id", entry.id)
                    .put("type", entry.type.name)
                    .put("issuer", entry.issuer)
                    .put("username", entry.username)
                    .put("secretId", entry.secretId)
                    .put("algorithm", entry.algorithm.name)
                    .put("digits", entry.digits)
                    .put("periodSeconds", entry.periodSeconds)
                    .put("counter", entry.counter)
            )
        }
        check(preferences.edit().putString(KEY_OTP, array.toString()).commit()) {
            "Could not persist authentication metadata"
        }
    }

    @Synchronized
    override fun advanceHotp(id: String, expectedCounter: Long) {
        val entries = loadOtpAccounts()
        val current = entries.firstOrNull { it.id == id } ?: return
        if (current.type != OtpType.HOTP || current.counter != expectedCounter) return
        replaceOtpAccounts(
            entries.map { entry ->
                if (entry.id == id) entry.copy(counter = expectedCounter + 1L) else entry
            }
        )
    }

    fun clear() {
        preferences.edit().clear().commit()
    }

    private fun JSONObject.optNullableString(key: String): String? =
        optString(key).trim().takeIf(String::isNotEmpty)

    private fun JSONObject.putNullable(key: String, value: String?): JSONObject = apply {
        if (value != null) put(key, value)
    }

    private inline fun <reified T : Enum<T>> enumValueOrDefault(value: String, default: T): T =
        enumValues<T>().firstOrNull { it.name == value } ?: default

    private companion object {
        const val PREFERENCES_NAME = "nya_auth_metadata"
        const val KEY_ACCOUNTS = "accounts"
        const val KEY_KEYS = "ssh_keys"
        const val KEY_OTP = "otp_accounts"
    }
}
