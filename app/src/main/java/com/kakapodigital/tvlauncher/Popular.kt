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
)

private const val ROW_SIZE = 20

/** Pages of 20 fetched per service, so that each genre has something in it. */
private const val PAGES = 3

/** The unfiltered row only mixes this many of each service's most popular. */
private const val TOP = 20

/** A genre with fewer titles than this isn't worth offering. */
private const val MIN_IN_GENRE = 4

/** Goes up when the saved format changes, so an old file is ignored. */
private const val CACHE_VERSION = 3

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

/**
 * Only what's on these services, each title once. Repeats are dropped after the other services are,
 * so a title on two services isn't lost when only the second is wanted.
 */
fun playable(picks: List<Pick>, services: Set<String>): List<Pick> =
    picks.filter { it.packageName in services }.distinctBy { it.isFilm to it.tmdbId }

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

/** A search for the title in its own app, for the two that take one. */
fun Pick.searchLink(): String? = when (packageName) {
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

    fun hasCache(context: Context): Boolean = cacheFile(context).exists()

    fun cached(context: Context, country: String): List<Pick> =
        readCache(context)?.takeIf { countryOf(it.first) == country }?.second.orEmpty()

    /** Today's picks, or the last ones we have for this country if TMDB can't be reached. */
    fun load(context: Context, country: String, services: List<Service>): List<Pick> {
        if (BuildConfig.TMDB_TOKEN.isEmpty() || services.isEmpty()) return emptyList()
        val cache = readCache(context)
        val wanted = listOf(LocalDate.now(), country, services.map { it.packageName }.sorted().joinToString(",")).joinToString("|")
        if (cache?.first == wanted) return cache.second
        return runCatching { fetch(country, services).also { if (it.isNotEmpty()) writeCache(context, wanted, it) } }
            .onFailure { Log.w("Popular", "Couldn't fetch from TMDB", it) }
            .getOrNull()?.takeIf { it.isNotEmpty() } ?: cached(context, country)
    }

    /** What was fetched is saved as day|country|services. Before there was a choice it was only the day. */
    private fun countryOf(fetched: String) = fetched.split("|").getOrNull(1) ?: "NZ"

    private fun fetch(country: String, services: List<Service>): List<Pick> {
        val pool = Executors.newFixedThreadPool(4)
        try {
            return services.flatMap { service -> listOf(true, false).map { service to it } }
                .flatMap { (service, isFilm) -> (1..PAGES).map { page -> pool.submit(Callable { discover(country, service, isFilm, page) }) } }
                .flatMap { it.get() }
        } finally {
            pool.shutdown()
        }
    }

    private fun discover(country: String, service: Service, isFilm: Boolean, page: Int): List<Pick> {
        val path = "/discover/${if (isFilm) "movie" else "tv"}" +
            "?watch_region=$country&with_watch_providers=${service.providers.joinToString("%7C")}" +
            // Included with the service or free. Leaves out anything to rent or buy.
            "&with_watch_monetization_types=flatrate%7Cfree%7Cads" +
            "&vote_average.gte=6.5&vote_count.gte=${service.minVotes}" +
            "&without_genres=$NEWS_AND_TALK&sort_by=popularity.desc&language=en-NZ&page=$page"
        return parsePicks(tmdb(path), service.packageName, isFilm)
    }

    fun tmdb(path: String): String = get("https://api.themoviedb.org/3$path", "Bearer ${BuildConfig.TMDB_TOKEN}")

    fun get(url: String, authorization: String? = null, timeout: Int = 12_000): String {
        val connection = URL(url).openConnection() as HttpURLConnection
        connection.connectTimeout = timeout
        connection.readTimeout = timeout
        connection.setRequestProperty("User-Agent", "tv-launcher")
        authorization?.let { connection.setRequestProperty("Authorization", it) }
        try {
            if (connection.responseCode != 200) throw IOException("${connection.url.host} answered ${connection.responseCode}")
            return connection.inputStream.bufferedReader().readText()
        } finally {
            connection.disconnect()
        }
    }

    /** What's in the file, so that going home doesn't read it all again. */
    @Volatile private var inMemory: Pair<String, List<Pick>>? = null

    private fun readCache(context: Context): Pair<String, List<Pick>>? = inMemory ?: runCatching {
        val saved = JSONObject(cacheFile(context).readText())
        check(saved.getInt("version") == CACHE_VERSION)
        (if (saved.has("fetched")) saved.getString("fetched") else saved.getString("day")) to saved.getJSONArray("picks").objects().map {
            Pick(
                it.getInt("id"), it.getBoolean("film"), it.getString("app"), it.getString("title"),
                it.getString("year"), it.getDouble("rating"), it.getString("art"),
                it.getJSONArray("genres").ints(),
            )
        }
    }.getOrNull()?.also { inMemory = it }

    private fun writeCache(context: Context, fetched: String, picks: List<Pick>) {
        inMemory = fetched to picks
        val saved = picks.map {
            JSONObject().put("id", it.tmdbId).put("film", it.isFilm).put("app", it.packageName).put("title", it.title)
                .put("year", it.year).put("rating", it.rating).put("art", it.artwork)
                .put("genres", JSONArray(it.genres))
        }
        val file = JSONObject().put("version", CACHE_VERSION).put("fetched", fetched).put("picks", JSONArray(saved))
        cacheFile(context).writeText(file.toString())
    }
}
