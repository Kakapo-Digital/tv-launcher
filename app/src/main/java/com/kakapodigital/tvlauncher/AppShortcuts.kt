package com.kakapodigital.tvlauncher

import android.content.Context
import android.util.Log
import java.time.DayOfWeek
import java.time.LocalDateTime
import java.time.LocalTime
import org.json.JSONArray
import org.json.JSONObject

/**
 * A place in an app that people can add to their home screen: a live channel, or anything else with
 * a link. They come from the files in assets/shortcuts, one for each app. CONTRIBUTING.md explains
 * how to write one.
 */
data class AppShortcut(
    val packageName: String,
    val id: String,
    val name: String,
    val isLive: Boolean,
    /** One for each language or country it comes in, or just one without a name. */
    val variants: List<Variant>,
    val isStarter: Boolean,
    val leads: List<Times>,
) {
    fun button(variant: Variant) = QuickButton(
        id = if (variant.id == null) id else "$id/${variant.id}",
        tile = Tile(packageName, name, variant.name ?: "Watch live now".takeIf { isLive }, artwork = null, link = variant.link),
        kind = if (isLive) ButtonKind.Live else ButtonKind.Link,
        leads = leads,
    )

    fun buttons() = variants.map(::button)
}

data class Variant(
    val id: String?,
    val name: String?,
    val link: String,
    /** The countries it works in. Empty means everywhere. */
    val onlyIn: Set<String> = emptySet(),
    /** Who it's meant for, which decides the order they're offered in. */
    val countries: Set<String> = emptySet(),
    val languages: Set<String> = emptySet(),
)

/** When a shortcut goes first in the top carousel. No days means every day, and no end means midnight. */
data class Times(val days: Set<DayOfWeek>, val from: LocalTime, val to: LocalTime?) {
    fun includes(now: LocalDateTime) =
        (days.isEmpty() || now.dayOfWeek in days) && now.toLocalTime() >= from && (to == null || now.toLocalTime() < to)
}

/** What works in [country], with the variants that suit the viewer best first. A null country hides nothing. */
fun List<AppShortcut>.suitedTo(country: String?, language: String): List<AppShortcut> = mapNotNull { shortcut ->
    val variants = shortcut.variants
        .filter { country == null || it.onlyIn.isEmpty() || country in it.onlyIn }
        .sortedByDescending { (if (country in it.countries) 2 else 0) + (if (language in it.languages) 1 else 0) }
    if (variants.isEmpty()) null else shortcut.copy(variants = variants)
}

fun parseShortcuts(packageName: String, file: String): List<AppShortcut> =
    JSONObject(file).getJSONArray("shortcuts").objects().map { json ->
        val onlyIn = json.strings("onlyIn")
        AppShortcut(
            packageName = packageName,
            id = json.getString("id"),
            name = json.getString("name"),
            isLive = json.optBoolean("live"),
            variants = json.optJSONArray("variants")?.objects()?.map {
                Variant(
                    it.getString("id"), it.getString("name"), it.getString("link"),
                    it.strings("onlyIn").ifEmpty { onlyIn }, it.strings("countries"), it.strings("languages"),
                )
            } ?: listOf(Variant(null, null, json.getString("link"), onlyIn)),
            isStarter = json.optBoolean("starter"),
            leads = json.optJSONArray("leads")?.objects().orEmpty().map { times ->
                Times(
                    times.strings("days").map(DayOfWeek::valueOf).toSet(),
                    LocalTime.parse(times.getString("from")),
                    if (times.has("to")) LocalTime.parse(times.getString("to")) else null,
                )
            },
        )
    }

private fun JSONObject.strings(key: String): Set<String> =
    optJSONArray(key)?.let { array: JSONArray -> List(array.length()) { array.getString(it) } }.orEmpty().toSet()

object AppShortcuts {
    private const val FOLDER = "shortcuts"

    @Volatile private var inMemory: List<AppShortcut>? = null

    /** Every shortcut for every app, installed or not. */
    fun all(context: Context): List<AppShortcut> = inMemory ?: context.assets.list(FOLDER).orEmpty().flatMap { name ->
        // One bad file shouldn't cost people the rest.
        runCatching { parseShortcuts(name.removeSuffix(".json"), context.assets.open("$FOLDER/$name").bufferedReader().use { it.readText() }) }
            .onFailure { Log.w("AppShortcuts", "Couldn't read $name", it) }
            .getOrDefault(emptyList())
    }.also { inMemory = it }
}
