package com.krishna.swarkatha.data

enum class SpeakerRole(
    val code: String,
    val label: String,
    val defaultRate: Float,
    val defaultPitch: Float
) {
    N("N", "Narrator", 1.0f, 0.96f),
    M("M", "Male (M)", 1.03f, 0.90f),
    F("F", "Female (F)", 1.02f, 1.12f);

    companion object {
        fun fromCode(raw: String): SpeakerRole = when (raw.trim().uppercase()) {
            "M", "PUCK" -> M
            "F", "KORE" -> F
            else -> N
        }
    }
}

data class CastVoiceConfig(
    val voiceName: String = "",
    val rate: Float = 1.0f,
    val pitch: Float = 1.0f
)

data class DialogueLine(
    val index: Int,
    val segmentIndex: Int,
    val role: SpeakerRole,
    val text: String,
    val bgm: String,
    val sfx: List<String>,
    val isSegmentStart: Boolean
)

data class Chapter(
    val id: String,
    val number: Int,
    val title: String,
    val dominantBgm: String,
    val lines: List<DialogueLine>,
    val albumId: String = ""
) {
    val lineCount: Int get() = lines.size
}

data class AlbumPack(
    val id: String,
    val title: String,
    val author: String = "",
    val coverPath: String? = null,
    val bgmDirPath: String? = null,
    val sfxDirPath: String? = null,
    val bgmTracks: List<String> = emptyList(),
    val sfxCues: List<String> = emptyList(),
    val chapterCount: Int = 0
)

data class ImportSummary(
    val album: AlbumPack,
    val chaptersAdded: Int,
    val bgmAdded: Int,
    val sfxAdded: Int,
    val hasCover: Boolean
)

data class TtsVoiceInfo(
    val name: String,
    val displayLabel: String,
    val localeTag: String,
    val isHindi: Boolean
)

data class PlayerUiState(
    val albums: List<AlbumPack> = emptyList(),
    val selectedAlbumId: String? = null,
    val chapters: List<Chapter> = emptyList(),
    val currentChapterId: String? = null,
    val currentLineIndex: Int = 0,
    val isPlaying: Boolean = false,
    val isImporting: Boolean = false,
    val isTtsReady: Boolean = false,
    val ttsStatusText: String = "Initializing Hindi TTS...",
    val preloadedAhead: Int = 0,
    val activeBgm: String = "calm",
    val bgmEnabled: Boolean = true,
    val bgmVolume: Float = 0.22f,
    val sfxEnabled: Boolean = true,
    val globalSpeed: Float = 1.0f,
    val searchQuery: String = "",
    val availableVoices: List<TtsVoiceInfo> = emptyList(),
    val castConfigs: Map<SpeakerRole, CastVoiceConfig> = mapOf(
        SpeakerRole.N to CastVoiceConfig(rate = SpeakerRole.N.defaultRate, pitch = SpeakerRole.N.defaultPitch),
        SpeakerRole.M to CastVoiceConfig(rate = SpeakerRole.M.defaultRate, pitch = SpeakerRole.M.defaultPitch),
        SpeakerRole.F to CastVoiceConfig(rate = SpeakerRole.F.defaultRate, pitch = SpeakerRole.F.defaultPitch)
    ),
    val chapterProgress: Map<String, Int> = emptyMap(),
    val lastImportSummary: ImportSummary? = null,
    val errorMessage: String? = null
) {
    val selectedAlbum: AlbumPack?
        get() = albums.firstOrNull { it.id == selectedAlbumId } ?: albums.firstOrNull()

    val currentChapter: Chapter?
        get() = chapters.firstOrNull { it.id == currentChapterId } ?: chapters.firstOrNull()

    val currentLine: DialogueLine?
        get() = currentChapter?.lines?.getOrNull(currentLineIndex)
}
