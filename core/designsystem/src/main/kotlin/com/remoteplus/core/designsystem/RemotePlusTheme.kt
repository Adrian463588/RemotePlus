package com.remoteplus.core.designsystem

import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Shapes
import androidx.compose.material3.darkColorScheme
import androidx.compose.material3.lightColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.unit.dp

private val light =
    lightColorScheme(
        onBackground = Color(0xFF252A28),
        background = Color(0xFFFAF7EF),
        surface = Color(0xFFFFFFFF),
        onSurface = Color(0xFF252A28),
        onSurfaceVariant = Color(0xFF505A53),
        primary = Color(0xFF285C46),
        onPrimary = Color(0xFFFFFFFF),
        primaryContainer = Color(0xFFDCE9DA),
        onPrimaryContainer = Color(0xFF252A28),
        secondaryContainer = Color(0xFFD9E9F5),
        onSecondaryContainer = Color(0xFF252A28),
        tertiaryContainer = Color(0xFFF3D79D),
        onTertiaryContainer = Color(0xFF252A28),
        error = Color(0xFF9C352C),
        outline = Color(0xFF777B71),
    )

private val dark =
    darkColorScheme(
        onBackground = Color(0xFFF4F0E7),
        background = Color(0xFF1C211F),
        surface = Color(0xFF272E29),
        onSurface = Color(0xFFF4F0E7),
        onSurfaceVariant = Color(0xFFC5CCC2),
        primary = Color(0xFFA9D4B7),
        onPrimary = Color(0xFF183827),
        primaryContainer = Color(0xFF304737),
        onPrimaryContainer = Color(0xFFF4F0E7),
        secondaryContainer = Color(0xFF2D404B),
        onSecondaryContainer = Color(0xFFF4F0E7),
        tertiaryContainer = Color(0xFF4B3C25),
        onTertiaryContainer = Color(0xFFF4F0E7),
        error = Color(0xFFFFB4AB),
        outline = Color(0xFF9BA196),
    )

object RemotePlusLayout {
    val space4 = 4.dp
    val space8 = 8.dp
    val space12 = 12.dp
    val space16 = 16.dp
    val space20 = 20.dp
    val space24 = 24.dp
    val minTouch = 48.dp
    val maxContentWidth = 600.dp
    val shortWindowHeight = 480.dp
}

private val shapes = Shapes(
    medium = RoundedCornerShape(16.dp),
    large = RoundedCornerShape(24.dp),
)

@Composable
fun RemotePlusTheme(darkTheme: Boolean = isSystemInDarkTheme(), content: @Composable () -> Unit) {
    MaterialTheme(
        colorScheme = if (darkTheme) dark else light,
        shapes = shapes,
        content = content,
    )
}
