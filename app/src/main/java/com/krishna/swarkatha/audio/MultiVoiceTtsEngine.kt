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

class MultiVoiceTtsEngine(
    context: Context,
    private val onReady: (List<TtsVoiceInfo>, String) -> Unit,
    private val onPreloadEngineReady: () -> Unit,
    private val onUtteranceDone: (utteranceId: String) -> Unit,
    private val onSynthDone: (utteranceId: String, file: File?) -> Unit,
    private val onError: (String) -> Unit
) {
    private val mainHandler = Handler(Looper.getMainLooper())
    private var liveTts: TextToSpeech? = null
    private var preloadTts: TextToSpeech? = null
    private var voiceMap: Map<String, Voice> = emptyMap()
    private var isLiveReady = false
    private var isPreloadReady = false
    private val pendingSynthFiles = mutableMapOf<String, File>()
    private var lastLiveVoice: String? = null
    private var lastLiveRate: Float = -1f
    private var lastLivePitch: Float = -1f
    private var lastPreloadVoice: String? = null
    private var lastPreloadRate: Float = -1f
    private var lastPreloadPitch: Float = -1f
    private val speechAttrs = AudioAttributes.Builder()
        .setUsage(AudioAttributes.USAGE_MEDIA)
        .setContentType(AudioAttributes.CONTENT_TYPE_SPEECH)
        .build()

    init {
        val appCtx = context.applicationContext

        liveTts = TextToSpeech(appCtx) { status ->
            mainHandler.post {
                if (status != TextToSpeech.SUCCESS) {
                    onReady(emptyList(), "TTS engine failed to initialize")
                    return@post
                }
                val engine = liveTts ?: return@post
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
                        if (utteranceId != null) {
                            mainHandler.post { onUtteranceDone(utteranceId) }
                        }
                    }

                    @Deprecated("Deprecated in Java")
                    override fun onError(utteranceId: String?) {
                        mainHandler.post { onError("Speech error on line") }
                    }

                    override fun onError(utteranceId: String?, errorCode: Int) {
                        mainHandler.post { onError("Speech error ($errorCode)") }
                    }
                })

                isLiveReady = true
                val hindiCount = uiVoices.count { it.isHindi }
                val statusMsg = when {
                    langResult == TextToSpeech.LANG_MISSING_DATA || langResult == TextToSpeech.LANG_NOT_SUPPORTED ->
                        "Hindi voice data missing — install in Android TTS settings"
                    hindiCount > 0 -> "$hindiCount Hindi voices ready"
                    else -> "Ready (fallback voice)"
                }
                onReady(uiVoices, statusMsg)
            }
        }

        // Dedicated background TTS instance purely for WAV preloading (never blocks live speech!)
        preloadTts = TextToSpeech(appCtx) { status ->
            mainHandler.post {
                if (status != TextToSpeech.SUCCESS) return@post
                val engine = preloadTts ?: return@post
                engine.setAudioAttributes(speechAttrs)
                engine.setLanguage(Locale("hi", "IN"))
                engine.setOnUtteranceProgressListener(object : UtteranceProgressListener() {
                    override fun onStart(utteranceId: String?) {}
                    override fun onDone(utteranceId: String?) {
                        if (utteranceId == null) return
                        mainHandler.post {
                            val f = pendingSynthFiles.remove(utteranceId)
                            onSynthDone(utteranceId, f)
                        }
                    }

                    @Deprecated("Deprecated in Java")
                    override fun onError(utteranceId: String?) {
                        mainHandler.post {
                            if (utteranceId != null) pendingSynthFiles.remove(utteranceId)
                            onSynthDone(utteranceId ?: "", null)
                        }
                    }

                    override fun onError(utteranceId: String?, errorCode: Int) {
                        mainHandler.post {
                            if (utteranceId != null) pendingSynthFiles.remove(utteranceId)
                            onSynthDone(utteranceId ?: "", null)
                        }
                    }
                })
                isPreloadReady = true
                onPreloadEngineReady()
            }
        }
    }

    private fun applyVoiceConfig(engine: TextToSpeech, config: CastVoiceConfig, globalSpeed: Float) {
        val isLive = engine === liveTts
        val targetVoiceKey = config.voiceName.ifBlank { "__default__" }
        val finalRate = (config.rate * globalSpeed).coerceIn(0.5f, 2.2f)
        val finalPitch = config.pitch.coerceIn(0.5f, 1.8f)

        val prevVoice = if (isLive) lastLiveVoice else lastPreloadVoice
        val prevRate = if (isLive) lastLiveRate else lastPreloadRate
        val prevPitch = if (isLive) lastLivePitch else lastPreloadPitch

        if (prevVoice != targetVoiceKey) {
            val selectedVoice = voiceMap[config.voiceName]
            if (selectedVoice != null) engine.voice = selectedVoice else engine.language = Locale("hi", "IN")
            if (isLive) lastLiveVoice = targetVoiceKey else lastPreloadVoice = targetVoiceKey
        }
        if (prevRate != finalRate) {
            engine.setSpeechRate(finalRate)
            if (isLive) lastLiveRate = finalRate else lastPreloadRate = finalRate
        }
        if (prevPitch != finalPitch) {
            engine.setPitch(finalPitch)
            if (isLive) lastLivePitch = finalPitch else lastPreloadPitch = finalPitch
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
        val engine = liveTts ?: return utteranceId
        if (!isLiveReady) return utteranceId
        applyVoiceConfig(engine, config, globalSpeed)
        val mode = if (queueFlush) TextToSpeech.QUEUE_FLUSH else TextToSpeech.QUEUE_ADD
        val clean = polishForSpeech(text)
        if (clean.isEmpty()) { mainHandler.post { onUtteranceDone(utteranceId) }; return utteranceId }
        engine.speak(clean, mode, null, utteranceId)
        return utteranceId
    }

    fun synthesizeToFile(
        text: String,
        config: CastVoiceConfig,
        globalSpeed: Float,
        outputFile: File,
        utteranceId: String
    ): Boolean {
        val engine = preloadTts ?: return false
        if (!isPreloadReady) return false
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
        runCatching { liveTts?.stop() }
    }

    fun stopPreload() {
        pendingSynthFiles.clear()
        runCatching { preloadTts?.stop() }
    }

    fun stop() {
        stopLive()
        stopPreload()
    }

    fun release() {
        pendingSynthFiles.clear()
        runCatching {
            liveTts?.stop()
            liveTts?.shutdown()
        }
        runCatching {
            preloadTts?.stop()
            preloadTts?.shutdown()
        }
        liveTts = null
        preloadTts = null
        isLiveReady = false
        isPreloadReady = false
    }
}
