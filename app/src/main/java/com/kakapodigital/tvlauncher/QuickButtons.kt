package com.kakapodigital.tvlauncher

import android.content.Context
import android.util.Log
import java.time.LocalDateTime
import org.json.JSONArray
import org.json.JSONObject

const val TVNZ_PACKAGE = "nz.co.tvnz.ondemand.tv"

/**
 * A card that opens one place in an app: a live channel, or a movie or show someone pinned. It sits
 * beside the app in its section, and [onTop] puts it in the top carousel as well.
 */
data class QuickButton(val id: String, val tile: Tile, val onTop: Boolean = false, val isLive: Boolean = false)

private fun channel(id: String, name: String, packageName: String, link: String, onTop: Boolean = false) =
    QuickButton(id, Tile(packageName, name, "Watch live now", artwork = null, link = link), onTop, isLive = true)

/**
 * Buttons anyone can add, by holding OK on the app. The links are where each service's own website
 * plays the channel (checked 23 Dec 2026). The id is what gets saved, so don't change it.
 */
val READY_MADE = listOf(
    channel("tvnz-1", "TVNZ 1", TVNZ_PACKAGE, "https://www.tvnz.co.nz/player/channel/tvnz-1", onTop = true),
    channel("tvnz-2", "TVNZ 2", TVNZ_PACKAGE, "https://www.tvnz.co.nz/player/channel/tvnz-2"),
    channel("tvnz-duke", "DUKE", TVNZ_PACKAGE, "https://www.tvnz.co.nz/player/channel/tvnz-duke"),
)

/** What a new install starts with. */
val FIRST_BUTTONS = READY_MADE.take(1)

/** Whether this one leads the top carousel right now. */
fun QuickButton.leadsAt(now: LocalDateTime): Boolean = id == "tvnz-1" && isLiveTvTime(now)

/** The same for a title wherever it turns up, so that a pinned one is recognised in any row. */
fun buttonId(packageName: String, title: String) = "$packageName|${title.lowercase()}"

fun Tile.toButton(onTop: Boolean) =
    QuickButton(buttonId(packageName, title), copy(link = lastingLink(packageName, link), badge = null), onTop)

/**
 * A pinned show opens where the viewer is up to, if its app says. Otherwise it opens whatever was
 * pinned, which for a show from Keep watching is the episode it was at then.
 */
fun QuickButton.upToDate(watching: List<WatchNextItem>): QuickButton {
    val current = watching.firstOrNull { buttonId(it.packageName, it.headline) == id && !it.link.isNullOrEmpty() } ?: return this
    return copy(tile = tile.copy(detail = current.subline, link = current.link.orEmpty(), pick = null))
}

fun writeButtons(buttons: List<QuickButton>): String = JSONArray(
    buttons.map { button ->
        JSONObject().put("id", button.id).put("onTop", button.onTop).apply {
            // Ready-made ones come from the list above, so that a corrected link reaches everyone.
            if (READY_MADE.none { it.id == button.id }) put("tile", button.tile.toJson())
        }
    },
).toString()

fun readButtons(saved: String): List<QuickButton> = JSONArray(saved).objects().mapNotNull { json ->
    val id = json.getString("id")
    val button = READY_MADE.firstOrNull { it.id == id } ?: json.optJSONObject("tile")?.let { QuickButton(id, it.toTile()) }
    button?.copy(onTop = json.getBoolean("onTop"))
}

private fun Tile.toJson() = JSONObject()
    .put("app", packageName).put("title", title).put("detail", detail).put("artwork", artwork).put("link", link)
    .put("titleOnCard", titleOnCard).put("tmdb", pick?.tmdbId).put("film", pick?.isFilm)

private fun JSONObject.toTile(): Tile {
    val app = getString("app")
    val title = getString("title")
    val artwork = if (has("artwork")) getString("artwork") else null
    return Tile(
        packageName = app,
        title = title,
        detail = if (has("detail")) getString("detail") else null,
        artwork = artwork,
        link = getString("link"),
        titleOnCard = getBoolean("titleOnCard"),
        pick = if (has("tmdb")) Pick(getInt("tmdb"), getBoolean("film"), app, title, "", 0.0, artwork.orEmpty()) else null,
    )
}

object QuickButtons {
    private const val PREFERENCES = "quick_buttons"
    private const val BUTTONS = "buttons"

    fun load(context: Context): List<QuickButton> {
        val saved = preferences(context).getString(BUTTONS, null) ?: return FIRST_BUTTONS
        return runCatching { readButtons(saved) }
            .onFailure { Log.w("QuickButtons", "Couldn't read the saved buttons", it) }
            .getOrDefault(FIRST_BUTTONS)
    }

    fun save(context: Context, buttons: List<QuickButton>) =
        preferences(context).edit().putString(BUTTONS, writeButtons(buttons)).apply()

    private fun preferences(context: Context) = context.getSharedPreferences(PREFERENCES, Context.MODE_PRIVATE)
}
