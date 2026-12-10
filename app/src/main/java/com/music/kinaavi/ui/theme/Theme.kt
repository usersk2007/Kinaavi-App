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
import androidx.core.view.WindowCompat
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.Font
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.music.kinaavi.R
import com.music.kinaavi.data.settings.AppBackgroundStyle
import com.music.kinaavi.data.settings.AppFont

val AccentRed = Color(0xFFFA2D48)

/**
 * The Kinaavi Aurora Glass identity (0.10.0): deep-ink glass slate, glacier
 * cyan primary, indigo secondary and warm amber tertiary. A cool, translucent
 * look built for the liquid-glass surfaces — deliberately unrelated to the
 * violet Prism scheme before it and to the mint-teal scheme the app shipped
 * under its previous names with.
 */
private val DarkColors = darkColorScheme(
    primary = Color(0xFF5EE7FF),
    onPrimary = Color(0xFF04222E),
    secondary = Color(0xFF8B7CFF),
    onSecondary = Color(0xFF150C38),
    tertiary = Color(0xFFFFB35C),
    onTertiary = Color(0xFF331A00),
    background = Color(0xFF05080F),
    onBackground = Color(0xFFEAF6FF),
    surface = Color(0xFF0A111E),
    onSurface = Color(0xFFEAF6FF),
    surfaceVariant = Color(0xFF142238),
    onSurfaceVariant = Color(0xFF9DB4D0),
    outline = Color(0xFF24384F),
)

private val LightColors = lightColorScheme(
    primary = Color(0xFF0073C7),
    onPrimary = Color.White,
    secondary = Color(0xFF5B45E0),
    onSecondary = Color.White,
    tertiary = Color(0xFF9A6200),
    onTertiary = Color.White,
    background = Color(0xFFEFF6FF),
    onBackground = Color(0xFF0A1B2E),
    surface = Color.White,
    onSurface = Color(0xFF0A1B2E),
    surfaceVariant = Color(0xFFDCEBFA),
    onSurfaceVariant = Color(0xFF46617E),
    outline = Color(0xFFB9D2E8),
)

/**
 * The liquid-glass shape scale: rounder at every step than Material's
 * defaults, so cards, sheets and menus read as poured glass rather than
 * cut panels. Applied app-wide through [KinaaviTheme]; components that set
 * their own shape keep it.
 */
private val KinaaviShapes = androidx.compose.material3.Shapes(
    extraSmall = androidx.compose.foundation.shape.RoundedCornerShape(8.dp),
    small = androidx.compose.foundation.shape.RoundedCornerShape(12.dp),
    medium = androidx.compose.foundation.shape.RoundedCornerShape(20.dp),
    large = androidx.compose.foundation.shape.RoundedCornerShape(28.dp),
    extraLarge = androidx.compose.foundation.shape.RoundedCornerShape(36.dp),
)

/**
 * SF Pro Display, the face Apple Music itself is set in, drawn one weight
 * lighter than it is asked for.
 *
 * Measured against Apple Music's own screens, every weight here came out a
 * cut heavier than the same text there: its titles are Semibold where these
 * asked for Bold, its metadata Medium where these asked for Semibold. The
 * shift is made once, in the family, so it reaches the type scale and every
 * weight set in place alike and keeps the steps between them: Heavy draws
 * Bold, Bold draws Semibold, Semibold draws Medium, Medium draws Regular.
 * Regular stays Regular — no lighter cut is bundled, and Apple's body text is
 * Regular too. A FontWeight in this app therefore names the step it sits at in
 * the scale, not the cut it draws.
 *
 * Compose synthesises nothing, so a weight outside these falls back to the
 * nearest one listed.
 */
val SFProDisplay = FontFamily(
    Font(R.font.sf_pro_display_regular, FontWeight.W400),
    Font(R.font.sf_pro_display_regular, FontWeight.W500),
    Font(R.font.sf_pro_display_medium, FontWeight.W600),
    Font(R.font.sf_pro_display_semibold, FontWeight.W700),
    Font(R.font.sf_pro_display_bold, FontWeight.W800),
)

/*
 * Letter spacing measured off Apple Music's own screens: the spacing the
 * bundled Display cut needs, at the weight it draws, to set a line to the
 * width Apple sets it. Apple sets text under 20pt in SF Pro Text, which is
 * spaced looser than Display, so the small sizes open up — about +0.25 to
 * +0.4 at 12 to 14 — and the spacing closes as the size grows, to just under
 * nothing for semibold titles at 18 to 24. The large titles had nothing to
 * measure against and follow the same trend.
 */
private val KinaaviTypography = Typography(
    displayLarge = TextStyle(fontWeight = FontWeight.W800, fontSize = 34.sp, letterSpacing = (-0.7).sp),
    headlineLarge = TextStyle(fontWeight = FontWeight.W800, fontSize = 30.sp, letterSpacing = (-0.55).sp),
    headlineMedium = TextStyle(fontWeight = FontWeight.W700, fontSize = 22.sp, letterSpacing = (-0.35).sp),
    titleLarge = TextStyle(fontWeight = FontWeight.W700, fontSize = 20.sp, letterSpacing = (-0.25).sp),
    titleMedium = TextStyle(fontWeight = FontWeight.W600, fontSize = 16.sp, letterSpacing = 0.05.sp),
    bodyLarge = TextStyle(fontWeight = FontWeight.W400, fontSize = 16.sp, letterSpacing = 0.15.sp),
    bodyMedium = TextStyle(fontWeight = FontWeight.W400, fontSize = 14.sp, letterSpacing = 0.25.sp),
    labelMedium = TextStyle(fontWeight = FontWeight.W600, fontSize = 12.sp, letterSpacing = 0.25.sp),
    labelSmall = TextStyle(fontWeight = FontWeight.W600, fontSize = 11.sp, letterSpacing = 0.3.sp),
).withFamily(SFProDisplay)

/**
 * SF Pro Display as the app first shipped it, before [SFProDisplay] moved every
 * weight a cut lighter: each weight draws its own cut, Heavy included. Kept for
 * [AppFont.LEGACY].
 */
val SFProDisplayLegacy = FontFamily(
    Font(R.font.sf_pro_display_regular, FontWeight.W400),
    Font(R.font.sf_pro_display_medium, FontWeight.W500),
    Font(R.font.sf_pro_display_semibold, FontWeight.W600),
    Font(R.font.sf_pro_display_bold, FontWeight.W700),
    Font(R.font.sf_pro_display_heavy, FontWeight.W800),
)

// Heavy, tight typography — the original scale [AppFont.LEGACY] restores.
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

/** Applies [family] to every style in the scale, so nothing is left on Roboto. */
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
        listOf(Color(0xFF05080F), Color(0xFF0A1E33), Color(0xFF0E2A44), Color(0xFF04070C))
    } else {
        listOf(Color(0xFFEFF6FF), Color(0xFFD9ECFF), Color(0xFFE3F2FF))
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
        listOf(Color(0xFF05080F), Color(0xFF05080F))
    } else {
        listOf(Color(0xFFEFF6FF), Color(0xFFEFF6FF))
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
            onPrimary = if (brightness > 0.55f) Color(0xFF04222E) else Color.White,
            tertiary = accentSeed.copy(alpha = 0.82f),
        )
    } else {
        baseScheme
    }
    MaterialTheme(
        colorScheme = colorScheme,
        shapes = KinaaviShapes,
        typography = when (font) {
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

/**
 * Draws the status and navigation bar glyphs dark or light.
 *
 * `enableEdgeToEdge()` decides this from the *system* dark-mode setting, which
 * is the wrong input the moment the in-app theme disagrees with it: Light theme
 * on a phone in dark mode left white icons on a white bar, invisible. The bars
 * have to follow the content the app is actually painting. The player supplies
 * its own stable light-icon value and paints contrast behind it; every other
 * surface follows the theme. Hence a parameter rather than reading it here.
 */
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

