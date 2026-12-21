package com.krishna.swarkatha.data

import org.json.JSONArray
import java.io.File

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
                    if (notes.size < 6) notes.add("${file.name}: empty script at segment ${i + 1}")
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
                    if (notes.size < 6) notes.add("${file.name}: $cjkCount stray CJK char(s)")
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
            var modified = false
            for (i in 0 until arr.length()) {
                val seg = arr.optJSONObject(i) ?: continue
                var script = seg.optString("script", "")
                for (r in rules) {
                    if (r.find.isNotBlank() && script.contains(r.find)) {
                        val count = script.split(r.find).size - 1
                        script = script.replace(r.find, r.replace)
                        totalReplacements += count
                        modified = true
                    }
                }
                if (modified) seg.put("script", script)
                if (seg.optString("bgm", "").isBlank()) {
                    seg.put("bgm", "calm")
                    filledBgm++
                    modified = true
                }
            }
            if (modified) {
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
