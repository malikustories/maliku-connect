package com.minicoy.connect.ui.theme

import androidx.compose.ui.graphics.luminance
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Shapes
import androidx.compose.material3.darkColorScheme
import androidx.compose.material3.lightColorScheme
import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.runtime.Composable
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.lerp
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.ReadOnlyComposable
import androidx.compose.runtime.staticCompositionLocalOf
import androidx.compose.ui.unit.dp

private val MinicoyColors = lightColorScheme(
    primary = Lagoon,
    onPrimary = SurfaceWhite,
    primaryContainer = LagoonTint,
    onPrimaryContainer = OceanNavy,
    secondary = OceanNavy,
    onSecondary = SurfaceWhite,
    secondaryContainer = SandDeep,
    onSecondaryContainer = OceanNavy,
    tertiary = Coral,
    onTertiary = SurfaceWhite,
    background = Sand,
    onBackground = TextPrimary,
    surface = SurfaceWhite,
    onSurface = TextPrimary,
    surfaceVariant = SandDeep,
    onSurfaceVariant = TextSecondary,
    surfaceContainerLowest = SurfaceWhite,
    surfaceContainerLow = SandLow,
    surfaceContainer = SurfaceWhite,
    surfaceContainerHigh = SandDeep,
    surfaceContainerHighest = SandDeepest,
    inverseSurface = OceanNavy,
    inverseOnSurface = Sand,
    outline = OceanNavy.copy(alpha = 0.12f),
    outlineVariant = OceanNavy.copy(alpha = 0.06f),
    error = CoralDeep,
)

private val MinicoyDarkColors = darkColorScheme(
    primary = LagoonGlow,
    onPrimary = NightOcean,
    primaryContainer = LagoonNight,
    onPrimaryContainer = Color(0xFFC7EEF0),
    secondary = Moonlight,
    onSecondary = NightOcean,
    secondaryContainer = NightSurfaceHigh,
    onSecondaryContainer = Moonlight,
    tertiary = CoralNight,
    onTertiary = NightOcean,
    background = NightOcean,
    onBackground = Moonlight,
    surface = NightSurface,
    onSurface = Moonlight,
    surfaceVariant = NightSurfaceHigh,
    onSurfaceVariant = Moonlight.copy(alpha = 0.66f),
    surfaceContainerLowest = NightOcean,
    surfaceContainerLow = Color(0xFF0E1C27),
    surfaceContainer = NightSurface,
    surfaceContainerHigh = NightSurfaceHigh,
    inverseSurface = Moonlight,
    inverseOnSurface = NightOcean,
    surfaceContainerHighest = NightSurfaceHigh,
    outline = Color.White.copy(alpha = 0.14f),
    outlineVariant = Color.White.copy(alpha = 0.07f),
    error = CoralNight,
)

private val MinicoyShapes = Shapes(
    extraSmall = RoundedCornerShape(8.dp),
    small = RoundedCornerShape(12.dp),
    medium = RoundedCornerShape(16.dp),
    large = RoundedCornerShape(24.dp),
    extraLarge = RoundedCornerShape(32.dp),
)

/** True inside the Night Lagoon theme. Use it for the few things a colour scheme can't express. */
val LocalDarkTheme = staticCompositionLocalOf { false }

/** One spacing scale for the whole app (8-point grid, 4 for hairline gaps). */
object Spacing {
    val xxs = 4.dp
    val xs = 8.dp
    val s = 12.dp
    val m = 16.dp
    val l = 24.dp
    val xl = 32.dp
    val xxl = 48.dp
    /** Side margin of screen content. */
    val screen = 24.dp
    /** Side margin of full-width cards in lists. */
    val card = 16.dp
    /** Widest a column of reading content gets on tablets and in landscape. */
    val readableWidth = 720.dp
}

/**
 * Category hues are tuned for cream. On the Night Lagoon they're lifted towards moonlight so
 * icons and labels keep their contrast on dark surfaces.
 */
@Composable
@ReadOnlyComposable
fun Color.adaptive(): Color = if (LocalDarkTheme.current) lerp(this, Moonlight, 0.38f) else this

@Composable
fun MinicoyTheme(
    dark: Boolean = isSystemInDarkTheme(),
    accent: com.minicoy.connect.data.AccentColor = com.minicoy.connect.data.AccentColor.Lagoon,
    village: VillageTheme? = null,
    content: @Composable () -> Unit,
) {
    val base = if (dark) MinicoyDarkColors else MinicoyColors
    val scheme = androidx.compose.runtime.remember(dark, accent, village) {
        if (village != null) villageScheme(base, village, dark) else if (accent == com.minicoy.connect.data.AccentColor.Lagoon) base
        else base.copy(
            primary = Color(if (dark) accent.dark else accent.light),
            primaryContainer = Color(if (dark) accent.darkTint else accent.lightTint),
            onPrimaryContainer = if (dark) lerp(Color(accent.dark), Color.White, 0.7f) else OceanNavy,
        )
    }
    CompositionLocalProvider(LocalDarkTheme provides dark, LocalVillageTheme provides village) {
        MaterialTheme(
            colorScheme = scheme,
            typography = MinicoyTypography,
            shapes = MinicoyShapes,
            content = content,
        )
    }
}


/**
 * The whole colour scheme in a village's colours: page, cards, containers, outlines and accents
 * are all mixed from its primary and secondary, kept soft enough that text stays easy to read.
 */
private fun villageScheme(base: androidx.compose.material3.ColorScheme, v: VillageTheme, dark: Boolean): androidx.compose.material3.ColorScheme {
    val p = v.accent(dark)
    // The secondary often is plain white or black; mix it with the primary so it still carries the village.
    val second = if (v.secondary.luminance() > 0.9f || v.secondary.luminance() < 0.02f) v.tertiary else v.secondary
    return if (dark) {
        val ink = Color(0xFF0B1016)
        base.copy(
            primary = p, onPrimary = ink,
            primaryContainer = lerp(ink, v.primary, 0.32f), onPrimaryContainer = lerp(p, Color.White, 0.7f),
            secondary = lerp(second, Color.White, 0.35f), onSecondary = ink,
            secondaryContainer = lerp(ink, second, 0.30f), onSecondaryContainer = lerp(second, Color.White, 0.75f),
            tertiary = lerp(v.tertiary, Color.White, 0.3f),
            background = lerp(ink, v.primary, 0.10f),
            surface = lerp(Color(0xFF131A22), v.primary, 0.12f),
            surfaceVariant = lerp(Color(0xFF1B242E), v.primary, 0.16f),
            surfaceContainerLowest = lerp(ink, v.primary, 0.06f),
            surfaceContainerLow = lerp(Color(0xFF10161D), v.primary, 0.10f),
            surfaceContainer = lerp(Color(0xFF131A22), v.primary, 0.12f),
            surfaceContainerHigh = lerp(Color(0xFF1B242E), v.primary, 0.16f),
            surfaceContainerHighest = lerp(Color(0xFF222C37), v.primary, 0.18f),
            outline = lerp(Color.White, v.primary, 0.5f).copy(alpha = 0.18f),
            outlineVariant = lerp(Color.White, v.primary, 0.5f).copy(alpha = 0.09f),
        )
    } else {
        val paper = Color(0xFFFCFBF8)
        base.copy(
            primary = p, onPrimary = Color.White,
            primaryContainer = lerp(Color.White, v.primary, 0.18f), onPrimaryContainer = lerp(p, Color.Black, 0.45f),
            secondary = lerp(second, Color.Black, 0.25f), onSecondary = Color.White,
            secondaryContainer = lerp(Color.White, second, 0.16f), onSecondaryContainer = lerp(second, Color.Black, 0.55f),
            tertiary = v.tertiary,
            background = lerp(paper, v.primary, 0.09f),
            surface = lerp(Color.White, v.primary, 0.025f),
            surfaceVariant = lerp(paper, v.primary, 0.14f),
            surfaceContainerLowest = Color.White,
            surfaceContainerLow = lerp(Color.White, v.primary, 0.05f),
            surfaceContainer = lerp(Color.White, v.primary, 0.03f),
            surfaceContainerHigh = lerp(paper, v.primary, 0.14f),
            surfaceContainerHighest = lerp(paper, v.primary, 0.2f),
            outline = lerp(OceanNavy, v.primary, 0.5f).copy(alpha = 0.16f),
            outlineVariant = lerp(OceanNavy, v.primary, 0.5f).copy(alpha = 0.08f),
        )
    }
}
