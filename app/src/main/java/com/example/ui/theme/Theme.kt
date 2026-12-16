package com.example.ui.theme

import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Shapes
import androidx.compose.material3.darkColorScheme
import androidx.compose.material3.lightColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.staticCompositionLocalOf
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.unit.dp

data class ScarletGlassTokens(
    val isDark: Boolean,
    val accent: AccentOption,
    val glassFill: Color,
    val glassElevated: Color,
    val glassBorder: Color,
    val glowColor: Color
)

val LocalScarletGlass = staticCompositionLocalOf {
    ScarletGlassTokens(
        isDark = true,
        accent = AccentOption.SCARLET,
        glassFill = GlassDarkFill,
        glassElevated = GlassDarkElevated,
        glassBorder = GlassBorderDark,
        glowColor = AccentOption.SCARLET.glow
    )
}

val ScarletShapes = Shapes(
    small = RoundedCornerShape(10.dp),
    medium = RoundedCornerShape(18.dp),
    large = RoundedCornerShape(24.dp),
    extraLarge = RoundedCornerShape(32.dp)
)

@Composable
fun ScarletTheme(
    themeMode: ThemeModeOption = ThemeModeOption.DARK,
    accent: AccentOption = AccentOption.SCARLET,
    content: @Composable () -> Unit
) {
    val isDark = when (themeMode) {
        ThemeModeOption.DARK -> true
        ThemeModeOption.LIGHT -> false
        ThemeModeOption.SYSTEM -> isSystemInDarkTheme()
    }

    val colorScheme = if (isDark) {
        darkColorScheme(
            primary = accent.primary,
            onPrimary = Color.White,
            primaryContainer = accent.primaryContainer,
            onPrimaryContainer = Color(0xFFFFD9DC),
            secondary = accent.glow,
            onSecondary = Color.White,
            secondaryContainer = Color(0xFF2E1720),
            onSecondaryContainer = TextPrimaryDark,
            tertiary = Color(0xFFFFB4AB),
            background = ObsidianBlack,
            onBackground = TextPrimaryDark,
            surface = SmokedObsidian,
            onSurface = TextPrimaryDark,
            surfaceVariant = DeepRubySurface,
            onSurfaceVariant = TextSecondaryDark,
            outline = GlassBorderDark,
            error = Color(0xFFFF5A67),
            onError = Color.White
        )
    } else {
        lightColorScheme(
            primary = accent.primary,
            onPrimary = Color.White,
            primaryContainer = accent.primary.copy(alpha = 0.14f),
            onPrimaryContainer = Color(0xFF4A040A),
            secondary = accent.glow,
            onSecondary = Color.White,
            secondaryContainer = Color(0xFFF6E2E6),
            onSecondaryContainer = TextPrimaryLight,
            tertiary = Color(0xFF8C1D2D),
            background = IvoryMist,
            onBackground = TextPrimaryLight,
            surface = RoseQuartzSurface,
            onSurface = TextPrimaryLight,
            surfaceVariant = Color(0xFFEBDCDE),
            onSurfaceVariant = TextSecondaryLight,
            outline = GlassBorderLight,
            error = Color(0xFFBA1A28),
            onError = Color.White
        )
    }

    val glassTokens = ScarletGlassTokens(
        isDark = isDark,
        accent = accent,
        glassFill = if (isDark) GlassDarkFill else GlassLightFill,
        glassElevated = if (isDark) GlassDarkElevated else GlassLightElevated,
        glassBorder = if (isDark) GlassBorderDark else GlassBorderLight,
        glowColor = accent.glow
    )

    CompositionLocalProvider(LocalScarletGlass provides glassTokens) {
        MaterialTheme(
            colorScheme = colorScheme,
            typography = ScarletTypography,
            shapes = ScarletShapes,
            content = content
        )
    }
}
