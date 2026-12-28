package com.stash.logger.ui

import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.text.format.DateFormat
import android.text.format.DateUtils
import android.util.LruCache
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.produceState
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.core.graphics.drawable.toBitmap
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import java.util.Calendar

fun startOfDay(daysAgo: Int = 0): Long = Calendar.getInstance().apply {
    set(Calendar.HOUR_OF_DAY, 0); set(Calendar.MINUTE, 0); set(Calendar.SECOND, 0); set(Calendar.MILLISECOND, 0)
    add(Calendar.DAY_OF_YEAR, -daysAgo)
}.timeInMillis

fun dayLabel(ms: Long): String = when {
    ms >= startOfDay() -> "Today"
    ms >= startOfDay(1) -> "Yesterday"
    else -> DateFormat.format("EEE, d MMM yyyy", ms).toString()
}

@Composable
fun clockTime(ms: Long): String = DateUtils.formatDateTime(LocalContext.current, ms, DateUtils.FORMAT_SHOW_TIME)

fun fullTime(ms: Long): String = DateFormat.format("d MMM yyyy, HH:mm:ss", ms).toString()

/** Icons and pictures already decoded, so scrolling back to a card does not load them again. */
private val images = object : LruCache<String, ImageBitmap>(16 * 1024 * 1024) {
    override fun sizeOf(key: String, value: ImageBitmap) = value.width * value.height * 4
}

@Composable
private fun loadImage(key: String, load: () -> Bitmap?): ImageBitmap? {
    val image by produceState(images.get(key), key) {
        value = images.get(key) ?: withContext(Dispatchers.IO) {
            runCatching { load()?.asImageBitmap() }.getOrNull()?.also { images.put(key, it) }
        }
    }
    return image
}

/** The app's own icon, or its first letter if it is gone from the phone. */
@Composable
fun AppIcon(pkg: String, name: String, size: Int = 38) {
    val context = LocalContext.current
    val bitmap = loadImage("app:$pkg") { context.packageManager.getApplicationIcon(pkg).toBitmap(96, 96) }
    if (bitmap != null) {
        Image(bitmap, name, Modifier.size(size.dp).clip(CircleShape))
    } else {
        Box(
            Modifier.size(size.dp).clip(CircleShape).background(MaterialTheme.colorScheme.primaryContainer),
            contentAlignment = Alignment.Center,
        ) { Text(name.take(1).uppercase(), color = MaterialTheme.colorScheme.onPrimaryContainer) }
    }
}

@Composable
fun FileImage(path: String, modifier: Modifier = Modifier, scale: ContentScale = ContentScale.Fit, maxPixels: Int = 1280) {
    val image = loadImage("$maxPixels:$path") { decodeSmall(path, maxPixels) }
    // The space is kept while loading so the card does not jump.
    if (image != null) Image(image, null, modifier, contentScale = scale) else Box(modifier)
}

/** Decodes at a reduced size so a large picture does not run the app out of memory. */
private fun decodeSmall(path: String, maxPixels: Int): Bitmap? {
    val bounds = BitmapFactory.Options().apply { inJustDecodeBounds = true }
    BitmapFactory.decodeFile(path, bounds)
    var sample = 1
    while (maxOf(bounds.outWidth, bounds.outHeight) / sample > maxPixels) sample *= 2
    return BitmapFactory.decodeFile(path, BitmapFactory.Options().apply { inSampleSize = sample })
}

@Composable
fun CardBox(modifier: Modifier = Modifier, selected: Boolean = false, content: @Composable () -> Unit) {
    Surface(
        modifier = modifier.fillMaxWidth().padding(vertical = 4.dp),
        shape = RoundedCornerShape(20.dp),
        color = if (selected) MaterialTheme.colorScheme.primaryContainer else MaterialTheme.colorScheme.surfaceVariant,
        // Without this, everything inside a card would be drawn in the faded secondary colour.
        contentColor = MaterialTheme.colorScheme.onSurface,
    ) { content() }
}

@Composable
fun SectionTitle(text: String) {
    Text(
        text, color = MaterialTheme.colorScheme.onSurfaceVariant, style = MaterialTheme.typography.labelLarge,
        modifier = Modifier.padding(start = 4.dp, top = 16.dp, bottom = 4.dp),
    )
}

/** A label on the left, its value on the right. */
@Composable
fun Pair2(label: String, value: String) {
    if (value.length > 60 || '\n' in value) {
        Column(Modifier.fillMaxWidth().padding(vertical = 5.dp)) {
            Text(label, color = MaterialTheme.colorScheme.onSurfaceVariant, style = MaterialTheme.typography.bodySmall)
            Text(value, style = MaterialTheme.typography.bodyMedium)
        }
    } else {
        Row(Modifier.fillMaxWidth().padding(vertical = 5.dp)) {
            Text(label, color = MaterialTheme.colorScheme.onSurfaceVariant, style = MaterialTheme.typography.bodyMedium)
            Spacer(Modifier.width(12.dp))
            Text(value, Modifier.weight(1f), style = MaterialTheme.typography.bodyMedium, textAlign = androidx.compose.ui.text.style.TextAlign.End)
        }
    }
}
