package com.krishna.swarkatha.ui.screens

import android.content.Intent
import androidx.activity.compose.BackHandler
import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.togetherWith
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.ExperimentalFoundationApi
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.combinedClickable
import androidx.compose.foundation.gestures.animateScrollBy
import androidx.compose.foundation.gestures.scrollBy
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
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.platform.LocalClipboardManager
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.text.AnnotatedString
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.krishna.swarkatha.data.Chapter
import com.krishna.swarkatha.data.GlossaryEntry
import com.krishna.swarkatha.data.PlayerUiState
import com.krishna.swarkatha.data.SpeakerRole
import com.krishna.swarkatha.ui.components.AlbumCoverImage
import com.krishna.swarkatha.ui.components.CleanSearchField
import com.krishna.swarkatha.ui.components.PlayingBars
import com.krishna.swarkatha.ui.components.formatDurationEstimate
import com.krishna.swarkatha.ui.components.formatSpeedLabel
import com.krishna.swarkatha.ui.theme.*
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext

@OptIn(ExperimentalMaterial3Api::class, ExperimentalFoundationApi::class)
@Composable
fun PlayerScreen(
    state: PlayerUiState,
    onTogglePlay: () -> Unit,
    onPrevLine: () -> Unit,
    onNextLine: () -> Unit,
    onSkipLines: (Int) -> Unit,
    onPrevChapter: () -> Unit,
    onNextChapter: () -> Unit,
    onSelectChapter: (Chapter) -> Unit,
    onSeekLine: (Int) -> Unit,
    onOpenReader: () -> Unit,
    onOpenGlossary: () -> Unit,
    onOpenSettings: () -> Unit,
    onCycleSpeed: () -> Unit,
    onResetSpeed: () -> Unit,
    onToggleRepeatLine: () -> Unit,
    onCycleSleepTimer: () -> Unit,
    onAdjustScriptFont: (Float) -> Unit,
    onPreloadNow: () -> Unit,
    onBackToLibrary: () -> Unit,
    onToast: (String) -> Unit
) {
    BackHandler { onBackToLibrary() }

    val context = LocalContext.current
    val clipboard = LocalClipboardManager.current
    val haptics = LocalHapticFeedback.current
    val chapter = state.currentChapter
    val album = state.selectedAlbum
    var showLyricsMode by remember { mutableStateOf(false) }
    var showQueueSheet by remember { mutableStateOf(false) }
    var showJumpDialog by remember { mutableStateOf(false) }
    var showOverflowMenu by remember { mutableStateOf(false) }
    var scriptSearch by remember { mutableStateOf("") }
    var scriptSearchVisible by remember { mutableStateOf(false) }
    var lookupLineText by remember { mutableStateOf<String?>(null) }
    var lookupMatches by remember { mutableStateOf<List<GlossaryEntry>>(emptyList()) }
    var isDraggingSlider by remember { mutableStateOf(false) }
    var dragLine by remember { mutableIntStateOf(state.currentLineIndex) }
    val scriptListState = rememberLazyListState()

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

    // Async glossary lookup for the active line when Script mode & lookup enabled
    val currentLineText = state.currentLine?.text.orEmpty()
    val currentLineMatches by produceState(
        initialValue = emptyList<GlossaryEntry>(),
        key1 = currentLineText,
        key2 = state.glossaryEntries,
        key3 = state.scriptTapLookupEnabled && !state.hideGlossaryForAlbum
    ) {
        if (!state.scriptTapLookupEnabled || state.hideGlossaryForAlbum || currentLineText.isBlank() || state.glossaryEntries.isEmpty()) {
            value = emptyList()
        } else {
            value = withContext(Dispatchers.Default) {
                state.glossaryEntries.filter { e ->
                    (e.term.length >= 2 && currentLineText.contains(e.term, ignoreCase = true)) ||
                        (e.alias.length >= 3 && currentLineText.contains(e.alias, ignoreCase = true))
                }.take(8)
            }
        }
    }

    // Smoothly center the currently playing TTS line vertically inside the Script viewport
    LaunchedEffect(chapter?.id, state.currentLineIndex, showLyricsMode, scriptSearch) {
        if (showLyricsMode && scriptSearch.isBlank() && chapter != null && state.currentLineIndex in chapter.lines.indices) {
            val targetIdx = state.currentLineIndex
            val layoutInfo = scriptListState.layoutInfo
            val viewportCenter = (layoutInfo.viewportStartOffset + layoutInfo.viewportEndOffset) / 2
            var itemInfo = layoutInfo.visibleItemsInfo.firstOrNull { it.index == targetIdx }
            if (itemInfo == null) {
                scriptListState.scrollToItem(targetIdx)
                withFrameNanos { }
                val updated = scriptListState.layoutInfo
                val newCenter = (updated.viewportStartOffset + updated.viewportEndOffset) / 2
                itemInfo = updated.visibleItemsInfo.firstOrNull { it.index == targetIdx }
                if (itemInfo != null) {
                    val delta = (itemInfo.offset + itemInfo.size / 2) - newCenter
                    scriptListState.scrollBy(delta.toFloat())
                }
            } else {
                val delta = (itemInfo.offset + itemInfo.size / 2) - viewportCenter
                scriptListState.animateScrollBy(delta.toFloat())
            }
        }
    }

    val curChIdx = state.chapters.indexOfFirst { it.id == chapter?.id }
    val upNextChapters = if (curChIdx >= 0) state.chapters.drop(curChIdx + 1).take(25) else emptyList()

    fun shareCurrentQuote() {
        val line = state.currentLine ?: return
        val header = "${album?.title ?: "SwarKatha"} — Ep ${chapter?.number ?: 0} • Line ${line.index + 1}"
        val share = Intent(Intent.ACTION_SEND).apply {
            type = "text/plain"
            putExtra(Intent.EXTRA_SUBJECT, header)
            putExtra(Intent.EXTRA_TEXT, "\"${line.text}\"\n— $header")
        }
        context.startActivity(Intent.createChooser(share, "Share Quote"))
    }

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
            // Minimal clean Top Bar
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
                IconButton(onClick = onOpenReader) {
                    Icon(
                        Icons.Rounded.AutoStories,
                        contentDescription = "Reader Mode",
                        tint = Color.White,
                        modifier = Modifier.size(22.dp)
                    )
                }
                Box {
                    IconButton(onClick = { showOverflowMenu = true }) {
                        Icon(
                            Icons.Rounded.MoreVert,
                            contentDescription = "More",
                            tint = Color.White,
                            modifier = Modifier.size(22.dp)
                        )
                    }
                    DropdownMenu(
                        expanded = showOverflowMenu,
                        onDismissRequest = { showOverflowMenu = false },
                        modifier = Modifier.background(CardElevated)
                    ) {
                        DropdownMenuItem(
                            text = { Text("Reader Mode", color = TextPrimary) },
                            leadingIcon = { Icon(Icons.Rounded.AutoStories, contentDescription = null, tint = AccentAmber, modifier = Modifier.size(18.dp)) },
                            onClick = { showOverflowMenu = false; onOpenReader() }
                        )
                        if (!state.hideGlossaryForAlbum) {
                            DropdownMenuItem(
                                text = { Text("Glossary", color = TextPrimary) },
                                leadingIcon = { Icon(Icons.AutoMirrored.Rounded.MenuBook, contentDescription = null, tint = AccentAmber, modifier = Modifier.size(18.dp)) },
                                onClick = { showOverflowMenu = false; onOpenGlossary() }
                            )
                        }
                        DropdownMenuItem(
                            text = { Text("Share Quote", color = TextPrimary) },
                            leadingIcon = { Icon(Icons.Rounded.Share, contentDescription = null, tint = TextSecondary, modifier = Modifier.size(18.dp)) },
                            onClick = { showOverflowMenu = false; shareCurrentQuote() }
                        )
                        HorizontalDivider(color = GlassStroke)
                        DropdownMenuItem(
                            text = { Text("Settings", color = TextPrimary) },
                            leadingIcon = { Icon(Icons.Rounded.Settings, contentDescription = null, tint = AccentAmber, modifier = Modifier.size(18.dp)) },
                            onClick = { showOverflowMenu = false; onOpenSettings() }
                        )
                    }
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
                                    .fillMaxWidth(0.86f)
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
                        // Script Toolbar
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
                            if (currentLineMatches.isNotEmpty()) {
                                Surface(
                                    shape = RoundedCornerShape(50),
                                    color = AccentOrange.copy(alpha = 0.24f),
                                    border = BorderStroke(0.5.dp, AccentAmber.copy(alpha = 0.6f)),
                                    modifier = Modifier.clickable {
                                        lookupLineText = currentLineText
                                        lookupMatches = currentLineMatches
                                    }
                                ) {
                                    Row(
                                        modifier = Modifier.padding(horizontal = 10.dp, vertical = 5.dp),
                                        verticalAlignment = Alignment.CenterVertically,
                                        horizontalArrangement = Arrangement.spacedBy(4.dp)
                                    ) {
                                        Icon(Icons.AutoMirrored.Rounded.MenuBook, contentDescription = null, tint = AccentAmber, modifier = Modifier.size(14.dp))
                                        Text("${currentLineMatches.size} term${if (currentLineMatches.size == 1) "" else "s"}", color = AccentAmber, fontSize = 11.sp, fontWeight = FontWeight.Bold)
                                    }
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
                            CleanSearchField(
                                value = scriptSearch,
                                onValueChange = { scriptSearch = it },
                                placeholder = "Search lines in this chapter...",
                                containerColor = Color(0xCC14141A),
                                modifier = Modifier.padding(bottom = 8.dp)
                            )
                        }

                        LazyColumn(
                            state = scriptListState,
                            modifier = Modifier.weight(1f).fillMaxWidth(),
                            contentPadding = PaddingValues(top = 110.dp, bottom = 140.dp),
                            verticalArrangement = Arrangement.spacedBy(16.dp)
                        ) {
                            items(visibleScriptLines, key = { it.index }) { line ->
                                val isCurrent = line.index == state.currentLineIndex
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
                                        .clickable {
                                            haptics.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                                            onSeekLine(line.index)
                                        }
                                        .padding(horizontal = 10.dp, vertical = 7.dp),
                                    verticalAlignment = Alignment.Top,
                                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                                ) {
                                    Column(
                                        modifier = Modifier.weight(1f),
                                        verticalArrangement = Arrangement.spacedBy(4.dp)
                                    ) {
                                        if (isCurrent) {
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
                                        }
                                        Text(
                                            text = line.text,
                                            color = if (isCurrent) Color.White else Color(0x70FFFFFF),
                                            fontSize = if (isCurrent) (state.scriptFontSizeSp + 2f).sp else state.scriptFontSizeSp.sp,
                                            lineHeight = if (isCurrent) (state.scriptFontSizeSp + 10f).sp else (state.scriptFontSizeSp + 7f).sp,
                                            fontWeight = if (isCurrent) FontWeight.Bold else FontWeight.Medium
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
                                append(" • ${state.preloadedChaptersCount}/2 ch ready")
                            }
                            if (state.repeatLineEnabled) append(" • Repeat Line")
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

            // Hairline scrubber with live line preview chip (tap line numbers to open Jump dialog)
            val total = chapter?.lineCount ?: 0
            val cur = if (isDraggingSlider) dragLine else state.currentLineIndex
            val dragSnippet = chapter?.lines?.getOrNull(cur)?.text.orEmpty()
            if (total > 0) {
                AnimatedVisibility(visible = isDraggingSlider && dragSnippet.isNotBlank()) {
                    Surface(
                        shape = RoundedCornerShape(10.dp),
                        color = Color(0xDD14141A),
                        border = BorderStroke(0.5.dp, AccentAmber.copy(alpha = 0.5f)),
                        modifier = Modifier.fillMaxWidth().padding(bottom = 2.dp)
                    ) {
                        Text(
                            text = "Line ${cur + 1}: $dragSnippet",
                            color = Color.White,
                            fontSize = 11.5.sp,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis,
                            modifier = Modifier.padding(horizontal = 10.dp, vertical = 5.dp)
                        )
                    }
                }
                Slider(
                    value = cur.toFloat(),
                    onValueChange = {
                        isDraggingSlider = true
                        dragLine = it.toInt().coerceIn(0, (total - 1).coerceAtLeast(0))
                    },
                    onValueChangeFinished = {
                        isDraggingSlider = false
                        haptics.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                        onSeekLine(dragLine)
                    },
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

            // Primary Transport Controls (long-press Prev/Next line to skip ±5 lines)
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                IconButton(onClick = {
                    haptics.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                    onPrevChapter()
                }) {
                    Icon(Icons.Rounded.SkipPrevious, contentDescription = "Previous Episode", tint = Color.White, modifier = Modifier.size(34.dp))
                }
                Box(
                    modifier = Modifier
                        .size(48.dp)
                        .clip(CircleShape)
                        .combinedClickable(
                            onClick = {
                                haptics.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                                onPrevLine()
                            },
                            onLongClick = {
                                haptics.performHapticFeedback(HapticFeedbackType.LongPress)
                                onSkipLines(-5)
                            }
                        ),
                    contentAlignment = Alignment.Center
                ) {
                    Icon(Icons.Rounded.ChevronLeft, contentDescription = "Previous Line (Hold -5)", tint = Color(0xEEFFFFFF), modifier = Modifier.size(36.dp))
                }
                Surface(
                    modifier = Modifier
                        .size(72.dp)
                        .clickable {
                            haptics.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                            onTogglePlay()
                        },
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
                Box(
                    modifier = Modifier
                        .size(48.dp)
                        .clip(CircleShape)
                        .combinedClickable(
                            onClick = {
                                haptics.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                                onNextLine()
                            },
                            onLongClick = {
                                haptics.performHapticFeedback(HapticFeedbackType.LongPress)
                                onSkipLines(5)
                            }
                        ),
                    contentAlignment = Alignment.Center
                ) {
                    Icon(Icons.Rounded.ChevronRight, contentDescription = "Next Line (Hold +5)", tint = Color(0xEEFFFFFF), modifier = Modifier.size(36.dp))
                }
                IconButton(onClick = {
                    haptics.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                    onNextChapter()
                }) {
                    Icon(Icons.Rounded.SkipNext, contentDescription = "Next Episode", tint = Color.White, modifier = Modifier.size(34.dp))
                }
            }

            Spacer(Modifier.height(14.dp))

            // Compact Bottom Glass Utility Bar (Script | Speed | Timer | Repeat | Queue)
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
                        onClick = onCycleSpeed,
                        onLongClick = {
                            haptics.performHapticFeedback(HapticFeedbackType.LongPress)
                            onResetSpeed()
                        }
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
                        icon = Icons.Rounded.RepeatOne,
                        label = "Repeat",
                        active = state.repeatLineEnabled,
                        onClick = onToggleRepeatLine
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

    // In-player Glossary Lookup Dialog
    lookupLineText?.let {
        val revealed = remember(state.spoilerSafeGlossary, lookupMatches) { mutableStateMapOf<String, Boolean>() }
        AlertDialog(
            onDismissRequest = { lookupLineText = null },
            containerColor = DeepSurface,
            title = { Text("Terms in Current Line", color = TextPrimary, fontWeight = FontWeight.Bold, fontSize = 17.sp) },
            text = {
                LazyColumn(
                    modifier = Modifier.heightIn(max = 320.dp),
                    verticalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    items(lookupMatches, key = { e -> e.id }) { entry ->
                        val catColor = glossaryCategoryColor(entry.category)
                        val isRevealed = !state.spoilerSafeGlossary || revealed[entry.id] == true
                        Surface(
                            shape = RoundedCornerShape(12.dp),
                            color = CardSurface,
                            border = BorderStroke(0.5.dp, catColor.copy(alpha = 0.4f)),
                            modifier = Modifier.fillMaxWidth()
                        ) {
                            Column(modifier = Modifier.padding(10.dp), verticalArrangement = Arrangement.spacedBy(4.dp)) {
                                Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                                    Text(entry.term, color = TextPrimary, fontWeight = FontWeight.Bold, fontSize = 13.5.sp)
                                    Text(entry.category.label.uppercase(), color = catColor, fontSize = 9.sp, fontWeight = FontWeight.Bold)
                                }
                                if (entry.alias.isNotBlank()) {
                                    Text(entry.alias, color = AccentAmber, fontSize = 11.5.sp)
                                }
                                if (entry.description.isNotBlank()) {
                                    if (isRevealed) {
                                        Text(entry.description, color = TextSecondary, fontSize = 12.sp, lineHeight = 16.sp)
                                    } else {
                                        Text(
                                            "Tap to reveal lore",
                                            color = AccentAmber,
                                            fontSize = 11.sp,
                                            fontWeight = FontWeight.SemiBold,
                                            modifier = Modifier.clickable { revealed[entry.id] = true }.padding(vertical = 2.dp)
                                        )
                                    }
                                }
                            }
                        }
                    }
                }
            },
            confirmButton = {
                TextButton(onClick = { lookupLineText = null }) { Text("Close", color = Color.White) }
            }
        )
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
                        Text("Preload 2", color = AccentAmber, fontSize = 12.sp)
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

@OptIn(ExperimentalFoundationApi::class)
@Composable
private fun GlassActionIcon(
    icon: ImageVector,
    label: String,
    active: Boolean,
    onClick: () -> Unit,
    onLongClick: (() -> Unit)? = null
) {
    Column(
        horizontalAlignment = Alignment.CenterHorizontally,
        modifier = Modifier
            .clip(RoundedCornerShape(14.dp))
            .combinedClickable(
                onClick = onClick,
                onLongClick = onLongClick
            )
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
