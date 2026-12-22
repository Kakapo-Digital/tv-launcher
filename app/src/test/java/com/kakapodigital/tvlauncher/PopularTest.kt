package com.kakapodigital.tvlauncher

import java.time.LocalDate
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotEquals
import org.junit.Assert.assertNull
import org.junit.Test

class PopularTest {
    private val today = LocalDate.of(2026, 12, 22)

    private fun pick(id: Int, app: String, film: Boolean = true) = Pick(id, film, app, "Title $id", "2020", 7.0, "art")

    @Test fun takesFromEachServiceInTurn() {
        val picks = (1..30).map { pick(it, "big") } + pick(100, "small")
        val mix = mixForToday(picks, today)
        assertEquals(20, mix.size)
        assertEquals(setOf("big", "small"), mix.take(2).map { it.packageName }.toSet())
    }

    @Test fun keepsTheSameMixAllDayAndChangesItTomorrow() {
        val picks = (1..30).map { pick(it, "app") }
        assertEquals(mixForToday(picks, today), mixForToday(picks, today))
        assertNotEquals(mixForToday(picks, today), mixForToday(picks, today.plusDays(1)))
    }

    @Test fun offersAllThenGenresWithEnoughInThem() {
        val comedies = (1..4).map { pick(it, "a").copy(genres = listOf(35)) }
        val horror = pick(5, "a").copy(genres = listOf(27))
        val show = pick(6, "a", film = false).copy(genres = listOf(35))
        val rows = picksByGenre(comedies + horror + show, isFilm = true, today)
        assertEquals(listOf("All", "Comedy"), rows.map { it.first })
        assertEquals((1..5).toSet(), rows[0].second.map { it.tmdbId }.toSet())
        assertEquals((1..4).toSet(), rows[1].second.map { it.tmdbId }.toSet())
    }

    @Test fun oneServicesFilmsAndShowsStaySeparate() {
        val picks = listOf(pick(1, "a"), pick(2, "a", film = false), pick(3, "b"))
        assertEquals(listOf(1), popularOn("a", picks, isFilm = true, today).map { it.tmdbId })
        assertEquals(listOf(2), popularOn("a", picks, isFilm = false, today).map { it.tmdbId })
    }

    @Test fun readsTmdbAndSkipsTitlesWithoutArtwork() {
        val response = """{"results":[
            {"id":1,"title":"Dune","release_date":"2021-09-15","vote_average":7.8,"backdrop_path":"/a.jpg","genre_ids":[878,12]},
            {"id":2,"title":"No art","release_date":"2020-01-01","vote_average":7.0,"backdrop_path":null}]}"""
        val found = parsePicks(response, "app", isFilm = true).single()
        assertEquals("Dune" to "2021", found.title to found.year)
        assertEquals(listOf(878, 12), found.genres)
        assertEquals("https://image.tmdb.org/t/p/w780/a.jpg", found.artwork)
    }

    @Test fun linksGetAsCloseAsEachAppAllows() {
        assertEquals("https://www.netflix.com/title/9", pick(1, "com.netflix.ninja").copy(netflixId = "9").link())
        assertNull(pick(1, "com.netflix.ninja").link())
        assertEquals("https://www.disneyplus.com/search?q=Title%201", pick(1, "com.disney.disneyplus").link())
    }
}
