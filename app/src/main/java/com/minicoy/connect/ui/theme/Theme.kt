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
    surfaceContainer = Color(0xFFFFFCF5),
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
    onPrimaryContainer = Color(0xFFCDF7F5),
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
    onSurfaceVariant = Moonlight.copy(alpha = 0.70f),
    surfaceContainerLowest = NightOcean,
    surfaceContainerLow = Color(0xFF0A1B29),
    surfaceContainer = NightSurface,
    surfaceContainerHigh = NightSurfaceHigh,
    inverseSurface = Moonlight,
    inverseOnSurface = NightOcean,
    surfaceContainerHighest = Color(0xFF1D4058),
    outline = Color.White.copy(alpha = 0.16f),
    outlineVariant = Color.White.copy(alpha = 0.07f),
    error = CoralNight,
)

private val MinicoyShapes = Shapes(
    extraSmall = RoundedCornerShape(8.dp),
    small = RoundedCornerShape(14.dp),
    medium = RoundedCornerShape(18.dp),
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
    /** The app's own colour as set on the server, for members who kept the built-in one. */
    appColour: Color? = null,
    content: @Composable () -> Unit,
) {
    val base = if (dark) MinicoyDarkColors else MinicoyColors
    val scheme = androidx.compose.runtime.remember(dark, accent, village, appColour) {
        if (village != null) villageScheme(base, village, dark)
        else if (accent == com.minicoy.connect.data.AccentColor.Lagoon && appColour != null) {
            // Deepened or lifted until words on it are easy to read, whatever colour was chosen.
            val c = VillageTheme("", appColour, Color.White, appColour, VillageSymbol.Star).accent(dark)
            base.copy(primary = c, primaryContainer = if (dark) lerp(Color(0xFF0E2538), c, 0.24f) else lerp(Color.White, c, 0.18f),
                onPrimaryContainer = if (dark) lerp(c, Color.White, 0.7f) else OceanNavy)
        }
        else if (accent == com.minicoy.connect.data.AccentColor.Lagoon) base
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
        ) {
            // Everything tappable gives under the finger and spreads a ring of water.
            CompositionLocalProvider(androidx.compose.foundation.LocalIndication provides com.minicoy.connect.ui.motion.WaterTouch(scheme.primary), content = content)
        }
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
        val ink = Color(0xFF05121D)
        // Warm colours mixed into night blue turn brown, so they only get a trace; cool ones can take more.
        val k = if (v.primary.blue > v.primary.red * 0.62f) 1f else 0.42f
        base.copy(
            primary = p, onPrimary = ink,
            primaryContainer = if (v.flagSymbol != null) Color(0xFF25407F) else lerp(Color(0xFF0E2538), v.primary, 0.30f), onPrimaryContainer = lerp(p, Color.White, 0.72f),
            secondary = lerp(second, Color.White, 0.45f), onSecondary = ink,
            secondaryContainer = lerp(Color(0xFF0E2538), second, 0.26f), onSecondaryContainer = lerp(second, Color.White, 0.78f),
            tertiary = lerp(v.tertiary, Color.White, 0.3f),
            background = lerp(ink, v.primary, 0.06f * k),
            surface = lerp(Color(0xFF0D2233), v.primary, 0.08f * k),
            surfaceVariant = lerp(Color(0xFF16344A), v.primary, 0.10f * k),
            surfaceContainerLowest = lerp(ink, v.primary, 0.04f * k),
            surfaceContainerLow = lerp(Color(0xFF0A1B29), v.primary, 0.07f * k),
            surfaceContainer = lerp(Color(0xFF0D2233), v.primary, 0.08f * k),
            surfaceContainerHigh = lerp(Color(0xFF16344A), v.primary, 0.10f * k),
            surfaceContainerHighest = lerp(Color(0xFF1D4058), v.primary, 0.12f * k),
            outline = lerp(Color.White, v.primary, 0.5f).copy(alpha = 0.20f),
            outlineVariant = lerp(Color.White, v.primary, 0.5f).copy(alpha = 0.10f),
        )
    } else {
        // Cream under a blue or pink turns grey, so cool villages get a clean white beach.
        val cool = v.primary.blue > v.primary.red * 0.62f
        val blue = v.primary.blue > v.primary.red
        val paper = if (cool) Color.White else Color(0xFFFFF9EE)
        base.copy(
            primary = p, onPrimary = Color.White,
            primaryContainer = lerp(Color.White, v.primary, 0.24f), onPrimaryContainer = lerp(p, Color.Black, 0.45f),
            secondary = lerp(second, Color.Black, 0.25f), onSecondary = Color.White,
            secondaryContainer = lerp(Color.White, second, 0.16f), onSecondaryContainer = lerp(second, Color.Black, 0.55f),
            tertiary = v.tertiary,
            background = lerp(paper, v.primary, if (v.flagSymbol != null) 0.035f else if (blue) 0.10f else 0.05f),
            surface = lerp(Color.White, v.primary, 0.025f),
            surfaceVariant = lerp(paper, v.primary, 0.14f),
            surfaceContainerLowest = Color.White,
            surfaceContainerLow = lerp(Color.White, v.primary, 0.05f),
            surfaceContainer = lerp(Color.White, v.primary, 0.03f),
            surfaceContainerHigh = lerp(paper, v.primary, 0.13f),
            surfaceContainerHighest = lerp(paper, v.primary, 0.2f),
            outline = lerp(OceanNavy, v.primary, 0.5f).copy(alpha = 0.16f),
            outlineVariant = lerp(OceanNavy, v.primary, 0.5f).copy(alpha = 0.08f),
        )
    }
}
