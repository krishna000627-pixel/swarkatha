package com.krishna.swarkatha.data

import android.content.Context
import android.net.Uri
import android.provider.OpenableColumns
import org.json.JSONArray
import org.json.JSONObject
import java.io.File
import java.util.zip.ZipInputStream

class ManifestRepository(private val context: Context) {

    private val albumsRoot: File = File(context.filesDir, "albums").apply { mkdirs() }

    fun loadAlbums(): List<AlbumPack> {
        val dirs = albumsRoot.listFiles()?.filter { it.isDirectory }?.sortedBy { it.name.lowercase() }.orEmpty()
        return dirs.mapNotNull { readAlbumMeta(it) }
    }

    fun loadChapters(albumId: String): List<Chapter> {
        val chDir = File(File(albumsRoot, albumId), "chapters")
        if (!chDir.exists()) return emptyList()
        val chapterNames = loadChapterNames(albumId)
        val files = chDir.listFiles()?.filter { it.extension.equals("json", ignoreCase = true) }?.sortedBy { it.name }.orEmpty()
        val list = mutableListOf<Chapter>()
        for (file in files) {
            runCatching {
                val raw = file.readText(Charsets.UTF_8)
                parseChapterJson(file.name, raw, albumId)?.let { ch ->
                    val customTitle = chapterNames[ch.number]?.takeIf { it.isNotBlank() }
                    list.add(if (customTitle != null) ch.copy(title = customTitle) else ch)
                }
            }
        }
        return list.filter { it.albumId == albumId }.sortedWith(compareBy({ it.number }, { it.id }))
    }

    fun loadChapterNames(albumId: String): Map<Int, String> {
        val file = File(File(albumsRoot, albumId), "chaptername.json")
        if (!file.exists()) return emptyMap()
        return runCatching {
            parseChapterNamesJson(file.readText(Charsets.UTF_8))
        }.getOrDefault(emptyMap())
    }

    fun hasChapterNamesFile(albumId: String): Boolean {
        val file = File(File(albumsRoot, albumId), "chaptername.json")
        return file.exists() && file.length() > 0L
    }

    fun clearChapterNames(albumId: String): Boolean {
        val file = File(File(albumsRoot, albumId), "chaptername.json")
        if (!file.exists()) return false
        return runCatching { file.delete() }.getOrDefault(false)
    }

    fun isChapterNamesFileName(displayName: String): Boolean {
        return displayName.substringAfterLast('/').lowercase() in CHAPTER_NAME_FILES
    }

    fun stageChapterNamesFile(uri: Uri): Pair<File, String>? {
        val displayName = queryDisplayName(uri) ?: "chaptername.json"
        val stageDir = File(context.cacheDir, "chaptername_stage").apply { mkdirs() }
        val stagedFile = File(stageDir, "cn_${System.currentTimeMillis()}.json")
        return runCatching {
            context.contentResolver.openInputStream(uri)?.use { input ->
                stagedFile.outputStream().use { out -> input.copyTo(out) }
            } ?: return null
            if (!stagedFile.exists() || stagedFile.length() == 0L) {
                stagedFile.delete()
                return null
            }
            stagedFile to displayName
        }.getOrNull()
    }

    fun countChapterNamesInFile(file: File): Int {
        return runCatching {
            parseChapterNamesJson(file.readText(Charsets.UTF_8)).size
        }.getOrDefault(0)
    }

    fun applyStagedChapterNames(albumId: String, stagedFile: File, replaceExisting: Boolean): Int {
        return try {
            val dir = File(albumsRoot, albumId)
            if (!dir.exists() || !stagedFile.exists()) return 0
            val raw = stagedFile.readText(Charsets.UTF_8)
            if (replaceExisting) {
                replaceChapterNamesJson(dir, raw)
            } else {
                mergeChapterNamesJson(dir, raw)
            }
        } catch (_: Throwable) {
            0
        } finally {
            runCatching { stagedFile.delete() }
        }
    }

    fun getAlbumDir(albumId: String): File = File(albumsRoot, albumId)

    fun loadGlossaryEntries(albumId: String): List<GlossaryEntry> {
        val file = File(File(albumsRoot, albumId), "glossary.json")
        if (!file.exists()) return emptyList()
        return runCatching {
            ManifestTools.parseGlossaryEntriesJson(file.readText(Charsets.UTF_8))
        }.getOrDefault(emptyList())
    }

    fun saveGlossaryEntries(albumId: String, entries: List<GlossaryEntry>) {
        val dir = File(albumsRoot, albumId).apply { mkdirs() }
        val file = File(dir, "glossary.json")
        runCatching {
            file.writeText(ManifestTools.serializeGlossaryEntries(entries), Charsets.UTF_8)
            cacheGlossaryCount(dir, entries.size)
        }
    }

    fun loadAlbumRules(albumId: String): List<GlossaryRule>? {
        val file = File(File(albumsRoot, albumId), "tts_rules.json")
        if (!file.exists()) return null
        return runCatching {
            ManifestTools.parseRulesJson(file.readText(Charsets.UTF_8))
        }.getOrNull()
    }

    fun saveAlbumRules(albumId: String, rules: List<GlossaryRule>) {
        val dir = File(albumsRoot, albumId).apply { mkdirs() }
        runCatching {
            File(dir, "tts_rules.json").writeText(ManifestTools.serializeRules(rules), Charsets.UTF_8)
        }
    }

    private fun cacheGlossaryCount(dir: File, count: Int) {
        runCatching {
            val metaFile = File(dir, "album.json")
            val obj = if (metaFile.exists()) JSONObject(metaFile.readText(Charsets.UTF_8)) else JSONObject()
            obj.put("glossaryCount", count)
            metaFile.writeText(obj.toString(2), Charsets.UTF_8)
        }
    }

    fun updateAlbumMeta(albumId: String, title: String, author: String, description: String): AlbumPack? {
        val dir = File(albumsRoot, albumId)
        if (!dir.exists()) return null
        val metaFile = File(dir, "album.json")
        val existing = runCatching {
            if (metaFile.exists()) JSONObject(metaFile.readText(Charsets.UTF_8)) else JSONObject()
        }.getOrDefault(JSONObject())
        if (title.isNotBlank()) existing.put("title", title.trim())
        existing.put("author", author.trim())
        existing.put("description", description.trim())
        metaFile.writeText(existing.toString(2), Charsets.UTF_8)
        return readAlbumMeta(dir)
    }

    fun importBgmToGroup(albumId: String, groupName: String, uris: List<Uri>): Int {
        if (uris.isEmpty()) return 0
        val safeGroup = sanitizeId(groupName.ifBlank { "calm" })
        val groupDir = File(File(File(albumsRoot, albumId), "bgm"), safeGroup).apply { mkdirs() }
        var added = 0
        for (uri in uris) {
            val rawName = queryDisplayName(uri) ?: continue
            val safeName = sanitizeFileName(rawName)
            val ext = safeName.substringAfterLast('.', "").lowercase()
            if (ext in listOf("mp3", "wav", "m4a", "ogg")) {
                runCatching {
                    context.contentResolver.openInputStream(uri)?.use { input ->
                        File(groupDir, safeName).outputStream().use { out -> input.copyTo(out) }
                    }
                    added++
                }
            }
        }
        return added
    }

    fun deleteAlbum(albumId: String) {
        runCatching { File(albumsRoot, albumId).deleteRecursively() }
    }

    fun setAlbumCover(albumId: String, imageUri: Uri): AlbumPack? {
        val dir = File(albumsRoot, albumId)
        if (!dir.exists()) return null
        val name = queryDisplayName(imageUri) ?: "cover.png"
        val ext = name.substringAfterLast('.', "png").lowercase()
        val safeExt = if (ext in listOf("png", "jpg", "jpeg", "webp")) ext else "png"
        // Remove previous cover files
        dir.listFiles()?.filter { it.nameWithoutExtension.equals("cover", ignoreCase = true) || it.nameWithoutExtension.equals("icon", ignoreCase = true) }?.forEach { it.delete() }
        val target = File(dir, "cover.$safeExt")
        runCatching {
            context.contentResolver.openInputStream(imageUri)?.use { input ->
                target.outputStream().use { output -> input.copyTo(output) }
            }
        }
        return readAlbumMeta(dir)
    }

    fun importPackUris(uris: List<Uri>, targetAlbumId: String? = null): ImportSummary? {
        if (uris.isEmpty()) return null

        // Single zip -> create dedicated album named after the zip
        val first = uris.first()
        val firstName = queryDisplayName(first) ?: "Imported_Pack"
        if (uris.size == 1 && firstName.endsWith(".zip", ignoreCase = true)) {
            return importZipPack(first, firstName)
        }

        // Otherwise import files into targetAlbumId or create a new album
        val albumId = targetAlbumId ?: sanitizeId("album_${System.currentTimeMillis()}")
        val dir = File(albumsRoot, albumId).apply { mkdirs() }
        val chDir = File(dir, "chapters").apply { mkdirs() }
        val bgmDir = File(dir, "bgm").apply { mkdirs() }
        val sfxDir = File(dir, "sfx").apply { mkdirs() }

        var chAdded = 0
        var bgmAdded = 0
        var sfxAdded = 0
        var glossaryAdded = 0
        var chapterNamesAdded = 0
        var coverAdded = false

        for (uri in uris) {
            val rawName = queryDisplayName(uri) ?: continue
            val lower = rawName.lowercase()
            val safeName = sanitizeFileName(rawName)
            runCatching {
                when {
                    lower.endsWith(".zip") -> {
                        val sub = importZipIntoDir(uri, dir, chDir, bgmDir, sfxDir)
                        chAdded += sub.chapters
                        bgmAdded += sub.bgm
                        sfxAdded += sub.sfx
                        glossaryAdded += sub.glossary
                        chapterNamesAdded += sub.chapterNames
                        if (sub.cover) coverAdded = true
                    }
                    lower.endsWith(".json") -> {
                        val text = context.contentResolver.openInputStream(uri)?.bufferedReader(Charsets.UTF_8)?.use { it.readText() } ?: return@runCatching
                        if (lower == "album.json") {
                            File(dir, "album.json").writeText(text, Charsets.UTF_8)
                        } else if (lower in CHAPTER_NAME_FILES) {
                            chapterNamesAdded += mergeChapterNamesJson(dir, text)
                        } else if (lower == "glossary.json" || lower == "lore.json" || lower == "terms.json") {
                            glossaryAdded += mergeGlossaryJson(dir, text)
                        } else if (parseChapterJson(safeName, text, albumId) != null) {
                            File(chDir, safeName).writeText(text, Charsets.UTF_8)
                            chAdded++
                        }
                    }
                    lower.endsWith(".png") || lower.endsWith(".jpg") || lower.endsWith(".jpeg") || lower.endsWith(".webp") -> {
                        val ext = safeName.substringAfterLast('.', "png")
                        context.contentResolver.openInputStream(uri)?.use { input ->
                            File(dir, "cover.$ext").outputStream().use { out -> input.copyTo(out) }
                        }
                        coverAdded = true
                    }
                    lower.endsWith(".mp3") || lower.endsWith(".wav") || lower.endsWith(".m4a") || lower.endsWith(".ogg") -> {
                        val isSfx = lower.endsWith(".wav") || SFX_HINTS.any { lower.contains(it) }
                        val destDir = if (isSfx) sfxDir else bgmDir
                        context.contentResolver.openInputStream(uri)?.use { input ->
                            File(destDir, safeName).outputStream().use { out -> input.copyTo(out) }
                        }
                        if (isSfx) sfxAdded++ else bgmAdded++
                    }
                }
            }
        }

        ensureAlbumJson(dir, firstName.substringBeforeLast('.').replace('_', ' ').ifBlank { "Imported Album" })
        val meta = readAlbumMeta(dir) ?: return null
        return ImportSummary(meta, chAdded, bgmAdded, sfxAdded, coverAdded || meta.coverPath != null, glossaryAdded, chapterNamesAdded)
    }

    fun stageZipForInspection(uri: Uri): Pair<File, String>? {
        val displayName = queryDisplayName(uri) ?: "Imported_Pack.zip"
        val stageDir = File(context.cacheDir, "zip_stage").apply { mkdirs() }
        val stagedFile = File(stageDir, "stage_${System.currentTimeMillis()}.zip")
        return runCatching {
            context.contentResolver.openInputStream(uri)?.use { input ->
                stagedFile.outputStream().use { out -> input.copyTo(out) }
            } ?: return null
            if (!stagedFile.exists() || stagedFile.length() == 0L) {
                stagedFile.delete()
                return null
            }
            stagedFile to displayName
        }.getOrNull()
    }

    fun getDisplayName(uri: Uri): String? = queryDisplayName(uri)

    /**
     * Scans a staged ZIP quickly (header + up to 8 sampled chapter intros + glossary terms)
     * to detect if it belongs to an already-imported novel without fighting with adding new novels.
     */
    fun findMatchingAlbumForZip(stagedZip: File, zipDisplayName: String): ZipMatchCandidate? {
        val existingAlbums = loadAlbums()
        if (existingAlbums.isEmpty()) return null

        var zipMetaTitle = ""
        val zipChapterSamples = linkedMapOf<Int, String>()
        val zipGlossaryTerms = linkedSetOf<String>()
        val zipChapterNumbers = linkedSetOf<Int>()

        runCatching {
            stagedZip.inputStream().use { stream ->
                ZipInputStream(stream).use { zis ->
                    var entry = zis.nextEntry
                    while (entry != null) {
                        val path = entry.name.replace('\\', '/')
                        val lowerPath = path.lowercase()
                        val baseName = sanitizeFileName(path.substringAfterLast('/'))
                        val lowerBase = baseName.lowercase()

                        if (!entry.isDirectory && baseName.isNotBlank() && !lowerPath.contains("__macosx/")) {
                            when {
                                lowerBase == "album.json" -> {
                                    val raw = zis.readBytes().toString(Charsets.UTF_8)
                                    val obj = runCatching { JSONObject(raw) }.getOrNull()
                                    val t = obj?.optString("title", "")?.trim().orEmpty()
                                    if (t.isNotBlank()) zipMetaTitle = t
                                }
                                lowerBase == "glossary.json" || lowerBase == "lore.json" || lowerBase == "terms.json" -> {
                                    val raw = zis.readBytes().toString(Charsets.UTF_8)
                                    val entries = runCatching { ManifestTools.parseGlossaryEntriesJson(raw) }.getOrDefault(emptyList())
                                    entries.take(400).forEach { e ->
                                        val norm = e.term.trim().lowercase()
                                        if (norm.length >= 2) zipGlossaryTerms.add(norm)
                                    }
                                }
                                lowerBase.endsWith(".json") && lowerBase !in CHAPTER_NAME_FILES && lowerBase != "tts_rules.json" && lowerBase != "rules.json" -> {
                                    val chNum = CHAPTER_NUM_REGEX.find(baseName)?.groupValues?.get(1)?.toIntOrNull()
                                        ?: ANY_NUM_REGEX.find(baseName)?.groupValues?.get(1)?.toIntOrNull()
                                    if (chNum != null) {
                                        zipChapterNumbers.add(chNum)
                                        if (zipChapterSamples.size < 8) {
                                            val raw = readEntryPrefix(zis, 4096)
                                            val snippet = extractFirstScriptSnippet(raw)
                                            if (snippet.length >= 12) {
                                                zipChapterSamples[chNum] = snippet
                                            }
                                        }
                                    }
                                }
                            }
                        }
                        zis.closeEntry()
                        entry = zis.nextEntry
                    }
                }
            }
        }

        val zipStemNorm = normalizeForMatch(zipDisplayName.substringBeforeLast('.'))
        val zipTitleNorm = normalizeForMatch(zipMetaTitle)

        var bestCandidate: ZipMatchCandidate? = null
        var bestScore = 0

        for (album in existingAlbums) {
            val albumDir = File(albumsRoot, album.id)
            val albumTitleNorm = normalizeForMatch(album.title)
            val albumIdNorm = normalizeForMatch(album.id)

            var score = 0
            val reasons = mutableListOf<String>()

            // 1. Exact/strong Unicode title match from album.json or filename
            val titleExact = (zipTitleNorm.length >= 2 && (zipTitleNorm == albumTitleNorm || zipTitleNorm == albumIdNorm)) ||
                (zipStemNorm.length >= 2 && (zipStemNorm == albumTitleNorm || zipStemNorm == albumIdNorm))
            val titlePrefix = !titleExact && albumTitleNorm.length >= 8 &&
                (zipStemNorm.startsWith(albumTitleNorm) || (zipTitleNorm.length >= 8 && zipTitleNorm.startsWith(albumTitleNorm)))

            if (titleExact) {
                score += 60
                reasons.add("same title")
            } else if (titlePrefix) {
                score += 15
                reasons.add("similar pack name")
            }

            // 2. Chapter content fingerprint match (checks first line snippet of shared chapter numbers)
            var matchedChapters = 0
            if (zipChapterSamples.isNotEmpty()) {
                val chDir = File(albumDir, "chapters")
                if (chDir.exists()) {
                    val existingFiles = chDir.listFiles()?.filter { it.isFile && it.extension.equals("json", true) }.orEmpty()
                    val byNum = HashMap<Int, File>()
                    existingFiles.forEach { f ->
                        val n = CHAPTER_NUM_REGEX.find(f.name)?.groupValues?.get(1)?.toIntOrNull()
                            ?: ANY_NUM_REGEX.find(f.name)?.groupValues?.get(1)?.toIntOrNull()
                        if (n != null && !byNum.containsKey(n)) byNum[n] = f
                    }
                    for ((chNum, zSnippet) in zipChapterSamples) {
                        val existingFile = byNum[chNum] ?: continue
                        val existingPrefix = runCatching {
                            existingFile.inputStream().use { readStreamPrefix(it, 4096) }
                        }.getOrDefault("")
                        val eSnippet = extractFirstScriptSnippet(existingPrefix)
                        if (eSnippet.length >= 12 && (eSnippet == zSnippet || eSnippet.startsWith(zSnippet.take(24)) || zSnippet.startsWith(eSnippet.take(24)))) {
                            matchedChapters++
                        }
                    }
                }
            }
            if (matchedChapters >= 2) {
                score += 55 + (matchedChapters * 5).coerceAtMost(25)
                reasons.add("$matchedChapters matching chapters")
            } else if (matchedChapters == 1 && (titleExact || titlePrefix || zipChapterNumbers.size <= 3)) {
                score += 40
                reasons.add("1 matching chapter")
            }

            // 3. Glossary term overlap match
            var sharedGlossary = 0
            if (zipGlossaryTerms.size >= 3) {
                val existingGlossaryFile = File(albumDir, "glossary.json")
                if (existingGlossaryFile.exists()) {
                    val existingTerms = runCatching {
                        ManifestTools.parseGlossaryEntriesJson(existingGlossaryFile.readText(Charsets.UTF_8))
                            .take(600)
                            .map { it.term.trim().lowercase() }
                            .filter { it.length >= 2 }
                            .toSet()
                    }.getOrDefault(emptySet())
                    if (existingTerms.isNotEmpty()) {
                        sharedGlossary = zipGlossaryTerms.count { it in existingTerms }
                        val minSize = minOf(zipGlossaryTerms.size, existingTerms.size).coerceAtLeast(1)
                        val ratio = sharedGlossary.toFloat() / minSize.toFloat()
                        if (sharedGlossary >= 15 || (sharedGlossary >= 5 && ratio >= 0.35f)) {
                            score += 45 + (sharedGlossary.coerceAtMost(30))
                            reasons.add("$sharedGlossary shared glossary terms")
                        }
                    }
                }
            }

            // Only surface confident matches (exact Unicode title, 2+ chapter content matches, or strong glossary overlap)
            if (score >= 50 && score > bestScore) {
                bestScore = score
                bestCandidate = ZipMatchCandidate(
                    album = album,
                    reason = reasons.joinToString(" • ").replaceFirstChar { it.uppercase() },
                    sharedChapters = matchedChapters,
                    sharedGlossaryTerms = sharedGlossary
                )
            }
        }
        return bestCandidate
    }

    fun importStagedZip(
        stagedZip: File,
        zipDisplayName: String,
        targetAlbumId: String? = null,
        forceUniqueFolder: Boolean = false
    ): ImportSummary? {
        return try {
            if (targetAlbumId != null) {
                val dir = File(albumsRoot, targetAlbumId)
                if (!dir.exists()) return null
                val chDir = File(dir, "chapters").apply { mkdirs() }
                val bgmDir = File(dir, "bgm").apply { mkdirs() }
                val sfxDir = File(dir, "sfx").apply { mkdirs() }
                val counts = stagedZip.inputStream().use { importZipStreamIntoDir(it, dir, chDir, bgmDir, sfxDir) }
                val meta = readAlbumMeta(dir) ?: return null
                ImportSummary(meta, counts.chapters, counts.bgm, counts.sfx, counts.cover || meta.coverPath != null, counts.glossary, counts.chapterNames)
            } else {
                val rawTitle = zipDisplayName.substringBeforeLast('.').replace('_', ' ').trim().ifBlank { "Story Pack" }
                val baseId = sanitizeId(rawTitle)
                val albumId = if (forceUniqueFolder || File(albumsRoot, baseId).exists()) {
                    ensureUniqueFolderId(baseId)
                } else baseId
                val dir = File(albumsRoot, albumId).apply { mkdirs() }
                val chDir = File(dir, "chapters").apply { mkdirs() }
                val bgmDir = File(dir, "bgm").apply { mkdirs() }
                val sfxDir = File(dir, "sfx").apply { mkdirs() }
                val counts = stagedZip.inputStream().use { importZipStreamIntoDir(it, dir, chDir, bgmDir, sfxDir) }
                ensureAlbumJson(dir, rawTitle)
                val meta = readAlbumMeta(dir) ?: return null
                ImportSummary(meta, counts.chapters, counts.bgm, counts.sfx, counts.cover || meta.coverPath != null, counts.glossary, counts.chapterNames)
            }
        } finally {
            runCatching { stagedZip.delete() }
        }
    }

    private fun readEntryPrefix(zis: ZipInputStream, maxBytes: Int): String = readStreamPrefix(zis, maxBytes)

    private fun readStreamPrefix(input: java.io.InputStream, maxBytes: Int): String {
        val buf = ByteArray(maxBytes)
        var total = 0
        while (total < maxBytes) {
            val n = input.read(buf, total, maxBytes - total)
            if (n <= 0) break
            total += n
        }
        return String(buf, 0, total, Charsets.UTF_8)
    }

    private fun extractFirstScriptSnippet(rawPrefix: String): String {
        val m = Regex("\"script\"\\s*:\\s*\"([^\"]{8,})\"").find(rawPrefix) ?: return ""
        val raw = m.groupValues[1]
            .replace("\\n", " ")
            .replace(Regex("""^[NMF]\s*:\s*"""), "")
            .replace(Regex("""\s+"""), " ")
            .trim()
            .lowercase()
        return raw.take(48)
    }

    private fun normalizeForMatch(raw: String): String {
        return raw.lowercase()
            .replace(Regex("""\b(v\d+|part\s*\d+|update|updated|pack|zip|ch\s*\d+[\-_]\d+|chapters?)\b"""), "")
            .replace(Regex("[^\\p{L}\\p{M}\\p{N}]+"), "")
    }

    private fun ensureUniqueFolderId(baseId: String): String {
        var candidate = baseId.ifBlank { "album_${System.currentTimeMillis()}" }
        if (!File(albumsRoot, candidate).exists()) return candidate
        var idx = 2
        while (File(albumsRoot, "${candidate}_$idx").exists()) idx++
        return "${candidate}_$idx"
    }

    private fun importZipPack(uri: Uri, zipDisplayName: String): ImportSummary? {
        val rawTitle = zipDisplayName.substringBeforeLast('.').replace('_', ' ').trim().ifBlank { "Story Pack" }
        val albumId = ensureUniqueFolderId(sanitizeId(rawTitle))
        val dir = File(albumsRoot, albumId).apply { mkdirs() }
        val chDir = File(dir, "chapters").apply { mkdirs() }
        val bgmDir = File(dir, "bgm").apply { mkdirs() }
        val sfxDir = File(dir, "sfx").apply { mkdirs() }

        val counts = importZipIntoDir(uri, dir, chDir, bgmDir, sfxDir)
        ensureAlbumJson(dir, rawTitle)
        val meta = readAlbumMeta(dir) ?: return null
        return ImportSummary(meta, counts.chapters, counts.bgm, counts.sfx, counts.cover || meta.coverPath != null, counts.glossary, counts.chapterNames)
    }

    private data class ZipCounts(
        val chapters: Int,
        val bgm: Int,
        val sfx: Int,
        val cover: Boolean,
        val glossary: Int = 0,
        val chapterNames: Int = 0
    )

    private fun importZipIntoDir(uri: Uri, rootDir: File, chDir: File, bgmDir: File, sfxDir: File): ZipCounts {
        return runCatching {
            context.contentResolver.openInputStream(uri)?.use { stream ->
                importZipStreamIntoDir(stream, rootDir, chDir, bgmDir, sfxDir)
            } ?: ZipCounts(0, 0, 0, false)
        }.getOrDefault(ZipCounts(0, 0, 0, false))
    }

    private fun importZipStreamIntoDir(
        stream: java.io.InputStream,
        rootDir: File,
        chDir: File,
        bgmDir: File,
        sfxDir: File
    ): ZipCounts {
        var chapters = 0
        var bgm = 0
        var sfx = 0
        var glossary = 0
        var chapterNames = 0
        var cover = false

        runCatching {
            ZipInputStream(stream).use { zis ->
                    var entry = zis.nextEntry
                    while (entry != null) {
                        val path = entry.name.replace('\\', '/')
                        val lowerPath = path.lowercase()
                        val baseName = sanitizeFileName(path.substringAfterLast('/'))
                        val lowerBase = baseName.lowercase()

                        if (!entry.isDirectory && baseName.isNotBlank() && !lowerPath.contains("__macosx/")) {
                            when {
                                lowerBase == "album.json" -> {
                                    val incomingRaw = zis.readBytes().toString(Charsets.UTF_8)
                                    mergeAlbumJson(File(rootDir, "album.json"), incomingRaw)
                                }
                                lowerBase in CHAPTER_NAME_FILES -> {
                                    val incomingRaw = zis.readBytes().toString(Charsets.UTF_8)
                                    chapterNames += mergeChapterNamesJson(rootDir, incomingRaw)
                                }
                                lowerBase == "glossary.json" || lowerBase == "lore.json" || lowerBase == "terms.json" -> {
                                    val incomingRaw = zis.readBytes().toString(Charsets.UTF_8)
                                    glossary += mergeGlossaryJson(rootDir, incomingRaw)
                                }
                                lowerBase == "tts_rules.json" || lowerBase == "rules.json" -> {
                                    val incomingRaw = zis.readBytes().toString(Charsets.UTF_8)
                                    val parsed = ManifestTools.parseRulesJson(incomingRaw)
                                    if (parsed.isNotEmpty()) {
                                        File(rootDir, "tts_rules.json").writeText(ManifestTools.serializeRules(parsed), Charsets.UTF_8)
                                    }
                                }
                                lowerBase.endsWith(".json") -> {
                                    val raw = zis.readBytes().toString(Charsets.UTF_8)
                                    if (parseChapterJson(baseName, raw, rootDir.name) != null) {
                                        File(chDir, baseName).writeText(raw, Charsets.UTF_8)
                                        chapters++
                                    }
                                }
                                (lowerBase.startsWith("cover.") || lowerBase.startsWith("icon.") || lowerBase.startsWith("album.")) &&
                                    (lowerBase.endsWith(".png") || lowerBase.endsWith(".jpg") || lowerBase.endsWith(".jpeg") || lowerBase.endsWith(".webp")) -> {
                                    val ext = lowerBase.substringAfterLast('.', "png")
                                    rootDir.listFiles()?.filter {
                                        it.isFile && (it.nameWithoutExtension.equals("cover", true) || it.nameWithoutExtension.equals("icon", true)) &&
                                            it.extension.lowercase() in listOf("png", "jpg", "jpeg", "webp")
                                    }?.forEach { it.delete() }
                                    File(rootDir, "cover.$ext").writeBytes(zis.readBytes())
                                    cover = true
                                }
                                lowerPath.contains("/sfx/") || (lowerBase.endsWith(".wav") && !lowerPath.contains("/bgm/")) -> {
                                    if (lowerBase.endsWith(".wav") || lowerBase.endsWith(".mp3") || lowerBase.endsWith(".ogg")) {
                                        File(sfxDir, baseName).writeBytes(zis.readBytes())
                                        sfx++
                                    }
                                }
                                lowerPath.contains("/bgm/") || lowerBase.endsWith(".mp3") || lowerBase.endsWith(".m4a") -> {
                                    if (lowerBase.endsWith(".mp3") || lowerBase.endsWith(".wav") || lowerBase.endsWith(".m4a") || lowerBase.endsWith(".ogg")) {
                                        val afterBgm = if (path.contains("/bgm/", ignoreCase = true)) {
                                            path.substringAfter("/bgm/", "").ifBlank { path.substringAfter("/BGM/", "") }
                                        } else ""
                                        val subDir = if (afterBgm.contains('/')) {
                                            val grp = sanitizeId(afterBgm.substringBefore('/').trim())
                                            if (grp.isNotBlank()) File(bgmDir, grp).apply { mkdirs() } else bgmDir
                                        } else bgmDir
                                        File(subDir, baseName).writeBytes(zis.readBytes())
                                        bgm++
                                    }
                                }
                            }
                        }
                        zis.closeEntry()
                        entry = zis.nextEntry
                    }
                }
        }
        return ZipCounts(chapters, bgm, sfx, cover, glossary, chapterNames)
    }

    private fun mergeChapterNamesJson(rootDir: File, incomingRaw: String): Int {
        val incoming = parseChapterNamesJson(incomingRaw)
        if (incoming.isEmpty()) return 0
        val file = File(rootDir, "chaptername.json")
        val existing = runCatching {
            if (file.exists()) parseChapterNamesJson(file.readText(Charsets.UTF_8)) else emptyMap()
        }.getOrDefault(emptyMap())
        val merged = sortedMapOf<Int, String>()
        merged.putAll(existing)
        merged.putAll(incoming)
        val outObj = JSONObject()
        merged.forEach { (num, title) ->
            outObj.put(num.toString(), title)
        }
        file.writeText(outObj.toString(2), Charsets.UTF_8)
        return incoming.size
    }

    private fun replaceChapterNamesJson(rootDir: File, incomingRaw: String): Int {
        val incoming = parseChapterNamesJson(incomingRaw)
        if (incoming.isEmpty()) return 0
        val file = File(rootDir, "chaptername.json")
        val sorted = sortedMapOf<Int, String>()
        sorted.putAll(incoming)
        val outObj = JSONObject()
        sorted.forEach { (num, title) ->
            outObj.put(num.toString(), title)
        }
        file.writeText(outObj.toString(2), Charsets.UTF_8)
        return incoming.size
    }

    private fun mergeGlossaryJson(rootDir: File, incomingRaw: String): Int {
        val incoming = ManifestTools.parseGlossaryEntriesJson(incomingRaw)
        if (incoming.isEmpty()) return 0
        val file = File(rootDir, "glossary.json")
        val existing = runCatching {
            if (file.exists()) ManifestTools.parseGlossaryEntriesJson(file.readText(Charsets.UTF_8)) else emptyList()
        }.getOrDefault(emptyList())
        val merged = LinkedHashMap<String, GlossaryEntry>()
        existing.forEach { merged[it.term.lowercase()] = it }
        var addedOrUpdated = 0
        incoming.forEach { inc ->
            val key = inc.term.lowercase()
            val prev = merged[key]
            if (prev == null) {
                merged[key] = inc
                addedOrUpdated++
            } else {
                merged[key] = prev.copy(
                    alias = inc.alias.ifBlank { prev.alias },
                    category = if (inc.category != GlossaryCategory.OTHER) inc.category else prev.category,
                    description = inc.description.ifBlank { prev.description },
                    pronunciation = inc.pronunciation.ifBlank { prev.pronunciation }
                )
                addedOrUpdated++
            }
        }
        val mergedList = merged.values.toList()
        file.writeText(ManifestTools.serializeGlossaryEntries(mergedList), Charsets.UTF_8)
        cacheGlossaryCount(rootDir, mergedList.size)
        return addedOrUpdated
    }

    private fun mergeAlbumJson(targetFile: File, incomingRaw: String) {
        val incoming = runCatching { JSONObject(incomingRaw) }.getOrNull() ?: return
        val existing = runCatching {
            if (targetFile.exists()) JSONObject(targetFile.readText(Charsets.UTF_8)) else JSONObject()
        }.getOrDefault(JSONObject())
        val keys = incoming.keys()
        while (keys.hasNext()) {
            val k = keys.next()
            val v = incoming.opt(k)
            val isBlankString = v is String && v.isBlank()
            if (v != null && v != JSONObject.NULL && !isBlankString) {
                existing.put(k, v)
            }
        }
        targetFile.writeText(existing.toString(2), Charsets.UTF_8)
    }

    fun updateAlbumFromZip(albumId: String, uri: Uri): ImportSummary? {
        val dir = File(albumsRoot, albumId)
        if (!dir.exists()) return null
        val chDir = File(dir, "chapters").apply { mkdirs() }
        val bgmDir = File(dir, "bgm").apply { mkdirs() }
        val sfxDir = File(dir, "sfx").apply { mkdirs() }
        val counts = importZipIntoDir(uri, dir, chDir, bgmDir, sfxDir)
        val meta = readAlbumMeta(dir) ?: return null
        return ImportSummary(meta, counts.chapters, counts.bgm, counts.sfx, counts.cover, counts.glossary, counts.chapterNames)
    }

    private fun ensureAlbumJson(dir: File, fallbackTitle: String) {
        val metaFile = File(dir, "album.json")
        if (!metaFile.exists()) {
            val obj = JSONObject()
                .put("title", fallbackTitle)
                .put("author", "")
            metaFile.writeText(obj.toString(2), Charsets.UTF_8)
        }
    }

    private fun readAlbumMeta(dir: File): AlbumPack? {
        if (!dir.isDirectory) return null
        val metaFile = File(dir, "album.json")
        val metaObj = runCatching {
            if (metaFile.exists()) JSONObject(metaFile.readText(Charsets.UTF_8)) else null
        }.getOrNull()

        val title = metaObj?.optString("title").orEmpty().ifBlank { dir.name.replace('_', ' ') }
        val author = metaObj?.optString("author").orEmpty()
        val description = metaObj?.optString("description").orEmpty().ifBlank { metaObj?.optString("synopsis").orEmpty() }

        val coverFile = dir.listFiles()?.firstOrNull { f ->
            f.isFile && (f.nameWithoutExtension.equals("cover", true) || f.nameWithoutExtension.equals("icon", true)) &&
                f.extension.lowercase() in listOf("png", "jpg", "jpeg", "webp")
        }

        val bgmDir = File(dir, "bgm")
        val bgmTracksList = mutableListOf<String>()
        val bgmGroupsMap = linkedMapOf<String, Int>()
        val audioExts = setOf("mp3", "wav", "m4a", "ogg")
        bgmDir.listFiles()?.forEach { entry ->
            if (entry.isFile && entry.extension.lowercase() in audioExts) {
                bgmTracksList.add(entry.nameWithoutExtension)
                val g = entry.nameWithoutExtension.lowercase()
                bgmGroupsMap[g] = (bgmGroupsMap[g] ?: 0) + 1
            } else if (entry.isDirectory) {
                val sub = entry.listFiles()?.filter { it.isFile && it.extension.lowercase() in audioExts }.orEmpty()
                if (sub.isNotEmpty()) {
                    bgmGroupsMap[entry.name.lowercase()] = (bgmGroupsMap[entry.name.lowercase()] ?: 0) + sub.size
                    sub.forEach { bgmTracksList.add("${entry.name}/${it.nameWithoutExtension}") }
                }
            }
        }
        val bgmTracks = bgmTracksList.sorted()

        val sfxDir = File(dir, "sfx")
        val sfxCues = sfxDir.listFiles()
            ?.filter { it.isFile && it.extension.lowercase() in listOf("wav", "mp3", "ogg") }
            ?.map { it.nameWithoutExtension }
            ?.sorted()
            .orEmpty()

        val chDir = File(dir, "chapters")
        val chCount = chDir.listFiles()?.count { it.isFile && it.extension.equals("json", true) } ?: 0

        val glossaryFile = File(dir, "glossary.json")
        val cachedCount = if (metaObj?.has("glossaryCount") == true) metaObj.optInt("glossaryCount", -1) else -1
        val glossaryCount = when {
            cachedCount >= 0 && glossaryFile.exists() -> cachedCount
            glossaryFile.exists() -> {
                val parsed = runCatching { ManifestTools.parseGlossaryEntriesJson(glossaryFile.readText(Charsets.UTF_8)).size }.getOrDefault(0)
                cacheGlossaryCount(dir, parsed)
                parsed
            }
            else -> 0
        }

        return AlbumPack(
            id = dir.name,
            title = title,
            author = author,
            description = description,
            coverPath = coverFile?.absolutePath,
            bgmDirPath = if (bgmDir.exists()) bgmDir.absolutePath else null,
            sfxDirPath = if (sfxDir.exists()) sfxDir.absolutePath else null,
            bgmTracks = bgmTracks,
            bgmGroups = bgmGroupsMap,
            sfxCues = sfxCues,
            chapterCount = chCount,
            glossaryCount = glossaryCount
        )
    }

    private fun queryDisplayName(uri: Uri): String? {
        runCatching {
            context.contentResolver.query(uri, arrayOf(OpenableColumns.DISPLAY_NAME), null, null, null)?.use { cursor ->
                if (cursor.moveToFirst()) {
                    val idx = cursor.getColumnIndex(OpenableColumns.DISPLAY_NAME)
                    if (idx >= 0) return cursor.getString(idx)
                }
            }
        }
        return uri.lastPathSegment?.substringAfterLast('/')
    }

    private fun sanitizeId(raw: String): String {
        return raw.lowercase().replace(Regex("[^a-z0-9]+"), "_").trim('_').ifBlank { "album_${System.currentTimeMillis()}" }
    }

    private fun sanitizeFileName(name: String): String {
        val base = name.substringAfterLast('/')
        return base.replace(Regex("[^A-Za-z0-9._-]"), "_")
    }

    companion object {
        private val CHAPTER_NUM_REGEX = Regex("ch_(\\d+)", RegexOption.IGNORE_CASE)
        private val ANY_NUM_REGEX = Regex("(\\d+)")
        private val SPEAKER_PREFIX_REGEX = Regex("^([NMF])\\s*:\\s*(.+)$")
        private val SFX_HINTS = listOf("sfx", "clash", "thunder", "slam", "whoosh", "bell", "chime", "impact")
        private val CHAPTER_NAME_FILES = setOf(
            "chaptername.json",
            "chapternames.json",
            "chapter_name.json",
            "chapter_names.json",
            "titles.json"
        )

        /**
         * Parses chaptername.json in any common layout into a map of chapterNumber -> title:
         *  - Object map: { "1": "Title One", "ch_002": "Title Two" }
         *  - Array of strings (1-indexed): [ "Title One", "Title Two" ]
         *  - Array of objects: [ { "chapter": 1, "title": "Title One" } ]
         *  - Wrapped object: { "chapters": ... } or { "titles": ... }
         */
        fun parseChapterNamesJson(rawJson: String): Map<Int, String> {
            val clean = rawJson.removePrefix("\uFEFF").trim()
            if (clean.isEmpty()) return emptyMap()
            val out = linkedMapOf<Int, String>()

            fun parseArray(arr: JSONArray) {
                for (i in 0 until arr.length()) {
                    val item = arr.opt(i) ?: continue
                    when (item) {
                        is String -> {
                            val title = item.trim()
                            if (title.isNotEmpty()) out[i + 1] = title
                        }
                        is JSONObject -> {
                            val numRaw = item.opt("chapter")
                                ?: item.opt("number")
                                ?: item.opt("ch")
                                ?: item.opt("ep")
                                ?: item.opt("episode")
                                ?: item.opt("index")
                                ?: item.opt("id")
                            val num = when (numRaw) {
                                is Number -> numRaw.toInt()
                                is String -> ANY_NUM_REGEX.find(numRaw)?.groupValues?.get(1)?.toIntOrNull()
                                else -> null
                            } ?: (i + 1)
                            val title = listOf("title", "name", "chapterName", "chapter_name")
                                .firstNotNullOfOrNull { key -> item.optString(key, "").trim().takeIf { it.isNotEmpty() } }
                            if (num > 0 && title != null) out[num] = title
                        }
                    }
                }
            }

            fun parseObject(obj: JSONObject, depth: Int = 0) {
                // Unwrap common container keys when the object holds nested chapters/titles
                if (depth == 0) {
                    val wrapperKeys = listOf("chapters", "titles", "chapternames", "chapterNames", "data")
                    for (wk in wrapperKeys) {
                        val nested = obj.opt(wk)
                        if (nested is JSONArray) {
                            parseArray(nested)
                            if (out.isNotEmpty()) return
                        } else if (nested is JSONObject) {
                            parseObject(nested, depth + 1)
                            if (out.isNotEmpty()) return
                        }
                    }
                }
                val keys = obj.keys()
                while (keys.hasNext()) {
                    val k = keys.next()
                    val num = CHAPTER_NUM_REGEX.find(k)?.groupValues?.get(1)?.toIntOrNull()
                        ?: ANY_NUM_REGEX.find(k)?.groupValues?.get(1)?.toIntOrNull()
                        ?: continue
                    val v = obj.opt(k)
                    val title = when (v) {
                        is String -> v.trim()
                        is JSONObject -> listOf("title", "name", "chapterName", "chapter_name")
                            .firstNotNullOfOrNull { tk -> v.optString(tk, "").trim().takeIf { it.isNotEmpty() } }
                        else -> null
                    }
                    if (num > 0 && !title.isNullOrBlank()) out[num] = title
                }
            }

            if (clean.startsWith("[")) {
                runCatching { parseArray(JSONArray(clean)) }
            } else if (clean.startsWith("{")) {
                runCatching { parseObject(JSONObject(clean)) }
            }
            return out
        }

        fun parseChapterJson(fileName: String, rawJson: String, albumId: String): Chapter? {
            val arr = runCatching { JSONArray(rawJson) }.getOrNull() ?: return null
            if (arr.length() == 0) return null

            val lines = mutableListOf<DialogueLine>()
            val bgmCounts = mutableMapOf<String, Int>()
            var lineIdx = 0

            for (segIdx in 0 until arr.length()) {
                val seg = arr.optJSONObject(segIdx) ?: continue
                val mode = seg.optString("mode", "single").lowercase()
                val singleVoice = seg.optString("voice", "Charon")
                val bgm = seg.optString("bgm", "calm").lowercase().ifBlank { "calm" }
                bgmCounts[bgm] = (bgmCounts[bgm] ?: 0) + 1

                val sfxList = mutableListOf<String>()
                val sfxArr = seg.optJSONArray("sfx")
                if (sfxArr != null) {
                    for (j in 0 until sfxArr.length()) {
                        val s = sfxArr.optString(j).trim()
                        if (s.isNotEmpty()) sfxList.add(s)
                    }
                }

                val script = seg.optString("script", "")
                val rawLines = script.split('\n').map { it.trim() }.filter { it.isNotEmpty() }
                var firstInSeg = true

                for (rawLine in rawLines) {
                    val m = SPEAKER_PREFIX_REGEX.find(rawLine)
                    val (role, spokenText) = if (m != null) {
                        SpeakerRole.fromCode(m.groupValues[1]) to m.groupValues[2].trim()
                    } else if (mode == "dialogue") {
                        SpeakerRole.N to rawLine
                    } else {
                        SpeakerRole.fromCode(singleVoice) to rawLine
                    }

                    if (spokenText.isNotEmpty()) {
                        lines.add(
                            DialogueLine(
                                index = lineIdx++,
                                segmentIndex = segIdx,
                                role = role,
                                text = spokenText,
                                bgm = bgm,
                                sfx = if (firstInSeg) sfxList else emptyList(),
                                isSegmentStart = firstInSeg
                            )
                        )
                        firstInSeg = false
                    }
                }
            }

            if (lines.isEmpty()) return null

            val number = CHAPTER_NUM_REGEX.find(fileName)?.groupValues?.get(1)?.toIntOrNull()
                ?: ANY_NUM_REGEX.find(fileName)?.groupValues?.get(1)?.toIntOrNull()
                ?: 999
            val id = "${albumId}__${fileName.substringBeforeLast('.')}"
            val titleCandidate = lines.first().text.take(64)
            val dominantBgm = bgmCounts.maxByOrNull { it.value }?.key ?: "calm"

            return Chapter(
                id = id,
                number = number,
                title = titleCandidate,
                dominantBgm = dominantBgm,
                lines = lines,
                albumId = albumId
            )
        }
    }
}
