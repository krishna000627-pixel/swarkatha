package com.krishna.swarkatha

import android.app.Application
import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import android.content.IntentFilter
import android.media.AudioAttributes
import android.media.AudioFocusRequest
import android.media.AudioManager
import android.media.MediaPlayer
import android.net.Uri
import android.os.Build
import android.os.PowerManager
import android.provider.Settings
import androidx.core.content.ContextCompat
import androidx.lifecycle.AndroidViewModel
import androidx.lifecycle.viewModelScope
import com.krishna.swarkatha.audio.BgmSfxEngine
import com.krishna.swarkatha.audio.MultiVoiceTtsEngine
import com.krishna.swarkatha.audio.PlaybackNotificationService
import com.krishna.swarkatha.data.AlbumPack
import com.krishna.swarkatha.data.BookmarkItem
import com.krishna.swarkatha.data.CastVoiceConfig
import com.krishna.swarkatha.data.Chapter
import com.krishna.swarkatha.data.ChapterSortOrder
import com.krishna.swarkatha.data.CharacterProfile
import com.krishna.swarkatha.data.CrashLog
import com.krishna.swarkatha.data.GlossaryCategory
import com.krishna.swarkatha.data.GlossaryEntry
import com.krishna.swarkatha.data.GlossaryMatch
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
import java.text.SimpleDateFormat
import java.util.Calendar
import java.util.Date
import java.util.Locale
import java.util.concurrent.ConcurrentHashMap
import java.util.concurrent.atomic.AtomicLong
import java.util.zip.ZipEntry
import java.util.zip.ZipInputStream
import java.util.zip.ZipOutputStream

class PlayerViewModel(application: Application) : AndroidViewModel(application) {

    private val repo = ManifestRepository(application)
    private val prefs = PrefsStore(application)
    private val bgmSfx = BgmSfxEngine()
    private val powerManager = application.getSystemService(Context.POWER_SERVICE) as PowerManager
    private val audioManager = application.getSystemService(Context.AUDIO_SERVICE) as AudioManager
    private var wakeLock: PowerManager.WakeLock? = null
    private var audioFocusRequest: AudioFocusRequest? = null
    private var pausedByAudioFocus = false

    private val preloadDir: File = File(application.cacheDir, "tts_preload").apply { mkdirs() }
    private var activeUtteranceId: String? = null
    private var voicePlayer: MediaPlayer? = null
    private val preloadedFiles = ConcurrentHashMap<String, File>()
    private val preloadBytes = AtomicLong(0L)
    @Volatile private var cachedPronOverrides: List<Pair<String, String>> = emptyList()
    private var activeSynthKey: String? = null
    private var activeSynthUtteranceId: String? = null
    private var isPreloadEngineReady = false
    private val MAX_PRELOAD_CHAPTERS = 10
    private var sleepTimerJob: Job? = null
    private var loadAlbumJob: Job? = null
    private var linePauseJob: Job? = null
    private var sfxFlashJob: Job? = null
    private var ruleHitsJob: Job? = null
    private var statsTickerJob: Job? = null
    private val chaptersCache = HashMap<String, List<Chapter>>()

    private val _state = MutableStateFlow(PlayerUiState())
    val state: StateFlow<PlayerUiState> = _state.asStateFlow()

    private val audioFocusListener = AudioManager.OnAudioFocusChangeListener { change ->
        if (!_state.value.audioFocusEnabled) return@OnAudioFocusChangeListener
        when (change) {
            AudioManager.AUDIOFOCUS_LOSS, AudioManager.AUDIOFOCUS_LOSS_TRANSIENT -> {
                if (_state.value.isPlaying) {
                    pausedByAudioFocus = true
                    pauseInternal(abandonFocus = false)
                }
            }
            AudioManager.AUDIOFOCUS_LOSS_TRANSIENT_CAN_DUCK -> {
                bgmSfx.configure(_state.value.bgmEnabled, (_state.value.bgmVolume * 0.3f), _state.value.sfxEnabled)
            }
            AudioManager.AUDIOFOCUS_GAIN -> {
                bgmSfx.configure(_state.value.bgmEnabled, _state.value.bgmVolume, _state.value.sfxEnabled)
                if (pausedByAudioFocus) {
                    pausedByAudioFocus = false
                    play()
                }
            }
        }
    }

    private val noisyReceiver = object : BroadcastReceiver() {
        override fun onReceive(context: Context?, intent: Intent?) {
            if (intent?.action == AudioManager.ACTION_AUDIO_BECOMING_NOISY && _state.value.headsetPauseEnabled) {
                if (_state.value.isPlaying) {
                    pausedByAudioFocus = false
                    pause()
                    _state.update { it.copy(toastMessage = "Paused — headphones disconnected") }
                }
            }
        }
    }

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

    private fun dateKey(offsetDays: Int = 0): String {
        val cal = Calendar.getInstance()
        if (offsetDays != 0) cal.add(Calendar.DAY_OF_YEAR, offsetDays)
        return SimpleDateFormat("yyyy-MM-dd", Locale.US).format(cal.time)
    }

    private fun loadCastForAlbum(albumId: String?): Pair<Boolean, Map<SpeakerRole, CastVoiceConfig>> {
        val useCustom = albumId != null && prefs.isCustomVoiceProfileEnabled(albumId)
        val cast = SpeakerRole.entries.associateWith { role ->
            if (useCustom && albumId != null) prefs.getAlbumCastConfig(albumId, role)
            else prefs.getCastConfig(role)
        }
        return useCustom to cast
    }

    private fun computeAlbumProgressPct(chapters: List<Chapter>, progress: Map<String, Int>): Float {
        if (chapters.isEmpty()) return 0f
        val done = chapters.count { ch ->
            val line = progress[ch.id] ?: 0
            ch.lineCount > 0 && line >= (ch.lineCount - 1)
        }
        return (done.toFloat() / chapters.size.toFloat()).coerceIn(0f, 1f)
    }

    private fun buildInitialAlbumPctMap(albums: List<AlbumPack>): Map<String, Float> {
        return albums.associate { it.id to prefs.getAlbumProgressPct(it.id) }
    }

    init {
        CrashLog.install(application)
        bgmSfx.configure(prefs.bgmEnabled, prefs.bgmVolume, prefs.sfxEnabled)
        val filter = IntentFilter().apply {
            addAction(PlaybackNotificationService.ACTION_TOGGLE_PLAY)
            addAction(PlaybackNotificationService.ACTION_PREV)
            addAction(PlaybackNotificationService.ACTION_NEXT)
            addAction(PlaybackNotificationService.ACTION_STOP)
        }
        ContextCompat.registerReceiver(application, mediaReceiver, filter, ContextCompat.RECEIVER_NOT_EXPORTED)
        ContextCompat.registerReceiver(
            application,
            noisyReceiver,
            IntentFilter(AudioManager.ACTION_AUDIO_BECOMING_NOISY),
            ContextCompat.RECEIVER_NOT_EXPORTED
        )

        val cast = mapOf(
            SpeakerRole.N to prefs.getCastConfig(SpeakerRole.N),
            SpeakerRole.M to prefs.getCastConfig(SpeakerRole.M),
            SpeakerRole.F to prefs.getCastConfig(SpeakerRole.F)
        )

        _state.value = PlayerUiState(
            bgmEnabled = prefs.bgmEnabled,
            bgmVolume = prefs.bgmVolume,
            sfxEnabled = prefs.sfxEnabled,
            globalSpeed = prefs.globalSpeed,
            applyGlossaryLive = prefs.applyGlossaryLive,
            linePauseMs = prefs.linePauseMs,
            autoNextChapter = prefs.autoNextChapter,
            repeatLineEnabled = prefs.repeatLineEnabled,
            audioFocusEnabled = prefs.audioFocusEnabled,
            headsetPauseEnabled = prefs.headsetPauseEnabled,
            spoilerSafeGlossary = prefs.spoilerSafeGlossary,
            hideEmptyGlossaryCategories = prefs.hideEmptyGlossaryCategories,
            scriptTapLookupEnabled = prefs.scriptTapLookupEnabled,
            scriptFontSizeSp = prefs.scriptFontSizeSp,
            chapterSortOrder = prefs.chapterSortOrder,
            preloadEnabled = prefs.preloadEnabled,
            wakeLockEnabled = prefs.wakeLockEnabled,
            isBatteryUnrestricted = checkBatteryUnrestricted(),
            castConfigs = cast,
            listeningStats = prefs.loadListeningStats(dateKey()),
            bookmarks = prefs.loadBookmarks(),
            lastCrashLog = CrashLog.read(application)
        )

        viewModelScope.launch(Dispatchers.IO) {
            val albums = repo.loadAlbums()
            val pctMap = buildInitialAlbumPctMap(albums).toMutableMap()
            val initialAlbum = albums.firstOrNull { it.id == prefs.lastAlbumId }
                ?: albums.firstOrNull { it.id == prefs.lastChapterId?.substringBefore("__") }
                ?: albums.firstOrNull()
            _state.update { it.copy(albums = albums, albumProgressPct = pctMap, selectedAlbumId = initialAlbum?.id) }
            if (initialAlbum != null) {
                val chapters = loadChaptersCached(initialAlbum.id)
                val entries = repo.loadGlossaryEntries(initialAlbum.id)
                val chars = repo.loadCharacters(initialAlbum.id)
                rebuildPronOverrideCache(entries)
                // Strictly per-novel: never auto-inject Divya Amar defaults onto other novels!
                val albumRules = repo.loadAlbumRules(initialAlbum.id) ?: emptyList()
                val (useCustom, albumCast) = loadCastForAlbum(initialAlbum.id)
                val hidden = prefs.isGlossaryHiddenForAlbum(initialAlbum.id)
                val pinned = prefs.getPinnedGlossaryIds(initialAlbum.id)
                val pinnedChars = prefs.getPinnedCharacterIds(initialAlbum.id)
                bgmSfx.loadAlbumAudio(initialAlbum.bgmDirPath, initialAlbum.sfxDirPath)
                val progress = chapters.associate { it.id to prefs.getChapterLine(it.id).coerceIn(0, (it.lineCount - 1).coerceAtLeast(0)) }
                val pct = computeAlbumProgressPct(chapters, progress)
                prefs.setAlbumProgressPct(initialAlbum.id, pct)
                pctMap[initialAlbum.id] = pct
                val startChId = resolveSavedChapterId(initialAlbum.id, chapters)
                val startLine = startChId?.let { progress[it] } ?: 0
                val startBgm = chapters.firstOrNull { it.id == startChId }?.dominantBgm ?: "calm"
                _state.update {
                    it.copy(
                        albums = albums,
                        albumProgressPct = pctMap.toMap(),
                        selectedAlbumId = initialAlbum.id,
                        chapters = chapters,
                        currentChapterId = startChId,
                        currentLineIndex = startLine,
                        activeBgm = startBgm,
                        chapterProgress = progress,
                        glossaryEntries = entries,
                        glossaryRules = albumRules,
                        characters = chars,
                        pinnedCharacterIds = pinnedChars,
                        hideGlossaryForAlbum = hidden,
                        pinnedGlossaryIds = pinned,
                        useCustomVoiceProfile = useCustom,
                        castConfigs = albumCast
                    )
                }
                refreshRuleHitsAsync(albumRules)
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

    private fun rebuildPronOverrideCache(entries: List<GlossaryEntry>) {
        cachedPronOverrides = entries
            .filter { it.pronunciation.isNotBlank() && it.term.isNotBlank() }
            .map { it.term to it.pronunciation }
    }

    private fun indexExistingPreloadFiles() {
        var bytes = 0L
        preloadDir.listFiles()?.forEach { f ->
            if (f.isFile && f.name.startsWith("pre_") && f.name.endsWith(".wav")) {
                val len = f.length()
                if (len > 100L) {
                    val base = f.name.removePrefix("pre_").removeSuffix(".wav")
                    preloadedFiles[base] = f
                    bytes += len
                }
            }
        }
        preloadBytes.set(bytes)
        updatePreloadBadge()
    }

    private fun updatePreloadBadge() {
        val st = _state.value
        val chapters = st.chapters
        val curChIdx = chapters.indexOfFirst { it.id == st.currentChapter?.id }
        if (curChIdx < 0) {
            _state.update { it.copy(preloadedAhead = 0, preloadedChaptersCount = 0, preloadCacheBytes = preloadBytes.get()) }
            return
        }
        // Pure in-memory lookup — zero disk stat() calls on the UI thread!
        var totalLines = 0
        var fullChapters = 0
        val endIdx = (curChIdx + MAX_PRELOAD_CHAPTERS).coerceAtMost(chapters.size)
        for (ci in curChIdx until endIdx) {
            val ch = chapters[ci]
            val startLine = if (ci == curChIdx) (st.currentLineIndex + 1) else 0
            var chDone = 0
            val chNeeded = (ch.lineCount - startLine).coerceAtLeast(0)
            for (li in startLine until ch.lineCount) {
                if (preloadedFiles.containsKey(lineCacheKey(ch.id, li))) {
                    totalLines++
                    chDone++
                }
            }
            if (chNeeded > 0 && chDone == chNeeded) fullChapters++
        }
        _state.update { it.copy(preloadedAhead = totalLines, preloadedChaptersCount = fullChapters, preloadCacheBytes = preloadBytes.get()) }
    }

    private fun clearPreloadCache() {
        activeSynthKey = null
        activeSynthUtteranceId = null
        ttsEngine.stopPreload()
        releaseWakeLock()
        preloadedFiles.clear()
        preloadBytes.set(0L)
        _state.update { it.copy(preloadedAhead = 0, preloadedChaptersCount = 0, preloadCacheBytes = 0L, isPreloadingActive = false) }
        viewModelScope.launch(Dispatchers.IO) {
            runCatching { preloadDir.listFiles()?.forEach { it.delete() } }
        }
    }

    private fun prepareTextForSpeech(rawText: String, st: PlayerUiState): String {
        if (!st.applyGlossaryLive) return rawText
        var text = ManifestTools.applyRulesToText(rawText, st.glossaryRules)
        val overrides = cachedPronOverrides
        if (overrides.isNotEmpty()) {
            for ((term, pron) in overrides) {
                if (text.contains(term)) {
                    text = text.replace(term, pron)
                }
            }
        }
        return text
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
                if (preloadedFiles.containsKey(key)) continue

                val line = ch.lines.getOrNull(li) ?: continue
                val cfg = st.castConfigs[line.role] ?: CastVoiceConfig(rate = line.role.defaultRate, pitch = line.role.defaultPitch)
                val outFile = File(preloadDir, "pre_${key}.wav")
                val uttId = "pre_${key}_${System.nanoTime()}"

                activeSynthKey = key
                activeSynthUtteranceId = uttId
                acquireWakeLock()
                _state.update { it.copy(isPreloadingActive = true) }

                val spoken = prepareTextForSpeech(line.text, st)
                val started = ttsEngine.synthesizeToFile(spoken, cfg, st.globalSpeed, outFile, uttId)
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

        if (key != null && file != null) {
            viewModelScope.launch(Dispatchers.IO) {
                val len = if (file.exists()) file.length() else 0L
                if (len > 100L) {
                    if (preloadedFiles.put(key, file) == null) {
                        preloadBytes.addAndGet(len)
                    }
                }
                updatePreloadBadge()
            }
        }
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

    private fun scheduleAutoAdvance() {
        val st = _state.value
        if (!st.isPlaying) return
        val allowNextChapter = st.autoNextChapter && !st.sleepTimerEndOfChapter
        val pauseMs = st.linePauseMs.toLong().coerceIn(0L, 1200L)
        linePauseJob?.cancel()
        if (pauseMs <= 0L) {
            if (_state.value.repeatLineEnabled) speakCurrentLine()
            else advanceLine(autoNextChapter = allowNextChapter, stopOnEndOfChapter = st.sleepTimerEndOfChapter)
        } else {
            linePauseJob = viewModelScope.launch {
                delay(pauseMs)
                if (_state.value.isPlaying) {
                    if (_state.value.repeatLineEnabled) speakCurrentLine()
                    else advanceLine(
                        autoNextChapter = _state.value.autoNextChapter && !_state.value.sleepTimerEndOfChapter,
                        stopOnEndOfChapter = _state.value.sleepTimerEndOfChapter
                    )
                }
            }
        }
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
                    if (_state.value.isPlaying) scheduleAutoAdvance()
                }
                setOnErrorListener { _, _, _ ->
                    if (_state.value.isPlaying) scheduleAutoAdvance()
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
                    val albumId = _state.value.selectedAlbumId
                    if (_state.value.useCustomVoiceProfile && albumId != null) {
                        prefs.setAlbumCastConfig(albumId, role, next)
                    } else {
                        prefs.setCastConfig(role, next)
                    }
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
        scheduleAutoAdvance()
    }

    fun selectAlbum(albumId: String) {
        val album = _state.value.albums.firstOrNull { it.id == albumId } ?: return
        pause()
        clearPreloadCache()
        prefs.lastAlbumId = album.id
        loadAlbumJob?.cancel()
        ruleHitsJob?.cancel()
        cachedPronOverrides = emptyList()

        val (useCustom, albumCast) = loadCastForAlbum(album.id)
        val hidden = prefs.isGlossaryHiddenForAlbum(album.id)
        val pinned = prefs.getPinnedGlossaryIds(album.id)
        val pinnedChars = prefs.getPinnedCharacterIds(album.id)

        // Immediately clear previous novel's glossary/rules/characters so zero data leaks across novels!
        val cached = synchronized(chaptersCache) { chaptersCache[album.id] }
        if (cached != null) {
            val progress = cached.associate { it.id to prefs.getChapterLine(it.id).coerceIn(0, (it.lineCount - 1).coerceAtLeast(0)) }
            val pct = computeAlbumProgressPct(cached, progress)
            prefs.setAlbumProgressPct(album.id, pct)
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
                    chapterProgress = progress,
                    albumProgressPct = it.albumProgressPct + (album.id to pct),
                    glossaryEntries = emptyList(),
                    glossaryRules = emptyList(),
                    glossaryRuleHits = emptyMap(),
                    characters = emptyList(),
                    pinnedCharacterIds = pinnedChars,
                    hideGlossaryForAlbum = hidden,
                    pinnedGlossaryIds = pinned,
                    useCustomVoiceProfile = useCustom,
                    castConfigs = albumCast,
                    auditReport = null
                )
            }
            viewModelScope.launch(Dispatchers.IO) {
                val entries = repo.loadGlossaryEntries(album.id)
                val chars = repo.loadCharacters(album.id)
                rebuildPronOverrideCache(entries)
                val albumRules = repo.loadAlbumRules(album.id) ?: emptyList()
                bgmSfx.loadAlbumAudio(album.bgmDirPath, album.sfxDirPath)
                _state.update { it.copy(glossaryEntries = entries, glossaryRules = albumRules, characters = chars) }
                refreshRuleHitsAsync(albumRules)
            }
            if (_state.value.preloadEnabled) pumpPreloadQueue()
            return
        }

        _state.update {
            it.copy(
                selectedAlbumId = album.id,
                isImporting = true,
                glossaryEntries = emptyList(),
                glossaryRules = emptyList(),
                glossaryRuleHits = emptyMap(),
                characters = emptyList(),
                pinnedCharacterIds = pinnedChars,
                hideGlossaryForAlbum = hidden,
                pinnedGlossaryIds = pinned,
                useCustomVoiceProfile = useCustom,
                castConfigs = albumCast,
                auditReport = null
            )
        }
        loadAlbumJob = viewModelScope.launch(Dispatchers.IO) {
            val chapters = loadChaptersCached(album.id)
            val entries = repo.loadGlossaryEntries(album.id)
            val chars = repo.loadCharacters(album.id)
            rebuildPronOverrideCache(entries)
            val albumRules = repo.loadAlbumRules(album.id) ?: emptyList()
            bgmSfx.loadAlbumAudio(album.bgmDirPath, album.sfxDirPath)
            val progress = chapters.associate { it.id to prefs.getChapterLine(it.id).coerceIn(0, (it.lineCount - 1).coerceAtLeast(0)) }
            val pct = computeAlbumProgressPct(chapters, progress)
            prefs.setAlbumProgressPct(album.id, pct)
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
                    chapterProgress = progress,
                    albumProgressPct = it.albumProgressPct + (album.id to pct),
                    glossaryEntries = entries,
                    glossaryRules = albumRules,
                    characters = chars
                )
            }
            refreshRuleHitsAsync(albumRules)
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
                val entries = repo.loadGlossaryEntries(albumId)
                val chars = repo.loadCharacters(albumId)
                rebuildPronOverrideCache(entries)
                val albumRules = repo.loadAlbumRules(albumId) ?: _state.value.glossaryRules
                val progress = chapters.associate { it.id to prefs.getChapterLine(it.id).coerceIn(0, (it.lineCount - 1).coerceAtLeast(0)) }
                val updatedAlbum = albums.firstOrNull { it.id == albumId }
                updatedAlbum?.let { bgmSfx.loadAlbumAudio(it.bgmDirPath, it.sfxDirPath) }
                val pct = computeAlbumProgressPct(chapters, progress)
                prefs.setAlbumProgressPct(albumId, pct)
                _state.update {
                    it.copy(
                        isImporting = false,
                        albums = albums,
                        chapters = chapters,
                        chapterProgress = progress,
                        albumProgressPct = it.albumProgressPct + (albumId to pct),
                        glossaryEntries = entries,
                        glossaryRules = albumRules,
                        characters = chars,
                        infoMessage = buildString {
                            append("Updated ${summary.album.title}!")
                            if (summary.chaptersAdded > 0) append("\n• Chapters updated/added: ${summary.chaptersAdded}")
                            if (summary.bgmAdded > 0) append("\n• BGM added: ${summary.bgmAdded}")
                            if (summary.sfxAdded > 0) append("\n• SFX added: ${summary.sfxAdded}")
                            if (summary.glossaryAdded > 0) append("\n• Glossary entries merged: ${summary.glossaryAdded}")
                            if (summary.charactersAdded > 0) append("\n• Characters added/updated: ${summary.charactersAdded}")
                            if (summary.hasCover) append("\n• Cover artwork updated")
                            if (summary.chaptersAdded == 0 && summary.bgmAdded == 0 && summary.sfxAdded == 0 && summary.glossaryAdded == 0 && summary.charactersAdded == 0 && !summary.hasCover) {
                                append("\n• Metadata (title/author/synopsis) merged if provided; existing files kept untouched.")
                            }
                        }
                    )
                }
                refreshRuleHitsAsync(albumRules)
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
        val chapters = next?.let { loadChaptersCached(it.id) }.orEmpty()
        val entries = next?.let { repo.loadGlossaryEntries(it.id) }.orEmpty()
        val chars = next?.let { repo.loadCharacters(it.id) }.orEmpty()
        rebuildPronOverrideCache(entries)
        val nextRules = next?.let { repo.loadAlbumRules(it.id) } ?: emptyList()
        val (useCustom, albumCast) = loadCastForAlbum(next?.id)
        val hidden = next?.let { prefs.isGlossaryHiddenForAlbum(it.id) } ?: false
        val pinned = next?.let { prefs.getPinnedGlossaryIds(it.id) } ?: emptySet()
        val pinnedChars = next?.let { prefs.getPinnedCharacterIds(it.id) } ?: emptySet()
        val progress = chapters.associate { it.id to prefs.getChapterLine(it.id).coerceIn(0, (it.lineCount - 1).coerceAtLeast(0)) }
        val pctMap = buildInitialAlbumPctMap(albums).toMutableMap()
        if (next != null) {
            val pct = computeAlbumProgressPct(chapters, progress)
            prefs.setAlbumProgressPct(next.id, pct)
            pctMap[next.id] = pct
        }
        val startChId = next?.let { resolveSavedChapterId(it.id, chapters) }
        bgmSfx.loadAlbumAudio(next?.bgmDirPath, next?.sfxDirPath)
        _state.update {
            it.copy(
                albums = albums,
                albumProgressPct = pctMap.toMap(),
                selectedAlbumId = next?.id,
                chapters = chapters,
                currentChapterId = startChId,
                currentLineIndex = startChId?.let { cid -> progress[cid] } ?: 0,
                chapterProgress = progress,
                glossaryEntries = entries,
                glossaryRules = nextRules,
                glossaryRuleHits = emptyMap(),
                characters = chars,
                pinnedCharacterIds = pinnedChars,
                hideGlossaryForAlbum = hidden,
                pinnedGlossaryIds = pinned,
                useCustomVoiceProfile = useCustom,
                castConfigs = albumCast,
                auditReport = null,
                toastMessage = "Removed novel from shelf"
            )
        }
        refreshRuleHitsAsync(nextRules)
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
            val entries = activeAlbum?.let { repo.loadGlossaryEntries(it.id) }.orEmpty()
            val chars = activeAlbum?.let { repo.loadCharacters(it.id) }.orEmpty()
            rebuildPronOverrideCache(entries)
            val albumRules = activeAlbum?.let { repo.loadAlbumRules(it.id) } ?: emptyList()
            val progress = chapters.associate { it.id to prefs.getChapterLine(it.id).coerceIn(0, (it.lineCount - 1).coerceAtLeast(0)) }
            val (useCustom, albumCast) = loadCastForAlbum(activeAlbum?.id)
            val hidden = activeAlbum?.let { prefs.isGlossaryHiddenForAlbum(it.id) } ?: false
            val pinned = activeAlbum?.let { prefs.getPinnedGlossaryIds(it.id) } ?: emptySet()
            val pinnedChars = activeAlbum?.let { prefs.getPinnedCharacterIds(it.id) } ?: emptySet()
            val pctMap = buildInitialAlbumPctMap(albums).toMutableMap()
            if (activeAlbum != null) {
                val pct = computeAlbumProgressPct(chapters, progress)
                prefs.setAlbumProgressPct(activeAlbum.id, pct)
                pctMap[activeAlbum.id] = pct
                bgmSfx.loadAlbumAudio(activeAlbum.bgmDirPath, activeAlbum.sfxDirPath)
            }
            val startChId = activeAlbum?.let { resolveSavedChapterId(it.id, chapters) } ?: chapters.firstOrNull()?.id
            _state.update {
                it.copy(
                    isImporting = false,
                    albums = albums,
                    albumProgressPct = pctMap.toMap(),
                    selectedAlbumId = activeAlbum?.id,
                    chapters = chapters,
                    currentChapterId = startChId,
                    currentLineIndex = startChId?.let { cid -> progress[cid] } ?: 0,
                    activeBgm = chapters.firstOrNull { it.id == startChId }?.dominantBgm ?: "calm",
                    chapterProgress = progress,
                    glossaryEntries = entries,
                    glossaryRules = albumRules,
                    glossaryRuleHits = emptyMap(),
                    characters = chars,
                    pinnedCharacterIds = pinnedChars,
                    hideGlossaryForAlbum = hidden,
                    pinnedGlossaryIds = pinned,
                    useCustomVoiceProfile = useCustom,
                    castConfigs = albumCast,
                    auditReport = null,
                    lastImportSummary = summary,
                    errorMessage = if (summary == null) "Could not read pack. Use a .zip or ch_XXX.json files." else null
                )
            }
            refreshRuleHitsAsync(albumRules)
            if (_state.value.preloadEnabled) pumpPreloadQueue()
        }
    }

    fun updateAlbumCover(uri: Uri) {
        val albumId = _state.value.selectedAlbumId ?: return
        viewModelScope.launch(Dispatchers.IO) {
            repo.setAlbumCover(albumId, uri)
            _state.update { it.copy(albums = repo.loadAlbums(), toastMessage = "Cover updated") }
        }
    }

    fun updateAlbumMeta(title: String, author: String, description: String) {
        val albumId = _state.value.selectedAlbumId ?: return
        viewModelScope.launch(Dispatchers.IO) {
            repo.updateAlbumMeta(albumId, title, author, description)
            _state.update { it.copy(albums = repo.loadAlbums(), toastMessage = "Novel details saved") }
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
        if (startPlaying) {
            requestAudioFocus()
            startStatsTicker()
            speakCurrentLine()
        } else {
            pause()
        }
    }

    private fun requestAudioFocus(): Boolean {
        if (!_state.value.audioFocusEnabled) return true
        val req = audioFocusRequest ?: AudioFocusRequest.Builder(AudioManager.AUDIOFOCUS_GAIN)
            .setAudioAttributes(
                AudioAttributes.Builder()
                    .setUsage(AudioAttributes.USAGE_MEDIA)
                    .setContentType(AudioAttributes.CONTENT_TYPE_SPEECH)
                    .build()
            )
            .setWillPauseWhenDucked(false)
            .setOnAudioFocusChangeListener(audioFocusListener)
            .build()
            .also { audioFocusRequest = it }
        return audioManager.requestAudioFocus(req) == AudioManager.AUDIOFOCUS_REQUEST_GRANTED
    }

    private fun abandonAudioFocus() {
        audioFocusRequest?.let { req ->
            runCatching { audioManager.abandonAudioFocusRequest(req) }
        }
    }

    private fun startStatsTicker() {
        if (statsTickerJob?.isActive == true) return
        statsTickerJob = viewModelScope.launch(Dispatchers.IO) {
            while (_state.value.isPlaying) {
                delay(5_000L)
                if (_state.value.isPlaying) {
                    val updated = prefs.addListeningSeconds(5L, dateKey(), dateKey(-1))
                    _state.update { it.copy(listeningStats = updated) }
                }
            }
        }
    }

    private fun stopStatsTicker() {
        statsTickerJob?.cancel()
        statsTickerJob = null
    }

    fun togglePlayPause() {
        if (_state.value.isPlaying) pause() else play()
    }

    fun play() {
        if (_state.value.currentChapter == null) return
        pausedByAudioFocus = false
        requestAudioFocus()
        _state.update { it.copy(isPlaying = true) }
        acquireWakeLock()
        startStatsTicker()
        speakCurrentLine()
    }

    fun pause() {
        pausedByAudioFocus = false
        pauseInternal(abandonFocus = true)
    }

    private fun pauseInternal(abandonFocus: Boolean) {
        stopStatsTicker()
        persistPlaybackPositionNow()
        linePauseJob?.cancel()
        activeUtteranceId = null
        releaseVoicePlayer()
        ttsEngine.stopLive()
        bgmSfx.pauseBgm()
        _state.update { it.copy(isPlaying = false) }
        releaseWakeLockIfIdle()
        if (abandonFocus) abandonAudioFocus()
        syncNotification()
    }

    fun seekToLine(index: Int, autoPlay: Boolean = true) {
        val chapter = _state.value.currentChapter ?: return
        val clamped = index.coerceIn(0, (chapter.lineCount - 1).coerceAtLeast(0))
        linePauseJob?.cancel()
        prefs.setChapterLine(chapter.id, clamped)
        val shouldPlay = autoPlay || _state.value.isPlaying
        val nextProgress = _state.value.chapterProgress + (chapter.id to clamped)
        val curAlbumId = _state.value.selectedAlbumId
        val wasDone = chapter.lineCount > 0 && (_state.value.chapterProgress[chapter.id] ?: 0) >= chapter.lineCount - 1
        val nowDone = chapter.lineCount > 0 && clamped >= chapter.lineCount - 1
        val pctMap = if (curAlbumId != null && wasDone != nowDone) {
            val pct = computeAlbumProgressPct(_state.value.chapters, nextProgress)
            prefs.setAlbumProgressPct(curAlbumId, pct)
            _state.value.albumProgressPct + (curAlbumId to pct)
        } else _state.value.albumProgressPct
        _state.update {
            it.copy(
                currentLineIndex = clamped,
                activeBgm = chapter.lines.getOrNull(clamped)?.bgm ?: chapter.dominantBgm,
                chapterProgress = nextProgress,
                albumProgressPct = pctMap,
                isPlaying = shouldPlay
            )
        }
        updatePreloadBadge()
        if (shouldPlay) {
            requestAudioFocus()
            startStatsTicker()
            speakCurrentLine()
        }
    }

    fun markChapterCompleted(chapterId: String) {
        val ch = _state.value.chapters.firstOrNull { it.id == chapterId } ?: return
        val endIdx = (ch.lineCount - 1).coerceAtLeast(0)
        prefs.setChapterLine(chapterId, endIdx)
        val nextProgress = _state.value.chapterProgress + (chapterId to endIdx)
        val curAlbumId = _state.value.selectedAlbumId
        val pctMap = if (curAlbumId != null) {
            val pct = computeAlbumProgressPct(_state.value.chapters, nextProgress)
            prefs.setAlbumProgressPct(curAlbumId, pct)
            _state.value.albumProgressPct + (curAlbumId to pct)
        } else _state.value.albumProgressPct
        _state.update {
            it.copy(
                chapterProgress = nextProgress,
                albumProgressPct = pctMap,
                toastMessage = "Marked Ep ${ch.number} complete"
            )
        }
    }

    fun resetChapterProgress(chapterId: String) {
        val ch = _state.value.chapters.firstOrNull { it.id == chapterId } ?: return
        prefs.setChapterLine(chapterId, 0)
        val nextProgress = _state.value.chapterProgress + (chapterId to 0)
        val curAlbumId = _state.value.selectedAlbumId
        val pctMap = if (curAlbumId != null) {
            val pct = computeAlbumProgressPct(_state.value.chapters, nextProgress)
            prefs.setAlbumProgressPct(curAlbumId, pct)
            _state.value.albumProgressPct + (curAlbumId to pct)
        } else _state.value.albumProgressPct
        _state.update {
            it.copy(
                chapterProgress = nextProgress,
                albumProgressPct = pctMap,
                currentLineIndex = if (it.currentChapterId == chapterId) 0 else it.currentLineIndex,
                toastMessage = "Reset Ep ${ch.number} progress"
            )
        }
    }

    fun markChapterRangeCompleted(fromEp: Int, toEp: Int) {
        val chapters = _state.value.chapters
        if (chapters.isEmpty()) return
        val lo = minOf(fromEp, toEp)
        val hi = maxOf(fromEp, toEp)
        val targets = chapters.filter { it.number in lo..hi }
        if (targets.isEmpty()) {
            _state.update { it.copy(toastMessage = "No episodes in range $lo–$hi") }
            return
        }
        val nextProgress = _state.value.chapterProgress.toMutableMap()
        targets.forEach { ch ->
            val endIdx = (ch.lineCount - 1).coerceAtLeast(0)
            prefs.setChapterLine(ch.id, endIdx)
            nextProgress[ch.id] = endIdx
        }
        val curAlbumId = _state.value.selectedAlbumId
        val pctMap = if (curAlbumId != null) {
            val pct = computeAlbumProgressPct(chapters, nextProgress)
            prefs.setAlbumProgressPct(curAlbumId, pct)
            _state.value.albumProgressPct + (curAlbumId to pct)
        } else _state.value.albumProgressPct
        _state.update {
            it.copy(
                chapterProgress = nextProgress.toMap(),
                albumProgressPct = pctMap,
                toastMessage = "Marked ${targets.size} episode(s) complete"
            )
        }
    }

    fun resetAllChapterProgress() {
        val chapters = _state.value.chapters
        if (chapters.isEmpty()) return
        val nextProgress = chapters.associate { ch ->
            prefs.setChapterLine(ch.id, 0)
            ch.id to 0
        }
        val curAlbumId = _state.value.selectedAlbumId
        val pctMap = if (curAlbumId != null) {
            prefs.setAlbumProgressPct(curAlbumId, 0f)
            _state.value.albumProgressPct + (curAlbumId to 0f)
        } else _state.value.albumProgressPct
        _state.update {
            it.copy(
                chapterProgress = nextProgress,
                albumProgressPct = pctMap,
                currentLineIndex = 0,
                toastMessage = "Reset all chapter progress for this novel"
            )
        }
    }

    fun prevLine() = seekToLine((_state.value.currentLineIndex - 1).coerceAtLeast(0), autoPlay = _state.value.isPlaying)
    fun nextLine() = advanceLine(autoNextChapter = _state.value.autoNextChapter)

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

    private fun advanceLine(autoNextChapter: Boolean, stopOnEndOfChapter: Boolean = false) {
        val state = _state.value
        val chapter = state.currentChapter ?: return
        val nextIdx = state.currentLineIndex + 1
        if (nextIdx < chapter.lineCount) {
            prefs.setChapterLine(chapter.id, nextIdx)
            val nextProgress = state.chapterProgress + (chapter.id to nextIdx)
            val curAlbumId = state.selectedAlbumId
            val pctMap = if (curAlbumId != null && nextIdx == chapter.lineCount - 1) {
                val pct = computeAlbumProgressPct(state.chapters, nextProgress)
                prefs.setAlbumProgressPct(curAlbumId, pct)
                state.albumProgressPct + (curAlbumId to pct)
            } else state.albumProgressPct
            _state.update {
                it.copy(
                    currentLineIndex = nextIdx,
                    activeBgm = chapter.lines[nextIdx].bgm,
                    chapterProgress = nextProgress,
                    albumProgressPct = pctMap
                )
            }
            if (state.isPlaying) speakCurrentLine()
        } else if (stopOnEndOfChapter) {
            pause()
            _state.update {
                it.copy(
                    sleepTimerEndOfChapter = false,
                    sleepTimerRemainingMin = 0,
                    toastMessage = "Sleep timer paused at end of Ep ${chapter.number}"
                )
            }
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
            sfxFlashJob?.cancel()
            _state.update { it.copy(activeSfxCues = line.sfx) }
            sfxFlashJob = viewModelScope.launch {
                delay(2400L)
                _state.update { it.copy(activeSfxCues = emptyList()) }
            }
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
        val spoken = prepareTextForSpeech(line.text, state)
        ttsEngine.speak(spoken, line.role, config, state.globalSpeed, true, uttId)
        updatePreloadBadge()
    }

    fun updateSearch(query: String) = _state.update { it.copy(searchQuery = query) }

    fun setChapterSortOrder(order: ChapterSortOrder) {
        prefs.chapterSortOrder = order
        _state.update { it.copy(chapterSortOrder = order) }
    }

    fun adjustScriptFontSize(deltaSp: Float) {
        val next = (_state.value.scriptFontSizeSp + deltaSp).coerceIn(13f, 26f)
        prefs.scriptFontSizeSp = next
        _state.update { it.copy(scriptFontSizeSp = next) }
    }

    fun updateApplyGlossaryLive(enabled: Boolean) {
        prefs.applyGlossaryLive = enabled
        clearPreloadCache()
        _state.update {
            it.copy(
                applyGlossaryLive = enabled,
                toastMessage = if (enabled) "Live glossary TTS enabled" else "Live glossary TTS disabled"
            )
        }
        if (enabled && _state.value.preloadEnabled) pumpPreloadQueue()
    }

    fun updateLinePauseMs(ms: Int) {
        val clamped = ms.coerceIn(0, 1200)
        prefs.linePauseMs = clamped
        _state.update { it.copy(linePauseMs = clamped) }
    }

    fun updateAutoNextChapter(enabled: Boolean) {
        prefs.autoNextChapter = enabled
        _state.update { it.copy(autoNextChapter = enabled) }
    }

    fun updateCastConfig(role: SpeakerRole, config: CastVoiceConfig) {
        val st = _state.value
        val albumId = st.selectedAlbumId
        if (st.useCustomVoiceProfile && albumId != null) {
            prefs.setAlbumCastConfig(albumId, role, config)
        } else {
            prefs.setCastConfig(role, config)
        }
        clearPreloadCache()
        _state.update { it.copy(castConfigs = it.castConfigs + (role to config)) }
    }

    fun resetCastRole(role: SpeakerRole) {
        val cur = _state.value.castConfigs[role] ?: CastVoiceConfig()
        val reset = cur.copy(rate = role.defaultRate, pitch = role.defaultPitch)
        updateCastConfig(role, reset)
        _state.update { it.copy(toastMessage = "Reset ${role.label} rate & pitch") }
    }

    fun applyVoicePreset(preset: VoicePreset) {
        val st = _state.value
        val albumId = st.selectedAlbumId
        val updated = mapOf(
            SpeakerRole.N to (st.castConfigs[SpeakerRole.N] ?: CastVoiceConfig()).copy(rate = preset.nRate, pitch = preset.nPitch),
            SpeakerRole.M to (st.castConfigs[SpeakerRole.M] ?: CastVoiceConfig()).copy(rate = preset.mRate, pitch = preset.mPitch),
            SpeakerRole.F to (st.castConfigs[SpeakerRole.F] ?: CastVoiceConfig()).copy(rate = preset.fRate, pitch = preset.fPitch)
        )
        updated.forEach { (role, cfg) ->
            if (st.useCustomVoiceProfile && albumId != null) prefs.setAlbumCastConfig(albumId, role, cfg)
            else prefs.setCastConfig(role, cfg)
        }
        clearPreloadCache()
        _state.update { it.copy(castConfigs = updated, toastMessage = "Applied ${preset.name} preset") }
        if (_state.value.preloadEnabled) pumpPreloadQueue()
    }

    fun setUseCustomVoiceProfile(enabled: Boolean) {
        val albumId = _state.value.selectedAlbumId ?: return
        prefs.setCustomVoiceProfileEnabled(albumId, enabled)
        if (enabled) {
            // Seed per-novel profile from current global voices so switching feels seamless
            SpeakerRole.entries.forEach { role ->
                val cur = _state.value.castConfigs[role] ?: prefs.getCastConfig(role)
                prefs.setAlbumCastConfig(albumId, role, cur)
            }
        }
        val (_, nextCast) = loadCastForAlbum(albumId)
        clearPreloadCache()
        _state.update {
            it.copy(
                useCustomVoiceProfile = enabled,
                castConfigs = nextCast,
                toastMessage = if (enabled) "Using custom voices for this novel" else "Using global voice profile"
            )
        }
    }

    fun setHideGlossaryForAlbum(hidden: Boolean) {
        val albumId = _state.value.selectedAlbumId ?: return
        prefs.setGlossaryHiddenForAlbum(albumId, hidden)
        _state.update {
            it.copy(
                hideGlossaryForAlbum = hidden,
                toastMessage = if (hidden) "Glossary hidden for this novel (still in Settings → System)" else "Glossary visible for this novel"
            )
        }
    }

    fun setSpoilerSafeGlossary(enabled: Boolean) {
        prefs.spoilerSafeGlossary = enabled
        _state.update { it.copy(spoilerSafeGlossary = enabled) }
    }

    fun setHideEmptyGlossaryCategories(enabled: Boolean) {
        prefs.hideEmptyGlossaryCategories = enabled
        _state.update { it.copy(hideEmptyGlossaryCategories = enabled) }
    }

    fun setScriptTapLookupEnabled(enabled: Boolean) {
        prefs.scriptTapLookupEnabled = enabled
        _state.update { it.copy(scriptTapLookupEnabled = enabled) }
    }

    fun togglePinGlossaryEntry(entryId: String) {
        val albumId = _state.value.selectedAlbumId ?: return
        val cur = _state.value.pinnedGlossaryIds
        val next = if (cur.contains(entryId)) cur - entryId else cur + entryId
        prefs.setPinnedGlossaryIds(albumId, next)
        _state.update {
            it.copy(
                pinnedGlossaryIds = next,
                toastMessage = if (cur.contains(entryId)) "Unpinned term" else "Pinned term"
            )
        }
    }

    fun togglePinCharacter(characterId: String) {
        val albumId = _state.value.selectedAlbumId ?: return
        val cur = _state.value.pinnedCharacterIds
        val next = if (cur.contains(characterId)) cur - characterId else cur + characterId
        prefs.setPinnedCharacterIds(albumId, next)
        _state.update {
            it.copy(
                pinnedCharacterIds = next,
                toastMessage = if (cur.contains(characterId)) "Unpinned character" else "Pinned character"
            )
        }
    }

    fun importCharactersFromUris(uris: List<Uri>) {
        val albumId = _state.value.selectedAlbumId ?: return
        if (uris.isEmpty()) return
        _state.update { it.copy(isImporting = true) }
        viewModelScope.launch(Dispatchers.IO) {
            val added = repo.importCharactersFromUris(albumId, uris)
            val chars = repo.loadCharacters(albumId)
            val albums = repo.loadAlbums()
            _state.update {
                it.copy(
                    isImporting = false,
                    albums = albums,
                    characters = chars,
                    toastMessage = if (added > 0) "Imported $added character file(s)/entry(s)" else "No valid characters found in selection"
                )
            }
        }
    }

    fun removeCharacter(character: CharacterProfile) {
        val albumId = _state.value.selectedAlbumId ?: return
        val updated = _state.value.characters.filterNot { it.id == character.id }
        val nextPinned = _state.value.pinnedCharacterIds - character.id
        prefs.setPinnedCharacterIds(albumId, nextPinned)
        _state.update {
            it.copy(
                characters = updated,
                pinnedCharacterIds = nextPinned,
                toastMessage = "Removed '${character.name}'"
            )
        }
        viewModelScope.launch(Dispatchers.IO) {
            // Only write non-image-only entries to characters.json; delete the portrait image file if present
            val jsonEntries = updated.filterNot { it.id.startsWith("c_img_") }
            repo.saveCharacters(albumId, jsonEntries)
            character.imagePath?.let { path ->
                runCatching { File(path).delete() }
            }
            val reloaded = repo.loadCharacters(albumId)
            _state.update { it.copy(albums = repo.loadAlbums(), characters = reloaded) }
        }
    }

    fun toggleRepeatLine() {
        val next = !_state.value.repeatLineEnabled
        prefs.repeatLineEnabled = next
        _state.update {
            it.copy(
                repeatLineEnabled = next,
                toastMessage = if (next) "Repeat current line ON" else "Repeat current line OFF"
            )
        }
    }

    fun setAudioFocusEnabled(enabled: Boolean) {
        prefs.audioFocusEnabled = enabled
        _state.update { it.copy(audioFocusEnabled = enabled) }
        if (!enabled) {
            pausedByAudioFocus = false
            abandonAudioFocus()
        }
    }

    fun setHeadsetPauseEnabled(enabled: Boolean) {
        prefs.headsetPauseEnabled = enabled
        _state.update { it.copy(headsetPauseEnabled = enabled) }
    }

    fun resetSpeedToOne() {
        prefs.globalSpeed = 1.0f
        clearPreloadCache()
        _state.update { it.copy(globalSpeed = 1.0f, toastMessage = "Speed reset to 1x") }
    }

    fun importBgmToGroup(groupName: String, uris: List<Uri>) {
        val albumId = _state.value.selectedAlbumId ?: return
        if (uris.isEmpty()) return
        viewModelScope.launch(Dispatchers.IO) {
            val added = repo.importBgmToGroup(albumId, groupName, uris)
            val albums = repo.loadAlbums()
            val cur = albums.firstOrNull { it.id == albumId }
            if (cur != null) bgmSfx.loadAlbumAudio(cur.bgmDirPath, cur.sfxDirPath)
            _state.update { it.copy(albums = albums, toastMessage = "Added $added track(s) to '$groupName'") }
        }
    }

    fun previewBgmGroup(mood: String) {
        if (!bgmSfx.hasBgmGroup(mood)) {
            _state.update { it.copy(toastMessage = "No BGM tracks in '$mood' yet") }
            return
        }
        bgmSfx.configure(true, _state.value.bgmVolume.coerceAtLeast(0.18f), _state.value.sfxEnabled)
        bgmSfx.playBgm(mood, forceRotate = true)
        _state.update { it.copy(activeBgm = mood, toastMessage = "Previewing '$mood' BGM") }
    }

    fun stopBgmPreview() {
        if (!_state.value.isPlaying) bgmSfx.pauseBgm()
        bgmSfx.configure(_state.value.bgmEnabled, _state.value.bgmVolume, _state.value.sfxEnabled)
    }

    fun previewSfxCue(cue: String) {
        val ok = bgmSfx.previewSfx(cue)
        if (!ok) _state.update { it.copy(toastMessage = "SFX '$cue' not loaded") }
    }

    fun setSleepTimerMinutes(minutes: Int) {
        sleepTimerJob?.cancel()
        if (minutes == -1) {
            _state.update {
                it.copy(
                    sleepTimerRemainingMin = 0,
                    sleepTimerEndOfChapter = true,
                    toastMessage = "Will pause at end of chapter"
                )
            }
            return
        }
        _state.update { it.copy(sleepTimerRemainingMin = minutes, sleepTimerEndOfChapter = false) }
        if (minutes > 0) {
            _state.update { it.copy(toastMessage = "Sleep timer set: ${minutes}m") }
            sleepTimerJob = viewModelScope.launch {
                var rem = minutes
                while (rem > 0) {
                    if (rem == 1) {
                        delay(45_000L)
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
        } else {
            _state.update { it.copy(toastMessage = "Sleep timer off") }
        }
    }

    fun cycleSleepTimer() {
        val st = _state.value
        val next = when {
            st.sleepTimerEndOfChapter -> 0
            st.sleepTimerRemainingMin <= 0 -> 15
            st.sleepTimerRemainingMin <= 15 -> 30
            st.sleepTimerRemainingMin <= 30 -> 45
            st.sleepTimerRemainingMin <= 45 -> 60
            else -> -1
        }
        setSleepTimerMinutes(next)
    }

    fun scanActiveAlbum() {
        val albumId = _state.value.selectedAlbumId ?: return
        val rules = _state.value.glossaryRules
        viewModelScope.launch(Dispatchers.IO) {
            val rep = ManifestTools.scanAlbum(repo.getAlbumDir(albumId), rules)
            val hits = ManifestTools.computeRuleHits(_state.value.chapters, rules)
            _state.update { it.copy(auditReport = rep, glossaryRuleHits = hits) }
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
            val hits = ManifestTools.computeRuleHits(reloaded, rules)
            _state.update { it.copy(chapters = reloaded, auditReport = rep, glossaryRuleHits = hits, infoMessage = rep.lastFixSummary) }
        }
    }

    private fun persistActiveRules(updated: List<GlossaryRule>) {
        val albumId = _state.value.selectedAlbumId
        if (albumId != null) {
            viewModelScope.launch(Dispatchers.IO) { repo.saveAlbumRules(albumId, updated) }
        } else {
            prefs.saveGlossary(updated)
        }
    }

    private fun refreshRuleHitsAsync(rules: List<GlossaryRule>) {
        ruleHitsJob?.cancel()
        val chapters = _state.value.chapters
        if (chapters.isEmpty() || rules.isEmpty()) {
            _state.update { it.copy(glossaryRuleHits = emptyMap()) }
            return
        }
        ruleHitsJob = viewModelScope.launch(Dispatchers.Default) {
            val hits = ManifestTools.computeRuleHits(chapters, rules)
            _state.update { it.copy(glossaryRuleHits = hits) }
        }
    }

    fun addGlossaryRule(find: String, replace: String) {
        if (find.isBlank()) return
        val updated = _state.value.glossaryRules.filterNot { it.find == find.trim() } + GlossaryRule(find.trim(), replace.trim())
        persistActiveRules(updated)
        if (_state.value.applyGlossaryLive) clearPreloadCache()
        _state.update { it.copy(glossaryRules = updated, toastMessage = "Rule added for this novel") }
        refreshRuleHitsAsync(updated)
    }

    fun updateGlossaryRule(oldRule: GlossaryRule, newFind: String, newReplace: String) {
        val cleanFind = newFind.trim()
        if (cleanFind.isEmpty()) return
        val updated = _state.value.glossaryRules.map {
            if (it == oldRule) GlossaryRule(cleanFind, newReplace.trim()) else it
        }.distinctBy { it.find }
        persistActiveRules(updated)
        if (_state.value.applyGlossaryLive) clearPreloadCache()
        _state.update { it.copy(glossaryRules = updated, toastMessage = "Rule updated") }
        refreshRuleHitsAsync(updated)
    }

    fun removeGlossaryRule(rule: GlossaryRule) {
        val updated = _state.value.glossaryRules.filterNot { r -> r == rule }
        persistActiveRules(updated)
        if (_state.value.applyGlossaryLive) clearPreloadCache()
        _state.update { it.copy(glossaryRules = updated, toastMessage = "Rule removed") }
        refreshRuleHitsAsync(updated)
    }

    fun resetGlossaryRulesToDefault() {
        val updated = ManifestTools.DEFAULT_GLOSSARY
        persistActiveRules(updated)
        if (_state.value.applyGlossaryLive) clearPreloadCache()
        _state.update { it.copy(glossaryRules = updated, toastMessage = "Loaded default rules for this novel") }
        refreshRuleHitsAsync(updated)
    }

    fun importBulkGlossaryRules(raw: String): Int {
        val parsed = ManifestTools.parseBulkRules(raw)
        if (parsed.isEmpty()) return 0
        val merged = LinkedHashMap<String, GlossaryRule>()
        _state.value.glossaryRules.forEach { merged[it.find] = it }
        parsed.forEach { merged[it.find] = it }
        val updated = merged.values.toList()
        persistActiveRules(updated)
        if (_state.value.applyGlossaryLive) clearPreloadCache()
        _state.update { it.copy(glossaryRules = updated, toastMessage = "Imported ${parsed.size} rule(s)") }
        refreshRuleHitsAsync(updated)
        return parsed.size
    }

    fun autoCategorizeGlossary() {
        val albumId = _state.value.selectedAlbumId ?: return
        val current = _state.value.glossaryEntries
        if (current.isEmpty()) return
        viewModelScope.launch(Dispatchers.Default) {
            var changed = 0
            val updated = current.map { entry ->
                val guessed = ManifestTools.autoCategorize(entry)
                if (guessed != entry.category) {
                    changed++
                    entry.copy(category = guessed)
                } else entry
            }
            if (changed > 0) {
                repo.saveGlossaryEntries(albumId, updated)
                _state.update {
                    it.copy(
                        glossaryEntries = updated,
                        toastMessage = "Auto-categorized $changed term(s)"
                    )
                }
            } else {
                _state.update { it.copy(toastMessage = "All terms already categorized") }
            }
        }
    }

    fun addGlossaryEntry(
        term: String,
        alias: String,
        category: GlossaryCategory,
        description: String,
        pronunciation: String
    ) {
        val albumId = _state.value.selectedAlbumId ?: return
        val cleanTerm = term.trim()
        if (cleanTerm.isEmpty()) return
        val entry = GlossaryEntry(
            id = ManifestTools.newGlossaryId(),
            term = cleanTerm,
            alias = alias.trim(),
            category = category,
            description = description.trim(),
            pronunciation = pronunciation.trim()
        )
        val updated = listOf(entry) + _state.value.glossaryEntries
        rebuildPronOverrideCache(updated)
        _state.update { it.copy(glossaryEntries = updated, toastMessage = "Added '$cleanTerm' to glossary") }
        viewModelScope.launch(Dispatchers.IO) {
            repo.saveGlossaryEntries(albumId, updated)
            _state.update { it.copy(albums = repo.loadAlbums()) }
        }
        if (pronunciation.isNotBlank() && _state.value.applyGlossaryLive) clearPreloadCache()
    }

    fun updateGlossaryEntry(updatedEntry: GlossaryEntry) {
        val albumId = _state.value.selectedAlbumId ?: return
        val updated = _state.value.glossaryEntries.map { if (it.id == updatedEntry.id) updatedEntry else it }
        rebuildPronOverrideCache(updated)
        _state.update { it.copy(glossaryEntries = updated, toastMessage = "Updated '${updatedEntry.term}'") }
        viewModelScope.launch(Dispatchers.IO) {
            repo.saveGlossaryEntries(albumId, updated)
            _state.update { it.copy(albums = repo.loadAlbums()) }
        }
        if (_state.value.applyGlossaryLive) clearPreloadCache()
    }

    fun removeGlossaryEntry(entry: GlossaryEntry) {
        val albumId = _state.value.selectedAlbumId ?: return
        val updated = _state.value.glossaryEntries.filterNot { it.id == entry.id }
        rebuildPronOverrideCache(updated)
        _state.update { it.copy(glossaryEntries = updated, toastMessage = "Removed '${entry.term}'") }
        viewModelScope.launch(Dispatchers.IO) {
            repo.saveGlossaryEntries(albumId, updated)
            _state.update { it.copy(albums = repo.loadAlbums()) }
        }
        if (_state.value.applyGlossaryLive) clearPreloadCache()
    }

    fun importGlossaryEntriesJson(rawJson: String): Int {
        val albumId = _state.value.selectedAlbumId ?: return 0
        val parsed = ManifestTools.parseGlossaryEntriesJson(rawJson)
        if (parsed.isEmpty()) return 0
        val merged = LinkedHashMap<String, GlossaryEntry>()
        _state.value.glossaryEntries.forEach { merged[it.term.lowercase()] = it }
        parsed.forEach { inc ->
            val key = inc.term.lowercase()
            val prev = merged[key]
            merged[key] = if (prev == null) inc else prev.copy(
                alias = inc.alias.ifBlank { prev.alias },
                category = if (inc.category != GlossaryCategory.OTHER) inc.category else prev.category,
                description = inc.description.ifBlank { prev.description },
                pronunciation = inc.pronunciation.ifBlank { prev.pronunciation }
            )
        }
        val updated = merged.values.toList()
        rebuildPronOverrideCache(updated)
        _state.update { it.copy(glossaryEntries = updated, toastMessage = "Imported ${parsed.size} glossary term(s)") }
        viewModelScope.launch(Dispatchers.IO) {
            repo.saveGlossaryEntries(albumId, updated)
            _state.update { it.copy(albums = repo.loadAlbums()) }
        }
        return parsed.size
    }

    fun importGlossaryEntriesFromUri(uri: Uri) {
        viewModelScope.launch(Dispatchers.IO) {
            val raw = runCatching {
                getApplication<Application>().contentResolver.openInputStream(uri)
                    ?.bufferedReader(Charsets.UTF_8)?.use { it.readText() }
            }.getOrNull()
            if (raw.isNullOrBlank()) {
                _state.update { it.copy(toastMessage = "Could not read glossary file") }
                return@launch
            }
            val count = importGlossaryEntriesJson(raw)
            if (count == 0) {
                val bulk = importBulkGlossaryRules(raw)
                if (bulk == 0) _state.update { it.copy(toastMessage = "No valid glossary terms found") }
            }
        }
    }

    fun findTermMatchesAsync(query: String, alias: String = "", onResult: (List<GlossaryMatch>) -> Unit) {
        val chapters = _state.value.chapters
        viewModelScope.launch(Dispatchers.Default) {
            val matches = ManifestTools.findMatchesInChapters(chapters, query, alias)
            onResult(matches)
        }
    }

    fun clearCrashLog() {
        CrashLog.clear(getApplication())
        _state.update { it.copy(lastCrashLog = null, toastMessage = "Crash log cleared") }
    }

    fun toggleBookmark(lineIndex: Int = _state.value.currentLineIndex, note: String = "") {
        val ch = _state.value.currentChapter ?: return
        val line = ch.lines.getOrNull(lineIndex) ?: return
        val key = "${ch.id}__${lineIndex}"
        val existing = _state.value.bookmarks
        val removing = existing.any { it.id == key }
        val updated = if (removing) {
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
                    roleCode = line.role.code,
                    albumId = ch.albumId.ifBlank { _state.value.selectedAlbumId.orEmpty() },
                    createdAt = System.currentTimeMillis(),
                    note = note.trim()
                )
            ) + existing
        }
        prefs.saveBookmarks(updated)
        _state.update {
            it.copy(
                bookmarks = updated,
                toastMessage = if (removing) "Bookmark removed" else "Bookmarked Ep ${ch.number} • Line ${lineIndex + 1}"
            )
        }
    }

    fun updateBookmarkNote(bookmarkId: String, note: String) {
        val updated = _state.value.bookmarks.map {
            if (it.id == bookmarkId) it.copy(note = note.trim()) else it
        }
        prefs.saveBookmarks(updated)
        _state.update { it.copy(bookmarks = updated, toastMessage = "Bookmark note saved") }
    }

    fun removeBookmark(bookmark: BookmarkItem) {
        val updated = _state.value.bookmarks.filterNot { it.id == bookmark.id }
        prefs.saveBookmarks(updated)
        _state.update { it.copy(bookmarks = updated, toastMessage = "Bookmark removed") }
    }

    fun clearBookmarksForAlbum(albumId: String) {
        val updated = _state.value.bookmarks.filterNot {
            val bAlbum = it.albumId.ifBlank { it.chapterId.substringBefore("__", "") }
            bAlbum == albumId
        }
        prefs.saveBookmarks(updated)
        _state.update { it.copy(bookmarks = updated, toastMessage = "Cleared novel bookmarks") }
    }

    fun jumpToMatch(chapterId: String, lineIndex: Int, startPlaying: Boolean = false) {
        val chExists = _state.value.chapters.any { it.id == chapterId }
        if (!chExists) return
        val curAlbumId = _state.value.selectedAlbumId
        if (curAlbumId != null) prefs.setLastChapterForAlbum(curAlbumId, chapterId)
        prefs.setChapterLine(chapterId, lineIndex)
        _state.update {
            it.copy(
                currentChapterId = chapterId,
                currentLineIndex = lineIndex,
                chapterProgress = it.chapterProgress + (chapterId to lineIndex),
                activeBgm = it.chapters.firstOrNull { c -> c.id == chapterId }?.lines?.getOrNull(lineIndex)?.bgm ?: it.activeBgm,
                isPlaying = startPlaying
            )
        }
        updatePreloadBadge()
        if (startPlaying) speakCurrentLine()
    }

    fun jumpToBookmark(bookmark: BookmarkItem) {
        val bAlbumId = bookmark.albumId.ifBlank { bookmark.chapterId.substringBefore("__", "") }
        if (bAlbumId.isNotBlank() && bAlbumId != _state.value.selectedAlbumId) {
            val targetAlbum = _state.value.albums.firstOrNull { it.id == bAlbumId } ?: return
            pause()
            clearPreloadCache()
            ruleHitsJob?.cancel()
            cachedPronOverrides = emptyList()
            val (useCustom, albumCast) = loadCastForAlbum(targetAlbum.id)
            val hidden = prefs.isGlossaryHiddenForAlbum(targetAlbum.id)
            val pinned = prefs.getPinnedGlossaryIds(targetAlbum.id)
            val pinnedChars = prefs.getPinnedCharacterIds(targetAlbum.id)
            _state.update {
                it.copy(
                    glossaryEntries = emptyList(),
                    glossaryRules = emptyList(),
                    glossaryRuleHits = emptyMap(),
                    characters = emptyList(),
                    pinnedCharacterIds = pinnedChars,
                    hideGlossaryForAlbum = hidden,
                    pinnedGlossaryIds = pinned,
                    useCustomVoiceProfile = useCustom,
                    castConfigs = albumCast,
                    auditReport = null
                )
            }
            viewModelScope.launch(Dispatchers.IO) {
                val chapters = loadChaptersCached(targetAlbum.id)
                val entries = repo.loadGlossaryEntries(targetAlbum.id)
                val chars = repo.loadCharacters(targetAlbum.id)
                rebuildPronOverrideCache(entries)
                val albumRules = repo.loadAlbumRules(targetAlbum.id) ?: emptyList()
                bgmSfx.loadAlbumAudio(targetAlbum.bgmDirPath, targetAlbum.sfxDirPath)
                val progress = chapters.associate { it.id to prefs.getChapterLine(it.id).coerceIn(0, (it.lineCount - 1).coerceAtLeast(0)) }
                val targetCh = chapters.firstOrNull { it.id == bookmark.chapterId }
                val clampedLine = targetCh?.let { bookmark.lineIndex.coerceIn(0, (it.lineCount - 1).coerceAtLeast(0)) } ?: 0
                prefs.setLastChapterForAlbum(targetAlbum.id, bookmark.chapterId)
                prefs.setChapterLine(bookmark.chapterId, clampedLine)
                val nextProgress = progress + (bookmark.chapterId to clampedLine)
                val pct = computeAlbumProgressPct(chapters, nextProgress)
                prefs.setAlbumProgressPct(targetAlbum.id, pct)
                _state.update {
                    it.copy(
                        selectedAlbumId = targetAlbum.id,
                        chapters = chapters,
                        currentChapterId = targetCh?.id ?: chapters.firstOrNull()?.id,
                        currentLineIndex = clampedLine,
                        activeBgm = targetCh?.lines?.getOrNull(clampedLine)?.bgm ?: targetCh?.dominantBgm ?: "calm",
                        chapterProgress = nextProgress,
                        albumProgressPct = it.albumProgressPct + (targetAlbum.id to pct),
                        glossaryEntries = entries,
                        glossaryRules = albumRules,
                        characters = chars
                    )
                }
                refreshRuleHitsAsync(albumRules)
            }
            return
        }
        jumpToMatch(bookmark.chapterId, bookmark.lineIndex, startPlaying = false)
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
                invalidateAlbumCache()
                val albums = repo.loadAlbums()
                val first = albums.firstOrNull()
                val chapters = first?.let { loadChaptersCached(it.id, forceReload = true) }.orEmpty()
                val entries = first?.let { repo.loadGlossaryEntries(it.id) }.orEmpty()
                val chars = first?.let { repo.loadCharacters(it.id) }.orEmpty()
                rebuildPronOverrideCache(entries)
                val rules = first?.let { repo.loadAlbumRules(it.id) } ?: emptyList()
                val (useCustom, albumCast) = loadCastForAlbum(first?.id)
                val hidden = first?.let { prefs.isGlossaryHiddenForAlbum(it.id) } ?: false
                val pinned = first?.let { prefs.getPinnedGlossaryIds(it.id) } ?: emptySet()
                val pinnedChars = first?.let { prefs.getPinnedCharacterIds(it.id) } ?: emptySet()
                val progress = chapters.associate { it.id to prefs.getChapterLine(it.id).coerceIn(0, (it.lineCount - 1).coerceAtLeast(0)) }
                val pctMap = buildInitialAlbumPctMap(albums).toMutableMap()
                if (first != null) {
                    val pct = computeAlbumProgressPct(chapters, progress)
                    prefs.setAlbumProgressPct(first.id, pct)
                    pctMap[first.id] = pct
                }
                _state.update {
                    it.copy(
                        albums = albums,
                        albumProgressPct = pctMap.toMap(),
                        selectedAlbumId = first?.id,
                        chapters = chapters,
                        currentChapterId = chapters.firstOrNull()?.id,
                        currentLineIndex = chapters.firstOrNull()?.let { c -> progress[c.id] } ?: 0,
                        chapterProgress = progress,
                        glossaryRules = rules,
                        glossaryEntries = entries,
                        glossaryRuleHits = emptyMap(),
                        characters = chars,
                        pinnedCharacterIds = pinnedChars,
                        hideGlossaryForAlbum = hidden,
                        pinnedGlossaryIds = pinned,
                        useCustomVoiceProfile = useCustom,
                        castConfigs = albumCast,
                        bookmarks = prefs.loadBookmarks(),
                        applyGlossaryLive = prefs.applyGlossaryLive,
                        linePauseMs = prefs.linePauseMs,
                        autoNextChapter = prefs.autoNextChapter,
                        repeatLineEnabled = prefs.repeatLineEnabled,
                        audioFocusEnabled = prefs.audioFocusEnabled,
                        headsetPauseEnabled = prefs.headsetPauseEnabled,
                        spoilerSafeGlossary = prefs.spoilerSafeGlossary,
                        hideEmptyGlossaryCategories = prefs.hideEmptyGlossaryCategories,
                        scriptTapLookupEnabled = prefs.scriptTapLookupEnabled,
                        scriptFontSizeSp = prefs.scriptFontSizeSp,
                        chapterSortOrder = prefs.chapterSortOrder,
                        listeningStats = prefs.loadListeningStats(dateKey()),
                        auditReport = null,
                        infoMessage = "Backup restored (${albums.size} album(s))."
                    )
                }
                refreshRuleHitsAsync(rules)
            } else {
                _state.update { it.copy(infoMessage = "Could not restore backup ZIP.") }
            }
        }
    }

    fun testSingleVoice(role: SpeakerRole) {
        releaseVoicePlayer()
        val cfg = _state.value.castConfigs[role] ?: CastVoiceConfig(rate = role.defaultRate, pitch = role.defaultPitch)
        val sample = when (role) {
            SpeakerRole.N -> "यह नैरेटर की आवाज़ का नमूना है।"
            SpeakerRole.M -> "मैं इस चुनौती के लिए बिल्कुल तैयार हूँ!"
            SpeakerRole.F -> "ध्यान से सुनो, समय बहुत कम है।"
        }
        ttsEngine.stopLive()
        ttsEngine.speak(sample, role, cfg, _state.value.globalSpeed, true, "demo_${role.code}")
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
        _state.update { it.copy(globalSpeed = next, toastMessage = "Speed ${String.format("%.2f", next).trimEnd('0').trimEnd('.')}x") }
    }

    fun clearPreloadBufferManually() {
        clearPreloadCache()
        _state.update { it.copy(toastMessage = "Preload buffer cleared") }
    }

    fun showToast(message: String) = _state.update { it.copy(toastMessage = message) }
    fun clearToast() = _state.update { it.copy(toastMessage = null) }
    fun clearInfoMessage() = _state.update { it.copy(infoMessage = null) }

    fun persistPlaybackPositionNow() {
        val st = _state.value
        prefs.commitPlaybackState(st.selectedAlbumId, st.currentChapterId, st.currentLineIndex)
    }

    override fun onCleared() {
        persistPlaybackPositionNow()
        stopStatsTicker()
        abandonAudioFocus()
        super.onCleared()
        sleepTimerJob?.cancel()
        loadAlbumJob?.cancel()
        linePauseJob?.cancel()
        sfxFlashJob?.cancel()
        ruleHitsJob?.cancel()
        runCatching { getApplication<Application>().unregisterReceiver(mediaReceiver) }
        runCatching { getApplication<Application>().unregisterReceiver(noisyReceiver) }
        PlaybackNotificationService.stop(getApplication())
        releaseVoicePlayer()
        releaseWakeLock()
        ttsEngine.release()
        bgmSfx.release()
    }
}
