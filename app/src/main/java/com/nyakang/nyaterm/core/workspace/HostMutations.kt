package com.nyakang.nyaterm.core.workspace

import com.nyakang.nyaterm.core.host.HostProfile

/** Apply a screen's edit as a delta, preserving fields changed by queued operations. */
internal fun mergeHostEdit(
    base: HostProfile?,
    edited: HostProfile,
    latest: HostProfile?,
): HostProfile {
    if (base == null) return edited
    checkNotNull(latest) { "This host was removed; reopen the host list" }
    return latest.copy(
        name = if (edited.name != base.name) edited.name else latest.name,
        hostname = if (edited.hostname != base.hostname) edited.hostname else latest.hostname,
        port = if (edited.port != base.port) edited.port else latest.port,
        username = if (edited.username != base.username) edited.username else latest.username,
        protocol = if (edited.protocol != base.protocol) edited.protocol else latest.protocol,
        category = if (edited.category != base.category) edited.category else latest.category,
        icon = if (edited.icon != base.icon) edited.icon else latest.icon,
        iconAutoDetect =
            if (edited.iconAutoDetect != base.iconAutoDetect) edited.iconAutoDetect
            else latest.iconAutoDetect,
        jumpHostId =
            if (edited.jumpHostId != base.jumpHostId) edited.jumpHostId else latest.jumpHostId,
        startup = if (edited.startup != base.startup) edited.startup else latest.startup,
        portForwards =
            if (edited.portForwards != base.portForwards) edited.portForwards else latest.portForwards,
        tmuxSession =
            if (edited.tmuxSession != base.tmuxSession) edited.tmuxSession else latest.tmuxSession,
        auth = if (edited.auth != base.auth) edited.auth else latest.auth,
    )
}

internal fun mergeHostListEdit(
    base: List<HostProfile>,
    edited: List<HostProfile>,
    latest: List<HostProfile>,
): List<HostProfile> {
    val removed = base.map { it.id }.toSet() - edited.map { it.id }.toSet()
    val changes = edited.filter { host -> base.firstOrNull { it.id == host.id } != host }
    var merged = latest.filterNot { it.id in removed }
    for (host in changes) {
        val changed =
            mergeHostEdit(
                base.firstOrNull { it.id == host.id },
                host,
                merged.firstOrNull { it.id == host.id },
            )
        merged = merged.filterNot { it.id == host.id } + changed
    }
    return merged
}

internal fun requireValidJumpHosts(hosts: List<HostProfile>) {
    val ids = hosts.map { it.id }.toSet()
    val broken = hosts.firstOrNull { it.jumpHostId != null && it.jumpHostId !in ids }
    require(broken == null) {
        "${broken?.name} still uses this jump host; change its jump host before deleting it"
    }
}
