package com.kakapodigital.tvlauncher

import android.util.Log
import java.util.concurrent.ConcurrentHashMap
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext

private const val ID = "[0-9a-fA-F-]{36}"

/**
 * Picks out the link to a title in its own app from TMDB's page of places to watch it, in the form
 * that app's TV version accepts. Null if it isn't there.
 *
 * ThreeNow is missing because its TV app doesn't accept links.
 */
fun exactLink(page: String, packageName: String): String? {
    // Links are wrapped in tracking links, sometimes twice over, with the real one encoded inside.
    val text = page.replace("%25", "%").replace("%3A", ":").replace("%2F", "/")
    fun find(pattern: String) = Regex(pattern).find(text)?.groupValues?.get(1)
    return when (packageName) {
        "com.netflix.ninja" -> find("""netflix\.com/title/(\d+)""")?.let(::netflixTitle)
        "com.disney.disneyplus" -> find("""disneyplus\.com/(?:[a-z]{2}-[a-z]{2}/)?(browse/entity-$ID)""")
            ?.let { "https://www.disneyplus.com/$it" }
        "com.wbd.stream" -> find("""hbomax\.com/(?:[a-z]{2}/[a-z]{2}/)?((?:movie|show)/$ID)""")
            ?.let { "https://play.hbomax.com/$it" }
        TVNZ_PACKAGE -> find("""tvnz\.co\.nz/([A-Za-z0-9/_-]+)""")?.let { "https://www.tvnz.co.nz/$it" }
        else -> SERVICES.firstOrNull { it.packageName == packageName }?.site?.let { site ->
            // Untried on a TV. An app that doesn't take its own website's links is just opened instead.
            find("""((?:[\w-]+\.)*${Regex.escape(site)}/[^\s"'<>&?]+)""")?.let { "https://$it" }
        }
    }
}

private fun netflixTitle(id: String): String =
    // Already running, Netflix may only come to the front, so it's restarted on the title.
    // Source 30 is how a TV home screen says the link came from it.
    "intent://www.netflix.com/title/$id#Intent;scheme=https;launchFlags=0x10008000;" +
        "component=com.netflix.ninja/.MainActivity;S.source=30;end"

/** A link that will still work later. The ones Netflix shares expire, but have the title's id inside. */
fun lastingLink(packageName: String, link: String): String {
    if (packageName != "com.netflix.ninja") return link
    return Regex("(?:%26|%3D|[?&=])m(?:%3D|=)(\\d+)").find(link)?.let { netflixTitle(it.groupValues[1]) } ?: link
}

/** Finds where a suggestion or search result really lives. Only asked for once a title is chosen. */
object TitleLinks {
    private val pages = ConcurrentHashMap<String, String>()

    /** The title itself if we can find it, otherwise a search for it, otherwise null for just the app. */
    suspend fun find(pick: Pick, country: String): String? {
        if (pick.packageName == "com.mediaworks.android.tv") return null
        val title = "${if (pick.isFilm) "movie" else "tv"}/${pick.tmdbId}"
        val page = pages[country + title] ?: withContext(Dispatchers.IO) {
            runCatching { Popular.get("https://www.themoviedb.org/$title/watch?locale=$country", timeout = 5_000) }
                .onFailure { Log.w("TitleLinks", "Couldn't look up $title", it) }
                .getOrNull()
        }?.also { pages[country + title] = it }
        return page?.let { exactLink(it, pick.packageName) } ?: pick.searchLink()
    }
}
