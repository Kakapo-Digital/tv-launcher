package com.kakapodigital.tvlauncher

import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.provider.Settings

/** A button in the settings row. [id] is what gets saved, so don't change it. */
data class Shortcut(val id: String, val label: String, val intent: Intent, val shownAtFirst: Boolean = false)

/** The TV's own settings screens, and the screensaver. This app changes no settings itself. */
object Shortcuts {
    private const val PREFERENCES = "settings_row"
    private const val SHOWN = "shown"

    private val ALL = listOf(
        Shortcut("settings", "All settings", Intent(Settings.ACTION_SETTINGS), shownAtFirst = true),
        // How the TV's settings app answers "go to sleep": it starts whichever screensaver is set.
        Shortcut("screensaver", "Screensaver", Intent("com.google.android.pano.action.SLEEP"), shownAtFirst = true),
        Shortcut("network", "Wi-Fi", Intent(Settings.ACTION_WIFI_SETTINGS), shownAtFirst = true),
        Shortcut("sound", "Display & sound", Intent(Settings.ACTION_SOUND_SETTINGS), shownAtFirst = true),
        // The way out to the TV's usual home screen when this one has taken its place.
        Shortcut(
            "google",
            "Google home",
            Intent(Intent.ACTION_MAIN).addCategory(Intent.CATEGORY_HOME).setPackage("com.google.android.apps.tv.launcherx"),
            shownAtFirst = true,
        ),
        Shortcut("ambient", "Screensaver options", Intent("com.google.android.tv.settings.ambient")),
        Shortcut("apps", "Apps", Intent(Settings.ACTION_MANAGE_ALL_APPLICATIONS_SETTINGS)),
        Shortcut("storage", "Storage", Intent(Settings.ACTION_INTERNAL_STORAGE_SETTINGS)),
        Shortcut("captions", "Captions", Intent(Settings.ACTION_CAPTIONING_SETTINGS)),
        Shortcut("accessibility", "Accessibility", Intent(Settings.ACTION_ACCESSIBILITY_SETTINGS)),
        Shortcut("about", "About", Intent(Settings.ACTION_DEVICE_INFO_SETTINGS)),
    )

    /** The ones this TV has, and lets any app open. */
    fun available(context: Context): List<Shortcut> = ALL.filter {
        val screen = context.packageManager.resolveActivity(it.intent, PackageManager.MATCH_DEFAULT_ONLY)?.activityInfo
        screen != null && screen.exported && screen.permission == null
    }

    fun shown(context: Context): Set<String> =
        context.getSharedPreferences(PREFERENCES, Context.MODE_PRIVATE).getStringSet(SHOWN, null)?.toSet()
            ?: ALL.filter { it.shownAtFirst }.map { it.id }.toSet()

    fun save(context: Context, shown: Set<String>) =
        context.getSharedPreferences(PREFERENCES, Context.MODE_PRIVATE).edit().putStringSet(SHOWN, shown).apply()
}
