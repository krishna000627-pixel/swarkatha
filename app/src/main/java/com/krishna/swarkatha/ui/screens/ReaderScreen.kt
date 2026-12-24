package com.krishna.swarkatha.ui.screens

import android.app.Activity
import android.content.Context
import android.content.ContextWrapper
import android.content.Intent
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
import androidx.compose.foundation.gestures.animateScrollBy
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.ArrowBack
import androidx.compose.material.icons.automirrored.rounded.FormatListBulleted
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
import androidx.compose.ui.platform.LocalClipboardManager
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.text.AnnotatedString
import androidx.compose.ui.text.SpanStyle
import androidx.compose.ui.text.TextLayoutResult
import androidx.compose.ui.text.buildAnnotatedString
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextDecoration
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.krishna.swarkatha.data.Chapter
import com.krishna.swarkatha.data.GlossaryEntry
import com.krishna.swarkatha.data.PlayerUiState
import com.krishna.swarkatha.data.ReaderTheme
import com.krishna.swarkatha.data.SpeakerRole
import com.krishna.swarkatha.ui.components.CleanSearchField
import com.krishna.swarkatha.ui.theme.*
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import kotlin.math.roundToInt

private tailrec fun Context.findActivity(): Activity? = when (this) {
    is Activity -> this
    is ContextWrapper -> baseContext.findActivity()
    else -> null
}

private data class BookParagraph(
    val id: Int,
    val text: String,
    val role: SpeakerRole,
    val firstLineIndex: Int,
    val lastLineIndex: Int,
    val isDialogue: Boolean,
    val charOffsetEnd: Int
)

private data class TermSpan(
    val start: Int,
    val end: Int,
    val entry: GlossaryEntry
)

/**
 * Merges consecutive narrator lines into natural flowing book paragraphs
 * while keeping dialogue as its own paragraph like a real published novel.
 */
private fun buildBookParagraphs(chapter: Chapter): List<BookParagraph> {
    val lines = chapter.lines
    if (lines.isEmpty()) return emptyList()
    val result = ArrayList<BookParagraph>(lines.size / 2 + 1)
    var buf = StringBuilder()
    var startLine = 0
    var endLine = 0
    var curRole = SpeakerRole.N
    var runningChars = 0

    fun flush() {
        val txt = buf.toString().trim()
        if (txt.isNotEmpty()) {
            runningChars += txt.length
            result.add(
                BookParagraph(
                    id = result.size,
                    text = txt,
                    role = curRole,
                    firstLineIndex = startLine,
                    lastLineIndex = endLine,
                    isDialogue = curRole != SpeakerRole.N,
                    charOffsetEnd = runningChars
                )
            )
        }
        buf = StringBuilder()
    }

    for (line in lines) {
        val t = line.text.trim()
        if (t.isEmpty()) {
            flush()
            continue
        }
        val isDialogue = line.role != SpeakerRole.N || t.startsWith("\"") || t.startsWith("“") || t.startsWith("'")
        if (isDialogue) {
            flush()
            curRole = line.role
            startLine = line.index
            endLine = line.index
            buf.append(t)
            flush()
        } else {
            val shouldBreak = buf.isNotEmpty() && (line.isSegmentStart || buf.length + t.length > 340)
            if (shouldBreak) flush()
            if (buf.isEmpty()) {
                curRole = SpeakerRole.N
                startLine = line.index
                buf.append(t)
            } else {
                buf.append(' ').append(t)
            }
            endLine = line.index
        }
    }
    flush()
    return result
}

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
 * True standalone ebook / light-novel Reader UI.
 * - Zero TTS controls, zero line counters, zero audio-player icons.
 * - Flowing book paragraphs with plain non-colored glossary underlines.
 * - Tap left/right edges or hardware volume buttons to scroll like a real e-reader.
 */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun ReaderScreen(
    state: PlayerUiState,
    volumeScrollEvents: kotlinx.coroutines.flow.SharedFlow<Int>? = null,
    onBack: () -> Unit,
    onSeekLine: (Int) -> Unit,
    onSelectChapter: (Chapter) -> Unit,
    onPrevChapter: () -> Unit,
    onNextChapter: () -> Unit,
    onMarkChapterRead: (Chapter) -> Unit,
    onOpenGlossary: () -> Unit,
    onThemeChange: (ReaderTheme) -> Unit,
    onFontSizeChange: (Float) -> Unit,
    onLineSpacingChange: (Float) -> Unit,
    onMarginChange: (Int) -> Unit,
    onParagraphGapChange: (Int) -> Unit,
    onUseSerifChange: (Boolean) -> Unit,
    onJustifyTextChange: (Boolean) -> Unit,
    onIndentParagraphsChange: (Boolean) -> Unit,
    onUnderlineGlossaryChange: (Boolean) -> Unit,
    onShowSpeakersChange: (Boolean) -> Unit,
    onVolumeScrollChange: (Boolean) -> Unit,
    onFocusRulerChange: (Boolean) -> Unit,
    onBrightnessChange: (Float) -> Unit,
    onKeepScreenOnChange: (Boolean) -> Unit,
    onExtraDimChange: (Float) -> Unit,
    onToast: (String) -> Unit
) {
    BackHandler { onBack() }

    val context = LocalContext.current
    val clipboard = LocalClipboardManager.current
    val haptics = LocalHapticFeedback.current
    val scope = rememberCoroutineScope()
    val chapter = state.currentChapter
    val theme = state.readerTheme

    val bgColor = Color(theme.bgHex)
    val inkColor = Color(theme.textHex)
    val mutedColor = Color(theme.mutedHex)
    val surfaceColor = Color(theme.surfaceHex)
    val borderColor = Color(theme.borderHex)
    val fontFamily = if (state.readerUseSerif) FontFamily.Serif else FontFamily.SansSerif
    val textAlign = if (state.readerJustifyText) TextAlign.Justify else TextAlign.Start

    var chromeVisible by remember { mutableStateOf(false) }
    var searchVisible by remember { mutableStateOf(false) }
    var searchQuery by remember { mutableStateOf("") }
    var showCustomizeSheet by remember { mutableStateOf(false) }
    var showTocSheet by remember { mutableStateOf(false) }
    var selectedTermEntry by remember { mutableStateOf<GlossaryEntry?>(null) }
    var quoteMenuParagraph by remember { mutableStateOf<BookParagraph?>(null) }
    var isDraggingSlider by remember { mutableStateOf(false) }
    var dragParagraphIdx by remember { mutableIntStateOf(0) }

    val listState = rememberLazyListState()

    // Window flags: Keep Screen On + custom Reader Brightness
    DisposableEffect(state.readerKeepScreenOn, state.readerBrightness, context) {
        val window = context.findActivity()?.window
        if (window != null) {
            if (state.readerKeepScreenOn) {
                window.addFlags(WindowManager.LayoutParams.FLAG_KEEP_SCREEN_ON)
            } else {
                window.clearFlags(WindowManager.LayoutParams.FLAG_KEEP_SCREEN_ON)
            }
            val lp = window.attributes
            lp.screenBrightness = if (state.readerBrightness < 0f) {
                WindowManager.LayoutParams.BRIGHTNESS_OVERRIDE_NONE
            } else {
                state.readerBrightness.coerceIn(0.05f, 1.0f)
            }
            window.attributes = lp
        }
        onDispose {
            val w = context.findActivity()?.window
            if (w != null) {
                w.clearFlags(WindowManager.LayoutParams.FLAG_KEEP_SCREEN_ON)
                val lp = w.attributes
                lp.screenBrightness = WindowManager.LayoutParams.BRIGHTNESS_OVERRIDE_NONE
                w.attributes = lp
            }
        }
    }

    // Build natural book prose paragraphs off the main thread
    val paragraphs by produceState(initialValue = emptyList<BookParagraph>(), key1 = chapter?.id) {
        value = if (chapter == null) emptyList() else withContext(Dispatchers.Default) {
            buildBookParagraphs(chapter)
        }
    }

    val visibleParagraphs = remember(paragraphs, searchQuery) {
        val q = searchQuery.trim()
        if (q.isEmpty()) paragraphs else paragraphs.filter { it.text.contains(q, ignoreCase = true) }
    }

    val totalChars = remember(paragraphs) { paragraphs.lastOrNull()?.charOffsetEnd ?: 0 }

    val curChIdx = state.chapters.indexOfFirst { it.id == chapter?.id }
    val hasPrevChapter = curChIdx > 0
    val nextChapter = if (curChIdx >= 0) state.chapters.getOrNull(curChIdx + 1) else null

    // Hardware volume-key scrolling
    LaunchedEffect(volumeScrollEvents, state.readerVolumeScroll) {
        if (volumeScrollEvents != null && state.readerVolumeScroll) {
            volumeScrollEvents.collect { dir ->
                val vh = listState.layoutInfo.viewportSize.height
                val step = (vh * 0.78f).coerceAtLeast(240f) * dir
                listState.animateScrollBy(step)
            }
        }
    }

    // Precompute plain non-colored glossary underlines off the main thread
    val spansByParagraph by produceState(
        initialValue = emptyMap<Int, List<TermSpan>>(),
        key1 = paragraphs,
        key2 = state.glossaryEntries,
        key3 = !state.hideGlossaryForAlbum && state.readerUnderlineGlossary
    ) {
        if (paragraphs.isEmpty() || state.hideGlossaryForAlbum || !state.readerUnderlineGlossary || state.glossaryEntries.isEmpty()) {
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
                for (p in paragraphs) {
                    val spans = findInlineTermSpans(p.text, patterns)
                    if (spans.isNotEmpty()) map[p.id] = spans
                }
                map
            }
        }
    }

    // Jump to saved reading position on chapter load
    var jumpedChapterId by remember { mutableStateOf<String?>(null) }
    LaunchedEffect(chapter?.id, paragraphs.isNotEmpty()) {
        if (chapter != null && paragraphs.isNotEmpty() && jumpedChapterId != chapter.id) {
            jumpedChapterId = chapter.id
            val targetIdx = paragraphs.indexOfFirst { state.currentLineIndex in it.firstLineIndex..it.lastLineIndex }
                .coerceAtLeast(0)
            listState.scrollToItem(if (targetIdx == 0) 0 else targetIdx + 1)
        }
    }

    // Smooth book-percentage & remaining read time tracking (ZERO line counters!)
    val currentParagraphIdx by remember(paragraphs, searchQuery) {
        derivedStateOf {
            if (paragraphs.isEmpty() || searchQuery.isNotBlank()) 0
            else (listState.firstVisibleItemIndex - 1).coerceIn(0, (paragraphs.size - 1).coerceAtLeast(0))
        }
    }
    val reachedEnd by remember(paragraphs, searchQuery) {
        derivedStateOf {
            if (paragraphs.isEmpty() || searchQuery.isNotBlank()) false
            else {
                val lastVisible = listState.layoutInfo.visibleItemsInfo.lastOrNull()?.index ?: 0
                lastVisible >= paragraphs.size
            }
        }
    }

    LaunchedEffect(currentParagraphIdx, chapter?.id) {
        if (chapter != null && paragraphs.isNotEmpty() && searchQuery.isBlank() && !isDraggingSlider) {
            val targetLine = paragraphs[currentParagraphIdx].firstLineIndex
            if (targetLine != state.currentLineIndex && !reachedEnd) {
                onSeekLine(targetLine)
            }
        }
    }

    // Auto-mark chapter as read when reaching the bottom
    LaunchedEffect(reachedEnd, chapter?.id) {
        if (reachedEnd && chapter != null && paragraphs.isNotEmpty() && searchQuery.isBlank()) {
            val alreadyDone = chapter.lineCount > 0 && (state.chapterProgress[chapter.id] ?: 0) >= chapter.lineCount - 1
            if (!alreadyDone) onMarkChapterRead(chapter)
        }
    }

    val activeDisplayParaIdx = if (isDraggingSlider) dragParagraphIdx else currentParagraphIdx
    val activePara = paragraphs.getOrNull(activeDisplayParaIdx)
    val readPct = if (reachedEnd && !isDraggingSlider) 100 else if (totalChars > 0 && activePara != null) {
        ((activePara.charOffsetEnd.toFloat() / totalChars.toFloat()) * 100f).roundToInt().coerceIn(0, 100)
    } else 0
    val remainingChars = if (reachedEnd && !isDraggingSlider) 0 else (totalChars - (activePara?.charOffsetEnd ?: 0)).coerceAtLeast(0)
    val timeLeftText = if (remainingChars == 0) "Finished" else "${(remainingChars / 1100f).roundToInt().coerceAtLeast(1)}m left"

    fun scrollPage(direction: Int) {
        scope.launch {
            val vh = listState.layoutInfo.viewportSize.height
            val step = (vh * 0.78f).coerceAtLeast(240f) * direction
            listState.animateScrollBy(step)
        }
    }

    Box(
        modifier = Modifier
            .fillMaxSize()
            .background(bgColor)
    ) {
        if (chapter == null) {
            Box(
                modifier = Modifier.fillMaxSize().clickable { if (!state.isLoadingChapters) onBack() },
                contentAlignment = Alignment.Center
            ) {
                if (state.isLoadingChapters) {
                    Column(
                        horizontalAlignment = Alignment.CenterHorizontally,
                        verticalArrangement = Arrangement.spacedBy(12.dp)
                    ) {
                        CircularProgressIndicator(color = inkColor, strokeWidth = 2.dp, modifier = Modifier.size(28.dp))
                        Text("Opening chapter…", color = mutedColor, fontSize = 14.sp, fontFamily = fontFamily)
                    }
                } else {
                    Text("No chapter selected.", color = mutedColor, fontSize = 15.sp, fontFamily = fontFamily)
                }
            }
        } else {
            LazyColumn(
                state = listState,
                modifier = Modifier.fillMaxSize(),
                contentPadding = PaddingValues(
                    top = 56.dp,
                    bottom = 84.dp,
                    start = state.readerMarginDp.dp,
                    end = state.readerMarginDp.dp
                ),
                verticalArrangement = Arrangement.spacedBy(state.readerParagraphGapDp.dp)
            ) {
                // Ornamental Book Chapter Header
                item(key = "book_header_${chapter.id}") {
                    Column(
                        modifier = Modifier
                            .fillMaxWidth()
                            .clickable(
                                indication = null,
                                interactionSource = remember { MutableInteractionSource() }
                            ) { chromeVisible = !chromeVisible }
                            .padding(top = 18.dp, bottom = 26.dp),
                        horizontalAlignment = Alignment.CenterHorizontally,
                        verticalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        Text(
                            text = "CHAPTER ${chapter.number}",
                            color = mutedColor,
                            fontSize = 11.sp,
                            fontWeight = FontWeight.Medium,
                            letterSpacing = 2.6.sp
                        )
                        Text(
                            text = chapter.title.replace(
                                Regex("""^(अध्याय|Ep|Episode|Chapter)\s*\d+\s*[:\-–—]?\s*""", RegexOption.IGNORE_CASE),
                                ""
                            ).ifBlank { chapter.title },
                            color = inkColor,
                            fontSize = (state.readerFontSizeSp + 6f).sp,
                            lineHeight = ((state.readerFontSizeSp + 6f) * 1.3f).sp,
                            fontWeight = FontWeight.Bold,
                            fontFamily = FontFamily.Serif,
                            textAlign = TextAlign.Center
                        )
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(10.dp),
                            modifier = Modifier.padding(top = 8.dp)
                        ) {
                            Box(modifier = Modifier.width(34.dp).height(0.75.dp).background(borderColor))
                            Text("✦", color = mutedColor.copy(alpha = 0.7f), fontSize = 11.sp)
                            Box(modifier = Modifier.width(34.dp).height(0.75.dp).background(borderColor))
                        }
                    }
                }

                if (visibleParagraphs.isEmpty() && searchQuery.isNotBlank()) {
                    item(key = "book_empty_search") {
                        Text(
                            text = "No passages matching \"$searchQuery\".",
                            color = mutedColor,
                            fontSize = 14.sp,
                            fontFamily = fontFamily,
                            modifier = Modifier.padding(vertical = 24.dp)
                        )
                    }
                } else {
                    itemsIndexed(
                        items = visibleParagraphs,
                        key = { _, p -> "${chapter.id}_p_${p.id}" }
                    ) { _, para ->
                        val spans = spansByParagraph[para.id].orEmpty()
                        val displayText = if (state.readerIndentParagraphs && !para.isDialogue && para.text.isNotEmpty()) {
                            "\u2003\u2003" + para.text
                        } else para.text
                        val indentOffset = displayText.length - para.text.length

                        // Plain, simple, NON-COLORED underline on glossary terms
                        val annotated: AnnotatedString = remember(displayText, spans, indentOffset) {
                            if (spans.isEmpty()) {
                                AnnotatedString(displayText)
                            } else {
                                buildAnnotatedString {
                                    append(displayText)
                                    spans.forEach { span ->
                                        val s = (span.start + indentOffset).coerceIn(0, displayText.length)
                                        val e = (span.end + indentOffset).coerceIn(0, displayText.length)
                                        if (s < e) {
                                            addStyle(
                                                style = SpanStyle(
                                                    textDecoration = TextDecoration.Underline
                                                ),
                                                start = s,
                                                end = e
                                            )
                                        }
                                    }
                                }
                            }
                        }

                        var textLayout by remember(displayText, spans) { mutableStateOf<TextLayoutResult?>(null) }

                        Column(modifier = Modifier.fillMaxWidth()) {
                            if (state.readerShowSpeakers && para.isDialogue && para.role != SpeakerRole.N) {
                                Text(
                                    text = if (para.role == SpeakerRole.M) "— M" else "— F",
                                    color = mutedColor.copy(alpha = 0.7f),
                                    fontSize = 9.5.sp,
                                    letterSpacing = 1.sp,
                                    modifier = Modifier.padding(bottom = 1.dp)
                                )
                            }
                            Text(
                                text = annotated,
                                color = inkColor,
                                fontSize = state.readerFontSizeSp.sp,
                                lineHeight = (state.readerFontSizeSp * state.readerLineSpacing).sp,
                                fontFamily = fontFamily,
                                textAlign = textAlign,
                                onTextLayout = { textLayout = it },
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .pointerInput(spans, indentOffset) {
                                        detectTapGestures(
                                            onLongPress = {
                                                haptics.performHapticFeedback(HapticFeedbackType.LongPress)
                                                quoteMenuParagraph = para
                                            },
                                            onTap = { pos ->
                                                // 1. Tap on an underlined glossary term ALWAYS opens lore sheet
                                                val layout = textLayout
                                                if (layout != null && spans.isNotEmpty()) {
                                                    val offset = layout.getOffsetForPosition(pos)
                                                    val hit = spans.firstOrNull { offset in (it.start + indentOffset) until (it.end + indentOffset) }
                                                    if (hit != null) {
                                                        haptics.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                                                        selectedTermEntry = hit.entry
                                                        return@detectTapGestures
                                                    }
                                                }
                                                // 2. Classic e-reader tap zones: left 24% up, right 24% down, middle toggles bars
                                                val w = size.width.toFloat().coerceAtLeast(1f)
                                                when {
                                                    pos.x < w * 0.24f -> scrollPage(-1)
                                                    pos.x > w * 0.76f -> scrollPage(1)
                                                    else -> chromeVisible = !chromeVisible
                                                }
                                            }
                                        )
                                    }
                            )
                        }
                    }
                }

                // Ornamental End of Chapter & Next Chapter Card
                if (searchQuery.isBlank()) {
                    item(key = "book_end_${chapter.id}") {
                        Column(
                            modifier = Modifier.fillMaxWidth().padding(top = 34.dp, bottom = 24.dp),
                            horizontalAlignment = Alignment.CenterHorizontally,
                            verticalArrangement = Arrangement.spacedBy(18.dp)
                        ) {
                            Text("◆   ◆   ◆", color = mutedColor.copy(alpha = 0.6f), fontSize = 11.sp)
                            if (nextChapter != null) {
                                Surface(
                                    shape = RoundedCornerShape(12.dp),
                                    color = surfaceColor,
                                    border = BorderStroke(0.75.dp, borderColor),
                                    modifier = Modifier.fillMaxWidth().clickable {
                                        haptics.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                                        onNextChapter()
                                    }
                                ) {
                                    Row(
                                        modifier = Modifier.padding(18.dp),
                                        verticalAlignment = Alignment.CenterVertically,
                                        horizontalArrangement = Arrangement.SpaceBetween
                                    ) {
                                        Column(modifier = Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(3.dp)) {
                                            Text(
                                                "NEXT CHAPTER",
                                                color = mutedColor,
                                                fontSize = 10.sp,
                                                letterSpacing = 1.4.sp,
                                                fontWeight = FontWeight.Medium
                                            )
                                            Text(
                                                "Chapter ${nextChapter.number}: ${nextChapter.title}",
                                                color = inkColor,
                                                fontSize = 15.sp,
                                                fontWeight = FontWeight.Bold,
                                                fontFamily = FontFamily.Serif,
                                                maxLines = 2,
                                                overflow = TextOverflow.Ellipsis
                                            )
                                        }
                                        Text("→", color = inkColor, fontSize = 20.sp, modifier = Modifier.padding(start = 10.dp))
                                    }
                                }
                            } else {
                                Text(
                                    "You've reached the latest chapter.",
                                    color = mutedColor,
                                    fontSize = 13.sp,
                                    fontFamily = FontFamily.Serif
                                )
                            }
                        }
                    }
                }
            }
        }

        // Subtle Focus Reading Ruler band (non-intercepting)
        if (state.readerFocusRuler) {
            Column(modifier = Modifier.fillMaxSize()) {
                Box(modifier = Modifier.fillMaxWidth().weight(0.36f).background(Color.Black.copy(alpha = 0.42f)))
                Box(modifier = Modifier.fillMaxWidth().weight(0.24f))
                Box(modifier = Modifier.fillMaxWidth().weight(0.40f).background(Color.Black.copy(alpha = 0.42f)))
            }
        }

        // Kindle / Moon+-style subtle persistent margin footer (shown when chrome is hidden)
        if (!chromeVisible && chapter != null) {
            Row(
                modifier = Modifier
                    .align(Alignment.BottomCenter)
                    .fillMaxWidth()
                    .background(bgColor.copy(alpha = 0.92f))
                    .padding(horizontal = state.readerMarginDp.dp, vertical = 10.dp),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Text(
                    text = chapter.title,
                    color = mutedColor.copy(alpha = 0.72f),
                    fontSize = 10.5.sp,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                    modifier = Modifier.weight(1f).padding(end = 12.dp)
                )
                Text(
                    text = "$readPct%  •  $timeLeftText",
                    color = mutedColor.copy(alpha = 0.78f),
                    fontSize = 10.5.sp,
                    fontWeight = FontWeight.Medium
                )
            }
        }

        // Minimal E-Reader Top Bar
        AnimatedVisibility(
            visible = chromeVisible,
            enter = slideInVertically(initialOffsetY = { -it }) + fadeIn(),
            exit = slideOutVertically(targetOffsetY = { -it }) + fadeOut(),
            modifier = Modifier.align(Alignment.TopCenter)
        ) {
            Surface(
                color = surfaceColor.copy(alpha = 0.98f),
                border = BorderStroke(0.5.dp, borderColor),
                shadowElevation = 4.dp,
                modifier = Modifier.fillMaxWidth()
            ) {
                Column(modifier = Modifier.fillMaxWidth()) {
                    Row(
                        modifier = Modifier.fillMaxWidth().padding(horizontal = 4.dp, vertical = 6.dp),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        IconButton(onClick = onBack) {
                            Icon(Icons.AutoMirrored.Rounded.ArrowBack, contentDescription = "Back", tint = inkColor)
                        }
                        Column(modifier = Modifier.weight(1f)) {
                            Text(
                                text = state.selectedAlbum?.title ?: "Reader",
                                color = mutedColor,
                                fontSize = 10.5.sp,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis
                            )
                            Text(
                                text = if (chapter != null) "Chapter ${chapter.number}" else "",
                                color = inkColor,
                                fontSize = 14.5.sp,
                                fontWeight = FontWeight.Bold,
                                fontFamily = FontFamily.Serif,
                                maxLines = 1
                            )
                        }
                        IconButton(onClick = { showTocSheet = true }) {
                            Icon(Icons.AutoMirrored.Rounded.FormatListBulleted, contentDescription = "Contents", tint = inkColor)
                        }
                        IconButton(onClick = {
                            searchVisible = !searchVisible
                            if (!searchVisible) searchQuery = ""
                        }) {
                            Icon(Icons.Rounded.Search, contentDescription = "Search", tint = inkColor)
                        }
                        if (!state.hideGlossaryForAlbum) {
                            IconButton(onClick = onOpenGlossary) {
                                Icon(Icons.AutoMirrored.Rounded.MenuBook, contentDescription = "Glossary", tint = inkColor)
                            }
                        }
                        TextButton(
                            onClick = { showCustomizeSheet = true },
                            contentPadding = PaddingValues(horizontal = 8.dp)
                        ) {
                            Text("Aa", color = inkColor, fontSize = 16.sp, fontWeight = FontWeight.Bold, fontFamily = FontFamily.Serif)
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

        // Minimal E-Reader Bottom Bar (pure book nav — NO audio icons, NO line counter)
        AnimatedVisibility(
            visible = chromeVisible && chapter != null,
            enter = slideInVertically(initialOffsetY = { it }) + fadeIn(),
            exit = slideOutVertically(targetOffsetY = { it }) + fadeOut(),
            modifier = Modifier.align(Alignment.BottomCenter)
        ) {
            Surface(
                color = surfaceColor.copy(alpha = 0.98f),
                border = BorderStroke(0.5.dp, borderColor),
                shadowElevation = 6.dp,
                modifier = Modifier.fillMaxWidth()
            ) {
                Column(
                    modifier = Modifier.fillMaxWidth().padding(horizontal = 16.dp, vertical = 8.dp),
                    verticalArrangement = Arrangement.spacedBy(2.dp)
                ) {
                    if (paragraphs.size > 1) {
                        Slider(
                            value = activeDisplayParaIdx.toFloat(),
                            onValueChange = {
                                isDraggingSlider = true
                                dragParagraphIdx = it.toInt().coerceIn(0, (paragraphs.size - 1).coerceAtLeast(0))
                            },
                            onValueChangeFinished = {
                                isDraggingSlider = false
                                val target = dragParagraphIdx
                                scope.launch { listState.scrollToItem(if (target == 0) 0 else target + 1) }
                                paragraphs.getOrNull(target)?.let { onSeekLine(it.firstLineIndex) }
                            },
                            valueRange = 0f..(paragraphs.size - 1).coerceAtLeast(1).toFloat(),
                            colors = SliderDefaults.colors(
                                thumbColor = inkColor,
                                activeTrackColor = inkColor,
                                inactiveTrackColor = borderColor
                            ),
                            modifier = Modifier.fillMaxWidth().height(22.dp)
                        )
                    }
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Text(
                            text = "← Prev",
                            color = if (hasPrevChapter) inkColor else mutedColor.copy(alpha = 0.4f),
                            fontSize = 13.sp,
                            fontWeight = FontWeight.Medium,
                            fontFamily = FontFamily.Serif,
                            modifier = Modifier
                                .clip(RoundedCornerShape(8.dp))
                                .clickable(enabled = hasPrevChapter) { onPrevChapter() }
                                .padding(horizontal = 8.dp, vertical = 6.dp)
                        )
                        Text(
                            text = "$readPct%  •  $timeLeftText",
                            color = mutedColor,
                            fontSize = 11.5.sp,
                            fontWeight = FontWeight.Medium
                        )
                        Text(
                            text = "Next →",
                            color = if (nextChapter != null) inkColor else mutedColor.copy(alpha = 0.4f),
                            fontSize = 13.sp,
                            fontWeight = FontWeight.Medium,
                            fontFamily = FontFamily.Serif,
                            modifier = Modifier
                                .clip(RoundedCornerShape(8.dp))
                                .clickable(enabled = nextChapter != null) { onNextChapter() }
                                .padding(horizontal = 8.dp, vertical = 6.dp)
                        )
                    }
                }
            }
        }

        // Extra-dim night overlay (non-intercepting)
        if (state.readerExtraDim > 0.01f) {
            Box(
                modifier = Modifier
                    .fillMaxSize()
                    .background(Color.Black.copy(alpha = state.readerExtraDim.coerceIn(0f, 0.7f)))
            )
        }
    }

    // In-Reader Table of Contents Sheet
    if (showTocSheet) {
        ModalBottomSheet(
            onDismissRequest = { showTocSheet = false },
            containerColor = surfaceColor,
            dragHandle = { BottomSheetDefaults.DragHandle(color = mutedColor.copy(alpha = 0.4f)) }
        ) {
            Column(
                modifier = Modifier.fillMaxWidth().padding(horizontal = 18.dp).padding(bottom = 24.dp),
                verticalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                Text(
                    "Table of Contents",
                    color = inkColor,
                    fontSize = 18.sp,
                    fontWeight = FontWeight.Bold,
                    fontFamily = FontFamily.Serif
                )
                HorizontalDivider(color = borderColor)
                LazyColumn(
                    modifier = Modifier.heightIn(max = 380.dp),
                    verticalArrangement = Arrangement.spacedBy(2.dp)
                ) {
                    items(state.chapters, key = { it.id }) { ch ->
                        val isCur = ch.id == state.currentChapterId
                        val saved = state.chapterProgress[ch.id] ?: 0
                        val done = ch.lineCount > 0 && saved >= ch.lineCount - 1
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .clip(RoundedCornerShape(8.dp))
                                .background(if (isCur) borderColor else Color.Transparent)
                                .clickable {
                                    showTocSheet = false
                                    chromeVisible = false
                                    onSelectChapter(ch)
                                }
                                .padding(horizontal = 10.dp, vertical = 11.dp),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(10.dp)
                        ) {
                            Text(
                                "${ch.number}",
                                color = if (isCur) inkColor else mutedColor,
                                fontSize = 12.5.sp,
                                fontFamily = FontFamily.Serif,
                                fontWeight = if (isCur) FontWeight.Bold else FontWeight.Normal,
                                modifier = Modifier.width(34.dp)
                            )
                            Text(
                                ch.title,
                                color = if (done && !isCur) mutedColor else inkColor,
                                fontSize = 13.5.sp,
                                fontFamily = FontFamily.Serif,
                                fontWeight = if (isCur) FontWeight.Bold else FontWeight.Normal,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis,
                                modifier = Modifier.weight(1f)
                            )
                            if (done && !isCur) {
                                Text("Read", color = mutedColor, fontSize = 10.5.sp)
                            }
                        }
                    }
                }
            }
        }
    }

    // Long-press Quote Copy/Share dialog
    quoteMenuParagraph?.let { para ->
        AlertDialog(
            onDismissRequest = { quoteMenuParagraph = null },
            containerColor = surfaceColor,
            title = { Text("Passage", color = inkColor, fontWeight = FontWeight.Bold, fontFamily = FontFamily.Serif) },
            text = {
                Text(
                    "\"${para.text.take(260)}${if (para.text.length > 260) "…" else ""}\"",
                    color = inkColor.copy(alpha = 0.85f),
                    fontSize = 13.sp,
                    lineHeight = 19.sp,
                    fontFamily = fontFamily
                )
            },
            confirmButton = {
                TextButton(onClick = {
                    clipboard.setText(AnnotatedString(para.text))
                    onToast("Copied passage")
                    quoteMenuParagraph = null
                }) { Text("Copy", color = inkColor, fontWeight = FontWeight.Bold) }
            },
            dismissButton = {
                TextButton(onClick = {
                    val title = "${state.selectedAlbum?.title ?: "SwarKatha"} — Chapter ${chapter?.number ?: 0}"
                    val send = Intent(Intent.ACTION_SEND).apply {
                        type = "text/plain"
                        putExtra(Intent.EXTRA_TEXT, "\"${para.text}\"\n— $title")
                    }
                    context.startActivity(Intent.createChooser(send, "Share Quote"))
                    quoteMenuParagraph = null
                }) { Text("Share", color = mutedColor) }
            }
        )
    }

    // Read-only Glossary Term Sheet
    selectedTermEntry?.let { entry ->
        var revealed by remember(entry.id, state.spoilerSafeGlossary) { mutableStateOf(!state.spoilerSafeGlossary) }
        ModalBottomSheet(
            onDismissRequest = { selectedTermEntry = null },
            containerColor = surfaceColor,
            dragHandle = { BottomSheetDefaults.DragHandle(color = mutedColor.copy(alpha = 0.4f)) }
        ) {
            Column(
                modifier = Modifier.fillMaxWidth().padding(horizontal = 20.dp).padding(bottom = 28.dp),
                verticalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.SpaceBetween,
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Text(
                        text = entry.term,
                        color = inkColor,
                        fontSize = 20.sp,
                        fontWeight = FontWeight.Bold,
                        fontFamily = FontFamily.Serif,
                        modifier = Modifier.weight(1f)
                    )
                    Surface(
                        shape = RoundedCornerShape(4.dp),
                        color = borderColor
                    ) {
                        Text(
                            text = entry.category.label.uppercase(),
                            color = mutedColor,
                            fontSize = 9.5.sp,
                            fontWeight = FontWeight.Bold,
                            letterSpacing = 0.8.sp,
                            modifier = Modifier.padding(horizontal = 8.dp, vertical = 4.dp)
                        )
                    }
                }

                if (entry.alias.isNotBlank()) {
                    Text("Also known as: ${entry.alias}", color = mutedColor, fontSize = 12.5.sp, fontFamily = fontFamily)
                }

                HorizontalDivider(color = borderColor)

                if (entry.description.isNotBlank()) {
                    if (revealed) {
                        Text(
                            text = entry.description,
                            color = inkColor,
                            fontSize = 14.sp,
                            lineHeight = 21.sp,
                            fontFamily = fontFamily
                        )
                    } else {
                        Surface(
                            shape = RoundedCornerShape(10.dp),
                            color = bgColor,
                            border = BorderStroke(0.75.dp, borderColor),
                            modifier = Modifier.fillMaxWidth().clickable { revealed = true }
                        ) {
                            Text(
                                "Spoiler-safe active — tap to reveal",
                                color = inkColor,
                                fontSize = 12.5.sp,
                                fontWeight = FontWeight.Medium,
                                modifier = Modifier.padding(14.dp)
                            )
                        }
                    }
                } else {
                    Text("No description available.", color = mutedColor, fontSize = 13.sp)
                }

                Row(
                    modifier = Modifier.fillMaxWidth().padding(top = 6.dp),
                    horizontalArrangement = Arrangement.spacedBy(10.dp)
                ) {
                    OutlinedButton(
                        onClick = { selectedTermEntry = null; onOpenGlossary() },
                        modifier = Modifier.weight(1f),
                        shape = RoundedCornerShape(50),
                        border = BorderStroke(0.75.dp, borderColor)
                    ) { Text("Open Glossary", color = inkColor, fontSize = 12.5.sp) }
                    Surface(
                        shape = RoundedCornerShape(50),
                        color = inkColor,
                        modifier = Modifier.weight(0.6f).clickable { selectedTermEntry = null }
                    ) {
                        Box(modifier = Modifier.padding(vertical = 10.dp), contentAlignment = Alignment.Center) {
                            Text("Close", color = bgColor, fontWeight = FontWeight.Bold, fontSize = 13.sp)
                        }
                    }
                }
            }
        }
    }

    // Complete E-Reader `Aa` Display Sheet
    if (showCustomizeSheet) {
        ModalBottomSheet(
            onDismissRequest = { showCustomizeSheet = false },
            containerColor = surfaceColor,
            dragHandle = { BottomSheetDefaults.DragHandle(color = mutedColor.copy(alpha = 0.4f)) }
        ) {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .verticalScroll(rememberScrollState())
                    .padding(horizontal = 20.dp)
                    .padding(bottom = 26.dp),
                verticalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                Text("Reading Display", color = inkColor, fontSize = 18.sp, fontWeight = FontWeight.Bold, fontFamily = FontFamily.Serif)

                // 5 Classic Themes
                Row(
                    modifier = Modifier.fillMaxWidth().horizontalScroll(rememberScrollState()),
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    ReaderTheme.entries.forEach { t ->
                        val selected = state.readerTheme == t
                        Surface(
                            shape = RoundedCornerShape(10.dp),
                            color = Color(t.bgHex),
                            border = BorderStroke(
                                width = if (selected) 2.dp else 0.75.dp,
                                color = if (selected) inkColor else borderColor
                            ),
                            modifier = Modifier.clickable { onThemeChange(t) }
                        ) {
                            Text(
                                text = t.label,
                                color = Color(t.textHex),
                                fontSize = 12.sp,
                                fontWeight = if (selected) FontWeight.Bold else FontWeight.Normal,
                                modifier = Modifier.padding(horizontal = 13.dp, vertical = 8.dp)
                            )
                        }
                    }
                }

                // Serif/Sans + Left/Justify
                Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    FilterChip(
                        selected = state.readerUseSerif,
                        onClick = { onUseSerifChange(true) },
                        label = { Text("Serif", fontSize = 12.sp, fontFamily = FontFamily.Serif) },
                        modifier = Modifier.weight(1f)
                    )
                    FilterChip(
                        selected = !state.readerUseSerif,
                        onClick = { onUseSerifChange(false) },
                        label = { Text("Sans", fontSize = 12.sp) },
                        modifier = Modifier.weight(1f)
                    )
                    FilterChip(
                        selected = state.readerJustifyText,
                        onClick = { onJustifyTextChange(true) },
                        label = { Text("Justify", fontSize = 12.sp) },
                        modifier = Modifier.weight(1f)
                    )
                    FilterChip(
                        selected = !state.readerJustifyText,
                        onClick = { onJustifyTextChange(false) },
                        label = { Text("Left", fontSize = 12.sp) },
                        modifier = Modifier.weight(1f)
                    )
                }

                BookSliderRow("Size", "${state.readerFontSizeSp.roundToInt()}sp", state.readerFontSizeSp, 13f..28f, inkColor, mutedColor, onFontSizeChange)
                BookSliderRow("Spacing", String.format("%.2fx", state.readerLineSpacing), state.readerLineSpacing, 1.25f..2.1f, inkColor, mutedColor, onLineSpacingChange)
                BookSliderRow("Margins", "${state.readerMarginDp}dp", state.readerMarginDp.toFloat(), 12f..42f, inkColor, mutedColor) { onMarginChange(it.roundToInt()) }
                BookSliderRow("Para Gap", "${state.readerParagraphGapDp}dp", state.readerParagraphGapDp.toFloat(), 4f..26f, inkColor, mutedColor) { onParagraphGapChange(it.roundToInt()) }
                BookSliderRow(
                    "Bright",
                    if (state.readerBrightness < 0f) "Auto" else "${(state.readerBrightness * 100).roundToInt()}%",
                    if (state.readerBrightness < 0f) 0.5f else state.readerBrightness,
                    0.05f..1.0f,
                    inkColor,
                    mutedColor,
                    onBrightnessChange
                )
                BookSliderRow("Dim", "${(state.readerExtraDim * 100).roundToInt()}%", state.readerExtraDim, 0f..0.7f, inkColor, mutedColor, onExtraDimChange)

                HorizontalDivider(color = borderColor)

                BookSwitchRow("First-line Paragraph Indent", state.readerIndentParagraphs, inkColor, onIndentParagraphsChange)
                BookSwitchRow("Underline Glossary Terms", state.readerUnderlineGlossary, inkColor, onUnderlineGlossaryChange)
                BookSwitchRow("Focus Reading Ruler", state.readerFocusRuler, inkColor, onFocusRulerChange)
                BookSwitchRow("Volume-Button Scroll", state.readerVolumeScroll, inkColor, onVolumeScrollChange)
                BookSwitchRow("Keep Screen On", state.readerKeepScreenOn, inkColor, onKeepScreenOnChange)
                BookSwitchRow("Subtle Dialogue Markers", state.readerShowSpeakers, inkColor, onShowSpeakersChange)
            }
        }
    }
}

@Composable
private fun BookSliderRow(
    label: String,
    valueText: String,
    value: Float,
    range: ClosedFloatingPointRange<Float>,
    inkColor: Color,
    mutedColor: Color,
    onValueChange: (Float) -> Unit
) {
    Row(
        modifier = Modifier.fillMaxWidth(),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(8.dp)
    ) {
        Text(label, color = mutedColor, fontSize = 11.5.sp, modifier = Modifier.width(62.dp))
        Slider(
            value = value.coerceIn(range.start, range.endInclusive),
            onValueChange = onValueChange,
            valueRange = range,
            modifier = Modifier.weight(1f).height(26.dp),
            colors = SliderDefaults.colors(
                thumbColor = inkColor,
                activeTrackColor = inkColor,
                inactiveTrackColor = mutedColor.copy(alpha = 0.25f)
            )
        )
        Text(valueText, color = inkColor, fontSize = 11.5.sp, fontWeight = FontWeight.SemiBold, modifier = Modifier.width(42.dp))
    }
}

@Composable
private fun BookSwitchRow(
    label: String,
    checked: Boolean,
    inkColor: Color,
    onCheckedChange: (Boolean) -> Unit
) {
    Row(
        modifier = Modifier.fillMaxWidth().padding(vertical = 1.dp),
        horizontalArrangement = Arrangement.SpaceBetween,
        verticalAlignment = Alignment.CenterVertically
    ) {
        Text(label, color = inkColor, fontSize = 13.sp)
        Switch(checked = checked, onCheckedChange = onCheckedChange)
    }
}
