package com.krishna.swarkatha.audio

import android.media.AudioAttributes
import android.media.MediaPlayer
import android.media.SoundPool
import java.io.File

class BgmSfxEngine {

    private var bgmPlayer: MediaPlayer? = null
    private var currentMood: String? = null
    private var currentVolume: Float = 0.22f
    private var bgmEnabled: Boolean = true
    private var sfxEnabled: Boolean = true

    private var activeBgmFiles: Map<String, File> = emptyMap()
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
        // Index BGM files dynamically by lowercase filename stem
        val bgmFiles = mutableMapOf<String, File>()
        if (bgmDirPath != null) {
            File(bgmDirPath).listFiles()
                ?.filter { it.isFile && it.extension.lowercase() in listOf("mp3", "wav", "m4a", "ogg") }
                ?.forEach { bgmFiles[it.nameWithoutExtension.lowercase()] = it }
        }
        activeBgmFiles = bgmFiles
        releaseBgmPlayer()
        currentMood = null

        // Reload SFX cues only if directory changed
        if (loadedSfxDir != sfxDirPath) {
            sfxMap.values.forEach { runCatching { soundPool.unload(it) } }
            sfxMap.clear()
            loadedSfxDir = sfxDirPath
            if (sfxDirPath != null) {
                File(sfxDirPath).listFiles()
                    ?.filter { it.isFile && it.extension.lowercase() in listOf("wav", "mp3", "ogg") }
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

    fun playBgm(mood: String) {
        val key = mood.lowercase().trim()
        if (!bgmEnabled) {
            currentMood = key
            pauseBgm()
            return
        }
        val targetFile = activeBgmFiles[key] ?: activeBgmFiles.values.firstOrNull() ?: return
        if (currentMood == key && bgmPlayer != null) {
            runCatching {
                if (bgmPlayer?.isPlaying == false) bgmPlayer?.start()
            }
            return
        }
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
                isLooping = true
                setVolume(currentVolume, currentVolume)
                prepare()
                start()
            }
            bgmPlayer = mp
            currentMood = key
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
