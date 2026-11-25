package com.example.ui.theme

import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Shapes
import androidx.compose.material3.darkColorScheme
import androidx.compose.material3.lightColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.unit.dp

private val NearbestDarkColorScheme = darkColorScheme(
    primary = TealPrimary,
    onPrimary = Color(0xFF042F2E),
    primaryContainer = TealContainerDark,
    onPrimaryContainer = TealOnContainerDark,
    secondary = OrangeWarm,
    onSecondary = Color(0xFF2B1002),
    secondaryContainer = OrangeContainerDark,
    onSecondaryContainer = OrangeOnContainerDark,
    tertiary = VerifiedGreen,
    background = NavyBg,
    onBackground = TextPrimaryDark,
    surface = NavySurface,
    onSurface = TextPrimaryDark,
    surfaceVariant = NavyCard,
    onSurfaceVariant = TextSecondaryDark,
    surfaceContainerHigh = NavyCardElevated,
    outline = NavyOutline,
    error = DangerRed,
    errorContainer = DangerContainerDark
)

private val NearbestLightColorScheme = lightColorScheme(
    primary = TealDeep,
    onPrimary = Color.White,
    primaryContainer = TealContainerLight,
    onPrimaryContainer = TealOnContainerLight,
    secondary = OrangeAccent,
    onSecondary = Color.White,
    secondaryContainer = OrangeContainerLight,
    onSecondaryContainer = OrangeOnContainerLight,
    tertiary = VerifiedGreen,
    background = LightBg,
    onBackground = TextPrimaryLight,
    surface = LightSurface,
    onSurface = TextPrimaryLight,
    surfaceVariant = LightCard,
    onSurfaceVariant = TextSecondaryLight,
    outline = LightOutline,
    error = DangerRed
)

val NearbestShapes = Shapes(
    small = RoundedCornerShape(12.dp),
    medium = RoundedCornerShape(18.dp),
    large = RoundedCornerShape(24.dp),
    extraLarge = RoundedCornerShape(28.dp)
)

@Composable
fun NearbestTheme(
    darkTheme: Boolean = true,
    content: @Composable () -> Unit
) {
    val colorScheme = if (darkTheme) NearbestDarkColorScheme else NearbestLightColorScheme

    MaterialTheme(
        colorScheme = colorScheme,
        typography = NearbestTypography,
        shapes = NearbestShapes,
        content = content
    )
}
