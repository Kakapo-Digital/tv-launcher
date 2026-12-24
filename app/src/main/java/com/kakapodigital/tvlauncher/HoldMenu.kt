package com.kakapodigital.tvlauncher

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyListState
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.input.key.Key
import androidx.compose.ui.input.key.KeyEvent
import androidx.compose.ui.input.key.KeyEventType
import androidx.compose.ui.input.key.key
import androidx.compose.ui.input.key.type
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.tv.material3.MaterialTheme
import androidx.tv.material3.Text

class MenuOption(val label: String, val action: () -> Unit = {})

/**
 * What holding OK on a card offers.
 *
 * It takes the remote's presses without taking focus, so closing it leaves you where you were. The
 * press that opened it is still held at first, so only a new press of OK chooses something. Back goes
 * to the [previous] menu, if this one opened from another.
 */
class HoldMenu(val title: String, val detail: String?, val options: List<MenuOption>, val previous: HoldMenu? = null) {
    var selected by mutableIntStateOf(0)
        private set
    private var pressed = false

    /** Whether the menu used the event. */
    fun onKey(event: KeyEvent, onClose: () -> Unit): Boolean {
        val down = event.type == KeyEventType.KeyDown
        when (event.key) {
            Key.DirectionUp -> if (down) selected = (selected - 1).coerceAtLeast(0)
            Key.DirectionDown -> if (down) selected = (selected + 1).coerceAtMost(options.lastIndex)
            Key.DirectionLeft, Key.DirectionRight -> {}
            Key.DirectionCenter, Key.Enter, Key.NumPadEnter -> when {
                down -> if (event.nativeKeyEvent.repeatCount == 0) pressed = true
                // The end of the hold that opened it belongs to the card.
                !pressed -> return false
                else -> {
                    onClose()
                    options[selected].action()
                }
            }
            else -> return false
        }
        return true
    }
}

/**
 * The menu for [face], given all the [buttons] there are and its app's [shortcuts]. [appName] is null
 * if the app isn't on the home screen. A choice that needs another question calls [open] to ask it.
 */
fun holdMenu(
    face: Face,
    appName: String?,
    buttons: List<QuickButton>,
    shortcuts: List<AppShortcut>,
    open: (HoldMenu) -> Unit,
    change: (List<QuickButton>) -> Unit,
): HoldMenu {
    fun menu(title: String, detail: String?, vararg options: MenuOption) = HoldMenu(title, detail, options.toList() + MenuOption("Cancel"))

    if (face is Face.App) {
        val more = shortcuts.notIn(buttons)
        val detail = if (more.isEmpty()) "Hold the middle button on a movie or show to pin it here." else "Add a button beside the app."
        lateinit var first: HoldMenu
        first = menu(
            face.app.name,
            detail,
            *more.map { shortcut ->
                val only = shortcut.variants.singleOrNull()
                if (only != null) {
                    MenuOption("Add ${listOfNotNull(shortcut.name, only.name).joinToString(" · ")}") { change(buttons + shortcut.button(only)) }
                } else {
                    MenuOption("Add ${shortcut.name}…") {
                        open(HoldMenu(shortcut.name, "Which one?", shortcut.variants.map { MenuOption(it.name.orEmpty()) { change(buttons + shortcut.button(it)) } }, first))
                    }
                }
            }.toTypedArray(),
        )
        return first
    }

    val tile = if (face is Face.Button) face.button.tile else (face as Face.Video).tile
    val id = if (face is Face.Button) face.button.id else buttonId(tile.packageName, tile.title)
    val pinned = buttons.firstOrNull { it.id == id }
    return when {
        appName == null -> menu(tile.title, "To pin this, first add its app in Edit home.")
        pinned == null -> menu(
            tile.title,
            null,
            MenuOption("Pin beside $appName") { change(buttons + tile.toButton(onTop = false)) },
            MenuOption("Pin beside $appName and at the top") { change(buttons + tile.toButton(onTop = true)) },
        )
        else -> menu(
            tile.title,
            null,
            MenuOption(if (pinned.onTop) "Take off the top" else "Show at the top too") {
                change(buttons.map { if (it.id == id) it.copy(onTop = !it.onTop) else it })
            },
            MenuOption(if (pinned.kind == ButtonKind.Pinned) "Unpin" else "Remove") { change(buttons.filter { it.id != id }) },
        )
    }
}

/** The ones not added yet. A shortcut with variants is still offered until it has no more to add. */
fun List<AppShortcut>.notIn(buttons: List<QuickButton>): List<AppShortcut> {
    val added = buttons.map { it.id }.toSet()
    return mapNotNull { shortcut -> shortcut.copy(variants = shortcut.variants.filter { shortcut.button(it).id !in added }).takeIf { it.variants.isNotEmpty() } }
}

@Composable
fun HoldMenuPanel(menu: HoldMenu) {
    Box(Modifier.fillMaxSize().background(Color.Black.copy(alpha = 0.65f)), contentAlignment = Alignment.Center) {
        Column(
            Modifier.width(400.dp).background(Palette.Card, CardShape).padding(24.dp),
            verticalArrangement = Arrangement.spacedBy(8.dp),
        ) {
            Text(menu.title, color = Color.White, fontWeight = FontWeight.SemiBold, maxLines = 2, style = MaterialTheme.typography.titleLarge)
            menu.detail?.let { Text(it, color = Palette.Muted, style = MaterialTheme.typography.bodyMedium) }
            // An app can have more shortcuts than fit on the screen.
            val list = remember(menu) { LazyListState() }
            LaunchedEffect(menu, menu.selected) { list.animateScrollToItem((menu.selected - 2).coerceAtLeast(0)) }
            LazyColumn(Modifier.heightIn(max = 300.dp), list, verticalArrangement = Arrangement.spacedBy(8.dp), userScrollEnabled = false) {
                itemsIndexed(menu.options) { index, option ->
                    val selected = index == menu.selected
                    Text(
                        option.label,
                        Modifier
                            .fillMaxWidth()
                            .background(if (selected) Color.White else Color.White.copy(alpha = 0.08f), RoundedCornerShape(12.dp))
                            .padding(horizontal = 16.dp, vertical = 10.dp),
                        color = if (selected) Palette.Background else Color.White,
                        fontWeight = FontWeight.Medium,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                        style = MaterialTheme.typography.bodyLarge,
                    )
                }
            }
        }
    }
}
