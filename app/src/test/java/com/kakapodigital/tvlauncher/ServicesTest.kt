package com.kakapodigital.tvlauncher

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class ServicesTest {
    @Test fun offersOnlyWhatTheCountryHas() {
        assertEquals(listOf("Netflix", "Neon"), servicesIn("NZ", setOf(8, 273, 99999)).map { it.name })
    }

    @Test fun usesTheRightAppWhereTheUsHasItsOwn() {
        assertEquals(listOf("com.cbs.ott"), servicesIn("US", setOf(531)).map { it.packageName })
        assertEquals(listOf("com.cbs.ca"), servicesIn("AU", setOf(531)).map { it.packageName })
    }

    @Test fun everyAppIsListedOnce() = assertEquals(SERVICES.size, SERVICES.map { it.packageName }.toSet().size)

    @Test fun namesEveryCountry() {
        assertTrue(COUNTRIES.any { it.code == "NZ" && it.name == "New Zealand" })
        assertTrue(COUNTRIES.none { it.name.isEmpty() || it.name == it.code })
        assertEquals(COUNTRIES.sortedBy { it.name }, COUNTRIES)
    }

    @Test fun readsTheProvidersInACountry() =
        assertEquals(setOf(8, 337), parseProviders("""{"results":[{"provider_id":8},{"provider_id":337}]}"""))

    @Test fun addsAnAppBeforeTheSuggestions() {
        assertEquals(listOf("a", "b", SUGGESTED_FILMS, SUGGESTED_SHOWS), withApp(listOf("a", SUGGESTED_FILMS, SUGGESTED_SHOWS), "b"))
        assertEquals(listOf(SUGGESTED_FILMS, "a", "b"), withApp(listOf(SUGGESTED_FILMS, "a"), "b"))
        assertEquals(listOf("b", SUGGESTED_FILMS), withApp(listOf(SUGGESTED_FILMS), "b"))
    }

    @Test fun findsAnyServicesOwnLinkButNotItsFrontPage() {
        val page = """<a href="https://click.justwatch.com/a?r=https%3A%2F%2Fwww.stan.com.au%2Fwatch%2Fsome-show&amp;x=1">"""
        assertEquals("https://www.stan.com.au/watch/some-show", exactLink(page, "au.com.stan.and"))
        assertNull(exactLink("""<a href="https://www.stan.com.au/">""", "au.com.stan.and"))
        assertNull(exactLink(page, "nz.co.lightbox.androidtv"))
    }
}
