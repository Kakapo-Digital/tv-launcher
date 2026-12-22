package com.kakapodigital.tvlauncher

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test

class WatchNextTest {
    private fun item(position: Long = 0, duration: Long = 100, engaged: Long = 0) =
        WatchNextItem("app", "Title", null, position, duration, engaged, "https://a.nz/1", null)

    @Test fun progressIsAFractionOfDuration() = assertEquals(0.25f, item(position = 25).progress)

    @Test fun progressNeverPassesTheEnd() = assertEquals(1f, item(position = 150).progress)

    @Test fun progressIsMissingWithoutPositionOrDuration() {
        assertNull(item(duration = 0).progress)
        assertNull(item(position = -1).progress)
    }

    @Test fun newestComesFirst() =
        assertEquals(listOf(3L, 2L, 1L), listOf(1L, 3L, 2L).map { item(engaged = it) }.newestFirst().map { it.lastEngagedAt })

    @Test fun hidesFilmsWatchedToTheCredits() {
        val finished = item(position = 94).copy(isFilm = true)
        val halfway = item(position = 93).copy(isFilm = true)
        val noProgress = item(duration = 0).copy(isFilm = true)
        assertEquals(listOf(halfway, noProgress), listOf(finished, halfway, noProgress).withoutFinishedFilms())
    }

    @Test fun keepsEpisodesWatchedToTheCredits() {
        val episode = item(position = 97)
        assertEquals(listOf(episode), listOf(episode).withoutFinishedFilms())
    }

    @Test fun leavesOutEntriesNothingCanOpen() {
        val good = item()
        val pathOnly = item().copy(link = "/player/tvepisode/1/0")
        assertEquals(listOf(good), listOf(pathOnly, good, item().copy(link = null)).jumpBackIn())
    }

    @Test fun putsTvnzNamesTheRightWayRound() {
        val tvnz = item().copy(title = "Season 22, Episode 8", episodeTitle = "The Unfairity")
        assertEquals("The Unfairity" to "Season 22, Episode 8", tvnz.headline to tvnz.subline)
        val disney = item().copy(title = "The Office", episodeTitle = "The Alliance")
        assertEquals("The Office" to "The Alliance", disney.headline to disney.subline)
    }

    @Test fun doesNotRepeatTheSameName() = assertNull(item().copy(episodeTitle = "Title ").subline)
}
