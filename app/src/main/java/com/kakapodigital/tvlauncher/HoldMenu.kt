package com.kakapodigital.tvlauncher

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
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
import androidx.compose.ui.unit.dp
import androidx.tv.material3.MaterialTheme
import androidx.tv.material3.Text

class MenuOption(val label: String, val action: () -> Unit = {})

/**
 * What holding OK on a card offers.
 *
 * It takes the remote's presses without taking focus, so closing it leaves you where you were. The
 * press that opened it is still held at first, so only a new press of OK chooses something.
 */
class HoldMenu(val title: String, val detail: String?, val options: List<MenuOption>) {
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

/** The menu for [face], given all the [buttons] there are. [appName] is null if the app isn't on the home screen. */
fun holdMenu(face: Face, appName: String?, buttons: List<QuickButton>, change: (List<QuickButton>) -> Unit): HoldMenu {
    fun menu(title: String, detail: String?, vararg options: MenuOption) = HoldMenu(title, detail, options.toList() + MenuOption("Cancel"))

    if (face is Face.App) {
        val more = READY_MADE.filter { ready -> ready.tile.packageName == face.app.packageName && buttons.none { it.id == ready.id } }
        val detail = if (more.isEmpty()) "Hold the middle button on a movie or show to pin it here." else "Add a button beside the app."
        return menu(face.app.name, detail, *more.map { MenuOption("Add ${it.tile.title}") { change(buttons + it.copy(onTop = false)) } }.toTypedArray())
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
            MenuOption(if (pinned.isLive) "Remove" else "Unpin") { change(buttons.filter { it.id != id }) },
        )
    }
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
            menu.options.forEachIndexed { index, option ->
                val selected = index == menu.selected
                Text(
                    option.label,
                    Modifier
                        .fillMaxWidth()
                        .background(if (selected) Color.White else Color.White.copy(alpha = 0.08f), RoundedCornerShape(12.dp))
                        .padding(horizontal = 16.dp, vertical = 10.dp),
                    color = if (selected) Palette.Background else Color.White,
                    fontWeight = FontWeight.Medium,
                    style = MaterialTheme.typography.bodyLarge,
                )
            }
        }
    }
}
