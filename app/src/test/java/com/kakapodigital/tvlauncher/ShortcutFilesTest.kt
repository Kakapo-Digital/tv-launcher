package com.kakapodigital.tvlauncher

import java.io.File
import java.net.URI
import java.util.Locale
import org.json.JSONObject
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

private val FILES = File("src/main/assets/shortcuts").listFiles().orEmpty().sorted()

/** What the app would load from the files. */
val SHORTCUTS = FILES.flatMap { parseShortcuts(it.nameWithoutExtension, it.readText()) }

/** Checks every file in assets/shortcuts, so that a mistake in one is caught before it reaches a TV. */
class ShortcutFilesTest {
    private fun check(ok: Boolean, file: File, problem: String) = assertTrue("${file.name}: $problem", ok)

    private fun JSONObject.onlyHas(file: File, vararg allowed: String) =
        keys().forEach { check(it in allowed, file, "\"$it\" isn't something a shortcut can have. Is it a typo?") }

    @Test fun filesAreNamedAfterTheApp() = FILES.forEach {
        check(it.extension == "json" && Regex("[A-Za-z]\\w*(\\.\\w+)+").matches(it.nameWithoutExtension), it, "should be named after the app's package, like com.example.tv.json")
    }

    @Test fun onlyUsesKnownNames() = FILES.forEach { file ->
        val json = JSONObject(file.readText())
        json.onlyHas(file, "app", "shortcuts")
        check(json.optString("app").isNotBlank(), file, "needs the app's name as \"app\"")
        json.getJSONArray("shortcuts").objects().forEach { shortcut ->
            shortcut.onlyHas(file, "id", "name", "live", "onlyIn", "link", "variants", "starter", "leads")
            check(shortcut.has("link") != shortcut.has("variants"), file, "${shortcut.getString("id")} needs either a link or variants, not both")
            shortcut.optJSONArray("variants")?.objects()?.forEach { it.onlyHas(file, "id", "name", "onlyIn", "countries", "languages", "link") }
            shortcut.optJSONArray("leads")?.objects()?.forEach { it.onlyHas(file, "days", "from", "to") }
        }
    }

    @Test fun everyIdIsDifferent() {
        val ids = SHORTCUTS.flatMap { it.buttons() }.map { it.id }
        assertEquals("used more than once", emptySet<String>(), ids.groupBy { it }.filterValues { it.size > 1 }.keys)
        ids.forEach { assertTrue("\"$it\" should be lowercase words joined by dashes", Regex("[a-z0-9-]+(/[a-z0-9-]+)?").matches(it)) }
    }

    @Test fun linksAndCodesAreReal() = FILES.forEach { file ->
        parseShortcuts(file.nameWithoutExtension, file.readText()).forEach { shortcut ->
            check(shortcut.name.isNotBlank() && shortcut.variants.isNotEmpty(), file, "${shortcut.id} needs a name and somewhere to go")
            shortcut.variants.forEach { variant ->
                check(URI(variant.link).let { it.scheme != null && it.scheme != "http" }, file, "${variant.link} should be a full link, and https if it's a web page")
                (variant.onlyIn + variant.countries).forEach { code -> check(COUNTRIES.any { it.code == code }, file, "$code isn't a country code we know") }
                variant.languages.forEach { check(it in Locale.getISOLanguages(), file, "$it isn't a two-letter language code") }
            }
        }
    }
}
