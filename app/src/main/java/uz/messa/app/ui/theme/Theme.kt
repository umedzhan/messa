package uz.messa.app.ui.theme

import android.os.Build
import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.ColorScheme
import androidx.compose.material3.MaterialExpressiveTheme
import androidx.compose.material3.MotionScheme
import androidx.compose.material3.Shapes
import androidx.compose.material3.Typography
import androidx.compose.material3.dynamicDarkColorScheme
import androidx.compose.material3.dynamicLightColorScheme
import androidx.compose.material3.lightColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.remember
import androidx.compose.runtime.staticCompositionLocalOf
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.Font
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontVariation
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import com.materialkolor.dynamiccolor.ColorSpec
import com.materialkolor.hct.Hct
import com.materialkolor.scheme.DynamicScheme
import com.materialkolor.scheme.SchemeExpressive
import com.materialkolor.scheme.SchemeFidelity
import com.materialkolor.scheme.SchemeTonalSpot
import com.materialkolor.scheme.SchemeVibrant
import uz.messa.app.R
import uz.messa.app.data.Palette
import uz.messa.app.data.Settings
import uz.messa.app.data.ThemeMode

val LocalSettings = staticCompositionLocalOf { Settings() }

/** 2025 spetsifikatsiyasi (M3 Expressive) bo'yicha urug' rangdan sxema. */
fun seedScheme(seed: Int, dark: Boolean, palette: Palette, contrast: Double): ColorScheme {
    val hct = Hct.fromInt(seed)
    val spec = ColorSpec.SpecVersion.SPEC_2025
    val p = DynamicScheme.Platform.PHONE
    val s: DynamicScheme = when (palette) {
        Palette.Expressive -> SchemeExpressive(hct, dark, contrast, spec, p)
        Palette.Vibrant -> SchemeVibrant(hct, dark, contrast, spec, p)
        Palette.TonalSpot -> SchemeTonalSpot(hct, dark, contrast, spec, p)
        Palette.Fidelity -> SchemeFidelity(hct, dark, contrast)
    }
    return lightColorScheme(
        primary = Color(s.primary), onPrimary = Color(s.onPrimary), primaryContainer = Color(s.primaryContainer), onPrimaryContainer = Color(s.onPrimaryContainer),
        inversePrimary = Color(s.inversePrimary), secondary = Color(s.secondary), onSecondary = Color(s.onSecondary),
        secondaryContainer = Color(s.secondaryContainer), onSecondaryContainer = Color(s.onSecondaryContainer),
        tertiary = Color(s.tertiary), onTertiary = Color(s.onTertiary), tertiaryContainer = Color(s.tertiaryContainer), onTertiaryContainer = Color(s.onTertiaryContainer),
        background = Color(s.background), onBackground = Color(s.onBackground), surface = Color(s.surface), onSurface = Color(s.onSurface),
        surfaceVariant = Color(s.surfaceVariant), onSurfaceVariant = Color(s.onSurfaceVariant), surfaceTint = Color(s.surfaceTint),
        inverseSurface = Color(s.inverseSurface), inverseOnSurface = Color(s.inverseOnSurface), error = Color(s.error), onError = Color(s.onError),
        errorContainer = Color(s.errorContainer), onErrorContainer = Color(s.onErrorContainer), outline = Color(s.outline), outlineVariant = Color(s.outlineVariant),
        scrim = Color(s.scrim), surfaceBright = Color(s.surfaceBright), surfaceDim = Color(s.surfaceDim), surfaceContainer = Color(s.surfaceContainer),
        surfaceContainerHigh = Color(s.surfaceContainerHigh), surfaceContainerHighest = Color(s.surfaceContainerHighest),
        surfaceContainerLow = Color(s.surfaceContainerLow), surfaceContainerLowest = Color(s.surfaceContainerLowest),
        primaryFixed = Color(s.primaryFixed), primaryFixedDim = Color(s.primaryFixedDim), onPrimaryFixed = Color(s.onPrimaryFixed), onPrimaryFixedVariant = Color(s.onPrimaryFixedVariant),
        secondaryFixed = Color(s.secondaryFixed), secondaryFixedDim = Color(s.secondaryFixedDim), onSecondaryFixed = Color(s.onSecondaryFixed), onSecondaryFixedVariant = Color(s.onSecondaryFixedVariant),
        tertiaryFixed = Color(s.tertiaryFixed), tertiaryFixedDim = Color(s.tertiaryFixedDim), onTertiaryFixed = Color(s.onTertiaryFixed), onTertiaryFixedVariant = Color(s.onTertiaryFixedVariant),
    )
}

/** Google Sans Flex: wght + ROND o'qlari bilan. */
private fun flex(round: Float): FontFamily {
    val r = round.toInt()
    return FontFamily(
        listOf(400, 500, 600, 700, 800).map { w ->
            Font(
                R.font.google_sans_flex, FontWeight(w),
                variationSettings = FontVariation.Settings(FontVariation.weight(w), FontVariation.Setting("ROND", r.toFloat())),
            )
        },
    )
}

private fun typography(f: FontFamily): Typography {
    val b = Typography()
    fun TextStyle.x() = copy(fontFamily = f)
    fun TextStyle.e(w: Int = 700) = copy(fontFamily = f, fontWeight = FontWeight(w))
    return Typography(
        displayLarge = b.displayLarge.x(), displayMedium = b.displayMedium.x(), displaySmall = b.displaySmall.x(),
        headlineLarge = b.headlineLarge.x(), headlineMedium = b.headlineMedium.x(), headlineSmall = b.headlineSmall.x(),
        titleLarge = b.titleLarge.x(), titleMedium = b.titleMedium.x(), titleSmall = b.titleSmall.x(),
        bodyLarge = b.bodyLarge.x(), bodyMedium = b.bodyMedium.x(), bodySmall = b.bodySmall.x(),
        labelLarge = b.labelLarge.x(), labelMedium = b.labelMedium.x(), labelSmall = b.labelSmall.x(),
        displayLargeEmphasized = b.displayLargeEmphasized.e(800), displayMediumEmphasized = b.displayMediumEmphasized.e(800), displaySmallEmphasized = b.displaySmallEmphasized.e(800),
        headlineLargeEmphasized = b.headlineLargeEmphasized.e(800), headlineMediumEmphasized = b.headlineMediumEmphasized.e(), headlineSmallEmphasized = b.headlineSmallEmphasized.e(),
        titleLargeEmphasized = b.titleLargeEmphasized.e(), titleMediumEmphasized = b.titleMediumEmphasized.e(), titleSmallEmphasized = b.titleSmallEmphasized.e(),
        bodyLargeEmphasized = b.bodyLargeEmphasized.e(600), bodyMediumEmphasized = b.bodyMediumEmphasized.e(600), bodySmallEmphasized = b.bodySmallEmphasized.e(600),
        labelLargeEmphasized = b.labelLargeEmphasized.e(), labelMediumEmphasized = b.labelMediumEmphasized.e(), labelSmallEmphasized = b.labelSmallEmphasized.e(),
    )
}

@Composable
fun MessaTheme(settings: Settings, content: @Composable () -> Unit) {
    val context = LocalContext.current
    val dark = when (settings.themeMode) { ThemeMode.System -> isSystemInDarkTheme(); ThemeMode.Dark -> true; ThemeMode.Light -> false }
    val colors = remember(settings.dynamicColor, settings.seed, settings.palette, settings.contrast, dark, context) {
        if (settings.dynamicColor && Build.VERSION.SDK_INT >= 31) {
            if (dark) dynamicDarkColorScheme(context) else dynamicLightColorScheme(context)
        } else seedScheme(settings.seed, dark, settings.palette, settings.contrast.toDouble())
    }
    val type = remember(settings.roundFont) { typography(flex(settings.roundFont)) }
    val shapes = remember { Shapes(medium = RoundedCornerShape(16.dp), large = RoundedCornerShape(20.dp)) }
    CompositionLocalProvider(LocalSettings provides settings) {
        MaterialExpressiveTheme(
            colorScheme = colors, typography = type, shapes = shapes,
            motionScheme = if (settings.expressiveMotion) MotionScheme.expressive() else MotionScheme.standard(),
            content = content,
        )
    }
}

/** Rasm yo'q avatar va ismlar uchun mavzuga mos juftliklar. */
@Composable
fun accentPair(id: Long): Pair<Color, Color> {
    val c = androidx.compose.material3.MaterialTheme.colorScheme
    return when ((id % 5 + 5).toInt() % 5) {
        0 -> c.primaryContainer to c.onPrimaryContainer
        1 -> c.secondaryContainer to c.onSecondaryContainer
        2 -> c.tertiaryContainer to c.onTertiaryContainer
        3 -> c.primaryFixedDim to c.onPrimaryFixed
        else -> c.tertiaryFixedDim to c.onTertiaryFixed
    }
}

@Composable
fun accentText(id: Long): Color {
    val c = androidx.compose.material3.MaterialTheme.colorScheme
    return when ((id % 4 + 4).toInt() % 4) { 0 -> c.primary; 1 -> c.tertiary; 2 -> c.secondary; else -> c.error }
}
