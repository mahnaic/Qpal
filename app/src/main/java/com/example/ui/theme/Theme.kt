package com.example.ui.theme

import android.content.Context
import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Shapes
import androidx.compose.material3.darkColorScheme
import androidx.compose.material3.lightColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.ui.unit.dp

enum class AppThemeMode(val label: String) {
    LIGHT("Light"),
    DARK("Dark"),
    SYSTEM("System"),
}

object ThemePreferences {
    private const val PREFS_NAME = "dealpulse_prefs"
    private const val KEY_THEME_MODE = "app_theme_mode"

    fun load(context: Context): AppThemeMode {
        val raw = context.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)
            .getString(KEY_THEME_MODE, AppThemeMode.LIGHT.name)
        return AppThemeMode.entries.firstOrNull { it.name == raw } ?: AppThemeMode.LIGHT
    }

    fun save(context: Context, mode: AppThemeMode) {
        context.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)
            .edit()
            .putString(KEY_THEME_MODE, mode.name)
            .apply()
    }
}

@Composable
fun resolveDarkTheme(themeMode: AppThemeMode): Boolean = when (themeMode) {
    AppThemeMode.LIGHT -> false
    AppThemeMode.DARK -> true
    AppThemeMode.SYSTEM -> isSystemInDarkTheme()
}

private val LightColors = lightColorScheme(
    primary = Emerald600,
    onPrimary = PureSurface,
    primaryContainer = Emerald100,
    onPrimaryContainer = Emerald900,
    secondary = Cobalt600,
    onSecondary = PureSurface,
    secondaryContainer = Cobalt100,
    onSecondaryContainer = Cobalt900,
    tertiary = Amber600,
    onTertiary = PureSurface,
    tertiaryContainer = Amber100,
    onTertiaryContainer = Amber900,
    error = Crimson600,
    onError = PureSurface,
    errorContainer = Crimson100,
    onErrorContainer = Crimson900,
    background = IvoryCanvas,
    onBackground = SlateInk900,
    surface = PureSurface,
    onSurface = SlateInk900,
    surfaceVariant = WarmSurfaceLow,
    onSurfaceVariant = SlateInk700,
    surfaceContainerLowest = PureSurface,
    surfaceContainerLow = WarmSurfaceLow,
    surfaceContainer = WarmSurfaceContainer,
    surfaceContainerHigh = WarmSurfaceContainer,
    surfaceContainerHighest = SlateInk200,
    outline = SlateInk300,
    outlineVariant = SlateInk200,
)

private val DarkColors = darkColorScheme(
    primary = Emerald500,
    onPrimary = SlateInk950,
    primaryContainer = Emerald900,
    onPrimaryContainer = Emerald100,
    secondary = Cobalt600,
    onSecondary = PureSurface,
    secondaryContainer = Cobalt900,
    onSecondaryContainer = Cobalt100,
    tertiary = Amber600,
    onTertiary = SlateInk950,
    tertiaryContainer = Amber900,
    onTertiaryContainer = Amber100,
    error = Crimson600,
    onError = PureSurface,
    errorContainer = Crimson900,
    onErrorContainer = Crimson100,
    background = DarkCanvas,
    onBackground = DarkTextPrimary,
    surface = DarkSurface,
    onSurface = DarkTextPrimary,
    surfaceVariant = DarkSurfaceHigh,
    onSurfaceVariant = DarkTextSecondary,
    surfaceContainerLowest = SlateInk950,
    surfaceContainerLow = DarkSurface,
    surfaceContainer = DarkSurfaceHigh,
    outline = DarkOutline,
    outlineVariant = SlateInk800,
)

val DealPulseShapes = Shapes(
    extraSmall = RoundedCornerShape(8.dp),
    small = RoundedCornerShape(10.dp),
    medium = RoundedCornerShape(14.dp),
    large = RoundedCornerShape(18.dp),
    extraLarge = RoundedCornerShape(24.dp),
)

@Composable
fun DealPulseTheme(
    darkTheme: Boolean = false,
    content: @Composable () -> Unit
) {
    val colorScheme = if (darkTheme) DarkColors else LightColors
    MaterialTheme(
        colorScheme = colorScheme,
        typography = DealPulseTypography,
        shapes = DealPulseShapes,
        content = content
    )
}
