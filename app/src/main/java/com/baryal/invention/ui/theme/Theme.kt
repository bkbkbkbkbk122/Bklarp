package com.baryal.invention.ui.theme

import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Typography
import androidx.compose.material3.darkColorScheme
import androidx.compose.material3.lightColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.staticCompositionLocalOf
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontFamily
import com.baryal.invention.core.Prefs

object IOS {
    val Blue = Color(0xFF0A84FF)
    val Green = Color(0xFF30D158)
    val Red = Color(0xFFFF453A)
    val Orange = Color(0xFFFF9F0A)
    val Yellow = Color(0xFFFFD60A)
    val Purple = Color(0xFFBF5AF2)
    val Pink = Color(0xFFFF375F)
    val Teal = Color(0xFF64D2FF)
    val Indigo = Color(0xFF5E5CE6)
}

data class AppFont(val name: String, val family: FontFamily)

val AppFonts = listOf(
    AppFont("System", FontFamily.Default),
    AppFont("Clean Sans", FontFamily.SansSerif),
    AppFont("Serif", FontFamily.Serif),
    AppFont("Mono", FontFamily.Monospace),
    AppFont("Handwritten", FontFamily.Cursive),
)

/** Colors for the liquid-glass look. */
data class GlassColors(
    val dark: Boolean,
    val base: Color,
    val fillTop: Color,
    val fillBottom: Color,
    val strokeHi: Color,
    val strokeLo: Color,
    val text: Color,
    val subtext: Color,
    val chip: Color,
    val blobs: List<Color>,
)

private val DarkGlass = GlassColors(
    dark = true,
    base = Color(0xFF07070F),
    fillTop = Color.White.copy(alpha = 0.13f),
    fillBottom = Color.White.copy(alpha = 0.05f),
    strokeHi = Color.White.copy(alpha = 0.38f),
    strokeLo = Color.White.copy(alpha = 0.06f),
    text = Color.White,
    subtext = Color.White.copy(alpha = 0.62f),
    chip = Color.White.copy(alpha = 0.12f),
    blobs = listOf(Color(0xFF5B5BFF), Color(0xFFA23BFF), Color(0xFF00C2B8), Color(0xFFFF4D8D)),
)

private val LightGlass = GlassColors(
    dark = false,
    base = Color(0xFFEFF1F8),
    fillTop = Color.White.copy(alpha = 0.78f),
    fillBottom = Color.White.copy(alpha = 0.48f),
    strokeHi = Color.White,
    strokeLo = Color.White.copy(alpha = 0.35f),
    text = Color(0xFF0B0B14),
    subtext = Color(0xFF0B0B14).copy(alpha = 0.58f),
    chip = Color.Black.copy(alpha = 0.06f),
    blobs = listOf(Color(0xFF8FA2FF), Color(0xFFD7A6FF), Color(0xFF7FE8DF), Color(0xFFFFB3CF)),
)

val LocalGlass = staticCompositionLocalOf { DarkGlass }

private fun Typography.withFamily(f: FontFamily) = Typography(
    displayLarge = displayLarge.copy(fontFamily = f),
    displayMedium = displayMedium.copy(fontFamily = f),
    displaySmall = displaySmall.copy(fontFamily = f),
    headlineLarge = headlineLarge.copy(fontFamily = f),
    headlineMedium = headlineMedium.copy(fontFamily = f),
    headlineSmall = headlineSmall.copy(fontFamily = f),
    titleLarge = titleLarge.copy(fontFamily = f),
    titleMedium = titleMedium.copy(fontFamily = f),
    titleSmall = titleSmall.copy(fontFamily = f),
    bodyLarge = bodyLarge.copy(fontFamily = f),
    bodyMedium = bodyMedium.copy(fontFamily = f),
    bodySmall = bodySmall.copy(fontFamily = f),
    labelLarge = labelLarge.copy(fontFamily = f),
    labelMedium = labelMedium.copy(fontFamily = f),
    labelSmall = labelSmall.copy(fontFamily = f),
)

@Composable
fun BaryalTheme(content: @Composable () -> Unit) {
    val mode by Prefs.themeMode.flow.collectAsState()
    val fontIndex by Prefs.appFont.flow.collectAsState()
    val dark = when (mode) {
        1 -> true
        2 -> false
        else -> isSystemInDarkTheme()
    }
    val glass = if (dark) DarkGlass else LightGlass
    val scheme = if (dark) {
        darkColorScheme(primary = IOS.Blue, secondary = IOS.Purple, tertiary = IOS.Teal, background = glass.base, surface = Color(0xFF16161F), onSurface = Color.White, onBackground = Color.White)
    } else {
        lightColorScheme(primary = IOS.Blue, secondary = IOS.Purple, tertiary = IOS.Teal, background = glass.base, surface = Color.White, onSurface = glass.text, onBackground = glass.text)
    }
    val family = AppFonts.getOrElse(fontIndex) { AppFonts[0] }.family
    CompositionLocalProvider(LocalGlass provides glass) {
        MaterialTheme(colorScheme = scheme, typography = Typography().withFamily(family), content = content)
    }
}
