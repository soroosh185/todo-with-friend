package com.example.ui.theme

import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.ColorScheme
import androidx.compose.material3.Shapes
import androidx.compose.material3.darkColorScheme
import androidx.compose.material3.lightColorScheme
import androidx.compose.runtime.Immutable
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import com.example.data.model.SegahThemeId

@Immutable
data class SegahThemePalette(
    val id: SegahThemeId,
    val isDark: Boolean,
    val background: Color,
    val surface: Color,
    val surfaceVariant: Color,
    val primary: Color,
    val onPrimary: Color,
    val primarySoft: Color,
    val textPrimary: Color,
    val textSecondary: Color,
    val border: Color,
    val cardCornerRadius: Dp,
    val success: Color,
    val warning: Color,
    val danger: Color,
    // Chat-specific native messenger tokens
    val chatBackdrop: Color,
    val bubbleOutBg: Color,
    val bubbleOutText: Color,
    val bubbleInBg: Color,
    val bubbleInText: Color,
    // Kept for backwards compatibility with any existing references
    val bubbleBg: Color = bubbleInBg,
    val bubbleText: Color = bubbleInText,
    val bubbleBorder: Color = border,
    val bubbleAccent: Color = primary,
    val bannerStart: Color = primary,
    val bannerEnd: Color = primary,
    val swatches: List<Color> = listOf(background, surface, primary, border)
) {
    fun toColorScheme(): ColorScheme {
        return if (isDark) {
            darkColorScheme(
                primary = primary,
                onPrimary = onPrimary,
                primaryContainer = primarySoft,
                onPrimaryContainer = primary,
                secondary = primary,
                onSecondary = onPrimary,
                background = background,
                onBackground = textPrimary,
                surface = surface,
                onSurface = textPrimary,
                surfaceVariant = surfaceVariant,
                onSurfaceVariant = textSecondary,
                outline = border,
                outlineVariant = border,
                error = danger,
                onError = Color.White
            )
        } else {
            lightColorScheme(
                primary = primary,
                onPrimary = onPrimary,
                primaryContainer = primarySoft,
                onPrimaryContainer = primary,
                secondary = primary,
                onSecondary = onPrimary,
                background = background,
                onBackground = textPrimary,
                surface = surface,
                onSurface = textPrimary,
                surfaceVariant = surfaceVariant,
                onSurfaceVariant = textSecondary,
                outline = border,
                outlineVariant = border,
                error = danger,
                onError = Color.White
            )
        }
    }

    fun toShapes(): Shapes = Shapes(
        small = RoundedCornerShape(10.dp),
        medium = RoundedCornerShape(14.dp),
        large = RoundedCornerShape(18.dp)
    )
}

object SegahThemes {
    val Light = SegahThemePalette(
        id = SegahThemeId.CLASSIC_LIGHT,
        isDark = false,
        background = Color(0xFFF5F6F8),
        surface = Color(0xFFFFFFFF),
        surfaceVariant = Color(0xFFECEEF2),
        primary = Color(0xFF0E7C6B),
        onPrimary = Color.White,
        primarySoft = Color(0xFFE5F3F0),
        textPrimary = Color(0xFF14181F),
        textSecondary = Color(0xFF647082),
        border = Color(0xFFE4E7EC),
        cardCornerRadius = 16.dp,
        success = Color(0xFF15803D),
        warning = Color(0xFFB45309),
        danger = Color(0xFFDC2626),
        chatBackdrop = Color(0xFFEBEEF2),
        bubbleOutBg = Color(0xFFD9F0EB),
        bubbleOutText = Color(0xFF0E2B26),
        bubbleInBg = Color(0xFFFFFFFF),
        bubbleInText = Color(0xFF14181F),
        bannerStart = Color(0xFF0E7C6B),
        bannerEnd = Color(0xFF0A5C50),
        swatches = listOf(Color(0xFFF5F6F8), Color(0xFFFFFFFF), Color(0xFF0E7C6B))
    )

    val Dark = SegahThemePalette(
        id = SegahThemeId.CLASSIC_DARK,
        isDark = true,
        background = Color(0xFF0E1014),
        surface = Color(0xFF161920),
        surfaceVariant = Color(0xFF212630),
        primary = Color(0xFF2DD4BF),
        onPrimary = Color(0xFF052924),
        primarySoft = Color(0xFF143531),
        textPrimary = Color(0xFFF2F4F7),
        textSecondary = Color(0xFF98A2B3),
        border = Color(0xFF262C37),
        cardCornerRadius = 16.dp,
        success = Color(0xFF34D399),
        warning = Color(0xFFFBBF24),
        danger = Color(0xFFF87171),
        chatBackdrop = Color(0xFF0B0D11),
        bubbleOutBg = Color(0xFF153E38),
        bubbleOutText = Color(0xFFE6FFFA),
        bubbleInBg = Color(0xFF1A1E26),
        bubbleInText = Color(0xFFF2F4F7),
        bannerStart = Color(0xFF12463E),
        bannerEnd = Color(0xFF161920),
        swatches = listOf(Color(0xFF0E1014), Color(0xFF161920), Color(0xFF2DD4BF))
    )

    // Keep backward-compatible aliases for server values while rendering strictly Light or Dark
    val all: List<SegahThemePalette> = listOf(Light, Dark)

    fun paletteFor(id: SegahThemeId): SegahThemePalette =
        if (id.isDark) Dark else Light
}
