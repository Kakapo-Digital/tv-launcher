package com.kakapodigital.tvlauncher

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class QuickButtonsTest {
    private val TVNZ_2 = SHORTCUTS.flatMap { it.buttons() }.first { it.id == "tvnz-2" }
    private val tile = Tile("app", "Show", "Detail", "https://a.nz/art", "https://a.nz/1")
    private fun watching(title: String, link: String?) = WatchNextItem("app", title, "Episode 2", 10, 100, 0, link, null)

    @Test fun savesAndReadsButtons() {
        val pick = Pick(7, true, "app", "Found", "", 0.0, "https://a.nz/art")
        val buttons = listOf(TVNZ_2.copy(onTop = true), tile.toButton(onTop = false), tile.copy(title = "Found", detail = null, link = "", pick = pick, titleOnCard = true).toButton(onTop = true))
        assertEquals(buttons, readButtons(writeButtons(buttons), SHORTCUTS))
        assertEquals(emptyList<QuickButton>(), readButtons(writeButtons(emptyList()), SHORTCUTS))
    }

    @Test fun shortcutsAlwaysUseTheLatestLink() {
        assertTrue("tvnz.co.nz" !in writeButtons(listOf(TVNZ_2)))
        assertEquals(emptyList<QuickButton>(), readButtons("""[{"id":"gone","onTop":true}]""", SHORTCUTS))
    }

    @Test fun aPinnedShowOpensAtTheLatestEpisode() {
        val button = tile.toButton(onTop = false)
        assertEquals("https://a.nz/2", button.upToDate(listOf(watching("SHOW", "https://a.nz/2"))).tile.link)
        assertEquals(button, button.upToDate(listOf(watching("Show", null), watching("Other", "https://a.nz/3"))))
    }

    @Test fun pinnedNetflixLinksDoNotExpire() {
        val shared = "https://www.netflix.com/deeplink?payload=expireAt%3D1%26iid%3Dab%26m%3D70136117%26source_type%3D27"
        assertTrue("/title/70136117#" in lastingLink("com.netflix.ninja", shared))
        assertEquals(shared, lastingLink("app", shared))
        assertEquals("https://www.netflix.com/browse", lastingLink("com.netflix.ninja", "https://www.netflix.com/browse"))
    }

    @Test fun holdingOffersToPinThenToUndoIt() {
        var buttons = emptyList<QuickButton>()
        fun menu(appName: String? = "App") = holdMenu(Face.Video(tile), appName, buttons, emptyList(), {}) { buttons = it }
        menu().options[1].action()
        assertTrue(buttons.single().onTop)
        assertEquals(listOf("Take off the top", "Unpin", "Cancel"), menu().options.map { it.label })
        menu().options[0].action()
        assertTrue(!buttons.single().onTop)
        menu().options[1].action()
        assertEquals(emptyList<QuickButton>(), buttons)
        assertEquals(listOf("Cancel"), menu(appName = null).options.map { it.label })
        assertNull(menu().detail)
    }
}
