package com.lanhan.cilicili.ui.prism

import androidx.compose.material3.ColorScheme
import androidx.compose.material3.darkColorScheme
import androidx.compose.material3.lightColorScheme
import androidx.compose.runtime.Immutable
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.toArgb
import com.lanhan.cilicili.domain.model.ColorStyle
import kotlin.math.PI
import kotlin.math.abs
import kotlin.math.atan2
import kotlin.math.cbrt
import kotlin.math.cos
import kotlin.math.max
import kotlin.math.min
import kotlin.math.pow
import kotlin.math.roundToInt
import kotlin.math.sin
import kotlin.math.sqrt

data class SeedColorPreset(
    val name: String,
    val argb: Long,
) {
    val color: Color get() = Color(argb)
}

/**
 * Curated accent seed colors: iOS/FlClash blue default + CiliCili signature vermilion orange.
 */
val PresetSeedColors: List<SeedColorPreset> = listOf(
    SeedColorPreset("蔚蓝", 0xFF007AFFL),
    SeedColorPreset("朱砂橙", 0xFFFF4F1FL),
    SeedColorPreset("靛紫", 0xFF5856D6L),
    SeedColorPreset("翠绿", 0xFF34C759L),
    SeedColorPreset("青碧", 0xFF00A3A3L),
    SeedColorPreset("玫红", 0xFFFF2D55L),
    SeedColorPreset("琥珀", 0xFFFF8D28L),
    SeedColorPreset("岩灰", 0xFF64748BL),
)

@Immutable
data class StatusFills(
    val success: Color,
    val onSuccess: Color,
    val warning: Color,
    val onWarning: Color,
    val error: Color,
    val onError: Color,
)

enum class GlyphTone {
    Connection,
    Data,
    Settings,
    System,
}

@Immutable
data class GlyphFills(
    val connection: Pair<Color, Color>,
    val data: Pair<Color, Color>,
    val settings: Pair<Color, Color>,
    val system: Pair<Color, Color>,
) {
    fun of(tone: GlyphTone): Pair<Color, Color> = when (tone) {
        GlyphTone.Connection -> connection
        GlyphTone.Data -> data
        GlyphTone.Settings -> settings
        GlyphTone.System -> system
    }
}

/**
 * FlClash / `prism_ui` inspired color scheme.
 * Draws structure with neutral lightness steps and reserves chroma for state and intent.
 */
@Immutable
data class PrismColorScheme(
    val isDark: Boolean,
    val style: ColorStyle,
    val primary: Color,
    val onPrimary: Color,
    val primaryContainer: Color,
    val onPrimaryContainer: Color,
    val surface: Color,
    val surfaceBright: Color,
    val surfaceContainerLow: Color,
    val surfaceContainer: Color,
    val surfaceContainerHigh: Color,
    val surfaceContainerHighest: Color,
    val onSurface: Color,
    val onSurfaceVariant: Color,
    val divider: Color,
    val outline: Color,
    val scrim: Color,
    val success: Color,
    val warning: Color,
    val error: Color,
    val destructive: Color,
    val successContainer: Color,
    val onSuccessContainer: Color,
    val warningContainer: Color,
    val onWarningContainer: Color,
    val errorContainer: Color,
    val onErrorContainer: Color,
    val statusFills: StatusFills,
    val glyphFills: GlyphFills,
    val stealthInk: Color,
    val stealthWash: Color,
    val stealthChipBg: Color,
) {
    val pageBackground: Color
        get() = SurfaceLevel.Page.colorOf(this)

    fun toPureBlack(enabled: Boolean): PrismColorScheme {
        if (!enabled || !isDark) return this
        val shift = toneOf(surface)
        return copy(
            surface = Color.Black,
            surfaceContainerLow = shiftTone(surfaceContainerLow, -shift),
            surfaceContainer = shiftTone(surfaceContainer, -shift).let {
                // Keep card clearly lifted above OLED true black.
                if (toneOf(it) < 10.0) withTone(it, 10.5) else it
            },
            surfaceContainerHigh = shiftTone(surfaceContainerHigh, -shift).let {
                if (toneOf(it) < 16.0) withTone(it, 16.5) else it
            },
            surfaceContainerHighest = shiftTone(surfaceContainerHighest, -shift).let {
                if (toneOf(it) < 22.0) withTone(it, 22.5) else it
            },
            surfaceBright = shiftTone(surfaceBright, -shift),
        )
    }

    /**
     * Lifts dark-mode surfaces by one depth tier so modal sheets visually float above the page,
     * mirroring iOS elevated sheet backgrounds. Light mode relies on the scrim and stays unchanged.
     */
    fun elevated(): PrismColorScheme {
        if (!isDark) return this
        val lift = (toneOf(surfaceContainer) - toneOf(surface)).coerceAtLeast(6.0)
        val topStep = (toneOf(surfaceContainerHighest) - toneOf(surfaceContainerHigh)).coerceAtLeast(6.0)
        return copy(
            surface = surfaceContainer,
            surfaceBright = shiftTone(surfaceBright, lift),
            surfaceContainerLow = shiftTone(surfaceContainerLow, lift),
            surfaceContainer = surfaceContainerHigh,
            surfaceContainerHigh = surfaceContainerHighest,
            surfaceContainerHighest = shiftTone(surfaceContainerHighest, topStep),
        )
    }

    fun delayColor(latencyMs: Long?): Color = when {
        latencyMs == null || latencyMs < 0L -> error
        latencyMs < 600L -> success
        else -> warning
    }

    fun toMaterial3ColorScheme(): ColorScheme = if (isDark) {
        darkColorScheme(
            primary = primary,
            onPrimary = onPrimary,
            primaryContainer = primaryContainer,
            onPrimaryContainer = onPrimaryContainer,
            secondary = primary,
            onSecondary = onPrimary,
            secondaryContainer = surfaceContainerHigh,
            onSecondaryContainer = onSurface,
            background = pageBackground,
            onBackground = onSurface,
            surface = SurfaceLevel.Card.colorOf(this),
            onSurface = onSurface,
            surfaceVariant = surfaceContainerHigh,
            onSurfaceVariant = onSurfaceVariant,
            surfaceContainerLowest = surface,
            surfaceContainerLow = surfaceContainerLow,
            surfaceContainer = surfaceContainer,
            surfaceContainerHigh = surfaceContainerHigh,
            surfaceContainerHighest = surfaceContainerHighest,
            outline = outline,
            outlineVariant = divider,
            error = error,
            onError = Color.White,
            errorContainer = errorContainer,
            onErrorContainer = onErrorContainer,
            scrim = scrim,
        )
    } else {
        lightColorScheme(
            primary = primary,
            onPrimary = onPrimary,
            primaryContainer = primaryContainer,
            onPrimaryContainer = onPrimaryContainer,
            secondary = primary,
            onSecondary = onPrimary,
            secondaryContainer = surfaceContainerHigh,
            onSecondaryContainer = onSurface,
            background = pageBackground,
            onBackground = onSurface,
            surface = SurfaceLevel.Card.colorOf(this),
            onSurface = onSurface,
            surfaceVariant = surfaceContainerHigh,
            onSurfaceVariant = onSurfaceVariant,
            surfaceContainerLowest = surfaceBright,
            surfaceContainerLow = surfaceContainerLow,
            surfaceContainer = surfaceContainer,
            surfaceContainerHigh = surfaceContainerHigh,
            surfaceContainerHighest = surfaceContainerHighest,
            outline = outline,
            outlineVariant = divider,
            error = error,
            onError = Color.White,
            errorContainer = errorContainer,
            onErrorContainer = onErrorContainer,
            scrim = scrim,
        )
    }
}

private data class OkLab(val l: Double, val a: Double, val b: Double)
private data class OkLch(val l: Double, val c: Double, val hDeg: Double)

private fun srgbToLinear(c: Double): Double =
    if (c <= 0.04045) c / 12.92 else ((c + 0.055) / 1.055).pow(2.4)

private fun linearToSrgb(c: Double): Double {
    val clamped = c.coerceIn(0.0, 1.0)
    return if (clamped <= 0.0031308) {
        clamped * 12.92
    } else {
        1.055 * clamped.pow(1.0 / 2.4) - 0.055
    }
}

private fun colorToOkLab(color: Color): OkLab {
    val r = srgbToLinear(color.red.toDouble())
    val g = srgbToLinear(color.green.toDouble())
    val b = srgbToLinear(color.blue.toDouble())

    val l = 0.4122214708 * r + 0.5363325363 * g + 0.0514459929 * b
    val m = 0.2119034982 * r + 0.6806995451 * g + 0.1073969566 * b
    val s = 0.0883024619 * r + 0.2817188376 * g + 0.6299787005 * b

    val l_ = cbrt(l)
    val m_ = cbrt(m)
    val s_ = cbrt(s)

    return OkLab(
        l = 0.2104542553 * l_ + 0.7936177850 * m_ - 0.0040720468 * s_,
        a = 1.9779984951 * l_ - 2.4285922050 * m_ + 0.4505937099 * s_,
        b = 0.0259040371 * l_ + 0.7827717662 * m_ - 0.8086757660 * s_,
    )
}

private fun colorToOkLch(color: Color): OkLch {
    val lab = colorToOkLab(color)
    val c = sqrt(lab.a * lab.a + lab.b * lab.b)
    var h = atan2(lab.b, lab.a) * (180.0 / PI)
    if (h < 0.0) h += 360.0
    return OkLch(lab.l, c, h)
}

private fun oklchToLinearRgb(l: Double, c: Double, hDeg: Double): Triple<Double, Double, Double> {
    val rad = hDeg * (PI / 180.0)
    val a = c * cos(rad)
    val b = c * sin(rad)

    val l_ = l + 0.3963377774 * a + 0.2158037573 * b
    val m_ = l - 0.1055613458 * a - 0.0638541728 * b
    val s_ = l - 0.0894841775 * a - 1.2914855480 * b

    val l3 = l_ * l_ * l_
    val m3 = m_ * m_ * m_
    val s3 = s_ * s_ * s_

    val r = +4.0767416621 * l3 - 3.3077115913 * m3 + 0.2309699292 * s3
    val g = -1.2684380046 * l3 + 2.6097574011 * m3 - 0.3413193965 * s3
    val bl = -0.0041960863 * l3 - 0.7034186147 * m3 + 1.7076147010 * s3
    return Triple(r, g, bl)
}

private fun isInSrgbGamut(rgb: Triple<Double, Double, Double>): Boolean =
    rgb.first in 0.0..1.0 && rgb.second in 0.0..1.0 && rgb.third in 0.0..1.0

/**
 * Converts perceptual OKLCH coordinates into an sRGB [Color], binary-searching chroma
 * into the sRGB gamut when needed to preserve hue and lightness cleanly.
 */
fun oklchToColor(l: Double, c: Double, hDeg: Double): Color {
    val ll = l.coerceIn(0.0, 1.0)
    val hh = ((hDeg % 360.0) + 360.0) % 360.0
    var cc = max(0.0, c)

    var rgb = oklchToLinearRgb(ll, cc, hh)
    if (!isInSrgbGamut(rgb)) {
        var lo = 0.0
        var hi = cc
        repeat(16) {
            val mid = (lo + hi) * 0.5
            val test = oklchToLinearRgb(ll, mid, hh)
            if (isInSrgbGamut(test)) {
                lo = mid
            } else {
                hi = mid
            }
        }
        cc = lo
        rgb = oklchToLinearRgb(ll, cc, hh)
    }

    val ri = (linearToSrgb(rgb.first) * 255.0).roundToInt().coerceIn(0, 255)
    val gi = (linearToSrgb(rgb.second) * 255.0).roundToInt().coerceIn(0, 255)
    val bi = (linearToSrgb(rgb.third) * 255.0).roundToInt().coerceIn(0, 255)
    return Color(red = ri, green = gi, blue = bi)
}

/**
 * Maps a Material/HCT-style tone (0..100) smoothly to OKLab L (0..1).
 * Using CIE L* -> Y -> OKLab L keeps dark tones 6/15/21/27 and light tones 94/98 visually accurate.
 */
private fun toneToOkL(tone: Double): Double {
    val t = tone.coerceIn(0.0, 100.0)
    val y = if (t <= 8.0) {
        t / 903.3
    } else {
        ((t + 16.0) / 116.0).pow(3.0)
    }
    return cbrt(y).coerceIn(0.0, 1.0)
}

private fun okLToTone(l: Double): Double {
    val y = l.coerceIn(0.0, 1.0).pow(3.0)
    return if (y <= 0.008856) {
        y * 903.3
    } else {
        116.0 * cbrt(y) - 16.0
    }.coerceIn(0.0, 100.0)
}

internal fun toneOf(color: Color): Double = okLToTone(colorToOkLab(color).l)

private fun withTone(color: Color, targetTone: Double): Color {
    val lch = colorToOkLch(color)
    return oklchToColor(toneToOkL(targetTone), lch.c, lch.hDeg)
}

private fun shiftTone(color: Color, deltaTone: Double): Color {
    val lch = colorToOkLch(color)
    val nextTone = (okLToTone(lch.l) + deltaTone).coerceIn(0.0, 100.0)
    return oklchToColor(toneToOkL(nextTone), lch.c, lch.hDeg)
}

private fun buildVividAccent(seedColor: Color, seedLch: OkLch, isDark: Boolean): Pair<Color, Color> {
    val seedTone = okLToTone(seedLch.l)
    val targetTone = if (isDark) {
        (seedTone + 3.0).coerceIn(50.0, 75.0)
    } else {
        seedTone.coerceIn(35.0, 60.0)
    }
    val primary = if (abs(targetTone - seedTone) < 0.5) {
        seedColor
    } else {
        oklchToColor(toneToOkL(targetTone), seedLch.c, seedLch.hDeg)
    }
    val onPrimary = if (targetTone <= 60.0) {
        Color.White
    } else {
        oklchToColor(toneToOkL(10.0), min(seedLch.c, 0.14), seedLch.hDeg)
    }
    return primary to onPrimary
}

private fun buildGlyphFills(
    seedLch: OkLch,
    style: ColorStyle,
    isDark: Boolean,
    primary: Color,
    onPrimary: Color,
): GlyphFills {
    if (style == ColorStyle.MONOCHROME) {
        val shift = ((okLToTone(seedLch.l) - 50.0) / 10.0).coerceIn(-2.0, 2.0)
        fun shade(lightTone: Double, darkTone: Double): Pair<Color, Color> {
            val plate = oklchToColor(
                l = toneToOkL((if (isDark) darkTone else lightTone) + shift),
                c = 0.008,
                hDeg = seedLch.hDeg,
            )
            return plate to (if (isDark) Color.Black else Color.White)
        }
        return GlyphFills(
            connection = shade(12.0, 95.0),
            data = shade(29.0, 82.0),
            settings = shade(45.0, 69.0),
            system = shade(58.0, 56.0),
        )
    }

    val primaryLch = colorToOkLch(primary)
    val chroma = if (style == ColorStyle.SOFT) {
        primaryLch.c.coerceIn(0.08, 0.15)
    } else {
        primaryLch.c.coerceIn(0.11, 0.22)
    }
    val inkTone = if (style == ColorStyle.SOFT) 20.0 else 10.0
    val errorHue = 28.0 // OKLCH hue near systemRed

    fun fill(hue: Double, c: Double, l: Double): Pair<Color, Color> {
        val plate = oklchToColor(l, c, hue)
        val ink = if (onPrimary == Color.White) Color.White else oklchToColor(toneToOkL(inkTone), c * 0.6, hue)
        return plate to ink
    }

    fun rotated(offsetDeg: Double): Pair<Color, Color> {
        val hue = (seedLch.hDeg + offsetDeg + 360.0) % 360.0
        val distance = ((hue - errorHue + 180.0) % 360.0 + 360.0) % 360.0 - 180.0
        val safeHue = if (abs(distance) < 35.0) {
            (errorHue + (if (offsetDeg >= 0) 45.0 else -45.0) + 360.0) % 360.0
        } else {
            hue
        }
        return fill(safeHue, chroma, primaryLch.l)
    }

    val neutralL = if (primaryLch.c < 0.05) {
        toneToOkL(okLToTone(primaryLch.l) + if (onPrimary == Color.White) -14.0 else 14.0)
    } else {
        primaryLch.l
    }

    return GlyphFills(
        connection = primary to onPrimary,
        data = rotated(108.0),
        settings = rotated(-60.0),
        system = fill(seedLch.hDeg, min(chroma * 0.25, 0.028), neutralL),
    )
}

/**
 * Generates a complete [PrismColorScheme] matching FlClash `.agents/surfaces.md`:
 * - Light mode alternates gray/paper: Page (94) -> Card (98) -> Block (94) -> Inset (90).
 * - Dark mode only lightens with larger steps: Page (6) -> Card (15) -> Block (21) -> Inset (27).
 * - Dark `onSurface` is lifted to tone 97 for crisp APCA legibility.
 * - Status colors stay independent of the seed hue so warnings never drift into error red.
 */
fun seededPrismColorScheme(
    seedColor: Color,
    isDark: Boolean,
    style: ColorStyle = ColorStyle.VIVID,
    pureBlack: Boolean = false,
): PrismColorScheme {
    val seedLch = colorToOkLch(seedColor)

    val neutralChroma = when (style) {
        ColorStyle.VIVID, ColorStyle.SOFT -> min(seedLch.c * 0.06, 0.008)
        ColorStyle.TINTED -> min(seedLch.c / 6.0, 0.026)
        ColorStyle.MONOCHROME -> 0.0
    }
    val paperChroma = when (style) {
        ColorStyle.TINTED -> min(neutralChroma, 0.016)
        ColorStyle.MONOCHROME -> 0.0
        ColorStyle.VIVID, ColorStyle.SOFT -> min(neutralChroma, 0.004)
    }

    fun neutral(tone: Double, maxC: Double = neutralChroma): Color =
        oklchToColor(toneToOkL(tone), min(neutralChroma, maxC), seedLch.hDeg)

    val (primary, onPrimary) = when (style) {
        ColorStyle.VIVID, ColorStyle.TINTED -> buildVividAccent(seedColor, seedLch, isDark)
        ColorStyle.SOFT -> {
            val softTone = if (isDark) 76.0 else 44.0
            val softC = min(seedLch.c * 0.62, 0.14)
            val p = oklchToColor(toneToOkL(softTone), softC, seedLch.hDeg)
            val onP = if (isDark) oklchToColor(toneToOkL(16.0), softC * 0.5, seedLch.hDeg) else Color.White
            p to onP
        }
        ColorStyle.MONOCHROME -> {
            if (isDark) Color(0xFFF5F5F7) to Color(0xFF101012)
            else Color(0xFF141416) to Color.White
        }
    }

    val containerChroma = if (style == ColorStyle.MONOCHROME) 0.0 else min(seedLch.c, 0.11)
    val primaryContainer = oklchToColor(toneToOkL(if (isDark) 30.0 else 90.0), containerChroma, seedLch.hDeg)
    val onPrimaryContainer = oklchToColor(toneToOkL(if (isDark) 90.0 else 30.0), containerChroma, seedLch.hDeg)

    val onSurface = if (isDark) neutral(97.0, 0.006) else neutral(12.0, 0.008)
    val onSurfaceVariant = if (isDark) neutral(72.0, 0.010) else neutral(42.0, 0.010)
    val outline = if (isDark) neutral(48.0, 0.010) else neutral(56.0, 0.010)

    // Fixed independent status hues (green / orange / red) — never harmonized with seed.
    val successHue = 148.0
    val warningHue = 58.0
    val errorHue = 27.0

    val successText = oklchToColor(toneToOkL(if (isDark) 78.0 else 42.0), 0.15, successHue)
    val warningText = oklchToColor(toneToOkL(if (isDark) 78.0 else 48.0), 0.15, warningHue)
    val errorText = oklchToColor(toneToOkL(if (isDark) 76.0 else 45.0), 0.19, errorHue)

    val successContainer = oklchToColor(toneToOkL(if (isDark) 26.0 else 92.0), 0.045, successHue)
    val onSuccessContainer = oklchToColor(toneToOkL(if (isDark) 90.0 else 28.0), 0.09, successHue)
    val warningContainer = oklchToColor(toneToOkL(if (isDark) 27.0 else 92.0), 0.055, warningHue)
    val onWarningContainer = oklchToColor(toneToOkL(if (isDark) 90.0 else 30.0), 0.10, warningHue)
    val errorContainer = oklchToColor(toneToOkL(if (isDark) 26.0 else 92.0), 0.055, errorHue)
    val onErrorContainer = oklchToColor(toneToOkL(if (isDark) 90.0 else 28.0), 0.12, errorHue)

    val vividStatus = style == ColorStyle.VIVID || style == ColorStyle.TINTED
    val statusFills = if (vividStatus) {
        val s = buildVividAccent(Color(0xFF34C759), colorToOkLch(Color(0xFF34C759)), isDark)
        val w = buildVividAccent(Color(0xFFFF8D28), colorToOkLch(Color(0xFFFF8D28)), isDark)
        val e = buildVividAccent(Color(0xFFFF383C), colorToOkLch(Color(0xFFFF383C)), isDark)
        StatusFills(s.first, s.second, w.first, w.second, e.first, e.second)
    } else {
        val onTone = if (isDark) Color(0xFF101012) else Color.White
        StatusFills(
            success = successText,
            onSuccess = onTone,
            warning = warningText,
            onWarning = onTone,
            error = errorText,
            onError = onTone,
        )
    }

    val destructive = Color(if (isDark) 0xFFFF4245 else 0xFFFF383C)

    // Stealth indigo tokens harmonized softly with the four-level surface ladder.
    val stealthInk = if (isDark) Color(0xFFA5B4FC) else Color(0xFF3D4B7A)
    val stealthWash = if (isDark) Color(0xFF171D30) else Color(0xFFE7ECF6)
    val stealthChipBg = stealthInk.copy(alpha = if (isDark) 0.18f else 0.13f)

    val base = PrismColorScheme(
        isDark = isDark,
        style = style,
        primary = primary,
        onPrimary = onPrimary,
        primaryContainer = primaryContainer,
        onPrimaryContainer = onPrimaryContainer,
        surface = if (isDark) neutral(6.0, paperChroma) else neutral(96.0, paperChroma),
        surfaceBright = neutral(98.5, paperChroma),
        surfaceContainerLow = if (isDark) neutral(11.0) else neutral(96.0),
        surfaceContainer = if (isDark) neutral(15.0) else neutral(94.0),
        surfaceContainerHigh = if (isDark) neutral(21.0) else neutral(92.0),
        surfaceContainerHighest = if (isDark) neutral(27.0) else neutral(89.5),
        onSurface = onSurface,
        onSurfaceVariant = onSurfaceVariant,
        divider = onSurface.copy(alpha = 0.14f),
        outline = outline,
        scrim = Color.Black.copy(alpha = if (isDark) 0.48f else 0.20f),
        success = successText,
        warning = warningText,
        error = errorText,
        destructive = destructive,
        successContainer = successContainer,
        onSuccessContainer = onSuccessContainer,
        warningContainer = warningContainer,
        onWarningContainer = onWarningContainer,
        errorContainer = errorContainer,
        onErrorContainer = onErrorContainer,
        statusFills = statusFills,
        glyphFills = buildGlyphFills(seedLch, style, isDark, primary, onPrimary),
        stealthInk = stealthInk,
        stealthWash = stealthWash,
        stealthChipBg = stealthChipBg,
    )

    return base.toPureBlack(pureBlack)
}

fun parseHexColor(input: String): Long? {
    val cleaned = input.trim().removePrefix("#").removePrefix("0x").removePrefix("0X")
    if (cleaned.length != 6 && cleaned.length != 8) return null
    val parsed = cleaned.toLongOrNull(16) ?: return null
    return if (cleaned.length == 6) {
        parsed or 0xFF000000L
    } else {
        parsed or 0xFF000000L
    }
}

fun Long.toHexRgbString(): String {
    val rgb = this and 0xFFFFFFL
    return "#${rgb.toString(16).padStart(6, '0').uppercase()}"
}

fun Color.toHexRgbString(): String = (this.toArgb().toLong() and 0xFFFFFFFFL).toHexRgbString()
