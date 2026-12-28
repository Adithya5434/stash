package com.stash.logger.ui

import androidx.compose.ui.unit.sp
import androidx.compose.ui.text.TextStyle
import androidx.compose.material3.Typography
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.text.format.DateFormat
import android.text.format.DateUtils
import android.util.LruCache
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.isSystemInDarkTheme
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
import androidx.compose.material3.darkColorScheme
import androidx.compose.material3.lightColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.produceState
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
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

val THEMES = listOf("Midnight", "AMOLED", "Light", "System")

private fun style(size: Int, line: Int, weight: FontWeight) =
    TextStyle(fontSize = size.sp, lineHeight = line.sp, fontWeight = weight)

/** Four sizes (24, 16, 14, 12) and two weights, so the hierarchy stays easy to read. */
private val type = Typography(
    headlineSmall = style(24, 32, FontWeight.SemiBold),
    titleLarge = style(24, 32, FontWeight.SemiBold),
    titleMedium = style(16, 24, FontWeight.SemiBold),
    titleSmall = style(16, 22, FontWeight.SemiBold),
    bodyLarge = style(16, 24, FontWeight.Normal),
    bodyMedium = style(14, 20, FontWeight.Normal),
    bodySmall = style(12, 16, FontWeight.Normal),
    labelLarge = style(14, 20, FontWeight.SemiBold),
    labelMedium = style(12, 16, FontWeight.SemiBold),
    labelSmall = style(12, 16, FontWeight.Normal),
)

@Composable
fun StashTheme(name: String, content: @Composable () -> Unit) {
    val dark = name == "Midnight" || name == "AMOLED" || name == "System" && isSystemInDarkTheme()
    val colors = if (dark) {
        val background = if (name == "AMOLED") Color.Black else Color(0xFF0F1117)
        val card = if (name == "AMOLED") Color(0xFF121318) else Color(0xFF1A1D26)
        darkColorScheme(
            primary = Color(0xFFA5ADFF), onPrimary = Color(0xFF12153D),
            primaryContainer = Color(0xFF282C52), onPrimaryContainer = Color(0xFFDDE0FF),
            secondaryContainer = Color(0xFF282C52), onSecondaryContainer = Color(0xFFDDE0FF),
            background = background, onBackground = Color(0xFFECEDF5),
            surface = background, onSurface = Color(0xFFECEDF5),
            surfaceVariant = card, onSurfaceVariant = Color(0xFF9EA2B8),
            surfaceContainer = card, surfaceContainerLow = card, surfaceContainerHigh = card,
            surfaceContainerHighest = card, outlineVariant = Color(0xFF2A2E3B),
        )
    } else {
        lightColorScheme(
            primary = Color(0xFF4A54D1), onPrimary = Color.White,
            primaryContainer = Color(0xFFE4E6FD), onPrimaryContainer = Color(0xFF1B2170),
            secondaryContainer = Color(0xFFE4E6FD), onSecondaryContainer = Color(0xFF1B2170),
            background = Color(0xFFF5F5FA), onBackground = Color(0xFF15172B),
            surface = Color(0xFFF5F5FA), onSurface = Color(0xFF15172B),
            surfaceVariant = Color.White, onSurfaceVariant = Color(0xFF62667D),
            surfaceContainer = Color.White, surfaceContainerLow = Color.White,
            surfaceContainerHigh = Color.White, surfaceContainerHighest = Color.White,
            outlineVariant = Color(0xFFE6E7F0),
        )
    }
    MaterialTheme(colorScheme = colors, typography = type, content = content)
}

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
