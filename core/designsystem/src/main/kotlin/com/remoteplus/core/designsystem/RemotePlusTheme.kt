package com.remoteplus.core.designsystem

import android.provider.Settings
import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Shapes
import androidx.compose.material3.Typography
import androidx.compose.material3.darkColorScheme
import androidx.compose.material3.lightColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp

private val light =
    lightColorScheme(
        onBackground = Color(0xFF222825),
        background = Color(0xFFFAF7EF),
        surface = Color(0xFFFFFFFF),
        surfaceVariant = Color(0xFFF1EDE2),
        onSurface = Color(0xFF222825),
        onSurfaceVariant = Color(0xFF535D56),
        primary = Color(0xFF285C46),
        onPrimary = Color(0xFFFFFFFF),
        primaryContainer = Color(0xFFDCE9DA),
        onPrimaryContainer = Color(0xFF1A3C2D),
        secondary = Color(0xFF476473),
        onSecondary = Color(0xFFFFFFFF),
        secondaryContainer = Color(0xFFD9E9F5),
        onSecondaryContainer = Color(0xFF1D333E),
        tertiaryContainer = Color(0xFFF3D79D),
        onTertiaryContainer = Color(0xFF332611),
        error = Color(0xFF9C352C),
        outline = Color(0xFF777B71),
        outlineVariant = Color(0xFFDAD5C8),
    )

private val dark =
    darkColorScheme(
        onBackground = Color(0xFFF4F0E7),
        background = Color(0xFF1B201E),
        surface = Color(0xFF242B27),
        surfaceVariant = Color(0xFF2E3631),
        onSurface = Color(0xFFF4F0E7),
        onSurfaceVariant = Color(0xFFC5CCC2),
        primary = Color(0xFFA9D4B7),
        onPrimary = Color(0xFF183827),
        primaryContainer = Color(0xFF2F4738),
        onPrimaryContainer = Color(0xFFF4F0E7),
        secondary = Color(0xFFA5C4D4),
        onSecondary = Color(0xFF152933),
        secondaryContainer = Color(0xFF2B3E49),
        onSecondaryContainer = Color(0xFFF4F0E7),
        tertiaryContainer = Color(0xFF4A3B23),
        onTertiaryContainer = Color(0xFFF4F0E7),
        error = Color(0xFFFFB4AB),
        outline = Color(0xFF8E958A),
        outlineVariant = Color(0xFF39433D),
    )

object RemotePlusLayout {
    val space4 = 4.dp
    val space8 = 8.dp
    val space10 = 10.dp
    val space12 = 12.dp
    val space16 = 16.dp
    val space20 = 20.dp
    val space24 = 24.dp
    val space32 = 32.dp
    val screenPadding = 16.dp
    val sectionGap = 16.dp
    val cardGap = 10.dp
    val topBarHeight = 52.dp
    val compactControlHeight = 44.dp
    val primaryButtonHeight = 48.dp
    val minTouch = 48.dp
    val maxContentWidth = 600.dp
    val shortWindowHeight = 480.dp
}

object RemotePlusMotion {
    const val fastMs = 140
    const val standardMs = 200

    @Composable
    fun isReducedMotionEnabled(): Boolean {
        val context = LocalContext.current
        return remember(context) {
            runCatching {
                Settings.Global.getFloat(
                    context.contentResolver,
                    Settings.Global.ANIMATOR_DURATION_SCALE,
                    1.0f,
                ) == 0f
            }.getOrDefault(false)
        }
    }
}

val TabularNumeralStyle = TextStyle(
    fontFamily = FontFamily.SansSerif,
    fontFeatureSettings = "tnum",
)

val RemotePlusTypography = Typography(
    displaySmall = TextStyle(
        fontFamily = FontFamily.SansSerif,
        fontWeight = FontWeight.Bold,
        fontSize = 28.sp,
        lineHeight = 34.sp,
    ),
    headlineLarge = TextStyle(
        fontFamily = FontFamily.SansSerif,
        fontWeight = FontWeight.Bold,
        fontSize = 24.sp,
        lineHeight = 30.sp,
    ),
    headlineMedium = TextStyle(
        fontFamily = FontFamily.SansSerif,
        fontWeight = FontWeight.Bold,
        fontSize = 21.sp,
        lineHeight = 26.sp,
    ),
    titleLarge = TextStyle(
        fontFamily = FontFamily.SansSerif,
        fontWeight = FontWeight.SemiBold,
        fontSize = 19.sp,
        lineHeight = 24.sp,
    ),
    titleMedium = TextStyle(
        fontFamily = FontFamily.SansSerif,
        fontWeight = FontWeight.SemiBold,
        fontSize = 16.sp,
        lineHeight = 22.sp,
    ),
    titleSmall = TextStyle(
        fontFamily = FontFamily.SansSerif,
        fontWeight = FontWeight.SemiBold,
        fontSize = 14.sp,
        lineHeight = 19.sp,
    ),
    bodyLarge = TextStyle(
        fontFamily = FontFamily.SansSerif,
        fontWeight = FontWeight.Normal,
        fontSize = 15.sp,
        lineHeight = 21.sp,
    ),
    bodyMedium = TextStyle(
        fontFamily = FontFamily.SansSerif,
        fontWeight = FontWeight.Normal,
        fontSize = 14.sp,
        lineHeight = 19.sp,
    ),
    bodySmall = TextStyle(
        fontFamily = FontFamily.SansSerif,
        fontWeight = FontWeight.Normal,
        fontSize = 12.sp,
        lineHeight = 16.sp,
    ),
    labelLarge = TextStyle(
        fontFamily = FontFamily.SansSerif,
        fontWeight = FontWeight.Medium,
        fontSize = 13.sp,
        lineHeight = 18.sp,
    ),
    labelMedium = TextStyle(
        fontFamily = FontFamily.SansSerif,
        fontWeight = FontWeight.Medium,
        fontSize = 12.sp,
        lineHeight = 16.sp,
    ),
    labelSmall = TextStyle(
        fontFamily = FontFamily.SansSerif,
        fontWeight = FontWeight.Medium,
        fontSize = 11.sp,
        lineHeight = 14.sp,
    ),
)

private val RemotePlusShapes = Shapes(
    extraSmall = RoundedCornerShape(8.dp),
    small = RoundedCornerShape(10.dp),
    medium = RoundedCornerShape(14.dp),
    large = RoundedCornerShape(20.dp),
    extraLarge = RoundedCornerShape(24.dp),
)

@Composable
fun RemotePlusTheme(darkTheme: Boolean = isSystemInDarkTheme(), content: @Composable () -> Unit) {
    MaterialTheme(
        colorScheme = if (darkTheme) dark else light,
        typography = RemotePlusTypography,
        shapes = RemotePlusShapes,
        content = content,
    )
}
