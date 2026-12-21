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
    onOpenCast: () -> Unit,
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
        contentPadding = PaddingValues(start = 16.dp, end = 16.dp, top = 16.dp, bottom = 108.dp),
        verticalArrangement = Arrangement.spacedBy(14.dp)
    ) {
        // Header
        item {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Column {
                    Text(
                        text = "SwarKatha",
                        style = MaterialTheme.typography.headlineMedium,
                        color = TextPrimary
                    )
                    Text(
                        text = if (state.isImporting) "Importing pack..." else state.ttsStatusText,
                        style = MaterialTheme.typography.bodyMedium,
                        color = TextSecondary
                    )
                }
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    IconButton(
                        onClick = onImportNewPack,
                        modifier = Modifier
                            .size(44.dp)
                            .clip(CircleShape)
                            .background(CardSurface)
                    ) {
                        Icon(Icons.Rounded.AddBox, contentDescription = "Import Story Pack", tint = AccentOrange)
                    }
                    IconButton(
                        onClick = onOpenCast,
                        modifier = Modifier
                            .size(44.dp)
                            .clip(CircleShape)
                            .background(CardSurface)
                    ) {
                        Icon(Icons.Rounded.RecordVoiceOver, contentDescription = "Cast & Audio", tint = AccentAmber)
                    }
                }
            }
        }

        // Empty State Importer Welcome
        if (state.albums.isEmpty()) {
            item {
                Surface(
                    shape = RoundedCornerShape(26.dp),
                    color = CardSurface,
                    border = BorderStroke(1.dp, CardBorder),
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Column(
                        modifier = Modifier.padding(24.dp),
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
                        Text(
                            text = "No Story Packs Imported",
                            style = MaterialTheme.typography.headlineMedium,
                            textAlign = TextAlign.Center
                        )
                        Text(
                            text = "Import a .zip pack (or individual files) containing your album icon, BGM music, SFX cues, and ch_XXX.json chapters.",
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
                            Text("Import Story Pack (.zip / JSON)", fontWeight = FontWeight.Bold)
                        }
                    }
                }
            }
            return@LazyColumn
        }

        // Albums Shelf (horizontal cards with cover icon + stats)
        item {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Text("ALBUMS (${state.albums.size})", style = MaterialTheme.typography.labelMedium, color = TextMuted)
                TextButton(onClick = onAddFilesToAlbum) {
                    Text("+ Add to Album", color = AccentAmber, fontSize = 12.sp)
                }
            }
            LazyRow(horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                items(state.albums, key = { it.id }) { album ->
                    val selected = album.id == activeAlbum?.id
                    Surface(
                        modifier = Modifier
                            .width(154.dp)
                            .clickable { onSelectAlbum(album) },
                        shape = RoundedCornerShape(20.dp),
                        color = if (selected) CardElevated else CardSurface,
                        border = BorderStroke(1.5.dp, if (selected) AccentOrange else CardBorder)
                    ) {
                        Column(modifier = Modifier.padding(10.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                            AlbumCoverImage(
                                coverPath = album.coverPath,
                                contentDescription = album.title,
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .height(104.dp)
                                    .clip(RoundedCornerShape(14.dp))
                            )
                            Text(
                                text = album.title,
                                style = MaterialTheme.typography.titleMedium.copy(fontSize = 13.sp),
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis
                            )
                            Text(
                                text = "${album.chapterCount} ch • ${album.bgmTracks.size} bgm • ${album.sfxCues.size} sfx",
                                style = MaterialTheme.typography.labelMedium.copy(fontSize = 10.sp),
                                color = if (selected) AccentAmber else TextMuted,
                                maxLines = 1
                            )
                        }
                    }
                }
            }
        }

        // Active Album Info & Audio Asset Summary Card
        if (activeAlbum != null) {
            item {
                Surface(
                    shape = RoundedCornerShape(22.dp),
                    color = CardSurface,
                    border = BorderStroke(1.dp, CardBorder),
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Row(
                        modifier = Modifier.padding(14.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(14.dp)
                    ) {
                        Box(
                            modifier = Modifier
                                .size(68.dp)
                                .clip(RoundedCornerShape(16.dp))
                                .clickable { onPickAlbumCover() }
                        ) {
                            AlbumCoverImage(
                                coverPath = activeAlbum.coverPath,
                                contentDescription = activeAlbum.title,
                                modifier = Modifier.fillMaxSize()
                            )
                            Box(
                                modifier = Modifier
                                    .align(Alignment.BottomEnd)
                                    .padding(4.dp)
                                    .size(20.dp)
                                    .clip(CircleShape)
                                    .background(ObsidianBg.copy(alpha = 0.8f)),
                                contentAlignment = Alignment.Center
                            ) {
                                Icon(Icons.Rounded.Edit, contentDescription = "Change Cover", tint = AccentAmber, modifier = Modifier.size(12.dp))
                            }
                        }
                        Column(modifier = Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(4.dp)) {
                            Text(activeAlbum.title, style = MaterialTheme.typography.titleMedium, maxLines = 1, overflow = TextOverflow.Ellipsis)
                            Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                                MiniChip("${activeAlbum.chapterCount} Chapters", AccentOrange)
                                MiniChip("${activeAlbum.bgmTracks.size} BGM", MoodCalm)
                                MiniChip("${activeAlbum.sfxCues.size} SFX", MoodTense)
                            }
                        }
                        IconButton(onClick = { onDeleteAlbum(activeAlbum) }) {
                            Icon(Icons.Rounded.DeleteOutline, contentDescription = "Delete Album", tint = TextMuted)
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
                placeholder = { Text("Search chapter or mood", color = TextMuted) },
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

        // Chapters list
        item {
            Text(
                text = "CHAPTERS (${filtered.size})",
                style = MaterialTheme.typography.labelMedium,
                color = TextMuted
            )
        }

        items(filtered, key = { it.id }) { ch ->
            val isActive = ch.id == state.currentChapter?.id
            val doneLine = state.chapterProgress[ch.id] ?: 0
            val pct = if (ch.lineCount > 0) (doneLine.toFloat() / ch.lineCount.toFloat()).coerceIn(0f, 1f) else 0f

            Surface(
                modifier = Modifier
                    .fillMaxWidth()
                    .clickable { onSelectChapter(ch) },
                shape = RoundedCornerShape(18.dp),
                color = if (isActive) CardElevated else CardSurface,
                border = BorderStroke(1.dp, if (isActive) AccentOrange.copy(alpha = 0.65f) else CardBorder)
            ) {
                Row(
                    modifier = Modifier.padding(14.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(12.dp)
                ) {
                    Box(
                        modifier = Modifier
                            .size(46.dp)
                            .clip(RoundedCornerShape(14.dp))
                            .background(if (isActive) AccentOrange.copy(alpha = 0.2f) else DeepSurface),
                        contentAlignment = Alignment.Center
                    ) {
                        Text(
                            text = "${ch.number}",
                            color = if (isActive) AccentOrange else TextPrimary,
                            fontWeight = FontWeight.Bold,
                            fontSize = 16.sp
                        )
                    }
                    Column(modifier = Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(4.dp)) {
                        Text(
                            text = ch.title,
                            style = MaterialTheme.typography.titleMedium.copy(fontSize = 14.sp),
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis
                        )
                        Row(
                            horizontalArrangement = Arrangement.spacedBy(8.dp),
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            MoodPill(ch.dominantBgm)
                            Text(
                                text = "${ch.lineCount} lines • ${(pct * 100).toInt()}%",
                                style = MaterialTheme.typography.bodyMedium.copy(fontSize = 12.sp),
                                color = TextMuted
                            )
                        }
                    }
                    Icon(
                        imageVector = if (isActive && state.isPlaying) Icons.Rounded.GraphicEq else Icons.Rounded.ChevronRight,
                        contentDescription = null,
                        tint = if (isActive) AccentOrange else TextMuted
                    )
                }
            }
        }
    }
}

@Composable
private fun MiniChip(label: String, color: Color) {
    Surface(
        shape = RoundedCornerShape(8.dp),
        color = color.copy(alpha = 0.16f)
    ) {
        Text(
            text = label,
            modifier = Modifier.padding(horizontal = 6.dp, vertical = 2.dp),
            color = color,
            fontSize = 10.sp,
            fontWeight = FontWeight.SemiBold
        )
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
            modifier = Modifier.padding(horizontal = 8.dp, vertical = 3.dp),
            color = color,
            fontSize = 10.sp,
            fontWeight = FontWeight.Bold,
            letterSpacing = 0.6.sp
        )
    }
}
