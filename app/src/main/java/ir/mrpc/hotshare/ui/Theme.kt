package ir.mrpc.hotshare.ui

import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Typography
import androidx.compose.material3.darkColorScheme
import androidx.compose.material3.lightColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.Immutable
import androidx.compose.runtime.compositionLocalOf
import androidx.compose.runtime.remember
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.platform.LocalLayoutDirection
import androidx.compose.ui.unit.LayoutDirection
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.Font
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.sp
import ir.mrpc.hotshare.R
import ir.mrpc.hotshare.core.Prefs
import ir.mrpc.hotshare.core.Strings

// One flat palette: white cards on light grey with a single strong blue, like file-sharing apps people already know.
val Cyan = Color(0xFF1B7CF6)      // the brand blue
val Violet = Color(0xFF6C6CF5)
val Pink = Color(0xFFEE5D92)
val Mint = Color(0xFF12B76A)
val Amber = Color(0xFFF79009)
val Rose = Color(0xFFF04438)

@Immutable
class HsColors(
    val dark: Boolean,
    val bg: Color,
    val bg2: Color,
    val card: Color,
    val cardStroke: Color,
    val text: Color,
    val sub: Color,
    val brand: Brush
)

val LocalHs = compositionLocalOf<HsColors> { error("no theme") }
val LocalStrings = compositionLocalOf { Strings(true) }

private val Vazir = FontFamily(
    Font(R.font.vazirmatn_regular, FontWeight.Normal),
    Font(R.font.vazirmatn_medium, FontWeight.Medium),
    Font(R.font.vazirmatn_bold, FontWeight.Bold),
    Font(R.font.vazirmatn_bold, FontWeight.ExtraBold),
    Font(R.font.vazirmatn_bold, FontWeight.SemiBold)
)

private fun typo(f: FontFamily) = Typography().let { t ->
    fun s(x: TextStyle) = x.copy(fontFamily = f)
    Typography(
        displayLarge = s(t.displayLarge), displayMedium = s(t.displayMedium), displaySmall = s(t.displaySmall),
        headlineLarge = s(t.headlineLarge), headlineMedium = s(t.headlineMedium), headlineSmall = s(t.headlineSmall),
        titleLarge = s(t.titleLarge.copy(fontSize = 22.sp)), titleMedium = s(t.titleMedium), titleSmall = s(t.titleSmall),
        bodyLarge = s(t.bodyLarge), bodyMedium = s(t.bodyMedium), bodySmall = s(t.bodySmall),
        labelLarge = s(t.labelLarge), labelMedium = s(t.labelMedium), labelSmall = s(t.labelSmall)
    )
}

@Composable
fun HotShareTheme(content: @Composable () -> Unit) {
    // Persian is the default; the user can switch to English from the menu.
    val fa = Prefs.lang == "fa"
    val dark = when (Prefs.theme) {
        "dark" -> true
        "light" -> false
        else -> isSystemInDarkTheme()
    }
    val hs = remember(dark) {
        if (dark) HsColors(
            true, Color(0xFF0F1115), Color(0xFF191C22), Color(0xFF191C22), Color(0xFF272B33),
            Color(0xFFECEEF2), Color(0xFF8D94A0), SolidColor(Cyan)
        ) else HsColors(
            false, Color(0xFFF4F5F7), Color.White, Color.White, Color(0xFFE7E9ED),
            Color(0xFF1A1D23), Color(0xFF7D838D), SolidColor(Cyan)
        )
    }
    val scheme = if (dark) darkColorScheme(primary = Cyan, secondary = Cyan, background = hs.bg, surface = hs.bg2, onBackground = hs.text, onSurface = hs.text)
    else lightColorScheme(primary = Cyan, secondary = Cyan, background = hs.bg, surface = Color.White, onBackground = hs.text, onSurface = hs.text)
    val strings = remember(fa) { Strings(fa) }
    CompositionLocalProvider(
        LocalHs provides hs,
        LocalStrings provides strings,
        LocalLayoutDirection provides (if (fa) LayoutDirection.Rtl else LayoutDirection.Ltr)
    ) {
        MaterialTheme(colorScheme = scheme, typography = typo(if (fa) Vazir else FontFamily.Default), content = content)
    }
}

/** Text-safe variants of the status colours (the bright ones are unreadable on the light theme). */
val HsColors.okText: Color get() = if (dark) Mint else Color(0xFF047857)
val HsColors.warnText: Color get() = if (dark) Amber else Color(0xFFB45309)
val HsColors.errText: Color get() = if (dark) Rose else Color(0xFFBE123C)
