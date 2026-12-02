package com.example.m_nirog.ui.design

import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Shapes
import androidx.compose.material3.Typography
import androidx.compose.material3.lightColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp

object NirogTokens {
    val Primary = Color(0xFF0F766E)
    val PrimaryDeep = Color(0xFF0A5C56)
    val TealLight = Color(0xFF14B8A6)
    val MintSurface = Color(0xFFE6F4F1)
    val HeroMint = Color(0xFFF3FAF8)
    val Background = Color(0xFFF6FAF9)
    val CardBorder = Color(0xFFD5E7E3)
    val DeepText = Color(0xFF12312E)
    val SecondaryText = Color(0xFF55696A)
    val MutedCard = Color(0xFFF1F5F4)
    val Marigold = Color(0xFFF59E0B)
    val MarigoldContainer = Color(0xFFFEF3C7)
    val Success = Color(0xFF16A34A)
    val SuccessContainer = Color(0xFFDCFCE7)
    val Warning = Color(0xFFD97706)
    val WarningContainer = Color(0xFFFEF3C7)
    val Urgent = Color(0xFFDC2626)
    val UrgentDeep = Color(0xFFB91C1C)
    val UrgentContainer = Color(0xFFFEE2E2)
    val KhaltiPrimary = Color(0xFF5C2D91)
    val KhaltiBright = Color(0xFF7038B0)
    val DialogSurface = Color.White
    val CardRadius = 20.dp
    val DialogRadius = 18.dp
    val InputRadius = 14.dp
    val BannerRadius = 14.dp
    val SmallRadius = 12.dp
    val ButtonMinHeight = 50.dp
    val SecondaryButtonMinHeight = 48.dp
    val CardPadding = 16.dp
}

private val NirogColors = lightColorScheme(
    primary = NirogTokens.Primary,
    onPrimary = Color.White,
    primaryContainer = NirogTokens.MintSurface,
    onPrimaryContainer = NirogTokens.DeepText,
    secondary = NirogTokens.TealLight,
    onSecondary = Color.White,
    secondaryContainer = NirogTokens.MintSurface,
    onSecondaryContainer = NirogTokens.DeepText,
    tertiary = NirogTokens.Marigold,
    onTertiary = NirogTokens.DeepText,
    tertiaryContainer = NirogTokens.MarigoldContainer,
    onTertiaryContainer = NirogTokens.DeepText,
    background = NirogTokens.Background,
    onBackground = NirogTokens.DeepText,
    surface = Color.White,
    onSurface = NirogTokens.DeepText,
    surfaceVariant = NirogTokens.MintSurface,
    onSurfaceVariant = NirogTokens.SecondaryText,
    outline = Color(0xFFC1D8D3),
    outlineVariant = NirogTokens.CardBorder,
    error = NirogTokens.Urgent,
    onError = Color.White,
    errorContainer = NirogTokens.UrgentContainer,
    onErrorContainer = Color(0xFF7F1D1D),
)

private val NirogTypography = Typography(
    headlineSmall = TextStyle(
        fontWeight = FontWeight.Bold,
        fontSize = 24.sp,
        lineHeight = 30.sp,
    ),
    titleLarge = TextStyle(
        fontWeight = FontWeight.Bold,
        fontSize = 20.sp,
        lineHeight = 26.sp,
    ),
    titleMedium = TextStyle(
        fontWeight = FontWeight.SemiBold,
        fontSize = 17.sp,
        lineHeight = 23.sp,
    ),
    titleSmall = TextStyle(
        fontWeight = FontWeight.SemiBold,
        fontSize = 14.sp,
        lineHeight = 20.sp,
    ),
    bodyLarge = TextStyle(
        fontWeight = FontWeight.Normal,
        fontSize = 16.sp,
        lineHeight = 23.sp,
    ),
    bodyMedium = TextStyle(
        fontWeight = FontWeight.Normal,
        fontSize = 14.sp,
        lineHeight = 20.sp,
    ),
    bodySmall = TextStyle(
        fontWeight = FontWeight.Normal,
        fontSize = 12.sp,
        lineHeight = 16.sp,
    ),
    labelLarge = TextStyle(
        fontWeight = FontWeight.SemiBold,
        fontSize = 14.sp,
        lineHeight = 20.sp,
    ),
    labelMedium = TextStyle(
        fontWeight = FontWeight.SemiBold,
        fontSize = 12.sp,
        lineHeight = 16.sp,
    ),
)

private val NirogShapes = Shapes(
    small = RoundedCornerShape(NirogTokens.SmallRadius),
    medium = RoundedCornerShape(NirogTokens.DialogRadius),
    large = RoundedCornerShape(NirogTokens.CardRadius),
    extraLarge = RoundedCornerShape(24.dp),
)

@Composable
fun NirogTheme(content: @Composable () -> Unit) {
    MaterialTheme(
        colorScheme = NirogColors,
        typography = NirogTypography,
        shapes = NirogShapes,
        content = content,
    )
}
