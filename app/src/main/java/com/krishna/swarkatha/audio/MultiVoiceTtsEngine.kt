package com.krishna.swarkatha.audio

import android.content.Context
import android.media.AudioAttributes
import android.os.Handler
import android.os.Looper
import android.speech.tts.TextToSpeech
import android.speech.tts.UtteranceProgressListener
import android.speech.tts.Voice
import com.krishna.swarkatha.data.CastVoiceConfig
import com.krishna.swarkatha.data.SpeakerRole
import com.krishna.swarkatha.data.TtsVoiceInfo
import java.io.File
import java.util.Locale
import java.util.UUID

/**
 * Single-engine Hindi TTS controller.
 * Uses strictly ONE TextToSpeech instance (saves ~150-400 MB RAM vs dual engines).
 * Live playback always takes priority; optional background preloading reuses this
 * same single engine only when idle (e.g. paused or while MediaPlayer plays a cached WAV).
 */
class MultiVoiceTtsEngine(
    context: Context,
    private val onReady: (List<TtsVoiceInfo>, String) -> Unit,
    private val onUtteranceDone: (utteranceId: String) -> Unit,
    private val onSynthDone: (utteranceId: String, file: File?) -> Unit,
    private val onError: (String) -> Unit
) {
    private val mainHandler = Handler(Looper.getMainLooper())
    private var tts: TextToSpeech? = null
    private var voiceMap: Map<String, Voice> = emptyMap()
    @Volatile private var isReady = false
    @Volatile private var isSpeakingLive = false
    private val pendingSynthFiles = mutableMapOf<String, File>()
    private var lastVoiceKey: String? = null
    private var lastRate: Float = -1f
    private var lastPitch: Float = -1f

    private val speechAttrs = AudioAttributes.Builder()
        .setUsage(AudioAttributes.USAGE_MEDIA)
        .setContentType(AudioAttributes.CONTENT_TYPE_SPEECH)
        .build()

    init {
        val appCtx = context.applicationContext
        tts = TextToSpeech(appCtx) { status ->
            mainHandler.post {
                if (status != TextToSpeech.SUCCESS) {
                    onReady(emptyList(), "TTS engine failed to initialize")
                    return@post
                }
                val engine = tts ?: return@post
                engine.setAudioAttributes(speechAttrs)
                val hindiLocale = Locale("hi", "IN")
                val langResult = engine.setLanguage(hindiLocale)
                val voices = engine.voices.orEmpty()
                val sorted = voices
                    .sortedWith(
                        compareByDescending<Voice> { it.locale.language == "hi" && it.locale.country == "IN" }
                            .thenByDescending { it.locale.language == "hi" }
                            .thenByDescending { !it.isNetworkConnectionRequired }
                            .thenByDescending { it.quality }
                            .thenBy { it.name }
                    )
                voiceMap = sorted.associateBy { it.name }
                val uiVoices = sorted
                    .filter { it.locale.language == "hi" || it.locale.language == "en" }
                    .take(40)
                    .map { v ->
                        val isHindi = v.locale.language == "hi"
                        val tag = "${v.locale.language}-${v.locale.country}".trimEnd('-')
                        val quality = if (!v.isNetworkConnectionRequired) "Offline" else "Online"
                        TtsVoiceInfo(
                            name = v.name,
                            displayLabel = "${v.name.substringAfterLast('-').uppercase()} ($tag • $quality)",
                            localeTag = tag,
                            isHindi = isHindi
                        )
                    }

                engine.setOnUtteranceProgressListener(object : UtteranceProgressListener() {
                    override fun onStart(utteranceId: String?) {}

                    override fun onDone(utteranceId: String?) {
                        if (utteranceId == null) return
                        mainHandler.post {
                            if (utteranceId.startsWith("pre_")) {
                                val f = pendingSynthFiles.remove(utteranceId)
                                onSynthDone(utteranceId, f)
                            } else {
                                isSpeakingLive = false
                                onUtteranceDone(utteranceId)
                            }
                        }
                    }

                    @Deprecated("Deprecated in Java")
                    override fun onError(utteranceId: String?) {
                        mainHandler.post {
                            if (utteranceId != null && utteranceId.startsWith("pre_")) {
                                pendingSynthFiles.remove(utteranceId)
                                onSynthDone(utteranceId, null)
                            } else {
                                isSpeakingLive = false
                                onError("Speech error on line")
                            }
                        }
                    }

                    override fun onError(utteranceId: String?, errorCode: Int) {
                        mainHandler.post {
                            if (utteranceId != null && utteranceId.startsWith("pre_")) {
                                pendingSynthFiles.remove(utteranceId)
                                onSynthDone(utteranceId, null)
                            } else {
                                isSpeakingLive = false
                                onError("Speech error ($errorCode)")
                            }
                        }
                    }
                })

                isReady = true
                val hindiCount = uiVoices.count { it.isHindi }
                val statusMsg = when {
                    langResult == TextToSpeech.LANG_MISSING_DATA || langResult == TextToSpeech.LANG_NOT_SUPPORTED ->
                        "Hindi voice data missing — install in Android TTS settings"
                    hindiCount > 0 -> "$hindiCount Hindi voices ready (1 engine)"
                    else -> "Ready (fallback voice)"
                }
                onReady(uiVoices, statusMsg)
            }
        }
    }

    fun isEngineReady(): Boolean = isReady

    fun isBusyWithLiveSpeech(): Boolean = isSpeakingLive

    private fun applyVoiceConfig(engine: TextToSpeech, config: CastVoiceConfig, globalSpeed: Float) {
        val targetVoiceKey = config.voiceName.ifBlank { "__default__" }
        val finalRate = (config.rate * globalSpeed).coerceIn(0.5f, 2.2f)
        val finalPitch = config.pitch.coerceIn(0.5f, 1.8f)

        if (lastVoiceKey != targetVoiceKey) {
            val selectedVoice = voiceMap[config.voiceName]
            if (selectedVoice != null) engine.voice = selectedVoice else engine.language = Locale("hi", "IN")
            lastVoiceKey = targetVoiceKey
        }
        if (lastRate != finalRate) {
            engine.setSpeechRate(finalRate)
            lastRate = finalRate
        }
        if (lastPitch != finalPitch) {
            engine.setPitch(finalPitch)
            lastPitch = finalPitch
        }
    }

    private fun polishForSpeech(raw: String): String {
        return raw
            .replace(Regex("""<[^>]+>"""), " ")
            .replace(Regex("""^[NMF]\s*:\s*"""), "")
            .replace("॥", "। ")
            .replace("|", "। ")
            .replace("...", ", ")
            .replace("…", ", ")
            .replace("—", ", ")
            .replace("–", ", ")
            .replace(Regex("""\*+"""), "")
            .replace(Regex("""\s+"""), " ")
            .trim()
    }

    fun speak(
        text: String,
        role: SpeakerRole,
        config: CastVoiceConfig,
        globalSpeed: Float,
        queueFlush: Boolean = true,
        utteranceId: String = "line_${UUID.randomUUID()}"
    ): String {
        val engine = tts ?: return utteranceId
        if (!isReady) return utteranceId
        if (queueFlush) pendingSynthFiles.clear()
        applyVoiceConfig(engine, config, globalSpeed)
        val mode = if (queueFlush) TextToSpeech.QUEUE_FLUSH else TextToSpeech.QUEUE_ADD
        val clean = polishForSpeech(text)
        if (clean.isEmpty()) {
            isSpeakingLive = false
            mainHandler.post { onUtteranceDone(utteranceId) }
            return utteranceId
        }
        isSpeakingLive = true
        val res = runCatching {
            engine.speak(clean, mode, null, utteranceId)
        }.getOrDefault(TextToSpeech.ERROR)
        if (res != TextToSpeech.SUCCESS) {
            isSpeakingLive = false
            mainHandler.post { onError("Speech error ($res)") }
        }
        return utteranceId
    }

    /**
     * Synthesize one upcoming line using the SAME single TTS engine.
     * Caller ensures engine is idle (not currently speaking live).
     */
    fun synthesizeToFile(
        text: String,
        config: CastVoiceConfig,
        globalSpeed: Float,
        outputFile: File,
        utteranceId: String
    ): Boolean {
        val engine = tts ?: return false
        if (!isReady || isSpeakingLive) return false
        return runCatching {
            applyVoiceConfig(engine, config, globalSpeed)
            pendingSynthFiles[utteranceId] = outputFile
            val clean = polishForSpeech(text)
            if (clean.isEmpty()) {
                pendingSynthFiles.remove(utteranceId)
                return@runCatching false
            }
            val res = engine.synthesizeToFile(clean, null, outputFile, utteranceId)
            if (res == TextToSpeech.SUCCESS) {
                true
            } else {
                pendingSynthFiles.remove(utteranceId)
                false
            }
        }.getOrDefault(false)
    }

    fun stopLive() {
        isSpeakingLive = false
        pendingSynthFiles.clear()
        runCatching { tts?.stop() }
    }

    fun stopPreload() {
        if (pendingSynthFiles.isNotEmpty() && !isSpeakingLive) {
            pendingSynthFiles.clear()
            runCatching { tts?.stop() }
        } else {
            pendingSynthFiles.clear()
        }
    }

    fun stop() {
        isSpeakingLive = false
        pendingSynthFiles.clear()
        runCatching { tts?.stop() }
    }

    fun release() {
        isSpeakingLive = false
        pendingSynthFiles.clear()
        runCatching {
            tts?.stop()
            tts?.shutdown()
        }
        tts = null
        isReady = false
    }
}
