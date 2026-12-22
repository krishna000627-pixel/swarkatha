package com.krishna.swarkatha.ui.screens

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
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
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.krishna.swarkatha.data.PlayerUiState
import com.krishna.swarkatha.ui.components.AlbumCoverImage
import com.krishna.swarkatha.ui.components.formatListeningTime
import com.krishna.swarkatha.ui.theme.*
import kotlin.math.roundToInt

@Composable
fun NovelDetailsScreen(
    state: PlayerUiState,
    onBack: () -> Unit,
    onUpdateAlbumMeta: (title: String, author: String, description: String) -> Unit,
    onPickCover: () -> Unit,
    onHideGlossaryChange: (Boolean) -> Unit,
    onCustomVoiceProfileChange: (Boolean) -> Unit,
    onMarkRangeCompleted: (fromEp: Int, toEp: Int) -> Unit,
    onResetAllProgress: () -> Unit,
    onUpdateAlbumZip: () -> Unit,
    onAddFilesToAlbum: () -> Unit,
    onOpenCharacters: () -> Unit,
    onOpenGlossary: () -> Unit,
    onOpenVoices: () -> Unit,
    onDeleteAlbum: () -> Unit
) {
    val album = state.selectedAlbum
    var showEditDialog by remember { mutableStateOf(false) }
    var showBatchDialog by remember { mutableStateOf(false) }
    var showConfirmReset by remember { mutableStateOf(false) }
    var showConfirmDelete by remember { mutableStateOf(false) }

    val completedCount = remember(state.chapters, state.chapterProgress) {
        state.chapters.count { ch -> ch.lineCount > 0 && (state.chapterProgress[ch.id] ?: 0) >= ch.lineCount - 1 }
    }
    val pct = if (state.chapters.isNotEmpty()) (completedCount.toFloat() / state.chapters.size.toFloat()).coerceIn(0f, 1f) else 0f

    Column(
        modifier = Modifier
            .fillMaxSize()
            .background(ObsidianBg)
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 8.dp, vertical = 10.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(4.dp)
        ) {
            IconButton(onClick = onBack) {
                Icon(Icons.AutoMirrored.Rounded.ArrowBack, contentDescription = "Back", tint = TextPrimary)
            }
            Text("Novel Details", color = TextPrimary, fontSize = 20.sp, fontWeight = FontWeight.ExtraBold, modifier = Modifier.weight(1f))
            if (album != null) {
                IconButton(onClick = { showEditDialog = true }) {
                    Icon(Icons.Rounded.Edit, contentDescription = "Edit Info", tint = AccentAmber)
                }
            }
        }

        if (album == null) {
            Box(modifier = Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
                Text("No novel selected.", color = TextMuted)
            }
            return@Column
        }

        Column(
            modifier = Modifier
                .weight(1f)
                .fillMaxWidth()
                .verticalScroll(rememberScrollState())
                .padding(horizontal = 16.dp)
                .padding(bottom = 32.dp),
            verticalArrangement = Arrangement.spacedBy(14.dp)
        ) {
            // Hero Cover & Title
            Surface(
                shape = RoundedCornerShape(20.dp),
                color = CardSurface,
                border = BorderStroke(0.75.dp, GlassStroke),
                modifier = Modifier.fillMaxWidth()
            ) {
                Column(modifier = Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(12.dp)) {
                    Row(horizontalArrangement = Arrangement.spacedBy(14.dp), verticalAlignment = Alignment.CenterVertically) {
                        AlbumCoverImage(
                            coverPath = album.coverPath,
                            contentDescription = album.title,
                            modifier = Modifier
                                .size(92.dp)
                                .clip(RoundedCornerShape(16.dp)),
                            maxDimPx = 280
                        )
                        Column(modifier = Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(4.dp)) {
                            Text(album.title, color = TextPrimary, fontSize = 18.sp, fontWeight = FontWeight.ExtraBold, maxLines = 2, overflow = TextOverflow.Ellipsis)
                            if (album.author.isNotBlank()) {
                                Text(album.author, color = AccentAmber, fontSize = 13.sp, fontWeight = FontWeight.Medium)
                            }
                            Text(
                                "${state.chapters.size} episodes • ${state.glossaryEntries.size} glossary terms",
                                color = TextSecondary,
                                fontSize = 12.sp
                            )
                            Text(
                                "${album.bgmTracks.size} BGM • ${album.sfxCues.size} SFX cues",
                                color = TextMuted,
                                fontSize = 11.5.sp
                            )
                        }
                    }

                    if (album.description.isNotBlank()) {
                        Text(
                            album.description,
                            color = TextSecondary,
                            fontSize = 13.sp,
                            lineHeight = 19.sp
                        )
                    }

                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        FilledTonalButton(
                            onClick = { showEditDialog = true },
                            modifier = Modifier.weight(1f),
                            shape = RoundedCornerShape(12.dp),
                            colors = ButtonDefaults.filledTonalButtonColors(containerColor = CardElevated, contentColor = TextPrimary)
                        ) {
                            Icon(Icons.Rounded.Edit, contentDescription = null, modifier = Modifier.size(16.dp))
                            Spacer(Modifier.width(6.dp))
                            Text("Edit Info", fontSize = 12.5.sp)
                        }
                        FilledTonalButton(
                            onClick = onPickCover,
                            modifier = Modifier.weight(1f),
                            shape = RoundedCornerShape(12.dp),
                            colors = ButtonDefaults.filledTonalButtonColors(containerColor = CardElevated, contentColor = AccentAmber)
                        ) {
                            Icon(Icons.Rounded.Image, contentDescription = null, modifier = Modifier.size(16.dp))
                            Spacer(Modifier.width(6.dp))
                            Text("Change Cover", fontSize = 12.5.sp)
                        }
                    }
                }
            }

            // Per-Novel Preferences
            Text("PER-NOVEL PREFERENCES", color = TextMuted, fontSize = 11.sp, fontWeight = FontWeight.Bold, letterSpacing = 0.8.sp)
            Surface(
                shape = RoundedCornerShape(18.dp),
                color = CardSurface,
                border = BorderStroke(0.75.dp, GlassStroke),
                modifier = Modifier.fillMaxWidth()
            ) {
                Column(modifier = Modifier.padding(14.dp), verticalArrangement = Arrangement.spacedBy(12.dp)) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Column(modifier = Modifier.weight(1f).padding(end = 10.dp)) {
                            Text("Hide Glossary on this novel", color = TextPrimary, fontSize = 14.sp, fontWeight = FontWeight.SemiBold)
                            Text(
                                "Removes Glossary from Novel & Player menus. Still accessible in Settings → System.",
                                color = TextSecondary,
                                fontSize = 11.5.sp,
                                lineHeight = 16.sp
                            )
                        }
                        Switch(checked = state.hideGlossaryForAlbum, onCheckedChange = onHideGlossaryChange)
                    }

                    HorizontalDivider(color = GlassStroke)

                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Column(modifier = Modifier.weight(1f).padding(end = 10.dp)) {
                            Text("Custom Voice Profile", color = TextPrimary, fontSize = 14.sp, fontWeight = FontWeight.SemiBold)
                            Text(
                                "Save dedicated N / M / F voices, rate & pitch specifically for this novel.",
                                color = TextSecondary,
                                fontSize = 11.5.sp,
                                lineHeight = 16.sp
                            )
                        }
                        Switch(checked = state.useCustomVoiceProfile, onCheckedChange = onCustomVoiceProfileChange)
                    }

                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        OutlinedButton(
                            onClick = onOpenCharacters,
                            modifier = Modifier.weight(1f),
                            shape = RoundedCornerShape(12.dp)
                        ) {
                            Icon(Icons.Rounded.People, contentDescription = null, tint = AccentAmber, modifier = Modifier.size(16.dp))
                            Spacer(Modifier.width(6.dp))
                            Text("Characters (${state.characters.size})", color = TextPrimary, fontSize = 12.sp, maxLines = 1)
                        }
                    }
                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        OutlinedButton(
                            onClick = onOpenGlossary,
                            modifier = Modifier.weight(1f),
                            shape = RoundedCornerShape(12.dp)
                        ) {
                            Icon(Icons.AutoMirrored.Rounded.MenuBook, contentDescription = null, tint = AccentAmber, modifier = Modifier.size(16.dp))
                            Spacer(Modifier.width(6.dp))
                            Text("Open Glossary", color = TextPrimary, fontSize = 12.sp)
                        }
                        OutlinedButton(
                            onClick = onOpenVoices,
                            modifier = Modifier.weight(1f),
                            shape = RoundedCornerShape(12.dp)
                        ) {
                            Icon(Icons.Rounded.RecordVoiceOver, contentDescription = null, tint = AccentAmber, modifier = Modifier.size(16.dp))
                            Spacer(Modifier.width(6.dp))
                            Text("Tune Voices", color = TextPrimary, fontSize = 12.sp)
                        }
                    }
                }
            }

            // Batch Progress Manager
            Text("PROGRESS MANAGER", color = TextMuted, fontSize = 11.sp, fontWeight = FontWeight.Bold, letterSpacing = 0.8.sp)
            Surface(
                shape = RoundedCornerShape(18.dp),
                color = CardSurface,
                border = BorderStroke(0.75.dp, GlassStroke),
                modifier = Modifier.fillMaxWidth()
            ) {
                Column(modifier = Modifier.padding(14.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Text("Completion", color = TextPrimary, fontSize = 14.sp, fontWeight = FontWeight.SemiBold)
                        Text(
                            "$completedCount / ${state.chapters.size} (${(pct * 100f).roundToInt()}%)",
                            color = AccentAmber,
                            fontSize = 12.5.sp,
                            fontWeight = FontWeight.Bold
                        )
                    }
                    LinearProgressIndicator(
                        progress = { pct },
                        modifier = Modifier.fillMaxWidth().height(6.dp).clip(RoundedCornerShape(50)),
                        color = AccentOrange,
                        trackColor = Color(0x22FFFFFF)
                    )
                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        Button(
                            onClick = { showBatchDialog = true },
                            modifier = Modifier.weight(1.2f),
                            shape = RoundedCornerShape(12.dp),
                            colors = ButtonDefaults.buttonColors(containerColor = AccentOrange, contentColor = Color.White),
                            enabled = state.chapters.isNotEmpty()
                        ) {
                            Icon(Icons.Rounded.DoneAll, contentDescription = null, modifier = Modifier.size(16.dp))
                            Spacer(Modifier.width(6.dp))
                            Text("Mark Range", fontSize = 12.5.sp, fontWeight = FontWeight.Bold)
                        }
                        OutlinedButton(
                            onClick = { showConfirmReset = true },
                            modifier = Modifier.weight(1f),
                            shape = RoundedCornerShape(12.dp),
                            border = BorderStroke(1.dp, MoodBattle.copy(alpha = 0.45f)),
                            enabled = state.chapters.isNotEmpty()
                        ) {
                            Text("Reset All", color = MoodBattle, fontSize = 12.5.sp)
                        }
                    }
                }
            }

            // Listening Stats Snapshot
            Text("LISTENING STATS", color = TextMuted, fontSize = 11.sp, fontWeight = FontWeight.Bold, letterSpacing = 0.8.sp)
            Surface(
                shape = RoundedCornerShape(18.dp),
                color = CardSurface,
                border = BorderStroke(0.75.dp, GlassStroke),
                modifier = Modifier.fillMaxWidth()
            ) {
                Row(
                    modifier = Modifier.fillMaxWidth().padding(14.dp),
                    horizontalArrangement = Arrangement.SpaceEvenly
                ) {
                    StatMiniBlock("Today", formatListeningTime(state.listeningStats.todaySeconds), AccentAmber)
                    StatMiniBlock("Total", formatListeningTime(state.listeningStats.totalSeconds), TextPrimary)
                    StatMiniBlock("Streak", "${state.listeningStats.dailyStreak}d", SuccessGreen)
                }
            }

            // Pack Actions
            Text("PACK MANAGEMENT", color = TextMuted, fontSize = 11.sp, fontWeight = FontWeight.Bold, letterSpacing = 0.8.sp)
            Surface(
                shape = RoundedCornerShape(18.dp),
                color = CardSurface,
                border = BorderStroke(0.75.dp, GlassStroke),
                modifier = Modifier.fillMaxWidth()
            ) {
                Column(modifier = Modifier.padding(14.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        FilledTonalButton(
                            onClick = onUpdateAlbumZip,
                            modifier = Modifier.weight(1f),
                            shape = RoundedCornerShape(12.dp),
                            colors = ButtonDefaults.filledTonalButtonColors(containerColor = CardElevated, contentColor = AccentAmber)
                        ) {
                            Icon(Icons.Rounded.SystemUpdateAlt, contentDescription = null, modifier = Modifier.size(16.dp))
                            Spacer(Modifier.width(6.dp))
                            Text("Update ZIP", fontSize = 12.sp)
                        }
                        FilledTonalButton(
                            onClick = onAddFilesToAlbum,
                            modifier = Modifier.weight(1f),
                            shape = RoundedCornerShape(12.dp),
                            colors = ButtonDefaults.filledTonalButtonColors(containerColor = CardElevated, contentColor = TextPrimary)
                        ) {
                            Icon(Icons.Rounded.Add, contentDescription = null, modifier = Modifier.size(16.dp))
                            Spacer(Modifier.width(6.dp))
                            Text("Add Files", fontSize = 12.sp)
                        }
                    }
                    OutlinedButton(
                        onClick = { showConfirmDelete = true },
                        modifier = Modifier.fillMaxWidth(),
                        shape = RoundedCornerShape(12.dp),
                        border = BorderStroke(1.dp, MoodBattle.copy(alpha = 0.45f))
                    ) {
                        Icon(Icons.Rounded.DeleteOutline, contentDescription = null, tint = MoodBattle, modifier = Modifier.size(17.dp))
                        Spacer(Modifier.width(6.dp))
                        Text("Remove Novel from Shelf", color = MoodBattle, fontWeight = FontWeight.SemiBold)
                    }
                }
            }
        }
    }

    if (showEditDialog && album != null) {
        var title by remember(album.id) { mutableStateOf(album.title) }
        var author by remember(album.id) { mutableStateOf(album.author) }
        var desc by remember(album.id) { mutableStateOf(album.description) }
        AlertDialog(
            onDismissRequest = { showEditDialog = false },
            containerColor = DeepSurface,
            title = { Text("Edit Novel Info", color = TextPrimary, fontWeight = FontWeight.Bold) },
            text = {
                Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    OutlinedTextField(value = title, onValueChange = { title = it }, singleLine = true, label = { Text("Title") }, modifier = Modifier.fillMaxWidth())
                    OutlinedTextField(value = author, onValueChange = { author = it }, singleLine = true, label = { Text("Author") }, modifier = Modifier.fillMaxWidth())
                    OutlinedTextField(value = desc, onValueChange = { desc = it }, label = { Text("Synopsis") }, minLines = 3, maxLines = 6, modifier = Modifier.fillMaxWidth())
                }
            },
            confirmButton = {
                Button(
                    onClick = {
                        onUpdateAlbumMeta(title.trim().ifBlank { album.title }, author.trim(), desc.trim())
                        showEditDialog = false
                    },
                    colors = ButtonDefaults.buttonColors(containerColor = AccentOrange, contentColor = Color.White)
                ) { Text("Save") }
            },
            dismissButton = {
                TextButton(onClick = { showEditDialog = false }) { Text("Cancel", color = TextSecondary) }
            }
        )
    }

    if (showBatchDialog) {
        val firstEp = state.chapters.firstOrNull()?.number ?: 1
        val lastEp = state.chapters.lastOrNull()?.number ?: firstEp
        var fromText by remember { mutableStateOf(firstEp.toString()) }
        var toText by remember { mutableStateOf(lastEp.toString()) }
        AlertDialog(
            onDismissRequest = { showBatchDialog = false },
            containerColor = DeepSurface,
            title = { Text("Mark Episodes Complete", color = TextPrimary, fontWeight = FontWeight.Bold) },
            text = {
                Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    Text("Mark a range of episodes as finished (Ep $firstEp–$lastEp available).", color = TextSecondary, fontSize = 12.sp)
                    Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                        OutlinedTextField(
                            value = fromText,
                            onValueChange = { fromText = it.filter { c -> c.isDigit() } },
                            label = { Text("From Ep") },
                            singleLine = true,
                            keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
                            modifier = Modifier.weight(1f)
                        )
                        OutlinedTextField(
                            value = toText,
                            onValueChange = { toText = it.filter { c -> c.isDigit() } },
                            label = { Text("To Ep") },
                            singleLine = true,
                            keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
                            modifier = Modifier.weight(1f)
                        )
                    }
                }
            },
            confirmButton = {
                Button(
                    onClick = {
                        val f = fromText.toIntOrNull() ?: firstEp
                        val t = toText.toIntOrNull() ?: lastEp
                        onMarkRangeCompleted(f, t)
                        showBatchDialog = false
                    },
                    colors = ButtonDefaults.buttonColors(containerColor = AccentOrange, contentColor = Color.White)
                ) { Text("Mark Done") }
            },
            dismissButton = {
                TextButton(onClick = { showBatchDialog = false }) { Text("Cancel", color = TextSecondary) }
            }
        )
    }

    if (showConfirmReset && album != null) {
        AlertDialog(
            onDismissRequest = { showConfirmReset = false },
            containerColor = DeepSurface,
            title = { Text("Reset All Progress?", color = TextPrimary, fontWeight = FontWeight.Bold) },
            text = { Text("Reset playback progress to line 1 for every episode in ${album.title}?", color = TextSecondary) },
            confirmButton = {
                Button(
                    onClick = {
                        onResetAllProgress()
                        showConfirmReset = false
                    },
                    colors = ButtonDefaults.buttonColors(containerColor = MoodBattle, contentColor = Color.White)
                ) { Text("Reset All") }
            },
            dismissButton = {
                TextButton(onClick = { showConfirmReset = false }) { Text("Cancel", color = TextSecondary) }
            }
        )
    }

    if (showConfirmDelete && album != null) {
        AlertDialog(
            onDismissRequest = { showConfirmDelete = false },
            containerColor = DeepSurface,
            title = { Text("Remove Novel?", color = TextPrimary, fontWeight = FontWeight.Bold) },
            text = { Text("Delete \"${album.title}\" and all its imported chapters & audio from SwarKatha?", color = TextSecondary) },
            confirmButton = {
                Button(
                    onClick = {
                        showConfirmDelete = false
                        onDeleteAlbum()
                    },
                    colors = ButtonDefaults.buttonColors(containerColor = MoodBattle, contentColor = Color.White)
                ) { Text("Remove") }
            },
            dismissButton = {
                TextButton(onClick = { showConfirmDelete = false }) { Text("Cancel", color = TextSecondary) }
            }
        )
    }
}

@Composable
private fun StatMiniBlock(label: String, value: String, valueColor: Color) {
    Column(horizontalAlignment = Alignment.CenterHorizontally, verticalArrangement = Arrangement.spacedBy(2.dp)) {
        Text(value, color = valueColor, fontSize = 18.sp, fontWeight = FontWeight.ExtraBold)
        Text(label, color = TextMuted, fontSize = 11.5.sp)
    }
}
