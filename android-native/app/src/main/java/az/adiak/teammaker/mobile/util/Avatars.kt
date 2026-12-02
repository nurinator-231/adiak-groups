package az.adiak.teammaker.mobile.util

import android.content.Context
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.net.Uri
import android.util.Base64
import android.util.LruCache
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.produceState
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import az.adiak.teammaker.mobile.ui.components.InitialAvatar
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import java.io.ByteArrayOutputStream
import kotlin.math.max
import kotlin.math.min

/**
 * Profile pictures.
 *
 * The web app stores a small square JPEG as a data URL inside `profiles.avatar`
 * (`main.js`: a 96x96 canvas encoded with `toDataURL("image/jpeg", .7)`), and the
 * column is capped at 30000 characters (`profiles_avatar_check`). We keep the same
 * contract, only with a slightly larger square so the image stays sharp on
 * xxhdpi screens: 192px at quality 70 is roughly 8 KB, well under the cap.
 */
private const val AVATAR_PX = 192
private const val AVATAR_QUALITY = 70
const val AVATAR_PREFIX = "data:image/jpeg;base64,"

private val cache = LruCache<String, ImageBitmap>(64)

/** Decodes `data:image/...;base64,...` into a bitmap; null for empty/invalid values. */
fun decodeAvatar(dataUrl: String?): ImageBitmap? {
    val raw = dataUrl?.trim().orEmpty()
    if (raw.isEmpty()) return null
    if (!raw.startsWith("data:image/")) return null
    val key = raw.hashCode().toString()
    cache.get(key)?.let { return it }
    val comma = raw.indexOf(',')
    if (comma < 0) return null
    val bytes = runCatching { Base64.decode(raw.substring(comma + 1), Base64.DEFAULT) }.getOrNull() ?: return null
    val bitmap = runCatching { BitmapFactory.decodeByteArray(bytes, 0, bytes.size) }.getOrNull() ?: return null
    return bitmap.asImageBitmap().also { cache.put(key, it) }
}

/** Avatar with a graceful fallback to the brand-gradient initials chip. */
@Composable
fun Avatar(
    name: String,
    avatar: String?,
    size: Dp = 44.dp,
    modifier: Modifier = Modifier,
) {
    val bitmap by produceState<ImageBitmap?>(initialValue = decodeAvatar(avatar), avatar) {
        value = decodeAvatar(avatar)
    }
    if (bitmap != null) {
        Box(modifier = modifier.size(size).clip(CircleShape)) {
            Image(
                bitmap = bitmap!!,
                contentDescription = null,
                contentScale = ContentScale.Crop,
                modifier = Modifier.fillMaxSize(),
            )
        }
    } else {
        InitialAvatar(name, size = size, modifier = modifier)
    }
}

/**
 * Reads the picked image, center-crops it to a square and returns the data URL
 * the server expects. Mirrors the web canvas crop.
 */
suspend fun encodeAvatar(context: Context, uri: Uri): String? = withContext(Dispatchers.IO) {
    runCatching {
        val bounds = BitmapFactory.Options().apply { inJustDecodeBounds = true }
        context.contentResolver.openInputStream(uri)?.use { BitmapFactory.decodeStream(it, null, bounds) }
        if (bounds.outWidth <= 0 || bounds.outHeight <= 0) return@runCatching null

        val opts = BitmapFactory.Options().apply {
            inSampleSize = sampleSize(bounds.outWidth, bounds.outHeight, AVATAR_PX * 2)
        }
        val source = context.contentResolver.openInputStream(uri)?.use {
            BitmapFactory.decodeStream(it, null, opts)
        } ?: return@runCatching null

        val side = min(source.width, source.height)
        val square = Bitmap.createBitmap(
            source,
            max(0, (source.width - side) / 2),
            max(0, (source.height - side) / 2),
            side,
            side,
        )
        val scaled = if (side == AVATAR_PX) square else Bitmap.createScaledBitmap(square, AVATAR_PX, AVATAR_PX, true)
        val out = ByteArrayOutputStream()
        scaled.compress(Bitmap.CompressFormat.JPEG, AVATAR_QUALITY, out)
        if (square !== source) square.recycle()
        if (scaled !== square && scaled !== source) scaled.recycle()
        if (source !== scaled && source !== square) source.recycle()
        AVATAR_PREFIX + Base64.encodeToString(out.toByteArray(), Base64.NO_WRAP)
    }.getOrNull()
}

private fun sampleSize(width: Int, height: Int, target: Int): Int {
    var sample = 1
    var w = width
    var h = height
    while (w / 2 >= target && h / 2 >= target) {
        w /= 2
        h /= 2
        sample *= 2
    }
    return sample
}
