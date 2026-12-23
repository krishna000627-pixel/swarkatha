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
import androidx.compose.foundation.gestures.animateScrollBy
import androidx.compose.foundation.gestures.scrollBy
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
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
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.krishna.swarkatha.data.GlossaryEntry
import com.krishna.swarkatha.data.PlayerUiState
import com.krishna.swarkatha.data.ReaderTheme
import com.krishna.swarkatha.data.SpeakerRole
import com.krishna.swarkatha.ui.components.CleanSearchField
import com.krishna.swarkatha.ui.components.PlayingBars
import com.krishna.swarkatha.ui.components.formatDurationEstimate
import com.krishna.swarkatha.ui.theme.*
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import kotlin.math.roundToInt

private tailrec fun Context.findActivity(): Activity? = when (this) {
    is Activity -> this
    is ContextWrapper -> baseContext.findActivity()
    else -> null
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun ReaderScreen(
    state: PlayerUiState,
    onBack: () -> Unit,
    onTogglePlay: () -> Unit,
    onSeekLine: (Int, Boolean) -> Unit,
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
    val highlightColor = Color(theme.highlightHex)
    val accentColor = if (theme == ReaderTheme.LIGHT || theme == ReaderTheme.SEPIA) Color(0xFFD97706) else AccentAmber
    val fontFamily = if (state.readerUseSerif) FontFamily.Serif else FontFamily.SansSerif

    var chromeVisible by remember { mutableStateOf(true) }
    var searchVisible by remember { mutableStateOf(false) }
    var searchQuery by remember { mutableStateOf("") }
    var showCustomizeSheet by remember { mutableStateOf(false) }
    var showLookupDialog by remember { mutableStateOf(false) }
    var isDraggingSlider by remember { mutableStateOf(false) }
    var dragLine by remember { mutableIntStateOf(state.currentLineIndex) }

    val listState = rememberLazyListState()

    // Keep screen on while Reader Mode is active and enabled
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

    val remainingChars = remember(chapter?.id, state.currentLineIndex) {
        if (chapter == null) 0
        else chapter.lines.drop(state.currentLineIndex).sumOf { it.text.length }
    }
    val timeLeftLabel = formatDurationEstimate(remainingChars, state.globalSpeed)

    // Async glossary matches for the active line
    val currentLineText = state.currentLine?.text.orEmpty()
    val currentLineMatches by produceState(
        initialValue = emptyList<GlossaryEntry>(),
        key1 = currentLineText,
        key2 = state.glossaryEntries,
        key3 = !state.hideGlossaryForAlbum
    ) {
        if (state.hideGlossaryForAlbum || currentLineText.isBlank() || state.glossaryEntries.isEmpty()) {
            value = emptyList()
        } else {
            value = withContext(Dispatchers.Default) {
                state.glossaryEntries.filter { e ->
                    (e.term.length >= 2 && currentLineText.contains(e.term, ignoreCase = true)) ||
                        (e.alias.length >= 3 && currentLineText.contains(e.alias, ignoreCase = true))
                }.take(10)
            }
        }
    }

    // Center the active TTS line vertically whenever it changes while playing (or chapter opens)
    suspend fun scrollItemToCenter(listIndex: Int, animate: Boolean) {
        val layoutInfo = listState.layoutInfo
        val viewportCenter = (layoutInfo.viewportStartOffset + layoutInfo.viewportEndOffset) / 2
        var itemInfo = layoutInfo.visibleItemsInfo.firstOrNull { it.index == listIndex }
        if (itemInfo == null) {
            listState.scrollToItem(listIndex)
            withFrameNanos { }
            val updated = listState.layoutInfo
            val newCenter = (updated.viewportStartOffset + updated.viewportEndOffset) / 2
            itemInfo = updated.visibleItemsInfo.firstOrNull { it.index == listIndex }
            if (itemInfo != null) {
                val delta = (itemInfo.offset + itemInfo.size / 2) - newCenter
                if (animate) listState.animateScrollBy(delta.toFloat())
                else listState.scrollBy(delta.toFloat())
            }
        } else {
            val delta = (itemInfo.offset + itemInfo.size / 2) - viewportCenter
            if (animate) listState.animateScrollBy(delta.toFloat())
            else listState.scrollBy(delta.toFloat())
        }
    }

    // Initial jump on open or chapter switch (offset +1 because index 0 is the chapter header)
    LaunchedEffect(chapter?.id) {
        if (chapter != null && searchQuery.isBlank() && state.currentLineIndex in chapter.lines.indices) {
            withFrameNanos { }
            scrollItemToCenter(state.currentLineIndex + 1, animate = false)
        }
    }

    // Smooth vertical centering on live TTS progression
    LaunchedEffect(state.currentLineIndex, state.isPlaying, searchQuery) {
        if (chapter != null && searchQuery.isBlank() && state.currentLineIndex in chapter.lines.indices) {
            scrollItemToCenter(state.currentLineIndex + 1, animate = true)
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
                    top = 92.dp,
                    bottom = 180.dp,
                    start = state.readerMarginDp.dp,
                    end = state.readerMarginDp.dp
                ),
                verticalArrangement = Arrangement.spacedBy(state.readerParagraphGapDp.dp)
            ) {
                // Chapter title header (index 0)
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
                        val isCurrent = line.index == state.currentLineIndex
                        val roleColor = when (line.role) {
                            SpeakerRole.M -> MaleColor
                            SpeakerRole.F -> FemaleColor
                            SpeakerRole.N -> mutedColor
                        }
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .clip(RoundedCornerShape(10.dp))
                                .background(if (isCurrent) highlightColor else Color.Transparent)
                                .clickable {
                                    if (isCurrent) {
                                        chromeVisible = !chromeVisible
                                    } else {
                                        haptics.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                                        onSeekLine(line.index, state.isPlaying)
                                    }
                                }
                                .padding(horizontal = 10.dp, vertical = 6.dp),
                            horizontalArrangement = Arrangement.spacedBy(8.dp),
                            verticalAlignment = Alignment.Top
                        ) {
                            if (state.readerShowSpeakers && line.role != SpeakerRole.N) {
                                Box(
                                    modifier = Modifier
                                        .padding(top = 5.dp)
                                        .width(3.dp)
                                        .height(18.dp)
                                        .clip(RoundedCornerShape(50))
                                        .background(roleColor.copy(alpha = if (isCurrent) 1f else 0.55f))
                                )
                            }
                            Column(
                                modifier = Modifier.weight(1f),
                                verticalArrangement = Arrangement.spacedBy(3.dp)
                            ) {
                                if (state.readerShowSpeakers && (isCurrent || line.role != SpeakerRole.N)) {
                                    Row(
                                        verticalAlignment = Alignment.CenterVertically,
                                        horizontalArrangement = Arrangement.spacedBy(6.dp)
                                    ) {
                                        if (isCurrent && state.isPlaying) {
                                            PlayingBars(
                                                color = accentColor,
                                                maxHeight = 10.dp,
                                                barWidth = 2.dp,
                                                isPlaying = true
                                            )
                                        }
                                        Text(
                                            text = when (line.role) {
                                                SpeakerRole.M -> "MALE"
                                                SpeakerRole.F -> "FEMALE"
                                                SpeakerRole.N -> "LINE ${line.index + 1}"
                                            },
                                            color = if (isCurrent) accentColor else roleColor.copy(alpha = 0.78f),
                                            fontSize = 9.5.sp,
                                            fontWeight = FontWeight.Bold,
                                            letterSpacing = 0.8.sp
                                        )
                                    }
                                }
                                Text(
                                    text = line.text,
                                    color = if (isCurrent) textColor else textColor.copy(alpha = 0.84f),
                                    fontSize = state.readerFontSizeSp.sp,
                                    lineHeight = (state.readerFontSizeSp * state.readerLineSpacing).sp,
                                    fontWeight = if (isCurrent) FontWeight.SemiBold else FontWeight.Normal,
                                    fontFamily = fontFamily
                                )
                            }
                        }
                    }
                }

                // End-of-chapter Next card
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

        // Compact floating progress indicator when chrome is hidden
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
                color = surfaceColor.copy(alpha = 0.85f),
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

        // Top Chrome Bar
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
                                text = chapter?.title ?: "Reader Mode",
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
                            IconButton(onClick = {
                                if (currentLineMatches.isNotEmpty()) showLookupDialog = true
                                else onOpenGlossary()
                            }) {
                                Icon(
                                    Icons.AutoMirrored.Rounded.MenuBook,
                                    contentDescription = "Glossary",
                                    tint = if (currentLineMatches.isNotEmpty()) accentColor else textColor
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

        // Bottom Chrome Bar
        AnimatedVisibility(
            visible = chromeVisible && chapter != null,
            enter = slideInVertically(initialOffsetY = { it }) + fadeIn(),
            exit = slideOutVertically(targetOffsetY = { it }) + fadeOut(),
            modifier = Modifier.align(Alignment.BottomCenter)
        ) {
            val total = chapter?.lineCount ?: 0
            val activeDisplayLine = if (isDraggingSlider) dragLine else state.currentLineIndex
            val previewSnippet = chapter?.lines?.getOrNull(activeDisplayLine)?.text.orEmpty()

            Surface(
                color = surfaceColor.copy(alpha = 0.96f),
                shadowElevation = 8.dp,
                border = BorderStroke(0.5.dp, mutedColor.copy(alpha = 0.16f)),
                modifier = Modifier.fillMaxWidth()
            ) {
                Column(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(horizontal = 14.dp, vertical = 8.dp),
                    verticalArrangement = Arrangement.spacedBy(2.dp)
                ) {
                    AnimatedVisibility(visible = isDraggingSlider && previewSnippet.isNotBlank()) {
                        Surface(
                            shape = RoundedCornerShape(10.dp),
                            color = bgColor.copy(alpha = 0.92f),
                            border = BorderStroke(0.5.dp, accentColor.copy(alpha = 0.4f)),
                            modifier = Modifier.fillMaxWidth().padding(bottom = 2.dp)
                        ) {
                            Text(
                                text = "Line ${activeDisplayLine + 1}: $previewSnippet",
                                color = textColor,
                                fontSize = 11.5.sp,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis,
                                modifier = Modifier.padding(horizontal = 10.dp, vertical = 5.dp)
                            )
                        }
                    }

                    if (total > 0) {
                        Slider(
                            value = activeDisplayLine.toFloat(),
                            onValueChange = {
                                isDraggingSlider = true
                                dragLine = it.toInt().coerceIn(0, (total - 1).coerceAtLeast(0))
                            },
                            onValueChangeFinished = {
                                isDraggingSlider = false
                                onSeekLine(dragLine, state.isPlaying)
                            },
                            valueRange = 0f..(total - 1).coerceAtLeast(1).toFloat(),
                            colors = SliderDefaults.colors(
                                thumbColor = accentColor,
                                activeTrackColor = accentColor,
                                inactiveTrackColor = mutedColor.copy(alpha = 0.25f)
                            ),
                            modifier = Modifier.fillMaxWidth().height(26.dp)
                        )
                    }

                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.SpaceBetween
                    ) {
                        IconButton(onClick = {
                            haptics.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                            onPrevChapter()
                        }) {
                            Icon(Icons.Rounded.SkipPrevious, contentDescription = "Previous Episode", tint = textColor)
                        }
                        Text(
                            text = if (total > 0) "Line ${activeDisplayLine + 1}/$total • $timeLeftLabel" else "",
                            color = mutedColor,
                            fontSize = 11.5.sp,
                            fontWeight = FontWeight.Medium,
                            maxLines = 1
                        )
                        Surface(
                            shape = CircleShape,
                            color = accentColor,
                            modifier = Modifier
                                .size(44.dp)
                                .clickable {
                                    haptics.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                                    onTogglePlay()
                                }
                        ) {
                            Box(contentAlignment = Alignment.Center) {
                                Icon(
                                    imageVector = if (state.isPlaying) Icons.Rounded.Pause else Icons.Rounded.PlayArrow,
                                    contentDescription = "Play/Pause TTS",
                                    tint = if (theme == ReaderTheme.AMOLED || theme == ReaderTheme.CHARCOAL) Color.Black else Color.White,
                                    modifier = Modifier.size(26.dp)
                                )
                            }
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

    // Inline Glossary Lookup Dialog (read-only)
    if (showLookupDialog) {
        val revealed = remember(state.spoilerSafeGlossary, currentLineMatches) { mutableStateMapOf<String, Boolean>() }
        AlertDialog(
            onDismissRequest = { showLookupDialog = false },
            containerColor = DeepSurface,
            title = { Text("Terms in Current Line", color = TextPrimary, fontWeight = FontWeight.Bold, fontSize = 17.sp) },
            text = {
                LazyColumn(
                    modifier = Modifier.heightIn(max = 320.dp),
                    verticalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    itemsIndexed(currentLineMatches, key = { _, e -> e.id }) { _, entry ->
                        val catColor = glossaryCategoryColor(entry.category)
                        val isRevealed = !state.spoilerSafeGlossary || revealed[entry.id] == true
                        Surface(
                            shape = RoundedCornerShape(12.dp),
                            color = CardSurface,
                            border = BorderStroke(0.5.dp, catColor.copy(alpha = 0.4f)),
                            modifier = Modifier.fillMaxWidth()
                        ) {
                            Column(modifier = Modifier.padding(10.dp), verticalArrangement = Arrangement.spacedBy(4.dp)) {
                                Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                                    Text(entry.term, color = TextPrimary, fontWeight = FontWeight.Bold, fontSize = 13.5.sp)
                                    Text(entry.category.label.uppercase(), color = catColor, fontSize = 9.sp, fontWeight = FontWeight.Bold)
                                }
                                if (entry.alias.isNotBlank()) {
                                    Text(entry.alias, color = AccentAmber, fontSize = 11.5.sp)
                                }
                                if (entry.description.isNotBlank()) {
                                    if (isRevealed) {
                                        Text(entry.description, color = TextSecondary, fontSize = 12.sp, lineHeight = 16.sp)
                                    } else {
                                        Text(
                                            "Tap to reveal lore",
                                            color = AccentAmber,
                                            fontSize = 11.sp,
                                            fontWeight = FontWeight.SemiBold,
                                            modifier = Modifier.clickable { revealed[entry.id] = true }.padding(vertical = 2.dp)
                                        )
                                    }
                                }
                            }
                        }
                    }
                }
            },
            confirmButton = {
                TextButton(onClick = { showLookupDialog = false; onOpenGlossary() }) {
                    Text("Full Glossary", color = AccentAmber)
                }
            },
            dismissButton = {
                TextButton(onClick = { showLookupDialog = false }) { Text("Close", color = TextSecondary) }
            }
        )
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

                // Theme Chips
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

                ReaderSliderRow(
                    label = "Font Size",
                    valueText = "${state.readerFontSizeSp.roundToInt()}sp",
                    value = state.readerFontSizeSp,
                    range = 13f..28f,
                    onValueChange = onFontSizeChange
                )
                ReaderSliderRow(
                    label = "Line Spacing",
                    valueText = String.format("%.2fx", state.readerLineSpacing),
                    value = state.readerLineSpacing,
                    range = 1.2f..2.0f,
                    onValueChange = onLineSpacingChange
                )
                ReaderSliderRow(
                    label = "Side Margin",
                    valueText = "${state.readerMarginDp}dp",
                    value = state.readerMarginDp.toFloat(),
                    range = 10f..40f,
                    onValueChange = { onMarginChange(it.roundToInt()) }
                )
                ReaderSliderRow(
                    label = "Gap",
                    valueText = "${state.readerParagraphGapDp}dp",
                    value = state.readerParagraphGapDp.toFloat(),
                    range = 6f..26f,
                    onValueChange = { onParagraphGapChange(it.roundToInt()) }
                )
                ReaderSliderRow(
                    label = "Extra Dim",
                    valueText = "${(state.readerExtraDim * 100).roundToInt()}%",
                    value = state.readerExtraDim,
                    range = 0f..0.7f,
                    onValueChange = onExtraDimChange
                )

                HorizontalDivider(color = GlassStroke)

                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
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
