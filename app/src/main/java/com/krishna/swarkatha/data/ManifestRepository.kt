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
        val files = chDir.listFiles()?.filter { it.extension.equals("json", ignoreCase = true) }?.sortedBy { it.name }.orEmpty()
        val list = mutableListOf<Chapter>()
        for (file in files) {
            runCatching {
                val raw = file.readText(Charsets.UTF_8)
                parseChapterJson(file.name, raw, albumId)?.let { list.add(it) }
            }
        }
        return list.sortedWith(compareBy({ it.number }, { it.id }))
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

    private fun cacheCharacterCount(dir: File, count: Int) {
        runCatching {
            val metaFile = File(dir, "album.json")
            val obj = if (metaFile.exists()) JSONObject(metaFile.readText(Charsets.UTF_8)) else JSONObject()
            obj.put("characterCount", count)
            metaFile.writeText(obj.toString(2), Charsets.UTF_8)
        }
    }

    fun loadCharacters(albumId: String): List<CharacterProfile> {
        val dir = File(albumsRoot, albumId)
        val charDir = File(dir, "characters")
        val jsonFile = File(dir, "characters.json")
        val imageFiles = if (charDir.exists()) {
            charDir.listFiles()
                ?.filter { it.isFile && it.extension.lowercase() in IMAGE_EXTS }
                ?.sortedBy { it.name.lowercase() }
                .orEmpty()
        } else emptyList()

        val imagesByName = imageFiles.associateBy { it.name.lowercase() }
        val imagesByStem = imageFiles.associateBy { sanitizeId(it.nameWithoutExtension) }
        val matchedFiles = HashSet<String>()

        val parsed = if (jsonFile.exists()) {
            runCatching { ManifestTools.parseCharactersJson(jsonFile.readText(Charsets.UTF_8)) }
                .getOrDefault(emptyList())
        } else emptyList()

        val resolved = parsed.map { c ->
            val explicitName = c.imageFile.substringAfterLast('/').substringAfterLast('\\')
            val hit = explicitName.takeIf { it.isNotBlank() }?.let { raw ->
                imagesByName[raw.lowercase()]
                    ?: imagesByName[sanitizeFileName(raw).lowercase()]
                    ?: imagesByStem[sanitizeId(raw.substringBeforeLast('.'))]
            } ?: imagesByStem[sanitizeId(c.name)]
                ?: c.alias.takeIf { it.isNotBlank() }?.let { imagesByStem[sanitizeId(it)] }

            if (hit != null) {
                matchedFiles.add(hit.name.lowercase())
                c.copy(imagePath = hit.absolutePath, imageFile = c.imageFile.ifBlank { hit.name })
            } else c
        }.toMutableList()

        // Also surface orphan portrait images inside characters/ even when characters.json is absent!
        imageFiles.forEach { file ->
            if (!matchedFiles.contains(file.name.lowercase())) {
                val displayName = file.nameWithoutExtension
                    .replace(Regex("[_\\-]+"), " ")
                    .trim()
                    .split(Regex("\\s+"))
                    .joinToString(" ") { w -> w.replaceFirstChar { it.uppercase() } }
                    .ifBlank { file.nameWithoutExtension }
                resolved.add(
                    CharacterProfile(
                        id = "c_img_${sanitizeId(file.nameWithoutExtension)}",
                        name = displayName,
                        imageFile = file.name,
                        imagePath = file.absolutePath
                    )
                )
            }
        }

        return resolved
    }

    fun saveCharacters(albumId: String, characters: List<CharacterProfile>) {
        val dir = File(albumsRoot, albumId).apply { mkdirs() }
        runCatching {
            File(dir, "characters.json").writeText(ManifestTools.serializeCharacters(characters), Charsets.UTF_8)
            cacheCharacterCount(dir, loadCharacters(albumId).size)
        }
    }

    fun importCharactersFromUris(albumId: String, uris: List<Uri>): Int {
        if (uris.isEmpty()) return 0
        val dir = File(albumsRoot, albumId).apply { mkdirs() }
        val charDir = File(dir, "characters").apply { mkdirs() }
        var added = 0
        for (uri in uris) {
            val rawName = queryDisplayName(uri) ?: continue
            val lower = rawName.lowercase()
            val safeName = sanitizeFileName(rawName)
            runCatching {
                when {
                    lower.endsWith(".zip") -> {
                        val sub = importZipIntoDir(
                            uri,
                            dir,
                            File(dir, "chapters").apply { mkdirs() },
                            File(dir, "bgm").apply { mkdirs() },
                            File(dir, "sfx").apply { mkdirs() },
                            charactersOnlyZip = true
                        )
                        added += sub.characters
                    }
                    lower.endsWith(".json") -> {
                        val text = context.contentResolver.openInputStream(uri)?.bufferedReader(Charsets.UTF_8)?.use { it.readText() } ?: return@runCatching
                        added += mergeCharactersJson(dir, text)
                    }
                    lower.substringAfterLast('.', "") in IMAGE_EXTS -> {
                        context.contentResolver.openInputStream(uri)?.use { input ->
                            File(charDir, safeName).outputStream().use { out -> input.copyTo(out) }
                        }
                        added++
                    }
                }
            }
        }
        cacheCharacterCount(dir, loadCharacters(albumId).size)
        return added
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
        var charactersAdded = 0
        var coverAdded = false
        val charDir = File(dir, "characters")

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
                        charactersAdded += sub.characters
                        if (sub.cover) coverAdded = true
                    }
                    lower.endsWith(".json") -> {
                        val text = context.contentResolver.openInputStream(uri)?.bufferedReader(Charsets.UTF_8)?.use { it.readText() } ?: return@runCatching
                        if (lower == "album.json") {
                            File(dir, "album.json").writeText(text, Charsets.UTF_8)
                        } else if (lower == "characters.json" || lower == "cast.json" || lower == "profiles.json") {
                            charactersAdded += mergeCharactersJson(dir, text)
                        } else if (lower == "glossary.json" || lower == "lore.json" || lower == "terms.json") {
                            glossaryAdded += mergeGlossaryJson(dir, text)
                        } else if (parseChapterJson(safeName, text, albumId) != null) {
                            File(chDir, safeName).writeText(text, Charsets.UTF_8)
                            chAdded++
                        }
                    }
                    lower.endsWith(".png") || lower.endsWith(".jpg") || lower.endsWith(".jpeg") || lower.endsWith(".webp") -> {
                        if (lower.startsWith("cover.") || lower.startsWith("icon.") || lower.startsWith("album.")) {
                            val ext = safeName.substringAfterLast('.', "png")
                            context.contentResolver.openInputStream(uri)?.use { input ->
                                File(dir, "cover.$ext").outputStream().use { out -> input.copyTo(out) }
                            }
                            coverAdded = true
                        } else {
                            charDir.mkdirs()
                            context.contentResolver.openInputStream(uri)?.use { input ->
                                File(charDir, safeName).outputStream().use { out -> input.copyTo(out) }
                            }
                            charactersAdded++
                        }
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
        return ImportSummary(meta, chAdded, bgmAdded, sfxAdded, coverAdded || meta.coverPath != null, glossaryAdded, charactersAdded)
    }

    private fun importZipPack(uri: Uri, zipDisplayName: String): ImportSummary? {
        val rawTitle = zipDisplayName.substringBeforeLast('.').replace('_', ' ').trim().ifBlank { "Story Pack" }
        val albumId = sanitizeId(rawTitle)
        val dir = File(albumsRoot, albumId).apply { mkdirs() }
        val chDir = File(dir, "chapters").apply { mkdirs() }
        val bgmDir = File(dir, "bgm").apply { mkdirs() }
        val sfxDir = File(dir, "sfx").apply { mkdirs() }

        val counts = importZipIntoDir(uri, dir, chDir, bgmDir, sfxDir)
        ensureAlbumJson(dir, rawTitle)
        val meta = readAlbumMeta(dir) ?: return null
        return ImportSummary(meta, counts.chapters, counts.bgm, counts.sfx, counts.cover || meta.coverPath != null, counts.glossary, counts.characters)
    }

    private data class ZipCounts(
        val chapters: Int,
        val bgm: Int,
        val sfx: Int,
        val cover: Boolean,
        val glossary: Int = 0,
        val characters: Int = 0
    )

    private fun importZipIntoDir(
        uri: Uri,
        rootDir: File,
        chDir: File,
        bgmDir: File,
        sfxDir: File,
        charactersOnlyZip: Boolean = false
    ): ZipCounts {
        var chapters = 0
        var bgm = 0
        var sfx = 0
        var glossary = 0
        var characters = 0
        var cover = false
        val charDir = File(rootDir, "characters")

        runCatching {
            context.contentResolver.openInputStream(uri)?.use { stream ->
                ZipInputStream(stream).use { zis ->
                    var entry = zis.nextEntry
                    while (entry != null) {
                        val path = entry.name.replace('\\', '/')
                        val lowerPath = path.lowercase()
                        val baseName = sanitizeFileName(path.substringAfterLast('/'))
                        val lowerBase = baseName.lowercase()
                        val ext = lowerBase.substringAfterLast('.', "")
                        val isInCharFolder = CHARACTER_DIR_HINTS.any { lowerPath.contains(it) } ||
                            lowerPath.startsWith("characters/") ||
                            lowerPath.startsWith("portraits/") ||
                            lowerPath.startsWith("avatars/") ||
                            lowerPath.startsWith("chars/")

                        if (!entry.isDirectory && baseName.isNotBlank() && !lowerPath.contains("__macosx/")) {
                            when {
                                lowerBase == "characters.json" || lowerBase == "cast.json" || lowerBase == "profiles.json" -> {
                                    val incomingRaw = zis.readBytes().toString(Charsets.UTF_8)
                                    characters += mergeCharactersJson(rootDir, incomingRaw)
                                }
                                ext in IMAGE_EXTS && (isInCharFolder || (charactersOnlyZip && !lowerBase.startsWith("cover.") && !lowerBase.startsWith("icon.") && !lowerBase.startsWith("album."))) -> {
                                    charDir.mkdirs()
                                    File(charDir, baseName).writeBytes(zis.readBytes())
                                    characters++
                                }
                                charactersOnlyZip -> {
                                    // Skip non-character entries when importing via Characters screen
                                }
                                lowerBase == "album.json" -> {
                                    val incomingRaw = zis.readBytes().toString(Charsets.UTF_8)
                                    mergeAlbumJson(File(rootDir, "album.json"), incomingRaw)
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
                                (lowerBase.startsWith("cover.") || lowerBase.startsWith("icon.") || lowerBase.startsWith("album.")) && ext in IMAGE_EXTS -> {
                                    rootDir.listFiles()?.filter {
                                        it.isFile && (it.nameWithoutExtension.equals("cover", true) || it.nameWithoutExtension.equals("icon", true)) &&
                                            it.extension.lowercase() in IMAGE_EXTS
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
        }
        if (characters > 0) {
            cacheCharacterCount(rootDir, loadCharacters(rootDir.name).size)
        }
        return ZipCounts(chapters, bgm, sfx, cover, glossary, characters)
    }

    private fun mergeCharactersJson(rootDir: File, incomingRaw: String): Int {
        val incoming = ManifestTools.parseCharactersJson(incomingRaw)
        if (incoming.isEmpty()) return 0
        val file = File(rootDir, "characters.json")
        val existing = runCatching {
            if (file.exists()) ManifestTools.parseCharactersJson(file.readText(Charsets.UTF_8)) else emptyList()
        }.getOrDefault(emptyList())
        val merged = LinkedHashMap<String, CharacterProfile>()
        existing.forEach { merged[it.name.lowercase()] = it }
        var addedOrUpdated = 0
        incoming.forEach { inc ->
            val key = inc.name.lowercase()
            val prev = merged[key]
            merged[key] = if (prev == null) inc else prev.copy(
                alias = inc.alias.ifBlank { prev.alias },
                role = inc.role.ifBlank { prev.role },
                affiliation = inc.affiliation.ifBlank { prev.affiliation },
                cultivation = inc.cultivation.ifBlank { prev.cultivation },
                age = inc.age.ifBlank { prev.age },
                gender = inc.gender.ifBlank { prev.gender },
                firstAppearance = inc.firstAppearance.ifBlank { prev.firstAppearance },
                traits = if (inc.traits.isNotEmpty()) inc.traits else prev.traits,
                description = inc.description.ifBlank { prev.description },
                imageFile = inc.imageFile.ifBlank { prev.imageFile }
            )
            addedOrUpdated++
        }
        val mergedList = merged.values.toList()
        file.writeText(ManifestTools.serializeCharacters(mergedList), Charsets.UTF_8)
        cacheCharacterCount(rootDir, mergedList.size)
        return addedOrUpdated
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
        return ImportSummary(meta, counts.chapters, counts.bgm, counts.sfx, counts.cover, counts.glossary, counts.characters)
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

        val charsFile = File(dir, "characters.json")
        val charsDir = File(dir, "characters")
        val hasChars = charsFile.exists() || (charsDir.exists() && charsDir.listFiles()?.any { it.isFile && it.extension.lowercase() in IMAGE_EXTS } == true)
        val cachedCharCount = if (metaObj?.has("characterCount") == true) metaObj.optInt("characterCount", -1) else -1
        val characterCount = when {
            cachedCharCount >= 0 && hasChars -> cachedCharCount
            hasChars -> {
                val cnt = loadCharacters(dir.name).size
                cacheCharacterCount(dir, cnt)
                cnt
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
            glossaryCount = glossaryCount,
            characterCount = characterCount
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
        private val IMAGE_EXTS = setOf("png", "jpg", "jpeg", "webp")
        private val CHARACTER_DIR_HINTS = listOf("/characters/", "/portraits/", "/avatars/", "/chars/")
        private val CHAPTER_NUM_REGEX = Regex("ch_(\\d+)", RegexOption.IGNORE_CASE)
        private val SPEAKER_PREFIX_REGEX = Regex("^([NMF])\\s*:\\s*(.+)$")
        private val SFX_HINTS = listOf("sfx", "clash", "thunder", "slam", "whoosh", "bell", "chime", "impact")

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

            val number = CHAPTER_NUM_REGEX.find(fileName)?.groupValues?.get(1)?.toIntOrNull() ?: 999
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
