package com.kakapodigital.tvlauncher

import android.content.Context
import android.content.Intent
import android.graphics.drawable.Drawable
import android.util.Log
import java.time.DayOfWeek
import java.time.LocalDateTime
import java.time.LocalTime

const val YOUTUBE_PACKAGE = "com.google.android.youtube.tv"
const val SPOTIFY_PACKAGE = "com.spotify.tv.android"

/** The apps to start with, until someone picks their own. Any that aren't installed are left out. */
val APPS = listOf(
    YOUTUBE_PACKAGE,
    TVNZ_PACKAGE,
    "com.disney.disneyplus",
    "com.netflix.ninja",
    "com.wbd.stream", // HBO Max
    "com.mediaworks.android.tv", // ThreeNow
    SPOTIFY_PACKAGE,
)

/** The rows of suggestions from every service. They take their place among the apps. */
const val SUGGESTED_FILMS = "suggested:movies"
const val SUGGESTED_SHOWS = "suggested:shows"

/**
 * The home screen's sections, in order: each one is an app's package name, or a row of suggestions.
 * [saved] is what was picked in Edit home screen, or null if nobody has. A TV with none of the apps
 * we start with shows everything it has instead.
 */
fun chosenSections(saved: List<String>?, available: List<String>): List<String> {
    if (saved == null && APPS.none { it in available }) return available
    return (saved ?: (APPS + SUGGESTED_FILMS + SUGGESTED_SHOWS)).filter { it in available }
}

/** What to save for [shown]. Chosen apps that aren't installed just now stay, for if they come back. */
fun sectionsToSave(shown: List<String>, saved: List<String>?, available: List<String>): List<String> =
    shown + (saved ?: APPS).filter { it !in available }

fun withApp(sections: List<String>, packageName: String): List<String> {
    val lastApp = sections.indexOfLast { it != SUGGESTED_FILMS && it != SUGGESTED_SHOWS }
    return sections.take(lastApp + 1) + packageName + sections.drop(lastApp + 1)
}

/** When live TV leads the row: around the 6pm news every day, and all evening on Sundays. */
fun isLiveTvTime(now: LocalDateTime): Boolean {
    val time = now.toLocalTime()
    val news = time >= LocalTime.of(17, 30) && time < LocalTime.of(19, 0)
    return news || (now.dayOfWeek == DayOfWeek.SUNDAY && time >= LocalTime.of(17, 0))
}

class AppCard(val packageName: String, val name: String, val banner: Drawable?, val icon: Drawable)

object Apps {
    private const val PREFERENCES = "apps"
    private const val SECTIONS = "sections"

    /** From when only apps could be chosen, and the suggestions always came last. */
    private const val APPS_ONLY = "shown"

    /** What the home screen shows, in order. */
    fun sections(context: Context): List<String> = chosenSections(saved(context), available(context))

    /** Everything the home screen could show, for editing it. */
    fun all(context: Context): SectionList {
        val available = available(context)
        val shown = chosenSections(saved(context), available)
        val (on, off) = listOf(shown, available - shown.toSet()).map { ids -> ids.mapNotNull { section(context, it) } }
        return SectionList(on + off.sortedBy { it.name.lowercase() }, on.size)
    }

    fun save(context: Context, shown: List<String>) {
        val sections = sectionsToSave(shown, saved(context), available(context))
        preferences(context).edit().putString(SECTIONS, sections.joinToString(",")).apply()
    }

    /** Puts an app on the home screen, after the others but before the suggestions. */
    fun add(context: Context, packageName: String) {
        val now = sections(context)
        if (packageName !in now) save(context, withApp(now, packageName))
    }

    private fun saved(context: Context): List<String>? {
        fun read(key: String) = preferences(context).getString(key, null)?.split(",")?.filter { it.isNotEmpty() }
        return read(SECTIONS) ?: read(APPS_ONLY)?.plus(listOf(SUGGESTED_FILMS, SUGGESTED_SHOWS))
    }

    private fun available(context: Context): List<String> =
        tvApps(context) + if (Search.available) listOf(SUGGESTED_FILMS, SUGGESTED_SHOWS) else emptyList()

    private fun section(context: Context, id: String): Section? = when (id) {
        SUGGESTED_FILMS -> Section(id, "Suggested movies", null)
        SUGGESTED_SHOWS -> Section(id, "Suggested TV shows", null)
        else -> card(context, id)?.let { Section(id, it.name, it.icon) }
    }

    private fun preferences(context: Context) = context.getSharedPreferences(PREFERENCES, Context.MODE_PRIVATE)

    /** Apps made for a TV, other than this one. */
    private fun tvApps(context: Context): List<String> =
        context.packageManager.queryIntentActivities(Intent(Intent.ACTION_MAIN).addCategory(Intent.CATEGORY_LEANBACK_LAUNCHER), 0)
            .map { it.activityInfo.packageName }.distinct() - context.packageName

    /** Null if it was uninstalled a moment ago. */
    fun card(context: Context, packageName: String): AppCard? {
        val pm = context.packageManager
        val launch = pm.getLeanbackLaunchIntentForPackage(packageName) ?: return null
        return runCatching {
            val info = pm.getApplicationInfo(packageName, 0)
            AppCard(
                packageName = packageName,
                name = pm.getApplicationLabel(info).toString(),
                banner = pm.getActivityBanner(launch) ?: pm.getApplicationBanner(info),
                icon = pm.getApplicationIcon(info),
            )
        }.getOrNull()
    }

    fun open(context: Context, packageName: String): Boolean {
        val intent = context.packageManager.getLeanbackLaunchIntentForPackage(packageName) ?: return false
        return start(context, intent.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK))
    }

    /**
     * Opens a link in the app that owns it, or just opens that app if it won't take the link.
     *
     * Always aimed at the owner: Android sends unverified web links to a browser otherwise, and a
     * link published by one app should never be able to start something in another.
     */
    fun openLink(context: Context, packageName: String, link: String): Boolean {
        if (link.isEmpty()) return open(context, packageName)
        val intent = runCatching { Intent.parseUri(link, Intent.URI_INTENT_SCHEME) }.getOrNull()
            ?.apply {
                selector = null
                if (component?.packageName != packageName) component = null
                setPackage(packageName)
                flags = Intent.FLAG_ACTIVITY_NEW_TASK or (flags and Intent.FLAG_ACTIVITY_CLEAR_TASK)
            }
        return (intent != null && start(context, intent)) || open(context, packageName)
    }

    fun start(context: Context, intent: Intent): Boolean =
        runCatching { context.startActivity(intent) }
            .onFailure { Log.w("Apps", "Couldn't open $intent", it) }
            .isSuccess
}
