package com.kakapodigital.tvlauncher

import android.content.Intent
import android.net.Uri
import androidx.activity.compose.BackHandler
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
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
import androidx.compose.ui.unit.dp
import androidx.tv.material3.MaterialTheme
import androidx.tv.material3.Text
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext

enum class SetupStep { Country, Services }

@Composable
fun CountryScreen(current: String?, onBack: () -> Unit, onChoose: (String) -> Unit) {
    val context = LocalContext.current
    val start = remember { COUNTRIES.indexOfFirst { it.code == (current ?: Choices.likelyCountry(context)) }.coerceAtLeast(0) }
    val rows = remember { COUNTRIES.map { Row(it.code, it.name, action = "Choose", faded = it.code != current) { onChoose(it.code) } } }
    BackHandler { onBack() }
    PickList("Which country are you in?", "Suggestions and search will only show what you can watch there.", rows, start)
}

/** [home] changes whenever the home screen does, such as when someone comes back from installing an app. */
@Composable
fun ServicesScreen(
    country: String,
    home: Home?,
    onChangeCountry: () -> Unit,
    onTurn: (Service, on: Boolean) -> Unit,
    onStart: (Intent) -> Unit,
    onDone: () -> Unit,
) {
    val context = LocalContext.current
    var available by remember { mutableStateOf<List<Service>?>(null) }
    var failed by remember { mutableStateOf(false) }
    var icons by remember { mutableStateOf<Map<String, AppCard>>(emptyMap()) }
    var on by remember { mutableStateOf<Set<String>>(emptySet()) }

    LaunchedEffect(country) {
        val found = withContext(Dispatchers.IO) { Choices.available(context, country) }
        failed = found == null
        available = found ?: SERVICES
    }
    LaunchedEffect(home, available) {
        val services = available ?: return@LaunchedEffect
        withContext(Dispatchers.IO) {
            val installed = services.mapNotNull { Apps.card(context, it.packageName) }.associateBy { it.packageName }
            val active = Choices.active(context, Apps.sections(context)).map { it.packageName }.toSet()
            icons = installed
            on = active
        }
    }
    BackHandler { onDone() }

    val (installed, others) = available.orEmpty().partition { it.packageName in icons }
    val rows = buildList {
        add(Row("country", "Country: ${COUNTRIES.firstOrNull { it.code == country }?.name}", action = "Change", onPress = onChangeCountry))
        installed.forEach { service ->
            val isOn = service.packageName in on
            add(
                Row(service.packageName, service.name, icons[service.packageName], if (isOn) "Turn off" else "Turn on", faded = !isOn, state = if (isOn) "✓  On" else "Off") {
                    on = if (isOn) on - service.packageName else on + service.packageName
                    onTurn(service, !isOn)
                },
            )
        }
        add(Row("done", "Done", action = "Finish", symbol = "✓", onPress = onDone))
        // Without the list for this country, there's no knowing which of the rest it has.
        if (!failed) others.forEachIndexed { index, service ->
            add(
                Row(service.packageName, service.name, action = "Install", symbol = "+", faded = true, heading = "Not installed on this TV".takeIf { index == 0 }) {
                    onStart(Intent(Intent.ACTION_VIEW, Uri.parse("market://details?id=${service.packageName}")).setPackage("com.android.vending"))
                },
            )
        }
    }
    val hint = when {
        available == null -> "Loading…"
        failed -> "Couldn't load the full list. Check the TV's internet connection."
        else -> "Turn on the ones you have. Suggestions and search only use those."
    }
    PickList("Your streaming services", hint, rows, start = 0)
}

private class Row(
    val id: String,
    val name: String,
    val app: AppCard? = null,
    val action: String,
    val symbol: String = "",
    val faded: Boolean = false,
    val state: String? = null,
    val heading: String? = null,
    val onPress: () -> Unit,
)

/** A list where the middle button does one thing to each row. */
@Composable
private fun PickList(title: String, hint: String, rows: List<Row>, start: Int) {
    var selected by remember { mutableIntStateOf(start) }
    val current = selected.coerceIn(rows.indices)
    val focus = remember { FocusRequester() }
    val scroll = rememberLazyListState((start - 2).coerceAtLeast(0))
    LaunchedEffect(Unit) { focus.requestFocus() }
    LaunchedEffect(current) { scroll.animateScrollToItem((current - 2).coerceAtLeast(0)) }

    Column(
        Modifier
            .fillMaxSize()
            .onPreviewKeyEvent { event ->
                val step = when (event.key) {
                    Key.DirectionUp -> -1
                    Key.DirectionDown -> 1
                    Key.DirectionLeft, Key.DirectionRight -> 0
                    else -> return@onPreviewKeyEvent false
                }
                if (event.type == KeyEventType.KeyDown) selected = (current + step).coerceIn(rows.indices)
                true
            }
            .focusRequester(focus)
            .clickable(remember { MutableInteractionSource() }, indication = null) { rows[current].onPress() }
            .padding(start = SidePadding, end = SidePadding, top = 28.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp),
    ) {
        Text(title, color = Color.White, style = MaterialTheme.typography.headlineSmall)
        OneLine(hint, Palette.Muted)
        LazyColumn(
            Modifier.fillMaxSize(),
            state = scroll,
            contentPadding = PaddingValues(bottom = 40.dp),
            verticalArrangement = Arrangement.spacedBy(6.dp),
            userScrollEnabled = false,
        ) {
            itemsIndexed(rows, key = { _, row -> row.id }) { index, row ->
                Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                    row.heading?.let { Text(it, Modifier.padding(top = 12.dp), color = Palette.Muted, style = MaterialTheme.typography.titleSmall) }
                    PickLine(row.name, row.app?.icon, row.symbol, selected = index == current, faded = row.faded) {
                        row.state?.let { OneLine(it, if (row.faded) Palette.Muted else Palette.Accent) }
                        if (index == current) Choice(row.action, chosen = true)
                    }
                }
            }
        }
    }
}
