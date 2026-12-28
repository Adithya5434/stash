package com.stash.logger.ui

import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.material3.ColorScheme
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Typography
import androidx.compose.material3.darkColorScheme
import androidx.compose.material3.lightColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.sp

/** The handful of colours a theme is made of; the rest follows from them. */
class Palette(
    val name: String, val dark: Boolean,
    val background: Long, val card: Long, val accent: Long, val onAccent: Long,
    val container: Long, val onContainer: Long, val text: Long, val muted: Long, val line: Long,
)

private val LIGHT = Palette("Light", false, 0xFFF5F5FA, 0xFFFFFFFF, 0xFF4A54D1, 0xFFFFFFFF, 0xFFE4E6FD, 0xFF1B2170, 0xFF15172B, 0xFF62667D, 0xFFE6E7F0)
private val MIDNIGHT = Palette("Midnight", true, 0xFF0F1117, 0xFF1A1D26, 0xFFA5ADFF, 0xFF12153D, 0xFF282C52, 0xFFDDE0FF, 0xFFECEDF5, 0xFF9EA2B8, 0xFF2A2E3B)

val PALETTES = listOf(
    LIGHT,
    Palette("Sunrise", false, 0xFFFFF7F0, 0xFFFFFFFF, 0xFFC2500A, 0xFFFFFFFF, 0xFFFFE3CF, 0xFF5A2300, 0xFF2B1B10, 0xFF7A6354, 0xFFF1E3D8),
    Palette("Rose", false, 0xFFFFF5F7, 0xFFFFFFFF, 0xFFBE185D, 0xFFFFFFFF, 0xFFFCE0EA, 0xFF5E0A2C, 0xFF2A1219, 0xFF7C5A65, 0xFFF3E0E6),
    Palette("Mint", false, 0xFFF1FAF6, 0xFFFFFFFF, 0xFF0B7A5B, 0xFFFFFFFF, 0xFFD3F1E5, 0xFF04382A, 0xFF10231D, 0xFF55706A, 0xFFDDEDE6),
    MIDNIGHT,
    Palette("AMOLED", true, 0xFF000000, 0xFF121318, 0xFFA5ADFF, 0xFF12153D, 0xFF282C52, 0xFFDDE0FF, 0xFFECEDF5, 0xFF9EA2B8, 0xFF24262E),
    Palette("Ocean", true, 0xFF07151F, 0xFF0F2331, 0xFF5CC8F2, 0xFF00263A, 0xFF12405A, 0xFFCFEFFF, 0xFFE6F3FA, 0xFF93AEBF, 0xFF1D394B),
    Palette("Forest", true, 0xFF0C1410, 0xFF16221B, 0xFF7DD99B, 0xFF00341A, 0xFF1F4430, 0xFFD2F5DC, 0xFFE8F3EB, 0xFF9AB2A2, 0xFF26382D),
    Palette("Mocha", true, 0xFF17110E, 0xFF241B16, 0xFFE9B384, 0xFF3D1F00, 0xFF4A3323, 0xFFFFE0C7, 0xFFF5EBE4, 0xFFBBA698, 0xFF3A2D25),
    Palette("Plum", true, 0xFF140F1A, 0xFF201828, 0xFFD6A2F7, 0xFF35104F, 0xFF422A58, 0xFFF2DBFF, 0xFFF2EBF7, 0xFFAE9FBA, 0xFF332841),
)

/** "System" follows the phone's own light or dark setting. */
@Composable
fun paletteFor(name: String): Palette =
    PALETTES.firstOrNull { it.name == name } ?: if (name == "System" && !isSystemInDarkTheme()) LIGHT else MIDNIGHT

private fun Palette.scheme(): ColorScheme {
    val base = if (dark) darkColorScheme() else lightColorScheme()
    return base.copy(
        primary = Color(accent), onPrimary = Color(onAccent),
        primaryContainer = Color(container), onPrimaryContainer = Color(onContainer),
        secondaryContainer = Color(container), onSecondaryContainer = Color(onContainer),
        background = Color(background), onBackground = Color(text),
        surface = Color(background), onSurface = Color(text),
        surfaceVariant = Color(card), onSurfaceVariant = Color(muted),
        surfaceContainer = Color(card), surfaceContainerLow = Color(card), surfaceContainerHigh = Color(card),
        surfaceContainerHighest = Color(card), outlineVariant = Color(line), outline = Color(muted),
    )
}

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
    MaterialTheme(colorScheme = paletteFor(name).scheme(), typography = type, content = content)
}
