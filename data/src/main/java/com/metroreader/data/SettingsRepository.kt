package com.metroreader.data

import android.content.Context
import androidx.datastore.core.DataStore
import androidx.datastore.preferences.core.Preferences
import androidx.datastore.preferences.core.booleanPreferencesKey
import androidx.datastore.preferences.core.edit
import androidx.datastore.preferences.core.floatPreferencesKey
import androidx.datastore.preferences.core.intPreferencesKey
import androidx.datastore.preferences.core.stringPreferencesKey
import androidx.datastore.preferences.preferencesDataStore
import com.metroreader.core.design.ReaderThemeMode
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.map

private val Context.settingsDataStore: DataStore<Preferences> by preferencesDataStore(name = "metro_settings")

enum class VolumePagingUnit(val displayName: String) {
    PAGE("Full Page"),
    HALF_PAGE("Half Page"),
    LINES("N Lines")
}

enum class KeepScreenOnMode(val displayName: String) {
    ALWAYS_IN_READER("Always in Reader"),
    AUTO_SCROLL_ONLY("Only While Auto-Scrolling"),
    OFF("Off")
}

data class ReaderSettings(
    val themeMode: ReaderThemeMode = ReaderThemeMode.DARK,
    val fontSizeSp: Float = 14f,
    val lineHeightMultiplier: Float = 1.45f,
    val letterSpacingSp: Float = 0f,
    val softWrap: Boolean = true,
    val showLineNumbers: Boolean = true,
    val showIndentGuides: Boolean = true,
    val showWhitespace: Boolean = false,
    val tabWidth: Int = 4,
    val volumePagingEnabled: Boolean = true,
    val volumeDoublePressAutoScroll: Boolean = true,
    val volumePagingUnit: VolumePagingUnit = VolumePagingUnit.PAGE,
    val volumePagingLines: Int = 10,
    val invertVolumeKeys: Boolean = false,
    val volumeLongPressOutlineJump: Boolean = true,
    val autoScrollSpeedLpm: Int = 60,
    val autoLockOnAutoScroll: Boolean = false,
    val keepScreenOnMode: KeepScreenOnMode = KeepScreenOnMode.ALWAYS_IN_READER,
    val readingRulerEnabled: Boolean = true,
    val orientationLocked: Boolean = false,
    val showIgnoredFiles: Boolean = false
)

class SettingsRepository(private val context: Context) {
    private object Keys {
        val THEME = stringPreferencesKey("theme_mode")
        val FONT_SIZE = floatPreferencesKey("font_size_sp")
        val LINE_HEIGHT = floatPreferencesKey("line_height_mult")
        val LETTER_SPACING = floatPreferencesKey("letter_spacing_sp")
        val SOFT_WRAP = booleanPreferencesKey("soft_wrap")
        val SHOW_LINE_NUMBERS = booleanPreferencesKey("show_line_numbers")
        val SHOW_INDENT_GUIDES = booleanPreferencesKey("show_indent_guides")
        val SHOW_WHITESPACE = booleanPreferencesKey("show_whitespace")
        val TAB_WIDTH = intPreferencesKey("tab_width")
        val VOL_PAGING = booleanPreferencesKey("vol_paging")
        val VOL_DOUBLE_PRESS_AUTO_SCROLL = booleanPreferencesKey("vol_double_press_auto_scroll")
        val VOL_UNIT = stringPreferencesKey("vol_unit")
        val VOL_LINES = intPreferencesKey("vol_lines")
        val VOL_INVERT = booleanPreferencesKey("vol_invert")
        val VOL_LONG_OUTLINE = booleanPreferencesKey("vol_long_outline")
        val AUTO_SCROLL_LPM = intPreferencesKey("auto_scroll_lpm")
        val AUTO_LOCK_ON_SCROLL = booleanPreferencesKey("auto_lock_on_scroll")
        val KEEP_SCREEN_ON = stringPreferencesKey("keep_screen_on")
        val READING_RULER = booleanPreferencesKey("reading_ruler")
        val ORIENTATION_LOCK = booleanPreferencesKey("orientation_lock")
        val SHOW_IGNORED = booleanPreferencesKey("show_ignored")
        val GITHUB_TOKEN = stringPreferencesKey("github_token")
    }

    val settings: Flow<ReaderSettings> = context.settingsDataStore.data.map { p ->
        ReaderSettings(
            themeMode = p[Keys.THEME]?.let { runCatching { ReaderThemeMode.valueOf(it) }.getOrNull() } ?: ReaderThemeMode.DARK,
            fontSizeSp = (p[Keys.FONT_SIZE] ?: 14f).coerceIn(10f, 22f),
            lineHeightMultiplier = (p[Keys.LINE_HEIGHT] ?: 1.45f).coerceIn(1.15f, 2.0f),
            letterSpacingSp = (p[Keys.LETTER_SPACING] ?: 0f).coerceIn(0f, 1.5f),
            softWrap = p[Keys.SOFT_WRAP] ?: true,
            showLineNumbers = p[Keys.SHOW_LINE_NUMBERS] ?: true,
            showIndentGuides = p[Keys.SHOW_INDENT_GUIDES] ?: true,
            showWhitespace = p[Keys.SHOW_WHITESPACE] ?: false,
            tabWidth = (p[Keys.TAB_WIDTH] ?: 4).coerceIn(2, 8),
            volumePagingEnabled = p[Keys.VOL_PAGING] ?: true,
            volumeDoublePressAutoScroll = p[Keys.VOL_DOUBLE_PRESS_AUTO_SCROLL] ?: true,
            volumePagingUnit = p[Keys.VOL_UNIT]?.let { runCatching { VolumePagingUnit.valueOf(it) }.getOrNull() } ?: VolumePagingUnit.PAGE,
            volumePagingLines = (p[Keys.VOL_LINES] ?: 10).coerceIn(1, 50),
            invertVolumeKeys = p[Keys.VOL_INVERT] ?: false,
            volumeLongPressOutlineJump = p[Keys.VOL_LONG_OUTLINE] ?: true,
            autoScrollSpeedLpm = (p[Keys.AUTO_SCROLL_LPM] ?: 60).coerceIn(20, 400),
            autoLockOnAutoScroll = p[Keys.AUTO_LOCK_ON_SCROLL] ?: false,
            keepScreenOnMode = p[Keys.KEEP_SCREEN_ON]?.let { runCatching { KeepScreenOnMode.valueOf(it) }.getOrNull() }
                ?: KeepScreenOnMode.ALWAYS_IN_READER,
            readingRulerEnabled = p[Keys.READING_RULER] ?: true,
            orientationLocked = p[Keys.ORIENTATION_LOCK] ?: false,
            showIgnoredFiles = p[Keys.SHOW_IGNORED] ?: false
        )
    }

    /** Optional GitHub token; raises the API rate limit for update checks. Kept out of [ReaderSettings]. */
    val githubToken: Flow<String> = context.settingsDataStore.data.map { it[Keys.GITHUB_TOKEN].orEmpty() }

    suspend fun setGithubToken(token: String) = update { it[Keys.GITHUB_TOKEN] = token.trim() }

    suspend fun update(transform: (androidx.datastore.preferences.core.MutablePreferences) -> Unit) {
        context.settingsDataStore.edit(transform)
    }

    suspend fun setThemeMode(mode: ReaderThemeMode) = update { it[Keys.THEME] = mode.name }
    suspend fun setFontSize(sp: Float) = update { it[Keys.FONT_SIZE] = sp.coerceIn(10f, 22f) }
    suspend fun setLineHeight(mult: Float) = update { it[Keys.LINE_HEIGHT] = mult.coerceIn(1.15f, 2.0f) }
    suspend fun setLetterSpacing(sp: Float) = update { it[Keys.LETTER_SPACING] = sp.coerceIn(0f, 1.5f) }
    suspend fun setSoftWrap(wrap: Boolean) = update { it[Keys.SOFT_WRAP] = wrap }
    suspend fun setShowLineNumbers(show: Boolean) = update { it[Keys.SHOW_LINE_NUMBERS] = show }
    suspend fun setShowIndentGuides(show: Boolean) = update { it[Keys.SHOW_INDENT_GUIDES] = show }
    suspend fun setShowWhitespace(show: Boolean) = update { it[Keys.SHOW_WHITESPACE] = show }
    suspend fun setTabWidth(width: Int) = update { it[Keys.TAB_WIDTH] = width.coerceIn(2, 8) }
    suspend fun setVolumePagingEnabled(enabled: Boolean) = update { it[Keys.VOL_PAGING] = enabled }
    suspend fun setVolumeDoublePressAutoScroll(enabled: Boolean) = update { it[Keys.VOL_DOUBLE_PRESS_AUTO_SCROLL] = enabled }
    suspend fun setVolumePagingUnit(unit: VolumePagingUnit) = update { it[Keys.VOL_UNIT] = unit.name }
    suspend fun setVolumePagingLines(lines: Int) = update { it[Keys.VOL_LINES] = lines.coerceIn(1, 50) }
    suspend fun setInvertVolumeKeys(invert: Boolean) = update { it[Keys.VOL_INVERT] = invert }
    suspend fun setVolumeLongPressOutlineJump(enabled: Boolean) = update { it[Keys.VOL_LONG_OUTLINE] = enabled }
    suspend fun setAutoScrollSpeedLpm(lpm: Int) = update { it[Keys.AUTO_SCROLL_LPM] = lpm.coerceIn(20, 400) }
    suspend fun setAutoLockOnAutoScroll(enabled: Boolean) = update { it[Keys.AUTO_LOCK_ON_SCROLL] = enabled }
    suspend fun setKeepScreenOnMode(mode: KeepScreenOnMode) = update { it[Keys.KEEP_SCREEN_ON] = mode.name }
    suspend fun setReadingRulerEnabled(enabled: Boolean) = update { it[Keys.READING_RULER] = enabled }
    suspend fun setOrientationLocked(locked: Boolean) = update { it[Keys.ORIENTATION_LOCK] = locked }
    suspend fun setShowIgnoredFiles(show: Boolean) = update { it[Keys.SHOW_IGNORED] = show }
}
