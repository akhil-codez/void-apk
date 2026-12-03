package com.example.ui.theme

import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.darkColorScheme
import androidx.compose.material3.lightColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.Immutable
import androidx.compose.runtime.staticCompositionLocalOf
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.luminance
import com.example.model.VoidSettings

@Immutable
data class VoidVisualTokens(
    val background: Color,
    val isLightEnvironment: Boolean,
    val primaryContent: Color,
    val secondaryContent: Color,
    val glassSurface: Color,
    val glassBorder: Color,
    val ambientGlow: Color
)

val LocalVoidTokens = staticCompositionLocalOf {
    VoidVisualTokens(
        background = VoidObsidian,
        isLightEnvironment = false,
        primaryContent = VoidSilver,
        secondaryContent = VoidMutedSilver,
        glassSurface = VoidSmokeGlassDark,
        glassBorder = VoidHairlineDark,
        ambientGlow = VoidCrystalGlow
    )
}

@Composable
fun VoidTheme(
    settings: VoidSettings,
    content: @Composable () -> Unit
) {
    val bgColor = if (settings.amoledBlack) VoidPureBlack else Color(settings.backgroundColorArgb)
    val isLight = bgColor.luminance() > 0.48f
    val glowColor = Color(settings.ambientGlowColorArgb)

    val tokens = if (isLight) {
        VoidVisualTokens(
            background = bgColor,
            isLightEnvironment = true,
            primaryContent = Color(0xFF14151A),
            secondaryContent = Color(0xFF5A5F6B),
            glassSurface = VoidSmokeGlassLight,
            glassBorder = VoidHairlineLight,
            ambientGlow = glowColor
        )
    } else {
        VoidVisualTokens(
            background = bgColor,
            isLightEnvironment = false,
            primaryContent = VoidSilver,
            secondaryContent = VoidMutedSilver,
            glassSurface = VoidSmokeGlassDark,
            glassBorder = VoidHairlineDark,
            ambientGlow = glowColor
        )
    }

    val colorScheme = if (isLight) {
        lightColorScheme(
            primary = tokens.primaryContent,
            onPrimary = bgColor,
            secondary = glowColor,
            background = bgColor,
            onBackground = tokens.primaryContent,
            surface = tokens.glassSurface,
            onSurface = tokens.primaryContent,
            surfaceVariant = Color(0xFFE7E8EE),
            onSurfaceVariant = tokens.secondaryContent,
            outline = tokens.glassBorder
        )
    } else {
        darkColorScheme(
            primary = tokens.primaryContent,
            onPrimary = bgColor,
            secondary = glowColor,
            background = bgColor,
            onBackground = tokens.primaryContent,
            surface = tokens.glassSurface,
            onSurface = tokens.primaryContent,
            surfaceVariant = Color(0xFF161822),
            onSurfaceVariant = tokens.secondaryContent,
            outline = tokens.glassBorder
        )
    }

    CompositionLocalProvider(LocalVoidTokens provides tokens) {
        MaterialTheme(
            colorScheme = colorScheme,
            typography = typographyForStyle(settings.typographyStyle),
            content = content
        )
    }
}
