package com.gongmu.app.ui.theme

import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Shapes
import androidx.compose.material3.Typography
import androidx.compose.material3.lightColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.Font
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.gongmu.app.R
import com.gongmu.app.data.Catalog

object GM {
    val Ink = Color(0xFF171816)
    val Ink2 = Color(0xFF25261F)
    val Ink3 = Color(0xFF35362E)
    val Paper = Color(0xFFF5F1E8)
    val PaperDeep = Color(0xFFECE5D7)
    val Card = Color(0xFFFFFCF6)
    val Coral = Color(0xFFF25A36)
    val CoralDark = Color(0xFFC84322)
    val CoralSoft = Color(0xFFFFE6DC)
    val Lime = Color(0xFFD9F878)
    val LimeSoft = Color(0xFFEDFFC6)
    val Gold = Color(0xFFE5B45C)
    val Muted = Color(0xFF746F64)
    val MutedOnDark = Color(0xFFB7B2A5)
    val Line = Color(0xFFE1DACC)
    val Success = Color(0xFF2C7C55)
    val SuccessSoft = Color(0xFFE3F2E8)
    val Blue = Color(0xFF3F7EB8)
    val Pink = Color(0xFFFF4D9D)
    val Danger = Color(0xFFB93D2C)
    val White = Color(0xFFFFFEFA)
}

val DisplayFont = FontFamily(
    Font(R.font.noto_serif_sc_bold, FontWeight.Normal),
    Font(R.font.noto_serif_sc_bold, FontWeight.Bold),
)
val NumericFont = FontFamily(Font(R.font.bebas_neue, FontWeight.Normal))
val BodyFont = FontFamily.Default

private val GongmuTypography = Typography(
    displayLarge = TextStyle(
        fontFamily = DisplayFont,
        fontWeight = FontWeight.Bold,
        fontSize = 44.sp,
        lineHeight = 53.sp,
        letterSpacing = 0.2.sp,
    ),
    displayMedium = TextStyle(
        fontFamily = DisplayFont,
        fontWeight = FontWeight.Bold,
        fontSize = 38.sp,
        lineHeight = 46.sp,
    ),
    displaySmall = TextStyle(
        fontFamily = DisplayFont,
        fontWeight = FontWeight.Bold,
        fontSize = 32.sp,
        lineHeight = 40.sp,
    ),
    headlineLarge = TextStyle(
        fontFamily = DisplayFont,
        fontWeight = FontWeight.Bold,
        fontSize = 30.sp,
        lineHeight = 38.sp,
    ),
    headlineMedium = TextStyle(
        fontFamily = DisplayFont,
        fontWeight = FontWeight.Bold,
        fontSize = 25.sp,
        lineHeight = 33.sp,
    ),
    headlineSmall = TextStyle(
        fontFamily = DisplayFont,
        fontWeight = FontWeight.Bold,
        fontSize = 21.sp,
        lineHeight = 28.sp,
    ),
    titleLarge = TextStyle(
        fontFamily = BodyFont,
        fontWeight = FontWeight.Bold,
        fontSize = 20.sp,
        lineHeight = 27.sp,
    ),
    titleMedium = TextStyle(
        fontFamily = BodyFont,
        fontWeight = FontWeight.Bold,
        fontSize = 16.sp,
        lineHeight = 24.sp,
    ),
    titleSmall = TextStyle(
        fontFamily = BodyFont,
        fontWeight = FontWeight.Bold,
        fontSize = 14.sp,
        lineHeight = 20.sp,
    ),
    bodyLarge = TextStyle(
        fontFamily = BodyFont,
        fontWeight = FontWeight.Normal,
        fontSize = 16.sp,
        lineHeight = 27.sp,
    ),
    bodyMedium = TextStyle(
        fontFamily = BodyFont,
        fontWeight = FontWeight.Normal,
        fontSize = 14.sp,
        lineHeight = 23.sp,
    ),
    bodySmall = TextStyle(
        fontFamily = BodyFont,
        fontWeight = FontWeight.Normal,
        fontSize = 12.sp,
        lineHeight = 19.sp,
    ),
    labelLarge = TextStyle(
        fontFamily = BodyFont,
        fontWeight = FontWeight.Bold,
        fontSize = 14.sp,
        lineHeight = 20.sp,
    ),
    labelMedium = TextStyle(
        fontFamily = BodyFont,
        fontWeight = FontWeight.Bold,
        fontSize = 12.sp,
        lineHeight = 18.sp,
    ),
    labelSmall = TextStyle(
        fontFamily = BodyFont,
        fontWeight = FontWeight.Bold,
        fontSize = 11.sp,
        lineHeight = 16.sp,
        letterSpacing = 0.4.sp,
    ),
)

val GongmuShapes = Shapes(
    extraSmall = RoundedCornerShape(8.dp),
    small = RoundedCornerShape(12.dp),
    medium = RoundedCornerShape(18.dp),
    large = RoundedCornerShape(24.dp),
    extraLarge = RoundedCornerShape(30.dp),
)

private val GongmuColorScheme = lightColorScheme(
    primary = GM.Coral,
    onPrimary = Color.White,
    primaryContainer = GM.CoralSoft,
    onPrimaryContainer = GM.CoralDark,
    secondary = GM.Lime,
    onSecondary = GM.Ink,
    secondaryContainer = GM.LimeSoft,
    onSecondaryContainer = GM.Ink,
    tertiary = GM.Gold,
    onTertiary = GM.Ink,
    background = GM.Paper,
    onBackground = GM.Ink,
    surface = GM.Card,
    onSurface = GM.Ink,
    surfaceVariant = GM.PaperDeep,
    onSurfaceVariant = GM.Muted,
    outline = GM.Line,
    outlineVariant = GM.Line,
    error = GM.Danger,
    onError = Color.White,
)

fun parseHexColor(hex: String, fallback: Color = GM.Coral): Color =
    try {
        Color(android.graphics.Color.parseColor(hex))
    } catch (_: Exception) {
        fallback
    }

fun accentForCover(key: String): Color = parseHexColor(Catalog.cover(key).accentHex)

@Composable
fun GongmuTheme(content: @Composable () -> Unit) {
    MaterialTheme(
        colorScheme = GongmuColorScheme,
        typography = GongmuTypography,
        shapes = GongmuShapes,
        content = content,
    )
}
