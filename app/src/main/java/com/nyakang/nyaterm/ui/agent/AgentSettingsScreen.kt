package com.nyakang.nyaterm.ui.agent

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.History
import androidx.compose.material.icons.rounded.Key
import androidx.compose.material.icons.rounded.Security
import androidx.compose.material.icons.rounded.Terminal
import androidx.compose.material.icons.rounded.Tune
import androidx.compose.material.icons.outlined.CheckCircle
import androidx.compose.material.icons.outlined.ErrorOutline
import androidx.compose.material.icons.outlined.Settings
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.input.PasswordVisualTransformation
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.nyakang.nyaterm.R
import com.nyakang.nyaterm.core.agent.AgentCommandExecutionPolicy
import com.nyakang.nyaterm.core.agent.AgentModelProtocol
import com.nyakang.nyaterm.core.agent.AgentProtocolPreference
import com.nyakang.nyaterm.ui.components.NyaTermCard
import com.nyakang.nyaterm.ui.components.NyaTermChoicePreference
import com.nyakang.nyaterm.ui.components.NyaTermHorizontalDivider
import com.nyakang.nyaterm.ui.components.NyaTermIcon
import com.nyakang.nyaterm.ui.components.NyaTermListItem
import com.nyakang.nyaterm.ui.components.NyaTermPageHeader
import com.nyakang.nyaterm.ui.components.NyaTermPrimaryButton
import com.nyakang.nyaterm.ui.components.NyaTermSecondaryButton
import com.nyakang.nyaterm.ui.components.NyaTermSettingsPageFrame
import com.nyakang.nyaterm.ui.components.NyaTermSwitchPreference
import com.nyakang.nyaterm.ui.components.NyaTermText
import com.nyakang.nyaterm.ui.components.NyaTermTextButton
import com.nyakang.nyaterm.ui.components.NyaTermTextField
import com.nyakang.nyaterm.ui.components.NyaTermTextRole
import com.nyakang.nyaterm.ui.components.NyaTermTextTone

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
    var editingApiKey by remember { mutableStateOf(!provider.hasApiKey) }
    var allowInsecureHttp by remember { mutableStateOf(provider.allowInsecureHttp) }

    LaunchedEffect(provider.baseUrl, provider.model, provider.apiKeySecretId, provider.allowInsecureHttp) {
        baseUrl = provider.baseUrl
        model = provider.model
        apiKey = ""
        clearApiKey = false
        editingApiKey = !provider.hasApiKey
        allowInsecureHttp = provider.allowInsecureHttp
    }

    val normalizedBaseUrl = baseUrl.trim().trimEnd('/')
    val providerDirty =
        normalizedBaseUrl != provider.baseUrl ||
            model.trim() != provider.model ||
            apiKey.isNotBlank() ||
            clearApiKey ||
            allowInsecureHttp != provider.allowInsecureHttp
    val providerValid = normalizedBaseUrl.isNotBlank() && model.trim().isNotBlank()
    val providerInteractionEnabled = !state.isBusy && !state.connectionTest.isTesting

    fun savePreferences(
        protocolPreference: AgentProtocolPreference = provider.protocolPreference,
        commandExecutionPolicy: AgentCommandExecutionPolicy = provider.commandExecutionPolicy,
        maxAutoReadOnlySteps: Int = provider.maxAutoReadOnlySteps,
        terminalContextChars: Int = provider.terminalContextChars,
        historyMessageCount: Int = provider.historyMessageCount,
    ) {
        agentViewModel.saveAgentPreferences(
            protocolPreference = protocolPreference,
            commandExecutionPolicy = commandExecutionPolicy,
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
    val commandPolicyItems = listOf(
        stringResource(R.string.agent_command_policy_strict),
        stringResource(R.string.agent_command_policy_balanced),
        stringResource(R.string.agent_command_policy_permissive),
    )
    val commandPolicySummary = when (provider.commandExecutionPolicy) {
        AgentCommandExecutionPolicy.STRICT ->
            stringResource(R.string.agent_command_policy_strict_summary)
        AgentCommandExecutionPolicy.BALANCED ->
            stringResource(R.string.agent_command_policy_balanced_summary)
        AgentCommandExecutionPolicy.PERMISSIVE ->
            stringResource(R.string.agent_command_policy_permissive_summary)
    }
    val autoStepValues = listOf(2, 4, 8, 12, 16)
    val terminalContextValues = listOf(4_000, 8_000, 16_000, 32_000)
    val historyValues = listOf(8, 16, 24, 32, 48)
    val autoStepItems = autoStepValues.map { stringResource(R.string.agent_context_steps, it) }
    val terminalContextItems = terminalContextValues.map {
        stringResource(R.string.agent_context_kchars, it / 1_000)
    }
    val historyItems = historyValues.map {
        stringResource(R.string.agent_context_messages, it)
    }

    NyaTermSettingsPageFrame(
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
            verticalArrangement = Arrangement.spacedBy(12.dp),
        ) {
            AgentSettingsGroup {
                NyaTermCard(modifier = Modifier.fillMaxWidth()) {
                    Column(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(horizontal = 14.dp, vertical = 14.dp),
                        verticalArrangement = Arrangement.spacedBy(10.dp),
                    ) {
                        NyaTermTextField(
                            value = baseUrl,
                            onValueChange = {
                                baseUrl = it
                                agentViewModel.clearConnectionTest()
                            },
                            label = stringResource(R.string.agent_base_url),
                            modifier = Modifier.fillMaxWidth(),
                            enabled = providerInteractionEnabled,
                        )
                        NyaTermTextField(
                            value = model,
                            onValueChange = {
                                model = it
                                agentViewModel.clearConnectionTest()
                            },
                            label = stringResource(R.string.agent_model),
                            modifier = Modifier.fillMaxWidth(),
                            enabled = providerInteractionEnabled,
                        )
                    }

                    if (provider.hasApiKey) {
                        NyaTermHorizontalDivider(modifier = Modifier.padding(horizontal = 14.dp))

                        NyaTermListItem(
                            title = stringResource(R.string.agent_api_key_title),
                            summary = if (clearApiKey) stringResource(R.string.agent_api_key_remove_pending) else null,
                            trailingText = when {
                                clearApiKey -> stringResource(R.string.agent_api_key_status_remove_pending) + " ›"
                                provider.hasApiKey -> stringResource(R.string.agent_api_key_status_saved) + " ›"
                                else -> stringResource(R.string.agent_api_key_status_not_configured) + " ›"
                            },
                            icon = Icons.Rounded.Key,
                            enabled = providerInteractionEnabled,
                            onClick = {
                                if (clearApiKey) {
                                    clearApiKey = false
                                    editingApiKey = false
                                } else {
                                    editingApiKey = !editingApiKey
                                }
                                agentViewModel.clearConnectionTest()
                            },
                        )
                    }

                    if (editingApiKey || clearApiKey) {
                        Column(
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(start = 14.dp, end = 14.dp, bottom = 10.dp),
                            verticalArrangement = Arrangement.spacedBy(6.dp),
                        ) {
                            if (clearApiKey) {
                                NyaTermTextButton(
                                    text = stringResource(R.string.agent_cancel_api_key_removal),
                                    onClick = {
                                        clearApiKey = false
                                        editingApiKey = false
                                        agentViewModel.clearConnectionTest()
                                    },
                                    enabled = providerInteractionEnabled,
                                )
                            } else {
                                NyaTermTextField(
                                    value = apiKey,
                                    onValueChange = {
                                        apiKey = it
                                        agentViewModel.clearConnectionTest()
                                    },
                                    label = if (provider.hasApiKey) {
                                        stringResource(R.string.agent_api_key_replacement)
                                    } else {
                                        stringResource(R.string.agent_api_key)
                                    },
                                    modifier = Modifier.fillMaxWidth(),
                                    visualTransformation = PasswordVisualTransformation(),
                                    enabled = providerInteractionEnabled,
                                )
                                if (provider.hasApiKey) {
                                    Row(
                                        modifier = Modifier.fillMaxWidth(),
                                        horizontalArrangement = Arrangement.spacedBy(4.dp),
                                    ) {
                                        NyaTermTextButton(
                                            text = stringResource(R.string.agent_cancel_api_key_replacement),
                                            onClick = {
                                                apiKey = ""
                                                editingApiKey = false
                                                agentViewModel.clearConnectionTest()
                                            },
                                            enabled = providerInteractionEnabled,
                                        )
                                        NyaTermTextButton(
                                            text = stringResource(R.string.agent_remove_api_key),
                                            onClick = {
                                                apiKey = ""
                                                clearApiKey = true
                                                editingApiKey = false
                                                agentViewModel.clearConnectionTest()
                                            },
                                            enabled = providerInteractionEnabled,
                                        )
                                    }
                                }
                            }
                        }
                    }

                    NyaTermHorizontalDivider(modifier = Modifier.padding(horizontal = 14.dp))

                    NyaTermChoicePreference(
                        title = stringResource(R.string.agent_protocol),
                        items = protocolItems,
                        selectedIndex = AgentProtocolPreference.entries
                            .indexOf(provider.protocolPreference)
                            .coerceAtLeast(0),
                        icon = Icons.Rounded.Tune,
                        enabled = providerInteractionEnabled,
                        dismissLabel = stringResource(R.string.close),
                        onSelectedIndexChange = { index ->
                            AgentProtocolPreference.entries.getOrNull(index)?.let {
                                savePreferences(protocolPreference = it)
                            }
                        },
                    )

                    NyaTermHorizontalDivider(modifier = Modifier.padding(horizontal = 14.dp))

                    Column(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(horizontal = 14.dp, vertical = 12.dp),
                        verticalArrangement = Arrangement.spacedBy(8.dp),
                    ) {
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.spacedBy(10.dp),
                        ) {
                            NyaTermSecondaryButton(
                                text = stringResource(R.string.agent_test_connection),
                                onClick = {
                                    agentViewModel.testConnection(
                                        baseUrl = baseUrl,
                                        model = model,
                                        apiKey = apiKey.takeIf(String::isNotBlank),
                                        clearApiKey = clearApiKey,
                                        allowInsecureHttp = allowInsecureHttp,
                                    )
                                },
                                modifier = Modifier.weight(1f),
                                enabled = providerValid && providerInteractionEnabled,
                            )
                            NyaTermPrimaryButton(
                                text = stringResource(R.string.save),
                                onClick = {
                                    agentViewModel.saveProvider(
                                        baseUrl = baseUrl,
                                        model = model,
                                        apiKey = apiKey.takeIf(String::isNotBlank),
                                        clearApiKey = clearApiKey,
                                        allowInsecureHttp = allowInsecureHttp,
                                    )
                                },
                                modifier = Modifier.weight(1f),
                                enabled = providerValid &&
                                    providerDirty &&
                                    providerInteractionEnabled,
                            )
                        }

                        AgentConnectionTestStatus(state.connectionTest)
                    }

                    NyaTermHorizontalDivider(modifier = Modifier.padding(horizontal = 14.dp))
                    NyaTermSwitchPreference(
                        title = stringResource(R.string.agent_allow_insecure_http),
                        summary = stringResource(R.string.agent_allow_insecure_http_summary),
                        checked = allowInsecureHttp,
                        onCheckedChange = {
                            if (providerInteractionEnabled) {
                                allowInsecureHttp = it
                                agentViewModel.clearConnectionTest()
                            }
                        },
                        icon = Icons.Rounded.Security,
                    )
                }
            }

            AgentSettingsGroup {
                NyaTermCard(modifier = Modifier.fillMaxWidth()) {
                    NyaTermChoicePreference(
                        title = stringResource(R.string.agent_max_auto_steps),
                        items = autoStepItems,
                        selectedIndex = autoStepValues
                            .indexOf(provider.maxAutoReadOnlySteps)
                            .coerceAtLeast(0),
                        icon = Icons.Rounded.Tune,
                        dismissLabel = stringResource(R.string.close),
                        onSelectedIndexChange = { index ->
                            autoStepValues.getOrNull(index)?.let {
                                savePreferences(maxAutoReadOnlySteps = it)
                            }
                        },
                    )
                    NyaTermHorizontalDivider(modifier = Modifier.padding(horizontal = 16.dp))
                    NyaTermChoicePreference(
                        title = stringResource(R.string.agent_terminal_context),
                        items = terminalContextItems,
                        selectedIndex = terminalContextValues
                            .indexOf(provider.terminalContextChars)
                            .coerceAtLeast(0),
                        icon = Icons.Rounded.Terminal,
                        dismissLabel = stringResource(R.string.close),
                        onSelectedIndexChange = { index ->
                            terminalContextValues.getOrNull(index)?.let {
                                savePreferences(terminalContextChars = it)
                            }
                        },
                    )
                    NyaTermHorizontalDivider(modifier = Modifier.padding(horizontal = 16.dp))
                    NyaTermChoicePreference(
                        title = stringResource(R.string.agent_history_context),
                        items = historyItems,
                        selectedIndex = historyValues
                            .indexOf(provider.historyMessageCount)
                            .coerceAtLeast(0),
                        icon = Icons.Rounded.History,
                        dismissLabel = stringResource(R.string.close),
                        onSelectedIndexChange = { index ->
                            historyValues.getOrNull(index)?.let {
                                savePreferences(historyMessageCount = it)
                            }
                        },
                    )
                }
            }

            AgentSettingsGroup {
                NyaTermCard(modifier = Modifier.fillMaxWidth()) {
                    NyaTermChoicePreference(
                        title = stringResource(R.string.agent_command_confirmation),
                        summary = commandPolicySummary,
                        items = commandPolicyItems,
                        selectedIndex = provider.commandExecutionPolicy.ordinal,
                        icon = Icons.Rounded.Security,
                        dismissLabel = stringResource(R.string.close),
                        onSelectedIndexChange = { index ->
                            AgentCommandExecutionPolicy.entries.getOrNull(index)?.let {
                                savePreferences(commandExecutionPolicy = it)
                            }
                        },
                    )

                }
            }
        }
    }
}

@Composable
private fun AgentSettingsGroup(
    content: @Composable () -> Unit,
) {
    content()
}

@Composable
private fun AgentConnectionTestStatus(result: AgentConnectionTestUiState) {
    when {
        result.isTesting -> AgentConnectionStatusRow(
            icon = Icons.Outlined.Settings,
            title = stringResource(R.string.agent_test_running),
            titleTone = NyaTermTextTone.SECONDARY,
        )

        result.errorMessage != null -> AgentConnectionStatusRow(
            icon = Icons.Outlined.ErrorOutline,
            title = stringResource(R.string.agent_test_failed),
            summary = result.errorMessage,
            titleTone = NyaTermTextTone.ERROR,
            summaryTone = NyaTermTextTone.ERROR,
        )

        result.protocol != null -> {
            val protocol = when (result.protocol) {
                AgentModelProtocol.NATIVE_TOOL_CALLING ->
                    stringResource(R.string.agent_protocol_native)
                AgentModelProtocol.LEGACY_JSON ->
                    stringResource(R.string.agent_protocol_legacy)
            }
            val details = buildList {
                add(stringResource(R.string.agent_test_result_protocol, protocol))
                result.latencyMs?.let {
                    add(stringResource(R.string.agent_test_latency, it))
                }
            }.joinToString(" · ")

            AgentConnectionStatusRow(
                icon = Icons.Outlined.CheckCircle,
                title = stringResource(R.string.agent_test_succeeded),
                summary = details,
                titleTone = NyaTermTextTone.ACCENT,
            )
        }
    }
}

@Composable
private fun AgentConnectionStatusRow(
    icon: ImageVector,
    title: String,
    summary: String? = null,
    titleTone: NyaTermTextTone,
    summaryTone: NyaTermTextTone = NyaTermTextTone.SECONDARY,
) {
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .padding(top = 2.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        NyaTermIcon(
            imageVector = icon,
            contentDescription = null,
            modifier = Modifier.size(18.dp),
            tone = titleTone,
        )
        Column(
            modifier = Modifier
                .weight(1f)
                .padding(start = 8.dp),
            verticalArrangement = Arrangement.spacedBy(1.dp),
        ) {
            NyaTermText(
                text = title,
                role = NyaTermTextRole.BODY_SMALL,
                tone = titleTone,
            )
            summary?.let {
                NyaTermText(
                    text = it,
                    role = NyaTermTextRole.CAPTION,
                    tone = summaryTone,
                )
            }
        }
    }
}
