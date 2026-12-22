package com.kakapodigital.tvlauncher

import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.spring
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxScope
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.wrapContentSize
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.ColorFilter
import androidx.compose.ui.graphics.CompositingStrategy
import androidx.compose.ui.graphics.GraphicsLayerScope
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.input.key.Key
import androidx.compose.ui.input.key.KeyEventType
import androidx.compose.ui.input.key.key
import androidx.compose.ui.input.key.onPreviewKeyEvent
import androidx.compose.ui.input.key.type
import androidx.compose.ui.unit.DpSize
import androidx.compose.ui.unit.dp

val CardShape = RoundedCornerShape(20.dp)

/** Which card is selected, and where the carousel has got to on its way there. */
class CarouselState {
    var index by mutableIntStateOf(0)
    val position = Animatable(0f)

    suspend fun reset() {
        index = 0
        position.snapTo(0f)
    }
}

/** Slides to the selected card. Holding the button down just keeps moving the target. */
@Composable
fun FollowSelection(state: CarouselState) = LaunchedEffect(state.index) {
    state.position.animateTo(state.index.toFloat(), spring(stiffness = 700f))
}

/** Left and right turn the carousel instead of moving focus. */
fun Modifier.turnsWithRemote(onStep: (Int) -> Unit) = onPreviewKeyEvent { event ->
    val step = when (event.key) {
        Key.DirectionLeft -> -1
        Key.DirectionRight -> 1
        else -> 0
    }
    if (step != 0 && event.type == KeyEventType.KeyDown) onStep(step)
    step != 0
}

/**
 * While [active], up and down go to [onSwap] first. It returns false when there's no row that way,
 * and focus moves on as usual. One press is one step: holding the button does nothing more.
 */
fun Modifier.swapsWithRemote(active: () -> Boolean, onSwap: (Int) -> Boolean) = onPreviewKeyEvent { event ->
    val direction = when (event.key) {
        Key.DirectionUp -> -1
        Key.DirectionDown -> 1
        else -> 0
    }
    if (direction == 0 || event.type != KeyEventType.KeyDown || !active()) return@onPreviewKeyEvent false
    event.nativeKeyEvent.repeatCount > 0 || onSwap(direction)
}

/** A fresh press of up. Holding it, to scroll back up the page, stops here and doesn't count. */
fun Modifier.onUp(action: () -> Unit) = onPreviewKeyEvent { event ->
    if (event.key != Key.DirectionUp || event.type != KeyEventType.KeyDown) return@onPreviewKeyEvent false
    if (event.nativeKeyEvent.repeatCount == 0) action()
    true
}

/**
 * A card that [place] moves, scales and dims.
 *
 * The card is drawn once into a texture, and from then on only the texture moves. Redrawing rounded
 * cards every frame is far too slow on a Chromecast, so anything that changes while moving must be
 * set on the layer in [place], not drawn inside [content].
 */
@Composable
fun CarouselCard(size: DpSize, modifier: Modifier, place: GraphicsLayerScope.() -> Unit, content: @Composable BoxScope.() -> Unit) {
    Box(
        modifier
            .size(size)
            .graphicsLayer {
                compositingStrategy = CompositingStrategy.Offscreen
                place()
            }
            .clip(CardShape)
            .background(Palette.Card)
            .border(1.dp, Color.White.copy(alpha = 0.15f), CardShape),
        content = content,
    )
}

fun GraphicsLayerScope.dimBy(amount: Float) {
    val light = 1f - amount
    colorFilter = ColorFilter.lighting(Color(light, light, light), Color.Black)
}

/**
 * Marks the selected spot, and stays put while the cards move under it. It sits just outside the
 * card, so it still shows around a white one.
 */
@Composable
fun SelectionFrame(size: DpSize, modifier: Modifier = Modifier) =
    Box(
        modifier
            .size(size)
            .wrapContentSize(unbounded = true)
            .size(size + DpSize(12.dp, 12.dp))
            .border(3.dp, Color.White.copy(alpha = 0.9f), RoundedCornerShape(26.dp)),
    )
