package com.divyaamar.player.data

import android.content.Context

class PrefsStore(context: Context) {
    private val prefs = context.getSharedPreferences("divya_amar_player_prefs", Context.MODE_PRIVATE)

    var lastChapterId: String?
        get() = prefs.getString("last_chapter_id", null)
        set(value) = prefs.edit().putString("last_chapter_id", value).apply()

    var bgmEnabled: Boolean
        get() = prefs.getBoolean("bgm_enabled", true)
        set(value) = prefs.edit().putBoolean("bgm_enabled", value).apply()

    var bgmVolume: Float
        get() = prefs.getFloat("bgm_volume", 0.22f)
        set(value) = prefs.edit().putFloat("bgm_volume", value).apply()

    var sfxEnabled: Boolean
        get() = prefs.getBoolean("sfx_enabled", true)
        set(value) = prefs.edit().putBoolean("sfx_enabled", value).apply()

    var globalSpeed: Float
        get() = prefs.getFloat("global_speed", 1.0f)
        set(value) = prefs.edit().putFloat("global_speed", value).apply()

    fun getChapterLine(chapterId: String): Int = prefs.getInt("progress_$chapterId", 0)

    fun setChapterLine(chapterId: String, lineIndex: Int) {
        prefs.edit().putInt("progress_$chapterId", lineIndex).apply()
    }

    fun getCastConfig(role: SpeakerRole): CastVoiceConfig {
        val voice = prefs.getString("voice_${role.code}", "") ?: ""
        val rate = prefs.getFloat("rate_${role.code}", role.defaultRate)
        val pitch = prefs.getFloat("pitch_${role.code}", role.defaultPitch)
        return CastVoiceConfig(voiceName = voice, rate = rate, pitch = pitch)
    }

    fun setCastConfig(role: SpeakerRole, config: CastVoiceConfig) {
        prefs.edit()
            .putString("voice_${role.code}", config.voiceName)
            .putFloat("rate_${role.code}", config.rate)
            .putFloat("pitch_${role.code}", config.pitch)
            .apply()
    }
}
