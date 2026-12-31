package com.nyakang.nyaterm.ui.navigation

import com.nyakang.nyaterm.ui.components.NavigationMode
import org.junit.Assert.assertEquals
import org.junit.Test

class MainSectionsTest {
    @Test fun bottomBarAndPagerShareFivePages() {
        val sections = mainSections(NavigationMode.Bottom)
        assertEquals(
            listOf(MainSection.HOSTS, MainSection.SESSIONS, MainSection.FILES, MainSection.AGENT, MainSection.SETTINGS),
            sections,
        )
        assertEquals(sections.pageOf(MainSection.SESSIONS), sections.pageOf(MainSection.TUNNELS))
        assertEquals(3, sections.pageOf(MainSection.AGENT))
        assertEquals(4, sections.pageOf(MainSection.SETTINGS))
    }

    @Test fun railsKeepTunnelsAsAnIndependentPage() {
        for (mode in listOf(NavigationMode.Compact, NavigationMode.Expandable)) {
            val sections = mainSections(mode)
            assertEquals(MainSection.entries, sections)
            assertEquals(3, sections.pageOf(MainSection.TUNNELS))
            assertEquals(4, sections.pageOf(MainSection.AGENT))
            assertEquals(5, sections.pageOf(MainSection.SETTINGS))
        }
    }
}
