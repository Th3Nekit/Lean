package com.th3web.lean.ui.theme

import android.content.Context
import android.graphics.BitmapFactory
import android.net.Uri
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.asAndroidBitmap
import androidx.compose.ui.graphics.asImageBitmap
import java.io.File
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext

object BackgroundImage {
    private const val FILE_NAME = "background.img"

    private const val MAX_EDGE_PX = 2048

    var bitmap by mutableStateOf<ImageBitmap?>(null)
        private set

    fun file(context: Context): File = File(context.filesDir, FILE_NAME)

    fun exists(context: Context): Boolean = file(context).isFile

    fun import(context: Context, source: Uri): Boolean {
        val decoded = runCatching {
            val bounds = BitmapFactory.Options().apply { inJustDecodeBounds = true }
            context.contentResolver.openInputStream(source)?.use {
                BitmapFactory.decodeStream(it, null, bounds)
            }
            val longest = maxOf(bounds.outWidth, bounds.outHeight)
            if (longest <= 0) return@runCatching null
            var sample = 1
            while (longest / sample > MAX_EDGE_PX) sample *= 2
            val opts = BitmapFactory.Options().apply { inSampleSize = sample }
            context.contentResolver.openInputStream(source)?.use {
                BitmapFactory.decodeStream(it, null, opts)
            }
        }.getOrNull() ?: return false

        val written = runCatching {
            val tmp = File(context.filesDir, "$FILE_NAME.tmp")
            tmp.outputStream().use { out ->
                decoded.compress(android.graphics.Bitmap.CompressFormat.JPEG, 90, out)
            }
            tmp.renameTo(file(context))
        }.getOrDefault(false)
        if (!written) return false

        bitmap = decoded.asImageBitmap()
        cache.clear()
        return true
    }

    suspend fun ensureLoaded(context: Context) {
        if (bitmap != null) return
        val f = file(context)
        if (!f.isFile) return
        val decoded = withContext(Dispatchers.IO) {
            runCatching { BitmapFactory.decodeFile(f.path)?.asImageBitmap() }.getOrNull()
        } ?: return
        if (bitmap == null) {
            bitmap = decoded
            cache.clear()
        }
    }

    private val cache = HashMap<Int, ImageBitmap>(2)

    private const val WORK_EDGE_PX = 360

    fun forBlur(blur: Int): ImageBitmap? {
        val source = bitmap ?: return null
        if (blur <= 0) return source
        cache[blur]?.let { return it }
        val result = runCatching { blurred(source.asAndroidBitmap(), blur) }.getOrNull()
            ?: return source
        if (cache.size >= 2) cache.clear()
        cache[blur] = result
        return result
    }

    private fun blurred(source: android.graphics.Bitmap, blur: Int): ImageBitmap {
        val longest = maxOf(source.width, source.height).coerceAtLeast(1)
        val k = (WORK_EDGE_PX.toFloat() / longest).coerceAtMost(1f)
        val w = (source.width * k).toInt().coerceAtLeast(8)
        val h = (source.height * k).toInt().coerceAtLeast(8)
        val small = android.graphics.Bitmap.createScaledBitmap(source, w, h, true)

        val radius = (blur / 100f * 18f).toInt().coerceIn(1, 32)
        val pixels = IntArray(w * h)
        small.getPixels(pixels, 0, w, 0, 0, w, h)
        val scratch = IntArray(w * h)
        repeat(3) {
            boxBlur(pixels, scratch, w, h, radius, vertical = false)
            boxBlur(scratch, pixels, w, h, radius, vertical = true)
        }
        val out = android.graphics.Bitmap.createBitmap(w, h, android.graphics.Bitmap.Config.ARGB_8888)
        out.setPixels(pixels, 0, w, 0, 0, w, h)
        return out.asImageBitmap()
    }

    private fun boxBlur(
        src: IntArray,
        dst: IntArray,
        w: Int,
        h: Int,
        radius: Int,
        vertical: Boolean,
    ) {
        val outer = if (vertical) w else h
        val inner = if (vertical) h else w
        val window = radius * 2 + 1
        for (o in 0 until outer) {
            var a = 0; var r = 0; var g = 0; var b = 0
            fun at(i: Int): Int {
                val idx = i.coerceIn(0, inner - 1)
                return if (vertical) src[idx * w + o] else src[o * w + idx]
            }
            for (i in -radius..radius) {
                val c = at(i)
                a += (c ushr 24) and 0xFF; r += (c ushr 16) and 0xFF
                g += (c ushr 8) and 0xFF; b += c and 0xFF
            }
            for (i in 0 until inner) {
                val c = ((a / window) shl 24) or ((r / window) shl 16) or
                    ((g / window) shl 8) or (b / window)
                if (vertical) dst[i * w + o] = c else dst[o * w + i] = c
                val out = at(i - radius)
                val inc = at(i + radius + 1)
                a += ((inc ushr 24) and 0xFF) - ((out ushr 24) and 0xFF)
                r += ((inc ushr 16) and 0xFF) - ((out ushr 16) and 0xFF)
                g += ((inc ushr 8) and 0xFF) - ((out ushr 8) and 0xFF)
                b += (inc and 0xFF) - (out and 0xFF)
            }
        }
    }

    fun clear(context: Context) {
        bitmap = null
        cache.clear()
        runCatching { file(context).delete() }
    }
}
