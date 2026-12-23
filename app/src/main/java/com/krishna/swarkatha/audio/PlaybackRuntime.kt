package com.krishna.swarkatha.audio

import android.content.Context
import android.os.PowerManager
import com.krishna.swarkatha.data.TtsVoiceInfo
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import java.io.File

/**
 * Process-scoped playback runtime that outlives MainActivity / ViewModel recreation.
 * Keeps the single TextToSpeech engine, BgmSfxEngine, WakeLock, and auto-advance
 * coroutine scope alive when the user switches apps, presses Home, or Android
 * destroys the backgrounded Activity.
 */
object PlaybackRuntime {

    val scope: CoroutineScope = CoroutineScope(SupervisorJob() + Dispatchers.Main.immediate)

    @Volatile var ttsEngine: MultiVoiceTtsEngine? = null
        private set

    @Volatile var bgmSfx: BgmSfxEngine? = null
        private set

    private var wakeLock: PowerManager.WakeLock? = null

    @Volatile var isPlaying: Boolean = false

    @Volatile var lastVoices: List<TtsVoiceInfo> = emptyList()
    @Volatile var lastStatusMsg: String = "Initializing Hindi TTS..."
    @Volatile var isTtsReady: Boolean = false

    @Volatile var onReadyListener: ((List<TtsVoiceInfo>, String) -> Unit)? = null
    @Volatile var onUtteranceDoneListener: ((String) -> Unit)? = null
    @Volatile var onSynthDoneListener: ((String, File?) -> Unit)? = null
    @Volatile var onErrorListener: ((String) -> Unit)? = null

    fun ensureBgmSfx(): BgmSfxEngine {
        return bgmSfx ?: synchronized(this) {
            bgmSfx ?: BgmSfxEngine().also { bgmSfx = it }
        }
    }

    fun ensureTtsEngine(appContext: Context): MultiVoiceTtsEngine {
        val existing = ttsEngine
        if (existing != null) {
            if (isTtsReady) {
                onReadyListener?.invoke(lastVoices, lastStatusMsg)
            }
            return existing
        }
        return synchronized(this) {
            ttsEngine ?: MultiVoiceTtsEngine(
                context = appContext.applicationContext,
                onReady = { voices, msg ->
                    lastVoices = voices
                    lastStatusMsg = msg
                    isTtsReady = true
                    onReadyListener?.invoke(voices, msg)
                },
                onUtteranceDone = { uttId ->
                    onUtteranceDoneListener?.invoke(uttId)
                },
                onSynthDone = { uttId, file ->
                    onSynthDoneListener?.invoke(uttId, file)
                },
                onError = { err ->
                    onErrorListener?.invoke(err)
                }
            ).also { ttsEngine = it }
        }
    }

    fun reinitTtsEngine(appContext: Context): MultiVoiceTtsEngine {
        synchronized(this) {
            runCatching { ttsEngine?.release() }
            ttsEngine = null
            isTtsReady = false
        }
        return ensureTtsEngine(appContext)
    }

    fun acquireWakeLock(appContext: Context, enabled: Boolean) {
        if (!enabled) return
        val wl = wakeLock ?: synchronized(this) {
            wakeLock ?: (appContext.applicationContext.getSystemService(Context.POWER_SERVICE) as PowerManager)
                .newWakeLock(PowerManager.PARTIAL_WAKE_LOCK, "SwarKatha::RuntimePlaybackLock")
                .apply { setReferenceCounted(false) }
                .also { wakeLock = it }
        }
        runCatching {
            if (!wl.isHeld) wl.acquire(2 * 60 * 60 * 1000L)
        }
    }

    fun releaseWakeLock() {
        runCatching {
            if (wakeLock?.isHeld == true) wakeLock?.release()
        }
    }

    fun detachListeners() {
        onReadyListener = null
        onUtteranceDoneListener = null
        onSynthDoneListener = null
        onErrorListener = null
    }

    fun releaseIfIdle() {
        if (isPlaying) return
        releaseWakeLock()
    }
}
