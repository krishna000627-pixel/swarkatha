package com.krishna.swarkatha.data

import org.json.JSONArray
import org.json.JSONObject
import java.io.File
import java.util.UUID

object ManifestTools {
    val DEFAULT_GLOSSARY = listOf(
        GlossaryRule("मुख्य सभागार", "मेन हॉल"),
        GlossaryRule("दाओवादी", "तपस्वी"),
        GlossaryRule("चैतन्या", "चैतन्य स्वर"),
        GlossaryRule("परम-ईश्वर स्तर", "परम-ईश्वर अवस्था"),
        GlossaryRule("प्रणाली", "सिस्टम")
    )

    private val CJK_REGEX = Regex("[\\u4E00-\\u9FFF]")
    private val TAG_REGEX = Regex("^[NMF]\\s*:")

    fun applyRulesToText(raw: String, rules: List<GlossaryRule>): String {
        if (rules.isEmpty() || raw.isBlank()) return raw
        var out = raw
        for (r in rules) {
            if (r.find.isNotBlank() && out.contains(r.find)) {
                out = out.replace(r.find, r.replace)
            }
        }
        return out
    }

    fun countOccurrences(haystack: String, needle: String): Int {
        if (needle.isEmpty() || haystack.length < needle.length) return 0
        var count = 0
        var index = 0
        while (true) {
            val found = haystack.indexOf(needle, index)
            if (found < 0) break
            count++
            index = found + needle.length
        }
        return count
    }

    fun computeRuleHits(chapters: List<Chapter>, rules: List<GlossaryRule>): Map<String, Int> {
        if (chapters.isEmpty() || rules.isEmpty()) return emptyMap()
        val activeRules = rules.filter { it.find.isNotBlank() }
        if (activeRules.isEmpty()) return emptyMap()
        val hits = LinkedHashMap<String, Int>(activeRules.size)
        for (r in activeRules) hits[r.find] = 0
        // Single pass over chapters/lines to avoid re-iterating 700+ chapters per rule
        for (ch in chapters) {
            for (line in ch.lines) {
                val txt = line.text
                for (r in activeRules) {
                    val f = r.find
                    if (txt.contains(f)) {
                        hits[f] = (hits[f] ?: 0) + countOccurrences(txt, f)
                    }
                }
            }
        }
        return hits
    }

    fun autoCategorize(entry: GlossaryEntry): GlossaryCategory {
        if (entry.category != GlossaryCategory.OTHER && entry.category != GlossaryCategory.TERM) {
            return entry.category
        }
        val blob = "${entry.term} ${entry.alias} ${entry.description}".lowercase()
        return when {
            listOf("academy", "sect", "city", "empire", "realm", "planet", "palace", "hall", "mountain", "valley", "forest", "world", "temple", "clan", "अकादमी", "संप्रदाय", "नगर", "शहर", "सभागार", "महल", "घाटी", "पर्वत", "लोक").any { blob.contains(it) } -> GlossaryCategory.PLACE
            listOf("stage", "level", "rank", "cultivat", "realm", "technique", "skill", "martial", "art", "breakthrough", "immortal", "dao", "qi", "soul", "fist", "sword art", "स्तर", "अवस्था", "कौशल", "तकनीक", "सिद्धि", "साधना", "तपस्या", "अमर", "ऊर्जा", "शक्ति").any { blob.contains(it) } -> GlossaryCategory.CULTIVATION
            listOf("sword", "pill", "elixir", "ring", "treasure", "artifact", "weapon", "armor", "stone", "pearl", "talisman", "scroll", "blade", "spear", "तलवार", "गोली", "अंगूठी", "खजाना", "हथियार", "कवच", "रत्न", "ताबीज़", "ग्रंथ").any { blob.contains(it) } -> GlossaryCategory.ITEM
            listOf("protagonist", "hero", "villain", "principal", "dean", "master", "elder", "teacher", "student", "disciple", "emperor", "princess", "prince", "brother", "sister", "father", "mother", "wife", "husband", "friend", "leader", "king", "queen", "girl", "boy", "man", "woman", "प्रधानाचार्य", "गुरु", "शिष्य", "छात्र", "सम्राट", "राजा", "रानी", "राजकुमारी", "दोस्त", "भाई", "बहन").any { blob.contains(it) } -> GlossaryCategory.CHARACTER
            else -> entry.category
        }
    }

    fun findMatchesInChapters(
        chapters: List<Chapter>,
        query: String,
        alias: String = "",
        maxResults: Int = 60
    ): List<GlossaryMatch> {
        val terms = listOf(query.trim(), alias.trim()).filter { it.isNotBlank() }.distinct()
        if (terms.isEmpty()) return emptyList()
        val results = mutableListOf<GlossaryMatch>()
        for (ch in chapters) {
            for (line in ch.lines) {
                if (terms.any { t -> line.text.contains(t, ignoreCase = true) }) {
                    results.add(
                        GlossaryMatch(
                            chapterId = ch.id,
                            chapterNumber = ch.number,
                            chapterTitle = ch.title,
                            lineIndex = line.index,
                            text = line.text,
                            roleCode = line.role.code
                        )
                    )
                    if (results.size >= maxResults) return results
                }
            }
        }
        return results
    }

    fun parseGlossaryEntriesJson(rawJson: String): List<GlossaryEntry> {
        val trimmed = rawJson.trim()
        if (trimmed.isEmpty()) return emptyList()

        // Try JSON array first: [{term, alias, category, description, pronunciation}]
        runCatching {
            val arr = JSONArray(trimmed)
            val list = ArrayList<GlossaryEntry>(arr.length())
            val usedIds = HashSet<String>(arr.length())
            for (i in 0 until arr.length()) {
                val obj = arr.optJSONObject(i) ?: continue
                val term = obj.optString("term")
                    .ifBlank { obj.optString("name") }
                    .ifBlank { obj.optString("word") }
                    .ifBlank { obj.optString("find") }
                    .trim()
                if (term.isEmpty()) continue
                val alias = obj.optString("alias")
                    .ifBlank { obj.optString("english") }
                    .ifBlank { obj.optString("translation") }
                    .ifBlank { obj.optString("replace") }
                    .trim()
                val category = GlossaryCategory.fromRaw(
                    obj.optString("category").ifBlank { obj.optString("type") }
                )
                val desc = obj.optString("description")
                    .ifBlank { obj.optString("meaning") }
                    .ifBlank { obj.optString("note") }
                    .ifBlank { obj.optString("info") }
                    .trim()
                val pron = obj.optString("pronunciation")
                    .ifBlank { obj.optString("tts") }
                    .trim()
                var id = obj.optString("id").ifBlank { "g_${term.hashCode()}_$i" }
                if (!usedIds.add(id)) {
                    id = "g_${term.hashCode()}_${i}_${usedIds.size}"
                    usedIds.add(id)
                }
                list.add(GlossaryEntry(id, term, alias, category, desc, pron))
            }
            return list
        }

        // Try JSON object: { "terms": [...] } or { "entries": [...] } or { "glossary": { "k": "v" } } or flat map
        runCatching {
            val obj = JSONObject(trimmed)
            val arrayCandidate = obj.optJSONArray("terms")
                ?: obj.optJSONArray("entries")
                ?: obj.optJSONArray("glossary")
                ?: obj.optJSONArray("lore")
            if (arrayCandidate != null) {
                return parseGlossaryEntriesJson(arrayCandidate.toString())
            }
            val mapObj = obj.optJSONObject("glossary") ?: obj
            val list = mutableListOf<GlossaryEntry>()
            val usedIds = HashSet<String>()
            val keys = mapObj.keys()
            var idx = 0
            while (keys.hasNext()) {
                val k = keys.next().trim()
                if (k.isEmpty()) continue
                val v = mapObj.opt(k)
                var id = "g_${k.hashCode()}_${idx++}"
                if (!usedIds.add(id)) {
                    id = "g_${k.hashCode()}_${idx}_${usedIds.size}"
                    usedIds.add(id)
                }
                when (v) {
                    is String -> list.add(
                        GlossaryEntry(
                            id = id,
                            term = k,
                            alias = v.trim(),
                            category = GlossaryCategory.TERM,
                            description = ""
                        )
                    )
                    is JSONObject -> {
                        val alias = v.optString("alias").ifBlank { v.optString("english") }.ifBlank { v.optString("replace") }.trim()
                        val desc = v.optString("description").ifBlank { v.optString("meaning") }.ifBlank { v.optString("note") }.trim()
                        val cat = GlossaryCategory.fromRaw(v.optString("category").ifBlank { v.optString("type") })
                        val pron = v.optString("pronunciation").ifBlank { v.optString("tts") }.trim()
                        list.add(GlossaryEntry(id, k, alias, cat, desc, pron))
                    }
                }
            }
            return list
        }

        return emptyList()
    }

    fun serializeGlossaryEntries(entries: List<GlossaryEntry>): String {
        val arr = JSONArray()
        entries.forEach { e ->
            arr.put(
                JSONObject()
                    .put("id", e.id)
                    .put("term", e.term)
                    .put("alias", e.alias)
                    .put("category", e.category.name.lowercase())
                    .put("description", e.description)
                    .put("pronunciation", e.pronunciation)
            )
        }
        return arr.toString(2)
    }

    fun parseRulesJson(rawJson: String): List<GlossaryRule> {
        val trimmed = rawJson.trim()
        if (trimmed.isEmpty()) return emptyList()
        return parseBulkRules(trimmed)
    }

    fun serializeRules(rules: List<GlossaryRule>): String {
        val arr = JSONArray()
        rules.forEach { r ->
            arr.put(JSONObject().put("find", r.find).put("replace", r.replace))
        }
        return arr.toString(2)
    }

    fun exportGlossaryAsTxt(entries: List<GlossaryEntry>): String {
        return entries.joinToString("\n\n") { e ->
            buildString {
                append("[${e.category.label}] ${e.term}")
                if (e.alias.isNotBlank()) append(" (${e.alias})")
                if (e.pronunciation.isNotBlank()) append("\nTTS: ${e.pronunciation}")
                if (e.description.isNotBlank()) append("\n${e.description}")
            }
        }
    }

    fun exportGlossaryAsCsv(entries: List<GlossaryEntry>): String {
        fun esc(s: String): String = "\"" + s.replace("\"", "\"\"").replace("\n", " ") + "\""
        val header = "category,term,alias,pronunciation,description"
        val rows = entries.joinToString("\n") { e ->
            listOf(e.category.name.lowercase(), e.term, e.alias, e.pronunciation, e.description)
                .joinToString(",") { esc(it) }
        }
        return "$header\n$rows"
    }

    fun parseCharactersJson(rawJson: String): List<CharacterProfile> {
        val trimmed = rawJson.trim()
        if (trimmed.isEmpty()) return emptyList()

        fun parseObj(obj: JSONObject, idx: Int, usedIds: HashSet<String>): CharacterProfile? {
            val name = obj.optString("name")
                .ifBlank { obj.optString("term") }
                .ifBlank { obj.optString("character") }
                .ifBlank { obj.optString("title") }
                .trim()
            if (name.isEmpty()) return null

            val alias = obj.optString("alias")
                .ifBlank { obj.optString("english") }
                .ifBlank { obj.optString("nickname") }
                .ifBlank { obj.optString("epithet") }
                .trim()
            val role = obj.optString("role")
                .ifBlank { obj.optString("type") }
                .ifBlank { obj.optString("tag") }
                .trim()
            val affiliation = obj.optString("affiliation")
                .ifBlank { obj.optString("sect") }
                .ifBlank { obj.optString("clan") }
                .ifBlank { obj.optString("academy") }
                .ifBlank { obj.optString("faction") }
                .trim()
            val cultivation = obj.optString("cultivation")
                .ifBlank { obj.optString("realm") }
                .ifBlank { obj.optString("rank") }
                .ifBlank { obj.optString("power") }
                .ifBlank { obj.optString("level") }
                .trim()
            val age = obj.optString("age").trim()
            val gender = obj.optString("gender").ifBlank { obj.optString("sex") }.trim()
            val firstAppearance = obj.optString("firstAppearance")
                .ifBlank { obj.optString("first_appearance") }
                .ifBlank { obj.optString("debut") }
                .ifBlank { obj.optString("chapter") }
                .trim()
            val description = obj.optString("description")
                .ifBlank { obj.optString("bio") }
                .ifBlank { obj.optString("about") }
                .ifBlank { obj.optString("notes") }
                .ifBlank { obj.optString("info") }
                .ifBlank { obj.optString("summary") }
                .trim()
            val imageFile = obj.optString("image")
                .ifBlank { obj.optString("portrait") }
                .ifBlank { obj.optString("avatar") }
                .ifBlank { obj.optString("photo") }
                .ifBlank { obj.optString("file") }
                .trim()

            val traitsArr = obj.optJSONArray("traits") ?: obj.optJSONArray("tags")
            val traits = if (traitsArr != null) {
                buildList {
                    for (t in 0 until traitsArr.length()) {
                        val s = traitsArr.optString(t).trim()
                        if (s.isNotEmpty()) add(s)
                    }
                }
            } else {
                obj.optString("traits").split(',', ';').map { it.trim() }.filter { it.isNotEmpty() }
            }

            var id = obj.optString("id").trim().ifBlank { "c_${name.lowercase().hashCode()}_$idx" }
            if (!usedIds.add(id)) {
                id = "c_${name.lowercase().hashCode()}_${idx}_${usedIds.size}"
                usedIds.add(id)
            }
            return CharacterProfile(
                id = id,
                name = name,
                alias = alias,
                role = role,
                affiliation = affiliation,
                cultivation = cultivation,
                age = age,
                gender = gender,
                firstAppearance = firstAppearance,
                traits = traits,
                description = description,
                imageFile = imageFile
            )
        }

        // JSON array: [{ name, alias, role, image, description, ... }]
        runCatching {
            val arr = JSONArray(trimmed)
            val list = ArrayList<CharacterProfile>(arr.length())
            val usedIds = HashSet<String>(arr.length())
            for (i in 0 until arr.length()) {
                val obj = arr.optJSONObject(i) ?: continue
                parseObj(obj, i, usedIds)?.let { list.add(it) }
            }
            return list
        }

        // JSON object wrapper: { "characters": [...] } or { "Name": { ... } }
        runCatching {
            val obj = JSONObject(trimmed)
            val arrCandidate = obj.optJSONArray("characters")
                ?: obj.optJSONArray("cast")
                ?: obj.optJSONArray("profiles")
                ?: obj.optJSONArray("entries")
            if (arrCandidate != null) {
                return parseCharactersJson(arrCandidate.toString())
            }
            val mapObj = obj.optJSONObject("characters") ?: obj
            val list = mutableListOf<CharacterProfile>()
            val usedIds = HashSet<String>()
            val keys = mapObj.keys()
            var idx = 0
            while (keys.hasNext()) {
                val k = keys.next().trim()
                if (k.isEmpty()) continue
                when (val v = mapObj.opt(k)) {
                    is JSONObject -> {
                        if (!v.has("name")) v.put("name", k)
                        parseObj(v, idx++, usedIds)?.let { list.add(it) }
                    }
                    is String -> {
                        var id = "c_${k.lowercase().hashCode()}_${idx++}"
                        if (!usedIds.add(id)) {
                            id = "${id}_${usedIds.size}"
                            usedIds.add(id)
                        }
                        list.add(CharacterProfile(id = id, name = k, description = v.trim()))
                    }
                }
            }
            return list
        }

        return emptyList()
    }

    fun serializeCharacters(characters: List<CharacterProfile>): String {
        val arr = JSONArray()
        characters.forEach { c ->
            val traitsArr = JSONArray()
            c.traits.forEach { traitsArr.put(it) }
            arr.put(
                JSONObject()
                    .put("id", c.id)
                    .put("name", c.name)
                    .put("alias", c.alias)
                    .put("role", c.role)
                    .put("affiliation", c.affiliation)
                    .put("cultivation", c.cultivation)
                    .put("age", c.age)
                    .put("gender", c.gender)
                    .put("firstAppearance", c.firstAppearance)
                    .put("traits", traitsArr)
                    .put("description", c.description)
                    .put("image", c.imageFile)
            )
        }
        return arr.toString(2)
    }

    fun newCharacterId(): String = "c_${UUID.randomUUID().toString().take(8)}"

    fun parseBulkRules(raw: String): List<GlossaryRule> {
        val trimmed = raw.trim()
        if (trimmed.isEmpty()) return emptyList()

        // Try JSON array or object
        if (trimmed.startsWith("[") || trimmed.startsWith("{")) {
            runCatching {
                val arr = JSONArray(trimmed)
                val out = mutableListOf<GlossaryRule>()
                for (i in 0 until arr.length()) {
                    val o = arr.optJSONObject(i) ?: continue
                    val f = o.optString("find").trim()
                    val r = o.optString("replace").trim()
                    if (f.isNotEmpty()) out.add(GlossaryRule(f, r))
                }
                if (out.isNotEmpty()) return out
            }
            runCatching {
                val obj = JSONObject(trimmed)
                val out = mutableListOf<GlossaryRule>()
                val keys = obj.keys()
                while (keys.hasNext()) {
                    val k = keys.next()
                    val v = obj.optString(k, "").trim()
                    if (k.isNotBlank()) out.add(GlossaryRule(k.trim(), v))
                }
                if (out.isNotEmpty()) return out
            }
        }

        // Line format: "find -> replace" or "find => replace" or "find = replace"
        return trimmed.lines().mapNotNull { line ->
            val clean = line.trim()
            if (clean.isEmpty() || clean.startsWith("#")) return@mapNotNull null
            val sep = listOf("=>", "->", "→", "=").firstOrNull { clean.contains(it) } ?: return@mapNotNull null
            val find = clean.substringBefore(sep).trim()
            val replace = clean.substringAfter(sep).trim()
            if (find.isNotEmpty()) GlossaryRule(find, replace) else null
        }
    }

    fun exportRulesText(rules: List<GlossaryRule>): String {
        return rules.joinToString("\n") { "${it.find} -> ${it.replace}" }
    }

    fun newGlossaryId(): String = "g_${UUID.randomUUID().toString().take(8)}"

    fun scanAlbum(albumDir: File, rules: List<GlossaryRule>): AuditReport {
        val chDir = File(albumDir, "chapters")
        val files = chDir.listFiles()?.filter { it.extension.equals("json", true) }?.sortedBy { it.name }.orEmpty()
        var emptySegs = 0
        var untagged = 0
        var missingBgm = 0
        var cjk = 0
        var glossaryHits = 0
        val notes = mutableListOf<String>()

        for (file in files) {
            val arr = runCatching { JSONArray(file.readText(Charsets.UTF_8)) }.getOrNull() ?: continue
            for (i in 0 until arr.length()) {
                val seg = arr.optJSONObject(i) ?: continue
                val script = seg.optString("script", "")
                if (script.isBlank()) {
                    emptySegs++
                    if (notes.size < 12) notes.add("${file.name}: empty script at segment ${i + 1}")
                }
                if (seg.optString("bgm", "").isBlank()) missingBgm++
                val mode = seg.optString("mode", "single").lowercase()
                if (mode == "dialogue") {
                    for (line in script.split('\n')) {
                        val trimmed = line.trim()
                        if (trimmed.isNotEmpty() && !TAG_REGEX.containsMatchIn(trimmed)) {
                            untagged++
                        }
                    }
                }
                val cjkCount = CJK_REGEX.findAll(script).count()
                if (cjkCount > 0) {
                    cjk += cjkCount
                    if (notes.size < 12) notes.add("${file.name}: $cjkCount stray CJK char(s) at seg ${i + 1}")
                }
                for (r in rules) {
                    if (r.find.isNotBlank() && script.contains(r.find)) {
                        glossaryHits += script.split(r.find).size - 1
                    }
                }
            }
        }

        return AuditReport(
            chaptersScanned = files.size,
            emptySegments = emptySegs,
            untaggedDialogueLines = untagged,
            missingBgmFields = missingBgm,
            strayCjkChars = cjk,
            glossaryHits = glossaryHits,
            sampleNotes = notes
        )
    }

    fun fixAlbum(albumDir: File, rules: List<GlossaryRule>): AuditReport {
        val chDir = File(albumDir, "chapters")
        val files = chDir.listFiles()?.filter { it.extension.equals("json", true) }?.sortedBy { it.name }.orEmpty()
        var chaptersFixed = 0
        var totalReplacements = 0
        var filledBgm = 0

        for (file in files) {
            val arr = runCatching { JSONArray(file.readText(Charsets.UTF_8)) }.getOrNull() ?: continue
            var fileModified = false
            for (i in 0 until arr.length()) {
                val seg = arr.optJSONObject(i) ?: continue
                var segScriptModified = false
                var script = seg.optString("script", "")
                for (r in rules) {
                    if (r.find.isNotBlank() && script.contains(r.find)) {
                        val count = script.split(r.find).size - 1
                        script = script.replace(r.find, r.replace)
                        totalReplacements += count
                        segScriptModified = true
                        fileModified = true
                    }
                }
                if (segScriptModified) seg.put("script", script)
                if (seg.optString("bgm", "").isBlank()) {
                    seg.put("bgm", "calm")
                    filledBgm++
                    fileModified = true
                }
            }
            if (fileModified) {
                file.writeText(arr.toString(2), Charsets.UTF_8)
                chaptersFixed++
            }
        }

        val after = scanAlbum(albumDir, rules)
        return after.copy(
            lastFixSummary = "Fixed $chaptersFixed chapter(s): $totalReplacements glossary replacement(s), $filledBgm missing BGM default(s)."
        )
    }
}
