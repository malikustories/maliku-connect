package com.minicoy.connect.ui.theme

import androidx.compose.material3.Typography
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.Font
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontVariation
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.em
import androidx.compose.ui.unit.sp
import com.minicoy.connect.R

@OptIn(androidx.compose.ui.text.ExperimentalTextApi::class)
private fun jakarta(weight: FontWeight) =
    Font(R.font.plus_jakarta_sans, weight, variationSettings = FontVariation.Settings(FontVariation.weight(weight.weight)))

/** Body, buttons and labels: clear at small sizes. */
val PlusJakarta = FontFamily(
    jakarta(FontWeight.ExtraLight), jakarta(FontWeight.Normal), jakarta(FontWeight.Medium),
    jakarta(FontWeight.SemiBold), jakarta(FontWeight.Bold), jakarta(FontWeight.ExtraBold),
)

/** Titles: a warm, slightly hand-cut display face (Bricolage Grotesque, SIL Open Font License). */
val Bricolage = FontFamily(Font(R.font.bricolage_grotesque_bold, FontWeight.Bold))

// Text direction follows the words themselves: Thaana (Mahal) lines run right-to-left and align
// right, English and Malayalam left-to-right, even inside the same list or chat. Malayalam and
// Thaana letters come from the phone's own Noto fonts (built into Android 8+), since both of the
// app's fonts have only Latin letters.
private fun style(size: Float, weight: FontWeight, line: Float, tracking: Float = 0f, family: FontFamily = PlusJakarta) = TextStyle(
    fontFamily = family, fontWeight = weight, fontSize = size.sp, lineHeight = line.sp, letterSpacing = tracking.em,
    textDirection = androidx.compose.ui.text.style.TextDirection.Content,
    // Tall Malayalam letters (stacked conjuncts) get room above and below instead of being trimmed.
    lineHeightStyle = androidx.compose.ui.text.style.LineHeightStyle(
        alignment = androidx.compose.ui.text.style.LineHeightStyle.Alignment.Center,
        trim = androidx.compose.ui.text.style.LineHeightStyle.Trim.None,
    ),
)

private fun title(size: Float, line: Float, tracking: Float) = style(size, FontWeight.Bold, line, tracking, Bricolage)

val MinicoyTypography = Typography(
    displayLarge = title(48f, 52f, -0.03f), displayMedium = title(42f, 46f, -0.03f), displaySmall = title(38f, 42f, -0.025f),
    headlineLarge = title(34f, 40f, -0.025f), headlineMedium = title(28f, 34f, -0.02f), headlineSmall = title(24f, 30f, -0.015f),
    titleLarge = title(21f, 28f, -0.01f),
    titleMedium = style(16f, FontWeight.Bold, 23f, -0.008f), titleSmall = style(14f, FontWeight.Bold, 20f),
    bodyLarge = style(16f, FontWeight.Normal, 25f), bodyMedium = style(15f, FontWeight.Normal, 23f), bodySmall = style(13f, FontWeight.Medium, 18f),
    labelLarge = style(15f, FontWeight.Bold, 22f), labelMedium = style(13f, FontWeight.SemiBold, 18f), labelSmall = style(12f, FontWeight.SemiBold, 16f, 0.01f),
)
