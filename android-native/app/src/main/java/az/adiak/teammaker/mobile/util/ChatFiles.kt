package az.adiak.teammaker.mobile.util

import android.content.Context
import android.content.Intent
import android.graphics.BitmapFactory
import android.net.Uri
import android.provider.OpenableColumns
import android.util.LruCache
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.produceState
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.unit.dp
import androidx.core.content.FileProvider
import az.adiak.teammaker.mobile.data.AdiakRepository
import java.io.File

/** A file the user picked, already read into memory (the server caps payloads at 25 MB). */
data class PickedFile(val name: String, val mime: String, val bytes: ByteArray)

object ChatFiles {
    const val MAX_BYTES = 26_214_400 // send_file rejects anything above 25 MB

    private val images = object : LruCache<String, ImageBitmap>(32) {}

    /** Reads a content URI into memory; returns null when it is too large or unreadable. */
    fun read(context: Context, uri: Uri): PickedFile? {
        val resolver = context.contentResolver
        var name = "file"
        var size = 0L
        resolver.query(uri, null, null, null, null)?.use { c ->
            if (c.moveToFirst()) {
                val i = c.getColumnIndex(OpenableColumns.DISPLAY_NAME)
                if (i >= 0) name = c.getString(i) ?: name
                val s = c.getColumnIndex(OpenableColumns.SIZE)
                if (s >= 0) size = c.getLong(s)
            }
        }
        if (size > MAX_BYTES) return null
        val bytes = runCatching { resolver.openInputStream(uri)?.use { it.readBytes() } }.getOrNull() ?: return null
        if (bytes.isEmpty() || bytes.size > MAX_BYTES) return null
        val mime = resolver.getType(uri) ?: "application/octet-stream"
        return PickedFile(name, mime, bytes)
    }

    /** Writes the attachment to the cache and hands it to a viewer app (no storage permission). */
    fun open(context: Context, bytes: ByteArray, name: String, mime: String) {
        val dir = File(context.cacheDir, "attachments").apply { mkdirs() }
        val safe = name.replace(Regex("[^A-Za-z0-9._-]"), "_").takeLast(60).ifBlank { "file" }
        val file = File(dir, safe)
        file.writeBytes(bytes)
        val uri = FileProvider.getUriForFile(context, "${context.packageName}.files", file)
        val intent = Intent(Intent.ACTION_VIEW).apply {
            setDataAndType(uri, mime.ifBlank { "*/*" })
            addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION or Intent.FLAG_ACTIVITY_NEW_TASK)
        }
        runCatching { context.startActivity(intent) }
    }

    suspend fun imageOf(repo: AdiakRepository, path: String, sticker: Boolean): ImageBitmap? {
        val key = (if (sticker) "s:" else "f:") + path
        images.get(key)?.let { return it }
        val raw = if (sticker) repo.downloadSticker(path.removePrefix("s/")) else repo.downloadChatFile(path)
        val bytes = raw ?: return null
        val bmp = runCatching { BitmapFactory.decodeByteArray(bytes, 0, bytes.size)?.asImageBitmap() }.getOrNull()
        if (bmp != null) images.put(key, bmp)
        return bmp
    }
}

/** Inline image for a chat message; shows a spinner until the bytes arrive. */
@Composable
fun ChatImage(
    repo: AdiakRepository,
    path: String,
    sticker: Boolean = false,
    modifier: Modifier = Modifier,
) {
    val bitmap by produceState<ImageBitmap?>(initialValue = null, path, sticker) {
        value = ChatFiles.imageOf(repo, path, sticker)
    }
    val shape = RoundedCornerShape(if (sticker) 12.dp else 10.dp)
    Box(modifier.clip(shape).background(androidx.compose.ui.graphics.Color(0x14000000)), contentAlignment = Alignment.Center) {
        val bmp = bitmap
        if (bmp != null) {
            Image(
                bitmap = bmp,
                contentDescription = null,
                contentScale = ContentScale.Crop,
                modifier = Modifier.clip(shape),
            )
        } else {
            CircularProgressIndicator(modifier = Modifier.size(22.dp), strokeWidth = 2.dp)
        }
    }
}
