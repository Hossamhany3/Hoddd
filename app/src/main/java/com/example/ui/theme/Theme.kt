package com.example.ui.theme

import android.os.Build
import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.darkColorScheme
import androidx.compose.material3.dynamicDarkColorScheme
import androidx.compose.material3.dynamicLightColorScheme
import androidx.compose.material3.lightColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.ui.platform.LocalContext

private val DarkColorScheme = darkColorScheme(
    primary = GeoBluePrimary,
    secondary = GeoBlueLightBg,
    tertiary = GeoDarkNavy,
    background = CharcoalDark,
    surface = CharcoalGray,
    onPrimary = PureWhite,
    onSecondary = GeoBlueDeepText,
    onBackground = PureWhite,
    onSurface = PureWhite,
    error = CrimsonRed
)

private val LightColorScheme = lightColorScheme(
    primary = GeoBluePrimary,
    secondary = GeoBlueLightBg,
    tertiary = GeoBlueBadge,
    background = GeoBgGray,
    surface = PureWhite,
    onPrimary = PureWhite,
    onSecondary = GeoBlueDeepText,
    onBackground = GeoTextDark,
    onSurface = GeoTextDark,
    error = CrimsonRed,
    errorContainer = CrimsonLight
)

@Composable
fun MyApplicationTheme(
    darkTheme: Boolean = isSystemInDarkTheme(),
    dynamicColor: Boolean = false, // Set to false to enforce our elegant emerald/gold accounting branding
    content: @Composable () -> Unit,
) {
    val colorScheme = if (darkTheme) DarkColorScheme else LightColorScheme

    MaterialTheme(
        colorScheme = colorScheme,
        typography = Typography,
        content = content
    )
}
