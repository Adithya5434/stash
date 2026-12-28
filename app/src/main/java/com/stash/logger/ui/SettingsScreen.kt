package com.stash.logger.ui

import androidx.compose.material3.TextButton
import androidx.compose.material3.RadioButton
import androidx.compose.material3.AlertDialog
import androidx.compose.material.icons.outlined.Code
import androidx.compose.material.icons.outlined.Download
import com.stash.logger.Prefs
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.Spacer
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.VisibilityOff
import androidx.compose.material.icons.outlined.Palette
import androidx.compose.material.icons.outlined.NotificationsOff
import androidx.compose.material.icons.outlined.VerifiedUser
import androidx.compose.material.icons.outlined.DeleteForever
import androidx.compose.material.icons.outlined.TableChart
import androidx.compose.material.icons.outlined.FileDownload
import androidx.compose.material.icons.outlined.History
import androidx.compose.material.icons.outlined.Block
import androidx.compose.material.icons.outlined.ContentPaste
import androidx.compose.material.icons.outlined.Notifications
import androidx.compose.material.icons.outlined.Lock
import android.net.Uri
import android.widget.Toast
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.unit.dp
import com.stash.logger.App
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import org.json.JSONArray
import org.json.JSONObject

private val KEEP = listOf(0 to "Forever", 7 to "7 days", 30 to "30 days", 90 to "90 days", 180 to "180 days", 365 to "1 year")

private fun keepLabel(days: Int) = KEEP.firstOrNull { it.first == days }?.second ?: "$days days"

@Composable
fun SettingsScreen(app: App, onSecure: () -> Unit, onPage: (String) -> Unit) {
    val prefs = app.prefs
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    // Prefs are plain storage; bumping this redraws the screen after a change.
    var version by remember { mutableStateOf(0) }
    fun changed(action: () -> Unit) { action(); version++ }

    var erase by remember { mutableStateOf(false) }
    var pickKeep by remember { mutableStateOf(false) }
    /** A shorter history waiting for a yes; 0 when there is none. */
    var shorten by remember { mutableStateOf(0) }

    fun keepFor(days: Int) {
        changed { prefs.keepDays = days }
        // Applied straight away, not only the next time Stash starts.
        app.io.launch { app.cleanUp() }
    }

    fun export(uri: Uri?, csv: Boolean) {
        if (uri == null) return
        scope.launch {
            val result = runCatching {
                withContext(Dispatchers.IO) {
                    val text = if (csv) csvExport(app) else jsonExport(app)
                    context.contentResolver.openOutputStream(uri)!!.use { it.write(text.toByteArray()) }
                }
            }
            Toast.makeText(context, if (result.isSuccess) "Exported" else "Export failed: ${result.exceptionOrNull()?.message}", Toast.LENGTH_LONG).show()
        }
    }
    val exportJson = rememberLauncherForActivityResult(ActivityResultContracts.CreateDocument("application/json")) { export(it, false) }
    val exportCsv = rememberLauncherForActivityResult(ActivityResultContracts.CreateDocument("text/csv")) { export(it, true) }

    Column(Modifier.fillMaxSize().verticalScroll(rememberScrollState()).padding(horizontal = 16.dp, vertical = 8.dp)) {
        Text("Settings", Modifier.padding(top = 8.dp, bottom = 4.dp), style = MaterialTheme.typography.headlineSmall)
        SectionTitle("Security and privacy")
        Group {
            val lock = when {
                !prefs.hasLock -> "Off"
                prefs.lockType == Prefs.PATTERN -> "Pattern"
                else -> "PIN"
            }
            Item(Icons.Outlined.Lock, "App lock", lock) { onPage("lock") }
        }
        Group {
            val missing = missingPermissions(context)
            Item(Icons.Outlined.VerifiedUser, "Permissions", if (missing == 0) "All allowed" else "$missing needed") { onPage("permissions") }
        }
        key(version) {
            Group {
                Toggle(Icons.Outlined.VisibilityOff, "Block screenshots", prefs.blockScreenshots) { changed { prefs.blockScreenshots = it; onSecure() } }
            }
            SectionTitle("Appearance")
            Group { Item(Icons.Outlined.Palette, "Theme", prefs.theme) { onPage("theme") } }
            SectionTitle("Logging")
            Group {
                Toggle(Icons.Outlined.Notifications, "Log notifications", prefs.logNotifications) { changed { prefs.logNotifications = it } }
                Toggle(Icons.Outlined.ContentPaste, "Log clipboard", prefs.logClipboard) { changed { prefs.logClipboard = it } }
                Item(Icons.Outlined.NotificationsOff, "Blacklist apps: notifications", "${prefs.ignored.size}") { onPage("blockNotifications") }
                Item(Icons.Outlined.Block, "Blacklist apps: clipboard", "${prefs.clipIgnored.size}") { onPage("blockClipboard") }
                Item(Icons.Outlined.History, "Keep history", keepLabel(prefs.keepDays)) { pickKeep = true }
            }
        }
        SectionTitle("Data")
        Group {
            Item(Icons.Outlined.Download, "Downloads", "") { onPage("downloads") }
            Item(Icons.Outlined.FileDownload, "Export as JSON", "Everything") { exportJson.launch("stash-export.json") }
            Item(Icons.Outlined.TableChart, "Export as CSV", "Main fields") { exportCsv.launch("stash-export.csv") }
            Item(Icons.Outlined.DeleteForever, "Delete everything", "", danger = true) { erase = true }
        }
        SectionTitle("Advanced")
        Group { Item(Icons.Outlined.Code, "Developer options", if (prefs.debugLog) "Logging" else "") { onPage("developer") } }
        Text(
            "Stash has no internet permission. Exports are not encrypted.",
            style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant,
            modifier = Modifier.padding(vertical = 8.dp),
        )
    }

    if (pickKeep) AlertDialog(
        onDismissRequest = { pickKeep = false },
        title = { Text("Keep history") },
        text = {
            Column {
                KEEP.forEach { (days, label) ->
                    fun choose() {
                        pickKeep = false
                        val current = prefs.keepDays
                        // Only a shorter time removes anything, so only that needs a yes.
                        if (days > 0 && (current == 0 || days < current)) shorten = days else keepFor(days)
                    }
                    Row(Modifier.fillMaxWidth().clickable { choose() }, verticalAlignment = Alignment.CenterVertically) {
                        RadioButton(prefs.keepDays == days, { choose() })
                        Spacer(Modifier.width(8.dp))
                        Text(label)
                    }
                }
            }
        },
        confirmButton = {},
        dismissButton = { TextButton({ pickKeep = false }) { Text("Cancel") } },
    )
    if (shorten > 0) {
        val chosen = shorten
        val age = keepLabel(chosen)
        ConfirmDialog(
            "Delete older history?",
            "Are you sure? Saved notifications and clipboard items older than $age will be permanently deleted, " +
                "now and from here on. Pinned clipboard items are kept.",
            "Delete", { shorten = 0 },
        ) { keepFor(chosen) }
    }
    if (erase) ConfirmDialog("Delete everything?", "All notifications and clipboard items will be permanently deleted.", "Delete", { erase = false }) {
        scope.launch {
            app.db.notifications().clear()
            app.db.clips().clear()
            app.io.launch { app.cleanUp() }
        }
    }
}

@Composable
private fun key(value: Int, content: @Composable () -> Unit) = androidx.compose.runtime.key(value) { content() }

@Composable
fun Group(content: @Composable () -> Unit) {
    CardBox { Column(Modifier.padding(vertical = 4.dp)) { content() } }
}

@Composable
fun Item(icon: ImageVector, label: String, value: String, danger: Boolean = false, onClick: () -> Unit) {
    val tint = if (danger) MaterialTheme.colorScheme.error else MaterialTheme.colorScheme.primary
    Row(Modifier.fillMaxWidth().clickable(onClick = onClick).padding(horizontal = 16.dp, vertical = 12.dp), verticalAlignment = Alignment.CenterVertically) {
        IconTile(icon, tint)
        Spacer(Modifier.width(16.dp))
        Text(label, Modifier.weight(1f), color = if (danger) tint else MaterialTheme.colorScheme.onSurface)
        Text(value, style = MaterialTheme.typography.bodyMedium, color = MaterialTheme.colorScheme.onSurfaceVariant)
    }
}

@Composable
fun Toggle(icon: ImageVector, label: String, on: Boolean, onChange: (Boolean) -> Unit) {
    Row(Modifier.fillMaxWidth().clickable { onChange(!on) }.padding(horizontal = 16.dp, vertical = 8.dp), verticalAlignment = Alignment.CenterVertically) {
        IconTile(icon)
        Spacer(Modifier.width(16.dp))
        Text(label, Modifier.weight(1f))
        Switch(on, onChange)
    }
}

private suspend fun jsonExport(app: App): String {
    val notifications = JSONArray()
    app.db.notifications().all().forEach {
        notifications.put(
            JSONObject().put("app", it.appName).put("package", it.pkg).put("title", it.title).put("text", it.text)
                .put("postedAt", it.postedAt).put("removedAt", it.removedAt).put("removeReason", it.removeReason)
                .put("details", JSONArray(it.details)).put("history", JSONArray(it.history)).put("rawExtras", it.rawExtras)
        )
    }
    val clips = JSONArray()
    app.db.clips().all().forEach {
        clips.put(
            JSONObject().put("text", it.text).put("type", it.type).put("mime", it.mime).put("label", it.label)
                .put("html", it.html).put("uri", it.uri).put("sourceApp", it.sourceApp).put("copiedAt", it.copiedAt)
                .put("times", it.times).put("pinned", it.pinned).put("sensitive", it.sensitive)
        )
    }
    return JSONObject().put("notifications", notifications).put("clipboard", clips).toString(2)
}

private suspend fun csvExport(app: App): String = buildString {
    // A leading quote stops spreadsheet apps from running a cell as a formula.
    fun cell(s: String) = "\"" + (if (s.firstOrNull() in listOf('=', '+', '-', '@')) "'$s" else s).replace("\"", "\"\"") + "\""
    appendLine("kind,time,app,title,text")
    app.db.notifications().all().forEach {
        appendLine(listOf("notification", fullTime(it.postedAt), it.appName, it.title, it.text).joinToString(",", transform = ::cell))
    }
    app.db.clips().all().forEach {
        appendLine(listOf("clipboard", fullTime(it.copiedAt), it.sourceApp.orEmpty(), it.type, it.text).joinToString(",", transform = ::cell))
    }
}
