package com.krishna.swarkatha.ui.screens

import android.content.Intent
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.ArrowBack
import androidx.compose.material.icons.rounded.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.krishna.swarkatha.data.BookmarkItem
import com.krishna.swarkatha.data.PlayerUiState
import com.krishna.swarkatha.ui.theme.*
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

@Composable
fun BookmarksScreen(
    state: PlayerUiState,
    onBack: () -> Unit,
    onJumpToBookmark: (BookmarkItem) -> Unit,
    onRemoveBookmark: (BookmarkItem) -> Unit,
    onUpdateNote: (bookmarkId: String, note: String) -> Unit,
    onClearNovelBookmarks: (albumId: String) -> Unit
) {
    val context = LocalContext.current
    var scopeCurrentNovel by remember { mutableStateOf(state.selectedAlbumId != null) }
    var search by remember { mutableStateOf("") }
    var editingBookmark by remember { mutableStateOf<BookmarkItem?>(null) }
    var confirmClear by remember { mutableStateOf(false) }

    val activeAlbumId = state.selectedAlbumId
    val filtered = remember(state.bookmarks, scopeCurrentNovel, activeAlbumId, search) {
        val q = search.trim()
        state.bookmarks.filter { bm ->
            val bAlbum = bm.albumId.ifBlank { bm.chapterId.substringBefore("__", "") }
            val inScope = !scopeCurrentNovel || activeAlbumId == null || bAlbum == activeAlbumId
            val matchesQuery = q.isEmpty() ||
                bm.text.contains(q, ignoreCase = true) ||
                bm.note.contains(q, ignoreCase = true) ||
                bm.chapterTitle.contains(q, ignoreCase = true) ||
                bm.chapterNumber.toString().contains(q)
            inScope && matchesQuery
        }
    }

    Column(
        modifier = Modifier
            .fillMaxSize()
            .background(ObsidianBg)
    ) {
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
                Text("Bookmarks", color = TextPrimary, fontSize = 20.sp, fontWeight = FontWeight.ExtraBold)
                Text(
                    "${filtered.size} saved line${if (filtered.size == 1) "" else "s"}",
                    color = AccentAmber,
                    fontSize = 11.5.sp
                )
            }
            if (filtered.isNotEmpty()) {
                IconButton(
                    onClick = {
                        val exportText = filtered.joinToString("\n\n") { bm ->
                            val noteLine = if (bm.note.isNotBlank()) "\nNote: ${bm.note}" else ""
                            "Ep ${bm.chapterNumber} • Line ${bm.lineIndex + 1} [${bm.roleCode}]\n${bm.text}$noteLine"
                        }
                        val share = Intent(Intent.ACTION_SEND).apply {
                            type = "text/plain"
                            putExtra(Intent.EXTRA_SUBJECT, "SwarKatha Bookmarks")
                            putExtra(Intent.EXTRA_TEXT, exportText)
                        }
                        context.startActivity(Intent.createChooser(share, "Share Bookmarks"))
                    }
                ) {
                    Icon(Icons.Rounded.Share, contentDescription = "Share Bookmarks", tint = AccentAmber)
                }
                if (activeAlbumId != null && scopeCurrentNovel) {
                    IconButton(onClick = { confirmClear = true }) {
                        Icon(Icons.Rounded.DeleteSweep, contentDescription = "Clear Novel Bookmarks", tint = MoodBattle)
                    }
                }
            }
        }

        Column(
            modifier = Modifier
                .weight(1f)
                .fillMaxWidth()
                .padding(horizontal = 16.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                FilterChip(
                    selected = scopeCurrentNovel,
                    onClick = { scopeCurrentNovel = true },
                    label = { Text("This Novel", fontSize = 12.sp) }
                )
                FilterChip(
                    selected = !scopeCurrentNovel,
                    onClick = { scopeCurrentNovel = false },
                    label = { Text("All Novels (${state.bookmarks.size})", fontSize = 12.sp) }
                )
            }

            OutlinedTextField(
                value = search,
                onValueChange = { search = it },
                modifier = Modifier.fillMaxWidth().height(50.dp),
                singleLine = true,
                placeholder = { Text("Search bookmarks or notes...", color = TextMuted, fontSize = 13.sp) },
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

            if (filtered.isEmpty()) {
                Surface(
                    shape = RoundedCornerShape(18.dp),
                    color = CardSurface,
                    border = BorderStroke(0.75.dp, GlassStroke),
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Column(
                        modifier = Modifier.padding(28.dp),
                        horizontalAlignment = Alignment.CenterHorizontally,
                        verticalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        Icon(Icons.Rounded.BookmarkBorder, contentDescription = null, tint = TextMuted, modifier = Modifier.size(36.dp))
                        Text("No bookmarks yet", fontWeight = FontWeight.Bold, color = TextPrimary)
                        Text(
                            "Tap the bookmark icon inside the Player or next to any line in Script mode to save favorite moments.",
                            color = TextSecondary,
                            fontSize = 12.5.sp,
                            lineHeight = 18.sp
                        )
                    }
                }
            } else {
                LazyColumn(
                    modifier = Modifier.weight(1f).fillMaxWidth(),
                    contentPadding = PaddingValues(bottom = 28.dp),
                    verticalArrangement = Arrangement.spacedBy(10.dp)
                ) {
                    itemsIndexed(filtered, key = { idx, bm -> "${bm.id}_$idx" }) { _, bm ->
                        val roleColor = when (bm.roleCode.uppercase()) {
                            "M" -> MaleColor
                            "F" -> FemaleColor
                            else -> NarratorColor
                        }
                        val bAlbumId = bm.albumId.ifBlank { bm.chapterId.substringBefore("__", "") }
                        val albumTitle = state.albums.firstOrNull { it.id == bAlbumId }?.title

                        Surface(
                            modifier = Modifier
                                .fillMaxWidth()
                                .clickable { onJumpToBookmark(bm) },
                            shape = RoundedCornerShape(16.dp),
                            color = CardSurface,
                            border = BorderStroke(0.75.dp, GlassStroke)
                        ) {
                            Column(
                                modifier = Modifier.padding(14.dp),
                                verticalArrangement = Arrangement.spacedBy(6.dp)
                            ) {
                                Row(
                                    modifier = Modifier.fillMaxWidth(),
                                    horizontalArrangement = Arrangement.SpaceBetween,
                                    verticalAlignment = Alignment.CenterVertically
                                ) {
                                    Row(
                                        verticalAlignment = Alignment.CenterVertically,
                                        horizontalArrangement = Arrangement.spacedBy(6.dp),
                                        modifier = Modifier.weight(1f)
                                    ) {
                                        Box(
                                            modifier = Modifier
                                                .clip(RoundedCornerShape(6.dp))
                                                .background(roleColor.copy(alpha = 0.2f))
                                                .padding(horizontal = 6.dp, vertical = 2.dp)
                                        ) {
                                            Text(bm.roleCode, color = roleColor, fontSize = 10.sp, fontWeight = FontWeight.Bold)
                                        }
                                        Text(
                                            text = "Ep ${bm.chapterNumber} • Line ${bm.lineIndex + 1}",
                                            color = AccentAmber,
                                            fontSize = 11.5.sp,
                                            fontWeight = FontWeight.Bold
                                        )
                                        if (!scopeCurrentNovel && !albumTitle.isNullOrBlank()) {
                                            Text(
                                                "• $albumTitle",
                                                color = TextMuted,
                                                fontSize = 11.sp,
                                                maxLines = 1,
                                                overflow = TextOverflow.Ellipsis
                                            )
                                        }
                                    }
                                    Row {
                                        IconButton(onClick = { editingBookmark = bm }, modifier = Modifier.size(30.dp)) {
                                            Icon(Icons.Rounded.EditNote, contentDescription = "Edit Note", tint = TextSecondary, modifier = Modifier.size(18.dp))
                                        }
                                        IconButton(onClick = { onRemoveBookmark(bm) }, modifier = Modifier.size(30.dp)) {
                                            Icon(Icons.Rounded.DeleteOutline, contentDescription = "Delete", tint = TextMuted, modifier = Modifier.size(17.dp))
                                        }
                                    }
                                }

                                Text(
                                    text = bm.text,
                                    color = TextPrimary,
                                    fontSize = 13.5.sp,
                                    lineHeight = 19.sp,
                                    maxLines = 4,
                                    overflow = TextOverflow.Ellipsis
                                )

                                if (bm.note.isNotBlank()) {
                                    Surface(
                                        shape = RoundedCornerShape(10.dp),
                                        color = AccentOrange.copy(alpha = 0.14f)
                                    ) {
                                        Text(
                                            text = "Note: ${bm.note}",
                                            color = AccentAmber,
                                            fontSize = 11.5.sp,
                                            modifier = Modifier.padding(horizontal = 8.dp, vertical = 5.dp)
                                        )
                                    }
                                }

                                if (bm.createdAt > 0L) {
                                    val dateStr = remember(bm.createdAt) {
                                        SimpleDateFormat("dd MMM, hh:mm a", Locale.getDefault()).format(Date(bm.createdAt))
                                    }
                                    Text(dateStr, color = TextMuted, fontSize = 10.sp)
                                }
                            }
                        }
                    }
                }
            }
        }
    }

    editingBookmark?.let { bm ->
        var noteText by remember(bm.id) { mutableStateOf(bm.note) }
        AlertDialog(
            onDismissRequest = { editingBookmark = null },
            containerColor = DeepSurface,
            title = { Text("Bookmark Note", color = TextPrimary, fontWeight = FontWeight.Bold) },
            text = {
                Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    Text(bm.text, color = TextSecondary, fontSize = 12.sp, maxLines = 2, overflow = TextOverflow.Ellipsis)
                    OutlinedTextField(
                        value = noteText,
                        onValueChange = { noteText = it },
                        label = { Text("Your note") },
                        placeholder = { Text("Why you saved this line...") },
                        minLines = 2,
                        maxLines = 4,
                        modifier = Modifier.fillMaxWidth()
                    )
                }
            },
            confirmButton = {
                Button(
                    onClick = {
                        onUpdateNote(bm.id, noteText)
                        editingBookmark = null
                    },
                    colors = ButtonDefaults.buttonColors(containerColor = AccentOrange, contentColor = Color.White)
                ) { Text("Save") }
            },
            dismissButton = {
                TextButton(onClick = { editingBookmark = null }) { Text("Cancel", color = TextSecondary) }
            }
        )
    }

    if (confirmClear && activeAlbumId != null) {
        AlertDialog(
            onDismissRequest = { confirmClear = false },
            containerColor = DeepSurface,
            title = { Text("Clear Bookmarks?", color = TextPrimary, fontWeight = FontWeight.Bold) },
            text = { Text("Remove all bookmarks saved for ${state.selectedAlbum?.title ?: "this novel"}?", color = TextSecondary) },
            confirmButton = {
                Button(
                    onClick = {
                        onClearNovelBookmarks(activeAlbumId)
                        confirmClear = false
                    },
                    colors = ButtonDefaults.buttonColors(containerColor = MoodBattle, contentColor = Color.White)
                ) { Text("Clear All") }
            },
            dismissButton = {
                TextButton(onClick = { confirmClear = false }) { Text("Cancel", color = TextSecondary) }
            }
        )
    }
}
