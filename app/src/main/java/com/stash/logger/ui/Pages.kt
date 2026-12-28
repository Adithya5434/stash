package com.stash.logger.ui

import android.content.Intent
import android.net.Uri
import android.provider.DocumentsContract
import android.widget.Toast
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.biometric.BiometricManager
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawingPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.outlined.ArrowBack
import androidx.compose.material.icons.outlined.BugReport
import androidx.compose.material.icons.outlined.DeleteForever
import androidx.compose.material.icons.outlined.Description
import androidx.compose.material.icons.outlined.Edit
import androidx.compose.material.icons.outlined.Fingerprint
import androidx.compose.material.icons.outlined.Folder
import androidx.compose.material.icons.outlined.Gesture
import androidx.compose.material.icons.outlined.LockOpen
import androidx.compose.material.icons.outlined.Pin
import androidx.compose.material.icons.outlined.Save
import androidx.compose.material.icons.outlined.Share
import androidx.compose.material.icons.outlined.Timer
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.RadioButton
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.unit.dp
import androidx.core.content.FileProvider
import androidx.fragment.app.FragmentActivity
import com.stash.logger.App
import com.stash.logger.DebugLog
import com.stash.logger.Prefs
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

@Composable
private fun Page(title: String, onBack: () -> Unit, content: @Composable () -> Unit) {
    Column(Modifier.fillMaxSize().safeDrawingPadding()) {
        Row(Modifier.fillMaxWidth().padding(horizontal = 4.dp, vertical = 8.dp), verticalAlignment = Alignment.CenterVertically) {
            IconButton(onBack) { Icon(Icons.AutoMirrored.Outlined.ArrowBack, "Back") }
            Text(title, style = MaterialTheme.typography.titleLarge)
        }
        Column(Modifier.verticalScroll(rememberScrollState()).padding(horizontal = 16.dp)) { content() }
    }
}

@Composable
private fun Note(text: String) {
    Text(
        text, Modifier.padding(horizontal = 4.dp, vertical = 8.dp),
        style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant,
    )
}

/** Every app lock setting in one place. When a lock exists it has to be passed to get in. */
@Composable
fun AppLockPage(app: App, activity: FragmentActivity, onBack: () -> Unit) {
    val prefs = app.prefs
    var verified by remember { mutableStateOf(!prefs.hasLock) }
    if (!verified) {
        LockScreen(prefs, activity) { verified = true }
        return
    }

    var version by remember { mutableIntStateOf(0) }
    var setPin by remember { mutableStateOf(false) }
    var setPattern by remember { mutableStateOf(false) }
    var turnOff by remember { mutableStateOf(false) }
    fun changed(action: () -> Unit) { action(); version++ }

    Page("App lock", onBack) {
        androidx.compose.runtime.key(version) {
            val pattern = prefs.hasLock && prefs.lockType == Prefs.PATTERN
            val pin = prefs.hasLock && prefs.lockType == Prefs.PIN
            SectionTitle("Lock type")
            Group {
                Item(Icons.Outlined.Pin, if (pin) "Change PIN" else "Use a PIN", if (pin) "In use" else "") { setPin = true }
                Item(Icons.Outlined.Gesture, if (pattern) "Change pattern" else "Use a pattern", if (pattern) "In use" else "") { setPattern = true }
            }
            SectionTitle("Biometrics")
            val ready = BiometricManager.from(activity).canAuthenticate(BiometricManager.Authenticators.BIOMETRIC_WEAK) == BiometricManager.BIOMETRIC_SUCCESS
            if (prefs.hasLock) Group {
                Toggle(Icons.Outlined.Fingerprint, "Unlock with biometrics", prefs.biometric) { changed { prefs.biometric = it } }
            }
            Note(
                when {
                    !ready -> "No fingerprint or face is set up on this phone yet. Add one in your phone's settings."
                    !prefs.hasLock -> "Set a PIN or pattern first. It is the backup if biometrics do not work."
                    else -> "Any fingerprint or face saved on this phone can unlock Stash."
                }
            )
            if (prefs.hasLock) {
                SectionTitle("Behaviour")
                Group {
                    val delays = listOf(0 to "Immediately", 60 to "After 1 minute", 300 to "After 5 minutes")
                    Item(Icons.Outlined.Timer, "Lock", delays.first { it.first == prefs.lockAfterSeconds }.second) {
                        changed { prefs.lockAfterSeconds = delays[(delays.indexOfFirst { it.first == prefs.lockAfterSeconds } + 1) % delays.size].first }
                    }
                }
            }
            if (prefs.hasLock) {
                SectionTitle("Turn off")
                Group { Item(Icons.Outlined.LockOpen, "Turn off app lock", "", danger = true) { turnOff = true } }
            }
        }
    }
    if (setPin) PinDialog({ setPin = false }) { changed { prefs.setLock(Prefs.PIN, it) } }
    if (setPattern) PatternDialog({ setPattern = false }) { changed { prefs.setLock(Prefs.PATTERN, it) } }
    if (turnOff) ConfirmDialog("Turn off app lock?", "Anyone holding your unlocked phone will be able to open your history.", "Turn off", { turnOff = false }) {
        changed { prefs.setLock(Prefs.PIN, null) }
    }
}

@Composable
fun PermissionsPage(onBack: () -> Unit) {
    Page("Permissions", onBack) { PermissionRows() }
}

@Composable
fun DownloadsPage(app: App, onBack: () -> Unit) {
    val prefs = app.prefs
    val context = LocalContext.current
    var target by remember { mutableStateOf(prefs.downloadTo) }
    var folder by remember { mutableStateOf(prefs.downloadFolder) }
    var prefix by remember { mutableStateOf(prefs.downloadPrefix) }
    fun choose(value: String) { target = value; prefs.downloadTo = value }

    val pickFolder = rememberLauncherForActivityResult(ActivityResultContracts.OpenDocumentTree()) { uri ->
        if (uri == null) return@rememberLauncherForActivityResult
        context.contentResolver.takePersistableUriPermission(
            uri, Intent.FLAG_GRANT_READ_URI_PERMISSION or Intent.FLAG_GRANT_WRITE_URI_PERMISSION,
        )
        folder = uri.toString()
        prefs.downloadFolder = folder
        choose("custom")
    }

    Page("Downloads", onBack) {
        SectionTitle("Save pictures to")
        Group {
            val custom = folder.takeIf { it.isNotEmpty() }
                ?.let { DocumentsContract.getTreeDocumentId(Uri.parse(it)).substringAfter(':').ifEmpty { "Storage" } }
            listOf(
                "pictures" to "Pictures/Stash (gallery)",
                "dcim" to "DCIM/Stash (camera album)",
                "downloads" to "Download/Stash",
                "custom" to (custom?.let { "Folder: $it" } ?: "Choose a folder"),
                "ask" to "Ask every time",
            ).forEach { (value, label) ->
                val select = { if (value == "custom" && folder.isEmpty()) pickFolder.launch(null) else choose(value) }
                Row(Modifier.fillMaxWidth().clickable(onClick = select).padding(horizontal = 8.dp, vertical = 4.dp), verticalAlignment = Alignment.CenterVertically) {
                    RadioButton(target == value, select)
                    Spacer(Modifier.width(8.dp))
                    Text(label)
                }
            }
        }
        if (folder.isNotEmpty()) Group { Item(Icons.Outlined.Folder, "Choose a different folder", "") { pickFolder.launch(null) } }
        SectionTitle("File name")
        OutlinedTextField(
            prefix, { v -> prefix = v.filter { it.isLetterOrDigit() || it in " _-" }.take(30); prefs.downloadPrefix = prefix },
            label = { Text("Starts with") }, singleLine = true, modifier = Modifier.fillMaxWidth(),
            leadingIcon = { Icon(Icons.Outlined.Edit, null) },
        )
        Note("Files are named like ${prefix.ifBlank { "Stash" }}_20260101_120000.png")
    }
}

@Composable
fun DeveloperPage(app: App, onViewLog: () -> Unit, onBack: () -> Unit) {
    val prefs = app.prefs
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    var on by remember { mutableStateOf(prefs.debugLog) }
    var size by remember { mutableStateOf(DebugLog.size()) }
    var clear by remember { mutableStateOf(false) }

    val save = rememberLauncherForActivityResult(ActivityResultContracts.CreateDocument("text/plain")) { uri ->
        if (uri != null) scope.launch {
            val ok = withContext(Dispatchers.IO) {
                runCatching { context.contentResolver.openOutputStream(uri)!!.use { it.write(DebugLog.readAll().toByteArray()) } }.isSuccess
            }
            Toast.makeText(context, if (ok) "Log saved" else "Could not save the log", Toast.LENGTH_SHORT).show()
        }
    }

    Page("Developer options", onBack) {
        Group {
            Toggle(Icons.Outlined.BugReport, "Debug logging", on) {
                on = it
                prefs.debugLog = it
                DebugLog.on = it
                if (it) DebugLog.header()
            }
        }
        Note(
            "Records what Stash sees and does: notifications, copies, the screen events it receives, settings changes, errors and crashes. " +
                "The log contains your messages and copied text, so check who you share it with. PINs, patterns and password fields are left out."
        )
        SectionTitle("Log (${(size + 1023) / 1024} KB)")
        Group {
            Item(Icons.Outlined.Description, "View log", "") { onViewLog() }
            Item(Icons.Outlined.Share, "Share log", "") {
                scope.launch {
                    val file = withContext(Dispatchers.IO) { DebugLog.combined() }
                    val uri = FileProvider.getUriForFile(context, "${context.packageName}.files", file)
                    val send = Intent(Intent.ACTION_SEND).setType("text/plain").putExtra(Intent.EXTRA_STREAM, uri)
                        .addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
                    context.startActivity(Intent.createChooser(send, null))
                }
            }
            Item(Icons.Outlined.Save, "Save log to a file", "") { save.launch("stash-debug.txt") }
            Item(Icons.Outlined.DeleteForever, "Clear log", "", danger = true) { clear = true }
        }
    }
    if (clear) ConfirmDialog("Clear the log?", "The recorded entries will be deleted.", "Clear", { clear = false }) {
        DebugLog.clear()
        size = 0
    }
}

/** The newest part of the log, scrolled to the end. */
@Composable
fun LogPage(onBack: () -> Unit) {
    var lines by remember { mutableStateOf<List<String>?>(null) }
    val state = rememberLazyListState()
    LaunchedEffect(Unit) {
        lines = withContext(Dispatchers.IO) { DebugLog.readAll().takeLast(200_000).lines().filter { it.isNotEmpty() } }
        lines?.takeIf { it.isNotEmpty() }?.let { state.scrollToItem(it.size - 1) }
    }
    Column(Modifier.fillMaxSize().safeDrawingPadding()) {
        Row(Modifier.fillMaxWidth().padding(horizontal = 4.dp, vertical = 8.dp), verticalAlignment = Alignment.CenterVertically) {
            IconButton(onBack) { Icon(Icons.AutoMirrored.Outlined.ArrowBack, "Back") }
            Text("Debug log", style = MaterialTheme.typography.titleLarge)
        }
        if (lines?.isEmpty() == true) Note("Nothing logged yet. Turn on debug logging, then use your phone.")
        LazyColumn(Modifier.padding(horizontal = 12.dp), state = state) {
            items(lines.orEmpty()) { Text(it, fontFamily = FontFamily.Monospace, style = MaterialTheme.typography.bodySmall) }
        }
    }
}
