package com.music.kinaavi.ui.theme

import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Shapes
import androidx.compose.material3.Typography
import androidx.compose.runtime.Composable
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.Font
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.music.kinaavi.R

/** Shapes — deep rounded corners, pill shapes, full-bleed artwork radii. */
val KinaaviShapesNew = Shapes(
    extraSmall = RoundedCornerShape(8.dp),
    small = RoundedCornerShape(12.dp),
    medium = RoundedCornerShape(16.dp),
    large = RoundedCornerShape(24.dp),
    extraLarge = RoundedCornerShape(32.dp),
)

val NewKinaaviDisplayFont = FontFamily(
    Font(R.font.outfit_regular, FontWeight.W400),
    Font(R.font.outfit_medium, FontWeight.W500),
    Font(R.font.outfit_semibold, FontWeight.W600),
    Font(R.font.outfit_bold, FontWeight.W700),
    Font(R.font.outfit_extrabold, FontWeight.W800),
)

val NewKinaaviTypography = Typography(
    displayLarge = TextStyle(fontWeight = FontWeight.W800, fontSize = 40.sp, lineHeight = 48.sp, letterSpacing = (-0.8).sp),
    headlineLarge = TextStyle(fontWeight = FontWeight.W800, fontSize = 32.sp, lineHeight = 40.sp, letterSpacing = (-0.6).sp),
    headlineMedium = TextStyle(fontWeight = FontWeight.W700, fontSize = 24.sp, lineHeight = 32.sp, letterSpacing = (-0.4).sp),
    titleLarge = TextStyle(fontWeight = FontWeight.W700, fontSize = 20.sp, lineHeight = 28.sp, letterSpacing = (-0.2).sp),
    titleMedium = TextStyle(fontWeight = FontWeight.W600, fontSize = 16.sp, lineHeight = 24.sp),
    bodyLarge = TextStyle(fontWeight = FontWeight.W400, fontSize = 16.sp, lineHeight = 24.sp),
    bodyMedium = TextStyle(fontWeight = FontWeight.W400, fontSize = 14.sp, lineHeight = 20.sp),
    labelLarge = TextStyle(fontWeight = FontWeight.W600, fontSize = 14.sp, letterSpacing = 0.1.sp),
    labelMedium = TextStyle(fontWeight = FontWeight.W600, fontSize = 12.sp, letterSpacing = 0.15.sp),
    labelSmall = TextStyle(fontWeight = FontWeight.W600, fontSize = 11.sp, letterSpacing = 0.2.sp),
)

/** Dark color scheme — true black OLED base with rich jewel accents. */
val NewKinaaviDarkColors = androidx.compose.material3.darkColorScheme(
    primary = KinaaviAccentCyan,
    onPrimary = Color(0xFF05070A),
    primaryContainer = KinaaviAccentCyan.copy(alpha = 0.12f),
    onPrimaryContainer = KinaaviAccentCyan,
    secondary = KinaaviAccentEmerald,
    onSecondary = Color(0xFF05070A),
    secondaryContainer = KinaaviAccentEmerald.copy(alpha = 0.12f),
    tertiary = KinaaviAccentViolet,
    onTertiary = Color(0xFF05070A),
    tertiaryContainer = KinaaviAccentViolet.copy(alpha = 0.12f),
    background = KinaaviBackgroundDark,
    onBackground = KinaaviTextOnDark,
    surface = KinaaviSurfaceDark,
    onSurface = KinaaviTextOnDark,
    surfaceVariant = Color(0xFF1C212A).copy(alpha = 0.6f),
    onSurfaceVariant = KinaaviTextMutedDark,
    outline = Color(0xFFFFFFFF).copy(alpha = 0.08f),
    outlineVariant = Color(0xFFFFFFFF).copy(alpha = 0.04f),
    scrim = Color(0xFF000000).copy(alpha = 0.6f),
    inverseSurface = Color(0xFFE2E8F0),
    inverseOnSurface = Color(0xFF0F172A),
    inversePrimary = Color(0xFF67E8F9),
    surfaceDim = Color(0xFF0A0C12),
    surfaceBright = Color(0xFF1C212A),
    surfaceContainerLowest = Color(0xFF0B0E16),
    surfaceContainerLow = Color(0xFF11151E),
    surfaceContainer = Color(0xFF161B22),
    surfaceContainerHigh = Color(0xFF1F2630),
    surfaceContainerHighest = Color(0xFF2A323E),
)

/** Light color scheme — clean paper with subtle glass. */
val NewKinaaviLightColors = androidx.compose.material3.lightColorScheme(
    primary = KinaaviAccentCyan,
    onPrimary = Color(0xFF05070A),
    primaryContainer = KinaaviAccentCyan.copy(alpha = 0.15f),
    onPrimaryContainer = Color(0xFF05070A),
    secondary = KinaaviAccentEmerald,
    onSecondary = Color(0xFF05070A),
    secondaryContainer = KinaaviAccentEmerald.copy(alpha = 0.15f),
    tertiary = KinaaviAccentViolet,
    onTertiary = Color(0xFF05070A),
    tertiaryContainer = KinaaviAccentViolet.copy(alpha = 0.15f),
    background = KinaaviBackgroundLight,
    onBackground = KinaaviTextOnLight,
    surface = KinaaviSurfaceLight,
    onSurface = KinaaviTextOnLight,
    surfaceVariant = Color(0xFFF1F5F9),
    onSurfaceVariant = KinaaviTextMutedLight,
    outline = Color(0xFF000000).copy(alpha = 0.06f),
    outlineVariant = Color(0xFF000000).copy(alpha = 0.03f),
    scrim = Color(0xFF000000).copy(alpha = 0.3f),
    inverseSurface = Color(0xFF0F172A),
    inverseOnSurface = Color(0xFFFFFFFF),
    inversePrimary = KinaaviAccentCyan,
    surfaceDim = Color(0xFFF1F5F9),
    surfaceBright = Color(0xFFFFFFFF),
    surfaceContainerLowest = Color(0xFFFFFFFF),
    surfaceContainerLow = Color(0xFFF8FAFC),
    surfaceContainer = Color(0xFFF1F5F9),
    surfaceContainerHigh = Color(0xFFE2E8F0),
    surfaceContainerHighest = Color(0xFFCBD5E1),
)

/**
 * Application theming entry point for the Liquid Glass identity.
 *
 * Wraps content in MaterialTheme using the new jewel-tone color schemes and
 * Outfit typography. Existing apps can migrate to this by replacing
 * [com.music.kinaavi.ui.theme.KinaaviTheme] call sites or by merging the
 * color scheme into Theme.kt's KinaaviTheme().
 */
@Composable
fun KinaaviNewTheme(
    darkTheme: Boolean = true,
    content: @Composable () -> Unit,
) {
    val colorScheme = if (darkTheme) NewKinaaviDarkColors else NewKinaaviLightColors
    MaterialTheme(
        colorScheme = colorScheme,
        typography = NewKinaaviTypography,
        shapes = KinaaviShapesNew,
        content = content,
    )
}
