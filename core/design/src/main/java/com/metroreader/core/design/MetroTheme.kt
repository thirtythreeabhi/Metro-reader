package com.metroreader.core.design

import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.darkColorScheme
import androidx.compose.material3.lightColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.Immutable
import androidx.compose.runtime.staticCompositionLocalOf
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.SpanStyle
import androidx.compose.ui.text.font.Font
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontStyle
import androidx.compose.ui.text.font.FontWeight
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
    val background: Color,
    val surface: Color,
    val surfaceElevated: Color,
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
    background = Color(0xFF121417),
    surface = Color(0xFF1A1D22),
    surfaceElevated = Color(0xFF242830),
    text = Color(0xFFE6EDF3),
    textMuted = Color(0xFF9BA6B2),
    gutterBackground = Color(0xFF14171B),
    gutterText = Color(0xFF7D8794),
    gutterActiveLineBg = Color(0xFF252B34),
    readingRulerBg = Color(0x1A64B5F6),
    indentGuide = Color(0x268B949E),
    occurrenceHighlight = Color(0x40FFD54F),
    searchMatchHighlight = Color(0x66FF9800),
    accent = Color(0xFF79C0FF),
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
    surface = Color(0xFF0A0A0C),
    surfaceElevated = Color(0xFF16161A),
    gutterBackground = Color(0xFF000000),
    gutterActiveLineBg = Color(0xFF181B20)
)

val LightPalette = ReaderPalette(
    background = Color(0xFFFAFAFA),
    surface = Color(0xFFFFFFFF),
    surfaceElevated = Color(0xFFF0F2F5),
    text = Color(0xFF1F2328),
    textMuted = Color(0xFF57606A),
    gutterBackground = Color(0xFFF3F4F6),
    gutterText = Color(0xFF6E7781),
    gutterActiveLineBg = Color(0xFFE5EAF0),
    readingRulerBg = Color(0x140969DA),
    indentGuide = Color(0x2657606A),
    occurrenceHighlight = Color(0x4DFFEB3B),
    searchMatchHighlight = Color(0x66FFB300),
    accent = Color(0xFF0969DA),
    keyword = SpanStyle(color = Color(0xFFCF222E), fontWeight = FontWeight.SemiBold),
    type = SpanStyle(color = Color(0xFF0550AE), fontWeight = FontWeight.Medium),
    string = SpanStyle(color = Color(0xFF0A3069)),
    comment = SpanStyle(color = Color(0xFF57606A), fontStyle = FontStyle.Italic),
    number = SpanStyle(color = Color(0xFF8250DF)),
    annotation = SpanStyle(color = Color(0xFF953800), fontStyle = FontStyle.Italic),
    operator = SpanStyle(color = Color(0xFF24292F))
)

val SepiaPalette = ReaderPalette(
    background = Color(0xFFF5EFE0),
    surface = Color(0xFFEDE4CE),
    surfaceElevated = Color(0xFFE3D8BE),
    text = Color(0xFF2C2318),
    textMuted = Color(0xFF5E503F),
    gutterBackground = Color(0xFFECE3CD),
    gutterText = Color(0xFF6B5D4D),
    gutterActiveLineBg = Color(0xFFDFD3B6),
    readingRulerBg = Color(0x188C510A),
    indentGuide = Color(0x285E503F),
    occurrenceHighlight = Color(0x4DE6B800),
    searchMatchHighlight = Color(0x66D97706),
    accent = Color(0xFF8C4A08),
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

    val colorScheme = when (effectiveMode) {
        ReaderThemeMode.DARK, ReaderThemeMode.SYSTEM, ReaderThemeMode.OLED -> darkColorScheme(
            primary = palette.accent,
            background = palette.background,
            surface = palette.surface,
            surfaceVariant = palette.surfaceElevated,
            onBackground = palette.text,
            onSurface = palette.text,
            onSurfaceVariant = palette.textMuted
        )
        ReaderThemeMode.LIGHT, ReaderThemeMode.SEPIA -> lightColorScheme(
            primary = palette.accent,
            background = palette.background,
            surface = palette.surface,
            surfaceVariant = palette.surfaceElevated,
            onBackground = palette.text,
            onSurface = palette.text,
            onSurfaceVariant = palette.textMuted
        )
    }

    CompositionLocalProvider(LocalReaderPalette provides palette) {
        MaterialTheme(
            colorScheme = colorScheme,
            content = content
        )
    }
}
