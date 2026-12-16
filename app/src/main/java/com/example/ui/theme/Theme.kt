package com.example.ui.theme

import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Shapes
import androidx.compose.material3.lightColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.unit.dp

private val TealPearlColorScheme = lightColorScheme(
    primary = DeepTeal,
    onPrimary = Color.White,
    primaryContainer = SoftAqua,
    onPrimaryContainer = TealCharcoal,
    secondary = DeepTeal,
    onSecondary = Color.White,
    secondaryContainer = SoftAqua,
    onSecondaryContainer = TealCharcoal,
    tertiary = DeepTeal,
    onTertiary = Color.White,
    tertiaryContainer = SoftAqua,
    onTertiaryContainer = TealCharcoal,
    background = PearlBackground,
    onBackground = TealCharcoal,
    surface = WhiteCard,
    onSurface = TealCharcoal,
    surfaceVariant = SoftAqua,
    onSurfaceVariant = MutedTeal,
    outline = PaleBorder,
    outlineVariant = PaleBorder,
    error = AlertCrimson,
    onError = Color.White,
    errorContainer = AlertContainerLight,
    onErrorContainer = AlertCrimson
)

val BanrShapes = Shapes(
    small = RoundedCornerShape(12.dp),
    medium = RoundedCornerShape(18.dp),
    large = RoundedCornerShape(24.dp),
    extraLarge = RoundedCornerShape(28.dp)
)

@Composable
fun BanrTheme(
    @Suppress("UNUSED_PARAMETER") darkTheme: Boolean = false,
    content: @Composable () -> Unit
) {
    MaterialTheme(
        colorScheme = TealPearlColorScheme,
        typography = BanrTypography,
        shapes = BanrShapes,
        content = content
    )
}
