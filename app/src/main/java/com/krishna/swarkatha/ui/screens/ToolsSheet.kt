package com.krishna.swarkatha.ui.screens

import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.krishna.swarkatha.data.GlossaryRule
import com.krishna.swarkatha.data.PlayerUiState
import com.krishna.swarkatha.ui.theme.*

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun ToolsSheet(
    state: PlayerUiState,
    onDismiss: () -> Unit,
    onScanAlbum: () -> Unit,
    onFixAlbum: () -> Unit,
    onAddGlossaryRule: (find: String, replace: String) -> Unit,
    onRemoveGlossaryRule: (GlossaryRule) -> Unit,
    onAddChaptersClick: () -> Unit
) {
    var findInput by remember { mutableStateOf("") }
    var replaceInput by remember { mutableStateOf("") }

    ModalBottomSheet(
        onDismissRequest = onDismiss,
        containerColor = DeepSurface,
        contentColor = TextPrimary
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .verticalScroll(rememberScrollState())
                .padding(horizontal = 20.dp, vertical = 10.dp)
                .padding(bottom = 30.dp),
            verticalArrangement = Arrangement.spacedBy(14.dp)
        ) {
            Text("Bug Finder & Glossary Fixer", style = MaterialTheme.typography.headlineMedium)

            // Scan & Fix actions
            Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                FilledTonalButton(
                    onClick = onScanAlbum,
                    modifier = Modifier.weight(1f),
                    shape = RoundedCornerShape(14.dp),
                    colors = ButtonDefaults.filledTonalButtonColors(containerColor = CardElevated, contentColor = AccentAmber)
                ) {
                    Icon(Icons.Rounded.Search, contentDescription = null, modifier = Modifier.size(18.dp))
                    Spacer(Modifier.width(6.dp))
                    Text("Scan Chapters")
                }
                Button(
                    onClick = onFixAlbum,
                    modifier = Modifier.weight(1f),
                    shape = RoundedCornerShape(14.dp),
                    colors = ButtonDefaults.buttonColors(containerColor = AccentOrange, contentColor = ObsidianBg)
                ) {
                    Icon(Icons.Rounded.AutoFixHigh, contentDescription = null, modifier = Modifier.size(18.dp))
                    Spacer(Modifier.width(6.dp))
                    Text("Fix All", fontWeight = FontWeight.Bold)
                }
            }

            // Audit report card
            state.auditReport?.let { rep ->
                Surface(shape = RoundedCornerShape(16.dp), color = CardSurface, modifier = Modifier.fillMaxWidth()) {
                    Column(modifier = Modifier.padding(14.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
                        Text("Scanned ${rep.chaptersScanned} chapter(s)", fontWeight = FontWeight.Bold, color = AccentAmber)
                        Text("• Empty segments: ${rep.emptySegments}", style = MaterialTheme.typography.bodyMedium)
                        Text("• Untagged dialogue lines: ${rep.untaggedDialogueLines}", style = MaterialTheme.typography.bodyMedium)
                        Text("• Missing BGM fields: ${rep.missingBgmFields}", style = MaterialTheme.typography.bodyMedium)
                        Text("• Stray CJK characters: ${rep.strayCjkChars}", style = MaterialTheme.typography.bodyMedium)
                        Text("• Glossary matches found: ${rep.glossaryHits}", style = MaterialTheme.typography.bodyMedium, color = if (rep.glossaryHits > 0) AccentOrange else TextSecondary)
                        rep.lastFixSummary?.let {
                            Spacer(Modifier.height(4.dp))
                            Text(it, color = MoodCalm, fontSize = 12.sp, fontWeight = FontWeight.SemiBold)
                        }
                        rep.sampleNotes.forEach { note ->
                            Text("  - $note", color = TextMuted, fontSize = 11.sp)
                        }
                    }
                }
            }

            // Glossary rules editor
            Surface(shape = RoundedCornerShape(16.dp), color = CardSurface, modifier = Modifier.fillMaxWidth()) {
                Column(modifier = Modifier.padding(14.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    Text("Glossary Rules (Find → Replace)", style = MaterialTheme.typography.titleMedium)
                    state.glossaryRules.forEach { rule ->
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.SpaceBetween
                        ) {
                            Text("${rule.find}  →  ${rule.replace}", style = MaterialTheme.typography.bodyMedium, modifier = Modifier.weight(1f))
                            IconButton(onClick = { onRemoveGlossaryRule(rule) }, modifier = Modifier.size(28.dp)) {
                                Icon(Icons.Rounded.Close, contentDescription = "Remove", tint = TextMuted, modifier = Modifier.size(16.dp))
                            }
                        }
                    }
                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalAlignment = Alignment.CenterVertically) {
                        OutlinedTextField(
                            value = findInput,
                            onValueChange = { findInput = it },
                            modifier = Modifier.weight(1f),
                            singleLine = true,
                            label = { Text("Find") }
                        )
                        OutlinedTextField(
                            value = replaceInput,
                            onValueChange = { replaceInput = it },
                            modifier = Modifier.weight(1f),
                            singleLine = true,
                            label = { Text("Replace") }
                        )
                    }
                    Button(
                        onClick = {
                            if (findInput.isNotBlank()) {
                                onAddGlossaryRule(findInput.trim(), replaceInput.trim())
                                findInput = ""
                                replaceInput = ""
                            }
                        },
                        modifier = Modifier.fillMaxWidth(),
                        shape = RoundedCornerShape(12.dp),
                        colors = ButtonDefaults.buttonColors(containerColor = CardElevated, contentColor = AccentAmber)
                    ) {
                        Text("+ Add Glossary Rule")
                    }
                }
            }

            // How to Add More Chapters Card
            Surface(shape = RoundedCornerShape(16.dp), color = CardSurface, modifier = Modifier.fillMaxWidth()) {
                Column(modifier = Modifier.padding(14.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    Text("How to Add More Chapters", style = MaterialTheme.typography.titleMedium)
                    Text(
                        "1. Name files ch_242.json, ch_243.json (JSON array of segments with mode, script, bgm, sfx).\n" +
                            "2. On Library, tap \"+ Add to Album\" to import new chapters directly into the current album.\n" +
                            "3. Or drop a full .zip with album.json, cover.png, bgm/<mood>/*.mp3, sfx/*.wav, and chapters/*.json.",
                        style = MaterialTheme.typography.bodyMedium,
                        color = TextSecondary
                    )
                    Button(
                        onClick = onAddChaptersClick,
                        modifier = Modifier.fillMaxWidth(),
                        shape = RoundedCornerShape(12.dp),
                        colors = ButtonDefaults.buttonColors(containerColor = AccentOrange, contentColor = ObsidianBg)
                    ) {
                        Icon(Icons.Rounded.UploadFile, contentDescription = null, modifier = Modifier.size(18.dp))
                        Spacer(Modifier.width(6.dp))
                        Text("Import Chapters Now", fontWeight = FontWeight.Bold)
                    }
                }
            }
        }
    }
}
