package com.stash.logger.ui

import androidx.compose.ui.draw.clip
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.background
import androidx.activity.compose.BackHandler
import androidx.compose.foundation.combinedClickable
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Button
import androidx.compose.material3.FilterChip
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.SnackbarDuration
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.SnackbarResult
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.stash.logger.App
import com.stash.logger.data.AppGroup
import com.stash.logger.data.Notif
import kotlinx.coroutines.launch
import java.io.File
import java.io.Serializable

data class NotifFilter(
    val apps: Set<String> = emptySet(),
    /** 0 any, 1 today, 7, 30, -1 custom */
    val days: Int = 0,
    val from: Long = 0,
    val to: Long = Long.MAX_VALUE,
    val categories: Set<String> = emptySet(),
    /** 0 any, 1 high, 2 default, 3 silent */
    val importance: Int = 0,
    val ongoing: Boolean = false,
    val image: Boolean = false,
    val actions: Boolean = false,
    val removed: Boolean = false,
    val updated: Boolean = false,
    val removedByApp: Boolean = false,
    /** 0 newest, 1 oldest, 2 app name */
    val sort: Int = 0,
) : Serializable

private val CATEGORIES = listOf(
    "msg" to "Message", "email" to "Email", "call" to "Call", "promo" to "Promo", "sys" to "System",
    "social" to "Social", "alarm" to "Alarm", "event" to "Event", "progress" to "Progress",
    "transport" to "Media", "reminder" to "Reminder",
)

@Composable
fun NotifList(app: App, snackbar: SnackbarHostState, onOpen: (Long) -> Unit) {
    var filter by rememberSaveable { mutableStateOf(NotifFilter()) }
    var query by rememberSaveable { mutableStateOf("") }
    var searching by rememberSaveable { mutableStateOf(false) }
    var limit by rememberSaveable { mutableIntStateOf(200) }
    var showFilters by remember { mutableStateOf(false) }
    var simple by rememberSaveable { mutableStateOf(app.prefs.simpleNotifs) }
    var grouped by rememberSaveable { mutableStateOf(false) }
    /** The app opened from the grouped view; empty while the apps themselves are listed. */
    var openApp by rememberSaveable { mutableStateOf("") }
    val groupScroll = rememberLazyListState()
    var selected by remember { mutableStateOf(emptySet<Long>()) }
    val scope = rememberCoroutineScope()
    val context = LocalContext.current
    val dao = app.db.notifications()

    val listingApps = grouped && openApp.isEmpty()
    /** The Simple view gives an app's notifications a screen of their own. */
    val appScreen = simple && grouped && openApp.isNotEmpty()
    val applied = if (grouped && openApp.isNotEmpty()) filter.copy(apps = setOf(openApp)) else filter
    val start = when (applied.days) {
        0 -> 0L
        -1 -> applied.from
        else -> startOfDay(applied.days - 1)
    }
    val end = if (applied.days == -1) applied.to else Long.MAX_VALUE
    val (min, max) = when (applied.importance) {
        1 -> 4 to 100
        2 -> 3 to 3
        3 -> -1000 to 2
        else -> -1000 to 100
    }
    val rows by remember(applied, query, limit, start) {
        dao.search(
            likeText(query), applied.apps.isEmpty(), applied.apps.toList(), start, end,
            applied.categories.isEmpty(), applied.categories.toList(), min, max,
            applied.ongoing, applied.image, applied.actions, applied.removed, applied.updated,
            applied.removedByApp, applied.sort, limit,
        )
    }.collectAsState(emptyList())
    val groups by remember(filter, query, start) {
        dao.groups(
            likeText(query), filter.apps.isEmpty(), filter.apps.toList(), start, end,
            filter.categories.isEmpty(), filter.categories.toList(), min, max,
            filter.ongoing, filter.image, filter.actions, filter.removed, filter.updated,
            filter.removedByApp, filter.sort,
        )
    }.collectAsState(emptyList())
    val lines = remember(rows, simple, query, start, end, filter.sort) {
        if (simple) linesOf(rows, query, start, end, filter.sort) else emptyList()
    }
    val today by remember { dao.countSince(startOfDay()) }.collectAsState(0)

    fun delete(ids: List<Long>) {
        scope.launch {
            val chosen = dao.byIds(ids)
            val removed = chosen + dao.copiesOf(ids)
            dao.delete(removed.map { it.id })
            selected = emptySet()
            val result = snackbar.showSnackbar("${chosen.size} deleted", "Undo", duration = SnackbarDuration.Long)
            if (result == SnackbarResult.ActionPerformed) dao.insert(removed)
        }
    }

    BackHandler(enabled = grouped && openApp.isNotEmpty()) { openApp = "" }
    BackHandler(enabled = selected.isNotEmpty()) { selected = emptySet() }

    Column {
        if (selected.isNotEmpty()) {
            SelectionBar(
                selected.size,
                onClose = { selected = emptySet() },
                onAll = { selected = rows.map { it.id }.toSet() },
                onShare = {
                    share(context, rows.filter { it.id in selected }.joinToString("\n\n") { "${it.appName}: ${it.title}\n${it.text}" })
                },
                onDelete = { delete(selected.toList()) },
            )
        } else if (appScreen) {
            val name = groups.firstOrNull { it.pkg == openApp }?.appName ?: rows.firstOrNull { it.pkg == openApp }?.appName ?: openApp
            Row(Modifier.fillMaxWidth().padding(start = 4.dp, end = 12.dp, top = 8.dp, bottom = 8.dp), verticalAlignment = Alignment.CenterVertically) {
                IconButton({ openApp = "" }) { Icon(Ic.Back, "All apps") }
                AppIcon(openApp, name, size = 32)
                Spacer(Modifier.width(12.dp))
                Text(name, Modifier.weight(1f), style = MaterialTheme.typography.titleLarge, maxLines = 1, overflow = TextOverflow.Ellipsis)
                IconButton({ searching = !searching }) { Icon(Ic.Search, "Search") }
                LockButton()
            }
        } else {
            Header("Notifications", "$today logged today", filter != NotifFilter(), { searching = !searching }, { showFilters = true })
        }
        if (searching) SearchField(query, "Search title, text, app", { query = it }) { searching = false; query = "" }

        if (!appScreen) {
            Row(
                Modifier.horizontalScroll(rememberScrollState()).padding(horizontal = 16.dp),
                horizontalArrangement = Arrangement.spacedBy(8.dp),
            ) {
                Pill("All", filter == NotifFilter() && !grouped) { filter = NotifFilter(); grouped = false; openApp = "" }
                Pill("By app", grouped) { grouped = !grouped; openApp = ""; selected = emptySet() }
                Pill("Today", filter.days == 1) { filter = filter.copy(days = if (filter.days == 1) 0 else 1) }
                if (!simple) {
                    Pill("Updated", filter.updated) { filter = filter.copy(updated = !filter.updated) }
                    Pill("Ongoing", filter.ongoing) { filter = filter.copy(ongoing = !filter.ongoing) }
                    Pill("Removed", filter.removed) { filter = filter.copy(removed = !filter.removed) }
                    Pill("Removed by app", filter.removedByApp) { filter = filter.copy(removedByApp = !filter.removedByApp) }
                }
            }
        }

        if (!simple && grouped && openApp.isNotEmpty()) {
            val name = rows.firstOrNull()?.appName ?: groups.firstOrNull { it.pkg == openApp }?.appName ?: openApp
            Row(Modifier.padding(start = 4.dp, end = 16.dp), verticalAlignment = Alignment.CenterVertically) {
                IconButton({ openApp = ""; selected = emptySet() }) { Icon(Ic.Back, "All apps") }
                AppIcon(openApp, name, size = 28)
                Spacer(Modifier.width(10.dp))
                Text(name, style = MaterialTheme.typography.titleMedium, maxLines = 1, overflow = TextOverflow.Ellipsis)
            }
        }

        if (if (listingApps) groups.isEmpty() else rows.isEmpty()) {
            if (query.isEmpty() && filter == NotifFilter()) {
                EmptyState(Ic.Bell, "No notifications yet", "New ones will appear here as they arrive.")
            } else {
                EmptyState(Ic.SearchOff, "Nothing matches", "Try another search, or tap All to clear the filters.")
            }
        }

        if (simple && listingApps) LazyColumn(Modifier.fillMaxWidth().padding(horizontal = 12.dp).padding(top = 8.dp), state = groupScroll) {
            itemsIndexed(groups, key = { _, group -> group.pkg }) { index, group ->
                SimpleApp(group, first = index == 0, last = index == groups.lastIndex) { openApp = group.pkg; limit = 200 }
            }
        } else if (listingApps) LazyColumn(Modifier.fillMaxWidth().padding(horizontal = 12.dp), state = groupScroll) {
            items(groups, key = { it.pkg }) { group ->
                GroupCard(group) { openApp = group.pkg; limit = 200 }
            }
        } else LazyColumn(Modifier.fillMaxWidth().padding(horizontal = 12.dp)) {
            var day = ""
            fun labelOf(at: Long, appName: String) = if (filter.sort == 2 && !appScreen) appName else dayLabel(at)
            // While another app's rows are still loading, they are not shown under this one.
            val shown = if (appScreen) lines.filter { it.row.pkg == openApp } else lines
            if (simple) shown.forEachIndexed { index, line ->
                val label = labelOf(line.at, line.row.appName)
                val firstOfDay = label != day
                val next = shown.getOrNull(index + 1)
                val lastOfDay = next == null || labelOf(next.at, next.row.appName) != label
                if (firstOfDay) {
                    day = label
                    item(key = "h$label${line.key}") { SectionTitle(label) }
                }
                item(key = line.key) {
                    val id = line.row.id
                    SimpleNotif(
                        line, underApp = appScreen, first = firstOfDay, last = lastOfDay,
                        selecting = selected.isNotEmpty(), selected = id in selected,
                        onClick = { if (selected.isEmpty()) onOpen(id) else selected = selected.toggle(id) },
                        onLongClick = { selected = selected.toggle(id) },
                    )
                }
            } else rows.forEach { row ->
                val label = labelOf(row.postedAt, row.appName)
                if (label != day) {
                    day = label
                    item(key = "h$label${row.id}") { SectionTitle(label) }
                }
                item(key = row.id) {
                    NotifCard(
                        row, selecting = selected.isNotEmpty(), selected = row.id in selected,
                        onClick = { if (selected.isEmpty()) onOpen(row.id) else selected = selected.toggle(row.id) },
                        onLongClick = { selected = selected.toggle(row.id) },
                    )
                }
            }
            if (rows.size >= limit) item { TextButton({ limit += 200 }, Modifier.fillMaxWidth()) { Text("Show older") } }
        }
    }

    if (showFilters) {
        val apps by remember { dao.apps() }.collectAsState(emptyList())
        var pickDates by remember { mutableStateOf(false) }
        ModalBottomSheet(onDismissRequest = { showFilters = false }) {
            Column(Modifier.verticalScroll(rememberScrollState()).padding(horizontal = 20.dp, vertical = 8.dp)) {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Text("Filters", Modifier.weight(1f), style = MaterialTheme.typography.titleLarge)
                    TextButton({ filter = NotifFilter() }) { Text("Reset") }
                }
                Chips("View", listOf(true to "Simple", false to "Advanced"), { simple == it }) {
                    simple = it
                    app.prefs.simpleNotifs = it
                    openApp = ""
                    selected = emptySet()
                    // Nothing hidden from the Simple view may keep filtering it.
                    if (it) filter = NotifFilter(apps = filter.apps, days = filter.days, from = filter.from, to = filter.to, sort = filter.sort)
                }
                Chips("Apps", apps.map { it.pkg to it.appName }, { it in filter.apps }) { filter = filter.copy(apps = filter.apps.toggle(it)) }
                Chips("Date", listOf(1 to "Today", 7 to "7 days", 30 to "30 days", -1 to "Custom range"), { filter.days == it }) {
                    if (it == -1) pickDates = true else filter = filter.copy(days = if (filter.days == it) 0 else it)
                }
                if (!simple) {
                    Chips("Category", CATEGORIES, { it in filter.categories }) { filter = filter.copy(categories = filter.categories.toggle(it)) }
                    Chips("Importance", listOf(1 to "High", 2 to "Default", 3 to "Silent"), { filter.importance == it }) {
                        filter = filter.copy(importance = if (filter.importance == it) 0 else it)
                    }
                    Chips(
                        "Type", listOf(0 to "Ongoing", 1 to "Has image", 2 to "Has actions", 3 to "Removed"),
                        { listOf(filter.ongoing, filter.image, filter.actions, filter.removed)[it] },
                    ) {
                        filter = when (it) {
                            0 -> filter.copy(ongoing = !filter.ongoing)
                            1 -> filter.copy(image = !filter.image)
                            2 -> filter.copy(actions = !filter.actions)
                            else -> filter.copy(removed = !filter.removed)
                        }
                    }
                }
                Chips("Sort", listOf(0 to "Newest", 1 to "Oldest", 2 to "App name"), { filter.sort == it }) { filter = filter.copy(sort = it) }
                Button({ showFilters = false }, Modifier.fillMaxWidth().padding(vertical = 16.dp)) {
                    Text("Show ${rows.size}${if (rows.size >= limit) "+" else ""} results")
                }
            }
        }
        if (pickDates) DateRangeDialog({ pickDates = false }) { from, to -> filter = filter.copy(days = -1, from = from, to = to) }
    }
}

@Composable
private fun GroupCard(group: AppGroup, onClick: () -> Unit) {
    CardBox {
        Row(Modifier.clickable(onClick = onClick).padding(16.dp), verticalAlignment = Alignment.CenterVertically) {
            AppIcon(group.pkg, group.appName, size = 44)
            Spacer(Modifier.width(16.dp))
            Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(2.dp)) {
                Text(group.appName, style = MaterialTheme.typography.titleSmall, maxLines = 1, overflow = TextOverflow.Ellipsis)
                Text(
                    "${dayLabel(group.latest)}, ${clockTime(group.latest)}",
                    style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
            }
            Text(
                group.count.toString(),
                Modifier.background(MaterialTheme.colorScheme.primaryContainer, CircleShape)
                    .padding(horizontal = 12.dp, vertical = 4.dp),
                style = MaterialTheme.typography.labelLarge, color = MaterialTheme.colorScheme.onPrimaryContainer,
            )
        }
    }
}

@Composable
fun <T> Chips(title: String, options: List<Pair<T, String>>, isOn: (T) -> Boolean, onClick: (T) -> Unit) {
    if (options.isEmpty()) return
    SectionTitle(title)
    FlowRow(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
        options.forEach { (value, label) -> FilterChip(isOn(value), { onClick(value) }, { Text(label) }) }
    }
}

fun <T> Set<T>.toggle(item: T): Set<T> = if (item in this) this - item else this + item

@Composable
private fun NotifCard(row: Notif, selecting: Boolean, selected: Boolean, onClick: () -> Unit, onLongClick: () -> Unit) {
    val colors = MaterialTheme.colorScheme
    CardBox(selected = selected) {
        Row(Modifier.combinedClickable(onClick = onClick, onLongClick = onLongClick).padding(16.dp)) {
            if (selecting) {
                Icon(if (selected) Ic.Check else Ic.Circle, null, tint = colors.primary)
                Spacer(Modifier.width(12.dp))
            }
            AppIcon(row.pkg, row.appName, size = 40)
            Spacer(Modifier.width(12.dp))
            Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(2.dp)) {
                Row {
                    Text(
                        row.appName, Modifier.weight(1f), style = MaterialTheme.typography.bodySmall,
                        color = colors.onSurfaceVariant, maxLines = 1, overflow = TextOverflow.Ellipsis,
                    )
                    Text(clockTime(row.postedAt), style = MaterialTheme.typography.bodySmall, color = colors.onSurfaceVariant)
                }
                Row {
                    Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(2.dp)) {
                        if (row.title.isNotEmpty()) Text(row.title, style = MaterialTheme.typography.titleSmall, maxLines = 1, overflow = TextOverflow.Ellipsis)
                        if (row.text.isNotEmpty()) Text(
                            row.text, style = MaterialTheme.typography.bodyMedium, color = colors.onSurface.copy(alpha = 0.75f),
                            maxLines = 2, overflow = TextOverflow.Ellipsis,
                        )
                    }
                    remember(row.picturePath, row.iconPath) {
                        listOfNotNull(row.picturePath, row.iconPath).firstOrNull { File(it).exists() }
                    }?.let {
                        Spacer(Modifier.width(12.dp))
                        FileImage(it, Modifier.padding(top = 4.dp).size(48.dp).clip(RoundedCornerShape(12.dp)), ContentScale.Crop)
                    }
                }
                if (row.ongoing || row.history != "[]" || row.removeReason != null) {
                    FlowRow(
                        Modifier.padding(top = 6.dp),
                        horizontalArrangement = Arrangement.spacedBy(6.dp), verticalArrangement = Arrangement.spacedBy(4.dp),
                    ) {
                        if (row.ongoing) Tag("Ongoing", colors.primary)
                        if (row.history != "[]") Tag("Updated", colors.primary)
                        row.removeReason?.let { Tag(it) }
                    }
                }
            }
        }
    }
}
