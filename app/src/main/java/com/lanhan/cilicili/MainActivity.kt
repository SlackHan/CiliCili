package com.lanhan.cilicili

import android.graphics.Color as AndroidColor
import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.SystemBarStyle
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.runtime.SideEffect
import androidx.compose.runtime.getValue
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.lanhan.cilicili.domain.model.AppSettings
import com.lanhan.cilicili.domain.model.ThemeMode
import com.lanhan.cilicili.ui.navigation.CiliMainApp
import com.lanhan.cilicili.ui.theme.CiliTheme

class MainActivity : ComponentActivity() {
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        enableEdgeToEdge()
        val container = (application as CiliApplication).container

        setContent {
            val settings by container.settingsStore.settingsFlow
                .collectAsStateWithLifecycle(initialValue = AppSettings())

            val darkTheme = when (settings.themeMode) {
                ThemeMode.SYSTEM -> isSystemInDarkTheme()
                ThemeMode.LIGHT -> false
                ThemeMode.DARK -> true
            }

            SideEffect {
                val barStyle = if (darkTheme) {
                    SystemBarStyle.dark(AndroidColor.TRANSPARENT)
                } else {
                    SystemBarStyle.light(AndroidColor.TRANSPARENT, AndroidColor.TRANSPARENT)
                }
                enableEdgeToEdge(statusBarStyle = barStyle, navigationBarStyle = barStyle)
            }

            CiliTheme(
                themeMode = settings.themeMode,
                colorStyle = settings.colorStyle,
                seedColorArgb = settings.seedColorArgb,
                pureBlack = settings.pureBlack,
                liquidGlassMode = settings.liquidGlassMode,
                dynamicColor = settings.dynamicColor,
            ) {
                CiliMainApp(
                    container = container,
                    liquidGlassEnabled = settings.liquidGlass,
                )
            }
        }
    }
}
