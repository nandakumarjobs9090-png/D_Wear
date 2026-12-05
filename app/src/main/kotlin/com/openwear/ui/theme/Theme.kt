package com.openwear.ui.theme

import android.app.Activity
import android.os.Build
import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.darkColorScheme
import androidx.compose.material3.dynamicDarkColorScheme
import androidx.compose.material3.dynamicLightColorScheme
import androidx.compose.material3.lightColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.SideEffect
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.toArgb
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalView
import androidx.core.view.WindowCompat

private val LightColorScheme = lightColorScheme(
    primary = TealPrimary,
    onPrimary = White,
    primaryContainer = Teal90,
    onPrimaryContainer = Teal10,
    secondary = PurplePrimary,
    onSecondary = White,
    secondaryContainer = Purple80,
    onSecondaryContainer = Purple10,
    tertiary = CoralPrimary,
    onTertiary = White,
    tertiaryContainer = Coral80,
    onTertiaryContainer = Coral40,
    background = SurfaceLight,
    onBackground = Grey10,
    surface = SurfaceCard,
    onSurface = Grey10,
    surfaceVariant = Grey95,
    onSurfaceVariant = Grey40,
    outline = Grey80,
    error = CoralPrimary,
)

private val DarkColorScheme = darkColorScheme(
    primary = BrandBlue,
    onPrimary = White,
    primaryContainer = Teal30,
    onPrimaryContainer = Teal90,
    secondary = Purple80,
    onSecondary = Purple20,
    secondaryContainer = Purple40,
    onSecondaryContainer = Purple80,
    tertiary = CoralPrimary,
    onTertiary = White,
    tertiaryContainer = Coral40,
    onTertiaryContainer = Coral80,
    background = BackgroundDark,
    onBackground = White,
    surface = SurfaceCardDark,
    onSurface = White,
    surfaceVariant = Color(0xFF2C2C2E),
    onSurfaceVariant = Color(0xFF98989F),
    outline = Color(0xFF38383A),
    error = CoralPrimary,
)

@Composable
fun OpenWearTheme(
    darkTheme: Boolean = isSystemInDarkTheme(),
    dynamicColor: Boolean = false,
    content: @Composable () -> Unit
) {
    val colorScheme = when {
        dynamicColor && Build.VERSION.SDK_INT >= Build.VERSION_CODES.S -> {
            val context = LocalContext.current
            if (darkTheme) dynamicDarkColorScheme(context) else dynamicLightColorScheme(context)
        }
        darkTheme -> DarkColorScheme
        else -> LightColorScheme
    }

    val view = LocalView.current
    if (!view.isInEditMode) {
        SideEffect {
            val window = (view.context as Activity).window
            window.statusBarColor = colorScheme.background.toArgb()
            WindowCompat.getInsetsController(window, view).isAppearanceLightStatusBars = !darkTheme
        }
    }

    MaterialTheme(
        colorScheme = colorScheme,
        typography = Typography,
        content = content
    )
}
