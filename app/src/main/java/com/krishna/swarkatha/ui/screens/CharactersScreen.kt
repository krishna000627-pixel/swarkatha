package com.krishna.swarkatha.ui.screens

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.ArrowBack
import androidx.compose.material.icons.rounded.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.krishna.swarkatha.data.CharacterProfile
import com.krishna.swarkatha.data.GlossaryCategory
import com.krishna.swarkatha.data.GlossaryMatch
import com.krishna.swarkatha.data.PlayerUiState
import com.krishna.swarkatha.ui.theme.*
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.delay
import kotlinx.coroutines.withContext

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun CharactersScreen(
    state: PlayerUiState,
    onBack: () -> Unit,
    onImportCharacters: () -> Unit,
    onTogglePin: (String) -> Unit,
    onRemoveCharacter: (CharacterProfile) -> Unit,
    onFindTermMatchesAsync: (query: String, alias: String, onResult: (List<GlossaryMatch>) -> Unit) -> Unit,
    onJumpToMatch: (chapterId: String, lineIndex: Int) -> Unit
) {
    var search by remember { mutableStateOf("") }
    var debouncedSearch by remember { mutableStateOf("") }
    var roleFilter by remember { mutableStateOf("All") }
    var compactView by remember { mutableStateOf(true) }
    var sortAlpha by remember { mutableStateOf(false) }
    var includeGlossaryChars by remember { mutableStateOf(false) }
    var selectedCharacter by remember { mutableStateOf<CharacterProfile?>(null) }
    var confirmDelete by remember { mutableStateOf<CharacterProfile?>(null) }

    // Async Find-in-Novel modal state
    var matchTitle by remember { mutableStateOf<String?>(null) }
    var matches by remember { mutableStateOf<List<GlossaryMatch>>(emptyList()) }
    var isSearchingMatches by remember { mutableStateOf(false) }

    LaunchedEffect(search) {
        if (search.isEmpty()) debouncedSearch = ""
        else {
            delay(150L)
            debouncedSearch = search
        }
    }

    var pageLimit by remember(debouncedSearch, roleFilter, sortAlpha, includeGlossaryChars) {
        mutableIntStateOf(80)
    }

    val glossaryCharCount by produceState(initialValue = 0, key1 = state.glossaryEntries) {
        value = withContext(Dispatchers.Default) {
            state.glossaryEntries.count { it.category == GlossaryCategory.CHARACTER }
        }
    }

    val sourceCharacters by produceState(
        initialValue = state.characters,
        key1 = state.characters,
        key2 = state.glossaryEntries,
        key3 = includeGlossaryChars
    ) {
        value = withContext(Dispatchers.Default) {
            if (!includeGlossaryChars) state.characters
            else {
                val existingNames = state.characters.map { it.name.lowercase() }.toHashSet()
                val extras = state.glossaryEntries
                    .filter { it.category == GlossaryCategory.CHARACTER && !existingNames.contains(it.term.lowercase()) }
                    .map { e ->
                        CharacterProfile(
                            id = "gchar_${e.id}",
                            name = e.term,
                            alias = e.alias,
                            role = "Glossary",
                            description = e.description
                        )
                    }
                state.characters + extras
            }
        }
    }

    val availableRoles by produceState(initialValue = emptyList<String>(), key1 = sourceCharacters) {
        value = withContext(Dispatchers.Default) {
            sourceCharacters.map { it.role.trim() }
                .filter { it.isNotBlank() }
                .groupingBy { it }
                .eachCount()
                .entries
                .sortedByDescending { it.value }
                .map { it.key }
                .take(8)
        }
    }

    val pinnedCount by produceState(initialValue = 0, key1 = sourceCharacters, key2 = state.pinnedCharacterIds) {
        value = withContext(Dispatchers.Default) {
            sourceCharacters.count { state.pinnedCharacterIds.contains(it.id) }
        }
    }

    val filtered by produceState(
        initialValue = emptyList<CharacterProfile>(),
        key1 = sourceCharacters,
        key2 = debouncedSearch to roleFilter,
        key3 = state.pinnedCharacterIds to sortAlpha
    ) {
        value = withContext(Dispatchers.Default) {
            val q = debouncedSearch.trim()
            val matched = sourceCharacters.filter { c ->
                val roleOk = when (roleFilter) {
                    "All" -> true
                    "Pinned" -> state.pinnedCharacterIds.contains(c.id)
                    else -> c.role.equals(roleFilter, ignoreCase = true)
                }
                val qOk = q.isEmpty() ||
                    c.name.contains(q, ignoreCase = true) ||
                    c.alias.contains(q, ignoreCase = true) ||
                    c.role.contains(q, ignoreCase = true) ||
                    c.affiliation.contains(q, ignoreCase = true) ||
                    c.cultivation.contains(q, ignoreCase = true) ||
                    c.description.contains(q, ignoreCase = true) ||
                    c.traits.any { it.contains(q, ignoreCase = true) }
                roleOk && qOk
            }
            val sorted = if (sortAlpha) matched.sortedBy { it.name.lowercase() } else matched
            if (state.pinnedCharacterIds.isEmpty()) sorted
            else sorted.sortedByDescending { state.pinnedCharacterIds.contains(it.id) }
        }
    }

    fun launchSearch(c: CharacterProfile) {
        matchTitle = c.name
        matches = emptyList()
        isSearchingMatches = true
        onFindTermMatchesAsync(c.name, c.alias) { res ->
            matches = res
            isSearchingMatches = false
        }
    }

    Column(
        modifier = Modifier
            .fillMaxSize()
            .background(ObsidianBg)
    ) {
        // Top App Bar
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 8.dp, vertical = 10.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(4.dp)
        ) {
            IconButton(onClick = onBack) {
                Icon(Icons.AutoMirrored.Rounded.ArrowBack, contentDescription = "Back", tint = TextPrimary)
            }
            Column(modifier = Modifier.weight(1f)) {
                Text("Characters", color = TextPrimary, fontSize = 20.sp, fontWeight = FontWeight.ExtraBold)
                Text(
                    "${state.selectedAlbum?.title ?: "Active Novel"} • ${sourceCharacters.size} profile${if (sourceCharacters.size == 1) "" else "s"}",
                    color = AccentAmber,
                    fontSize = 11.5.sp,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
            }
            IconButton(onClick = { sortAlpha = !sortAlpha }) {
                Icon(
                    Icons.Rounded.SortByAlpha,
                    contentDescription = "Sort A-Z",
                    tint = if (sortAlpha) AccentAmber else TextSecondary
                )
            }
            IconButton(onClick = { compactView = !compactView }) {
                Icon(
                    if (compactView) Icons.Rounded.ViewAgenda else Icons.Rounded.ViewHeadline,
                    contentDescription = "Toggle Compact View",
                    tint = TextSecondary
                )
            }
            IconButton(onClick = onImportCharacters) {
                Icon(Icons.Rounded.UploadFile, contentDescription = "Import characters.json or ZIP", tint = AccentAmber)
            }
        }

        Column(
            modifier = Modifier
                .weight(1f)
                .fillMaxWidth()
                .padding(horizontal = 16.dp),
            verticalArrangement = Arrangement.spacedBy(10.dp)
        ) {
            if (state.isImporting) {
                LinearProgressIndicator(
                    modifier = Modifier.fillMaxWidth().height(3.dp).clip(RoundedCornerShape(50)),
                    color = AccentAmber,
                    trackColor = Color(0x22FFFFFF)
                )
            }

            if (sourceCharacters.isNotEmpty() || glossaryCharCount > 0) {
                OutlinedTextField(
                    value = search,
                    onValueChange = { search = it },
                    modifier = Modifier.fillMaxWidth().height(50.dp),
                    singleLine = true,
                    placeholder = { Text("Search ${sourceCharacters.size} characters, sects, realms...", color = TextMuted, fontSize = 13.sp) },
                    leadingIcon = { Icon(Icons.Rounded.Search, contentDescription = null, tint = TextMuted, modifier = Modifier.size(18.dp)) },
                    trailingIcon = if (search.isNotEmpty()) {
                        {
                            IconButton(onClick = { search = "" }) {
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
            }

            if (availableRoles.isNotEmpty() || pinnedCount > 0 || glossaryCharCount > 0) {
                Row(
                    modifier = Modifier.fillMaxWidth().horizontalScroll(rememberScrollState()),
                    horizontalArrangement = Arrangement.spacedBy(6.dp)
                ) {
                    FilterChip(
                        selected = roleFilter == "All",
                        onClick = { roleFilter = "All" },
                        label = { Text("All (${sourceCharacters.size})", fontSize = 11.5.sp) }
                    )
                    if (pinnedCount > 0 || roleFilter == "Pinned") {
                        FilterChip(
                            selected = roleFilter == "Pinned",
                            onClick = { roleFilter = "Pinned" },
                            label = { Text("Pinned ($pinnedCount)", fontSize = 11.5.sp) }
                        )
                    }
                    availableRoles.forEach { role ->
                        FilterChip(
                            selected = roleFilter.equals(role, ignoreCase = true),
                            onClick = { roleFilter = if (roleFilter.equals(role, true)) "All" else role },
                            label = { Text(role, fontSize = 11.5.sp) }
                        )
                    }
                    if (glossaryCharCount > 0) {
                        FilterChip(
                            selected = includeGlossaryChars,
                            onClick = { includeGlossaryChars = !includeGlossaryChars },
                            label = { Text("+ Glossary ($glossaryCharCount)", fontSize = 11.5.sp) }
                        )
                    }
                }
            }

            if (sourceCharacters.isEmpty()) {
                Surface(
                    shape = RoundedCornerShape(20.dp),
                    color = CardSurface,
                    border = BorderStroke(0.75.dp, GlassStroke),
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Column(
                        modifier = Modifier.padding(24.dp),
                        horizontalAlignment = Alignment.CenterHorizontally,
                        verticalArrangement = Arrangement.spacedBy(10.dp)
                    ) {
                        Icon(Icons.Rounded.People, contentDescription = null, tint = AccentAmber, modifier = Modifier.size(44.dp))
                        Text("No character profiles yet", color = TextPrimary, fontSize = 17.sp, fontWeight = FontWeight.Bold)
                        Text(
                            "Import a .zip containing characters.json (or cast.json / profiles.json), or pick the .json file directly. Fast text-only viewer built for thousands of characters.",
                            color = TextSecondary,
                            fontSize = 12.5.sp,
                            lineHeight = 18.sp
                        )
                        Button(
                            onClick = onImportCharacters,
                            shape = RoundedCornerShape(14.dp),
                            colors = ButtonDefaults.buttonColors(containerColor = AccentOrange, contentColor = Color.White)
                        ) {
                            Icon(Icons.Rounded.UploadFile, contentDescription = null, modifier = Modifier.size(18.dp))
                            Spacer(Modifier.width(6.dp))
                            Text("Import characters.json / ZIP", fontWeight = FontWeight.Bold)
                        }
                        if (glossaryCharCount > 0) {
                            TextButton(onClick = { includeGlossaryChars = true }) {
                                Text("Show $glossaryCharCount character(s) from Glossary", color = AccentAmber, fontWeight = FontWeight.SemiBold)
                            }
                        }
                    }
                }
            } else if (filtered.isEmpty()) {
                Surface(
                    shape = RoundedCornerShape(16.dp),
                    color = CardSurface,
                    border = BorderStroke(0.75.dp, GlassStroke),
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Column(
                        modifier = Modifier.padding(24.dp),
                        horizontalAlignment = Alignment.CenterHorizontally,
                        verticalArrangement = Arrangement.spacedBy(6.dp)
                    ) {
                        Text("No matching characters", color = TextPrimary, fontWeight = FontWeight.Bold)
                        TextButton(onClick = { search = ""; roleFilter = "All" }) {
                            Text("Clear filters", color = AccentAmber, fontWeight = FontWeight.Bold)
                        }
                    }
                }
            } else {
                val visibleSlice = filtered.take(pageLimit)
                LazyColumn(
                    modifier = Modifier.weight(1f).fillMaxWidth(),
                    contentPadding = PaddingValues(bottom = 28.dp),
                    verticalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    itemsIndexed(visibleSlice, key = { idx, c -> "${c.id}_$idx" }) { _, c ->
                        val isPinned = state.pinnedCharacterIds.contains(c.id)
                        val roleTint = characterRoleColor(c.role)
                        val initials = remember(c.name) {
                            c.name.trim()
                                .split(Regex("\\s+"))
                                .filter { it.isNotEmpty() }
                                .take(2)
                                .joinToString("") { it.first().uppercaseChar().toString() }
                                .ifBlank { "?" }
                        }

                        Surface(
                            shape = RoundedCornerShape(14.dp),
                            color = CardSurface,
                            border = BorderStroke(0.75.dp, if (isPinned) AccentAmber.copy(alpha = 0.45f) else GlassStroke),
                            modifier = Modifier.fillMaxWidth().clickable { selectedCharacter = c }
                        ) {
                            Row(
                                modifier = Modifier.padding(horizontal = 12.dp, vertical = if (compactView) 9.dp else 13.dp),
                                verticalAlignment = Alignment.Top,
                                horizontalArrangement = Arrangement.spacedBy(10.dp)
                            ) {
                                Box(
                                    modifier = Modifier
                                        .size(36.dp)
                                        .clip(CircleShape)
                                        .background(roleTint.copy(alpha = 0.16f)),
                                    contentAlignment = Alignment.Center
                                ) {
                                    Text(initials, color = roleTint, fontSize = 13.sp, fontWeight = FontWeight.ExtraBold)
                                }
                                Column(
                                    modifier = Modifier.weight(1f),
                                    verticalArrangement = Arrangement.spacedBy(2.dp)
                                ) {
                                    Row(
                                        verticalAlignment = Alignment.CenterVertically,
                                        horizontalArrangement = Arrangement.spacedBy(6.dp)
                                    ) {
                                        Text(
                                            c.name,
                                            color = TextPrimary,
                                            fontSize = 14.sp,
                                            fontWeight = FontWeight.Bold,
                                            maxLines = 1,
                                            overflow = TextOverflow.Ellipsis,
                                            modifier = Modifier.weight(1f, fill = false)
                                        )
                                        if (c.role.isNotBlank()) {
                                            Surface(shape = RoundedCornerShape(6.dp), color = roleTint.copy(alpha = 0.16f)) {
                                                Text(
                                                    c.role.uppercase(),
                                                    color = roleTint,
                                                    fontSize = 9.sp,
                                                    fontWeight = FontWeight.Bold,
                                                    maxLines = 1,
                                                    modifier = Modifier.padding(horizontal = 5.dp, vertical = 1.5.dp)
                                                )
                                            }
                                        }
                                    }
                                    if (c.alias.isNotBlank()) {
                                        Text(c.alias, color = AccentAmber, fontSize = 12.sp, maxLines = 1, overflow = TextOverflow.Ellipsis)
                                    }
                                    val meta = listOf(c.cultivation, c.affiliation, c.firstAppearance)
                                        .filter { it.isNotBlank() }
                                        .joinToString(" • ")
                                    if (meta.isNotBlank()) {
                                        Text(meta, color = TextMuted, fontSize = 11.sp, maxLines = 1, overflow = TextOverflow.Ellipsis)
                                    }
                                    if (!compactView && c.description.isNotBlank() && !state.spoilerSafeGlossary) {
                                        Text(
                                            c.description,
                                            color = TextSecondary,
                                            fontSize = 12.sp,
                                            lineHeight = 16.sp,
                                            maxLines = 2,
                                            overflow = TextOverflow.Ellipsis
                                        )
                                    }
                                }
                                IconButton(onClick = { onTogglePin(c.id) }, modifier = Modifier.size(28.dp)) {
                                    Icon(
                                        Icons.Rounded.PushPin,
                                        contentDescription = if (isPinned) "Unpin" else "Pin",
                                        tint = if (isPinned) AccentAmber else TextMuted.copy(alpha = 0.6f),
                                        modifier = Modifier.size(16.dp)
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
                                Text(
                                    "Showing ${visibleSlice.size} of ${filtered.size} — Load 100 more",
                                    color = AccentAmber,
                                    fontSize = 12.sp,
                                    fontWeight = FontWeight.Bold
                                )
                            }
                        }
                    }
                }
            }
        }
    }

    // Text-only Character Detail Sheet
    selectedCharacter?.let { c ->
        val roleTint = characterRoleColor(c.role)
        val isPinned = state.pinnedCharacterIds.contains(c.id)
        val isGlossaryFallback = c.id.startsWith("gchar_")
        var revealedBio by remember(c.id, state.spoilerSafeGlossary) { mutableStateOf(!state.spoilerSafeGlossary) }

        ModalBottomSheet(
            onDismissRequest = { selectedCharacter = null },
            containerColor = DeepSurface,
            contentColor = TextPrimary,
            dragHandle = { BottomSheetDefaults.DragHandle(color = Color(0x44FFFFFF)) }
        ) {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .verticalScroll(rememberScrollState())
                    .padding(horizontal = 20.dp)
                    .padding(bottom = 30.dp),
                verticalArrangement = Arrangement.spacedBy(12.dp)
            ) {
                Row(horizontalArrangement = Arrangement.spacedBy(12.dp), verticalAlignment = Alignment.CenterVertically) {
                    val initials = remember(c.name) {
                        c.name.trim()
                            .split(Regex("\\s+"))
                            .filter { it.isNotEmpty() }
                            .take(2)
                            .joinToString("") { it.first().uppercaseChar().toString() }
                            .ifBlank { "?" }
                    }
                    Box(
                        modifier = Modifier.size(56.dp).clip(CircleShape).background(roleTint.copy(alpha = 0.18f)),
                        contentAlignment = Alignment.Center
                    ) {
                        Text(initials, color = roleTint, fontSize = 20.sp, fontWeight = FontWeight.ExtraBold)
                    }
                    Column(modifier = Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(3.dp)) {
                        Text(c.name, color = TextPrimary, fontSize = 20.sp, fontWeight = FontWeight.ExtraBold)
                        if (c.alias.isNotBlank()) {
                            Text(c.alias, color = AccentAmber, fontSize = 13.5.sp, fontWeight = FontWeight.Medium)
                        }
                        if (c.role.isNotBlank()) {
                            Surface(
                                shape = RoundedCornerShape(50),
                                color = roleTint.copy(alpha = 0.16f),
                                border = BorderStroke(0.6.dp, roleTint.copy(alpha = 0.5f))
                            ) {
                                Text(c.role.uppercase(), color = roleTint, fontSize = 10.sp, fontWeight = FontWeight.Bold, modifier = Modifier.padding(horizontal = 9.dp, vertical = 3.dp))
                            }
                        }
                    }
                }

                val details = listOf(
                    "Affiliation" to c.affiliation,
                    "Cultivation" to c.cultivation,
                    "Age" to c.age,
                    "Gender" to c.gender,
                    "First Seen" to c.firstAppearance
                ).filter { it.second.isNotBlank() }

                if (details.isNotEmpty()) {
                    Surface(shape = RoundedCornerShape(16.dp), color = CardSurface, border = BorderStroke(0.75.dp, GlassStroke), modifier = Modifier.fillMaxWidth()) {
                        Column(modifier = Modifier.padding(14.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                            details.forEach { (label, value) ->
                                Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
                                    Text(label, color = TextMuted, fontSize = 12.5.sp)
                                    Text(value, color = TextPrimary, fontSize = 12.5.sp, fontWeight = FontWeight.SemiBold, maxLines = 1, overflow = TextOverflow.Ellipsis)
                                }
                            }
                        }
                    }
                }

                if (c.traits.isNotEmpty()) {
                    Row(modifier = Modifier.fillMaxWidth().horizontalScroll(rememberScrollState()), horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                        c.traits.forEach { trait ->
                            Surface(
                                shape = RoundedCornerShape(50),
                                color = CardElevated,
                                border = BorderStroke(0.5.dp, GlassStroke)
                            ) {
                                Text(trait, color = AccentAmber, fontSize = 11.5.sp, fontWeight = FontWeight.Medium, modifier = Modifier.padding(horizontal = 10.dp, vertical = 5.dp))
                            }
                        }
                    }
                }

                if (c.description.isNotBlank()) {
                    Surface(shape = RoundedCornerShape(16.dp), color = CardSurface, border = BorderStroke(0.75.dp, GlassStroke), modifier = Modifier.fillMaxWidth()) {
                        if (revealedBio) {
                            Text(
                                c.description,
                                color = TextSecondary,
                                fontSize = 13.5.sp,
                                lineHeight = 20.sp,
                                modifier = Modifier.padding(14.dp)
                            )
                        } else {
                            Row(
                                modifier = Modifier.fillMaxWidth().clickable { revealedBio = true }.padding(14.dp),
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(8.dp)
                            ) {
                                Icon(Icons.Rounded.VisibilityOff, contentDescription = null, tint = AccentAmber, modifier = Modifier.size(18.dp))
                                Text("Spoiler hidden — tap to reveal bio", color = AccentAmber, fontSize = 13.sp, fontWeight = FontWeight.SemiBold)
                            }
                        }
                    }
                }

                Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    Button(
                        onClick = {
                            selectedCharacter = null
                            launchSearch(c)
                        },
                        modifier = Modifier.weight(1f),
                        shape = RoundedCornerShape(12.dp),
                        colors = ButtonDefaults.buttonColors(containerColor = AccentOrange, contentColor = Color.White)
                    ) {
                        Icon(Icons.Rounded.TravelExplore, contentDescription = null, modifier = Modifier.size(17.dp))
                        Spacer(Modifier.width(6.dp))
                        Text("Find in Novel", fontWeight = FontWeight.Bold, fontSize = 12.5.sp)
                    }
                    FilledTonalButton(
                        onClick = { onTogglePin(c.id) },
                        shape = RoundedCornerShape(12.dp),
                        colors = ButtonDefaults.filledTonalButtonColors(containerColor = CardElevated, contentColor = if (isPinned) AccentAmber else TextPrimary)
                    ) {
                        Icon(Icons.Rounded.PushPin, contentDescription = null, modifier = Modifier.size(17.dp))
                    }
                    if (!isGlossaryFallback) {
                        OutlinedButton(
                            onClick = {
                                selectedCharacter = null
                                confirmDelete = c
                            },
                            shape = RoundedCornerShape(12.dp),
                            border = BorderStroke(1.dp, MoodBattle.copy(alpha = 0.45f))
                        ) {
                            Icon(Icons.Rounded.DeleteOutline, contentDescription = "Remove", tint = MoodBattle, modifier = Modifier.size(17.dp))
                        }
                    }
                }
            }
        }
    }

    // Async Find-in-Novel Dialog
    matchTitle?.let { title ->
        AlertDialog(
            onDismissRequest = { matchTitle = null },
            containerColor = DeepSurface,
            title = {
                Column {
                    Text("Appearances", color = TextPrimary, fontWeight = FontWeight.Bold, fontSize = 17.sp)
                    Text(
                        if (isSearchingMatches) "Searching chapters..."
                        else "$title • ${matches.size}${if (matches.size >= 60) "+" else ""} hits",
                        color = AccentAmber,
                        fontSize = 12.sp
                    )
                }
            },
            text = {
                when {
                    isSearchingMatches -> Box(modifier = Modifier.fillMaxWidth().padding(28.dp), contentAlignment = Alignment.Center) {
                        CircularProgressIndicator(color = AccentAmber, modifier = Modifier.size(28.dp))
                    }
                    matches.isEmpty() -> Text("No mentions found in loaded chapters.", color = TextSecondary, fontSize = 13.sp)
                    else -> LazyColumn(modifier = Modifier.heightIn(max = 320.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                        itemsIndexed(matches, key = { idx, m -> "${m.chapterId}_${m.lineIndex}_$idx" }) { _, m ->
                            Surface(
                                modifier = Modifier.fillMaxWidth().clickable {
                                    matchTitle = null
                                    onJumpToMatch(m.chapterId, m.lineIndex)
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
            },
            confirmButton = {
                TextButton(onClick = { matchTitle = null }) { Text("Close", color = Color.White) }
            }
        )
    }

    confirmDelete?.let { c ->
        AlertDialog(
            onDismissRequest = { confirmDelete = null },
            containerColor = DeepSurface,
            title = { Text("Remove Character?", color = TextPrimary, fontWeight = FontWeight.Bold) },
            text = { Text("Remove \"${c.name}\" from this novel's character viewer?", color = TextSecondary) },
            confirmButton = {
                Button(
                    onClick = {
                        onRemoveCharacter(c)
                        confirmDelete = null
                    },
                    colors = ButtonDefaults.buttonColors(containerColor = MoodBattle, contentColor = Color.White)
                ) { Text("Remove") }
            },
            dismissButton = {
                TextButton(onClick = { confirmDelete = null }) { Text("Cancel", color = TextSecondary) }
            }
        )
    }
}

private fun characterRoleColor(role: String): Color = when {
    role.contains("protag", true) || (role.contains("hero", true) && !role.contains("heroine", true)) || role.contains("mc", true) -> MaleColor
    role.contains("heroine", true) || role.contains("female", true) || role.contains("love", true) -> FemaleColor
    role.contains("villain", true) || role.contains("enemy", true) || role.contains("antag", true) -> MoodBattle
    role.contains("elder", true) || role.contains("master", true) || role.contains("mentor", true) || role.contains("dean", true) -> CatCultivation
    role.contains("ally", true) || role.contains("friend", true) || role.contains("support", true) -> SuccessGreen
    else -> AccentAmber
}
