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
 * Apple Music identity (owner): true-black dark / white light surfaces,
 * Apple Music red accent (#FA586A), system grays. SF Pro typography below.
 */
private val DarkColors = darkColorScheme(
    primary = Color(0xFFFA586A),
    onPrimary = Color(0xFFFFFFFF),
    secondary = Color(0xFF86868B),
    onSecondary = Color(0xFFFFFFFF),
    tertiary = Color(0xFFFC3C44),
    onTertiary = Color(0xFFFFFFFF),
    background = Color(0xFF000000),
    onBackground = Color(0xFFFFFFFF),
    surface = Color(0xFF1C1C1E),
    onSurface = Color(0xFFFFFFFF),
    surfaceVariant = Color(0xFF2C2C2E),
    onSurfaceVariant = Color(0xFFAEAEB2),
    outline = Color(0xFF38383A),
)

private val LightColors = lightColorScheme(
    primary = Color(0xFFFA586A),
    onPrimary = Color(0xFFFFFFFF),
    secondary = Color(0xFF86868B),
    onSecondary = Color(0xFFFFFFFF),
    tertiary = Color(0xFFFC3C44),
    onTertiary = Color(0xFFFFFFFF),
    background = Color(0xFFFFFFFF),
    onBackground = Color(0xFF1D1D1F),
    surface = Color(0xFFFFFFFF),
    onSurface = Color(0xFF1D1D1F),
    surfaceVariant = Color(0xFFF5F5F7),
    onSurfaceVariant = Color(0xFF6E6E73),
    outline = Color(0xFFD2D2D7),
)

private val KinaaviShapes = androidx.compose.material3.Shapes(
    extraSmall = androidx.compose.foundation.shape.RoundedCornerShape(6.dp),
    small = androidx.compose.foundation.shape.RoundedCornerShape(10.dp),
    medium = androidx.compose.foundation.shape.RoundedCornerShape(12.dp),
    large = androidx.compose.foundation.shape.RoundedCornerShape(16.dp),
    extraLarge = androidx.compose.foundation.shape.RoundedCornerShape(20.dp),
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
            // Owner: Apple Music typography preserved — SF Pro Display is the
            // default face (sizes/tracking match Apple's scales in LegacyTypography).
            AppFont.DEFAULT -> LegacyTypography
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
