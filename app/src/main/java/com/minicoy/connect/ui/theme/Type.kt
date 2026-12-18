package com.minicoy.connect.ui.theme

import androidx.compose.material3.Typography
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.Font
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontVariation
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.sp
import com.minicoy.connect.R

// One family, two weights, four sizes (28 / 20 / 16 / 13).
@OptIn(androidx.compose.ui.text.ExperimentalTextApi::class)
val PlusJakarta = FontFamily(
    // ExtraLight and Medium are only for the weather card's big temperature and stat values.
    Font(R.font.plus_jakarta_sans, FontWeight.ExtraLight,
        variationSettings = FontVariation.Settings(FontVariation.weight(200))),
    Font(R.font.plus_jakarta_sans, FontWeight.Medium,
        variationSettings = FontVariation.Settings(FontVariation.weight(500))),
    Font(R.font.plus_jakarta_sans, FontWeight.Normal,
        variationSettings = FontVariation.Settings(FontVariation.weight(400))),
    Font(R.font.plus_jakarta_sans, FontWeight.SemiBold,
        variationSettings = FontVariation.Settings(FontVariation.weight(600))),
)

// Text direction follows the words themselves: Thaana (Mahl) lines run right-to-left and align
// right, English and Malayalam left-to-right, even inside the same list or chat. Malayalam and
// Thaana letters come from the phone's own Noto fonts (built into Android 8+), since Plus Jakarta
// has only Latin letters.
private fun style(size: Int, weight: FontWeight, line: Int) = TextStyle(
    fontFamily = PlusJakarta, fontWeight = weight, fontSize = size.sp, lineHeight = line.sp,
    textDirection = androidx.compose.ui.text.style.TextDirection.Content,
    // Tall Malayalam letters (stacked conjuncts) get room above and below instead of being trimmed.
    lineHeightStyle = androidx.compose.ui.text.style.LineHeightStyle(
        alignment = androidx.compose.ui.text.style.LineHeightStyle.Alignment.Center,
        trim = androidx.compose.ui.text.style.LineHeightStyle.Trim.None,
    ),
)

private val Display = style(28, FontWeight.SemiBold, 36)
private val Title = style(20, FontWeight.SemiBold, 28)
private val Body = style(16, FontWeight.Normal, 24)
private val BodyStrong = style(16, FontWeight.SemiBold, 24)
private val Caption = style(13, FontWeight.Normal, 18)
private val CaptionStrong = style(13, FontWeight.SemiBold, 18)

val MinicoyTypography = Typography(
    displayLarge = Display, displayMedium = Display, displaySmall = Display,
    headlineLarge = Display, headlineMedium = Display, headlineSmall = Title,
    titleLarge = Title, titleMedium = BodyStrong, titleSmall = CaptionStrong,
    bodyLarge = Body, bodyMedium = Body, bodySmall = Caption,
    labelLarge = BodyStrong, labelMedium = CaptionStrong, labelSmall = Caption,
)
