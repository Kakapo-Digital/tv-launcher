package com.kakapodigital.tvlauncher

import org.junit.Assert.assertEquals
import org.junit.Test

class SearchTest {
    @Test fun keepsFilmsAndShowsButNotPeople() {
        val matches = parseMatches(
            """{"results":[
            {"media_type":"person","id":1,"name":"Someone"},
            {"media_type":"tv","id":2,"name":"Bluey","first_air_date":"2018-10-01","vote_average":8.6,"backdrop_path":"/b.jpg"},
            {"media_type":"movie","id":3,"title":"Dune","release_date":"","backdrop_path":null}]}""",
        )
        assertEquals(listOf("Bluey" to false, "Dune" to true), matches.map { it.title to it.isFilm })
        assertEquals("", matches[1].artwork)
    }

    @Test fun findsOurServicesInNewZealandWithoutRentals() {
        val response = """{"results":{
            "US":{"flatrate":[{"provider_id":337}]},
            "NZ":{"flatrate":[{"provider_id":1899},{"provider_id":99999}],"ads":[{"provider_id":440}],"rent":[{"provider_id":8}]}}}"""
        assertEquals(listOf("com.wbd.stream", "com.mediaworks.android.tv"), parseServices(response, "NZ"))
        assertEquals(emptyList<String>(), parseServices("""{"results":{}}""", "NZ"))
        assertEquals(emptyList<String>(), parseServices(response, "AU"))
    }
}
