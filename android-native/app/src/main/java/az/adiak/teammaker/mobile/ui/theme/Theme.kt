package az.adiak.teammaker.mobile.ui.theme

import android.os.Build
import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Shapes
import androidx.compose.material3.darkColorScheme
import androidx.compose.material3.lightColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.ReadOnlyComposable
import androidx.compose.runtime.SideEffect
import androidx.compose.ui.platform.LocalView
import androidx.compose.ui.unit.dp
import androidx.core.view.WindowCompat

/** Theme selector, mirrors the web app's `theme` key: auto | light | dark. */
enum class ThemeMode { Auto, Light, Dark }

@Composable
fun AdiakTheme(
    mode: ThemeMode = ThemeMode.Auto,
    content: @Composable () -> Unit,
) {
    val dark = when (mode) {
        ThemeMode.Auto -> isSystemInDarkTheme()
        ThemeMode.Light -> false
        ThemeMode.Dark -> true
    }
    val adiak = if (dark) DarkAdiakColors else LightAdiakColors
    val scheme = if (dark) darkScheme(adiak) else lightScheme(adiak)

    val view = LocalView.current
    if (!view.isInEditMode) {
        SideEffect {
            val window = (view.context as? android.app.Activity)?.window ?: return@SideEffect
            WindowCompat.getInsetsController(window, view).apply {
                isAppearanceLightStatusBars = !dark
                isAppearanceLightNavigationBars = !dark
            }
        }
    }

    CompositionLocalProvider(LocalAdiakColors provides adiak) {
        MaterialTheme(
            colorScheme = scheme,
            typography = AdiakTypography,
            shapes = Shapes(
                extraSmall = androidx.compose.foundation.shape.RoundedCornerShape(8.dp),
                small = androidx.compose.foundation.shape.RoundedCornerShape(AdiakRadius.control.dp),
                medium = androidx.compose.foundation.shape.RoundedCornerShape(AdiakRadius.card.dp),
                large = androidx.compose.foundation.shape.RoundedCornerShape(AdiakRadius.dialog.dp),
                extraLarge = androidx.compose.foundation.shape.RoundedCornerShape(24.dp),
            ),
            content = content,
        )
    }
}

private fun lightScheme(c: AdiakColors) = lightColorScheme(
    primary = c.primaryFill,
    onPrimary = c.onPrimary,
    primaryContainer = c.primaryLight,
    onPrimaryContainer = c.primaryText,
    inversePrimary = c.primaryStrong,
    secondary = c.primaryText,
    onSecondary = c.onPrimary,
    secondaryContainer = c.primaryWash,
    onSecondaryContainer = c.primaryText,
    tertiary = c.info,
    onTertiary = c.onStatus,
    background = c.background,
    onBackground = c.text,
    surface = c.surface,
    onSurface = c.text,
    surfaceVariant = c.surfaceSunken,
    onSurfaceVariant = c.secondary,
    surfaceTint = c.primaryFill,
    surfaceContainerLowest = c.surface,
    surfaceContainerLow = c.surface,
    surfaceContainer = c.surface,
    surfaceContainerHigh = c.surfaceRaised,
    surfaceContainerHighest = c.surfaceRaised,
    outline = c.borderStrong,
    outlineVariant = c.border,
    error = c.danger,
    onError = c.onStatus,
    errorContainer = c.dangerBg,
    onErrorContainer = c.danger,
    scrim = c.overlay,
)

private fun darkScheme(c: AdiakColors) = darkColorScheme(
    primary = c.primaryFill,
    onPrimary = c.onPrimary,
    primaryContainer = c.primaryLight,
    onPrimaryContainer = c.primaryText,
    inversePrimary = c.primaryStrong,
    secondary = c.primaryText,
    onSecondary = c.onPrimary,
    secondaryContainer = c.primaryWash,
    onSecondaryContainer = c.primaryText,
    tertiary = c.info,
    onTertiary = c.onStatus,
    background = c.background,
    onBackground = c.text,
    surface = c.surface,
    onSurface = c.text,
    surfaceVariant = c.surfaceSunken,
    onSurfaceVariant = c.secondary,
    surfaceTint = c.primaryFill,
    surfaceContainerLowest = c.background,
    surfaceContainerLow = c.surface,
    surfaceContainer = c.surface,
    surfaceContainerHigh = c.surfaceRaised,
    surfaceContainerHighest = c.surfaceRaised,
    outline = c.borderStrong,
    outlineVariant = c.border,
    error = c.danger,
    onError = c.onStatus,
    errorContainer = c.dangerBg,
    onErrorContainer = c.danger,
    scrim = c.overlay,
)

/** Shorthand: MaterialTheme + the extra Purple Edition tokens. */
object Adiak {
    val colors: AdiakColors
        @Composable @ReadOnlyComposable get() = LocalAdiakColors.current
}

@Suppress("unused")
private val minSdkUnused = Build.VERSION_CODES.N
