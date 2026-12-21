package com.krishna.swarkatha.ui.screens

import androidx.compose.foundation.background
import androidx.compose.foundation.horizontalScroll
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
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.krishna.swarkatha.data.*
import com.krishna.swarkatha.ui.theme.*

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun CastSheet(
    state: PlayerUiState,
    onDismiss: () -> Unit,
    onApplyPreset: (VoicePreset) -> Unit,
    onUpdateCast: (SpeakerRole, CastVoiceConfig) -> Unit,
    onTestThreeVoices: () -> Unit,
    onBgmEnabledChange: (Boolean) -> Unit,
    onBgmVolumeChange: (Float) -> Unit,
    onSfxEnabledChange: (Boolean) -> Unit,
    onImportBgmGroup: (groupName: String) -> Unit,
    onPreloadEnabledChange: (Boolean) -> Unit,
    onWakeLockEnabledChange: (Boolean) -> Unit,
    onOpenBatterySettings: () -> Unit,
    onTriggerPreload10: () -> Unit,
    onExportBackup: () -> Unit,
    onRestoreBackup: () -> Unit,
    onOpenTools: () -> Unit,
    onClearCache: () -> Unit
) {
    var bgmGroupInput by remember { mutableStateOf("calm") }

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
                .padding(bottom = 32.dp),
            verticalArrangement = Arrangement.spacedBy(14.dp)
        ) {
            Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween, verticalAlignment = Alignment.CenterVertically) {
                Column {
                    Text("Settings", style = MaterialTheme.typography.headlineMedium)
                    Text("Voices, Reliability, Backup & BGM", style = MaterialTheme.typography.bodyMedium)
                }
                Button(
                    onClick = onTestThreeVoices,
                    colors = ButtonDefaults.buttonColors(containerColor = AccentOrange, contentColor = ObsidianBg),
                    shape = RoundedCornerShape(12.dp)
                ) {
                    Icon(Icons.Rounded.PlayArrow, contentDescription = null, modifier = Modifier.size(18.dp))
                    Spacer(Modifier.width(4.dp))
                    Text("Test 3", fontWeight = FontWeight.Bold)
                }
            }

            // RELIABILITY CENTER (Battery + WakeLock + 10-Chapter Preload)
            Surface(shape = RoundedCornerShape(18.dp), color = CardSurface, modifier = Modifier.fillMaxWidth()) {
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
                                color = if (state.isBatteryUnrestricted) MoodCalm else AccentOrange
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
                            Text("Ready: ${state.preloadedChaptersCount} ch • ${state.preloadedAhead} lines", fontSize = 11.sp, color = AccentAmber)
                        }
                        Switch(checked = state.preloadEnabled, onCheckedChange = onPreloadEnabledChange)
                    }
                    Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        Button(
                            onClick = onTriggerPreload10,
                            modifier = Modifier.weight(1f),
                            shape = RoundedCornerShape(12.dp),
                            colors = ButtonDefaults.buttonColors(containerColor = AccentOrange, contentColor = ObsidianBg)
                        ) {
                            Text("Preload 10 Ch", fontWeight = FontWeight.Bold, fontSize = 12.sp)
                        }
                        OutlinedButton(onClick = onClearCache, modifier = Modifier.weight(1f), shape = RoundedCornerShape(12.dp)) {
                            Text("Clear Buffer", color = TextPrimary, fontSize = 12.sp)
                        }
                    }
                }
            }

            // BACKUP & RESTORE
            Surface(shape = RoundedCornerShape(18.dp), color = CardSurface, modifier = Modifier.fillMaxWidth()) {
                Column(modifier = Modifier.padding(14.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
                    Text("Backup & Restore (.zip)", style = MaterialTheme.typography.titleMedium)
                    Text("Saves progress, voice settings, glossary rules, and imported albums.", fontSize = 12.sp, color = TextMuted)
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

            // Preloaded Pitch Presets
            Text("VOICE PITCH PRESETS", style = MaterialTheme.typography.labelMedium, color = TextMuted)
            Row(modifier = Modifier.fillMaxWidth().horizontalScroll(rememberScrollState()), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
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
                SpeakerConfigCard(role, accent, cfg, state.availableVoices) { onUpdateCast(role, it) }
            }

            // BGM Groups
            Surface(shape = RoundedCornerShape(18.dp), color = CardSurface, modifier = Modifier.fillMaxWidth()) {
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
                            FilterChip(
                                selected = bgmGroupInput.equals(g, true),
                                onClick = { bgmGroupInput = g },
                                label = {
                                    val cnt = state.selectedAlbum?.bgmGroups?.get(g) ?: 0
                                    Text(if (cnt > 0) "$g ($cnt)" else g, fontSize = 11.sp)
                                }
                            )
                        }
                    }
                    Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        OutlinedTextField(value = bgmGroupInput, onValueChange = { bgmGroupInput = it }, modifier = Modifier.weight(1f), singleLine = true, label = { Text("Group name") })
                        Button(
                            onClick = { onImportBgmGroup(bgmGroupInput.trim().ifBlank { "calm" }) },
                            colors = ButtonDefaults.buttonColors(containerColor = AccentOrange, contentColor = ObsidianBg)
                        ) { Text("Add") }
                    }
                    Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween, verticalAlignment = Alignment.CenterVertically) {
                        Text("Play SFX cues", style = MaterialTheme.typography.bodyMedium)
                        Switch(checked = state.sfxEnabled, onCheckedChange = onSfxEnabledChange)
                    }
                }
            }

            // Glossary & Bug Finder Shortcut
            Button(
                onClick = onOpenTools,
                modifier = Modifier.fillMaxWidth(),
                shape = RoundedCornerShape(14.dp),
                colors = ButtonDefaults.buttonColors(containerColor = CardElevated, contentColor = AccentAmber)
            ) {
                Icon(Icons.Rounded.MenuBook, contentDescription = null, modifier = Modifier.size(18.dp))
                Spacer(Modifier.width(8.dp))
                Text("Open Glossary Viewer & Bug Fixer", fontWeight = FontWeight.Bold)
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
    onUpdate: (CastVoiceConfig) -> Unit
) {
    var expanded by remember { mutableStateOf(false) }
    val selectedLabel = voices.firstOrNull { it.name == config.voiceName }?.displayLabel ?: "Default hi-IN"

    Surface(shape = RoundedCornerShape(18.dp), color = CardSurface, modifier = Modifier.fillMaxWidth()) {
        Column(modifier = Modifier.padding(14.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
            Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                Box(modifier = Modifier.size(28.dp).background(accent.copy(alpha = 0.2f), RoundedCornerShape(8.dp)), contentAlignment = Alignment.Center) {
                    Text(role.code, color = accent, fontWeight = FontWeight.Bold, fontSize = 13.sp)
                }
                Text(role.label, style = MaterialTheme.typography.titleMedium, color = accent)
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
