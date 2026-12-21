package com.krishna.swarkatha.ui.screens

import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.togetherWith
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
import androidx.compose.ui.draw.blur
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

@OptIn(ExperimentalMaterial3Api::class)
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
    var showLyricsMode by remember { mutableStateOf(false) }
    var showQueueSheet by remember { mutableStateOf(false) }
    val scriptListState = rememberLazyListState()

    LaunchedEffect(chapter?.id, state.currentLineIndex, showLyricsMode) {
        if (showLyricsMode && chapter != null && state.currentLineIndex in chapter.lines.indices) {
            scriptListState.animateScrollToItem((state.currentLineIndex - 2).coerceAtLeast(0))
        }
    }

    val curChIdx = state.chapters.indexOfFirst { it.id == chapter?.id }
    val upNextChapters = if (curChIdx >= 0) state.chapters.drop(curChIdx + 1).take(20) else emptyList()

    Box(
        modifier = Modifier
            .fillMaxSize()
            .background(ObsidianBg)
    ) {
        // Full-bleed blurred album artwork backdrop (SimpMusic / Apple Music feel)
        if (album?.coverPath != null) {
            AlbumCoverImage(
                coverPath = album.coverPath,
                contentDescription = null,
                modifier = Modifier
                    .fillMaxSize()
                    .blur(95.dp)
            )
            Box(
                modifier = Modifier
                    .fillMaxSize()
                    .background(
                        Brush.verticalGradient(
                            colors = listOf(
                                Color(0x88000000),
                                Color(0xAA000000),
                                Color(0xE6000000),
                                Color(0xF8000000)
                            )
                        )
                    )
            )
        } else {
            Box(
                modifier = Modifier
                    .fillMaxSize()
                    .background(
                        Brush.verticalGradient(
                            colors = listOf(PurpleGlowTop, PurpleGlowMid, ObsidianBg)
                        )
                    )
            )
        }

        Column(
            modifier = Modifier
                .fillMaxSize()
                .padding(horizontal = 24.dp),
            horizontalAlignment = Alignment.CenterHorizontally
        ) {
            // Minimal top chrome
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(top = 8.dp, bottom = 6.dp),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                IconButton(onClick = onBackToLibrary) {
                    Icon(
                        Icons.Rounded.KeyboardArrowDown,
                        contentDescription = "Minimize",
                        tint = Color.White,
                        modifier = Modifier.size(30.dp)
                    )
                }
                Column(
                    horizontalAlignment = Alignment.CenterHorizontally,
                    modifier = Modifier.weight(1f)
                ) {
                    Text(
                        text = (album?.title ?: "SwarKatha").uppercase(),
                        color = Color(0xBBFFFFFF),
                        fontSize = 10.5.sp,
                        fontWeight = FontWeight.Bold,
                        letterSpacing = 1.2.sp,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                    Text(
                        text = if (chapter != null) "Episode ${chapter.number}" else "Now Playing",
                        color = Color.White,
                        fontSize = 12.5.sp,
                        fontWeight = FontWeight.Medium
                    )
                }
                IconButton(onClick = onOpenCast) {
                    Icon(Icons.Rounded.Tune, contentDescription = "Settings", tint = Color.White, modifier = Modifier.size(22.dp))
                }
            }

            // Main center stage: crisp large artwork OR SimpMusic synced lyrics/script view
            AnimatedContent(
                targetState = showLyricsMode,
                transitionSpec = { fadeIn() togetherWith fadeOut() },
                modifier = Modifier
                    .weight(1f)
                    .fillMaxWidth(),
                label = "player_stage"
            ) { lyricsOn ->
                if (!lyricsOn) {
                    Box(
                        modifier = Modifier.fillMaxSize(),
                        contentAlignment = Alignment.Center
                    ) {
                        Column(
                            horizontalAlignment = Alignment.CenterHorizontally,
                            verticalArrangement = Arrangement.spacedBy(18.dp)
                        ) {
                            Surface(
                                modifier = Modifier
                                    .fillMaxWidth(0.92f)
                                    .aspectRatio(1f),
                                shape = RoundedCornerShape(22.dp),
                                shadowElevation = 28.dp,
                                color = CardSurface
                            ) {
                                AlbumCoverImage(
                                    coverPath = album?.coverPath,
                                    contentDescription = album?.title,
                                    modifier = Modifier.fillMaxSize()
                                )
                            }

                            // Subtle live active-line preview under art
                            val previewText = state.currentLine?.text
                            if (!previewText.isNullOrBlank()) {
                                Text(
                                    text = previewText,
                                    color = Color(0xCCFFFFFF),
                                    fontSize = 13.5.sp,
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis,
                                    modifier = Modifier
                                        .clickable { showLyricsMode = true }
                                        .padding(horizontal = 8.dp)
                                )
                            }
                        }
                    }
                } else if (chapter != null) {
                    // SimpMusic Synced Script / Lyrics View
                    LazyColumn(
                        state = scriptListState,
                        modifier = Modifier.fillMaxSize(),
                        contentPadding = PaddingValues(vertical = 28.dp),
                        verticalArrangement = Arrangement.spacedBy(18.dp)
                    ) {
                        items(chapter.lines, key = { it.index }) { line ->
                            val isCurrent = line.index == state.currentLineIndex
                            val roleColor = when (line.role) {
                                SpeakerRole.M -> MaleColor
                                SpeakerRole.F -> FemaleColor
                                SpeakerRole.N -> NarratorColor
                            }
                            Column(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .clickable { onSeekLine(line.index) }
                                    .padding(horizontal = 4.dp),
                                verticalArrangement = Arrangement.spacedBy(4.dp)
                            ) {
                                if (isCurrent) {
                                    Text(
                                        text = when (line.role) {
                                            SpeakerRole.M -> "MALE"
                                            SpeakerRole.F -> "FEMALE"
                                            SpeakerRole.N -> "NARRATOR"
                                        },
                                        color = roleColor,
                                        fontSize = 10.sp,
                                        fontWeight = FontWeight.Bold,
                                        letterSpacing = 1.sp
                                    )
                                }
                                Text(
                                    text = line.text,
                                    color = if (isCurrent) Color.White else Color(0x55FFFFFF),
                                    fontSize = if (isCurrent) 21.sp else 17.sp,
                                    lineHeight = if (isCurrent) 29.sp else 24.sp,
                                    fontWeight = if (isCurrent) FontWeight.Bold else FontWeight.SemiBold
                                )
                            }
                        }
                    }
                }
            }

            // Title + Mood + Preload status
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(top = 8.dp, bottom = 4.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.SpaceBetween
            ) {
                Column(modifier = Modifier.weight(1f).padding(end = 12.dp)) {
                    Text(
                        text = chapter?.title ?: "No Episode",
                        color = Color.White,
                        fontSize = 20.sp,
                        fontWeight = FontWeight.ExtraBold,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                    Text(
                        text = if (state.isPreloadingActive || state.preloadedChaptersCount > 0)
                            "${album?.title ?: "SwarKatha"} • ${state.preloadedChaptersCount}/10 ch ready"
                        else "${album?.title ?: "SwarKatha"} • BGM ${state.activeBgm.uppercase()}",
                        color = Color(0xAAFFFFFF),
                        fontSize = 13.sp,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                }
                MoodPill(state.activeBgm)
            }

            // Sleek hairline scrubber
            val total = chapter?.lineCount ?: 0
            val cur = state.currentLineIndex
            if (total > 0) {
                Slider(
                    value = cur.toFloat(),
                    onValueChange = { onSeekLine(it.toInt()) },
                    valueRange = 0f..(total - 1).coerceAtLeast(1).toFloat(),
                    colors = SliderDefaults.colors(
                        thumbColor = Color.White,
                        activeTrackColor = Color.White,
                        inactiveTrackColor = Color(0x33FFFFFF)
                    ),
                    modifier = Modifier.fillMaxWidth()
                )
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .offset(y = (-6).dp),
                    horizontalArrangement = Arrangement.SpaceBetween
                ) {
                    Text("Line ${cur + 1}", fontSize = 11.sp, color = Color(0x99FFFFFF))
                    Text("$total lines", fontSize = 11.sp, color = Color(0x99FFFFFF))
                }
            }

            Spacer(Modifier.height(4.dp))

            // Primary Transport Controls
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                IconButton(onClick = onPrevChapter) {
                    Icon(Icons.Rounded.SkipPrevious, contentDescription = "Prev Ep", tint = Color.White, modifier = Modifier.size(34.dp))
                }
                IconButton(onClick = onPrevLine) {
                    Icon(Icons.Rounded.Replay10, contentDescription = "Prev Line", tint = Color(0xDDFFFFFF), modifier = Modifier.size(28.dp))
                }
                Surface(
                    modifier = Modifier
                        .size(72.dp)
                        .clickable { onTogglePlay() },
                    shape = CircleShape,
                    color = Color.White,
                    shadowElevation = 10.dp
                ) {
                    Box(contentAlignment = Alignment.Center) {
                        Icon(
                            imageVector = if (state.isPlaying) Icons.Rounded.Pause else Icons.Rounded.PlayArrow,
                            contentDescription = "Play/Pause",
                            tint = Color.Black,
                            modifier = Modifier.size(40.dp)
                        )
                    }
                }
                IconButton(onClick = onNextLine) {
                    Icon(Icons.Rounded.Forward10, contentDescription = "Next Line", tint = Color(0xDDFFFFFF), modifier = Modifier.size(28.dp))
                }
                IconButton(onClick = onNextChapter) {
                    Icon(Icons.Rounded.SkipNext, contentDescription = "Next Ep", tint = Color.White, modifier = Modifier.size(34.dp))
                }
            }

            Spacer(Modifier.height(14.dp))

            // Bottom SimpMusic Glass Utility Bar (Lyrics | Speed | Timer | Preload | Queue)
            Surface(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(bottom = 18.dp),
                shape = RoundedCornerShape(50),
                color = Color(0x22FFFFFF),
                border = BorderStroke(0.75.dp, Color(0x28FFFFFF))
            ) {
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(horizontal = 8.dp, vertical = 6.dp),
                    horizontalArrangement = Arrangement.SpaceAround,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    GlassActionIcon(
                        icon = Icons.Rounded.Lyrics,
                        label = "Script",
                        active = showLyricsMode,
                        onClick = { showLyricsMode = !showLyricsMode }
                    )
                    GlassActionIcon(
                        icon = Icons.Rounded.Speed,
                        label = "${String.format("%.2f", state.globalSpeed).trimEnd('0').trimEnd('.')}x",
                        active = state.globalSpeed != 1.0f,
                        onClick = onCycleSpeed
                    )
                    GlassActionIcon(
                        icon = Icons.Rounded.Bedtime,
                        label = if (state.sleepTimerRemainingMin > 0) "${state.sleepTimerRemainingMin}m" else "Timer",
                        active = state.sleepTimerRemainingMin > 0,
                        onClick = onCycleSleepTimer
                    )
                    GlassActionIcon(
                        icon = Icons.Rounded.DownloadForOffline,
                        label = if (state.preloadedChaptersCount > 0) "${state.preloadedChaptersCount} ch" else "Preload",
                        active = state.isPreloadingActive || state.preloadedChaptersCount > 0,
                        onClick = onPreloadNow
                    )
                    GlassActionIcon(
                        icon = Icons.Rounded.QueueMusic,
                        label = "Queue",
                        active = false,
                        onClick = { showQueueSheet = true }
                    )
                }
            }
        }
    }

    if (showQueueSheet) {
        ModalBottomSheet(
            onDismissRequest = { showQueueSheet = false },
            containerColor = DeepSurface,
            dragHandle = { BottomSheetDefaults.DragHandle(color = Color(0x44FFFFFF)) }
        ) {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 20.dp)
                    .padding(bottom = 28.dp)
            ) {
                Text(
                    "Up Next (${upNextChapters.size})",
                    color = Color.White,
                    fontSize = 18.sp,
                    fontWeight = FontWeight.Bold,
                    modifier = Modifier.padding(bottom = 12.dp)
                )
                if (upNextChapters.isEmpty()) {
                    Text("You're on the latest episode.", color = TextMuted, modifier = Modifier.padding(vertical = 20.dp))
                } else {
                    LazyColumn(
                        modifier = Modifier.heightIn(max = 380.dp),
                        verticalArrangement = Arrangement.spacedBy(2.dp)
                    ) {
                        items(upNextChapters, key = { it.id }) { ch ->
                            Row(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .clip(RoundedCornerShape(12.dp))
                                    .clickable {
                                        onSelectChapter(ch)
                                        showQueueSheet = false
                                    }
                                    .padding(vertical = 10.dp, horizontal = 4.dp),
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(12.dp)
                            ) {
                                Text("${ch.number}", color = AccentAmber, fontWeight = FontWeight.Bold, modifier = Modifier.width(34.dp))
                                Column(modifier = Modifier.weight(1f)) {
                                    Text(ch.title, color = Color.White, maxLines = 1, overflow = TextOverflow.Ellipsis, fontSize = 14.sp, fontWeight = FontWeight.Medium)
                                    Text("${ch.lineCount} lines • ${ch.dominantBgm.uppercase()}", color = TextMuted, fontSize = 11.5.sp)
                                }
                                Icon(Icons.Rounded.PlayArrow, contentDescription = null, tint = Color(0xAAFFFFFF), modifier = Modifier.size(20.dp))
                            }
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun GlassActionIcon(
    icon: androidx.compose.ui.graphics.vector.ImageVector,
    label: String,
    active: Boolean,
    onClick: () -> Unit
) {
    Column(
        horizontalAlignment = Alignment.CenterHorizontally,
        modifier = Modifier
            .clip(RoundedCornerShape(14.dp))
            .clickable { onClick() }
            .padding(horizontal = 10.dp, vertical = 4.dp)
    ) {
        Icon(
            icon,
            contentDescription = label,
            tint = if (active) AccentAmber else Color(0xCCFFFFFF),
            modifier = Modifier.size(19.dp)
        )
        Spacer(Modifier.height(2.dp))
        Text(
            label,
            fontSize = 10.sp,
            color = if (active) AccentAmber else Color(0xAAFFFFFF),
            fontWeight = if (active) FontWeight.Bold else FontWeight.Normal
        )
    }
}
