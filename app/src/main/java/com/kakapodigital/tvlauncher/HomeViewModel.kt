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

private const val MAX_POPULAR = 12

/** One card in the top carousel. A null [video] is the live TV card. */
data class HeroCard(val video: WatchNextItem?, val appName: String)

/** A row of the home screen. The app's own card leads it, unless it mixes several apps. */
data class Section(val key: String, val title: String, val note: String?, val app: AppCard?, val tiles: List<Tile>)

data class Home(val hero: List<HeroCard>, val sections: List<Section>, val needsPermission: Boolean, val usesTmdb: Boolean)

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
            sections = apps.map { app ->
                val inProgress = watching.filter { it.packageName == app.packageName }.map { it.toTile() }
                // An app's own suggestions know the viewer, so they beat what's merely popular.
                val own = suggested[app.packageName].orEmpty()
                val suggestions = own.ifEmpty { picks.filter { it.packageName == app.packageName }.take(MAX_POPULAR).map { it.toTile() } }
                val note = when {
                    own.isNotEmpty() -> "Suggested"
                    inProgress.isNotEmpty() && suggestions.isNotEmpty() -> "Keep watching, then popular"
                    inProgress.isNotEmpty() -> "Keep watching"
                    suggestions.isNotEmpty() -> "Popular"
                    else -> null
                }
                Section(app.packageName, app.name, note, app, if (own.isNotEmpty()) own else inProgress + suggestions)
            } + listOf("Suggested movies" to true, "Suggested TV shows" to false).map { (title, isFilm) ->
                Section(title, title, "On your services", null, mixForToday(picks, isFilm, LocalDate.now()).map { it.toTile() })
            }.filter { it.tiles.isNotEmpty() },
            needsPermission = !canReadListings,
            usesTmdb = picks.isNotEmpty(),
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
