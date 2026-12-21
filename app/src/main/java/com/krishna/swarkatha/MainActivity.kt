package com.krishna.swarkatha

import android.Manifest
import android.os.Build
import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.compose.setContent
import androidx.activity.result.contract.ActivityResultContracts
import androidx.activity.viewModels
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Pause
import androidx.compose.material.icons.rounded.PlayArrow
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.krishna.swarkatha.ui.components.AlbumCoverImage
import com.krishna.swarkatha.ui.screens.CastSheet
import com.krishna.swarkatha.ui.screens.LibraryScreen
import com.krishna.swarkatha.ui.screens.PlayerScreen
import com.krishna.swarkatha.ui.screens.ToolsSheet
import com.krishna.swarkatha.ui.screens.ToolsSheet
import com.krishna.swarkatha.ui.theme.*

class MainActivity : ComponentActivity() {
    private val vm: PlayerViewModel by viewModels()

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        setContent {
            DivyaAmarTheme {
                val state by vm.state.collectAsState()
                var showPlayer by remember { mutableStateOf(false) }
                var showCastSheet by remember { mutableStateOf(false) }
                var showToolsSheet by remember { mutableStateOf(false) }
                var pendingBgmGroup by remember { mutableStateOf("calm") }
                var showToolsSheet by remember { mutableStateOf(false) }
                var pendingBgmGroup by remember { mutableStateOf("calm") }

                val notifPermissionLauncher = rememberLauncherForActivityResult(
                    contract = ActivityResultContracts.RequestPermission()
                ) { /* Optional for lock-screen controls */ }

                LaunchedEffect(Unit) {
                    if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
                        notifPermissionLauncher.launch(Manifest.permission.POST_NOTIFICATIONS)
                    }
                }

                val importNewPackLauncher = rememberLauncherForActivityResult(
                    contract = ActivityResultContracts.OpenMultipleDocuments()
                ) { uris ->
                    if (uris.isNotEmpty()) vm.importPack(uris, intoCurrentAlbum = false)
                }

                val addFilesToAlbumLauncher = rememberLauncherForActivityResult(
                    contract = ActivityResultContracts.OpenMultipleDocuments()
                ) { uris ->
                    if (uris.isNotEmpty()) vm.importPack(uris, intoCurrentAlbum = true)
                }

                val bgmGroupLauncher = rememberLauncherForActivityResult(
                    contract = ActivityResultContracts.OpenMultipleDocuments()
                ) { uris ->
                    if (uris.isNotEmpty()) vm.importBgmToGroup(pendingBgmGroup, uris)
                }

                val bgmGroupLauncher = rememberLauncherForActivityResult(
                    contract = ActivityResultContracts.OpenMultipleDocuments()
                ) { uris ->
                    if (uris.isNotEmpty()) vm.importBgmToGroup(pendingBgmGroup, uris)
                }

                val coverPickerLauncher = rememberLauncherForActivityResult(
                    contract = ActivityResultContracts.GetContent()
                ) { uri ->
                    if (uri != null) vm.updateAlbumCover(uri)
                }

                Box(
                    modifier = Modifier
                        .fillMaxSize()
                        .background(ObsidianBg)
                        .safeDrawingPadding()
                ) {
                    if (showPlayer && state.currentChapter != null) {
                        PlayerScreen(
                            state = state,
                            onTogglePlay = { vm.togglePlayPause() },
                            onPrevLine = { vm.prevLine() },
                            onNextLine = { vm.nextLine() },
                            onPrevChapter = { vm.prevChapter() },
                            onNextChapter = { vm.nextChapter() },
                            onSeekLine = { vm.seekToLine(it) },
                            onOpenCast = { showCastSheet = true },
                            onCycleSpeed = { vm.cycleGlobalSpeed() },
                            onCycleSleepTimer = { vm.cycleSleepTimer() },
                            onBackToLibrary = { showPlayer = false }
                        )
                    } else {
                        LibraryScreen(
                            state = state,
                            onSearchChange = { vm.updateSearch(it) },
                            onSelectAlbum = { vm.selectAlbum(it.id) },
                            onDeleteAlbum = { vm.deleteAlbum(it.id) },
                            onPickAlbumCover = { coverPickerLauncher.launch("image/*") },
                            onSelectChapter = { ch ->
                                vm.selectChapter(ch.id, startPlaying = true)
                                showPlayer = true
                            },
                            onImportNewPack = {
                                importNewPackLauncher.launch(arrayOf("*/*"))
                            },
                            onAddFilesToAlbum = {
                                addFilesToAlbumLauncher.launch(arrayOf("*/*"))
                            },
                            onOpenCast = { showCastSheet = true },
                            onResumeClick = { showPlayer = true }
                        )

                        // Floating Mini-Player showing imported album cover
                        val cur = state.currentChapter
                        if (cur != null) {
                            Surface(
                                modifier = Modifier
                                    .align(Alignment.BottomCenter)
                                    .padding(14.dp)
                                    .fillMaxWidth()
                                    .clickable { showPlayer = true },
                                shape = RoundedCornerShape(20.dp),
                                color = CardElevated,
                                shadowElevation = 10.dp
                            ) {
                                Row(
                                    modifier = Modifier.padding(horizontal = 12.dp, vertical = 10.dp),
                                    verticalAlignment = Alignment.CenterVertically,
                                    horizontalArrangement = Arrangement.spacedBy(12.dp)
                                ) {
                                    AlbumCoverImage(
                                        coverPath = state.selectedAlbum?.coverPath,
                                        contentDescription = null,
                                        modifier = Modifier
                                            .size(44.dp)
                                            .clip(RoundedCornerShape(12.dp))
                                    )
                                    Column(modifier = Modifier.weight(1f)) {
                                        Text(
                                            text = "Ch ${cur.number} • Line ${state.currentLineIndex + 1}/${cur.lineCount}",
                                            style = MaterialTheme.typography.labelMedium,
                                            color = AccentAmber
                                        )
                                        Text(
                                            text = state.currentLine?.text ?: cur.title,
                                            style = MaterialTheme.typography.bodyMedium,
                                            color = TextPrimary,
                                            maxLines = 1,
                                            overflow = TextOverflow.Ellipsis
                                        )
                                    }
                                    IconButton(onClick = { vm.togglePlayPause() }) {
                                        Icon(
                                            imageVector = if (state.isPlaying) Icons.Rounded.Pause else Icons.Rounded.PlayArrow,
                                            contentDescription = "Play/Pause",
                                            tint = AccentOrange,
                                            modifier = Modifier.size(30.dp)
                                        )
                                    }
                                }
                            }
                        }
                    }

                    // Import Summary Dialog showing cover icon, BGM, SFX & chapters
                    state.lastImportSummary?.let { summary ->
                        AlertDialog(
                            onDismissRequest = { vm.dismissImportSummary() },
                            containerColor = DeepSurface,
                            title = { Text("Pack Imported!", color = TextPrimary, fontWeight = FontWeight.Bold) },
                            text = {
                                Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                                    Row(
                                        verticalAlignment = Alignment.CenterVertically,
                                        horizontalArrangement = Arrangement.spacedBy(12.dp)
                                    ) {
                                        AlbumCoverImage(
                                            coverPath = summary.album.coverPath,
                                            contentDescription = null,
                                            modifier = Modifier.size(56.dp).clip(RoundedCornerShape(14.dp))
                                        )
                                        Column {
                                            Text(summary.album.title, color = TextPrimary, fontWeight = FontWeight.SemiBold)
                                            Text(
                                                if (summary.hasCover) "Album cover loaded" else "No cover (tap icon to set)",
                                                color = TextMuted,
                                                style = MaterialTheme.typography.bodyMedium
                                            )
                                        }
                                    }
                                    Text("• Chapters: ${summary.chaptersAdded} (total ${summary.album.chapterCount})", color = TextPrimary)
                                    Text("• BGM tracks: ${summary.bgmAdded} ${if (summary.album.bgmTracks.isNotEmpty()) "(${summary.album.bgmTracks.joinToString()})" else ""}", color = TextPrimary)
                                    Text("• SFX cues: ${summary.sfxAdded} ${if (summary.album.sfxCues.isNotEmpty()) "(${summary.album.sfxCues.joinToString()})" else ""}", color = TextPrimary)
                                }
                            },
                            confirmButton = {
                                Button(
                                    onClick = { vm.dismissImportSummary() },
                                    colors = ButtonDefaults.buttonColors(containerColor = AccentOrange, contentColor = ObsidianBg)
                                ) { Text("Done", fontWeight = FontWeight.Bold) }
                            }
                        )
                    }

                    state.errorMessage?.let { err ->
                        AlertDialog(
                            onDismissRequest = { vm.dismissImportSummary() },
                            containerColor = DeepSurface,
                            title = { Text("Import Issue", color = TextPrimary) },
                            text = { Text(err, color = TextSecondary) },
                            confirmButton = {
                                TextButton(onClick = { vm.dismissImportSummary() }) {
                                    Text("OK", color = AccentAmber)
                                }
                            }
                        )
                    }

                    if (showCastSheet) {
                        CastSheet(
                            state = state,
                            onDismiss = { showCastSheet = false },
                            onApplyPreset = { vm.applyVoicePreset(it) },
                            onUpdateCast = { role, cfg -> vm.updateCastConfig(role, cfg) },
                            onTestThreeVoices = { vm.testThreeVoices() },
                            onBgmEnabledChange = { vm.updateBgmEnabled(it) },
                            onBgmVolumeChange = { vm.updateBgmVolume(it) },
                            onSfxEnabledChange = { vm.updateSfxEnabled(it) },
                            onImportBgmGroup = { grp ->
                                pendingBgmGroup = grp
                                bgmGroupLauncher.launch(arrayOf("audio/*", "*/*"))
                            },
                            onOpenTools = {
                                showCastSheet = false
                                showToolsSheet = true
                                vm.scanActiveAlbum()
                            },
                            onClearCache = { vm.clearPreloadBufferManually() }
                        )
                    }
                }
            }
        }
    }
}
