package com.stash.logger.ui

import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.Spacer
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.DeleteForever
import androidx.compose.material.icons.outlined.TableChart
import androidx.compose.material.icons.outlined.FileDownload
import androidx.compose.material.icons.outlined.History
import androidx.compose.material.icons.outlined.Block
import androidx.compose.material.icons.outlined.ContentPaste
import androidx.compose.material.icons.outlined.Notifications
import androidx.compose.material.icons.outlined.VisibilityOff
import androidx.compose.material.icons.outlined.Timer
import androidx.compose.material.icons.outlined.Fingerprint
import androidx.compose.material.icons.outlined.LockOpen
import androidx.compose.material.icons.outlined.Lock
import android.net.Uri
import android.widget.Toast
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Checkbox
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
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
import androidx.compose.ui.unit.dp
import com.stash.logger.App
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import org.json.JSONArray
import org.json.JSONObject

@Composable
fun SettingsScreen(app: App, onTheme: (String) -> Unit, onSecure: () -> Unit) {
    val prefs = app.prefs
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    // Prefs are plain storage; bumping this redraws the screen after a change.
    var version by remember { mutableStateOf(0) }
    fun changed(action: () -> Unit) { action(); version++ }

    var setPin by remember { mutableStateOf(false) }
    var removePin by remember { mutableStateOf(false) }
    var pickIgnored by remember { mutableStateOf(false) }
    var erase by remember { mutableStateOf(false) }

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
        key(version) {
            SectionTitle("Security")
            Group {
                Item(Icons.Outlined.Lock, "App lock", if (prefs.hasPin) "On (tap to change PIN)" else "Off") { setPin = true }
                if (prefs.hasPin) {
                    Item(Icons.Outlined.LockOpen, "Turn lock off", "") { removePin = true }
                    Toggle(Icons.Outlined.Fingerprint, "Unlock with fingerprint or face", prefs.biometric) { changed { prefs.biometric = it } }
                    val delays = listOf(0 to "Immediately", 60 to "After 1 minute", 300 to "After 5 minutes")
                    Item(Icons.Outlined.Timer, "Lock", delays.first { it.first == prefs.lockAfterSeconds }.second) {
                        changed { prefs.lockAfterSeconds = delays[(delays.indexOfFirst { it.first == prefs.lockAfterSeconds } + 1) % delays.size].first }
                    }
                }
                Toggle(Icons.Outlined.VisibilityOff, "Block screenshots", prefs.blockScreenshots) { changed { prefs.blockScreenshots = it; onSecure() } }
            }
        }
        key(version) {
            SectionTitle("Theme")
            Row(Modifier.horizontalScroll(rememberScrollState()), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                THEMES.forEach { Pill(it, prefs.theme == it) { changed { prefs.theme = it; onTheme(it) } } }
            }
            SectionTitle("Logging")
            Group {
                Toggle(Icons.Outlined.Notifications, "Log notifications", prefs.logNotifications) { changed { prefs.logNotifications = it } }
                Toggle(Icons.Outlined.ContentPaste, "Log clipboard", prefs.logClipboard) { changed { prefs.logClipboard = it } }
                Item(Icons.Outlined.Block, "Ignored apps", "${prefs.ignored.size}") { pickIgnored = true }
                val keep = listOf(0 to "Forever", 7 to "7 days", 30 to "30 days", 90 to "90 days", 365 to "1 year")
                Item(Icons.Outlined.History, "Keep history", keep.first { it.first == prefs.keepDays }.second) {
                    changed { prefs.keepDays = keep[(keep.indexOfFirst { it.first == prefs.keepDays } + 1) % keep.size].first }
                }
            }
        }
        SectionTitle("Permissions")
        PermissionRows()
        SectionTitle("Data")
        Group {
            Item(Icons.Outlined.FileDownload, "Export as JSON", "Everything") { exportJson.launch("stash-export.json") }
            Item(Icons.Outlined.TableChart, "Export as CSV", "Main fields") { exportCsv.launch("stash-export.csv") }
            Item(Icons.Outlined.DeleteForever, "Delete everything", "", danger = true) { erase = true }
        }
        Text(
            "Stash has no internet permission. Exports are not encrypted.",
            style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant,
            modifier = Modifier.padding(vertical = 8.dp),
        )
    }

    if (setPin) PinDialog({ setPin = false }) { changed { prefs.setPin(it) } }
    if (removePin) ConfirmDialog("Turn off app lock?", "Anyone holding your unlocked phone will be able to open your history.", "Turn off", { removePin = false }) {
        changed { prefs.setPin(null) }
    }
    if (erase) ConfirmDialog("Delete everything?", "All notifications and clipboard items will be permanently deleted.", "Delete", { erase = false }) {
        scope.launch {
            app.db.notifications().clear()
            app.db.clips().clear()
            app.io.launch { app.cleanUp() }
        }
    }
    if (pickIgnored) {
        val apps by remember { app.db.notifications().apps() }.collectAsState(emptyList())
        var chosen by remember { mutableStateOf(prefs.ignored) }
        AlertDialog(
            onDismissRequest = { pickIgnored = false },
            title = { Text("Ignored apps") },
            text = {
                Column(Modifier.verticalScroll(rememberScrollState())) {
                    if (apps.isEmpty() && chosen.isEmpty()) Text("Apps appear here after they send a notification.")
                    val names = apps.associate { it.pkg to it.appName }
                    (names.keys + chosen).forEach { pkg ->
                        Row(Modifier.fillMaxWidth().clickable { chosen = chosen.toggle(pkg) }, verticalAlignment = Alignment.CenterVertically) {
                            Checkbox(pkg in chosen, { chosen = chosen.toggle(pkg) })
                            Text(names[pkg] ?: pkg)
                        }
                    }
                }
            },
            confirmButton = { TextButton({ changed { prefs.ignored = chosen }; pickIgnored = false }) { Text("Save") } },
            dismissButton = { TextButton({ pickIgnored = false }) { Text("Cancel") } },
        )
    }
}

@Composable
private fun key(value: Int, content: @Composable () -> Unit) = androidx.compose.runtime.key(value) { content() }

@Composable
private fun Group(content: @Composable () -> Unit) {
    CardBox { Column(Modifier.padding(vertical = 4.dp)) { content() } }
}

@Composable
private fun Item(icon: ImageVector, label: String, value: String, danger: Boolean = false, onClick: () -> Unit) {
    val tint = if (danger) MaterialTheme.colorScheme.error else MaterialTheme.colorScheme.primary
    Row(Modifier.fillMaxWidth().clickable(onClick = onClick).padding(horizontal = 16.dp, vertical = 12.dp), verticalAlignment = Alignment.CenterVertically) {
        IconTile(icon, tint)
        Spacer(Modifier.width(16.dp))
        Text(label, Modifier.weight(1f), color = if (danger) tint else MaterialTheme.colorScheme.onSurface)
        Text(value, style = MaterialTheme.typography.bodyMedium, color = MaterialTheme.colorScheme.onSurfaceVariant)
    }
}

@Composable
private fun Toggle(icon: ImageVector, label: String, on: Boolean, onChange: (Boolean) -> Unit) {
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
