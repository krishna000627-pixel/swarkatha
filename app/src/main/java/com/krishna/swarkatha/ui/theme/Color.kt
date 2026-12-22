package com.krishna.swarkatha.ui.theme

import androidx.compose.ui.graphics.Color

// SimpMusic-inspired AMOLED black + translucent liquid-glass palette
// Existing token names are kept intact so all sheets/components stay compatible.
val ObsidianBg = Color(0xFF000000)       // Pure AMOLED black
val DeepSurface = Color(0xFF0C0C10)      // Sheet / dialog base
val CardSurface = Color(0xFF14141A)      // Subtle raised row / surface
val CardElevated = Color(0xFF1E1E28)     // Active highlight / chip fill
val CardBorder = Color(0x26FFFFFF)       // Hairline white glass stroke

val GlassFill = Color(0x1CFFFFFF)        // Frosted liquid-glass fill
val GlassFillStrong = Color(0xE614141A)  // Mini-player / bar backing
val GlassStroke = Color(0x29FFFFFF)      // Crisp translucent rim

val PurpleGlowTop = Color(0xFF2B145A)    // Fallback ambient top glow
val PurpleGlowMid = Color(0xFF120826)    // Fallback ambient mid fade

// Vibrant violet + soft lavender + rose accents on AMOLED black
val AccentOrange = Color(0xFF8B5CF6)     // Primary accent (vivid violet)
val AccentAmber = Color(0xFFC4B5FD)      // Soft lavender highlight
val AccentPink = Color(0xFFF43F5E)       // Energetic rose-coral CTA accent
val AccentGlow = Color(0x448B5CF6)

val TextPrimary = Color(0xFFFFFFFF)
val TextSecondary = Color(0xFFB3B3C2)
val TextMuted = Color(0xFF717182)

// Speaker badge colors
val NarratorColor = Color(0xFF818CF8)    // Indigo for N:
val MaleColor = Color(0xFFFBBF24)        // Gold for M:
val FemaleColor = Color(0xFFF472B6)      // Rose for F:

// BGM mood colors
val MoodCalm = Color(0xFF38BDF8)
val MoodTense = Color(0xFFC084FC)
val MoodBattle = Color(0xFFFB7185)
val MoodSad = Color(0xFF60A5FA)
val MoodMystery = Color(0xFFA78BFA)

// Status & Glossary category colors
val SuccessGreen = Color(0xFF34D399)
val CatCharacter = Color(0xFFFBBF24)
val CatPlace = Color(0xFF38BDF8)
val CatCultivation = Color(0xFFC084FC)
val CatTerm = Color(0xFF818CF8)
val CatItem = Color(0xFF34D399)
val CatOther = Color(0xFF94A3B8)

fun moodColorFor(mood: String): Color = when (mood.lowercase().trim()) {
    "battle" -> MoodBattle
    "tense" -> MoodTense
    "sad" -> MoodSad
    "mystery" -> MoodMystery
    else -> MoodCalm
}
