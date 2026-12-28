package com.stash.logger.capture

import com.stash.logger.DebugLog
import android.content.Context
import android.graphics.BitmapFactory
import android.net.Uri
import android.util.Log
import android.webkit.MimeTypeMap
import java.io.File
import java.security.MessageDigest

/** Our own copies of copied pictures, since the original can disappear once the clipboard changes. */
object ClipImages {
    private const val MAX_BYTES = 30L * 1024 * 1024

    class Saved(val path: String, val description: String)

    fun dir(context: Context) = File(context.filesDir, "clipimg")

    /** Copies the picture in, named by its contents so that copying it twice keeps one file. */
    fun save(context: Context, uri: Uri, mime: String): Saved? = runCatching {
        val folder = dir(context).apply { mkdirs() }
        val temp = File.createTempFile("incoming", null, folder)
        try {
            val digest = MessageDigest.getInstance("SHA-256")
            context.contentResolver.openInputStream(uri)!!.use { input ->
                temp.outputStream().use { output ->
                    val buffer = ByteArray(64 * 1024)
                    var total = 0L
                    while (true) {
                        val n = input.read(buffer)
                        if (n < 0) break
                        total += n
                        check(total <= MAX_BYTES) { "picture is too large" }
                        digest.update(buffer, 0, n)
                        output.write(buffer, 0, n)
                    }
                }
            }
            val bounds = BitmapFactory.Options().apply { inJustDecodeBounds = true }
            BitmapFactory.decodeFile(temp.path, bounds)
            check(bounds.outWidth > 0) { "not a readable picture" }
            val extension = MimeTypeMap.getSingleton().getExtensionFromMimeType(mime) ?: "img"
            val name = digest.digest().joinToString("") { "%02x".format(it) }
            val file = File(folder, "$name.$extension")
            if (!file.exists()) check(temp.renameTo(file)) else file.setLastModified(System.currentTimeMillis())
            Saved(file.absolutePath, "Image ${bounds.outWidth}\u00d7${bounds.outHeight}")
        } finally {
            temp.delete()
        }
    }.onFailure {
        Log.w(ReadActivity.TAG, "could not save the copied picture: ${it.javaClass.simpleName}")
        DebugLog.log("error") { "could not save the copied picture from $uri: $it" }
    }.getOrNull()
}
