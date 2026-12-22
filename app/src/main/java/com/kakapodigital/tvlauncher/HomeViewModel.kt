package com.kakapodigital.tvlauncher

import android.app.Application
import android.util.Log
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.lifecycle.AndroidViewModel
import androidx.lifecycle.viewModelScope
import java.time.LocalDateTime
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

/** One card in the top carousel. A null [video] is the live TV card. */
data class HeroCard(val video: WatchNextItem?, val appName: String)

data class AppSection(val app: AppCard, val note: String?, val tiles: List<Tile>)

data class Home(val hero: List<HeroCard>, val sections: List<AppSection>, val needsPermission: Boolean)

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
        viewModelScope.launch { home = withContext(Dispatchers.IO) { load(canReadListings) } }
    }

    private fun load(canReadListings: Boolean): Home {
        val context = getApplication<Application>()
        // Keep the loaded banners unless an app has come or gone.
        val installed = Apps.installed(context)
        if (installed.map { it.packageName } != apps.map { it.packageName }) apps = installed

        val watching = if (canReadListings) attempt { WatchNext.read(context).jumpBackIn() }.orEmpty() else emptyList()
        val suggested = if (canReadListings) attempt { Suggestions.read(context) }.orEmpty() else emptyMap()

        return Home(
            hero = heroCards(watching, isLiveTvTime(LocalDateTime.now()), ::appName),
            sections = apps.map { app ->
                val suggestions = suggested[app.packageName].orEmpty()
                val inProgress = watching.filter { it.packageName == app.packageName }.map { it.toTile() }
                when {
                    suggestions.isNotEmpty() -> AppSection(app, "Suggested", suggestions)
                    inProgress.isNotEmpty() -> AppSection(app, "Keep watching", inProgress)
                    else -> AppSection(app, null, emptyList())
                }
            },
            needsPermission = !canReadListings,
        )
    }

    private fun WatchNextItem.toTile() = Tile(packageName, headline, subline, artwork, link.orEmpty())

    private fun <T> attempt(read: () -> T): T? =
        runCatching(read).onFailure { Log.w("Home", "Couldn't read the TV listings", it) }.getOrNull()

    private fun appName(packageName: String): String =
        apps.firstOrNull { it.packageName == packageName }?.name ?: runCatching {
            val pm = getApplication<Application>().packageManager
            pm.getApplicationLabel(pm.getApplicationInfo(packageName, 0)).toString()
        }.getOrDefault("")
}
