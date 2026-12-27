package com.jason.discordcompressor.ui.theme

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

// Discord-blurple-adjacent brand seed, used only as a static fallback below
// API 31 where dynamic (wallpaper-derived) color isn't available.
private val Blurple = Color(0xFF5865F2)
private val BlurpleContainerLight = Color(0xFFE0E0FF)
private val BlurpleContainerDark = Color(0xFF3A3F8F)

private val BrandDarkColorScheme = darkColorScheme(
    primary = Color(0xFFBEC2FF),
    onPrimary = Color(0xFF1D2284),
    primaryContainer = Color(0xFF393F9C),
    onPrimaryContainer = BlurpleContainerLight,
    secondary = Color(0xFFC3C4DD),
    onSecondary = Color(0xFF2D2E42),
    secondaryContainer = Color(0xFF434559),
    onSecondaryContainer = Color(0xFFDFE0F9),
    tertiary = Color(0xFFE3B8D1),
    onTertiary = Color(0xFF48253A),
    tertiaryContainer = Color(0xFF613B51),
    onTertiaryContainer = Color(0xFFFFD8EC),
    background = Color(0xFF131318),
    onBackground = Color(0xFFE4E1E9),
    surface = Color(0xFF131318),
    onSurface = Color(0xFFE4E1E9),
    surfaceVariant = Color(0xFF46464F),
    onSurfaceVariant = Color(0xFFC7C5D0),
    error = Color(0xFFFFB4AB),
    onError = Color(0xFF690005),
    errorContainer = Color(0xFF93000A),
    onErrorContainer = Color(0xFFFFDAD6),
    outline = Color(0xFF90909A),
)

private val BrandLightColorScheme = lightColorScheme(
    primary = Blurple,
    onPrimary = Color.White,
    primaryContainer = BlurpleContainerLight,
    onPrimaryContainer = Color(0xFF00006E),
    secondary = Color(0xFF5B5D72),
    onSecondary = Color.White,
    secondaryContainer = Color(0xFFDFE0F9),
    onSecondaryContainer = Color(0xFF181A2C),
    tertiary = Color(0xFF79536A),
    onTertiary = Color.White,
    tertiaryContainer = Color(0xFFFFD8EC),
    onTertiaryContainer = Color(0xFF2E1125),
    background = Color(0xFFFBF8FF),
    onBackground = Color(0xFF1B1B21),
    surface = Color(0xFFFBF8FF),
    onSurface = Color(0xFF1B1B21),
    surfaceVariant = Color(0xFFE3E1EC),
    onSurfaceVariant = Color(0xFF46464F),
    error = Color(0xFFBA1A1A),
    onError = Color.White,
    errorContainer = Color(0xFFFFDAD6),
    onErrorContainer = Color(0xFF410002),
    outline = Color(0xFF777680),
)

@Composable
fun DiscordCompressorTheme(
    darkTheme: Boolean = isSystemInDarkTheme(),
    content: @Composable () -> Unit,
) {
    val context = LocalContext.current
    val colorScheme: ColorScheme = when {
        Build.VERSION.SDK_INT >= Build.VERSION_CODES.S ->
            if (darkTheme) dynamicDarkColorScheme(context) else dynamicLightColorScheme(context)
        darkTheme -> BrandDarkColorScheme
        else -> BrandLightColorScheme
    }
    MaterialTheme(colorScheme = colorScheme, content = content)
}
