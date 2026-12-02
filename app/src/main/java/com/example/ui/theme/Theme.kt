package com.example.ui.theme

import android.app.Activity
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Shapes
import androidx.compose.material3.darkColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.SideEffect
import androidx.compose.ui.platform.LocalView
import androidx.compose.ui.unit.dp
import androidx.core.view.WindowCompat

private val LudoLinkColorScheme = darkColorScheme(
    primary = ElectricEmerald,
    onPrimary = ObsidianBg,
    primaryContainer = EmeraldContainer,
    onPrimaryContainer = IvoryText,
    secondary = CobaltCyan,
    onSecondary = ObsidianBg,
    secondaryContainer = CyanContainer,
    onSecondaryContainer = IvoryText,
    tertiary = AmberGold,
    onTertiary = ObsidianBg,
    tertiaryContainer = GoldContainer,
    onTertiaryContainer = IvoryText,
    background = ObsidianBg,
    onBackground = IvoryText,
    surface = SlateSurface,
    onSurface = IvoryText,
    surfaceVariant = SlateCard,
    onSurfaceVariant = MutedText,
    surfaceContainerHigh = SlateElevated,
    outline = SlateOutline,
    error = PlayerRed,
    onError = IvoryText
)

private val LudoLinkShapes = Shapes(
    small = RoundedCornerShape(10.dp),
    medium = RoundedCornerShape(16.dp),
    large = RoundedCornerShape(24.dp),
    extraLarge = RoundedCornerShape(30.dp)
)

@Composable
fun LudoLinkTheme(
    content: @Composable () -> Unit
) {
    val view = LocalView.current
    if (!view.isInEditMode) {
        SideEffect {
            val window = (view.context as? Activity)?.window ?: return@SideEffect
            WindowCompat.getInsetsController(window, view).isAppearanceLightStatusBars = false
            WindowCompat.getInsetsController(window, view).isAppearanceLightNavigationBars = false
        }
    }

    MaterialTheme(
        colorScheme = LudoLinkColorScheme,
        typography = AppTypography,
        shapes = LudoLinkShapes,
        content = content
    )
}
