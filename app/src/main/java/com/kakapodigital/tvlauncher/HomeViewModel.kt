package com.kakapodigital.tvlauncher

import android.app.Application
import android.util.Log
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.lifecycle.AndroidViewModel
import androidx.lifecycle.viewModelScope
import java.io.IOException
import java.time.LocalDate
import java.time.LocalDateTime
import java.util.Locale
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import org.json.JSONException

/** One card in the top carousel. */
sealed interface HeroCard {
    val tile: Tile

    data class Video(val video: WatchNextItem, val appName: String) : HeroCard {
        override val tile get() = video.toTile()
    }

    data class Button(val button: QuickButton) : HeroCard {
        override val tile get() = button.tile
    }
}

data class TileRow(val label: String, val tiles: List<Tile>)

sealed interface HomeSection

/** An app and its videos. Up and down swaps between [rows] once you're in among the videos. */
data class AppSection(
    val app: AppCard,
    val buttons: List<QuickButton>,
    val rows: List<TileRow>,
    /** The ones that could be added. */
    val shortcuts: List<AppShortcut>,
) : HomeSection

/** Suggestions from every service, with one row for each genre. */
data class GenreSection(val title: String, val genres: List<TileRow>) : HomeSection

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
    val sections: List<HomeSection>,
    val usesTmdb: Boolean,
    /** Every one there is, including those of apps not on the home screen. */
    val buttons: List<QuickButton>,
    val needsPermission: Boolean,
)

/**
 * Pinned titles come first, after anything whose time it is. Other live channels go last,
 * and since the carousel loops, that leaves them one press to the left of the start.
 */
fun heroCards(
    watching: List<WatchNextItem>,
    buttons: List<QuickButton>,
    leadsNow: (QuickButton) -> Boolean,
    appName: (String) -> String,
): List<HeroCard> {
    val (leading, rest) = buttons.filter { it.onTop }.partition(leadsNow)
    val (other, pinned) = rest.partition { it.kind == ButtonKind.Live }
    val pinnedIds = pinned.map { it.id }
    val videos = watching.filter { buttonId(it.packageName, it.headline) !in pinnedIds }.map { HeroCard.Video(it, appName(it.packageName)) }
    return (leading + pinned).map { HeroCard.Button(it) } + videos + other.map { HeroCard.Button(it) }
}

fun WatchNextItem.toTile() = Tile(packageName, headline, subline, artwork, link.orEmpty())

sealed interface SearchResults {
    data object None : SearchResults
    data object Searching : SearchResults
    data object Failed : SearchResults
    data class Found(val query: String, val tiles: List<Tile>) : SearchResults
}

class HomeViewModel(app: Application) : AndroidViewModel(app) {
    var home by mutableStateOf<Home?>(null)
        private set

    private var sections: List<String> = emptyList()
    private var apps: List<AppCard> = emptyList()

    /** Goes up by one each time the page should return to the top. */
    var topTrips by mutableIntStateOf(0)
        private set

    fun goToTop() {
        setup = null
        search("")
        topTrips++
    }

    private var canReadListings = false
    private var refreshing: Job? = null

    /** Where to suggest and search for. Null until it's been chosen. */
    var country by mutableStateOf<String?>(null)
        private set

    /** The setup screen that's open, if any. It opens by itself once, the first time. */
    var setup by mutableStateOf<SetupStep?>(null)
    private var asked = false

    /** The streaming services that are on. */
    private var services: List<Service> = emptyList()

    fun chooseCountry(code: String) {
        val context = getApplication<Application>()
        val firstTime = country == null
        Choices.saveCountry(context, code)
        country = code
        setup = SetupStep.Services
        viewModelScope.launch {
            // Start with every service that's already on the TV.
            if (firstTime) withContext(Dispatchers.IO) {
                Choices.available(context, code)?.filter { Apps.card(context, it.packageName) != null }?.forEach { Choices.turnOn(context, it) }
            }
            reload()
        }
    }

    fun turnService(service: Service, on: Boolean) {
        if (on) Choices.turnOn(getApplication(), service) else Choices.turnOff(getApplication(), service)
        reload()
    }

    /** Runs each time the home screen comes back, so it reflects what was just watched. */
    fun refresh(canReadListings: Boolean) {
        this.canReadListings = canReadListings
        refreshing?.cancel()
        refreshing = viewModelScope.launch {
            // Show what we have straight away, then add today's picks if they need fetching.
            country = withContext(Dispatchers.IO) { Choices.country(getApplication()) }
            if (country == null && Search.available && !asked) {
                asked = true
                setup = SetupStep.Country
            }
            val saved = withContext(Dispatchers.IO) { country?.let { Popular.cached(getApplication(), it) }.orEmpty() }
            home = withContext(Dispatchers.IO) { load(canReadListings, saved) }
            val today = withContext(Dispatchers.IO) { country?.let { Popular.load(getApplication(), it, services) }.orEmpty() }
            if (today != saved) home = withContext(Dispatchers.IO) { load(canReadListings, today) }
        }
    }

    fun changeButtons(buttons: List<QuickButton>) {
        QuickButtons.save(getApplication(), buttons)
        reload()
    }

    /** After the home screen has been edited. */
    fun reload() = refresh(canReadListings)

    var searchResults by mutableStateOf<SearchResults>(SearchResults.None)
        private set

    private var searching: Job? = null

    /** Called on every letter, so it waits for a pause in the typing. */
    fun search(text: String) {
        searching?.cancel()
        val query = text.trim()
        if (query.length < 2) {
            searchResults = SearchResults.None
            return
        }
        searching = viewModelScope.launch {
            delay(350)
            if (searchResults !is SearchResults.Found) searchResults = SearchResults.Searching
            try {
                val picks = Search.find(query, country.orEmpty(), services.map { it.packageName }.toSet())
                searchResults = SearchResults.Found(query, picks.map { it.toResult() })
            } catch (e: IOException) {
                Log.w("Home", "Couldn't search", e)
                searchResults = SearchResults.Failed
            } catch (e: JSONException) {
                Log.w("Home", "Couldn't read the search results", e)
                searchResults = SearchResults.Failed
            }
        }
    }

    /** The services search covers, for its opening message. */
    fun searchedServices(): String = apps.filter { app -> services.any { it.packageName == app.packageName } }
        .map { it.name }
        .let { if (it.size < 2) it.joinToString() else it.dropLast(1).joinToString() + " or " + it.last() }

    private fun Pick.toResult() = toTile().copy(
        detail = listOf(if (isFilm) "Movie" else "TV show", year, if (rating > 0) "★ %.1f".format(rating) else "")
            .filter { it.isNotEmpty() }.joinToString(" · "),
        badge = appName(packageName),
    )

    private fun load(canReadListings: Boolean, popular: List<Pick>): Home {
        val context = getApplication<Application>()
        // Keep the loaded banners unless something has come, gone or moved.
        val chosen = Apps.sections(context)
        if (chosen != sections) {
            apps = chosen.mapNotNull { Apps.card(context, it) }
            sections = chosen
        }

        services = Choices.active(context, chosen)

        val watching = if (canReadListings) attempt { WatchNext.read(context).jumpBackIn() }.orEmpty() else emptyList()
        val suggested = if (canReadListings) attempt { Suggestions.read(context) }.orEmpty() else emptyMap()

        val everyShortcut = AppShortcuts.all(context)
        val shortcuts = everyShortcut.suitedTo(country ?: Choices.likelyCountry(context), Locale.getDefault().language)
        val allButtons = QuickButtons.load(context, everyShortcut, shortcuts)
        val buttons = allButtons.filter { button -> apps.any { it.packageName == button.tile.packageName } }.map { it.upToDate(watching) }

        val started = watching.map { it.headline.lowercase() }.toSet()
        val picks = playable(popular, services.map { it.packageName }.toSet()).filter { it.title.lowercase() !in started }

        return Home(
            hero = heroCards(watching, buttons, { it.leadsAt(LocalDateTime.now()) }, ::appName),
            sections = sections.mapNotNull { id ->
                when (id) {
                    SUGGESTED_FILMS -> genreSection("Suggested movies", picks, isFilm = true)
                    SUGGESTED_SHOWS -> genreSection("Suggested TV shows", picks, isFilm = false)
                    else -> apps.firstOrNull { it.packageName == id }?.let { app ->
                        val pinned = buttons.filter { it.tile.packageName == id }
                        // Pinned titles are already there, beside the app.
                        fun List<Tile>.others() = filter { tile -> pinned.none { it.id == buttonId(id, tile.title) } }
                        fun popular(isFilm: Boolean) = popularOn(id, picks, isFilm, LocalDate.now()).map { it.toTile() }.others()
                        val inProgress = watching.filter { it.packageName == id }.map { it.toTile() }.others()
                        val rows = appRows(id, inProgress, suggested[id].orEmpty().others(), popular(isFilm = false), popular(isFilm = true))
                        AppSection(app, pinned, rows, shortcuts.filter { it.packageName == id })
                    }
                }
            },
            usesTmdb = picks.isNotEmpty(),
            buttons = allButtons,
            needsPermission = !canReadListings,
        )
    }

    /** Null if there's nothing to suggest. */
    private fun genreSection(title: String, picks: List<Pick>, isFilm: Boolean): GenreSection? =
        picksByGenre(picks, isFilm, LocalDate.now()).map { (genre, found) -> TileRow(genre, found.map { it.toTile() }) }
            .takeIf { it.isNotEmpty() }?.let { GenreSection(title, it) }

    private fun Pick.toTile() = Tile(
        packageName = packageName,
        title = title,
        detail = listOf(appName(packageName), year, "★ %.1f".format(rating)).filter { it.isNotEmpty() }.joinToString(" · "),
        artwork = artwork.ifEmpty { null },
        link = "",
        pick = this,
        titleOnCard = true,
    )

    private fun <T> attempt(read: () -> T): T? =
        runCatching(read).onFailure { Log.w("Home", "Couldn't read the TV listings", it) }.getOrNull()

    private fun appName(packageName: String): String =
        apps.firstOrNull { it.packageName == packageName }?.name ?: runCatching {
            val pm = getApplication<Application>().packageManager
            pm.getApplicationLabel(pm.getApplicationInfo(packageName, 0)).toString()
        }.getOrDefault("")
}
