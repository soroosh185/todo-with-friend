package com.example.ui.theme

import androidx.compose.material3.MaterialTheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.staticCompositionLocalOf
import androidx.compose.ui.platform.LocalLayoutDirection
import androidx.compose.ui.unit.LayoutDirection
import com.example.data.model.SegahThemeId

val LocalSegahPalette = staticCompositionLocalOf { SegahThemes.Light }

@Composable
fun SegahTheme(
    themeId: SegahThemeId = SegahThemeId.CLASSIC_LIGHT,
    content: @Composable () -> Unit
) {
    val palette = SegahThemes.paletteFor(themeId)
    CompositionLocalProvider(
        LocalSegahPalette provides palette,
        LocalLayoutDirection provides LayoutDirection.Rtl
    ) {
        MaterialTheme(
            colorScheme = palette.toColorScheme(),
            typography = SegahTypography,
            shapes = palette.toShapes(),
            content = content
        )
    }
}
