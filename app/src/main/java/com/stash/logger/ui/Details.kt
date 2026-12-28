package com.stash.logger.ui

import android.graphics.BitmapFactory
import android.net.Uri
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.ui.draw.clip
import androidx.compose.ui.layout.ContentScale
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
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.text.selection.SelectionContainer
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.outlined.ArrowBack
import androidx.compose.material.icons.filled.PushPin
import androidx.compose.material.icons.outlined.ContentCopy
import androidx.compose.material.icons.outlined.Delete
import androidx.compose.material.icons.outlined.PushPin
import androidx.compose.material.icons.outlined.Share
import androidx.compose.material3.Button
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.unit.dp
import com.stash.logger.App
import com.stash.logger.data.Notif
import kotlinx.coroutines.launch
import org.json.JSONArray
import java.io.File

@Composable
private fun DetailScaffold(title: String, onBack: () -> Unit, actions: @Composable () -> Unit, content: @Composable () -> Unit) {
    Column(Modifier.fillMaxSize().safeDrawingPadding()) {
        Row(Modifier.fillMaxWidth().padding(horizontal = 4.dp), verticalAlignment = Alignment.CenterVertically) {
            IconButton(onBack) { Icon(Icons.AutoMirrored.Outlined.ArrowBack, "Back") }
            Text(title, Modifier.weight(1f), style = MaterialTheme.typography.titleLarge)
            actions()
        }
        SelectionContainer {
            Column(Modifier.verticalScroll(rememberScrollState()).padding(horizontal = 16.dp, vertical = 8.dp)) { content() }
        }
    }
}

private fun sections(row: Notif): List<Pair<String, List<Pair<String, String>>>> {
    val array = JSONArray(row.details)
    return (0 until array.length()).map { i ->
        val section = array.getJSONObject(i)
        val rows = section.getJSONArray("rows")
        section.getString("name") to (0 until rows.length()).map { rows.getJSONArray(it).getString(0) to rows.getJSONArray(it).getString(1) }
    }
}

fun asText(row: Notif): String = buildString {
    appendLine("${row.appName} (${row.pkg})")
    sections(row).forEach { (name, rows) ->
        appendLine("\n$name")
        rows.forEach { appendLine("${it.first}: ${it.second}") }
    }
    row.removedAt?.let { appendLine("\nRemoved: ${fullTime(it)}, ${row.removeReason}") }
    appendLine("\nRaw extras\n${row.rawExtras}")
}

/** A large picture in its own card. Tap it to view full screen. */
@Composable
private fun PictureCard(path: String, onView: () -> Unit) {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    CardBox {
        Column(Modifier.padding(12.dp), horizontalAlignment = Alignment.CenterHorizontally) {
            // The space takes the photo's own shape, so there are no blank bands around it.
            val shape = remember(path) {
                val bounds = BitmapFactory.Options().apply { inJustDecodeBounds = true }
                BitmapFactory.decodeFile(path, bounds)
                if (bounds.outWidth > 0 && bounds.outHeight > 0) bounds.outWidth.toFloat() / bounds.outHeight else 1f
            }
            FileImage(path, Modifier.heightIn(max = 420.dp).aspectRatio(shape).clip(RoundedCornerShape(10.dp)).clickable(onClick = onView))
            Button({ scope.launch { download(context, path) } }, Modifier.fillMaxWidth().padding(top = 8.dp)) { Text("Download") }
        }
    }
}

@Composable
fun NotifDetail(app: App, id: Long, onBack: () -> Unit) {
    val dao = app.db.notifications()
    val current by remember(id) { dao.watch(id) }.collectAsState(null)
    val scope = rememberCoroutineScope()
    val context = LocalContext.current
    var showRaw by remember { mutableStateOf(false) }
    var confirm by remember { mutableStateOf(false) }
    var viewing by remember { mutableStateOf<String?>(null) }
    val row = current
    viewing?.let { ImageViewer(it) { viewing = null } }

    DetailScaffold("Details", onBack, {
        if (row != null) {
            IconButton({ copyText(context, asText(row)) }) { Icon(Icons.Outlined.ContentCopy, "Copy all") }
            IconButton({ share(context, asText(row)) }) { Icon(Icons.Outlined.Share, "Share") }
            IconButton({ confirm = true }) { Icon(Icons.Outlined.Delete, "Delete") }
        }
    }) {
        if (row == null) return@DetailScaffold
        Row(verticalAlignment = Alignment.CenterVertically) {
            AppIcon(row.pkg, row.appName, 44)
            Spacer(Modifier.width(10.dp))
            Column(Modifier.weight(1f)) {
                Text(row.appName, style = MaterialTheme.typography.titleMedium)
                Text(row.pkg, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
            }
            context.packageManager.getLaunchIntentForPackage(row.pkg)?.let { intent ->
                OutlinedButton({ context.startActivity(intent) }) { Text("Open app") }
            }
        }
        // The small picture beside a notification (often the sender's photo) sits left of the message.
        val photo = row.iconPath?.takeIf { File(it).exists() }
        CardBox {
            Row(Modifier.padding(12.dp), verticalAlignment = Alignment.CenterVertically) {
                if (photo != null) {
                    FileImage(photo, Modifier.size(56.dp).clip(CircleShape).clickable { viewing = photo }, ContentScale.Crop)
                    Spacer(Modifier.width(12.dp))
                }
                Column(Modifier.weight(1f)) {
                    if (row.title.isNotEmpty()) Text(row.title, style = MaterialTheme.typography.titleMedium)
                    if (row.text.isNotEmpty()) Text(row.text)
                }
            }
        }
        row.picturePath?.takeIf { File(it).exists() }?.let { picture ->
            PictureCard(picture) { viewing = picture }
        }

        sections(row).forEach { (name, rows) ->
            SectionTitle(name)
            CardBox { Column(Modifier.padding(horizontal = 12.dp, vertical = 6.dp)) { rows.forEach { Pair2(it.first, it.second) } } }
        }

        row.removedAt?.let {
            SectionTitle("Removed")
            CardBox {
                Column(Modifier.padding(horizontal = 12.dp, vertical = 6.dp)) {
                    Pair2("When", fullTime(it))
                    Pair2("Why", row.removeReason.orEmpty())
                }
            }
        }

        val history = JSONArray(row.history)
        if (history.length() > 0) {
            SectionTitle("Earlier versions (${history.length()})")
            for (i in history.length() - 1 downTo 0) {
                val version = history.getJSONObject(i)
                CardBox {
                    Column(Modifier.padding(12.dp)) {
                        Text(fullTime(version.getLong("at")), style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                        Text(version.getString("title"), style = MaterialTheme.typography.titleSmall)
                        Text(version.getString("text"))
                    }
                }
            }
        }

        Text(
            if (showRaw) "Hide raw data" else "Show all raw data",
            color = MaterialTheme.colorScheme.primary,
            modifier = Modifier.clickable { showRaw = !showRaw }.padding(vertical = 14.dp),
        )
        if (showRaw) CardBox { Text(row.rawExtras, Modifier.padding(12.dp), fontFamily = FontFamily.Monospace, style = MaterialTheme.typography.bodySmall) }
    }

    if (confirm) ConfirmDialog("Delete this notification?", "It cannot be undone from here.", "Delete", { confirm = false }) {
        scope.launch { dao.delete(listOf(id)); onBack() }
    }
}

@Composable
fun ClipDetail(app: App, id: Long, onBack: () -> Unit) {
    val dao = app.db.clips()
    val current by remember(id) { dao.watch(id) }.collectAsState(null)
    val scope = rememberCoroutineScope()
    val context = LocalContext.current
    var confirm by remember { mutableStateOf(false) }
    val row = current

    DetailScaffold("Copied item", onBack, {
        if (row != null) {
            IconButton({ scope.launch { dao.update(row.copy(pinned = !row.pinned)) } }) {
                Icon(if (row.pinned) Icons.Filled.PushPin else Icons.Outlined.PushPin, "Pin")
            }
            IconButton({ shareClips(context, listOf(row)) }) { Icon(Icons.Outlined.Share, "Share") }
            IconButton({ confirm = true }) { Icon(Icons.Outlined.Delete, "Delete") }
        }
    }) {
        if (row == null) return@DetailScaffold
        val picture = row.imagePath
        var viewing by remember { mutableStateOf(false) }
        if (viewing && picture != null) ImageViewer(picture) { viewing = false }
        if (picture != null) PictureCard(picture) { viewing = true }
        else CardBox { Text(row.text, Modifier.padding(14.dp)) }
        Button({ copyClip(context, row) }, Modifier.fillMaxWidth()) { Text("Copy again") }
        SectionTitle("Details")
        CardBox {
            Column(Modifier.padding(horizontal = 12.dp, vertical = 6.dp)) {
                Pair2("Copied at", fullTime(row.copiedAt))
                Pair2("Detected type", row.type)
                if (row.imagePath == null) {
                    Pair2("Characters", row.text.length.toString())
                    Pair2("Words", row.text.split(Regex("\\s+")).count { it.isNotBlank() }.toString())
                    Pair2("Lines", row.text.lines().size.toString())
                } else {
                    Pair2("Picture", row.text.removePrefix("Image "))
                    Pair2("File size", "${(File(row.imagePath).length() + 1023) / 1024} KB")
                }
                Pair2("MIME type", row.mime)
                Pair2("Clip label", row.label.ifEmpty { "none" })
                Pair2("Marked sensitive", if (row.sensitive) "Yes" else "No")
                Pair2("URI", row.uri?.let { Uri.parse(it).toString() } ?: "none")
                Pair2("Times copied", row.times.toString())
                Pair2("Saved by", row.method)
                val source = row.sourceApp?.let { pkg ->
                    runCatching { context.packageManager.getApplicationLabel(context.packageManager.getApplicationInfo(pkg, 0)).toString() }
                        .getOrDefault(pkg)
                }
                Pair2("Likely source app", source ?: "Not known")
            }
        }
        row.html?.let {
            SectionTitle("HTML")
            CardBox { Text(it, Modifier.padding(12.dp), fontFamily = FontFamily.Monospace, style = MaterialTheme.typography.bodySmall) }
        }
    }

    if (confirm) ConfirmDialog("Delete this item?", "It cannot be undone from here.", "Delete", { confirm = false }) {
        scope.launch { dao.delete(listOf(id)); onBack() }
    }
}
