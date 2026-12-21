package com.krishna.swarkatha

import android.Manifest
import android.os.Build
import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.activity.result.contract.ActivityResultContracts
import androidx.activity.viewModels
import androidx.compose.foundation.BorderStroke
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
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.krishna.swarkatha.ui.components.AlbumCoverImage
import com.krishna.swarkatha.ui.screens.CastSheet
import com.krishna.swarkatha.ui.screens.LibraryScreen
import com.krishna.swarkatha.ui.screens.PlayerScreen
import com.krishna.swarkatha.ui.screens.ToolsSheet
import com.krishna.swarkatha.ui.theme.*

class MainActivity : ComponentActivity() {
    private val vm: PlayerViewModel by viewModels()

    override fun onPause() {
        super.onPause()
        vm.persistPlaybackPositionNow()
    }

    override fun onStop() {
        super.onStop()
        vm.persistPlaybackPositionNow()
    }

    override fun onResume() {
        super.onResume()
        vm.refreshBatteryStatus()
    }

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        enableEdgeToEdge()
        setContent {
            DivyaAmarTheme {
                val context = LocalContext.current
                val state by vm.state.collectAsState()
                var showPlayer by remember { mutableStateOf(false) }
                var showSettingsSheet by remember { mutableStateOf(false) }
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

                val updatePackLauncher = rememberLauncherForActivityResult(
                    contract = ActivityResultContracts.OpenDocument()
                ) { uri ->
                    if (uri != null) vm.updateActiveAlbumFromZip(uri)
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

                val coverPickerLauncher = rememberLauncherForActivityResult(
                    contract = ActivityResultContracts.GetContent()
                ) { uri ->
                    if (uri != null) vm.updateAlbumCover(uri)
                }

                val exportBackupLauncher = rememberLauncherForActivityResult(
                    contract = ActivityResultContracts.CreateDocument("application/zip")
                ) { uri ->
                    if (uri != null) vm.exportBackup(uri)
                }

                val restoreBackupLauncher = rememberLauncherForActivityResult(
                    contract = ActivityResultContracts.OpenDocument()
                ) { uri ->
                    if (uri != null) vm.restoreBackup(uri)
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
                            onSelectChapter = { vm.selectChapter(it.id, startPlaying = true) },
                            onSeekLine = { vm.seekToLine(it) },
                            onOpenCast = { showSettingsSheet = true },
                            onCycleSpeed = { vm.cycleGlobalSpeed() },
                            onCycleSleepTimer = { vm.cycleSleepTimer() },
                            onPreloadNow = { vm.triggerPreload10Chapters() },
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
                            onImportNewPack = { importNewPackLauncher.launch(arrayOf("*/*")) },
                            onAddFilesToAlbum = { addFilesToAlbumLauncher.launch(arrayOf("*/*")) },
                            onUpdateAlbumZip = { updatePackLauncher.launch(arrayOf("application/zip", "*/*")) },
                            onOpenSettings = { showSettingsSheet = true },
                            onOpenTools = {
                                showToolsSheet = true
                                vm.scanActiveAlbum()
                            },
                            onPreloadNow = { vm.triggerPreload10Chapters() },
                            onResumeClick = { showPlayer = true }
                        )

                        // Floating frosted-glass SimpMusic Mini-Player
                        val cur = state.currentChapter
                        if (cur != null) {
                            val progress = if (cur.lineCount > 0) {
                                (state.currentLineIndex.toFloat() / cur.lineCount.toFloat()).coerceIn(0f, 1f)
                            } else 0f

                            Box(
                                modifier = Modifier
                                    .align(Alignment.BottomCenter)
                                    .fillMaxWidth()
                                    .padding(horizontal = 14.dp, vertical = 12.dp)
                            ) {
                            Surface(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .clickable { showPlayer = true },
                                shape = RoundedCornerShape(18.dp),
                                color = Color(0xF014141A),
                                border = BorderStroke(0.75.dp, GlassStroke),
                                shadowElevation = 16.dp
                            ) {
                                Column {
                                    Row(
                                        modifier = Modifier.padding(start = 10.dp, end = 10.dp, top = 8.dp, bottom = 7.dp),
                                        verticalAlignment = Alignment.CenterVertically,
                                        horizontalArrangement = Arrangement.spacedBy(12.dp)
                                    ) {
                                        AlbumCoverImage(
                                            coverPath = state.selectedAlbum?.coverPath,
                                            contentDescription = null,
                                            modifier = Modifier
                                                .size(44.dp)
                                                .clip(RoundedCornerShape(10.dp))
                                        )
                                        Column(modifier = Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(1.dp)) {
                                            Text(
                                                text = if (cur.title.startsWith("अध्याय") || cur.title.startsWith("Ep ")) cur.title else "Ep ${cur.number}: ${cur.title}",
                                                color = TextPrimary,
                                                fontSize = 13.5.sp,
                                                fontWeight = FontWeight.Bold,
                                                maxLines = 1,
                                                overflow = TextOverflow.Ellipsis
                                            )
                                            Text(
                                                text = state.currentLine?.text ?: "Line ${state.currentLineIndex + 1}/${cur.lineCount}",
                                                color = TextSecondary,
                                                fontSize = 11.5.sp,
                                                maxLines = 1,
                                                overflow = TextOverflow.Ellipsis
                                            )
                                        }
                                        Surface(
                                            modifier = Modifier
                                                .size(38.dp)
                                                .clickable { vm.togglePlayPause() },
                                            shape = CircleShape,
                                            color = Color.White
                                        ) {
                                            Box(contentAlignment = Alignment.Center) {
                                                Icon(
                                                    imageVector = if (state.isPlaying) Icons.Rounded.Pause else Icons.Rounded.PlayArrow,
                                                    contentDescription = "Play/Pause",
                                                    tint = Color.Black,
                                                    modifier = Modifier.size(22.dp)
                                                )
                                            }
                                        }
                                    }
                                    LinearProgressIndicator(
                                        progress = { progress },
                                        modifier = Modifier
                                            .fillMaxWidth()
                                            .height(2.dp),
                                        color = AccentAmber,
                                        trackColor = Color(0x22FFFFFF)
                                    )
                                }
                            }
                            }
                        }
                    }

                    state.lastImportSummary?.let { summary ->
                        AlertDialog(
                            onDismissRequest = { vm.dismissImportSummary() },
                            containerColor = DeepSurface,
                            title = { Text("Pack Imported!", color = TextPrimary, fontWeight = FontWeight.Bold) },
                            text = {
                                Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                                    Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                                        AlbumCoverImage(summary.album.coverPath, null, Modifier.size(56.dp).clip(RoundedCornerShape(14.dp)))
                                        Column {
                                            Text(summary.album.title, color = TextPrimary, fontWeight = FontWeight.SemiBold)
                                            Text(if (summary.hasCover) "Album cover loaded" else "No cover", color = TextMuted, style = MaterialTheme.typography.bodyMedium)
                                        }
                                    }
                                    Text("• Episodes: ${summary.chaptersAdded} (total ${summary.album.chapterCount})", color = TextPrimary)
                                    Text("• BGM tracks: ${summary.bgmAdded}", color = TextPrimary)
                                    Text("• SFX cues: ${summary.sfxAdded}", color = TextPrimary)
                                }
                            },
                            confirmButton = {
                                Button(
                                    onClick = { vm.dismissImportSummary() },
                                    colors = ButtonDefaults.buttonColors(containerColor = Color.White, contentColor = Color.Black)
                                ) { Text("Done", color = Color.Black, fontWeight = FontWeight.Bold) }
                            }
                        )
                    }

                    state.infoMessage?.let { msg ->
                        AlertDialog(
                            onDismissRequest = { vm.clearInfoMessage() },
                            containerColor = DeepSurface,
                            title = { Text("SwarKatha", color = AccentAmber) },
                            text = { Text(msg, color = TextPrimary) },
                            confirmButton = {
                                TextButton(onClick = { vm.clearInfoMessage() }) { Text("OK", color = Color.White) }
                            }
                        )
                    }

                    if (showToolsSheet) {
                        ToolsSheet(
                            state = state,
                            onDismiss = { showToolsSheet = false },
                            onScanAlbum = { vm.scanActiveAlbum() },
                            onFixAlbum = { vm.fixActiveAlbum() },
                            onAddGlossaryRule = { f, r -> vm.addGlossaryRule(f, r) },
                            onRemoveGlossaryRule = { vm.removeGlossaryRule(it) },
                            onAddChaptersClick = {
                                showToolsSheet = false
                                addFilesToAlbumLauncher.launch(arrayOf("*/*"))
                            }
                        )
                    }

                    if (showSettingsSheet) {
                        CastSheet(
                            state = state,
                            onDismiss = { showSettingsSheet = false },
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
                            onPreloadEnabledChange = { vm.setPreloadEnabled(it) },
                            onWakeLockEnabledChange = { vm.setWakeLockEnabled(it) },
                            onOpenBatterySettings = { vm.openBatteryOptimizationSettings(context) },
                            onTriggerPreload10 = { vm.triggerPreload10Chapters() },
                            onExportBackup = { exportBackupLauncher.launch("SwarKatha_Backup.zip") },
                            onRestoreBackup = { restoreBackupLauncher.launch(arrayOf("application/zip", "*/*")) },
                            onOpenTools = {
                                showSettingsSheet = false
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
