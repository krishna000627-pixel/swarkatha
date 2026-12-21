package com.krishna.swarkatha.audio

import android.content.Context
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
    private val onUtteranceDone: (utteranceId: String) -> Unit,
    private val onSynthDone: (utteranceId: String, file: File?) -> Unit,
    private val onError: (String) -> Unit
) {
    private val mainHandler = Handler(Looper.getMainLooper())
    private var tts: TextToSpeech? = null
    private var voiceMap: Map<String, Voice> = emptyMap()
    private var isInitialized = false
    private val pendingSynthFiles = mutableMapOf<String, File>()

    init {
        tts = TextToSpeech(context.applicationContext) { status ->
            mainHandler.post {
                if (status != TextToSpeech.SUCCESS) {
                    onReady(emptyList(), "TTS engine failed to initialize")
                    return@post
                }
                val engine = tts ?: return@post
                val hindiLocale = Locale("hi", "IN")
                val langResult = engine.setLanguage(hindiLocale)
                val voices = engine.voices.orEmpty()
                val sorted = voices
                    .sortedWith(
                        compareByDescending<Voice> { it.locale.language == "hi" && it.locale.country == "IN" }
                            .thenByDescending { it.locale.language == "hi" }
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
                                onError("Speech error ($errorCode)")
                            }
                        }
                    }
                })

                isInitialized = true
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
    }

    private fun applyVoiceConfig(engine: TextToSpeech, config: CastVoiceConfig, globalSpeed: Float) {
        val selectedVoice = voiceMap[config.voiceName]
        if (selectedVoice != null) {
            engine.voice = selectedVoice
        } else {
            engine.language = Locale("hi", "IN")
        }
        val finalRate = (config.rate * globalSpeed).coerceIn(0.5f, 2.2f)
        val finalPitch = config.pitch.coerceIn(0.5f, 1.8f)
        engine.setSpeechRate(finalRate)
        engine.setPitch(finalPitch)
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
        if (!isInitialized) return utteranceId
        applyVoiceConfig(engine, config, globalSpeed)
        val mode = if (queueFlush) TextToSpeech.QUEUE_FLUSH else TextToSpeech.QUEUE_ADD
        engine.speak(text, mode, null, utteranceId)
        return utteranceId
    }

    fun synthesizeToFile(
        text: String,
        config: CastVoiceConfig,
        globalSpeed: Float,
        outputFile: File,
        utteranceId: String
    ): Boolean {
        val engine = tts ?: return false
        if (!isInitialized) return false
        return runCatching {
            applyVoiceConfig(engine, config, globalSpeed)
            pendingSynthFiles[utteranceId] = outputFile
            val res = engine.synthesizeToFile(text, null, outputFile, utteranceId)
            if (res == TextToSpeech.SUCCESS) {
                true
            } else {
                pendingSynthFiles.remove(utteranceId)
                false
            }
        }.getOrDefault(false)
    }

    fun stop() {
        pendingSynthFiles.clear()
        runCatching { tts?.stop() }
    }

    fun release() {
        pendingSynthFiles.clear()
        runCatching {
            tts?.stop()
            tts?.shutdown()
        }
        tts = null
        isInitialized = false
    }
}
