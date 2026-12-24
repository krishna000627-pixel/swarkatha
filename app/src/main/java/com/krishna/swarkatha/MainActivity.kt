package com.krishna.swarkatha

import android.Manifest
import android.os.Build
import android.os.Bundle
import android.view.KeyEvent
import androidx.activity.ComponentActivity
import androidx.activity.compose.BackHandler
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.activity.result.contract.ActivityResultContracts
import androidx.activity.viewModels
import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.togetherWith
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.detectHorizontalDragGestures
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.rememberLazyListState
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
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.krishna.swarkatha.data.SpeakerRole
import com.krishna.swarkatha.ui.components.AlbumCoverImage
import com.krishna.swarkatha.ui.components.CoverBitmapCache
import com.krishna.swarkatha.ui.components.PlayingBars
import com.krishna.swarkatha.ui.screens.*
import com.krishna.swarkatha.ui.theme.*
import kotlinx.coroutines.flow.MutableSharedFlow

sealed interface AppRoute {
    data object Home : AppRoute
    data object Novel : AppRoute
    data object Player : AppRoute
    data object Reader : AppRoute
    data class Glossary(val initialTab: Int = 0) : AppRoute
    data object NovelDetails : AppRoute
    data object Settings : AppRoute
    data object SettingsVoices : AppRoute
    data object SettingsAudio : AppRoute
    data object SettingsPlayback : AppRoute
    data object SettingsSystem : AppRoute
    data object SettingsCrashLog : AppRoute
    data object About : AppRoute
}

class MainActivity : ComponentActivity() {
    private val vm: PlayerViewModel by viewModels()
    private val volumeScrollEvents = MutableSharedFlow<Int>(extraBufferCapacity = 4)
    @Volatile private var isReaderScreenActive = false
    @Volatile private var isReaderVolumeScrollOn = false

    override fun dispatchKeyEvent(event: KeyEvent): Boolean {
        if (isReaderScreenActive && isReaderVolumeScrollOn && event.action == KeyEvent.ACTION_DOWN) {
            when (event.keyCode) {
                KeyEvent.KEYCODE_VOLUME_DOWN -> {
                    volumeScrollEvents.tryEmit(1)
                    return true
                }
                KeyEvent.KEYCODE_VOLUME_UP -> {
                    volumeScrollEvents.tryEmit(-1)
                    return true
                }
            }
        }
        return super.dispatchKeyEvent(event)
    }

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

    override fun onTrimMemory(level: Int) {
        super.onTrimMemory(level)
        CoverBitmapCache.trimMemory()
        vm.trimMemory()
    }

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        enableEdgeToEdge()
        setContent {
            val state by vm.state.collectAsState()
            DivyaAmarTheme(appTheme = state.appTheme) {
                val context = LocalContext.current
                val haptics = LocalHapticFeedback.current
                val snackbarHostState = remember { SnackbarHostState() }
                val novelListStates = remember { mutableStateMapOf<String, androidx.compose.foundation.lazy.LazyListState>() }
                val novelListState = state.selectedAlbumId?.let { id ->
                    novelListStates.getOrPut(id) { androidx.compose.foundation.lazy.LazyListState() }
                } ?: rememberLazyListState()

                val backStack = remember { mutableStateListOf<AppRoute>(AppRoute.Home) }
                val currentRoute = backStack.lastOrNull() ?: AppRoute.Home

                SideEffect {
                    isReaderScreenActive = currentRoute is AppRoute.Reader
                    isReaderVolumeScrollOn = state.readerVolumeScroll
                }

                fun navigate(route: AppRoute) {
                    if (backStack.lastOrNull() != route) {
                        backStack.add(route)
                    }
                }

                fun pop() {
                    if (backStack.size > 1) {
                        backStack.removeAt(backStack.lastIndex)
                    }
                }

                BackHandler(enabled = backStack.size > 1) {
                    pop()
                }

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

                val showMiniPlayer = !state.readerModeEnabled && (currentRoute is AppRoute.Home || currentRoute is AppRoute.Novel) && state.currentChapter != null

                Box(
                    modifier = Modifier
                        .fillMaxSize()
                        .background(ObsidianBg)
                        .safeDrawingPadding()
                ) {
                    AnimatedContent(
                        targetState = currentRoute,
                        transitionSpec = { fadeIn() togetherWith fadeOut() },
                        label = "app_route"
                    ) { route ->
                        when (route) {
                            AppRoute.Home -> if (state.readerModeEnabled) {
                                ReaderHomeScreen(
                                    state = state,
                                    onImportNewPack = { importNewPackLauncher.launch(arrayOf("*/*")) },
                                    onOpenSettings = { navigate(AppRoute.Settings) },
                                    onSetHomeSort = { vm.setHomeSortOrder(it) },
                                    onOpenBook = { album ->
                                        if (state.selectedAlbumId != album.id) vm.selectAlbum(album.id)
                                        navigate(AppRoute.Novel)
                                    },
                                    onOpenBookDetails = { album ->
                                        if (state.selectedAlbumId != album.id) vm.selectAlbum(album.id)
                                        navigate(AppRoute.NovelDetails)
                                    },
                                    onUpdateAlbumZip = { album ->
                                        if (state.selectedAlbumId != album.id) vm.selectAlbum(album.id)
                                        updatePackLauncher.launch(arrayOf("application/zip", "*/*"))
                                    },
                                    onDeleteAlbum = { vm.deleteAlbum(it.id) },
                                    onContinueReading = {
                                        if (state.currentChapter != null) navigate(AppRoute.Reader)
                                    }
                                )
                            } else {
                                HomeScreen(
                                    state = state,
                                    onImportNewPack = { importNewPackLauncher.launch(arrayOf("*/*")) },
                                    onOpenSettings = { navigate(AppRoute.Settings) },
                                    onSetHomeSort = { vm.setHomeSortOrder(it) },
                                    onOpenNovel = { album ->
                                        if (state.selectedAlbumId != album.id) vm.selectAlbum(album.id)
                                        navigate(AppRoute.Novel)
                                    },
                                    onOpenNovelDetails = { album ->
                                        if (state.selectedAlbumId != album.id) vm.selectAlbum(album.id)
                                        navigate(AppRoute.NovelDetails)
                                    },
                                    onUpdateAlbumZip = { album ->
                                        if (state.selectedAlbumId != album.id) vm.selectAlbum(album.id)
                                        updatePackLauncher.launch(arrayOf("application/zip", "*/*"))
                                    },
                                    onDeleteAlbum = { vm.deleteAlbum(it.id) },
                                    onResumePlayer = {
                                        if (state.currentChapter != null) navigate(AppRoute.Player)
                                    }
                                )
                            }

                            AppRoute.Novel -> if (state.readerModeEnabled) {
                                ReaderNovelScreen(
                                    state = state,
                                    listState = novelListState,
                                    onBack = { pop() },
                                    onSearchChange = { vm.updateSearch(it) },
                                    onSelectChapter = { ch ->
                                        vm.selectChapter(ch.id, startPlaying = false)
                                        navigate(AppRoute.Reader)
                                    },
                                    onMarkChapterCompleted = { vm.markChapterCompleted(it.id) },
                                    onResetChapterProgress = { vm.resetChapterProgress(it.id) },
                                    onSetSortOrder = { vm.setChapterSortOrder(it) },
                                    onOpenGlossary = { navigate(AppRoute.Glossary(state.lastGlossaryTab)) },
                                    onOpenDetails = { navigate(AppRoute.NovelDetails) },
                                    onUpdateAlbumZip = { updatePackLauncher.launch(arrayOf("application/zip", "*/*")) },
                                    onContinueReading = {
                                        if (state.currentChapter != null) navigate(AppRoute.Reader)
                                    }
                                )
                            } else {
                                NovelScreen(
                                    state = state,
                                    listState = novelListState,
                                    onBack = { pop() },
                                    onSearchChange = { vm.updateSearch(it) },
                                    onSelectChapter = { ch ->
                                        vm.selectChapter(ch.id, startPlaying = true)
                                        navigate(AppRoute.Player)
                                    },
                                    onMarkChapterCompleted = { vm.markChapterCompleted(it.id) },
                                    onResetChapterProgress = { vm.resetChapterProgress(it.id) },
                                    onSetSortOrder = { vm.setChapterSortOrder(it) },
                                    onOpenReader = {
                                        if (state.currentChapter != null) navigate(AppRoute.Reader)
                                    },
                                    onOpenGlossary = { navigate(AppRoute.Glossary(state.lastGlossaryTab)) },
                                    onOpenDetails = { navigate(AppRoute.NovelDetails) },
                                    onUpdateAlbumZip = { updatePackLauncher.launch(arrayOf("application/zip", "*/*")) },
                                    onResumeClick = {
                                        if (state.currentChapter != null) navigate(AppRoute.Player)
                                    }
                                )
                            }

                            AppRoute.Player -> PlayerScreen(
                                state = state,
                                onTogglePlay = { vm.togglePlayPause() },
                                onPrevLine = { vm.prevLine() },
                                onNextLine = { vm.nextLine() },
                                onSkipLines = { vm.skipLines(it) },
                                onPrevChapter = { vm.prevChapter() },
                                onNextChapter = { vm.nextChapter() },
                                onSelectChapter = { vm.selectChapter(it.id, startPlaying = true) },
                                onSeekLine = { vm.seekToLine(it) },
                                onOpenGlossary = { navigate(AppRoute.Glossary(state.lastGlossaryTab)) },
                                onOpenSettings = { navigate(AppRoute.Settings) },
                                onCycleSpeed = { vm.cycleGlobalSpeed() },
                                onResetSpeed = { vm.resetSpeedToOne() },
                                onToggleRepeatLine = { vm.toggleRepeatLine() },
                                onCycleSleepTimer = { vm.cycleSleepTimer() },
                                onAdjustScriptFont = { vm.adjustScriptFontSize(it) },
                                onPreloadNow = { vm.triggerPreload2Chapters() },
                                onBackToLibrary = { pop() },
                                onToast = { vm.showToast(it) }
                            )

                            AppRoute.Reader -> ReaderScreen(
                                state = state,
                                volumeScrollEvents = volumeScrollEvents,
                                onBack = { pop() },
                                onSeekLine = { idx -> vm.updateReadingLineOnly(idx) },
                                onSelectChapter = { ch -> vm.selectChapter(ch.id, startPlaying = false) },
                                onPrevChapter = {
                                    val idx = state.chapters.indexOfFirst { it.id == state.currentChapterId }
                                    if (idx > 0) vm.selectChapter(state.chapters[idx - 1].id, startPlaying = false)
                                },
                                onNextChapter = {
                                    val idx = state.chapters.indexOfFirst { it.id == state.currentChapterId }
                                    if (idx >= 0 && idx < state.chapters.lastIndex) {
                                        vm.selectChapter(state.chapters[idx + 1].id, startPlaying = false)
                                    }
                                },
                                onMarkChapterRead = { vm.markChapterCompleted(it.id) },
                                onOpenGlossary = { navigate(AppRoute.Glossary(state.lastGlossaryTab)) },
                                onThemeChange = { vm.setReaderTheme(it) },
                                onFontSizeChange = { vm.setReaderFontSizeSp(it) },
                                onLineSpacingChange = { vm.setReaderLineSpacing(it) },
                                onMarginChange = { vm.setReaderMarginDp(it) },
                                onParagraphGapChange = { vm.setReaderParagraphGapDp(it) },
                                onUseSerifChange = { vm.setReaderUseSerif(it) },
                                onJustifyTextChange = { vm.setReaderJustifyText(it) },
                                onIndentParagraphsChange = { vm.setReaderIndentParagraphs(it) },
                                onUnderlineGlossaryChange = { vm.setReaderUnderlineGlossary(it) },
                                onShowSpeakersChange = { vm.setReaderShowSpeakers(it) },
                                onVolumeScrollChange = { vm.setReaderVolumeScroll(it) },
                                onFocusRulerChange = { vm.setReaderFocusRuler(it) },
                                onBrightnessChange = { vm.setReaderBrightness(it) },
                                onKeepScreenOnChange = { vm.setReaderKeepScreenOn(it) },
                                onExtraDimChange = { vm.setReaderExtraDim(it) },
                                onToast = { vm.showToast(it) }
                            )

                            is AppRoute.Glossary -> GlossaryScreen(
                                state = state,
                                initialTab = route.initialTab,
                                initialSort = state.lastGlossarySort,
                                onTabChanged = { vm.setLastGlossaryTab(it) },
                                onSortChanged = { vm.setLastGlossarySort(it) },
                                onBack = { pop() },
                                onScanAlbum = { vm.scanActiveAlbum() },
                                onFixAlbum = { vm.fixActiveAlbum() },
                                onApplyGlossaryLiveChange = { vm.updateApplyGlossaryLive(it) },
                                onSpoilerSafeChange = { vm.setSpoilerSafeGlossary(it) },
                                onHideEmptyCategoriesChange = { vm.setHideEmptyGlossaryCategories(it) },
                                onTogglePinEntry = { vm.togglePinGlossaryEntry(it) },
                                onAddGlossaryRule = { f, r -> vm.addGlossaryRule(f, r) },
                                onUpdateGlossaryRule = { old, f, r -> vm.updateGlossaryRule(old, f, r) },
                                onRemoveGlossaryRule = { vm.removeGlossaryRule(it) },
                                onResetGlossaryRules = { vm.resetGlossaryRulesToDefault() },
                                onImportBulkRules = { vm.importBulkGlossaryRules(it) },
                                onImportGlossaryFileClick = {
                                    importGlossaryLauncher.launch(arrayOf("application/json", "text/plain", "*/*"))
                                },
                                onFindTermMatchesAsync = { q, a, cb -> vm.findTermMatchesAsync(q, a, cb) },
                                onJumpToMatch = { chId, lineIdx ->
                                    vm.jumpToMatch(chId, lineIdx, startPlaying = false)
                                    navigate(if (state.readerModeEnabled) AppRoute.Reader else AppRoute.Player)
                                },
                                onAddChaptersClick = {
                                    addFilesToAlbumLauncher.launch(arrayOf("*/*"))
                                },
                                onCopyToast = { vm.showToast(it) }
                            )

                            AppRoute.NovelDetails -> NovelDetailsScreen(
                                state = state,
                                onBack = { pop() },
                                onUpdateAlbumMeta = { t, a, d -> vm.updateAlbumMeta(t, a, d) },
                                onPickCover = { coverPickerLauncher.launch("image/*") },
                                onHideGlossaryChange = { vm.setHideGlossaryForAlbum(it) },
                                onCustomVoiceProfileChange = { vm.setUseCustomVoiceProfile(it) },
                                onMarkRangeCompleted = { fromEp, toEp -> vm.markChapterRangeCompleted(fromEp, toEp) },
                                onResetAllProgress = { vm.resetAllChapterProgress() },
                                onUpdateAlbumZip = { updatePackLauncher.launch(arrayOf("application/zip", "*/*")) },
                                onAddFilesToAlbum = { addFilesToAlbumLauncher.launch(arrayOf("*/*")) },
                                onOpenGlossary = { navigate(AppRoute.Glossary(state.lastGlossaryTab)) },
                                onOpenVoices = { navigate(AppRoute.SettingsVoices) },
                                onClearChapterNames = { vm.clearChapterNamesForActiveAlbum() },
                                onDeleteAlbum = {
                                    state.selectedAlbumId?.let { vm.deleteAlbum(it) }
                                    backStack.clear()
                                    backStack.add(AppRoute.Home)
                                }
                            )

                            AppRoute.Settings -> SettingsHubScreen(
                                state = state,
                                onBack = { pop() },
                                onAppThemeChange = { vm.setAppTheme(it) },
                                onReaderModeChange = { vm.setReaderModeEnabled(it) },
                                onOpenVoices = { navigate(AppRoute.SettingsVoices) },
                                onOpenAudio = { navigate(AppRoute.SettingsAudio) },
                                onOpenPlayback = { navigate(AppRoute.SettingsPlayback) },
                                onOpenSystem = { navigate(AppRoute.SettingsSystem) },
                                onOpenCrashLog = { navigate(AppRoute.SettingsCrashLog) },
                                onOpenAbout = { navigate(AppRoute.About) }
                            )

                            AppRoute.SettingsVoices -> SettingsVoicesScreen(
                                state = state,
                                onBack = { pop() },
                                onCustomVoiceProfileChange = { vm.setUseCustomVoiceProfile(it) },
                                onApplyPreset = { vm.applyVoicePreset(it) },
                                onUpdateCast = { role, cfg -> vm.updateCastConfig(role, cfg) },
                                onResetCastRole = { vm.resetCastRole(it) },
                                onTestSingleVoice = { vm.testSingleVoice(it) },
                                onTestThreeVoices = { vm.testThreeVoices() }
                            )

                            AppRoute.SettingsAudio -> SettingsAudioScreen(
                                state = state,
                                onBack = { pop() },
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
                                }
                            )

                            AppRoute.SettingsPlayback -> SettingsPlaybackScreen(
                                state = state,
                                onBack = { pop() },
                                onAudioFocusChange = { vm.setAudioFocusEnabled(it) },
                                onHeadsetPauseChange = { vm.setHeadsetPauseEnabled(it) },
                                onApplyGlossaryLiveChange = { vm.updateApplyGlossaryLive(it) },
                                onAutoNextChapterChange = { vm.updateAutoNextChapter(it) },
                                onLinePauseMsChange = { vm.updateLinePauseMs(it) },
                                onToggleRepeatLine = { vm.toggleRepeatLine() },
                                onSpoilerSafeChange = { vm.setSpoilerSafeGlossary(it) },
                                onHideEmptyCategoriesChange = { vm.setHideEmptyGlossaryCategories(it) },
                                onScriptTapLookupChange = { vm.setScriptTapLookupEnabled(it) }
                            )

                            AppRoute.SettingsSystem -> SettingsSystemScreen(
                                state = state,
                                onBack = { pop() },
                                onOpenBatterySettings = { vm.openBatteryOptimizationSettings(context) },
                                onWakeLockEnabledChange = { vm.setWakeLockEnabled(it) },
                                onPreloadEnabledChange = { vm.setPreloadEnabled(it) },
                                onPreloadCacheCapChange = { vm.setPreloadCacheCapMb(it) },
                                onTriggerPreload2 = { vm.triggerPreload2Chapters() },
                                onClearCache = { vm.clearPreloadBufferManually() },
                                onExportBackup = { exportBackupLauncher.launch("SwarKatha_Backup.zip") },
                                onRestoreBackup = { restoreBackupLauncher.launch(arrayOf("application/zip", "*/*")) },
                                onOpenGlossaryAlways = { navigate(AppRoute.Glossary(state.lastGlossaryTab)) }
                            )

                            AppRoute.SettingsCrashLog -> SettingsCrashLogScreen(
                                crashLog = state.lastCrashLog,
                                onBack = { pop() },
                                onClearCrashLog = { vm.clearCrashLog() },
                                onCopyToast = { vm.showToast(it) }
                            )

                            AppRoute.About -> AboutScreen(
                                versionName = "27.0.0",
                                onBack = { pop() },
                                onToast = { vm.showToast(it) }
                            )
                        }
                    }

                    // Floating frosted-glass Mini-Player (Home & Novel pages only, swipe left/right to skip lines)
                    if (showMiniPlayer) {
                        val cur = state.currentChapter!!
                        val progress = if (cur.lineCount > 0) {
                            (state.currentLineIndex.toFloat() / cur.lineCount.toFloat()).coerceIn(0f, 1f)
                        } else 0f
                        val roleColor = when (state.currentLine?.role) {
                            SpeakerRole.M -> MaleColor
                            SpeakerRole.F -> FemaleColor
                            else -> NarratorColor
                        }
                        var dragAccum by remember { mutableFloatStateOf(0f) }

                        Box(
                            modifier = Modifier
                                .align(Alignment.BottomCenter)
                                .fillMaxWidth()
                                .padding(horizontal = 14.dp, vertical = 12.dp)
                        ) {
                            Surface(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .pointerInput(Unit) {
                                        detectHorizontalDragGestures(
                                            onDragStart = { dragAccum = 0f },
                                            onDragCancel = { dragAccum = 0f },
                                            onHorizontalDrag = { _, dragAmount ->
                                                dragAccum += dragAmount
                                            },
                                            onDragEnd = {
                                                if (dragAccum > 80f) {
                                                    haptics.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                                                    vm.prevLine()
                                                } else if (dragAccum < -80f) {
                                                    haptics.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                                                    vm.nextLine()
                                                }
                                                dragAccum = 0f
                                            }
                                        )
                                    }
                                    .clickable { navigate(AppRoute.Player) },
                                shape = RoundedCornerShape(18.dp),
                                color = GlassFillStrong,
                                border = BorderStroke(0.75.dp, GlassStroke),
                                shadowElevation = 16.dp
                            ) {
                                Column {
                                    Row(
                                        modifier = Modifier.padding(start = 10.dp, end = 8.dp, top = 8.dp, bottom = 7.dp),
                                        verticalAlignment = Alignment.CenterVertically,
                                        horizontalArrangement = Arrangement.spacedBy(10.dp)
                                    ) {
                                        Box {
                                            AlbumCoverImage(
                                                coverPath = state.selectedAlbum?.coverPath,
                                                contentDescription = null,
                                                modifier = Modifier
                                                    .size(44.dp)
                                                    .clip(RoundedCornerShape(10.dp)),
                                                maxDimPx = 128
                                            )
                                            // Active speaker role dot
                                            Box(
                                                modifier = Modifier
                                                    .size(10.dp)
                                                    .align(Alignment.BottomEnd)
                                                    .offset(x = 2.dp, y = 2.dp)
                                                    .clip(CircleShape)
                                                    .background(ObsidianBg)
                                                    .padding(1.5.dp)
                                                    .clip(CircleShape)
                                                    .background(roleColor)
                                            )
                                        }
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
                                            color = AccentOrange
                                        ) {
                                            Box(contentAlignment = Alignment.Center) {
                                                Icon(
                                                    imageVector = if (state.isPlaying) Icons.Rounded.Pause else Icons.Rounded.PlayArrow,
                                                    contentDescription = "Play/Pause",
                                                    tint = Color.White,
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
                                        trackColor = GlassStroke
                                    )
                                }
                            }
                        }
                    }

                    // Non-blocking toast snackbar host
                    SnackbarHost(
                        hostState = snackbarHostState,
                        modifier = Modifier
                            .align(Alignment.BottomCenter)
                            .padding(bottom = if (showMiniPlayer) 84.dp else 18.dp, start = 16.dp, end = 16.dp)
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

                    state.pendingZipImport?.let { pending ->
                        val cand = pending.candidate
                        AlertDialog(
                            onDismissRequest = { vm.cancelPendingZipImport() },
                            containerColor = DeepSurface,
                            title = {
                                Text("Matches Existing Novel?", color = TextPrimary, fontWeight = FontWeight.Bold)
                            },
                            text = {
                                Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                                    Row(
                                        verticalAlignment = Alignment.CenterVertically,
                                        horizontalArrangement = Arrangement.spacedBy(12.dp)
                                    ) {
                                        AlbumCoverImage(
                                            cand.album.coverPath,
                                            null,
                                            Modifier.size(52.dp).clip(RoundedCornerShape(12.dp)),
                                            maxDimPx = 150
                                        )
                                        Column(modifier = Modifier.weight(1f)) {
                                            Text(cand.album.title, color = TextPrimary, fontWeight = FontWeight.Bold, fontSize = 14.5.sp)
                                            Text(
                                                "${cand.album.chapterCount} existing chapters",
                                                color = TextMuted,
                                                fontSize = 12.sp
                                            )
                                        }
                                    }
                                    Text(
                                        text = "\"${pending.zipDisplayName}\" looks like the same novel (${cand.reason}).",
                                        color = TextSecondary,
                                        fontSize = 13.sp,
                                        lineHeight = 18.sp
                                    )
                                    Text(
                                        text = "Merge updates files safely without deleting existing chapters, glossary, or audio.",
                                        color = TextMuted,
                                        fontSize = 11.5.sp,
                                        lineHeight = 16.sp
                                    )
                                    Column(
                                        modifier = Modifier.fillMaxWidth(),
                                        verticalArrangement = Arrangement.spacedBy(8.dp)
                                    ) {
                                        Button(
                                            onClick = { vm.resolvePendingZipImport(mergeIntoExisting = true) },
                                            modifier = Modifier.fillMaxWidth(),
                                            shape = RoundedCornerShape(12.dp),
                                            colors = ButtonDefaults.buttonColors(containerColor = AccentOrange, contentColor = Color.White)
                                        ) {
                                            Text("Merge into \"${cand.album.title}\"", fontWeight = FontWeight.Bold, maxLines = 1, overflow = TextOverflow.Ellipsis)
                                        }
                                        OutlinedButton(
                                            onClick = { vm.resolvePendingZipImport(mergeIntoExisting = false) },
                                            modifier = Modifier.fillMaxWidth(),
                                            shape = RoundedCornerShape(12.dp),
                                            border = BorderStroke(1.dp, GlassStroke)
                                        ) {
                                            Text("Add as New Novel", color = TextPrimary, fontWeight = FontWeight.SemiBold)
                                        }
                                    }
                                }
                            },
                            confirmButton = {},
                            dismissButton = {
                                TextButton(onClick = { vm.cancelPendingZipImport() }) {
                                    Text("Cancel", color = TextMuted)
                                }
                            }
                        )
                    }

                    state.pendingChapterNamesImport?.let { pending ->
                        AlertDialog(
                            onDismissRequest = { vm.cancelPendingChapterNamesImport() },
                            containerColor = DeepSurface,
                            title = {
                                Text("Update Chapter Names", color = TextPrimary, fontWeight = FontWeight.Bold)
                            },
                            text = {
                                Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                                    Text(
                                        text = "\"${pending.fileName}\" has ${pending.incomingCount} chapter names, and \"${pending.albumTitle}\" already has a chaptername.json.",
                                        color = TextSecondary,
                                        fontSize = 13.sp,
                                        lineHeight = 18.sp
                                    )
                                    Text(
                                        text = "Use Replace All to clear old or shifted titles from another novel, or Merge to only update matching episode numbers.",
                                        color = TextMuted,
                                        fontSize = 11.5.sp,
                                        lineHeight = 16.sp
                                    )
                                    Column(
                                        modifier = Modifier.fillMaxWidth(),
                                        verticalArrangement = Arrangement.spacedBy(8.dp)
                                    ) {
                                        Button(
                                            onClick = { vm.resolvePendingChapterNamesImport(replaceExisting = true) },
                                            modifier = Modifier.fillMaxWidth(),
                                            shape = RoundedCornerShape(12.dp),
                                            colors = ButtonDefaults.buttonColors(containerColor = AccentOrange, contentColor = Color.White)
                                        ) {
                                            Text("Replace All Chapter Names", fontWeight = FontWeight.Bold)
                                        }
                                        OutlinedButton(
                                            onClick = { vm.resolvePendingChapterNamesImport(replaceExisting = false) },
                                            modifier = Modifier.fillMaxWidth(),
                                            shape = RoundedCornerShape(12.dp),
                                            border = BorderStroke(1.dp, GlassStroke)
                                        ) {
                                            Text("Merge with Existing", color = TextPrimary, fontWeight = FontWeight.SemiBold)
                                        }
                                    }
                                }
                            },
                            confirmButton = {},
                            dismissButton = {
                                TextButton(onClick = { vm.cancelPendingChapterNamesImport() }) {
                                    Text("Cancel", color = TextMuted)
                                }
                            }
                        )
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
                                    if (summary.chapterNamesAdded > 0) {
                                        Text("• Chapter names: ${summary.chapterNamesAdded}", color = AccentAmber)
                                    }
                                }
                            },
                            confirmButton = {
                                Button(
                                    onClick = { vm.dismissImportSummary() },
                                    colors = ButtonDefaults.buttonColors(containerColor = AccentOrange, contentColor = Color.White)
                                ) { Text("Done", fontWeight = FontWeight.Bold) }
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
                                TextButton(onClick = { vm.dismissImportSummary() }) { Text("OK", color = AccentAmber) }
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
                                TextButton(onClick = { vm.clearInfoMessage() }) { Text("OK", color = AccentAmber) }
                            }
                        )
                    }
                }
            }
        }
    }
}
