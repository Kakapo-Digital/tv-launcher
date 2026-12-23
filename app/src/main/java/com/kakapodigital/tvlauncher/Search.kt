package com.kakapodigital.tvlauncher

import java.util.concurrent.ConcurrentHashMap
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.async
import kotlinx.coroutines.awaitAll
import kotlinx.coroutines.coroutineScope
import org.json.JSONObject

/** Films and shows matching a search. TMDB mixes people in too, which are left out. */
fun parseMatches(response: String): List<Pick> =
    JSONObject(response).getJSONArray("results").objects()
        .filter { it.optString("media_type") in setOf("movie", "tv") }
        .map { it.toPick(packageName = "", isFilm = it.getString("media_type") == "movie") }

/** Which of our services have a title in [country], included or free. Anything to rent or buy is ignored. */
fun parseServices(response: String, country: String): List<String> {
    val offers = JSONObject(response).getJSONObject("results").optJSONObject(country) ?: return emptyList()
    val ids = listOf("flatrate", "free", "ads")
        .flatMap { offers.optJSONArray(it)?.objects().orEmpty() }
        .map { it.getInt("provider_id") }.toSet()
    return servicesIn(country, ids).map { it.packageName }
}

/** Looks a title up across every service at once. */
object Search {
    val available get() = BuildConfig.TMDB_TOKEN.isNotEmpty()

    private val lookups = Dispatchers.IO.limitedParallelism(8)

    /** Where each title can be watched. Searching as you type asks about the same ones repeatedly. */
    private val services = ConcurrentHashMap<String, List<String>>()

    /** Best match first. A title on two services is there twice, so either is one press away. */
    suspend fun find(query: String, country: String, wanted: Set<String>): List<Pick> = coroutineScope {
        val matches = async(lookups) { parseMatches(Popular.tmdb("/search/multi?language=en-NZ&query=${encode(query)}")) }.await()
        matches.map { match ->
            async(lookups) {
                val title = "/${if (match.isFilm) "movie" else "tv"}/${match.tmdbId}"
                services.getOrPut(country + title) { parseServices(Popular.tmdb("$title/watch/providers"), country) }
                    .filter { it in wanted }
                    .map { match.copy(packageName = it) }
            }
        }.awaitAll().flatten()
    }
}
