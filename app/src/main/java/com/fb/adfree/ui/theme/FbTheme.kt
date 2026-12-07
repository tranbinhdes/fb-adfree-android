package com.fb.adfree.ui.theme

import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Shapes
import androidx.compose.material3.Typography
import androidx.compose.material3.lightColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp

object FbColors {
    val Blue = Color(0xFF1877F2)
    val BluePressed = Color(0xFF0A78BE)
    val BlueTint = Color(0xFFE7F3FF)
    val BlueLink = Color(0xFF0A78BE)

    val Canvas = Color(0xFFF0F2F5)
    val Surface = Color(0xFFFFFFFF)
    val InputFill = Color(0xFFF0F2F5)
    val Divider = Color(0xFFE4E6EB)

    val TextPrimary = Color(0xFF050505)
    val TextSecondary = Color(0xFF65676B)
    val TextMuted = Color(0xFF8A8D91)

    val OnlineGreen = Color(0xFF31A24C)
    val ErrorRed = Color(0xFFE41E3F)
    val UnseenRing = Color(0xFF1877F2)
    val SeenRing = Color(0xFFBCC0C4)

    val DarkCanvas = Color(0xFF000000)
    val DarkSurface = Color(0xFF1C2B33)
    val DarkSecondarySurface = Color(0xFF283943)

    val ReactionLike = Color(0xFF1877F2)
    val ReactionLove = Color(0xFFE41E3F)
    val ReactionWarm = Color(0xFFF7B125)
    val ReactionAngry = Color(0xFFE9710F)
}

object FbSpacing {
    val Xxs = 4.dp
    val Xs = 8.dp
    val Sm = 12.dp
    val Md = 16.dp
    val Lg = 20.dp
    val Xl = 24.dp
    val Xxl = 32.dp
}

private val FbLightColorScheme = lightColorScheme(
    primary = FbColors.Blue,
    onPrimary = Color.White,
    primaryContainer = FbColors.BlueTint,
    onPrimaryContainer = FbColors.BluePressed,
    secondary = FbColors.BluePressed,
    onSecondary = Color.White,
    background = FbColors.Canvas,
    onBackground = FbColors.TextPrimary,
    surface = FbColors.Surface,
    onSurface = FbColors.TextPrimary,
    surfaceVariant = FbColors.InputFill,
    onSurfaceVariant = FbColors.TextSecondary,
    outline = FbColors.Divider,
    error = FbColors.ErrorRed,
    onError = Color.White
)

val FbTypography = Typography(
    headlineMedium = TextStyle(
        fontFamily = FontFamily.SansSerif,
        fontWeight = FontWeight.SemiBold,
        fontSize = 24.sp,
        lineHeight = 30.sp
    ),
    titleLarge = TextStyle(
        fontFamily = FontFamily.SansSerif,
        fontWeight = FontWeight.SemiBold,
        fontSize = 20.sp,
        lineHeight = 26.sp
    ),
    titleMedium = TextStyle(
        fontFamily = FontFamily.SansSerif,
        fontWeight = FontWeight.SemiBold,
        fontSize = 16.sp,
        lineHeight = 22.sp
    ),
    titleSmall = TextStyle(
        fontFamily = FontFamily.SansSerif,
        fontWeight = FontWeight.Medium,
        fontSize = 14.sp,
        lineHeight = 20.sp
    ),
    bodyLarge = TextStyle(
        fontFamily = FontFamily.SansSerif,
        fontWeight = FontWeight.Normal,
        fontSize = 15.sp,
        lineHeight = 20.sp
    ),
    bodyMedium = TextStyle(
        fontFamily = FontFamily.SansSerif,
        fontWeight = FontWeight.Normal,
        fontSize = 14.sp,
        lineHeight = 19.sp
    ),
    bodySmall = TextStyle(
        fontFamily = FontFamily.SansSerif,
        fontWeight = FontWeight.Normal,
        fontSize = 12.sp,
        lineHeight = 16.sp
    ),
    labelLarge = TextStyle(
        fontFamily = FontFamily.SansSerif,
        fontWeight = FontWeight.Medium,
        fontSize = 14.sp,
        lineHeight = 18.sp
    ),
    labelMedium = TextStyle(
        fontFamily = FontFamily.SansSerif,
        fontWeight = FontWeight.Medium,
        fontSize = 12.sp,
        lineHeight = 16.sp,
        fontFeatureSettings = "tnum"
    ),
    labelSmall = TextStyle(
        fontFamily = FontFamily.SansSerif,
        fontWeight = FontWeight.Medium,
        fontSize = 11.sp,
        lineHeight = 14.sp,
        fontFeatureSettings = "tnum"
    )
)

val FbShapes = Shapes(
    small = RoundedCornerShape(8.dp),
    medium = RoundedCornerShape(12.dp),
    large = RoundedCornerShape(16.dp)
)

@Composable
fun FbAdFreeTheme(content: @Composable () -> Unit) {
    MaterialTheme(
        colorScheme = FbLightColorScheme,
        typography = FbTypography,
        shapes = FbShapes,
        content = content
    )
}
