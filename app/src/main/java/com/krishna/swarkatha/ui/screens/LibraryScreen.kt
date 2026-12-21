package com.krishna.swarkatha.ui.screens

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

    val filtered = state.chapters.filter { ch ->
        val q = state.searchQuery.trim()
        val matchesQuery = q.isEmpty() ||
            ch.number.toString().contains(q) ||
            ch.title.contains(q, ignoreCase = true) ||
            ch.dominantBgm.contains(q, ignoreCase = true)
        val matchesMood = moodFilter == "all" || ch.dominantBgm.equals(moodFilter, ignoreCase = true)
        matchesQuery && matchesMood
    }

    LazyColumn(
        modifier = Modifier
            .fillMaxSize()
            .background(
                Brush.verticalGradient(
                    colors = listOf(PurpleGlowTop, PurpleGlowMid, ObsidianBg, ObsidianBg)
                )
            ),
        contentPadding = PaddingValues(bottom = 112.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp)
    ) {
        // Top Header + Search Pill + Import + Settings Gear
        item {
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(start = 16.dp, end = 16.dp, top = 14.dp),
                horizontalArrangement = Arrangement.spacedBy(8.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                Box(
                    modifier = Modifier
                        .size(38.dp)
                        .clip(RoundedCornerShape(12.dp))
                        .background(Brush.linearGradient(listOf(AccentOrange, AccentPink))),
                    contentAlignment = Alignment.Center
                ) {
                    Icon(Icons.Rounded.GraphicEq, contentDescription = null, tint = Color.White, modifier = Modifier.size(21.dp))
                }
                OutlinedTextField(
                    value = state.searchQuery,
                    onValueChange = onSearchChange,
                    modifier = Modifier.weight(1f).height(50.dp),
                    placeholder = { Text("Search episodes...", color = TextMuted, fontSize = 13.sp) },
                    leadingIcon = { Icon(Icons.Rounded.Search, contentDescription = null, tint = TextMuted, modifier = Modifier.size(18.dp)) },
                    singleLine = true,
                    shape = RoundedCornerShape(50),
                    colors = OutlinedTextFieldDefaults.colors(
                        focusedBorderColor = AccentAmber,
                        unfocusedBorderColor = CardBorder.copy(alpha = 0.7f),
                        focusedContainerColor = Color(0x5519123B),
                        unfocusedContainerColor = Color(0x5519123B),
                        focusedTextColor = TextPrimary,
                        unfocusedTextColor = TextPrimary
                    )
                )
                IconButton(
                    onClick = onImportNewPack,
                    modifier = Modifier.size(40.dp).clip(CircleShape).background(Color(0x6619123B))
                ) {
                    Icon(Icons.Rounded.AddBox, contentDescription = "Import", tint = AccentAmber)
                }
                IconButton(
                    onClick = onOpenSettings,
                    modifier = Modifier.size(40.dp).clip(CircleShape).background(Color(0x6619123B))
                ) {
                    Icon(Icons.Rounded.Settings, contentDescription = "Settings", tint = TextPrimary)
                }
            }
        }

        // Empty State
        if (state.albums.isEmpty()) {
            item {
                Surface(
                    shape = RoundedCornerShape(26.dp),
                    color = Color(0xAA19123B),
                    border = BorderStroke(1.dp, CardBorder),
                    modifier = Modifier.fillMaxWidth().padding(horizontal = 16.dp, vertical = 20.dp)
                ) {
                    Column(
                        modifier = Modifier.padding(28.dp),
                        horizontalAlignment = Alignment.CenterHorizontally,
                        verticalArrangement = Arrangement.spacedBy(14.dp)
                    ) {
                        Box(
                            modifier = Modifier
                                .size(76.dp)
                                .clip(CircleShape)
                                .background(Brush.linearGradient(listOf(AccentOrange, AccentPink))),
                            contentAlignment = Alignment.Center
                        ) {
                            Icon(Icons.Rounded.LibraryMusic, contentDescription = null, tint = Color.White, modifier = Modifier.size(38.dp))
                        }
                        Text("SwarKatha", style = MaterialTheme.typography.headlineLarge, color = TextPrimary)
                        Text(
                            "Import a story pack (.zip) with your album cover, BGM moods, SFX cues, and Hindi chapters.",
                            style = MaterialTheme.typography.bodyMedium,
                            textAlign = TextAlign.Center,
                            color = TextSecondary
                        )
                        Button(
                            onClick = onImportNewPack,
                            shape = RoundedCornerShape(50),
                            colors = ButtonDefaults.buttonColors(containerColor = AccentPink, contentColor = Color.White),
                            modifier = Modifier.fillMaxWidth().height(50.dp)
                        ) {
                            Icon(Icons.Rounded.UploadFile, contentDescription = null)
                            Spacer(Modifier.width(8.dp))
                            Text("Import Story Pack (.zip)", fontWeight = FontWeight.Bold)
                        }
                    }
                }
            }
            return@LazyColumn
        }

        // Genre / Mood filter chips (Pocket FM top strip)
        item {
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .horizontalScroll(rememberScrollState())
                    .padding(horizontal = 16.dp),
                horizontalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                listOf("all" to "All", "calm" to "Calm", "tense" to "Tense", "battle" to "Battle").forEach { (key, label) ->
                    val active = moodFilter == key
                    Surface(
                        modifier = Modifier.clickable { moodFilter = key },
                        shape = RoundedCornerShape(50),
                        color = if (active) Color.White else Color(0x55261C57),
                        border = if (active) null else BorderStroke(1.dp, CardBorder)
                    ) {
                        Text(
                            text = label,
                            modifier = Modifier.padding(horizontal = 14.dp, vertical = 6.dp),
                            color = if (active) ObsidianBg else TextSecondary,
                            fontSize = 12.sp,
                            fontWeight = FontWeight.SemiBold
                        )
                    }
                }
            }
        }

        // Pocket FM Full-Bleed Hero Banner with Purple Fade
        if (activeAlbum != null) {
            item {
                val cur = state.currentChapter
                val curLine = cur?.let { state.chapterProgress[it.id] ?: 0 } ?: 0
                val pct = if (cur != null && cur.lineCount > 0) (curLine.toFloat() / cur.lineCount.toFloat()).coerceIn(0f, 1f) else 0f

                Box(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(horizontal = 16.dp)
                        .height(276.dp)
                        .clip(RoundedCornerShape(26.dp))
                ) {
                    AlbumCoverImage(
                        coverPath = activeAlbum.coverPath,
                        contentDescription = activeAlbum.title,
                        modifier = Modifier.fillMaxSize().clickable { onPickAlbumCover() }
                    )
                    // Deep purple Dribbble gradient fade over bottom half
                    Box(
                        modifier = Modifier
                            .fillMaxSize()
                            .background(
                                Brush.verticalGradient(
                                    colors = listOf(
                                        Color(0x22070414),
                                        Color(0x66180E3E),
                                        Color(0xEE0B071E),
                                        Color(0xFF0B071E)
                                    )
                                )
                            )
                    )
                    // Preload badge at top-right
                    if (state.isPreloadingActive || state.preloadedChaptersCount > 0) {
                        Surface(
                            modifier = Modifier.align(Alignment.TopEnd).padding(12.dp),
                            shape = RoundedCornerShape(50),
                            color = Color(0xBB19123B),
                            border = BorderStroke(1.dp, AccentAmber.copy(alpha = 0.5f))
                        ) {
                            Text(
                                text = if (state.isPreloadingActive) "Preloading ${state.preloadedChaptersCount}/10" else "Ready ${state.preloadedChaptersCount} ch",
                                modifier = Modifier.padding(horizontal = 10.dp, vertical = 4.dp),
                                color = AccentAmber,
                                fontSize = 10.sp,
                                fontWeight = FontWeight.Bold
                            )
                        }
                    }

                    // Centered Pocket FM Show CTA area
                    Column(
                        modifier = Modifier
                            .align(Alignment.BottomCenter)
                            .fillMaxWidth()
                            .padding(16.dp),
                        horizontalAlignment = Alignment.CenterHorizontally,
                        verticalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        Text(
                            text = activeAlbum.title,
                            style = MaterialTheme.typography.headlineMedium,
                            color = Color.White,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis
                        )
                        Text(
                            text = "${activeAlbum.chapterCount} Episodes • ${activeAlbum.bgmTracks.size} BGM • ${activeAlbum.sfxCues.size} SFX",
                            style = MaterialTheme.typography.bodyMedium,
                            color = TextSecondary
                        )
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.spacedBy(10.dp),
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Button(
                                onClick = onResumeClick,
                                modifier = Modifier.weight(1.4f).height(44.dp),
                                shape = RoundedCornerShape(50),
                                colors = ButtonDefaults.buttonColors(containerColor = AccentPink, contentColor = Color.White)
                            ) {
                                Icon(if (state.isPlaying) Icons.Rounded.Pause else Icons.Rounded.PlayArrow, contentDescription = null, modifier = Modifier.size(20.dp))
                                Spacer(Modifier.width(6.dp))
                                Text(if (cur != null) "Play Ep ${cur.number}" else "Play Now", fontWeight = FontWeight.Bold)
                            }
                            FilledTonalButton(
                                onClick = onPreloadNow,
                                modifier = Modifier.weight(1f).height(44.dp),
                                shape = RoundedCornerShape(50),
                                colors = ButtonDefaults.filledTonalButtonColors(containerColor = Color(0xAA261C57), contentColor = AccentAmber)
                            ) {
                                Icon(Icons.Rounded.DownloadForOffline, contentDescription = null, modifier = Modifier.size(18.dp))
                                Spacer(Modifier.width(4.dp))
                                Text("Preload", fontSize = 12.sp, fontWeight = FontWeight.SemiBold)
                            }
                        }
                        if (cur != null) {
                            LinearProgressIndicator(
                                progress = { pct },
                                modifier = Modifier.fillMaxWidth().height(3.5.dp).clip(RoundedCornerShape(4.dp)),
                                color = AccentAmber,
                                trackColor = Color(0x33FFFFFF)
                            )
                        }
                    }
                }
            }
        }

        // Pocket FM Series Shelf (when 2+ albums imported)
        if (state.albums.size > 1) {
            item {
                Text(
                    "YOUR SERIES",
                    style = MaterialTheme.typography.labelMedium,
                    color = TextMuted,
                    modifier = Modifier.padding(horizontal = 16.dp)
                )
                Spacer(Modifier.height(6.dp))
                LazyRow(
                    contentPadding = PaddingValues(horizontal = 16.dp),
                    horizontalArrangement = Arrangement.spacedBy(12.dp)
                ) {
                    items(state.albums, key = { it.id }) { album ->
                        val selected = album.id == activeAlbum?.id
                        Surface(
                            modifier = Modifier.width(120.dp).clickable { onSelectAlbum(album) },
                            shape = RoundedCornerShape(16.dp),
                            color = if (selected) CardElevated else CardSurface,
                            border = BorderStroke(1.5.dp, if (selected) AccentAmber else CardBorder)
                        ) {
                            Column(modifier = Modifier.padding(7.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
                                AlbumCoverImage(album.coverPath, album.title, Modifier.fillMaxWidth().height(106.dp).clip(RoundedCornerShape(12.dp)))
                                Text(album.title, style = MaterialTheme.typography.labelMedium, color = TextPrimary, maxLines = 1, overflow = TextOverflow.Ellipsis)
                                Text("${album.chapterCount} Ep", fontSize = 10.sp, color = AccentAmber)
                            }
                        }
                    }
                }
            }
        }

        // Pocket FM Tabs: Episodes | Details
        item {
            Row(
                modifier = Modifier.fillMaxWidth().padding(horizontal = 16.dp),
                horizontalArrangement = Arrangement.spacedBy(24.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                Column(modifier = Modifier.clickable { selectedTab = 0 }) {
                    Text(
                        "Episodes (${filtered.size})",
                        color = if (selectedTab == 0) Color.White else TextMuted,
                        fontWeight = if (selectedTab == 0) FontWeight.Bold else FontWeight.Medium,
                        fontSize = 15.sp
                    )
                    Spacer(Modifier.height(4.dp))
                    Box(modifier = Modifier.width(68.dp).height(3.dp).background(if (selectedTab == 0) AccentPink else Color.Transparent, RoundedCornerShape(2.dp)))
                }
                Column(modifier = Modifier.clickable { selectedTab = 1 }) {
                    Text(
                        "Details",
                        color = if (selectedTab == 1) Color.White else TextMuted,
                        fontWeight = if (selectedTab == 1) FontWeight.Bold else FontWeight.Medium,
                        fontSize = 15.sp
                    )
                    Spacer(Modifier.height(4.dp))
                    Box(modifier = Modifier.width(46.dp).height(3.dp).background(if (selectedTab == 1) AccentPink else Color.Transparent, RoundedCornerShape(2.dp)))
                }
                Spacer(Modifier.weight(1f))
                TextButton(onClick = onOpenTools, contentPadding = PaddingValues(horizontal = 8.dp)) {
                    Icon(Icons.Rounded.MenuBook, contentDescription = null, tint = AccentAmber, modifier = Modifier.size(16.dp))
                    Spacer(Modifier.width(4.dp))
                    Text("Glossary", color = AccentAmber, fontSize = 12.sp)
                }
            }
        }

        if (selectedTab == 0) {
            items(filtered, key = { it.id }) { ch ->
                val isActive = ch.id == state.currentChapter?.id
                val doneLine = state.chapterProgress[ch.id] ?: 0
                val pct = if (ch.lineCount > 0) (doneLine.toFloat() / ch.lineCount.toFloat()).coerceIn(0f, 1f) else 0f

                Surface(
                    modifier = Modifier.fillMaxWidth().padding(horizontal = 16.dp).clickable { onSelectChapter(ch) },
                    shape = RoundedCornerShape(16.dp),
                    color = if (isActive) Color(0xCC261C57) else Color(0x8819123B),
                    border = BorderStroke(1.dp, if (isActive) AccentAmber.copy(alpha = 0.7f) else CardBorder.copy(alpha = 0.55f))
                ) {
                    Row(
                        modifier = Modifier.padding(12.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(12.dp)
                    ) {
                        Box(
                            modifier = Modifier
                                .size(44.dp)
                                .clip(CircleShape)
                                .background(
                                    if (isActive) Brush.linearGradient(listOf(AccentOrange, AccentPink))
                                    else Brush.linearGradient(listOf(DeepSurface, CardSurface))
                                ),
                            contentAlignment = Alignment.Center
                        ) {
                            if (isActive && state.isPlaying) {
                                Icon(Icons.Rounded.GraphicEq, contentDescription = null, tint = Color.White, modifier = Modifier.size(21.dp))
                            } else {
                                Text("${ch.number}", color = Color.White, fontWeight = FontWeight.Bold, fontSize = 14.sp)
                            }
                        }
                        Column(modifier = Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(4.dp)) {
                            Text(
                                text = "Ep ${ch.number}: ${ch.title}",
                                style = MaterialTheme.typography.titleMedium.copy(fontSize = 14.sp),
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis
                            )
                            Row(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalAlignment = Alignment.CenterVertically) {
                                MoodPill(ch.dominantBgm)
                                Text("${ch.lineCount} lines • ${(pct * 100).toInt()}%", fontSize = 11.sp, color = TextMuted)
                            }
                        }
                        Icon(Icons.Rounded.PlayArrow, contentDescription = null, tint = if (isActive) AccentAmber else TextMuted)
                    }
                }
            }
        } else if (activeAlbum != null) {
            item {
                Surface(
                    shape = RoundedCornerShape(20.dp),
                    color = Color(0xAA19123B),
                    border = BorderStroke(1.dp, CardBorder),
                    modifier = Modifier.fillMaxWidth().padding(horizontal = 16.dp)
                ) {
                    Column(modifier = Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
                        Text(activeAlbum.title, style = MaterialTheme.typography.titleMedium, color = Color.White)
                        if (activeAlbum.author.isNotBlank()) {
                            Text(activeAlbum.author, style = MaterialTheme.typography.bodyMedium, color = TextSecondary)
                        }
                        Text("Episodes: ${activeAlbum.chapterCount}", style = MaterialTheme.typography.bodyMedium)
                        Text("BGM Groups: ${activeAlbum.bgmGroups.entries.joinToString { "${it.key} (${it.value})" }.ifBlank { "None" }}", style = MaterialTheme.typography.bodyMedium)
                        Text("SFX Cues: ${activeAlbum.sfxCues.joinToString().ifBlank { "None" }}", style = MaterialTheme.typography.bodyMedium)
                        Text("Glossary Rules: ${state.glossaryRules.size}", style = MaterialTheme.typography.bodyMedium)
                        Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                            Button(
                                onClick = onAddFilesToAlbum,
                                modifier = Modifier.weight(1f),
                                shape = RoundedCornerShape(50),
                                colors = ButtonDefaults.buttonColors(containerColor = AccentOrange, contentColor = Color.White)
                            ) {
                                Text("+ Add Chapters", fontSize = 12.sp, fontWeight = FontWeight.Bold)
                            }
                            OutlinedButton(
                                onClick = { onDeleteAlbum(activeAlbum) },
                                modifier = Modifier.weight(1f),
                                shape = RoundedCornerShape(50)
                            ) {
                                Text("Remove Album", color = MoodBattle, fontSize = 12.sp)
                            }
                        }
                    }
                }
            }
        }
    }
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
        color = color.copy(alpha = 0.18f),
        border = BorderStroke(1.dp, color.copy(alpha = 0.4f))
    ) {
        Text(
            text = mood.uppercase(),
            modifier = Modifier.padding(horizontal = 8.dp, vertical = 2.dp),
            color = color,
            fontSize = 10.sp,
            fontWeight = FontWeight.Bold,
            letterSpacing = 0.5.sp
        )
    }
}
