package com.stash.logger.ui

import androidx.compose.material3.Switch
import android.content.pm.ApplicationInfo
import android.content.Intent
import android.content.Context
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawingPadding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.grid.GridCells
import androidx.compose.foundation.lazy.grid.GridItemSpan
import androidx.compose.foundation.lazy.grid.LazyVerticalGrid
import androidx.compose.foundation.lazy.grid.items
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.outlined.ArrowBack
import androidx.compose.material.icons.outlined.CheckCircle
import androidx.compose.material.icons.outlined.Search
import androidx.compose.material3.Checkbox
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.stash.logger.App
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.async
import kotlinx.coroutines.awaitAll
import kotlinx.coroutines.withContext

@Composable
private fun TopRow(title: String, onBack: () -> Unit) {
    Row(Modifier.fillMaxWidth().padding(horizontal = 4.dp, vertical = 8.dp), verticalAlignment = Alignment.CenterVertically) {
        IconButton(onBack) { Icon(Icons.AutoMirrored.Outlined.ArrowBack, "Back") }
        Text(title, style = MaterialTheme.typography.titleLarge)
    }
}

/** Every theme as a small picture of itself. */
@Composable
fun ThemePage(app: App, onTheme: (String) -> Unit, onBack: () -> Unit) {
    var chosen by remember { mutableStateOf(app.prefs.theme) }
    fun choose(name: String) { chosen = name; app.prefs.theme = name; onTheme(name) }

    Column(Modifier.fillMaxSize().safeDrawingPadding()) {
        TopRow("Theme", onBack)
        LazyVerticalGrid(
            GridCells.Fixed(2), Modifier.padding(horizontal = 16.dp),
            horizontalArrangement = Arrangement.spacedBy(12.dp), verticalArrangement = Arrangement.spacedBy(12.dp),
        ) {
            item(span = { GridItemSpan(maxLineSpan) }) {
                CardBox(selected = chosen == "System") {
                    Row(Modifier.clickable { choose("System") }.padding(16.dp), verticalAlignment = Alignment.CenterVertically) {
                        Column(Modifier.weight(1f)) {
                            Text("System", style = MaterialTheme.typography.titleSmall)
                            Text("Light or dark, following your phone", style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                        }
                        if (chosen == "System") Icon(Icons.Outlined.CheckCircle, "Selected", tint = MaterialTheme.colorScheme.primary)
                    }
                }
            }
            items(PALETTES, key = { it.name }) { ThemeCard(it, chosen == it.name) { choose(it.name) } }
            item(span = { GridItemSpan(maxLineSpan) }) { Spacer(Modifier.height(8.dp)) }
        }
    }
}

@Composable
private fun ThemeCard(palette: Palette, selected: Boolean, onClick: () -> Unit) {
    val accent = Color(palette.accent)
    Surface(
        onClick = onClick,
        shape = RoundedCornerShape(20.dp),
        color = Color(palette.background),
        border = BorderStroke(
            if (selected) 3.dp else 1.dp,
            if (selected) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.outlineVariant,
        ),
    ) {
        Column(Modifier.padding(12.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
            repeat(2) {
                Row(
                    Modifier.fillMaxWidth().background(Color(palette.card), RoundedCornerShape(10.dp)).padding(8.dp),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    Box(Modifier.size(20.dp).background(Color(palette.container), CircleShape))
                    Spacer(Modifier.width(8.dp))
                    Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
                        Box(Modifier.size(width = 56.dp, height = 6.dp).background(Color(palette.text), CircleShape))
                        Box(Modifier.size(width = 36.dp, height = 6.dp).background(Color(palette.muted), CircleShape))
                    }
                }
            }
            Row(verticalAlignment = Alignment.CenterVertically) {
                Text(palette.name, Modifier.weight(1f), color = Color(palette.text), style = MaterialTheme.typography.labelLarge)
                if (selected) Icon(Icons.Outlined.CheckCircle, "Selected", Modifier.size(20.dp), tint = accent)
                else Box(Modifier.size(16.dp).background(accent, CircleShape))
            }
        }
    }
}

/** [system] marks parts of the phone that have no icon of their own in the app drawer. */
private class Installed(val pkg: String, val appName: String, val system: Boolean)

private var installed: List<Installed>? = null

/** Reading hundreds of app names one after another takes seconds, so several are read at once. */
private suspend fun installedApps(context: Context): List<Installed> = withContext(Dispatchers.IO) {
    val manager = context.packageManager
    val all = manager.getInstalledApplications(0).filter { it.packageName != context.packageName }
    val openable = manager.queryIntentActivities(Intent(Intent.ACTION_MAIN).addCategory(Intent.CATEGORY_LAUNCHER), 0)
        .mapTo(HashSet()) { it.activityInfo.packageName }
    all.chunked(all.size / 8 + 1).map { part ->
        async {
            part.map {
                val system = it.flags and ApplicationInfo.FLAG_SYSTEM != 0 && it.packageName !in openable
                Installed(it.packageName, manager.getApplicationLabel(it).toString(), system)
            }
        }
    }.awaitAll().flatten()
}

/** Every installed app; a ticked one is left out of the log. */
@Composable
fun BlacklistPage(title: String, note: String, initial: Set<String>, onChange: (Set<String>) -> Unit, onBack: () -> Unit) {
    val context = LocalContext.current
    var chosen by remember { mutableStateOf(initial) }
    var query by rememberSaveable { mutableStateOf("") }
    var apps by remember { mutableStateOf<List<Installed>?>(null) }
    var showSystem by rememberSaveable { mutableStateOf(false) }

    LaunchedEffect(Unit) {
        // Already chosen apps first; ticking does not move rows around afterwards.
        fun order(list: List<Installed>) =
            list.sortedWith(compareBy<Installed> { it.pkg !in initial }.thenBy { it.appName.lowercase() })
        // Show the list from last time at once, then refresh it for newly installed apps.
        installed?.let { apps = order(it) }
        val fresh = installedApps(context)
        installed = fresh
        apps = order(fresh)
    }
    fun toggle(pkg: String) { chosen = chosen.toggle(pkg); onChange(chosen) }

    Column(Modifier.fillMaxSize().safeDrawingPadding()) {
        TopRow(title, onBack)
        Text(
            "$note ${chosen.size} selected.", Modifier.padding(horizontal = 20.dp),
            style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant,
        )
        OutlinedTextField(
            query, { query = it }, singleLine = true, shape = CircleShape,
            placeholder = { Text("Search apps") }, leadingIcon = { Icon(Icons.Outlined.Search, null) },
            modifier = Modifier.fillMaxWidth().padding(horizontal = 16.dp, vertical = 12.dp),
        )
        Row(
            Modifier.fillMaxWidth().clickable { showSystem = !showSystem }.padding(horizontal = 20.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Text("Show system apps", Modifier.weight(1f))
            Switch(showSystem, { showSystem = it })
        }
        val all = apps
        if (all == null) {
            CircularProgressIndicator(Modifier.align(Alignment.CenterHorizontally).padding(32.dp))
        } else {
            // A ticked app always shows, so it can be unticked.
            val shown = all.filter {
                (showSystem || !it.system || it.pkg in chosen) &&
                    (it.appName.contains(query.trim(), true) || it.pkg.contains(query.trim(), true))
            }
            LazyColumn(Modifier.padding(horizontal = 16.dp)) {
                items(shown, key = { it.pkg }) { item ->
                    CardBox(selected = item.pkg in chosen) {
                        Row(Modifier.clickable { toggle(item.pkg) }.padding(start = 12.dp, top = 8.dp, bottom = 8.dp, end = 4.dp), verticalAlignment = Alignment.CenterVertically) {
                            AppIcon(item.pkg, item.appName, size = 40)
                            Spacer(Modifier.width(12.dp))
                            Column(Modifier.weight(1f)) {
                                Text(item.appName, style = MaterialTheme.typography.titleSmall, maxLines = 1, overflow = TextOverflow.Ellipsis)
                                Text(
                                    item.pkg, style = MaterialTheme.typography.bodySmall, maxLines = 1, overflow = TextOverflow.Ellipsis,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                                )
                            }
                            Checkbox(item.pkg in chosen, { toggle(item.pkg) })
                        }
                    }
                }
            }
        }
    }
}
