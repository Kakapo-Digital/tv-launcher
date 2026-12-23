package com.kakapodigital.tvlauncher

import androidx.activity.compose.BackHandler
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.interaction.collectIsFocusedAsState
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.key
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusProperties
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.tv.material3.MaterialTheme
import androidx.tv.material3.Text

/**
 * Shortcuts to the TV's settings. Edit lists every one this TV has, and pressing one shows or hides
 * it. Edit home screen is always there. [entry] is where focus arrives, and [below] is where down goes.
 */
@Composable
fun SettingsRow(entry: FocusRequester, below: FocusRequester, onOpen: (Shortcut) -> Unit, onEditHome: () -> Unit, onServices: () -> Unit) {
    val context = LocalContext.current
    val available = remember { Shortcuts.available(context) }
    var shown by remember { mutableStateOf(Shortcuts.shown(context)) }
    var editing by remember { mutableStateOf(false) }
    val editFocus = remember { FocusRequester() }
    fun finish() {
        // First, since the button focus is on may be about to go.
        editFocus.requestFocus()
        editing = false
    }

    // The full list is wider than the screen, so start from its beginning.
    LaunchedEffect(editing) { if (editing) entry.requestFocus() }

    val visible = if (editing) available else available.filter { it.id in shown }
    Box(Modifier.fillMaxWidth(), contentAlignment = Alignment.Center) {
        Row(
            Modifier.horizontalScroll(rememberScrollState()).padding(horizontal = SidePadding),
            horizontalArrangement = Arrangement.spacedBy(8.dp),
        ) {
            val down = Modifier.focusProperties { this.down = below }
            visible.forEachIndexed { index, shortcut ->
                key(shortcut.id) {
                    val on = shortcut.id in shown
                    Pill(
                        if (editing) (if (on) "✓  " else "+  ") + shortcut.label else shortcut.label,
                        down.then(if (index == 0) Modifier.focusRequester(entry) else Modifier),
                        faded = editing && !on,
                    ) {
                        if (editing) {
                            shown = if (on) shown - shortcut.id else shown + shortcut.id
                            Shortcuts.save(context, shown)
                        } else {
                            onOpen(shortcut)
                        }
                    }
                }
            }
            if (!editing) {
                key("home") {
                    Pill("Edit home", down.then(if (visible.isEmpty()) Modifier.focusRequester(entry) else Modifier), faded = true, onClick = onEditHome)
                }
                // It's only about suggestions and search, which need a TMDB token.
                if (Search.available) {
                    key("services") { Pill("Services", down, faded = true, onClick = onServices) }
                }
            }
            key("edit") {
                Pill(
                    if (editing) "Done" else "Edit buttons",
                    down.focusRequester(editFocus).then(if (editing && visible.isEmpty()) Modifier.focusRequester(entry) else Modifier),
                    faded = !editing,
                ) { if (editing) finish() else editing = true }
            }
        }
    }
    // After the row, so it's asked before anything else that handles back.
    BackHandler(editing) { finish() }
}

/** A small rounded button that turns white when focused. */
@Composable
fun Pill(text: String, modifier: Modifier = Modifier, faded: Boolean = false, onClick: () -> Unit) {
    val interactions = remember { MutableInteractionSource() }
    val focused by interactions.collectIsFocusedAsState()
    Box(
        modifier
            .height(34.dp)
            .background(if (focused) Color.White else Color.White.copy(alpha = if (faded) 0.05f else 0.12f), RoundedCornerShape(50))
            .clickable(interactions, indication = null, onClick = onClick)
            .padding(horizontal = 16.dp),
        contentAlignment = Alignment.Center,
    ) {
        Text(
            text,
            color = if (focused) Palette.Background else if (faded) Palette.Muted else Color.White,
            fontWeight = FontWeight.Medium,
            maxLines = 1,
            style = MaterialTheme.typography.bodyMedium,
        )
    }
}
