package com.kakapodigital.tvlauncher

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class TitleLinksTest {
    private val id = "01234567-89ab-cdef-0123-456789abcdef"
    private val page = """
        <a href="https://click.example.com/a?x=1&amp;r=https%3A%2F%2Fwww.netflix.com%2Ftitle%2F123">
        <a href="https://click.example.com/a?r=https%3A%2F%2Ftrack.example.net%2F1%3Fu%3Dhttps%253A%252F%252Fwww.disneyplus.com%252Fen-nz%252Fbrowse%252Fentity-$id">
        <a href="https://click.example.com/a?r=https%3A%2F%2Fwww.hbomax.com%2Fnz%2Fen%2Fshow%2F$id%2Fs1%2Fe1-pilot%2F$id">
        <a href="https://click.example.com/a?r=https%3A%2F%2Fwww.tvnz.co.nz%2Ftvseries%2Fa-show&amp;y=2">
    """

    @Test fun findsTheTitleInEachApp() {
        assertTrue(exactLink(page, "com.netflix.ninja")!!.startsWith("intent://www.netflix.com/title/123#Intent;scheme=https;"))
        assertEquals("https://www.disneyplus.com/browse/entity-$id", exactLink(page, "com.disney.disneyplus"))
        assertEquals("https://play.hbomax.com/show/$id", exactLink(page, "com.wbd.stream"))
        assertEquals("https://www.tvnz.co.nz/tvseries/a-show", exactLink(page, TVNZ_PACKAGE))
    }

    @Test fun findsNothingWhenTheServiceIsMissing() = assertNull(exactLink("<html></html>", "com.netflix.ninja"))
}
