package com.nyakang.nyaterm.ui

import android.app.Application
import android.content.ComponentName
import android.content.Context
import android.content.Intent
import android.content.ServiceConnection
import android.os.IBinder
import androidx.lifecycle.AndroidViewModel
import androidx.lifecycle.viewModelScope
import com.nyakang.nyaterm.core.agent.AgentTerminalContext
import com.nyakang.nyaterm.core.auth.ResolvedSshIdentity
import com.nyakang.nyaterm.core.terminal.HostKeyVerificationRequest
import com.nyakang.nyaterm.core.terminal.RemoteSystemInfo
import com.nyakang.nyaterm.core.terminal.TerminalFileContext
import com.nyakang.nyaterm.core.terminal.TerminalLaunchSpec
import com.nyakang.nyaterm.core.terminal.TerminalSession
import com.nyakang.nyaterm.core.terminal.TerminalSessionSnapshot
import com.nyakang.nyaterm.core.terminal.TerminalSessionStatus
import com.nyakang.nyaterm.core.terminal.fileHost
import com.nyakang.nyaterm.service.TerminalSessionService
import kotlinx.coroutines.Job
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.filterNotNull
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.launch

class TerminalSessionViewModel(application: Application) : AndroidViewModel(application) {
    private val appContext = application.applicationContext
    private val serviceState = MutableStateFlow<TerminalSessionService?>(null)
    private val _sessions = MutableStateFlow<List<TerminalSessionSnapshot>>(emptyList())
    private val _hostKeyVerificationRequests =
        MutableStateFlow<List<HostKeyVerificationRequest>>(emptyList())

    private var sessionsJob: Job? = null
    private var hostKeyRequestsJob: Job? = null
    private var bound = false

    val sessions: StateFlow<List<TerminalSessionSnapshot>> = _sessions.asStateFlow()
    val hostKeyVerificationRequests: StateFlow<List<HostKeyVerificationRequest>> =
        _hostKeyVerificationRequests.asStateFlow()

    private val serviceConnection =
        object : ServiceConnection {
            override fun onServiceConnected(name: ComponentName?, binder: IBinder?) {
                val service = (binder as? TerminalSessionService.LocalBinder)?.service() ?: return
                serviceState.value = service
                observeService(service)
            }

            override fun onServiceDisconnected(name: ComponentName?) {
                serviceState.value = null
                stopObservingService(clearState = true)
            }

            override fun onBindingDied(name: ComponentName?) {
                serviceState.value = null
                stopObservingService(clearState = true)
                bound = false
                bindToService()
            }

            override fun onNullBinding(name: ComponentName?) {
                serviceState.value = null
                stopObservingService(clearState = true)
            }
        }

    init {
        bindToService()
    }

    suspend fun createSession(
        spec: TerminalLaunchSpec,
        identity: ResolvedSshIdentity,
        sourceHostId: String? = null,
    ): String = awaitService().createSession(spec, identity, sourceHostId)

    suspend fun createHostSession(
        host: com.nyakang.nyaterm.core.host.HostProfile,
        identity: ResolvedSshIdentity,
    ): String {
        val service = awaitService()
        val id =
            service.createSession(
                host.launchSpec().copy(username = identity.username),
                identity,
                host.id,
            )
        val workspace =
            (getApplication<Application>() as com.nyakang.nyaterm.NyaTermApplication)
                .workspaceRepository
        viewModelScope.launch {
            val settled =
                service.sessions.first { list ->
                    list.none { it.id == id && it.status == TerminalSessionStatus.STARTING }
                }
            if (settled.none { it.id == id && it.status == TerminalSessionStatus.RUNNING })
                return@launch
            workspace.recordConnection(host.id)
            if (host.iconAutoDetect) {
                val system = service.probeRemoteSystem(id) ?: return@launch
                com.nyakang.nyaterm.core.host.HostIconKeyResolver.inferFromRemoteSystem(
                        system.os,
                        system.arch,
                    )
                    ?.let { workspace.applyAutoDetectedHostIcon(host.id, it) }
            }
        }
        return id
    }

    internal fun connectFilesForSession(id: String, label: String?): Boolean {
        val context = fileContext(id) ?: return false
        val host = context.launchSpec.fileHost(context.sourceHostId ?: "session-$id", label)
        (getApplication<Application>() as com.nyakang.nyaterm.NyaTermApplication)
            .filesWorkspace
            .connect(
                host,
                context.identity,
                context.currentRemoteDirectory?.let {
                    com.nyakang.nyaterm.core.files.RemotePath(it)
                },
                id,
            )
        return true
    }

    fun closeSession(id: String) {
        withService { service ->
            service.closeSession(id)
        }
    }

    fun removeSession(id: String) {
        withService { service ->
            service.removeSession(id)
        }
    }

    fun respondHostKeyVerification(requestId: String, accepted: Boolean) {
        withService { service ->
            service.respondHostKeyVerification(requestId, accepted)
        }
    }

    suspend fun probeRemoteSystem(id: String): RemoteSystemInfo? =
        awaitService().probeRemoteSystem(id)

    internal fun fileContext(id: String): TerminalFileContext? = serviceState.value?.fileContext(id)

    internal suspend fun agentContext(id: String): AgentTerminalContext? {
        val service = awaitService()
        if (
            service.sessions.value.none {
                it.id == id && it.status == TerminalSessionStatus.RUNNING
            }
        )
            return null
        return service.controller(id)?.agentContext()
    }

    internal suspend fun executeAgentCommand(id: String, command: String): String {
        val service = awaitService()
        check(
            service.sessions.value.any { it.id == id && it.status == TerminalSessionStatus.RUNNING }
        ) {
            "Terminal session is not connected"
        }
        val controller =
            service.controller(id) ?: throw IllegalStateException("Terminal session is unavailable")
        return controller.executeAgentCommand(command)
    }

    internal fun controller(id: String): TerminalSession? = serviceState.value?.controller(id)

    override fun onCleared() {
        stopObservingService(clearState = false)
        if (bound) {
            runCatching { appContext.unbindService(serviceConnection) }
            bound = false
        }
        serviceState.value = null
        super.onCleared()
    }

    private fun bindToService() {
        if (bound) return
        bound =
            appContext.bindService(
                Intent(appContext, TerminalSessionService::class.java),
                serviceConnection,
                Context.BIND_AUTO_CREATE,
            )
    }

    private suspend fun awaitService(): TerminalSessionService =
        serviceState.filterNotNull().first()

    private fun withService(block: (TerminalSessionService) -> Unit) {
        serviceState.value?.let(block)
            ?: viewModelScope.launch {
                block(awaitService())
            }
    }

    private fun observeService(service: TerminalSessionService) {
        stopObservingService(clearState = false)
        sessionsJob = viewModelScope.launch {
            service.sessions.collect { _sessions.value = it }
        }
        hostKeyRequestsJob = viewModelScope.launch {
            service.hostKeyVerificationRequests.collect {
                _hostKeyVerificationRequests.value = it
            }
        }
    }

    private fun stopObservingService(clearState: Boolean) {
        sessionsJob?.cancel()
        sessionsJob = null
        hostKeyRequestsJob?.cancel()
        hostKeyRequestsJob = null
        if (clearState) {
            _sessions.value = emptyList()
            _hostKeyVerificationRequests.value = emptyList()
        }
    }
}
