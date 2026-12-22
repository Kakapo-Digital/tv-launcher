package com.kakapodigital.tvlauncher

import android.content.Context
import android.util.Log
import java.io.File
import java.io.IOException
import java.net.HttpURLConnection
import java.net.URL
import java.net.URLEncoder
import java.time.LocalDate
import java.util.concurrent.Callable
import java.util.concurrent.Executors
import kotlin.random.Random
import org.json.JSONArray
import org.json.JSONObject

/** A film or show TMDB says is on one of our services, at no extra cost. */
data class Pick(
    val tmdbId: Int,
    val isFilm: Boolean,
    val packageName: String,
    val title: String,
    val year: String,
    val rating: Double,
    val artwork: String,
    val genres: List<Int> = emptyList(),
    val netflixId: String? = null,
)

/** A streaming service, with its TMDB provider id. [minVotes] is lower where the catalogue is local. */
internal class Service(val packageName: String, val providerId: Int, val minVotes: Int)

internal val SERVICES = listOf(
    Service("com.netflix.ninja", 8, 200),
    Service("com.disney.disneyplus", 337, 200),
    Service("com.wbd.stream", 1899, 200),
    Service(TVNZ_PACKAGE, 395, 30),
    Service("com.mediaworks.android.tv", 440, 30),
)

internal const val REGION = "NZ"
private const val ROW_SIZE = 20

/** Pages of 20 fetched per service, so that each genre has something in it. */
private const val PAGES = 3

/** The unfiltered row only mixes this many of each service's most popular. */
private const val TOP = 20

/** A genre with fewer titles than this isn't worth offering. */
private const val MIN_IN_GENRE = 4

/** Goes up when the saved format changes, so an old file is ignored. */
private const val CACHE_VERSION = 2

/** TMDB's genre ids. Films and shows share some and not others. */
private val GENRES = listOf(
    "Action" to setOf(28, 10759),
    "Adventure" to setOf(12),
    "Animation" to setOf(16),
    "Comedy" to setOf(35),
    "Crime" to setOf(80),
    "Documentary" to setOf(99),
    "Drama" to setOf(18),
    "Family" to setOf(10751),
    "Fantasy" to setOf(14),
    "Horror" to setOf(27),
    "Mystery" to setOf(9648),
    "Reality" to setOf(10764),
    "Romance" to setOf(10749),
    "Sci-fi" to setOf(878, 10765),
    "Thriller" to setOf(53),
)
private const val NEWS_AND_TALK = "10763,10767"

/** One pick from each service in turn, in an order that changes daily. */
fun mixForToday(picks: List<Pick>, today: LocalDate): List<Pick> {
    val random = Random(today.toEpochDay())
    val queues = picks.groupBy { it.packageName }.values
        .map { it.shuffled(random).toMutableList() }.shuffled(random)
    return buildList {
        while (size < ROW_SIZE && queues.any { it.isNotEmpty() }) {
            for (queue in queues) if (size < ROW_SIZE) queue.removeFirstOrNull()?.let(::add)
        }
    }
}

/** What's most popular on one service, in an order that changes daily. */
fun popularOn(packageName: String, picks: List<Pick>, isFilm: Boolean, today: LocalDate): List<Pick> =
    mixForToday(picks.filter { it.packageName == packageName && it.isFilm == isFilm }.take(TOP), today)

/** The rows to choose between: everything first, then each genre with enough in it. */
fun picksByGenre(picks: List<Pick>, isFilm: Boolean, today: LocalDate): List<Pair<String, List<Pick>>> {
    val ofKind = picks.filter { it.isFilm == isFilm }
    if (ofKind.isEmpty()) return emptyList()
    val top = ofKind.groupBy { it.packageName }.values.flatMap { it.take(TOP) }
    return listOf("All" to mixForToday(top, today)) + GENRES
        .map { (name, ids) -> name to ofKind.filter { pick -> pick.genres.any { it in ids } } }
        .filter { (_, found) -> found.size >= MIN_IN_GENRE }
        .map { (name, found) -> name to mixForToday(found, today) }
}

/**
 * The closest link to the title in its own app. Netflix takes an exact title, Disney+ and HBO Max
 * take a search. Null just opens the app.
 */
fun Pick.link(): String? = when (packageName) {
    "com.netflix.ninja" -> netflixId?.let { "https://www.netflix.com/title/$it" }
    "com.disney.disneyplus" -> "https://www.disneyplus.com/search?q=${encode(title)}"
    "com.wbd.stream" -> "https://play.hbomax.com/search?q=${encode(title)}"
    else -> null
}

fun parsePicks(response: String, packageName: String, isFilm: Boolean): List<Pick> =
    JSONObject(response).getJSONArray("results").objects()
        .map { it.toPick(packageName, isFilm) }
        .filter { it.artwork.isNotEmpty() }

/** Reads one TMDB title. The artwork is empty if it has none. */
internal fun JSONObject.toPick(packageName: String, isFilm: Boolean) = Pick(
    tmdbId = getInt("id"),
    isFilm = isFilm,
    packageName = packageName,
    title = getString(if (isFilm) "title" else "name"),
    year = optString(if (isFilm) "release_date" else "first_air_date").take(4),
    rating = optDouble("vote_average", 0.0),
    artwork = if (isNull("backdrop_path")) "" else "https://image.tmdb.org/t/p/w780" + getString("backdrop_path"),
    genres = optJSONArray("genre_ids")?.ints().orEmpty(),
)

internal fun JSONArray.objects(): List<JSONObject> = List(length()) { getJSONObject(it) }

private fun JSONArray.ints(): List<Int> = List(length()) { getInt(it) }

internal fun encode(text: String): String = URLEncoder.encode(text, "UTF-8").replace("+", "%20")

/** Popular titles on our services, from TMDB. Fetched once a day and kept on disk in between. */
object Popular {
    private fun cacheFile(context: Context) = File(context.filesDir, "popular.json")

    fun cached(context: Context): List<Pick> = readCache(context)?.second.orEmpty()

    /** Today's picks, or the last ones we have if TMDB can't be reached. */
    fun load(context: Context): List<Pick> {
        if (BuildConfig.TMDB_TOKEN.isEmpty()) return emptyList()
        val cache = readCache(context)
        val today = LocalDate.now().toString()
        if (cache?.first == today) return cache.second
        return runCatching { fetch().also { if (it.isNotEmpty()) writeCache(context, today, it) } }
            .onFailure { Log.w("Popular", "Couldn't fetch from TMDB", it) }
            .getOrNull()?.takeIf { it.isNotEmpty() } ?: cache?.second.orEmpty()
    }

    private fun fetch(): List<Pick> {
        val pool = Executors.newFixedThreadPool(4)
        try {
            val picks = SERVICES.flatMap { service -> listOf(true, false).map { service to it } }
                .flatMap { (service, isFilm) -> (1..PAGES).map { page -> pool.submit(Callable { discover(service, isFilm, page) }) } }
                .flatMap { it.get() }
                .distinctBy { it.isFilm to it.tmdbId }
            return withNetflixIds(picks)
        } finally {
            pool.shutdown()
        }
    }

    private fun discover(service: Service, isFilm: Boolean, page: Int): List<Pick> {
        val path = "/discover/${if (isFilm) "movie" else "tv"}" +
            "?watch_region=$REGION&with_watch_providers=${service.providerId}" +
            // Included with the service or free. Leaves out anything to rent or buy.
            "&with_watch_monetization_types=flatrate%7Cfree%7Cads" +
            "&vote_average.gte=6.5&vote_count.gte=${service.minVotes}" +
            "&without_genres=$NEWS_AND_TALK&sort_by=popularity.desc&language=en-NZ&page=$page"
        return parsePicks(tmdb(path), service.packageName, isFilm)
    }

    /** TMDB doesn't know Netflix's own ids, but Wikidata lists many of them against TMDB's. */
    fun withNetflixIds(picks: List<Pick>): List<Pick> {
        val ids = runCatching {
            listOf(true to "P4947", false to "P4983").flatMap { (isFilm, tmdbProperty) ->
                val wanted = picks.filter { it.isFilm == isFilm && it.packageName == "com.netflix.ninja" }
                if (wanted.isEmpty()) return@flatMap emptyList()
                val query = "SELECT ?t ?n WHERE { VALUES ?t {${wanted.joinToString(" ") { "\"${it.tmdbId}\"" }}} " +
                    "?f wdt:$tmdbProperty ?t; wdt:P1874 ?n. }"
                JSONObject(get("https://query.wikidata.org/sparql?format=json&query=${encode(query)}"))
                    .getJSONObject("results").getJSONArray("bindings").objects()
                    .map { (isFilm to it.getJSONObject("t").getInt("value")) to it.getJSONObject("n").getString("value") }
            }.toMap()
        }.onFailure { Log.w("Popular", "Couldn't look up Netflix ids", it) }.getOrDefault(emptyMap())
        return picks.map { it.copy(netflixId = ids[it.isFilm to it.tmdbId].takeIf { _ -> it.packageName == "com.netflix.ninja" }) }
    }

    fun tmdb(path: String): String = get("https://api.themoviedb.org/3$path", "Bearer ${BuildConfig.TMDB_TOKEN}")

    private fun get(url: String, authorization: String? = null): String {
        val connection = URL(url).openConnection() as HttpURLConnection
        connection.connectTimeout = 10_000
        connection.readTimeout = 15_000
        connection.setRequestProperty("User-Agent", "tv-launcher")
        authorization?.let { connection.setRequestProperty("Authorization", it) }
        try {
            if (connection.responseCode != 200) throw IOException("${connection.url.host} answered ${connection.responseCode}")
            return connection.inputStream.bufferedReader().readText()
        } finally {
            connection.disconnect()
        }
    }

    private fun readCache(context: Context): Pair<String, List<Pick>>? = runCatching {
        val saved = JSONObject(cacheFile(context).readText())
        check(saved.getInt("version") == CACHE_VERSION)
        saved.getString("day") to saved.getJSONArray("picks").objects().map {
            Pick(
                it.getInt("id"), it.getBoolean("film"), it.getString("app"), it.getString("title"),
                it.getString("year"), it.getDouble("rating"), it.getString("art"),
                it.getJSONArray("genres").ints(), it.optString("netflix").ifEmpty { null },
            )
        }
    }.getOrNull()

    private fun writeCache(context: Context, day: String, picks: List<Pick>) {
        val saved = picks.map {
            JSONObject().put("id", it.tmdbId).put("film", it.isFilm).put("app", it.packageName).put("title", it.title)
                .put("year", it.year).put("rating", it.rating).put("art", it.artwork)
                .put("genres", JSONArray(it.genres)).put("netflix", it.netflixId.orEmpty())
        }
        cacheFile(context).writeText(JSONObject().put("version", CACHE_VERSION).put("day", day).put("picks", JSONArray(saved)).toString())
    }
}
