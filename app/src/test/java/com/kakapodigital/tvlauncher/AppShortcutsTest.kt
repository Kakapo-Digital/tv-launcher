package com.kakapodigital.tvlauncher

import java.time.LocalDateTime
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

/** The example in CONTRIBUTING.md, near enough. */
private const val NEWS = """{"app":"World News","shortcuts":[
    {"id":"world-news-live","name":"World News Live","live":true,"variants":[
        {"id":"us","name":"US","countries":["US"],"languages":["en"],"link":"https://news.example/live/us"},
        {"id":"es","name":"Español","languages":["es"],"link":"https://news.example/live/es"},
        {"id":"nz","name":"New Zealand","onlyIn":["NZ"],"countries":["NZ"],"languages":["en"],"link":"https://news.example/live/nz"}]},
    {"id":"world-news-weather","name":"Weather","link":"https://news.example/weather"}]}"""

class AppShortcutsTest {
    private val news = parseShortcuts("news", NEWS)
    private val app = Face.App(AppCard("news", "World News", null, null))

    private fun names(country: String?, language: String) = news.suitedTo(country, language).first().variants.map { it.name }

    @Test fun offersTheBestVariantFirst() {
        assertEquals(listOf("US", "Español"), names("US", "en"))
        assertEquals(listOf("New Zealand", "US", "Español"), names("NZ", "en"))
        assertEquals(listOf("Español", "US"), names("MX", "es"))
    }

    @Test fun leavesOutWhatOnlyWorksElsewhere() {
        val tvnz = SHORTCUTS.filter { it.packageName == TVNZ_PACKAGE }
        assertEquals(3, tvnz.suitedTo("NZ", "en").size)
        assertEquals(emptyList<AppShortcut>(), tvnz.suitedTo("AU", "en"))
        assertEquals(3, tvnz.suitedTo(null, "en").size)
    }

    @Test fun asksWhichVariantThenAddsIt() {
        var buttons = emptyList<QuickButton>()
        lateinit var asked: HoldMenu
        fun menu() = holdMenu(app, "World News", buttons, news.suitedTo("MX", "es"), { asked = it }) { buttons = it }

        val first = menu()
        assertEquals(listOf("Add World News Live…", "Add Weather", "Cancel"), first.options.map { it.label })
        first.options[0].action()
        assertEquals(listOf("Español", "US"), asked.options.map { it.label })
        assertEquals(first, asked.previous)
        asked.options[0].action()
        assertEquals("world-news-live/es", buttons.single().id)
        assertEquals("https://news.example/live/es", buttons.single().tile.link)

        // With one left there's nothing to ask.
        assertEquals("Add World News Live · US", menu().options[0].label)
        menu().options[0].action()
        menu().options[0].action()
        assertEquals(listOf("Cancel"), menu().options.map { it.label })
        assertEquals(buttons, readButtons(writeButtons(buttons), news))
        assertEquals(ButtonKind.Link, buttons.last().kind)
    }

    // 21 Dec 2026 is a Monday, 20 Dec a Sunday.
    private fun tvnzLeads(day: Int, hour: Int, minute: Int) = firstButtons(SHORTCUTS).single().leadsAt(LocalDateTime.of(2026, 12, day, hour, minute))

    @Test fun liveLeadsAroundTheNews() {
        assertFalse(tvnzLeads(21, 17, 29))
        assertTrue(tvnzLeads(21, 17, 30))
        assertTrue(tvnzLeads(21, 18, 59))
        assertFalse(tvnzLeads(21, 19, 0))
    }

    @Test fun liveLeadsAllSundayEvening() {
        assertFalse(tvnzLeads(20, 16, 59))
        assertTrue(tvnzLeads(20, 17, 0))
        assertTrue(tvnzLeads(20, 23, 59))
        assertFalse(tvnzLeads(21, 17, 0))
    }
}
