package com.kakapodigital.tvlauncher

import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.spring
import androidx.compose.foundation.background
import androidx.compose.foundation.combinedClickable
import androidx.compose.foundation.focusable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.interaction.collectIsFocusedAsState
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxScope
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.RowScope
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.relocation.BringIntoViewRequester
import androidx.compose.foundation.relocation.bringIntoViewRequester
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.key
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.focus.onFocusChanged
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.GraphicsLayerScope
import androidx.compose.ui.graphics.TransformOrigin
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.DpSize
import androidx.compose.ui.unit.dp
import androidx.compose.ui.zIndex
import androidx.tv.material3.MaterialTheme
import androidx.tv.material3.Text
import coil3.SingletonImageLoader
import coil3.compose.AsyncImage
import coil3.request.ImageRequest
import kotlin.math.abs
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch

/** The big card in pixels on a 1080p screen, which is what every card decodes its picture for. */
private const val PRELOAD_WIDTH = 640
private const val PRELOAD_HEIGHT = 360

private val BigCard = DpSize(320.dp, 180.dp)
private const val SMALL = 0.64f
private val Gap = 20.dp

/** How much of the card before the selected one still shows at the screen's edge. */
private val Peek = 26.dp

private const val VISIBLE_AHEAD = 3

sealed interface Face {
    data class App(val app: AppCard) : Face
    data class Button(val button: QuickButton) : Face
    data class Video(val tile: Tile) : Face
}

/**
 * An app's section, laid out like a table: the app itself, then its rows of videos. Its quick
 * buttons count as part of the app. From the app, up and down go to the next section. In among the
 * videos they go through the rows first.
 */
@Composable
fun AppRow(section: AppSection, onHold: (Face) -> Unit, onOpenVideo: (Tile) -> Unit, onOpenApp: (String) -> Unit) {
    val app = section.app
    val lead = remember(app, section.buttons) { listOf(Face.App(app)) + section.buttons.map { Face.Button(it) } }
    val hint = "Hold the middle button to add shortcuts".takeIf { section.shortcuts.notIn(section.buttons).isNotEmpty() }
    CardRow(lead, section.rows, onHold, onOpenVideo, onOpenApp, hint) { row ->
        Header(app.name) {
            section.rows.forEachIndexed { index, it ->
                val selected = index == row
                Text(
                    it.label,
                    color = if (selected) Palette.Accent else Palette.Muted.copy(alpha = 0.6f),
                    fontWeight = if (selected) FontWeight.Medium else FontWeight.Normal,
                    style = MaterialTheme.typography.bodySmall,
                )
            }
        }
    }
}

/** Suggestions from every service. The genres come first, and down from there is the carousel. */
@Composable
fun GenreRow(section: GenreSection, onHold: (Face) -> Unit, onOpenVideo: (Tile) -> Unit) {
    var chosen by rememberSaveable { mutableIntStateOf(0) }
    val current = chosen.coerceAtMost(section.genres.lastIndex)
    // Waits for a pause, so running along the genres doesn't load every row on the way past.
    var shown by remember { mutableIntStateOf(current) }
    LaunchedEffect(current) {
        delay(180)
        shown = current
    }
    val view = remember { BringIntoViewRequester() }
    val scope = rememberCoroutineScope()
    Column(Modifier.bringIntoViewRequester(view)) {
        Header(section.title) {}
        GenrePicker(
            section.genres.map { it.label },
            current,
            // Scrolls far enough to see what each genre brings up, not just the genres.
            Modifier.onFocusChanged { if (it.isFocused) scope.launch { view.bringIntoView() } },
        ) { chosen = it }
        CardRow(emptyList(), listOf(section.genres[shown.coerceAtMost(section.genres.lastIndex)]), onHold, onOpenVideo, {}) {}
    }
}

@Composable
private fun GenrePicker(genres: List<String>, chosen: Int, modifier: Modifier, onChoose: (Int) -> Unit) {
    val interactions = remember { MutableInteractionSource() }
    val focused by interactions.collectIsFocusedAsState()
    val list = rememberLazyListState()
    LaunchedEffect(chosen) { list.animateScrollToItem((chosen - 2).coerceAtLeast(0)) }
    LazyRow(
        modifier
            .fillMaxWidth()
            .turnsWithRemote { step -> onChoose((chosen + step).coerceIn(genres.indices)) }
            .focusable(interactionSource = interactions),
        state = list,
        contentPadding = PaddingValues(horizontal = SidePadding, vertical = 8.dp),
        horizontalArrangement = Arrangement.spacedBy(8.dp),
        userScrollEnabled = false,
    ) {
        itemsIndexed(genres) { index, genre ->
            val selected = index == chosen
            Text(
                genre,
                Modifier
                    .background(
                        when {
                            selected && focused -> Color.White
                            selected -> Color.White.copy(alpha = 0.22f)
                            else -> Color.White.copy(alpha = 0.07f)
                        },
                        RoundedCornerShape(50),
                    )
                    .padding(horizontal = 16.dp, vertical = 7.dp),
                color = if (selected && focused) Palette.Background else if (selected) Color.White else Palette.Muted,
                fontWeight = FontWeight.Medium,
                style = MaterialTheme.typography.bodyMedium,
            )
        }
    }
}

@Composable
private fun Header(title: String, labels: @Composable RowScope.() -> Unit) = Row(
    Modifier.padding(horizontal = SidePadding),
    horizontalArrangement = Arrangement.spacedBy(12.dp),
    verticalAlignment = Alignment.CenterVertically,
) {
    Text(title, color = Color.White, style = MaterialTheme.typography.titleMedium)
    labels()
}

/**
 * A big card on the left with smaller ones following to the right. Moving right slides the next
 * card into the big spot. The [lead] cards are the same whichever of the [rows] is showing.
 * Leaving and coming back starts again from the first card.
 */
@Composable
fun CardRow(
    lead: List<Face>,
    rows: List<TileRow>,
    onHold: (Face) -> Unit,
    onOpenVideo: (Tile) -> Unit,
    onOpenApp: (String) -> Unit,
    appHint: String? = null,
    header: @Composable (row: Int) -> Unit,
) {
    val state = remember { CarouselState() }
    var row by remember { mutableIntStateOf(0) }
    // Where each row was left, so swapping away and back doesn't lose your place.
    val places = remember(rows) { IntArray(rows.size) { lead.size } }
    // Runs from 1 or -1 to 0 as a new row slides in from below or above.
    val slide = remember { Animatable(0f) }
    val scope = rememberCoroutineScope()

    val showing = rows.getOrNull(row) ?: rows.firstOrNull()
    val faces = remember(lead, showing) { lead + showing?.tiles.orEmpty().map { Face.Video(it) } }
    val interactions = remember { MutableInteractionSource() }
    val focused by interactions.collectIsFocusedAsState()
    LaunchedEffect(rows, focused) {
        if (!focused || row > rows.lastIndex || state.index > faces.lastIndex) {
            row = 0
            places.fill(lead.size)
            state.reset()
        }
    }
    // Fetch the first pictures of the rows not showing, so a swap doesn't slide in blank cards.
    val context = LocalContext.current
    LaunchedEffect(rows, focused) {
        if (focused) rows.drop(1).flatMap { it.tiles.take(VISIBLE_AHEAD + 1) }.mapNotNull { it.artwork }.forEach {
            SingletonImageLoader.get(context).enqueue(ImageRequest.Builder(context).data(it).size(PRELOAD_WIDTH, PRELOAD_HEIGHT).build())
        }
    }
    FollowSelection(state)

    val selected = faces[state.index.coerceAtMost(faces.lastIndex)]
    Column(
        Modifier
            .fillMaxWidth()
            .turnsWithRemote { step -> state.index = (state.index + step).coerceIn(faces.indices) }
            .swapsWithRemote({ state.index >= lead.size }) { direction ->
                if (row + direction !in rows.indices) return@swapsWithRemote false
                places[row] = state.index
                row += direction
                state.index = places[row]
                scope.launch {
                    slide.snapTo(direction.toFloat())
                    state.position.snapTo(state.index.toFloat())
                    slide.animateTo(0f, spring(stiffness = 700f))
                }
                true
            }
            .combinedClickable(interactions, indication = null, onLongClick = { onHold(selected) }) {
                when (selected) {
                    is Face.App -> onOpenApp(selected.app.packageName)
                    is Face.Button -> onOpenVideo(selected.button.tile)
                    is Face.Video -> onOpenVideo(selected.tile)
                }
            }
            .padding(vertical = 8.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp),
    ) {
        header(row)
        Box(Modifier.fillMaxWidth().height(BigCard.height)) {
            // One extra card each side of what's visible, so the next one is ready to slide in.
            for (slot in (state.index - 2).coerceAtLeast(0)..(state.index + VISIBLE_AHEAD + 1).coerceAtMost(faces.lastIndex)) {
                val isLead = slot < lead.size
                key(if (isLead) "lead" else showing?.label, slot) {
                    CarouselCard(
                        BigCard,
                        Modifier,
                        place = {
                            placeInRow(slot - state.position.value)
                            if (!isLead) {
                                translationY = slide.value * size.height * 0.4f
                                alpha = 1f - abs(slide.value)
                            }
                        },
                    ) {
                        when (val face = faces[slot]) {
                            is Face.App -> AppFace(face.app)
                            is Face.Button -> ButtonFace(face.button)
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
                    appHint,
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
    val away = abs(d).coerceAtMost(1f)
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
fun BoxScope.TileFace(tile: Tile) {
    if (tile.packageName == SPOTIFY_PACKAGE) {
        // Covers are square, so show all of it, with a faint copy filling the sides.
        AsyncImage(tile.artwork, null, Modifier.fillMaxSize(), alpha = 0.3f, contentScale = ContentScale.Crop)
        AsyncImage(tile.artwork, tile.title, Modifier.fillMaxSize(), contentScale = ContentScale.Fit)
    } else {
        AsyncImage(tile.artwork, tile.title, Modifier.fillMaxSize(), contentScale = ContentScale.Crop)
    }
    tile.badge?.let {
        Text(
            it,
            Modifier.padding(10.dp).background(Palette.Background.copy(alpha = 0.8f), RoundedCornerShape(6.dp)).padding(horizontal = 10.dp, vertical = 4.dp),
            color = Color.White,
            fontWeight = FontWeight.SemiBold,
            style = MaterialTheme.typography.bodyMedium,
        )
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
private fun Caption(selected: Face, appHint: String?, modifier: Modifier) {
    val (title, detail) = when (selected) {
        is Face.App -> "Open ${selected.app.name}" to appHint
        is Face.Button -> selected.button.tile.title to selected.button.tile.detail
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
