package com.example.ui.theme

import androidx.compose.runtime.Composable
import androidx.compose.runtime.ReadOnlyComposable
import androidx.compose.runtime.staticCompositionLocalOf
import androidx.compose.ui.graphics.Color

/**
 * EXACT DESIGN TOKENS FOR QURAN BAANTO
 *
 * Light:
 * - background: #F6F0E4
 * - text: #1B1B19
 * - muted text: #6A6558
 * - soft neutral: #E9E1D1
 * - pine: #1F3D36
 * - gold: #C5A77D
 * - wine: #642B3A (accent only)
 * - rules: #E9E1D1
 * - deepest section: #15181C (for lower section in light mode)
 *
 * Dark (4.2, evening sky):
 * - background: #0F1E19, cards: #17302A
 * - text: #EFE6D2, muted text: #A6A493
 * - accents and buttons: gold #E2C891 (text on them #0F1E19), strokes #C9A86F
 * - wine text: #F0B7A4, rules: #2B3B33
 */
data class QuranBaantoColors(
    val isDark: Boolean,
    val background: Color,
    val text: Color,
    val mutedText: Color,
    val softNeutral: Color,
    val pine: Color,
    val pineText: Color,
    val pineStrokes: Color,
    val gold: Color,
    val wine: Color,
    val wineText: Color,
    val wineFill: Color,
    val rules: Color,
    val deepestSection: Color,
    /** Text and icons on a pine fill (white in light; deep night green on the gold fill in dark). */
    val onPine: Color = Color(0xFFFFFFFF),
    /** Cards and raised panels. */
    val card: Color = Color(0xFFEDE5D5)
) {
    val onSurfaceVariant: Color
        get() = mutedText
}

val LightQuranBaantoColors = QuranBaantoColors(
    isDark = false,
    background = Color(0xFFF6F0E4),
    text = Color(0xFF1B1B19),
    mutedText = Color(0xFF6A6558),
    softNeutral = Color(0xFFE9E1D1),
    pine = Color(0xFF1F3D36),
    pineText = Color(0xFF1F3D36),
    pineStrokes = Color(0xFF1F3D36),
    gold = Color(0xFFC5A77D),
    wine = Color(0xFF642B3A),
    wineText = Color(0xFF642B3A),
    wineFill = Color(0xFF642B3A),
    rules = Color(0xFFE9E1D1),
    deepestSection = Color(0xFF15181C)
)

/**
 * Dark (4.2): the Home evening sky, not inverted light mode. Deep pine-night background,
 * ivory text, gold for every accent; buttons are gold with night-green text.
 */
val DarkQuranBaantoColors = QuranBaantoColors(
    isDark = true,
    background = Color(0xFF0F1E19),
    text = Color(0xFFEFE6D2),
    mutedText = Color(0xFFA6A493),
    softNeutral = Color(0xFF17302A),
    pine = Color(0xFFE2C891),
    pineText = Color(0xFFE2C891),
    pineStrokes = Color(0xFFC9A86F),
    gold = Color(0xFFC9A86F),
    wine = Color(0xFF8A3A50),
    wineText = Color(0xFFF0B7A4),
    wineFill = Color(0xFF8A3A50),
    rules = Color(0xFF2B3B33),
    deepestSection = Color(0xFF0A1512),
    onPine = Color(0xFF0F1E19),
    card = Color(0xFF17302A)
)

val LocalQuranBaantoColors = staticCompositionLocalOf { LightQuranBaantoColors }

object QuranBaantoDesignSystem {
    val colors: QuranBaantoColors
        @Composable
        @ReadOnlyComposable
        get() = LocalQuranBaantoColors.current
}
