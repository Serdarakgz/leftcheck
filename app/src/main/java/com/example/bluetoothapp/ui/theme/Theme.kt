package com.example.bluetoothapp.ui.theme

import android.app.Activity
import android.os.Build
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.darkColorScheme
import androidx.compose.material3.dynamicDarkColorScheme
import androidx.compose.material3.dynamicLightColorScheme
import androidx.compose.material3.lightColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.SideEffect
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalView
import androidx.core.view.WindowCompat

private val DarkComicColorScheme = darkColorScheme(
    primary = ComicGold,
    onPrimary = OnComicGold,
    primaryContainer = ComicGoldContainer,
    onPrimaryContainer = OnComicGoldContainer,
    secondary = ComicOrange,
    onSecondary = OnComicOrange,
    secondaryContainer = ComicOrangeContainer,
    onSecondaryContainer = OnComicOrangeContainer,
    tertiary = ComicEmerald,
    onTertiary = OnComicEmerald,
    tertiaryContainer = ComicEmeraldContainer,
    onTertiaryContainer = OnComicEmeraldContainer,
    background = ComicMidnightBackground,
    onBackground = ComicPaperWhite,
    surface = ComicPanelSurface,
    onSurface = ComicPaperWhite,
    surfaceVariant = ComicElevatedSlate,
    onSurfaceVariant = ComicSteelBlueGray,
    surfaceContainerLowest = ComicMidnightBackground,
    surfaceContainerLow = ComicPanelSurface,
    surfaceContainer = ComicPanelSurface,
    surfaceContainerHigh = ComicElevatedSlate,
    surfaceContainerHighest = ComicElevatedSlate,
    outline = ComicInkOutline,
    outlineVariant = ComicInnerBevel,
    error = ComicCrimson,
    onError = OnComicCrimson,
    errorContainer = ComicCrimsonContainer,
    onErrorContainer = OnComicCrimsonContainer,
)

private val LightComicColorScheme = lightColorScheme(
    primary = LightComicPrimary,
    onPrimary = Color.White,
    primaryContainer = Color(0xFFD6E4F7),
    onPrimaryContainer = Color(0xFF0C2342),
    secondary = ComicOrange,
    onSecondary = OnComicOrange,
    secondaryContainer = Color(0xFFFFEAB3),
    onSecondaryContainer = Color(0xFF2B1900),
    tertiary = Color(0xFF16794F),
    onTertiary = Color.White,
    tertiaryContainer = Color(0xFFD2F2E2),
    onTertiaryContainer = Color(0xFF062E1C),
    background = LightComicBackground,
    onBackground = LightComicOnSurface,
    surface = LightComicSurface,
    onSurface = LightComicOnSurface,
    surfaceVariant = LightComicSurfaceVariant,
    onSurfaceVariant = LightComicOnSurfaceVariant,
    outline = ComicInkOutline,
    outlineVariant = Color(0xFFBAC7D8),
    error = ComicCrimson,
    onError = Color.White,
    errorContainer = Color(0xFFFFE0E0),
    onErrorContainer = Color(0xFF4A0808),
)

@Composable
fun BluetoothAppTheme(
    darkTheme: Boolean = true,
    dynamicColor: Boolean = false,
    content: @Composable () -> Unit,
) {
    val colorScheme = when {
        dynamicColor && (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) -> {
            val context = LocalContext.current
            if (darkTheme) dynamicDarkColorScheme(context) else dynamicLightColorScheme(context)
        }
        darkTheme -> DarkComicColorScheme
        else -> LightComicColorScheme
    }

    val view = LocalView.current
    if (!view.isInEditMode) {
        SideEffect {
            val window = (view.context as? Activity)?.window ?: return@SideEffect
            val insetsController = WindowCompat.getInsetsController(window, view)
            insetsController.isAppearanceLightStatusBars = !darkTheme
            insetsController.isAppearanceLightNavigationBars = !darkTheme
        }
    }

    MaterialTheme(
        colorScheme = colorScheme,
        typography = Typography,
        content = content,
    )
}
