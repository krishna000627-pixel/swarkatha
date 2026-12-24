package com.krishna.swarkatha.ui.theme

import android.app.Activity
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.darkColorScheme
import androidx.compose.material3.lightColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.SideEffect
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalView
import androidx.core.view.WindowCompat
import com.krishna.swarkatha.data.AppTheme

@Composable
fun DivyaAmarTheme(
    appTheme: AppTheme = AppTheme.MIDNIGHT_VIOLET,
    content: @Composable () -> Unit
) {
    applyAppTheme(appTheme)

    val view = LocalView.current
    if (!view.isInEditMode) {
        SideEffect {
            val window = (view.context as? Activity)?.window ?: return@SideEffect
            val controller = WindowCompat.getInsetsController(window, view)
            controller.isAppearanceLightStatusBars = !appTheme.isDark
            controller.isAppearanceLightNavigationBars = !appTheme.isDark
        }
    }

    val colorScheme = if (appTheme.isDark) {
        darkColorScheme(
            primary = AccentOrange,
            onPrimary = Color.White,
            secondary = AccentAmber,
            onSecondary = ObsidianBg,
            background = ObsidianBg,
            onBackground = TextPrimary,
            surface = DeepSurface,
            onSurface = TextPrimary,
            surfaceVariant = CardSurface,
            onSurfaceVariant = TextSecondary,
            outline = CardBorder
        )
    } else {
        lightColorScheme(
            primary = AccentOrange,
            onPrimary = Color.White,
            secondary = AccentAmber,
            onSecondary = Color.White,
            background = ObsidianBg,
            onBackground = TextPrimary,
            surface = DeepSurface,
            onSurface = TextPrimary,
            surfaceVariant = CardSurface,
            onSurfaceVariant = TextSecondary,
            outline = CardBorder
        )
    }

    MaterialTheme(
        colorScheme = colorScheme,
        typography = DivyaTypography,
        content = content
    )
}
