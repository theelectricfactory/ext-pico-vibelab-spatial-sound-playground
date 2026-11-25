package com.pico.theelectricfactory.vibelab.theme

import androidx.compose.runtime.Composable
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.ExperimentalTextApi
import androidx.compose.ui.text.font.Font
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontVariation
import androidx.compose.ui.text.font.FontWeight
import com.pico.spatial.ui.design.PicoTheme
import com.pico.spatial.ui.design.Typography
import com.pico.spatial.ui.design.systemColorScheme
import com.pico.theelectricfactory.vibelab.R
import com.pico.theelectricfactory.vibelab.content.AppLanguage
import com.pico.theelectricfactory.vibelab.content.Language

private val OnestFontFamily = variableFontFamily(R.font.onest)

/** Geist — body and button text in the design (OFL, see licenses/Geist-OFL.txt). */
internal val GeistFontFamily = variableFontFamily(R.font.geist)

/** Geist Mono — captions and numbers in the design (OFL, see licenses/Geist-OFL.txt). */
internal val GeistMonoFontFamily = variableFontFamily(R.font.geist_mono)

/**
 * Noto Sans SC — every UI text when the app is in Chinese (OFL, see licenses/NotoSansSC-OFL.txt).
 * Cut down to the app's own characters, weights 400–700: a Chinese character added to the strings
 * must also be added to this font, or it falls back to the system font.
 */
internal val NotoSansScFontFamily = variableFontFamily(R.font.noto_sans_sc)

/**
 * The typeface for UI text: [latin] in English; Noto Sans SC in Chinese, because Onest and Geist
 * have no Chinese glyphs and per-glyph fallback would mix in whatever font the system has.
 * Reads [AppLanguage.current], so text re-renders in the new face when the language changes.
 */
@Composable
internal fun uiFontFamily(latin: FontFamily): FontFamily =
    if (AppLanguage.current == Language.Chinese) NotoSansScFontFamily else latin

/** Every weight of a variable font, so `fontWeight` picks the right instance. */
private fun variableFontFamily(resId: Int) =
    FontFamily(
        weightVariant(resId, FontWeight.Thin, 100),
        weightVariant(resId, FontWeight.ExtraLight, 200),
        weightVariant(resId, FontWeight.Light, 300),
        weightVariant(resId, FontWeight.Normal, 400),
        weightVariant(resId, FontWeight.Medium, 500),
        weightVariant(resId, FontWeight.SemiBold, 600),
        weightVariant(resId, FontWeight.Bold, 700),
        weightVariant(resId, FontWeight.ExtraBold, 800),
        weightVariant(resId, FontWeight.Black, 900),
    )

@OptIn(ExperimentalTextApi::class)
private fun weightVariant(resId: Int, weight: FontWeight, wght: Int): Font =
    Font(
        resId = resId,
        weight = weight,
        variationSettings = FontVariation.Settings(FontVariation.weight(wght)),
    )

/**
 * The app theme: the design's dark palette over the system scheme, and Onest as the typeface
 * (Noto Sans SC while the app is in Chinese — see [uiFontFamily]).
 *
 * All 16 roles are written out on purpose. Design values override the roles they map to; the rest
 * forward the system's adaptive value (`role = system.role`) so nothing is left implicit. Colors
 * with no matching role (panel surfaces, the pill button) are named tokens in `PanelStyle.kt`.
 */
@Composable
fun VibeLabTheme(content: @Composable () -> Unit) {
    val system = systemColorScheme(LocalContext.current)
    val designColors =
        system.copy(
            fillPrimary = system.fillPrimary,
            fillSecondary = system.fillSecondary,
            fillTertiary = system.fillTertiary,
            fillLight = system.fillLight,
            labelPrimaryLight = system.labelPrimaryLight,
            labelPrimary = Color(0xFFF4F4F5), // titles and card titles
            labelSecondary = Color(0xFFA1A1AA), // body and card text
            labelTertiary = Color(0xFF7A7A82), // card numbers, hint
            labelQuaternary = system.labelQuaternary,
            lightenHover = system.lightenHover,
            lightenPressed = system.lightenPressed,
            error = system.error,
            alert = system.alert,
            passable = system.passable,
            interaction = system.interaction,
            dividerLine = Color(0x14FFFFFF), // panel and card borders
        )
    PicoTheme(
        colorScheme = designColors,
        typography = PicoTheme.typography.withFontFamily(uiFontFamily(OnestFontFamily)),
        content = content,
    )
}

private fun Typography.withFontFamily(fontFamily: FontFamily): Typography =
    copy(
        bodyLarge = bodyLarge.copy(fontFamily = fontFamily),
        bodyLargeMultiline = bodyLargeMultiline.copy(fontFamily = fontFamily),
        bodyMedium = bodyMedium.copy(fontFamily = fontFamily),
        bodyMediumMultiline = bodyMediumMultiline.copy(fontFamily = fontFamily),
        bodySmall = bodySmall.copy(fontFamily = fontFamily),
        bodyTiny = bodyTiny.copy(fontFamily = fontFamily),
        displayLarge = displayLarge.copy(fontFamily = fontFamily),
        displayMedium = displayMedium.copy(fontFamily = fontFamily),
        displaySmall = displaySmall.copy(fontFamily = fontFamily),
        headlineLarge = headlineLarge.copy(fontFamily = fontFamily),
        headlineMedium = headlineMedium.copy(fontFamily = fontFamily),
        headlineSmall = headlineSmall.copy(fontFamily = fontFamily),
        labelLarge = labelLarge.copy(fontFamily = fontFamily),
        labelMedium = labelMedium.copy(fontFamily = fontFamily),
        labelSmall = labelSmall.copy(fontFamily = fontFamily),
        titleLarge = titleLarge.copy(fontFamily = fontFamily),
        titleMedium = titleMedium.copy(fontFamily = fontFamily),
        titleSmall = titleSmall.copy(fontFamily = fontFamily),
    )
