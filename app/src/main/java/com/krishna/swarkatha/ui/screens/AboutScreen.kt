package com.krishna.swarkatha.ui.screens

import android.content.Intent
import android.net.Uri
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.ArrowBack
import androidx.compose.material.icons.automirrored.rounded.MenuBook
import androidx.compose.material.icons.rounded.*
import androidx.compose.material3.*
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalClipboardManager
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.text.AnnotatedString
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.krishna.swarkatha.R
import com.krishna.swarkatha.ui.theme.*

private const val REPO_URL = "https://github.com/krishna000627-pixel/swarkatha"

@Composable
fun AboutScreen(
    versionName: String = "23.0.0",
    onBack: () -> Unit,
    onToast: (String) -> Unit
) {
    val context = LocalContext.current
    val clipboard = LocalClipboardManager.current

    fun openRepo() {
        runCatching {
            val intent = Intent(Intent.ACTION_VIEW, Uri.parse(REPO_URL))
            context.startActivity(intent)
        }.onFailure {
            onToast("Couldn't open browser")
        }
    }

    Column(
        modifier = Modifier
            .fillMaxSize()
            .background(
                Brush.verticalGradient(
                    colors = listOf(PurpleGlowMid.copy(alpha = 0.7f), ObsidianBg, ObsidianBg)
                )
            )
    ) {
        // Top Bar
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
            Text(
                "About SwarKatha",
                color = TextPrimary,
                fontSize = 20.sp,
                fontWeight = FontWeight.ExtraBold
            )
        }

        Column(
            modifier = Modifier
                .weight(1f)
                .fillMaxWidth()
                .verticalScroll(rememberScrollState())
                .padding(horizontal = 18.dp)
                .padding(bottom = 32.dp),
            horizontalAlignment = Alignment.CenterHorizontally,
            verticalArrangement = Arrangement.spacedBy(14.dp)
        ) {
            // Avatar Hero Card
            Surface(
                shape = RoundedCornerShape(24.dp),
                color = CardSurface,
                border = BorderStroke(0.75.dp, AccentAmber.copy(alpha = 0.35f)),
                modifier = Modifier.fillMaxWidth()
            ) {
                Column(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(vertical = 22.dp, horizontal = 18.dp),
                    horizontalAlignment = Alignment.CenterHorizontally,
                    verticalArrangement = Arrangement.spacedBy(10.dp)
                ) {
                    Box(
                        modifier = Modifier
                            .size(116.dp)
                            .clip(CircleShape)
                            .border(
                                width = 3.dp,
                                brush = Brush.linearGradient(listOf(AccentAmber, AccentOrange, FemaleColor)),
                                shape = CircleShape
                            )
                            .padding(4.dp)
                    ) {
                        Image(
                            painter = painterResource(id = R.drawable.avatar_krishna),
                            contentDescription = "Krishna avatar",
                            contentScale = ContentScale.Crop,
                            modifier = Modifier
                                .fillMaxSize()
                                .clip(CircleShape)
                        )
                    }

                    Text(
                        text = "SwarKatha",
                        color = TextPrimary,
                        fontSize = 26.sp,
                        fontWeight = FontWeight.ExtraBold,
                        letterSpacing = (-0.5).sp
                    )

                    Surface(
                        shape = RoundedCornerShape(50),
                        color = AccentOrange.copy(alpha = 0.18f),
                        border = BorderStroke(0.75.dp, AccentAmber.copy(alpha = 0.5f))
                    ) {
                        Text(
                            text = "Made by Krishna ❤️",
                            color = AccentAmber,
                            fontSize = 13.5.sp,
                            fontWeight = FontWeight.Bold,
                            modifier = Modifier.padding(horizontal = 16.dp, vertical = 6.dp)
                        )
                    }

                    Text(
                        text = "Version $versionName • Offline-First Reader & TTS",
                        color = TextMuted,
                        fontSize = 12.sp
                    )
                }
            }

            // About the App Description
            Surface(
                shape = RoundedCornerShape(20.dp),
                color = CardSurface,
                border = BorderStroke(0.75.dp, GlassStroke),
                modifier = Modifier.fillMaxWidth()
            ) {
                Column(
                    modifier = Modifier.padding(16.dp),
                    verticalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        Icon(Icons.Rounded.Info, contentDescription = null, tint = AccentAmber, modifier = Modifier.size(18.dp))
                        Text("About the App", color = TextPrimary, fontSize = 15.sp, fontWeight = FontWeight.Bold)
                    }
                    Text(
                        text = "SwarKatha is a clean, distraction-free Hindi novel reader with optional multi-voice TTS built for long reading and listening sessions. Import your own .zip novel packs or chapter JSON files — everything stays offline, isolated per novel, and lightweight on RAM.",
                        color = TextSecondary,
                        fontSize = 13.sp,
                        lineHeight = 19.5.sp
                    )
                    Text(
                        text = "No ads, no accounts, no tracking. Just smooth reading, inline clickable lore terms, ambient BGM/SFX, and reliable background narration whenever you want to rest your eyes.",
                        color = TextSecondary,
                        fontSize = 13.sp,
                        lineHeight = 19.5.sp
                    )
                }
            }

            // Key Features
            Surface(
                shape = RoundedCornerShape(20.dp),
                color = CardSurface,
                border = BorderStroke(0.75.dp, GlassStroke),
                modifier = Modifier.fillMaxWidth()
            ) {
                Column(
                    modifier = Modifier.padding(16.dp),
                    verticalArrangement = Arrangement.spacedBy(10.dp)
                ) {
                    Text("Key Highlights", color = TextPrimary, fontSize = 15.sp, fontWeight = FontWeight.Bold)
                    AboutFeatureRow(Icons.Rounded.AutoStories, AccentAmber, "Reader-First Experience", "AMOLED, Charcoal, Sepia & Light themes, Sans/Serif fonts, extra-dim overlay, and Keep Screen On.")
                    AboutFeatureRow(Icons.AutoMirrored.Rounded.MenuBook, FemaleColor, "Inline Highlighted Glossary", "Lore terms are underlined right inside chapters — tap any highlighted word for instant read-only info.")
                    AboutFeatureRow(Icons.Rounded.RecordVoiceOver, MaleColor, "Single-Engine Multi-Voice TTS", "Narrator, Male & Female profiles on one lean TTS engine with background controls & auto-retry.")
                    AboutFeatureRow(Icons.Rounded.Memory, SuccessGreen, "Low-RAM & Smart Cache", "Preload OFF by default, capped cache (15/30/50 MB), single-novel chapter memory & trim hooks.")
                    AboutFeatureRow(Icons.Rounded.FolderZip, MoodCalm, "Per-Novel Packs & Backup", "Isolated glossaries, covers, BGM/SFX moods, pronunciation rules, and full ZIP export/restore.")
                }
            }

            // GitHub Repository Card
            Surface(
                shape = RoundedCornerShape(20.dp),
                color = CardSurface,
                border = BorderStroke(0.75.dp, AccentAmber.copy(alpha = 0.4f)),
                modifier = Modifier
                    .fillMaxWidth()
                    .clickable { openRepo() }
            ) {
                Column(
                    modifier = Modifier.padding(16.dp),
                    verticalArrangement = Arrangement.spacedBy(10.dp)
                ) {
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(10.dp)
                    ) {
                        Box(
                            modifier = Modifier
                                .size(38.dp)
                                .clip(RoundedCornerShape(12.dp))
                                .background(AccentOrange.copy(alpha = 0.18f)),
                            contentAlignment = Alignment.Center
                        ) {
                            Icon(Icons.Rounded.Code, contentDescription = null, tint = AccentAmber, modifier = Modifier.size(20.dp))
                        }
                        Column(modifier = Modifier.weight(1f)) {
                            Text("Source Code & Releases", color = TextPrimary, fontSize = 14.5.sp, fontWeight = FontWeight.Bold)
                            Text("github.com/krishna000627-pixel/swarkatha", color = AccentAmber, fontSize = 11.5.sp)
                        }
                    }
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        Button(
                            onClick = { openRepo() },
                            modifier = Modifier.weight(1f),
                            shape = RoundedCornerShape(12.dp),
                            colors = ButtonDefaults.buttonColors(containerColor = AccentOrange, contentColor = Color.White)
                        ) {
                            Icon(Icons.Rounded.OpenInNew, contentDescription = null, modifier = Modifier.size(16.dp))
                            Spacer(Modifier.width(6.dp))
                            Text("Open Repo", fontWeight = FontWeight.Bold, fontSize = 12.5.sp)
                        }
                        OutlinedButton(
                            onClick = {
                                clipboard.setText(AnnotatedString(REPO_URL))
                                onToast("Copied repository URL")
                            },
                            modifier = Modifier.weight(1f),
                            shape = RoundedCornerShape(12.dp)
                        ) {
                            Icon(Icons.Rounded.ContentCopy, contentDescription = null, tint = TextPrimary, modifier = Modifier.size(16.dp))
                            Spacer(Modifier.width(6.dp))
                            Text("Copy Link", color = TextPrimary, fontSize = 12.5.sp)
                        }
                    }
                }
            }

            // Tech Stack Chips
            Surface(
                shape = RoundedCornerShape(20.dp),
                color = CardSurface,
                border = BorderStroke(0.75.dp, GlassStroke),
                modifier = Modifier.fillMaxWidth()
            ) {
                Column(
                    modifier = Modifier.padding(16.dp),
                    verticalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    Text("Built With", color = TextPrimary, fontSize = 14.5.sp, fontWeight = FontWeight.Bold)
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(6.dp)
                    ) {
                        TechChip("Kotlin", Modifier.weight(1f))
                        TechChip("Compose", Modifier.weight(1f))
                        TechChip("Material 3", Modifier.weight(1f))
                    }
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(6.dp)
                    ) {
                        TechChip("Android TTS", Modifier.weight(1f))
                        TechChip("MediaSession", Modifier.weight(1f))
                        TechChip("Coroutines", Modifier.weight(1f))
                    }
                }
            }

            Text(
                text = "Crafted with passion for webnovel readers.\nMade by Krishna ❤️",
                color = TextMuted,
                fontSize = 11.5.sp,
                lineHeight = 17.sp,
                textAlign = TextAlign.Center,
                modifier = Modifier.padding(top = 4.dp)
            )
        }
    }
}

@Composable
private fun AboutFeatureRow(
    icon: ImageVector,
    tint: Color,
    title: String,
    subtitle: String
) {
    Row(
        modifier = Modifier.fillMaxWidth(),
        verticalAlignment = Alignment.Top,
        horizontalArrangement = Arrangement.spacedBy(10.dp)
    ) {
        Box(
            modifier = Modifier
                .size(32.dp)
                .clip(RoundedCornerShape(10.dp))
                .background(tint.copy(alpha = 0.16f)),
            contentAlignment = Alignment.Center
        ) {
            Icon(icon, contentDescription = null, tint = tint, modifier = Modifier.size(17.dp))
        }
        Column(modifier = Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(1.dp)) {
            Text(title, color = TextPrimary, fontSize = 13.sp, fontWeight = FontWeight.SemiBold)
            Text(subtitle, color = TextSecondary, fontSize = 11.5.sp, lineHeight = 16.sp)
        }
    }
}

@Composable
private fun TechChip(label: String, modifier: Modifier = Modifier) {
    Surface(
        shape = RoundedCornerShape(10.dp),
        color = CardElevated,
        border = BorderStroke(0.5.dp, GlassStroke),
        modifier = modifier
    ) {
        Text(
            text = label,
            color = TextSecondary,
            fontSize = 11.sp,
            fontWeight = FontWeight.SemiBold,
            textAlign = TextAlign.Center,
            modifier = Modifier.padding(vertical = 7.dp, horizontal = 4.dp)
        )
    }
}
