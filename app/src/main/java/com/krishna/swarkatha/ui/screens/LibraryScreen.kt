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
    var selectedTab by remember { mutableIntStateOf(0) } // 0 = Episodes, 1 = Details
    var moodFilter by remember { mutableStateOf("all") }
    var searchExpanded by remember { mutableStateOf(false) }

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
        // Ambient blurred artwork wash behind top header (SimpMusic signature look)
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
                        .blur(72.dp)
                )
                Box(
                    modifier = Modifier
                        .fillMaxSize()
                        .background(
                            Brush.verticalGradient(
                                colors = listOf(
                                    Color(0x99000000),
                                    Color(0xCC000000),
                                    ObsidianBg
                                )
                            )
                        )
                )
            }
        } else {
            Box(
                modifier = Modifier
                    .fillMaxWidth()
                    .height(260.dp)
                    .background(
                        Brush.verticalGradient(
                            colors = listOf(PurpleGlowTop.copy(alpha = 0.7f), ObsidianBg)
                        )
                    )
            )
        }

        LazyColumn(
            modifier = Modifier.fillMaxSize(),
            contentPadding = PaddingValues(bottom = 128.dp)
        ) {
            // Clean SimpMusic Top Bar
            item {
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(start = 20.dp, end = 12.dp, top = 14.dp, bottom = 6.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Text(
                        text = "SwarKatha",
                        style = MaterialTheme.typography.headlineMedium.copy(
                            fontSize = 24.sp,
                            fontWeight = FontWeight.ExtraBold,
                            letterSpacing = (-0.5).sp
                        ),
                        color = TextPrimary,
                        modifier = Modifier.weight(1f)
                    )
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
                        icon = Icons.Rounded.Add,
                        contentDescription = "Import Pack",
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

            // Expandable glass search bar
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
                            .padding(horizontal = 28.dp, vertical = 64.dp),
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
                                Icon(
                                    Icons.Rounded.GraphicEq,
                                    contentDescription = null,
                                    tint = AccentAmber,
                                    modifier = Modifier.size(40.dp)
                                )
                            }
                        }
                        Text(
                            "No stories yet",
                            style = MaterialTheme.typography.headlineMedium.copy(fontWeight = FontWeight.Bold),
                            color = TextPrimary
                        )
                        Text(
                            "Import a story pack (.zip) with your cover art, BGM tracks, SFX cues, and Hindi chapters.",
                            style = MaterialTheme.typography.bodyMedium,
                            textAlign = TextAlign.Center,
                            color = TextSecondary
                        )
                        Spacer(Modifier.height(4.dp))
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

            // Clean Glass Mood Pills
            item {
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .horizontalScroll(rememberScrollState())
                        .padding(horizontal = 20.dp, vertical = 10.dp),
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
                                modifier = Modifier.padding(horizontal = 16.dp, vertical = 7.dp),
                                color = if (active) Color.Black else TextPrimary,
                                fontSize = 12.5.sp,
                                fontWeight = if (active) FontWeight.Bold else FontWeight.Medium
                            )
                        }
                    }
                }
            }

            // Featured Editorial Hero Card
            if (activeAlbum != null) {
                item {
                    val cur = state.currentChapter
                    val curLine = cur?.let { state.chapterProgress[it.id] ?: 0 } ?: 0
                    val pct = if (cur != null && cur.lineCount > 0) {
                        (curLine.toFloat() / cur.lineCount.toFloat()).coerceIn(0f, 1f)
                    } else 0f

                    Box(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(horizontal = 20.dp, vertical = 6.dp)
                            .height(238.dp)
                            .clip(RoundedCornerShape(24.dp))
                    ) {
                        AlbumCoverImage(
                            coverPath = activeAlbum.coverPath,
                            contentDescription = activeAlbum.title,
                            modifier = Modifier
                                .fillMaxSize()
                                .clickable { onPickAlbumCover() }
                        )
                        // Subtle cinematic scrim
                        Box(
                            modifier = Modifier
                                .fillMaxSize()
                                .background(
                                    Brush.verticalGradient(
                                        colors = listOf(
                                            Color(0x18000000),
                                            Color(0x55000000),
                                            Color(0xE8000000)
                                        )
                                    )
                                )
                        )

                        // Preload pill top-left
                        if (state.isPreloadingActive || state.preloadedChaptersCount > 0) {
                            Surface(
                                modifier = Modifier
                                    .align(Alignment.TopStart)
                                    .padding(14.dp),
                                shape = RoundedCornerShape(50),
                                color = Color(0x99000000),
                                border = BorderStroke(0.75.dp, GlassStroke)
                            ) {
                                Text(
                                    text = if (state.isPreloadingActive) "Preloading ${state.preloadedChaptersCount}/10"
                                    else "${state.preloadedChaptersCount} ch ready",
                                    modifier = Modifier.padding(horizontal = 10.dp, vertical = 4.dp),
                                    color = AccentAmber,
                                    fontSize = 10.5.sp,
                                    fontWeight = FontWeight.SemiBold
                                )
                            }
                        }

                        // Bottom content row: title + meta + crisp white Play circle
                        Column(
                            modifier = Modifier
                                .align(Alignment.BottomStart)
                                .fillMaxWidth()
                                .padding(16.dp),
                            verticalArrangement = Arrangement.spacedBy(10.dp)
                        ) {
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                verticalAlignment = Alignment.Bottom,
                                horizontalArrangement = Arrangement.spacedBy(12.dp)
                            ) {
                                Column(modifier = Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(3.dp)) {
                                    Text(
                                        text = activeAlbum.title,
                                        color = Color.White,
                                        fontSize = 21.sp,
                                        fontWeight = FontWeight.ExtraBold,
                                        maxLines = 1,
                                        overflow = TextOverflow.Ellipsis
                                    )
                                    Text(
                                        text = if (cur != null) "Ep ${cur.number} • ${activeAlbum.chapterCount} episodes"
                                        else "${activeAlbum.chapterCount} episodes • ${activeAlbum.bgmTracks.size} BGM",
                                        color = Color(0xFFD4D4DE),
                                        fontSize = 12.5.sp
                                    )
                                }
                                // Secondary preload circle
                                Surface(
                                    modifier = Modifier
                                        .size(40.dp)
                                        .clickable { onPreloadNow() },
                                    shape = CircleShape,
                                    color = Color(0x66000000),
                                    border = BorderStroke(0.75.dp, GlassStroke)
                                ) {
                                    Box(contentAlignment = Alignment.Center) {
                                        Icon(
                                            Icons.Rounded.DownloadForOffline,
                                            contentDescription = "Preload",
                                            tint = Color.White,
                                            modifier = Modifier.size(19.dp)
                                        )
                                    }
                                }
                                // Crisp white primary Play/Pause circle
                                Surface(
                                    modifier = Modifier
                                        .size(48.dp)
                                        .clickable { onResumeClick() },
                                    shape = CircleShape,
                                    color = Color.White
                                ) {
                                    Box(contentAlignment = Alignment.Center) {
                                        Icon(
                                            if (state.isPlaying) Icons.Rounded.Pause else Icons.Rounded.PlayArrow,
                                            contentDescription = "Play",
                                            tint = Color.Black,
                                            modifier = Modifier.size(28.dp)
                                        )
                                    }
                                }
                            }
                            if (cur != null) {
                                LinearProgressIndicator(
                                    progress = { pct },
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .height(2.5.dp)
                                        .clip(RoundedCornerShape(4.dp)),
                                    color = Color.White,
                                    trackColor = Color(0x33FFFFFF)
                                )
                            }
                        }
                    }
                }
            }

            // Series horizontal shelf (when 2+ albums exist)
            if (state.albums.size > 1) {
                item {
                    Text(
                        "Series",
                        color = TextPrimary,
                        fontSize = 16.sp,
                        fontWeight = FontWeight.Bold,
                        modifier = Modifier.padding(start = 20.dp, end = 20.dp, top = 18.dp, bottom = 10.dp)
                    )
                    LazyRow(
                        contentPadding = PaddingValues(horizontal = 20.dp),
                        horizontalArrangement = Arrangement.spacedBy(12.dp)
                    ) {
                        items(state.albums, key = { it.id }) { album ->
                            val selected = album.id == activeAlbum?.id
                            Column(
                                modifier = Modifier
                                    .width(126.dp)
                                    .clickable { onSelectAlbum(album) },
                                verticalArrangement = Arrangement.spacedBy(6.dp)
                            ) {
                                Box(
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .height(126.dp)
                                        .clip(RoundedCornerShape(16.dp))
                                ) {
                                    AlbumCoverImage(
                                        album.coverPath,
                                        album.title,
                                        Modifier.fillMaxSize()
                                    )
                                    if (selected) {
                                        Box(
                                            modifier = Modifier
                                                .fillMaxSize()
                                                .background(Color(0x338B5CF6))
                                        )
                                    }
                                }
                                Text(
                                    album.title,
                                    color = if (selected) AccentAmber else TextPrimary,
                                    fontSize = 13.sp,
                                    fontWeight = FontWeight.SemiBold,
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis
                                )
                                Text("${album.chapterCount} episodes", color = TextMuted, fontSize = 11.sp)
                            }
                        }
                    }
                }
            }

            // Minimal underline tabs: Episodes | Details + Glossary shortcut
            item {
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(start = 20.dp, end = 12.dp, top = 20.dp, bottom = 6.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(22.dp)
                ) {
                    TabLabel("Episodes", selected = selectedTab == 0) { selectedTab = 0 }
                    TabLabel("Details", selected = selectedTab == 1) { selectedTab = 1 }
                    Spacer(Modifier.weight(1f))
                    TextButton(onClick = onOpenTools, contentPadding = PaddingValues(horizontal = 8.dp)) {
                        Icon(Icons.Rounded.MenuBook, contentDescription = null, tint = TextSecondary, modifier = Modifier.size(16.dp))
                        Spacer(Modifier.width(5.dp))
                        Text("Glossary", color = TextSecondary, fontSize = 12.5.sp)
                    }
                }
                HorizontalDivider(color = Color(0x16FFFFFF), modifier = Modifier.padding(horizontal = 20.dp))
            }

            // Borderless SimpMusic-style Episode Rows
            if (selectedTab == 0) {
                items(filtered, key = { it.id }) { ch ->
                    val isActive = ch.id == state.currentChapter?.id
                    val doneLine = state.chapterProgress[ch.id] ?: 0
                    val pct = if (ch.lineCount > 0) (doneLine.toFloat() / ch.lineCount.toFloat()).coerceIn(0f, 1f) else 0f

                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .clickable { onSelectChapter(ch) }
                            .background(if (isActive) Color(0x1AFFFFFF) else Color.Transparent)
                            .padding(horizontal = 20.dp, vertical = 12.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(14.dp)
                    ) {
                        Box(
                            modifier = Modifier
                                .size(40.dp)
                                .clip(RoundedCornerShape(10.dp))
                                .background(if (isActive) AccentOrange else CardSurface),
                            contentAlignment = Alignment.Center
                        ) {
                            if (isActive && state.isPlaying) {
                                Icon(Icons.Rounded.GraphicEq, contentDescription = null, tint = Color.White, modifier = Modifier.size(20.dp))
                            } else {
                                Text(
                                    "${ch.number}",
                                    color = if (isActive) Color.White else TextSecondary,
                                    fontWeight = FontWeight.Bold,
                                    fontSize = 13.5.sp
                                )
                            }
                        }

                        Column(modifier = Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(3.dp)) {
                            Text(
                                text = ch.title,
                                color = if (isActive) AccentAmber else TextPrimary,
                                fontSize = 14.5.sp,
                                fontWeight = if (isActive) FontWeight.Bold else FontWeight.Medium,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis
                            )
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
                            Icons.Rounded.PlayArrow,
                            contentDescription = "Play",
                            tint = if (isActive) Color.White else TextMuted,
                            modifier = Modifier.size(22.dp)
                        )
                    }
                }
            } else if (activeAlbum != null) {
                item {
                    Column(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(horizontal = 20.dp, vertical = 16.dp),
                        verticalArrangement = Arrangement.spacedBy(12.dp)
                    ) {
                        DetailRow("Title", activeAlbum.title)
                        if (activeAlbum.author.isNotBlank()) DetailRow("Author", activeAlbum.author)
                        DetailRow("Episodes", "${activeAlbum.chapterCount}")
                        DetailRow(
                            "BGM Groups",
                            activeAlbum.bgmGroups.entries.joinToString { "${it.key} (${it.value})" }.ifBlank { "None" }
                        )
                        DetailRow("SFX Cues", activeAlbum.sfxCues.joinToString().ifBlank { "None" })
                        DetailRow("Glossary Rules", "${state.glossaryRules.size}")

                        Spacer(Modifier.height(6.dp))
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
                    }
                }
            }
        }
    }
}

@Composable
private fun GlassCircleButton(
    icon: androidx.compose.ui.graphics.vector.ImageVector,
    contentDescription: String,
    onClick: () -> Unit
) {
    Surface(
        modifier = Modifier
            .size(38.dp)
            .clickable { onClick() },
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
private fun TabLabel(title: String, selected: Boolean, onClick: () -> Unit) {
    Column(modifier = Modifier.clickable { onClick() }) {
        Text(
            title,
            color = if (selected) Color.White else TextMuted,
            fontSize = 15.sp,
            fontWeight = if (selected) FontWeight.Bold else FontWeight.Medium
        )
        Spacer(Modifier.height(6.dp))
        Box(
            modifier = Modifier
                .width(if (selected) 28.dp else 0.dp)
                .height(2.5.dp)
                .background(if (selected) Color.White else Color.Transparent, RoundedCornerShape(2.dp))
        )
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
    Box(
        modifier = Modifier
            .size(6.dp)
            .clip(CircleShape)
            .background(color)
    )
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
