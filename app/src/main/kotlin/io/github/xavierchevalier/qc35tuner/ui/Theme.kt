package io.github.xavierchevalier.qc35tuner.ui

import android.os.Build
import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.darkColorScheme
import androidx.compose.material3.dynamicDarkColorScheme
import androidx.compose.material3.dynamicLightColorScheme
import androidx.compose.material3.lightColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext

internal val LightColors = lightColorScheme(
    primary = Color(0xFF1F5F52),
    onPrimary = Color.White,
    surface = Color(0xFFF6F8F6),
    onSurface = Color(0xFF17201D),
    onSurfaceVariant = Color(0xFF55625D),
    surfaceContainer = Color(0xFFE6ECE8),
    secondaryContainer = Color(0xFFE9F0EC), // Background of the widget.
    outlineVariant = Color(0xFFC6D0CB)
)

internal val DarkColors = darkColorScheme(
    primary = Color(0xFF8FD8C4),
    onPrimary = Color(0xFF05382E),
    surface = Color(0xFF0F1513),
    onSurface = Color(0xFFDDE6E1),
    onSurfaceVariant = Color(0xFF9DABA5),
    surfaceContainer = Color(0xFF1C2522),
    secondaryContainer = Color(0xFF1A2320), // Background of the widget.
    outlineVariant = Color(0xFF3A4642)
)

/** Follows the colours of the wallpaper where Android offers them, like the widget. */
@Composable
fun TunerTheme(dark: Boolean = isSystemInDarkTheme(), dynamic: Boolean = true, content: @Composable () -> Unit) {
    val colors = when {
        dynamic && Build.VERSION.SDK_INT >= Build.VERSION_CODES.S ->
            if (dark) dynamicDarkColorScheme(LocalContext.current) else dynamicLightColorScheme(LocalContext.current)

        dark -> DarkColors

        else -> LightColors
    }
    MaterialTheme(colorScheme = colors, content = content)
}
