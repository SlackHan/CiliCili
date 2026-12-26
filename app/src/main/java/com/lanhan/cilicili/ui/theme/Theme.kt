package com.lanhan.cilicili.ui.theme

import android.os.Build
import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.material3.MaterialTheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.remember
import androidx.compose.runtime.staticCompositionLocalOf
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.hapticfeedback.HapticFeedback
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.unit.Density
import androidx.core.content.ContextCompat
import com.lanhan.cilicili.domain.model.AppSettings
import com.lanhan.cilicili.domain.model.ColorStyle
import com.lanhan.cilicili.domain.model.ThemeMode
import com.lanhan.cilicili.ui.prism.LocalLiquidGlassEnabled
import com.lanhan.cilicili.ui.prism.LocalSurfaceLevel
import com.lanhan.cilicili.ui.prism.PrismColorScheme
import com.lanhan.cilicili.ui.prism.PrismShape
import com.lanhan.cilicili.ui.prism.PrismTypography
import com.lanhan.cilicili.ui.prism.SurfaceLevel
import com.lanhan.cilicili.ui.prism.seededPrismColorScheme

val LocalPrismColors = staticCompositionLocalOf {
    seededPrismColorScheme(
        seedColor = Color(0xFF007AFF),
        isDark = false,
        style = ColorStyle.VIVID,
    )
}

private object NoOpHapticFeedback : HapticFeedback {
    override fun performHapticFeedback(hapticFeedbackType: HapticFeedbackType) = Unit
}

object PrismTheme {
    val colors: PrismColorScheme
        @Composable get() = LocalPrismColors.current

    val typography: PrismTypography
        get() = PrismTypography

    val shapes: PrismShape
        get() = PrismShape
}

@Composable
fun CiliTheme(
    themeMode: ThemeMode = ThemeMode.SYSTEM,
    colorStyle: ColorStyle = ColorStyle.VIVID,
    seedColorArgb: Long = 0xFF007AFFL,
    pureBlack: Boolean = false,
    liquidGlass: Boolean = true,
    dynamicColor: Boolean = false,
    fontScalePercent: Int = AppSettings.DEFAULT_FONT_SCALE_PERCENT,
    hapticFeedback: Boolean = true,
    content: @Composable () -> Unit,
) {
    val context = LocalContext.current
    val baseDensity = LocalDensity.current
    val baseHaptic = LocalHapticFeedback.current

    val darkTheme = when (themeMode) {
        ThemeMode.SYSTEM -> isSystemInDarkTheme()
        ThemeMode.LIGHT -> false
        ThemeMode.DARK -> true
    }

    val effectiveSeed = if (dynamicColor && Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) {
        remember(context) {
            runCatching {
                Color(ContextCompat.getColor(context, android.R.color.system_accent1_500))
            }.getOrDefault(Color(seedColorArgb))
        }
    } else {
        Color(seedColorArgb)
    }

    val prismColors = remember(effectiveSeed, darkTheme, colorStyle, pureBlack) {
        seededPrismColorScheme(
            seedColor = effectiveSeed,
            isDark = darkTheme,
            style = colorStyle,
            pureBlack = pureBlack,
        )
    }
    val materialScheme = remember(prismColors) {
        prismColors.toMaterial3ColorScheme()
    }
    val scaledFactor = (fontScalePercent.coerceIn(
        AppSettings.MIN_FONT_SCALE_PERCENT,
        AppSettings.MAX_FONT_SCALE_PERCENT,
    )) / 100f
    val effectiveDensity = remember(baseDensity, scaledFactor) {
        if (scaledFactor == 1f) baseDensity
        else Density(baseDensity.density, baseDensity.fontScale * scaledFactor)
    }
    val effectiveHaptic = if (hapticFeedback) baseHaptic else NoOpHapticFeedback

    CompositionLocalProvider(
        LocalPrismColors provides prismColors,
        LocalSurfaceLevel provides SurfaceLevel.Page,
        LocalLiquidGlassEnabled provides liquidGlass,
        LocalDensity provides effectiveDensity,
        LocalHapticFeedback provides effectiveHaptic,
    ) {
        MaterialTheme(
            colorScheme = materialScheme,
            content = content,
        )
    }
}
