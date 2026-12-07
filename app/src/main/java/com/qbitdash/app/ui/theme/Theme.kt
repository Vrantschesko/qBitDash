package com.qbitdash.app.ui.theme

import android.os.Build
import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.material3.ColorScheme
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.darkColorScheme
import androidx.compose.material3.dynamicDarkColorScheme
import androidx.compose.material3.dynamicLightColorScheme
import androidx.compose.material3.lightColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import com.qbitdash.app.data.ThemeMode

private val FallbackDarkColors = darkColorScheme(
    primary = Color(0xFF64D2FF),
    onPrimary = Color(0xFF003549),
    primaryContainer = Color(0xFF004C68),
    onPrimaryContainer = Color(0xFFC0E8FF),
    secondary = Color(0xFF69F0AE),
    onSecondary = Color(0xFF00391D),
    secondaryContainer = Color(0xFF00522C),
    onSecondaryContainer = Color(0xFF86F8C5),
    tertiary = Color(0xFFB39DDB),
    background = Color(0xFF0E141B),
    surface = Color(0xFF131B24),
    surfaceContainer = Color(0xFF1A2430)
)

private val FallbackLightColors = lightColorScheme(
    primary = Color(0xFF00668A),
    onPrimary = Color.White,
    primaryContainer = Color(0xFFC3E8FF),
    onPrimaryContainer = Color(0xFF001E2C),
    secondary = Color(0xFF006D3D),
    onSecondary = Color.White,
    secondaryContainer = Color(0xFF96F7B9),
    onSecondaryContainer = Color(0xFF00210E)
)

private fun ColorScheme.toAmoledBlack(): ColorScheme = copy(
    background = Color.Black,
    surface = Color.Black,
    surfaceDim = Color(0xFF080A0D),
    surfaceContainerLowest = Color.Black,
    surfaceContainerLow = Color(0xFF0B0E12),
    surfaceContainer = Color(0xFF10151B),
    surfaceContainerHigh = Color(0xFF171E26),
    surfaceContainerHighest = Color(0xFF1F2833)
)

@Composable
fun QbitDashTheme(
    themeMode: ThemeMode = ThemeMode.SYSTEM,
    useDynamicColors: Boolean = true,
    amoledPureBlack: Boolean = false,
    content: @Composable () -> Unit
) {
    val systemDark = isSystemInDarkTheme()
    val darkTheme = when (themeMode) {
        ThemeMode.SYSTEM -> systemDark
        ThemeMode.DARK -> true
        ThemeMode.LIGHT -> false
    }

    val context = LocalContext.current
    val baseScheme = when {
        useDynamicColors && Build.VERSION.SDK_INT >= Build.VERSION_CODES.S -> {
            if (darkTheme) dynamicDarkColorScheme(context) else dynamicLightColorScheme(context)
        }
        darkTheme -> FallbackDarkColors
        else -> FallbackLightColors
    }

    val finalScheme = if (darkTheme && amoledPureBlack) {
        baseScheme.toAmoledBlack()
    } else {
        baseScheme
    }

    MaterialTheme(
        colorScheme = finalScheme,
        content = content
    )
}
