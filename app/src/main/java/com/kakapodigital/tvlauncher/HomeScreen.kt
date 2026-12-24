package com.kakapodigital.tvlauncher

import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import android.content.IntentFilter
import androidx.activity.compose.BackHandler
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.foundation.ExperimentalFoundationApi
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyListState
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.layout.LazyLayoutCacheWindow
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusProperties
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.focus.onFocusChanged
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.input.key.onPreviewKeyEvent
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.tv.material3.Button
import androidx.tv.material3.Card
import androidx.tv.material3.MaterialTheme
import androidx.tv.material3.Text
import androidx.tv.material3.darkColorScheme

object Palette {
    val Background = Color(0xFF0B0D10)
    val Card = Color(0xFF1A2027)
    val Accent = Color(0xFF7FD6B4)
    val Muted = Color(0xFFA9B4BD)
    val LiveRed = Color(0xFFB3261E)
}

val SidePadding = 48.dp

/**
 * Keeps the next row or so ready in each direction. Building one takes a Chromecast several frames,
 * which shows as a stutter if it's left until the row is needed. More would use memory it's short of.
 */
@OptIn(ExperimentalFoundationApi::class)
private val KeepReady = LazyLayoutCacheWindow(aheadFraction = 0.6f, behindFraction = 0.4f)

@OptIn(ExperimentalFoundationApi::class)
@Composable
fun HomeScreen(
    model: HomeViewModel,
    isHomeScreen: Boolean,
    onAllowWatchNext: () -> Unit,
    onOpenVideo: (Tile) -> Unit,
    onOpenApp: (packageName: String) -> Unit,
    onStart: (Intent) -> Unit,
) {
    // None of this is saved, so a restarted launcher always opens at the top.
    val list = remember { LazyListState(KeepReady) }
    val heroState = remember { CarouselState() }
    val heroFocus = remember { FocusRequester() }
    val searchFocus = remember { FocusRequester() }
    val settingsFocus = remember { FocusRequester() }
    var searching by remember { mutableStateOf(false) }
    var editingHome by remember { mutableStateOf(false) }
    var heroFocused by remember { mutableStateOf(false) }
    // Stays set while a settings screen is open, so coming back finds the row still there.
    var aboveHero by remember { mutableStateOf(false) }
    var menu by remember { mutableStateOf<HoldMenu?>(null) }
    // Remembered, because a new one each time would redraw every row whenever anything here changes.
    val hold = remember(model) { hold@{ face: Face ->
        val home = model.home ?: return@hold
        val packageName = when (face) {
            is Face.App -> face.app.packageName
            is Face.Button -> face.button.tile.packageName
            is Face.Video -> face.tile.packageName
        }
        val section = home.sections.filterIsInstance<AppSection>().firstOrNull { it.app.packageName == packageName }
        menu = holdMenu(face, section?.app?.name, home.buttons, section?.shortcuts.orEmpty(), { menu = it }, model::changeButtons)
    } }
    LaunchedEffect(model.topTrips) {
        menu = null
        searching = false
        editingHome = false
        heroState.index = 0
    }
    WhenTvSleeps(model::goToTop)

    MaterialTheme(colorScheme = darkColorScheme(primary = Palette.Accent, background = Palette.Background)) {
        Box(Modifier.onPreviewKeyEvent { event -> menu?.onKey(event, onClose = { menu = null }) ?: false }) {
            // The window itself draws the background, so it is only painted once per frame.
            Box(Modifier.fillMaxSize()) {
                val home = model.home ?: return@Box
                if (searching) {
                    BackHandler {
                        searching = false
                        model.search("")
                    }
                    SearchScreen(model.searchResults, model.searchedServices(), model::search, hold, onOpenVideo)
                    return@Box
                }
                when (model.setup) {
                    SetupStep.Country -> {
                        CountryScreen(
                            model.country,
                            onBack = { if (model.country == null) model.goToTop() else model.setup = SetupStep.Services },
                            onChoose = model::chooseCountry,
                        )
                        return@Box
                    }
                    SetupStep.Services -> {
                        ServicesScreen(
                            model.country.orEmpty(),
                            home,
                            onChangeCountry = { model.setup = SetupStep.Country },
                            onTurn = model::turnService,
                            onStart = onStart,
                            onDone = model::goToTop,
                        )
                        return@Box
                    }
                    null -> {}
                }
                if (editingHome) {
                    // However it closes, including the Home button.
                    DisposableEffect(Unit) { onDispose { model.reload() } }
                    EditHome(onDone = model::goToTop)
                    return@Box
                }
                LaunchedEffect(model.topTrips) {
                    list.scrollToItem(0)
                    heroFocus.requestFocus()
                }
                // One press from anywhere. At the top, back leaves, unless this is the home screen.
                BackHandler(!heroFocused || isHomeScreen) { model.goToTop() }

                LazyColumn(
                    Modifier.fillMaxSize(),
                    state = list,
                    contentPadding = PaddingValues(top = 12.dp, bottom = 40.dp),
                    verticalArrangement = Arrangement.spacedBy(8.dp),
                ) {
                    item(key = "hero") {
                        Column(horizontalAlignment = Alignment.CenterHorizontally) {
                            Column(
                                Modifier.onFocusChanged { if (it.hasFocus) aboveHero = true },
                                horizontalAlignment = Alignment.CenterHorizontally,
                            ) {
                                // Slides in above search on the way up. Without search it's always there.
                                AnimatedVisibility(aboveHero || !Search.available) {
                                    Box(Modifier.padding(bottom = 8.dp)) {
                                        SettingsRow(settingsFocus, if (Search.available) searchFocus else heroFocus, { onStart(it.intent) }, { editingHome = true }, { model.setup = SetupStep.Services })
                                    }
                                }
                                if (Search.available) {
                                    Pill(
                                        "Search",
                                        Modifier.focusRequester(searchFocus).onUp { settingsFocus.requestFocus() }
                                            .focusProperties { down = heroFocus },
                                    ) { if (model.country == null) model.setup = SetupStep.Country else searching = true }
                                }
                            }
                            HeroCarousel(
                                home.hero,
                                heroState,
                                Modifier
                                    .focusRequester(heroFocus)
                                    .onFocusChanged {
                                        heroFocused = it.isFocused
                                        if (it.isFocused) aboveHero = false
                                    }
                                    .onUp { (if (Search.available) searchFocus else settingsFocus).requestFocus() },
                                onHold = { hold(if (it is HeroCard.Button) Face.Button(it.button) else Face.Video(it.tile)) },
                            ) { onOpenVideo(it.tile) }
                        }
                    }
                    if (home.needsPermission) {
                        item(key = "permission") {
                            Button(onAllowWatchNext, Modifier.padding(horizontal = SidePadding)) {
                                Text("Show what I've been watching")
                            }
                        }
                    }
                    items(home.sections, key = { if (it is AppSection) it.app.packageName else (it as GenreSection).title }) {
                        when (it) {
                            is AppSection -> AppRow(it, hold, onOpenVideo, onOpenApp)
                            is GenreSection -> GenreRow(it, hold, onOpenVideo)
                        }
                    }
                    if (home.usesTmdb) {
                        item(key = "credit") {
                            // TMDB and JustWatch both ask to be credited where their data is used.
                            OneLine(
                                "Suggestions from TMDB, availability from JustWatch. Uses the TMDB API but is not endorsed or certified by TMDB.",
                                Palette.Muted,
                                Modifier.padding(horizontal = SidePadding),
                            )
                        }
                    }
                }
            }
            menu?.let {
                HoldMenuPanel(it)
                BackHandler { menu = it.previous }
            }
        }
    }
}

/** Turning the TV off counts as finishing, so it comes back on at the top. */
@Composable
private fun WhenTvSleeps(action: () -> Unit) {
    val context = LocalContext.current
    val latest by rememberUpdatedState(action)
    DisposableEffect(context) {
        val receiver = object : BroadcastReceiver() {
            override fun onReceive(context: Context, intent: Intent) = latest()
        }
        context.registerReceiver(receiver, IntentFilter(Intent.ACTION_SCREEN_OFF))
        onDispose { context.unregisterReceiver(receiver) }
    }
}

@Composable
fun OneLine(text: String, color: Color, modifier: Modifier = Modifier, weight: FontWeight = FontWeight.Normal) = Text(
    text,
    modifier,
    color = color,
    fontWeight = weight,
    maxLines = 1,
    overflow = TextOverflow.Ellipsis,
    style = MaterialTheme.typography.bodySmall,
)
