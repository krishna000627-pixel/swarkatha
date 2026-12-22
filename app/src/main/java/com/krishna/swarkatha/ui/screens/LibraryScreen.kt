package com.krishna.swarkatha.ui.screens

import androidx.activity.compose.BackHandler
import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.expandVertically
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.shrinkVertically
import androidx.compose.animation.togetherWith
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.ArrowBack
import androidx.compose.material.icons.automirrored.rounded.MenuBook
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
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.krishna.swarkatha.data.AlbumPack
import com.krishna.swarkatha.data.Chapter
import com.krishna.swarkatha.data.ChapterSortOrder
import com.krishna.swarkatha.data.PlayerUiState
import com.krishna.swarkatha.ui.components.AlbumCoverImage
import com.krishna.swarkatha.ui.components.PlayingBars
import com.krishna.swarkatha.ui.components.formatDurationEstimate
import com.krishna.swarkatha.ui.theme.*
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import java.util.Calendar

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun LibraryScreen(
    state: PlayerUiState,
    onSearchChange: (String) -> Unit,
    onSelectAlbum: (AlbumPack) -> Unit,
    onDeleteAlbum: (AlbumPack) -> Unit,
    onUpdateAlbumMeta: (title: String, author: String, description: String) -> Unit,
    onPickAlbumCover: () -> Unit,
    onSelectChapter: (Chapter) -> Unit,
    onMarkChapterCompleted: (Chapter) -> Unit,
    onResetChapterProgress: (Chapter) -> Unit,
    onSetSortOrder: (ChapterSortOrder) -> Unit,
    onImportNewPack: () -> Unit,
    onAddFilesToAlbum: () -> Unit,
    onUpdateAlbumZip: () -> Unit = {},
    onOpenSettings: () -> Unit,
    onOpenTools: () -> Unit,
    onOpenBookmarks: () -> Unit,
    onPreloadNow: () -> Unit,
    onResumeClick: () -> Unit
) {
    val activeAlbum = state.selectedAlbum
    val scope = rememberCoroutineScope()
    val homeListState = rememberLazyListState()
    val storyListState = rememberLazyListState()
    var showStoryPage by remember { mutableStateOf(false) }
    var showDetailsSheet by remember { mutableStateOf(false) }
    var showEditMetaDialog by remember { mutableStateOf(false) }
    var showChapterJumpDialog by remember { mutableStateOf(false) }
    var confirmDeleteAlbum by remember { mutableStateOf<AlbumPack?>(null) }
    var moodFilter by remember { mutableStateOf("all") }
    var searchExpanded by remember { mutableStateOf(false) }

    BackHandler(enabled = showStoryPage) {
        showStoryPage = false
    }

    val greeting = remember {
        when (Calendar.getInstance().get(Calendar.HOUR_OF_DAY)) {
            in 5..11 -> "Good morning"
            in 12..16 -> "Good afternoon"
            in 17..21 -> "Good evening"
            else -> "Late night"
        }
    }

    val searchQuery = state.searchQuery.trim()
    var debouncedSearch by remember { mutableStateOf(searchQuery) }
    LaunchedEffect(searchQuery) {
        if (searchQuery.isEmpty()) debouncedSearch = ""
        else {
            delay(180L)
            debouncedSearch = searchQuery
        }
    }

    // Async filtering + full-text line search off the UI thread (zero ANR on 700+ chapters!)
    val filteredWithSnippets by produceState(
        initialValue = emptyList<Pair<Chapter, String?>>(),
        key1 = state.chapters,
        key2 = debouncedSearch to moodFilter,
        key3 = state.chapterProgress to state.chapterSortOrder
    ) {
        value = withContext(Dispatchers.Default) {
            val base = state.chapters.mapNotNull { ch ->
                val doneLine = state.chapterProgress[ch.id] ?: 0
                val isCompleted = ch.lineCount > 0 && doneLine >= (ch.lineCount - 1)
                val matchesMood = when (moodFilter) {
                    "all" -> true
                    "unfinished" -> !isCompleted
                    else -> ch.dominantBgm.equals(moodFilter, ignoreCase = true)
                }
                if (!matchesMood) return@mapNotNull null

                val snippet: String? = if (debouncedSearch.isEmpty()) {
                    null
                } else if (
                    ch.number.toString().contains(debouncedSearch) ||
                    ch.title.contains(debouncedSearch, ignoreCase = true) ||
                    ch.dominantBgm.contains(debouncedSearch, ignoreCase = true)
                ) {
                    null
                } else {
                    val hit = ch.lines.firstOrNull { it.text.contains(debouncedSearch, ignoreCase = true) }
                    if (hit != null) "L${hit.index + 1}: ${hit.text}" else return@mapNotNull null
                }
                ch to snippet
            }

            when (state.chapterSortOrder) {
                ChapterSortOrder.NUMBER_ASC -> base.sortedWith(compareBy({ it.first.number }, { it.first.id }))
                ChapterSortOrder.NUMBER_DESC -> base.sortedWith(compareByDescending<Pair<Chapter, String?>> { it.first.number }.thenByDescending { it.first.id })
                ChapterSortOrder.UNFINISHED_FIRST -> base.sortedWith(
                    compareBy<Pair<Chapter, String?>> { (ch, _) ->
                        val done = state.chapterProgress[ch.id] ?: 0
                        if (ch.lineCount > 0 && done >= ch.lineCount - 1) 1 else 0
                    }.thenBy { it.first.number }
                )
            }
        }
    }

    val activeAlbumBookmarksCount = remember(state.bookmarks, activeAlbum?.id) {
        if (activeAlbum == null) 0
        else state.bookmarks.count { bm ->
            val bAlbum = bm.albumId.ifBlank { bm.chapterId.substringBefore("__", "") }
            bAlbum == activeAlbum.id
        }
    }

    val completedStats = remember(state.chapters, state.chapterProgress) {
        var doneCount = 0
        var remainingChars = 0L
        for (ch in state.chapters) {
            val done = state.chapterProgress[ch.id] ?: 0
            if (ch.lineCount > 0 && done >= ch.lineCount - 1) {
                doneCount++
            } else {
                val fracLeft = if (ch.lineCount > 0) (1f - (done.toFloat() / ch.lineCount)).coerceIn(0f, 1f) else 1f
                remainingChars += (ch.totalChars * fracLeft).toLong()
            }
        }
        doneCount to remainingChars
    }

    Box(
        modifier = Modifier
            .fillMaxSize()
            .background(ObsidianBg)
    ) {
        // Blurred ambient cover glow behind header (downsampled to 160px!)
        if (activeAlbum?.coverPath != null) {
            Box(modifier = Modifier.fillMaxWidth().height(340.dp)) {
                AlbumCoverImage(
                    coverPath = activeAlbum.coverPath,
                    contentDescription = null,
                    modifier = Modifier.fillMaxSize().blur(80.dp),
                    maxDimPx = 160
                )
                Box(
                    modifier = Modifier
                        .fillMaxSize()
                        .background(Brush.verticalGradient(listOf(Color(0x66000000), Color(0xBB000000), ObsidianBg)))
                )
            }
        } else {
            Box(
                modifier = Modifier
                    .fillMaxWidth()
                    .height(260.dp)
                    .background(Brush.verticalGradient(listOf(PurpleGlowTop.copy(alpha = 0.7f), ObsidianBg)))
            )
        }

        val listBottomPadding = if (state.currentChapter != null) 116.dp else 32.dp

        AnimatedContent(
            targetState = showStoryPage && activeAlbum != null,
            transitionSpec = { fadeIn() togetherWith fadeOut() },
            label = "home_story_switch"
        ) { inStory ->
            LazyColumn(
                state = if (inStory) storyListState else homeListState,
                modifier = Modifier.fillMaxSize(),
                contentPadding = PaddingValues(bottom = listBottomPadding)
            ) {
                // Top Bar
                item {
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(start = if (inStory) 10.dp else 20.dp, end = 12.dp, top = 14.dp, bottom = 8.dp),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        if (inStory) {
                            IconButton(onClick = { showStoryPage = false }) {
                                Icon(Icons.AutoMirrored.Rounded.ArrowBack, contentDescription = "Back to Home", tint = Color.White)
                            }
                        }
                        Column(modifier = Modifier.weight(1f)) {
                            Text(
                                text = if (inStory) (activeAlbum?.title ?: "Story") else greeting,
                                fontSize = if (inStory) 20.sp else 24.sp,
                                fontWeight = FontWeight.ExtraBold,
                                letterSpacing = (-0.5).sp,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis,
                                color = TextPrimary
                            )
                            Text(
                                text = when {
                                    state.isPreloadingActive -> "Preloading ${state.preloadedChaptersCount}/10 chapters"
                                    inStory && activeAlbum != null -> "${activeAlbum.chapterCount} episodes • ${state.glossaryEntries.size} glossary terms"
                                    else -> "${state.albums.size} novel${if (state.albums.size == 1) "" else "s"} in your shelf"
                                },
                                fontSize = 11.5.sp,
                                color = if (state.isPreloadingActive) AccentAmber else TextSecondary
                            )
                        }
                        if (inStory) {
                            GlassCircleButton(
                                icon = if (searchExpanded) Icons.Rounded.Close else Icons.Rounded.Search,
                                contentDescription = "Search",
                                onClick = {
                                    searchExpanded = !searchExpanded
                                    if (!searchExpanded) onSearchChange("")
                                }
                            )
                            Spacer(Modifier.width(6.dp))
                            GlassCircleButton(
                                icon = Icons.AutoMirrored.Rounded.MenuBook,
                                contentDescription = "Glossary",
                                onClick = onOpenTools
                            )
                            Spacer(Modifier.width(6.dp))
                        } else {
                            if (state.bookmarks.isNotEmpty()) {
                                GlassCircleButton(
                                    icon = Icons.Rounded.Bookmarks,
                                    contentDescription = "Bookmarks",
                                    onClick = onOpenBookmarks
                                )
                                Spacer(Modifier.width(6.dp))
                            }
                            GlassCircleButton(
                                icon = Icons.Rounded.Add,
                                contentDescription = "Import Novel",
                                onClick = onImportNewPack
                            )
                            Spacer(Modifier.width(6.dp))
                        }
                        GlassCircleButton(
                            icon = Icons.Rounded.Settings,
                            contentDescription = "Settings",
                            onClick = onOpenSettings
                        )
                    }
                }

                // Expandable Search Pill (matches title, ep #, mood, OR dialogue lines!)
                if (inStory) {
                    item {
                        AnimatedVisibility(
                            visible = searchExpanded,
                            enter = fadeIn() + expandVertically(),
                            exit = fadeOut() + shrinkVertically()
                        ) {
                            OutlinedTextField(
                                value = state.searchQuery,
                                onValueChange = onSearchChange,
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .padding(horizontal = 20.dp, vertical = 6.dp)
                                    .height(50.dp),
                                placeholder = { Text("Search episode, mood, or dialogue text...", color = TextMuted, fontSize = 13.sp) },
                                leadingIcon = { Icon(Icons.Rounded.Search, contentDescription = null, tint = TextMuted, modifier = Modifier.size(18.dp)) },
                                trailingIcon = if (state.searchQuery.isNotEmpty()) {
                                    {
                                        IconButton(onClick = { onSearchChange("") }) {
                                            Icon(Icons.Rounded.Clear, contentDescription = "Clear", tint = TextMuted, modifier = Modifier.size(16.dp))
                                        }
                                    }
                                } else null,
                                singleLine = true,
                                shape = RoundedCornerShape(50),
                                colors = OutlinedTextFieldDefaults.colors(
                                    focusedBorderColor = AccentAmber.copy(alpha = 0.7f),
                                    unfocusedBorderColor = GlassStroke,
                                    focusedContainerColor = Color(0xCC14141A),
                                    unfocusedContainerColor = Color(0xAA14141A),
                                    focusedTextColor = TextPrimary,
                                    unfocusedTextColor = TextPrimary
                                )
                            )
                        }
                    }
                }

                // Empty State
                if (state.albums.isEmpty()) {
                    item {
                        Column(
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(horizontal = 28.dp, vertical = 72.dp),
                            horizontalAlignment = Alignment.CenterHorizontally,
                            verticalArrangement = Arrangement.spacedBy(16.dp)
                        ) {
                            Surface(
                                modifier = Modifier.size(88.dp),
                                shape = CircleShape,
                                color = GlassFill,
                                border = BorderStroke(1.dp, GlassStroke)
                            ) {
                                Box(contentAlignment = Alignment.Center) {
                                    Icon(Icons.Rounded.GraphicEq, contentDescription = null, tint = AccentAmber, modifier = Modifier.size(40.dp))
                                }
                            }
                            Text("No novels yet", fontSize = 22.sp, fontWeight = FontWeight.Bold, color = TextPrimary)
                            Text(
                                "Import a story pack (.zip) with cover art, BGM tracks, SFX cues, glossary.json, and Hindi chapters.",
                                style = MaterialTheme.typography.bodyMedium,
                                textAlign = TextAlign.Center,
                                color = TextSecondary
                            )
                            Button(
                                onClick = onImportNewPack,
                                shape = RoundedCornerShape(50),
                                colors = ButtonDefaults.buttonColors(containerColor = Color.White, contentColor = Color.Black),
                                modifier = Modifier.height(48.dp)
                            ) {
                                Icon(Icons.Rounded.UploadFile, contentDescription = null, tint = Color.Black, modifier = Modifier.size(18.dp))
                                Spacer(Modifier.width(8.dp))
                                Text("Import Story Pack", color = Color.Black, fontWeight = FontWeight.Bold)
                            }
                        }
                    }
                    return@LazyColumn
                }

                if (!inStory) {
                    // HOME PAGE: Jump Back In card
                    val cur = state.currentChapter
                    if (activeAlbum != null && cur != null) {
                        item {
                            val curLine = state.chapterProgress[cur.id] ?: 0
                            val pct = if (cur.lineCount > 0) (curLine.toFloat() / cur.lineCount.toFloat()).coerceIn(0f, 1f) else 0f
                            val remChars = cur.lines.drop(curLine).sumOf { it.text.length }
                            val eta = formatDurationEstimate(remChars, state.globalSpeed)

                            SectionHeader("Jump Back In")
                            Surface(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .padding(horizontal = 20.dp)
                                    .clickable { onResumeClick() },
                                shape = RoundedCornerShape(18.dp),
                                color = Color(0x28FFFFFF),
                                border = BorderStroke(0.75.dp, GlassStroke)
                            ) {
                                Column {
                                    Row(
                                        modifier = Modifier.padding(12.dp),
                                        verticalAlignment = Alignment.CenterVertically,
                                        horizontalArrangement = Arrangement.spacedBy(12.dp)
                                    ) {
                                        AlbumCoverImage(
                                            coverPath = activeAlbum.coverPath,
                                            contentDescription = activeAlbum.title,
                                            modifier = Modifier.size(62.dp).clip(RoundedCornerShape(12.dp))
                                        )
                                        Column(modifier = Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(2.dp)) {
                                            Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                                                if (state.isPlaying) {
                                                    PlayingBars(color = AccentAmber, maxHeight = 12.dp, barWidth = 2.5.dp, isPlaying = true)
                                                }
                                                Text(activeAlbum.title, color = Color.White, fontSize = 15.sp, fontWeight = FontWeight.Bold, maxLines = 1, overflow = TextOverflow.Ellipsis)
                                            }
                                            Text("Ep ${cur.number} • ${(pct * 100).toInt()}% • $eta left", color = AccentAmber, fontSize = 11.5.sp, fontWeight = FontWeight.SemiBold)
                                            Text(cleanTitle(cur.title), color = TextSecondary, fontSize = 11.5.sp, maxLines = 1, overflow = TextOverflow.Ellipsis)
                                        }
                                        Surface(
                                            modifier = Modifier.size(42.dp).clickable { onResumeClick() },
                                            shape = CircleShape,
                                            color = Color.White
                                        ) {
                                            Box(contentAlignment = Alignment.Center) {
                                                Icon(if (state.isPlaying) Icons.Rounded.Pause else Icons.Rounded.PlayArrow, contentDescription = "Resume", tint = Color.Black, modifier = Modifier.size(24.dp))
                                            }
                                        }
                                    }
                                    LinearProgressIndicator(
                                        progress = { pct },
                                        modifier = Modifier.fillMaxWidth().height(2.5.dp),
                                        color = AccentAmber,
                                        trackColor = Color(0x22FFFFFF)
                                    )
                                }
                            }
                        }
                    }

                    // Quick Home shortcuts strip
                    if (activeAlbum != null) {
                        item {
                            Row(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .padding(horizontal = 20.dp, vertical = 14.dp),
                                horizontalArrangement = Arrangement.spacedBy(10.dp)
                            ) {
                                HomeQuickChip(
                                    icon = Icons.AutoMirrored.Rounded.MenuBook,
                                    label = "Glossary",
                                    badge = if (activeAlbum.glossaryCount > 0) "${activeAlbum.glossaryCount}" else null,
                                    modifier = Modifier.weight(1f),
                                    onClick = onOpenTools
                                )
                                HomeQuickChip(
                                    icon = Icons.Rounded.Bookmarks,
                                    label = "Bookmarks",
                                    badge = if (state.bookmarks.isNotEmpty()) "${state.bookmarks.size}" else null,
                                    modifier = Modifier.weight(1f),
                                    onClick = onOpenBookmarks
                                )
                            }
                        }
                    }

                    // Clean 2-column novel shelf (just 1 "+ Import Novel" card — no empty wall!)
                    item {
                        SectionHeader("Your Novels", actionLabel = "+ Import", onAction = onImportNewPack)
                        val gridEntries: List<AlbumPack?> = state.albums + listOf(null)
                        Column(
                            modifier = Modifier.fillMaxWidth().padding(horizontal = 20.dp),
                            verticalArrangement = Arrangement.spacedBy(14.dp)
                        ) {
                            gridEntries.chunked(2).forEach { pair ->
                                Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                                    pair.forEach { album ->
                                        if (album != null) {
                                            val isSelected = album.id == activeAlbum?.id
                                            Box(
                                                modifier = Modifier
                                                    .weight(1f)
                                                    .aspectRatio(0.78f)
                                                    .clip(RoundedCornerShape(18.dp))
                                                    .background(CardSurface)
                                                    .clickable {
                                                        onSelectAlbum(album)
                                                        showStoryPage = true
                                                    }
                                            ) {
                                                AlbumCoverImage(album.coverPath, album.title, Modifier.fillMaxSize())
                                                Box(
                                                    modifier = Modifier
                                                        .fillMaxSize()
                                                        .background(Brush.verticalGradient(listOf(Color.Transparent, Color(0x33000000), Color(0xDD000000))))
                                                )
                                                Row(
                                                    modifier = Modifier.align(Alignment.TopStart).padding(10.dp),
                                                    horizontalArrangement = Arrangement.spacedBy(6.dp)
                                                ) {
                                                    if (isSelected) {
                                                        Surface(shape = RoundedCornerShape(50), color = AccentOrange) {
                                                            Text("ACTIVE", color = Color.White, fontSize = 9.sp, fontWeight = FontWeight.ExtraBold, modifier = Modifier.padding(horizontal = 7.dp, vertical = 2.dp))
                                                        }
                                                    }
                                                    if (album.glossaryCount > 0) {
                                                        Surface(shape = RoundedCornerShape(50), color = Color(0xAA000000), border = BorderStroke(0.5.dp, GlassStroke)) {
                                                            Text("${album.glossaryCount} terms", color = AccentAmber, fontSize = 9.sp, fontWeight = FontWeight.Bold, modifier = Modifier.padding(horizontal = 6.dp, vertical = 2.dp))
                                                        }
                                                    }
                                                }
                                                Column(modifier = Modifier.align(Alignment.BottomStart).padding(12.dp)) {
                                                    Text(album.title, color = Color.White, fontSize = 14.5.sp, fontWeight = FontWeight.ExtraBold, maxLines = 2, overflow = TextOverflow.Ellipsis, lineHeight = 18.sp)
                                                    Spacer(Modifier.height(2.dp))
                                                    Text("${album.chapterCount} episodes", color = Color(0xCCD4D4DE), fontSize = 11.sp)
                                                }
                                            }
                                        } else {
                                            Surface(
                                                modifier = Modifier
                                                    .weight(1f)
                                                    .aspectRatio(0.78f)
                                                    .clickable { onImportNewPack() },
                                                shape = RoundedCornerShape(18.dp),
                                                color = Color(0x14FFFFFF),
                                                border = BorderStroke(1.dp, GlassStroke)
                                            ) {
                                                Column(
                                                    modifier = Modifier.fillMaxSize().padding(16.dp),
                                                    horizontalAlignment = Alignment.CenterHorizontally,
                                                    verticalArrangement = Arrangement.Center
                                                ) {
                                                    Surface(modifier = Modifier.size(46.dp), shape = CircleShape, color = Color(0x24FFFFFF)) {
                                                        Box(contentAlignment = Alignment.Center) {
                                                            Icon(Icons.Rounded.Add, contentDescription = "Add Novel", tint = AccentAmber, modifier = Modifier.size(24.dp))
                                                        }
                                                    }
                                                    Spacer(Modifier.height(10.dp))
                                                    Text("Import Novel", color = Color.White, fontSize = 13.sp, fontWeight = FontWeight.Bold)
                                                    Text(".zip story pack", color = TextMuted, fontSize = 11.sp)
                                                }
                                            }
                                        }
                                    }
                                    if (pair.size == 1) Spacer(Modifier.weight(1f))
                                }
                            }
                        }
                    }
                } else if (activeAlbum != null) {
                    // STORY PAGE
                    val cur = state.currentChapter
                    val completedCount = completedStats.first
                    val totalPct = if (state.chapters.isNotEmpty()) completedCount.toFloat() / state.chapters.size.toFloat() else 0f
                    val totalRemainingEta = formatDurationEstimate(completedStats.second.coerceAtMost(Int.MAX_VALUE.toLong()).toInt(), state.globalSpeed)
                    val curIdx = state.chapters.indexOfFirst { it.id == cur?.id }.coerceAtLeast(0)
                    val quickItems = state.chapters.drop(curIdx).take(6).ifEmpty { state.chapters.take(6) }

                    // Hero Banner
                    item {
                        Box(
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(horizontal = 20.dp, vertical = 6.dp)
                                .height(206.dp)
                                .clip(RoundedCornerShape(22.dp))
                                .clickable { onResumeClick() }
                        ) {
                            AlbumCoverImage(activeAlbum.coverPath, activeAlbum.title, Modifier.fillMaxSize())
                            Box(
                                modifier = Modifier
                                    .fillMaxSize()
                                    .background(Brush.verticalGradient(listOf(Color(0x18000000), Color(0x66000000), Color(0xF0000000))))
                            )
                            Surface(
                                modifier = Modifier.align(Alignment.TopStart).padding(14.dp).clickable { onPreloadNow() },
                                shape = RoundedCornerShape(50),
                                color = Color(0x99000000),
                                border = BorderStroke(0.75.dp, GlassStroke)
                            ) {
                                Text(
                                    text = if (state.isPreloadingActive) "Preloading ${state.preloadedChaptersCount}/10"
                                    else if (state.preloadedChaptersCount > 0) "${state.preloadedChaptersCount} ch cached"
                                    else "Tap to preload",
                                    modifier = Modifier.padding(horizontal = 10.dp, vertical = 4.dp),
                                    color = AccentAmber,
                                    fontSize = 10.5.sp,
                                    fontWeight = FontWeight.SemiBold
                                )
                            }
                            Column(
                                modifier = Modifier.align(Alignment.BottomStart).fillMaxWidth().padding(16.dp),
                                verticalArrangement = Arrangement.spacedBy(10.dp)
                            ) {
                                Row(
                                    modifier = Modifier.fillMaxWidth(),
                                    verticalAlignment = Alignment.Bottom,
                                    horizontalArrangement = Arrangement.spacedBy(12.dp)
                                ) {
                                    Column(modifier = Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(2.dp)) {
                                        Text(activeAlbum.title, color = Color.White, fontSize = 19.sp, fontWeight = FontWeight.ExtraBold, maxLines = 1, overflow = TextOverflow.Ellipsis)
                                        Text(
                                            "$completedCount/${state.chapters.size} done • ${(totalPct * 100).toInt()}% • $totalRemainingEta left",
                                            color = Color(0xFFD4D4DE),
                                            fontSize = 12.sp,
                                            maxLines = 1,
                                            overflow = TextOverflow.Ellipsis
                                        )
                                    }
                                    Surface(
                                        modifier = Modifier.size(46.dp).clickable { onResumeClick() },
                                        shape = CircleShape,
                                        color = Color.White
                                    ) {
                                        Box(contentAlignment = Alignment.Center) {
                                            Icon(if (state.isPlaying) Icons.Rounded.Pause else Icons.Rounded.PlayArrow, contentDescription = "Play", tint = Color.Black, modifier = Modifier.size(26.dp))
                                        }
                                    }
                                }
                                LinearProgressIndicator(
                                    progress = { totalPct },
                                    modifier = Modifier.fillMaxWidth().height(3.dp).clip(RoundedCornerShape(4.dp)),
                                    color = AccentAmber,
                                    trackColor = Color(0x33FFFFFF)
                                )
                            }
                        }
                    }

                    // Action pills row: Glossary | Bookmarks | Update ZIP | Details
                    item {
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .horizontalScroll(rememberScrollState())
                                .padding(horizontal = 20.dp, vertical = 10.dp),
                            horizontalArrangement = Arrangement.spacedBy(8.dp)
                        ) {
                            StoryActionPill(Icons.AutoMirrored.Rounded.MenuBook, "Glossary (${state.glossaryEntries.size})", onOpenTools)
                            StoryActionPill(Icons.Rounded.Bookmarks, "Saved ($activeAlbumBookmarksCount)", onOpenBookmarks)
                            StoryActionPill(Icons.Rounded.Pin, "Jump Ep") { showChapterJumpDialog = true }
                            StoryActionPill(Icons.Rounded.SystemUpdateAlt, "Update ZIP", onUpdateAlbumZip)
                            StoryActionPill(Icons.Rounded.Info, "Details") { showDetailsSheet = true }
                        }
                    }

                    // About This Novel preview
                    item {
                        val descText = activeAlbum.description.ifBlank {
                            "No synopsis yet. Tap to edit title, author, synopsis, or manage story pack files."
                        }
                        Surface(
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(horizontal = 20.dp)
                                .clickable { showDetailsSheet = true },
                            shape = RoundedCornerShape(16.dp),
                            color = Color(0x18FFFFFF),
                            border = BorderStroke(0.75.dp, GlassStroke)
                        ) {
                            Column(modifier = Modifier.padding(14.dp), verticalArrangement = Arrangement.spacedBy(4.dp)) {
                                Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween, verticalAlignment = Alignment.CenterVertically) {
                                    Text("About this novel", color = Color.White, fontSize = 13.sp, fontWeight = FontWeight.Bold)
                                    Text("Manage ›", color = AccentAmber, fontSize = 11.5.sp, fontWeight = FontWeight.SemiBold)
                                }
                                if (activeAlbum.author.isNotBlank()) {
                                    Text(activeAlbum.author, color = AccentAmber.copy(alpha = 0.85f), fontSize = 11.5.sp)
                                }
                                Text(descText, color = TextSecondary, fontSize = 12.5.sp, lineHeight = 18.sp, maxLines = 2, overflow = TextOverflow.Ellipsis)
                            }
                        }
                    }

                    // Quick Pick grid
                    if (quickItems.isNotEmpty() && searchQuery.isEmpty()) {
                        item {
                            SectionHeader("Quick Pick")
                            Column(
                                modifier = Modifier.fillMaxWidth().padding(horizontal = 20.dp),
                                verticalArrangement = Arrangement.spacedBy(8.dp)
                            ) {
                                quickItems.chunked(2).forEach { pair ->
                                    Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                                        pair.forEach { ch ->
                                            val isCurrent = ch.id == cur?.id
                                            Surface(
                                                modifier = Modifier.weight(1f).height(50.dp).clickable { onSelectChapter(ch) },
                                                shape = RoundedCornerShape(10.dp),
                                                color = if (isCurrent) Color(0x36FFFFFF) else Color(0x22FFFFFF),
                                                border = if (isCurrent) BorderStroke(0.75.dp, AccentAmber.copy(alpha = 0.55f)) else null
                                            ) {
                                                Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                                                    AlbumCoverImage(
                                                        activeAlbum.coverPath,
                                                        null,
                                                        Modifier.size(50.dp).clip(RoundedCornerShape(topStart = 10.dp, bottomStart = 10.dp)),
                                                        maxDimPx = 128
                                                    )
                                                    Column(modifier = Modifier.weight(1f).padding(end = 6.dp)) {
                                                        Text("Ep ${ch.number}", color = if (isCurrent) AccentAmber else Color.White, fontSize = 12.sp, fontWeight = FontWeight.Bold, maxLines = 1)
                                                        Text(cleanTitle(ch.title), color = TextSecondary, fontSize = 10.sp, maxLines = 1, overflow = TextOverflow.Ellipsis)
                                                    }
                                                }
                                            }
                                        }
                                        if (pair.size == 1) Spacer(Modifier.weight(1f))
                                    }
                                }
                            }
                        }
                    }

                    // Filter chips + Sort toggle + Jump / Scroll-to-Current
                    item {
                        SectionHeader(
                            title = "All Episodes (${filteredWithSnippets.size})",
                            actionLabel = "⇄ ${state.chapterSortOrder.label}",
                            onAction = {
                                val values = ChapterSortOrder.entries
                                val next = values[(values.indexOf(state.chapterSortOrder) + 1) % values.size]
                                onSetSortOrder(next)
                            }
                        )
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .horizontalScroll(rememberScrollState())
                                .padding(horizontal = 20.dp, vertical = 4.dp),
                            horizontalArrangement = Arrangement.spacedBy(8.dp)
                        ) {
                            if (cur != null) {
                                Surface(
                                    modifier = Modifier.clickable {
                                        val idx = filteredWithSnippets.indexOfFirst { it.first.id == cur.id }
                                        if (idx >= 0) {
                                            scope.launch { storyListState.animateScrollToItem((idx + 6).coerceAtLeast(0)) }
                                        }
                                    },
                                    shape = RoundedCornerShape(50),
                                    color = AccentOrange.copy(alpha = 0.22f),
                                    border = BorderStroke(0.75.dp, AccentAmber.copy(alpha = 0.55f))
                                ) {
                                    Text(
                                        text = "→ Ep ${cur.number}",
                                        modifier = Modifier.padding(horizontal = 12.dp, vertical = 6.dp),
                                        color = AccentAmber,
                                        fontSize = 12.sp,
                                        fontWeight = FontWeight.Bold
                                    )
                                }
                            }
                            listOf(
                                "all" to "All",
                                "unfinished" to "Unfinished",
                                "calm" to "Calm",
                                "tense" to "Tense",
                                "battle" to "Battle",
                                "sad" to "Sad",
                                "mystery" to "Mystery"
                            ).forEach { (key, label) ->
                                val active = moodFilter == key
                                Surface(
                                    modifier = Modifier.clickable { moodFilter = key },
                                    shape = RoundedCornerShape(50),
                                    color = if (active) Color.White else GlassFill,
                                    border = if (active) null else BorderStroke(0.75.dp, GlassStroke)
                                ) {
                                    Text(
                                        text = label,
                                        modifier = Modifier.padding(horizontal = 14.dp, vertical = 6.dp),
                                        color = if (active) Color.Black else TextPrimary,
                                        fontSize = 12.sp,
                                        fontWeight = if (active) FontWeight.Bold else FontWeight.Medium
                                    )
                                }
                            }
                        }
                        Spacer(Modifier.height(6.dp))
                    }

                    items(filteredWithSnippets, key = { it.first.id }) { (ch, snippet) ->
                        var rowMenuOpen by remember(ch.id) { mutableStateOf(false) }
                        val isActive = ch.id == state.currentChapter?.id
                        val doneLine = state.chapterProgress[ch.id] ?: 0
                        val pct = if (ch.lineCount > 0) (doneLine.toFloat() / ch.lineCount.toFloat()).coerceIn(0f, 1f) else 0f
                        val isDone = pct >= 0.98f

                        Column(
                            modifier = Modifier
                                .fillMaxWidth()
                                .background(if (isActive) Color(0x18FFFFFF) else Color.Transparent)
                        ) {
                            Row(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .clickable { onSelectChapter(ch) }
                                    .padding(start = 20.dp, end = 8.dp, top = 11.dp, bottom = 10.dp),
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(12.dp)
                            ) {
                                Box(
                                    modifier = Modifier.size(42.dp).clip(RoundedCornerShape(10.dp)).background(if (isActive) AccentOrange else CardSurface),
                                    contentAlignment = Alignment.Center
                                ) {
                                    if (isActive && state.isPlaying) {
                                        PlayingBars(color = Color.White, maxHeight = 16.dp, barWidth = 3.dp, isPlaying = true)
                                    } else {
                                        Text("${ch.number}", color = if (isActive) Color.White else if (isDone) AccentAmber else TextSecondary, fontWeight = FontWeight.Bold, fontSize = 13.5.sp)
                                    }
                                }
                                Column(modifier = Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(3.dp)) {
                                    Text(cleanTitle(ch.title), color = if (isActive) AccentAmber else TextPrimary, fontSize = 14.5.sp, fontWeight = if (isActive) FontWeight.Bold else FontWeight.Medium, maxLines = 1, overflow = TextOverflow.Ellipsis)
                                    Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                                        MoodDot(ch.dominantBgm)
                                        Text(
                                            text = "Ep ${ch.number} • ${formatDurationEstimate(ch.totalChars, state.globalSpeed)} • ${ch.lineCount} lines" +
                                                if (pct > 0f) " • ${(pct * 100).toInt()}%" else "",
                                            color = TextMuted,
                                            fontSize = 11.5.sp,
                                            maxLines = 1,
                                            overflow = TextOverflow.Ellipsis
                                        )
                                    }
                                    if (!snippet.isNullOrBlank()) {
                                        Text(
                                            text = snippet,
                                            color = AccentAmber.copy(alpha = 0.85f),
                                            fontSize = 11.sp,
                                            maxLines = 1,
                                            overflow = TextOverflow.Ellipsis
                                        )
                                    }
                                }
                                if (isDone) {
                                    Icon(Icons.Rounded.CheckCircle, contentDescription = "Completed", tint = SuccessGreen, modifier = Modifier.size(18.dp))
                                }
                                Box {
                                    IconButton(onClick = { rowMenuOpen = true }, modifier = Modifier.size(32.dp)) {
                                        Icon(Icons.Rounded.MoreVert, contentDescription = "Episode Options", tint = TextMuted, modifier = Modifier.size(18.dp))
                                    }
                                    DropdownMenu(
                                        expanded = rowMenuOpen,
                                        onDismissRequest = { rowMenuOpen = false },
                                        modifier = Modifier.background(CardElevated)
                                    ) {
                                        DropdownMenuItem(
                                            text = { Text("Mark Complete", color = TextPrimary, fontSize = 13.sp) },
                                            leadingIcon = { Icon(Icons.Rounded.CheckCircle, contentDescription = null, tint = SuccessGreen, modifier = Modifier.size(18.dp)) },
                                            onClick = {
                                                rowMenuOpen = false
                                                onMarkChapterCompleted(ch)
                                            }
                                        )
                                        DropdownMenuItem(
                                            text = { Text("Reset Progress", color = TextPrimary, fontSize = 13.sp) },
                                            leadingIcon = { Icon(Icons.Rounded.RestartAlt, contentDescription = null, tint = AccentAmber, modifier = Modifier.size(18.dp)) },
                                            onClick = {
                                                rowMenuOpen = false
                                                onResetChapterProgress(ch)
                                            }
                                        )
                                    }
                                }
                            }
                            if (pct > 0.01f) {
                                LinearProgressIndicator(
                                    progress = { pct },
                                    modifier = Modifier.fillMaxWidth().padding(start = 74.dp, end = 20.dp).height(1.5.dp),
                                    color = if (isDone) SuccessGreen.copy(alpha = 0.65f) else AccentAmber.copy(alpha = 0.65f),
                                    trackColor = Color(0x16FFFFFF)
                                )
                            }
                        }
                    }
                }
            }
        }
    }

    // Novel Details Modal Sheet
    if (showDetailsSheet && activeAlbum != null) {
        ModalBottomSheet(
            onDismissRequest = { showDetailsSheet = false },
            containerColor = DeepSurface,
            dragHandle = { BottomSheetDefaults.DragHandle(color = Color(0x44FFFFFF)) }
        ) {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .verticalScroll(rememberScrollState())
                    .padding(horizontal = 20.dp)
                    .padding(bottom = 32.dp),
                verticalArrangement = Arrangement.spacedBy(12.dp)
            ) {
                Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(14.dp)) {
                    AlbumCoverImage(activeAlbum.coverPath, activeAlbum.title, Modifier.size(68.dp).clip(RoundedCornerShape(14.dp)))
                    Column(modifier = Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(2.dp)) {
                        Text(activeAlbum.title, color = Color.White, fontSize = 18.sp, fontWeight = FontWeight.ExtraBold)
                        if (activeAlbum.author.isNotBlank()) {
                            Text(activeAlbum.author, color = AccentAmber, fontSize = 12.5.sp)
                        }
                    }
                    IconButton(onClick = {
                        showDetailsSheet = false
                        showEditMetaDialog = true
                    }) {
                        Icon(Icons.Rounded.Edit, contentDescription = "Edit Info", tint = AccentAmber)
                    }
                }

                if (activeAlbum.description.isNotBlank()) {
                    Text(activeAlbum.description, color = TextSecondary, fontSize = 13.5.sp, lineHeight = 20.sp)
                }

                HorizontalDivider(color = Color(0x18FFFFFF))

                val completedCount = completedStats.first
                val remEta = formatDurationEstimate(completedStats.second.coerceAtMost(Int.MAX_VALUE.toLong()).toInt(), state.globalSpeed)
                DetailRow("Episodes", "${activeAlbum.chapterCount}")
                DetailRow("Completed", "$completedCount / ${state.chapters.size} episodes")
                DetailRow("Time Left", remEta)
                DetailRow("Glossary Terms", "${state.glossaryEntries.size} lore • ${state.glossaryRules.size} rules")
                DetailRow("Bookmarks", "$activeAlbumBookmarksCount saved")
                DetailRow("BGM Groups", activeAlbum.bgmGroups.entries.joinToString { "${it.key} (${it.value})" }.ifBlank { "None" })
                DetailRow("SFX Cues", activeAlbum.sfxCues.joinToString().ifBlank { "None" })

                Spacer(Modifier.height(4.dp))

                Button(
                    onClick = {
                        showDetailsSheet = false
                        onUpdateAlbumZip()
                    },
                    modifier = Modifier.fillMaxWidth().height(46.dp),
                    shape = RoundedCornerShape(50),
                    colors = ButtonDefaults.buttonColors(containerColor = AccentOrange, contentColor = Color.White)
                ) {
                    Icon(Icons.Rounded.SystemUpdateAlt, contentDescription = null, tint = Color.White, modifier = Modifier.size(18.dp))
                    Spacer(Modifier.width(8.dp))
                    Text("Update Pack (.zip)", color = Color.White, fontWeight = FontWeight.Bold)
                }

                Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                    Button(
                        onClick = {
                            showDetailsSheet = false
                            onAddFilesToAlbum()
                        },
                        modifier = Modifier.weight(1f).height(44.dp),
                        shape = RoundedCornerShape(50),
                        colors = ButtonDefaults.buttonColors(containerColor = Color.White, contentColor = Color.Black)
                    ) {
                        Text("+ Add Files", color = Color.Black, fontSize = 12.5.sp, fontWeight = FontWeight.Bold)
                    }
                    OutlinedButton(
                        onClick = {
                            showDetailsSheet = false
                            onPickAlbumCover()
                        },
                        modifier = Modifier.weight(1f).height(44.dp),
                        shape = RoundedCornerShape(50),
                        border = BorderStroke(1.dp, GlassStroke)
                    ) {
                        Text("Change Cover", color = TextPrimary, fontSize = 12.5.sp)
                    }
                }

                OutlinedButton(
                    onClick = {
                        showDetailsSheet = false
                        confirmDeleteAlbum = activeAlbum
                    },
                    modifier = Modifier.fillMaxWidth().height(42.dp),
                    shape = RoundedCornerShape(50),
                    border = BorderStroke(1.dp, MoodBattle.copy(alpha = 0.5f))
                ) {
                    Text("Remove Novel", color = MoodBattle, fontSize = 12.5.sp)
                }
            }
        }
    }

    // Jump to Episode dialog (handy for 700+ episode novels!)
    if (showChapterJumpDialog && state.chapters.isNotEmpty()) {
        var epInput by remember { mutableStateOf("${state.currentChapter?.number ?: 1}") }
        AlertDialog(
            onDismissRequest = { showChapterJumpDialog = false },
            containerColor = DeepSurface,
            title = { Text("Jump to Episode", color = TextPrimary, fontWeight = FontWeight.Bold) },
            text = {
                OutlinedTextField(
                    value = epInput,
                    onValueChange = { epInput = it.filter { c -> c.isDigit() } },
                    singleLine = true,
                    label = { Text("Episode number (${state.chapters.minOf { it.number }} – ${state.chapters.maxOf { it.number }})") },
                    keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
                    modifier = Modifier.fillMaxWidth()
                )
            },
            confirmButton = {
                Button(
                    onClick = {
                        val num = epInput.toIntOrNull()
                        val target = if (num != null) state.chapters.firstOrNull { it.number == num } else null
                        if (target != null) {
                            onSelectChapter(target)
                        }
                        showChapterJumpDialog = false
                    },
                    colors = ButtonDefaults.buttonColors(containerColor = AccentOrange, contentColor = Color.White)
                ) { Text("Open") }
            },
            dismissButton = {
                TextButton(onClick = { showChapterJumpDialog = false }) { Text("Cancel", color = TextSecondary) }
            }
        )
    }

    // Edit Novel Metadata Dialog
    if (showEditMetaDialog && activeAlbum != null) {
        var title by remember(activeAlbum.id) { mutableStateOf(activeAlbum.title) }
        var author by remember(activeAlbum.id) { mutableStateOf(activeAlbum.author) }
        var description by remember(activeAlbum.id) { mutableStateOf(activeAlbum.description) }
        AlertDialog(
            onDismissRequest = { showEditMetaDialog = false },
            containerColor = DeepSurface,
            title = { Text("Edit Novel Details", color = TextPrimary, fontWeight = FontWeight.Bold) },
            text = {
                Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    OutlinedTextField(value = title, onValueChange = { title = it }, singleLine = true, label = { Text("Title") }, modifier = Modifier.fillMaxWidth())
                    OutlinedTextField(value = author, onValueChange = { author = it }, singleLine = true, label = { Text("Author") }, modifier = Modifier.fillMaxWidth())
                    OutlinedTextField(value = description, onValueChange = { description = it }, label = { Text("Synopsis") }, minLines = 3, maxLines = 6, modifier = Modifier.fillMaxWidth())
                }
            },
            confirmButton = {
                Button(
                    onClick = {
                        onUpdateAlbumMeta(title, author, description)
                        showEditMetaDialog = false
                    },
                    colors = ButtonDefaults.buttonColors(containerColor = AccentOrange, contentColor = Color.White)
                ) { Text("Save") }
            },
            dismissButton = {
                TextButton(onClick = { showEditMetaDialog = false }) { Text("Cancel", color = TextSecondary) }
            }
        )
    }

    // Delete Novel Confirmation Dialog
    confirmDeleteAlbum?.let { album ->
        AlertDialog(
            onDismissRequest = { confirmDeleteAlbum = null },
            containerColor = DeepSurface,
            title = { Text("Remove Novel?", color = TextPrimary, fontWeight = FontWeight.Bold) },
            text = { Text("Permanently remove \"${album.title}\" and its imported chapters, BGM, SFX, and glossary from this device?", color = TextSecondary) },
            confirmButton = {
                Button(
                    onClick = {
                        confirmDeleteAlbum = null
                        showStoryPage = false
                        onDeleteAlbum(album)
                    },
                    colors = ButtonDefaults.buttonColors(containerColor = MoodBattle, contentColor = Color.White)
                ) { Text("Remove") }
            },
            dismissButton = {
                TextButton(onClick = { confirmDeleteAlbum = null }) { Text("Cancel", color = TextSecondary) }
            }
        )
    }
}

@Composable
private fun HomeQuickChip(
    icon: ImageVector,
    label: String,
    badge: String?,
    modifier: Modifier = Modifier,
    onClick: () -> Unit
) {
    Surface(
        modifier = modifier.height(48.dp).clickable { onClick() },
        shape = RoundedCornerShape(14.dp),
        color = CardSurface,
        border = BorderStroke(0.75.dp, GlassStroke)
    ) {
        Row(
            modifier = Modifier.padding(horizontal = 12.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            Icon(icon, contentDescription = null, tint = AccentAmber, modifier = Modifier.size(18.dp))
            Text(label, color = TextPrimary, fontSize = 13.sp, fontWeight = FontWeight.SemiBold, modifier = Modifier.weight(1f))
            if (!badge.isNullOrBlank()) {
                Surface(shape = RoundedCornerShape(50), color = AccentOrange.copy(alpha = 0.22f)) {
                    Text(badge, color = AccentAmber, fontSize = 10.sp, fontWeight = FontWeight.Bold, modifier = Modifier.padding(horizontal = 6.dp, vertical = 2.dp))
                }
            }
        }
    }
}

@Composable
private fun StoryActionPill(
    icon: ImageVector,
    label: String,
    onClick: () -> Unit
) {
    Surface(
        modifier = Modifier.clickable { onClick() },
        shape = RoundedCornerShape(50),
        color = CardSurface,
        border = BorderStroke(0.75.dp, GlassStroke)
    ) {
        Row(
            modifier = Modifier.padding(horizontal = 12.dp, vertical = 7.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(6.dp)
        ) {
            Icon(icon, contentDescription = null, tint = AccentAmber, modifier = Modifier.size(15.dp))
            Text(label, color = TextPrimary, fontSize = 11.5.sp, fontWeight = FontWeight.SemiBold)
        }
    }
}

@Composable
private fun SectionHeader(title: String, actionLabel: String? = null, onAction: (() -> Unit)? = null) {
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .padding(start = 20.dp, end = 16.dp, top = 18.dp, bottom = 10.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.SpaceBetween
    ) {
        Text(title, color = TextPrimary, fontSize = 17.sp, fontWeight = FontWeight.ExtraBold, letterSpacing = (-0.2).sp)
        if (actionLabel != null && onAction != null) {
            Text(
                actionLabel,
                color = AccentAmber,
                fontSize = 12.sp,
                fontWeight = FontWeight.SemiBold,
                modifier = Modifier.clickable { onAction() }.padding(horizontal = 6.dp, vertical = 2.dp)
            )
        }
    }
}

private fun cleanTitle(raw: String): String {
    return raw.replace(Regex("""^(अध्याय|Ep|Episode|Chapter)\s*\d+\s*[:\-–—]?\s*""", RegexOption.IGNORE_CASE), "").ifBlank { raw }
}

@Composable
private fun GlassCircleButton(
    icon: ImageVector,
    contentDescription: String,
    onClick: () -> Unit
) {
    Surface(
        modifier = Modifier.size(38.dp).clickable { onClick() },
        shape = CircleShape,
        color = GlassFill,
        border = BorderStroke(0.75.dp, GlassStroke)
    ) {
        Box(contentAlignment = Alignment.Center) {
            Icon(icon, contentDescription = contentDescription, tint = TextPrimary, modifier = Modifier.size(19.dp))
        }
    }
}

@Composable
private fun DetailRow(label: String, value: String) {
    Row(
        modifier = Modifier.fillMaxWidth(),
        verticalAlignment = Alignment.Top,
        horizontalArrangement = Arrangement.spacedBy(16.dp)
    ) {
        Text(label, color = TextMuted, fontSize = 13.sp, modifier = Modifier.width(108.dp))
        Text(
            text = value,
            color = TextPrimary,
            fontSize = 13.sp,
            fontWeight = FontWeight.Medium,
            textAlign = TextAlign.End,
            maxLines = 3,
            overflow = TextOverflow.Ellipsis,
            modifier = Modifier.weight(1f)
        )
    }
}

@Composable
private fun MoodDot(mood: String) {
    Box(modifier = Modifier.size(6.dp).clip(CircleShape).background(moodColorFor(mood)))
}

@Composable
fun MoodPill(mood: String) {
    val color = moodColorFor(mood)
    Surface(
        shape = RoundedCornerShape(50),
        color = color.copy(alpha = 0.16f),
        border = BorderStroke(0.75.dp, color.copy(alpha = 0.45f))
    ) {
        Text(
            text = mood.uppercase(),
            modifier = Modifier.padding(horizontal = 9.dp, vertical = 3.dp),
            color = color,
            fontSize = 10.sp,
            fontWeight = FontWeight.Bold,
            letterSpacing = 0.5.sp
        )
    }
}
