package com.krishna.swarkatha.ui.screens

import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.togetherWith
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.ArrowBack
import androidx.compose.material.icons.automirrored.rounded.MenuBook
import androidx.compose.material.icons.rounded.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.LocalClipboardManager
import androidx.compose.ui.text.AnnotatedString
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.krishna.swarkatha.data.*
import com.krishna.swarkatha.ui.theme.*
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.delay
import kotlinx.coroutines.withContext

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun ToolsSheet(
    state: PlayerUiState,
    initialTab: Int = 0,
    onDismiss: () -> Unit,
    onScanAlbum: () -> Unit,
    onFixAlbum: () -> Unit,
    onApplyGlossaryLiveChange: (Boolean) -> Unit,
    onAddGlossaryRule: (find: String, replace: String) -> Unit,
    onUpdateGlossaryRule: (oldRule: GlossaryRule, find: String, replace: String) -> Unit,
    onRemoveGlossaryRule: (GlossaryRule) -> Unit,
    onResetGlossaryRules: () -> Unit,
    onImportBulkRules: (String) -> Int,
    onAutoCategorizeGlossary: () -> Unit,
    onAddGlossaryEntry: (term: String, alias: String, category: GlossaryCategory, description: String, pronunciation: String) -> Unit,
    onUpdateGlossaryEntry: (GlossaryEntry) -> Unit,
    onRemoveGlossaryEntry: (GlossaryEntry) -> Unit,
    onImportGlossaryEntriesJson: (String) -> Int,
    onImportGlossaryFileClick: () -> Unit,
    onFindTermMatchesAsync: (query: String, alias: String, onResult: (List<GlossaryMatch>) -> Unit) -> Unit,
    onJumpToMatch: (chapterId: String, lineIndex: Int) -> Unit,
    onAddChaptersClick: () -> Unit,
    onCopyToast: (String) -> Unit
) {
    val sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true)
    val clipboard = LocalClipboardManager.current
    var selectedTab by remember(initialTab) { mutableIntStateOf(initialTab.coerceIn(0, 2)) }

    // Lore / Glossary Viewer state
    var loreSearch by remember { mutableStateOf("") }
    var loreCategoryFilter by remember { mutableStateOf<GlossaryCategory?>(null) }
    var browseAllTerms by remember { mutableStateOf(false) }
    var sortOrder by remember { mutableStateOf(GlossarySortOrder.CATEGORY) }
    var compactView by remember { mutableStateOf(true) }
    var showAddEntryDialog by remember { mutableStateOf(false) }
    var editingEntry by remember { mutableStateOf<GlossaryEntry?>(null) }
    var showImportLoreDialog by remember { mutableStateOf(false) }

    // Rules tab state
    var ruleSearch by remember { mutableStateOf("") }
    var showAddRuleDialog by remember { mutableStateOf(false) }
    var editingRule by remember { mutableStateOf<GlossaryRule?>(null) }
    var showBulkRulesDialog by remember { mutableStateOf(false) }

    // Async in-novel match viewer
    var activeMatchTitle by remember { mutableStateOf<String?>(null) }
    var activeMatches by remember { mutableStateOf<List<GlossaryMatch>>(emptyList()) }
    var isSearchingMatches by remember { mutableStateOf(false) }

    fun launchMatchSearch(title: String, query: String, alias: String) {
        activeMatchTitle = title
        activeMatches = emptyList()
        isSearchingMatches = true
        onFindTermMatchesAsync(query, alias) { results ->
            activeMatches = results
            isSearchingMatches = false
        }
    }

    ModalBottomSheet(
        onDismissRequest = onDismiss,
        sheetState = sheetState,
        containerColor = DeepSurface,
        contentColor = TextPrimary,
        dragHandle = { BottomSheetDefaults.DragHandle(color = Color(0x44FFFFFF)) }
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .fillMaxHeight(0.88f)
                .padding(horizontal = 18.dp)
                .padding(bottom = 20.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Column(modifier = Modifier.weight(1f)) {
                    Text("Glossary & Studio", style = MaterialTheme.typography.headlineMedium, fontWeight = FontWeight.ExtraBold)
                    Text(
                        "${state.selectedAlbum?.title ?: "Active Novel"} • Per-Novel",
                        color = AccentAmber,
                        fontSize = 12.sp,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                }
                IconButton(onClick = onImportGlossaryFileClick) {
                    Icon(Icons.Rounded.UploadFile, contentDescription = "Import Glossary JSON", tint = AccentAmber)
                }
            }

            // Segmented Tab Row
            Surface(
                shape = RoundedCornerShape(14.dp),
                color = CardSurface,
                border = BorderStroke(0.75.dp, GlassStroke),
                modifier = Modifier.fillMaxWidth()
            ) {
                Row(
                    modifier = Modifier.fillMaxWidth().padding(4.dp),
                    horizontalArrangement = Arrangement.spacedBy(4.dp)
                ) {
                    val tabs = listOf(
                        "Glossary (${state.glossaryEntries.size})",
                        "TTS Rules (${state.glossaryRules.size})",
                        "Audit"
                    )
                    tabs.forEachIndexed { idx, label ->
                        val active = selectedTab == idx
                        Box(
                            modifier = Modifier
                                .weight(1f)
                                .clip(RoundedCornerShape(10.dp))
                                .background(if (active) AccentOrange else Color.Transparent)
                                .clickable { selectedTab = idx }
                                .padding(vertical = 8.dp),
                            contentAlignment = Alignment.Center
                        ) {
                            Text(
                                text = label,
                                color = if (active) Color.White else TextSecondary,
                                fontSize = 11.5.sp,
                                fontWeight = if (active) FontWeight.Bold else FontWeight.Medium,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis
                            )
                        }
                    }
                }
            }

            AnimatedContent(
                targetState = selectedTab,
                transitionSpec = { fadeIn() togetherWith fadeOut() },
                modifier = Modifier.weight(1f).fillMaxWidth(),
                label = "tools_tab"
            ) { tab ->
                when (tab) {
                    0 -> LoreGlossaryTab(
                        entries = state.glossaryEntries,
                        search = loreSearch,
                        onSearchChange = { loreSearch = it },
                        categoryFilter = loreCategoryFilter,
                        onCategoryChange = {
                            loreCategoryFilter = it
                            if (it != null) browseAllTerms = true
                        },
                        browseAll = browseAllTerms,
                        onBrowseAllChange = { browseAllTerms = it },
                        sortOrder = sortOrder,
                        onCycleSort = {
                            val vals = GlossarySortOrder.entries
                            sortOrder = vals[(vals.indexOf(sortOrder) + 1) % vals.size]
                        },
                        compactView = compactView,
                        onToggleCompact = { compactView = !compactView },
                        onAutoCategorize = onAutoCategorizeGlossary,
                        onAddClick = { showAddEntryDialog = true },
                        onImportClick = { showImportLoreDialog = true },
                        onExportClick = {
                            if (state.glossaryEntries.isEmpty()) {
                                onCopyToast("No glossary terms to export")
                            } else {
                                clipboard.setText(AnnotatedString(ManifestTools.serializeGlossaryEntries(state.glossaryEntries)))
                                onCopyToast("Copied ${state.glossaryEntries.size} terms as JSON")
                            }
                        },
                        onEditEntry = { editingEntry = it },
                        onDeleteEntry = onRemoveGlossaryEntry,
                        onFindInNovel = { entry -> launchMatchSearch(entry.term, entry.term, entry.alias) },
                        onAddToTtsRules = { entry ->
                            val target = entry.pronunciation.ifBlank { entry.alias }
                            if (target.isNotBlank()) onAddGlossaryRule(entry.term, target)
                            else onCopyToast("Add a pronunciation or alias first")
                        }
                    )
                    1 -> TtsRulesTab(
                        rules = state.glossaryRules,
                        ruleHits = state.glossaryRuleHits,
                        applyLive = state.applyGlossaryLive,
                        onApplyLiveChange = onApplyGlossaryLiveChange,
                        search = ruleSearch,
                        onSearchChange = { ruleSearch = it },
                        onAddClick = { showAddRuleDialog = true },
                        onEditRule = { editingRule = it },
                        onRemoveRule = onRemoveGlossaryRule,
                        onResetDefaults = onResetGlossaryRules,
                        onBulkImportClick = { showBulkRulesDialog = true },
                        onExportClick = {
                            clipboard.setText(AnnotatedString(ManifestTools.exportRulesText(state.glossaryRules)))
                            onCopyToast("Copied ${state.glossaryRules.size} rules to clipboard")
                        },
                        onPreviewMatches = { rule ->
                            launchMatchSearch("${rule.find} → ${rule.replace}", rule.find, "")
                        }
                    )
                    else -> AuditFixTab(
                        state = state,
                        onScanAlbum = onScanAlbum,
                        onFixAlbum = onFixAlbum,
                        onAddChaptersClick = onAddChaptersClick
                    )
                }
            }
        }
    }

    // Add / Edit Lore Entry Dialog
    if (showAddEntryDialog || editingEntry != null) {
        val current = editingEntry
        var term by remember(current) { mutableStateOf(current?.term.orEmpty()) }
        var alias by remember(current) { mutableStateOf(current?.alias.orEmpty()) }
        var category by remember(current) { mutableStateOf(current?.category ?: GlossaryCategory.CHARACTER) }
        var description by remember(current) { mutableStateOf(current?.description.orEmpty()) }
        var pronunciation by remember(current) { mutableStateOf(current?.pronunciation.orEmpty()) }

        AlertDialog(
            onDismissRequest = { showAddEntryDialog = false; editingEntry = null },
            containerColor = DeepSurface,
            title = { Text(if (current == null) "Add Glossary Term" else "Edit Glossary Term", color = TextPrimary, fontWeight = FontWeight.Bold) },
            text = {
                Column(
                    modifier = Modifier.verticalScroll(rememberScrollState()),
                    verticalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    OutlinedTextField(value = term, onValueChange = { term = it }, singleLine = true, label = { Text("Term (Hindi / Original)") }, modifier = Modifier.fillMaxWidth())
                    OutlinedTextField(value = alias, onValueChange = { alias = it }, singleLine = true, label = { Text("Alias / English Name") }, modifier = Modifier.fillMaxWidth())
                    Row(modifier = Modifier.fillMaxWidth().horizontalScroll(rememberScrollState()), horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                        GlossaryCategory.entries.forEach { cat ->
                            FilterChip(
                                selected = category == cat,
                                onClick = { category = cat },
                                label = { Text(cat.label, fontSize = 11.sp) }
                            )
                        }
                    }
                    OutlinedTextField(value = pronunciation, onValueChange = { pronunciation = it }, singleLine = true, label = { Text("TTS Pronunciation (optional)") }, modifier = Modifier.fillMaxWidth())
                    OutlinedTextField(value = description, onValueChange = { description = it }, label = { Text("Meaning / Lore Notes") }, minLines = 2, maxLines = 5, modifier = Modifier.fillMaxWidth())
                }
            },
            confirmButton = {
                Button(
                    onClick = {
                        if (term.isNotBlank()) {
                            if (current == null) {
                                onAddGlossaryEntry(term, alias, category, description, pronunciation)
                            } else {
                                onUpdateGlossaryEntry(
                                    current.copy(
                                        term = term.trim(),
                                        alias = alias.trim(),
                                        category = category,
                                        description = description.trim(),
                                        pronunciation = pronunciation.trim()
                                    )
                                )
                            }
                            showAddEntryDialog = false
                            editingEntry = null
                        }
                    },
                    colors = ButtonDefaults.buttonColors(containerColor = AccentOrange, contentColor = Color.White)
                ) { Text("Save") }
            },
            dismissButton = {
                TextButton(onClick = { showAddEntryDialog = false; editingEntry = null }) { Text("Cancel", color = TextSecondary) }
            }
        )
    }

    // Import Lore JSON Dialog
    if (showImportLoreDialog) {
        var jsonInput by remember { mutableStateOf("") }
        AlertDialog(
            onDismissRequest = { showImportLoreDialog = false },
            containerColor = DeepSurface,
            title = { Text("Import Glossary JSON", color = TextPrimary, fontWeight = FontWeight.Bold) },
            text = {
                Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    Text(
                        "Paste JSON array ([{\"term\":\"...\",\"alias\":\"...\",\"category\":\"character\",\"description\":\"...\"}]) or key-value map.",
                        color = TextSecondary,
                        fontSize = 11.5.sp
                    )
                    OutlinedTextField(
                        value = jsonInput,
                        onValueChange = { jsonInput = it },
                        label = { Text("Glossary JSON") },
                        minLines = 5,
                        maxLines = 9,
                        modifier = Modifier.fillMaxWidth()
                    )
                    TextButton(
                        onClick = {
                            showImportLoreDialog = false
                            onImportGlossaryFileClick()
                        }
                    ) {
                        Icon(Icons.Rounded.FolderOpen, contentDescription = null, modifier = Modifier.size(16.dp), tint = AccentAmber)
                        Spacer(Modifier.width(6.dp))
                        Text("Pick glossary.json file instead", color = AccentAmber)
                    }
                }
            },
            confirmButton = {
                Button(
                    onClick = {
                        val added = onImportGlossaryEntriesJson(jsonInput)
                        if (added == 0) onCopyToast("No valid glossary entries found")
                        showImportLoreDialog = false
                    },
                    colors = ButtonDefaults.buttonColors(containerColor = AccentOrange, contentColor = Color.White)
                ) { Text("Import") }
            },
            dismissButton = {
                TextButton(onClick = { showImportLoreDialog = false }) { Text("Cancel", color = TextSecondary) }
            }
        )
    }

    // Add / Edit TTS Rule Dialog
    if (showAddRuleDialog || editingRule != null) {
        val current = editingRule
        var find by remember(current) { mutableStateOf(current?.find.orEmpty()) }
        var replace by remember(current) { mutableStateOf(current?.replace.orEmpty()) }
        AlertDialog(
            onDismissRequest = { showAddRuleDialog = false; editingRule = null },
            containerColor = DeepSurface,
            title = { Text(if (current == null) "Add TTS Rule" else "Edit TTS Rule", color = TextPrimary, fontWeight = FontWeight.Bold) },
            text = {
                Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    OutlinedTextField(value = find, onValueChange = { find = it }, singleLine = true, label = { Text("Find") }, modifier = Modifier.fillMaxWidth())
                    OutlinedTextField(value = replace, onValueChange = { replace = it }, singleLine = true, label = { Text("Speak As / Replace With") }, modifier = Modifier.fillMaxWidth())
                }
            },
            confirmButton = {
                Button(
                    onClick = {
                        if (find.isNotBlank()) {
                            if (current == null) onAddGlossaryRule(find, replace)
                            else onUpdateGlossaryRule(current, find, replace)
                            showAddRuleDialog = false
                            editingRule = null
                        }
                    },
                    colors = ButtonDefaults.buttonColors(containerColor = AccentOrange, contentColor = Color.White)
                ) { Text("Save") }
            },
            dismissButton = {
                TextButton(onClick = { showAddRuleDialog = false; editingRule = null }) { Text("Cancel", color = TextSecondary) }
            }
        )
    }

    // Bulk Rules Import Dialog
    if (showBulkRulesDialog) {
        var bulkInput by remember { mutableStateOf("") }
        AlertDialog(
            onDismissRequest = { showBulkRulesDialog = false },
            containerColor = DeepSurface,
            title = { Text("Bulk Import Rules", color = TextPrimary, fontWeight = FontWeight.Bold) },
            text = {
                Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    Text(
                        "One rule per line using ->, =>, or = (e.g. प्रणाली -> सिस्टम), or paste JSON.",
                        color = TextSecondary,
                        fontSize = 11.5.sp
                    )
                    OutlinedTextField(
                        value = bulkInput,
                        onValueChange = { bulkInput = it },
                        label = { Text("Rules") },
                        minLines = 5,
                        maxLines = 9,
                        modifier = Modifier.fillMaxWidth()
                    )
                }
            },
            confirmButton = {
                Button(
                    onClick = {
                        val added = onImportBulkRules(bulkInput)
                        if (added == 0) onCopyToast("No valid rules found")
                        showBulkRulesDialog = false
                    },
                    colors = ButtonDefaults.buttonColors(containerColor = AccentOrange, contentColor = Color.White)
                ) { Text("Import") }
            },
            dismissButton = {
                TextButton(onClick = { showBulkRulesDialog = false }) { Text("Cancel", color = TextSecondary) }
            }
        )
    }

    // Async Term / Rule Matches Preview Dialog
    activeMatchTitle?.let { title ->
        AlertDialog(
            onDismissRequest = { activeMatchTitle = null },
            containerColor = DeepSurface,
            title = {
                Column {
                    Text("Matches in Novel", color = TextPrimary, fontWeight = FontWeight.Bold, fontSize = 17.sp)
                    Text(
                        if (isSearchingMatches) "Searching chapters..."
                        else "$title • ${activeMatches.size}${if (activeMatches.size >= 60) "+" else ""} hits",
                        color = AccentAmber,
                        fontSize = 12.sp
                    )
                }
            },
            text = {
                when {
                    isSearchingMatches -> {
                        Box(modifier = Modifier.fillMaxWidth().padding(28.dp), contentAlignment = Alignment.Center) {
                            CircularProgressIndicator(color = AccentAmber, modifier = Modifier.size(28.dp))
                        }
                    }
                    activeMatches.isEmpty() -> {
                        Text("No occurrences found in the loaded chapters of this novel.", color = TextSecondary, fontSize = 13.sp)
                    }
                    else -> {
                        LazyColumn(
                            modifier = Modifier.heightIn(max = 320.dp),
                            verticalArrangement = Arrangement.spacedBy(8.dp)
                        ) {
                            itemsIndexed(activeMatches, key = { idx, m -> "${m.chapterId}_${m.lineIndex}_$idx" }) { _, m ->
                                Surface(
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .clickable {
                                            onJumpToMatch(m.chapterId, m.lineIndex)
                                            activeMatchTitle = null
                                            onDismiss()
                                        },
                                    shape = RoundedCornerShape(12.dp),
                                    color = CardSurface
                                ) {
                                    Column(modifier = Modifier.padding(10.dp), verticalArrangement = Arrangement.spacedBy(3.dp)) {
                                        Text("Ep ${m.chapterNumber} • Line ${m.lineIndex + 1} [${m.roleCode}]", color = AccentAmber, fontSize = 11.sp, fontWeight = FontWeight.Bold)
                                        Text(m.text, color = TextPrimary, fontSize = 12.5.sp, maxLines = 2, overflow = TextOverflow.Ellipsis)
                                    }
                                }
                            }
                        }
                    }
                }
            },
            confirmButton = {
                TextButton(onClick = { activeMatchTitle = null }) { Text("Close", color = Color.White) }
            }
        )
    }
}

@Composable
private fun LoreGlossaryTab(
    entries: List<GlossaryEntry>,
    search: String,
    onSearchChange: (String) -> Unit,
    categoryFilter: GlossaryCategory?,
    onCategoryChange: (GlossaryCategory?) -> Unit,
    browseAll: Boolean,
    onBrowseAllChange: (Boolean) -> Unit,
    sortOrder: GlossarySortOrder,
    onCycleSort: () -> Unit,
    compactView: Boolean,
    onToggleCompact: () -> Unit,
    onAutoCategorize: () -> Unit,
    onAddClick: () -> Unit,
    onImportClick: () -> Unit,
    onExportClick: () -> Unit,
    onEditEntry: (GlossaryEntry) -> Unit,
    onDeleteEntry: (GlossaryEntry) -> Unit,
    onFindInNovel: (GlossaryEntry) -> Unit,
    onAddToTtsRules: (GlossaryEntry) -> Unit
) {
    // Compute category counts off the UI thread once per entries change
    val categoryCounts by produceState(initialValue = emptyMap<GlossaryCategory, Int>(), key1 = entries) {
        value = withContext(Dispatchers.Default) {
            val counts = mutableMapOf<GlossaryCategory, Int>()
            for (e in entries) counts[e.category] = (counts[e.category] ?: 0) + 1
            counts
        }
    }

    // Debounced async filtering + sorting — keeps typing silky smooth even with 5,000+ terms
    var debouncedQuery by remember { mutableStateOf(search) }
    LaunchedEffect(search) {
        if (search.isEmpty()) debouncedQuery = ""
        else {
            delay(160L)
            debouncedQuery = search
        }
    }

    var pageLimit by remember(debouncedQuery, categoryFilter, sortOrder) { mutableIntStateOf(80) }

    val filtered by produceState(
        initialValue = emptyList<GlossaryEntry>(),
        key1 = entries, key2 = debouncedQuery, key3 = categoryFilter to sortOrder
    ) {
        value = withContext(Dispatchers.Default) {
            val q = debouncedQuery.trim()
            val matched = entries.filter { e ->
                val catOk = categoryFilter == null || e.category == categoryFilter
                val qOk = q.isEmpty() ||
                    e.term.contains(q, ignoreCase = true) ||
                    e.alias.contains(q, ignoreCase = true) ||
                    e.description.contains(q, ignoreCase = true) ||
                    e.pronunciation.contains(q, ignoreCase = true)
                catOk && qOk
            }
            when (sortOrder) {
                GlossarySortOrder.AZ -> matched.sortedBy { it.term.lowercase() }
                GlossarySortOrder.CATEGORY -> matched.sortedWith(compareBy({ it.category.ordinal }, { it.term.lowercase() }))
                GlossarySortOrder.RECENT -> matched
            }
        }
    }

    val showCategoryHome = !browseAll && categoryFilter == null && search.isBlank() && entries.isNotEmpty()

    Column(modifier = Modifier.fillMaxSize(), verticalArrangement = Arrangement.spacedBy(10.dp)) {
        OutlinedTextField(
            value = search,
            onValueChange = onSearchChange,
            modifier = Modifier.fillMaxWidth().height(50.dp),
            singleLine = true,
            placeholder = { Text("Search ${entries.size} terms, aliases, lore...", color = TextMuted, fontSize = 13.sp) },
            leadingIcon = { Icon(Icons.Rounded.Search, contentDescription = null, tint = TextMuted, modifier = Modifier.size(18.dp)) },
            trailingIcon = if (search.isNotEmpty()) {
                {
                    IconButton(onClick = { onSearchChange("") }) {
                        Icon(Icons.Rounded.Clear, contentDescription = "Clear", tint = TextMuted, modifier = Modifier.size(16.dp))
                    }
                }
            } else null,
            shape = RoundedCornerShape(50),
            colors = OutlinedTextFieldDefaults.colors(
                focusedBorderColor = AccentAmber.copy(alpha = 0.7f),
                unfocusedBorderColor = GlassStroke,
                focusedContainerColor = CardSurface,
                unfocusedContainerColor = CardSurface
            )
        )

        // Action row
        Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(6.dp)) {
            Button(
                onClick = onAddClick,
                modifier = Modifier.weight(1f).height(38.dp),
                shape = RoundedCornerShape(12.dp),
                colors = ButtonDefaults.buttonColors(containerColor = AccentOrange, contentColor = Color.White),
                contentPadding = PaddingValues(horizontal = 8.dp)
            ) {
                Icon(Icons.Rounded.Add, contentDescription = null, modifier = Modifier.size(15.dp))
                Spacer(Modifier.width(4.dp))
                Text("Add", fontSize = 11.5.sp, fontWeight = FontWeight.Bold)
            }
            FilledTonalButton(
                onClick = onAutoCategorize,
                modifier = Modifier.weight(1.25f).height(38.dp),
                shape = RoundedCornerShape(12.dp),
                colors = ButtonDefaults.filledTonalButtonColors(containerColor = CardElevated, contentColor = AccentAmber),
                contentPadding = PaddingValues(horizontal = 8.dp)
            ) {
                Icon(Icons.Rounded.Category, contentDescription = null, modifier = Modifier.size(14.dp))
                Spacer(Modifier.width(4.dp))
                Text("Auto-Sort", fontSize = 11.5.sp)
            }
            IconButton(
                onClick = onImportClick,
                modifier = Modifier.size(38.dp).clip(RoundedCornerShape(12.dp)).background(CardSurface)
            ) {
                Icon(Icons.Rounded.FileUpload, contentDescription = "Import JSON", tint = AccentAmber, modifier = Modifier.size(18.dp))
            }
            IconButton(
                onClick = onExportClick,
                modifier = Modifier.size(38.dp).clip(RoundedCornerShape(12.dp)).background(CardSurface)
            ) {
                Icon(Icons.Rounded.ContentCopy, contentDescription = "Copy JSON", tint = TextSecondary, modifier = Modifier.size(17.dp))
            }
        }

        if (entries.isEmpty()) {
            Surface(shape = RoundedCornerShape(16.dp), color = CardSurface, modifier = Modifier.fillMaxWidth()) {
                Column(
                    modifier = Modifier.padding(24.dp),
                    horizontalAlignment = Alignment.CenterHorizontally,
                    verticalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    Icon(Icons.AutoMirrored.Rounded.MenuBook, contentDescription = null, tint = AccentAmber.copy(alpha = 0.7f), modifier = Modifier.size(34.dp))
                    Text("No glossary entries yet", fontWeight = FontWeight.Bold, color = TextPrimary)
                    Text(
                        "Add characters, cultivation ranks, places, items, and lore notes for this novel — or bundle a glossary.json inside its .zip pack.",
                        color = TextSecondary,
                        fontSize = 12.sp
                    )
                }
            }
        } else if (showCategoryHome) {
            // Fast, clean per-novel Category Dashboard (great for 2,000+ terms!)
            LazyColumn(
                modifier = Modifier.weight(1f).fillMaxWidth(),
                verticalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                item {
                    val cats = GlossaryCategory.entries
                    Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                        cats.chunked(2).forEach { pair ->
                            Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                                pair.forEach { cat ->
                                    val count = categoryCounts[cat] ?: 0
                                    val color = glossaryCategoryColor(cat)
                                    Surface(
                                        modifier = Modifier
                                            .weight(1f)
                                            .clickable { onCategoryChange(cat) },
                                        shape = RoundedCornerShape(16.dp),
                                        color = CardSurface,
                                        border = BorderStroke(0.75.dp, if (count > 0) color.copy(alpha = 0.4f) else GlassStroke)
                                    ) {
                                        Column(
                                            modifier = Modifier.padding(14.dp),
                                            verticalArrangement = Arrangement.spacedBy(8.dp)
                                        ) {
                                            Box(
                                                modifier = Modifier
                                                    .size(34.dp)
                                                    .clip(RoundedCornerShape(10.dp))
                                                    .background(color.copy(alpha = 0.16f)),
                                                contentAlignment = Alignment.Center
                                            ) {
                                                Icon(glossaryCategoryIcon(cat), contentDescription = null, tint = color, modifier = Modifier.size(19.dp))
                                            }
                                            Text(cat.label, color = TextPrimary, fontSize = 14.sp, fontWeight = FontWeight.Bold)
                                            Text("$count term${if (count == 1) "" else "s"}", color = if (count > 0) color else TextMuted, fontSize = 11.5.sp, fontWeight = FontWeight.SemiBold)
                                        }
                                    }
                                }
                            }
                        }
                    }
                }
                item {
                    Surface(
                        modifier = Modifier.fillMaxWidth().clickable { onBrowseAllChange(true) },
                        shape = RoundedCornerShape(16.dp),
                        color = CardElevated,
                        border = BorderStroke(0.75.dp, AccentAmber.copy(alpha = 0.35f))
                    ) {
                        Row(
                            modifier = Modifier.padding(14.dp),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.SpaceBetween
                        ) {
                            Column {
                                Text("Browse All Terms", color = TextPrimary, fontSize = 14.sp, fontWeight = FontWeight.Bold)
                                Text("${entries.size} entries • sorted by ${sortOrder.label}", color = TextSecondary, fontSize = 11.5.sp)
                            }
                            Icon(Icons.Rounded.ChevronRight, contentDescription = null, tint = AccentAmber)
                        }
                    }
                }
            }
        } else {
            // Filtered list view with Back-to-Categories + Sort + Compact toggle
            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(6.dp)
            ) {
                Surface(
                    shape = RoundedCornerShape(50),
                    color = CardSurface,
                    border = BorderStroke(0.5.dp, GlassStroke),
                    modifier = Modifier.clickable {
                        onCategoryChange(null)
                        onBrowseAllChange(false)
                        onSearchChange("")
                    }
                ) {
                    Row(
                        modifier = Modifier.padding(horizontal = 10.dp, vertical = 5.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(4.dp)
                    ) {
                        Icon(Icons.AutoMirrored.Rounded.ArrowBack, contentDescription = "Categories", tint = AccentAmber, modifier = Modifier.size(14.dp))
                        Text("Categories", color = TextPrimary, fontSize = 11.sp)
                    }
                }
                Spacer(Modifier.weight(1f))
                Text(
                    "⇄ ${sortOrder.label}",
                    color = AccentAmber,
                    fontSize = 11.sp,
                    fontWeight = FontWeight.SemiBold,
                    modifier = Modifier.clickable { onCycleSort() }.padding(horizontal = 6.dp, vertical = 4.dp)
                )
                IconButton(onClick = onToggleCompact, modifier = Modifier.size(28.dp)) {
                    Icon(
                        if (compactView) Icons.Rounded.ViewAgenda else Icons.Rounded.ViewHeadline,
                        contentDescription = "Toggle Compact View",
                        tint = TextSecondary,
                        modifier = Modifier.size(18.dp)
                    )
                }
            }

            Row(
                modifier = Modifier.fillMaxWidth().horizontalScroll(rememberScrollState()),
                horizontalArrangement = Arrangement.spacedBy(6.dp)
            ) {
                FilterChip(
                    selected = categoryFilter == null,
                    onClick = { onCategoryChange(null) },
                    label = { Text("All (${entries.size})", fontSize = 11.sp) }
                )
                GlossaryCategory.entries.forEach { cat ->
                    val cnt = categoryCounts[cat] ?: 0
                    if (cnt > 0 || categoryFilter == cat) {
                        FilterChip(
                            selected = categoryFilter == cat,
                            onClick = { onCategoryChange(if (categoryFilter == cat) null else cat) },
                            label = { Text("${cat.label} ($cnt)", fontSize = 11.sp) }
                        )
                    }
                }
            }

            if (filtered.isEmpty()) {
                Surface(shape = RoundedCornerShape(14.dp), color = CardSurface, modifier = Modifier.fillMaxWidth()) {
                    Text("No matching glossary terms.", color = TextMuted, fontSize = 12.5.sp, modifier = Modifier.padding(18.dp))
                }
            } else {
                val visibleSlice = filtered.take(pageLimit)
                LazyColumn(
                    modifier = Modifier.weight(1f).fillMaxWidth(),
                    verticalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    itemsIndexed(visibleSlice, key = { idx, e -> "${e.id}_$idx" }) { _, entry ->
                        val badgeColor = glossaryCategoryColor(entry.category)
                        Surface(
                            shape = RoundedCornerShape(14.dp),
                            color = CardSurface,
                            border = BorderStroke(0.75.dp, GlassStroke),
                            modifier = Modifier.fillMaxWidth().clickable { onEditEntry(entry) }
                        ) {
                            Column(
                                modifier = Modifier.padding(horizontal = 12.dp, vertical = if (compactView) 9.dp else 13.dp),
                                verticalArrangement = Arrangement.spacedBy(if (compactView) 3.dp else 6.dp)
                            ) {
                                Row(
                                    modifier = Modifier.fillMaxWidth(),
                                    horizontalArrangement = Arrangement.SpaceBetween,
                                    verticalAlignment = Alignment.CenterVertically
                                ) {
                                    Row(
                                        modifier = Modifier.weight(1f),
                                        verticalAlignment = Alignment.CenterVertically,
                                        horizontalArrangement = Arrangement.spacedBy(6.dp)
                                    ) {
                                        Surface(
                                            shape = RoundedCornerShape(6.dp),
                                            color = badgeColor.copy(alpha = 0.16f)
                                        ) {
                                            Text(
                                                entry.category.label.uppercase(),
                                                color = badgeColor,
                                                fontSize = 9.sp,
                                                fontWeight = FontWeight.Bold,
                                                modifier = Modifier.padding(horizontal = 5.dp, vertical = 1.5.dp)
                                            )
                                        }
                                        Text(entry.term, color = TextPrimary, fontSize = 14.sp, fontWeight = FontWeight.Bold, maxLines = 1, overflow = TextOverflow.Ellipsis)
                                    }
                                    Row {
                                        IconButton(onClick = { onFindInNovel(entry) }, modifier = Modifier.size(26.dp)) {
                                            Icon(Icons.Rounded.TravelExplore, contentDescription = "Find in novel", tint = AccentAmber, modifier = Modifier.size(16.dp))
                                        }
                                        IconButton(onClick = { onDeleteEntry(entry) }, modifier = Modifier.size(26.dp)) {
                                            Icon(Icons.Rounded.DeleteOutline, contentDescription = "Delete", tint = TextMuted, modifier = Modifier.size(15.dp))
                                        }
                                    }
                                }
                                if (entry.alias.isNotBlank()) {
                                    Text(entry.alias, color = AccentAmber, fontSize = 12.sp, maxLines = if (compactView) 1 else 2, overflow = TextOverflow.Ellipsis)
                                }
                                if (!compactView && entry.pronunciation.isNotBlank()) {
                                    Text("TTS: ${entry.pronunciation}", color = MoodCalm, fontSize = 11.5.sp)
                                }
                                if (entry.description.isNotBlank()) {
                                    Text(entry.description, color = TextSecondary, fontSize = 12.sp, lineHeight = 17.sp, maxLines = if (compactView) 2 else 6, overflow = TextOverflow.Ellipsis)
                                }
                                if (!compactView && (entry.pronunciation.isNotBlank() || entry.alias.isNotBlank())) {
                                    AssistChip(
                                        onClick = { onAddToTtsRules(entry) },
                                        label = { Text("+ Add TTS Rule", fontSize = 11.sp) },
                                        leadingIcon = { Icon(Icons.Rounded.RecordVoiceOver, contentDescription = null, modifier = Modifier.size(14.dp)) }
                                    )
                                }
                            }
                        }
                    }

                    if (filtered.size > pageLimit) {
                        item {
                            OutlinedButton(
                                onClick = { pageLimit += 100 },
                                modifier = Modifier.fillMaxWidth().padding(vertical = 6.dp),
                                shape = RoundedCornerShape(14.dp),
                                border = BorderStroke(1.dp, AccentAmber.copy(alpha = 0.5f))
                            ) {
                                Text("Showing ${visibleSlice.size} of ${filtered.size} — Load 100 more", color = AccentAmber, fontSize = 12.sp, fontWeight = FontWeight.Bold)
                            }
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun TtsRulesTab(
    rules: List<GlossaryRule>,
    ruleHits: Map<String, Int>,
    applyLive: Boolean,
    onApplyLiveChange: (Boolean) -> Unit,
    search: String,
    onSearchChange: (String) -> Unit,
    onAddClick: () -> Unit,
    onEditRule: (GlossaryRule) -> Unit,
    onRemoveRule: (GlossaryRule) -> Unit,
    onResetDefaults: () -> Unit,
    onBulkImportClick: () -> Unit,
    onExportClick: () -> Unit,
    onPreviewMatches: (GlossaryRule) -> Unit
) {
    val filtered = remember(rules, search) {
        val q = search.trim()
        rules.filter { q.isEmpty() || it.find.contains(q, true) || it.replace.contains(q, true) }
    }

    Column(modifier = Modifier.fillMaxSize(), verticalArrangement = Arrangement.spacedBy(10.dp)) {
        Surface(
            shape = RoundedCornerShape(14.dp),
            color = CardSurface,
            border = BorderStroke(0.75.dp, GlassStroke),
            modifier = Modifier.fillMaxWidth()
        ) {
            Row(
                modifier = Modifier.padding(horizontal = 14.dp, vertical = 10.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.SpaceBetween
            ) {
                Column(modifier = Modifier.weight(1f).padding(end = 8.dp)) {
                    Text("Live TTS Replacement (Per Novel)", fontWeight = FontWeight.Bold, fontSize = 13.sp, color = TextPrimary)
                    Text("Applies only to this novel during playback without altering chapter JSON.", fontSize = 11.sp, color = TextSecondary)
                }
                Switch(checked = applyLive, onCheckedChange = onApplyLiveChange)
            }
        }

        OutlinedTextField(
            value = search,
            onValueChange = onSearchChange,
            modifier = Modifier.fillMaxWidth().height(50.dp),
            singleLine = true,
            placeholder = { Text("Filter find/replace rules...", color = TextMuted, fontSize = 13.sp) },
            leadingIcon = { Icon(Icons.Rounded.Search, contentDescription = null, tint = TextMuted, modifier = Modifier.size(18.dp)) },
            shape = RoundedCornerShape(50),
            colors = OutlinedTextFieldDefaults.colors(
                focusedBorderColor = AccentAmber.copy(alpha = 0.7f),
                unfocusedBorderColor = GlassStroke,
                focusedContainerColor = CardSurface,
                unfocusedContainerColor = CardSurface
            )
        )

        Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            Button(
                onClick = onAddClick,
                modifier = Modifier.weight(1f).height(40.dp),
                shape = RoundedCornerShape(12.dp),
                colors = ButtonDefaults.buttonColors(containerColor = AccentOrange, contentColor = Color.White),
                contentPadding = PaddingValues(horizontal = 8.dp)
            ) {
                Icon(Icons.Rounded.Add, contentDescription = null, modifier = Modifier.size(16.dp))
                Spacer(Modifier.width(4.dp))
                Text("Add Rule", fontSize = 12.sp, fontWeight = FontWeight.Bold)
            }
            FilledTonalButton(
                onClick = onBulkImportClick,
                modifier = Modifier.weight(1f).height(40.dp),
                shape = RoundedCornerShape(12.dp),
                colors = ButtonDefaults.filledTonalButtonColors(containerColor = CardElevated, contentColor = AccentAmber),
                contentPadding = PaddingValues(horizontal = 8.dp)
            ) {
                Text("Bulk Import", fontSize = 12.sp)
            }
            IconButton(
                onClick = onExportClick,
                modifier = Modifier.size(40.dp).clip(RoundedCornerShape(12.dp)).background(CardSurface)
            ) {
                Icon(Icons.Rounded.ContentCopy, contentDescription = "Copy Rules", tint = TextSecondary, modifier = Modifier.size(18.dp))
            }
            IconButton(
                onClick = onResetDefaults,
                modifier = Modifier.size(40.dp).clip(RoundedCornerShape(12.dp)).background(CardSurface)
            ) {
                Icon(Icons.Rounded.RestartAlt, contentDescription = "Reset Defaults", tint = TextSecondary, modifier = Modifier.size(18.dp))
            }
        }

        if (filtered.isEmpty()) {
            Surface(shape = RoundedCornerShape(14.dp), color = CardSurface, modifier = Modifier.fillMaxWidth()) {
                Text("No rules match your filter.", color = TextMuted, fontSize = 12.5.sp, modifier = Modifier.padding(18.dp))
            }
        } else {
            LazyColumn(
                modifier = Modifier.weight(1f).fillMaxWidth(),
                verticalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                itemsIndexed(filtered, key = { idx, r -> "${r.find}_${r.replace}_$idx" }) { _, rule ->
                    val hits = ruleHits[rule.find] ?: 0
                    Surface(
                        shape = RoundedCornerShape(14.dp),
                        color = CardSurface,
                        border = BorderStroke(0.75.dp, GlassStroke),
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        Row(
                            modifier = Modifier.padding(horizontal = 12.dp, vertical = 10.dp),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(8.dp)
                        ) {
                            Column(modifier = Modifier.weight(1f).clickable { onPreviewMatches(rule) }, verticalArrangement = Arrangement.spacedBy(2.dp)) {
                                Text("${rule.find}  →  ${rule.replace}", color = TextPrimary, fontSize = 13.sp, fontWeight = FontWeight.Medium)
                                Text(
                                    if (hits > 0) "$hits hit${if (hits == 1) "" else "s"} • tap to preview" else "tap to search in novel",
                                    color = if (hits > 0) AccentAmber else TextMuted,
                                    fontSize = 11.sp
                                )
                            }
                            IconButton(onClick = { onEditRule(rule) }, modifier = Modifier.size(28.dp)) {
                                Icon(Icons.Rounded.Edit, contentDescription = "Edit", tint = TextSecondary, modifier = Modifier.size(16.dp))
                            }
                            IconButton(onClick = { onRemoveRule(rule) }, modifier = Modifier.size(28.dp)) {
                                Icon(Icons.Rounded.Close, contentDescription = "Remove", tint = TextMuted, modifier = Modifier.size(16.dp))
                            }
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun AuditFixTab(
    state: PlayerUiState,
    onScanAlbum: () -> Unit,
    onFixAlbum: () -> Unit,
    onAddChaptersClick: () -> Unit
) {
    Column(
        modifier = Modifier.fillMaxSize().verticalScroll(rememberScrollState()),
        verticalArrangement = Arrangement.spacedBy(12.dp)
    ) {
        Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(10.dp)) {
            FilledTonalButton(
                onClick = onScanAlbum,
                modifier = Modifier.weight(1f).height(44.dp),
                shape = RoundedCornerShape(14.dp),
                colors = ButtonDefaults.filledTonalButtonColors(containerColor = CardElevated, contentColor = AccentAmber)
            ) {
                Icon(Icons.Rounded.Search, contentDescription = null, modifier = Modifier.size(18.dp))
                Spacer(Modifier.width(6.dp))
                Text("Scan Chapters")
            }
            Button(
                onClick = onFixAlbum,
                modifier = Modifier.weight(1f).height(44.dp),
                shape = RoundedCornerShape(14.dp),
                colors = ButtonDefaults.buttonColors(containerColor = AccentOrange, contentColor = Color.White)
            ) {
                Icon(Icons.Rounded.AutoFixHigh, contentDescription = null, modifier = Modifier.size(18.dp))
                Spacer(Modifier.width(6.dp))
                Text("Fix All", fontWeight = FontWeight.Bold)
            }
        }

        state.auditReport?.let { rep ->
            Surface(shape = RoundedCornerShape(16.dp), color = CardSurface, border = BorderStroke(0.75.dp, GlassStroke), modifier = Modifier.fillMaxWidth()) {
                Column(modifier = Modifier.padding(14.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
                    Text("Scanned ${rep.chaptersScanned} chapter(s)", fontWeight = FontWeight.Bold, color = AccentAmber, fontSize = 14.sp)
                    Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        AuditStatChip("Empty Segs", rep.emptySegments, Modifier.weight(1f))
                        AuditStatChip("Untagged", rep.untaggedDialogueLines, Modifier.weight(1f))
                    }
                    Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        AuditStatChip("Missing BGM", rep.missingBgmFields, Modifier.weight(1f))
                        AuditStatChip("Stray CJK", rep.strayCjkChars, Modifier.weight(1f))
                    }
                    AuditStatChip("Glossary Rule Hits", rep.glossaryHits, Modifier.fillMaxWidth())
                    rep.lastFixSummary?.let {
                        Surface(shape = RoundedCornerShape(10.dp), color = SuccessGreen.copy(alpha = 0.14f)) {
                            Text(it, color = SuccessGreen, fontSize = 12.sp, fontWeight = FontWeight.SemiBold, modifier = Modifier.padding(10.dp))
                        }
                    }
                    if (rep.sampleNotes.isNotEmpty()) {
                        Text("Sample notes:", color = TextSecondary, fontSize = 11.5.sp, fontWeight = FontWeight.Bold)
                        rep.sampleNotes.forEach { note ->
                            Text("• $note", color = TextMuted, fontSize = 11.sp)
                        }
                    }
                }
            }
        } ?: Surface(shape = RoundedCornerShape(16.dp), color = CardSurface, modifier = Modifier.fillMaxWidth()) {
            Text("Tap Scan Chapters to check for empty segments, untagged dialogue, missing BGM moods, CJK leftovers, and glossary hits.", color = TextSecondary, fontSize = 12.5.sp, modifier = Modifier.padding(16.dp))
        }

        Surface(shape = RoundedCornerShape(16.dp), color = CardSurface, border = BorderStroke(0.75.dp, GlassStroke), modifier = Modifier.fillMaxWidth()) {
            Column(modifier = Modifier.padding(14.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                Text("Pack Format Guide", style = MaterialTheme.typography.titleMedium)
                Text(
                    "• Chapters: ch_242.json, ch_243.json.\n" +
                        "• Glossary: glossary.json (array of {term, alias, category, description, pronunciation}).\n" +
                        "• Per-novel rules: tts_rules.json (optional inside .zip).\n" +
                        "• Audio: bgm/<mood>/*.mp3 and sfx/*.wav.",
                    style = MaterialTheme.typography.bodyMedium,
                    color = TextSecondary,
                    fontSize = 12.sp
                )
                Button(
                    onClick = onAddChaptersClick,
                    modifier = Modifier.fillMaxWidth(),
                    shape = RoundedCornerShape(12.dp),
                    colors = ButtonDefaults.buttonColors(containerColor = CardElevated, contentColor = AccentAmber)
                ) {
                    Icon(Icons.Rounded.UploadFile, contentDescription = null, modifier = Modifier.size(18.dp))
                    Spacer(Modifier.width(6.dp))
                    Text("Import Chapters / glossary.json", fontWeight = FontWeight.Bold)
                }
            }
        }
    }
}

@Composable
private fun AuditStatChip(label: String, count: Int, modifier: Modifier = Modifier) {
    val color = if (count == 0) SuccessGreen else MoodBattle
    Surface(
        modifier = modifier,
        shape = RoundedCornerShape(12.dp),
        color = color.copy(alpha = 0.12f),
        border = BorderStroke(0.5.dp, color.copy(alpha = 0.35f))
    ) {
        Row(
            modifier = Modifier.padding(horizontal = 10.dp, vertical = 8.dp),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically
        ) {
            Text(label, color = TextSecondary, fontSize = 11.5.sp)
            Text("$count", color = color, fontSize = 13.sp, fontWeight = FontWeight.ExtraBold)
        }
    }
}

private fun glossaryCategoryColor(cat: GlossaryCategory): Color = when (cat) {
    GlossaryCategory.CHARACTER -> CatCharacter
    GlossaryCategory.PLACE -> CatPlace
    GlossaryCategory.CULTIVATION -> CatCultivation
    GlossaryCategory.TERM -> CatTerm
    GlossaryCategory.ITEM -> CatItem
    GlossaryCategory.OTHER -> CatOther
}

private fun glossaryCategoryIcon(cat: GlossaryCategory): ImageVector = when (cat) {
    GlossaryCategory.CHARACTER -> Icons.Rounded.Person
    GlossaryCategory.PLACE -> Icons.Rounded.Place
    GlossaryCategory.CULTIVATION -> Icons.Rounded.AutoAwesome
    GlossaryCategory.TERM -> Icons.AutoMirrored.Rounded.MenuBook
    GlossaryCategory.ITEM -> Icons.Rounded.Inventory2
    GlossaryCategory.OTHER -> Icons.Rounded.Label
}
