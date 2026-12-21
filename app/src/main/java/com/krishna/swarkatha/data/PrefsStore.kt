package com.krishna.swarkatha.data

import android.content.Context
import org.json.JSONArray
import org.json.JSONObject

class PrefsStore(context: Context) {
    private val prefs = context.getSharedPreferences("swarkatha_prefs", Context.MODE_PRIVATE)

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

    var preloadEnabled: Boolean
        get() = prefs.getBoolean("preload_enabled", true)
        set(value) = prefs.edit().putBoolean("preload_enabled", value).apply()

    var wakeLockEnabled: Boolean
        get() = prefs.getBoolean("wakelock_enabled", true)
        set(value) = prefs.edit().putBoolean("wakelock_enabled", value).apply()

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

    fun loadGlossary(): List<GlossaryRule> {
        val raw = prefs.getString("glossary_json", null) ?: return ManifestTools.DEFAULT_GLOSSARY
        return runCatching {
            val arr = JSONArray(raw)
            val list = mutableListOf<GlossaryRule>()
            for (i in 0 until arr.length()) {
                val obj = arr.optJSONObject(i) ?: continue
                val f = obj.optString("find", "").trim()
                val r = obj.optString("replace", "").trim()
                if (f.isNotEmpty()) list.add(GlossaryRule(f, r))
            }
            if (list.isEmpty()) ManifestTools.DEFAULT_GLOSSARY else list
        }.getOrDefault(ManifestTools.DEFAULT_GLOSSARY)
    }

    fun saveGlossary(rules: List<GlossaryRule>) {
        val arr = JSONArray()
        rules.forEach {
            arr.put(JSONObject().put("find", it.find).put("replace", it.replace))
        }
        prefs.edit().putString("glossary_json", arr.toString()).apply()
    }

    fun exportAllAsJson(): String {
        val obj = JSONObject()
        prefs.all.forEach { (k, v) ->
            when (v) {
                is Boolean, is Int, is Long, is Float, is Double, is String -> obj.put(k, v)
            }
        }
        return obj.toString(2)
    }

    fun importAllFromJson(raw: String) {
        val obj = JSONObject(raw)
        val editor = prefs.edit()
        val keys = obj.keys()
        while (keys.hasNext()) {
            val k = keys.next()
            when (val v = obj.opt(k)) {
                is Boolean -> editor.putBoolean(k, v)
                is Int -> editor.putInt(k, v)
                is Long -> editor.putInt(k, v.toInt())
                is Double -> editor.putFloat(k, v.toFloat())
                is String -> editor.putString(k, v)
            }
        }
        editor.apply()
    }
}
