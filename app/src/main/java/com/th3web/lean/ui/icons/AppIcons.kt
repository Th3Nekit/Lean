package com.th3web.lean.ui.icons

import android.content.Context
import android.graphics.Bitmap
import android.graphics.Canvas
import android.graphics.drawable.Drawable
import android.util.LruCache
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.size
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import com.th3web.lean.ui.theme.LeanColors
import com.th3web.lean.ui.theme.LeanCorner

internal object AppIcons {
    private const val CACHE_BYTES = 2 * 1024 * 1024

    private val cache = object : LruCache<String, ImageBitmap>(CACHE_BYTES) {
        override fun sizeOf(key: String, value: ImageBitmap): Int =
            value.width * value.height * 4
    }

    fun cached(pkg: String, sizePx: Int): ImageBitmap? = cache.get(key(pkg, sizePx))

    suspend fun load(context: Context, pkg: String, sizePx: Int): ImageBitmap? {
        val key = key(pkg, sizePx)
        cache.get(key)?.let { return it }
        return withContext(Dispatchers.IO) {
            val drawable = runCatching { context.packageManager.getApplicationIcon(pkg) }
                .getOrNull() ?: return@withContext null
            val rendered = runCatching { drawable.render(sizePx) }.getOrNull()
            rendered?.also { cache.put(key, it) }
        }
    }

    private fun key(pkg: String, sizePx: Int) = "$pkg@$sizePx"

    private fun Drawable.render(sizePx: Int): ImageBitmap {
        val bitmap = Bitmap.createBitmap(sizePx, sizePx, Bitmap.Config.ARGB_8888)
        setBounds(0, 0, sizePx, sizePx)
        draw(Canvas(bitmap))
        return bitmap.asImageBitmap()
    }
}

@Composable
internal fun AppIcon(pkg: String, modifier: Modifier = Modifier, size: Dp = 34.dp) {
    val context = LocalContext.current
    val sizePx = with(LocalDensity.current) { size.roundToPx() }
    var icon by remember(pkg, sizePx) { mutableStateOf(AppIcons.cached(pkg, sizePx)) }
    LaunchedEffect(pkg, sizePx) {
        if (icon == null) icon = AppIcons.load(context.applicationContext, pkg, sizePx)
    }
    val shape = LeanCorner.Badge
    val box = modifier.size(size).clip(shape)
    val bitmap = icon
    if (bitmap == null) {
        Box(box.background(LeanColors.SurfaceVariant))
    } else {
        Image(
            bitmap = bitmap,
            contentDescription = null,
            modifier = box,
            contentScale = ContentScale.Fit,
        )
    }
}
