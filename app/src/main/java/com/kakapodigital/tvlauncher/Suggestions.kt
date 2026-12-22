package com.kakapodigital.tvlauncher

import android.content.Context
import android.database.Cursor
import android.media.tv.TvContract

/** Something in an app's section that opens in that app. One from TMDB has a [pick] to look its link up with. */
data class Tile(val packageName: String, val title: String, val detail: String?, val artwork: String?, val link: String, val titleOnCard: Boolean = false, val badge: String? = null, val pick: Pick? = null)

/**
 * The shared rows apps publish for a TV home screen, in the order we want them. Others are ignored.
 * Disney+ publishes some too, but labels films and shows alike as clips, so they can't be told apart.
 */
private val WANTED_ROWS = mapOf(
    YOUTUBE_PACKAGE to listOf("Recommended for you", "Subscriptions"),
    SPOTIFY_PACKAGE to listOf("Spotify"),
)

private const val MAX_PER_APP = 20

/** Rows by app and name, flattened into one list per app, wanted rows only and without repeats. */
fun pickSuggestions(rows: Map<Pair<String, String>, List<Tile>>): Map<String, List<Tile>> =
    WANTED_ROWS.mapValues { (app, names) ->
        names.flatMap { rows[app to it].orEmpty() }.distinctBy { it.title }.take(MAX_PER_APP)
    }

object Suggestions {
    /** Like Watch Next, both tables are read whole: a selection throws without a system permission. */
    fun read(context: Context): Map<String, List<Tile>> {
        val resolver = context.contentResolver
        val rowNames = mutableMapOf<Long, Pair<String, String>>()
        resolver.query(TvContract.Channels.CONTENT_URI, null, null, null, null)?.use { c ->
            while (c.moveToNext()) {
                rowNames[c.long("_id") ?: continue] = (c.string("package_name") ?: continue) to (c.string("display_name") ?: continue)
            }
        }
        val rows = mutableMapOf<Pair<String, String>, MutableList<Tile>>()
        resolver.query(TvContract.PreviewPrograms.CONTENT_URI, null, null, null, null)?.use { c ->
            while (c.moveToNext()) {
                val row = rowNames[c.long("channel_id")] ?: continue
                rows.getOrPut(row) { mutableListOf() } += c.toTile(row.first) ?: continue
            }
        }
        return pickSuggestions(rows)
    }

    private fun Cursor.toTile(packageName: String): Tile? {
        return Tile(
            packageName = packageName,
            title = string("title")?.trim() ?: return null,
            // YouTube puts "Channel • 2d ago" here. Others put a whole synopsis, which won't fit.
            detail = string("short_description")?.takeIf { packageName == YOUTUBE_PACKAGE },
            artwork = string("poster_art_uri") ?: string("thumbnail_uri"),
            link = string("intent_uri") ?: return null,
        )
    }
}
