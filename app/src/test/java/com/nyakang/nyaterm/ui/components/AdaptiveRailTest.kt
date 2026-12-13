package com.nyakang.nyaterm.ui.components

import androidx.compose.ui.unit.dp
import org.junit.Assert.assertEquals
import org.junit.Test

class AdaptiveRailTest {
    @Test fun switchesAtWindowWidthBoundaries() {
        assertEquals(NavigationMode.Bottom, navigationMode(599.9.dp))
        assertEquals(NavigationMode.Compact, navigationMode(600.dp))
        assertEquals(NavigationMode.Compact, navigationMode(839.9.dp))
        assertEquals(NavigationMode.Expandable, navigationMode(840.dp))
    }
}
