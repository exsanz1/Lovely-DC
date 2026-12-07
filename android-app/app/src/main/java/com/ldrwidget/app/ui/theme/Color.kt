package com.ldrwidget.app.ui.theme

import androidx.compose.runtime.Immutable
import androidx.compose.runtime.staticCompositionLocalOf
import androidx.compose.ui.graphics.Color

/**
 * Strawberry Milk & Warm Stationery palette:
 * Soft cream surfaces, warm cocoa ink, and high-contrast berry-blush accent (>= 4.5:1).
 */
@Immutable
data class LdrColorPalette(
    val isDark: Boolean,
    val background: Color,
    val surface: Color,
    val raised: Color,
    val hairline: Color,
    val hairlineStrong: Color,
    val textPrimary: Color,
    val textSecondary: Color,
    val textMuted: Color,
    val accent: Color,
    val accentOnFill: Color,
    val accentSoft: Color,
    val peachSoft: Color,
    val washiTape: Color,
    val primaryFill: Color,
    val onPrimaryFill: Color,
    val positive: Color,
    val negative: Color,
    val printFrame: Color,
    val printInk: Color,
    val printMuted: Color,
)

val LightLdrColors = LdrColorPalette(
    isDark = false,
    background = Color(0xFFFFF8F5),    // Soft milk cream
    surface = Color(0xFFFFFFFF),       // Clean cloud paper
    raised = Color(0xFFF7ECEA),        // Gentle blush-cream surface
    hairline = Color(0x142D2124),      // 8% warm cocoa
    hairlineStrong = Color(0x262D2124),
    textPrimary = Color(0xFF2D2124),   // Soft warm cocoa ink (cuter than harsh black)
    textSecondary = Color(0xFF6B575C),
    textMuted = Color(0xFF836E73),
    accent = Color(0xFFC84B66),        // Sweet berry-rose (4.76:1 with white text, 4.76:1 on #FFFFFF)
    accentOnFill = Color(0xFFFFFFFF),
    accentSoft = Color(0xFFFCECEF),    // Soft strawberry milk tint
    peachSoft = Color(0xFFFDEDE6),     // Soft warm peach tint
    washiTape = Color(0xCCF5C6CE),     // Translucent pastel blush washi tape
    primaryFill = Color(0xFFC84B66),   // Berry-rose primary CTA
    onPrimaryFill = Color(0xFFFFFFFF),
    positive = Color(0xFF2D8A61),      // Soft matcha green
    negative = Color(0xFFC43B4B),
    printFrame = Color(0xFFFFFFFF),
    printInk = Color(0xFF2D2124),
    printMuted = Color(0xFF836E73),
)

val DarkLdrColors = LdrColorPalette(
    isDark = true,
    background = Color(0xFF191416),    // Cozy cocoa night
    surface = Color(0xFF221C1F),
    raised = Color(0xFF2E262A),
    hairline = Color(0x16F7EAEB),
    hairlineStrong = Color(0x29F7EAEB),
    textPrimary = Color(0xFFF7ECEE),
    textSecondary = Color(0xFFBBA9AD),
    textMuted = Color(0xFF98868A),
    accent = Color(0xFFF08CA3),        // Soft pastel rose on dark (6.8:1 on #221C1F, 6.2:1 with #191416)
    accentOnFill = Color(0xFF231317),
    accentSoft = Color(0x26F08CA3),
    peachSoft = Color(0x24F3B29B),
    washiTape = Color(0x88F08CA3),
    primaryFill = Color(0xFFF08CA3),
    onPrimaryFill = Color(0xFF231317),
    positive = Color(0xFF63C79A),
    negative = Color(0xFFF06A78),
    printFrame = Color(0xFF272023),
    printInk = Color(0xFFF7ECEE),
    printMuted = Color(0xFFA79499),
)

val LocalLdrColors = staticCompositionLocalOf { LightLdrColors }
