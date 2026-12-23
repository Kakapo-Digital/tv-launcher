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

/**
 * The apps on the home screen, in order. [saved] is what was picked in Edit apps, or null if nobody
 * has. A TV with none of the apps we start with shows everything it has instead.
 */
fun chosenApps(saved: List<String>?, installed: List<String>): List<String> {
    val chosen = (saved ?: APPS).filter { it in installed }
    return if (saved == null && chosen.isEmpty()) installed else chosen
}

/** What to save for [shown]. Chosen apps that aren't installed just now stay, for if they come back. */
fun appsToSave(shown: List<String>, saved: List<String>?, installed: List<String>): List<String> =
    shown + (saved ?: APPS).filter { it !in installed }

/** When live TV leads the row: around the 6pm news every day, and all evening on Sundays. */
fun isLiveTvTime(now: LocalDateTime): Boolean {
    val time = now.toLocalTime()
    val news = time >= LocalTime.of(17, 30) && time < LocalTime.of(19, 0)
    return news || (now.dayOfWeek == DayOfWeek.SUNDAY && time >= LocalTime.of(17, 0))
}

class AppCard(val packageName: String, val name: String, val banner: Drawable?, val icon: Drawable)

object Apps {
    private const val PREFERENCES = "apps"
    private const val SHOWN = "shown"

    /** The home screen's apps. */
    fun installed(context: Context): List<AppCard> =
        chosenApps(saved(context), tvApps(context)).mapNotNull { card(context, it) }

    /** Every TV app, for Edit apps. */
    fun all(context: Context): AppList {
        val installed = tvApps(context)
        val shown = chosenApps(saved(context), installed).mapNotNull { card(context, it) }
        val others = (installed - shown.map { it.packageName }.toSet()).mapNotNull { card(context, it) }
        return AppList(shown + others.sortedBy { it.name.lowercase() }, shown.size)
    }

    fun save(context: Context, shown: List<String>) {
        val packages = appsToSave(shown, saved(context), tvApps(context))
        preferences(context).edit().putString(SHOWN, packages.joinToString(",")).apply()
    }

    private fun saved(context: Context): List<String>? =
        preferences(context).getString(SHOWN, null)?.split(",")?.filter { it.isNotEmpty() }

    private fun preferences(context: Context) = context.getSharedPreferences(PREFERENCES, Context.MODE_PRIVATE)

    /** Apps made for a TV, other than this one. */
    private fun tvApps(context: Context): List<String> =
        context.packageManager.queryIntentActivities(Intent(Intent.ACTION_MAIN).addCategory(Intent.CATEGORY_LEANBACK_LAUNCHER), 0)
            .map { it.activityInfo.packageName }.distinct() - context.packageName

    /** Null if it was uninstalled a moment ago. */
    private fun card(context: Context, packageName: String): AppCard? {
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
