package com.example.wearboardgames

import android.content.Context
import androidx.compose.runtime.Composable
import androidx.compose.runtime.Immutable
import androidx.compose.runtime.remember
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.toArgb
import androidx.compose.ui.platform.LocalConfiguration
import androidx.compose.ui.platform.LocalContext
import androidx.wear.compose.material3.ColorScheme
import androidx.wear.compose.material3.MaterialTheme
import androidx.wear.compose.material3.MotionScheme
import androidx.wear.compose.material3.dynamicColorScheme

/**
 * Curated Material 3 Expressive dark/OLED fallback color scheme for watches where
 * system dynamic color is disabled or unavailable. Deep tonal surfaces and luminous
 * jewel-tone accents keep contrast crisp while preserving pure-black OLED edges.
 */
internal val ExpressiveFallbackColorScheme = ColorScheme(
    primary = Color(0xFF8CD3FF),
    primaryDim = Color(0xFF5FB8F2),
    primaryContainer = Color(0xFF133D5E),
    onPrimary = Color(0xFF00253A),
    onPrimaryContainer = Color(0xFFD6F0FF),
    secondary = Color(0xFFD8BEFF),
    secondaryDim = Color(0xFFB798EC),
    secondaryContainer = Color(0xFF3C2760),
    onSecondary = Color(0xFF281248),
    onSecondaryContainer = Color(0xFFF0E0FF),
    tertiary = Color(0xFF7AE8B4),
    tertiaryDim = Color(0xFF52C890),
    tertiaryContainer = Color(0xFF134532),
    onTertiary = Color(0xFF002B1B),
    onTertiaryContainer = Color(0xFFC7FCE2),
    surfaceContainerLow = Color(0xFF12161D),
    surfaceContainer = Color(0xFF1A1F28),
    surfaceContainerHigh = Color(0xFF252B37),
    onSurface = Color(0xFFF4F7FB),
    onSurfaceVariant = Color(0xFFB3BDCC),
    outline = Color(0xFF6E788A),
    outlineVariant = Color(0xFF333B4A),
    background = Color(0xFF000000),
    onBackground = Color(0xFFF4F7FB),
    error = Color(0xFFFF8990),
    errorDim = Color(0xFFE5646E),
    errorContainer = Color(0xFF641822),
    onError = Color(0xFF3D0008),
    onErrorContainer = Color(0xFFFFDAD9),
)

/**
 * Color tokens bridged from the active Wear M3E Compose theme into Canvas-based games
 * so every game automatically follows system Dynamic Color or the expressive fallback.
 */
@Immutable
internal data class GameThemePalette(
    val background: Int,
    val surface: Int,
    val surfaceHigh: Int,
    val primary: Int,
    val secondary: Int,
    val onSurface: Int,
    val onSurfaceVariant: Int,
    val dangerContainer: Int,
    val onDangerContainer: Int,
)

@Composable
internal fun rememberGameThemePalette(): GameThemePalette {
    val cs = MaterialTheme.colorScheme
    return remember(cs) {
        GameThemePalette(
            background = cs.background.toArgb(),
            surface = cs.surfaceContainer.toArgb(),
            surfaceHigh = cs.surfaceContainerHigh.toArgb(),
            primary = cs.primary.toArgb(),
            secondary = cs.secondary.toArgb(),
            onSurface = cs.onSurface.toArgb(),
            onSurfaceVariant = cs.onSurfaceVariant.toArgb(),
            dangerContainer = cs.errorContainer.toArgb(),
            onDangerContainer = cs.onErrorContainer.toArgb(),
        )
    }
}

@Immutable
internal data class BadgeColors(
    val container: Color,
    val content: Color,
    val accentEnd: Color = container,
)

@Composable
internal fun categoryBadgeColors(category: String): BadgeColors {
    val cs = MaterialTheme.colorScheme
    return when (category) {
        "棋盘对战" -> BadgeColors(cs.primaryContainer, cs.onPrimaryContainer, cs.primary.copy(alpha = 0.28f))
        "益智解谜" -> BadgeColors(cs.tertiaryContainer, cs.onTertiaryContainer, cs.tertiary.copy(alpha = 0.26f))
        "街机经典" -> BadgeColors(cs.secondaryContainer, cs.onSecondaryContainer, cs.secondary.copy(alpha = 0.28f))
        "轻松挑战" -> BadgeColors(Color(0xFF473312), Color(0xFFFFE0A3), Color(0xFF6E4B16))
        else -> BadgeColors(cs.primaryContainer, cs.onPrimaryContainer, cs.primary.copy(alpha = 0.25f))
    }
}

@Composable
internal fun WearGamesTheme(
    useDynamicColor: Boolean,
    expressiveMotion: Boolean,
    themeRevision: Int,
    content: @Composable () -> Unit,
) {
    val context: Context = LocalContext.current
    val configuration = LocalConfiguration.current
    val colorScheme = remember(context, configuration, useDynamicColor, themeRevision) {
        if (useDynamicColor) dynamicColorScheme(context) ?: ExpressiveFallbackColorScheme
        else ExpressiveFallbackColorScheme
    }
    val motionScheme = remember(expressiveMotion) {
        if (expressiveMotion) MotionScheme.expressive() else MotionScheme.standard()
    }
    MaterialTheme(
        colorScheme = colorScheme,
        motionScheme = motionScheme,
        content = content,
    )
}
