package com.kakapodigital.tvlauncher

import android.content.Context
import android.util.Log
import java.time.LocalDateTime
import org.json.JSONArray
import org.json.JSONObject

/** [Live] and [Link] come from the app's shortcuts, while [Pinned] ones are movies and shows. */
enum class ButtonKind { Live, Link, Pinned }

/**
 * A card that opens one place in an app: one of its shortcuts, or a movie or show someone pinned. It
 * sits beside the app in its section, and [onTop] puts it in the top carousel as well. During its
 * [leads] times it goes first there.
 */
data class QuickButton(
    val id: String,
    val tile: Tile,
    val onTop: Boolean = false,
    val kind: ButtonKind = ButtonKind.Pinned,
    val leads: List<Times> = emptyList(),
)

/** What a new install starts with. */
fun firstButtons(shortcuts: List<AppShortcut>): List<QuickButton> =
    shortcuts.filter { it.isStarter }.map { it.button(it.variants.first()).copy(onTop = true) }

/** Whether this one leads the top carousel right now. */
fun QuickButton.leadsAt(now: LocalDateTime): Boolean = leads.any { it.includes(now) }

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
            // Shortcuts are looked up again each time, so that a corrected link reaches everyone.
            if (button.kind == ButtonKind.Pinned) put("tile", button.tile.toJson())
        }
    },
).toString()

fun readButtons(saved: String, shortcuts: List<AppShortcut>): List<QuickButton> = JSONArray(saved).objects().mapNotNull { json ->
    val id = json.getString("id")
    val button = shortcuts.flatMap { it.buttons() }.firstOrNull { it.id == id } ?: json.optJSONObject("tile")?.let { QuickButton(id, it.toTile()) }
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

    /** Saved shortcuts are found among [all] of them. New installs start with those [suited] to the viewer. */
    fun load(context: Context, all: List<AppShortcut>, suited: List<AppShortcut>): List<QuickButton> {
        val saved = preferences(context).getString(BUTTONS, null) ?: return firstButtons(suited)
        return runCatching { readButtons(saved, all) }
            .onFailure { Log.w("QuickButtons", "Couldn't read the saved buttons", it) }
            .getOrDefault(firstButtons(suited))
    }

    fun save(context: Context, buttons: List<QuickButton>) =
        preferences(context).edit().putString(BUTTONS, writeButtons(buttons)).apply()

    private fun preferences(context: Context) = context.getSharedPreferences(PREFERENCES, Context.MODE_PRIVATE)
}
