package com.krishna.swarkatha.data

import android.content.Context
import org.json.JSONArray
import org.json.JSONObject

class PrefsStore(context: Context) {
    private val prefs = context.getSharedPreferences("swarkatha_prefs", Context.MODE_PRIVATE)

    var lastAlbumId: String?
        get() = prefs.getString("last_album_id", null)
        set(value) { prefs.edit().putString("last_album_id", value).commit() }

    var lastChapterId: String?
        get() = prefs.getString("last_chapter_id", null)
        set(value) { prefs.edit().putString("last_chapter_id", value).commit() }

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

    var applyGlossaryLive: Boolean
        get() = prefs.getBoolean("apply_glossary_live", true)
        set(value) = prefs.edit().putBoolean("apply_glossary_live", value).apply()

    var linePauseMs: Int
        get() = prefs.getInt("line_pause_ms", 180).coerceIn(0, 1200)
        set(value) = prefs.edit().putInt("line_pause_ms", value.coerceIn(0, 1200)).apply()

    var autoNextChapter: Boolean
        get() = prefs.getBoolean("auto_next_chapter", true)
        set(value) = prefs.edit().putBoolean("auto_next_chapter", value).apply()

    var scriptFontSizeSp: Float
        get() = prefs.getFloat("script_font_size_sp", 18f).coerceIn(13f, 26f)
        set(value) = prefs.edit().putFloat("script_font_size_sp", value.coerceIn(13f, 26f)).apply()

    var chapterSortOrder: ChapterSortOrder
        get() {
            val raw = prefs.getString("chapter_sort_order", ChapterSortOrder.NUMBER_ASC.name)
            return ChapterSortOrder.entries.firstOrNull { it.name == raw } ?: ChapterSortOrder.NUMBER_ASC
        }
        set(value) = prefs.edit().putString("chapter_sort_order", value.name).apply()

    var repeatLineEnabled: Boolean
        get() = prefs.getBoolean("repeat_line_enabled", false)
        set(value) = prefs.edit().putBoolean("repeat_line_enabled", value).apply()

    var audioFocusEnabled: Boolean
        get() = prefs.getBoolean("audio_focus_enabled", true)
        set(value) = prefs.edit().putBoolean("audio_focus_enabled", value).apply()

    var headsetPauseEnabled: Boolean
        get() = prefs.getBoolean("headset_pause_enabled", true)
        set(value) = prefs.edit().putBoolean("headset_pause_enabled", value).apply()

    var spoilerSafeGlossary: Boolean
        get() = prefs.getBoolean("spoiler_safe_glossary", false)
        set(value) = prefs.edit().putBoolean("spoiler_safe_glossary", value).apply()

    var hideEmptyGlossaryCategories: Boolean
        get() = prefs.getBoolean("hide_empty_glossary_cats", true)
        set(value) = prefs.edit().putBoolean("hide_empty_glossary_cats", value).apply()

    var scriptTapLookupEnabled: Boolean
        get() = prefs.getBoolean("script_tap_lookup_enabled", true)
        set(value) = prefs.edit().putBoolean("script_tap_lookup_enabled", value).apply()

    fun isGlossaryHiddenForAlbum(albumId: String): Boolean =
        prefs.getBoolean("hide_glossary_album_$albumId", false)

    fun setGlossaryHiddenForAlbum(albumId: String, hidden: Boolean) =
        prefs.edit().putBoolean("hide_glossary_album_$albumId", hidden).apply()

    fun getPinnedGlossaryIds(albumId: String): Set<String> =
        prefs.getStringSet("pinned_glossary_$albumId", emptySet())?.toSet() ?: emptySet()

    fun setPinnedGlossaryIds(albumId: String, ids: Set<String>) =
        prefs.edit().putStringSet("pinned_glossary_$albumId", ids.toSet()).apply()

    fun getPinnedCharacterIds(albumId: String): Set<String> =
        prefs.getStringSet("pinned_chars_$albumId", emptySet())?.toSet() ?: emptySet()

    fun setPinnedCharacterIds(albumId: String, ids: Set<String>) =
        prefs.edit().putStringSet("pinned_chars_$albumId", ids.toSet()).apply()

    fun isCustomVoiceProfileEnabled(albumId: String): Boolean =
        prefs.getBoolean("custom_voice_album_$albumId", false)

    fun setCustomVoiceProfileEnabled(albumId: String, enabled: Boolean) =
        prefs.edit().putBoolean("custom_voice_album_$albumId", enabled).apply()

    fun getAlbumCastConfig(albumId: String, role: SpeakerRole): CastVoiceConfig {
        val fallback = getCastConfig(role)
        val voice = prefs.getString("voice_${albumId}_${role.code}", null) ?: fallback.voiceName
        val rate = if (prefs.contains("rate_${albumId}_${role.code}")) prefs.getFloat("rate_${albumId}_${role.code}", fallback.rate) else fallback.rate
        val pitch = if (prefs.contains("pitch_${albumId}_${role.code}")) prefs.getFloat("pitch_${albumId}_${role.code}", fallback.pitch) else fallback.pitch
        return CastVoiceConfig(voiceName = voice, rate = rate, pitch = pitch)
    }

    fun setAlbumCastConfig(albumId: String, role: SpeakerRole, config: CastVoiceConfig) {
        prefs.edit()
            .putString("voice_${albumId}_${role.code}", config.voiceName)
            .putFloat("rate_${albumId}_${role.code}", config.rate)
            .putFloat("pitch_${albumId}_${role.code}", config.pitch)
            .apply()
    }

    fun getAlbumProgressPct(albumId: String): Float =
        prefs.getFloat("album_pct_$albumId", 0f).coerceIn(0f, 1f)

    fun setAlbumProgressPct(albumId: String, pct: Float) =
        prefs.edit().putFloat("album_pct_$albumId", pct.coerceIn(0f, 1f)).apply()

    fun loadListeningStats(todayKey: String): ListeningStats {
        val lastDate = prefs.getString("stats_last_date", "").orEmpty()
        val total = prefs.getLong("stats_total_sec", 0L)
        val today = if (lastDate == todayKey) prefs.getLong("stats_today_sec", 0L) else 0L
        val streak = prefs.getInt("stats_streak", 0)
        return ListeningStats(todaySeconds = today, totalSeconds = total, dailyStreak = streak, lastDateKey = lastDate)
    }

    fun addListeningSeconds(seconds: Long, todayKey: String, yesterdayKey: String): ListeningStats {
        val lastDate = prefs.getString("stats_last_date", "").orEmpty()
        val prevToday = if (lastDate == todayKey) prefs.getLong("stats_today_sec", 0L) else 0L
        val prevStreak = prefs.getInt("stats_streak", 0)
        val nextStreak = when (lastDate) {
            todayKey -> prevStreak.coerceAtLeast(1)
            yesterdayKey -> prevStreak + 1
            else -> 1
        }
        val nextToday = prevToday + seconds
        val nextTotal = prefs.getLong("stats_total_sec", 0L) + seconds
        prefs.edit()
            .putString("stats_last_date", todayKey)
            .putLong("stats_today_sec", nextToday)
            .putLong("stats_total_sec", nextTotal)
            .putInt("stats_streak", nextStreak)
            .apply()
        return ListeningStats(todaySeconds = nextToday, totalSeconds = nextTotal, dailyStreak = nextStreak, lastDateKey = todayKey)
    }

    fun getLastChapterForAlbum(albumId: String): String? =
        prefs.getString("last_chapter_album_$albumId", null)

    fun setLastChapterForAlbum(albumId: String, chapterId: String) {
        prefs.edit()
            .putString("last_album_id", albumId)
            .putString("last_chapter_id", chapterId)
            .putString("last_chapter_album_$albumId", chapterId)
            .commit()
    }

    fun getChapterLine(chapterId: String): Int = prefs.getInt("progress_$chapterId", 0)

    fun setChapterLine(chapterId: String, lineIndex: Int) {
        prefs.edit().putInt("progress_$chapterId", lineIndex.coerceAtLeast(0)).apply()
    }

    fun commitPlaybackState(albumId: String?, chapterId: String?, lineIndex: Int) {
        val e = prefs.edit()
        if (albumId != null) e.putString("last_album_id", albumId)
        if (chapterId != null) {
            e.putString("last_chapter_id", chapterId)
            e.putInt("progress_$chapterId", lineIndex.coerceAtLeast(0))
            if (albumId != null) {
                e.putString("last_chapter_album_$albumId", chapterId)
            }
        }
        e.commit()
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
        val raw = prefs.getString("glossary_json", null) ?: return emptyList()
        return runCatching {
            val arr = JSONArray(raw)
            val list = mutableListOf<GlossaryRule>()
            for (i in 0 until arr.length()) {
                val obj = arr.optJSONObject(i) ?: continue
                val f = obj.optString("find", "").trim()
                val r = obj.optString("replace", "").trim()
                if (f.isNotEmpty()) list.add(GlossaryRule(f, r))
            }
            list
        }.getOrDefault(emptyList())
    }

    fun saveGlossary(rules: List<GlossaryRule>) {
        val arr = JSONArray()
        rules.forEach {
            arr.put(JSONObject().put("find", it.find).put("replace", it.replace))
        }
        prefs.edit().putString("glossary_json", arr.toString()).apply()
    }

    fun loadBookmarks(): List<BookmarkItem> {
        val raw = prefs.getString("bookmarks_json", null) ?: return emptyList()
        return runCatching {
            val arr = JSONArray(raw)
            val list = mutableListOf<BookmarkItem>()
            for (i in 0 until arr.length()) {
                val o = arr.optJSONObject(i) ?: continue
                val id = o.optString("id", "")
                val chId = o.optString("chapterId", "")
                if (id.isNotBlank() && chId.isNotBlank()) {
                    list.add(
                        BookmarkItem(
                            id = id,
                            chapterId = chId,
                            chapterNumber = o.optInt("chapterNumber", 0),
                            chapterTitle = o.optString("chapterTitle", ""),
                            lineIndex = o.optInt("lineIndex", 0),
                            text = o.optString("text", ""),
                            roleCode = o.optString("roleCode", "N"),
                            albumId = o.optString("albumId", chId.substringBefore("__", "")),
                            createdAt = o.optLong("createdAt", 0L),
                            note = o.optString("note", "")
                        )
                    )
                }
            }
            list
        }.getOrDefault(emptyList())
    }

    fun saveBookmarks(items: List<BookmarkItem>) {
        val arr = JSONArray()
        items.forEach {
            arr.put(
                JSONObject()
                    .put("id", it.id)
                    .put("chapterId", it.chapterId)
                    .put("chapterNumber", it.chapterNumber)
                    .put("chapterTitle", it.chapterTitle)
                    .put("lineIndex", it.lineIndex)
                    .put("text", it.text)
                    .put("roleCode", it.roleCode)
                    .put("albumId", it.albumId)
                    .put("createdAt", it.createdAt)
                    .put("note", it.note)
            )
        }
        prefs.edit().putString("bookmarks_json", arr.toString()).apply()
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
                is Int -> {
                    if (k == "stats_total_sec" || k == "stats_today_sec") editor.putLong(k, v.toLong())
                    else editor.putInt(k, v)
                }
                is Long -> {
                    if (k == "stats_total_sec" || k == "stats_today_sec" || k == "bookmarks_created_at") editor.putLong(k, v)
                    else editor.putInt(k, v.toInt())
                }
                is Double -> editor.putFloat(k, v.toFloat())
                is String -> editor.putString(k, v)
            }
        }
        editor.apply()
    }
}
