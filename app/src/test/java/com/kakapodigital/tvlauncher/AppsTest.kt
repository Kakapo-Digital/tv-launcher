package com.kakapodigital.tvlauncher

import org.junit.Assert.assertEquals
import org.junit.Test

class AppsTest {
    @Test fun startsWithOurAppsThenSuggestions() = assertEquals(
        listOf(YOUTUBE_PACKAGE, TVNZ_PACKAGE, SUGGESTED_FILMS, SUGGESTED_SHOWS),
        chosenSections(null, listOf("other", TVNZ_PACKAGE, YOUTUBE_PACKAGE, SUGGESTED_FILMS, SUGGESTED_SHOWS)),
    )

    @Test fun startsWithEverythingIfNoneOfOurAppsAreThere() =
        assertEquals(listOf("x", "y", SUGGESTED_FILMS), chosenSections(null, listOf("x", "y", SUGGESTED_FILMS)))

    @Test fun keepsWhatWasChosenAndItsOrder() {
        val available = listOf("a", "b", "c", SUGGESTED_FILMS, SUGGESTED_SHOWS)
        assertEquals(listOf(SUGGESTED_SHOWS, "b", "a"), chosenSections(listOf(SUGGESTED_SHOWS, "b", "gone", "a"), available))
        assertEquals(emptyList<String>(), chosenSections(emptyList(), available))
    }

    @Test fun remembersAChosenAppThatIsNotInstalledJustNow() =
        assertEquals(listOf("a", "gone"), sectionsToSave(listOf("a"), listOf("b", "gone", "a"), listOf("a", "b")))

    @Test fun editsTheListWithoutMixingShownAndHidden() {
        val list = SectionList(listOf("B", "C", "A", "D").map { Section(it, it, null) }, shown = 2)
        fun SectionList.names() = all.joinToString("") { it.name } to shown
        assertEquals("CBAD" to 2, list.move(0, 1).names())
        assertEquals("BCAD" to 2, list.move(1, 2).names())
        assertEquals("CABD" to 1, list.hide(0).names())
        assertEquals("BCDA" to 3, list.show(3).names())
    }
}
