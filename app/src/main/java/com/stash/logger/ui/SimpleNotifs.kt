package com.stash.logger.ui

import androidx.compose.foundation.clickable
import androidx.compose.foundation.combinedClickable
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.draw.clip
import androidx.compose.ui.layout.ContentScale
import java.io.File
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.stash.logger.data.AppGroup
import com.stash.logger.data.Notif
import org.json.JSONArray

/*
 * The Simple view, laid out like the phone's own notification history: rows share one rounded
 * block, parted by thin lines, and carry only who, when and what.
 */

/** One row in the Simple view: a notification, or an earlier message it held before it was updated. */
class Line(val row: Notif, val version: Int, val at: Long, val title: String, val text: String) {
    val key get() = "${row.id}-$version"
}

/**
 * Chat apps put each new message into the notification already showing. The stored history of a
 * message notification is turned back into one line per message. Other kinds (downloads, progress)
 * change constantly and stay one line.
 */
fun linesOf(rows: List<Notif>, query: String, from: Long, to: Long, sort: Int): List<Line> {
    val wanted = query.trim()
    val lines = rows.flatMap { row ->
        val latest = Line(row, 0, row.postedAt, row.title, row.text)
        // Not every chat app sets the category; the messaging layout marks the rest.
        val chat = row.category == "msg" || "\"Template\",\"MessagingStyle\"" in row.details
        if (!chat || row.history == "[]") return@flatMap listOf(latest)
        val history = JSONArray(row.history)
        val earlier = (history.length() - 1 downTo 0).map {
            val old = history.getJSONObject(it)
            Line(row, it + 1, old.getLong("at"), old.optString("title"), old.optString("text"))
        }.filter {
            it.at in from..to &&
                (wanted.isEmpty() || it.title.contains(wanted, true) || it.text.contains(wanted, true) || row.appName.contains(wanted, true))
        }
        listOf(latest) + earlier
    }
    return when (sort) {
        1 -> lines.sortedBy { it.at }
        2 -> lines.sortedWith(compareBy<Line> { it.row.appName.lowercase() }.thenByDescending { it.at })
        else -> lines.sortedByDescending { it.at }
    }
}

/** One row of a block; [first] and [last] say which corners of the block it owns. */
@Composable
private fun Segment(first: Boolean, last: Boolean, selected: Boolean = false, content: @Composable () -> Unit) {
    val colors = MaterialTheme.colorScheme
    val top = if (first) 20.dp else 0.dp
    val bottom = if (last) 20.dp else 0.dp
    Surface(
        modifier = Modifier.fillMaxWidth(),
        shape = RoundedCornerShape(topStart = top, topEnd = top, bottomStart = bottom, bottomEnd = bottom),
        color = if (selected) colors.primaryContainer else colors.surfaceVariant,
        contentColor = colors.onSurface,
    ) {
        Column {
            if (!first) HorizontalDivider(Modifier.padding(horizontal = 16.dp), color = colors.outlineVariant)
            content()
        }
    }
}

/** [underApp] rows are on their app's own screen, so they leave out its icon and name. */
@Composable
fun SimpleNotif(
    line: Line, underApp: Boolean, first: Boolean, last: Boolean, selecting: Boolean, selected: Boolean,
    onClick: () -> Unit, onLongClick: () -> Unit,
) {
    val row = line.row
    val colors = MaterialTheme.colorScheme
    val muted = colors.onSurfaceVariant
    Segment(first, last, selected) {
        Row(Modifier.combinedClickable(onClick = onClick, onLongClick = onLongClick).padding(16.dp)) {
            if (selecting) {
                Icon(if (selected) Ic.Check else Ic.Circle, null, tint = colors.primary)
                Spacer(Modifier.width(12.dp))
            }
            // Inside an app, a notification with a picture shows it small at the side. The attached
            // picture belongs to the newest message; earlier rows of a chat only have the sender's.
            val picture = if (!underApp) null else remember(line.key, row.picturePath, row.iconPath) {
                listOfNotNull(row.picturePath.takeIf { line.version == 0 }, row.iconPath).firstOrNull { File(it).exists() }
            }
            Column(Modifier.weight(1f)) {
                if (!underApp) Row(Modifier.padding(bottom = 4.dp), verticalAlignment = Alignment.CenterVertically) {
                    AppIcon(row.pkg, row.appName, size = 32)
                    Spacer(Modifier.width(12.dp))
                    Text(
                        row.appName, Modifier.weight(1f, fill = false), style = MaterialTheme.typography.labelLarge,
                        color = colors.primary, maxLines = 1, overflow = TextOverflow.Ellipsis,
                    )
                    Spacer(Modifier.width(8.dp))
                    Text(clockTime(line.at), style = MaterialTheme.typography.bodySmall, color = muted)
                }
                Column(Modifier.padding(start = if (underApp) 0.dp else 44.dp)) {
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Text(
                            line.title, Modifier.weight(1f, fill = false), style = MaterialTheme.typography.labelLarge,
                            maxLines = 1, overflow = TextOverflow.Ellipsis,
                        )
                        if (underApp) {
                            if (line.title.isNotEmpty()) Spacer(Modifier.width(8.dp))
                            Text(clockTime(line.at), style = MaterialTheme.typography.bodySmall, color = muted, maxLines = 1)
                        }
                    }
                    if (line.text.isNotEmpty()) Text(
                        line.text, style = MaterialTheme.typography.bodyMedium, color = muted,
                        maxLines = 2, overflow = TextOverflow.Ellipsis,
                    )
                }
            }
            picture?.let {
                Spacer(Modifier.width(12.dp))
                FileImage(it, Modifier.size(48.dp).clip(RoundedCornerShape(12.dp)), ContentScale.Crop)
            }
        }
    }
}

/** An app in the grouped view of either style; tapping it opens that app's notifications. */
@Composable
fun AppRow(group: AppGroup, count: Int, first: Boolean, last: Boolean, onClick: () -> Unit) {
    Segment(first, last) {
        Row(Modifier.clickable(onClick = onClick).padding(16.dp), verticalAlignment = Alignment.CenterVertically) {
            AppIcon(group.pkg, group.appName, size = 32)
            Spacer(Modifier.width(12.dp))
            Column(Modifier.weight(1f)) {
                Text(group.appName, style = MaterialTheme.typography.titleSmall, maxLines = 1, overflow = TextOverflow.Ellipsis)
                Text(
                    if (count == 1) "1 notification" else "$count notifications",
                    style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
            }
            Icon(Ic.ChevronRight, null, Modifier.size(20.dp), tint = MaterialTheme.colorScheme.onSurfaceVariant)
        }
    }
}
