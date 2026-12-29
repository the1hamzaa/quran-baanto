package com.example.ui.theme

import android.app.Activity
import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.darkColorScheme
import androidx.compose.material3.lightColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.SideEffect
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalView
import androidx.core.view.WindowCompat

private val LightM3Colors = lightColorScheme(
    primary = Color(0xFF1F3D36),          // Pine
    onPrimary = Color.White,
    primaryContainer = Color(0xFFE9E1D1),  // Soft neutral
    onPrimaryContainer = Color(0xFF1F3D36),
    secondary = Color(0xFFC5A77D),        // Gold
    onSecondary = Color(0xFF1B1B19),
    secondaryContainer = Color(0xFFE9E1D1),
    onSecondaryContainer = Color(0xFF1B1B19),
    tertiary = Color(0xFF642B3A),         // Wine accent
    onTertiary = Color.White,
    background = Color(0xFFF6F0E4),       // Light background
    onBackground = Color(0xFF1B1B19),     // Text
    surface = Color(0xFFF6F0E4),
    onSurface = Color(0xFF1B1B19),
    surfaceVariant = Color(0xFFE9E1D1),   // Soft neutral
    onSurfaceVariant = Color(0xFF6A6558), // Muted text
    outline = Color(0xFFC5A77D),          // Gold
    outlineVariant = Color(0xFFE9E1D1),   // Rules
    error = Color(0xFF642B3A),            // Wine
    onError = Color.White
)

private val DarkM3Colors = darkColorScheme(
    primary = Color(0xFFE2C891),          // Gold
    onPrimary = Color(0xFF0F1E19),
    primaryContainer = Color(0xFF17302A),
    onPrimaryContainer = Color(0xFFE2C891),
    secondary = Color(0xFFC9A86F),
    onSecondary = Color(0xFF0F1E19),
    secondaryContainer = Color(0xFF17302A),
    onSecondaryContainer = Color(0xFFEFE6D2),
    tertiary = Color(0xFFF0B7A4),
    onTertiary = Color(0xFF0F1E19),
    background = Color(0xFF0F1E19),       // Night pine
    onBackground = Color(0xFFEFE6D2),     // Ivory
    surface = Color(0xFF0F1E19),
    onSurface = Color(0xFFEFE6D2),
    surfaceVariant = Color(0xFF17302A),
    onSurfaceVariant = Color(0xFFA6A493),
    outline = Color(0xFFC9A86F),
    outlineVariant = Color(0xFF2B3B33),
    error = Color(0xFFF0B7A4),
    onError = Color(0xFF0F1E19),
    surfaceContainer = Color(0xFF17302A),
    surfaceContainerHigh = Color(0xFF1C3830),
    surfaceContainerLow = Color(0xFF132722)
)

@Composable
fun QuranBaantoTheme(
    darkTheme: Boolean = isSystemInDarkTheme(),
    content: @Composable () -> Unit
) {
    val quranColors = if (darkTheme) DarkQuranBaantoColors else LightQuranBaantoColors
    val m3ColorScheme = if (darkTheme) DarkM3Colors else LightM3Colors

    val view = LocalView.current
    if (!view.isInEditMode) {
        SideEffect {
            val window = (view.context as? Activity)?.window
            if (window != null) {
                WindowCompat.getInsetsController(window, view).apply {
                    isAppearanceLightStatusBars = !darkTheme
                    isAppearanceLightNavigationBars = !darkTheme
                }
            }
        }
    }

    CompositionLocalProvider(LocalQuranBaantoColors provides quranColors) {
        MaterialTheme(
            colorScheme = m3ColorScheme,
            typography = Typography,
            content = content
        )
    }
}
