package com.krishna.swarkatha.ui.screens

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.ExperimentalFoundationApi
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.combinedClickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyListState
import androidx.compose.foundation.lazy.grid.GridCells
import androidx.compose.foundation.lazy.grid.GridItemSpan
import androidx.compose.foundation.lazy.grid.LazyVerticalGrid
import androidx.compose.foundation.lazy.grid.items
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.rememberLazyListState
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
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontFamily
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
import com.krishna.swarkatha.ui.theme.*
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import java.util.Calendar
import kotlin.math.roundToInt

/** Estimate reading time in minutes from total characters (~220 words/min ≈ 1100 chars/min). */
fun formatReadingTimeEstimate(chars: Int): String {
    val mins = (chars / 1100f).roundToInt().coerceAtLeast(1)
    return if (mins < 60) "${mins}m read" else "${mins / 60}h ${mins % 60}m"
}

private fun stripChapterPrefix(raw: String): String {
    return raw.replace(Regex("""^(अध्याय|Ep|Episode|Chapter)\s*\d+\s*[:\-–—]?\s*""", RegexOption.IGNORE_CASE), "").ifBlank { raw }
}

/**
 * Dedicated Book-Reader Bookshelf UI (shown when Reader Mode is enabled).
 * Completely separate aesthetic from the Audio Player — no play buttons,
 * no mini-player, no mood pills, no line counters.
 */
@OptIn(ExperimentalFoundationApi::class)
@Composable
fun ReaderHomeScreen(
    state: PlayerUiState,
    onImportNewPack: () -> Unit,
    onOpenSettings: () -> Unit,
    onSetHomeSort: (HomeSortOrder) -> Unit,
    onOpenBook: (AlbumPack) -> Unit,
    onOpenBookDetails: (AlbumPack) -> Unit,
    onUpdateAlbumZip: (AlbumPack) -> Unit,
    onDeleteAlbum: (AlbumPack) -> Unit,
    onContinueReading: () -> Unit
) {
    val theme = state.readerTheme
    val bgColor = Color(theme.bgHex)
    val inkColor = Color(theme.textHex)
    val mutedColor = Color(theme.mutedHex)
    val surfaceColor = Color(theme.surfaceHex)
    val borderColor = Color(theme.borderHex)

    val activeBook = state.selectedAlbum
    val currentCh = state.currentChapter
    var confirmDeleteAlbum by remember { mutableStateOf<AlbumPack?>(null) }
    var sortMenuExpanded by remember { mutableStateOf(false) }

    val sortedBooks = remember(state.albums, state.homeSortOrder, state.albumProgressPct) {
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
            .background(bgColor)
    ) {
        LazyVerticalGrid(
            columns = GridCells.Fixed(2),
            modifier = Modifier.fillMaxSize(),
            contentPadding = PaddingValues(start = 18.dp, end = 18.dp, top = 14.dp, bottom = 36.dp),
            horizontalArrangement = Arrangement.spacedBy(16.dp),
            verticalArrangement = Arrangement.spacedBy(18.dp)
        ) {
            // Editorial Bookshelf Header
            item(span = { GridItemSpan(2) }) {
                Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Column(modifier = Modifier.weight(1f)) {
                            Text(
                                text = greeting,
                                color = mutedColor,
                                fontSize = 12.5.sp,
                                fontWeight = FontWeight.Medium,
                                letterSpacing = 0.2.sp
                            )
                            Text(
                                text = "SwarKatha",
                                color = inkColor,
                                fontSize = 28.sp,
                                fontWeight = FontWeight.Bold,
                                fontFamily = FontFamily.Serif,
                                letterSpacing = (-0.3).sp
                            )
                        }
                        Row(
                            horizontalArrangement = Arrangement.spacedBy(8.dp),
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Surface(
                                shape = CircleShape,
                                color = surfaceColor,
                                border = BorderStroke(0.75.dp, borderColor),
                                modifier = Modifier.size(38.dp).clickable { onImportNewPack() }
                            ) {
                                Box(contentAlignment = Alignment.Center) {
                                    Icon(Icons.Rounded.Add, contentDescription = "Import Book", tint = inkColor, modifier = Modifier.size(19.dp))
                                }
                            }
                            Surface(
                                shape = CircleShape,
                                color = surfaceColor,
                                border = BorderStroke(0.75.dp, borderColor),
                                modifier = Modifier.size(38.dp).clickable { onOpenSettings() }
                            ) {
                                Box(contentAlignment = Alignment.Center) {
                                    Icon(Icons.Rounded.Settings, contentDescription = "Settings", tint = inkColor, modifier = Modifier.size(18.dp))
                                }
                            }
                        }
                    }
                    HorizontalDivider(color = borderColor)
                }
            }

            if (state.isImporting) {
                item(span = { GridItemSpan(2) }) {
                    LinearProgressIndicator(
                        modifier = Modifier.fillMaxWidth().height(2.5.dp),
                        color = inkColor,
                        trackColor = borderColor
                    )
                }
            }

            // Continue Reading Card (pure book card — NO play icon, NO line counter)
            if (activeBook != null && currentCh != null) {
                item(span = { GridItemSpan(2) }) {
                    val chPct = if (currentCh.lineCount > 0) {
                        ((state.currentLineIndex.toFloat() / (currentCh.lineCount - 1).coerceAtLeast(1).toFloat())).coerceIn(0f, 1f)
                    } else 0f
                    val remainingChars = remember(currentCh.id, state.currentLineIndex) {
                        currentCh.lines.drop(state.currentLineIndex).sumOf { it.text.length }
                    }
                    Surface(
                        shape = RoundedCornerShape(14.dp),
                        color = surfaceColor,
                        border = BorderStroke(0.75.dp, borderColor),
                        modifier = Modifier.fillMaxWidth().clickable { onContinueReading() }
                    ) {
                        Column {
                            Row(
                                modifier = Modifier.padding(14.dp),
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(14.dp)
                            ) {
                                Surface(
                                    shape = RoundedCornerShape(6.dp),
                                    shadowElevation = 4.dp,
                                    border = BorderStroke(0.5.dp, borderColor)
                                ) {
                                    AlbumCoverImage(
                                        coverPath = activeBook.coverPath,
                                        contentDescription = activeBook.title,
                                        modifier = Modifier.width(54.dp).height(76.dp),
                                        maxDimPx = 180
                                    )
                                }
                                Column(modifier = Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(3.dp)) {
                                    Text(
                                        text = "CONTINUE READING",
                                        color = mutedColor,
                                        fontSize = 10.sp,
                                        fontWeight = FontWeight.SemiBold,
                                        letterSpacing = 1.sp
                                    )
                                    Text(
                                        text = activeBook.title,
                                        color = inkColor,
                                        fontSize = 16.sp,
                                        fontWeight = FontWeight.Bold,
                                        fontFamily = FontFamily.Serif,
                                        maxLines = 1,
                                        overflow = TextOverflow.Ellipsis
                                    )
                                    Text(
                                        text = "Chapter ${currentCh.number} • ${(chPct * 100f).roundToInt()}% • ${formatReadingTimeEstimate(remainingChars)} left",
                                        color = mutedColor,
                                        fontSize = 11.5.sp,
                                        maxLines = 1,
                                        overflow = TextOverflow.Ellipsis
                                    )
                                }
                                Surface(
                                    shape = RoundedCornerShape(50),
                                    color = inkColor
                                ) {
                                    Text(
                                        text = "Read",
                                        color = bgColor,
                                        fontSize = 12.sp,
                                        fontWeight = FontWeight.Bold,
                                        modifier = Modifier.padding(horizontal = 14.dp, vertical = 7.dp)
                                    )
                                }
                            }
                            LinearProgressIndicator(
                                progress = { chPct },
                                modifier = Modifier.fillMaxWidth().height(2.dp),
                                color = inkColor,
                                trackColor = borderColor
                            )
                        }
                    }
                }
            }

            // Bookshelf Label + Sort
            item(span = { GridItemSpan(2) }) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Text(
                        text = "Books (${state.albums.size})",
                        color = inkColor,
                        fontSize = 15.sp,
                        fontWeight = FontWeight.SemiBold,
                        fontFamily = FontFamily.Serif
                    )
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
                                Text(state.homeSortOrder.label, color = mutedColor, fontSize = 12.sp)
                                Icon(Icons.Rounded.UnfoldMore, contentDescription = "Sort", tint = mutedColor, modifier = Modifier.size(16.dp))
                            }
                            DropdownMenu(
                                expanded = sortMenuExpanded,
                                onDismissRequest = { sortMenuExpanded = false },
                                modifier = Modifier.background(surfaceColor)
                            ) {
                                HomeSortOrder.entries.forEach { order ->
                                    val active = state.homeSortOrder == order
                                    DropdownMenuItem(
                                        text = {
                                            Text(
                                                order.label,
                                                color = inkColor,
                                                fontWeight = if (active) FontWeight.Bold else FontWeight.Normal
                                            )
                                        },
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
                            CircularProgressIndicator(color = inkColor, strokeWidth = 2.dp, modifier = Modifier.size(28.dp))
                            Text("Loading library…", color = mutedColor, fontSize = 13.sp, fontFamily = FontFamily.Serif)
                        }
                    }
                }
            } else if (sortedBooks.isEmpty()) {
                item(span = { GridItemSpan(2) }) {
                    Surface(
                        shape = RoundedCornerShape(14.dp),
                        color = surfaceColor,
                        border = BorderStroke(0.75.dp, borderColor),
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        Column(
                            modifier = Modifier.padding(28.dp),
                            horizontalAlignment = Alignment.CenterHorizontally,
                            verticalArrangement = Arrangement.spacedBy(10.dp)
                        ) {
                            Icon(Icons.AutoMirrored.Rounded.MenuBook, contentDescription = null, tint = mutedColor, modifier = Modifier.size(40.dp))
                            Text("Your shelf is empty", color = inkColor, fontSize = 17.sp, fontWeight = FontWeight.Bold, fontFamily = FontFamily.Serif)
                            Text(
                                "Import a novel .zip pack or chapter files to start reading offline.",
                                color = mutedColor,
                                fontSize = 12.5.sp,
                                lineHeight = 18.sp
                            )
                            Surface(
                                shape = RoundedCornerShape(50),
                                color = inkColor,
                                modifier = Modifier.clickable { onImportNewPack() }
                            ) {
                                Text(
                                    "Import Book Pack",
                                    color = bgColor,
                                    fontSize = 13.sp,
                                    fontWeight = FontWeight.Bold,
                                    modifier = Modifier.padding(horizontal = 20.dp, vertical = 10.dp)
                                )
                            }
                        }
                    }
                }
            } else {
                items(sortedBooks, key = { it.id }) { book ->
                    val pct = (state.albumProgressPct[book.id] ?: 0f).coerceIn(0f, 1f)
                    var menuExpanded by remember { mutableStateOf(false) }

                    Box {
                        Column(
                            modifier = Modifier
                                .fillMaxWidth()
                                .combinedClickable(
                                    onClick = { onOpenBook(book) },
                                    onLongClick = { menuExpanded = true }
                                ),
                            verticalArrangement = Arrangement.spacedBy(7.dp)
                        ) {
                            Surface(
                                shape = RoundedCornerShape(8.dp),
                                shadowElevation = 5.dp,
                                color = surfaceColor,
                                border = BorderStroke(0.5.dp, borderColor),
                                modifier = Modifier.fillMaxWidth().aspectRatio(0.72f)
                            ) {
                                Box(modifier = Modifier.fillMaxSize()) {
                                    AlbumCoverImage(
                                        coverPath = book.coverPath,
                                        contentDescription = book.title,
                                        modifier = Modifier.fillMaxSize(),
                                        maxDimPx = 360
                                    )
                                    // Subtle book spine shadow on left edge
                                    Box(
                                        modifier = Modifier
                                            .width(6.dp)
                                            .fillMaxHeight()
                                            .background(Color(0x30000000))
                                    )
                                    if (pct > 0f) {
                                        Surface(
                                            shape = RoundedCornerShape(4.dp),
                                            color = bgColor.copy(alpha = 0.88f),
                                            border = BorderStroke(0.5.dp, borderColor),
                                            modifier = Modifier
                                                .align(Alignment.BottomEnd)
                                                .padding(7.dp)
                                        ) {
                                            Text(
                                                "${(pct * 100f).roundToInt()}%",
                                                color = inkColor,
                                                fontSize = 10.sp,
                                                fontWeight = FontWeight.Bold,
                                                modifier = Modifier.padding(horizontal = 6.dp, vertical = 2.dp)
                                            )
                                        }
                                    }
                                    // Subtle corner menu dot
                                    Box(
                                        modifier = Modifier
                                            .align(Alignment.TopEnd)
                                            .padding(6.dp)
                                            .size(26.dp)
                                            .clip(CircleShape)
                                            .background(Color(0x70000000))
                                            .clickable { menuExpanded = true },
                                        contentAlignment = Alignment.Center
                                    ) {
                                        Icon(Icons.Rounded.MoreHoriz, contentDescription = "Options", tint = Color.White, modifier = Modifier.size(16.dp))
                                    }
                                }
                            }
                            Column(verticalArrangement = Arrangement.spacedBy(1.dp)) {
                                Text(
                                    text = book.title,
                                    color = inkColor,
                                    fontSize = 13.5.sp,
                                    fontWeight = FontWeight.SemiBold,
                                    fontFamily = FontFamily.Serif,
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis
                                )
                                Text(
                                    text = "${book.chapterCount} ch" + if (book.author.isNotBlank()) " • ${book.author}" else "",
                                    color = mutedColor,
                                    fontSize = 11.sp,
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis
                                )
                            }
                        }

                        DropdownMenu(
                            expanded = menuExpanded,
                            onDismissRequest = { menuExpanded = false },
                            modifier = Modifier.background(surfaceColor)
                        ) {
                            DropdownMenuItem(
                                text = { Text("Open Book", color = inkColor) },
                                onClick = { menuExpanded = false; onOpenBook(book) }
                            )
                            DropdownMenuItem(
                                text = { Text("Book Details", color = inkColor) },
                                onClick = { menuExpanded = false; onOpenBookDetails(book) }
                            )
                            DropdownMenuItem(
                                text = { Text("Update Pack ZIP", color = inkColor) },
                                onClick = { menuExpanded = false; onUpdateAlbumZip(book) }
                            )
                            HorizontalDivider(color = borderColor)
                            DropdownMenuItem(
                                text = { Text("Remove", color = MoodBattle) },
                                onClick = { menuExpanded = false; confirmDeleteAlbum = book }
                            )
                        }
                    }
                }
            }
        }
    }

    confirmDeleteAlbum?.let { book ->
        AlertDialog(
            onDismissRequest = { confirmDeleteAlbum = null },
            containerColor = surfaceColor,
            title = { Text("Remove Book?", color = inkColor, fontWeight = FontWeight.Bold, fontFamily = FontFamily.Serif) },
            text = { Text("Delete \"${book.title}\" and all its chapters?", color = mutedColor) },
            confirmButton = {
                Button(
                    onClick = { onDeleteAlbum(book); confirmDeleteAlbum = null },
                    colors = ButtonDefaults.buttonColors(containerColor = MoodBattle, contentColor = Color.White)
                ) { Text("Remove") }
            },
            dismissButton = {
                TextButton(onClick = { confirmDeleteAlbum = null }) { Text("Cancel", color = mutedColor) }
            }
        )
    }
}

/**
 * Dedicated Book Overview & Table of Contents UI for Reader Mode.
 * Zero line counters, zero audio mood chips, zero play buttons.
 */
@Composable
fun ReaderNovelScreen(
    state: PlayerUiState,
    listState: LazyListState = rememberLazyListState(),
    onBack: () -> Unit,
    onSearchChange: (String) -> Unit,
    onSelectChapter: (Chapter) -> Unit,
    onMarkChapterCompleted: (Chapter) -> Unit,
    onResetChapterProgress: (Chapter) -> Unit,
    onSetSortOrder: (ChapterSortOrder) -> Unit,
    onOpenGlossary: () -> Unit,
    onOpenDetails: () -> Unit,
    onUpdateAlbumZip: () -> Unit,
    onContinueReading: () -> Unit
) {
    val theme = state.readerTheme
    val bgColor = Color(theme.bgHex)
    val inkColor = Color(theme.textHex)
    val mutedColor = Color(theme.mutedHex)
    val surfaceColor = Color(theme.surfaceHex)
    val borderColor = Color(theme.borderHex)

    val book = state.selectedAlbum
    val scope = rememberCoroutineScope()
    var searchExpanded by remember { mutableStateOf(false) }
    var showMenu by remember { mutableStateOf(false) }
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

    val filteredChapters by produceState(
        initialValue = emptyList<Chapter>(),
        key1 = state.chapters,
        key2 = debouncedSearch,
        key3 = state.chapterProgress to state.chapterSortOrder
    ) {
        value = withContext(Dispatchers.Default) {
            val q = debouncedSearch.trim()
            val base = if (q.isEmpty()) state.chapters else state.chapters.filter { ch ->
                ch.title.contains(q, ignoreCase = true) ||
                    ch.number.toString().contains(q) ||
                    ch.lines.any { it.text.contains(q, ignoreCase = true) }
            }
            when (state.chapterSortOrder) {
                ChapterSortOrder.NUMBER_ASC -> base.sortedBy { it.number }
                ChapterSortOrder.NUMBER_DESC -> base.sortedByDescending { it.number }
                ChapterSortOrder.UNFINISHED_FIRST -> base.sortedWith(
                    compareBy<Chapter> { ch ->
                        ch.lineCount > 0 && (state.chapterProgress[ch.id] ?: 0) >= ch.lineCount - 1
                    }.thenBy { it.number }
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

    Box(modifier = Modifier.fillMaxSize().background(bgColor)) {
        LazyColumn(
            state = listState,
            modifier = Modifier.fillMaxSize(),
            contentPadding = PaddingValues(bottom = 40.dp)
        ) {
            // Minimal Editorial Top Bar
            item {
                Row(
                    modifier = Modifier.fillMaxWidth().padding(horizontal = 6.dp, vertical = 8.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    IconButton(onClick = onBack) {
                        Icon(Icons.AutoMirrored.Rounded.ArrowBack, contentDescription = "Back", tint = inkColor)
                    }
                    Spacer(Modifier.weight(1f))
                    IconButton(onClick = {
                        searchExpanded = !searchExpanded
                        if (!searchExpanded) onSearchChange("")
                    }) {
                        Icon(Icons.Rounded.Search, contentDescription = "Search Chapters", tint = inkColor)
                    }
                    if (!state.hideGlossaryForAlbum) {
                        IconButton(onClick = onOpenGlossary) {
                            Icon(Icons.AutoMirrored.Rounded.MenuBook, contentDescription = "Glossary", tint = inkColor)
                        }
                    }
                    Box {
                        IconButton(onClick = { showMenu = true }) {
                            Icon(Icons.Rounded.MoreVert, contentDescription = "More", tint = inkColor)
                        }
                        DropdownMenu(
                            expanded = showMenu,
                            onDismissRequest = { showMenu = false },
                            modifier = Modifier.background(surfaceColor)
                        ) {
                            DropdownMenuItem(
                                text = { Text("Book Details", color = inkColor) },
                                onClick = { showMenu = false; onOpenDetails() }
                            )
                            DropdownMenuItem(
                                text = { Text("Update Pack ZIP", color = inkColor) },
                                onClick = { showMenu = false; onUpdateAlbumZip() }
                            )
                        }
                    }
                }
            }

            item {
                AnimatedVisibility(visible = searchExpanded) {
                    CleanSearchField(
                        value = state.searchQuery,
                        onValueChange = onSearchChange,
                        placeholder = "Search chapters...",
                        containerColor = surfaceColor,
                        modifier = Modifier.padding(horizontal = 18.dp, vertical = 4.dp)
                    )
                }
            }

            // Editorial Book Hero
            item {
                Column(
                    modifier = Modifier.fillMaxWidth().padding(horizontal = 20.dp, vertical = 8.dp),
                    verticalArrangement = Arrangement.spacedBy(14.dp)
                ) {
                    Row(
                        horizontalArrangement = Arrangement.spacedBy(16.dp),
                        verticalAlignment = Alignment.Top
                    ) {
                        Surface(
                            shape = RoundedCornerShape(8.dp),
                            shadowElevation = 6.dp,
                            border = BorderStroke(0.5.dp, borderColor)
                        ) {
                            AlbumCoverImage(
                                coverPath = book?.coverPath,
                                contentDescription = book?.title,
                                modifier = Modifier.width(88.dp).height(126.dp),
                                maxDimPx = 260
                            )
                        }
                        Column(modifier = Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(5.dp)) {
                            Text(
                                text = book?.title ?: "Book",
                                color = inkColor,
                                fontSize = 21.sp,
                                lineHeight = 26.sp,
                                fontWeight = FontWeight.Bold,
                                fontFamily = FontFamily.Serif,
                                maxLines = 3,
                                overflow = TextOverflow.Ellipsis
                            )
                            if (!book?.author.isNullOrBlank()) {
                                Text(
                                    text = book!!.author,
                                    color = mutedColor,
                                    fontSize = 13.sp,
                                    fontWeight = FontWeight.Medium
                                )
                            }
                            Text(
                                text = "${state.chapters.size} chapters • ${(overallPct * 100f).roundToInt()}% read",
                                color = mutedColor,
                                fontSize = 12.sp
                            )
                            if (totalRemainingChars > 0) {
                                Text(
                                    text = "${formatReadingTimeEstimate(totalRemainingChars)} remaining",
                                    color = mutedColor,
                                    fontSize = 11.5.sp
                                )
                            }
                        }
                    }

                    if (!book?.description.isNullOrBlank()) {
                        Text(
                            text = book!!.description,
                            color = inkColor.copy(alpha = 0.78f),
                            fontSize = 13.sp,
                            lineHeight = 19.sp,
                            maxLines = 4,
                            overflow = TextOverflow.Ellipsis
                        )
                    }

                    // Primary Read Button (zero play icons!)
                    Surface(
                        shape = RoundedCornerShape(50),
                        color = inkColor,
                        modifier = Modifier.fillMaxWidth().clickable { onContinueReading() }
                    ) {
                        Box(
                            modifier = Modifier.padding(vertical = 12.dp),
                            contentAlignment = Alignment.Center
                        ) {
                            Text(
                                text = if (state.currentChapter != null && (state.chapterProgress[state.currentChapter!!.id] ?: 0) > 0) {
                                    "Continue Chapter ${state.currentChapter!!.number}"
                                } else {
                                    "Start Reading"
                                },
                                color = bgColor,
                                fontSize = 14.sp,
                                fontWeight = FontWeight.Bold,
                                fontFamily = FontFamily.Serif
                            )
                        }
                    }

                    HorizontalDivider(color = borderColor, modifier = Modifier.padding(top = 4.dp))
                }
            }

            // Table of Contents Header + Controls
            item {
                Row(
                    modifier = Modifier.fillMaxWidth().padding(horizontal = 20.dp, vertical = 6.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.SpaceBetween
                ) {
                    Text(
                        "Contents",
                        color = inkColor,
                        fontSize = 16.sp,
                        fontWeight = FontWeight.Bold,
                        fontFamily = FontFamily.Serif
                    )
                    Row(horizontalArrangement = Arrangement.spacedBy(12.dp), verticalAlignment = Alignment.CenterVertically) {
                        if (state.currentChapter != null) {
                            Text(
                                "Current",
                                color = mutedColor,
                                fontSize = 12.sp,
                                modifier = Modifier.clickable {
                                    val idx = filteredChapters.indexOfFirst { it.id == state.currentChapterId }
                                    if (idx >= 0) scope.launch { listState.animateScrollToItem(idx + 4) }
                                }
                            )
                        }
                        Text(
                            "Jump",
                            color = mutedColor,
                            fontSize = 12.sp,
                            modifier = Modifier.clickable { showJumpDialog = true }
                        )
                        Text(
                            state.chapterSortOrder.label,
                            color = inkColor,
                            fontSize = 12.sp,
                            fontWeight = FontWeight.SemiBold,
                            modifier = Modifier.clickable {
                                val vals = ChapterSortOrder.entries
                                onSetSortOrder(vals[(vals.indexOf(state.chapterSortOrder) + 1) % vals.size])
                            }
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
                            CircularProgressIndicator(color = inkColor, strokeWidth = 2.dp, modifier = Modifier.size(26.dp))
                            Text("Loading chapters…", color = mutedColor, fontSize = 13.sp, fontFamily = FontFamily.Serif)
                        }
                    }
                }
            } else if (filteredChapters.isEmpty()) {
                item {
                    Text(
                        "No matching chapters.",
                        color = mutedColor,
                        fontSize = 13.5.sp,
                        modifier = Modifier.padding(horizontal = 20.dp, vertical = 20.dp)
                    )
                }
            } else {
                items(filteredChapters, key = { it.id }) { ch ->
                    val savedLine = state.chapterProgress[ch.id] ?: 0
                    val isDone = ch.lineCount > 0 && savedLine >= ch.lineCount - 1
                    val isCurrent = ch.id == state.currentChapterId
                    val pct = if (ch.lineCount > 0) (savedLine.toFloat() / (ch.lineCount - 1).coerceAtLeast(1).toFloat()).coerceIn(0f, 1f) else 0f
                    var rowMenu by remember { mutableStateOf(false) }

                    Column(
                        modifier = Modifier
                            .fillMaxWidth()
                            .background(if (isCurrent) surfaceColor else Color.Transparent)
                            .clickable { onSelectChapter(ch) }
                    ) {
                        Row(
                            modifier = Modifier.fillMaxWidth().padding(horizontal = 20.dp, vertical = 13.dp),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(14.dp)
                        ) {
                            Text(
                                text = "${ch.number}",
                                color = if (isCurrent) inkColor else mutedColor,
                                fontSize = 13.sp,
                                fontFamily = FontFamily.Serif,
                                fontWeight = if (isCurrent) FontWeight.Bold else FontWeight.Normal,
                                modifier = Modifier.width(34.dp)
                            )
                            Column(modifier = Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(2.dp)) {
                                Text(
                                    text = stripChapterPrefix(ch.title),
                                    color = if (isDone && !isCurrent) mutedColor else inkColor,
                                    fontSize = 14.5.sp,
                                    fontFamily = FontFamily.Serif,
                                    fontWeight = if (isCurrent) FontWeight.Bold else FontWeight.Normal,
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis
                                )
                                Text(
                                    text = buildString {
                                        append(formatReadingTimeEstimate(ch.totalChars))
                                        if (isDone) append(" • Read")
                                        else if (savedLine > 0) append(" • ${(pct * 100f).roundToInt()}%")
                                    },
                                    color = mutedColor,
                                    fontSize = 11.5.sp
                                )
                            }
                            Box {
                                IconButton(onClick = { rowMenu = true }, modifier = Modifier.size(28.dp)) {
                                    Icon(Icons.Rounded.MoreHoriz, contentDescription = "Chapter actions", tint = mutedColor, modifier = Modifier.size(18.dp))
                                }
                                DropdownMenu(
                                    expanded = rowMenu,
                                    onDismissRequest = { rowMenu = false },
                                    modifier = Modifier.background(surfaceColor)
                                ) {
                                    DropdownMenuItem(
                                        text = { Text("Mark as Read", color = inkColor) },
                                        onClick = { rowMenu = false; onMarkChapterCompleted(ch) }
                                    )
                                    DropdownMenuItem(
                                        text = { Text("Mark Unread", color = inkColor) },
                                        onClick = { rowMenu = false; onResetChapterProgress(ch) }
                                    )
                                }
                            }
                        }
                        HorizontalDivider(color = borderColor, modifier = Modifier.padding(horizontal = 20.dp))
                    }
                }
            }
        }
    }

    if (showJumpDialog && state.chapters.isNotEmpty()) {
        var chInput by remember { mutableStateOf(state.currentChapter?.number?.toString() ?: "1") }
        AlertDialog(
            onDismissRequest = { showJumpDialog = false },
            containerColor = surfaceColor,
            title = { Text("Jump to Chapter", color = inkColor, fontWeight = FontWeight.Bold, fontFamily = FontFamily.Serif) },
            text = {
                OutlinedTextField(
                    value = chInput,
                    onValueChange = { chInput = it.filter { c -> c.isDigit() } },
                    label = { Text("Chapter number") },
                    singleLine = true,
                    keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
                    modifier = Modifier.fillMaxWidth()
                )
            },
            confirmButton = {
                TextButton(
                    onClick = {
                        val target = chInput.toIntOrNull()
                        val ch = target?.let { num -> state.chapters.firstOrNull { it.number == num } }
                        if (ch != null) onSelectChapter(ch)
                        showJumpDialog = false
                    }
                ) { Text("Go", color = inkColor, fontWeight = FontWeight.Bold) }
            },
            dismissButton = {
                TextButton(onClick = { showJumpDialog = false }) { Text("Cancel", color = mutedColor) }
            }
        )
    }
}
