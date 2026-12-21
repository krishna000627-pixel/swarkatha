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
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.krishna.swarkatha.data.Chapter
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
    onSelectChapter: (Chapter) -> Unit,
    onSeekLine: (Int) -> Unit,
    onOpenCast: () -> Unit,
    onCycleSpeed: () -> Unit,
    onCycleSleepTimer: () -> Unit,
    onPreloadNow: () -> Unit,
    onBackToLibrary: () -> Unit
) {
    val chapter = state.currentChapter
    val album = state.selectedAlbum
    var bottomTab by remember { mutableIntStateOf(0) } // 0 = Script, 1 = Up Next
    val scriptListState = rememberLazyListState()

    LaunchedEffect(chapter?.id, state.currentLineIndex, bottomTab) {
        if (bottomTab == 0 && chapter != null && state.currentLineIndex in chapter.lines.indices) {
            scriptListState.animateScrollToItem((state.currentLineIndex - 1).coerceAtLeast(0))
        }
    }

    val curChIdx = state.chapters.indexOfFirst { it.id == chapter?.id }
    val upNextChapters = if (curChIdx >= 0) state.chapters.drop(curChIdx + 1).take(15) else emptyList()

    Column(
        modifier = Modifier
            .fillMaxSize()
            .background(
                Brush.verticalGradient(
                    colors = listOf(PurpleGlowTop, PurpleGlowMid, ObsidianBg)
                )
            )
    ) {
        // Top Bar
        Row(
            modifier = Modifier.fillMaxWidth().padding(horizontal = 12.dp, vertical = 10.dp),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically
        ) {
            IconButton(onClick = onBackToLibrary) {
                Icon(Icons.Rounded.KeyboardArrowDown, contentDescription = "Back", tint = Color.White, modifier = Modifier.size(30.dp))
            }
            Column(horizontalAlignment = Alignment.CenterHorizontally, modifier = Modifier.weight(1f)) {
                Text(
                    text = album?.title ?: "SwarKatha",
                    style = MaterialTheme.typography.labelMedium,
                    color = AccentAmber,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
                Text(
                    text = if (chapter != null) "Ep ${chapter.number}" else "Player",
                    style = MaterialTheme.typography.bodyMedium,
                    color = TextSecondary
                )
            }
            IconButton(onClick = onOpenCast) {
                Icon(Icons.Rounded.Settings, contentDescription = "Settings", tint = Color.White)
            }
        }

        // Square rounded artwork (Pocket FM style) inside Dribbble purple glow
        Column(
            modifier = Modifier.fillMaxWidth().padding(horizontal = 24.dp),
            horizontalAlignment = Alignment.CenterHorizontally
        ) {
            Surface(
                modifier = Modifier.size(196.dp),
                shape = RoundedCornerShape(22.dp),
                shadowElevation = 24.dp,
                color = CardSurface
            ) {
                AlbumCoverImage(album?.coverPath, album?.title, Modifier.fillMaxSize())
            }

            Spacer(Modifier.height(14.dp))

            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.SpaceBetween
            ) {
                Column(modifier = Modifier.weight(1f).padding(end = 10.dp)) {
                    Text(
                        text = if (chapter != null) "Ep ${chapter.number}: ${chapter.title}" else "No Chapter",
                        style = MaterialTheme.typography.titleMedium.copy(fontSize = 16.sp),
                        color = Color.White,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                    Text(
                        text = if (state.preloadedChaptersCount > 0 || state.isPreloadingActive)
                            "Preloaded: ${state.preloadedChaptersCount}/10 ch (${state.preloadedAhead} lines)"
                        else "BGM: ${state.activeBgm.uppercase()}",
                        style = MaterialTheme.typography.bodyMedium.copy(fontSize = 12.sp),
                        color = AccentAmber
                    )
                }
                MoodPill(state.activeBgm)
            }

            Spacer(Modifier.height(10.dp))

            // Pocket FM Action Icon Row (Speed, Sleep Timer, Preload, Settings)
            Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceAround) {
                PlayerActionIcon(Icons.Rounded.Speed, "${String.format("%.2f", state.globalSpeed).trimEnd('0').trimEnd('.')}x", onCycleSpeed)
                PlayerActionIcon(Icons.Rounded.Bedtime, if (state.sleepTimerRemainingMin > 0) "${state.sleepTimerRemainingMin}m" else "Timer", onCycleSleepTimer)
                PlayerActionIcon(Icons.Rounded.DownloadForOffline, if (state.preloadedChaptersCount > 0) "${state.preloadedChaptersCount} ch" else "Preload", onPreloadNow)
                PlayerActionIcon(Icons.Rounded.Tune, "Audio", onOpenCast)
            }

            // Scrubber
            val total = chapter?.lineCount ?: 0
            val cur = state.currentLineIndex
            if (total > 0) {
                Slider(
                    value = cur.toFloat(),
                    onValueChange = { onSeekLine(it.toInt()) },
                    valueRange = 0f..(total - 1).coerceAtLeast(1).toFloat(),
                    colors = SliderDefaults.colors(
                        thumbColor = Color.White,
                        activeTrackColor = AccentAmber,
                        inactiveTrackColor = Color(0x33FFFFFF)
                    ),
                    modifier = Modifier.fillMaxWidth()
                )
                Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
                    Text("Line ${cur + 1}", fontSize = 11.sp, color = TextMuted)
                    Text("$total lines", fontSize = 11.sp, color = TextMuted)
                }
            }

            Spacer(Modifier.height(6.dp))

            // Pocket FM Transport Row with crisp white circular Play/Pause button
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceEvenly,
                verticalAlignment = Alignment.CenterVertically
            ) {
                IconButton(onClick = onPrevChapter) {
                    Icon(Icons.Rounded.SkipPrevious, contentDescription = "Prev Ep", tint = TextPrimary, modifier = Modifier.size(32.dp))
                }
                IconButton(onClick = onPrevLine) {
                    Icon(Icons.Rounded.Replay10, contentDescription = "Prev Line", tint = Color.White, modifier = Modifier.size(28.dp))
                }
                Box(
                    modifier = Modifier
                        .size(66.dp)
                        .clip(CircleShape)
                        .background(Color.White)
                        .clickable { onTogglePlay() },
                    contentAlignment = Alignment.Center
                ) {
                    Icon(
                        imageVector = if (state.isPlaying) Icons.Rounded.Pause else Icons.Rounded.PlayArrow,
                        contentDescription = "Play/Pause",
                        tint = ObsidianBg,
                        modifier = Modifier.size(38.dp)
                    )
                }
                IconButton(onClick = onNextLine) {
                    Icon(Icons.Rounded.Forward10, contentDescription = "Next Line", tint = Color.White, modifier = Modifier.size(28.dp))
                }
                IconButton(onClick = onNextChapter) {
                    Icon(Icons.Rounded.SkipNext, contentDescription = "Next Ep", tint = TextPrimary, modifier = Modifier.size(32.dp))
                }
            }
        }

        Spacer(Modifier.height(10.dp))

        // Docked Pocket FM Bottom Sheet (Script | Up Next)
        Surface(
            modifier = Modifier.weight(1f).fillMaxWidth(),
            shape = RoundedCornerShape(topStart = 26.dp, topEnd = 26.dp),
            color = Color(0xDD100A29),
            border = BorderStroke(1.dp, CardBorder.copy(alpha = 0.6f))
        ) {
            Column(modifier = Modifier.fillMaxSize()) {
                Row(
                    modifier = Modifier.fillMaxWidth().padding(horizontal = 20.dp, vertical = 12.dp),
                    horizontalArrangement = Arrangement.SpaceAround
                ) {
                    Column(horizontalAlignment = Alignment.CenterHorizontally, modifier = Modifier.clickable { bottomTab = 0 }) {
                        Text("Currently Playing Script", color = if (bottomTab == 0) Color.White else TextMuted, fontWeight = FontWeight.Bold, fontSize = 13.sp)
                        Spacer(Modifier.height(4.dp))
                        Box(modifier = Modifier.width(80.dp).height(2.5.dp).background(if (bottomTab == 0) AccentPink else Color.Transparent, RoundedCornerShape(2.dp)))
                    }
                    Column(horizontalAlignment = Alignment.CenterHorizontally, modifier = Modifier.clickable { bottomTab = 1 }) {
                        Text("Up Next (${upNextChapters.size})", color = if (bottomTab == 1) Color.White else TextMuted, fontWeight = FontWeight.Bold, fontSize = 13.sp)
                        Spacer(Modifier.height(4.dp))
                        Box(modifier = Modifier.width(68.dp).height(2.5.dp).background(if (bottomTab == 1) AccentPink else Color.Transparent, RoundedCornerShape(2.dp)))
                    }
                }

                if (bottomTab == 0 && chapter != null) {
                    LazyColumn(
                        state = scriptListState,
                        modifier = Modifier.fillMaxSize().padding(horizontal = 12.dp),
                        contentPadding = PaddingValues(bottom = 18.dp),
                        verticalArrangement = Arrangement.spacedBy(6.dp)
                    ) {
                        items(chapter.lines, key = { it.index }) { line ->
                            val isCurrent = line.index == state.currentLineIndex
                            val roleColor = when (line.role) {
                                SpeakerRole.M -> MaleColor
                                SpeakerRole.F -> FemaleColor
                                SpeakerRole.N -> NarratorColor
                            }
                            Surface(
                                modifier = Modifier.fillMaxWidth().clickable { onSeekLine(line.index) },
                                shape = RoundedCornerShape(12.dp),
                                color = if (isCurrent) CardElevated else Color.Transparent,
                                border = if (isCurrent) BorderStroke(1.dp, roleColor.copy(alpha = 0.6f)) else null
                            ) {
                                Row(modifier = Modifier.padding(horizontal = 10.dp, vertical = 8.dp), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                                    Box(
                                        modifier = Modifier.size(24.dp).clip(RoundedCornerShape(7.dp)).background(roleColor.copy(alpha = 0.2f)),
                                        contentAlignment = Alignment.Center
                                    ) {
                                        Text(line.role.code, color = roleColor, fontWeight = FontWeight.Bold, fontSize = 11.sp)
                                    }
                                    Text(
                                        text = line.text,
                                        color = if (isCurrent) Color.White else TextSecondary,
                                        fontSize = if (isCurrent) 14.5.sp else 13.sp,
                                        fontWeight = if (isCurrent) FontWeight.Medium else FontWeight.Normal,
                                        modifier = Modifier.weight(1f)
                                    )
                                }
                            }
                        }
                    }
                } else {
                    LazyColumn(
                        modifier = Modifier.fillMaxSize().padding(horizontal = 12.dp),
                        contentPadding = PaddingValues(bottom = 18.dp),
                        verticalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        items(upNextChapters, key = { it.id }) { ch ->
                            Surface(
                                modifier = Modifier.fillMaxWidth().clickable { onSelectChapter(ch) },
                                shape = RoundedCornerShape(14.dp),
                                color = CardSurface
                            ) {
                                Row(modifier = Modifier.padding(12.dp), verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                                    Text("${ch.number}", color = AccentAmber, fontWeight = FontWeight.Bold)
                                    Column(modifier = Modifier.weight(1f)) {
                                        Text("Ep ${ch.number}: ${ch.title}", color = Color.White, maxLines = 1, overflow = TextOverflow.Ellipsis, fontSize = 13.5.sp)
                                        Text("${ch.lineCount} lines • ${ch.dominantBgm.uppercase()}", color = TextMuted, fontSize = 11.sp)
                                    }
                                    Icon(Icons.Rounded.PlayArrow, contentDescription = null, tint = AccentAmber)
                                }
                            }
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun PlayerActionIcon(
    icon: androidx.compose.ui.graphics.vector.ImageVector,
    label: String,
    onClick: () -> Unit
) {
    Column(
        horizontalAlignment = Alignment.CenterHorizontally,
        modifier = Modifier.clickable { onClick() }.padding(horizontal = 8.dp, vertical = 4.dp)
    ) {
        Icon(icon, contentDescription = label, tint = TextSecondary, modifier = Modifier.size(20.dp))
        Spacer(Modifier.height(2.dp))
        Text(label, fontSize = 10.sp, color = TextSecondary)
    }
}
