package com.nyakang.nyaterm.ui.sessions

import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.setValue
import androidx.compose.ui.res.stringResource
import com.nyakang.nyaterm.R
import com.nyakang.nyaterm.core.terminal.TerminalSessionSnapshot
import com.nyakang.nyaterm.core.terminal.TerminalSessionStatus
import com.nyakang.nyaterm.core.terminal.TerminalStartupPhase

@Composable
internal fun sessionStatusText(session: TerminalSessionSnapshot): String {
    return when (session.status) {
        TerminalSessionStatus.STARTING -> sessionStartupStatusText(session.startupPhase)
        TerminalSessionStatus.RUNNING -> stringResource(R.string.session_status_running)
        TerminalSessionStatus.EXITED -> session.exitCode?.let {
            stringResource(R.string.session_status_exited_code, it)
        } ?: stringResource(R.string.session_status_exited)

        TerminalSessionStatus.FAILED -> stringResource(R.string.session_status_failed)
        TerminalSessionStatus.CLOSED -> stringResource(R.string.session_status_closed)
    }
}

@Composable
internal fun sessionStartupText(phase: TerminalStartupPhase): String = when (phase) {
    TerminalStartupPhase.CONNECTING -> stringResource(R.string.session_starting_connecting)
    TerminalStartupPhase.VERIFYING_HOST_KEY -> stringResource(R.string.session_starting_verifying_host_key)
    TerminalStartupPhase.STARTING_TERMINAL -> stringResource(R.string.session_starting_terminal)
}

@Composable
internal fun sessionStartupStatusText(phase: TerminalStartupPhase): String = when (phase) {
    TerminalStartupPhase.CONNECTING -> stringResource(R.string.session_status_connecting)
    TerminalStartupPhase.VERIFYING_HOST_KEY -> stringResource(R.string.session_status_verifying_host_key)
    TerminalStartupPhase.STARTING_TERMINAL -> stringResource(R.string.session_status_starting_terminal)
}

// A linked file session may already carry the formatted label as its host name.
internal fun connectionLabel(name: String?, host: String, username: String?, port: Int): String {
    val destination = if (username.isNullOrBlank()) host else "$username@$host"
    val address = "$destination:$port"
    val alias = name?.removeSuffix(" · $address")
    return if (alias.isNullOrBlank() || alias == host || alias == destination || alias == address) {
        address
    } else {
        "$alias · $address"
    }
}
