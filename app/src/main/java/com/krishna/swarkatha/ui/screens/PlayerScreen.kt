package com.krishna.swarkatha.ui.screens

import androidx.activity.compose.BackHandler
import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.AnimatedVisibility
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
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.MenuBook
import androidx.compose.material.icons.automirrored.rounded.QueueMusic
import androidx.compose.material.icons.rounded.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.blur
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.LocalClipboardManager
import androidx.compose.ui.text.AnnotatedString
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.krishna.swarkatha.data.Chapter
import com.krishna.swarkatha.data.PlayerUiState
import com.krishna.swarkatha.data.SpeakerRole
import com.krishna.swarkatha.ui.components.AlbumCoverImage
import com.krishna.swarkatha.ui.components.PlayingBars
import com.krishna.swarkatha.ui.components.formatDurationEstimate
import com.krishna.swarkatha.ui.components.formatSpeedLabel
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
    onToggleBookmark: (Int) -> Unit,
    onOpenBookmarks: () -> Unit,
    onOpenGlossary: () -> Unit,
    onOpenCast: () -> Unit,
    onCycleSpeed: () -> Unit,
    onCycleSleepTimer: () -> Unit,
    onAdjustScriptFont: (Float) -> Unit,
    onPreloadNow: () -> Unit,
    onBackToLibrary: () -> Unit,
    onToast: (String) -> Unit
) {
    BackHandler { onBackToLibrary() }

    val clipboard = LocalClipboardManager.current
    val chapter = state.currentChapter
    val album = state.selectedAlbum
    var showLyricsMode by remember { mutableStateOf(false) }
    var showQueueSheet by remember { mutableStateOf(false) }
    var showJumpDialog by remember { mutableStateOf(false) }
    var scriptSearch by remember { mutableStateOf("") }
    var scriptSearchVisible by remember { mutableStateOf(false) }
    val scriptListState = rememberLazyListState()

    val bookmarkedLineSet = remember(state.bookmarks, chapter?.id) {
        if (chapter == null) emptySet()
        else state.bookmarks.filter { it.chapterId == chapter.id }.map { it.lineIndex }.toSet()
    }

    val remainingChars = remember(chapter?.id, state.currentLineIndex) {
        if (chapter == null) 0
        else chapter.lines.drop(state.currentLineIndex).sumOf { it.text.length }
    }
    val timeLeftLabel = formatDurationEstimate(remainingChars, state.globalSpeed)

    val visibleScriptLines = remember(chapter?.id, scriptSearch) {
        val lines = chapter?.lines.orEmpty()
        val q = scriptSearch.trim()
        if (q.isEmpty()) lines else lines.filter { it.text.contains(q, ignoreCase = true) }
    }

    LaunchedEffect(chapter?.id, state.currentLineIndex, showLyricsMode, scriptSearch) {
        if (showLyricsMode && scriptSearch.isBlank() && chapter != null && state.currentLineIndex in chapter.lines.indices) {
            scriptListState.animateScrollToItem((state.currentLineIndex - 2).coerceAtLeast(0))
        }
    }

    val curChIdx = state.chapters.indexOfFirst { it.id == chapter?.id }
    val upNextChapters = if (curChIdx >= 0) state.chapters.drop(curChIdx + 1).take(25) else emptyList()

    Box(
        modifier = Modifier
            .fillMaxSize()
            .background(ObsidianBg)
    ) {
        // Full-bleed blurred album artwork backdrop
        if (album?.coverPath != null) {
            AlbumCoverImage(
                coverPath = album.coverPath,
                contentDescription = null,
                modifier = Modifier
                    .fillMaxSize()
                    .blur(95.dp),
                maxDimPx = 160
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
                .padding(horizontal = 22.dp),
            horizontalAlignment = Alignment.CenterHorizontally
        ) {
            // Top bar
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
                        fontSize = 10.sp,
                        fontWeight = FontWeight.Bold,
                        letterSpacing = 1.2.sp,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                    Text(
                        text = if (chapter != null) "Episode ${chapter.number} • $timeLeftLabel left" else "Now Playing",
                        color = Color.White,
                        fontSize = 12.sp,
                        fontWeight = FontWeight.Medium
                    )
                }
                IconButton(onClick = { onToggleBookmark(state.currentLineIndex) }) {
                    Icon(
                        if (state.isCurrentLineBookmarked) Icons.Rounded.Bookmark else Icons.Rounded.BookmarkBorder,
                        contentDescription = "Bookmark Line",
                        tint = if (state.isCurrentLineBookmarked) AccentAmber else Color.White,
                        modifier = Modifier.size(22.dp)
                    )
                }
                IconButton(onClick = onOpenGlossary) {
                    Icon(
                        Icons.AutoMirrored.Rounded.MenuBook,
                        contentDescription = "Glossary",
                        tint = Color.White,
                        modifier = Modifier.size(21.dp)
                    )
                }
                IconButton(onClick = onOpenCast) {
                    Icon(
                        Icons.Rounded.Tune,
                        contentDescription = "Settings",
                        tint = Color.White,
                        modifier = Modifier.size(21.dp)
                    )
                }
            }

            // Active SFX cue pill flash
            AnimatedVisibility(visible = state.activeSfxCues.isNotEmpty()) {
                Surface(
                    shape = RoundedCornerShape(50),
                    color = AccentOrange.copy(alpha = 0.25f),
                    border = BorderStroke(0.75.dp, AccentAmber.copy(alpha = 0.6f)),
                    modifier = Modifier.padding(bottom = 6.dp)
                ) {
                    Row(
                        modifier = Modifier.padding(horizontal = 12.dp, vertical = 4.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(6.dp)
                    ) {
                        Icon(Icons.Rounded.GraphicEq, contentDescription = null, tint = AccentAmber, modifier = Modifier.size(14.dp))
                        Text(
                            text = "SFX: ${state.activeSfxCues.joinToString(", ")}",
                            color = AccentAmber,
                            fontSize = 11.sp,
                            fontWeight = FontWeight.Bold
                        )
                    }
                }
            }

            // Main center stage: large artwork OR interactive synced Script view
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
                            verticalArrangement = Arrangement.spacedBy(16.dp)
                        ) {
                            Surface(
                                modifier = Modifier
                                    .fillMaxWidth(0.88f)
                                    .aspectRatio(1f),
                                shape = RoundedCornerShape(24.dp),
                                shadowElevation = 28.dp,
                                color = CardSurface
                            ) {
                                AlbumCoverImage(
                                    coverPath = album?.coverPath,
                                    contentDescription = album?.title,
                                    modifier = Modifier.fillMaxSize()
                                )
                            }

                            // Active speaker + live line preview
                            val line = state.currentLine
                            if (line != null) {
                                val roleColor = when (line.role) {
                                    SpeakerRole.M -> MaleColor
                                    SpeakerRole.F -> FemaleColor
                                    SpeakerRole.N -> NarratorColor
                                }
                                Column(
                                    horizontalAlignment = Alignment.CenterHorizontally,
                                    verticalArrangement = Arrangement.spacedBy(4.dp),
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .clickable { showLyricsMode = true }
                                        .padding(horizontal = 8.dp)
                                ) {
                                    Row(
                                        verticalAlignment = Alignment.CenterVertically,
                                        horizontalArrangement = Arrangement.spacedBy(6.dp)
                                    ) {
                                        if (state.isPlaying) {
                                            PlayingBars(color = roleColor, maxHeight = 12.dp, barWidth = 2.5.dp, isPlaying = true)
                                        }
                                        Text(
                                            text = line.role.label.uppercase(),
                                            color = roleColor,
                                            fontSize = 10.sp,
                                            fontWeight = FontWeight.Bold,
                                            letterSpacing = 1.sp
                                        )
                                    }
                                    Text(
                                        text = line.text,
                                        color = Color(0xDDFFFFFF),
                                        fontSize = 14.sp,
                                        lineHeight = 20.sp,
                                        maxLines = 2,
                                        overflow = TextOverflow.Ellipsis
                                    )
                                }
                            }
                        }
                    }
                } else if (chapter != null) {
                    Column(modifier = Modifier.fillMaxSize()) {
                        // Script Toolbar (Search | Font size | Copy)
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(bottom = 6.dp),
                            horizontalArrangement = Arrangement.spacedBy(6.dp),
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Surface(
                                shape = RoundedCornerShape(50),
                                color = Color(0x22FFFFFF),
                                border = BorderStroke(0.5.dp, GlassStroke),
                                modifier = Modifier.clickable {
                                    scriptSearchVisible = !scriptSearchVisible
                                    if (!scriptSearchVisible) scriptSearch = ""
                                }
                            ) {
                                Row(
                                    modifier = Modifier.padding(horizontal = 10.dp, vertical = 5.dp),
                                    verticalAlignment = Alignment.CenterVertically,
                                    horizontalArrangement = Arrangement.spacedBy(4.dp)
                                ) {
                                    Icon(Icons.Rounded.Search, contentDescription = null, tint = AccentAmber, modifier = Modifier.size(15.dp))
                                    Text("Find", color = TextPrimary, fontSize = 11.sp)
                                }
                            }
                            Spacer(Modifier.weight(1f))
                            Surface(
                                shape = RoundedCornerShape(50),
                                color = Color(0x22FFFFFF),
                                border = BorderStroke(0.5.dp, GlassStroke)
                            ) {
                                Row(verticalAlignment = Alignment.CenterVertically) {
                                    Text(
                                        "A−",
                                        color = TextPrimary,
                                        fontSize = 11.5.sp,
                                        fontWeight = FontWeight.Bold,
                                        modifier = Modifier.clickable { onAdjustScriptFont(-1.5f) }.padding(horizontal = 10.dp, vertical = 5.dp)
                                    )
                                    Text(
                                        "A+",
                                        color = AccentAmber,
                                        fontSize = 12.sp,
                                        fontWeight = FontWeight.Bold,
                                        modifier = Modifier.clickable { onAdjustScriptFont(1.5f) }.padding(horizontal = 10.dp, vertical = 5.dp)
                                    )
                                }
                            }
                            Surface(
                                shape = RoundedCornerShape(50),
                                color = Color(0x22FFFFFF),
                                border = BorderStroke(0.5.dp, GlassStroke),
                                modifier = Modifier.clickable {
                                    state.currentLine?.text?.let {
                                        clipboard.setText(AnnotatedString(it))
                                        onToast("Copied current line")
                                    }
                                }
                            ) {
                                Icon(
                                    Icons.Rounded.ContentCopy,
                                    contentDescription = "Copy Line",
                                    tint = TextPrimary,
                                    modifier = Modifier.padding(horizontal = 9.dp, vertical = 5.dp).size(15.dp)
                                )
                            }
                        }

                        AnimatedVisibility(visible = scriptSearchVisible) {
                            OutlinedTextField(
                                value = scriptSearch,
                                onValueChange = { scriptSearch = it },
                                modifier = Modifier.fillMaxWidth().padding(bottom = 8.dp).height(48.dp),
                                singleLine = true,
                                placeholder = { Text("Search lines in this chapter...", color = TextMuted, fontSize = 12.5.sp) },
                                trailingIcon = if (scriptSearch.isNotEmpty()) {
                                    {
                                        IconButton(onClick = { scriptSearch = "" }) {
                                            Icon(Icons.Rounded.Clear, contentDescription = null, tint = TextMuted, modifier = Modifier.size(16.dp))
                                        }
                                    }
                                } else null,
                                shape = RoundedCornerShape(50),
                                colors = OutlinedTextFieldDefaults.colors(
                                    focusedBorderColor = AccentAmber.copy(alpha = 0.7f),
                                    unfocusedBorderColor = GlassStroke,
                                    focusedContainerColor = Color(0xCC14141A),
                                    unfocusedContainerColor = Color(0xAA14141A)
                                )
                            )
                        }

                        LazyColumn(
                            state = scriptListState,
                            modifier = Modifier.weight(1f).fillMaxWidth(),
                            contentPadding = PaddingValues(vertical = 18.dp),
                            verticalArrangement = Arrangement.spacedBy(16.dp)
                        ) {
                            items(visibleScriptLines, key = { it.index }) { line ->
                                val isCurrent = line.index == state.currentLineIndex
                                val isSaved = line.index in bookmarkedLineSet
                                val roleColor = when (line.role) {
                                    SpeakerRole.M -> MaleColor
                                    SpeakerRole.F -> FemaleColor
                                    SpeakerRole.N -> NarratorColor
                                }
                                Row(
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .clip(RoundedCornerShape(12.dp))
                                        .background(if (isCurrent) Color(0x1CFFFFFF) else Color.Transparent)
                                        .clickable { onSeekLine(line.index) }
                                        .padding(horizontal = 8.dp, vertical = 6.dp),
                                    verticalAlignment = Alignment.Top,
                                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                                ) {
                                    Column(
                                        modifier = Modifier.weight(1f),
                                        verticalArrangement = Arrangement.spacedBy(4.dp)
                                    ) {
                                        if (isCurrent || isSaved) {
                                            Row(
                                                verticalAlignment = Alignment.CenterVertically,
                                                horizontalArrangement = Arrangement.spacedBy(6.dp)
                                            ) {
                                                Text(
                                                    text = "${line.index + 1} • ${when (line.role) {
                                                        SpeakerRole.M -> "MALE"
                                                        SpeakerRole.F -> "FEMALE"
                                                        SpeakerRole.N -> "NARRATOR"
                                                    }}",
                                                    color = roleColor,
                                                    fontSize = 10.sp,
                                                    fontWeight = FontWeight.Bold,
                                                    letterSpacing = 0.8.sp
                                                )
                                                if (isSaved) {
                                                    Icon(Icons.Rounded.Bookmark, contentDescription = null, tint = AccentAmber, modifier = Modifier.size(12.dp))
                                                }
                                            }
                                        }
                                        Text(
                                            text = line.text,
                                            color = if (isCurrent) Color.White else Color(0x70FFFFFF),
                                            fontSize = if (isCurrent) (state.scriptFontSizeSp + 2f).sp else state.scriptFontSizeSp.sp,
                                            lineHeight = if (isCurrent) (state.scriptFontSizeSp + 10f).sp else (state.scriptFontSizeSp + 7f).sp,
                                            fontWeight = if (isCurrent) FontWeight.Bold else FontWeight.Medium
                                        )
                                    }
                                    IconButton(
                                        onClick = { onToggleBookmark(line.index) },
                                        modifier = Modifier.size(28.dp)
                                    ) {
                                        Icon(
                                            if (isSaved) Icons.Rounded.Bookmark else Icons.Rounded.BookmarkBorder,
                                            contentDescription = "Toggle Bookmark",
                                            tint = if (isSaved) AccentAmber else Color(0x44FFFFFF),
                                            modifier = Modifier.size(17.dp)
                                        )
                                    }
                                }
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
                        fontSize = 19.sp,
                        fontWeight = FontWeight.ExtraBold,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                    Text(
                        text = buildString {
                            append(album?.title ?: "SwarKatha")
                            if (state.isPreloadingActive || state.preloadedChaptersCount > 0) {
                                append(" • ${state.preloadedChaptersCount}/10 ch ready")
                            }
                            if (state.applyGlossaryLive && state.glossaryRules.isNotEmpty()) {
                                append(" • Live Glossary")
                            }
                        },
                        color = Color(0xAAFFFFFF),
                        fontSize = 12.sp,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                        modifier = Modifier.clickable { onPreloadNow() }
                    )
                }
                MoodPill(state.activeBgm)
            }

            // Hairline scrubber (tap line numbers to open Jump dialog!)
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
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .offset(y = (-6).dp)
                        .clickable { showJumpDialog = true },
                    horizontalArrangement = Arrangement.SpaceBetween
                ) {
                    Text("Line ${cur + 1} (tap to jump)", fontSize = 11.sp, color = Color(0xAAFFFFFF))
                    Text("$total lines • $timeLeftLabel", fontSize = 11.sp, color = Color(0x99FFFFFF))
                }
            }

            Spacer(Modifier.height(4.dp))

            // Primary Transport Controls (clear accurate icons!)
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                IconButton(onClick = onPrevChapter) {
                    Icon(Icons.Rounded.SkipPrevious, contentDescription = "Previous Episode", tint = Color.White, modifier = Modifier.size(34.dp))
                }
                IconButton(onClick = onPrevLine) {
                    Icon(Icons.Rounded.ChevronLeft, contentDescription = "Previous Line", tint = Color(0xEEFFFFFF), modifier = Modifier.size(36.dp))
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
                    Icon(Icons.Rounded.ChevronRight, contentDescription = "Next Line", tint = Color(0xEEFFFFFF), modifier = Modifier.size(36.dp))
                }
                IconButton(onClick = onNextChapter) {
                    Icon(Icons.Rounded.SkipNext, contentDescription = "Next Episode", tint = Color.White, modifier = Modifier.size(34.dp))
                }
            }

            Spacer(Modifier.height(14.dp))

            // Bottom Glass Utility Bar (Script | Speed | Timer | Saved | Queue)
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
                        label = formatSpeedLabel(state.globalSpeed),
                        active = state.globalSpeed != 1.0f,
                        onClick = onCycleSpeed
                    )
                    val timerLabel = when {
                        state.sleepTimerEndOfChapter -> "End Ch"
                        state.sleepTimerRemainingMin > 0 -> "${state.sleepTimerRemainingMin}m"
                        else -> "Timer"
                    }
                    GlassActionIcon(
                        icon = Icons.Rounded.Bedtime,
                        label = timerLabel,
                        active = state.sleepTimerEndOfChapter || state.sleepTimerRemainingMin > 0,
                        onClick = onCycleSleepTimer
                    )
                    GlassActionIcon(
                        icon = Icons.Rounded.Bookmarks,
                        label = if (bookmarkedLineSet.isNotEmpty()) "${bookmarkedLineSet.size} saved" else "Saved",
                        active = bookmarkedLineSet.isNotEmpty(),
                        onClick = onOpenBookmarks
                    )
                    GlassActionIcon(
                        icon = Icons.AutoMirrored.Rounded.QueueMusic,
                        label = "Queue",
                        active = false,
                        onClick = { showQueueSheet = true }
                    )
                }
            }
        }
    }

    // Jump to Line dialog
    if (showJumpDialog && chapter != null) {
        var lineInput by remember { mutableStateOf("${state.currentLineIndex + 1}") }
        AlertDialog(
            onDismissRequest = { showJumpDialog = false },
            containerColor = DeepSurface,
            title = { Text("Jump to Line", color = TextPrimary, fontWeight = FontWeight.Bold) },
            text = {
                OutlinedTextField(
                    value = lineInput,
                    onValueChange = { lineInput = it.filter { c -> c.isDigit() } },
                    singleLine = true,
                    label = { Text("Line number (1 – ${chapter.lineCount})") },
                    keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
                    modifier = Modifier.fillMaxWidth()
                )
            },
            confirmButton = {
                Button(
                    onClick = {
                        val target = lineInput.toIntOrNull()
                        if (target != null) {
                            onSeekLine((target - 1).coerceIn(0, (chapter.lineCount - 1).coerceAtLeast(0)))
                        }
                        showJumpDialog = false
                    },
                    colors = ButtonDefaults.buttonColors(containerColor = AccentOrange, contentColor = Color.White)
                ) { Text("Jump") }
            },
            dismissButton = {
                TextButton(onClick = { showJumpDialog = false }) { Text("Cancel", color = TextSecondary) }
            }
        )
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
                Row(
                    modifier = Modifier.fillMaxWidth().padding(bottom = 12.dp),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Text("Up Next (${upNextChapters.size})", color = Color.White, fontSize = 18.sp, fontWeight = FontWeight.Bold)
                    TextButton(onClick = onPreloadNow) {
                        Icon(Icons.Rounded.DownloadForOffline, contentDescription = null, modifier = Modifier.size(16.dp), tint = AccentAmber)
                        Spacer(Modifier.width(4.dp))
                        Text("Preload 10", color = AccentAmber, fontSize = 12.sp)
                    }
                }
                if (upNextChapters.isEmpty()) {
                    Text("You're on the latest episode.", color = TextMuted, modifier = Modifier.padding(vertical = 20.dp))
                } else {
                    LazyColumn(
                        modifier = Modifier.heightIn(max = 380.dp),
                        verticalArrangement = Arrangement.spacedBy(2.dp)
                    ) {
                        items(upNextChapters, key = { it.id }) { ch ->
                            val done = state.chapterProgress[ch.id] ?: 0
                            val pct = if (ch.lineCount > 0) ((done.toFloat() / ch.lineCount) * 100).toInt() else 0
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
                                    Text(
                                        "${ch.lineCount} lines • ${formatDurationEstimate(ch.totalChars, state.globalSpeed)} • ${ch.dominantBgm.uppercase()}" +
                                            if (pct > 0) " • $pct%" else "",
                                        color = TextMuted,
                                        fontSize = 11.5.sp
                                    )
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
    icon: ImageVector,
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
