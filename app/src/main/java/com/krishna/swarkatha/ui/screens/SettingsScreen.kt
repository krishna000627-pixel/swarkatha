package com.krishna.swarkatha.ui.screens

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.ArrowBack
import androidx.compose.material.icons.automirrored.rounded.MenuBook
import androidx.compose.material.icons.automirrored.rounded.VolumeUp
import androidx.compose.material.icons.rounded.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalClipboardManager
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.text.AnnotatedString
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.krishna.swarkatha.R
import com.krishna.swarkatha.data.*
import com.krishna.swarkatha.ui.components.formatBytes
import com.krishna.swarkatha.ui.components.formatSpeedLabel
import com.krishna.swarkatha.ui.theme.*

@Composable
private fun SettingsPageScaffold(
    title: String,
    subtitle: String? = null,
    onBack: () -> Unit,
    trailing: @Composable RowScope.() -> Unit = {},
    content: @Composable ColumnScope.() -> Unit
) {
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
                Text(title, color = TextPrimary, fontSize = 20.sp, fontWeight = FontWeight.ExtraBold, maxLines = 1)
                if (!subtitle.isNullOrBlank()) {
                    Text(subtitle, color = AccentAmber, fontSize = 11.5.sp, maxLines = 1, overflow = TextOverflow.Ellipsis)
                }
            }
            trailing()
        }
        Column(
            modifier = Modifier
                .weight(1f)
                .fillMaxWidth()
                .verticalScroll(rememberScrollState())
                .padding(horizontal = 16.dp)
                .padding(bottom = 32.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp),
            content = content
        )
    }
}

@Composable
fun SettingsHubScreen(
    state: PlayerUiState,
    onBack: () -> Unit,
    onAppThemeChange: (AppTheme) -> Unit,
    onReaderModeChange: (Boolean) -> Unit,
    onOpenVoices: () -> Unit,
    onOpenAudio: () -> Unit,
    onOpenPlayback: () -> Unit,
    onOpenSystem: () -> Unit,
    onOpenCrashLog: () -> Unit,
    onOpenAbout: () -> Unit
) {
    SettingsPageScaffold(
        title = "Settings",
        subtitle = if (state.readerModeEnabled) "Reader Mode active (No TTS)" else state.ttsStatusText,
        onBack = onBack
    ) {
        Text("APPEARANCE", color = TextMuted, fontSize = 11.sp, fontWeight = FontWeight.Bold, letterSpacing = 0.8.sp)
        Surface(
            shape = RoundedCornerShape(18.dp),
            color = CardSurface,
            border = BorderStroke(0.75.dp, GlassStroke),
            modifier = Modifier.fillMaxWidth()
        ) {
            Column(modifier = Modifier.padding(14.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(10.dp)
                ) {
                    Icon(Icons.Rounded.Palette, contentDescription = null, tint = AccentAmber, modifier = Modifier.size(19.dp))
                    Text("App Theme", color = TextPrimary, fontSize = 14.5.sp, fontWeight = FontWeight.SemiBold, modifier = Modifier.weight(1f))
                    Text(state.appTheme.label, color = AccentAmber, fontSize = 12.sp, fontWeight = FontWeight.Bold)
                }
                Row(
                    modifier = Modifier.fillMaxWidth().horizontalScroll(rememberScrollState()),
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    AppTheme.entries.forEach { t ->
                        val selected = state.appTheme == t
                        val bg = Color(t.previewBgHex)
                        val accent = Color(t.previewAccentHex)
                        Surface(
                            shape = RoundedCornerShape(14.dp),
                            color = bg,
                            border = BorderStroke(
                                width = if (selected) 2.dp else 1.dp,
                                color = if (selected) accent else GlassStroke
                            ),
                            modifier = Modifier.clickable { onAppThemeChange(t) }
                        ) {
                            Row(
                                modifier = Modifier.padding(horizontal = 12.dp, vertical = 9.dp),
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(7.dp)
                            ) {
                                Box(
                                    modifier = Modifier
                                        .size(12.dp)
                                        .clip(CircleShape)
                                        .background(accent)
                                )
                                Text(
                                    text = t.label,
                                    color = if (t.isDark) Color.White else Color(0xFF1C1C24),
                                    fontSize = 12.sp,
                                    fontWeight = if (selected) FontWeight.Bold else FontWeight.Medium
                                )
                            }
                        }
                    }
                }
            }
        }

        Text("APP MODE", color = TextMuted, fontSize = 11.sp, fontWeight = FontWeight.Bold, letterSpacing = 0.8.sp)
        Surface(
            shape = RoundedCornerShape(18.dp),
            color = CardSurface,
            border = BorderStroke(0.75.dp, if (state.readerModeEnabled) AccentAmber.copy(alpha = 0.55f) else GlassStroke),
            modifier = Modifier.fillMaxWidth()
        ) {
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 14.dp, vertical = 12.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(12.dp)
            ) {
                Box(
                    modifier = Modifier
                        .size(38.dp)
                        .clip(RoundedCornerShape(12.dp))
                        .background(AccentOrange.copy(alpha = 0.16f)),
                    contentAlignment = Alignment.Center
                ) {
                    Icon(Icons.Rounded.AutoStories, contentDescription = null, tint = AccentAmber, modifier = Modifier.size(20.dp))
                }
                Column(modifier = Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(2.dp)) {
                    Text("Reader Mode (No TTS)", color = TextPrimary, fontSize = 14.5.sp, fontWeight = FontWeight.SemiBold)
                    Text(
                        if (state.readerModeEnabled) "Chapters open in pure Reader with clickable glossary"
                        else "Off — chapters open in normal Audio Player",
                        color = if (state.readerModeEnabled) AccentAmber else TextSecondary,
                        fontSize = 11.5.sp,
                        lineHeight = 15.sp
                    )
                }
                Switch(checked = state.readerModeEnabled, onCheckedChange = onReaderModeChange)
            }
        }

        Text("PREFERENCES", color = TextMuted, fontSize = 11.sp, fontWeight = FontWeight.Bold, letterSpacing = 0.8.sp)
        Surface(
            shape = RoundedCornerShape(18.dp),
            color = CardSurface,
            border = BorderStroke(0.75.dp, GlassStroke),
            modifier = Modifier.fillMaxWidth()
        ) {
            Column {
                if (!state.readerModeEnabled) {
                    SettingsHubRow(
                        icon = Icons.Rounded.RecordVoiceOver,
                        iconTint = MaleColor,
                        title = "Voices & Cast",
                        subtitle = if (state.useCustomVoiceProfile && state.selectedAlbum != null) {
                            "Custom profile for ${state.selectedAlbum?.title}"
                        } else {
                            "Global N / M / F voices, rate & pitch presets"
                        },
                        onClick = onOpenVoices
                    )
                    HorizontalDivider(color = GlassStroke, modifier = Modifier.padding(horizontal = 14.dp))
                    SettingsHubRow(
                        icon = Icons.AutoMirrored.Rounded.VolumeUp,
                        iconTint = MoodCalm,
                        title = "Audio & BGM/SFX",
                        subtitle = "BGM ${if (state.bgmEnabled) "${(state.bgmVolume * 100).toInt()}%" else "Off"} • SFX ${if (state.sfxEnabled) "On" else "Off"} • Sleep timer",
                        onClick = onOpenAudio
                    )
                    HorizontalDivider(color = GlassStroke, modifier = Modifier.padding(horizontal = 14.dp))
                }
                SettingsHubRow(
                    icon = Icons.Rounded.Tune,
                    iconTint = AccentAmber,
                    title = if (state.readerModeEnabled) "Glossary & Reading" else "Playback & Focus",
                    subtitle = if (state.readerModeEnabled) {
                        "Spoiler-safe ${if (state.spoilerSafeGlossary) "On" else "Off"} • Empty categories ${if (state.hideEmptyGlossaryCategories) "Hidden" else "Shown"}"
                    } else {
                        "Speed ${formatSpeedLabel(state.globalSpeed)} • Focus ${if (state.audioFocusEnabled) "On" else "Off"} • Spoiler-safe & Lookup"
                    },
                    onClick = onOpenPlayback
                )
            }
        }

        Text("STORAGE & DIAGNOSTICS", color = TextMuted, fontSize = 11.sp, fontWeight = FontWeight.Bold, letterSpacing = 0.8.sp)
        Surface(
            shape = RoundedCornerShape(18.dp),
            color = CardSurface,
            border = BorderStroke(0.75.dp, GlassStroke),
            modifier = Modifier.fillMaxWidth()
        ) {
            Column {
                SettingsHubRow(
                    icon = Icons.Rounded.Shield,
                    iconTint = SuccessGreen,
                    title = "Memory, Cache & Backup",
                    subtitle = "${if (state.preloadEnabled) "Preload On" else "Preload Off"} • ${state.preloadCacheCapMb} MB cap • ${if (state.isBatteryUnrestricted) "Battery OK" else "Battery Restricted"}",
                    onClick = onOpenSystem
                )
                if (!state.lastCrashLog.isNullOrBlank()) {
                    HorizontalDivider(color = GlassStroke, modifier = Modifier.padding(horizontal = 14.dp))
                    SettingsHubRow(
                        icon = Icons.Rounded.BugReport,
                        iconTint = MoodBattle,
                        title = "Last Crash Log",
                        subtitle = "Captured uncaught exception — tap to view or copy",
                        onClick = onOpenCrashLog
                    )
                }
            }
        }

        Text("ABOUT", color = TextMuted, fontSize = 11.sp, fontWeight = FontWeight.Bold, letterSpacing = 0.8.sp)
        Surface(
            shape = RoundedCornerShape(18.dp),
            color = CardSurface,
            border = BorderStroke(0.75.dp, AccentAmber.copy(alpha = 0.3f)),
            modifier = Modifier
                .fillMaxWidth()
                .clickable(onClick = onOpenAbout)
        ) {
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 14.dp, vertical = 12.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(12.dp)
            ) {
                Image(
                    painter = painterResource(id = R.drawable.avatar_krishna),
                    contentDescription = "Krishna",
                    contentScale = ContentScale.Crop,
                    modifier = Modifier
                        .size(40.dp)
                        .clip(CircleShape)
                        .border(1.5.dp, AccentAmber.copy(alpha = 0.7f), CircleShape)
                )
                Column(modifier = Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(2.dp)) {
                    Text("About SwarKatha", color = TextPrimary, fontSize = 14.5.sp, fontWeight = FontWeight.SemiBold)
                    Text("Made by Krishna ❤️ • v26.0.0 • GitHub repo", color = AccentAmber, fontSize = 11.5.sp)
                }
                Icon(Icons.Rounded.ChevronRight, contentDescription = null, tint = AccentAmber)
            }
        }
    }
}

@Composable
private fun SettingsHubRow(
    icon: ImageVector,
    iconTint: Color,
    title: String,
    subtitle: String,
    onClick: () -> Unit
) {
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .clickable(onClick = onClick)
            .padding(horizontal = 14.dp, vertical = 14.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(12.dp)
    ) {
        Box(
            modifier = Modifier
                .size(38.dp)
                .clip(RoundedCornerShape(12.dp))
                .background(iconTint.copy(alpha = 0.16f)),
            contentAlignment = Alignment.Center
        ) {
            Icon(icon, contentDescription = null, tint = iconTint, modifier = Modifier.size(20.dp))
        }
        Column(modifier = Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(2.dp)) {
            Text(title, color = TextPrimary, fontSize = 14.5.sp, fontWeight = FontWeight.SemiBold)
            Text(subtitle, color = TextSecondary, fontSize = 11.5.sp, maxLines = 1, overflow = TextOverflow.Ellipsis)
        }
        Icon(Icons.Rounded.ChevronRight, contentDescription = null, tint = TextMuted)
    }
}

@Composable
fun SettingsVoicesScreen(
    state: PlayerUiState,
    onBack: () -> Unit,
    onCustomVoiceProfileChange: (Boolean) -> Unit,
    onApplyPreset: (VoicePreset) -> Unit,
    onUpdateCast: (SpeakerRole, CastVoiceConfig) -> Unit,
    onResetCastRole: (SpeakerRole) -> Unit,
    onTestSingleVoice: (SpeakerRole) -> Unit,
    onTestThreeVoices: () -> Unit
) {
    SettingsPageScaffold(
        title = "Voices & Cast",
        subtitle = state.ttsStatusText,
        onBack = onBack,
        trailing = {
            FilledTonalButton(
                onClick = onTestThreeVoices,
                shape = RoundedCornerShape(12.dp),
                colors = ButtonDefaults.filledTonalButtonColors(containerColor = AccentOrange, contentColor = Color.White),
                contentPadding = PaddingValues(horizontal = 12.dp, vertical = 6.dp),
                modifier = Modifier.padding(end = 6.dp)
            ) {
                Icon(Icons.Rounded.PlayArrow, contentDescription = null, modifier = Modifier.size(16.dp))
                Spacer(Modifier.width(4.dp))
                Text("Test 3", fontSize = 12.sp, fontWeight = FontWeight.Bold)
            }
        }
    ) {
        if (state.selectedAlbum != null) {
            Surface(
                shape = RoundedCornerShape(16.dp),
                color = CardSurface,
                border = BorderStroke(0.75.dp, if (state.useCustomVoiceProfile) AccentAmber.copy(alpha = 0.45f) else GlassStroke),
                modifier = Modifier.fillMaxWidth()
            ) {
                Row(
                    modifier = Modifier.padding(14.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.SpaceBetween
                ) {
                    Column(modifier = Modifier.weight(1f).padding(end = 10.dp)) {
                        Text("Custom profile for this novel", color = TextPrimary, fontSize = 13.5.sp, fontWeight = FontWeight.SemiBold)
                        Text(
                            state.selectedAlbum?.title.orEmpty(),
                            color = if (state.useCustomVoiceProfile) AccentAmber else TextMuted,
                            fontSize = 11.5.sp,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis
                        )
                    }
                    Switch(checked = state.useCustomVoiceProfile, onCheckedChange = onCustomVoiceProfileChange)
                }
            }
        }

        Text("VOICE PRESETS", color = TextMuted, fontSize = 11.sp, fontWeight = FontWeight.Bold, letterSpacing = 0.8.sp)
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
            VoiceSpeakerCard(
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
}

@Composable
private fun VoiceSpeakerCard(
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
                    IconButton(onClick = onTest, modifier = Modifier.size(32.dp)) {
                        Icon(Icons.Rounded.PlayCircle, contentDescription = "Test Voice", tint = accent, modifier = Modifier.size(22.dp))
                    }
                    IconButton(onClick = onReset, modifier = Modifier.size(32.dp)) {
                        Icon(Icons.Rounded.RestartAlt, contentDescription = "Reset Role", tint = TextMuted, modifier = Modifier.size(18.dp))
                    }
                }
            }
            Box {
                OutlinedButton(onClick = { expanded = true }, modifier = Modifier.fillMaxWidth(), shape = RoundedCornerShape(12.dp)) {
                    Text(selectedLabel, modifier = Modifier.weight(1f), maxLines = 1, overflow = TextOverflow.Ellipsis, color = TextPrimary)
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

@Composable
fun SettingsAudioScreen(
    state: PlayerUiState,
    onBack: () -> Unit,
    onSetSleepTimerMinutes: (Int) -> Unit,
    onBgmEnabledChange: (Boolean) -> Unit,
    onBgmVolumeChange: (Float) -> Unit,
    onSfxEnabledChange: (Boolean) -> Unit,
    onPreviewBgmGroup: (String) -> Unit,
    onStopBgmPreview: () -> Unit,
    onPreviewSfxCue: (String) -> Unit,
    onImportBgmGroup: (String) -> Unit
) {
    var bgmGroupInput by remember { mutableStateOf("calm") }

    DisposableEffect(Unit) {
        onDispose { onStopBgmPreview() }
    }

    SettingsPageScaffold(
        title = "Audio & BGM/SFX",
        subtitle = "Active mood: ${state.activeBgm}",
        onBack = {
            onStopBgmPreview()
            onBack()
        }
    ) {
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
}

@Composable
fun SettingsPlaybackScreen(
    state: PlayerUiState,
    onBack: () -> Unit,
    onAudioFocusChange: (Boolean) -> Unit,
    onHeadsetPauseChange: (Boolean) -> Unit,
    onApplyGlossaryLiveChange: (Boolean) -> Unit,
    onAutoNextChapterChange: (Boolean) -> Unit,
    onLinePauseMsChange: (Int) -> Unit,
    onToggleRepeatLine: () -> Unit,
    onSpoilerSafeChange: (Boolean) -> Unit,
    onHideEmptyCategoriesChange: (Boolean) -> Unit,
    onScriptTapLookupChange: (Boolean) -> Unit
) {
    SettingsPageScaffold(
        title = "Playback & Focus",
        subtitle = "Behavior, interruptions & reading preferences",
        onBack = onBack
    ) {
        Text("PLAYBACK", color = TextMuted, fontSize = 11.sp, fontWeight = FontWeight.Bold, letterSpacing = 0.8.sp)
        Surface(shape = RoundedCornerShape(18.dp), color = CardSurface, border = BorderStroke(0.75.dp, GlassStroke), modifier = Modifier.fillMaxWidth()) {
            Column(modifier = Modifier.padding(14.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
                SettingSwitchRow(
                    title = "Auto-advance next chapter",
                    subtitle = "Continue seamlessly when an episode finishes",
                    checked = state.autoNextChapter,
                    onCheckedChange = onAutoNextChapterChange
                )
                HorizontalDivider(color = GlassStroke)
                SettingSwitchRow(
                    title = "Repeat current line",
                    subtitle = "Loop the active line for language practice",
                    checked = state.repeatLineEnabled,
                    onCheckedChange = { onToggleRepeatLine() }
                )
                HorizontalDivider(color = GlassStroke)
                SettingSwitchRow(
                    title = "Live Glossary TTS",
                    subtitle = "Apply per-novel pronunciation rules without altering JSON",
                    checked = state.applyGlossaryLive,
                    onCheckedChange = onApplyGlossaryLiveChange
                )
                HorizontalDivider(color = GlassStroke)
                Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                    Text("Line pause", modifier = Modifier.width(68.dp), color = TextSecondary, fontSize = 12.5.sp)
                    Slider(
                        value = state.linePauseMs.toFloat(),
                        onValueChange = { onLinePauseMsChange(it.toInt()) },
                        valueRange = 0f..900f,
                        modifier = Modifier.weight(1f),
                        colors = SliderDefaults.colors(thumbColor = AccentAmber, activeTrackColor = AccentOrange)
                    )
                    Text("${state.linePauseMs}ms", modifier = Modifier.width(50.dp), color = AccentAmber, fontSize = 12.sp, fontWeight = FontWeight.Bold)
                }
            }
        }

        Text("INTERRUPTIONS", color = TextMuted, fontSize = 11.sp, fontWeight = FontWeight.Bold, letterSpacing = 0.8.sp)
        Surface(shape = RoundedCornerShape(18.dp), color = CardSurface, border = BorderStroke(0.75.dp, GlassStroke), modifier = Modifier.fillMaxWidth()) {
            Column(modifier = Modifier.padding(14.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
                SettingSwitchRow(
                    title = "Smart Audio Focus",
                    subtitle = "Auto-pause on calls or other apps, duck on alerts",
                    checked = state.audioFocusEnabled,
                    onCheckedChange = onAudioFocusChange
                )
                HorizontalDivider(color = GlassStroke)
                SettingSwitchRow(
                    title = "Pause on headphone disconnect",
                    subtitle = "Stops playback instantly when earbuds unplug",
                    checked = state.headsetPauseEnabled,
                    onCheckedChange = onHeadsetPauseChange
                )
            }
        }

        Text("GLOSSARY & READING", color = TextMuted, fontSize = 11.sp, fontWeight = FontWeight.Bold, letterSpacing = 0.8.sp)
        Surface(shape = RoundedCornerShape(18.dp), color = CardSurface, border = BorderStroke(0.75.dp, GlassStroke), modifier = Modifier.fillMaxWidth()) {
            Column(modifier = Modifier.padding(14.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
                SettingSwitchRow(
                    title = "Spoiler-Safe Glossary",
                    subtitle = "Blur/hide lore descriptions until tapped",
                    checked = state.spoilerSafeGlossary,
                    onCheckedChange = onSpoilerSafeChange
                )
                HorizontalDivider(color = GlassStroke)
                SettingSwitchRow(
                    title = "Hide empty glossary categories",
                    subtitle = "Declutter the dashboard by hiding 0-term cards",
                    checked = state.hideEmptyGlossaryCategories,
                    onCheckedChange = onHideEmptyCategoriesChange
                )
                HorizontalDivider(color = GlassStroke)
                SettingSwitchRow(
                    title = "Script tap-to-lookup glossary",
                    subtitle = "Show matching glossary cards when tapping a line in Script mode",
                    checked = state.scriptTapLookupEnabled,
                    onCheckedChange = onScriptTapLookupChange
                )
            }
        }
    }
}

@Composable
fun SettingsSystemScreen(
    state: PlayerUiState,
    onBack: () -> Unit,
    onOpenBatterySettings: () -> Unit,
    onWakeLockEnabledChange: (Boolean) -> Unit,
    onPreloadEnabledChange: (Boolean) -> Unit,
    onPreloadCacheCapChange: (Int) -> Unit,
    onTriggerPreload2: () -> Unit,
    onClearCache: () -> Unit,
    onExportBackup: () -> Unit,
    onRestoreBackup: () -> Unit,
    onOpenGlossaryAlways: () -> Unit
) {
    SettingsPageScaffold(
        title = "Memory, Cache & Backup",
        subtitle = "Single-engine RAM saver, cache cap & backup",
        onBack = onBack
    ) {
        // Memory & Cache Control Card
        Text("MEMORY & CACHE CONTROL", color = TextMuted, fontSize = 11.sp, fontWeight = FontWeight.Bold, letterSpacing = 0.8.sp)
        Surface(shape = RoundedCornerShape(18.dp), color = CardSurface, border = BorderStroke(0.75.dp, GlassStroke), modifier = Modifier.fillMaxWidth()) {
            Column(modifier = Modifier.padding(14.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
                SettingSwitchRow(
                    title = "Preload Engine (Single TTS • OFF by default)",
                    subtitle = "Max 2 chapters ahead • ${state.preloadedChaptersCount}/2 ch • ${formatBytes(state.preloadCacheBytes)}",
                    checked = state.preloadEnabled,
                    onCheckedChange = onPreloadEnabledChange
                )
                HorizontalDivider(color = GlassStroke)
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Text("Cache Cap", color = TextPrimary, fontSize = 13.5.sp, fontWeight = FontWeight.SemiBold)
                    Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                        listOf(15, 30, 50).forEach { capMb ->
                            FilterChip(
                                selected = state.preloadCacheCapMb == capMb,
                                onClick = { onPreloadCacheCapChange(capMb) },
                                label = { Text("${capMb} MB", fontSize = 11.5.sp) }
                            )
                        }
                    }
                }
                Text(
                    "Uses the single live TTS engine only when idle, keeping RAM usage minimal. Cache clears automatically when switching chapters or novels.",
                    color = TextSecondary,
                    fontSize = 11.sp,
                    lineHeight = 15.sp
                )
                Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    Button(
                        onClick = onTriggerPreload2,
                        modifier = Modifier.weight(1f),
                        shape = RoundedCornerShape(12.dp),
                        colors = ButtonDefaults.buttonColors(containerColor = AccentOrange, contentColor = Color.White)
                    ) { Text("Preload 2 Ch", fontWeight = FontWeight.Bold, fontSize = 12.sp) }
                    OutlinedButton(onClick = onClearCache, modifier = Modifier.weight(1f), shape = RoundedCornerShape(12.dp)) {
                        Text("Clear Cache", color = TextPrimary, fontSize = 12.sp)
                    }
                }
            }
        }

        // Reliability Center
        Text("BACKGROUND RELIABILITY", color = TextMuted, fontSize = 11.sp, fontWeight = FontWeight.Bold, letterSpacing = 0.8.sp)
        Surface(shape = RoundedCornerShape(18.dp), color = CardSurface, border = BorderStroke(0.75.dp, GlassStroke), modifier = Modifier.fillMaxWidth()) {
            Column(modifier = Modifier.padding(14.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
                Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween, verticalAlignment = Alignment.CenterVertically) {
                    Column(modifier = Modifier.weight(1f)) {
                        Text("Battery Optimization", color = TextPrimary, fontSize = 14.sp, fontWeight = FontWeight.SemiBold)
                        Text(
                            if (state.isBatteryUnrestricted) "Unrestricted (Safe for background playback)" else "Restricted (May pause in background)",
                            fontSize = 11.5.sp,
                            color = if (state.isBatteryUnrestricted) SuccessGreen else AccentAmber
                        )
                    }
                    FilledTonalButton(onClick = onOpenBatterySettings, shape = RoundedCornerShape(10.dp)) {
                        Text(if (state.isBatteryUnrestricted) "OK" else "Fix", fontSize = 12.sp)
                    }
                }
                HorizontalDivider(color = GlassStroke)
                SettingSwitchRow(
                    title = "Keep CPU Awake (WakeLock)",
                    subtitle = "Prevents sleeping during background playback",
                    checked = state.wakeLockEnabled,
                    onCheckedChange = onWakeLockEnabledChange
                )
            }
        }

        // Backup & Restore
        Text("BACKUP & RESTORE", color = TextMuted, fontSize = 11.sp, fontWeight = FontWeight.Bold, letterSpacing = 0.8.sp)
        Surface(shape = RoundedCornerShape(18.dp), color = CardSurface, border = BorderStroke(0.75.dp, GlassStroke), modifier = Modifier.fillMaxWidth()) {
            Column(modifier = Modifier.padding(14.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
                Text("Saves progress, voice profiles, reader preferences, glossary rules, and imported albums as a .zip file.", fontSize = 12.sp, color = TextSecondary)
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

        // Always-reachable Glossary entry point (even when hidden per-novel!)
        Surface(
            shape = RoundedCornerShape(18.dp),
            color = CardSurface,
            border = BorderStroke(0.75.dp, AccentAmber.copy(alpha = 0.3f)),
            modifier = Modifier.fillMaxWidth().clickable(onClick = onOpenGlossaryAlways)
        ) {
            Row(
                modifier = Modifier.padding(14.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(12.dp)
            ) {
                Box(
                    modifier = Modifier.size(36.dp).clip(RoundedCornerShape(10.dp)).background(AccentOrange.copy(alpha = 0.18f)),
                    contentAlignment = Alignment.Center
                ) {
                    Icon(Icons.AutoMirrored.Rounded.MenuBook, contentDescription = null, tint = AccentAmber, modifier = Modifier.size(20.dp))
                }
                Column(modifier = Modifier.weight(1f)) {
                    Text("Open Glossary & Studio", color = TextPrimary, fontSize = 14.sp, fontWeight = FontWeight.SemiBold)
                    Text(
                        if (state.hideGlossaryForAlbum) "Currently hidden on novel page • tap to open" else "Manage terms, TTS rules & chapter audit",
                        color = if (state.hideGlossaryForAlbum) AccentAmber else TextSecondary,
                        fontSize = 11.5.sp
                    )
                }
                Icon(Icons.Rounded.ChevronRight, contentDescription = null, tint = AccentAmber)
            }
        }
    }
}

@Composable
fun SettingsCrashLogScreen(
    crashLog: String?,
    onBack: () -> Unit,
    onClearCrashLog: () -> Unit,
    onCopyToast: (String) -> Unit
) {
    val clipboard = LocalClipboardManager.current
    SettingsPageScaffold(
        title = "Last Crash Log",
        subtitle = "Uncaught exception report",
        onBack = onBack
    ) {
        if (crashLog.isNullOrBlank()) {
            Surface(shape = RoundedCornerShape(16.dp), color = CardSurface, modifier = Modifier.fillMaxWidth()) {
                Text("No crash log recorded.", color = TextMuted, modifier = Modifier.padding(20.dp))
            }
        } else {
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                Button(
                    onClick = {
                        clipboard.setText(AnnotatedString(crashLog))
                        onCopyToast("Copied crash log")
                    },
                    modifier = Modifier.weight(1f),
                    shape = RoundedCornerShape(12.dp),
                    colors = ButtonDefaults.buttonColors(containerColor = AccentOrange, contentColor = Color.White)
                ) {
                    Icon(Icons.Rounded.ContentCopy, contentDescription = null, modifier = Modifier.size(16.dp))
                    Spacer(Modifier.width(6.dp))
                    Text("Copy Full Log", fontWeight = FontWeight.Bold)
                }
                OutlinedButton(
                    onClick = {
                        onClearCrashLog()
                        onBack()
                    },
                    modifier = Modifier.weight(0.7f),
                    shape = RoundedCornerShape(12.dp),
                    border = BorderStroke(1.dp, MoodBattle.copy(alpha = 0.45f))
                ) {
                    Text("Clear", color = MoodBattle)
                }
            }
            Surface(
                shape = RoundedCornerShape(16.dp),
                color = CardSurface,
                border = BorderStroke(0.75.dp, MoodBattle.copy(alpha = 0.4f)),
                modifier = Modifier.fillMaxWidth()
            ) {
                Text(
                    crashLog,
                    color = TextSecondary,
                    fontSize = 11.sp,
                    lineHeight = 16.sp,
                    fontFamily = FontFamily.Monospace,
                    modifier = Modifier.padding(14.dp)
                )
            }
        }
    }
}

@Composable
private fun SettingSwitchRow(
    title: String,
    subtitle: String,
    checked: Boolean,
    onCheckedChange: (Boolean) -> Unit
) {
    Row(
        modifier = Modifier.fillMaxWidth(),
        horizontalArrangement = Arrangement.SpaceBetween,
        verticalAlignment = Alignment.CenterVertically
    ) {
        Column(modifier = Modifier.weight(1f).padding(end = 10.dp)) {
            Text(title, color = TextPrimary, fontSize = 13.5.sp, fontWeight = FontWeight.SemiBold)
            Text(subtitle, color = TextSecondary, fontSize = 11.sp, lineHeight = 15.sp)
        }
        Switch(checked = checked, onCheckedChange = onCheckedChange)
    }
}
