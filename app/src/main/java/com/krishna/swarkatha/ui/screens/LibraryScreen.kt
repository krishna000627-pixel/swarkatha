package com.krishna.swarkatha.ui.screens

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.expandVertically
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.shrinkVertically
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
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
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.krishna.swarkatha.data.AlbumPack
import com.krishna.swarkatha.data.Chapter
import com.krishna.swarkatha.data.PlayerUiState
import com.krishna.swarkatha.ui.components.AlbumCoverImage
import com.krishna.swarkatha.ui.theme.*
import java.util.Calendar

private enum class HomeTab(val label: String, val icon: ImageVector) {
    HOME("Home", Icons.Rounded.Home),
    STORY("Story", Icons.Rounded.MenuBook),
    DETAILS("Details", Icons.Rounded.LibraryMusic)
}

@Composable
fun LibraryScreen(
    state: PlayerUiState,
    onSearchChange: (String) -> Unit,
    onSelectAlbum: (AlbumPack) -> Unit,
    onDeleteAlbum: (AlbumPack) -> Unit,
    onPickAlbumCover: () -> Unit,
    onSelectChapter: (Chapter) -> Unit,
    onImportNewPack: () -> Unit,
    onAddFilesToAlbum: () -> Unit,
    onOpenSettings: () -> Unit,
    onOpenTools: () -> Unit,
    onPreloadNow: () -> Unit,
    onResumeClick: () -> Unit
) {
    val activeAlbum = state.selectedAlbum
    var activeTab by remember { mutableStateOf(HomeTab.HOME) }
    var moodFilter by remember { mutableStateOf("all") }
    var searchExpanded by remember { mutableStateOf(false) }
    var descExpanded by remember { mutableStateOf(false) }

    val greeting = remember {
        when (Calendar.getInstance().get(Calendar.HOUR_OF_DAY)) {
            in 5..11 -> "Good morning"
            in 12..16 -> "Good afternoon"
            in 17..21 -> "Good evening"
            else -> "Late night"
        }
    }

    val filtered = state.chapters.filter { ch ->
        val q = state.searchQuery.trim()
        val matchesQuery = q.isEmpty() ||
            ch.number.toString().contains(q) ||
            ch.title.contains(q, ignoreCase = true) ||
            ch.dominantBgm.contains(q, ignoreCase = true)
        val matchesMood = moodFilter == "all" || ch.dominantBgm.equals(moodFilter, ignoreCase = true)
        matchesQuery && matchesMood
    }

    Box(
        modifier = Modifier
            .fillMaxSize()
            .background(ObsidianBg)
    ) {
        // Rich blurred cover ambient wash behind top header
        if (activeAlbum?.coverPath != null) {
            Box(
                modifier = Modifier
                    .fillMaxWidth()
                    .height(340.dp)
            ) {
                AlbumCoverImage(
                    coverPath = activeAlbum.coverPath,
                    contentDescription = null,
                    modifier = Modifier
                        .fillMaxSize()
                        .blur(80.dp)
                )
                Box(
                    modifier = Modifier
                        .fillMaxSize()
                        .background(
                            Brush.verticalGradient(
                                colors = listOf(Color(0x66000000), Color(0xBB000000), ObsidianBg)
                            )
                        )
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

        val listBottomPadding = if (state.currentChapter != null) 186.dp else 96.dp

        LazyColumn(
            modifier = Modifier.fillMaxSize(),
            contentPadding = PaddingValues(bottom = listBottomPadding)
        ) {
            // Top Bar
            item {
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(start = 20.dp, end = 12.dp, top = 14.dp, bottom = 8.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Column(modifier = Modifier.weight(1f)) {
                        Text(
                            text = when (activeTab) {
                                HomeTab.HOME -> greeting
                                HomeTab.STORY -> activeAlbum?.title ?: "Story"
                                HomeTab.DETAILS -> "Library Details"
                            },
                            fontSize = 23.sp,
                            fontWeight = FontWeight.ExtraBold,
                            letterSpacing = (-0.5).sp,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis,
                            color = TextPrimary
                        )
                        Text(
                            text = when {
                                state.isPreloadingActive -> "Preloading ${state.preloadedChaptersCount}/10 chapters"
                                activeTab == HomeTab.HOME -> "${state.albums.size} novel${if (state.albums.size == 1) "" else "s"} in your shelf"
                                activeTab == HomeTab.STORY && activeAlbum != null -> "${activeAlbum.chapterCount} episodes"
                                else -> "SwarKatha"
                            },
                            fontSize = 11.5.sp,
                            color = if (state.isPreloadingActive) AccentAmber else TextSecondary
                        )
                    }
                    GlassCircleButton(
                        icon = if (searchExpanded) Icons.Rounded.Close else Icons.Rounded.Search,
                        contentDescription = "Search",
                        onClick = {
                            searchExpanded = !searchExpanded
                            if (!searchExpanded) onSearchChange("")
                            else activeTab = HomeTab.STORY
                        }
                    )
                    Spacer(Modifier.width(6.dp))
                    GlassCircleButton(
                        icon = Icons.Rounded.Add,
                        contentDescription = "Import Novel",
                        onClick = onImportNewPack
                    )
                    Spacer(Modifier.width(6.dp))
                    GlassCircleButton(
                        icon = Icons.Rounded.Settings,
                        contentDescription = "Settings",
                        onClick = onOpenSettings
                    )
                }
            }

            // Expandable Search Pill
            item {
                AnimatedVisibility(
                    visible = searchExpanded,
                    enter = fadeIn() + expandVertically(),
                    exit = fadeOut() + shrinkVertically()
                ) {
                    OutlinedTextField(
                        value = state.searchQuery,
                        onValueChange = {
                            onSearchChange(it)
                            if (it.isNotEmpty() && activeTab != HomeTab.STORY) activeTab = HomeTab.STORY
                        },
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(horizontal = 20.dp, vertical = 6.dp)
                            .height(50.dp),
                        placeholder = { Text("Search episodes or mood...", color = TextMuted, fontSize = 13.5.sp) },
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
                            "Import a story pack (.zip) with cover art, BGM tracks, SFX cues, and Hindi chapters.",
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

            when (activeTab) {
                // TAB 1: Multi-Novel Home Shelf
                HomeTab.HOME -> {
                    val cur = state.currentChapter
                    if (activeAlbum != null && cur != null) {
                        item {
                            val curLine = state.chapterProgress[cur.id] ?: 0
                            val pct = if (cur.lineCount > 0) (curLine.toFloat() / cur.lineCount.toFloat()).coerceIn(0f, 1f) else 0f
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
                                            modifier = Modifier.size(60.dp).clip(RoundedCornerShape(12.dp))
                                        )
                                        Column(modifier = Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(2.dp)) {
                                            Text(
                                                activeAlbum.title,
                                                color = Color.White,
                                                fontSize = 15.sp,
                                                fontWeight = FontWeight.Bold,
                                                maxLines = 1,
                                                overflow = TextOverflow.Ellipsis
                                            )
                                            Text(
                                                "Ep ${cur.number} • Line ${state.currentLineIndex + 1}/${cur.lineCount}",
                                                color = AccentAmber,
                                                fontSize = 11.5.sp,
                                                fontWeight = FontWeight.SemiBold
                                            )
                                            Text(
                                                cleanTitle(cur.title),
                                                color = TextSecondary,
                                                fontSize = 11.5.sp,
                                                maxLines = 1,
                                                overflow = TextOverflow.Ellipsis
                                            )
                                        }
                                        Surface(
                                            modifier = Modifier.size(42.dp).clickable { onResumeClick() },
                                            shape = CircleShape,
                                            color = Color.White
                                        ) {
                                            Box(contentAlignment = Alignment.Center) {
                                                Icon(
                                                    if (state.isPlaying) Icons.Rounded.Pause else Icons.Rounded.PlayArrow,
                                                    contentDescription = "Resume",
                                                    tint = Color.Black,
                                                    modifier = Modifier.size(24.dp)
                                                )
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

                    // Multi-Novel 2-Column Cover Grid (with built-in + Import Novel card)
                    item {
                        SectionHeader("Your Novels", actionLabel = "+ Import", onAction = onImportNewPack)
                        val minSlots = 6
                        val paddedSlots = (state.albums.size + 1).coerceAtLeast(minSlots)
                        val gridEntries: List<AlbumPack?> = state.albums + List(paddedSlots - state.albums.size) { null }
                        Column(
                            modifier = Modifier.fillMaxWidth().padding(horizontal = 20.dp),
                            verticalArrangement = Arrangement.spacedBy(14.dp)
                        ) {
                            gridEntries.chunked(2).forEach { pair ->
                                Row(
                                    modifier = Modifier.fillMaxWidth(),
                                    horizontalArrangement = Arrangement.spacedBy(12.dp)
                                ) {
                                    pair.forEach { album ->
                                        if (album != null) {
                                            val isSelected = album.id == activeAlbum?.id
                                            Column(
                                                modifier = Modifier
                                                    .weight(1f)
                                                    .clickable {
                                                        onSelectAlbum(album)
                                                        activeTab = HomeTab.STORY
                                                    },
                                                verticalArrangement = Arrangement.spacedBy(7.dp)
                                            ) {
                                                Box(
                                                    modifier = Modifier
                                                        .fillMaxWidth()
                                                        .aspectRatio(0.78f)
                                                        .clip(RoundedCornerShape(18.dp))
                                                        .background(CardSurface)
                                                ) {
                                                    AlbumCoverImage(album.coverPath, album.title, Modifier.fillMaxSize())
                                                    Box(
                                                        modifier = Modifier
                                                            .fillMaxSize()
                                                            .background(
                                                                Brush.verticalGradient(
                                                                    listOf(Color.Transparent, Color(0x33000000), Color(0xDD000000))
                                                                )
                                                            )
                                                    )
                                                    if (isSelected) {
                                                        Surface(
                                                            modifier = Modifier.align(Alignment.TopStart).padding(10.dp),
                                                            shape = RoundedCornerShape(50),
                                                            color = AccentOrange
                                                        ) {
                                                            Text(
                                                                "ACTIVE",
                                                                color = Color.White,
                                                                fontSize = 9.sp,
                                                                fontWeight = FontWeight.ExtraBold,
                                                                modifier = Modifier.padding(horizontal = 7.dp, vertical = 2.dp)
                                                            )
                                                        }
                                                    }
                                                    Column(
                                                        modifier = Modifier
                                                            .align(Alignment.BottomStart)
                                                            .padding(12.dp)
                                                    ) {
                                                        Text(
                                                            album.title,
                                                            color = Color.White,
                                                            fontSize = 14.5.sp,
                                                            fontWeight = FontWeight.ExtraBold,
                                                            maxLines = 2,
                                                            overflow = TextOverflow.Ellipsis,
                                                            lineHeight = 18.sp
                                                        )
                                                        Spacer(Modifier.height(2.dp))
                                                        Text(
                                                            "${album.chapterCount} episodes",
                                                            color = Color(0xCCD4D4DE),
                                                            fontSize = 11.sp
                                                        )
                                                    }
                                                }
                                            }
                                        } else {
                                            // Sleek "+ Import Novel" card right in the grid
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
                                                    Surface(
                                                        modifier = Modifier.size(48.dp),
                                                        shape = CircleShape,
                                                        color = Color(0x24FFFFFF)
                                                    ) {
                                                        Box(contentAlignment = Alignment.Center) {
                                                            Icon(Icons.Rounded.Add, contentDescription = "Add Novel", tint = AccentAmber, modifier = Modifier.size(26.dp))
                                                        }
                                                    }
                                                    Spacer(Modifier.height(10.dp))
                                                    Text(
                                                        "Import Novel",
                                                        color = Color.White,
                                                        fontSize = 13.5.sp,
                                                        fontWeight = FontWeight.Bold
                                                    )
                                                    Text(
                                                        ".zip story pack",
                                                        color = TextMuted,
                                                        fontSize = 11.sp
                                                    )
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

                // TAB 2: Active Story Page (previous Home view + full Episodes list)
                HomeTab.STORY -> {
                    val cur = state.currentChapter
                    val curIdx = state.chapters.indexOfFirst { it.id == cur?.id }.coerceAtLeast(0)
                    val quickItems = state.chapters.drop(curIdx).take(6).ifEmpty { state.chapters.take(6) }

                    if (activeAlbum != null) {
                        item {
                            val curLine = cur?.let { state.chapterProgress[it.id] ?: 0 } ?: 0
                            val pct = if (cur != null && cur.lineCount > 0) (curLine.toFloat() / cur.lineCount.toFloat()).coerceIn(0f, 1f) else 0f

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
                                                if (cur != null) "Ep ${cur.number} • ${cleanTitle(cur.title)}" else "${activeAlbum.chapterCount} episodes",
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
                                    if (cur != null) {
                                        LinearProgressIndicator(
                                            progress = { pct },
                                            modifier = Modifier.fillMaxWidth().height(2.5.dp).clip(RoundedCornerShape(4.dp)),
                                            color = Color.White,
                                            trackColor = Color(0x33FFFFFF)
                                        )
                                    }
                                }
                            }
                        }
                    }

                    if (activeAlbum != null && (activeAlbum.description.isNotBlank() || activeAlbum.author.isNotBlank())) {
                        item {
                            val descText = activeAlbum.description.ifBlank {
                                "No synopsis found in album.json yet. Add a \"description\" field to show the story summary here."
                            }
                            Surface(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .padding(horizontal = 20.dp, vertical = 10.dp)
                                    .clickable { descExpanded = !descExpanded },
                                shape = RoundedCornerShape(16.dp),
                                color = Color(0x18FFFFFF),
                                border = BorderStroke(0.75.dp, GlassStroke)
                            ) {
                                Column(modifier = Modifier.padding(14.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
                                    Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween, verticalAlignment = Alignment.CenterVertically) {
                                        Text("About this novel", color = Color.White, fontSize = 13.sp, fontWeight = FontWeight.Bold)
                                        Text(if (descExpanded) "Less" else "Read more", color = AccentAmber, fontSize = 11.5.sp, fontWeight = FontWeight.SemiBold)
                                    }
                                    if (activeAlbum.author.isNotBlank()) {
                                        Text(activeAlbum.author, color = AccentAmber.copy(alpha = 0.85f), fontSize = 11.5.sp)
                                    }
                                    Text(
                                        text = descText,
                                        color = TextSecondary,
                                        fontSize = 12.5.sp,
                                        lineHeight = 18.sp,
                                        maxLines = if (descExpanded) 20 else 3,
                                        overflow = TextOverflow.Ellipsis
                                    )
                                }
                            }
                        }
                    }

                    if (quickItems.isNotEmpty()) {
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
                                                    AlbumCoverImage(activeAlbum?.coverPath, null, Modifier.size(50.dp).clip(RoundedCornerShape(topStart = 10.dp, bottomStart = 10.dp)))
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

                    // Filter chips + Glossary + All Episodes
                    item {
                        SectionHeader("All Episodes (${filtered.size})", actionLabel = "Glossary", onAction = onOpenTools)
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .horizontalScroll(rememberScrollState())
                                .padding(horizontal = 20.dp, vertical = 4.dp),
                            horizontalArrangement = Arrangement.spacedBy(8.dp)
                        ) {
                            listOf("all" to "All", "calm" to "Calm", "tense" to "Tense", "battle" to "Battle").forEach { (key, label) ->
                                val active = moodFilter == key
                                Surface(
                                    modifier = Modifier.clickable { moodFilter = key },
                                    shape = RoundedCornerShape(50),
                                    color = if (active) Color.White else GlassFill,
                                    border = if (active) null else BorderStroke(0.75.dp, GlassStroke)
                                ) {
                                    Text(
                                        text = label,
                                        modifier = Modifier.padding(horizontal = 16.dp, vertical = 6.dp),
                                        color = if (active) Color.Black else TextPrimary,
                                        fontSize = 12.sp,
                                        fontWeight = if (active) FontWeight.Bold else FontWeight.Medium
                                    )
                                }
                            }
                        }
                        Spacer(Modifier.height(6.dp))
                    }

                    items(filtered, key = { it.id }) { ch ->
                        val isActive = ch.id == state.currentChapter?.id
                        val doneLine = state.chapterProgress[ch.id] ?: 0
                        val pct = if (ch.lineCount > 0) (doneLine.toFloat() / ch.lineCount.toFloat()).coerceIn(0f, 1f) else 0f

                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .clickable { onSelectChapter(ch) }
                                .background(if (isActive) Color(0x18FFFFFF) else Color.Transparent)
                                .padding(horizontal = 20.dp, vertical = 11.dp),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(14.dp)
                        ) {
                            Box(
                                modifier = Modifier.size(42.dp).clip(RoundedCornerShape(10.dp)).background(if (isActive) AccentOrange else CardSurface),
                                contentAlignment = Alignment.Center
                            ) {
                                if (isActive && state.isPlaying) {
                                    Icon(Icons.Rounded.GraphicEq, contentDescription = null, tint = Color.White, modifier = Modifier.size(20.dp))
                                } else {
                                    Text("${ch.number}", color = if (isActive) Color.White else TextSecondary, fontWeight = FontWeight.Bold, fontSize = 13.5.sp)
                                }
                            }
                            Column(modifier = Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(3.dp)) {
                                Text(cleanTitle(ch.title), color = if (isActive) AccentAmber else TextPrimary, fontSize = 14.5.sp, fontWeight = if (isActive) FontWeight.Bold else FontWeight.Medium, maxLines = 1, overflow = TextOverflow.Ellipsis)
                                Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                                    MoodDot(ch.dominantBgm)
                                    Text(
                                        text = "Ep ${ch.number} • ${ch.dominantBgm.replaceFirstChar { it.uppercase() }} • ${ch.lineCount} lines" +
                                            if (pct > 0f) " • ${(pct * 100).toInt()}%" else "",
                                        color = TextMuted,
                                        fontSize = 11.5.sp,
                                        maxLines = 1,
                                        overflow = TextOverflow.Ellipsis
                                    )
                                }
                            }
                            Icon(
                                if (pct >= 0.98f) Icons.Rounded.CheckCircle else Icons.Rounded.PlayArrow,
                                contentDescription = "Play",
                                tint = if (pct >= 0.98f) AccentAmber else if (isActive) Color.White else TextMuted,
                                modifier = Modifier.size(22.dp)
                            )
                        }
                    }
                }

                // TAB 3: Active Novel Details & Management
                HomeTab.DETAILS -> {
                    if (activeAlbum != null) {
                        item {
                            SectionHeader("Active Album Details")
                            Column(
                                modifier = Modifier.fillMaxWidth().padding(horizontal = 20.dp),
                                verticalArrangement = Arrangement.spacedBy(12.dp)
                            ) {
                                DetailRow("Title", activeAlbum.title)
                                if (activeAlbum.author.isNotBlank()) DetailRow("Author", activeAlbum.author)
                                val completedCount = state.chapters.count { ch ->
                                    val done = state.chapterProgress[ch.id] ?: 0
                                    ch.lineCount > 0 && done >= (ch.lineCount - 1)
                                }
                                DetailRow("Completed", "$completedCount / ${state.chapters.size} episodes")
                                DetailRow("BGM Groups", activeAlbum.bgmGroups.entries.joinToString { "${it.key} (${it.value})" }.ifBlank { "None" })
                                DetailRow("SFX Cues", activeAlbum.sfxCues.joinToString().ifBlank { "None" })
                                DetailRow("Glossary Rules", "${state.glossaryRules.size}")

                                Spacer(Modifier.height(8.dp))
                                Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                                    Button(
                                        onClick = onAddFilesToAlbum,
                                        modifier = Modifier.weight(1f).height(44.dp),
                                        shape = RoundedCornerShape(50),
                                        colors = ButtonDefaults.buttonColors(containerColor = Color.White, contentColor = Color.Black)
                                    ) {
                                        Text("+ Add Chapters", color = Color.Black, fontSize = 12.5.sp, fontWeight = FontWeight.Bold)
                                    }
                                    OutlinedButton(
                                        onClick = { onDeleteAlbum(activeAlbum) },
                                        modifier = Modifier.weight(1f).height(44.dp),
                                        shape = RoundedCornerShape(50),
                                        border = BorderStroke(1.dp, MoodBattle.copy(alpha = 0.5f))
                                    ) {
                                        Text("Remove Album", color = MoodBattle, fontSize = 12.5.sp)
                                    }
                                }
                                OutlinedButton(
                                    onClick = onPickAlbumCover,
                                    modifier = Modifier.fillMaxWidth().height(42.dp),
                                    shape = RoundedCornerShape(50),
                                    border = BorderStroke(1.dp, GlassStroke)
                                ) {
                                    Icon(Icons.Rounded.Image, contentDescription = null, tint = TextPrimary, modifier = Modifier.size(16.dp))
                                    Spacer(Modifier.width(8.dp))
                                    Text("Change Album Cover", color = TextPrimary, fontSize = 12.5.sp)
                                }
                            }
                        }
                    }
                }
            }
        }

        // Bottom Floating Glass Nav Bar (Home | Story | Details)
        if (state.albums.isNotEmpty()) {
            Box(
                modifier = Modifier
                    .align(Alignment.BottomCenter)
                    .fillMaxWidth()
                    .background(Brush.verticalGradient(listOf(Color.Transparent, Color(0xEE000000), Color(0xFF000000))))
                    .padding(horizontal = 24.dp, vertical = 10.dp)
            ) {
                Surface(
                    modifier = Modifier.fillMaxWidth().height(56.dp),
                    shape = RoundedCornerShape(50),
                    color = Color(0xEB14141A),
                    border = BorderStroke(0.75.dp, GlassStroke)
                ) {
                    Row(
                        modifier = Modifier.fillMaxSize().padding(horizontal = 8.dp),
                        horizontalArrangement = Arrangement.SpaceEvenly,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        HomeTab.entries.forEach { tab ->
                            val selected = activeTab == tab
                            Column(
                                horizontalAlignment = Alignment.CenterHorizontally,
                                modifier = Modifier
                                    .clip(RoundedCornerShape(50))
                                    .clickable { activeTab = tab }
                                    .padding(horizontal = 18.dp, vertical = 4.dp)
                            ) {
                                Icon(tab.icon, contentDescription = tab.label, tint = if (selected) Color.White else TextMuted, modifier = Modifier.size(21.dp))
                                Text(tab.label, fontSize = 10.sp, fontWeight = if (selected) FontWeight.Bold else FontWeight.Medium, color = if (selected) Color.White else TextMuted)
                            }
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun SectionHeader(title: String, actionLabel: String? = null, onAction: (() -> Unit)? = null) {
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .padding(start = 20.dp, end = 16.dp, top = 20.dp, bottom = 10.dp),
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
    val color = when (mood.lowercase()) {
        "battle" -> MoodBattle
        "tense" -> MoodTense
        else -> MoodCalm
    }
    Box(modifier = Modifier.size(6.dp).clip(CircleShape).background(color))
}

@Composable
fun MoodPill(mood: String) {
    val color = when (mood.lowercase()) {
        "battle" -> MoodBattle
        "tense" -> MoodTense
        else -> MoodCalm
    }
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
