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

    fun computeRuleHits(chapters: List<Chapter>, rules: List<GlossaryRule>): Map<String, Int> {
        if (chapters.isEmpty() || rules.isEmpty()) return emptyMap()
        val hits = linkedMapOf<String, Int>()
        for (r in rules) {
            if (r.find.isBlank()) continue
            var count = 0
            for (ch in chapters) {
                for (line in ch.lines) {
                    if (line.text.contains(r.find)) {
                        count += line.text.split(r.find).size - 1
                    }
                }
            }
            hits[r.find] = count
        }
        return hits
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
            val list = mutableListOf<GlossaryEntry>()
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
                val id = obj.optString("id").ifBlank { "g_${term.hashCode()}_$i" }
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
            val keys = mapObj.keys()
            var idx = 0
            while (keys.hasNext()) {
                val k = keys.next().trim()
                if (k.isEmpty()) continue
                val v = mapObj.opt(k)
                when (v) {
                    is String -> list.add(
                        GlossaryEntry(
                            id = "g_${k.hashCode()}_${idx++}",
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
                        list.add(GlossaryEntry("g_${k.hashCode()}_${idx++}", k, alias, cat, desc, pron))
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
