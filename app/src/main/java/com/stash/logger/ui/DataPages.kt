package com.stash.logger.ui

import android.app.Activity
import android.content.Intent
import android.net.Uri
import android.text.format.DateFormat
import android.widget.Toast
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.DatePicker
import androidx.compose.material3.DatePickerDialog
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.RadioButton
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.TimePicker
import androidx.compose.material3.rememberDatePickerState
import androidx.compose.material3.rememberTimePickerState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableLongStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.produceState
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.unit.dp
import androidx.fragment.app.FragmentActivity
import com.stash.logger.App
import com.stash.logger.DebugLog
import com.stash.logger.capture.ClipImages
import com.stash.logger.data.ExportFormat
import com.stash.logger.data.Incoming
import com.stash.logger.data.addImport
import com.stash.logger.data.readImport
import com.stash.logger.data.writeExport
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import java.io.File
import java.util.Calendar
import java.util.TimeZone

private const val LARGEST_IMPORT = 50 * 1024 * 1024

/**
 * File work runs on the app's own scope and is remembered here, outside the screens: coming back
 * from the file picker can show the lock screen, which throws the screen behind it away.
 */
object Transfer {
    var incoming by mutableStateOf<Incoming?>(null)

    private suspend fun say(app: App, message: String) = withContext(Dispatchers.Main) {
        Toast.makeText(app, message, Toast.LENGTH_LONG).show()
    }

    fun export(app: App, uri: Uri, format: ExportFormat, what: Int, from: Long, to: Long) {
        app.io.launch {
            val result = runCatching {
                val notifications = if (what != 2) app.db.notifications().between(from, to) else emptyList()
                val clips = if (what != 1) app.db.clips().between(from, to) else emptyList()
                app.contentResolver.openOutputStream(uri, "wt")!!.bufferedWriter().use { writeExport(it, format, notifications, clips) }
                notifications.size + clips.size
            }
            DebugLog.log("data") { "export ${format.label}: ${result.exceptionOrNull() ?: "${result.getOrNull()} items"}" }
            say(app, result.fold({ "Exported $it items" }, { "Export failed: ${it.message}" }))
        }
    }

    fun read(app: App, uri: Uri) {
        app.io.launch {
            val result = runCatching {
                val bytes = app.contentResolver.openInputStream(uri)!!.use { input ->
                    val out = java.io.ByteArrayOutputStream()
                    val buffer = ByteArray(64 * 1024)
                    while (true) {
                        val n = input.read(buffer)
                        if (n < 0) break
                        require(out.size() + n <= LARGEST_IMPORT) { "The file is too large" }
                        out.write(buffer, 0, n)
                    }
                    out.toString("UTF-8")
                }
                readImport(bytes)
            }
            DebugLog.log("data") { "import read: ${result.exceptionOrNull() ?: "ok"}" }
            result.onSuccess { incoming = it }
            result.onFailure { say(app, "Could not import: ${it.message}") }
        }
    }

    fun add(app: App, data: Incoming) {
        app.io.launch {
            val result = runCatching { addImport(app.db, data).also { app.cleanUp() } }
            say(app, result.fold(
                { (notifications, clips) -> "Added $notifications notifications and $clips clipboard items" },
                { "Import failed: ${it.message}" },
            ))
        }
    }
}

/** Asks before anything from a chosen file is saved. */
@Composable
fun ImportDialog(app: App) {
    val data = Transfer.incoming ?: return
    val days = app.prefs.keepDays
    val tooOld = if (days <= 0) 0 else {
        val before = System.currentTimeMillis() - days * 86_400_000L
        data.notifications.count { it.postedAt < before } + data.clips.count { it.copiedAt < before && !it.pinned }
    }
    var text = "The file has ${data.notifications.size} notifications and ${data.clips.size} clipboard items. " +
        "Ones already saved are skipped."
    if (data.pictures > 0) text += " ${data.pictures} copied pictures are left out, as the file does not hold them."
    if (tooOld > 0) text += " $tooOld are older than your Keep history setting and will be removed straight away."
    ConfirmDialog("Import this file?", text, "Import", { Transfer.incoming = null }) { Transfer.add(app, data) }
}

private val RANGES = listOf("All time", "Today", "Last 7 days", "Last 30 days", "Custom")

@Composable
fun ExportPage(app: App, onBack: () -> Unit) {
    var what by rememberSaveable { mutableIntStateOf(0) }
    var range by rememberSaveable { mutableIntStateOf(0) }
    var format by rememberSaveable { mutableStateOf(ExportFormat.JSON) }
    var customFrom by rememberSaveable { mutableLongStateOf(startOfDay(7)) }
    var customTo by rememberSaveable { mutableLongStateOf(System.currentTimeMillis()) }

    val from = when (range) { 1 -> startOfDay(); 2 -> startOfDay(6); 3 -> startOfDay(29); 4 -> customFrom; else -> 0L }
    // The chosen minute is included.
    val to = if (range == 4) customTo / 60_000 * 60_000 + 59_999 else Long.MAX_VALUE
    val counts by produceState<kotlin.Pair<Int, Int>?>(null, what, from, to) {
        value = (if (what != 2) app.db.notifications().countBetween(from, to) else 0) to
            (if (what != 1) app.db.clips().countBetween(from, to) else 0)
    }

    val save = rememberLauncherForActivityResult(ActivityResultContracts.StartActivityForResult()) { result ->
        val uri = result.data?.data
        if (result.resultCode == Activity.RESULT_OK && uri != null) Transfer.export(app, uri, format, what, from, to)
    }

    Page("Export data", onBack) {
        SectionTitle("What to export")
        Choices(listOf("Everything", "Notifications", "Clipboard"), what) { what = it }
        SectionTitle("From when")
        Choices(RANGES, range) { range = it }
        if (range == 4) {
            Spacer(Modifier.height(8.dp))
            Group {
                Moment("From", customFrom) { customFrom = it }
                Moment("To", customTo) { customTo = it }
            }
        }
        SectionTitle("Format")
        Group {
            ExportFormat.entries.forEach { choice ->
                Row(
                    Modifier.fillMaxWidth().clickable { format = choice }.padding(horizontal = 8.dp, vertical = 4.dp),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    RadioButton(format == choice, { format = choice })
                    Spacer(Modifier.width(8.dp))
                    Column {
                        Text(choice.label)
                        Text(choice.hint, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                    }
                }
            }
        }
        val total = counts?.let { it.first + it.second } ?: 0
        Note(
            when {
                from > to -> "\"From\" is later than \"To\"."
                else -> counts?.let { "${it.first} notifications and ${it.second} clipboard items. Pictures are not included." }.orEmpty()
            }
        )
        Button(
            {
                val name = "stash-export-${DateFormat.format("yyyyMMdd-HHmm", System.currentTimeMillis())}.${format.extension}"
                save.launch(
                    Intent(Intent.ACTION_CREATE_DOCUMENT).addCategory(Intent.CATEGORY_OPENABLE)
                        .setType(format.mime).putExtra(Intent.EXTRA_TITLE, name)
                )
            },
            Modifier.fillMaxWidth().height(52.dp), enabled = total > 0,
        ) { Text("Export") }
        Note("Exports are not encrypted.")
        Spacer(Modifier.height(24.dp))
    }
}

@Composable
private fun Choices(labels: List<String>, chosen: Int, onPick: (Int) -> Unit) {
    FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
        labels.forEachIndexed { i, label -> Pill(label, chosen == i) { onPick(i) } }
    }
}

/** A date and time, changed by picking the day and then the time. */
@Composable
private fun Moment(label: String, value: Long, onChange: (Long) -> Unit) {
    val context = LocalContext.current
    var step by remember { mutableIntStateOf(0) }
    var day by remember { mutableLongStateOf(0L) }
    val shown = "${DateFormat.format("d MMM yyyy", value)}, ${clockTime(value)}"
    Item(Ic.History, label, shown) { step = 1 }
    val now = Calendar.getInstance().apply { timeInMillis = value }

    if (step == 1) {
        // The picker works in midnight UTC, so hand it the same calendar day there.
        val utc = Calendar.getInstance(TimeZone.getTimeZone("UTC")).apply {
            clear()
            set(now.get(Calendar.YEAR), now.get(Calendar.MONTH), now.get(Calendar.DAY_OF_MONTH))
        }.timeInMillis
        val date = rememberDatePickerState(initialSelectedDateMillis = utc)
        DatePickerDialog(
            onDismissRequest = { step = 0 },
            confirmButton = {
                TextButton({ day = date.selectedDateMillis ?: utc; step = 2 }) { Text("Next") }
            },
            dismissButton = { TextButton({ step = 0 }) { Text("Cancel") } },
        ) { DatePicker(date) }
    }
    if (step == 2) {
        val time = rememberTimePickerState(now.get(Calendar.HOUR_OF_DAY), now.get(Calendar.MINUTE), DateFormat.is24HourFormat(context))
        AlertDialog(
            onDismissRequest = { step = 0 },
            title = { Text("$label time") },
            text = { TimePicker(time) },
            confirmButton = {
                TextButton({
                    val picked = Calendar.getInstance(TimeZone.getTimeZone("UTC")).apply { timeInMillis = day }
                    onChange(
                        Calendar.getInstance().apply {
                            clear()
                            set(
                                picked.get(Calendar.YEAR), picked.get(Calendar.MONTH), picked.get(Calendar.DAY_OF_MONTH),
                                time.hour, time.minute,
                            )
                        }.timeInMillis
                    )
                    step = 0
                }) { Text("Set") }
            },
            dismissButton = { TextButton({ step = 0 }) { Text("Cancel") } },
        )
    }
}

/** Deleting everything: the app lock first, if there is one, then a last question. */
@Composable
fun ErasePage(app: App, activity: FragmentActivity, onBack: () -> Unit) {
    var verified by remember { mutableStateOf(!app.prefs.hasLock) }
    if (!verified) {
        LockScreen(app.prefs, activity, title = "Confirm it's you") { verified = true }
        return
    }
    Page("Delete all data", onBack) {
        Note("This removes every saved notification, clipboard item and picture, and the debug log. Settings and the app lock stay.")
    }
    ConfirmDialog(
        "Delete all saved data?",
        "All notifications, clipboard items (pinned ones too), saved pictures and the debug log will be permanently deleted. " +
            "Files you already exported or downloaded stay.",
        "Delete", onBack,
    ) {
        app.io.launch {
            app.db.notifications().clear()
            app.db.clips().clear()
            listOf(File(app.filesDir, "img"), ClipImages.dir(app)).forEach { folder -> folder.listFiles()?.forEach { it.delete() } }
            DebugLog.clear()
            withContext(Dispatchers.Main) { Toast.makeText(app, "All saved data deleted", Toast.LENGTH_SHORT).show() }
        }
    }
}
