package com.linegram.android.ui.theme

import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Typography
import androidx.compose.material3.darkColorScheme
import androidx.compose.material3.lightColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.sp
import com.linegram.android.core.ayu.ThemeMode

private val ObsidianDarkScheme = darkColorScheme(
    primary = Color(0xFF38BDF8),
    onPrimary = Color(0xFF06202E),
    primaryContainer = Color(0xFF10354A),
    onPrimaryContainer = Color(0xFFD0F0FF),
    secondary = Color(0xFF818CF8),
    onSecondary = Color(0xFF15183B),
    background = Color(0xFF090C12),
    onBackground = Color(0xFFE6EDF7),
    surface = Color(0xFF10151F),
    onSurface = Color(0xFFE6EDF7),
    surfaceVariant = Color(0xFF182130),
    onSurfaceVariant = Color(0xFF9FB0C7),
    outline = Color(0xFF283549),
    error = Color(0xFFF87171),
    onError = Color(0xFF330A0A)
)

private val CrispLightScheme = lightColorScheme(
    primary = Color(0xFF0284C7),
    onPrimary = Color(0xFFFFFFFF),
    primaryContainer = Color(0xFFE0F2FE),
    onPrimaryContainer = Color(0xFF0C4A6E),
    secondary = Color(0xFF4F46E5),
    onSecondary = Color(0xFFFFFFFF),
    background = Color(0xFFF4F7FB),
    onBackground = Color(0xFF0F172A),
    surface = Color(0xFFFFFFFF),
    onSurface = Color(0xFF0F172A),
    surfaceVariant = Color(0xFFE8EEF5),
    onSurfaceVariant = Color(0xFF475569),
    outline = Color(0xFFCBD5E1),
    error = Color(0xFFDC2626),
    onError = Color(0xFFFFFFFF)
)

val OnlineGreen = Color(0xFF22C55E)
val GhostAccent = Color(0xFFA78BFA)
val DeletedBadgeTint = Color(0xFFEF4444)

val AvatarPalette: List<Pair<Color, Color>> = listOf(
    Color(0xFF0284C7) to Color(0xFF38BDF8),
    Color(0xFF4F46E5) to Color(0xFF818CF8),
    Color(0xFF0D9488) to Color(0xFF2DD4BF),
    Color(0xFFD97706) to Color(0xFFFBBF24),
    Color(0xFFE11D48) to Color(0xFFFB7185),
    Color(0xFF7C3AED) to Color(0xFFA78BFA),
    Color(0xFF059669) to Color(0xFF34D399),
    Color(0xFFEA580C) to Color(0xFFFB923C)
)

private val LineTypography = Typography(
    titleLarge = TextStyle(
        fontSize = 20.sp,
        lineHeight = 26.sp,
        fontWeight = FontWeight.Bold
    ),
    titleMedium = TextStyle(
        fontSize = 16.sp,
        lineHeight = 22.sp,
        fontWeight = FontWeight.SemiBold
    ),
    bodyLarge = TextStyle(
        fontSize = 15.sp,
        lineHeight = 22.sp,
        fontWeight = FontWeight.Normal
    ),
    bodyMedium = TextStyle(
        fontSize = 14.sp,
        lineHeight = 20.sp,
        fontWeight = FontWeight.Normal
    ),
    labelMedium = TextStyle(
        fontSize = 12.sp,
        lineHeight = 16.sp,
        fontWeight = FontWeight.Medium
    ),
    labelSmall = TextStyle(
        fontSize = 11.sp,
        lineHeight = 14.sp,
        fontWeight = FontWeight.Medium
    )
)

@Composable
fun LineGramTheme(
    themeMode: ThemeMode = ThemeMode.DARK,
    content: @Composable () -> Unit
) {
    val dark = when (themeMode) {
        ThemeMode.DARK -> true
        ThemeMode.LIGHT -> false
        ThemeMode.SYSTEM -> isSystemInDarkTheme()
    }
    MaterialTheme(
        colorScheme = if (dark) ObsidianDarkScheme else CrispLightScheme,
        typography = LineTypography,
        content = content
    )
}
