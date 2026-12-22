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
import androidx.compose.material.icons.rounded.ChevronLeft
import androidx.compose.material.icons.rounded.ChevronRight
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
import com.krishna.swarkatha.ui.components.PlayingBars
import com.krishna.swarkatha.ui.screens.BookmarksSheet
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
                val snackbarHostState = remember { SnackbarHostState() }

                var showPlayer by remember { mutableStateOf(false) }
                var showSettingsSheet by remember { mutableStateOf(false) }
                var showToolsSheet by remember { mutableStateOf(false) }
                var toolsInitialTab by remember { mutableIntStateOf(0) }
                var showBookmarksSheet by remember { mutableStateOf(false) }
                var pendingBgmGroup by remember { mutableStateOf("calm") }

                LaunchedEffect(state.toastMessage) {
                    val msg = state.toastMessage
                    if (!msg.isNullOrBlank()) {
                        snackbarHostState.showSnackbar(
                            message = msg,
                            duration = SnackbarDuration.Short
                        )
                        vm.clearToast()
                    }
                }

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

                val importGlossaryLauncher = rememberLauncherForActivityResult(
                    contract = ActivityResultContracts.OpenDocument()
                ) { uri ->
                    if (uri != null) vm.importGlossaryEntriesFromUri(uri)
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
                            onToggleBookmark = { vm.toggleBookmark(it) },
                            onOpenBookmarks = { showBookmarksSheet = true },
                            onOpenGlossary = {
                                toolsInitialTab = 0
                                showToolsSheet = true
                            },
                            onOpenCast = { showSettingsSheet = true },
                            onCycleSpeed = { vm.cycleGlobalSpeed() },
                            onCycleSleepTimer = { vm.cycleSleepTimer() },
                            onAdjustScriptFont = { vm.adjustScriptFontSize(it) },
                            onPreloadNow = { vm.triggerPreload10Chapters() },
                            onBackToLibrary = { showPlayer = false },
                            onToast = { vm.showToast(it) }
                        )
                    } else {
                        LibraryScreen(
                            state = state,
                            onSearchChange = { vm.updateSearch(it) },
                            onSelectAlbum = { vm.selectAlbum(it.id) },
                            onDeleteAlbum = { vm.deleteAlbum(it.id) },
                            onUpdateAlbumMeta = { t, a, d -> vm.updateAlbumMeta(t, a, d) },
                            onPickAlbumCover = { coverPickerLauncher.launch("image/*") },
                            onSelectChapter = { ch ->
                                vm.selectChapter(ch.id, startPlaying = true)
                                showPlayer = true
                            },
                            onMarkChapterCompleted = { vm.markChapterCompleted(it.id) },
                            onResetChapterProgress = { vm.resetChapterProgress(it.id) },
                            onSetSortOrder = { vm.setChapterSortOrder(it) },
                            onImportNewPack = { importNewPackLauncher.launch(arrayOf("*/*")) },
                            onAddFilesToAlbum = { addFilesToAlbumLauncher.launch(arrayOf("*/*")) },
                            onUpdateAlbumZip = { updatePackLauncher.launch(arrayOf("application/zip", "*/*")) },
                            onOpenSettings = { showSettingsSheet = true },
                            onOpenTools = {
                                toolsInitialTab = 0
                                showToolsSheet = true
                            },
                            onOpenBookmarks = { showBookmarksSheet = true },
                            onPreloadNow = { vm.triggerPreload10Chapters() },
                            onResumeClick = { showPlayer = true }
                        )

                        // Floating frosted-glass Mini-Player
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
                                            modifier = Modifier.padding(start = 10.dp, end = 8.dp, top = 8.dp, bottom = 7.dp),
                                            verticalAlignment = Alignment.CenterVertically,
                                            horizontalArrangement = Arrangement.spacedBy(10.dp)
                                        ) {
                                            AlbumCoverImage(
                                                coverPath = state.selectedAlbum?.coverPath,
                                                contentDescription = null,
                                                modifier = Modifier
                                                    .size(44.dp)
                                                    .clip(RoundedCornerShape(10.dp)),
                                                maxDimPx = 128
                                            )
                                            Column(modifier = Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(1.dp)) {
                                                Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                                                    if (state.isPlaying) {
                                                        PlayingBars(color = AccentAmber, maxHeight = 11.dp, barWidth = 2.dp, isPlaying = true)
                                                    }
                                                    Text(
                                                        text = if (cur.title.startsWith("अध्याय") || cur.title.startsWith("Ep ")) cur.title else "Ep ${cur.number}: ${cur.title}",
                                                        color = TextPrimary,
                                                        fontSize = 13.5.sp,
                                                        fontWeight = FontWeight.Bold,
                                                        maxLines = 1,
                                                        overflow = TextOverflow.Ellipsis
                                                    )
                                                }
                                                Text(
                                                    text = state.currentLine?.text ?: "Line ${state.currentLineIndex + 1}/${cur.lineCount}",
                                                    color = TextSecondary,
                                                    fontSize = 11.5.sp,
                                                    maxLines = 1,
                                                    overflow = TextOverflow.Ellipsis
                                                )
                                            }
                                            IconButton(onClick = { vm.prevLine() }, modifier = Modifier.size(30.dp)) {
                                                Icon(Icons.Rounded.ChevronLeft, contentDescription = "Prev Line", tint = TextSecondary, modifier = Modifier.size(22.dp))
                                            }
                                            Surface(
                                                modifier = Modifier
                                                    .size(36.dp)
                                                    .clickable { vm.togglePlayPause() },
                                                shape = CircleShape,
                                                color = Color.White
                                            ) {
                                                Box(contentAlignment = Alignment.Center) {
                                                    Icon(
                                                        imageVector = if (state.isPlaying) Icons.Rounded.Pause else Icons.Rounded.PlayArrow,
                                                        contentDescription = "Play/Pause",
                                                        tint = Color.Black,
                                                        modifier = Modifier.size(21.dp)
                                                    )
                                                }
                                            }
                                            IconButton(onClick = { vm.nextLine() }, modifier = Modifier.size(30.dp)) {
                                                Icon(Icons.Rounded.ChevronRight, contentDescription = "Next Line", tint = TextSecondary, modifier = Modifier.size(22.dp))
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

                    // Non-blocking toast snackbar host
                    SnackbarHost(
                        hostState = snackbarHostState,
                        modifier = Modifier
                            .align(Alignment.BottomCenter)
                            .padding(bottom = if (!showPlayer && state.currentChapter != null) 84.dp else 18.dp, start = 16.dp, end = 16.dp)
                    ) { data ->
                        Surface(
                            shape = RoundedCornerShape(50),
                            color = CardElevated,
                            border = BorderStroke(0.75.dp, AccentAmber.copy(alpha = 0.45f)),
                            shadowElevation = 10.dp
                        ) {
                            Text(
                                text = data.visuals.message,
                                color = TextPrimary,
                                fontSize = 12.5.sp,
                                fontWeight = FontWeight.Medium,
                                modifier = Modifier.padding(horizontal = 18.dp, vertical = 10.dp)
                            )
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
                                        AlbumCoverImage(summary.album.coverPath, null, Modifier.size(56.dp).clip(RoundedCornerShape(14.dp)), maxDimPx = 160)
                                        Column {
                                            Text(summary.album.title, color = TextPrimary, fontWeight = FontWeight.SemiBold)
                                            Text(if (summary.hasCover) "Album cover loaded" else "No cover", color = TextMuted, style = MaterialTheme.typography.bodyMedium)
                                        }
                                    }
                                    Text("• Episodes: ${summary.chaptersAdded} (total ${summary.album.chapterCount})", color = TextPrimary)
                                    Text("• BGM tracks: ${summary.bgmAdded}", color = TextPrimary)
                                    Text("• SFX cues: ${summary.sfxAdded}", color = TextPrimary)
                                    if (summary.glossaryAdded > 0) {
                                        Text("• Glossary terms: ${summary.glossaryAdded}", color = AccentAmber)
                                    }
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

                    state.errorMessage?.let { err ->
                        AlertDialog(
                            onDismissRequest = { vm.dismissImportSummary() },
                            containerColor = DeepSurface,
                            title = { Text("Import Issue", color = MoodBattle, fontWeight = FontWeight.Bold) },
                            text = { Text(err, color = TextPrimary) },
                            confirmButton = {
                                TextButton(onClick = { vm.dismissImportSummary() }) { Text("OK", color = Color.White) }
                            }
                        )
                    }

                    state.infoMessage?.let { msg ->
                        AlertDialog(
                            onDismissRequest = { vm.clearInfoMessage() },
                            containerColor = DeepSurface,
                            title = { Text("SwarKatha", color = AccentAmber, fontWeight = FontWeight.Bold) },
                            text = { Text(msg, color = TextPrimary) },
                            confirmButton = {
                                TextButton(onClick = { vm.clearInfoMessage() }) { Text("OK", color = Color.White) }
                            }
                        )
                    }

                    if (showBookmarksSheet) {
                        BookmarksSheet(
                            state = state,
                            onDismiss = { showBookmarksSheet = false },
                            onJumpToBookmark = { bm ->
                                vm.jumpToBookmark(bm)
                                showPlayer = true
                            },
                            onRemoveBookmark = { vm.removeBookmark(it) },
                            onUpdateNote = { id, note -> vm.updateBookmarkNote(id, note) },
                            onClearNovelBookmarks = { vm.clearBookmarksForAlbum(it) }
                        )
                    }

                    if (showToolsSheet) {
                        ToolsSheet(
                            state = state,
                            initialTab = toolsInitialTab,
                            onDismiss = { showToolsSheet = false },
                            onScanAlbum = { vm.scanActiveAlbum() },
                            onFixAlbum = { vm.fixActiveAlbum() },
                            onApplyGlossaryLiveChange = { vm.updateApplyGlossaryLive(it) },
                            onAddGlossaryRule = { f, r -> vm.addGlossaryRule(f, r) },
                            onUpdateGlossaryRule = { old, f, r -> vm.updateGlossaryRule(old, f, r) },
                            onRemoveGlossaryRule = { vm.removeGlossaryRule(it) },
                            onResetGlossaryRules = { vm.resetGlossaryRulesToDefault() },
                            onImportBulkRules = { vm.importBulkGlossaryRules(it) },
                            onAutoCategorizeGlossary = { vm.autoCategorizeGlossary() },
                            onAddGlossaryEntry = { term, alias, cat, desc, pron ->
                                vm.addGlossaryEntry(term, alias, cat, desc, pron)
                            },
                            onUpdateGlossaryEntry = { vm.updateGlossaryEntry(it) },
                            onRemoveGlossaryEntry = { vm.removeGlossaryEntry(it) },
                            onImportGlossaryEntriesJson = { vm.importGlossaryEntriesJson(it) },
                            onImportGlossaryFileClick = {
                                importGlossaryLauncher.launch(arrayOf("application/json", "text/plain", "*/*"))
                            },
                            onFindTermMatchesAsync = { q, a, cb -> vm.findTermMatchesAsync(q, a, cb) },
                            onJumpToMatch = { chId, lineIdx ->
                                vm.jumpToMatch(chId, lineIdx, startPlaying = false)
                                showPlayer = true
                            },
                            onAddChaptersClick = {
                                showToolsSheet = false
                                addFilesToAlbumLauncher.launch(arrayOf("*/*"))
                            },
                            onCopyToast = { vm.showToast(it) }
                        )
                    }

                    if (showSettingsSheet) {
                        CastSheet(
                            state = state,
                            onDismiss = { showSettingsSheet = false },
                            onApplyPreset = { vm.applyVoicePreset(it) },
                            onUpdateCast = { role, cfg -> vm.updateCastConfig(role, cfg) },
                            onResetCastRole = { vm.resetCastRole(it) },
                            onTestSingleVoice = { vm.testSingleVoice(it) },
                            onTestThreeVoices = { vm.testThreeVoices() },
                            onApplyGlossaryLiveChange = { vm.updateApplyGlossaryLive(it) },
                            onLinePauseMsChange = { vm.updateLinePauseMs(it) },
                            onAutoNextChapterChange = { vm.updateAutoNextChapter(it) },
                            onSetSleepTimerMinutes = { vm.setSleepTimerMinutes(it) },
                            onBgmEnabledChange = { vm.updateBgmEnabled(it) },
                            onBgmVolumeChange = { vm.updateBgmVolume(it) },
                            onSfxEnabledChange = { vm.updateSfxEnabled(it) },
                            onPreviewBgmGroup = { vm.previewBgmGroup(it) },
                            onStopBgmPreview = { vm.stopBgmPreview() },
                            onPreviewSfxCue = { vm.previewSfxCue(it) },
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
                                toolsInitialTab = 0
                                showToolsSheet = true
                            },
                            onClearCache = { vm.clearPreloadBufferManually() },
                            onClearCrashLog = { vm.clearCrashLog() },
                            onCopyToast = { vm.showToast(it) }
                        )
                    }
                }
            }
        }
    }
}
