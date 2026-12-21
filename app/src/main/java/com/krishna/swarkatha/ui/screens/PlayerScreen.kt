package com.krishna.swarkatha.ui.screens

import androidx.compose.animation.core.*
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.*
import androidx.compose.material3.*
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.scale
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.krishna.swarkatha.data.PlayerUiState
import com.krishna.swarkatha.data.SpeakerRole
import com.krishna.swarkatha.ui.components.AlbumCoverImage
import com.krishna.swarkatha.ui.theme.*
import kotlin.math.abs

@Composable
fun PlayerScreen(
    state: PlayerUiState,
    onTogglePlay: () -> Unit,
    onPrevLine: () -> Unit,
    onNextLine: () -> Unit,
    onPrevChapter: () -> Unit,
    onNextChapter: () -> Unit,
    onSeekLine: (Int) -> Unit,
    onOpenCast: () -> Unit,
    onCycleSpeed: () -> Unit,
    onBackToLibrary: () -> Unit
) {
    val chapter = state.currentChapter
    val listState = rememberLazyListState()

    LaunchedEffect(chapter?.id, state.currentLineIndex) {
        if (chapter != null && state.currentLineIndex in chapter.lines.indices) {
            listState.animateScrollToItem((state.currentLineIndex - 1).coerceAtLeast(0))
        }
    }

    val pulseTransition = rememberInfiniteTransition(label = "pulse")
    val pulseScale by pulseTransition.animateFloat(
        initialValue = 1f,
        targetValue = if (state.isPlaying) 1.07f else 1f,
        animationSpec = infiniteRepeatable(tween(900, easing = FastOutSlowInEasing), RepeatMode.Reverse),
        label = "pulseScale"
    )

    Column(
        modifier = Modifier
            .fillMaxSize()
            .background(
                Brush.verticalGradient(
                    colors = listOf(Color(0xFF1A1130), ObsidianBg, ObsidianBg)
                )
            )
            .padding(horizontal = 16.dp, vertical = 12.dp)
    ) {
        // Top bar
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically
        ) {
            IconButton(onClick = onBackToLibrary) {
                Icon(Icons.Rounded.KeyboardArrowDown, contentDescription = "Back", tint = TextPrimary)
            }
            Column(horizontalAlignment = Alignment.CenterHorizontally, modifier = Modifier.weight(1f)) {
                Text(
                    text = if (chapter != null) "CHAPTER ${chapter.number}" else "PLAYER",
                    style = MaterialTheme.typography.labelMedium,
                    color = AccentAmber
                )
                Text(
                    text = chapter?.title ?: "No chapter loaded",
                    style = MaterialTheme.typography.bodyMedium,
                    color = TextSecondary,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
            }
            IconButton(onClick = onOpenCast) {
                Icon(Icons.Rounded.Tune, contentDescription = "Cast & Audio", tint = AccentAmber)
            }
        }

        Spacer(Modifier.height(10.dp))

        // Glowing circular medallion artwork (Dribbble inspired)
        Box(
            modifier = Modifier
                .fillMaxWidth()
                .padding(vertical = 4.dp),
            contentAlignment = Alignment.Center
        ) {
            Box(
                modifier = Modifier
                    .size(152.dp)
                    .scale(pulseScale)
                    .clip(CircleShape)
                    .background(
                        Brush.radialGradient(
                            colors = listOf(AccentOrange.copy(alpha = if (state.isPlaying) 0.45f else 0.18f), Color.Transparent)
                        )
                    ),
                contentAlignment = Alignment.Center
            ) {
                Box(
                    modifier = Modifier
                        .size(116.dp)
                        .clip(CircleShape)
                        .background(
                            Brush.linearGradient(
                                colors = listOf(Color(0xFF2D1C44), Color(0xFF130E24))
                            )
                        )
                        .padding(10.dp),
                    contentAlignment = Alignment.Center
                ) {
                    Box(modifier = Modifier.fillMaxSize().clip(CircleShape), contentAlignment = Alignment.Center) {
                        AlbumCoverImage(
                            coverPath = state.selectedAlbum?.coverPath,
                            contentDescription = state.selectedAlbum?.title,
                            modifier = Modifier.fillMaxSize()
                        )
                        Box(
                            modifier = Modifier
                                .align(Alignment.BottomCenter)
                                .padding(bottom = 10.dp)
                        ) {
                            MoodPill(state.activeBgm)
                        }
                    }
                }
            }
        }

        // Animated mini waveform bars
        WaveformRow(isPlaying = state.isPlaying, modifier = Modifier.fillMaxWidth().padding(vertical = 6.dp))

        // Progress info
        val total = chapter?.lineCount ?: 0
        val cur = state.currentLineIndex
        if (total > 0) {
            Slider(
                value = cur.toFloat(),
                onValueChange = { onSeekLine(it.toInt()) },
                valueRange = 0f..(total - 1).coerceAtLeast(1).toFloat(),
                colors = SliderDefaults.colors(
                    thumbColor = AccentAmber,
                    activeTrackColor = AccentOrange,
                    inactiveTrackColor = CardBorder
                ),
                modifier = Modifier.fillMaxWidth()
            )
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween
            ) {
                Text("Line ${cur + 1} / $total • BUF +${state.preloadedAhead}", style = MaterialTheme.typography.labelMedium, color = if (state.preloadedAhead > 0) AccentAmber else TextMuted)
                Text(
                    text = if (state.bgmEnabled) "BGM: ${state.activeBgm.uppercase()}" else "BGM OFF",
                    style = MaterialTheme.typography.labelMedium,
                    color = TextMuted
                )
            }
        }

        Spacer(Modifier.height(8.dp))

        // Transport controls
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceEvenly,
            verticalAlignment = Alignment.CenterVertically
        ) {
            TextButton(onClick = onCycleSpeed) {
                Text("${String.format("%.2f", state.globalSpeed).trimEnd('0').trimEnd('.')}x", color = AccentAmber, fontWeight = FontWeight.Bold)
            }
            IconButton(onClick = onPrevChapter) {
                Icon(Icons.Rounded.SkipPrevious, contentDescription = "Prev Chapter", tint = TextSecondary, modifier = Modifier.size(28.dp))
            }
            IconButton(onClick = onPrevLine) {
                Icon(Icons.Rounded.Replay10, contentDescription = "Prev Line", tint = TextPrimary, modifier = Modifier.size(28.dp))
            }
            Box(
                modifier = Modifier
                    .size(64.dp)
                    .clip(CircleShape)
                    .background(Brush.linearGradient(listOf(AccentOrange, AccentAmber)))
                    .clickable { onTogglePlay() },
                contentAlignment = Alignment.Center
            ) {
                Icon(
                    imageVector = if (state.isPlaying) Icons.Rounded.Pause else Icons.Rounded.PlayArrow,
                    contentDescription = "Play/Pause",
                    tint = ObsidianBg,
                    modifier = Modifier.size(36.dp)
                )
            }
            IconButton(onClick = onNextLine) {
                Icon(Icons.Rounded.Forward10, contentDescription = "Next Line", tint = TextPrimary, modifier = Modifier.size(28.dp))
            }
            IconButton(onClick = onNextChapter) {
                Icon(Icons.Rounded.SkipNext, contentDescription = "Next Chapter", tint = TextSecondary, modifier = Modifier.size(28.dp))
            }
        }

        Spacer(Modifier.height(10.dp))

        Text(
            text = "SYNCED SCRIPT (TAP ANY LINE TO JUMP)",
            style = MaterialTheme.typography.labelMedium,
            color = TextMuted,
            modifier = Modifier.padding(bottom = 6.dp)
        )

        // Read-along synced script list (Purrweb Dribbble inspiration)
        if (chapter != null) {
            LazyColumn(
                state = listState,
                modifier = Modifier
                    .weight(1f)
                    .fillMaxWidth()
                    .clip(RoundedCornerShape(18.dp))
                    .background(DeepSurface),
                contentPadding = PaddingValues(10.dp),
                verticalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                items(chapter.lines, key = { it.index }) { line ->
                    val isCurrent = line.index == state.currentLineIndex
                    val roleColor = when (line.role) {
                        SpeakerRole.M -> MaleColor
                        SpeakerRole.F -> FemaleColor
                        SpeakerRole.N -> NarratorColor
                    }
                    Surface(
                        modifier = Modifier
                            .fillMaxWidth()
                            .clickable { onSeekLine(line.index) },
                        shape = RoundedCornerShape(14.dp),
                        color = if (isCurrent) CardElevated else Color.Transparent,
                        border = if (isCurrent) BorderStroke(1.dp, roleColor.copy(alpha = 0.65f)) else null
                    ) {
                        Row(
                            modifier = Modifier.padding(horizontal = 12.dp, vertical = 10.dp),
                            horizontalArrangement = Arrangement.spacedBy(10.dp),
                            verticalAlignment = Alignment.Top
                        ) {
                            Box(
                                modifier = Modifier
                                    .size(26.dp)
                                    .clip(RoundedCornerShape(8.dp))
                                    .background(roleColor.copy(alpha = 0.2f)),
                                contentAlignment = Alignment.Center
                            ) {
                                Text(
                                    text = line.role.code,
                                    color = roleColor,
                                    fontWeight = FontWeight.Bold,
                                    fontSize = 12.sp
                                )
                            }
                            Text(
                                text = line.text,
                                style = MaterialTheme.typography.bodyLarge.copy(
                                    fontSize = if (isCurrent) 15.sp else 13.5.sp,
                                    fontWeight = if (isCurrent) FontWeight.Medium else FontWeight.Normal,
                                    color = if (isCurrent) TextPrimary else TextSecondary
                                ),
                                modifier = Modifier.weight(1f)
                            )
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun WaveformRow(isPlaying: Boolean, modifier: Modifier = Modifier) {
    val inf = rememberInfiniteTransition(label = "wave")
    val phase by inf.animateFloat(
        initialValue = 0f,
        targetValue = 6.283f,
        animationSpec = infiniteRepeatable(tween(1400, easing = LinearEasing)),
        label = "phase"
    )
    Row(
        modifier = modifier.height(26.dp),
        horizontalArrangement = Arrangement.spacedBy(4.dp, Alignment.CenterHorizontally),
        verticalAlignment = Alignment.CenterVertically
    ) {
        val barCount = 24
        for (i in 0 until barCount) {
            val factor = if (isPlaying) {
                (0.25f + 0.75f * abs(kotlin.math.sin(phase + i * 0.45f))).coerceIn(0.2f, 1f)
            } else {
                0.22f + 0.14f * abs(kotlin.math.sin(i * 0.55f))
            }
            Box(
                modifier = Modifier
                    .width(4.dp)
                    .height((22f * factor).dp)
                    .clip(RoundedCornerShape(50))
                    .background(if (isPlaying && i % 2 == 0) AccentOrange else AccentAmber.copy(alpha = if (isPlaying) 0.85f else 0.35f))
            )
        }
    }
}
