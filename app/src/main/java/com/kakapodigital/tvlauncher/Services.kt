package com.kakapodigital.tvlauncher

import android.content.Context
import android.util.Log
import java.util.Locale
import org.json.JSONObject

/**
 * A streaming service we can suggest from and search, and its TV app. [providers] are TMDB's ids
 * for it, more than one where the plans differ. [site] is where its links live, for finding a
 * title's own link. [minVotes] is lower where the catalogue is local.
 */
data class Service(
    val name: String,
    val packageName: String,
    val providers: Set<Int>,
    val site: String? = null,
    val minVotes: Int = 200,
    /** For the few with a different app in the US. Null means the same app everywhere. */
    val inUs: Boolean? = null,
)

/** Each app id was checked against its Play Store page in December 2026. */
val SERVICES = listOf(
    Service("Netflix", "com.netflix.ninja", setOf(8, 1796)),
    Service("Disney+", "com.disney.disneyplus", setOf(337)),
    Service("HBO Max", "com.wbd.stream", setOf(1899)),
    Service("Prime Video", "com.amazon.amazonvideo.livingroom", setOf(9, 119, 2100), "primevideo.com"),
    Service("Apple TV", "com.apple.atve.androidtv.appletv", setOf(350), "tv.apple.com"),
    Service("Paramount+", "com.cbs.ott", setOf(531, 2303, 2304, 2616), "paramountplus.com", inUs = true),
    Service("Paramount+", "com.cbs.ca", setOf(531, 2303, 2304), "paramountplus.com", inUs = false),
    // New Zealand
    Service("TVNZ+", TVNZ_PACKAGE, setOf(395), minVotes = 30),
    Service("ThreeNow", "com.mediaworks.android.tv", setOf(440), minVotes = 30),
    Service("Neon", "nz.co.lightbox.androidtv", setOf(273), "neontv.co.nz", minVotes = 30),
    // Australia
    Service("Stan", "au.com.stan.and", setOf(21), "stan.com.au", minVotes = 30),
    Service("Binge", "au.com.streamotion.ares.tv", setOf(385), "binge.com.au", minVotes = 30),
    Service("ABC iview", "au.net.abc.iview", setOf(135), "iview.abc.net.au", minVotes = 30),
    Service("SBS On Demand", "com.sbs.ondemand.tv", setOf(132), "sbs.com.au", minVotes = 30),
    Service("7plus", "com.swm.live", setOf(246), "7plus.com.au", minVotes = 30),
    Service("10", "au.com.tenplay", setOf(82), "10.com.au", minVotes = 30),
    // United Kingdom
    Service("BBC iPlayer", "bbc.iplayer.android", setOf(38), "bbc.co.uk", minVotes = 30),
    Service("ITVX", "air.ITVMobilePlayer", setOf(41), "itv.com", minVotes = 30),
    Service("Channel 4", "com.channel4.ondemand", setOf(103), "channel4.com", minVotes = 30),
    Service("5", "com.channel5.my5", setOf(333), "channel5.com", minVotes = 30),
    Service("NOW", "com.bskyb.nowtv.beta", setOf(39, 591), "nowtv.com"),
    // North America
    Service("Hulu", "com.hulu.livingroomplus", setOf(15), "hulu.com"),
    Service("Peacock", "com.peacocktv.peacockandroid", setOf(386, 387), "peacocktv.com"),
    Service("PBS", "com.pbs.video", setOf(209), "pbs.org", minVotes = 30),
    Service("Crave", "ca.bellmedia.cravetv", setOf(230), "crave.ca"),
    // Several countries
    Service("Tubi", "com.tubitv", setOf(73), "tubitv.com"),
    Service("Pluto TV", "tv.pluto.android", setOf(300), "pluto.tv"),
    Service("Plex", "com.plexapp.android", setOf(538), "watch.plex.tv"),
    Service("Crunchyroll", "com.crunchyroll.crunchyroid", setOf(283), "crunchyroll.com"),
    Service("MUBI", "com.mubi", setOf(11), "mubi.com"),
    Service("Shudder", "com.dramafever.shudder", setOf(99), "shudder.com"),
)

/** Every country TMDB knows the streaming services of (December 2026). */
private const val COUNTRY_CODES =
    "AD AE AG AL AO AR AT AU AZ BA BB BE BF BG BH BM BO BR BS BY BZ CA CD CH CI CL CM CO CR CU CV CY CZ " +
        "DE DK DO DZ EC EE EG ES FI FJ FR GB GF GH GI GP GQ GR GT GY HK HN HR HU ID IE IL IN IQ IS IT JM JO " +
        "JP KE KR KW LB LC LI LT LU LV LY MA MC MD ME MG MK ML MT MU MW MX MY MZ NE NG NI NL NO NZ OM PA PE " +
        "PF PG PH PK PL PS PT PY QA RO RS RU SA SC SE SG SI SK SM SN SV TC TD TH TN TR TT TW TZ UA UG US UY " +
        "VA VE XK YE ZA ZM ZW"

data class Country(val code: String, val name: String)

val COUNTRIES: List<Country> = COUNTRY_CODES.split(" ")
    .map { Country(it, Locale.Builder().setRegion(it).build().getDisplayCountry(Locale.ENGLISH)) }.sortedBy { it.name }

/** The services with an app we know, out of the TMDB provider ids available in [country]. */
fun servicesIn(country: String, providers: Set<Int>): List<Service> =
    SERVICES.filter { service -> (service.inUs ?: (country == "US")) == (country == "US") && service.providers.any { it in providers } }

fun parseProviders(response: String): Set<Int> =
    JSONObject(response).getJSONArray("results").objects().map { it.getInt("provider_id") }.toSet()

/** The country and services someone has chosen. */
object Choices {
    private const val PREFERENCES = "services"
    private const val COUNTRY = "country"
    private const val OFF = "off"

    /** Null until someone has chosen. */
    fun country(context: Context): String? = preferences(context).getString(COUNTRY, null)
        // Before there was a choice it was always New Zealand, so anyone with suggestions from then keeps that.
        ?: "NZ".takeIf { Popular.hasCache(context) }?.also { saveCountry(context, it) }

    fun saveCountry(context: Context, code: String) = preferences(context).edit().putString(COUNTRY, code).apply()

    /** What to offer first. The time zone is a better clue than the language, which is often left as US English. */
    fun likelyCountry(context: Context): String? {
        val byTimeZone = runCatching { android.icu.util.TimeZone.getRegion(java.util.TimeZone.getDefault().id) }.getOrNull()
        return listOf(byTimeZone, context.resources.configuration.locales[0].country).firstOrNull { code -> COUNTRIES.any { it.code == code } }
    }

    /**
     * The ones to suggest from and search. A service is on if its app is on the home screen, unless
     * it's been turned off, which someone would do with an app they have but don't subscribe to.
     */
    fun active(context: Context, homeScreen: Collection<String>): List<Service> {
        val off = off(context)
        return SERVICES.filter { it.packageName in homeScreen && it.packageName !in off }
    }

    fun turnOn(context: Context, service: Service) {
        saveOff(context, off(context) - service.packageName)
        Apps.add(context, service.packageName)
    }

    fun turnOff(context: Context, service: Service) = saveOff(context, off(context) + service.packageName)

    /** What can be watched in [country], or null if TMDB can't be reached and we've never asked. */
    fun available(context: Context, country: String): List<Service>? {
        val key = "providers_$country"
        val fetched = runCatching {
            listOf("movie", "tv").flatMap { parseProviders(Popular.tmdb("/watch/providers/$it?watch_region=$country")) }.toSet()
        }.onFailure { Log.w("Services", "Couldn't fetch the services in $country", it) }.getOrNull()
        if (fetched != null) preferences(context).edit().putString(key, fetched.joinToString(",")).apply()
        val providers = fetched ?: preferences(context).getString(key, null)?.split(",")?.mapNotNull { it.toIntOrNull() }?.toSet()
        return providers?.let { servicesIn(country, it) }
    }

    private fun off(context: Context): Set<String> = preferences(context).getStringSet(OFF, null)?.toSet().orEmpty()

    private fun saveOff(context: Context, off: Set<String>) = preferences(context).edit().putStringSet(OFF, off).apply()

    private fun preferences(context: Context) = context.getSharedPreferences(PREFERENCES, Context.MODE_PRIVATE)
}
