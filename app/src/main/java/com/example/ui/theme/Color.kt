package com.example.ui.theme

import androidx.compose.ui.graphics.Color

enum class AccentOption(
    val id: String,
    val label: String,
    val primary: Color,
    val primaryContainer: Color,
    val glow: Color
) {
    SCARLET(
        id = "scarlet",
        label = "Scarlet",
        primary = Color(0xFFE50914),
        primaryContainer = Color(0xFF6B060D),
        glow = Color(0xFFFF3B47)
    ),
    CRIMSON(
        id = "crimson",
        label = "Ruby",
        primary = Color(0xFFD7193C),
        primaryContainer = Color(0xFF5D0819),
        glow = Color(0xFFFF4D6D)
    ),
    ROSE(
        id = "rose",
        label = "Velvet Rose",
        primary = Color(0xFFF43F5E),
        primaryContainer = Color(0xFF6A1025),
        glow = Color(0xFFFB7185)
    ),
    AMBER(
        id = "amber",
        label = "Amber Gold",
        primary = Color(0xFFF59E0B),
        primaryContainer = Color(0xFF5A3704),
        glow = Color(0xFFFBBF24)
    ),
    VIOLET(
        id = "violet",
        label = "Amethyst",
        primary = Color(0xFFA855F7),
        primaryContainer = Color(0xFF42156D),
        glow = Color(0xFFC084FC)
    );

    companion object {
        fun fromId(id: String?): AccentOption =
            entries.firstOrNull { it.id == id } ?: SCARLET
    }
}

enum class ThemeModeOption(val id: String, val label: String) {
    DARK("dark", "Dark Luxury"),
    LIGHT("light", "Light Frosted"),
    SYSTEM("system", "System");

    companion object {
        fun fromId(id: String?): ThemeModeOption =
            entries.firstOrNull { it.id == id } ?: DARK
    }
}

// Dark Luxury Glass Palette
val ObsidianBlack = Color(0xFF090709)
val SmokedObsidian = Color(0xFF140D11)
val DeepRubySurface = Color(0xFF1C1016)
val GlassDarkFill = Color(0xB8180E14)
val GlassDarkElevated = Color(0xCC24141C)
val GlassBorderDark = Color(0x3DFFFFFF)
val TextPrimaryDark = Color(0xFFF8F4F5)
val TextSecondaryDark = Color(0xFFB9A6AC)

// Light Frosted Glass Palette
val IvoryMist = Color(0xFFFAF5F6)
val RoseQuartzSurface = Color(0xFFF3E9EC)
val GlassLightFill = Color(0xCCFFFFFF)
val GlassLightElevated = Color(0xE6FFF7F8)
val GlassBorderLight = Color(0x337A1120)
val TextPrimaryLight = Color(0xFF1A0E12)
val TextSecondaryLight = Color(0xFF634C54)
