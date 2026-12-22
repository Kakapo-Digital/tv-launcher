package com.kakapodigital.tvlauncher

import androidx.activity.compose.BackHandler
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.graphics.Color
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

@Composable
fun HomeScreen(
    model: HomeViewModel,
    onAllowWatchNext: () -> Unit,
    onOpenLink: (packageName: String, link: String) -> Unit,
    onOpenVideo: (Tile) -> Unit,
    onOpenApp: (packageName: String) -> Unit,
) {
    val openLive = { onOpenLink(TVNZ_PACKAGE, TVNZ_1_LIVE) }
    val heroState = remember { CarouselState() }
    val heroFocus = remember { FocusRequester() }
    var searching by rememberSaveable { mutableStateOf(false) }

    MaterialTheme(colorScheme = darkColorScheme(primary = Palette.Accent, background = Palette.Background)) {
        // The window itself draws the background, so it is only painted once per frame.
        Box(Modifier.fillMaxSize()) {
            val home = model.home ?: return@Box
            if (searching) {
                BackHandler {
                    searching = false
                    model.search("")
                }
                SearchScreen(model.searchResults, model.searchedServices(), model::search, onOpenVideo)
                return@Box
            }
            LaunchedEffect(Unit) { heroFocus.requestFocus() }

            LazyColumn(
                Modifier.fillMaxSize(),
                contentPadding = PaddingValues(top = 12.dp, bottom = 40.dp),
                verticalArrangement = Arrangement.spacedBy(8.dp),
            ) {
                item(key = "hero") {
                    Column(horizontalAlignment = Alignment.CenterHorizontally) {
                        if (Search.available) OneLine("↑  Search", Palette.Muted)
                        HeroCarousel(home.hero, heroState, Modifier.focusRequester(heroFocus).onUp { searching = Search.available }) { card ->
                            if (card.video == null) openLive() else onOpenLink(card.video.packageName, card.video.link.orEmpty())
                        }
                    }
                }
                if (home.needsPermission) {
                    item(key = "permission") {
                        Button(onAllowWatchNext, Modifier.padding(horizontal = SidePadding)) {
                            Text("Show what I've been watching")
                        }
                    }
                }
                items(home.apps, key = { it.app.packageName }) { AppRow(it, openLive, onOpenVideo, onOpenApp) }
                items(home.suggested, key = { it.title }) { GenreRow(it, onOpenVideo) }
                if (home.suggested.isNotEmpty()) {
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
