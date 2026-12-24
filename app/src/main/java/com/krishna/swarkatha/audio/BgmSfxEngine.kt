package com.krishna.swarkatha.audio

import android.media.AudioAttributes
import android.media.MediaPlayer
import android.media.SoundPool
import java.io.File
import kotlin.random.Random

class BgmSfxEngine {

    private var bgmPlayer: MediaPlayer? = null
    private var currentMood: String? = null
    private var currentTrackPath: String? = null
    private var currentVolume: Float = 0.22f
    private var bgmEnabled: Boolean = true
    private var sfxEnabled: Boolean = true

    private var activeBgmGroups: Map<String, List<File>> = emptyMap()
    private val soundPool: SoundPool
    private val sfxMap = mutableMapOf<String, Int>()
    private var loadedSfxDir: String? = null

    init {
        val attrs = AudioAttributes.Builder()
            .setUsage(AudioAttributes.USAGE_MEDIA)
            .setContentType(AudioAttributes.CONTENT_TYPE_MUSIC)
            .build()
        soundPool = SoundPool.Builder()
            .setMaxStreams(4)
            .setAudioAttributes(attrs)
            .build()
    }

    fun loadAlbumAudio(bgmDirPath: String?, sfxDirPath: String?) {
        val groups = mutableMapOf<String, MutableList<File>>()
        val exts = setOf("mp3", "wav", "m4a", "ogg")
        if (bgmDirPath != null) {
            File(bgmDirPath).listFiles()?.forEach { entry ->
                if (entry.isFile && entry.extension.lowercase() in exts) {
                    val key = entry.nameWithoutExtension.lowercase()
                    groups.getOrPut(key) { mutableListOf() }.add(entry)
                } else if (entry.isDirectory) {
                    val key = entry.name.lowercase()
                    entry.listFiles()
                        ?.filter { it.isFile && it.extension.lowercase() in exts }
                        ?.sortedBy { it.name }
                        ?.forEach { groups.getOrPut(key) { mutableListOf() }.add(it) }
                }
            }
        }
        activeBgmGroups = groups
        releaseBgmPlayer()
        currentMood = null
        currentTrackPath = null

        if (loadedSfxDir != sfxDirPath) {
            sfxMap.values.forEach { runCatching { soundPool.unload(it) } }
            sfxMap.clear()
            loadedSfxDir = sfxDirPath
            if (sfxDirPath != null) {
                File(sfxDirPath).listFiles()
                    ?.filter { it.isFile && it.extension.lowercase() in setOf("wav", "mp3", "ogg") }
                    ?.forEach { file ->
                        runCatching {
                            sfxMap[file.nameWithoutExtension.lowercase()] = soundPool.load(file.absolutePath, 1)
                        }
                    }
            }
        }
    }

    fun configure(bgmEnabled: Boolean, bgmVolume: Float, sfxEnabled: Boolean) {
        this.bgmEnabled = bgmEnabled
        this.currentVolume = bgmVolume.coerceIn(0f, 1f)
        this.sfxEnabled = sfxEnabled
        bgmPlayer?.setVolume(currentVolume, currentVolume)
        if (!bgmEnabled) pauseBgm()
    }

    fun clearAudio() {
        releaseBgmPlayer()
        currentMood = null
        currentTrackPath = null
        activeBgmGroups = emptyMap()
        sfxMap.values.forEach { runCatching { soundPool.unload(it) } }
        sfxMap.clear()
        loadedSfxDir = null
    }

    fun playBgm(mood: String, forceRotate: Boolean = false) {
        val key = mood.lowercase().trim()
        if (!bgmEnabled) {
            currentMood = key
            pauseBgm()
            return
        }
        val groupFiles = activeBgmGroups[key] ?: activeBgmGroups.values.firstOrNull() ?: return
        if (groupFiles.isEmpty()) return

        if (!forceRotate && currentMood == key && bgmPlayer != null) {
            runCatching {
                if (bgmPlayer?.isPlaying == false) bgmPlayer?.start()
            }
            return
        }

        val candidates = if (groupFiles.size > 1) groupFiles.filter { it.absolutePath != currentTrackPath } else groupFiles
        val targetFile = candidates[Random.nextInt(candidates.size)]

        releaseBgmPlayer()
        runCatching {
            val mp = MediaPlayer().apply {
                setAudioAttributes(
                    AudioAttributes.Builder()
                        .setUsage(AudioAttributes.USAGE_MEDIA)
                        .setContentType(AudioAttributes.CONTENT_TYPE_MUSIC)
                        .build()
                )
                setDataSource(targetFile.absolutePath)
                isLooping = groupFiles.size == 1
                setVolume(currentVolume, currentVolume)
                setOnCompletionListener {
                    if (bgmEnabled && groupFiles.size > 1) {
                        playBgm(key, forceRotate = true)
                    }
                }
                prepare()
                start()
            }
            bgmPlayer = mp
            currentMood = key
            currentTrackPath = targetFile.absolutePath
        }
    }

    fun pauseBgm() {
        runCatching {
            if (bgmPlayer?.isPlaying == true) bgmPlayer?.pause()
        }
    }

    fun playSfx(keys: List<String>) {
        if (!sfxEnabled || keys.isEmpty()) return
        for (raw in keys) {
            val id = sfxMap[raw.trim().lowercase()] ?: continue
            soundPool.play(id, 0.72f, 0.72f, 1, 0, 1.0f)
        }
    }

    fun previewSfx(key: String): Boolean {
        val id = sfxMap[key.trim().lowercase()] ?: return false
        soundPool.play(id, 0.85f, 0.85f, 1, 0, 1.0f)
        return true
    }

    fun hasBgmGroup(mood: String): Boolean {
        val key = mood.lowercase().trim()
        return activeBgmGroups[key]?.isNotEmpty() == true
    }

    private fun releaseBgmPlayer() {
        runCatching {
            bgmPlayer?.stop()
            bgmPlayer?.release()
        }
        bgmPlayer = null
    }

    fun release() {
        releaseBgmPlayer()
        runCatching { soundPool.release() }
    }
}
