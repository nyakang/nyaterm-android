package com.nyakang.nyaterm.core.agent

import android.content.Context
import com.nyakang.nyaterm.core.auth.SecretStore
import com.nyakang.nyaterm.core.auth.SecretType

class AgentSettingsRepository(context: Context) {
    private val appContext = context.applicationContext
    private val preferences = appContext.getSharedPreferences(
        PREFERENCES_NAME,
        Context.MODE_PRIVATE,
    )
    private val secretStore = SecretStore(
        context = appContext,
        preferencesName = AGENT_SECRET_PREFERENCES_NAME,
    )

    fun load(): AgentProviderSettings = AgentProviderSettings(
        baseUrl = preferences.getString(KEY_BASE_URL, null)
            ?.trim()
            ?.takeIf(String::isNotEmpty)
            ?: AgentProviderSettings.DEFAULT_BASE_URL,
        model = preferences.getString(KEY_MODEL, null).orEmpty().trim(),
        apiKeySecretId = preferences.getString(KEY_API_KEY_SECRET_ID, null)
            ?.trim()
            ?.takeIf(String::isNotEmpty),
    )

    fun save(
        baseUrl: String,
        model: String,
        newApiKey: String?,
        clearApiKey: Boolean = false,
    ): AgentProviderSettings {
        val current = load()
        var secretId = current.apiKeySecretId

        if (clearApiKey) {
            secretId?.let(secretStore::delete)
            secretId = null
        }

        newApiKey
            ?.trim()
            ?.takeIf(String::isNotEmpty)
            ?.let { apiKey ->
                secretId?.let(secretStore::delete)
                secretId = secretStore.put(
                    type = SecretType.AGENT_API_KEY,
                    value = apiKey.toByteArray(Charsets.UTF_8),
                )
            }

        val normalized = AgentProviderSettings(
            baseUrl = baseUrl.trim().trimEnd('/'),
            model = model.trim(),
            apiKeySecretId = secretId,
        )
        preferences.edit()
            .putString(KEY_BASE_URL, normalized.baseUrl)
            .putString(KEY_MODEL, normalized.model)
            .putString(KEY_API_KEY_SECRET_ID, normalized.apiKeySecretId)
            .apply()
        return normalized
    }

    fun readApiKey(settings: AgentProviderSettings): String? {
        val secretId = settings.apiKeySecretId ?: return null
        val bytes = secretStore.read(secretId, SecretType.AGENT_API_KEY) ?: return null
        return try {
            bytes.toString(Charsets.UTF_8)
        } finally {
            bytes.fill(0)
        }
    }

    private companion object {
        const val PREFERENCES_NAME = "nya_agent_settings"
        const val AGENT_SECRET_PREFERENCES_NAME = "nya_agent_secrets"
        const val KEY_BASE_URL = "base_url"
        const val KEY_MODEL = "model"
        const val KEY_API_KEY_SECRET_ID = "api_key_secret_id"
    }
}
