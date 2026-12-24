package com.kakapodigital.tvlauncher

import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.combinedClickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.interaction.collectIsFocusedAsState
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxScope
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.key
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.input.key.key
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.DpSize
import androidx.compose.ui.unit.dp
import androidx.compose.ui.zIndex
import androidx.tv.material3.MaterialTheme
import androidx.tv.material3.Text
import coil3.compose.AsyncImage
import kotlin.math.abs
import kotlin.math.min
import kotlin.math.sign

private val CardSize = DpSize(464.dp, 261.dp)
private const val VISIBLE_EACH_SIDE = 2

/**
 * A looping carousel: a large centre card, with its neighbours angled back and dimmed either side.
 *
 * The selected index runs on past both ends, and cards are picked from it by wrapping. The movement
 * is only read while drawing, never while composing, which keeps it smooth on slow hardware.
 *
 * With no cards it still shows one saying so, because the rest of the page moves focus through here.
 */
@Composable
fun HeroCarousel(cards: List<HeroCard>, state: CarouselState, modifier: Modifier = Modifier, onHold: (HeroCard) -> Unit, onOpen: (HeroCard) -> Unit) {
    LaunchedEffect(cards) { state.reset() }
    FollowSelection(state)
    val interactions = remember { MutableInteractionSource() }
    val focused by interactions.collectIsFocusedAsState()

    Box(
        modifier
            .fillMaxWidth()
            .height(CardSize.height + 24.dp)
            .turnsWithRemote { step -> if (cards.size > 1) state.index += step }
            .combinedClickable(
                interactions,
                indication = null,
                onLongClick = { if (cards.isNotEmpty()) onHold(cards[state.index.mod(cards.size)]) },
            ) {
                if (cards.isNotEmpty()) onOpen(cards[state.index.mod(cards.size)])
            },
        contentAlignment = Alignment.Center,
    ) {
        // One extra card each side, invisible at rest, so the next one is ready to slide in.
        val reach = min(VISIBLE_EACH_SIDE + 1, (cards.size - 1) / 2)
        for (slot in state.index - reach..state.index + reach) {
            key(slot) {
                CarouselCard(
                    CardSize,
                    Modifier.zIndex(-abs(slot - state.index).toFloat()),
                    place = {
                        val d = slot - state.position.value
                        val away = abs(d)
                        val near = min(away, 1f)
                        scaleX = 1f - 0.17f * min(away, 3f)
                        scaleY = scaleX
                        translationX = sign(d) * size.width * (0.60f * near + 0.30f * (away - near))
                        rotationY = -d.coerceIn(-1f, 1f) * 32f
                        cameraDistance = 14f * density
                        alpha = (VISIBLE_EACH_SIDE + 1 - away).coerceIn(0f, 1f)
                        dimBy((away * 0.36f).coerceAtMost(0.8f))
                    },
                ) {
                    val card = if (cards.isEmpty()) null else cards[slot.mod(cards.size)]
                    when (card) {
                        null -> EmptyFace()
                        is HeroCard.Button -> ButtonFace(card.button.run { copy(tile = tile.copy(titleOnCard = true)) })
                        is HeroCard.Video -> VideoFace(card.video, card.appName)
                    }
                }
            }
        }
        if (focused) SelectionFrame(CardSize, Modifier.zIndex(1f))
    }
}

@Composable
private fun VideoFace(video: WatchNextItem, appName: String) {
    Box(Modifier.fillMaxSize()) {
        AsyncImage(video.artwork, video.headline, Modifier.fillMaxSize(), contentScale = ContentScale.Crop)
        Column(
            Modifier
                .align(Alignment.BottomStart)
                .fillMaxWidth()
                .background(Brush.verticalGradient(listOf(Color.Transparent, Palette.Background.copy(alpha = 0.92f))))
                .padding(start = 20.dp, end = 20.dp, top = 48.dp, bottom = 16.dp),
            verticalArrangement = Arrangement.spacedBy(2.dp),
        ) {
            Text(
                video.headline,
                color = Color.White,
                fontWeight = FontWeight.SemiBold,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
                style = MaterialTheme.typography.titleLarge,
            )
            OneLine(listOfNotNull(appName.ifEmpty { null }, video.subline).joinToString(" · "), Palette.Muted)
            video.progress?.takeIf { it > 0f }?.let { watched ->
                Box(
                    Modifier.padding(top = 8.dp).fillMaxWidth().height(4.dp).clip(RoundedCornerShape(2.dp))
                        .background(Color.White.copy(alpha = 0.25f)),
                ) {
                    Box(Modifier.fillMaxWidth(watched).height(4.dp).background(Palette.Accent))
                }
            }
        }
    }
}

@Composable
private fun EmptyFace() {
    Column(
        Modifier.fillMaxSize().background(Palette.Card).padding(28.dp),
        verticalArrangement = Arrangement.spacedBy(4.dp, Alignment.Bottom),
    ) {
        Text("Nothing in progress", color = Color.White, fontWeight = FontWeight.SemiBold, style = MaterialTheme.typography.titleLarge)
        Text("What you're partway through will show up here", color = Palette.Muted, style = MaterialTheme.typography.bodyLarge)
    }
}

/** One of the app's shortcuts, or whatever was pinned. */
@Composable
fun BoxScope.ButtonFace(button: QuickButton) = when (button.kind) {
    ButtonKind.Live -> ShortcutFace(button.tile, listOf(Palette.LiveRed, Color(0xFF3A0D12)), isLive = true)
    ButtonKind.Link -> ShortcutFace(button.tile, listOf(Color(0xFF1F5C4A), Color(0xFF0C211B)), isLive = false)
    ButtonKind.Pinned -> {
        TileFace(button.tile)
        Image(
            painterResource(R.drawable.pin),
            "Pinned",
            Modifier.align(Alignment.TopEnd).padding(12.dp).background(Palette.Background.copy(alpha = 0.8f), CircleShape).padding(7.dp).size(18.dp),
        )
    }
}

@Composable
private fun ShortcutFace(tile: Tile, colors: List<Color>, isLive: Boolean) {
    Column(
        Modifier.fillMaxSize()
            .background(Brush.linearGradient(colors))
            .padding(28.dp),
        verticalArrangement = Arrangement.spacedBy(4.dp, Alignment.Bottom),
    ) {
        if (isLive) Text(
            "LIVE",
            Modifier.background(Color.White, RoundedCornerShape(4.dp)).padding(horizontal = 8.dp, vertical = 2.dp),
            color = Palette.LiveRed,
            fontWeight = FontWeight.Bold,
            style = MaterialTheme.typography.labelMedium,
        )
        Text(tile.title, color = Color.White, fontWeight = FontWeight.Bold, maxLines = 2, overflow = TextOverflow.Ellipsis, style = MaterialTheme.typography.displaySmall)
        tile.detail?.let { Text(it, color = Color.White, style = MaterialTheme.typography.bodyLarge) }
    }
}
