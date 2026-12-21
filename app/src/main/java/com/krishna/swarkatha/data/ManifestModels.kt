package com.krishna.swarkatha.data

enum class SpeakerRole(
    val code: String,
    val label: String,
    val defaultRate: Float,
    val defaultPitch: Float
) {
    N("N", "Narrator", 0.98f, 0.96f),
    M("M", "Male (M)", 1.04f, 0.86f),
    F("F", "Female (F)", 1.02f, 1.16f);

    companion object {
        fun fromCode(raw: String): SpeakerRole = when (raw.trim().uppercase()) {
            "M", "PUCK" -> M
            "F", "KORE" -> F
            else -> N
        }
    }
}

data class VoicePreset(
    val id: String,
    val name: String,
    val nRate: Float, val nPitch: Float,
    val mRate: Float, val mPitch: Float,
    val fRate: Float, val fPitch: Float
) {
    companion object {
        val ALL = listOf(
            VoicePreset("natural", "Natural", 0.98f, 0.96f, 1.04f, 0.86f, 1.02f, 1.16f),
            VoicePreset("drama", "Deep Drama", 0.92f, 0.90f, 0.98f, 0.80f, 0.96f, 1.10f),
            VoicePreset("action", "Fast Action", 1.06f, 0.98f, 1.12f, 0.88f, 1.10f, 1.22f),
            VoicePreset("night", "Night Calm", 0.86f, 0.92f, 0.90f, 0.84f, 0.88f, 1.08f)
        )
    }
}

data class BookmarkItem(
    val id: String,
    val chapterId: String,
    val chapterNumber: Int,
    val chapterTitle: String,
    val lineIndex: Int,
    val text: String,
    val roleCode: String
)

data class GlossaryRule(
    val find: String,
    val replace: String
)

data class AuditReport(
    val chaptersScanned: Int = 0,
    val emptySegments: Int = 0,
    val untaggedDialogueLines: Int = 0,
    val missingBgmFields: Int = 0,
    val strayCjkChars: Int = 0,
    val glossaryHits: Int = 0,
    val sampleNotes: List<String> = emptyList(),
    val lastFixSummary: String? = null
)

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
    val description: String = "",
    val coverPath: String? = null,
    val bgmDirPath: String? = null,
    val sfxDirPath: String? = null,
    val bgmTracks: List<String> = emptyList(),
    val bgmGroups: Map<String, Int> = emptyMap(),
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
    val preloadedChaptersCount: Int = 0,
    val isPreloadingActive: Boolean = false,
    val preloadEnabled: Boolean = true,
    val wakeLockEnabled: Boolean = true,
    val isBatteryUnrestricted: Boolean = false,
    val sleepTimerRemainingMin: Int = 0,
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
    val glossaryRules: List<GlossaryRule> = emptyList(),
    val bookmarks: List<BookmarkItem> = emptyList(),
    val auditReport: AuditReport? = null,
    val lastImportSummary: ImportSummary? = null,
    val infoMessage: String? = null,
    val errorMessage: String? = null
) {
    val selectedAlbum: AlbumPack?
        get() = albums.firstOrNull { it.id == selectedAlbumId } ?: albums.firstOrNull()

    val currentChapter: Chapter?
        get() = chapters.firstOrNull { it.id == currentChapterId } ?: chapters.firstOrNull()

    val currentLine: DialogueLine?
        get() = currentChapter?.lines?.getOrNull(currentLineIndex)
}
