package com.example.ui.theme

import android.app.Activity
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Shapes
import androidx.compose.material3.darkColorScheme
import androidx.compose.material3.lightColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.SideEffect
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalView
import androidx.compose.ui.unit.dp
import androidx.core.view.WindowCompat

private val DarkColorScheme = darkColorScheme(
    primary = ArcAmber,
    onPrimary = Color(0xFF140A00),
    primaryContainer = ArcAmberContainerDark,
    onPrimaryContainer = ArcAmberLight,
    secondary = LaserCyan,
    onSecondary = Color(0xFF001C24),
    secondaryContainer = LaserCyanContainerDark,
    onSecondaryContainer = LaserCyan,
    tertiary = StatusReady,
    onTertiary = Color(0xFF04210E),
    background = SteelBgDark,
    onBackground = SteelInkDark,
    surface = SteelSurfaceDark,
    onSurface = SteelInkDark,
    surfaceVariant = SteelSurfaceHighDark,
    onSurfaceVariant = SteelInkMutedDark,
    surfaceContainerLowest = SteelBgDark,
    surfaceContainerLow = SteelSurfaceDark,
    surfaceContainer = SteelSurfaceHighDark,
    surfaceContainerHigh = SteelSurfaceHighestDark,
    surfaceContainerHighest = Color(0xFF313C4B),
    outline = SteelOutlineDark,
    outlineVariant = Color(0xFF232B36),
    error = ErrorRed,
    onError = Color.White,
    errorContainer = ErrorRedContainerDark,
    onErrorContainer = Color(0xFFFFB4AB)
)

private val LightColorScheme = lightColorScheme(
    primary = ArcAmberDark,
    onPrimary = Color.White,
    primaryContainer = ArcAmberContainerLight,
    onPrimaryContainer = Color(0xFF4A1E00),
    secondary = LaserCyanDeep,
    onSecondary = Color.White,
    secondaryContainer = LaserCyanContainerLight,
    onSecondaryContainer = Color(0xFF00323F),
    tertiary = Color(0xFF15803D),
    onTertiary = Color.White,
    background = BlueprintBgLight,
    onBackground = BlueprintInkLight,
    surface = BlueprintSurfaceLight,
    onSurface = BlueprintInkLight,
    surfaceVariant = BlueprintSurfaceHighLight,
    onSurfaceVariant = BlueprintInkMutedLight,
    surfaceContainerLowest = Color.White,
    surfaceContainerLow = Color(0xFFF9FBFD),
    surfaceContainer = BlueprintSurfaceHighLight,
    surfaceContainerHigh = Color(0xFFE1E7EF),
    surfaceContainerHighest = Color(0xFFD5DCE6),
    outline = BlueprintOutlineLight,
    outlineVariant = Color(0xFFDCE3EC),
    error = Color(0xFFDC2626),
    onError = Color.White,
    errorContainer = Color(0xFFFEE2E2),
    onErrorContainer = Color(0xFF7F1D1D)
)

val WeldNaapShapes = Shapes(
    extraSmall = RoundedCornerShape(6.dp),
    small = RoundedCornerShape(10.dp),
    medium = RoundedCornerShape(14.dp),
    large = RoundedCornerShape(20.dp),
    extraLarge = RoundedCornerShape(28.dp)
)

@Composable
fun WeldNaapTheme(
    darkTheme: Boolean = true,
    content: @Composable () -> Unit
) {
    val colorScheme = if (darkTheme) DarkColorScheme else LightColorScheme
    val view = LocalView.current
    if (!view.isInEditMode) {
        SideEffect {
            val window = (view.context as? Activity)?.window
            if (window != null) {
                val controller = WindowCompat.getInsetsController(window, view)
                controller.isAppearanceLightStatusBars = !darkTheme
                controller.isAppearanceLightNavigationBars = !darkTheme
            }
        }
    }

    MaterialTheme(
        colorScheme = colorScheme,
        typography = WeldNaapTypography,
        shapes = WeldNaapShapes,
        content = content
    )
}
