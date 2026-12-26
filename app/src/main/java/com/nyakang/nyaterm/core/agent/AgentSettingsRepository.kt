package com.nyakang.nyaterm.core.agent

import android.content.Context
import com.nyakang.nyaterm.core.auth.SecretStore
import com.nyakang.nyaterm.core.auth.SecretType

class AgentSettingsRepository(context: Context) {
    private val appContext = context.applicationContext
    private val preferences =
        appContext.getSharedPreferences(
            PREFERENCES_NAME,
            Context.MODE_PRIVATE,
        )
    private val secretStore =
        SecretStore(
            context = appContext,
            preferencesName = AGENT_SECRET_PREFERENCES_NAME,
        )

    fun load(): AgentProviderSettings =
        AgentProviderSettings(
            baseUrl =
                preferences.getString(KEY_BASE_URL, null)?.trim()?.takeIf(String::isNotEmpty)
                    ?: AgentProviderSettings.DEFAULT_BASE_URL,
            model = preferences.getString(KEY_MODEL, null).orEmpty().trim(),
            apiKeySecretId =
                preferences
                    .getString(KEY_API_KEY_SECRET_ID, null)
                    ?.trim()
                    ?.takeIf(String::isNotEmpty),
            allowInsecureHttp = preferences.getBoolean(KEY_ALLOW_INSECURE_HTTP, false),
            protocolPreference =
                preferences.getString(KEY_PROTOCOL_PREFERENCE, null)?.let { stored ->
                    runCatching { AgentProtocolPreference.valueOf(stored) }.getOrNull()
                } ?: AgentProtocolPreference.AUTO,
            commandExecutionPolicy =
                preferences.getString(KEY_COMMAND_EXECUTION_POLICY, null)?.let { stored ->
                    runCatching { AgentCommandExecutionPolicy.valueOf(stored) }.getOrNull()
                }
                    ?: if (preferences.contains(KEY_AUTO_EXECUTE_READ_ONLY)) {
                        if (preferences.getBoolean(KEY_AUTO_EXECUTE_READ_ONLY, true)) {
                            AgentCommandExecutionPolicy.BALANCED
                        } else {
                            AgentCommandExecutionPolicy.STRICT
                        }
                    } else {
                        AgentCommandExecutionPolicy.BALANCED
                    },
            maxAutoReadOnlySteps =
                preferences
                    .getInt(
                        KEY_MAX_AUTO_READ_ONLY_STEPS,
                        AgentProviderSettings.DEFAULT_MAX_AUTO_READ_ONLY_STEPS,
                    )
                    .coerceIn(MIN_AUTO_READ_ONLY_STEPS, MAX_AUTO_READ_ONLY_STEPS),
            terminalContextChars =
                preferences
                    .getInt(
                        KEY_TERMINAL_CONTEXT_CHARS,
                        AgentProviderSettings.DEFAULT_TERMINAL_CONTEXT_CHARS,
                    )
                    .coerceIn(MIN_TERMINAL_CONTEXT_CHARS, MAX_TERMINAL_CONTEXT_CHARS),
            historyMessageCount =
                preferences
                    .getInt(
                        KEY_HISTORY_MESSAGE_COUNT,
                        AgentProviderSettings.DEFAULT_HISTORY_MESSAGE_COUNT,
                    )
                    .coerceIn(MIN_HISTORY_MESSAGE_COUNT, MAX_HISTORY_MESSAGE_COUNT),
        )

    fun save(
        baseUrl: String,
        model: String,
        newApiKey: String?,
        clearApiKey: Boolean = false,
        allowInsecureHttp: Boolean = false,
    ): AgentProviderSettings {
        return synchronized(settingsLock) {
            val current = load()
            var saved = current
            com.nyakang.nyaterm.core.auth.replaceSecret(
                previous = current.apiKeySecretId,
                create = {
                    val key = newApiKey?.trim()?.takeIf(String::isNotEmpty)
                    when {
                        key != null -> {
                            val bytes = key.toByteArray(Charsets.UTF_8)
                            try {
                                secretStore.put(SecretType.AGENT_API_KEY, bytes)
                            } finally {
                                bytes.fill(0)
                            }
                        }
                        clearApiKey -> null
                        else -> current.apiKeySecretId
                    }
                },
                commitReference = { id ->
                    saved =
                        current.copy(
                            baseUrl = baseUrl.trim().trimEnd('/'),
                            model = model.trim(),
                            apiKeySecretId = id,
                            allowInsecureHttp = allowInsecureHttp,
                        )
                    check(
                        preferences
                            .edit()
                            .putString(KEY_BASE_URL, saved.baseUrl)
                            .putString(KEY_MODEL, saved.model)
                            .putString(KEY_API_KEY_SECRET_ID, id)
                            .putBoolean(KEY_ALLOW_INSECURE_HTTP, saved.allowInsecureHttp)
                            .commit()
                    ) {
                        "Could not persist Agent settings"
                    }
                },
                delete = secretStore::delete,
            )
            saved
        }
    }

    fun saveAgentPreferences(
        protocolPreference: AgentProtocolPreference,
        commandExecutionPolicy: AgentCommandExecutionPolicy,
        maxAutoReadOnlySteps: Int,
        terminalContextChars: Int,
        historyMessageCount: Int,
    ): AgentProviderSettings {
        val current = load()
        val normalized =
            current.copy(
                protocolPreference = protocolPreference,
                commandExecutionPolicy = commandExecutionPolicy,
                maxAutoReadOnlySteps =
                    maxAutoReadOnlySteps.coerceIn(
                        MIN_AUTO_READ_ONLY_STEPS,
                        MAX_AUTO_READ_ONLY_STEPS,
                    ),
                terminalContextChars =
                    terminalContextChars.coerceIn(
                        MIN_TERMINAL_CONTEXT_CHARS,
                        MAX_TERMINAL_CONTEXT_CHARS,
                    ),
                historyMessageCount =
                    historyMessageCount.coerceIn(
                        MIN_HISTORY_MESSAGE_COUNT,
                        MAX_HISTORY_MESSAGE_COUNT,
                    ),
            )
        preferences
            .edit()
            .putString(KEY_PROTOCOL_PREFERENCE, normalized.protocolPreference.name)
            .putString(KEY_COMMAND_EXECUTION_POLICY, normalized.commandExecutionPolicy.name)
            .remove(KEY_AUTO_EXECUTE_READ_ONLY)
            .putInt(KEY_MAX_AUTO_READ_ONLY_STEPS, normalized.maxAutoReadOnlySteps)
            .putInt(KEY_TERMINAL_CONTEXT_CHARS, normalized.terminalContextChars)
            .putInt(KEY_HISTORY_MESSAGE_COUNT, normalized.historyMessageCount)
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
        val settingsLock = Any()
        const val PREFERENCES_NAME = "nya_agent_settings"
        const val AGENT_SECRET_PREFERENCES_NAME = "nya_agent_secrets"
        const val KEY_BASE_URL = "base_url"
        const val KEY_MODEL = "model"
        const val KEY_API_KEY_SECRET_ID = "api_key_secret_id"
        const val KEY_ALLOW_INSECURE_HTTP = "allow_insecure_http"
        const val KEY_PROTOCOL_PREFERENCE = "protocol_preference"
        const val KEY_COMMAND_EXECUTION_POLICY = "command_execution_policy"
        const val KEY_AUTO_EXECUTE_READ_ONLY = "auto_execute_read_only"
        const val KEY_MAX_AUTO_READ_ONLY_STEPS = "max_auto_read_only_steps"
        const val KEY_TERMINAL_CONTEXT_CHARS = "terminal_context_chars"
        const val KEY_HISTORY_MESSAGE_COUNT = "history_message_count"

        const val MIN_AUTO_READ_ONLY_STEPS = 1
        const val MAX_AUTO_READ_ONLY_STEPS = 16
        const val MIN_TERMINAL_CONTEXT_CHARS = 4_000
        const val MAX_TERMINAL_CONTEXT_CHARS = 32_000
        const val MIN_HISTORY_MESSAGE_COUNT = 8
        const val MAX_HISTORY_MESSAGE_COUNT = 48
    }
}
