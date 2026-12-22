package com.kakapodigital.tvlauncher

import android.content.Context
import android.database.Cursor
import android.media.tv.TvContract
import android.net.Uri

const val READ_TV_LISTINGS = "android.permission.READ_TV_LISTINGS"

data class WatchNextItem(
    val packageName: String,
    val title: String,
    val episodeTitle: String?,
    val positionMs: Long,
    val durationMs: Long,
    val lastEngagedAt: Long,
    val link: String?,
    val artwork: String?,
    val isFilm: Boolean = false,
) {
    /** 0..1, or null when the app didn't publish a usable position and duration. */
    val progress: Float?
        get() = if (durationMs > 0 && positionMs >= 0) {
            (positionMs.toFloat() / durationMs).coerceIn(0f, 1f)
        } else {
            null
        }

    /** TVNZ puts "Season 22, Episode 8" where the title belongs, and the name in the episode title. */
    private val titlesSwapped get() = episodeTitle != null && SEASON_EPISODE.matches(title.trim())

    val headline: String get() = (if (titlesSwapped) episodeTitle!! else title).trim()

    val subline: String?
        get() = (if (titlesSwapped) title else episodeTitle)?.trim()?.takeIf { it != headline }

    /** TVNZ leaves behind old entries whose link is only a path, which nothing can open. */
    val canOpen: Boolean get() = link != null && "://" in link
}

private val SEASON_EPISODE = Regex("Season \\d+, Episode \\d+")

/** Past this point only the credits are left. */
private const val FILM_FINISHED = 0.94f

/**
 * Drops films watched up to the credits. Episodes stay however far through they are: when an app
 * knows the next episode it publishes that instead, and otherwise the show should stay in reach.
 */
fun List<WatchNextItem>.withoutFinishedFilms() =
    filterNot { it.isFilm && (it.progress ?: 0f) >= FILM_FINISHED }

/** Newest first, the order a "jump back in" row would use. */
fun List<WatchNextItem>.newestFirst() = sortedByDescending { it.lastEngagedAt }

/** What the "jump back in" row shows. */
fun List<WatchNextItem>.jumpBackIn() = filter { it.canOpen }.withoutFinishedFilms().newestFirst()

object WatchNext {
    private val URI: Uri = TvContract.WatchNextPrograms.CONTENT_URI

    /**
     * Reads the whole table. Never pass a selection or sort order here: without the system-only
     * ACCESS_ALL_EPG_DATA permission a selection throws a SecurityException. Filter in code.
     */
    fun read(context: Context): List<WatchNextItem> {
        val cursor = context.contentResolver.query(URI, null, null, null, null)
            ?: error("This device has no TV provider")
        return cursor.use { c ->
            buildList {
                while (c.moveToNext()) add(c.toItem())
            }
        }
    }

    private fun Cursor.toItem() = WatchNextItem(
        packageName = string("package_name") ?: "unknown",
        title = string("title") ?: "(no title)",
        episodeTitle = string("episode_title"),
        positionMs = long("last_playback_position_millis") ?: -1,
        durationMs = long("duration_millis") ?: -1,
        lastEngagedAt = long("last_engagement_time_utc_millis") ?: 0,
        link = string("intent_uri"),
        artwork = string("poster_art_uri") ?: string("thumbnail_uri"),
        isFilm = long("type")?.toInt() == TvContract.PreviewPrograms.TYPE_MOVIE,
    )
}

// Columns are read by name and may be missing, since they vary between Android versions.
fun Cursor.string(column: String): String? =
    getColumnIndex(column).takeIf { it >= 0 && !isNull(it) }?.let(::getString)

fun Cursor.long(column: String): Long? =
    getColumnIndex(column).takeIf { it >= 0 && !isNull(it) }?.let(::getLong)
