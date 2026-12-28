package com.stash.logger.ui

import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.StrokeJoin
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.graphics.vector.PathParser
import androidx.compose.ui.unit.dp

/*
 * One family of rounded line icons on a 24 grid. Several shapes follow Lucide (lucide.dev, ISC licence).
 */

private fun icon(
    name: String, vararg lines: String, soft: String? = null, solid: String? = null,
    width: Float = 1.8f, mirror: Boolean = false,
): ImageVector {
    val builder = ImageVector.Builder(name, 24.dp, 24.dp, 24f, 24f, autoMirror = mirror)
    val ink = SolidColor(Color.Black)
    fun nodes(d: String) = PathParser().parsePathString(d).toNodes()
    // A light wash behind the lines marks the selected tab.
    soft?.let { builder.addPath(nodes(it), fill = ink, fillAlpha = 0.28f) }
    solid?.let { builder.addPath(nodes(it), fill = ink) }
    lines.forEach {
        builder.addPath(nodes(it), stroke = ink, strokeLineWidth = width, strokeLineCap = StrokeCap.Round, strokeLineJoin = StrokeJoin.Round)
    }
    return builder.build()
}

private fun circle(x: Float, y: Float, r: Float) = "M${x - r} ${y}a$r $r 0 1 0 ${2 * r} 0a$r $r 0 1 0 ${-2 * r} 0z"

private fun box(x: Float, y: Float, w: Float, h: Float, r: Float) =
    "M${x + r} ${y}h${w - 2 * r}a$r $r 0 0 1 $r ${r}v${h - 2 * r}a$r $r 0 0 1 ${-r} ${r}h${-(w - 2 * r)}" +
        "a$r $r 0 0 1 ${-r} ${-r}v${-(h - 2 * r)}a$r $r 0 0 1 $r ${-r}z"

private const val BELL = "M6 8.5a6 6 0 0 1 12 0c0 6.5 2.5 8 2.5 8h-17s2.5-1.5 2.5-8z"
private const val CLAPPER = "M10.2 20.5a2 2 0 0 0 3.6 0"
private const val BOARD = "M16 4h2a2 2 0 0 1 2 2v14a2 2 0 0 1-2 2H6a2 2 0 0 1-2-2V6a2 2 0 0 1 2-2h2"
private const val GEAR = "M12.22 2h-.44a2 2 0 0 0-2 2v.18a2 2 0 0 1-1 1.73l-.43.25a2 2 0 0 1-2 0l-.15-.08a2 2 0 0 0-2.73.73l-.22.38a2 2 0 0 0 .73 2.73l.15.1a2 2 0 0 1 1 1.72v.51a2 2 0 0 1-1 1.74l-.15.09a2 2 0 0 0-.73 2.73l.22.38a2 2 0 0 0 2.73.73l.15-.08a2 2 0 0 1 2 0l.43.25a2 2 0 0 1 1 1.73V20a2 2 0 0 0 2 2h.44a2 2 0 0 0 2-2v-.18a2 2 0 0 1 1-1.73l.43-.25a2 2 0 0 1 2 0l.15.08a2 2 0 0 0 2.73-.73l.22-.39a2 2 0 0 0-.73-2.73l-.15-.08a2 2 0 0 1-1-1.74v-.5a2 2 0 0 1 1-1.74l.15-.09a2 2 0 0 0 .73-2.73l-.22-.38a2 2 0 0 0-2.73-.73l-.15.08a2 2 0 0 1-2 0l-.43-.25a2 2 0 0 1-1-1.73V4a2 2 0 0 0-2-2z"
private const val PUSHPIN = "M9 10.8a2 2 0 0 1-1.1 1.8l-1.8.9A2 2 0 0 0 5 15.2V16a1 1 0 0 0 1 1h12a1 1 0 0 0 1-1v-.8a2 2 0 0 0-1.1-1.8l-1.8-.9a2 2 0 0 1-1.1-1.8V7a1 1 0 0 1 1-1 2 2 0 0 0 0-4H8a2 2 0 0 0 0 4 1 1 0 0 1 1 1z"
private const val TRASH = "M4 6h16M9 6V4.5A1.5 1.5 0 0 1 10.5 3h3A1.5 1.5 0 0 1 15 4.5V6M18.5 6l-.9 13a2 2 0 0 1-2 2H8.4a2 2 0 0 1-2-2L5.5 6"

object Ic {
    val Bell by lazy { icon("bell", BELL, CLAPPER) }
    val BellOn by lazy { icon("bellOn", BELL, CLAPPER, soft = BELL) }
    val BellOff by lazy {
        icon("bellOff", "M8.7 3.9a6 6 0 0 1 9.3 4.6c0 2.6.4 4.4.9 5.6", "M17 16.5H3.5s2.5-1.5 2.5-8c0-.5.1-1 .2-1.5", CLAPPER, "M3 3l18 18")
    }
    val Clipboard by lazy { icon("clipboard", box(8f, 2f, 8f, 4f, 1.2f), BOARD, "M9 12h6M9 16h4") }
    val ClipboardOn by lazy { icon("clipboardOn", box(8f, 2f, 8f, 4f, 1.2f), BOARD, "M9 12h6M9 16h4", soft = box(4f, 4f, 16f, 18f, 2f)) }
    val Settings by lazy { icon("settings", GEAR, circle(12f, 12f, 3f)) }
    val SettingsOn by lazy { icon("settingsOn", GEAR, circle(12f, 12f, 3f), soft = GEAR) }
    val Search by lazy { icon("search", circle(11f, 11f, 7f), "M20.5 20.5l-4.4-4.4") }
    val SearchOff by lazy { icon("searchOff", circle(11f, 11f, 7f), "M20.5 20.5l-4.4-4.4", "M8.8 8.8l4.4 4.4M13.2 8.8l-4.4 4.4") }
    val Filter by lazy { icon("filter", "M4 6h16M7 12h10M10 18h4") }
    val Pin by lazy { icon("pin", "M12 17v5", PUSHPIN) }
    val PinOn by lazy { icon("pinOn", "M12 17v5", PUSHPIN, solid = PUSHPIN) }
    val Copy by lazy { icon("copy", box(8f, 8f, 13f, 13f, 3f), "M4 16a2 2 0 0 1-1-1.7V6a3 3 0 0 1 3-3h8.3A2 2 0 0 1 16 4") }
    val Back by lazy { icon("back", "M19.5 12H5M11 5.5L4.5 12l6.5 6.5", mirror = true) }
    val Share by lazy { icon("share", circle(18f, 5f, 3f), circle(6f, 12f, 3f), circle(18f, 19f, 3f), "M8.6 13.5l6.8 4M15.4 6.5l-6.8 4") }
    val Trash by lazy { icon("trash", TRASH, "M10 11v6M14 11v6") }
    val TrashAll by lazy { icon("trashAll", TRASH, "M10 11.5l4 5M14 11.5l-4 5") }
    val ChevronDown by lazy { icon("chevronDown", "M6 9.5l6 6 6-6") }
    val ChevronUp by lazy { icon("chevronUp", "M6 14.5l6-6 6 6") }
    val Close by lazy { icon("close", "M6 6l12 12M18 6L6 18") }
    val SelectAll by lazy { icon("selectAll", "M2.5 12.5L7 17 17 7", "M12.5 16.5l.5.5 9-9.5") }
    val Lock by lazy { icon("lock", box(4f, 11f, 16f, 10f, 3f), "M8 11V7a4 4 0 0 1 8 0v4", "M12 15v2") }
    val LockOpen by lazy { icon("lockOpen", box(4f, 11f, 16f, 10f, 3f), "M8 11V7a4 4 0 0 1 7.7-1.5", "M12 15v2") }
    val Fingerprint by lazy {
        icon(
            "fingerprint", "M3.5 9a9 9 0 0 1 17 0", "M5.5 16c.3-.8.5-1.8.5-3v-2a6 6 0 0 1 12 0v2c0 1.5-.2 3-.7 4.5",
            "M8.5 18c.6-1.2.9-2.500.9-4.500V11a2.6 2.6 0 0 1 5.2 0v2c0 3-1 5.500-2.400 7.500", "M12 11.500V13c0 2.500-.500 4.500-1.500 6.500",
        )
    }
    val Backspace by lazy { icon("backspace", "M9.5 5H19a2 2 0 0 1 2 2v10a2 2 0 0 1-2 2H9.500L3 12z", "M12 9.500l5 5M17 9.500l-5 5", mirror = true) }
    val Check by lazy { icon("check", circle(12f, 12f, 9f), "M8 12.3l2.7 2.7 5.5-5.5") }
    val Circle by lazy { icon("circle", circle(12f, 12f, 9f)) }
    val Keypad by lazy { icon("keypad", "M6 5h.01M12 5h.01M18 5h.01M6 10h.01M12 10h.01M18 10h.01M6 15h.01M12 15h.01M18 15h.01M12 20h.01", width = 2.8f) }
    val Pattern by lazy {
        icon("pattern", circle(5f, 5f, 2f), circle(19f, 5f, 2f), circle(12f, 12f, 2f), circle(19f, 19f, 2f), "M7 5h10M17.5 6.5l-4 4M13.5 13.5l4 4")
    }
    val Timer by lazy { icon("timer", circle(12f, 13.5f, 8f), "M12 9.5v4l2.5 2M9.5 2.5h5") }
    val Folder by lazy { icon("folder", "M3 7a2 2 0 0 1 2-2h4l2.500 3H19a2 2 0 0 1 2 2v8a2 2 0 0 1-2 2H5a2 2 0 0 1-2-2z") }
    val Edit by lazy { icon("edit", "M16.5 3.5a2.1 2.1 0 0 1 3 3L8 18l-4 1 1-4z", "M14.5 5.5l3 3") }
    val Bug by lazy {
        icon("bug", box(7.5f, 7f, 9f, 13f, 4.5f), "M9 7a3 3 0 0 1 6 0M12 12v8M3 13h4.5M16.5 13H21M4 20l4-2.5M20 20l-4-2.5M4 7l4 3M20 7l-4 3")
    }
    val File by lazy { icon("file", "M14 3H7a2 2 0 0 0-2 2v14a2 2 0 0 0 2 2h10a2 2 0 0 0 2-2V8z", "M14 3v5h5M9 13h6M9 17h6") }
    val Save by lazy { icon("save", "M5 3h11l5 5v11a2 2 0 0 1-2 2H5a2 2 0 0 1-2-2V5a2 2 0 0 1 2-2z", "M8 3v5h7M7 21v-7h10v7") }
    val Shield by lazy { icon("shield", "M12 3l8 3v6c0 4.500-3.500 7.500-8 9-4.500-1.500-8-4.500-8-9V6z", "M8.8 12l2.2 2.2 4.200-4.400") }
    val EyeOff by lazy {
        icon(
            "eyeOff", "M10 5.200A10 10 0 0 1 12 5c6 0 9.500 7 9.500 7a16 16 0 0 1-2.200 3.100", "M6.500 6.700C3.900 8.500 2.500 12 2.500 12s3.500 7 9.500 7a9 9 0 0 0 4.500-1.200",
            "M10 10.100a2.800 2.800 0 0 0 3.900 3.900", "M3 3l18 18",
        )
    }
    val Palette by lazy {
        icon(
            "palette", "M12 3a9 9 0 0 0 0 18c1.200 0 1.900-.900 1.900-1.900 0-1.400-1-1.600-1-2.700 0-.900.800-1.600 1.700-1.600H17a4 4 0 0 0 4-4C21 6.500 17 3 12 3z",
            "M7.500 11.500h.01M10 7.500h.01M15 7.500h.01",
        )
    }
    val Ban by lazy { icon("ban", circle(12f, 12f, 9f), "M5.7 5.7l12.6 12.6") }
    val History by lazy { icon("history", "M3.5 12a8.5 8.5 0 1 0 2.600-6.100L3.500 8.500", "M3.5 3.5v5h5", "M12 7.500V12l3 2") }
    val Download by lazy { icon("download", "M12 3.500v11M7 10l5 5 5-5M5 20.500h14") }
    val Braces by lazy {
        icon("braces", "M8 3.5H7a2 2 0 0 0-2 2V10a2 2 0 0 1-2 2 2 2 0 0 1 2 2v4.500a2 2 0 0 0 2 2h1", "M16 20.500h1a2 2 0 0 0 2-2V14a2 2 0 0 1 2-2 2 2 0 0 1-2-2V5.500a2 2 0 0 0-2-2h-1")
    }
    val Table by lazy { icon("table", box(3f, 4f, 18f, 16f, 3f), "M3 10h18M3 15h18M10 10v10") }
    val Code by lazy { icon("code", "M8 7l-5 5 5 5M16 7l5 5-5 5M13.5 5l-3 14") }
    val Battery by lazy { icon("battery", box(2f, 7f, 17f, 10f, 3f), "M22 10.5v3M6 10.5v3M9.5 10.5v3M13 10.5v3") }
    val Info by lazy { icon("info", circle(12f, 12f, 9f), "M12 11v5.5M12 7.5h.01") }
}
