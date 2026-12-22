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
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.MenuBook
import androidx.compose.material.icons.automirrored.rounded.VolumeUp
import androidx.compose.material.icons.rounded.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalClipboardManager
import androidx.compose.ui.text.AnnotatedString
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.krishna.swarkatha.data.*
import com.krishna.swarkatha.ui.components.formatBytes
import com.krishna.swarkatha.ui.theme.*

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun CastSheet(
    state: PlayerUiState,
    onDismiss: () -> Unit,
    onApplyPreset: (VoicePreset) -> Unit,
    onUpdateCast: (SpeakerRole, CastVoiceConfig) -> Unit,
    onResetCastRole: (SpeakerRole) -> Unit,
    onTestSingleVoice: (SpeakerRole) -> Unit,
    onTestThreeVoices: () -> Unit,
    onApplyGlossaryLiveChange: (Boolean) -> Unit,
    onLinePauseMsChange: (Int) -> Unit,
    onAutoNextChapterChange: (Boolean) -> Unit,
    onSetSleepTimerMinutes: (Int) -> Unit,
    onBgmEnabledChange: (Boolean) -> Unit,
    onBgmVolumeChange: (Float) -> Unit,
    onSfxEnabledChange: (Boolean) -> Unit,
    onPreviewBgmGroup: (String) -> Unit,
    onStopBgmPreview: () -> Unit,
    onPreviewSfxCue: (String) -> Unit,
    onImportBgmGroup: (groupName: String) -> Unit,
    onPreloadEnabledChange: (Boolean) -> Unit,
    onWakeLockEnabledChange: (Boolean) -> Unit,
    onOpenBatterySettings: () -> Unit,
    onTriggerPreload10: () -> Unit,
    onExportBackup: () -> Unit,
    onRestoreBackup: () -> Unit,
    onOpenTools: () -> Unit,
    onClearCache: () -> Unit,
    onClearCrashLog: () -> Unit = {},
    onCopyToast: (String) -> Unit = {}
) {
    val clipboard = LocalClipboardManager.current
    var selectedTab by remember { mutableIntStateOf(0) }
    var bgmGroupInput by remember { mutableStateOf("calm") }

    ModalBottomSheet(
        onDismissRequest = {
            onStopBgmPreview()
            onDismiss()
        },
        containerColor = DeepSurface,
        contentColor = TextPrimary,
        dragHandle = { BottomSheetDefaults.DragHandle(color = Color(0x44FFFFFF)) }
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 20.dp)
                .padding(bottom = 28.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Column {
                    Text("Settings", style = MaterialTheme.typography.headlineMedium, fontWeight = FontWeight.ExtraBold)
                    Text(state.ttsStatusText, style = MaterialTheme.typography.bodyMedium, color = AccentAmber, fontSize = 11.5.sp)
                }
                Button(
                    onClick = onTestThreeVoices,
                    colors = ButtonDefaults.buttonColors(containerColor = AccentOrange, contentColor = Color.White),
                    shape = RoundedCornerShape(12.dp)
                ) {
                    Icon(Icons.Rounded.PlayArrow, contentDescription = null, modifier = Modifier.size(18.dp))
                    Spacer(Modifier.width(4.dp))
                    Text("Test 3", fontWeight = FontWeight.Bold)
                }
            }

            // Segmented Tabs: Voices | Audio | System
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
                    listOf("Voices", "Audio", "System").forEachIndexed { idx, label ->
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
                                fontSize = 12.5.sp,
                                fontWeight = if (active) FontWeight.Bold else FontWeight.Medium
                            )
                        }
                    }
                }
            }

            AnimatedContent(
                targetState = selectedTab,
                transitionSpec = { fadeIn() togetherWith fadeOut() },
                label = "settings_tab"
            ) { tab ->
                Column(
                    modifier = Modifier
                        .fillMaxWidth()
                        .heightIn(max = 460.dp)
                        .verticalScroll(rememberScrollState()),
                    verticalArrangement = Arrangement.spacedBy(12.dp)
                ) {
                    when (tab) {
                        0 -> {
                            // Playback pacing & live glossary
                            Surface(shape = RoundedCornerShape(18.dp), color = CardSurface, border = BorderStroke(0.75.dp, GlassStroke), modifier = Modifier.fillMaxWidth()) {
                                Column(modifier = Modifier.padding(14.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                                    Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween, verticalAlignment = Alignment.CenterVertically) {
                                        Column(modifier = Modifier.weight(1f)) {
                                            Text("Live Glossary TTS", fontSize = 13.5.sp, fontWeight = FontWeight.SemiBold)
                                            Text("Apply pronunciation rules without altering JSON", fontSize = 11.sp, color = TextMuted)
                                        }
                                        Switch(checked = state.applyGlossaryLive, onCheckedChange = onApplyGlossaryLiveChange)
                                    }
                                    Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween, verticalAlignment = Alignment.CenterVertically) {
                                        Text("Auto-advance next chapter", fontSize = 13.5.sp)
                                        Switch(checked = state.autoNextChapter, onCheckedChange = onAutoNextChapterChange)
                                    }
                                    Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                                        Text("Pause", modifier = Modifier.width(44.dp), style = MaterialTheme.typography.labelMedium, color = TextMuted)
                                        Slider(
                                            value = state.linePauseMs.toFloat(),
                                            onValueChange = { onLinePauseMsChange(it.toInt()) },
                                            valueRange = 0f..900f,
                                            modifier = Modifier.weight(1f),
                                            colors = SliderDefaults.colors(thumbColor = AccentAmber, activeTrackColor = AccentOrange)
                                        )
                                        Text("${state.linePauseMs}ms", modifier = Modifier.width(50.dp), style = MaterialTheme.typography.labelMedium, color = AccentAmber)
                                    }
                                }
                            }

                            // Pitch Presets
                            Text("VOICE PRESETS", style = MaterialTheme.typography.labelMedium, color = TextMuted)
                            Row(
                                modifier = Modifier.fillMaxWidth().horizontalScroll(rememberScrollState()),
                                horizontalArrangement = Arrangement.spacedBy(8.dp)
                            ) {
                                VoicePreset.ALL.forEach { preset ->
                                    FilledTonalButton(
                                        onClick = { onApplyPreset(preset) },
                                        shape = RoundedCornerShape(12.dp),
                                        colors = ButtonDefaults.filledTonalButtonColors(containerColor = CardElevated, contentColor = AccentAmber)
                                    ) {
                                        Text(preset.name, fontSize = 12.sp, fontWeight = FontWeight.SemiBold)
                                    }
                                }
                            }

                            SpeakerRole.entries.forEach { role ->
                                val cfg = state.castConfigs[role] ?: CastVoiceConfig(rate = role.defaultRate, pitch = role.defaultPitch)
                                val accent = when (role) {
                                    SpeakerRole.M -> MaleColor
                                    SpeakerRole.F -> FemaleColor
                                    SpeakerRole.N -> NarratorColor
                                }
                                SpeakerConfigCard(
                                    role = role,
                                    accent = accent,
                                    config = cfg,
                                    voices = state.availableVoices,
                                    onUpdate = { onUpdateCast(role, it) },
                                    onTest = { onTestSingleVoice(role) },
                                    onReset = { onResetCastRole(role) }
                                )
                            }
                        }

                        1 -> {
                            // Sleep Timer selector
                            Surface(shape = RoundedCornerShape(18.dp), color = CardSurface, border = BorderStroke(0.75.dp, GlassStroke), modifier = Modifier.fillMaxWidth()) {
                                Column(modifier = Modifier.padding(14.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                                    Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                                        Icon(Icons.Rounded.Bedtime, contentDescription = null, tint = AccentAmber, modifier = Modifier.size(18.dp))
                                        Text("Sleep Timer", style = MaterialTheme.typography.titleMedium)
                                    }
                                    Row(
                                        modifier = Modifier.fillMaxWidth().horizontalScroll(rememberScrollState()),
                                        horizontalArrangement = Arrangement.spacedBy(6.dp)
                                    ) {
                                        listOf(0 to "Off", 15 to "15m", 30 to "30m", 45 to "45m", 60 to "60m", -1 to "End Ch").forEach { (mins, label) ->
                                            val selected = if (mins == -1) state.sleepTimerEndOfChapter else !state.sleepTimerEndOfChapter && state.sleepTimerRemainingMin == mins
                                            FilterChip(selected = selected, onClick = { onSetSleepTimerMinutes(mins) }, label = { Text(label, fontSize = 11.5.sp) })
                                        }
                                    }
                                }
                            }

                            // BGM Groups
                            Surface(shape = RoundedCornerShape(18.dp), color = CardSurface, border = BorderStroke(0.75.dp, GlassStroke), modifier = Modifier.fillMaxWidth()) {
                                Column(modifier = Modifier.padding(14.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
                                    Text("BGM Groups (Multi-Track)", style = MaterialTheme.typography.titleMedium)
                                    Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween, verticalAlignment = Alignment.CenterVertically) {
                                        Text("Loop / Rotate BGM", style = MaterialTheme.typography.bodyMedium)
                                        Switch(checked = state.bgmEnabled, onCheckedChange = onBgmEnabledChange)
                                    }
                                    Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                                        Text("Vol", style = MaterialTheme.typography.labelMedium, color = TextMuted)
                                        Slider(
                                            value = state.bgmVolume,
                                            onValueChange = onBgmVolumeChange,
                                            valueRange = 0f..0.75f,
                                            modifier = Modifier.weight(1f),
                                            colors = SliderDefaults.colors(thumbColor = AccentAmber, activeTrackColor = AccentOrange)
                                        )
                                        Text("${(state.bgmVolume * 100).toInt()}%", style = MaterialTheme.typography.labelMedium, color = AccentAmber)
                                    }
                                    Row(modifier = Modifier.fillMaxWidth().horizontalScroll(rememberScrollState()), horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                                        listOf("calm", "tense", "battle", "sad", "mystery").forEach { g ->
                                            val cnt = state.selectedAlbum?.bgmGroups?.get(g) ?: 0
                                            FilterChip(
                                                selected = bgmGroupInput.equals(g, true),
                                                onClick = { bgmGroupInput = g },
                                                label = { Text(if (cnt > 0) "$g ($cnt)" else g, fontSize = 11.sp) }
                                            )
                                        }
                                    }
                                    Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                                        OutlinedTextField(value = bgmGroupInput, onValueChange = { bgmGroupInput = it }, modifier = Modifier.weight(1f), singleLine = true, label = { Text("Group name") })
                                        IconButton(
                                            onClick = { onPreviewBgmGroup(bgmGroupInput.trim().ifBlank { "calm" }) },
                                            modifier = Modifier.size(44.dp).clip(RoundedCornerShape(12.dp)).background(CardElevated)
                                        ) {
                                            Icon(Icons.Rounded.PlayArrow, contentDescription = "Preview BGM", tint = AccentAmber)
                                        }
                                        Button(
                                            onClick = { onImportBgmGroup(bgmGroupInput.trim().ifBlank { "calm" }) },
                                            colors = ButtonDefaults.buttonColors(containerColor = AccentOrange, contentColor = Color.White)
                                        ) { Text("Add") }
                                    }
                                }
                            }

                            // SFX Cues preview
                            Surface(shape = RoundedCornerShape(18.dp), color = CardSurface, border = BorderStroke(0.75.dp, GlassStroke), modifier = Modifier.fillMaxWidth()) {
                                Column(modifier = Modifier.padding(14.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                                    Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween, verticalAlignment = Alignment.CenterVertically) {
                                        Text("Sound Effects (SFX)", style = MaterialTheme.typography.titleMedium)
                                        Switch(checked = state.sfxEnabled, onCheckedChange = onSfxEnabledChange)
                                    }
                                    val cues = state.selectedAlbum?.sfxCues.orEmpty()
                                    if (cues.isEmpty()) {
                                        Text("No SFX cues loaded for this novel.", color = TextMuted, fontSize = 12.sp)
                                    } else {
                                        Text("Tap any cue to preview:", color = TextSecondary, fontSize = 11.5.sp)
                                        Row(modifier = Modifier.fillMaxWidth().horizontalScroll(rememberScrollState()), horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                                            cues.forEach { cue ->
                                                AssistChip(
                                                    onClick = { onPreviewSfxCue(cue) },
                                                    label = { Text(cue, fontSize = 11.sp) },
                                                    leadingIcon = { Icon(Icons.AutoMirrored.Rounded.VolumeUp, contentDescription = null, modifier = Modifier.size(14.dp), tint = AccentAmber) }
                                                )
                                            }
                                        }
                                    }
                                }
                            }
                        }

                        else -> {
                            // Reliability Center
                            Surface(shape = RoundedCornerShape(18.dp), color = CardSurface, border = BorderStroke(0.75.dp, GlassStroke), modifier = Modifier.fillMaxWidth()) {
                                Column(modifier = Modifier.padding(14.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
                                    Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                                        Icon(Icons.Rounded.Shield, contentDescription = null, tint = AccentAmber, modifier = Modifier.size(20.dp))
                                        Text("Reliability Center", style = MaterialTheme.typography.titleMedium)
                                    }
                                    Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween, verticalAlignment = Alignment.CenterVertically) {
                                        Column(modifier = Modifier.weight(1f)) {
                                            Text("Battery Optimization", style = MaterialTheme.typography.bodyLarge.copy(fontSize = 14.sp))
                                            Text(
                                                if (state.isBatteryUnrestricted) "Unrestricted (Safe for background preload)" else "Restricted (May pause preload)",
                                                fontSize = 12.sp,
                                                color = if (state.isBatteryUnrestricted) SuccessGreen else AccentAmber
                                            )
                                        }
                                        FilledTonalButton(onClick = onOpenBatterySettings, shape = RoundedCornerShape(10.dp)) {
                                            Text(if (state.isBatteryUnrestricted) "OK" else "Fix", fontSize = 12.sp)
                                        }
                                    }
                                    Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween, verticalAlignment = Alignment.CenterVertically) {
                                        Text("Keep CPU Awake (WakeLock)", style = MaterialTheme.typography.bodyMedium)
                                        Switch(checked = state.wakeLockEnabled, onCheckedChange = onWakeLockEnabledChange)
                                    }
                                    Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween, verticalAlignment = Alignment.CenterVertically) {
                                        Column(modifier = Modifier.weight(1f)) {
                                            Text("Auto Preload (10 chapters ahead)", style = MaterialTheme.typography.bodyMedium)
                                            Text(
                                                "Ready: ${state.preloadedChaptersCount} ch • ${state.preloadedAhead} lines • ${formatBytes(state.preloadCacheBytes)}",
                                                fontSize = 11.sp,
                                                color = AccentAmber
                                            )
                                        }
                                        Switch(checked = state.preloadEnabled, onCheckedChange = onPreloadEnabledChange)
                                    }
                                    Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                                        Button(
                                            onClick = onTriggerPreload10,
                                            modifier = Modifier.weight(1f),
                                            shape = RoundedCornerShape(12.dp),
                                            colors = ButtonDefaults.buttonColors(containerColor = AccentOrange, contentColor = Color.White)
                                        ) {
                                            Text("Preload 10 Ch", fontWeight = FontWeight.Bold, fontSize = 12.sp)
                                        }
                                        OutlinedButton(onClick = onClearCache, modifier = Modifier.weight(1f), shape = RoundedCornerShape(12.dp)) {
                                            Text("Clear Buffer", color = TextPrimary, fontSize = 12.sp)
                                        }
                                    }
                                }
                            }

                            // Backup & Restore
                            Surface(shape = RoundedCornerShape(18.dp), color = CardSurface, border = BorderStroke(0.75.dp, GlassStroke), modifier = Modifier.fillMaxWidth()) {
                                Column(modifier = Modifier.padding(14.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
                                    Text("Backup & Restore (.zip)", style = MaterialTheme.typography.titleMedium)
                                    Text("Saves progress, bookmarks, voice settings, glossary rules, and imported albums.", fontSize = 12.sp, color = TextMuted)
                                    Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                                        Button(
                                            onClick = onExportBackup,
                                            modifier = Modifier.weight(1f),
                                            shape = RoundedCornerShape(12.dp),
                                            colors = ButtonDefaults.buttonColors(containerColor = CardElevated, contentColor = AccentAmber)
                                        ) {
                                            Icon(Icons.Rounded.Backup, contentDescription = null, modifier = Modifier.size(18.dp))
                                            Spacer(Modifier.width(6.dp))
                                            Text("Export")
                                        }
                                        OutlinedButton(onClick = onRestoreBackup, modifier = Modifier.weight(1f), shape = RoundedCornerShape(12.dp)) {
                                            Icon(Icons.Rounded.Restore, contentDescription = null, modifier = Modifier.size(18.dp), tint = TextPrimary)
                                            Spacer(Modifier.width(6.dp))
                                            Text("Restore", color = TextPrimary)
                                        }
                                    }
                                }
                            }

                            // Crash Log Viewer (if an uncaught exception was captured)
                            val crashLog = state.lastCrashLog
                            if (!crashLog.isNullOrBlank()) {
                                Surface(
                                    shape = RoundedCornerShape(18.dp),
                                    color = CardSurface,
                                    border = BorderStroke(0.75.dp, MoodBattle.copy(alpha = 0.45f)),
                                    modifier = Modifier.fillMaxWidth()
                                ) {
                                    Column(modifier = Modifier.padding(14.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                                        Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                                            Icon(Icons.Rounded.BugReport, contentDescription = null, tint = MoodBattle, modifier = Modifier.size(18.dp))
                                            Text("Last Crash Log", style = MaterialTheme.typography.titleMedium, color = MoodBattle)
                                        }
                                        Text(
                                            crashLog.lines().take(6).joinToString("\n"),
                                            color = TextSecondary,
                                            fontSize = 10.5.sp,
                                            lineHeight = 14.sp
                                        )
                                        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                                            FilledTonalButton(
                                                onClick = {
                                                    clipboard.setText(AnnotatedString(crashLog))
                                                    onCopyToast("Copied crash log")
                                                },
                                                modifier = Modifier.weight(1f),
                                                shape = RoundedCornerShape(10.dp)
                                            ) { Text("Copy Log", fontSize = 12.sp) }
                                            OutlinedButton(
                                                onClick = onClearCrashLog,
                                                modifier = Modifier.weight(1f),
                                                shape = RoundedCornerShape(10.dp)
                                            ) { Text("Clear", color = TextPrimary, fontSize = 12.sp) }
                                        }
                                    }
                                }
                            }

                            Button(
                                onClick = onOpenTools,
                                modifier = Modifier.fillMaxWidth().height(46.dp),
                                shape = RoundedCornerShape(14.dp),
                                colors = ButtonDefaults.buttonColors(containerColor = CardElevated, contentColor = AccentAmber)
                            ) {
                                Icon(Icons.AutoMirrored.Rounded.MenuBook, contentDescription = null, modifier = Modifier.size(18.dp))
                                Spacer(Modifier.width(8.dp))
                                Text("Open Glossary Viewer & Studio", fontWeight = FontWeight.Bold)
                            }
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun SpeakerConfigCard(
    role: SpeakerRole,
    accent: Color,
    config: CastVoiceConfig,
    voices: List<TtsVoiceInfo>,
    onUpdate: (CastVoiceConfig) -> Unit,
    onTest: () -> Unit,
    onReset: () -> Unit
) {
    var expanded by remember { mutableStateOf(false) }
    val selectedLabel = voices.firstOrNull { it.name == config.voiceName }?.displayLabel ?: "Default hi-IN"

    Surface(shape = RoundedCornerShape(18.dp), color = CardSurface, border = BorderStroke(0.75.dp, GlassStroke), modifier = Modifier.fillMaxWidth()) {
        Column(modifier = Modifier.padding(14.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.SpaceBetween
            ) {
                Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    Box(modifier = Modifier.size(28.dp).background(accent.copy(alpha = 0.2f), RoundedCornerShape(8.dp)), contentAlignment = Alignment.Center) {
                        Text(role.code, color = accent, fontWeight = FontWeight.Bold, fontSize = 13.sp)
                    }
                    Text(role.label, style = MaterialTheme.typography.titleMedium, color = accent)
                }
                Row(horizontalArrangement = Arrangement.spacedBy(4.dp), verticalAlignment = Alignment.CenterVertically) {
                    IconButton(onClick = onTest, modifier = Modifier.size(30.dp)) {
                        Icon(Icons.Rounded.PlayCircle, contentDescription = "Test Voice", tint = accent, modifier = Modifier.size(22.dp))
                    }
                    IconButton(onClick = onReset, modifier = Modifier.size(30.dp)) {
                        Icon(Icons.Rounded.RestartAlt, contentDescription = "Reset Role", tint = TextMuted, modifier = Modifier.size(18.dp))
                    }
                }
            }
            Box {
                OutlinedButton(onClick = { expanded = true }, modifier = Modifier.fillMaxWidth(), shape = RoundedCornerShape(12.dp)) {
                    Text(selectedLabel, modifier = Modifier.weight(1f), maxLines = 1, color = TextPrimary)
                    Icon(Icons.Rounded.ArrowDropDown, contentDescription = null, tint = TextSecondary)
                }
                DropdownMenu(expanded = expanded, onDismissRequest = { expanded = false }, modifier = Modifier.background(CardElevated)) {
                    voices.forEach { v ->
                        DropdownMenuItem(
                            text = { Text(v.displayLabel, color = if (v.isHindi) TextPrimary else TextMuted, fontSize = 13.sp) },
                            onClick = { onUpdate(config.copy(voiceName = v.name)); expanded = false }
                        )
                    }
                }
            }
            Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                Text("Rate ${String.format("%.2f", config.rate)}x", modifier = Modifier.width(74.dp), style = MaterialTheme.typography.labelMedium)
                Slider(value = config.rate, onValueChange = { onUpdate(config.copy(rate = it)) }, valueRange = 0.65f..1.55f, modifier = Modifier.weight(1f), colors = SliderDefaults.colors(thumbColor = accent, activeTrackColor = accent))
            }
            Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                Text("Pitch ${String.format("%.2f", config.pitch)}", modifier = Modifier.width(74.dp), style = MaterialTheme.typography.labelMedium)
                Slider(value = config.pitch, onValueChange = { onUpdate(config.copy(pitch = it)) }, valueRange = 0.65f..1.45f, modifier = Modifier.weight(1f), colors = SliderDefaults.colors(thumbColor = accent, activeTrackColor = accent))
            }
        }
    }
}
