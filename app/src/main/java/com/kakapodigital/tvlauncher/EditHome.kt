package com.kakapodigital.tvlauncher

import android.graphics.drawable.Drawable
import androidx.activity.compose.BackHandler
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.input.key.Key
import androidx.compose.ui.input.key.KeyEventType
import androidx.compose.ui.input.key.key
import androidx.compose.ui.input.key.onPreviewKeyEvent
import androidx.compose.ui.input.key.type
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.tv.material3.MaterialTheme
import androidx.tv.material3.Text
import coil3.compose.AsyncImage
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext

/** A part of the home screen: an app, or a row of suggestions, which has no [icon]. */
data class Section(val id: String, val name: String, val icon: Drawable?)

/** Every section, those on the home screen first. [shown] of them are, in the order they appear. */
data class SectionList(val all: List<Section>, val shown: Int) {
    fun move(from: Int, to: Int): SectionList =
        if (from !in 0 until shown || to !in 0 until shown) this else copy(all = all.moved(from, to))

    /** Takes it off the home screen, to its place by name among the others. */
    fun hide(index: Int): SectionList {
        val section = all[index]
        val others = (all.drop(shown) + section).sortedBy { it.name.lowercase() }
        return SectionList(all.take(shown) - section + others, shown - 1)
    }

    /** Puts it last on the home screen. */
    fun show(index: Int): SectionList = SectionList(all.moved(index, shown), shown + 1)

    private fun List<Section>.moved(from: Int, to: Int) = toMutableList().apply { add(to, removeAt(from)) }
}

/**
 * Chooses which apps and suggestions the home screen has, and their order. Each change is saved as it's made.
 *
 * The list keeps focus itself and works out what each button does, because rows change places
 * under the selection and focus would otherwise get lost along the way.
 */
@Composable
fun EditHome(onDone: () -> Unit) {
    val context = LocalContext.current
    var list by remember { mutableStateOf<SectionList?>(null) }
    var selected by remember { mutableIntStateOf(0) }
    var onHide by remember { mutableStateOf(false) }
    var moving by remember { mutableStateOf(false) }
    val focus = remember { FocusRequester() }
    val scroll = rememberLazyListState()

    LaunchedEffect(Unit) {
        focus.requestFocus()
        list = withContext(Dispatchers.IO) { Apps.all(context) }
    }
    // Keeps a couple of rows in view above the selected one.
    LaunchedEffect(selected) { scroll.animateScrollToItem((selected - 2).coerceAtLeast(0)) }

    fun change(changed: SectionList) {
        // Otherwise the list follows its top row to wherever that has gone.
        scroll.requestScrollToItem(scroll.firstVisibleItemIndex, scroll.firstVisibleItemScrollOffset)
        list = changed
        Apps.save(context, changed.all.take(changed.shown).map { it.id })
    }

    fun step(by: Int) {
        val now = list ?: return
        val to = selected + by
        if (to !in now.all.indices || (moving && to >= now.shown)) return
        if (moving) change(now.move(selected, to))
        selected = to
        onHide = false
    }

    fun press() {
        val now = list ?: return
        if (now.all.isEmpty()) return
        when {
            moving -> moving = false
            selected >= now.shown -> {
                change(now.show(selected))
                selected = now.shown
                onHide = false
            }
            onHide -> {
                change(now.hide(selected))
                onHide = false
            }
            else -> moving = true
        }
    }

    BackHandler { if (moving) moving = false else onDone() }

    Column(
        Modifier
            .fillMaxSize()
            .onPreviewKeyEvent { event ->
                val pressed = event.type == KeyEventType.KeyDown
                when (event.key) {
                    Key.DirectionUp -> if (pressed) step(-1)
                    Key.DirectionDown -> if (pressed) step(1)
                    Key.DirectionLeft -> if (pressed) onHide = false
                    Key.DirectionRight -> if (pressed && !moving) onHide = true
                    else -> return@onPreviewKeyEvent false
                }
                true
            }
            .focusRequester(focus)
            .clickable(remember { MutableInteractionSource() }, indication = null) { press() }
            .padding(start = SidePadding, end = SidePadding, top = 28.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp),
    ) {
        Text("Edit home screen", color = Color.White, style = MaterialTheme.typography.headlineSmall)
        OneLine(
            if (moving) "Up and down to move it, then press the middle button" else "Press Back to finish. Hidden apps are left out of suggestions and search too.",
            if (moving) Palette.Accent else Palette.Muted,
        )
        val now = list ?: return@Column
        LazyColumn(
            Modifier.fillMaxSize(),
            state = scroll,
            contentPadding = PaddingValues(bottom = 40.dp),
            verticalArrangement = Arrangement.spacedBy(6.dp),
            userScrollEnabled = false,
        ) {
            itemsIndexed(now.all, key = { _, section -> section.id }) { index, section ->
                val isShown = index < now.shown
                Column(Modifier.animateItem(), verticalArrangement = Arrangement.spacedBy(6.dp)) {
                    // Part of the row below it, so that row numbers match the list.
                    if (index == now.shown) {
                        Text("Not on the home screen", Modifier.padding(top = 12.dp), color = Palette.Muted, style = MaterialTheme.typography.titleSmall)
                    }
                    PickLine(section.name, section.icon, "★", selected = index == selected, faded = !isShown) {
                        when {
                            index != selected -> {}
                            moving -> Choice("Moving", chosen = true)
                            isShown -> {
                                Choice("Move", chosen = !onHide)
                                Choice("Hide", chosen = onHide)
                            }
                            else -> Choice("Add", chosen = true)
                        }
                    }
                }
            }
        }
    }
}

/** A row in a list of things to choose between. The [symbol] stands in for a missing [icon]. */
@Composable
fun PickLine(name: String, icon: Drawable?, symbol: String, selected: Boolean, faded: Boolean, choices: @Composable () -> Unit) = Row(
    Modifier
        .fillMaxWidth()
        .height(52.dp)
        .background(if (selected) Color.White.copy(alpha = 0.14f) else Palette.Card.copy(alpha = 0.6f), RoundedCornerShape(14.dp))
        .padding(horizontal = 14.dp),
    horizontalArrangement = Arrangement.spacedBy(12.dp),
    verticalAlignment = Alignment.CenterVertically,
) {
    val dim = if (faded) 0.5f else 1f
    if (icon != null) {
        AsyncImage(icon, null, Modifier.size(32.dp), alpha = dim)
    } else if (symbol.isNotEmpty()) {
        Box(Modifier.size(32.dp), contentAlignment = Alignment.Center) {
            Text(symbol, color = Palette.Accent.copy(alpha = dim), style = MaterialTheme.typography.titleLarge)
        }
    }
    OneLine(name, if (faded && !selected) Palette.Muted else Color.White, Modifier.weight(1f), FontWeight.Medium)
    choices()
}

@Composable
fun Choice(text: String, chosen: Boolean) = Text(
    text,
    Modifier
        .background(if (chosen) Color.White else Color.White.copy(alpha = 0.12f), RoundedCornerShape(50))
        .padding(horizontal = 16.dp, vertical = 6.dp),
    color = if (chosen) Palette.Background else Color.White,
    fontWeight = FontWeight.Medium,
    style = MaterialTheme.typography.bodyMedium,
)
