package dev.adi.stash.ui

import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.draw.clip
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.layout.size
import android.content.ClipData
import android.content.ClipDescription
import android.os.PersistableBundle
import android.content.ClipboardManager
import android.content.Context
import android.content.Intent
import android.net.Uri
import androidx.activity.compose.BackHandler
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.combinedClickable
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.luminance
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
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
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.core.content.FileProvider
import dev.adi.stash.App
import dev.adi.stash.data.Clip
import kotlinx.coroutines.launch
import java.io.File

private val CLIP_TYPES = listOf("Link", "Number", "Email", "Text", "Image")

/** Puts an item back on the clipboard. It is marked so Stash does not count it as a new copy. */
fun copyText(context: Context, text: String, sensitive: Boolean = false) =
    setClip(context, ClipData.newPlainText("Stash", text), sensitive)

/** The sensitive mark stops Android from showing the content in its clipboard preview. */
private fun setClip(context: Context, data: ClipData, sensitive: Boolean) {
    if (sensitive) data.description.extras = PersistableBundle().apply { putBoolean(ClipDescription.EXTRA_IS_SENSITIVE, true) }
    context.getSystemService(ClipboardManager::class.java).setPrimaryClip(data)
}

fun share(context: Context, text: String) {
    val send = Intent(Intent.ACTION_SEND).setType("text/plain").putExtra(Intent.EXTRA_TEXT, text.take(100_000))
    context.startActivity(Intent.createChooser(send, null))
}

private fun imageUri(context: Context, path: String): Uri =
    FileProvider.getUriForFile(context, "${context.packageName}.files", File(path))

/** Copies a saved item again, as a picture if it is one. */
fun copyClip(context: Context, clip: Clip) {
    val path = clip.imagePath ?: return copyText(context, clip.text, clip.sensitive)
    val data = ClipData.newUri(context.contentResolver, "Stash", imageUri(context, path))
    setClip(context, data, clip.sensitive)
}

/** Shares the pictures if any are chosen, together with any text; otherwise just the text. */
fun shareClips(context: Context, clips: List<Clip>) {
    val text = clips.filter { it.imagePath == null }.joinToString("\n\n") { it.text }
    val images = clips.mapNotNull { clip -> clip.imagePath?.let { imageUri(context, it) } }
    if (images.isEmpty()) return share(context, text)
    val send = Intent(if (images.size == 1) Intent.ACTION_SEND else Intent.ACTION_SEND_MULTIPLE)
        .setType("image/*")
        .addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
    if (images.size == 1) send.putExtra(Intent.EXTRA_STREAM, images[0])
    else send.putParcelableArrayListExtra(Intent.EXTRA_STREAM, ArrayList(images))
    send.clipData = ClipData.newRawUri(null, images[0]).apply { images.drop(1).forEach { addItem(ClipData.Item(it)) } }
    if (text.isNotEmpty()) send.putExtra(Intent.EXTRA_TEXT, text.take(100_000))
    context.startActivity(Intent.createChooser(send, null))
}

/** The app's name as the launcher shows it; the package name if it has been uninstalled. */
private fun appLabel(context: Context, pkg: String): String =
    if (pkg.isEmpty()) "Unknown app" else appLabels.getOrPut(pkg) {
        runCatching {
            context.packageManager.getApplicationLabel(context.packageManager.getApplicationInfo(pkg, 0)).toString()
        }.getOrDefault(pkg)
    }

/** Looking a name up asks the system, which is too slow to repeat while scrolling. */
private val appLabels = HashMap<String, String>()

@Composable
fun ClipList(app: App, snackbar: SnackbarHostState, onOpen: (Long) -> Unit) {
    var query by rememberSaveable { mutableStateOf("") }
    var searching by rememberSaveable { mutableStateOf(false) }
    var type by rememberSaveable { mutableStateOf("") }
    var apps by rememberSaveable { mutableStateOf(emptySet<String>()) }
    var pinnedOnly by rememberSaveable { mutableStateOf(false) }
    var sensitiveOnly by rememberSaveable { mutableStateOf(false) }
    var days by rememberSaveable { mutableIntStateOf(0) }
    var from by rememberSaveable { mutableStateOf(0L) }
    var to by rememberSaveable { mutableStateOf(Long.MAX_VALUE) }
    var oldest by rememberSaveable { mutableStateOf(false) }
    var limit by rememberSaveable { mutableIntStateOf(200) }
    var showFilters by remember { mutableStateOf(false) }
    var selected by remember { mutableStateOf(emptySet<Long>()) }
    val scope = rememberCoroutineScope()
    val context = LocalContext.current
    val dao = app.db.clips()

    val rows by remember(query, type, apps, pinnedOnly, sensitiveOnly, days, from, to, oldest, limit) {
        val start = when (days) {
            0 -> 0L
            -1 -> from
            else -> startOfDay(days - 1)
        }
        dao.search(likeText(query), type, apps.isEmpty(), apps.toList(), pinnedOnly, sensitiveOnly, start, if (days == -1) to else Long.MAX_VALUE, oldest, limit)
    }.collectAsState(emptyList())
    val today by remember { dao.countSince(startOfDay()) }.collectAsState(0)
    val filtered = type.isNotEmpty() || apps.isNotEmpty() || pinnedOnly || sensitiveOnly || days != 0 || oldest

    fun reset() { type = ""; apps = emptySet(); pinnedOnly = false; sensitiveOnly = false; days = 0; oldest = false }

    fun delete(ids: List<Long>) {
        scope.launch {
            val removed = dao.byIds(ids)
            dao.delete(ids)
            selected = emptySet()
            val result = snackbar.showSnackbar("${removed.size} deleted", "Undo", duration = SnackbarDuration.Long)
            if (result == SnackbarResult.ActionPerformed) dao.insert(removed)
        }
    }

    BackHandler(enabled = selected.isNotEmpty()) { selected = emptySet() }

    Column {
        if (selected.isNotEmpty()) {
            SelectionBar(
                selected.size,
                onClose = { selected = emptySet() },
                onAll = { selected = rows.map { it.id }.toSet() },
                onShare = { shareClips(context, rows.filter { it.id in selected }) },
                onDelete = { delete(selected.toList()) },
            )
        } else {
            Header("Clipboard", "$today copied today", filtered, { searching = !searching }, { showFilters = true })
        }
        if (searching) SearchField(query, "Search copied text", { query = it }) { searching = false; query = "" }

        Row(
            Modifier.horizontalScroll(rememberScrollState()).padding(horizontal = 16.dp),
            horizontalArrangement = Arrangement.spacedBy(8.dp),
        ) {
            Pill("All", !filtered) { reset() }
            CLIP_TYPES.forEach { t -> Pill(t, type == t) { type = if (type == t) "" else t } }
            Pill("Pinned", pinnedOnly) { pinnedOnly = !pinnedOnly }
            Pill("Sensitive", sensitiveOnly) { sensitiveOnly = !sensitiveOnly }
        }

        if (rows.isEmpty()) {
            if (query.isEmpty() && !filtered) {
                EmptyState(Ic.Clipboard, "Nothing saved yet", "Copy some text or a picture and it will appear here.")
            } else {
                EmptyState(Ic.SearchOff, "Nothing matches", "Try another search, or tap All to clear the filters.")
            }
        }

        LazyColumn(Modifier.fillMaxWidth().padding(horizontal = 12.dp)) {
            var day = ""
            rows.forEach { row ->
                val label = dayLabel(row.copiedAt)
                if (label != day) {
                    day = label
                    item(key = "h$label${row.id}") { SectionTitle(label) }
                }
                item(key = row.id) {
                    ClipCard(
                        row, selected = row.id in selected,
                        onClick = { if (selected.isEmpty()) onOpen(row.id) else selected = selected.toggle(row.id) },
                        onLongClick = { selected = selected.toggle(row.id) },
                        onPin = { scope.launch { dao.update(row.copy(pinned = !row.pinned)) } },
                        onCopy = { copyClip(context, row) },
                    )
                }
            }
            if (rows.size >= limit) item { TextButton({ limit += 200 }, Modifier.fillMaxWidth()) { Text("Show older") } }
        }
    }

    if (showFilters) {
        var pickDates by remember { mutableStateOf(false) }
        val sources by remember { dao.apps() }.collectAsState(emptyList())
        val choices = sources.map { it to appLabel(context, it) }.sortedBy { it.second.lowercase() }
        ModalBottomSheet(onDismissRequest = { showFilters = false }) {
            Column(Modifier.verticalScroll(rememberScrollState()).padding(horizontal = 20.dp, vertical = 8.dp)) {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Text("Filters", Modifier.weight(1f), style = MaterialTheme.typography.titleLarge)
                    TextButton({ reset() }) { Text("Reset") }
                }
                Chips("Copied from", choices, { it in apps }) { apps = apps.toggle(it) }
                Chips("Type", CLIP_TYPES.map { it to it }, { type == it }) { type = if (type == it) "" else it }
                Chips("Date", listOf(1 to "Today", 7 to "7 days", 30 to "30 days", -1 to "Custom range"), { days == it }) {
                    if (it == -1) pickDates = true else days = if (days == it) 0 else it
                }
                Chips("Sort", listOf(false to "Newest", true to "Oldest"), { oldest == it }) { oldest = it }
                Chips("Only", listOf("pinned" to "Pinned", "sensitive" to "Sensitive"), { if (it == "pinned") pinnedOnly else sensitiveOnly }) {
                    if (it == "pinned") pinnedOnly = !pinnedOnly else sensitiveOnly = !sensitiveOnly
                }
            }
        }
        if (pickDates) DateRangeDialog({ pickDates = false }) { a, b -> days = -1; from = a; to = b }
    }
}

@Composable
private fun ClipCard(row: Clip, selected: Boolean, onClick: () -> Unit, onLongClick: () -> Unit, onPin: () -> Unit, onCopy: () -> Unit) {
    val colors = MaterialTheme.colorScheme
    val muted = colors.onSurfaceVariant
    // Amber sets hidden items apart from copied text, in light and dark themes alike.
    val warning = if (colors.background.luminance() > 0.5f) Color(0xFF9A5B00) else Color(0xFFFFC266)
    val outline = if (row.sensitive) Modifier.border(1.dp, warning.copy(alpha = 0.5f), RoundedCornerShape(20.dp)) else Modifier
    CardBox(selected = selected) {
        Column(outline.combinedClickable(onClick = onClick, onLongClick = onLongClick).padding(start = 16.dp, top = 4.dp, end = 4.dp, bottom = 12.dp)) {
            // Name, time and both buttons share one line, so the card is only as tall as its content.
            Row(verticalAlignment = Alignment.CenterVertically) {
                val context = LocalContext.current
                val source = row.sourceApp.orEmpty()
                val name = remember(source) { appLabel(context, source) }
                AppIcon(source, name, size = 24)
                Spacer(Modifier.width(8.dp))
                Text(
                    "$name \u00b7 ${clockTime(row.copiedAt)}", Modifier.weight(1f), style = MaterialTheme.typography.bodySmall,
                    color = muted, maxLines = 1, overflow = TextOverflow.Ellipsis,
                )
                IconButton(onPin, Modifier.size(40.dp)) {
                    Icon(
                        if (row.pinned) Ic.PinOn else Ic.Pin, "Pin", Modifier.size(20.dp),
                        tint = if (row.pinned) colors.primary else muted,
                    )
                }
                IconButton(onCopy, Modifier.size(40.dp)) { Icon(Ic.Copy, "Copy", Modifier.size(20.dp), tint = muted) }
            }
            val picture = row.imagePath
            if (picture != null && !row.sensitive) {
                FileImage(picture, Modifier.fillMaxWidth().padding(end = 12.dp).height(140.dp).clip(RoundedCornerShape(12.dp)), ContentScale.Crop, maxPixels = 640)
            } else if (row.sensitive) {
                Row(
                    Modifier.padding(top = 4.dp).background(warning.copy(alpha = 0.14f), RoundedCornerShape(12.dp))
                        .padding(horizontal = 12.dp, vertical = 8.dp),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    Icon(Ic.Lock, null, Modifier.size(16.dp), tint = warning)
                    Spacer(Modifier.width(8.dp))
                    Text("Sensitive content \u00b7 tap to view", style = MaterialTheme.typography.labelLarge, color = warning)
                }
            } else {
                Text(
                    row.text.take(400),
                    maxLines = 3, overflow = TextOverflow.Ellipsis,
                    style = MaterialTheme.typography.bodyLarge,
                    color = if (row.type == "Link") colors.primary else colors.onSurface,
                    modifier = Modifier.padding(end = 12.dp),
                )
            }
        }
    }
}
