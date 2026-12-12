package com.example.ui.theme

import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Shapes
import androidx.compose.material3.darkColorScheme
import androidx.compose.material3.lightColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.SideEffect
import androidx.compose.ui.platform.LocalView
import androidx.compose.ui.unit.dp
import androidx.core.view.WindowCompat
import com.example.auth.findActivity

private val FloppyCreamColorScheme = lightColorScheme(
    primary = RetroTeal,
    onPrimary = SoftIvory,
    primaryContainer = TealContainerCream,
    onPrimaryContainer = OnTealContainerCream,
    secondary = FloppyTangerine,
    onSecondary = SoftIvory,
    secondaryContainer = TangerineContainerCream,
    onSecondaryContainer = OnTangerineContainerCream,
    tertiary = ForestSage,
    onTertiary = SoftIvory,
    tertiaryContainer = SageContainerCream,
    onTertiaryContainer = OnSageContainerCream,
    error = BrickRed,
    onError = SoftIvory,
    errorContainer = BlushContainerCream,
    onErrorContainer = OnBlushContainerCream,
    background = WarmCream,
    onBackground = EspressoInk,
    surface = SoftIvory,
    onSurface = EspressoInk,
    surfaceVariant = ButtercreamCard,
    onSurfaceVariant = WarmUmber,
    surfaceContainerLowest = SoftIvory,
    surfaceContainerLow = LinenCream,
    surfaceContainer = ButtercreamCard,
    surfaceContainerHigh = ToastedAlmond,
    surfaceContainerHighest = WarmOat,
    outline = SandBorder,
    outlineVariant = SoftSandOutline
)

private val FloppyEspressoDarkColorScheme = darkColorScheme(
    primary = SoftMintTeal,
    onPrimary = OnSoftMintTeal,
    primaryContainer = TealContainerDark,
    onPrimaryContainer = OnTealContainerDark,
    secondary = WarmApricot,
    onSecondary = OnWarmApricot,
    secondaryContainer = TangerineContainerDark,
    onSecondaryContainer = OnTangerineContainerDark,
    tertiary = MeadowMint,
    onTertiary = OnMeadowMint,
    tertiaryContainer = SageContainerDark,
    onTertiaryContainer = OnSageContainerDark,
    error = CoralRose,
    onError = OnCoralRose,
    errorContainer = RoseContainerDark,
    onErrorContainer = OnRoseContainerDark,
    background = EspressoDarkBg,
    onBackground = CreamText,
    surface = RoastedSurface,
    onSurface = CreamText,
    surfaceVariant = CocoaCard,
    onSurfaceVariant = WarmTaupeText,
    surfaceContainerLowest = EspressoDarkBg,
    surfaceContainerLow = RoastedSurface,
    surfaceContainer = CocoaCard,
    surfaceContainerHigh = CocoaCardHigh,
    surfaceContainerHighest = CocoaCardHighest,
    outline = EspressoBorder,
    outlineVariant = EspressoBorderSubtle
)

val DolphyShapes = Shapes(
    extraSmall = RoundedCornerShape(8.dp),
    small = RoundedCornerShape(12.dp),
    medium = RoundedCornerShape(18.dp),
    large = RoundedCornerShape(24.dp),
    extraLarge = RoundedCornerShape(30.dp)
)

@Composable
fun DolphyTheme(
    darkTheme: Boolean = false,
    content: @Composable () -> Unit
) {
    val colorScheme = if (darkTheme) FloppyEspressoDarkColorScheme else FloppyCreamColorScheme
    val view = LocalView.current
    if (!view.isInEditMode) {
        SideEffect {
            val window = view.context.findActivity()?.window
            if (window != null) {
                val controller = WindowCompat.getInsetsController(window, view)
                controller.isAppearanceLightStatusBars = !darkTheme
                controller.isAppearanceLightNavigationBars = !darkTheme
            }
        }
    }
    MaterialTheme(
        colorScheme = colorScheme,
        typography = DolphyTypography,
        shapes = DolphyShapes,
        content = content
    )
}
