package com.mashangkaifan.eat.ui.theme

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

val Cream = Color(0xFFFFF9F1)
val Ink = Color(0xFF292321)
val MutedInk = Color(0xFF766D68)
val Coral = Color(0xFFC84C35)
val CoralLight = Color(0xFFFFE1D5)
val Mint = Color(0xFF7EDBB4)
val MintLight = Color(0xFFE1F7EC)
val Sky = Color(0xFF89CFF5)
val SkyLight = Color(0xFFE4F3FD)
val Grape = Color(0xFFB9A2EF)
val GrapeLight = Color(0xFFF0E9FC)
val Honey = Color(0xFFF7CD67)
val HoneyLight = Color(0xFFFFF2C9)
val Success = Color(0xFF1E7558)
val Warning = Color(0xFF9A5B0B)
val ErrorRed = Color(0xFFC94C4C)

@Composable
fun EatTheme(accent: Color = Coral, content: @Composable () -> Unit) {
    val colors = lightColorScheme(
        primary = accent,
        onPrimary = Color.White,
        primaryContainer = CoralLight,
        onPrimaryContainer = Ink,
        secondary = Success,
        onSecondary = Color.White,
        secondaryContainer = MintLight,
        onSecondaryContainer = Ink,
        tertiary = Grape,
        onTertiary = Color.White,
        background = Cream,
        onBackground = Ink,
        surface = Color.White,
        onSurface = Ink,
        surfaceVariant = Color(0xFFF4EFEB),
        onSurfaceVariant = MutedInk,
        outline = Color(0xFFD9CEC6),
        error = ErrorRed,
    )
    MaterialTheme(
        colorScheme = colors,
        typography = Typography(
            displaySmall = TextStyle(fontFamily = FontFamily.SansSerif, fontWeight = FontWeight.ExtraBold, fontSize = 32.sp, lineHeight = 40.sp),
            headlineLarge = TextStyle(fontFamily = FontFamily.SansSerif, fontWeight = FontWeight.ExtraBold, fontSize = 28.sp, lineHeight = 36.sp),
            headlineSmall = TextStyle(fontFamily = FontFamily.SansSerif, fontWeight = FontWeight.Bold, fontSize = 22.sp, lineHeight = 30.sp),
            titleLarge = TextStyle(fontFamily = FontFamily.SansSerif, fontWeight = FontWeight.Bold, fontSize = 20.sp, lineHeight = 28.sp),
            titleMedium = TextStyle(fontFamily = FontFamily.SansSerif, fontWeight = FontWeight.Bold, fontSize = 16.sp, lineHeight = 24.sp),
            bodyLarge = TextStyle(fontFamily = FontFamily.SansSerif, fontWeight = FontWeight.Normal, fontSize = 16.sp, lineHeight = 25.sp),
            bodyMedium = TextStyle(fontFamily = FontFamily.SansSerif, fontWeight = FontWeight.Normal, fontSize = 14.sp, lineHeight = 22.sp),
            bodySmall = TextStyle(fontFamily = FontFamily.SansSerif, fontWeight = FontWeight.Normal, fontSize = 12.sp, lineHeight = 18.sp),
            labelLarge = TextStyle(fontFamily = FontFamily.SansSerif, fontWeight = FontWeight.Bold, fontSize = 14.sp, lineHeight = 20.sp),
            labelMedium = TextStyle(fontFamily = FontFamily.SansSerif, fontWeight = FontWeight.Medium, fontSize = 12.sp, lineHeight = 17.sp),
        ),
        shapes = Shapes(
            small = RoundedCornerShape(14.dp),
            medium = RoundedCornerShape(22.dp),
            large = RoundedCornerShape(28.dp),
            extraLarge = RoundedCornerShape(32.dp),
        ),
        content = content,
    )
}
