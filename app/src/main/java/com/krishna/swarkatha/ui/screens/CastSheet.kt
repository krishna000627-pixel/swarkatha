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
                .padding(bottom = 30.dp),
            verticalArrangement = Arrangement.spacedBy(14.dp)
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Column {
                    Text("Settings & Audio", style = MaterialTheme.typography.headlineMedium)
                    Text("Voices, pitch presets, BGM groups & tools", style = MaterialTheme.typography.bodyMedium)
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

            // Preloaded Best Pitch & Rate Presets
            Text("VOICE PITCH PRESETS", style = MaterialTheme.typography.labelMedium, color = TextMuted)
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

            // Speaker cards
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
                    onUpdate = { onUpdateCast(role, it) }
                )
            }

            // BGM Group Adder Card (Import 10s of music into calm / tense / battle / custom group)
            Surface(shape = RoundedCornerShape(18.dp), color = CardSurface, modifier = Modifier.fillMaxWidth()) {
                Column(modifier = Modifier.padding(14.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
                    Text("BGM Groups (Multi-Track Import)", style = MaterialTheme.typography.titleMedium)
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Text("Loop / Rotate BGM automatically", style = MaterialTheme.typography.bodyMedium)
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
                    Row(
                        modifier = Modifier.fillMaxWidth().horizontalScroll(rememberScrollState()),
                        horizontalArrangement = Arrangement.spacedBy(6.dp)
                    ) {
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
                        OutlinedTextField(
                            value = bgmGroupInput,
                            onValueChange = { bgmGroupInput = it },
                            modifier = Modifier.weight(1f),
                            singleLine = true,
                            label = { Text("Group name") },
                            shape = RoundedCornerShape(12.dp)
                        )
                        Button(
                            onClick = { onImportBgmGroup(bgmGroupInput.trim().ifBlank { "calm" }) },
                            colors = ButtonDefaults.buttonColors(containerColor = AccentOrange, contentColor = ObsidianBg),
                            shape = RoundedCornerShape(12.dp)
                        ) {
                            Icon(Icons.Rounded.LibraryAdd, contentDescription = null, modifier = Modifier.size(18.dp))
                            Spacer(Modifier.width(4.dp))
                            Text("Add")
                        }
                    }
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Text("Play SFX cues", style = MaterialTheme.typography.bodyMedium)
                        Switch(checked = state.sfxEnabled, onCheckedChange = onSfxEnabledChange)
                    }
                }
            }

            // Tools & Maintenance row
            Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                FilledTonalButton(
                    onClick = onOpenTools,
                    modifier = Modifier.weight(1f),
                    shape = RoundedCornerShape(14.dp),
                    colors = ButtonDefaults.filledTonalButtonColors(containerColor = CardElevated, contentColor = AccentAmber)
                ) {
                    Icon(Icons.Rounded.Build, contentDescription = null, modifier = Modifier.size(18.dp))
                    Spacer(Modifier.width(6.dp))
                    Text("Bug & Glossary")
                }
                OutlinedButton(
                    onClick = onClearCache,
                    modifier = Modifier.weight(1f),
                    shape = RoundedCornerShape(14.dp)
                ) {
                    Icon(Icons.Rounded.CleaningServices, contentDescription = null, modifier = Modifier.size(18.dp), tint = TextSecondary)
                    Spacer(Modifier.width(6.dp))
                    Text("Clear Buffer", color = TextPrimary)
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
    onUpdate: (CastVoiceConfig) -> Unit
) {
    var expanded by remember { mutableStateOf(false) }
    val selectedLabel = voices.firstOrNull { it.name == config.voiceName }?.displayLabel ?: "Default hi-IN"

    Surface(shape = RoundedCornerShape(18.dp), color = CardSurface, modifier = Modifier.fillMaxWidth()) {
        Column(modifier = Modifier.padding(14.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
            Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                Box(
                    modifier = Modifier.size(28.dp).background(accent.copy(alpha = 0.2f), RoundedCornerShape(8.dp)),
                    contentAlignment = Alignment.Center
                ) {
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
                            onClick = {
                                onUpdate(config.copy(voiceName = v.name))
                                expanded = false
                            }
                        )
                    }
                }
            }

            Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                Text("Rate ${String.format("%.2f", config.rate)}x", modifier = Modifier.width(74.dp), style = MaterialTheme.typography.labelMedium)
                Slider(
                    value = config.rate,
                    onValueChange = { onUpdate(config.copy(rate = it)) },
                    valueRange = 0.65f..1.55f,
                    modifier = Modifier.weight(1f),
                    colors = SliderDefaults.colors(thumbColor = accent, activeTrackColor = accent)
                )
            }

            Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                Text("Pitch ${String.format("%.2f", config.pitch)}", modifier = Modifier.width(74.dp), style = MaterialTheme.typography.labelMedium)
                Slider(
                    value = config.pitch,
                    onValueChange = { onUpdate(config.copy(pitch = it)) },
                    valueRange = 0.65f..1.45f,
                    modifier = Modifier.weight(1f),
                    colors = SliderDefaults.colors(thumbColor = accent, activeTrackColor = accent)
                )
            }
        }
    }
}
