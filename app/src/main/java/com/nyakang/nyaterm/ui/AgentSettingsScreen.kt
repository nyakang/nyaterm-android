package com.nyakang.nyaterm.ui

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.CheckCircle
import androidx.compose.material.icons.outlined.ErrorOutline
import androidx.compose.material.icons.outlined.Key
import androidx.compose.material.icons.outlined.Settings
import androidx.compose.material.icons.outlined.Terminal
import androidx.compose.material.icons.outlined.WarningAmber
import androidx.compose.material3.Switch as MaterialSwitch
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.input.PasswordVisualTransformation
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.nyakang.nyaterm.R
import com.nyakang.nyaterm.core.agent.AgentModelProtocol
import com.nyakang.nyaterm.core.agent.AgentProtocolPreference
import top.yukonga.miuix.kmp.basic.Switch as MiuixSwitch

@Composable
internal fun AgentSettingsScreen(
    padding: PaddingValues,
    onBack: () -> Unit,
    agentViewModel: AgentViewModel,
) {
    val state by agentViewModel.state.collectAsStateWithLifecycle()
    val provider = state.provider
    var baseUrl by remember { mutableStateOf(provider.baseUrl) }
    var model by remember { mutableStateOf(provider.model) }
    var apiKey by remember { mutableStateOf("") }
    var clearApiKey by remember { mutableStateOf(false) }

    LaunchedEffect(provider.baseUrl, provider.model, provider.apiKeySecretId) {
        baseUrl = provider.baseUrl
        model = provider.model
        apiKey = ""
        clearApiKey = false
    }

    val normalizedBaseUrl = baseUrl.trim().trimEnd('/')
    val providerDirty =
        normalizedBaseUrl != provider.baseUrl ||
            model.trim() != provider.model ||
            apiKey.isNotBlank() ||
            clearApiKey
    val providerValid = normalizedBaseUrl.isNotBlank() && model.isNotBlank()

    fun savePreferences(
        protocolPreference: AgentProtocolPreference = provider.protocolPreference,
        autoExecuteReadOnly: Boolean = provider.autoExecuteReadOnly,
        maxAutoReadOnlySteps: Int = provider.maxAutoReadOnlySteps,
        terminalContextChars: Int = provider.terminalContextChars,
        historyMessageCount: Int = provider.historyMessageCount,
    ) {
        agentViewModel.saveAgentPreferences(
            protocolPreference = protocolPreference,
            autoExecuteReadOnly = autoExecuteReadOnly,
            maxAutoReadOnlySteps = maxAutoReadOnlySteps,
            terminalContextChars = terminalContextChars,
            historyMessageCount = historyMessageCount,
        )
    }

    val protocolItems = listOf(
        stringResource(R.string.agent_protocol_auto),
        stringResource(R.string.agent_protocol_native),
        stringResource(R.string.agent_protocol_legacy),
    )
    val autoStepValues = listOf(2, 4, 8, 12, 16)
    val terminalContextValues = listOf(4_000, 8_000, 16_000, 32_000)
    val historyValues = listOf(8, 16, 24, 32, 48)

    NyaTermPageFrame(
        padding = padding,
        header = {
            NyaTermPageHeader(
                title = stringResource(R.string.agent_settings_title),
                onBack = onBack,
            )
        },
    ) { contentPadding ->
        Column(
            modifier = Modifier
                .fillMaxSize()
                .verticalScroll(rememberScrollState())
                .imePadding()
                .padding(
                    start = 16.dp,
                    top = contentPadding.calculateTopPadding() + 12.dp,
                    end = 16.dp,
                    bottom = contentPadding.calculateBottomPadding() + 20.dp,
                ),
            verticalArrangement = Arrangement.spacedBy(14.dp),
        ) {
            AgentSettingsSectionTitle(R.string.agent_settings_provider)

            NyaTermCard(modifier = Modifier.fillMaxWidth()) {
                Column(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(16.dp),
                    verticalArrangement = Arrangement.spacedBy(12.dp),
                ) {
                    NyaTermText(
                        text = stringResource(R.string.agent_model_settings_summary),
                        role = NyaTermTextRole.BODY_SMALL,
                        tone = NyaTermTextTone.SECONDARY,
                    )
                    NyaTermTextField(
                        value = baseUrl,
                        onValueChange = { baseUrl = it },
                        label = stringResource(R.string.agent_base_url),
                        modifier = Modifier.fillMaxWidth(),
                    )
                    NyaTermTextField(
                        value = model,
                        onValueChange = { model = it },
                        label = stringResource(R.string.agent_model),
                        modifier = Modifier.fillMaxWidth(),
                    )
                    NyaTermTextField(
                        value = apiKey,
                        onValueChange = {
                            apiKey = it
                            if (it.isNotBlank()) clearApiKey = false
                        },
                        label = if (provider.hasApiKey && !clearApiKey) {
                            stringResource(R.string.agent_api_key_saved)
                        } else {
                            stringResource(R.string.agent_api_key)
                        },
                        modifier = Modifier.fillMaxWidth(),
                        visualTransformation = PasswordVisualTransformation(),
                    )
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(10.dp),
                    ) {
                        NyaTermSecondaryButton(
                            text = stringResource(R.string.agent_test_connection),
                            onClick = agentViewModel::testConnection,
                            modifier = Modifier.weight(1f),
                            enabled = !providerDirty &&
                                provider.model.isNotBlank() &&
                                !state.isBusy &&
                                !state.connectionTest.isTesting,
                        )
                        NyaTermPrimaryButton(
                            text = stringResource(R.string.save),
                            onClick = {
                                agentViewModel.saveProvider(
                                    baseUrl = baseUrl,
                                    model = model,
                                    apiKey = apiKey.takeIf(String::isNotBlank),
                                    clearApiKey = clearApiKey,
                                )
                            },
                            modifier = Modifier.weight(1f),
                            enabled = providerValid && providerDirty,
                        )
                    }

                    AgentConnectionTestResult(state.connectionTest)

                    NyaTermText(
                        text = stringResource(R.string.agent_api_key_security),
                        role = NyaTermTextRole.CAPTION,
                        tone = NyaTermTextTone.SECONDARY,
                    )
                    if (provider.hasApiKey && !clearApiKey) {
                        NyaTermTextButton(
                            text = stringResource(R.string.agent_remove_api_key),
                            onClick = {
                                clearApiKey = true
                                apiKey = ""
                            },
                        )
                    } else if (clearApiKey) {
                        NyaTermText(
                            text = stringResource(R.string.agent_api_key_remove_pending),
                            role = NyaTermTextRole.CAPTION,
                            tone = NyaTermTextTone.ERROR,
                        )
                    }
                }
            }

            AgentSettingsSectionTitle(R.string.agent_settings_behavior)

            NyaTermCard(modifier = Modifier.fillMaxWidth()) {
                AgentSwitchPreference(
                    title = stringResource(R.string.agent_auto_read_only),
                    summary = stringResource(R.string.agent_auto_read_only_summary),
                    checked = provider.autoExecuteReadOnly,
                    onCheckedChange = { savePreferences(autoExecuteReadOnly = it) },
                )
                NyaTermChoicePreference(
                    title = stringResource(R.string.agent_max_auto_steps),
                    summary = stringResource(R.string.agent_max_auto_steps_summary),
                    items = autoStepValues.map(Int::toString),
                    selectedIndex = autoStepValues.indexOf(provider.maxAutoReadOnlySteps)
                        .coerceAtLeast(0),
                    icon = Icons.Outlined.Settings,
                    dismissLabel = stringResource(R.string.close),
                    onSelectedIndexChange = { index ->
                        autoStepValues.getOrNull(index)?.let {
                            savePreferences(maxAutoReadOnlySteps = it)
                        }
                    },
                )
                NyaTermChoicePreference(
                    title = stringResource(R.string.agent_terminal_context),
                    summary = stringResource(R.string.agent_terminal_context_summary),
                    items = terminalContextValues.map {
                        stringResource(R.string.agent_context_kb, it / 1_000)
                    },
                    selectedIndex = terminalContextValues.indexOf(provider.terminalContextChars)
                        .coerceAtLeast(0),
                    icon = Icons.Outlined.Terminal,
                    dismissLabel = stringResource(R.string.close),
                    onSelectedIndexChange = { index ->
                        terminalContextValues.getOrNull(index)?.let {
                            savePreferences(terminalContextChars = it)
                        }
                    },
                )
                NyaTermChoicePreference(
                    title = stringResource(R.string.agent_history_context),
                    summary = stringResource(R.string.agent_history_context_summary),
                    items = historyValues.map {
                        stringResource(R.string.agent_context_messages, it)
                    },
                    selectedIndex = historyValues.indexOf(provider.historyMessageCount)
                        .coerceAtLeast(0),
                    icon = Icons.Outlined.Terminal,
                    dismissLabel = stringResource(R.string.close),
                    onSelectedIndexChange = { index ->
                        historyValues.getOrNull(index)?.let {
                            savePreferences(historyMessageCount = it)
                        }
                    },
                )
            }

            AgentSettingsSectionTitle(R.string.agent_settings_compatibility)

            NyaTermCard(modifier = Modifier.fillMaxWidth()) {
                NyaTermChoicePreference(
                    title = stringResource(R.string.agent_protocol),
                    summary = stringResource(R.string.agent_protocol_summary),
                    items = protocolItems,
                    selectedIndex = AgentProtocolPreference.entries
                        .indexOf(provider.protocolPreference)
                        .coerceAtLeast(0),
                    icon = Icons.Outlined.Settings,
                    dismissLabel = stringResource(R.string.close),
                    onSelectedIndexChange = { index ->
                        AgentProtocolPreference.entries.getOrNull(index)?.let {
                            savePreferences(protocolPreference = it)
                        }
                    },
                )
            }

            AgentSettingsSectionTitle(R.string.agent_settings_security)

            NyaTermCard(modifier = Modifier.fillMaxWidth()) {
                NyaTermListItem(
                    title = stringResource(R.string.agent_command_confirmation),
                    summary = stringResource(R.string.agent_command_confirmation_summary),
                    icon = Icons.Outlined.WarningAmber,
                )
                NyaTermListItem(
                    title = stringResource(R.string.agent_context_privacy),
                    summary = stringResource(R.string.agent_context_privacy_summary),
                    icon = Icons.Outlined.Key,
                )
            }
        }
    }
}

@Composable
private fun AgentSettingsSectionTitle(titleRes: Int) {
    NyaTermText(
        text = stringResource(titleRes),
        role = NyaTermTextRole.SECTION,
        tone = NyaTermTextTone.ACCENT,
    )
}

@Composable
private fun AgentSwitchPreference(
    title: String,
    summary: String,
    checked: Boolean,
    onCheckedChange: (Boolean) -> Unit,
) {
    NyaTermListItem(
        title = title,
        summary = summary,
        icon = Icons.Outlined.Terminal,
        onClick = { onCheckedChange(!checked) },
        trailingContent = {
            if (LocalUiStyle.current == UiStyle.MIUIX) {
                MiuixSwitch(
                    checked = checked,
                    onCheckedChange = onCheckedChange,
                )
            } else {
                MaterialSwitch(
                    checked = checked,
                    onCheckedChange = onCheckedChange,
                )
            }
        },
    )
}

@Composable
private fun AgentConnectionTestResult(result: AgentConnectionTestUiState) {
    when {
        result.isTesting -> NyaTermListItem(
            title = stringResource(R.string.agent_test_running),
            summary = stringResource(R.string.agent_test_running_summary),
            icon = Icons.Outlined.Settings,
        )

        result.errorMessage != null -> NyaTermListItem(
            title = stringResource(R.string.agent_test_failed),
            summary = result.errorMessage,
            icon = Icons.Outlined.ErrorOutline,
        )

        result.protocol != null -> {
            val protocol = when (result.protocol) {
                AgentModelProtocol.NATIVE_TOOL_CALLING ->
                    stringResource(R.string.agent_protocol_native)
                AgentModelProtocol.LEGACY_JSON ->
                    stringResource(R.string.agent_protocol_legacy)
            }
            NyaTermListItem(
                title = stringResource(R.string.agent_test_succeeded),
                summary = stringResource(R.string.agent_test_result_protocol, protocol),
                trailingText = result.latencyMs?.let {
                    stringResource(R.string.agent_test_latency, it)
                },
                icon = Icons.Outlined.CheckCircle,
            )
        }
    }
}
