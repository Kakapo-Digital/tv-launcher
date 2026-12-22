package com.kakapodigital.tvlauncher

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test

class HomeTest {
    private val film = WatchNextItem("app", "Film", null, 10, 100, 0, "https://a.nz/1", null, isFilm = true)

    @Test fun liveOpensTheCarouselAtLiveTimesAndEndsItOtherwise() {
        assertNull(heroCards(listOf(film), liveFirst = true) { "App" }.first().video)
        val usual = heroCards(listOf(film), liveFirst = false) { "App" }
        assertEquals(film, usual.first().video)
        assertNull(usual.last().video)
    }

    @Test fun liveIsThereEvenWithNothingInProgress() =
        assertEquals(1, heroCards(emptyList(), liveFirst = false) { "App" }.size)

    @Test fun suggestionsUseWantedRowsInOrderWithoutRepeats() {
        fun tile(title: String) = Tile(YOUTUBE_PACKAGE, title, null, null, "https://a.nz/$title")
        val picked = pickSuggestions(
            mapOf(
                (YOUTUBE_PACKAGE to "Trending") to listOf(tile("noise")),
                (YOUTUBE_PACKAGE to "Subscriptions") to listOf(tile("b"), tile("a")),
                (YOUTUBE_PACKAGE to "Recommended for you") to listOf(tile("a")),
            ),
        )
        assertEquals(listOf("a", "b"), picked.getValue(YOUTUBE_PACKAGE).map { it.title })
    }

    @Test fun youtubeStartsOnSuggestedAndTheRestOnKeepWatching() {
        val tile = listOf(Tile("app", "Title", null, null, "https://a.nz/1"))
        assertEquals(listOf("Suggested", "Keep watching"), appRows(YOUTUBE_PACKAGE, tile, tile).map { it.label })
        assertEquals(listOf("Keep watching", "Suggested"), appRows(TVNZ_PACKAGE, tile, tile).map { it.label })
        assertEquals(listOf("Suggested"), appRows(TVNZ_PACKAGE, emptyList(), tile).map { it.label })
    }
}
