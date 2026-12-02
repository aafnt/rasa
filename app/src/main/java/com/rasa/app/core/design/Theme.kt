package com.rasa.app.core.design

import android.content.Context
import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalLayoutDirection
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.Font
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.LayoutDirection
import com.rasa.app.data.ThemeMode

/** کاهش انیمیشن: اگر درست باشد همه انیمیشن‌ها فوری انجام می‌شوند */
val LocalReduceMotion = compositionLocalOf { false }

/** رنگ‌های تکمیلی خارج از Material: گرادیان‌ها و کارت‌های شیشه‌ای */
data class RasaExtraColors(
    val isDark: Boolean,
    val backgroundBrush: Brush,
    val headerBrush: Brush,
    val glass: Color,
    val glassBorder: Color,
    val success: Color,
    val warning: Color,
    val danger: Color
)

val LocalRasaColors = staticCompositionLocalOf<RasaExtraColors> { error("RasaTheme not provided") }

private val LightScheme = lightColorScheme(
    primary = Color(0xFF6C4DF6), onPrimary = Color.White,
    primaryContainer = Color(0xFFE7E0FF), onPrimaryContainer = Color(0xFF2A1A7A),
    secondary = Color(0xFF12A594), onSecondary = Color.White,
    secondaryContainer = Color(0xFFCFF5EE), onSecondaryContainer = Color(0xFF00433A),
    tertiary = Color(0xFFF08A24), onTertiary = Color.White,
    tertiaryContainer = Color(0xFFFFE6CC), onTertiaryContainer = Color(0xFF5A3000),
    background = Color(0xFFFAF8FF), onBackground = Color(0xFF1B1A2E),
    surface = Color(0xFFFFFFFF), onSurface = Color(0xFF1B1A2E),
    surfaceVariant = Color(0xFFF0EDFA), onSurfaceVariant = Color(0xFF5B5873),
    outline = Color(0xFFB9B5D0), outlineVariant = Color(0xFFE2DFF0),
    error = Color(0xFFD64550)
)

private val DarkScheme = darkColorScheme(
    primary = Color(0xFFA996FF), onPrimary = Color(0xFF1D1050),
    primaryContainer = Color(0xFF3A2D8F), onPrimaryContainer = Color(0xFFE7E0FF),
    secondary = Color(0xFF4FDCC8), onSecondary = Color(0xFF00382F),
    secondaryContainer = Color(0xFF0F5A4F), onSecondaryContainer = Color(0xFFCFF5EE),
    tertiary = Color(0xFFFFB066), onTertiary = Color(0xFF4A2800),
    tertiaryContainer = Color(0xFF6B3B00), onTertiaryContainer = Color(0xFFFFE6CC),
    background = Color(0xFF10142A), onBackground = Color(0xFFE9E7F7),
    surface = Color(0xFF1A1F3A), onSurface = Color(0xFFE9E7F7),
    surfaceVariant = Color(0xFF262C4D), onSurfaceVariant = Color(0xFFB7B4D1),
    outline = Color(0xFF6E6C92), outlineVariant = Color(0xFF343A5E),
    error = Color(0xFFFF7A85)
)

private val LightExtra = RasaExtraColors(
    isDark = false,
    backgroundBrush = Brush.verticalGradient(listOf(Color(0xFFF3EEFF), Color(0xFFFAF8FF), Color(0xFFEFFBF8))),
    headerBrush = Brush.linearGradient(listOf(Color(0xFF7B5CFF), Color(0xFF4F8CF6), Color(0xFF12A594))),
    glass = Color(0xCCFFFFFF), glassBorder = Color(0x33FFFFFF),
    success = Color(0xFF1FA971), warning = Color(0xFFF08A24), danger = Color(0xFFD64550)
)

private val DarkExtra = RasaExtraColors(
    isDark = true,
    backgroundBrush = Brush.verticalGradient(listOf(Color(0xFF151A38), Color(0xFF10142A), Color(0xFF0D1A24))),
    headerBrush = Brush.linearGradient(listOf(Color(0xFF4A37B8), Color(0xFF2D5DB8), Color(0xFF0E7C70))),
    glass = Color(0x331FD8C0).copy(alpha = 0.10f), glassBorder = Color(0x33FFFFFF),
    success = Color(0xFF4ADE9C), warning = Color(0xFFFFB066), danger = Color(0xFFFF7A85)
)

/** بارگذاری Vazirmatn از assets؛ اگر فایل‌ها نباشند فونت پیش‌فرض سیستم استفاده می‌شود */
fun loadFontFamily(context: Context): FontFamily {
    return try {
        val files = context.assets.list("fonts")?.toSet().orEmpty()
        fun f(name: String, w: FontWeight): Font? =
            if (name in files) Font("fonts/$name", context.assets, w) else null
        val fonts = listOfNotNull(
            f("Vazirmatn-Regular.ttf", FontWeight.Normal),
            f("Vazirmatn-Medium.ttf", FontWeight.Medium),
            f("Vazirmatn-Bold.ttf", FontWeight.Bold)
        )
        if (fonts.isEmpty()) FontFamily.Default else FontFamily(fonts)
    } catch (e: Exception) {
        FontFamily.Default
    }
}

private fun TextStyle.fa(ff: FontFamily) = copy(fontFamily = ff)

private fun rasaTypography(ff: FontFamily): Typography {
    val t = Typography()
    return Typography(
        displayLarge = t.displayLarge.fa(ff), displayMedium = t.displayMedium.fa(ff), displaySmall = t.displaySmall.fa(ff),
        headlineLarge = t.headlineLarge.fa(ff), headlineMedium = t.headlineMedium.fa(ff), headlineSmall = t.headlineSmall.fa(ff),
        titleLarge = t.titleLarge.fa(ff).copy(fontWeight = FontWeight.Bold),
        titleMedium = t.titleMedium.fa(ff).copy(fontWeight = FontWeight.Medium),
        titleSmall = t.titleSmall.fa(ff).copy(fontWeight = FontWeight.Medium),
        bodyLarge = t.bodyLarge.fa(ff), bodyMedium = t.bodyMedium.fa(ff), bodySmall = t.bodySmall.fa(ff),
        labelLarge = t.labelLarge.fa(ff), labelMedium = t.labelMedium.fa(ff), labelSmall = t.labelSmall.fa(ff)
    )
}

@Composable
fun RasaTheme(mode: ThemeMode, reduceMotion: Boolean, content: @Composable () -> Unit) {
    val dark = when (mode) {
        ThemeMode.SYSTEM -> isSystemInDarkTheme()
        ThemeMode.LIGHT -> false
        ThemeMode.DARK -> true
    }
    val context = LocalContext.current
    val fontFamily = remember { loadFontFamily(context) }
    CompositionLocalProvider(
        LocalRasaColors provides (if (dark) DarkExtra else LightExtra),
        LocalReduceMotion provides reduceMotion,
        LocalLayoutDirection provides LayoutDirection.Rtl
    ) {
        MaterialTheme(
            colorScheme = if (dark) DarkScheme else LightScheme,
            typography = rasaTypography(fontFamily),
            content = content
        )
    }
}

/** رنگ‌های پیشنهادی برای عادت‌ها، شاخص‌ها، دسته‌ها و علت‌ها (انتخاب با کاربر است؛ هیچ مورد پیش‌فرضی ساخته نمی‌شود) */
object RasaPalette {
    val colors: List<Int> = listOf(
        0xFF7B5CFF, 0xFF4F8CF6, 0xFF12A594, 0xFF1FA971, 0xFFF08A24, 0xFFE8576B,
        0xFFB84FD6, 0xFF2BB3D6, 0xFFE3B21B, 0xFF8A6E5A, 0xFF5C6BC0, 0xFF26A69A
    ).map { it.toInt() }

    fun pastel(argb: Int, dark: Boolean): Color {
        val c = Color(argb)
        return if (dark) c.copy(alpha = 0.22f) else c.copy(alpha = 0.14f)
    }
}
