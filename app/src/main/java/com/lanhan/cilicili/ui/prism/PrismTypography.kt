package com.lanhan.cilicili.ui.prism

import androidx.compose.ui.text.PlatformTextStyle
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.LineHeightStyle
import androidx.compose.ui.unit.TextUnit
import androidx.compose.ui.unit.sp

/**
 * Apple HIG / iOS Dynamic Type inspired typography scale.
 * - Eliminates Android legacy font padding so CJK and Latin glyphs center optically inside
 *   pills, badges, segmented controls, and buttons.
 * - Tightens tracking progressively at display sizes and opens subtly at micro captions.
 * - Reserves tabular numerals (`tnum`) for metrics and monospace strictly for hashes/URLs/JSON.
 */
object PrismTypography {
    private val defaultLineHeightStyle = LineHeightStyle(
        alignment = LineHeightStyle.Alignment.Center,
        trim = LineHeightStyle.Trim.None,
    )
    private val defaultPlatformStyle = PlatformTextStyle(includeFontPadding = false)

    private fun typeStyle(
        fontSize: TextUnit,
        lineHeight: TextUnit,
        fontWeight: FontWeight,
        letterSpacing: TextUnit = 0.sp,
        fontFamily: FontFamily = FontFamily.Default,
        fontFeatureSettings: String? = null,
    ): TextStyle = TextStyle(
        fontSize = fontSize,
        lineHeight = lineHeight,
        fontWeight = fontWeight,
        letterSpacing = letterSpacing,
        fontFamily = fontFamily,
        fontFeatureSettings = fontFeatureSettings,
        platformStyle = defaultPlatformStyle,
        lineHeightStyle = defaultLineHeightStyle,
    )

    val displayHero = typeStyle(
        fontSize = 34.sp,
        lineHeight = 40.sp,
        fontWeight = FontWeight.Bold,
        letterSpacing = (-0.75).sp,
    )

    val largeTitle = typeStyle(
        fontSize = 28.sp,
        lineHeight = 34.sp,
        fontWeight = FontWeight.Bold,
        letterSpacing = (-0.55).sp,
    )

    val title1 = typeStyle(
        fontSize = 23.sp,
        lineHeight = 29.sp,
        fontWeight = FontWeight.Bold,
        letterSpacing = (-0.4).sp,
    )

    val title2 = typeStyle(
        fontSize = 19.sp,
        lineHeight = 25.sp,
        fontWeight = FontWeight.SemiBold,
        letterSpacing = (-0.25).sp,
    )

    val title3 = typeStyle(
        fontSize = 17.sp,
        lineHeight = 23.sp,
        fontWeight = FontWeight.SemiBold,
        letterSpacing = (-0.18).sp,
    )

    val headline = typeStyle(
        fontSize = 16.sp,
        lineHeight = 22.sp,
        fontWeight = FontWeight.SemiBold,
        letterSpacing = (-0.14).sp,
    )

    val body = typeStyle(
        fontSize = 15.sp,
        lineHeight = 21.sp,
        fontWeight = FontWeight.Normal,
        letterSpacing = (-0.08).sp,
    )

    val bodyMedium = typeStyle(
        fontSize = 15.sp,
        lineHeight = 21.sp,
        fontWeight = FontWeight.Medium,
        letterSpacing = (-0.08).sp,
    )

    val callout = typeStyle(
        fontSize = 14.sp,
        lineHeight = 20.sp,
        fontWeight = FontWeight.Normal,
        letterSpacing = (-0.05).sp,
    )

    val calloutMedium = typeStyle(
        fontSize = 14.sp,
        lineHeight = 20.sp,
        fontWeight = FontWeight.Medium,
        letterSpacing = (-0.06).sp,
    )

    val subheadline = typeStyle(
        fontSize = 13.sp,
        lineHeight = 18.sp,
        fontWeight = FontWeight.Normal,
        letterSpacing = 0.sp,
    )

    val subheadlineMedium = typeStyle(
        fontSize = 13.sp,
        lineHeight = 18.sp,
        fontWeight = FontWeight.Medium,
        letterSpacing = 0.sp,
    )

    val footnote = typeStyle(
        fontSize = 12.sp,
        lineHeight = 16.sp,
        fontWeight = FontWeight.Normal,
        letterSpacing = 0.05.sp,
    )

    val footnoteMedium = typeStyle(
        fontSize = 12.sp,
        lineHeight = 16.sp,
        fontWeight = FontWeight.Medium,
        letterSpacing = 0.06.sp,
    )

    val sectionHeader = typeStyle(
        fontSize = 12.5.sp,
        lineHeight = 16.sp,
        fontWeight = FontWeight.Medium,
        letterSpacing = 0.12.sp,
    )

    val caption1 = typeStyle(
        fontSize = 11.sp,
        lineHeight = 15.sp,
        fontWeight = FontWeight.Medium,
        letterSpacing = 0.12.sp,
    )

    val caption2 = typeStyle(
        fontSize = 10.5.sp,
        lineHeight = 14.sp,
        fontWeight = FontWeight.Medium,
        letterSpacing = 0.18.sp,
    )

    val microBadge = typeStyle(
        fontSize = 9.5.sp,
        lineHeight = 12.sp,
        fontWeight = FontWeight.SemiBold,
        letterSpacing = 0.35.sp,
    )

    val tabularHero = displayHero.copy(fontFeatureSettings = "tnum")
    val tabularLargeTitle = largeTitle.copy(fontFeatureSettings = "tnum")
    val tabularTitle = title1.copy(fontFeatureSettings = "tnum")
    val tabularSubheadline = subheadlineMedium.copy(fontFeatureSettings = "tnum")
    val tabularFootnote = footnote.copy(fontFeatureSettings = "tnum")
    val tabularCaption = caption1.copy(fontFeatureSettings = "tnum")

    val codeFootnote = typeStyle(
        fontSize = 12.sp,
        lineHeight = 17.sp,
        fontWeight = FontWeight.Normal,
        letterSpacing = 0.sp,
        fontFamily = FontFamily.Monospace,
    )
}
