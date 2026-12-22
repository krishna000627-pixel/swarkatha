package com.krishna.swarkatha.ui.components

import androidx.compose.animation.core.LinearEasing
import androidx.compose.animation.core.RepeatMode
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.tween
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import com.krishna.swarkatha.ui.theme.AccentAmber
import kotlin.math.roundToInt

@Composable
fun PlayingBars(
    modifier: Modifier = Modifier,
    color: Color = AccentAmber,
    barWidth: Dp = 3.dp,
    maxHeight: Dp = 16.dp,
    isPlaying: Boolean = true
) {
    val transition = rememberInfiniteTransition(label = "playing_bars")
    val h1 by transition.animateFloat(
        initialValue = 0.25f,
        targetValue = 0.95f,
        animationSpec = infiniteRepeatable(tween(420, easing = LinearEasing), RepeatMode.Reverse),
        label = "b1"
    )
    val h2 by transition.animateFloat(
        initialValue = 0.85f,
        targetValue = 0.22f,
        animationSpec = infiniteRepeatable(tween(520, easing = LinearEasing), RepeatMode.Reverse),
        label = "b2"
    )
    val h3 by transition.animateFloat(
        initialValue = 0.35f,
        targetValue = 1.0f,
        animationSpec = infiniteRepeatable(tween(370, easing = LinearEasing), RepeatMode.Reverse),
        label = "b3"
    )

    Row(
        modifier = modifier.height(maxHeight),
        horizontalArrangement = Arrangement.spacedBy(2.dp),
        verticalAlignment = Alignment.Bottom
    ) {
        val levels = if (isPlaying) listOf(h1, h2, h3) else listOf(0.32f, 0.55f, 0.28f)
        levels.forEach { frac ->
            Box(
                modifier = Modifier
                    .width(barWidth)
                    .fillMaxHeight(frac.coerceIn(0.18f, 1f))
                    .clip(RoundedCornerShape(2.dp))
                    .background(color)
            )
        }
    }
}

fun formatDurationEstimate(remainingChars: Int, speed: Float = 1.0f): String {
    if (remainingChars <= 0) return "Done"
    // Average Hindi TTS speaking rate ~13.5 chars/sec at 1.0x
    val cps = (13.5f * speed.coerceIn(0.5f, 2.2f))
    val totalSec = (remainingChars / cps).roundToInt().coerceAtLeast(1)
    val hrs = totalSec / 3600
    val mins = (totalSec % 3600) / 60
    val secs = totalSec % 60
    return when {
        hrs > 0 -> "~${hrs}h ${mins}m"
        mins > 0 -> "~${mins}m"
        else -> "~${secs}s"
    }
}

fun formatBytes(bytes: Long): String {
    return when {
        bytes <= 0L -> "0 MB"
        bytes < 1024L * 1024L -> "${(bytes / 1024.0).roundToInt()} KB"
        else -> String.format("%.1f MB", bytes / (1024.0 * 1024.0))
    }
}

fun formatSpeedLabel(speed: Float): String {
    return "${String.format("%.2f", speed).trimEnd('0').trimEnd('.')}x"
}

fun formatListeningTime(totalSeconds: Long): String {
    if (totalSeconds <= 0L) return "0m"
    val hrs = totalSeconds / 3600L
    val mins = (totalSeconds % 3600L) / 60L
    val secs = totalSeconds % 60L
    return when {
        hrs > 0L -> "${hrs}h ${mins}m"
        mins > 0L -> "${mins}m"
        else -> "${secs}s"
    }
}
