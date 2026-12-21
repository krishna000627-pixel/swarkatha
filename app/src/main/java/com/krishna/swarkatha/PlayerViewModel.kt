package com.krishna.swarkatha

import android.app.Application
import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import android.content.IntentFilter
import android.media.AudioAttributes
import android.media.MediaPlayer
import android.net.Uri
import androidx.core.content.ContextCompat
import androidx.lifecycle.AndroidViewModel
import androidx.lifecycle.viewModelScope
import com.krishna.swarkatha.audio.BgmSfxEngine
import com.krishna.swarkatha.audio.MultiVoiceTtsEngine
import com.krishna.swarkatha.audio.PlaybackNotificationService
import com.krishna.swarkatha.data.CastVoiceConfig
import com.krishna.swarkatha.data.GlossaryRule
import com.krishna.swarkatha.data.ManifestTools
import com.krishna.swarkatha.data.VoicePreset
import com.krishna.swarkatha.data.GlossaryRule
import com.krishna.swarkatha.data.ManifestTools
import com.krishna.swarkatha.data.VoicePreset
import com.krishna.swarkatha.data.ManifestRepository
import com.krishna.swarkatha.data.PlayerUiState
import com.krishna.swarkatha.data.PrefsStore
import com.krishna.swarkatha.data.SpeakerRole
import com.krishna.swarkatha.data.TtsVoiceInfo
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.delay
import kotlinx.coroutines.Job
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import java.io.File

class PlayerViewModel(application: Application) : AndroidViewModel(application) {

    private val repo = ManifestRepository(application)
    private val prefs = PrefsStore(application)
    private val bgmSfx = BgmSfxEngine()
    private val preloadDir: File = File(application.cacheDir, "tts_preload").apply {
        deleteRecursively()
        mkdirs()
    }

    private var activeUtteranceId: String? = null
    private var voicePlayer: MediaPlayer? = null
    private val preloadedFiles = LinkedHashMap<String, File>()
    private var activeSynthKey: String? = null
    private var activeSynthUtteranceId: String? = null
    private val LOOKAHEAD_LINES = 6
    private var sleepTimerJob: Job? = null

    private val _state = MutableStateFlow(PlayerUiState())
    val state: StateFlow<PlayerUiState> = _state.asStateFlow()

    private val ttsEngine = MultiVoiceTtsEngine(
        context = application,
        onReady = { voices, statusMsg -> handleTtsReady(voices, statusMsg) },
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

        val albums = repo.loadAlbums()
        val initialAlbum = albums.firstOrNull { it.id == prefs.lastChapterId?.substringBefore("__") } ?: albums.firstOrNull()
        val chapters = initialAlbum?.let { repo.loadChapters(it.id) }.orEmpty()
        initialAlbum?.let { bgmSfx.loadAlbumAudio(it.bgmDirPath, it.sfxDirPath) }

        val progress = chapters.associate { it.id to prefs.getChapterLine(it.id).coerceIn(0, (it.lineCount - 1).coerceAtLeast(0)) }
        val startChId = prefs.lastChapterId?.takeIf { id -> chapters.any { it.id == id } } ?: chapters.firstOrNull()?.id
        val startLine = startChId?.let { progress[it] } ?: 0
        val startBgm = chapters.firstOrNull { it.id == startChId }?.dominantBgm ?: "calm"

        val cast = mapOf(
            SpeakerRole.N to prefs.getCastConfig(SpeakerRole.N),
            SpeakerRole.M to prefs.getCastConfig(SpeakerRole.M),
            SpeakerRole.F to prefs.getCastConfig(SpeakerRole.F)
        )

        _state.value = PlayerUiState(
            albums = albums,
            selectedAlbumId = initialAlbum?.id,
            chapters = chapters,
            currentChapterId = startChId,
            currentLineIndex = startLine,
            activeBgm = startBgm,
            bgmEnabled = prefs.bgmEnabled,
            bgmVolume = prefs.bgmVolume,
            sfxEnabled = prefs.sfxEnabled,
            globalSpeed = prefs.globalSpeed,
            castConfigs = cast,
            chapterProgress = progress,
            glossaryRules = ManifestTools.DEFAULT_GLOSSARY
        )
    }

    private fun lineCacheKey(chapterId: String, lineIndex: Int): String = "${chapterId}__${lineIndex}"

    private fun updatePreloadBadge() {
        val st = _state.value
        val ch = st.currentChapter
        if (ch == null) {
            _state.update { it.copy(preloadedAhead = 0) }
            return
        }
        var count = 0
        for (offset in 1..LOOKAHEAD_LINES) {
            val idx = st.currentLineIndex + offset
            if (idx < ch.lineCount && preloadedFiles[lineCacheKey(ch.id, idx)]?.exists() == true) {
                count++
            }
        }
        _state.update { it.copy(preloadedAhead = count) }
    }

    private fun clearPreloadCache() {
        activeSynthKey = null
        activeSynthUtteranceId = null
        preloadedFiles.values.forEach { runCatching { it.delete() } }
        preloadedFiles.clear()
        runCatching {
            preloadDir.listFiles()?.forEach { it.delete() }
        }
        _state.update { it.copy(preloadedAhead = 0) }
    }

    private fun pruneOldPreloaded(chapterId: String, currentIdx: Int) {
        val iter = preloadedFiles.entries.iterator()
        while (iter.hasNext()) {
            val entry = iter.next()
            val parts = entry.key.split("__")
            val ch = parts.dropLast(1).joinToString("__")
            val idx = parts.lastOrNull()?.toIntOrNull() ?: -1
            val keep = (ch == chapterId && idx in currentIdx..(currentIdx + LOOKAHEAD_LINES + 2))
            if (!keep) {
                runCatching { entry.value.delete() }
                iter.remove()
            }
        }
    }

    private fun pumpPreloadQueue() {
        val st = _state.value
        if (!st.isTtsReady || activeSynthKey != null) return
        val ch = st.currentChapter ?: return

        for (offset in 1..LOOKAHEAD_LINES) {
            val targetIdx = st.currentLineIndex + offset
            if (targetIdx >= ch.lineCount) break
            val key = lineCacheKey(ch.id, targetIdx)
            val existing = preloadedFiles[key]
            if (existing != null && existing.exists() && existing.length() > 100L) continue

            val line = ch.lines.getOrNull(targetIdx) ?: continue
            val config = st.castConfigs[line.role] ?: CastVoiceConfig(rate = line.role.defaultRate, pitch = line.role.defaultPitch)
            val outFile = File(preloadDir, "pre_${key.hashCode()}_${targetIdx}.wav")
            val uttId = "pre_${key}_${System.nanoTime()}"
            activeSynthKey = key
            activeSynthUtteranceId = uttId

            val started = ttsEngine.synthesizeToFile(
                text = line.text,
                config = config,
                globalSpeed = st.globalSpeed,
                outputFile = outFile,
                utteranceId = uttId
            )
            if (!started) {
                activeSynthKey = null
                activeSynthUtteranceId = null
                runCatching { outFile.delete() }
            }
            return
        }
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
        if (_state.value.isPlaying) {
            pumpPreloadQueue()
        }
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
                setDataSource(file.absolutePath)
                setOnCompletionListener {
                    if (_state.value.isPlaying) {
                        advanceLine(autoNextChapter = true)
                    }
                }
                setOnErrorListener { _, _, _ ->
                    if (_state.value.isPlaying) {
                        advanceLine(autoNextChapter = true)
                    }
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
        PlaybackNotificationService.update(getApplication(), title, subtitle, st.isPlaying)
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
    }

    private fun handleUtteranceDone(utteranceId: String) {
        if (utteranceId.startsWith("demo_") || utteranceId != activeUtteranceId || !_state.value.isPlaying) return
        advanceLine(autoNextChapter = true)
    }

    fun selectAlbum(albumId: String) {
        val album = _state.value.albums.firstOrNull { it.id == albumId } ?: return
        pause()
        clearPreloadCache()
        val chapters = repo.loadChapters(album.id)
        bgmSfx.loadAlbumAudio(album.bgmDirPath, album.sfxDirPath)
        val progress = chapters.associate { it.id to prefs.getChapterLine(it.id).coerceIn(0, (it.lineCount - 1).coerceAtLeast(0)) }
        val firstCh = chapters.firstOrNull()
        _state.update {
            it.copy(
                selectedAlbumId = album.id,
                chapters = chapters,
                currentChapterId = firstCh?.id,
                currentLineIndex = firstCh?.let { c -> progress[c.id] } ?: 0,
                activeBgm = firstCh?.dominantBgm ?: "calm",
                chapterProgress = progress
            )
        }
    }

    fun deleteAlbum(albumId: String) {
        pause()
        clearPreloadCache()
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
            val chapters = activeAlbum?.let { repo.loadChapters(it.id) }.orEmpty()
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
                    currentChapterId = chapters.firstOrNull()?.id,
                    currentLineIndex = chapters.firstOrNull()?.let { c -> progress[c.id] } ?: 0,
                    activeBgm = chapters.firstOrNull()?.dominantBgm ?: "calm",
                    chapterProgress = progress,
                    lastImportSummary = summary,
                    errorMessage = if (summary == null) "Could not read pack. Use a .zip or ch_XXX.json files." else null
                )
            }
        }
    }

    fun updateAlbumCover(uri: Uri) {
        val albumId = _state.value.selectedAlbumId ?: return
        viewModelScope.launch(Dispatchers.IO) {
            repo.setAlbumCover(albumId, uri)
            val albums = repo.loadAlbums()
            _state.update { it.copy(albums = albums) }
        }
    }

    fun dismissImportSummary() {
        _state.update { it.copy(lastImportSummary = null, errorMessage = null) }
    }

    fun selectChapter(chapterId: String, startPlaying: Boolean = true) {
        val target = _state.value.chapters.firstOrNull { it.id == chapterId } ?: return
        clearPreloadCache()
        val savedLine = (_state.value.chapterProgress[chapterId] ?: 0).coerceIn(0, (target.lineCount - 1).coerceAtLeast(0))
        prefs.lastChapterId = chapterId
        _state.update {
            it.copy(
                currentChapterId = chapterId,
                currentLineIndex = savedLine,
                activeBgm = target.lines.getOrNull(savedLine)?.bgm ?: target.dominantBgm,
                isPlaying = startPlaying
            )
        }
        if (startPlaying) speakCurrentLine() else pause()
    }

    fun togglePlayPause() {
        if (_state.value.isPlaying) pause() else play()
    }

    fun play() {
        if (_state.value.currentChapter == null) return
        _state.update { it.copy(isPlaying = true) }
        speakCurrentLine()
    }

    fun pause() {
        activeUtteranceId = null
        activeSynthKey = null
        activeSynthUtteranceId = null
        releaseVoicePlayer()
        ttsEngine.stop()
        bgmSfx.pauseBgm()
        _state.update { it.copy(isPlaying = false) }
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
                clearPreloadCache()
                prefs.lastChapterId = nextCh.id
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

        pruneOldPreloaded(chapter.id, line.index)
        syncNotification()

        // 1. Gapless path: if this line is already pre-rendered to WAV, play instantly & preload ahead!
        val cachedKey = lineCacheKey(chapter.id, line.index)
        val cachedFile = preloadedFiles[cachedKey]
        if (cachedFile != null && cachedFile.exists() && cachedFile.length() > 100L) {
            activeUtteranceId = null
            ttsEngine.stop()
            activeSynthKey = null
            activeSynthUtteranceId = null
            if (playWavFile(cachedFile)) {
                updatePreloadBadge()
                pumpPreloadQueue()
                return
            }
        }

        // 2. Fallback path: speak live immediately without waiting, then preload next lines right after
        releaseVoicePlayer()
        val uttId = "utt_${chapter.id}_${line.index}_${System.nanoTime()}"
        activeUtteranceId = uttId
        activeSynthKey = null
        activeSynthUtteranceId = null
        ttsEngine.speak(
            text = line.text,
            role = line.role,
            config = config,
            globalSpeed = state.globalSpeed,
            queueFlush = true,
            utteranceId = uttId
        )
        updatePreloadBadge()
    }

    fun updateSearch(query: String) = _state.update { it.copy(searchQuery = query) }

    fun updateCastConfig(role: SpeakerRole, config: CastVoiceConfig) {
        prefs.setCastConfig(role, config)
        clearPreloadCache()
        _state.update { it.copy(castConfigs = it.castConfigs + (role to config)) }
    }

    fun testThreeVoices() {
        releaseVoicePlayer()
        val cast = _state.value.castConfigs
        val speed = _state.value.globalSpeed
        ttsEngine.stop()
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


    fun applyVoicePreset(preset: VoicePreset) {
        val updated = mapOf(
            SpeakerRole.N to (_state.value.castConfigs[SpeakerRole.N] ?: CastVoiceConfig()).copy(rate = preset.nRate, pitch = preset.nPitch),
            SpeakerRole.M to (_state.value.castConfigs[SpeakerRole.M] ?: CastVoiceConfig()).copy(rate = preset.mRate, pitch = preset.mPitch),
            SpeakerRole.F to (_state.value.castConfigs[SpeakerRole.F] ?: CastVoiceConfig()).copy(rate = preset.fRate, pitch = preset.fPitch)
        )
        updated.forEach { (role, cfg) -> prefs.setCastConfig(role, cfg) }
        clearPreloadCache()
        _state.update { it.copy(castConfigs = updated, infoMessage = "Applied ${preset.name} voice preset") }
    }

    fun importBgmToGroup(groupName: String, uris: List<Uri>) {
        val albumId = _state.value.selectedAlbumId ?: return
        if (uris.isEmpty()) return
        viewModelScope.launch(Dispatchers.IO) {
            val added = repo.importBgmToGroup(albumId, groupName, uris)
            val albums = repo.loadAlbums()
            val cur = albums.firstOrNull { it.id == albumId }
            if (cur != null) {
                bgmSfx.loadAlbumAudio(cur.bgmDirPath, cur.sfxDirPath)
            }
            _state.update {
                it.copy(
                    albums = albums,
                    infoMessage = "Added $added track(s) to BGM group '$groupName'"
                )
            }
        }
    }

    fun cycleSleepTimer() {
        val options = listOf(0, 15, 30, 60)
        val cur = _state.value.sleepTimerRemainingMin
        val next = when {
            cur <= 0 -> 15
            cur <= 15 -> 30
            cur <= 30 -> 60
            else -> 0
        }
        sleepTimerJob?.cancel()
        _state.update { it.copy(sleepTimerRemainingMin = next) }
        if (next > 0) {
            sleepTimerJob = viewModelScope.launch {
                var rem = next
                while (rem > 0) {
                    delay(60_000L)
                    rem--
                    _state.update { it.copy(sleepTimerRemainingMin = rem) }
                    if (rem == 0) pause()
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
            val reloaded = repo.loadChapters(albumId)
            _state.update {
                it.copy(
                    chapters = reloaded,
                    auditReport = rep,
                    infoMessage = rep.lastFixSummary
                )
            }
        }
    }

    fun addGlossaryRule(find: String, replace: String) {
        if (find.isBlank()) return
        _state.update { it.copy(glossaryRules = it.glossaryRules + GlossaryRule(find, replace)) }
    }

    fun removeGlossaryRule(rule: GlossaryRule) {
        _state.update { it.copy(glossaryRules = it.glossaryRules.filterNot { r -> r == rule }) }
    }

    fun clearPreloadBufferManually() {
        clearPreloadCache()
        _state.update { it.copy(infoMessage = "Preload buffer cleared") }
    }

    fun clearInfoMessage() {
        _state.update { it.copy(infoMessage = null) }
    }

    override fun onCleared() {
        super.onCleared()
        runCatching { getApplication<Application>().unregisterReceiver(mediaReceiver) }
        PlaybackNotificationService.stop(getApplication())
        releaseVoicePlayer()
        sleepTimerJob?.cancel()
        clearPreloadCache()
        ttsEngine.release()
        bgmSfx.release()
    }
}
