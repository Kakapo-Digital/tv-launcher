package com.kakapodigital.tvlauncher

import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.interaction.collectIsFocusedAsState
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxScope
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.key
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.GraphicsLayerScope
import androidx.compose.ui.graphics.TransformOrigin
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.DpSize
import androidx.compose.ui.unit.dp
import androidx.compose.ui.zIndex
import androidx.tv.material3.MaterialTheme
import androidx.tv.material3.Text
import coil3.compose.AsyncImage

private val BigCard = DpSize(320.dp, 180.dp)
private const val SMALL = 0.64f
private val Gap = 20.dp

/** How much of the card before the selected one still shows at the screen's edge. */
private val Peek = 26.dp

private const val VISIBLE_AHEAD = 3

private sealed interface Face {
    data class App(val app: AppCard) : Face
    data object Live : Face
    data class Video(val tile: Tile) : Face
}

/**
 * One row: a big card on the left, usually the app itself, with videos following to the right.
 * Moving right slides the next card into the big spot. Coming back always starts at the first.
 */
@Composable
fun SectionCarousel(
    section: Section,
    onOpenLive: () -> Unit,
    onOpenLink: (String, String) -> Unit,
    onOpenApp: (String) -> Unit,
) {
    val app = section.app
    val faces = remember(section) {
        buildList {
            if (app != null) add(Face.App(app))
            if (app?.packageName == TVNZ_PACKAGE) add(Face.Live)
            section.tiles.mapTo(this) { Face.Video(it) }
        }
    }
    val state = remember { CarouselState() }
    val interactions = remember { MutableInteractionSource() }
    val focused by interactions.collectIsFocusedAsState()
    LaunchedEffect(faces, focused) { if (!focused || state.index > faces.lastIndex) state.reset() }
    FollowSelection(state)

    val selected = faces[state.index.coerceAtMost(faces.lastIndex)]
    Column(
        Modifier
            .fillMaxWidth()
            .turnsWithRemote { step -> state.index = (state.index + step).coerceIn(faces.indices) }
            .clickable(interactions, indication = null) {
                when (selected) {
                    is Face.App -> onOpenApp(selected.app.packageName)
                    Face.Live -> onOpenLive()
                    is Face.Video -> onOpenLink(selected.tile.packageName, selected.tile.link)
                }
            }
            .padding(vertical = 8.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp),
    ) {
        Row(
            Modifier.padding(horizontal = SidePadding),
            horizontalArrangement = Arrangement.spacedBy(10.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Text(section.title, color = Color.White, style = MaterialTheme.typography.titleMedium)
            section.note?.let { Text(it, color = Palette.Muted, style = MaterialTheme.typography.bodySmall) }
        }
        Box(Modifier.fillMaxWidth().height(BigCard.height)) {
            // One extra card each side of what's visible, so the next one is ready to slide in.
            for (slot in (state.index - 2).coerceAtLeast(0)..(state.index + VISIBLE_AHEAD + 1).coerceAtMost(faces.lastIndex)) {
                key(slot) {
                    CarouselCard(BigCard, Modifier, place = { placeInRow(slot - state.position.value) }) {
                        when (val face = faces[slot]) {
                            is Face.App -> AppFace(face.app)
                            Face.Live -> LiveFace()
                            is Face.Video -> TileFace(face.tile)
                        }
                    }
                }
            }
            if (focused) {
                SelectionFrame(BigCard, Modifier.padding(start = SidePadding).zIndex(1f))
                // Fills the space the smaller cards leave beside the big one.
                Caption(
                    selected,
                    Modifier
                        .align(Alignment.BottomStart)
                        .padding(start = SidePadding + BigCard.width + Gap, end = SidePadding, bottom = 4.dp),
                )
            }
        }
    }
}

/** [d] is how many cards along from the big spot this one is. Negative means it has gone past. */
private fun GraphicsLayerScope.placeInRow(d: Float) {
    val start = SidePadding.toPx()
    val gap = Gap.toPx()
    val small = size.width * SMALL
    val away = kotlin.math.abs(d).coerceAtMost(1f)
    transformOrigin = TransformOrigin(0f, 0f)
    scaleX = 1f - (1f - SMALL) * away
    scaleY = scaleX
    translationX = when {
        d <= -1f -> Peek.toPx() - small + (d + 1f) * small
        d < 0f -> start + d * (start - Peek.toPx() + small)
        d <= 1f -> start + d * (size.width + gap)
        else -> start + size.width + gap + (d - 1f) * (small + gap)
    }
    dimBy(if (d < 0f) 0.55f * away else 0.3f * away)
}

@Composable
private fun AppFace(app: AppCard) = Box(Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
    if (app.banner != null) {
        AsyncImage(app.banner, app.name, Modifier.fillMaxSize(), contentScale = ContentScale.Crop)
    } else {
        AsyncImage(app.icon, app.name, Modifier.size(96.dp))
    }
}

@Composable
private fun BoxScope.TileFace(tile: Tile) {
    if (tile.packageName == SPOTIFY_PACKAGE) {
        // Covers are square, so show all of it, with a faint copy filling the sides.
        AsyncImage(tile.artwork, null, Modifier.fillMaxSize(), alpha = 0.3f, contentScale = ContentScale.Crop)
        AsyncImage(tile.artwork, tile.title, Modifier.fillMaxSize(), contentScale = ContentScale.Fit)
    } else {
        AsyncImage(tile.artwork, tile.title, Modifier.fillMaxSize(), contentScale = ContentScale.Crop)
    }
    // Apps put the title in their own artwork. TMDB's pictures have none, so add it.
    if (tile.titleOnCard) {
        Text(
            tile.title,
            Modifier
                .align(Alignment.BottomStart)
                .fillMaxWidth()
                .background(Brush.verticalGradient(listOf(Color.Transparent, Palette.Background.copy(alpha = 0.9f))))
                .padding(start = 16.dp, end = 16.dp, top = 40.dp, bottom = 14.dp),
            color = Color.White,
            fontWeight = FontWeight.Bold,
            maxLines = 2,
            overflow = TextOverflow.Ellipsis,
            style = MaterialTheme.typography.titleLarge,
        )
    }
}

/** Only the selected card is named, which keeps the row clean. */
@Composable
private fun Caption(selected: Face, modifier: Modifier) {
    val (title, detail) = when (selected) {
        is Face.App -> "Open ${selected.app.name}" to null
        Face.Live -> "TVNZ 1" to "Watch live now"
        is Face.Video -> selected.tile.title to selected.tile.detail
    }
    Column(modifier) {
        Text(
            title,
            color = Color.White,
            fontWeight = FontWeight.Medium,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
            style = MaterialTheme.typography.titleMedium,
        )
        detail?.let { OneLine(it, Palette.Muted) }
    }
}
