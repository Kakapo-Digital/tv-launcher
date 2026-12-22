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

/** The home screen's app cards, most used first. Any that aren't installed are left out. */
val APPS = listOf(
    YOUTUBE_PACKAGE,
    TVNZ_PACKAGE,
    "com.disney.disneyplus",
    "com.netflix.ninja",
    "com.wbd.stream", // HBO Max
    "com.mediaworks.android.tv", // ThreeNow
    SPOTIFY_PACKAGE,
)

/** When live TV leads the row: around the 6pm news every day, and all evening on Sundays. */
fun isLiveTvTime(now: LocalDateTime): Boolean {
    val time = now.toLocalTime()
    val news = time >= LocalTime.of(17, 30) && time < LocalTime.of(19, 0)
    return news || (now.dayOfWeek == DayOfWeek.SUNDAY && time >= LocalTime.of(17, 0))
}

class AppCard(val packageName: String, val name: String, val banner: Drawable?, val icon: Drawable)

object Apps {
    fun installed(context: Context): List<AppCard> {
        val pm = context.packageManager
        return APPS.mapNotNull { pkg ->
            val launch = pm.getLeanbackLaunchIntentForPackage(pkg) ?: return@mapNotNull null
            val info = pm.getApplicationInfo(pkg, 0)
            AppCard(
                packageName = pkg,
                name = pm.getApplicationLabel(info).toString(),
                banner = pm.getActivityBanner(launch) ?: pm.getApplicationBanner(info),
                icon = pm.getApplicationIcon(info),
            )
        }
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

    private fun start(context: Context, intent: Intent): Boolean =
        runCatching { context.startActivity(intent) }
            .onFailure { Log.w("Apps", "Couldn't open $intent", it) }
            .isSuccess
}
