package com.example.ui.theme

import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Shapes
import androidx.compose.material3.darkColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.ui.unit.dp

private val VanguardColorScheme = darkColorScheme(
    primary = TacticalAmber,
    onPrimary = VoidSlate,
    primaryContainer = TacticalAmberDark,
    onPrimaryContainer = IceWhite,
    secondary = OpticsCyan,
    onSecondary = VoidSlate,
    secondaryContainer = OpticsCyanDark,
    onSecondaryContainer = IceWhite,
    tertiary = ShieldLime,
    onTertiary = VoidSlate,
    background = VoidSlate,
    onBackground = IceWhite,
    surface = SteelSurface,
    onSurface = IceWhite,
    surfaceVariant = ElevatedPanel,
    onSurfaceVariant = TacticalMuted,
    outline = PanelStroke,
    error = AlertCrimson,
    onError = IceWhite
)

private val VanguardShapes = Shapes(
    small = RoundedCornerShape(8.dp),
    medium = RoundedCornerShape(14.dp),
    large = RoundedCornerShape(20.dp)
)

@Composable
fun VanguardTheme(content: @Composable () -> Unit) {
    MaterialTheme(
        colorScheme = VanguardColorScheme,
        typography = Typography,
        shapes = VanguardShapes,
        content = content
    )
}
