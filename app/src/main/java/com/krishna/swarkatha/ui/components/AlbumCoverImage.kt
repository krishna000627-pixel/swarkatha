package com.krishna.swarkatha.ui.components

import android.graphics.BitmapFactory
import android.util.LruCache
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.GraphicEq
import androidx.compose.material3.Icon
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.produceState
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.layout.ContentScale
import com.krishna.swarkatha.ui.theme.AccentAmber
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import java.io.File

object CoverBitmapCache {
    // Store at most 10 downsampled cover bitmaps (~6-8 MB worst case)
    private val cache = LruCache<String, ImageBitmap>(10)

    fun get(key: String): ImageBitmap? = synchronized(cache) { cache.get(key) }
    fun put(key: String, bmp: ImageBitmap) = synchronized(cache) { cache.put(key, bmp) }
    fun trimMemory() = synchronized(cache) { cache.evictAll() }

    fun decodeSampled(path: String, maxDimPx: Int): ImageBitmap? {
        val file = File(path)
        if (!file.exists()) return null
        val key = "${path}_${file.lastModified()}_${maxDimPx}"
        get(key)?.let { return it }

        return runCatching {
            val bounds = BitmapFactory.Options().apply { inJustDecodeBounds = true }
            BitmapFactory.decodeFile(file.absolutePath, bounds)
            var sample = 1
            while (bounds.outWidth / sample > maxDimPx || bounds.outHeight / sample > maxDimPx) {
                sample *= 2
            }
            val opts = BitmapFactory.Options().apply {
                inSampleSize = sample
                inPreferredConfig = android.graphics.Bitmap.Config.RGB_565
            }
            val raw = BitmapFactory.decodeFile(file.absolutePath, opts) ?: return@runCatching null
            val img = raw.asImageBitmap()
            put(key, img)
            img
        }.getOrNull()
    }
}

@Composable
fun AlbumCoverImage(
    coverPath: String?,
    contentDescription: String?,
    modifier: Modifier = Modifier,
    maxDimPx: Int = 512
) {
    val cachedImmediately = if (!coverPath.isNullOrBlank()) {
        val f = File(coverPath)
        CoverBitmapCache.get("${coverPath}_${f.lastModified()}_${maxDimPx}")
    } else null

    val bitmap by produceState<ImageBitmap?>(initialValue = cachedImmediately, key1 = coverPath, key2 = maxDimPx) {
        if (coverPath.isNullOrBlank()) {
            value = null
        } else {
            value = withContext(Dispatchers.IO) {
                CoverBitmapCache.decodeSampled(coverPath, maxDimPx)
            }
        }
    }

    if (bitmap != null) {
        Image(
            bitmap = bitmap!!,
            contentDescription = contentDescription,
            contentScale = ContentScale.Crop,
            modifier = modifier
        )
    } else {
        Box(
            modifier = modifier.background(
                Brush.linearGradient(listOf(Color(0xFF2D1C44), Color(0xFF15122A), Color(0xFF311B0F)))
            ),
            contentAlignment = Alignment.Center
        ) {
            Icon(
                imageVector = Icons.Rounded.GraphicEq,
                contentDescription = contentDescription,
                tint = AccentAmber.copy(alpha = 0.9f),
                modifier = Modifier.fillMaxSize(0.45f)
            )
        }
    }
}
