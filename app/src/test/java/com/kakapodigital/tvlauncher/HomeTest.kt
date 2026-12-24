package com.kakapodigital.tvlauncher

import org.junit.Assert.assertEquals
import org.junit.Test

class HomeTest {
    private val film = WatchNextItem("app", "Film", null, 10, 100, 0, "https://a.nz/1", null, isFilm = true)

    private fun hero(watching: List<WatchNextItem>, buttons: List<QuickButton>, liveNow: Boolean = false) =
        heroCards(watching, buttons, { liveNow }) { "App" }.map { it.tile.title }

    @Test fun liveOpensTheCarouselAtLiveTimesAndEndsItOtherwise() {
        assertEquals(listOf("TVNZ 1", "Film"), hero(listOf(film), firstButtons(SHORTCUTS), liveNow = true))
        assertEquals(listOf("Film", "TVNZ 1"), hero(listOf(film), firstButtons(SHORTCUTS)))
    }

    @Test fun pinnedTitlesComeFirstAndOnlyOnce() {
        val pinned = Tile("app", "film", null, null, "https://a.nz/1").toButton(onTop = true)
        assertEquals(listOf("film", "TVNZ 1"), hero(listOf(film), listOf(pinned) + firstButtons(SHORTCUTS)))
        assertEquals(listOf("Film"), hero(listOf(film), listOf(pinned.copy(onTop = false))))
    }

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

    private val tile = listOf(Tile("app", "Title", null, null, "https://a.nz/1"))

    private fun labels(app: String, watching: List<Tile>, own: List<Tile>) = appRows(app, watching, own, tile, tile).map { it.label }

    @Test fun youtubeStartsOnSuggestedAndTheRestOnKeepWatching() {
        assertEquals(listOf("Suggested", "Keep watching"), labels(YOUTUBE_PACKAGE, tile, tile))
        assertEquals(listOf("Keep watching", "Suggested"), labels("another.app", tile, tile))
    }

    @Test fun appsWithoutTheirOwnSuggestionsGetShowsAndMoviesInSeparateRows() {
        assertEquals(listOf("Keep watching", "Suggested TV shows", "Suggested movies"), labels(TVNZ_PACKAGE, tile, emptyList()))
        assertEquals(listOf("Suggested TV shows", "Suggested movies"), labels("com.mediaworks.android.tv", emptyList(), emptyList()))
    }
}
