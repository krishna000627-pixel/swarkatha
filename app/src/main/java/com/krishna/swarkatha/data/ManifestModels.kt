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

data class GlossaryRule(
    val find: String,
    val replace: String
)

enum class GlossaryCategory(val label: String) {
    CHARACTER("Character"),
    PLACE("Place"),
    CULTIVATION("Cultivation"),
    TERM("Term"),
    ITEM("Item"),
    OTHER("Other");

    companion object {
        fun fromRaw(raw: String): GlossaryCategory = when (raw.trim().lowercase()) {
            "character", "char", "person", "hero", "villain", "npc", "characters" -> CHARACTER
            "place", "location", "world", "city", "sect", "academy", "places", "realm" -> PLACE
            "cultivation", "technique", "skill", "rank", "level", "realm_rank", "martial", "power" -> CULTIVATION
            "item", "weapon", "artifact", "pill", "treasure", "items" -> ITEM
            "term", "concept", "glossary", "terms", "misc" -> TERM
            else -> OTHER
        }
    }
}

data class GlossaryEntry(
    val id: String,
    val term: String,
    val alias: String = "",
    val category: GlossaryCategory = GlossaryCategory.TERM,
    val description: String = "",
    val pronunciation: String = ""
)

data class GlossaryMatch(
    val chapterId: String,
    val chapterNumber: Int,
    val chapterTitle: String,
    val lineIndex: Int,
    val text: String,
    val roleCode: String
)

enum class ChapterSortOrder(val label: String) {
    NUMBER_ASC("Ep 1 → N"),
    NUMBER_DESC("Latest First"),
    UNFINISHED_FIRST("Unfinished")
}

enum class HomeSortOrder(val label: String) {
    RECENT("Recent"),
    TITLE("A → Z"),
    CHAPTERS("Most Ep"),
    PROGRESS("Progress")
}

enum class GlossarySortOrder(val label: String) {
    AZ("A → Z"),
    CATEGORY("Category"),
    RECENT("Added Order")
}

enum class ReaderTheme(
    val label: String,
    val bgHex: Long,
    val textHex: Long,
    val mutedHex: Long,
    val surfaceHex: Long,
    val borderHex: Long
) {
    MIDNIGHT("Midnight", 0xFF000000, 0xFFDADAE2, 0xFF7B7B8C, 0xFF0F0F14, 0x22FFFFFF),
    SLATE("Slate", 0xFF181A1F, 0xFFDCE0E8, 0xFF868D9A, 0xFF21242B, 0x22FFFFFF),
    SEPIA("Sepia", 0xFFF4ECD8, 0xFF3A2C1D, 0xFF7A664E, 0xFFE9DEC4, 0x223A2C1D),
    PAPER("Paper", 0xFFFAF8F2, 0xFF1F1D1A, 0xFF726D65, 0xFFF0ECE2, 0x1F1F1D1A),
    MINT("Mint", 0xFFE8F1E8, 0xFF1F2D21, 0xFF5D7260, 0xFFDCE8DC, 0x1F1F2D21)
}

enum class AppTheme(
    val label: String,
    val isDark: Boolean,
    val previewBgHex: Long,
    val previewAccentHex: Long
) {
    MIDNIGHT_VIOLET("Midnight", true, 0xFF000000, 0xFF8B5CF6),
    OCEAN_DARK("Ocean", true, 0xFF050B14, 0xFF0EA5E9),
    CRIMSON_NIGHT("Crimson", true, 0xFF0A0608, 0xFFE11D48),
    EMERALD_DARK("Emerald", true, 0xFF050D0A, 0xFF10B981),
    WARM_SEPIA("Sepia", false, 0xFFF4ECD8, 0xFFB45309),
    PAPER_LIGHT("Paper", false, 0xFFF7F7FA, 0xFF4F46E5)
}

data class ZipMatchCandidate(
    val album: AlbumPack,
    val reason: String,
    val sharedChapters: Int = 0,
    val sharedGlossaryTerms: Int = 0
)

data class PendingZipImport(
    val stagedZipPath: String,
    val zipDisplayName: String,
    val candidate: ZipMatchCandidate
)

data class PendingChapterNamesImport(
    val stagedFilePath: String,
    val fileName: String,
    val albumId: String,
    val albumTitle: String,
    val incomingCount: Int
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
    val albumId: String = "",
    val totalChars: Int = lines.sumOf { it.text.length }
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
    val chapterCount: Int = 0,
    val glossaryCount: Int = 0
)

data class ImportSummary(
    val album: AlbumPack,
    val chaptersAdded: Int,
    val bgmAdded: Int,
    val sfxAdded: Int,
    val hasCover: Boolean,
    val glossaryAdded: Int = 0,
    val chapterNamesAdded: Int = 0
)

data class TtsVoiceInfo(
    val name: String,
    val displayLabel: String,
    val localeTag: String,
    val isHindi: Boolean
)

data class PlayerUiState(
    val albums: List<AlbumPack> = emptyList(),
    val albumProgressPct: Map<String, Float> = emptyMap(),
    val homeSortOrder: HomeSortOrder = HomeSortOrder.RECENT,
    val selectedAlbumId: String? = null,
    val chapters: List<Chapter> = emptyList(),
    val currentChapterId: String? = null,
    val currentLineIndex: Int = 0,
    val isPlaying: Boolean = false,
    val isLoadingAlbums: Boolean = true,
    val isLoadingChapters: Boolean = true,
    val isImporting: Boolean = false,
    val pendingZipImport: PendingZipImport? = null,
    val pendingChapterNamesImport: PendingChapterNamesImport? = null,
    val isTtsReady: Boolean = false,
    val ttsStatusText: String = "Initializing Hindi TTS...",
    val preloadedAhead: Int = 0,
    val preloadedChaptersCount: Int = 0,
    val preloadCacheBytes: Long = 0L,
    val isPreloadingActive: Boolean = false,
    val preloadEnabled: Boolean = false,
    val preloadCacheCapMb: Int = 30,
    val wakeLockEnabled: Boolean = true,
    val isBatteryUnrestricted: Boolean = false,
    val sleepTimerRemainingMin: Int = 0,
    val sleepTimerEndOfChapter: Boolean = false,
    val activeBgm: String = "calm",
    val activeSfxCues: List<String> = emptyList(),
    val bgmEnabled: Boolean = true,
    val bgmVolume: Float = 0.22f,
    val sfxEnabled: Boolean = true,
    val globalSpeed: Float = 1.0f,
    val applyGlossaryLive: Boolean = true,
    val linePauseMs: Int = 180,
    val autoNextChapter: Boolean = true,
    val repeatLineEnabled: Boolean = false,
    val audioFocusEnabled: Boolean = true,
    val headsetPauseEnabled: Boolean = true,
    val appTheme: AppTheme = AppTheme.MIDNIGHT_VIOLET,
    val scriptFontSizeSp: Float = 18f,
    val readerModeEnabled: Boolean = false,
    val readerTheme: ReaderTheme = ReaderTheme.SEPIA,
    val readerFontSizeSp: Float = 18.5f,
    val readerLineSpacing: Float = 1.62f,
    val readerMarginDp: Int = 22,
    val readerParagraphGapDp: Int = 12,
    val readerUseSerif: Boolean = true,
    val readerShowSpeakers: Boolean = false,
    val readerJustifyText: Boolean = true,
    val readerIndentParagraphs: Boolean = true,
    val readerUnderlineGlossary: Boolean = true,
    val readerVolumeScroll: Boolean = true,
    val readerFocusRuler: Boolean = false,
    val readerBrightness: Float = -1f,
    val readerKeepScreenOn: Boolean = true,
    val readerExtraDim: Float = 0f,
    val chapterSortOrder: ChapterSortOrder = ChapterSortOrder.NUMBER_ASC,
    val lastGlossaryTab: Int = 0,
    val lastGlossarySort: GlossarySortOrder = GlossarySortOrder.CATEGORY,
    val searchQuery: String = "",
    val availableVoices: List<TtsVoiceInfo> = emptyList(),
    val castConfigs: Map<SpeakerRole, CastVoiceConfig> = mapOf(
        SpeakerRole.N to CastVoiceConfig(rate = SpeakerRole.N.defaultRate, pitch = SpeakerRole.N.defaultPitch),
        SpeakerRole.M to CastVoiceConfig(rate = SpeakerRole.M.defaultRate, pitch = SpeakerRole.M.defaultPitch),
        SpeakerRole.F to CastVoiceConfig(rate = SpeakerRole.F.defaultRate, pitch = SpeakerRole.F.defaultPitch)
    ),
    val useCustomVoiceProfile: Boolean = false,
    val hideGlossaryForAlbum: Boolean = false,
    val spoilerSafeGlossary: Boolean = false,
    val hideEmptyGlossaryCategories: Boolean = true,
    val scriptTapLookupEnabled: Boolean = true,
    val pinnedGlossaryIds: Set<String> = emptySet(),
    val chapterProgress: Map<String, Int> = emptyMap(),
    val glossaryRules: List<GlossaryRule> = emptyList(),
    val glossaryEntries: List<GlossaryEntry> = emptyList(),
    val glossaryRuleHits: Map<String, Int> = emptyMap(),
    val auditReport: AuditReport? = null,
    val lastCrashLog: String? = null,
    val lastImportSummary: ImportSummary? = null,
    val toastMessage: String? = null,
    val infoMessage: String? = null,
    val errorMessage: String? = null
) {
    val selectedAlbum: AlbumPack?
        get() = albums.firstOrNull { it.id == selectedAlbumId } ?: albums.firstOrNull()

    val currentChapter: Chapter?
        get() = chapters.firstOrNull {
            it.id == currentChapterId && (selectedAlbumId == null || it.albumId.isEmpty() || it.albumId == selectedAlbumId)
        } ?: chapters.firstOrNull {
            selectedAlbumId == null || it.albumId.isEmpty() || it.albumId == selectedAlbumId
        }

    val currentLine: DialogueLine?
        get() = currentChapter?.lines?.getOrNull(currentLineIndex)
}
