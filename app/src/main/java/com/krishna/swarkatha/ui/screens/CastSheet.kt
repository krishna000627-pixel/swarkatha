package com.krishna.swarkatha.ui.screens

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.ArrowDropDown
import androidx.compose.material.icons.rounded.PlayArrow
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.krishna.swarkatha.data.CastVoiceConfig
import com.krishna.swarkatha.data.PlayerUiState
import com.krishna.swarkatha.data.SpeakerRole
import com.krishna.swarkatha.data.TtsVoiceInfo
import com.krishna.swarkatha.ui.theme.*

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun CastSheet(
    state: PlayerUiState,
    onDismiss: () -> Unit,
    onUpdateCast: (SpeakerRole, CastVoiceConfig) -> Unit,
    onTestThreeVoices: () -> Unit,
    onBgmEnabledChange: (Boolean) -> Unit,
    onBgmVolumeChange: (Float) -> Unit,
    onSfxEnabledChange: (Boolean) -> Unit
) {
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
                .padding(bottom = 28.dp),
            verticalArrangement = Arrangement.spacedBy(16.dp)
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Column {
                    Text("Cast & Audio", style = MaterialTheme.typography.headlineMedium)
                    Text("Android on-device TTS voices (N / M / F)", style = MaterialTheme.typography.bodyMedium)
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

            // BGM & SFX Card
            Surface(
                shape = RoundedCornerShape(18.dp),
                color = CardSurface,
                modifier = Modifier.fillMaxWidth()
            ) {
                Column(modifier = Modifier.padding(14.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
                    Text("Background Music & SFX", style = MaterialTheme.typography.titleMedium)
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Text("Loop BGM (calm / tense / battle)", style = MaterialTheme.typography.bodyMedium)
                        Switch(checked = state.bgmEnabled, onCheckedChange = onBgmEnabledChange)
                    }
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(10.dp)
                    ) {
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
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Text("Play SFX cues (thunder, clash, bell...)", style = MaterialTheme.typography.bodyMedium)
                        Switch(checked = state.sfxEnabled, onCheckedChange = onSfxEnabledChange)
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
    onUpdate: (CastVoiceConfig) -> Unit
) {
    var expanded by remember { mutableStateOf(false) }
    val selectedLabel = voices.firstOrNull { it.name == config.voiceName }?.displayLabel ?: "Default hi-IN"

    Surface(
        shape = RoundedCornerShape(18.dp),
        color = CardSurface,
        modifier = Modifier.fillMaxWidth()
    ) {
        Column(modifier = Modifier.padding(14.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
            Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                Box(
                    modifier = Modifier
                        .size(28.dp)
                        .background(accent.copy(alpha = 0.2f), RoundedCornerShape(8.dp)),
                    contentAlignment = Alignment.Center
                ) {
                    Text(role.code, color = accent, fontWeight = FontWeight.Bold, fontSize = 13.sp)
                }
                Text(role.label, style = MaterialTheme.typography.titleMedium, color = accent)
            }

            Box {
                OutlinedButton(
                    onClick = { expanded = true },
                    modifier = Modifier.fillMaxWidth(),
                    shape = RoundedCornerShape(12.dp)
                ) {
                    Text(selectedLabel, modifier = Modifier.weight(1f), maxLines = 1, color = TextPrimary)
                    Icon(Icons.Rounded.ArrowDropDown, contentDescription = null, tint = TextSecondary)
                }
                DropdownMenu(
                    expanded = expanded,
                    onDismissRequest = { expanded = false },
                    modifier = Modifier.background(CardElevated)
                ) {
                    voices.forEach { v ->
                        DropdownMenuItem(
                            text = {
                                Text(
                                    v.displayLabel,
                                    color = if (v.isHindi) TextPrimary else TextMuted,
                                    fontSize = 13.sp
                                )
                            },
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
