package com.stash.logger.ui

import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.material3.LocalContentColor
import androidx.compose.foundation.layout.Row
import com.stash.logger.Prefs
import com.stash.logger.DebugLog
import com.stash.logger.App
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.activity.result.contract.ActivityResultContracts
import androidx.activity.compose.rememberLauncherForActivityResult
import android.provider.DocumentsContract
import android.net.Uri
import android.content.Intent
import android.content.ContentValues
import android.content.Context
import android.os.Environment
import android.provider.MediaStore
import android.webkit.MimeTypeMap
import android.widget.Toast
import androidx.compose.foundation.background
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.gestures.detectTransformGestures
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawingPadding
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.unit.dp
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import java.io.File
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

/** A saved picture on a black screen: pinch or double tap to zoom, with a button to download it. */
@Composable
fun ImageViewer(path: String, onClose: () -> Unit) {
    val download = rememberDownloader()
    var zoom by remember { mutableFloatStateOf(1f) }
    var shift by remember { mutableStateOf(Offset.Zero) }

    Dialog(onClose, DialogProperties(usePlatformDefaultWidth = false, decorFitsSystemWindows = false)) {
        Box(Modifier.fillMaxSize().background(Color.Black).safeDrawingPadding()) {
            FileImage(
                path,
                Modifier.fillMaxSize()
                    .pointerInput(Unit) {
                        detectTapGestures(onDoubleTap = {
                            zoom = if (zoom > 1f) 1f else 2.5f
                            shift = Offset.Zero
                        })
                    }
                    .pointerInput(Unit) {
                        detectTransformGestures { _, pan, change, _ ->
                            zoom = (zoom * change).coerceIn(1f, 6f)
                            // The picture cannot be dragged further than its zoomed edge.
                            val x = size.width * (zoom - 1) / 2
                            val y = size.height * (zoom - 1) / 2
                            shift = Offset((shift.x + pan.x * zoom).coerceIn(-x, x), (shift.y + pan.y * zoom).coerceIn(-y, y))
                        }
                    }
                    .graphicsLayer {
                        scaleX = zoom
                        scaleY = zoom
                        translationX = shift.x
                        translationY = shift.y
                    },
                maxPixels = 2048,
            )
            IconButton(onClose, Modifier.align(Alignment.TopStart).padding(8.dp)) {
                Icon(Ic.Close, "Close", tint = Color.White)
            }
            Row(Modifier.align(Alignment.TopEnd).padding(8.dp)) {
                IconButton({ download(path) }) { Icon(Ic.Download, "Download", tint = Color.White) }
                CompositionLocalProvider(LocalContentColor provides Color.White) { LockButton() }
            }
        }
    }
}

private fun typeOf(source: File) =
    MimeTypeMap.getSingleton().getMimeTypeFromExtension(source.extension.ifEmpty { "png" }) ?: "image/png"

private fun nameFor(prefs: Prefs, source: File) =
    prefs.downloadPrefix.trim().ifEmpty { "Stash" } + "_" +
        SimpleDateFormat("yyyyMMdd_HHmmss_SSS", Locale.US).format(Date()) + "." + source.extension.ifEmpty { "png" }

private fun toast(context: Context, text: String) = Toast.makeText(context, text, Toast.LENGTH_SHORT).show()

/** Saves a picture where the Downloads setting says. */
@Composable
fun rememberDownloader(): (String) -> Unit {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    val prefs = (context.applicationContext as App).prefs
    var pending by rememberSaveable { mutableStateOf("") }
    // Only used for "Ask every time": the system's own save screen.
    val ask = rememberLauncherForActivityResult(ActivityResultContracts.StartActivityForResult()) { result ->
        val target = result.data?.data
        val path = pending
        if (target != null && path.isNotEmpty()) scope.launch {
            val ok = withContext(Dispatchers.IO) { runCatching { write(context, File(path), target) }.isSuccess }
            toast(context, if (ok) "Saved" else "Could not save the picture")
        }
    }
    return { path ->
        if (prefs.downloadTo == "ask") {
            pending = path
            val source = File(path)
            ask.launch(
                Intent(Intent.ACTION_CREATE_DOCUMENT).addCategory(Intent.CATEGORY_OPENABLE)
                    .setType(typeOf(source)).putExtra(Intent.EXTRA_TITLE, nameFor(prefs, source))
            )
        } else {
            scope.launch { download(context, path) }
        }
    }
}

private fun write(context: Context, source: File, target: Uri) {
    context.contentResolver.openOutputStream(target)!!.use { out -> source.inputStream().use { it.copyTo(out) } }
}

private suspend fun download(context: Context, path: String) {
    val prefs = (context.applicationContext as App).prefs
    val where = prefs.downloadTo
    val saved = withContext(Dispatchers.IO) {
        runCatching {
            val source = File(path)
            val name = nameFor(prefs, source)
            val resolver = context.contentResolver
            if (where == "custom") {
                val tree = Uri.parse(prefs.downloadFolder)
                val folder = DocumentsContract.buildDocumentUriUsingTree(tree, DocumentsContract.getTreeDocumentId(tree))
                write(context, source, DocumentsContract.createDocument(resolver, folder, typeOf(source), name)!!)
                return@runCatching "your folder"
            }
            val (collection, directory) = when (where) {
                "dcim" -> MediaStore.Images.Media.EXTERNAL_CONTENT_URI to Environment.DIRECTORY_DCIM
                "downloads" -> MediaStore.Downloads.EXTERNAL_CONTENT_URI to Environment.DIRECTORY_DOWNLOADS
                else -> MediaStore.Images.Media.EXTERNAL_CONTENT_URI to Environment.DIRECTORY_PICTURES
            }
            val values = ContentValues().apply {
                put(MediaStore.MediaColumns.DISPLAY_NAME, name)
                put(MediaStore.MediaColumns.MIME_TYPE, typeOf(source))
                put(MediaStore.MediaColumns.RELATIVE_PATH, "$directory/Stash")
                put(MediaStore.MediaColumns.IS_PENDING, 1)
            }
            val target = resolver.insert(collection, values)!!
            try {
                write(context, source, target)
                resolver.update(target, ContentValues().apply { put(MediaStore.MediaColumns.IS_PENDING, 0) }, null, null)
            } catch (e: Exception) {
                resolver.delete(target, null, null)
                throw e
            }
            "$directory/Stash"
        }.onFailure { e -> DebugLog.log("error") { "download to $where failed: $e" } }.getOrNull()
    }
    if (saved != null) DebugLog.log("download") { "saved to $saved" }
    toast(context, if (saved != null) "Saved to $saved" else "Could not save the picture")
}
