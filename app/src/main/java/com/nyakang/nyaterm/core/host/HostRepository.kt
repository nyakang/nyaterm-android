package com.nyakang.nyaterm.core.host

import com.nyakang.nyaterm.core.diagnostics.*

import android.content.Context
import com.nyakang.nyaterm.core.auth.PasswordSource
import com.nyakang.nyaterm.core.auth.SshAuthConfig
import com.nyakang.nyaterm.core.auth.SshAuthMode
import java.util.UUID
import org.json.JSONArray
import org.json.JSONObject

data class HostRepositorySnapshot(
    val hosts: List<HostProfile>,
    val categories: List<String>,
)

class HostRepository(context: Context) {
    private val preferences = context.getSharedPreferences(PREFERENCES_NAME, Context.MODE_PRIVATE)

    fun load(): List<HostProfile> {
        val raw = preferences.getString(KEY_HOSTS, null) ?: return emptyList()
        return runCatching {
                val array = JSONArray(raw)
                buildList {
                    for (index in 0 until array.length()) {
                        val item = array.getJSONObject(index)
                        val icon = item.optString("icon").trim().takeIf(String::isNotEmpty)
                        add(
                            HostProfile(
                                id = item.getString("id"),
                                name = item.getString("name"),
                                hostname = item.getString("hostname"),
                                port = item.optInt("port", 22),
                                username = item.optString("username"),
                                protocol =
                                    HostProtocol.valueOf(
                                        item.optString("protocol", HostProtocol.SSH.name)
                                    ),
                                category =
                                    item.optString("category").trim().takeIf(String::isNotEmpty),
                                icon = icon,
                                iconAutoDetect = item.optBoolean("icon_auto_detect", icon == null),
                                jumpHostId = item.optNullableString("jump_host_id"),
                                startup = item.optNullableString("startup")?.let {
                                    kotlinx.serialization.json.Json.decodeFromString(StartupScript.serializer(), it)
                                } ?: StartupScript(),
                                portForwards = item.optNullableString("port_forwards")?.let {
                                    kotlinx.serialization.json.Json.decodeFromString(
                                        kotlinx.serialization.builtins.ListSerializer(PortForwardProfile.serializer()),
                                        it,
                                    )
                                } ?: emptyList(),
                                tmuxSession = item.optNullableString("tmux_session"),
                                auth =
                                    item.optJSONObject("auth")?.toAuthConfig() ?: SshAuthConfig(),
                            )
                        )
                    }
                }
            }
            .onFailure { Diagnostics.record(DiagnosticEvent.LOAD_FAILED, error = it) }
            .getOrDefault(emptyList())
    }

    fun save(hosts: List<HostProfile>) {
        check(preferences.edit().putString(KEY_HOSTS, serializeHosts(hosts)).commit()) {
            "Could not persist hosts"
        }
    }

    /** Import runs on the IO dispatcher and must be durable before reporting success. */
    fun saveImportedSnapshot(hosts: List<HostProfile>, categories: List<String>) {
        check(
            preferences
                .edit()
                .putString(KEY_HOSTS, serializeHosts(hosts))
                .putString(KEY_CATEGORIES, serializeCategories(categories))
                .commit()
        ) {
            "Could not persist imported hosts"
        }
    }

    private fun serializeHosts(hosts: List<HostProfile>): String {
        val array = JSONArray()
        hosts.forEach { host ->
            array.put(
                JSONObject()
                    .put("id", host.id)
                    .put("name", host.name)
                    .put("hostname", host.hostname)
                    .put("port", host.port)
                    .put("username", host.username)
                    .put("protocol", host.protocol.name)
                    .put("jump_host_id", host.jumpHostId)
                    .put("startup", kotlinx.serialization.json.Json.encodeToString(StartupScript.serializer(), host.startup))
                    .put(
                        "port_forwards",
                        kotlinx.serialization.json.Json.encodeToString(
                            kotlinx.serialization.builtins.ListSerializer(PortForwardProfile.serializer()),
                            host.portForwards,
                        ),
                    )
                    .put("tmux_session", host.tmuxSession)
                    .also { item ->
                        host.category?.takeIf(String::isNotBlank)?.let {
                            item.put("category", it)
                        }
                        host.icon?.takeIf(String::isNotBlank)?.let {
                            item.put("icon", it)
                        }
                        item.put("icon_auto_detect", host.iconAutoDetect)
                        item.put("auth", host.auth.toJson())
                    }
            )
        }
        return array.toString()
    }

    fun loadSnapshot(): HostRepositorySnapshot {
        val hosts = load()
        return HostRepositorySnapshot(hosts = hosts, categories = loadCategories(hosts))
    }

    fun loadCategories(hostsFallback: List<HostProfile> = emptyList()): List<String> {
        val raw = preferences.getString(KEY_CATEGORIES, null)
        if (raw == null) {
            return hostsFallback.mapNotNull(HostProfile::category).distinct()
        }
        return runCatching {
                val array = JSONArray(raw)
                buildList {
                    for (index in 0 until array.length()) {
                        array.optString(index).trim().takeIf(String::isNotEmpty)?.let(::add)
                    }
                }
                    .distinct()
            }
            .onFailure { Diagnostics.record(DiagnosticEvent.LOAD_FAILED, error = it) }
            .getOrDefault(emptyList())
    }

    fun saveCategories(categories: List<String>) {
        check(
            preferences.edit().putString(KEY_CATEGORIES, serializeCategories(categories)).commit()
        ) {
            "Could not persist categories"
        }
    }

    private fun serializeCategories(categories: List<String>): String {
        val array = JSONArray()
        categories.map(String::trim).filter(String::isNotEmpty).distinct().forEach(array::put)
        return array.toString()
    }

    fun newId(): String = UUID.randomUUID().toString()

    private fun JSONObject.toAuthConfig(): SshAuthConfig =
        SshAuthConfig(
            mode =
                enumValueOrDefault(
                    optString("mode"),
                    SshAuthMode.PASSWORD,
                ),
            accountId = optNullableString("accountId"),
            passwordSource =
                enumValueOrDefault(
                    optString("passwordSource"),
                    PasswordSource.PROMPT,
                ),
            connectionPasswordSecretId = optNullableString("connectionPasswordSecretId"),
            keyId = optNullableString("keyId"),
            otpId = optNullableString("otpId"),
            autoFillOtp = optBoolean("autoFillOtp", false),
            allowRuntimePrompt = optBoolean("allowRuntimePrompt", true),
            useAccountUsername = optBoolean("useAccountUsername", true),
        )

    private fun SshAuthConfig.toJson(): JSONObject =
        JSONObject()
            .put("mode", mode.name)
            .put("passwordSource", passwordSource.name)
            .put("autoFillOtp", autoFillOtp)
            .put("allowRuntimePrompt", allowRuntimePrompt)
            .put("useAccountUsername", useAccountUsername)
            .also { item ->
                accountId?.let { item.put("accountId", it) }
                connectionPasswordSecretId?.let { item.put("connectionPasswordSecretId", it) }
                keyId?.let { item.put("keyId", it) }
                otpId?.let { item.put("otpId", it) }
            }

    private fun JSONObject.optNullableString(key: String): String? =
        optString(key).trim().takeIf(String::isNotEmpty)

    private inline fun <reified T : Enum<T>> enumValueOrDefault(value: String, default: T): T =
        enumValues<T>().firstOrNull { it.name == value } ?: default

    private companion object {
        const val PREFERENCES_NAME = "nya_hosts"
        const val KEY_HOSTS = "hosts"
        const val KEY_CATEGORIES = "categories"
    }
}
