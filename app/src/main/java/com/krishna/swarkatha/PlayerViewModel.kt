package com.krishna.swarkatha

import android.app.Application
import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import android.content.IntentFilter
import android.media.AudioAttributes
import android.media.MediaPlayer
import android.net.Uri
import android.os.PowerManager
import android.provider.Settings
import androidx.core.content.ContextCompat
import androidx.lifecycle.AndroidViewModel
import androidx.lifecycle.viewModelScope
import com.krishna.swarkatha.audio.BgmSfxEngine
import com.krishna.swarkatha.audio.MultiVoiceTtsEngine
import com.krishna.swarkatha.audio.PlaybackNotificationService
import com.krishna.swarkatha.data.BookmarkItem
import com.krishna.swarkatha.data.CastVoiceConfig
import com.krishna.swarkatha.data.Chapter
import com.krishna.swarkatha.data.GlossaryRule
import com.krishna.swarkatha.data.ManifestRepository
import com.krishna.swarkatha.data.ManifestTools
import com.krishna.swarkatha.data.PlayerUiState
import com.krishna.swarkatha.data.PrefsStore
import com.krishna.swarkatha.data.SpeakerRole
import com.krishna.swarkatha.data.TtsVoiceInfo
import com.krishna.swarkatha.data.VoicePreset
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import java.io.File
import java.util.zip.ZipEntry
import java.util.zip.ZipInputStream
import java.util.zip.ZipOutputStream

class PlayerViewModel(application: Application) : AndroidViewModel(application) {

    private val repo = ManifestRepository(application)
    private val prefs = PrefsStore(application)
    private val bgmSfx = BgmSfxEngine()
    private val powerManager = application.getSystemService(Context.POWER_SERVICE) as PowerManager
    private var wakeLock: PowerManager.WakeLock? = null

    private val preloadDir: File = File(application.cacheDir, "tts_preload").apply { mkdirs() }
    private var activeUtteranceId: String? = null
    private var voicePlayer: MediaPlayer? = null
    private val preloadedFiles = LinkedHashMap<String, File>()
    private var activeSynthKey: String? = null
    private var activeSynthUtteranceId: String? = null
    private var isPreloadEngineReady = false
    private val MAX_PRELOAD_CHAPTERS = 10
    private var sleepTimerJob: Job? = null
    private var loadAlbumJob: Job? = null
    private val chaptersCache = HashMap<String, List<Chapter>>()

    private val _state = MutableStateFlow(PlayerUiState())
    val state: StateFlow<PlayerUiState> = _state.asStateFlow()

    private val ttsEngine = MultiVoiceTtsEngine(
        context = application,
        onReady = { voices, statusMsg -> handleTtsReady(voices, statusMsg) },
        onPreloadEngineReady = {
            isPreloadEngineReady = true
            if (_state.value.preloadEnabled) pumpPreloadQueue()
        },
        onUtteranceDone = { uttId -> handleUtteranceDone(uttId) },
        onSynthDone = { uttId, file -> handleSynthDone(uttId, file) },
        onError = { msg -> _state.update { it.copy(ttsStatusText = msg, isPlaying = false) } }
    )

    private val mediaReceiver = object : BroadcastReceiver() {
        override fun onReceive(context: Context?, intent: Intent?) {
            when (intent?.action) {
                PlaybackNotificationService.ACTION_TOGGLE_PLAY -> togglePlayPause()
                PlaybackNotificationService.ACTION_PREV -> prevLine()
                PlaybackNotificationService.ACTION_NEXT -> nextLine()
                PlaybackNotificationService.ACTION_STOP -> pause()
            }
        }
    }

    init {
        bgmSfx.configure(prefs.bgmEnabled, prefs.bgmVolume, prefs.sfxEnabled)
        val filter = IntentFilter().apply {
            addAction(PlaybackNotificationService.ACTION_TOGGLE_PLAY)
            addAction(PlaybackNotificationService.ACTION_PREV)
            addAction(PlaybackNotificationService.ACTION_NEXT)
            addAction(PlaybackNotificationService.ACTION_STOP)
        }
        ContextCompat.registerReceiver(application, mediaReceiver, filter, ContextCompat.RECEIVER_NOT_EXPORTED)

        val cast = mapOf(
            SpeakerRole.N to prefs.getCastConfig(SpeakerRole.N),
            SpeakerRole.M to prefs.getCastConfig(SpeakerRole.M),
            SpeakerRole.F to prefs.getCastConfig(SpeakerRole.F)
        )

        // Emit lightweight state immediately so UI opens instantaneously
        _state.value = PlayerUiState(
            bgmEnabled = prefs.bgmEnabled,
            bgmVolume = prefs.bgmVolume,
            sfxEnabled = prefs.sfxEnabled,
            globalSpeed = prefs.globalSpeed,
            preloadEnabled = prefs.preloadEnabled,
            wakeLockEnabled = prefs.wakeLockEnabled,
            isBatteryUnrestricted = checkBatteryUnrestricted(),
            castConfigs = cast,
            glossaryRules = prefs.loadGlossary(),
            bookmarks = prefs.loadBookmarks()
        )

        viewModelScope.launch(Dispatchers.IO) {
            val albums = repo.loadAlbums()
            val initialAlbum = albums.firstOrNull { it.id == prefs.lastAlbumId }
                ?: albums.firstOrNull { it.id == prefs.lastChapterId?.substringBefore("__") }
                ?: albums.firstOrNull()
            _state.update { it.copy(albums = albums, selectedAlbumId = initialAlbum?.id) }
            if (initialAlbum != null) {
                val chapters = loadChaptersCached(initialAlbum.id)
                bgmSfx.loadAlbumAudio(initialAlbum.bgmDirPath, initialAlbum.sfxDirPath)
                val progress = chapters.associate { it.id to prefs.getChapterLine(it.id).coerceIn(0, (it.lineCount - 1).coerceAtLeast(0)) }
                val startChId = resolveSavedChapterId(initialAlbum.id, chapters)
                val startLine = startChId?.let { progress[it] } ?: 0
                val startBgm = chapters.firstOrNull { it.id == startChId }?.dominantBgm ?: "calm"
                _state.update {
                    it.copy(
                        albums = albums,
                        selectedAlbumId = initialAlbum.id,
                        chapters = chapters,
                        currentChapterId = startChId,
                        currentLineIndex = startLine,
                        activeBgm = startBgm,
                        chapterProgress = progress
                    )
                }
            }
            indexExistingPreloadFiles()
            if (_state.value.preloadEnabled) pumpPreloadQueue()
        }
    }

    private fun checkBatteryUnrestricted(): Boolean {
        return runCatching {
            powerManager.isIgnoringBatteryOptimizations(getApplication<Application>().packageName)
        }.getOrDefault(false)
    }

    fun refreshBatteryStatus() {
        _state.update { it.copy(isBatteryUnrestricted = checkBatteryUnrestricted()) }
    }

    fun openBatteryOptimizationSettings(context: Context) {
        val pkg = context.packageName
        val direct = Intent(Settings.ACTION_REQUEST_IGNORE_BATTERY_OPTIMIZATIONS).apply {
            data = Uri.parse("package:$pkg")
            flags = Intent.FLAG_ACTIVITY_NEW_TASK
        }
        val fallback = Intent(Settings.ACTION_IGNORE_BATTERY_OPTIMIZATION_SETTINGS).apply {
            flags = Intent.FLAG_ACTIVITY_NEW_TASK
        }
        runCatching { context.startActivity(direct) }.onFailure {
            runCatching { context.startActivity(fallback) }
        }
    }

    private fun acquireWakeLock() {
        if (!_state.value.wakeLockEnabled) return
        if (wakeLock?.isHeld == true) return
        runCatching {
            wakeLock = powerManager.newWakeLock(PowerManager.PARTIAL_WAKE_LOCK, "SwarKatha::PreloadWakeLock").apply {
                setReferenceCounted(false)
                acquire(60 * 60 * 1000L)
            }
        }
    }

    private fun loadChaptersCached(albumId: String, forceReload: Boolean = false): List<Chapter> {
        if (!forceReload) {
            synchronized(chaptersCache) {
                chaptersCache[albumId]?.let { return it }
            }
        }
        val loaded = repo.loadChapters(albumId)
        synchronized(chaptersCache) {
            chaptersCache[albumId] = loaded
        }
        return loaded
    }

    private fun invalidateAlbumCache(albumId: String? = null) {
        synchronized(chaptersCache) {
            if (albumId == null) chaptersCache.clear() else chaptersCache.remove(albumId)
        }
    }

    private fun resolveSavedChapterId(albumId: String, chapters: List<Chapter>): String? {
        if (chapters.isEmpty()) return null
        val perAlbum = prefs.getLastChapterForAlbum(albumId)
        if (perAlbum != null && chapters.any { it.id == perAlbum }) return perAlbum
        val global = prefs.lastChapterId
        if (global != null && global.startsWith("${albumId}__") && chapters.any { it.id == global }) return global
        // Fallback to the highest chapter that has non-zero saved line progress
        val furthest = chapters.lastOrNull { prefs.getChapterLine(it.id) > 0 }
        return furthest?.id ?: chapters.first().id
    }

    private fun releaseWakeLockIfIdle() {
        val st = _state.value
        if (!st.isPlaying && !st.isPreloadingActive) releaseWakeLock()
    }

    private fun releaseWakeLock() {
        runCatching {
            if (wakeLock?.isHeld == true) wakeLock?.release()
        }
    }

    private fun lineCacheKey(chapterId: String, lineIndex: Int): String = "${chapterId}__${lineIndex}"

    private fun indexExistingPreloadFiles() {
        preloadDir.listFiles()?.forEach { f ->
            if (f.isFile && f.name.startsWith("pre_") && f.name.endsWith(".wav") && f.length() > 100L) {
                val base = f.name.removePrefix("pre_").removeSuffix(".wav")
                preloadedFiles[base] = f
            }
        }
        updatePreloadBadge()
    }

    private fun updatePreloadBadge() {
        val st = _state.value
        val chapters = st.chapters
        val curChIdx = chapters.indexOfFirst { it.id == st.currentChapter?.id }
        if (curChIdx < 0) {
            _state.update { it.copy(preloadedAhead = 0, preloadedChaptersCount = 0) }
            return
        }
        var totalLines = 0
        var fullChapters = 0
        val endIdx = (curChIdx + MAX_PRELOAD_CHAPTERS).coerceAtMost(chapters.size)
        for (ci in curChIdx until endIdx) {
            val ch = chapters[ci]
            val startLine = if (ci == curChIdx) (st.currentLineIndex + 1) else 0
            var chDone = 0
            val chNeeded = (ch.lineCount - startLine).coerceAtLeast(0)
            for (li in startLine until ch.lineCount) {
                val f = preloadedFiles[lineCacheKey(ch.id, li)]
                if (f != null && f.exists() && f.length() > 100L) {
                    totalLines++
                    chDone++
                }
            }
            if (chNeeded > 0 && chDone == chNeeded) fullChapters++
        }
        _state.update { it.copy(preloadedAhead = totalLines, preloadedChaptersCount = fullChapters) }
    }

    private fun clearPreloadCache() {
        activeSynthKey = null
        activeSynthUtteranceId = null
        ttsEngine.stopPreload()
        releaseWakeLock()
        preloadedFiles.values.forEach { runCatching { it.delete() } }
        preloadedFiles.clear()
        runCatching { preloadDir.listFiles()?.forEach { it.delete() } }
        _state.update { it.copy(preloadedAhead = 0, preloadedChaptersCount = 0, isPreloadingActive = false) }
    }

    private fun pumpPreloadQueue() {
        val st = _state.value
        if (!st.preloadEnabled || !isPreloadEngineReady || activeSynthKey != null) return
        val chapters = st.chapters
        val curChIdx = chapters.indexOfFirst { it.id == st.currentChapter?.id }
        if (curChIdx < 0) {
            _state.update { it.copy(isPreloadingActive = false) }
            releaseWakeLockIfIdle()
            return
        }

        val endIdx = (curChIdx + MAX_PRELOAD_CHAPTERS).coerceAtMost(chapters.size)
        for (ci in curChIdx until endIdx) {
            val ch = chapters[ci]
            val startLine = if (ci == curChIdx) (st.currentLineIndex + 1) else 0
            for (li in startLine until ch.lineCount) {
                val key = lineCacheKey(ch.id, li)
                val existing = preloadedFiles[key]
                if (existing != null && existing.exists() && existing.length() > 100L) continue

                val line = ch.lines.getOrNull(li) ?: continue
                val cfg = st.castConfigs[line.role] ?: CastVoiceConfig(rate = line.role.defaultRate, pitch = line.role.defaultPitch)
                val outFile = File(preloadDir, "pre_${key}.wav")
                val uttId = "pre_${key}_${System.nanoTime()}"

                activeSynthKey = key
                activeSynthUtteranceId = uttId
                acquireWakeLock()
                _state.update { it.copy(isPreloadingActive = true) }

                val started = ttsEngine.synthesizeToFile(line.text, cfg, st.globalSpeed, outFile, uttId)
                if (!started) {
                    activeSynthKey = null
                    activeSynthUtteranceId = null
                    runCatching { outFile.delete() }
                    _state.update { it.copy(isPreloadingActive = false) }
                    releaseWakeLockIfIdle()
                }
                return
            }
        }
        // All 10 chapters ahead are fully preloaded!
        _state.update { it.copy(isPreloadingActive = false) }
        releaseWakeLockIfIdle()
        updatePreloadBadge()
    }

    private fun handleSynthDone(utteranceId: String, file: File?) {
        if (utteranceId != activeSynthUtteranceId) return
        val key = activeSynthKey
        activeSynthKey = null
        activeSynthUtteranceId = null

        if (key != null && file != null && file.exists() && file.length() > 100L) {
            preloadedFiles[key] = file
        }
        updatePreloadBadge()
        if (_state.value.preloadEnabled) {
            pumpPreloadQueue()
        } else {
            _state.update { it.copy(isPreloadingActive = false) }
            releaseWakeLockIfIdle()
        }
    }

    fun triggerPreload10Chapters() {
        prefs.preloadEnabled = true
        _state.update { it.copy(preloadEnabled = true, infoMessage = "Preloading up to 10 chapters in background...") }
        pumpPreloadQueue()
    }

    fun setPreloadEnabled(enabled: Boolean) {
        prefs.preloadEnabled = enabled
        _state.update { it.copy(preloadEnabled = enabled) }
        if (enabled) {
            pumpPreloadQueue()
        } else {
            ttsEngine.stopPreload()
            activeSynthKey = null
            activeSynthUtteranceId = null
            _state.update { it.copy(isPreloadingActive = false) }
            releaseWakeLockIfIdle()
        }
    }

    fun setWakeLockEnabled(enabled: Boolean) {
        prefs.wakeLockEnabled = enabled
        _state.update { it.copy(wakeLockEnabled = enabled) }
        if (!enabled) releaseWakeLock() else if (_state.value.isPreloadingActive) acquireWakeLock()
    }

    private fun releaseVoicePlayer() {
        runCatching {
            voicePlayer?.stop()
            voicePlayer?.release()
        }
        voicePlayer = null
    }

    private fun playWavFile(file: File): Boolean {
        releaseVoicePlayer()
        return runCatching {
            val mp = MediaPlayer().apply {
                setAudioAttributes(
                    AudioAttributes.Builder()
                        .setUsage(AudioAttributes.USAGE_MEDIA)
                        .setContentType(AudioAttributes.CONTENT_TYPE_SPEECH)
                        .build()
                )
                setWakeMode(getApplication(), PowerManager.PARTIAL_WAKE_LOCK)
                setDataSource(file.absolutePath)
                setOnCompletionListener {
                    if (_state.value.isPlaying) advanceLine(autoNextChapter = true)
                }
                setOnErrorListener { _, _, _ ->
                    if (_state.value.isPlaying) advanceLine(autoNextChapter = true)
                    true
                }
                prepare()
                start()
            }
            voicePlayer = mp
            true
        }.getOrDefault(false)
    }

    private fun syncNotification() {
        val st = _state.value
        val ch = st.currentChapter ?: return
        val albumTitle = st.selectedAlbum?.title ?: "SwarKatha"
        val line = st.currentLine
        val title = "$albumTitle • Ch ${ch.number}"
        val subtitle = "${line?.role?.code ?: "N"}: ${line?.text?.take(42) ?: ch.title}"
        PlaybackNotificationService.update(getApplication(), title, subtitle, st.isPlaying, artist = st.selectedAlbum?.title ?: "SwarKatha", coverPath = st.selectedAlbum?.coverPath)
    }

    private fun handleTtsReady(voices: List<TtsVoiceInfo>, statusMsg: String) {
        val hindiVoices = voices.filter { it.isHindi }
        val updatedCast = _state.value.castConfigs.toMutableMap()
        if (hindiVoices.isNotEmpty()) {
            SpeakerRole.entries.forEachIndexed { idx, role ->
                val existing = updatedCast[role] ?: CastVoiceConfig(rate = role.defaultRate, pitch = role.defaultPitch)
                if (existing.voiceName.isBlank()) {
                    val autoVoice = hindiVoices[idx % hindiVoices.size].name
                    val next = existing.copy(voiceName = autoVoice)
                    updatedCast[role] = next
                    prefs.setCastConfig(role, next)
                }
            }
        }
        _state.update {
            it.copy(isTtsReady = true, ttsStatusText = statusMsg, availableVoices = voices, castConfigs = updatedCast)
        }
        if (isPreloadEngineReady && _state.value.preloadEnabled) pumpPreloadQueue()
    }

    private fun handleUtteranceDone(utteranceId: String) {
        if (utteranceId.startsWith("demo_") || utteranceId != activeUtteranceId || !_state.value.isPlaying) return
        advanceLine(autoNextChapter = true)
    }

    fun selectAlbum(albumId: String) {
        val album = _state.value.albums.firstOrNull { it.id == albumId } ?: return
        pause()
        clearPreloadCache()
        prefs.lastAlbumId = album.id
        loadAlbumJob?.cancel()

        // Fast path: if already cached in memory, switch instantaneously!
        val cached = synchronized(chaptersCache) { chaptersCache[album.id] }
        if (cached != null) {
            val progress = cached.associate { it.id to prefs.getChapterLine(it.id).coerceIn(0, (it.lineCount - 1).coerceAtLeast(0)) }
            val resumeChId = resolveSavedChapterId(album.id, cached)
            val resumeLine = resumeChId?.let { progress[it] } ?: 0
            val resumeCh = cached.firstOrNull { it.id == resumeChId }
            if (resumeChId != null) prefs.setLastChapterForAlbum(album.id, resumeChId)
            _state.update {
                it.copy(
                    selectedAlbumId = album.id,
                    chapters = cached,
                    currentChapterId = resumeChId,
                    currentLineIndex = resumeLine,
                    activeBgm = resumeCh?.lines?.getOrNull(resumeLine)?.bgm ?: resumeCh?.dominantBgm ?: "calm",
                    chapterProgress = progress
                )
            }
            viewModelScope.launch(Dispatchers.IO) {
                bgmSfx.loadAlbumAudio(album.bgmDirPath, album.sfxDirPath)
            }
            if (_state.value.preloadEnabled) pumpPreloadQueue()
            return
        }

        _state.update { it.copy(selectedAlbumId = album.id, isImporting = true) }
        loadAlbumJob = viewModelScope.launch(Dispatchers.IO) {
            val chapters = loadChaptersCached(album.id)
            bgmSfx.loadAlbumAudio(album.bgmDirPath, album.sfxDirPath)
            val progress = chapters.associate { it.id to prefs.getChapterLine(it.id).coerceIn(0, (it.lineCount - 1).coerceAtLeast(0)) }
            val resumeChId = resolveSavedChapterId(album.id, chapters)
            val resumeLine = resumeChId?.let { progress[it] } ?: 0
            val resumeCh = chapters.firstOrNull { it.id == resumeChId }
            if (resumeChId != null) prefs.setLastChapterForAlbum(album.id, resumeChId)
            _state.update {
                it.copy(
                    isImporting = false,
                    selectedAlbumId = album.id,
                    chapters = chapters,
                    currentChapterId = resumeChId,
                    currentLineIndex = resumeLine,
                    activeBgm = resumeCh?.lines?.getOrNull(resumeLine)?.bgm ?: resumeCh?.dominantBgm ?: "calm",
                    chapterProgress = progress
                )
            }
            if (_state.value.preloadEnabled) pumpPreloadQueue()
        }
    }

    fun updateActiveAlbumFromZip(uri: Uri) {
        val albumId = _state.value.selectedAlbumId ?: return
        _state.update { it.copy(isImporting = true) }
        viewModelScope.launch(Dispatchers.IO) {
            val summary = repo.updateAlbumFromZip(albumId, uri)
            if (summary != null) {
                val albums = repo.loadAlbums()
                val chapters = loadChaptersCached(albumId, forceReload = true)
                val progress = chapters.associate { it.id to prefs.getChapterLine(it.id).coerceIn(0, (it.lineCount - 1).coerceAtLeast(0)) }
                val updatedAlbum = albums.firstOrNull { it.id == albumId }
                updatedAlbum?.let { bgmSfx.loadAlbumAudio(it.bgmDirPath, it.sfxDirPath) }
                _state.update {
                    it.copy(
                        isImporting = false,
                        albums = albums,
                        chapters = chapters,
                        chapterProgress = progress,
                        infoMessage = buildString {
                            append("Updated ${summary.album.title}!")
                            if (summary.chaptersAdded > 0) append("\n• Chapters updated/added: ${summary.chaptersAdded}")
                            if (summary.bgmAdded > 0) append("\n• BGM added: ${summary.bgmAdded}")
                            if (summary.sfxAdded > 0) append("\n• SFX added: ${summary.sfxAdded}")
                            if (summary.hasCover) append("\n• Cover artwork updated")
                            if (summary.chaptersAdded == 0 && summary.bgmAdded == 0 && summary.sfxAdded == 0 && !summary.hasCover) {
                                append("\n• Metadata (title/author/synopsis) merged if provided; existing files kept untouched.")
                            }
                        }
                    )
                }
                syncNotification()
            } else {
                _state.update { it.copy(isImporting = false, infoMessage = "Could not read update ZIP.") }
            }
        }
    }

    fun deleteAlbum(albumId: String) {
        pause()
        clearPreloadCache()
        invalidateAlbumCache(albumId)
        repo.deleteAlbum(albumId)
        val albums = repo.loadAlbums()
        val next = albums.firstOrNull()
        val chapters = next?.let { repo.loadChapters(it.id) }.orEmpty()
        bgmSfx.loadAlbumAudio(next?.bgmDirPath, next?.sfxDirPath)
        _state.update {
            it.copy(
                albums = albums,
                selectedAlbumId = next?.id,
                chapters = chapters,
                currentChapterId = chapters.firstOrNull()?.id,
                currentLineIndex = 0
            )
        }
    }

    fun importPack(uris: List<Uri>, intoCurrentAlbum: Boolean = false) {
        if (uris.isEmpty()) return
        val targetId = if (intoCurrentAlbum) _state.value.selectedAlbumId else null
        _state.update { it.copy(isImporting = true, errorMessage = null) }
        viewModelScope.launch(Dispatchers.IO) {
            val summary = repo.importPackUris(uris, targetAlbumId = targetId)
            val albums = repo.loadAlbums()
            val activeAlbum = summary?.album ?: albums.firstOrNull()
            val chapters = activeAlbum?.let { loadChaptersCached(it.id, forceReload = true) }.orEmpty()
            val progress = chapters.associate { it.id to prefs.getChapterLine(it.id).coerceIn(0, (it.lineCount - 1).coerceAtLeast(0)) }

            if (activeAlbum != null) {
                bgmSfx.loadAlbumAudio(activeAlbum.bgmDirPath, activeAlbum.sfxDirPath)
            }
            _state.update {
                it.copy(
                    isImporting = false,
                    albums = albums,
                    selectedAlbumId = activeAlbum?.id,
                    chapters = chapters,
                    currentChapterId = activeAlbum?.let { resolveSavedChapterId(it.id, chapters) } ?: chapters.firstOrNull()?.id,
                    currentLineIndex = (activeAlbum?.let { resolveSavedChapterId(it.id, chapters) } ?: chapters.firstOrNull()?.id)?.let { cid -> progress[cid] } ?: 0,
                    activeBgm = chapters.firstOrNull { it.id == (activeAlbum?.let { a -> resolveSavedChapterId(a.id, chapters) } ?: chapters.firstOrNull()?.id) }?.dominantBgm ?: "calm",
                    chapterProgress = progress,
                    lastImportSummary = summary,
                    errorMessage = if (summary == null) "Could not read pack. Use a .zip or ch_XXX.json files." else null
                )
            }
            if (_state.value.preloadEnabled) pumpPreloadQueue()
        }
    }

    fun updateAlbumCover(uri: Uri) {
        val albumId = _state.value.selectedAlbumId ?: return
        viewModelScope.launch(Dispatchers.IO) {
            repo.setAlbumCover(albumId, uri)
            _state.update { it.copy(albums = repo.loadAlbums()) }
        }
    }

    fun dismissImportSummary() = _state.update { it.copy(lastImportSummary = null, errorMessage = null) }

    fun selectChapter(chapterId: String, startPlaying: Boolean = true) {
        val target = _state.value.chapters.firstOrNull { it.id == chapterId } ?: return
        val savedLine = (_state.value.chapterProgress[chapterId] ?: 0).coerceIn(0, (target.lineCount - 1).coerceAtLeast(0))
        val curAlbumId = _state.value.selectedAlbumId
        if (curAlbumId != null) prefs.setLastChapterForAlbum(curAlbumId, chapterId) else prefs.lastChapterId = chapterId
        _state.update {
            it.copy(
                currentChapterId = chapterId,
                currentLineIndex = savedLine,
                activeBgm = target.lines.getOrNull(savedLine)?.bgm ?: target.dominantBgm,
                isPlaying = startPlaying
            )
        }
        updatePreloadBadge()
        if (startPlaying) speakCurrentLine() else pause()
    }

    fun togglePlayPause() {
        if (_state.value.isPlaying) pause() else play()
    }

    fun play() {
        if (_state.value.currentChapter == null) return
        _state.update { it.copy(isPlaying = true) }
        acquireWakeLock()
        speakCurrentLine()
    }

    fun pause() {
        persistPlaybackPositionNow()
        activeUtteranceId = null
        releaseVoicePlayer()
        ttsEngine.stopLive()
        bgmSfx.pauseBgm()
        _state.update { it.copy(isPlaying = false) }
        releaseWakeLockIfIdle()
        syncNotification()
    }

    fun seekToLine(index: Int, autoPlay: Boolean = true) {
        val chapter = _state.value.currentChapter ?: return
        val clamped = index.coerceIn(0, (chapter.lineCount - 1).coerceAtLeast(0))
        prefs.setChapterLine(chapter.id, clamped)
        _state.update {
            it.copy(
                currentLineIndex = clamped,
                activeBgm = chapter.lines.getOrNull(clamped)?.bgm ?: chapter.dominantBgm,
                chapterProgress = it.chapterProgress + (chapter.id to clamped),
                isPlaying = autoPlay || it.isPlaying
            )
        }
        updatePreloadBadge()
        if (autoPlay || _state.value.isPlaying) speakCurrentLine()
    }

    fun prevLine() = seekToLine((_state.value.currentLineIndex - 1).coerceAtLeast(0), autoPlay = _state.value.isPlaying)
    fun nextLine() = advanceLine(autoNextChapter = true)

    fun prevChapter() {
        val list = _state.value.chapters
        val curIdx = list.indexOfFirst { it.id == _state.value.currentChapterId }
        if (curIdx > 0) selectChapter(list[curIdx - 1].id, startPlaying = _state.value.isPlaying)
    }

    fun nextChapter() {
        val list = _state.value.chapters
        val curIdx = list.indexOfFirst { it.id == _state.value.currentChapterId }
        if (curIdx in 0 until list.lastIndex) selectChapter(list[curIdx + 1].id, startPlaying = _state.value.isPlaying)
    }

    private fun advanceLine(autoNextChapter: Boolean) {
        val state = _state.value
        val chapter = state.currentChapter ?: return
        val nextIdx = state.currentLineIndex + 1
        if (nextIdx < chapter.lineCount) {
            prefs.setChapterLine(chapter.id, nextIdx)
            _state.update {
                it.copy(
                    currentLineIndex = nextIdx,
                    activeBgm = chapter.lines[nextIdx].bgm,
                    chapterProgress = it.chapterProgress + (chapter.id to nextIdx)
                )
            }
            if (state.isPlaying) speakCurrentLine()
        } else if (autoNextChapter) {
            val curChIdx = state.chapters.indexOfFirst { it.id == chapter.id }
            val nextCh = state.chapters.getOrNull(curChIdx + 1)
            if (nextCh != null) {
                val curAlbumId = state.selectedAlbumId
                if (curAlbumId != null) prefs.setLastChapterForAlbum(curAlbumId, nextCh.id) else prefs.lastChapterId = nextCh.id
                prefs.setChapterLine(nextCh.id, 0)
                _state.update {
                    it.copy(
                        currentChapterId = nextCh.id,
                        currentLineIndex = 0,
                        activeBgm = nextCh.dominantBgm,
                        chapterProgress = it.chapterProgress + (nextCh.id to 0)
                    )
                }
                if (state.isPlaying) speakCurrentLine()
            } else {
                pause()
            }
        } else {
            pause()
        }
    }

    private fun speakCurrentLine() {
        val state = _state.value
        val line = state.currentLine ?: return
        val chapter = state.currentChapter ?: return
        val config = state.castConfigs[line.role] ?: CastVoiceConfig(rate = line.role.defaultRate, pitch = line.role.defaultPitch)

        prefs.setChapterLine(chapter.id, line.index)
        bgmSfx.playBgm(line.bgm)
        if (line.isSegmentStart && line.sfx.isNotEmpty()) {
            bgmSfx.playSfx(line.sfx)
        }
        syncNotification()

        // Always keep background preload engine synthesizing upcoming 10 chapters independently!
        if (state.preloadEnabled) pumpPreloadQueue()

        val cachedFile = preloadedFiles[lineCacheKey(chapter.id, line.index)]
        if (cachedFile != null && cachedFile.exists() && cachedFile.length() > 100L) {
            activeUtteranceId = null
            ttsEngine.stopLive()
            if (playWavFile(cachedFile)) {
                updatePreloadBadge()
                return
            }
        }

        // Instant live fallback (preloadTts keeps running independently in background!)
        releaseVoicePlayer()
        val uttId = "utt_${chapter.id}_${line.index}_${System.nanoTime()}"
        activeUtteranceId = uttId
        ttsEngine.speak(line.text, line.role, config, state.globalSpeed, true, uttId)
        updatePreloadBadge()
    }

    fun updateSearch(query: String) = _state.update { it.copy(searchQuery = query) }

    fun updateCastConfig(role: SpeakerRole, config: CastVoiceConfig) {
        prefs.setCastConfig(role, config)
        clearPreloadCache()
        _state.update { it.copy(castConfigs = it.castConfigs + (role to config)) }
    }

    fun applyVoicePreset(preset: VoicePreset) {
        val updated = mapOf(
            SpeakerRole.N to (_state.value.castConfigs[SpeakerRole.N] ?: CastVoiceConfig()).copy(rate = preset.nRate, pitch = preset.nPitch),
            SpeakerRole.M to (_state.value.castConfigs[SpeakerRole.M] ?: CastVoiceConfig()).copy(rate = preset.mRate, pitch = preset.mPitch),
            SpeakerRole.F to (_state.value.castConfigs[SpeakerRole.F] ?: CastVoiceConfig()).copy(rate = preset.fRate, pitch = preset.fPitch)
        )
        updated.forEach { (role, cfg) -> prefs.setCastConfig(role, cfg) }
        clearPreloadCache()
        _state.update { it.copy(castConfigs = updated, infoMessage = "Applied ${preset.name} preset") }
        if (_state.value.preloadEnabled) pumpPreloadQueue()
    }

    fun importBgmToGroup(groupName: String, uris: List<Uri>) {
        val albumId = _state.value.selectedAlbumId ?: return
        if (uris.isEmpty()) return
        viewModelScope.launch(Dispatchers.IO) {
            val added = repo.importBgmToGroup(albumId, groupName, uris)
            val albums = repo.loadAlbums()
            val cur = albums.firstOrNull { it.id == albumId }
            if (cur != null) bgmSfx.loadAlbumAudio(cur.bgmDirPath, cur.sfxDirPath)
            _state.update { it.copy(albums = albums, infoMessage = "Added $added track(s) to '$groupName'") }
        }
    }

    fun cycleSleepTimer() {
        val cur = _state.value.sleepTimerRemainingMin
        val next = when {
            cur <= 0 -> 15
            cur <= 15 -> 30
            cur <= 30 -> 60
            else -> 0
        }
        sleepTimerJob?.cancel()
        loadAlbumJob?.cancel()
        _state.update { it.copy(sleepTimerRemainingMin = next) }
        if (next > 0) {
            sleepTimerJob = viewModelScope.launch {
                var rem = next
                while (rem > 0) {
                    if (rem == 1) {
                        delay(45_000L)
                        // Gentle 15-second BGM fade-out before pausing
                        val origVol = _state.value.bgmVolume
                        val steps = 15
                        for (s in steps downTo 1) {
                            bgmSfx.configure(_state.value.bgmEnabled, origVol * (s.toFloat() / steps), _state.value.sfxEnabled)
                            delay(1_000L)
                        }
                        pause()
                        bgmSfx.configure(_state.value.bgmEnabled, origVol, _state.value.sfxEnabled)
                        rem = 0
                        _state.update { it.copy(sleepTimerRemainingMin = 0) }
                    } else {
                        delay(60_000L)
                        rem--
                        _state.update { it.copy(sleepTimerRemainingMin = rem) }
                    }
                }
            }
        }
    }

    fun scanActiveAlbum() {
        val albumId = _state.value.selectedAlbumId ?: return
        val rules = _state.value.glossaryRules
        viewModelScope.launch(Dispatchers.IO) {
            val rep = ManifestTools.scanAlbum(repo.getAlbumDir(albumId), rules)
            _state.update { it.copy(auditReport = rep) }
        }
    }

    fun fixActiveAlbum() {
        val albumId = _state.value.selectedAlbumId ?: return
        val rules = _state.value.glossaryRules
        pause()
        clearPreloadCache()
        viewModelScope.launch(Dispatchers.IO) {
            val rep = ManifestTools.fixAlbum(repo.getAlbumDir(albumId), rules)
            val reloaded = loadChaptersCached(albumId, forceReload = true)
            _state.update { it.copy(chapters = reloaded, auditReport = rep, infoMessage = rep.lastFixSummary) }
        }
    }

    fun addGlossaryRule(find: String, replace: String) {
        if (find.isBlank()) return
        val updated = _state.value.glossaryRules + GlossaryRule(find, replace)
        prefs.saveGlossary(updated)
        _state.update { it.copy(glossaryRules = updated) }
    }

    fun toggleBookmark(lineIndex: Int = _state.value.currentLineIndex) {
        val ch = _state.value.currentChapter ?: return
        val line = ch.lines.getOrNull(lineIndex) ?: return
        val key = "${ch.id}__${lineIndex}"
        val existing = _state.value.bookmarks
        val updated = if (existing.any { it.id == key }) {
            existing.filterNot { it.id == key }
        } else {
            listOf(
                BookmarkItem(
                    id = key,
                    chapterId = ch.id,
                    chapterNumber = ch.number,
                    chapterTitle = ch.title,
                    lineIndex = lineIndex,
                    text = line.text,
                    roleCode = line.role.code
                )
            ) + existing
        }
        prefs.saveBookmarks(updated)
        _state.update { it.copy(bookmarks = updated) }
    }

    fun removeBookmark(bookmark: BookmarkItem) {
        val updated = _state.value.bookmarks.filterNot { it.id == bookmark.id }
        prefs.saveBookmarks(updated)
        _state.update { it.copy(bookmarks = updated) }
    }

    fun jumpToBookmark(bookmark: BookmarkItem) {
        val chExists = _state.value.chapters.any { it.id == bookmark.chapterId }
        if (!chExists) return
        selectChapter(bookmark.chapterId, startPlaying = false)
        seekToLine(bookmark.lineIndex)
    }

    fun removeGlossaryRule(rule: GlossaryRule) {
        val updated = _state.value.glossaryRules.filterNot { r -> r == rule }
        prefs.saveGlossary(updated)
        _state.update { it.copy(glossaryRules = updated) }
    }

    fun exportBackup(destUri: Uri) {
        val app = getApplication<Application>()
        viewModelScope.launch(Dispatchers.IO) {
            val ok = runCatching {
                app.contentResolver.openOutputStream(destUri)?.use { os ->
                    ZipOutputStream(os).use { zos ->
                        zos.putNextEntry(ZipEntry("prefs_backup.json"))
                        zos.write(prefs.exportAllAsJson().toByteArray(Charsets.UTF_8))
                        zos.closeEntry()

                        val albumsRoot = File(app.filesDir, "albums")
                        albumsRoot.walkTopDown().filter { it.isFile }.forEach { f ->
                            val rel = "albums/" + f.relativeTo(albumsRoot).path.replace('\\', '/')
                            zos.putNextEntry(ZipEntry(rel))
                            f.inputStream().use { it.copyTo(zos) }
                            zos.closeEntry()
                        }
                    }
                }
                true
            }.getOrDefault(false)
            _state.update {
                it.copy(infoMessage = if (ok) "Backup exported successfully!" else "Backup export failed.")
            }
        }
    }

    fun restoreBackup(srcUri: Uri) {
        val app = getApplication<Application>()
        viewModelScope.launch(Dispatchers.IO) {
            val ok = runCatching {
                val albumsRoot = File(app.filesDir, "albums")
                app.contentResolver.openInputStream(srcUri)?.use { ins ->
                    ZipInputStream(ins).use { zis ->
                        var entry = zis.nextEntry
                        while (entry != null) {
                            val name = entry.name.replace('\\', '/')
                            if (!entry.isDirectory) {
                                if (name == "prefs_backup.json") {
                                    prefs.importAllFromJson(zis.readBytes().toString(Charsets.UTF_8))
                                } else if (name.startsWith("albums/")) {
                                    val target = File(albumsRoot, name.removePrefix("albums/"))
                                    target.parentFile?.mkdirs()
                                    target.writeBytes(zis.readBytes())
                                }
                            }
                            zis.closeEntry()
                            entry = zis.nextEntry
                        }
                    }
                }
                true
            }.getOrDefault(false)
            if (ok) {
                val albums = repo.loadAlbums()
                val first = albums.firstOrNull()
                val chapters = first?.let { repo.loadChapters(it.id) }.orEmpty()
                val progress = chapters.associate { it.id to prefs.getChapterLine(it.id) }
                _state.update {
                    it.copy(
                        albums = albums,
                        selectedAlbumId = first?.id,
                        chapters = chapters,
                        currentChapterId = chapters.firstOrNull()?.id,
                        chapterProgress = progress,
                        glossaryRules = prefs.loadGlossary(),
                        bookmarks = prefs.loadBookmarks(),
                        infoMessage = "Backup restored (${albums.size} album(s))."
                    )
                }
            } else {
                _state.update { it.copy(infoMessage = "Could not restore backup ZIP.") }
            }
        }
    }

    fun testThreeVoices() {
        releaseVoicePlayer()
        val cast = _state.value.castConfigs
        val speed = _state.value.globalSpeed
        ttsEngine.stopLive()
        ttsEngine.speak("कहानी की शुरुआत हो चुकी है।", SpeakerRole.N, cast[SpeakerRole.N] ?: CastVoiceConfig(), speed, true, "demo_N")
        ttsEngine.speak("अब हम पीछे नहीं हटेंगे!", SpeakerRole.M, cast[SpeakerRole.M] ?: CastVoiceConfig(), speed, false, "demo_M")
        ttsEngine.speak("चलो, आगे का रास्ता देखते हैं।", SpeakerRole.F, cast[SpeakerRole.F] ?: CastVoiceConfig(), speed, false, "demo_F")
    }

    fun updateBgmEnabled(enabled: Boolean) {
        prefs.bgmEnabled = enabled
        bgmSfx.configure(enabled, _state.value.bgmVolume, _state.value.sfxEnabled)
        _state.update { it.copy(bgmEnabled = enabled) }
        if (enabled && _state.value.isPlaying) bgmSfx.playBgm(_state.value.activeBgm)
    }

    fun updateBgmVolume(volume: Float) {
        val v = volume.coerceIn(0f, 1f)
        prefs.bgmVolume = v
        bgmSfx.configure(_state.value.bgmEnabled, v, _state.value.sfxEnabled)
        _state.update { it.copy(bgmVolume = v) }
    }

    fun updateSfxEnabled(enabled: Boolean) {
        prefs.sfxEnabled = enabled
        bgmSfx.configure(_state.value.bgmEnabled, _state.value.bgmVolume, enabled)
        _state.update { it.copy(sfxEnabled = enabled) }
    }

    fun cycleGlobalSpeed() {
        val speeds = listOf(0.85f, 1.0f, 1.15f, 1.3f, 1.5f)
        val cur = _state.value.globalSpeed
        val nextIdx = speeds.indexOfFirst { kotlin.math.abs(it - cur) < 0.05f }
        val next = speeds[(nextIdx + 1) % speeds.size]
        prefs.globalSpeed = next
        clearPreloadCache()
        _state.update { it.copy(globalSpeed = next) }
    }

    fun clearPreloadBufferManually() {
        clearPreloadCache()
        _state.update { it.copy(infoMessage = "Preload buffer cleared") }
    }

    fun clearInfoMessage() = _state.update { it.copy(infoMessage = null) }

    fun persistPlaybackPositionNow() {
        val st = _state.value
        prefs.commitPlaybackState(st.selectedAlbumId, st.currentChapterId, st.currentLineIndex)
    }

    override fun onCleared() {
        persistPlaybackPositionNow()
        super.onCleared()
        sleepTimerJob?.cancel()
        loadAlbumJob?.cancel()
        runCatching { getApplication<Application>().unregisterReceiver(mediaReceiver) }
        PlaybackNotificationService.stop(getApplication())
        releaseVoicePlayer()
        releaseWakeLock()
        ttsEngine.release()
        bgmSfx.release()
    }
}
