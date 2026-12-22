package com.kakapodigital.tvlauncher

import android.app.Application
import android.util.Log
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.lifecycle.AndroidViewModel
import androidx.lifecycle.viewModelScope
import java.time.LocalDate
import java.time.LocalDateTime
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

/** One card in the top carousel. A null [video] is the live TV card. */
data class HeroCard(val video: WatchNextItem?, val appName: String)

data class TileRow(val label: String, val tiles: List<Tile>)

/** An app and its videos. Up and down swaps between [rows] once you're in among the videos. */
data class AppSection(val app: AppCard, val rows: List<TileRow>)

/** Suggestions from every service, with one row for each genre. */
data class GenreSection(val title: String, val genres: List<TileRow>)

/**
 * The rows an app offers, best first. YouTube is for finding something new, the rest for carrying
 * on. An app's own suggestions know the viewer, so [popularShows] and [popularFilms] only stand in
 * when it has none.
 */
fun appRows(
    packageName: String,
    keepWatching: List<Tile>,
    suggested: List<Tile>,
    popularShows: List<Tile>,
    popularFilms: List<Tile>,
): List<TileRow> {
    val watching = listOf(TileRow("Keep watching", keepWatching))
    val suggestions = if (suggested.isNotEmpty()) {
        listOf(TileRow("Suggested", suggested))
    } else {
        listOf(TileRow("Suggested TV shows", popularShows), TileRow("Suggested movies", popularFilms))
    }
    return (if (packageName == YOUTUBE_PACKAGE) suggestions + watching else watching + suggestions).filter { it.tiles.isNotEmpty() }
}

data class Home(
    val hero: List<HeroCard>,
    val apps: List<AppSection>,
    val suggested: List<GenreSection>,
    val needsPermission: Boolean,
)

/**
 * Live TV opens the carousel at live TV times. Otherwise it goes last, and since the carousel
 * loops, that leaves it one press to the left of the start.
 */
fun heroCards(watching: List<WatchNextItem>, liveFirst: Boolean, appName: (String) -> String): List<HeroCard> {
    val live = listOf(HeroCard(null, "TVNZ+"))
    val videos = watching.map { HeroCard(it, appName(it.packageName)) }
    return if (liveFirst) live + videos else videos + live
}

class HomeViewModel(app: Application) : AndroidViewModel(app) {
    var home by mutableStateOf<Home?>(null)
        private set

    private var apps: List<AppCard> = emptyList()

    /** Runs each time the home screen comes back, so it reflects what was just watched. */
    fun refresh(canReadListings: Boolean) {
        viewModelScope.launch {
            // Show what we have straight away, then add today's picks if they need fetching.
            val saved = withContext(Dispatchers.IO) { Popular.cached(getApplication()) }
            home = withContext(Dispatchers.IO) { load(canReadListings, saved) }
            val today = withContext(Dispatchers.IO) { Popular.load(getApplication()) }
            if (today != saved) home = withContext(Dispatchers.IO) { load(canReadListings, today) }
        }
    }

    private fun load(canReadListings: Boolean, popular: List<Pick>): Home {
        val context = getApplication<Application>()
        // Keep the loaded banners unless an app has come or gone.
        val installed = Apps.installed(context)
        if (installed.map { it.packageName } != apps.map { it.packageName }) apps = installed

        val watching = if (canReadListings) attempt { WatchNext.read(context).jumpBackIn() }.orEmpty() else emptyList()
        val suggested = if (canReadListings) attempt { Suggestions.read(context) }.orEmpty() else emptyMap()

        val started = watching.map { it.headline.lowercase() }.toSet()
        val picks = popular.filter { pick -> pick.title.lowercase() !in started && apps.any { it.packageName == pick.packageName } }

        return Home(
            hero = heroCards(watching, isLiveTvTime(LocalDateTime.now()), ::appName),
            apps = apps.map { app ->
                val inProgress = watching.filter { it.packageName == app.packageName }.map { it.toTile() }
                fun popular(isFilm: Boolean) = popularOn(app.packageName, picks, isFilm, LocalDate.now()).map { it.toTile() }
                AppSection(
                    app,
                    appRows(app.packageName, inProgress, suggested[app.packageName].orEmpty(), popular(isFilm = false), popular(isFilm = true)),
                )
            },
            suggested = listOf("Suggested movies" to true, "Suggested TV shows" to false).map { (title, isFilm) ->
                GenreSection(title, picksByGenre(picks, isFilm, LocalDate.now()).map { (genre, found) -> TileRow(genre, found.map { it.toTile() }) })
            }.filter { it.genres.isNotEmpty() },
            needsPermission = !canReadListings,
        )
    }

    private fun Pick.toTile() = Tile(
        packageName = packageName,
        title = title,
        detail = listOf(appName(packageName), year, "★ %.1f".format(rating)).filter { it.isNotEmpty() }.joinToString(" · "),
        artwork = artwork,
        link = link().orEmpty(),
        titleOnCard = true,
    )

    private fun WatchNextItem.toTile() = Tile(packageName, headline, subline, artwork, link.orEmpty())

    private fun <T> attempt(read: () -> T): T? =
        runCatching(read).onFailure { Log.w("Home", "Couldn't read the TV listings", it) }.getOrNull()

    private fun appName(packageName: String): String =
        apps.firstOrNull { it.packageName == packageName }?.name ?: runCatching {
            val pm = getApplication<Application>().packageManager
            pm.getApplicationLabel(pm.getApplicationInfo(packageName, 0)).toString()
        }.getOrDefault("")
}
