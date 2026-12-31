package com.nyakang.nyaterm.ui.tunnels

import com.nyakang.nyaterm.core.terminal.ForwardStatus
import org.junit.Assert.assertEquals
import org.junit.Test

class TunnelCountsTest {
    @Test fun noSessionsShowsZero() {
        assertEquals(TunnelCounts(0, 0), tunnelCounts(emptyList()))
    }

    @Test fun failedStopStillCountsAsRunningAndReportsTheError() {
        val statuses = listOf(
            ForwardStatus(),
            ForwardStatus(busy = true),
            ForwardStatus(running = true),
            ForwardStatus(error = "start failed"),
            ForwardStatus(running = true, error = "stop failed"),
        )
        assertEquals(TunnelCounts(2, 2), tunnelCounts(statuses))
    }
}
