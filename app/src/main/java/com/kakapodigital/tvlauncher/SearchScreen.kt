package com.kakapodigital.tvlauncher

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.focus.onFocusChanged
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.platform.LocalSoftwareKeyboardController
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.unit.dp
import androidx.tv.material3.MaterialTheme
import androidx.tv.material3.Text

/**
 * Search across every service. Everything sits in the top half, since the keyboard covers the rest.
 * Results appear while typing, and the keyboard's search key moves down to them.
 */
@Composable
fun SearchScreen(results: SearchResults, services: String, onSearch: (String) -> Unit, onHold: (Face) -> Unit, onOpenVideo: (Tile) -> Unit) {
    var query by rememberSaveable { mutableStateOf("") }
    var goToResults by remember { mutableStateOf(false) }
    val fieldFocus = remember { FocusRequester() }
    val resultsFocus = remember { FocusRequester() }
    val keyboard = LocalSoftwareKeyboardController.current
    val found = (results as? SearchResults.Found)?.takeIf { it.tiles.isNotEmpty() }

    LaunchedEffect(Unit) {
        fieldFocus.requestFocus()
        keyboard?.show()
    }
    LaunchedEffect(goToResults, found) {
        if (goToResults && found != null) {
            resultsFocus.requestFocus()
            goToResults = false
        }
    }

    Column(Modifier.fillMaxSize().padding(top = 28.dp), verticalArrangement = Arrangement.spacedBy(12.dp)) {
        SearchField(
            query,
            Modifier.padding(horizontal = SidePadding).focusRequester(fieldFocus),
            onChange = {
                query = it
                goToResults = false
                onSearch(it)
            },
            onDone = {
                keyboard?.hide()
                goToResults = true
            },
        )
        if (found != null) {
            Box(Modifier.focusRequester(resultsFocus)) {
                CardRow(emptyList(), listOf(TileRow("Results", found.tiles)), onHold, onOpenVideo, {}) {}
            }
        } else {
            val message = when (results) {
                SearchResults.None -> if (services.isEmpty()) "Turn on a streaming service first: go back, then up to Services" else "Find a movie or TV show on $services"
                SearchResults.Searching -> "Searching…"
                SearchResults.Failed -> "Couldn't search just now. Check the TV's internet connection."
                is SearchResults.Found -> "Nothing called “${results.query}” on your services"
            }
            Text(message, Modifier.padding(horizontal = SidePadding), color = Palette.Muted, style = MaterialTheme.typography.bodyLarge)
        }
        OneLine("Search by TMDB, availability from JustWatch.", Palette.Muted, Modifier.padding(horizontal = SidePadding))
    }
}

@Composable
private fun SearchField(query: String, modifier: Modifier, onChange: (String) -> Unit, onDone: () -> Unit) {
    var focused by remember { mutableStateOf(false) }
    BasicTextField(
        query,
        onChange,
        modifier.onFocusChanged { focused = it.isFocused }.fillMaxWidth(),
        singleLine = true,
        textStyle = MaterialTheme.typography.titleLarge.copy(color = Color.White),
        cursorBrush = SolidColor(Palette.Accent),
        keyboardOptions = KeyboardOptions(imeAction = ImeAction.Search),
        keyboardActions = KeyboardActions(onSearch = { onDone() }),
    ) { field ->
        val shape = RoundedCornerShape(50)
        Box(
            Modifier
                .background(Palette.Card, shape)
                .border(2.dp, if (focused) Color.White else Color.White.copy(alpha = 0.12f), shape)
                .padding(horizontal = 24.dp, vertical = 12.dp),
        ) {
            if (query.isEmpty()) Text("Search movies and TV shows", color = Palette.Muted, style = MaterialTheme.typography.titleLarge)
            field()
        }
    }
}
