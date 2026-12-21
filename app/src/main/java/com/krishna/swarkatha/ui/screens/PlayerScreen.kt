package com.krishna.swarkatha.ui.screens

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
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.krishna.swarkatha.data.PlayerUiState
import com.krishna.swarkatha.data.SpeakerRole
import com.krishna.swarkatha.ui.components.AlbumCoverImage
import com.krishna.swarkatha.ui.theme.*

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
    onCycleSleepTimer: () -> Unit,
    onBackToLibrary: () -> Unit
) {
    val chapter = state.currentChapter
    val album = state.selectedAlbum
    var showScript by remember { mutableStateOf(false) }
    val listState = rememberLazyListState()

    LaunchedEffect(chapter?.id, state.currentLineIndex, showScript) {
        if (showScript && chapter != null && state.currentLineIndex in chapter.lines.indices) {
            listState.animateScrollToItem((state.currentLineIndex - 1).coerceAtLeast(0))
        }
    }

    Column(
        modifier = Modifier
            .fillMaxSize()
            .background(
                Brush.verticalGradient(
                    colors = listOf(Color(0xFF1F1538), ObsidianBg, ObsidianBg)
                )
            )
            .padding(horizontal = 22.dp, vertical = 14.dp)
    ) {
        // Classic Music App Top Bar
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically
        ) {
            IconButton(onClick = onBackToLibrary) {
                Icon(Icons.Rounded.KeyboardArrowDown, contentDescription = "Back", tint = TextPrimary, modifier = Modifier.size(30.dp))
            }
            Column(horizontalAlignment = Alignment.CenterHorizontally, modifier = Modifier.weight(1f)) {
                Text(
                    text = "PLAYING FROM ALBUM",
                    style = MaterialTheme.typography.labelMedium.copy(fontSize = 10.sp, letterSpacing = 1.2.sp),
                    color = TextMuted
                )
                Text(
                    text = album?.title ?: "SwarKatha",
                    style = MaterialTheme.typography.bodyMedium,
                    color = TextPrimary,
                    fontWeight = FontWeight.SemiBold,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
            }
            IconButton(onClick = onOpenCast) {
                Icon(Icons.Rounded.Tune, contentDescription = "Settings & BGM", tint = AccentAmber)
            }
        }

        Spacer(Modifier.height(14.dp))

        // Main Area: Normal Big-Artwork Music Player OR Full Synced Script (Lyrics) View
        Box(
            modifier = Modifier
                .weight(1f)
                .fillMaxWidth(),
            contentAlignment = Alignment.Center
        ) {
            if (!showScript) {
                Column(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalAlignment = Alignment.CenterHorizontally,
                    verticalArrangement = Arrangement.Center
                ) {
                    // Big square rounded album artwork (Spotify / YouTube Music style)
                    Surface(
                        modifier = Modifier
                            .fillMaxWidth(0.92f)
                            .aspectRatio(1f),
                        shape = RoundedCornerShape(24.dp),
                        shadowElevation = 24.dp,
                        color = CardSurface
                    ) {
                        AlbumCoverImage(
                            coverPath = album?.coverPath,
                            contentDescription = album?.title,
                            modifier = Modifier.fillMaxSize()
                        )
                    }

                    Spacer(Modifier.height(22.dp))

                    // Title + Mood + Script toggle row
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.SpaceBetween
                    ) {
                        Column(modifier = Modifier.weight(1f).padding(end = 12.dp)) {
                            Text(
                                text = if (chapter != null) "Chapter ${chapter.number}" else "No Chapter",
                                style = MaterialTheme.typography.headlineMedium,
                                color = TextPrimary,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis
                            )
                            Spacer(Modifier.height(2.dp))
                            Text(
                                text = state.currentLine?.let { "${it.role.label}: ${it.text}" } ?: chapter?.title.orEmpty(),
                                style = MaterialTheme.typography.bodyMedium,
                                color = TextSecondary,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis
                            )
                        }
                        MoodPill(state.activeBgm)
                    }
                }
            } else {
                // Full-screen Synced Script (Lyrics-style view)
                if (chapter != null) {
                    LazyColumn(
                        state = listState,
                        modifier = Modifier
                            .fillMaxSize()
                            .clip(RoundedCornerShape(22.dp))
                            .background(DeepSurface),
                        contentPadding = PaddingValues(12.dp),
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
                                        Text(line.role.code, color = roleColor, fontWeight = FontWeight.Bold, fontSize = 12.sp)
                                    }
                                    Text(
                                        text = line.text,
                                        style = MaterialTheme.typography.bodyLarge.copy(
                                            fontSize = if (isCurrent) 15.5.sp else 14.sp,
                                            fontWeight = if (isCurrent) FontWeight.SemiBold else FontWeight.Normal,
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

        Spacer(Modifier.height(14.dp))

        // Scrubber slider
        val total = chapter?.lineCount ?: 0
        val cur = state.currentLineIndex
        if (total > 0) {
            Slider(
                value = cur.toFloat(),
                onValueChange = { onSeekLine(it.toInt()) },
                valueRange = 0f..(total - 1).coerceAtLeast(1).toFloat(),
                colors = SliderDefaults.colors(
                    thumbColor = TextPrimary,
                    activeTrackColor = AccentOrange,
                    inactiveTrackColor = Color(0x33FFFFFF)
                ),
                modifier = Modifier.fillMaxWidth()
            )
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween
            ) {
                Text("Line ${cur + 1} / $total", style = MaterialTheme.typography.labelMedium, color = TextMuted)
                Text(
                    text = if (state.preloadedAhead > 0) "BUF +${state.preloadedAhead}" else (if (state.bgmEnabled) "BGM: ${state.activeBgm.uppercase()}" else "BGM OFF"),
                    style = MaterialTheme.typography.labelMedium,
                    color = if (state.preloadedAhead > 0) AccentAmber else TextMuted
                )
            }
        }

        Spacer(Modifier.height(10.dp))

        // Classic Music App Transport Row
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically
        ) {
            IconButton(onClick = onPrevChapter) {
                Icon(Icons.Rounded.SkipPrevious, contentDescription = "Prev Chapter", tint = TextPrimary, modifier = Modifier.size(34.dp))
            }
            IconButton(onClick = onPrevLine) {
                Icon(Icons.Rounded.Replay10, contentDescription = "Prev Line", tint = TextSecondary, modifier = Modifier.size(28.dp))
            }
            Box(
                modifier = Modifier
                    .size(72.dp)
                    .clip(CircleShape)
                    .background(Brush.linearGradient(listOf(AccentOrange, AccentAmber)))
                    .clickable { onTogglePlay() },
                contentAlignment = Alignment.Center
            ) {
                Icon(
                    imageVector = if (state.isPlaying) Icons.Rounded.Pause else Icons.Rounded.PlayArrow,
                    contentDescription = "Play/Pause",
                    tint = ObsidianBg,
                    modifier = Modifier.size(40.dp)
                )
            }
            IconButton(onClick = onNextLine) {
                Icon(Icons.Rounded.Forward10, contentDescription = "Next Line", tint = TextSecondary, modifier = Modifier.size(28.dp))
            }
            IconButton(onClick = onNextChapter) {
                Icon(Icons.Rounded.SkipNext, contentDescription = "Next Chapter", tint = TextPrimary, modifier = Modifier.size(34.dp))
            }
        }

        Spacer(Modifier.height(14.dp))

        // Bottom utility strip (Speed • Sleep Timer • Script Toggle)
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceAround,
            verticalAlignment = Alignment.CenterVertically
        ) {
            TextButton(onClick = onCycleSpeed) {
                Icon(Icons.Rounded.Speed, contentDescription = null, tint = AccentAmber, modifier = Modifier.size(18.dp))
                Spacer(Modifier.width(4.dp))
                Text("${String.format("%.2f", state.globalSpeed).trimEnd('0').trimEnd('.')}x", color = TextPrimary, fontSize = 12.sp)
            }
            TextButton(onClick = onCycleSleepTimer) {
                Icon(Icons.Rounded.Bedtime, contentDescription = null, tint = if (state.sleepTimerRemainingMin > 0) AccentOrange else TextSecondary, modifier = Modifier.size(18.dp))
                Spacer(Modifier.width(4.dp))
                Text(
                    if (state.sleepTimerRemainingMin > 0) "${state.sleepTimerRemainingMin}m" else "Timer",
                    color = if (state.sleepTimerRemainingMin > 0) AccentAmber else TextSecondary,
                    fontSize = 12.sp
                )
            }
            TextButton(onClick = { showScript = !showScript }) {
                Icon(Icons.Rounded.Subtitles, contentDescription = null, tint = if (showScript) AccentOrange else TextSecondary, modifier = Modifier.size(18.dp))
                Spacer(Modifier.width(4.dp))
                Text(if (showScript) "Artwork" else "Script", color = if (showScript) AccentAmber else TextSecondary, fontSize = 12.sp)
            }
        }
    }
}
