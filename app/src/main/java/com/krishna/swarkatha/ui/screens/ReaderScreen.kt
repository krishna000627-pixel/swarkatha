package com.krishna.swarkatha.ui.screens

import android.app.Activity
import android.content.Context
import android.content.ContextWrapper
import android.view.WindowManager
import androidx.activity.compose.BackHandler
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.slideInVertically
import androidx.compose.animation.slideOutVertically
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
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
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.text.AnnotatedString
import androidx.compose.ui.text.SpanStyle
import androidx.compose.ui.text.TextLayoutResult
import androidx.compose.ui.text.buildAnnotatedString
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextDecoration
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.krishna.swarkatha.data.GlossaryEntry
import com.krishna.swarkatha.data.PlayerUiState
import com.krishna.swarkatha.data.ReaderTheme
import com.krishna.swarkatha.data.SpeakerRole
import com.krishna.swarkatha.ui.components.CleanSearchField
import com.krishna.swarkatha.ui.theme.*
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import kotlin.math.roundToInt

private tailrec fun Context.findActivity(): Activity? = when (this) {
    is Activity -> this
    is ContextWrapper -> baseContext.findActivity()
    else -> null
}

private data class TermSpan(
    val start: Int,
    val end: Int,
    val entry: GlossaryEntry
)

/**
 * Finds non-overlapping case-insensitive occurrences of glossary terms & aliases
 * inside a single line (longest match wins).
 */
private fun findInlineTermSpans(
    text: String,
    patterns: List<Pair<String, GlossaryEntry>>
): List<TermSpan> {
    if (text.isBlank() || patterns.isEmpty()) return emptyList()
    val lower = text.lowercase()
    val hits = ArrayList<TermSpan>()
    for ((pat, entry) in patterns) {
        var from = 0
        while (true) {
            val idx = lower.indexOf(pat, startIndex = from)
            if (idx < 0) break
            val end = idx + pat.length
            // Word boundary check for pure ASCII/Latin words so e.g. "qi" doesn't match inside "quiet"
            val isAsciiWord = pat.all { it.code < 128 && (it.isLetterOrDigit() || it == ' ' || it == '-') }
            val leftOk = !isAsciiWord || idx == 0 || !lower[idx - 1].isLetterOrDigit()
            val rightOk = !isAsciiWord || end >= lower.length || !lower[end].isLetterOrDigit()
            if (leftOk && rightOk) {
                var overlaps = false
                for (existing in hits) {
                    if (idx < existing.end && end > existing.start) {
                        overlaps = true
                        break
                    }
                }
                if (!overlaps) {
                    hits.add(TermSpan(idx, end, entry))
                }
            }
            from = idx + pat.length.coerceAtLeast(1)
        }
    }
    if (hits.size > 1) hits.sortBy { it.start }
    return hits
}

/**
 * Pure distraction-free Reader Mode (NO TTS controls).
 * Highlights/underlines glossary terms inline so tapping any term opens a read-only info sheet.
 */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun ReaderScreen(
    state: PlayerUiState,
    onBack: () -> Unit,
    onSeekLine: (Int) -> Unit,
    onPrevChapter: () -> Unit,
    onNextChapter: () -> Unit,
    onOpenGlossary: () -> Unit,
    onThemeChange: (ReaderTheme) -> Unit,
    onFontSizeChange: (Float) -> Unit,
    onLineSpacingChange: (Float) -> Unit,
    onMarginChange: (Int) -> Unit,
    onParagraphGapChange: (Int) -> Unit,
    onUseSerifChange: (Boolean) -> Unit,
    onShowSpeakersChange: (Boolean) -> Unit,
    onKeepScreenOnChange: (Boolean) -> Unit,
    onExtraDimChange: (Float) -> Unit
) {
    BackHandler { onBack() }

    val context = LocalContext.current
    val haptics = LocalHapticFeedback.current
    val chapter = state.currentChapter
    val theme = state.readerTheme

    val bgColor = Color(theme.bgHex)
    val textColor = Color(theme.textHex)
    val mutedColor = Color(theme.mutedHex)
    val surfaceColor = Color(theme.surfaceHex)
    val accentColor = if (theme == ReaderTheme.LIGHT || theme == ReaderTheme.SEPIA) Color(0xFFD97706) else AccentAmber
    val fontFamily = if (state.readerUseSerif) FontFamily.Serif else FontFamily.SansSerif

    var chromeVisible by remember { mutableStateOf(true) }
    var searchVisible by remember { mutableStateOf(false) }
    var searchQuery by remember { mutableStateOf("") }
    var showCustomizeSheet by remember { mutableStateOf(false) }
    var selectedTermEntry by remember { mutableStateOf<GlossaryEntry?>(null) }
    var isDraggingSlider by remember { mutableStateOf(false) }
    var dragLine by remember { mutableIntStateOf(state.currentLineIndex) }

    val listState = rememberLazyListState()

    // Keep screen on while reading if enabled
    DisposableEffect(state.readerKeepScreenOn, context) {
        val window = context.findActivity()?.window
        if (state.readerKeepScreenOn) {
            window?.addFlags(WindowManager.LayoutParams.FLAG_KEEP_SCREEN_ON)
        } else {
            window?.clearFlags(WindowManager.LayoutParams.FLAG_KEEP_SCREEN_ON)
        }
        onDispose {
            window?.clearFlags(WindowManager.LayoutParams.FLAG_KEEP_SCREEN_ON)
        }
    }

    val visibleLines = remember(chapter?.id, searchQuery) {
        val lines = chapter?.lines.orEmpty()
        val q = searchQuery.trim()
        if (q.isEmpty()) lines else lines.filter { it.text.contains(q, ignoreCase = true) }
    }

    val curChIdx = state.chapters.indexOfFirst { it.id == chapter?.id }
    val nextChapter = if (curChIdx >= 0) state.chapters.getOrNull(curChIdx + 1) else null

    // Precompute inline glossary highlight spans off the main thread for smooth scrolling
    val inlineSpansByLine by produceState(
        initialValue = emptyMap<Int, List<TermSpan>>(),
        key1 = chapter?.id,
        key2 = state.glossaryEntries,
        key3 = !state.hideGlossaryForAlbum
    ) {
        if (chapter == null || state.hideGlossaryForAlbum || state.glossaryEntries.isEmpty()) {
            value = emptyMap()
        } else {
            value = withContext(Dispatchers.Default) {
                val patterns = ArrayList<Pair<String, GlossaryEntry>>(state.glossaryEntries.size * 2)
                for (entry in state.glossaryEntries) {
                    val t = entry.term.trim().lowercase()
                    if (t.length >= 2) patterns.add(t to entry)
                    if (entry.alias.isNotBlank()) {
                        entry.alias.split(',', '/', '|', ';').forEach { raw ->
                            val a = raw.trim().lowercase()
                            if (a.length >= 3 && a != t) patterns.add(a to entry)
                        }
                    }
                }
                patterns.sortByDescending { it.first.length }
                val map = HashMap<Int, List<TermSpan>>()
                for (line in chapter.lines) {
                    val spans = findInlineTermSpans(line.text, patterns)
                    if (spans.isNotEmpty()) map[line.index] = spans
                }
                map
            }
        }
    }

    // Jump to saved reading line when opening a chapter
    LaunchedEffect(chapter?.id) {
        if (chapter != null && searchQuery.isBlank() && state.currentLineIndex in chapter.lines.indices) {
            listState.scrollToItem((state.currentLineIndex + 1).coerceAtLeast(0))
        }
    }

    // Persist reading progress smoothly as user scrolls through lines
    val firstVisibleLineIndex by remember(chapter?.id, searchQuery) {
        derivedStateOf {
            val raw = (listState.firstVisibleItemIndex - 1).coerceAtLeast(0)
            if (chapter != null && searchQuery.isBlank()) raw.coerceIn(0, (chapter.lineCount - 1).coerceAtLeast(0))
            else state.currentLineIndex
        }
    }
    LaunchedEffect(firstVisibleLineIndex) {
        if (chapter != null && searchQuery.isBlank() && !isDraggingSlider && firstVisibleLineIndex != state.currentLineIndex) {
            onSeekLine(firstVisibleLineIndex)
        }
    }

    Box(
        modifier = Modifier
            .fillMaxSize()
            .background(bgColor)
    ) {
        if (chapter == null) {
            Box(
                modifier = Modifier
                    .fillMaxSize()
                    .clickable { onBack() },
                contentAlignment = Alignment.Center
            ) {
                Text("No chapter selected.", color = mutedColor, fontSize = 15.sp)
            }
        } else {
            LazyColumn(
                state = listState,
                modifier = Modifier.fillMaxSize(),
                contentPadding = PaddingValues(
                    top = 86.dp,
                    bottom = 128.dp,
                    start = state.readerMarginDp.dp,
                    end = state.readerMarginDp.dp
                ),
                verticalArrangement = Arrangement.spacedBy(state.readerParagraphGapDp.dp)
            ) {
                // Chapter Header
                item(key = "reader_header_${chapter.id}") {
                    Column(
                        modifier = Modifier
                            .fillMaxWidth()
                            .clickable(
                                indication = null,
                                interactionSource = remember { MutableInteractionSource() }
                            ) { chromeVisible = !chromeVisible }
                            .padding(bottom = 12.dp),
                        verticalArrangement = Arrangement.spacedBy(4.dp)
                    ) {
                        Text(
                            text = "EPISODE ${chapter.number}",
                            color = accentColor,
                            fontSize = 11.sp,
                            fontWeight = FontWeight.Bold,
                            letterSpacing = 1.2.sp
                        )
                        Text(
                            text = chapter.title,
                            color = textColor,
                            fontSize = (state.readerFontSizeSp + 5f).sp,
                            lineHeight = ((state.readerFontSizeSp + 5f) * 1.3f).sp,
                            fontWeight = FontWeight.ExtraBold,
                            fontFamily = fontFamily
                        )
                        if (!state.hideGlossaryForAlbum && inlineSpansByLine.isNotEmpty()) {
                            Text(
                                text = "Tap any underlined term for lore",
                                color = mutedColor.copy(alpha = 0.78f),
                                fontSize = 11.sp,
                                modifier = Modifier.padding(top = 2.dp)
                            )
                        }
                        HorizontalDivider(
                            color = mutedColor.copy(alpha = 0.22f),
                            modifier = Modifier.padding(top = 8.dp)
                        )
                    }
                }

                if (visibleLines.isEmpty()) {
                    item(key = "reader_empty_search") {
                        Text(
                            text = "No lines matching \"$searchQuery\"",
                            color = mutedColor,
                            fontSize = 14.sp,
                            modifier = Modifier.padding(vertical = 24.dp)
                        )
                    }
                } else {
                    itemsIndexed(
                        items = visibleLines,
                        key = { _, line -> "${chapter.id}_${line.index}" }
                    ) { _, line ->
                        val roleColor = when (line.role) {
                            SpeakerRole.M -> MaleColor
                            SpeakerRole.F -> FemaleColor
                            SpeakerRole.N -> mutedColor
                        }
                        val spans = inlineSpansByLine[line.index].orEmpty()

                        val annotated: AnnotatedString = remember(line.text, spans, theme, textColor) {
                            if (spans.isEmpty()) {
                                AnnotatedString(line.text)
                            } else {
                                buildAnnotatedString {
                                    append(line.text)
                                    spans.forEach { span ->
                                        val catColor = glossaryCategoryColor(span.entry.category)
                                        val termTint = if (theme == ReaderTheme.LIGHT || theme == ReaderTheme.SEPIA) {
                                            catColor.copy(alpha = 0.14f)
                                        } else {
                                            catColor.copy(alpha = 0.18f)
                                        }
                                        val textHighlight = if (theme == ReaderTheme.LIGHT || theme == ReaderTheme.SEPIA) {
                                            Color(0xFF92400E)
                                        } else {
                                            catColor
                                        }
                                        addStyle(
                                            style = SpanStyle(
                                                color = textHighlight,
                                                background = termTint,
                                                textDecoration = TextDecoration.Underline,
                                                fontWeight = FontWeight.Medium
                                            ),
                                            start = span.start.coerceIn(0, line.text.length),
                                            end = span.end.coerceIn(0, line.text.length)
                                        )
                                    }
                                }
                            }
                        }

                        var textLayout by remember(line.text, spans) { mutableStateOf<TextLayoutResult?>(null) }

                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(vertical = 2.dp),
                            horizontalArrangement = Arrangement.spacedBy(8.dp),
                            verticalAlignment = Alignment.Top
                        ) {
                            if (state.readerShowSpeakers && line.role != SpeakerRole.N) {
                                Box(
                                    modifier = Modifier
                                        .padding(top = 6.dp)
                                        .width(3.dp)
                                        .height(18.dp)
                                        .clip(RoundedCornerShape(50))
                                        .background(roleColor.copy(alpha = 0.65f))
                                )
                            }
                            Column(
                                modifier = Modifier.weight(1f),
                                verticalArrangement = Arrangement.spacedBy(2.dp)
                            ) {
                                if (state.readerShowSpeakers && line.role != SpeakerRole.N) {
                                    Text(
                                        text = when (line.role) {
                                            SpeakerRole.M -> "MALE"
                                            SpeakerRole.F -> "FEMALE"
                                            SpeakerRole.N -> ""
                                        },
                                        color = roleColor.copy(alpha = 0.85f),
                                        fontSize = 9.5.sp,
                                        fontWeight = FontWeight.Bold,
                                        letterSpacing = 0.8.sp
                                    )
                                }
                                Text(
                                    text = annotated,
                                    color = textColor,
                                    fontSize = state.readerFontSizeSp.sp,
                                    lineHeight = (state.readerFontSizeSp * state.readerLineSpacing).sp,
                                    fontFamily = fontFamily,
                                    onTextLayout = { textLayout = it },
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .pointerInput(spans) {
                                            detectTapGestures { pos ->
                                                val layout = textLayout
                                                if (layout != null && spans.isNotEmpty()) {
                                                    val offset = layout.getOffsetForPosition(pos)
                                                    val hit = spans.firstOrNull { offset in it.start until it.end }
                                                    if (hit != null) {
                                                        haptics.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                                                        selectedTermEntry = hit.entry
                                                        return@detectTapGestures
                                                    }
                                                }
                                                chromeVisible = !chromeVisible
                                            }
                                        }
                                )
                            }
                        }
                    }
                }

                // End-of-chapter Next Episode card
                if (nextChapter != null && searchQuery.isBlank()) {
                    item(key = "reader_next_${nextChapter.id}") {
                        Surface(
                            shape = RoundedCornerShape(16.dp),
                            color = surfaceColor,
                            border = BorderStroke(0.75.dp, mutedColor.copy(alpha = 0.25f)),
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(top = 18.dp)
                                .clickable {
                                    haptics.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                                    onNextChapter()
                                }
                        ) {
                            Row(
                                modifier = Modifier.padding(16.dp),
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.SpaceBetween
                            ) {
                                Column(modifier = Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(2.dp)) {
                                    Text(
                                        "NEXT EPISODE",
                                        color = accentColor,
                                        fontSize = 10.sp,
                                        fontWeight = FontWeight.Bold,
                                        letterSpacing = 0.8.sp
                                    )
                                    Text(
                                        "Ep ${nextChapter.number}: ${nextChapter.title}",
                                        color = textColor,
                                        fontSize = 14.5.sp,
                                        fontWeight = FontWeight.Bold,
                                        maxLines = 2,
                                        overflow = TextOverflow.Ellipsis
                                    )
                                }
                                Icon(
                                    Icons.Rounded.ChevronRight,
                                    contentDescription = "Next Episode",
                                    tint = accentColor,
                                    modifier = Modifier.size(26.dp)
                                )
                            }
                        }
                    }
                }
            }
        }

        // Compact floating progress pill when chrome is hidden
        AnimatedVisibility(
            visible = !chromeVisible && chapter != null,
            enter = fadeIn(),
            exit = fadeOut(),
            modifier = Modifier
                .align(Alignment.BottomEnd)
                .padding(horizontal = 14.dp, vertical = 12.dp)
        ) {
            val pct = if (chapter != null && chapter.lineCount > 0) {
                (((state.currentLineIndex + 1).toFloat() / chapter.lineCount.toFloat()) * 100f).roundToInt()
            } else 0
            Surface(
                shape = RoundedCornerShape(50),
                color = surfaceColor.copy(alpha = 0.88f),
                border = BorderStroke(0.5.dp, mutedColor.copy(alpha = 0.25f)),
                modifier = Modifier.clickable { chromeVisible = true }
            ) {
                Text(
                    text = "Ep ${chapter?.number ?: 0} • $pct%",
                    color = mutedColor,
                    fontSize = 10.5.sp,
                    fontWeight = FontWeight.SemiBold,
                    modifier = Modifier.padding(horizontal = 10.dp, vertical = 4.dp)
                )
            }
        }

        // Top Chrome Bar (Pure reading — zero TTS buttons)
        AnimatedVisibility(
            visible = chromeVisible,
            enter = slideInVertically(initialOffsetY = { -it }) + fadeIn(),
            exit = slideOutVertically(targetOffsetY = { -it }) + fadeOut(),
            modifier = Modifier.align(Alignment.TopCenter)
        ) {
            Surface(
                color = surfaceColor.copy(alpha = 0.96f),
                shadowElevation = 6.dp,
                border = BorderStroke(0.5.dp, mutedColor.copy(alpha = 0.16f)),
                modifier = Modifier.fillMaxWidth()
            ) {
                Column(modifier = Modifier.fillMaxWidth()) {
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(horizontal = 6.dp, vertical = 6.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(2.dp)
                    ) {
                        IconButton(onClick = onBack) {
                            Icon(
                                Icons.AutoMirrored.Rounded.ArrowBack,
                                contentDescription = "Back",
                                tint = textColor
                            )
                        }
                        Column(modifier = Modifier.weight(1f)) {
                            Text(
                                text = chapter?.title ?: "Reader",
                                color = textColor,
                                fontSize = 14.5.sp,
                                fontWeight = FontWeight.Bold,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis
                            )
                            Text(
                                text = if (chapter != null) "Ep ${chapter.number} • Line ${state.currentLineIndex + 1}/${chapter.lineCount}" else "",
                                color = mutedColor,
                                fontSize = 11.sp,
                                maxLines = 1
                            )
                        }
                        IconButton(onClick = {
                            searchVisible = !searchVisible
                            if (!searchVisible) searchQuery = ""
                        }) {
                            Icon(
                                Icons.Rounded.Search,
                                contentDescription = "Search Chapter",
                                tint = if (searchVisible) accentColor else textColor
                            )
                        }
                        if (!state.hideGlossaryForAlbum) {
                            IconButton(onClick = onOpenGlossary) {
                                Icon(
                                    Icons.AutoMirrored.Rounded.MenuBook,
                                    contentDescription = "Glossary",
                                    tint = textColor
                                )
                            }
                        }
                        TextButton(
                            onClick = { showCustomizeSheet = true },
                            contentPadding = PaddingValues(horizontal = 8.dp)
                        ) {
                            Text(
                                "Aa",
                                color = accentColor,
                                fontSize = 16.sp,
                                fontWeight = FontWeight.ExtraBold
                            )
                        }
                    }

                    AnimatedVisibility(visible = searchVisible) {
                        CleanSearchField(
                            value = searchQuery,
                            onValueChange = { searchQuery = it },
                            placeholder = "Search in this chapter...",
                            containerColor = bgColor,
                            modifier = Modifier.padding(horizontal = 12.dp, vertical = 6.dp)
                        )
                    }
                }
            }
        }

        // Bottom Chrome Bar (Pure reading navigation — zero TTS controls)
        AnimatedVisibility(
            visible = chromeVisible && chapter != null,
            enter = slideInVertically(initialOffsetY = { it }) + fadeIn(),
            exit = slideOutVertically(targetOffsetY = { it }) + fadeOut(),
            modifier = Modifier.align(Alignment.BottomCenter)
        ) {
            val total = chapter?.lineCount ?: 0
            val activeDisplayLine = if (isDraggingSlider) dragLine else state.currentLineIndex
            val pct = if (total > 0) (((activeDisplayLine + 1).toFloat() / total.toFloat()) * 100f).roundToInt() else 0

            Surface(
                color = surfaceColor.copy(alpha = 0.96f),
                shadowElevation = 8.dp,
                border = BorderStroke(0.5.dp, mutedColor.copy(alpha = 0.16f)),
                modifier = Modifier.fillMaxWidth()
            ) {
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(horizontal = 10.dp, vertical = 8.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    IconButton(onClick = {
                        haptics.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                        onPrevChapter()
                    }) {
                        Icon(Icons.Rounded.SkipPrevious, contentDescription = "Previous Episode", tint = textColor)
                    }
                    Column(modifier = Modifier.weight(1f), horizontalAlignment = Alignment.CenterHorizontally) {
                        if (total > 0) {
                            Slider(
                                value = activeDisplayLine.toFloat(),
                                onValueChange = {
                                    isDraggingSlider = true
                                    dragLine = it.toInt().coerceIn(0, (total - 1).coerceAtLeast(0))
                                },
                                onValueChangeFinished = {
                                    isDraggingSlider = false
                                    onSeekLine(dragLine)
                                },
                                valueRange = 0f..(total - 1).coerceAtLeast(1).toFloat(),
                                colors = SliderDefaults.colors(
                                    thumbColor = accentColor,
                                    activeTrackColor = accentColor,
                                    inactiveTrackColor = mutedColor.copy(alpha = 0.25f)
                                ),
                                modifier = Modifier.fillMaxWidth().height(24.dp)
                            )
                        }
                        Text(
                            text = if (total > 0) "Line ${activeDisplayLine + 1}/$total • $pct%" else "",
                            color = mutedColor,
                            fontSize = 11.sp,
                            fontWeight = FontWeight.Medium
                        )
                    }
                    IconButton(onClick = {
                        haptics.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                        onNextChapter()
                    }) {
                        Icon(Icons.Rounded.SkipNext, contentDescription = "Next Episode", tint = textColor)
                    }
                }
            }
        }

        // Extra-dim overlay (non-intercepting)
        if (state.readerExtraDim > 0.01f) {
            Box(
                modifier = Modifier
                    .fillMaxSize()
                    .background(Color.Black.copy(alpha = state.readerExtraDim.coerceIn(0f, 0.7f)))
            )
        }
    }

    // Inline Glossary Term Detail Sheet (read-only)
    selectedTermEntry?.let { entry ->
        val catColor = glossaryCategoryColor(entry.category)
        var revealed by remember(entry.id, state.spoilerSafeGlossary) { mutableStateOf(!state.spoilerSafeGlossary) }
        ModalBottomSheet(
            onDismissRequest = { selectedTermEntry = null },
            containerColor = DeepSurface,
            dragHandle = { BottomSheetDefaults.DragHandle(color = Color(0x44FFFFFF)) }
        ) {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 20.dp)
                    .padding(bottom = 28.dp),
                verticalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    Text(
                        text = entry.term,
                        color = TextPrimary,
                        fontSize = 20.sp,
                        fontWeight = FontWeight.ExtraBold,
                        modifier = Modifier.weight(1f)
                    )
                    Surface(
                        shape = RoundedCornerShape(50),
                        color = catColor.copy(alpha = 0.18f),
                        border = BorderStroke(0.5.dp, catColor.copy(alpha = 0.5f))
                    ) {
                        Text(
                            text = entry.category.label.uppercase(),
                            color = catColor,
                            fontSize = 10.sp,
                            fontWeight = FontWeight.Bold,
                            modifier = Modifier.padding(horizontal = 10.dp, vertical = 4.dp)
                        )
                    }
                }

                if (entry.alias.isNotBlank()) {
                    Text(
                        text = "Also known as: ${entry.alias}",
                        color = AccentAmber,
                        fontSize = 13.sp,
                        fontWeight = FontWeight.Medium
                    )
                }

                if (entry.pronunciation.isNotBlank()) {
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(6.dp)
                    ) {
                        Icon(Icons.Rounded.RecordVoiceOver, contentDescription = null, tint = TextMuted, modifier = Modifier.size(15.dp))
                        Text(
                            text = entry.pronunciation,
                            color = TextSecondary,
                            fontSize = 12.5.sp
                        )
                    }
                }

                HorizontalDivider(color = GlassStroke)

                if (entry.description.isNotBlank()) {
                    if (revealed) {
                        Text(
                            text = entry.description,
                            color = TextPrimary,
                            fontSize = 14.sp,
                            lineHeight = 21.sp
                        )
                    } else {
                        Surface(
                            shape = RoundedCornerShape(12.dp),
                            color = CardSurface,
                            border = BorderStroke(0.75.dp, AccentAmber.copy(alpha = 0.45f)),
                            modifier = Modifier
                                .fillMaxWidth()
                                .clickable { revealed = true }
                        ) {
                            Row(
                                modifier = Modifier.padding(14.dp),
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(8.dp)
                            ) {
                                Icon(Icons.Rounded.Visibility, contentDescription = null, tint = AccentAmber, modifier = Modifier.size(18.dp))
                                Text(
                                    "Spoiler-safe active — tap to reveal description",
                                    color = AccentAmber,
                                    fontSize = 12.5.sp,
                                    fontWeight = FontWeight.SemiBold
                                )
                            }
                        }
                    }
                } else {
                    Text("No description available for this term.", color = TextMuted, fontSize = 13.sp)
                }

                Row(
                    modifier = Modifier.fillMaxWidth().padding(top = 6.dp),
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    OutlinedButton(
                        onClick = {
                            selectedTermEntry = null
                            onOpenGlossary()
                        },
                        modifier = Modifier.weight(1f),
                        shape = RoundedCornerShape(12.dp)
                    ) {
                        Icon(Icons.AutoMirrored.Rounded.MenuBook, contentDescription = null, tint = AccentAmber, modifier = Modifier.size(16.dp))
                        Spacer(Modifier.width(6.dp))
                        Text("Open Glossary", color = TextPrimary, fontSize = 12.5.sp)
                    }
                    Button(
                        onClick = { selectedTermEntry = null },
                        modifier = Modifier.weight(0.7f),
                        shape = RoundedCornerShape(12.dp),
                        colors = ButtonDefaults.buttonColors(containerColor = AccentOrange, contentColor = Color.White)
                    ) {
                        Text("Close", fontWeight = FontWeight.Bold)
                    }
                }
            }
        }
    }

    // Typography & Theme Customization Sheet
    if (showCustomizeSheet) {
        ModalBottomSheet(
            onDismissRequest = { showCustomizeSheet = false },
            containerColor = DeepSurface,
            dragHandle = { BottomSheetDefaults.DragHandle(color = Color(0x44FFFFFF)) }
        ) {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 20.dp)
                    .padding(bottom = 28.dp),
                verticalArrangement = Arrangement.spacedBy(12.dp)
            ) {
                Text("Reader Display", color = TextPrimary, fontSize = 18.sp, fontWeight = FontWeight.ExtraBold)

                Row(
                    modifier = Modifier.fillMaxWidth().horizontalScroll(rememberScrollState()),
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    ReaderTheme.entries.forEach { t ->
                        val selected = state.readerTheme == t
                        Surface(
                            shape = RoundedCornerShape(12.dp),
                            color = Color(t.bgHex),
                            border = BorderStroke(
                                width = if (selected) 2.dp else 1.dp,
                                color = if (selected) AccentAmber else GlassStroke
                            ),
                            modifier = Modifier.clickable { onThemeChange(t) }
                        ) {
                            Text(
                                text = t.label,
                                color = Color(t.textHex),
                                fontSize = 12.5.sp,
                                fontWeight = if (selected) FontWeight.ExtraBold else FontWeight.Medium,
                                modifier = Modifier.padding(horizontal = 14.dp, vertical = 9.dp)
                            )
                        }
                    }
                }

                ReaderSliderRow("Font Size", "${state.readerFontSizeSp.roundToInt()}sp", state.readerFontSizeSp, 13f..28f, onFontSizeChange)
                ReaderSliderRow("Line Spacing", String.format("%.2fx", state.readerLineSpacing), state.readerLineSpacing, 1.2f..2.0f, onLineSpacingChange)
                ReaderSliderRow("Side Margin", "${state.readerMarginDp}dp", state.readerMarginDp.toFloat(), 10f..40f) { onMarginChange(it.roundToInt()) }
                ReaderSliderRow("Gap", "${state.readerParagraphGapDp}dp", state.readerParagraphGapDp.toFloat(), 6f..26f) { onParagraphGapChange(it.roundToInt()) }
                ReaderSliderRow("Extra Dim", "${(state.readerExtraDim * 100).roundToInt()}%", state.readerExtraDim, 0f..0.7f, onExtraDimChange)

                HorizontalDivider(color = GlassStroke)

                Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    FilterChip(
                        selected = !state.readerUseSerif,
                        onClick = { onUseSerifChange(false) },
                        label = { Text("Sans Serif", fontSize = 12.sp) },
                        modifier = Modifier.weight(1f)
                    )
                    FilterChip(
                        selected = state.readerUseSerif,
                        onClick = { onUseSerifChange(true) },
                        label = { Text("Serif", fontSize = 12.sp, fontFamily = FontFamily.Serif) },
                        modifier = Modifier.weight(1f)
                    )
                }

                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Text("Show Speaker Bars & Tags", color = TextPrimary, fontSize = 13.5.sp)
                    Switch(checked = state.readerShowSpeakers, onCheckedChange = onShowSpeakersChange)
                }
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Text("Keep Screen On", color = TextPrimary, fontSize = 13.5.sp)
                    Switch(checked = state.readerKeepScreenOn, onCheckedChange = onKeepScreenOnChange)
                }
            }
        }
    }
}

@Composable
private fun ReaderSliderRow(
    label: String,
    valueText: String,
    value: Float,
    range: ClosedFloatingPointRange<Float>,
    onValueChange: (Float) -> Unit
) {
    Row(
        modifier = Modifier.fillMaxWidth(),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(10.dp)
    ) {
        Text(label, color = TextSecondary, fontSize = 12.sp, modifier = Modifier.width(76.dp))
        Slider(
            value = value.coerceIn(range.start, range.endInclusive),
            onValueChange = onValueChange,
            valueRange = range,
            modifier = Modifier.weight(1f),
            colors = SliderDefaults.colors(thumbColor = AccentAmber, activeTrackColor = AccentOrange)
        )
        Text(valueText, color = AccentAmber, fontSize = 12.sp, fontWeight = FontWeight.Bold, modifier = Modifier.width(44.dp))
    }
}
