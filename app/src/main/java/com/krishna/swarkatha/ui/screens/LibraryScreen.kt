package com.krishna.swarkatha.ui.screens

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.ExperimentalFoundationApi
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.combinedClickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.grid.GridCells
import androidx.compose.foundation.lazy.grid.GridItemSpan
import androidx.compose.foundation.lazy.grid.LazyVerticalGrid
import androidx.compose.foundation.lazy.grid.items
import androidx.compose.foundation.lazy.LazyListState
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardOptions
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
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.krishna.swarkatha.data.AlbumPack
import com.krishna.swarkatha.data.Chapter
import com.krishna.swarkatha.data.ChapterSortOrder
import com.krishna.swarkatha.data.HomeSortOrder
import com.krishna.swarkatha.data.PlayerUiState
import com.krishna.swarkatha.ui.components.AlbumCoverImage
import com.krishna.swarkatha.ui.components.CleanSearchField
import com.krishna.swarkatha.ui.components.PlayingBars
import com.krishna.swarkatha.ui.components.formatDurationEstimate
import com.krishna.swarkatha.ui.theme.*
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import java.util.Calendar
import kotlin.math.roundToInt

/**
 * Ultra-clean Home screen: Greeting + Import + Settings, Jump Back In card,
 * and a 2-column Novels grid with subtle progress bars and long-press/menu actions.
 * Glossary intentionally lives on a dedicated page (never cluttering Home).
 */
@OptIn(ExperimentalFoundationApi::class)
@Composable
fun HomeScreen(
    state: PlayerUiState,
    onImportNewPack: () -> Unit,
    onOpenSettings: () -> Unit,
    onSetHomeSort: (HomeSortOrder) -> Unit,
    onOpenNovel: (AlbumPack) -> Unit,
    onOpenNovelDetails: (AlbumPack) -> Unit,
    onUpdateAlbumZip: (AlbumPack) -> Unit,
    onDeleteAlbum: (AlbumPack) -> Unit,
    onResumePlayer: () -> Unit
) {
    val activeAlbum = state.selectedAlbum
    val currentCh = state.currentChapter
    var confirmDeleteAlbum by remember { mutableStateOf<AlbumPack?>(null) }
    var sortMenuExpanded by remember { mutableStateOf(false) }

    val sortedAlbums = remember(state.albums, state.homeSortOrder, state.albumProgressPct) {
        when (state.homeSortOrder) {
            HomeSortOrder.RECENT -> state.albums
            HomeSortOrder.TITLE -> state.albums.sortedBy { it.title.lowercase() }
            HomeSortOrder.CHAPTERS -> state.albums.sortedByDescending { it.chapterCount }
            HomeSortOrder.PROGRESS -> state.albums.sortedByDescending { state.albumProgressPct[it.id] ?: 0f }
        }
    }

    val greeting = remember {
        when (Calendar.getInstance().get(Calendar.HOUR_OF_DAY)) {
            in 5..11 -> "Good morning, Krishna"
            in 12..16 -> "Good afternoon, Krishna"
            in 17..21 -> "Good evening, Krishna"
            else -> "Late night, Krishna"
        }
    }

    Box(
        modifier = Modifier
            .fillMaxSize()
            .background(
                Brush.verticalGradient(
                    colors = listOf(PurpleGlowMid.copy(alpha = 0.85f), ObsidianBg, ObsidianBg)
                )
            )
    ) {
        LazyVerticalGrid(
            columns = GridCells.Fixed(2),
            modifier = Modifier.fillMaxSize(),
            contentPadding = PaddingValues(
                start = 16.dp,
                end = 16.dp,
                top = 12.dp,
                bottom = if (currentCh != null) 108.dp else 32.dp
            ),
            horizontalArrangement = Arrangement.spacedBy(12.dp),
            verticalArrangement = Arrangement.spacedBy(14.dp)
        ) {
            // Top Header
            item(span = { GridItemSpan(2) }) {
                Row(
                    modifier = Modifier.fillMaxWidth().padding(bottom = 4.dp),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Column(modifier = Modifier.weight(1f)) {
                        Text(
                            text = greeting,
                            color = AccentAmber,
                            fontSize = 12.sp,
                            fontWeight = FontWeight.SemiBold,
                            letterSpacing = 0.3.sp
                        )
                        Text(
                            text = "SwarKatha",
                            color = TextPrimary,
                            fontSize = 26.sp,
                            fontWeight = FontWeight.ExtraBold,
                            letterSpacing = (-0.5).sp
                        )
                    }
                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalAlignment = Alignment.CenterVertically) {
                        GlassCircleButton(
                            icon = Icons.Rounded.Add,
                            contentDescription = "Import Pack",
                            onClick = onImportNewPack
                        )
                        GlassCircleButton(
                            icon = Icons.Rounded.Settings,
                            contentDescription = "Settings",
                            onClick = onOpenSettings
                        )
                    }
                }
            }

            if (state.isImporting) {
                item(span = { GridItemSpan(2) }) {
                    LinearProgressIndicator(
                        modifier = Modifier.fillMaxWidth().height(3.dp).clip(RoundedCornerShape(50)),
                        color = AccentAmber,
                        trackColor = GlassStroke
                    )
                }
            }

            // Jump Back In card
            if (activeAlbum != null && currentCh != null) {
                item(span = { GridItemSpan(2) }) {
                    val lineProg = if (currentCh.lineCount > 0) {
                        (state.currentLineIndex.toFloat() / currentCh.lineCount.toFloat()).coerceIn(0f, 1f)
                    } else 0f
                    Surface(
                        shape = RoundedCornerShape(20.dp),
                        color = CardSurface,
                        border = BorderStroke(0.75.dp, GlassStroke),
                        modifier = Modifier.fillMaxWidth().clickable { onResumePlayer() }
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
                                    modifier = Modifier.size(60.dp).clip(RoundedCornerShape(14.dp)),
                                    maxDimPx = 180
                                )
                                Column(modifier = Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(2.dp)) {
                                    Text(
                                        text = "JUMP BACK IN",
                                        color = AccentAmber,
                                        fontSize = 9.5.sp,
                                        fontWeight = FontWeight.Bold,
                                        letterSpacing = 0.9.sp
                                    )
                                    Text(
                                        text = activeAlbum.title,
                                        color = TextPrimary,
                                        fontSize = 15.sp,
                                        fontWeight = FontWeight.Bold,
                                        maxLines = 1,
                                        overflow = TextOverflow.Ellipsis
                                    )
                                    Text(
                                        text = "Ep ${currentCh.number} • Line ${state.currentLineIndex + 1}/${currentCh.lineCount}",
                                        color = TextSecondary,
                                        fontSize = 11.5.sp,
                                        maxLines = 1,
                                        overflow = TextOverflow.Ellipsis
                                    )
                                }
                                Surface(
                                    shape = CircleShape,
                                    color = AccentOrange,
                                    modifier = Modifier.size(40.dp)
                                ) {
                                    Box(contentAlignment = Alignment.Center) {
                                        if (state.readerModeEnabled) {
                                            Icon(Icons.Rounded.AutoStories, contentDescription = "Read", tint = Color.White, modifier = Modifier.size(20.dp))
                                        } else if (state.isPlaying) {
                                            PlayingBars(color = Color.White, maxHeight = 14.dp, barWidth = 2.5.dp, isPlaying = true)
                                        } else {
                                            Icon(Icons.Rounded.PlayArrow, contentDescription = "Resume", tint = Color.White, modifier = Modifier.size(22.dp))
                                        }
                                    }
                                }
                            }
                            LinearProgressIndicator(
                                progress = { lineProg },
                                modifier = Modifier.fillMaxWidth().height(3.dp),
                                color = AccentAmber,
                                trackColor = GlassStroke
                            )
                        }
                    }
                }
            }

            // Section Title + Compact Sort Icon
            item(span = { GridItemSpan(2) }) {
                Row(
                    modifier = Modifier.fillMaxWidth().padding(top = 6.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.SpaceBetween
                ) {
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        Text("Your Novels", color = TextPrimary, fontSize = 18.sp, fontWeight = FontWeight.ExtraBold)
                        Text("${state.albums.size}", color = TextMuted, fontSize = 13.sp, fontWeight = FontWeight.SemiBold)
                    }
                    if (state.albums.size > 1) {
                        Box {
                            Row(
                                modifier = Modifier
                                    .clip(RoundedCornerShape(50))
                                    .clickable { sortMenuExpanded = true }
                                    .padding(horizontal = 8.dp, vertical = 4.dp),
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(4.dp)
                            ) {
                                Text(
                                    state.homeSortOrder.label,
                                    color = AccentAmber,
                                    fontSize = 11.5.sp,
                                    fontWeight = FontWeight.SemiBold
                                )
                                Icon(
                                    Icons.Rounded.Sort,
                                    contentDescription = "Sort novels",
                                    tint = AccentAmber,
                                    modifier = Modifier.size(18.dp)
                                )
                            }
                            DropdownMenu(
                                expanded = sortMenuExpanded,
                                onDismissRequest = { sortMenuExpanded = false },
                                modifier = Modifier.background(CardElevated)
                            ) {
                                HomeSortOrder.entries.forEach { order ->
                                    val active = state.homeSortOrder == order
                                    DropdownMenuItem(
                                        text = {
                                            Text(
                                                order.label,
                                                color = if (active) AccentAmber else TextPrimary,
                                                fontWeight = if (active) FontWeight.Bold else FontWeight.Normal
                                            )
                                        },
                                        trailingIcon = if (active) {
                                            { Icon(Icons.Rounded.Check, contentDescription = null, tint = AccentAmber, modifier = Modifier.size(16.dp)) }
                                        } else null,
                                        onClick = {
                                            sortMenuExpanded = false
                                            onSetHomeSort(order)
                                        }
                                    )
                                }
                            }
                        }
                    }
                }
            }

            if (state.isLoadingAlbums) {
                item(span = { GridItemSpan(2) }) {
                    Box(
                        modifier = Modifier.fillMaxWidth().padding(vertical = 48.dp),
                        contentAlignment = Alignment.Center
                    ) {
                        Column(
                            horizontalAlignment = Alignment.CenterHorizontally,
                            verticalArrangement = Arrangement.spacedBy(12.dp)
                        ) {
                            CircularProgressIndicator(color = AccentAmber, strokeWidth = 2.5.dp, modifier = Modifier.size(30.dp))
                            Text("Loading library…", color = TextSecondary, fontSize = 13.sp)
                        }
                    }
                }
            } else if (sortedAlbums.isEmpty()) {
                item(span = { GridItemSpan(2) }) {
                    Surface(
                        shape = RoundedCornerShape(22.dp),
                        color = CardSurface,
                        border = BorderStroke(0.75.dp, GlassStroke),
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        Column(
                            modifier = Modifier.padding(28.dp),
                            horizontalAlignment = Alignment.CenterHorizontally,
                            verticalArrangement = Arrangement.spacedBy(10.dp)
                        ) {
                            Icon(Icons.Rounded.LibraryBooks, contentDescription = null, tint = AccentAmber, modifier = Modifier.size(44.dp))
                            Text("Your shelf is empty", color = TextPrimary, fontSize = 17.sp, fontWeight = FontWeight.Bold)
                            Text(
                                "Import a novel .zip pack or ch_XXX.json files to start listening with multi-voice Hindi TTS.",
                                color = TextSecondary,
                                fontSize = 12.5.sp,
                                lineHeight = 18.sp
                            )
                            Button(
                                onClick = onImportNewPack,
                                shape = RoundedCornerShape(14.dp),
                                colors = ButtonDefaults.buttonColors(containerColor = AccentOrange, contentColor = Color.White)
                            ) {
                                Icon(Icons.Rounded.Add, contentDescription = null, modifier = Modifier.size(18.dp))
                                Spacer(Modifier.width(6.dp))
                                Text("Import Novel Pack", fontWeight = FontWeight.Bold)
                            }
                        }
                    }
                }
            } else {
                items(sortedAlbums, key = { it.id }) { album ->
                    val pct = (state.albumProgressPct[album.id] ?: 0f).coerceIn(0f, 1f)
                    val isActive = album.id == state.selectedAlbumId
                    var menuExpanded by remember { mutableStateOf(false) }

                    Box {
                        Surface(
                            shape = RoundedCornerShape(18.dp),
                            color = CardSurface,
                            border = BorderStroke(0.75.dp, if (isActive) AccentAmber.copy(alpha = 0.5f) else GlassStroke),
                            modifier = Modifier
                                .fillMaxWidth()
                                .combinedClickable(
                                    onClick = { onOpenNovel(album) },
                                    onLongClick = { menuExpanded = true }
                                )
                        ) {
                            Column {
                                Box(
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .aspectRatio(0.95f)
                                ) {
                                    AlbumCoverImage(
                                        coverPath = album.coverPath,
                                        contentDescription = album.title,
                                        modifier = Modifier.fillMaxSize(),
                                        maxDimPx = 360
                                    )
                                    Box(
                                        modifier = Modifier
                                            .fillMaxWidth()
                                            .height(48.dp)
                                            .align(Alignment.BottomCenter)
                                            .background(Brush.verticalGradient(listOf(Color.Transparent, Color(0xBB000000))))
                                    )
                                    // Subtle top-right overflow button
                                    Surface(
                                        shape = CircleShape,
                                        color = Color(0x88000000),
                                        modifier = Modifier
                                            .align(Alignment.TopEnd)
                                            .padding(8.dp)
                                            .size(28.dp)
                                            .clickable { menuExpanded = true }
                                    ) {
                                        Box(contentAlignment = Alignment.Center) {
                                            Icon(Icons.Rounded.MoreVert, contentDescription = "Options", tint = Color.White, modifier = Modifier.size(16.dp))
                                        }
                                    }
                                    // Progress bar along bottom edge of cover
                                    if (pct > 0f) {
                                        LinearProgressIndicator(
                                            progress = { pct },
                                            modifier = Modifier
                                                .fillMaxWidth()
                                                .height(3.dp)
                                                .align(Alignment.BottomCenter),
                                            color = AccentAmber,
                                            trackColor = Color(0x44FFFFFF)
                                        )
                                    }
                                }
                                Column(
                                    modifier = Modifier.padding(horizontal = 11.dp, vertical = 10.dp),
                                    verticalArrangement = Arrangement.spacedBy(2.dp)
                                ) {
                                    Text(
                                        text = album.title,
                                        color = TextPrimary,
                                        fontSize = 13.5.sp,
                                        fontWeight = FontWeight.Bold,
                                        maxLines = 1,
                                        overflow = TextOverflow.Ellipsis
                                    )
                                    Text(
                                        text = "${album.chapterCount} ep" + if (pct > 0f) " • ${(pct * 100).roundToInt()}%" else "",
                                        color = if (isActive) AccentAmber else TextMuted,
                                        fontSize = 11.sp,
                                        maxLines = 1
                                    )
                                }
                            }
                        }

                        DropdownMenu(
                            expanded = menuExpanded,
                            onDismissRequest = { menuExpanded = false },
                            modifier = Modifier.background(CardElevated)
                        ) {
                            DropdownMenuItem(
                                text = { Text("Open", color = TextPrimary) },
                                leadingIcon = { Icon(Icons.Rounded.PlayArrow, contentDescription = null, tint = AccentAmber, modifier = Modifier.size(18.dp)) },
                                onClick = { menuExpanded = false; onOpenNovel(album) }
                            )
                            DropdownMenuItem(
                                text = { Text("Novel Details", color = TextPrimary) },
                                leadingIcon = { Icon(Icons.Rounded.Info, contentDescription = null, tint = TextSecondary, modifier = Modifier.size(18.dp)) },
                                onClick = { menuExpanded = false; onOpenNovelDetails(album) }
                            )
                            DropdownMenuItem(
                                text = { Text("Update ZIP", color = TextPrimary) },
                                leadingIcon = { Icon(Icons.Rounded.SystemUpdateAlt, contentDescription = null, tint = TextSecondary, modifier = Modifier.size(18.dp)) },
                                onClick = { menuExpanded = false; onUpdateAlbumZip(album) }
                            )
                            HorizontalDivider(color = GlassStroke)
                            DropdownMenuItem(
                                text = { Text("Remove", color = MoodBattle) },
                                leadingIcon = { Icon(Icons.Rounded.DeleteOutline, contentDescription = null, tint = MoodBattle, modifier = Modifier.size(18.dp)) },
                                onClick = { menuExpanded = false; confirmDeleteAlbum = album }
                            )
                        }
                    }
                }
            }
        }
    }

    confirmDeleteAlbum?.let { album ->
        AlertDialog(
            onDismissRequest = { confirmDeleteAlbum = null },
            containerColor = DeepSurface,
            title = { Text("Remove Novel?", color = TextPrimary, fontWeight = FontWeight.Bold) },
            text = { Text("Delete \"${album.title}\" and all its imported files?", color = TextSecondary) },
            confirmButton = {
                Button(
                    onClick = {
                        onDeleteAlbum(album)
                        confirmDeleteAlbum = null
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

/**
 * Clean Novel Detail & Episode List page:
 * Minimal top bar with Search + Overflow menu (respecting Hide Glossary toggle),
 * Hero banner, Continue + Next 3 mini-cards, Mood/Sort/Jump Ep bar, and episode list.
 */
@Composable
fun NovelScreen(
    state: PlayerUiState,
    listState: LazyListState = rememberLazyListState(),
    onBack: () -> Unit,
    onSearchChange: (String) -> Unit,
    onSelectChapter: (Chapter) -> Unit,
    onMarkChapterCompleted: (Chapter) -> Unit,
    onResetChapterProgress: (Chapter) -> Unit,
    onSetSortOrder: (ChapterSortOrder) -> Unit,
    onOpenReader: () -> Unit,
    onOpenGlossary: () -> Unit,
    onOpenDetails: () -> Unit,
    onUpdateAlbumZip: () -> Unit,
    onResumeClick: () -> Unit
) {
    val album = state.selectedAlbum
    val scope = rememberCoroutineScope()
    var moodFilter by remember(state.selectedAlbumId) { mutableStateOf("all") }
    var searchExpanded by remember { mutableStateOf(false) }
    var showOverflowMenu by remember { mutableStateOf(false) }
    var showJumpDialog by remember { mutableStateOf(false) }

    val searchQuery = state.searchQuery.trim()
    var debouncedSearch by remember { mutableStateOf(searchQuery) }
    LaunchedEffect(searchQuery) {
        if (searchQuery.isEmpty()) debouncedSearch = ""
        else {
            delay(180L)
            debouncedSearch = searchQuery
        }
    }

    val filteredWithSnippets by produceState(
        initialValue = emptyList<Pair<Chapter, String?>>(),
        key1 = state.chapters,
        key2 = debouncedSearch to moodFilter,
        key3 = state.chapterProgress to state.chapterSortOrder
    ) {
        value = withContext(Dispatchers.Default) {
            val q = debouncedSearch.trim()
            val base = state.chapters.mapNotNull { ch ->
                val moodOk = moodFilter == "all" || ch.dominantBgm.equals(moodFilter, ignoreCase = true)
                if (!moodOk) return@mapNotNull null
                if (q.isEmpty()) return@mapNotNull ch to null
                val titleHit = ch.title.contains(q, ignoreCase = true) || ch.number.toString().contains(q)
                if (titleHit) return@mapNotNull ch to null
                val lineHit = ch.lines.firstOrNull { it.text.contains(q, ignoreCase = true) }?.text
                if (lineHit != null) ch to lineHit else null
            }
            when (state.chapterSortOrder) {
                ChapterSortOrder.NUMBER_ASC -> base.sortedBy { it.first.number }
                ChapterSortOrder.NUMBER_DESC -> base.sortedByDescending { it.first.number }
                ChapterSortOrder.UNFINISHED_FIRST -> base.sortedWith(
                    compareBy<Pair<Chapter, String?>> { (ch, _) ->
                        ch.lineCount > 0 && (state.chapterProgress[ch.id] ?: 0) >= ch.lineCount - 1
                    }.thenBy { it.first.number }
                )
            }
        }
    }

    val completedCount = remember(state.chapters, state.chapterProgress) {
        state.chapters.count { ch -> ch.lineCount > 0 && (state.chapterProgress[ch.id] ?: 0) >= ch.lineCount - 1 }
    }
    val overallPct = if (state.chapters.isNotEmpty()) (completedCount.toFloat() / state.chapters.size.toFloat()).coerceIn(0f, 1f) else 0f
    val totalRemainingChars = remember(state.chapters, state.chapterProgress) {
        state.chapters.sumOf { ch ->
            val saved = (state.chapterProgress[ch.id] ?: 0).coerceIn(0, ch.lineCount)
            if (saved >= ch.lineCount - 1) 0 else ch.lines.drop(saved).sumOf { it.text.length }
        }
    }
    val curChIdx = state.chapters.indexOfFirst { it.id == state.currentChapterId }
    val continueAndNext = remember(state.chapters, curChIdx) {
        if (state.chapters.size <= 1) emptyList()
        else {
            val start = curChIdx.coerceAtLeast(0)
            state.chapters.drop(start).take(4)
        }
    }

    Box(modifier = Modifier.fillMaxSize().background(ObsidianBg)) {
        // Soft blurred header backdrop
        if (album?.coverPath != null) {
            AlbumCoverImage(
                coverPath = album.coverPath,
                contentDescription = null,
                modifier = Modifier.fillMaxWidth().height(260.dp).blur(64.dp),
                maxDimPx = 140
            )
            Box(
                modifier = Modifier.fillMaxWidth().height(270.dp).background(
                    Brush.verticalGradient(
                        listOf(
                            ObsidianBg.copy(alpha = if (IsDarkAppTheme) 0.45f else 0.74f),
                            ObsidianBg.copy(alpha = if (IsDarkAppTheme) 0.76f else 0.90f),
                            ObsidianBg
                        )
                    )
                )
            )
        }

        LazyColumn(
            state = listState,
            modifier = Modifier.fillMaxSize(),
            contentPadding = PaddingValues(bottom = if (state.currentChapter != null) 108.dp else 32.dp)
        ) {
            // Minimal Top Bar
            item {
                Row(
                    modifier = Modifier.fillMaxWidth().padding(horizontal = 8.dp, vertical = 10.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(4.dp)
                ) {
                    IconButton(onClick = onBack) {
                        Icon(Icons.AutoMirrored.Rounded.ArrowBack, contentDescription = "Back", tint = TextPrimary)
                    }
                    Text(
                        text = album?.title ?: "Novel",
                        color = TextPrimary,
                        fontSize = 18.sp,
                        fontWeight = FontWeight.ExtraBold,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                        modifier = Modifier.weight(1f)
                    )
                    IconButton(onClick = {
                        searchExpanded = !searchExpanded
                        if (!searchExpanded) onSearchChange("")
                    }) {
                        Icon(Icons.Rounded.Search, contentDescription = "Search Episodes", tint = TextPrimary)
                    }
                    Box {
                        IconButton(onClick = { showOverflowMenu = true }) {
                            Icon(Icons.Rounded.MoreVert, contentDescription = "More", tint = TextPrimary)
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
                                text = { Text("Novel Details", color = TextPrimary) },
                                leadingIcon = { Icon(Icons.Rounded.Info, contentDescription = null, tint = TextSecondary, modifier = Modifier.size(18.dp)) },
                                onClick = { showOverflowMenu = false; onOpenDetails() }
                            )
                            HorizontalDivider(color = GlassStroke)
                            DropdownMenuItem(
                                text = { Text("Update ZIP", color = TextPrimary) },
                                leadingIcon = { Icon(Icons.Rounded.SystemUpdateAlt, contentDescription = null, tint = AccentAmber, modifier = Modifier.size(18.dp)) },
                                onClick = { showOverflowMenu = false; onUpdateAlbumZip() }
                            )
                        }
                    }
                }
            }

            // Expandable Search Bar (unclipped)
            item {
                AnimatedVisibility(visible = searchExpanded) {
                    CleanSearchField(
                        value = state.searchQuery,
                        onValueChange = onSearchChange,
                        placeholder = "Search episodes or script lines...",
                        modifier = Modifier.padding(horizontal = 16.dp, vertical = 4.dp)
                    )
                }
            }

            // Clean Hero Card
            item {
                Surface(
                    shape = RoundedCornerShape(22.dp),
                    color = CardSurface.copy(alpha = 0.94f),
                    border = BorderStroke(0.75.dp, GlassStroke),
                    modifier = Modifier.fillMaxWidth().padding(horizontal = 16.dp, vertical = 8.dp)
                ) {
                    Column(modifier = Modifier.padding(14.dp), verticalArrangement = Arrangement.spacedBy(12.dp)) {
                        Row(horizontalArrangement = Arrangement.spacedBy(12.dp), verticalAlignment = Alignment.CenterVertically) {
                            AlbumCoverImage(
                                coverPath = album?.coverPath,
                                contentDescription = album?.title,
                                modifier = Modifier.size(76.dp).clip(RoundedCornerShape(16.dp)),
                                maxDimPx = 220
                            )
                            Column(modifier = Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(3.dp)) {
                                if (!album?.author.isNullOrBlank()) {
                                    Text(album!!.author, color = AccentAmber, fontSize = 11.5.sp, fontWeight = FontWeight.SemiBold, maxLines = 1, overflow = TextOverflow.Ellipsis)
                                }
                                Text(
                                    text = "${state.chapters.size} episodes • ${(overallPct * 100f).roundToInt()}% done",
                                    color = TextPrimary,
                                    fontSize = 13.5.sp,
                                    fontWeight = FontWeight.Bold
                                )
                                Text(
                                    text = if (totalRemainingChars > 0) "${formatDurationEstimate(totalRemainingChars, state.globalSpeed)} left" else "All caught up",
                                    color = TextSecondary,
                                    fontSize = 11.5.sp
                                )
                            }
                            Row(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalAlignment = Alignment.CenterVertically) {
                                if (!state.readerModeEnabled) {
                                    Surface(
                                        shape = CircleShape,
                                        color = CardElevated,
                                        border = BorderStroke(0.75.dp, GlassStroke),
                                        modifier = Modifier.size(40.dp).clickable { onOpenReader() }
                                    ) {
                                        Box(contentAlignment = Alignment.Center) {
                                            Icon(
                                                Icons.Rounded.AutoStories,
                                                contentDescription = "Read Chapter",
                                                tint = AccentAmber,
                                                modifier = Modifier.size(20.dp)
                                            )
                                        }
                                    }
                                }
                                Button(
                                    onClick = if (state.readerModeEnabled) onOpenReader else onResumeClick,
                                    shape = CircleShape,
                                    contentPadding = PaddingValues(0.dp),
                                    colors = ButtonDefaults.buttonColors(containerColor = AccentOrange, contentColor = Color.White),
                                    modifier = Modifier.size(48.dp)
                                ) {
                                    Icon(
                                        when {
                                            state.readerModeEnabled -> Icons.Rounded.AutoStories
                                            state.isPlaying -> Icons.Rounded.Pause
                                            else -> Icons.Rounded.PlayArrow
                                        },
                                        contentDescription = if (state.readerModeEnabled) "Read" else "Play",
                                        modifier = Modifier.size(25.dp)
                                    )
                                }
                            }
                        }
                        LinearProgressIndicator(
                            progress = { overallPct },
                            modifier = Modifier.fillMaxWidth().height(4.dp).clip(RoundedCornerShape(50)),
                            color = AccentAmber,
                            trackColor = GlassStroke
                        )
                    }
                }
            }

            // Continue + Next 3 mini-cards (only if > 1 chapter)
            if (continueAndNext.isNotEmpty() && debouncedSearch.isBlank()) {
                item {
                    Column(modifier = Modifier.padding(top = 6.dp, bottom = 6.dp)) {
                        Text(
                            "Up Next",
                            color = TextPrimary,
                            fontSize = 14.sp,
                            fontWeight = FontWeight.Bold,
                            modifier = Modifier.padding(horizontal = 18.dp, vertical = 6.dp)
                        )
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .horizontalScroll(rememberScrollState())
                                .padding(horizontal = 16.dp),
                            horizontalArrangement = Arrangement.spacedBy(8.dp)
                        ) {
                            continueAndNext.forEachIndexed { idx, ch ->
                                val isCur = ch.id == state.currentChapterId
                                Surface(
                                    shape = RoundedCornerShape(14.dp),
                                    color = if (isCur) AccentOrange.copy(alpha = 0.2f) else CardSurface,
                                    border = BorderStroke(0.75.dp, if (isCur) AccentAmber.copy(alpha = 0.55f) else GlassStroke),
                                    modifier = Modifier
                                        .width(150.dp)
                                        .clickable { onSelectChapter(ch) }
                                ) {
                                    Column(modifier = Modifier.padding(11.dp), verticalArrangement = Arrangement.spacedBy(3.dp)) {
                                        Text(
                                            if (idx == 0 && isCur) "CONTINUE • EP ${ch.number}" else "EP ${ch.number}",
                                            color = if (isCur) AccentAmber else TextMuted,
                                            fontSize = 9.5.sp,
                                            fontWeight = FontWeight.Bold,
                                            letterSpacing = 0.6.sp
                                        )
                                        Text(
                                            cleanChapterTitle(ch.title),
                                            color = TextPrimary,
                                            fontSize = 12.5.sp,
                                            fontWeight = FontWeight.SemiBold,
                                            maxLines = 1,
                                            overflow = TextOverflow.Ellipsis
                                        )
                                    }
                                }
                            }
                        }
                    }
                }
            }

            // Filter + Sort + Jump Ep Bar
            item {
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .horizontalScroll(rememberScrollState())
                        .padding(horizontal = 16.dp, vertical = 8.dp),
                    horizontalArrangement = Arrangement.spacedBy(6.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    if (state.currentChapter != null) {
                        AssistChip(
                            onClick = {
                                val targetIdx = filteredWithSnippets.indexOfFirst { it.first.id == state.currentChapterId }
                                if (targetIdx >= 0) {
                                    scope.launch { listState.animateScrollToItem(targetIdx + 4) }
                                }
                            },
                            label = { Text("→ Ep ${state.currentChapter!!.number}", fontSize = 11.5.sp, color = AccentAmber) },
                            leadingIcon = { Icon(Icons.Rounded.MyLocation, contentDescription = null, tint = AccentAmber, modifier = Modifier.size(14.dp)) }
                        )
                    }
                    AssistChip(
                        onClick = { showJumpDialog = true },
                        label = { Text("Jump Ep", fontSize = 11.5.sp) },
                        leadingIcon = { Icon(Icons.Rounded.Pin, contentDescription = null, tint = TextSecondary, modifier = Modifier.size(14.dp)) }
                    )
                    AssistChip(
                        onClick = {
                            val vals = ChapterSortOrder.entries
                            onSetSortOrder(vals[(vals.indexOf(state.chapterSortOrder) + 1) % vals.size])
                        },
                        label = { Text(state.chapterSortOrder.label, fontSize = 11.5.sp) },
                        leadingIcon = { Icon(Icons.Rounded.SwapVert, contentDescription = null, tint = TextSecondary, modifier = Modifier.size(14.dp)) }
                    )
                    listOf("all", "calm", "tense", "battle", "sad", "mystery").forEach { mood ->
                        FilterChip(
                            selected = moodFilter == mood,
                            onClick = { moodFilter = mood },
                            label = { Text(mood.replaceFirstChar { it.uppercase() }, fontSize = 11.5.sp) },
                            colors = FilterChipDefaults.filterChipColors(
                                selectedContainerColor = AccentOrange.copy(alpha = if (IsDarkAppTheme) 0.24f else 0.16f),
                                selectedLabelColor = AccentAmber,
                                containerColor = CardSurface,
                                labelColor = TextSecondary
                            ),
                            border = FilterChipDefaults.filterChipBorder(
                                enabled = true,
                                selected = moodFilter == mood,
                                borderColor = GlassStroke,
                                selectedBorderColor = AccentAmber.copy(alpha = 0.45f)
                            )
                        )
                    }
                }
            }

            if (state.isLoadingChapters) {
                item {
                    Box(
                        modifier = Modifier.fillMaxWidth().padding(vertical = 42.dp),
                        contentAlignment = Alignment.Center
                    ) {
                        Column(
                            horizontalAlignment = Alignment.CenterHorizontally,
                            verticalArrangement = Arrangement.spacedBy(10.dp)
                        ) {
                            CircularProgressIndicator(color = AccentAmber, strokeWidth = 2.5.dp, modifier = Modifier.size(28.dp))
                            Text("Loading episodes…", color = TextSecondary, fontSize = 13.sp)
                        }
                    }
                }
            } else if (filteredWithSnippets.isEmpty()) {
                item {
                    Surface(
                        shape = RoundedCornerShape(16.dp),
                        color = CardSurface,
                        border = BorderStroke(0.75.dp, GlassStroke),
                        modifier = Modifier.fillMaxWidth().padding(horizontal = 16.dp, vertical = 8.dp)
                    ) {
                        Column(
                            modifier = Modifier.padding(24.dp),
                            horizontalAlignment = Alignment.CenterHorizontally,
                            verticalArrangement = Arrangement.spacedBy(8.dp)
                        ) {
                            Text("No matching episodes", color = TextPrimary, fontWeight = FontWeight.Bold)
                            if (moodFilter != "all" || state.searchQuery.isNotBlank()) {
                                TextButton(onClick = {
                                    moodFilter = "all"
                                    onSearchChange("")
                                }) {
                                    Text("Clear filters", color = AccentAmber, fontWeight = FontWeight.Bold)
                                }
                            }
                        }
                    }
                }
            } else {
                items(filteredWithSnippets, key = { it.first.id }) { (ch, snippet) ->
                    val savedLine = state.chapterProgress[ch.id] ?: 0
                    val isDone = ch.lineCount > 0 && savedLine >= ch.lineCount - 1
                    val isCurrent = ch.id == state.currentChapterId
                    val pct = if (ch.lineCount > 0) (savedLine.toFloat() / (ch.lineCount - 1).coerceAtLeast(1).toFloat()).coerceIn(0f, 1f) else 0f
                    var rowMenu by remember { mutableStateOf(false) }

                    Column(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(horizontal = 14.dp, vertical = 2.dp)
                            .clip(RoundedCornerShape(14.dp))
                            .background(if (isCurrent) CardElevated else Color.Transparent)
                            .clickable { onSelectChapter(ch) }
                    ) {
                        Row(
                            modifier = Modifier.fillMaxWidth().padding(start = 10.dp, end = 4.dp, top = 10.dp, bottom = 8.dp),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(10.dp)
                        ) {
                            Box(
                                modifier = Modifier
                                    .size(38.dp)
                                    .clip(RoundedCornerShape(10.dp))
                                    .background(
                                        when {
                                            isCurrent -> AccentOrange.copy(alpha = 0.25f)
                                            isDone -> SuccessGreen.copy(alpha = 0.14f)
                                            else -> CardSurface
                                        }
                                    ),
                                contentAlignment = Alignment.Center
                            ) {
                                if (isDone && !isCurrent) {
                                    Icon(Icons.Rounded.Check, contentDescription = "Done", tint = SuccessGreen, modifier = Modifier.size(18.dp))
                                } else {
                                    Text(
                                        "${ch.number}",
                                        color = if (isCurrent) AccentAmber else TextSecondary,
                                        fontSize = 12.5.sp,
                                        fontWeight = FontWeight.Bold
                                    )
                                }
                            }
                            Column(modifier = Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(2.dp)) {
                                Text(
                                    text = cleanChapterTitle(ch.title),
                                    color = if (isCurrent) TextPrimary else if (isDone) TextSecondary else TextPrimary,
                                    fontSize = 13.5.sp,
                                    fontWeight = if (isCurrent) FontWeight.Bold else FontWeight.Medium,
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis
                                )
                                Text(
                                    text = "${ch.lineCount} lines • ${formatDurationEstimate(ch.totalChars, state.globalSpeed)} • ${ch.dominantBgm.uppercase()}" +
                                        if (isDone) " • Done" else if (savedLine > 0) " • ${(pct * 100).roundToInt()}%" else "",
                                    color = if (isCurrent) AccentAmber else TextMuted,
                                    fontSize = 11.sp,
                                    maxLines = 1
                                )
                                if (!snippet.isNullOrBlank()) {
                                    Text(
                                        text = "“$snippet”",
                                        color = AccentAmber.copy(alpha = 0.85f),
                                        fontSize = 11.sp,
                                        maxLines = 1,
                                        overflow = TextOverflow.Ellipsis
                                    )
                                }
                            }
                            Box {
                                IconButton(onClick = { rowMenu = true }, modifier = Modifier.size(32.dp)) {
                                    Icon(Icons.Rounded.MoreVert, contentDescription = "Episode actions", tint = TextMuted, modifier = Modifier.size(18.dp))
                                }
                                DropdownMenu(
                                    expanded = rowMenu,
                                    onDismissRequest = { rowMenu = false },
                                    modifier = Modifier.background(CardElevated)
                                ) {
                                    DropdownMenuItem(
                                        text = { Text("Mark Complete", color = TextPrimary) },
                                        onClick = { rowMenu = false; onMarkChapterCompleted(ch) }
                                    )
                                    DropdownMenuItem(
                                        text = { Text("Reset Progress", color = TextPrimary) },
                                        onClick = { rowMenu = false; onResetChapterProgress(ch) }
                                    )
                                }
                            }
                        }
                        if (savedLine > 0 && !isDone) {
                            LinearProgressIndicator(
                                progress = { pct },
                                modifier = Modifier.fillMaxWidth().padding(horizontal = 10.dp).height(2.dp).clip(RoundedCornerShape(50)),
                                color = if (isCurrent) AccentAmber else AccentOrange.copy(alpha = 0.7f),
                                trackColor = GlassStroke
                            )
                        }
                    }
                }
            }
        }
    }

    if (showJumpDialog && state.chapters.isNotEmpty()) {
        var epInput by remember { mutableStateOf(state.currentChapter?.number?.toString() ?: "1") }
        AlertDialog(
            onDismissRequest = { showJumpDialog = false },
            containerColor = DeepSurface,
            title = { Text("Jump to Episode", color = TextPrimary, fontWeight = FontWeight.Bold) },
            text = {
                OutlinedTextField(
                    value = epInput,
                    onValueChange = { epInput = it.filter { c -> c.isDigit() } },
                    label = { Text("Episode number") },
                    singleLine = true,
                    keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
                    modifier = Modifier.fillMaxWidth()
                )
            },
            confirmButton = {
                Button(
                    onClick = {
                        val target = epInput.toIntOrNull()
                        val ch = target?.let { num -> state.chapters.firstOrNull { it.number == num } }
                        if (ch != null) onSelectChapter(ch)
                        showJumpDialog = false
                    },
                    colors = ButtonDefaults.buttonColors(containerColor = AccentOrange, contentColor = Color.White)
                ) { Text("Go") }
            },
            dismissButton = {
                TextButton(onClick = { showJumpDialog = false }) { Text("Cancel", color = TextSecondary) }
            }
        )
    }
}

private fun cleanChapterTitle(raw: String): String {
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
