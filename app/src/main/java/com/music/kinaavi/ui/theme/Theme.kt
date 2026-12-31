package com.music.kinaavi.ui.theme

import android.app.Activity
import android.graphics.Typeface
import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.darkColorScheme
import androidx.compose.material3.lightColorScheme
import androidx.compose.material3.Typography
import androidx.compose.runtime.Composable
import androidx.compose.runtime.SideEffect
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalView
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.Font
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.core.view.WindowCompat
import com.music.kinaavi.R
import com.music.kinaavi.data.settings.AppBackgroundStyle
import com.music.kinaavi.data.settings.AppFont

val AccentRed = Color(0xFFFA2D48)

/**
 * Kinaavi Liquid Glass identity (owner): deep OLED glass surfaces, large
 * continuous corner radii, and the Apple-Music-style rose accent (#FA586A).
 * The accent is still overridable per cover/AI via [KinaaviTheme]'s accentSeed.
 */
private val DarkColors = darkColorScheme(
    primary = Color(0xFFFA586A),
    onPrimary = Color(0xFFFFFFFF),
    primaryContainer = Color(0xFFFA586A).copy(alpha = 0.14f),
    onPrimaryContainer = Color(0xFFFFD9DE),
    secondary = KinaaviAccentCyan,
    onSecondary = Color(0xFF04121A),
    secondaryContainer = KinaaviAccentCyan.copy(alpha = 0.12f),
    onSecondaryContainer = Color(0xFFBFF3FF),
    tertiary = KinaaviAccentViolet,
    onTertiary = Color(0xFF160B2E),
    tertiaryContainer = KinaaviAccentViolet.copy(alpha = 0.14f),
    onTertiaryContainer = Color(0xFFE7DEFF),
    background = KinaaviBackgroundDark,
    onBackground = KinaaviTextOnDark,
    surface = KinaaviSurfaceDark,
    onSurface = KinaaviTextOnDark,
    surfaceVariant = Color(0xFF1C212A),
    onSurfaceVariant = KinaaviTextMutedDark,
    surfaceTint = Color(0xFF22D3EE),
    outline = Color(0xFFFFFFFF).copy(alpha = 0.10f),
    outlineVariant = Color(0xFFFFFFFF).copy(alpha = 0.05f),
    scrim = Color(0xFF000000).copy(alpha = 0.65f),
    inverseSurface = Color(0xFFE6EAF2),
    inverseOnSurface = Color(0xFF0F1420),
    inversePrimary = Color(0xFFFF8A97),
    surfaceDim = Color(0xFF080A10),
    surfaceBright = Color(0xFF232A36),
    surfaceContainerLowest = Color(0xFF07090F),
    surfaceContainerLow = Color(0xFF0E121B),
    surfaceContainer = Color(0xFF141925),
    surfaceContainerHigh = Color(0xFF1D2431),
    surfaceContainerHighest = Color(0xFF28303F),
)

private val LightColors = lightColorScheme(
    primary = Color(0xFFE83E55),
    onPrimary = Color(0xFFFFFFFF),
    primaryContainer = Color(0xFFFA586A).copy(alpha = 0.14f),
    onPrimaryContainer = Color(0xFF5C0A18),
    secondary = Color(0xFF0891B2),
    onSecondary = Color(0xFFFFFFFF),
    secondaryContainer = KinaaviAccentCyan.copy(alpha = 0.16f),
    onSecondaryContainer = Color(0xFF06303A),
    tertiary = Color(0xFF7C3AED),
    onTertiary = Color(0xFFFFFFFF),
    tertiaryContainer = KinaaviAccentViolet.copy(alpha = 0.14f),
    onTertiaryContainer = Color(0xFF2A1257),
    background = KinaaviBackgroundLight,
    onBackground = KinaaviTextOnLight,
    surface = KinaaviSurfaceLight,
    onSurface = KinaaviTextOnLight,
    surfaceVariant = Color(0xFFEEF2F7),
    onSurfaceVariant = KinaaviTextMutedLight,
    surfaceTint = Color(0xFF0891B2),
    outline = Color(0xFF0F172A).copy(alpha = 0.10f),
    outlineVariant = Color(0xFF0F172A).copy(alpha = 0.05f),
    scrim = Color(0xFF000000).copy(alpha = 0.35f),
    inverseSurface = Color(0xFF11151F),
    inverseOnSurface = Color(0xFFF8FAFC),
    inversePrimary = Color(0xFFFFB3BD),
    surfaceDim = Color(0xFFE7EBF2),
    surfaceBright = Color(0xFFFFFFFF),
    surfaceContainerLowest = Color(0xFFFFFFFF),
    surfaceContainerLow = Color(0xFFF7F9FC),
    surfaceContainer = Color(0xFFF0F3F9),
    surfaceContainerHigh = Color(0xFFE7ECF4),
    surfaceContainerHighest = Color(0xFFDDE4EF),
)

private val KinaaviShapes = androidx.compose.material3.Shapes(
    extraSmall = androidx.compose.foundation.shape.RoundedCornerShape(10.dp),
    small = androidx.compose.foundation.shape.RoundedCornerShape(14.dp),
    medium = androidx.compose.foundation.shape.RoundedCornerShape(18.dp),
    large = androidx.compose.foundation.shape.RoundedCornerShape(26.dp),
    extraLarge = androidx.compose.foundation.shape.RoundedCornerShape(34.dp),
)

val OutfitDisplay = FontFamily(
    Font(R.font.outfit_regular, FontWeight.W400),
    Font(R.font.outfit_medium, FontWeight.W500),
    Font(R.font.outfit_semibold, FontWeight.W600),
    Font(R.font.outfit_bold, FontWeight.W700),
    Font(R.font.outfit_extrabold, FontWeight.W800),
)

private val KinaaviTypography = Typography(
    displayLarge = TextStyle(fontWeight = FontWeight.W800, fontSize = 34.sp, lineHeight = 40.sp, letterSpacing = (-0.6).sp),
    headlineLarge = TextStyle(fontWeight = FontWeight.W800, fontSize = 29.sp, lineHeight = 34.sp, letterSpacing = (-0.5).sp),
    headlineMedium = TextStyle(fontWeight = FontWeight.W700, fontSize = 23.sp, lineHeight = 28.sp, letterSpacing = (-0.35).sp),
    titleLarge = TextStyle(fontWeight = FontWeight.W700, fontSize = 20.sp, lineHeight = 25.sp, letterSpacing = (-0.25).sp),
    titleMedium = TextStyle(fontWeight = FontWeight.W600, fontSize = 16.sp, lineHeight = 21.sp, letterSpacing = 0.05.sp),
    bodyLarge = TextStyle(fontWeight = FontWeight.W400, fontSize = 16.sp, lineHeight = 23.sp, letterSpacing = 0.15.sp),
    bodyMedium = TextStyle(fontWeight = FontWeight.W400, fontSize = 14.sp, lineHeight = 20.sp, letterSpacing = 0.25.sp),
    labelMedium = TextStyle(fontWeight = FontWeight.W600, fontSize = 12.sp, letterSpacing = 0.3.sp),
    labelSmall = TextStyle(fontWeight = FontWeight.W600, fontSize = 11.sp, letterSpacing = 0.3.sp),
).withFamily(OutfitDisplay)

val SFProDisplayLegacy = FontFamily(
    Font(R.font.sf_pro_display_regular, FontWeight.W400),
    Font(R.font.sf_pro_display_medium, FontWeight.W500),
    Font(R.font.sf_pro_display_semibold, FontWeight.W600),
    Font(R.font.sf_pro_display_bold, FontWeight.W700),
    Font(R.font.sf_pro_display_heavy, FontWeight.W800),
)

private val LegacyTypography = Typography(
    displayLarge = TextStyle(fontWeight = FontWeight.W800, fontSize = 34.sp, letterSpacing = (-0.8).sp),
    headlineLarge = TextStyle(fontWeight = FontWeight.W800, fontSize = 30.sp, letterSpacing = (-0.7).sp),
    headlineMedium = TextStyle(fontWeight = FontWeight.W700, fontSize = 22.sp, letterSpacing = (-0.4).sp),
    titleLarge = TextStyle(fontWeight = FontWeight.W700, fontSize = 20.sp, letterSpacing = (-0.3).sp),
    titleMedium = TextStyle(fontWeight = FontWeight.W600, fontSize = 16.sp, letterSpacing = (-0.2).sp),
    bodyLarge = TextStyle(fontWeight = FontWeight.W400, fontSize = 16.sp),
    bodyMedium = TextStyle(fontWeight = FontWeight.W400, fontSize = 14.sp),
    labelMedium = TextStyle(fontWeight = FontWeight.W600, fontSize = 12.sp),
    labelSmall = TextStyle(fontWeight = FontWeight.W600, fontSize = 11.sp),
).withFamily(SFProDisplayLegacy)

private fun Typography.withFamily(family: FontFamily) = Typography(
    displayLarge = displayLarge.copy(fontFamily = family),
    displayMedium = displayMedium.copy(fontFamily = family),
    displaySmall = displaySmall.copy(fontFamily = family),
    headlineLarge = headlineLarge.copy(fontFamily = family),
    headlineMedium = headlineMedium.copy(fontFamily = family),
    headlineSmall = headlineSmall.copy(fontFamily = family),
    titleLarge = titleLarge.copy(fontFamily = family),
    titleMedium = titleMedium.copy(fontFamily = family),
    titleSmall = titleSmall.copy(fontFamily = family),
    bodyLarge = bodyLarge.copy(fontFamily = family),
    bodyMedium = bodyMedium.copy(fontFamily = family),
    bodySmall = bodySmall.copy(fontFamily = family),
    labelLarge = labelLarge.copy(fontFamily = family),
    labelMedium = labelMedium.copy(fontFamily = family),
    labelSmall = labelSmall.copy(fontFamily = family),
)

private fun Typography.scaledFor(
    family: FontFamily,
    letterAdjust: Float = 0f,
) = Typography(
    displayLarge = displayLarge.copy(fontFamily = family, letterSpacing = (displayLarge.letterSpacing.value + letterAdjust).sp),
    displayMedium = displayMedium.copy(fontFamily = family),
    displaySmall = displaySmall.copy(fontFamily = family),
    headlineLarge = headlineLarge.copy(fontFamily = family, letterSpacing = (headlineLarge.letterSpacing.value + letterAdjust).sp),
    headlineMedium = headlineMedium.copy(fontFamily = family),
    headlineSmall = headlineSmall.copy(fontFamily = family),
    titleLarge = titleLarge.copy(fontFamily = family),
    titleMedium = titleMedium.copy(fontFamily = family),
    titleSmall = titleSmall.copy(fontFamily = family),
    bodyLarge = bodyLarge.copy(fontFamily = family),
    bodyMedium = bodyMedium.copy(fontFamily = family),
    bodySmall = bodySmall.copy(fontFamily = family),
    labelLarge = labelLarge.copy(fontFamily = family),
    labelMedium = labelMedium.copy(fontFamily = family),
    labelSmall = labelSmall.copy(fontFamily = family),
)

private val EditorialSerifTypography = KinaaviTypography.scaledFor(FontFamily.Serif, letterAdjust = 0.35f)
private val GeometricSansTypography = KinaaviTypography.scaledFor(FontFamily.SansSerif, letterAdjust = 0.25f)
private val RoundedSoftTypography = KinaaviTypography.scaledFor(
    FontFamily(Typeface.create("sans-serif-medium", Typeface.NORMAL)),
    letterAdjust = 0.5f,
)
private val StudioMonoTypography = KinaaviTypography.scaledFor(FontFamily.Monospace, letterAdjust = (-0.3).sp.value)
private val CondensedDisplayTypography = KinaaviTypography.scaledFor(
    FontFamily(Typeface.create("sans-serif-condensed", Typeface.NORMAL)),
    letterAdjust = 0.1f,
)
private val LightAiryTypography = KinaaviTypography.scaledFor(
    FontFamily(Typeface.create("sans-serif-light", Typeface.NORMAL)),
    letterAdjust = 0.6f,
)
private val ClassicBoldTypography = KinaaviTypography.scaledFor(
    FontFamily(Typeface.create("sans-serif-black", Typeface.NORMAL)),
    letterAdjust = 0f,
)
private val ArtisticScriptTypography = KinaaviTypography.scaledFor(FontFamily.Cursive, letterAdjust = 0.4f)

fun backgroundPaletteFor(style: AppBackgroundStyle, darkTheme: Boolean): List<Color> = when (style) {
    AppBackgroundStyle.PRISM_AURORA -> if (darkTheme) {
        // Apple Music: flat true black, no gradient wash.
        listOf(Color(0xFF000000), Color(0xFF000000), Color(0xFF000000), Color(0xFF000000))
    } else {
        listOf(Color(0xFFFFFFFF), Color(0xFFFFFFFF), Color(0xFFFFFFFF))
    }
    AppBackgroundStyle.OBSIDIAN_GOLD -> if (darkTheme) {
        listOf(Color(0xFF100C08), Color(0xFF281B0D), Color(0xFF141118), Color(0xFF070709))
    } else {
        listOf(Color(0xFFFFF8EE), Color(0xFFF7EAD6), Color(0xFFF5F3EF))
    }
    AppBackgroundStyle.OCEAN_ABYSS -> if (darkTheme) {
        listOf(Color(0xFF040D1A), Color(0xFF08273E), Color(0xFF0D3642), Color(0xFF05080F))
    } else {
        listOf(Color(0xFFEBF7FC), Color(0xFFD2ECF8), Color(0xFFF2FAFD))
    }
    AppBackgroundStyle.CRIMSON_SUNSET -> if (darkTheme) {
        listOf(Color(0xFF190813), Color(0xFF3A1024), Color(0xFF230F29), Color(0xFF08050B))
    } else {
        listOf(Color(0xFFFFF0F3), Color(0xFFFCE0E8), Color(0xFFF8F4F9))
    }
    AppBackgroundStyle.EMERALD_MIST -> if (darkTheme) {
        listOf(Color(0xFF051410), Color(0xFF0C3126), Color(0xFF0B2228), Color(0xFF050A09))
    } else {
        listOf(Color(0xFFEDFBF5), Color(0xFFD5F3E6), Color(0xFFF4FBF8))
    }
    AppBackgroundStyle.ROSE_QUARTZ -> if (darkTheme) {
        listOf(Color(0xFF140B1A), Color(0xFF2B1638), Color(0xFF2E1729), Color(0xFF08060B))
    } else {
        listOf(Color(0xFFFAF0FC), Color(0xFFF0DDF5), Color(0xFFFCF7FD))
    }
    AppBackgroundStyle.ADAPTIVE,
    AppBackgroundStyle.CUSTOM_PHOTO -> if (darkTheme) {
        listOf(Color(0xFF0B0C14), Color(0xFF0B0C14))
    } else {
        listOf(Color(0xFFF1F5F9), Color(0xFFF1F5F9))
    }
}

@Composable
fun KinaaviTheme(
    darkTheme: Boolean = isSystemInDarkTheme(),
    font: AppFont = AppFont.DEFAULT,
    accentSeed: Color? = null,
    content: @Composable () -> Unit,
) {
    val baseScheme = if (darkTheme) DarkColors else LightColors
    val colorScheme = if (accentSeed != null) {
        val brightness = 0.299f * accentSeed.red + 0.587f * accentSeed.green + 0.114f * accentSeed.blue
        baseScheme.copy(
            primary = accentSeed,
            onPrimary = if (brightness > 0.55f) Color(0xFF0B0C14) else Color(0xFFFFFFFF),
            tertiary = accentSeed.copy(alpha = 0.82f),
        )
    } else {
        baseScheme
    }
    MaterialTheme(
        colorScheme = colorScheme,
        shapes = KinaaviShapes,
        typography = when (font) {
            // Liquid Glass default: Outfit display scale (KinaaviTypography).
            // The original SF Pro / Apple Music scale remains available as LEGACY.
            AppFont.DEFAULT -> KinaaviTypography
            AppFont.LEGACY -> LegacyTypography
            AppFont.EDITORIAL_SERIF -> EditorialSerifTypography
            AppFont.GEOMETRIC_SANS -> GeometricSansTypography
            AppFont.ROUNDED_SOFT -> RoundedSoftTypography
            AppFont.STUDIO_MONO -> StudioMonoTypography
            AppFont.CONDENSED_DISPLAY -> CondensedDisplayTypography
            AppFont.LIGHT_AIRY -> LightAiryTypography
            AppFont.CLASSIC_BOLD -> ClassicBoldTypography
            AppFont.ARTISTIC_SCRIPT -> ArtisticScriptTypography
        },
        content = content,
    )
}

@Composable
fun SystemBarIcons(dark: Boolean) {
    val view = LocalView.current
    if (view.isInEditMode) return
    val window = findWindow(view) ?: return
    SideEffect {
        WindowCompat.getInsetsController(window, view).apply {
            isAppearanceLightStatusBars = dark
            isAppearanceLightNavigationBars = dark
        }
    }
}
