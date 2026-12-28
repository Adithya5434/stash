package com.stash.logger.ui

import androidx.compose.material3.IconButtonDefaults
import androidx.compose.material3.FilledIconButton
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.Close
import androidx.compose.material.icons.outlined.Delete
import androidx.compose.material.icons.outlined.FilterList
import androidx.compose.material.icons.outlined.Search
import androidx.compose.material.icons.outlined.SelectAll
import androidx.compose.material.icons.outlined.Share
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.DateRangePicker
import androidx.compose.material3.DatePickerDialog
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.rememberDateRangePickerState
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import java.util.Calendar
import java.util.TimeZone

@Composable
fun Header(title: String, subtitle: String, filtersOn: Boolean, onSearch: () -> Unit, onFilter: () -> Unit) {
    Row(Modifier.fillMaxWidth().padding(start = 16.dp, end = 12.dp, top = 16.dp, bottom = 12.dp), verticalAlignment = Alignment.CenterVertically) {
        Column(Modifier.weight(1f)) {
            Text(title, style = MaterialTheme.typography.headlineSmall)
            Text(subtitle, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
        }
        val colors = MaterialTheme.colorScheme
        val quiet = IconButtonDefaults.filledIconButtonColors(containerColor = colors.surfaceVariant, contentColor = colors.onSurface)
        val active = IconButtonDefaults.filledIconButtonColors(containerColor = colors.primary, contentColor = colors.onPrimary)
        FilledIconButton(onSearch, colors = quiet) { Icon(Icons.Outlined.Search, "Search") }
        Spacer(Modifier.width(4.dp))
        FilledIconButton(onFilter, colors = if (filtersOn) active else quiet) { Icon(Icons.Outlined.FilterList, "Filters") }
    }
}

@Composable
fun SearchField(query: String, hint: String, onChange: (String) -> Unit, onClose: () -> Unit) {
    OutlinedTextField(
        value = query, onValueChange = onChange, singleLine = true,
        placeholder = { Text(hint) },
        leadingIcon = { Icon(Icons.Outlined.Search, null) },
        trailingIcon = { IconButton(onClose) { Icon(Icons.Outlined.Close, "Close search") } },
        shape = CircleShape,
        modifier = Modifier.fillMaxWidth().padding(start = 16.dp, end = 16.dp, bottom = 12.dp),
    )
}

@Composable
fun SelectionBar(count: Int, onClose: () -> Unit, onAll: () -> Unit, onShare: () -> Unit, onDelete: () -> Unit) {
    Row(
        Modifier.fillMaxWidth().padding(8.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(4.dp),
    ) {
        IconButton(onClose) { Icon(Icons.Outlined.Close, "Cancel selection") }
        Text("$count selected", Modifier.weight(1f), style = MaterialTheme.typography.titleMedium)
        IconButton(onAll) { Icon(Icons.Outlined.SelectAll, "Select all shown") }
        IconButton(onShare) { Icon(Icons.Outlined.Share, "Share") }
        IconButton(onDelete) { Icon(Icons.Outlined.Delete, "Delete", tint = MaterialTheme.colorScheme.error) }
    }
}

/** The search text with LIKE wildcards taken literally. */
fun likeText(q: String) = q.trim().replace("\\", "\\\\").replace("%", "\\%").replace("_", "\\_")

@Composable
fun DateRangeDialog(onDismiss: () -> Unit, onPick: (Long, Long) -> Unit) {
    val state = rememberDateRangePickerState()
    DatePickerDialog(
        onDismissRequest = onDismiss,
        confirmButton = {
            TextButton(onClick = {
                val start = state.selectedStartDateMillis
                if (start != null) {
                    val end = state.selectedEndDateMillis ?: start
                    onPick(localDay(start), localDay(end) + 86_399_999L)
                }
                onDismiss()
            }) { Text("Apply") }
        },
        dismissButton = { TextButton(onDismiss) { Text("Cancel") } },
    ) { DateRangePicker(state, Modifier.weight(1f)) }
}

/** The picker reports midnight UTC; we need midnight on this phone. */
private fun localDay(utc: Long): Long {
    val source = Calendar.getInstance(TimeZone.getTimeZone("UTC")).apply { timeInMillis = utc }
    return Calendar.getInstance().apply {
        clear()
        set(source.get(Calendar.YEAR), source.get(Calendar.MONTH), source.get(Calendar.DAY_OF_MONTH))
    }.timeInMillis
}

@Composable
fun ConfirmDialog(title: String, text: String, confirm: String, onDismiss: () -> Unit, onConfirm: () -> Unit) {
    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text(title) },
        text = { Text(text) },
        confirmButton = { TextButton(onClick = { onDismiss(); onConfirm() }) { Text(confirm) } },
        dismissButton = { TextButton(onDismiss) { Text("Cancel") } },
    )
}
