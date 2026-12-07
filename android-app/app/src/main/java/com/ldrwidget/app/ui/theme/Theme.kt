package com.ldrwidget.app.ui.theme

import androidx.compose.animation.core.CubicBezierEasing
import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Typography
import androidx.compose.material3.darkColorScheme
import androidx.compose.material3.lightColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.ReadOnlyComposable
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp

object LdrSpacing {
    val xs = 4.dp
    val sm = 8.dp
    val md = 12.dp
    val lg = 16.dp
    val xl = 20.dp
    val xxl = 24.dp
    val section = 32.dp
}

object LdrRadius {
    val tag = 8.dp
    val chip = 12.dp
    val control = 14.dp
    val card = 20.dp
    val innerPhoto = 8.dp // Nested inside 20dp Polaroid card with 12dp paper padding (20 - 12 = 8)
}

object LdrMotion {
    val easeOut = CubicBezierEasing(0.22f, 1f, 0.36f, 1f)
    const val FAST_MS = 150
    const val MEDIUM_MS = 200
    const val ENTER_MS = 360
}

object LdrType {
    val displaySerif = TextStyle(
        fontFamily = FontFamily.Serif,
        fontSize = 28.sp,
        lineHeight = 34.sp,
        fontWeight = FontWeight.Normal,
        letterSpacing = (-0.3).sp,
    )

    val headerSerif = TextStyle(
        fontFamily = FontFamily.Serif,
        fontSize = 22.sp,
        lineHeight = 28.sp,
        fontWeight = FontWeight.Normal,
    )

    val sectionTitle = TextStyle(
        fontFamily = FontFamily.SansSerif,
        fontSize = 15.sp,
        lineHeight = 20.sp,
        fontWeight = FontWeight.Medium,
    )

    val body = TextStyle(
        fontFamily = FontFamily.SansSerif,
        fontSize = 14.sp,
        lineHeight = 20.sp,
        fontWeight = FontWeight.Normal,
    )

    val secondary = TextStyle(
        fontFamily = FontFamily.SansSerif,
        fontSize = 13.sp,
        lineHeight = 18.sp,
        fontWeight = FontWeight.Normal,
    )

    val metaMono = TextStyle(
        fontFamily = FontFamily.Monospace,
        fontSize = 12.sp,
        lineHeight = 16.sp,
        fontWeight = FontWeight.Normal,
        fontFeatureSettings = "tnum",
    )

    val codeDisplay = TextStyle(
        fontFamily = FontFamily.Monospace,
        fontSize = 32.sp,
        lineHeight = 40.sp,
        fontWeight = FontWeight.Medium,
        letterSpacing = 6.sp,
        fontFeatureSettings = "tnum",
    )
}

private val AppTypography = Typography(
    headlineMedium = LdrType.displaySerif,
    titleLarge = LdrType.headerSerif,
    titleMedium = LdrType.sectionTitle,
    bodyLarge = TextStyle(
        fontFamily = FontFamily.SansSerif,
        fontSize = 15.sp,
        lineHeight = 22.sp,
        fontWeight = FontWeight.Normal,
    ),
    bodyMedium = LdrType.secondary,
    labelLarge = TextStyle(
        fontFamily = FontFamily.SansSerif,
        fontSize = 14.sp,
        lineHeight = 20.sp,
        fontWeight = FontWeight.Medium,
    ),
    labelMedium = LdrType.metaMono,
)

private fun LdrColorPalette.toMaterialColorScheme() = if (isDark) {
    darkColorScheme(
        primary = primaryFill,
        onPrimary = onPrimaryFill,
        primaryContainer = raised,
        onPrimaryContainer = textPrimary,
        secondary = accent,
        onSecondary = accentOnFill,
        secondaryContainer = accentSoft,
        onSecondaryContainer = textPrimary,
        background = background,
        onBackground = textPrimary,
        surface = surface,
        onSurface = textPrimary,
        surfaceVariant = raised,
        onSurfaceVariant = textSecondary,
        outline = hairlineStrong,
        outlineVariant = hairline,
        error = negative,
        onError = Color(0xFFFDFBF7),
    )
} else {
    lightColorScheme(
        primary = primaryFill,
        onPrimary = onPrimaryFill,
        primaryContainer = raised,
        onPrimaryContainer = textPrimary,
        secondary = accent,
        onSecondary = accentOnFill,
        secondaryContainer = accentSoft,
        onSecondaryContainer = textPrimary,
        background = background,
        onBackground = textPrimary,
        surface = surface,
        onSurface = textPrimary,
        surfaceVariant = raised,
        onSurfaceVariant = textSecondary,
        outline = hairlineStrong,
        outlineVariant = hairline,
        error = negative,
        onError = Color(0xFFFDFBF7),
    )
}

object LdrTheme {
    val colors: LdrColorPalette
        @Composable
        @ReadOnlyComposable
        get() = LocalLdrColors.current
}

@Composable
fun LdrCoupleTheme(
    darkTheme: Boolean = isSystemInDarkTheme(),
    content: @Composable () -> Unit,
) {
    val palette = if (darkTheme) DarkLdrColors else LightLdrColors
    CompositionLocalProvider(LocalLdrColors provides palette) {
        MaterialTheme(
            colorScheme = palette.toMaterialColorScheme(),
            typography = AppTypography,
            content = content,
        )
    }
}
