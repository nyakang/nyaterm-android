package com.nyakang.nyaterm.core.workspace

import com.nyakang.nyaterm.core.host.HostProfile
import com.nyakang.nyaterm.core.host.PortForwardProfile

internal data class SavedForward(val hostId: String, val profile: PortForwardProfile)

/** Apply to the latest host snapshot, including moves between hosts in a single write. */
internal fun editSavedForward(
    hosts: List<HostProfile>,
    old: SavedForward?,
    new: SavedForward?,
): List<HostProfile> {
    require(old != null || new != null)
    if (old != null) {
        check(hosts.any { it.id == old.hostId && old.profile in it.portForwards }) {
            "This rule has changed. Reopen the tunnel list."
        }
    }
    if (new != null) check(hosts.any { it.id == new.hostId }) { "Host no longer exists" }
    return hosts.map { host ->
        if (host.id != old?.hostId && host.id != new?.hostId) return@map host
        val rules = host.portForwards.toMutableList()
        val index = if (host.id == old?.hostId) rules.indexOf(old.profile) else -1
        if (index >= 0) rules.removeAt(index)
        if (host.id == new?.hostId) {
            val rule = new.profile.runtime()
            require(rules.none { rule.conflicts(it.runtime()) }) { "Listen port already in use" }
            rules.add(if (index < 0) rules.size else index, new.profile)
        }
        host.copy(portForwards = rules)
    }
}
