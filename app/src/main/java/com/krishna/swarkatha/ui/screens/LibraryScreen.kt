package com.krishna.swarkatha.ui.screens

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.*
import androidx.compose.material3.*
import androidx.compose.runtime.Composable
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
    val filtered = state.chapters.filter { ch ->
        val q = state.searchQuery.trim()
        q.isEmpty() ||
            ch.number.toString().contains(q) ||
            ch.title.contains(q, ignoreCase = true) ||
            ch.dominantBgm.contains(q, ignoreCase = true)
    }

    LazyColumn(
        modifier = Modifier
            .fillMaxSize()
            .background(ObsidianBg),
        contentPadding = PaddingValues(start = 16.dp, end = 16.dp, top = 14.dp, bottom = 112.dp),
        verticalArrangement = Arrangement.spacedBy(14.dp)
    ) {
        // Pocket FM / Kuku FM Top Header (Import + Settings gear — NO narrator icon!)
        item {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    Box(
                        modifier = Modifier
                            .size(34.dp)
                            .clip(RoundedCornerShape(10.dp))
                            .background(Brush.linearGradient(listOf(AccentOrange, AccentAmber))),
                        contentAlignment = Alignment.Center
                    ) {
                        Icon(Icons.Rounded.GraphicEq, contentDescription = null, tint = ObsidianBg, modifier = Modifier.size(20.dp))
                    }
                    Column {
                        Text("SwarKatha", style = MaterialTheme.typography.headlineMedium, color = TextPrimary)
                        Text(
                            text = if (state.isPreloadingActive) "Preloading: ${state.preloadedChaptersCount}/10 ch (${state.preloadedAhead} lines)"
                            else state.ttsStatusText,
                            style = MaterialTheme.typography.labelMedium,
                            color = if (state.isPreloadingActive) AccentAmber else TextMuted
                        )
                    }
                }
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    IconButton(
                        onClick = onImportNewPack,
                        modifier = Modifier.size(42.dp).clip(CircleShape).background(CardSurface)
                    ) {
                        Icon(Icons.Rounded.AddBox, contentDescription = "Import Pack", tint = AccentOrange)
                    }
                    IconButton(
                        onClick = onOpenSettings,
                        modifier = Modifier.size(42.dp).clip(CircleShape).background(CardSurface)
                    ) {
                        Icon(Icons.Rounded.Settings, contentDescription = "Settings", tint = TextPrimary)
                    }
                }
            }
        }

        // Empty State
        if (state.albums.isEmpty()) {
            item {
                Surface(
                    shape = RoundedCornerShape(26.dp),
                    color = CardSurface,
                    border = BorderStroke(1.dp, CardBorder),
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Column(
                        modifier = Modifier.padding(26.dp),
                        horizontalAlignment = Alignment.CenterHorizontally,
                        verticalArrangement = Arrangement.spacedBy(14.dp)
                    ) {
                        Box(
                            modifier = Modifier
                                .size(76.dp)
                                .clip(CircleShape)
                                .background(Brush.linearGradient(listOf(AccentOrange, AccentAmber))),
                            contentAlignment = Alignment.Center
                        ) {
                            Icon(Icons.Rounded.LibraryMusic, contentDescription = null, tint = ObsidianBg, modifier = Modifier.size(38.dp))
                        }
                        Text("Your Audio Series Library", style = MaterialTheme.typography.headlineMedium, textAlign = TextAlign.Center)
                        Text(
                            "Import a story pack (.zip) with your album cover, BGM moods, SFX cues, and Hindi chapters.",
                            style = MaterialTheme.typography.bodyMedium,
                            textAlign = TextAlign.Center,
                            color = TextSecondary
                        )
                        Button(
                            onClick = onImportNewPack,
                            shape = RoundedCornerShape(16.dp),
                            colors = ButtonDefaults.buttonColors(containerColor = AccentOrange, contentColor = ObsidianBg),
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

        // Pocket FM Hero Banner Card
        if (activeAlbum != null) {
            item {
                val cur = state.currentChapter
                val curLine = cur?.let { state.chapterProgress[it.id] ?: 0 } ?: 0
                val pct = if (cur != null && cur.lineCount > 0) (curLine.toFloat() / cur.lineCount.toFloat()).coerceIn(0f, 1f) else 0f

                Surface(
                    shape = RoundedCornerShape(24.dp),
                    color = CardSurface,
                    border = BorderStroke(1.dp, CardBorder),
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Column(modifier = Modifier.padding(14.dp), verticalArrangement = Arrangement.spacedBy(12.dp)) {
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(14.dp)
                        ) {
                            Box(
                                modifier = Modifier
                                    .size(92.dp)
                                    .clip(RoundedCornerShape(18.dp))
                                    .clickable { onPickAlbumCover() }
                            ) {
                                AlbumCoverImage(activeAlbum.coverPath, activeAlbum.title, Modifier.fillMaxSize())
                            }
                            Column(modifier = Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(6.dp)) {
                                Text(activeAlbum.title, style = MaterialTheme.typography.titleMedium.copy(fontSize = 18.sp), maxLines = 1, overflow = TextOverflow.Ellipsis)
                                Text(
                                    "${activeAlbum.chapterCount} Episodes • ${activeAlbum.bgmTracks.size} BGM • ${activeAlbum.sfxCues.size} SFX",
                                    style = MaterialTheme.typography.bodyMedium,
                                    color = TextMuted
                                )
                                Button(
                                    onClick = onResumeClick,
                                    shape = RoundedCornerShape(50),
                                    contentPadding = PaddingValues(horizontal = 18.dp, vertical = 6.dp),
                                    colors = ButtonDefaults.buttonColors(containerColor = AccentOrange, contentColor = ObsidianBg),
                                    modifier = Modifier.height(38.dp)
                                ) {
                                    Icon(if (state.isPlaying) Icons.Rounded.Pause else Icons.Rounded.PlayArrow, contentDescription = null, modifier = Modifier.size(18.dp))
                                    Spacer(Modifier.width(4.dp))
                                    Text(if (cur != null) "Play Ep ${cur.number}" else "Listen", fontWeight = FontWeight.Bold, fontSize = 13.sp)
                                }
                            }
                        }

                        // Quick Action Pills (Pocket FM / Kuku FM bar)
                        Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                            ActionPill("Preload 10", Icons.Rounded.DownloadForOffline, state.preloadedChaptersCount > 0, Modifier.weight(1f), onPreloadNow)
                            ActionPill("Glossary", Icons.Rounded.MenuBook, false, Modifier.weight(1f), onOpenTools)
                            ActionPill("+ Ep", Icons.Rounded.Add, false, Modifier.weight(0.8f), onAddFilesToAlbum)
                        }

                        if (cur != null) {
                            LinearProgressIndicator(
                                progress = { pct },
                                modifier = Modifier.fillMaxWidth().height(4.dp).clip(RoundedCornerShape(4.dp)),
                                color = AccentOrange,
                                trackColor = Color(0x26FFFFFF)
                            )
                        }
                    }
                }
            }
        }

        // Horizontal Poster Shelf ("Your Series")
        if (state.albums.size > 1) {
            item {
                Text("YOUR SERIES", style = MaterialTheme.typography.labelMedium, color = TextMuted)
                Spacer(Modifier.height(6.dp))
                LazyRow(horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                    items(state.albums, key = { it.id }) { album ->
                        val selected = album.id == activeAlbum?.id
                        Surface(
                            modifier = Modifier.width(126.dp).clickable { onSelectAlbum(album) },
                            shape = RoundedCornerShape(16.dp),
                            color = if (selected) CardElevated else CardSurface,
                            border = BorderStroke(1.5.dp, if (selected) AccentOrange else CardBorder)
                        ) {
                            Column(modifier = Modifier.padding(8.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
                                AlbumCoverImage(album.coverPath, album.title, Modifier.fillMaxWidth().height(110.dp).clip(RoundedCornerShape(12.dp)))
                                Text(album.title, style = MaterialTheme.typography.labelMedium, color = TextPrimary, maxLines = 1, overflow = TextOverflow.Ellipsis)
                                Text("${album.chapterCount} Episodes", fontSize = 10.sp, color = AccentAmber)
                            }
                        }
                    }
                }
            }
        }

        // Search
        item {
            OutlinedTextField(
                value = state.searchQuery,
                onValueChange = onSearchChange,
                modifier = Modifier.fillMaxWidth(),
                placeholder = { Text("Search episode number or mood", color = TextMuted) },
                leadingIcon = { Icon(Icons.Rounded.Search, contentDescription = null, tint = TextMuted) },
                singleLine = true,
                shape = RoundedCornerShape(16.dp),
                colors = OutlinedTextFieldDefaults.colors(
                    focusedBorderColor = AccentOrange,
                    unfocusedBorderColor = CardBorder,
                    focusedContainerColor = CardSurface,
                    unfocusedContainerColor = CardSurface,
                    focusedTextColor = TextPrimary,
                    unfocusedTextColor = TextPrimary
                )
            )
        }

        // Episodes header + Delete album shortcut
        item {
            Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween, verticalAlignment = Alignment.CenterVertically) {
                Text("EPISODES (${filtered.size})", style = MaterialTheme.typography.labelMedium, color = TextMuted)
                activeAlbum?.let { alb ->
                    TextButton(onClick = { onDeleteAlbum(alb) }, contentPadding = PaddingValues(horizontal = 8.dp)) {
                        Text("Remove Album", color = TextMuted, fontSize = 11.sp)
                    }
                }
            }
        }

        // Pocket FM Episode List
        items(filtered, key = { it.id }) { ch ->
            val isActive = ch.id == state.currentChapter?.id
            val doneLine = state.chapterProgress[ch.id] ?: 0
            val pct = if (ch.lineCount > 0) (doneLine.toFloat() / ch.lineCount.toFloat()).coerceIn(0f, 1f) else 0f

            Surface(
                modifier = Modifier.fillMaxWidth().clickable { onSelectChapter(ch) },
                shape = RoundedCornerShape(16.dp),
                color = if (isActive) CardElevated else CardSurface,
                border = BorderStroke(1.dp, if (isActive) AccentOrange.copy(alpha = 0.7f) else CardBorder)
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
                            .background(if (isActive) AccentOrange else DeepSurface),
                        contentAlignment = Alignment.Center
                    ) {
                        if (isActive && state.isPlaying) {
                            Icon(Icons.Rounded.GraphicEq, contentDescription = null, tint = ObsidianBg, modifier = Modifier.size(22.dp))
                        } else {
                            Text("${ch.number}", color = if (isActive) ObsidianBg else TextPrimary, fontWeight = FontWeight.Bold, fontSize = 14.sp)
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
                    Icon(Icons.Rounded.PlayArrow, contentDescription = null, tint = if (isActive) AccentOrange else TextMuted)
                }
            }
        }
    }
}

@Composable
private fun ActionPill(
    label: String,
    icon: androidx.compose.ui.graphics.vector.ImageVector,
    highlighted: Boolean,
    modifier: Modifier = Modifier,
    onClick: () -> Unit
) {
    Surface(
        modifier = modifier.height(36.dp).clickable { onClick() },
        shape = RoundedCornerShape(12.dp),
        color = if (highlighted) AccentOrange.copy(alpha = 0.2f) else DeepSurface,
        border = BorderStroke(1.dp, if (highlighted) AccentOrange else CardBorder)
    ) {
        Row(
            modifier = Modifier.fillMaxSize(),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.Center
        ) {
            Icon(icon, contentDescription = null, tint = if (highlighted) AccentAmber else TextSecondary, modifier = Modifier.size(16.dp))
            Spacer(Modifier.width(4.dp))
            Text(label, color = if (highlighted) AccentAmber else TextPrimary, fontSize = 11.sp, fontWeight = FontWeight.SemiBold)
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
        color = color.copy(alpha = 0.16f),
        border = BorderStroke(1.dp, color.copy(alpha = 0.35f))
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
