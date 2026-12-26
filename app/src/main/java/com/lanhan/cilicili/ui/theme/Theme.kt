package com.lanhan.cilicili.ui.theme

import android.os.Build
import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.material3.MaterialTheme
import androidx.core.content.ContextCompat
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.remember
import androidx.compose.runtime.staticCompositionLocalOf
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import com.lanhan.cilicili.domain.model.ColorStyle
import com.lanhan.cilicili.domain.model.LiquidGlassMode
import com.lanhan.cilicili.domain.model.ThemeMode
import com.lanhan.cilicili.ui.prism.LocalLiquidGlassEnabled
import com.lanhan.cilicili.ui.prism.LocalLiquidGlassMode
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
    liquidGlassMode: LiquidGlassMode = LiquidGlassMode.ULTRA,
    dynamicColor: Boolean = false,
    content: @Composable () -> Unit,
) {
    val context = LocalContext.current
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

    CompositionLocalProvider(
        LocalPrismColors provides prismColors,
        LocalSurfaceLevel provides SurfaceLevel.Page,
        LocalLiquidGlassMode provides liquidGlassMode,
        LocalLiquidGlassEnabled provides (liquidGlassMode != LiquidGlassMode.NONE),
    ) {
        MaterialTheme(
            colorScheme = materialScheme,
            content = content,
        )
    }
}
