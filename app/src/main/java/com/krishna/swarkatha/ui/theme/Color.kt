package com.krishna.swarkatha.ui.theme

import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.graphics.Color
import com.krishna.swarkatha.data.AppTheme

// Reactive whole-app palette tokens — updating these inside applyAppTheme()
// instantly recomposes every screen, sheet, dialog, search bar, and card.
var ObsidianBg: Color by mutableStateOf(Color(0xFF000000))
    internal set
var DeepSurface: Color by mutableStateOf(Color(0xFF0C0C10))
    internal set
var CardSurface: Color by mutableStateOf(Color(0xFF14141A))
    internal set
var CardElevated: Color by mutableStateOf(Color(0xFF1E1E28))
    internal set
var CardBorder: Color by mutableStateOf(Color(0x26FFFFFF))
    internal set

var GlassFill: Color by mutableStateOf(Color(0x1CFFFFFF))
    internal set
var GlassFillStrong: Color by mutableStateOf(Color(0xE614141A))
    internal set
var GlassStroke: Color by mutableStateOf(Color(0x29FFFFFF))
    internal set

var PurpleGlowTop: Color by mutableStateOf(Color(0xFF2B145A))
    internal set
var PurpleGlowMid: Color by mutableStateOf(Color(0xFF120826))
    internal set

var AccentOrange: Color by mutableStateOf(Color(0xFF8B5CF6))
    internal set
var AccentAmber: Color by mutableStateOf(Color(0xFFC4B5FD))
    internal set
var AccentPink: Color by mutableStateOf(Color(0xFFF43F5E))
    internal set
var AccentGlow: Color by mutableStateOf(Color(0x448B5CF6))
    internal set

var TextPrimary: Color by mutableStateOf(Color(0xFFFFFFFF))
    internal set
var TextSecondary: Color by mutableStateOf(Color(0xFFB3B3C2))
    internal set
var TextMuted: Color by mutableStateOf(Color(0xFF717182))
    internal set

var IsDarkAppTheme: Boolean by mutableStateOf(true)
    internal set

// Speaker badge colors (reactive: luminous on dark, rich muted ink on light)
var NarratorColor: Color by mutableStateOf(Color(0xFF818CF8))
    internal set
var MaleColor: Color by mutableStateOf(Color(0xFFFBBF24))
    internal set
var FemaleColor: Color by mutableStateOf(Color(0xFFF472B6))
    internal set

// BGM mood colors (reactive)
var MoodCalm: Color by mutableStateOf(Color(0xFF38BDF8))
    internal set
var MoodTense: Color by mutableStateOf(Color(0xFFC084FC))
    internal set
var MoodBattle: Color by mutableStateOf(Color(0xFFFB7185))
    internal set
var MoodSad: Color by mutableStateOf(Color(0xFF60A5FA))
    internal set
var MoodMystery: Color by mutableStateOf(Color(0xFFA78BFA))
    internal set

// Status & Glossary category colors (reactive: calm, readable ink tones on light themes)
var SuccessGreen: Color by mutableStateOf(Color(0xFF34D399))
    internal set
var CatCharacter: Color by mutableStateOf(Color(0xFFFBBF24))
    internal set
var CatPlace: Color by mutableStateOf(Color(0xFF38BDF8))
    internal set
var CatCultivation: Color by mutableStateOf(Color(0xFFC084FC))
    internal set
var CatTerm: Color by mutableStateOf(Color(0xFF818CF8))
    internal set
var CatItem: Color by mutableStateOf(Color(0xFF34D399))
    internal set
var CatOther: Color by mutableStateOf(Color(0xFF94A3B8))
    internal set

private fun applyDarkSemanticColors() {
    IsDarkAppTheme = true
    NarratorColor = Color(0xFF818CF8)
    MaleColor = Color(0xFFFBBF24)
    FemaleColor = Color(0xFFF472B6)
    MoodCalm = Color(0xFF38BDF8)
    MoodTense = Color(0xFFC084FC)
    MoodBattle = Color(0xFFFB7185)
    MoodSad = Color(0xFF60A5FA)
    MoodMystery = Color(0xFFA78BFA)
    SuccessGreen = Color(0xFF34D399)
    CatCharacter = Color(0xFFFBBF24)
    CatPlace = Color(0xFF38BDF8)
    CatCultivation = Color(0xFFC084FC)
    CatTerm = Color(0xFF818CF8)
    CatItem = Color(0xFF34D399)
    CatOther = Color(0xFF94A3B8)
}

fun applyAppTheme(theme: AppTheme) {
    when (theme) {
        AppTheme.MIDNIGHT_VIOLET -> {
            ObsidianBg = Color(0xFF000000)
            DeepSurface = Color(0xFF0C0C10)
            CardSurface = Color(0xFF14141A)
            CardElevated = Color(0xFF1E1E28)
            CardBorder = Color(0x26FFFFFF)
            GlassFill = Color(0x1CFFFFFF)
            GlassFillStrong = Color(0xE614141A)
            GlassStroke = Color(0x29FFFFFF)
            PurpleGlowTop = Color(0xFF2B145A)
            PurpleGlowMid = Color(0xFF120826)
            AccentOrange = Color(0xFF8B5CF6)
            AccentAmber = Color(0xFFC4B5FD)
            AccentGlow = Color(0x448B5CF6)
            TextPrimary = Color(0xFFFFFFFF)
            TextSecondary = Color(0xFFB3B3C2)
            TextMuted = Color(0xFF717182)
            applyDarkSemanticColors()
        }
        AppTheme.OCEAN_DARK -> {
            ObsidianBg = Color(0xFF050B14)
            DeepSurface = Color(0xFF0B1422)
            CardSurface = Color(0xFF101C2E)
            CardElevated = Color(0xFF17273E)
            CardBorder = Color(0x267DD3FC)
            GlassFill = Color(0x1A7DD3FC)
            GlassFillStrong = Color(0xE6101C2E)
            GlassStroke = Color(0x2E7DD3FC)
            PurpleGlowTop = Color(0xFF0C3B5E)
            PurpleGlowMid = Color(0xFF071A2E)
            AccentOrange = Color(0xFF0EA5E9)
            AccentAmber = Color(0xFF7DD3FC)
            AccentGlow = Color(0x440EA5E9)
            TextPrimary = Color(0xFFF0F9FF)
            TextSecondary = Color(0xFFA7C4DC)
            TextMuted = Color(0xFF64829E)
            applyDarkSemanticColors()
        }
        AppTheme.CRIMSON_NIGHT -> {
            ObsidianBg = Color(0xFF0A0608)
            DeepSurface = Color(0xFF140C10)
            CardSurface = Color(0xFF1D1217)
            CardElevated = Color(0xFF2A1920)
            CardBorder = Color(0x26FDA4AF)
            GlassFill = Color(0x1AFDA4AF)
            GlassFillStrong = Color(0xE61D1217)
            GlassStroke = Color(0x2EFDA4AF)
            PurpleGlowTop = Color(0xFF4C0D22)
            PurpleGlowMid = Color(0xFF200710)
            AccentOrange = Color(0xFFE11D48)
            AccentAmber = Color(0xFFFDA4AF)
            AccentGlow = Color(0x44E11D48)
            TextPrimary = Color(0xFFFFF1F2)
            TextSecondary = Color(0xFFD6B4BC)
            TextMuted = Color(0xFF8C6B73)
            applyDarkSemanticColors()
        }
        AppTheme.EMERALD_DARK -> {
            ObsidianBg = Color(0xFF050D0A)
            DeepSurface = Color(0xFF0B1712)
            CardSurface = Color(0xFF11221B)
            CardElevated = Color(0xFF183026)
            CardBorder = Color(0x266EE7B7)
            GlassFill = Color(0x1A6EE7B7)
            GlassFillStrong = Color(0xE611221B)
            GlassStroke = Color(0x2E6EE7B7)
            PurpleGlowTop = Color(0xFF0A402E)
            PurpleGlowMid = Color(0xFF061E16)
            AccentOrange = Color(0xFF10B981)
            AccentAmber = Color(0xFF6EE7B7)
            AccentGlow = Color(0x4410B981)
            TextPrimary = Color(0xFFECFDF5)
            TextSecondary = Color(0xFFA2CDBE)
            TextMuted = Color(0xFF61877A)
            applyDarkSemanticColors()
        }
        AppTheme.WARM_SEPIA -> {
            IsDarkAppTheme = false
            ObsidianBg = Color(0xFFF4ECD8)
            DeepSurface = Color(0xFFEFE5CE)
            CardSurface = Color(0xFFE7DBC0)
            CardElevated = Color(0xFFDDD0B2)
            CardBorder = Color(0x283A2C1D)
            GlassFill = Color(0x1A3A2C1D)
            GlassFillStrong = Color(0xEBEFE5CE)
            GlassStroke = Color(0x2E3A2C1D)
            PurpleGlowTop = Color(0xFFE2CEAB)
            PurpleGlowMid = Color(0xFFEDE0C6)
            AccentOrange = Color(0xFFB45309)
            AccentAmber = Color(0xFF92400E)
            AccentGlow = Color(0x33B45309)
            TextPrimary = Color(0xFF2B2014)
            TextSecondary = Color(0xFF5A4834)
            TextMuted = Color(0xFF7D6A54)
            NarratorColor = Color(0xFF434E80)
            MaleColor = Color(0xFF8F5414)
            FemaleColor = Color(0xFF963A5D)
            MoodCalm = Color(0xFF24667B)
            MoodTense = Color(0xFF684176)
            MoodBattle = Color(0xFFA0333D)
            MoodSad = Color(0xFF36597D)
            MoodMystery = Color(0xFF584575)
            SuccessGreen = Color(0xFF2B6B4F)
            CatCharacter = Color(0xFF8F5414)
            CatPlace = Color(0xFF24667B)
            CatCultivation = Color(0xFF684176)
            CatTerm = Color(0xFF434E80)
            CatItem = Color(0xFF2B6B4F)
            CatOther = Color(0xFF5F564A)
        }
        AppTheme.PAPER_LIGHT -> {
            IsDarkAppTheme = false
            ObsidianBg = Color(0xFFF7F7FA)
            DeepSurface = Color(0xFFFFFFFF)
            CardSurface = Color(0xFFECEEF4)
            CardElevated = Color(0xFFE2E5EE)
            CardBorder = Color(0x1F181826)
            GlassFill = Color(0x14181826)
            GlassFillStrong = Color(0xF0FFFFFF)
            GlassStroke = Color(0x24181826)
            PurpleGlowTop = Color(0xFFE0E7FF)
            PurpleGlowMid = Color(0xFFEEF2FF)
            AccentOrange = Color(0xFF4F46E5)
            AccentAmber = Color(0xFF4338CA)
            AccentGlow = Color(0x334F46E5)
            TextPrimary = Color(0xFF14141F)
            TextSecondary = Color(0xFF4B4B63)
            TextMuted = Color(0xFF75758E)
            NarratorColor = Color(0xFF3D488F)
            MaleColor = Color(0xFF9A5708)
            FemaleColor = Color(0xFFA4305E)
            MoodCalm = Color(0xFF0E6A85)
            MoodTense = Color(0xFF6B3FA0)
            MoodBattle = Color(0xFFBE2E43)
            MoodSad = Color(0xFF2B5B9E)
            MoodMystery = Color(0xFF5A4096)
            SuccessGreen = Color(0xFF1D734E)
            CatCharacter = Color(0xFF9A5708)
            CatPlace = Color(0xFF0E6A85)
            CatCultivation = Color(0xFF6B3FA0)
            CatTerm = Color(0xFF3D488F)
            CatItem = Color(0xFF1D734E)
            CatOther = Color(0xFF586070)
        }
    }
}

fun moodColorFor(mood: String): Color = when (mood.lowercase().trim()) {
    "battle" -> MoodBattle
    "tense" -> MoodTense
    "sad" -> MoodSad
    "mystery" -> MoodMystery
    else -> MoodCalm
}
