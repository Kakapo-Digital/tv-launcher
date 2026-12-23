package com.kakapodigital.tvlauncher

import java.time.LocalDateTime
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class AppsTest {
    // 21 Dec 2026 is a Monday, 20 Dec a Sunday.
    private fun monday(hour: Int, minute: Int) = LocalDateTime.of(2026, 12, 21, hour, minute)
    private fun sunday(hour: Int, minute: Int) = LocalDateTime.of(2026, 12, 20, hour, minute)

    @Test fun liveLeadsAroundTheNews() {
        assertFalse(isLiveTvTime(monday(17, 29)))
        assertTrue(isLiveTvTime(monday(17, 30)))
        assertTrue(isLiveTvTime(monday(18, 59)))
        assertFalse(isLiveTvTime(monday(19, 0)))
    }

    @Test fun liveLeadsAllSundayEvening() {
        assertFalse(isLiveTvTime(sunday(16, 59)))
        assertTrue(isLiveTvTime(sunday(17, 0)))
        assertTrue(isLiveTvTime(sunday(23, 59)))
        assertFalse(isLiveTvTime(monday(17, 0)))
    }

    @Test fun startsWithOurAppsOrEverythingIfThereAreNone() {
        assertEquals(listOf(YOUTUBE_PACKAGE, TVNZ_PACKAGE), chosenApps(null, listOf("other", TVNZ_PACKAGE, YOUTUBE_PACKAGE)))
        assertEquals(listOf("x", "y"), chosenApps(null, listOf("x", "y")))
    }

    @Test fun keepsTheChosenAppsAndOrder() {
        assertEquals(listOf("b", "a"), chosenApps(listOf("b", "gone", "a"), listOf("a", "b", "c")))
        assertEquals(emptyList<String>(), chosenApps(emptyList(), listOf("a")))
    }

    @Test fun remembersAChosenAppThatIsNotInstalledJustNow() {
        assertEquals(listOf("a", "gone"), appsToSave(listOf("a"), listOf("b", "gone", "a"), listOf("a", "b")))
    }
}
