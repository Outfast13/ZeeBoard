package com.zeeboard.app.gif

import android.content.Context
import android.graphics.BitmapFactory
import android.net.Uri
import androidx.compose.foundation.Image
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.produceState
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.layout.ContentScale
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import java.io.File

/**
 * Offline GIF library. The keyboard has no internet access, so GIFs are imported from the device in the
 * companion app and sent to chat apps through the standard "commit content" keyboard API.
 */
class GifStore(private val context: Context) {

    private val dir: File get() = File(context.filesDir, "gifs").also { it.mkdirs() }

    fun list(): List<File> =
        dir.listFiles { f -> f.extension.equals("gif", ignoreCase = true) }
            ?.sortedByDescending { it.lastModified() }
            .orEmpty()

    fun import(uri: Uri): Boolean = runCatching {
        val target = File(dir, "gif_${System.currentTimeMillis()}_${(0..9999).random()}.gif")
        context.contentResolver.openInputStream(uri)?.use { input ->
            target.outputStream().use { out -> input.copyTo(out) }
        } ?: return false
        true
    }.getOrDefault(false)

    fun delete(file: File): Boolean = file.delete()
}

/** First-frame thumbnail of a GIF, decoded off the main thread. */
@Composable
fun GifThumbnail(file: File, modifier: Modifier = Modifier) {
    val bitmap by produceState<ImageBitmap?>(null, file.path) {
        value = withContext(Dispatchers.IO) {
            runCatching {
                val opts = BitmapFactory.Options().apply { inSampleSize = 3 }
                BitmapFactory.decodeFile(file.path, opts)?.asImageBitmap()
            }.getOrNull()
        }
    }
    bitmap?.let {
        Image(bitmap = it, contentDescription = "GIF", contentScale = ContentScale.Crop, modifier = modifier)
    }
}
