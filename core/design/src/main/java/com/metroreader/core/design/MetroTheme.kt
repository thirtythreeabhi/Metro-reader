package com.metroreader.core.design

import android.app.Activity
import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Typography
import androidx.compose.material3.darkColorScheme
import androidx.compose.material3.lightColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.Immutable
import androidx.compose.runtime.SideEffect
import androidx.compose.runtime.staticCompositionLocalOf
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalView
import androidx.compose.ui.text.SpanStyle
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.Font
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.sp
import androidx.core.view.WindowCompat
import com.metroreader.core.highlight.TokenType

enum class ReaderThemeMode(val displayName: String) {
    SYSTEM("Follow System"),
    DARK("Dark"),
    OLED("OLED Black"),
    LIGHT("Light"),
    SEPIA("Sepia")
}

@Immutable
data class ReaderPalette(
    val isDark: Boolean,
    val background: Color,
    val surface: Color,
    val surfaceElevated: Color,
    val border: Color,
    val borderSubtle: Color,
    val text: Color,
    val textMuted: Color,
    val gutterBackground: Color,
    val gutterText: Color,
    val gutterActiveLineBg: Color,
    val readingRulerBg: Color,
    val indentGuide: Color,
    val occurrenceHighlight: Color,
    val searchMatchHighlight: Color,
    val accent: Color,
    val accentMuted: Color,
    val danger: Color,
    val keyword: SpanStyle,
    val type: SpanStyle,
    val string: SpanStyle,
    val comment: SpanStyle,
    val number: SpanStyle,
    val annotation: SpanStyle,
    val operator: SpanStyle
) {
    fun styleFor(tokenType: TokenType): SpanStyle = when (tokenType) {
        TokenType.KEYWORD -> keyword
        TokenType.TYPE -> type
        TokenType.STRING -> string
        TokenType.COMMENT -> comment
        TokenType.NUMBER -> number
        TokenType.ANNOTATION -> annotation
        TokenType.OPERATOR -> operator
    }
}

val DarkPalette = ReaderPalette(
    isDark = true,
    background = Color(0xFF0D1117),
    surface = Color(0xFF161B22),
    surfaceElevated = Color(0xFF21262D),
    border = Color(0xFF30363D),
    borderSubtle = Color(0xFF232931),
    text = Color(0xFFE6EDF3),
    textMuted = Color(0xFF8B949E),
    gutterBackground = Color(0xFF0F141A),
    gutterText = Color(0xFF6E7681),
    gutterActiveLineBg = Color(0xFF1C232D),
    readingRulerBg = Color(0x1858A6FF),
    indentGuide = Color(0x248B949E),
    occurrenceHighlight = Color(0x40FFD54F),
    searchMatchHighlight = Color(0x66FF9800),
    accent = Color(0xFF58A6FF),
    accentMuted = Color(0x2458A6FF),
    danger = Color(0xFFF85149),
    keyword = SpanStyle(color = Color(0xFFFF7B72), fontWeight = FontWeight.SemiBold),
    type = SpanStyle(color = Color(0xFF79C0FF), fontWeight = FontWeight.Medium),
    string = SpanStyle(color = Color(0xFFA5D6FF)),
    comment = SpanStyle(color = Color(0xFF8B949E), fontStyle = FontStyle.Italic),
    number = SpanStyle(color = Color(0xFFD2A8FF)),
    annotation = SpanStyle(color = Color(0xFFFFA657), fontStyle = FontStyle.Italic),
    operator = SpanStyle(color = Color(0xFF9ECBFF))
)

val OledPalette = DarkPalette.copy(
    background = Color(0xFF000000),
    surface = Color(0xFF0B0D11),
    surfaceElevated = Color(0xFF151820),
    border = Color(0xFF242832),
    borderSubtle = Color(0xFF1A1D24),
    gutterBackground = Color(0xFF000000),
    gutterActiveLineBg = Color(0xFF141820)
)

val LightPalette = ReaderPalette(
    isDark = false,
    background = Color(0xFFF8FAFC),
    surface = Color(0xFFFFFFFF),
    surfaceElevated = Color(0xFFF1F5F9),
    border = Color(0xFFCBD5E1),
    borderSubtle = Color(0xFFE2E8F0),
    text = Color(0xFF0F172A),
    textMuted = Color(0xFF64748B),
    gutterBackground = Color(0xFFF1F5F9),
    gutterText = Color(0xFF64748B),
    gutterActiveLineBg = Color(0xFFE2E8F0),
    readingRulerBg = Color(0x142563EB),
    indentGuide = Color(0x2664748B),
    occurrenceHighlight = Color(0x4DFFEB3B),
    searchMatchHighlight = Color(0x66FFB300),
    accent = Color(0xFF2563EB),
    accentMuted = Color(0x1A2563EB),
    danger = Color(0xFFDC2626),
    keyword = SpanStyle(color = Color(0xFFCF222E), fontWeight = FontWeight.SemiBold),
    type = SpanStyle(color = Color(0xFF0550AE), fontWeight = FontWeight.Medium),
    string = SpanStyle(color = Color(0xFF0A3069)),
    comment = SpanStyle(color = Color(0xFF57606A), fontStyle = FontStyle.Italic),
    number = SpanStyle(color = Color(0xFF8250DF)),
    annotation = SpanStyle(color = Color(0xFF953800), fontStyle = FontStyle.Italic),
    operator = SpanStyle(color = Color(0xFF24292F))
)

val SepiaPalette = ReaderPalette(
    isDark = false,
    background = Color(0xFFF6F1E3),
    surface = Color(0xFFEFE7D3),
    surfaceElevated = Color(0xFFE5DAC0),
    border = Color(0xFFCBBFA1),
    borderSubtle = Color(0xFFDDD2B8),
    text = Color(0xFF2C2318),
    textMuted = Color(0xFF625442),
    gutterBackground = Color(0xFFEDE4CF),
    gutterText = Color(0xFF6B5D4D),
    gutterActiveLineBg = Color(0xFFDFD3B6),
    readingRulerBg = Color(0x188C510A),
    indentGuide = Color(0x285E503F),
    occurrenceHighlight = Color(0x4DE6B800),
    searchMatchHighlight = Color(0x66D97706),
    accent = Color(0xFF9A5009),
    accentMuted = Color(0x1E9A5009),
    danger = Color(0xFFB91C1C),
    keyword = SpanStyle(color = Color(0xFFA62626), fontWeight = FontWeight.SemiBold),
    type = SpanStyle(color = Color(0xFF1F5480), fontWeight = FontWeight.Medium),
    string = SpanStyle(color = Color(0xFF2E5E2E)),
    comment = SpanStyle(color = Color(0xFF6B5D4D), fontStyle = FontStyle.Italic),
    number = SpanStyle(color = Color(0xFF6E3B8C)),
    annotation = SpanStyle(color = Color(0xFF8C4A08), fontStyle = FontStyle.Italic),
    operator = SpanStyle(color = Color(0xFF423626))
)

val LocalReaderPalette = staticCompositionLocalOf { DarkPalette }

val CodeFontFamily = FontFamily(
    Font(R.font.jetbrains_mono_regular, FontWeight.Normal, FontStyle.Normal),
    Font(R.font.jetbrains_mono_medium, FontWeight.Medium, FontStyle.Normal),
    Font(R.font.jetbrains_mono_bold, FontWeight.Bold, FontStyle.Normal),
    Font(R.font.jetbrains_mono_bold, FontWeight.SemiBold, FontStyle.Normal),
    Font(R.font.jetbrains_mono_italic, FontWeight.Normal, FontStyle.Italic)
)

private val MetroTypography = Typography(
    headlineSmall = TextStyle(fontSize = 22.sp, fontWeight = FontWeight.Bold, letterSpacing = (-0.3).sp),
    titleLarge = TextStyle(fontSize = 19.sp, fontWeight = FontWeight.SemiBold, letterSpacing = (-0.2).sp),
    titleMedium = TextStyle(fontSize = 16.sp, fontWeight = FontWeight.SemiBold),
    titleSmall = TextStyle(fontSize = 13.sp, fontWeight = FontWeight.SemiBold, letterSpacing = 0.2.sp),
    bodyMedium = TextStyle(fontSize = 14.sp, lineHeight = 20.sp),
    bodySmall = TextStyle(fontSize = 12.sp, lineHeight = 16.sp),
    labelMedium = TextStyle(fontSize = 12.sp, fontWeight = FontWeight.Medium),
    labelSmall = TextStyle(fontSize = 11.sp, fontWeight = FontWeight.Medium)
)

@Composable
fun MetroReaderTheme(
    mode: ReaderThemeMode = ReaderThemeMode.DARK,
    content: @Composable () -> Unit
) {
    val systemDark = isSystemInDarkTheme()
    val effectiveMode = if (mode == ReaderThemeMode.SYSTEM) {
        if (systemDark) ReaderThemeMode.DARK else ReaderThemeMode.LIGHT
    } else {
        mode
    }

    val palette = when (effectiveMode) {
        ReaderThemeMode.DARK, ReaderThemeMode.SYSTEM -> DarkPalette
        ReaderThemeMode.OLED -> OledPalette
        ReaderThemeMode.LIGHT -> LightPalette
        ReaderThemeMode.SEPIA -> SepiaPalette
    }

    val view = LocalView.current
    if (!view.isInEditMode) {
        SideEffect {
            val window = (view.context as? Activity)?.window
            if (window != null) {
                val controller = WindowCompat.getInsetsController(window, view)
                controller.isAppearanceLightStatusBars = !palette.isDark
                controller.isAppearanceLightNavigationBars = !palette.isDark
            }
        }
    }

    val colorScheme = if (palette.isDark) {
        darkColorScheme(
            primary = palette.accent,
            onPrimary = Color(0xFF061529),
            background = palette.background,
            surface = palette.surface,
            surfaceVariant = palette.surfaceElevated,
            outline = palette.border,
            error = palette.danger,
            onBackground = palette.text,
            onSurface = palette.text,
            onSurfaceVariant = palette.textMuted
        )
    } else {
        lightColorScheme(
            primary = palette.accent,
            onPrimary = Color.White,
            background = palette.background,
            surface = palette.surface,
            surfaceVariant = palette.surfaceElevated,
            outline = palette.border,
            error = palette.danger,
            onBackground = palette.text,
            onSurface = palette.text,
            onSurfaceVariant = palette.textMuted
        )
    }

    CompositionLocalProvider(LocalReaderPalette provides palette) {
        MaterialTheme(
            colorScheme = colorScheme,
            typography = MetroTypography,
            content = content
        )
    }
}
