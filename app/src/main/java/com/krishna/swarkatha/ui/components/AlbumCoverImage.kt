package com.krishna.swarkatha.ui.components

import android.graphics.BitmapFactory
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.GraphicEq
import androidx.compose.material3.Icon
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.layout.ContentScale
import com.krishna.swarkatha.ui.theme.AccentAmber
import com.krishna.swarkatha.ui.theme.AccentOrange
import java.io.File

@Composable
fun AlbumCoverImage(
    coverPath: String?,
    contentDescription: String?,
    modifier: Modifier = Modifier
) {
    val bitmap = remember(coverPath) {
        if (coverPath.isNullOrBlank()) null
        else runCatching {
            val f = File(coverPath)
            if (f.exists()) BitmapFactory.decodeFile(f.absolutePath)?.asImageBitmap() else null
        }.getOrNull()
    }

    if (bitmap != null) {
        Image(
            bitmap = bitmap,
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
