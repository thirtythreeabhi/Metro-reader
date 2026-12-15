package com.metroreader.app

import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.rememberScrollState
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.outlined.ArrowBack
import androidx.compose.material3.FilterChip
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Slider
import androidx.compose.material3.Surface
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import com.metroreader.core.design.LocalReaderPalette
import com.metroreader.core.design.ReaderThemeMode
import com.metroreader.data.KeepScreenOnMode
import com.metroreader.data.ReaderSettings
import com.metroreader.data.SettingsRepository
import com.metroreader.data.VolumePagingUnit
import kotlinx.coroutines.launch
import kotlin.math.roundToInt

@Composable
fun SettingsScreen(
    settings: ReaderSettings,
    settingsRepository: SettingsRepository,
    onBack: () -> Unit
) {
    val palette = LocalReaderPalette.current
    val scope = rememberCoroutineScope()

    Surface(
        modifier = Modifier.fillMaxSize(),
        color = palette.background
    ) {
        Column(
            modifier = Modifier
                .fillMaxSize()
                .statusBarsPadding()
                .navigationBarsPadding()
        ) {
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 8.dp, vertical = 8.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                IconButton(onClick = onBack) {
                    Icon(
                        imageVector = Icons.AutoMirrored.Outlined.ArrowBack,
                        contentDescription = "Back",
                        tint = palette.text
                    )
                }
                Spacer(Modifier.width(8.dp))
                Text(
                    text = "Settings",
                    style = MaterialTheme.typography.titleLarge,
                    fontWeight = FontWeight.SemiBold,
                    color = palette.text
                )
            }
            HorizontalDivider(color = palette.surfaceElevated)

            LazyColumn(
                modifier = Modifier.fillMaxSize(),
                contentPadding = PaddingValues(16.dp),
                verticalArrangement = Arrangement.spacedBy(16.dp)
            ) {
                item {
                    SectionHeader("Appearance")
                    Spacer(Modifier.height(8.dp))
                    Text("Theme", style = MaterialTheme.typography.bodyMedium, color = palette.text)
                    Spacer(Modifier.height(6.dp))
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .horizontalScroll(rememberScrollState()),
                        horizontalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        ReaderThemeMode.entries.forEach { mode ->
                            FilterChip(
                                selected = settings.themeMode == mode,
                                onClick = { scope.launch { settingsRepository.setThemeMode(mode) } },
                                label = { Text(mode.displayName) }
                            )
                        }
                    }
                    Spacer(Modifier.height(12.dp))
                    SliderSetting(
                        label = "Font Size",
                        valueLabel = "${settings.fontSizeSp.roundToInt()} sp",
                        value = settings.fontSizeSp,
                        valueRange = 10f..22f,
                        onValueChange = { scope.launch { settingsRepository.setFontSize(it) } }
                    )
                    SliderSetting(
                        label = "Line Height",
                        valueLabel = "%.2fx".format(settings.lineHeightMultiplier),
                        value = settings.lineHeightMultiplier,
                        valueRange = 1.15f..2.0f,
                        onValueChange = { scope.launch { settingsRepository.setLineHeight(it) } }
                    )
                    SliderSetting(
                        label = "Letter Spacing",
                        valueLabel = "%.2f sp".format(settings.letterSpacingSp),
                        value = settings.letterSpacingSp,
                        valueRange = 0f..1.5f,
                        onValueChange = { scope.launch { settingsRepository.setLetterSpacing(it) } }
                    )
                }

                item { HorizontalDivider(color = palette.surfaceElevated) }

                item {
                    SectionHeader("Code View")
                    SwitchSetting(
                        title = "Soft Wrap",
                        subtitle = "Wrap long lines with hanging indent",
                        checked = settings.softWrap,
                        onCheckedChange = { scope.launch { settingsRepository.setSoftWrap(it) } }
                    )
                    SwitchSetting(
                        title = "Line Numbers",
                        subtitle = "Show gutter with line numbers",
                        checked = settings.showLineNumbers,
                        onCheckedChange = { scope.launch { settingsRepository.setShowLineNumbers(it) } }
                    )
                    SwitchSetting(
                        title = "Indent Guides",
                        subtitle = "Draw subtle vertical indent lines",
                        checked = settings.showIndentGuides,
                        onCheckedChange = { scope.launch { settingsRepository.setShowIndentGuides(it) } }
                    )
                    SwitchSetting(
                        title = "Show Whitespace",
                        subtitle = "Render spaces, tabs, and trailing whitespace",
                        checked = settings.showWhitespace,
                        onCheckedChange = { scope.launch { settingsRepository.setShowWhitespace(it) } }
                    )
                    Spacer(Modifier.height(8.dp))
                    Text("Tab Width", style = MaterialTheme.typography.bodyMedium, color = palette.text)
                    Spacer(Modifier.height(6.dp))
                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        listOf(2, 4, 8).forEach { width ->
                            FilterChip(
                                selected = settings.tabWidth == width,
                                onClick = { scope.launch { settingsRepository.setTabWidth(width) } },
                                label = { Text("$width spaces") }
                            )
                        }
                    }
                    Spacer(Modifier.height(8.dp))
                    SwitchSetting(
                        title = "Show Ignored Files",
                        subtitle = "Include .git, node_modules, build, and .gitignore entries in tree",
                        checked = settings.showIgnoredFiles,
                        onCheckedChange = { scope.launch { settingsRepository.setShowIgnoredFiles(it) } }
                    )
                }

                item { HorizontalDivider(color = palette.surfaceElevated) }

                item {
                    SectionHeader("Hands-Free Reading")
                    SwitchSetting(
                        title = "Volume-Key Paging",
                        subtitle = "Use Volume Up/Down to scroll while reading (double-press Down for auto-scroll)",
                        checked = settings.volumePagingEnabled,
                        onCheckedChange = { scope.launch { settingsRepository.setVolumePagingEnabled(it) } }
                    )
                    if (settings.volumePagingEnabled) {
                        Spacer(Modifier.height(6.dp))
                        Text("Paging Step", style = MaterialTheme.typography.bodyMedium, color = palette.text)
                        Spacer(Modifier.height(6.dp))
                        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                            VolumePagingUnit.entries.forEach { unit ->
                                FilterChip(
                                    selected = settings.volumePagingUnit == unit,
                                    onClick = { scope.launch { settingsRepository.setVolumePagingUnit(unit) } },
                                    label = { Text(unit.displayName) }
                                )
                            }
                        }
                        if (settings.volumePagingUnit == VolumePagingUnit.LINES) {
                            SliderSetting(
                                label = "Lines per Press",
                                valueLabel = "${settings.volumePagingLines} lines",
                                value = settings.volumePagingLines.toFloat(),
                                valueRange = 1f..50f,
                                onValueChange = { scope.launch { settingsRepository.setVolumePagingLines(it.roundToInt()) } }
                            )
                        }
                        SwitchSetting(
                            title = "Invert Volume Keys",
                            subtitle = "Volume Up goes forward, Volume Down goes back",
                            checked = settings.invertVolumeKeys,
                            onCheckedChange = { scope.launch { settingsRepository.setInvertVolumeKeys(it) } }
                        )
                        SwitchSetting(
                            title = "Long-Press Volume for Symbols",
                            subtitle = "Hold Volume Up/Down to jump between outline symbols",
                            checked = settings.volumeLongPressOutlineJump,
                            onCheckedChange = { scope.launch { settingsRepository.setVolumeLongPressOutlineJump(it) } }
                        )
                    }
                    SliderSetting(
                        label = "Auto-Scroll Speed",
                        valueLabel = "${settings.autoScrollSpeedLpm} LPM",
                        value = settings.autoScrollSpeedLpm.toFloat(),
                        valueRange = 20f..400f,
                        onValueChange = { scope.launch { settingsRepository.setAutoScrollSpeedLpm(it.roundToInt()) } }
                    )
                    SwitchSetting(
                        title = "Touch Lock on Auto-Scroll",
                        subtitle = "Automatically lock screen touches when auto-scroll starts",
                        checked = settings.autoLockOnAutoScroll,
                        onCheckedChange = { scope.launch { settingsRepository.setAutoLockOnAutoScroll(it) } }
                    )
                    SwitchSetting(
                        title = "Reading Ruler",
                        subtitle = "Highlight active line during auto-scroll and paging",
                        checked = settings.readingRulerEnabled,
                        onCheckedChange = { scope.launch { settingsRepository.setReadingRulerEnabled(it) } }
                    )
                    SwitchSetting(
                        title = "Orientation Lock",
                        subtitle = "Keep current screen orientation in reader",
                        checked = settings.orientationLocked,
                        onCheckedChange = { scope.launch { settingsRepository.setOrientationLocked(it) } }
                    )
                    Spacer(Modifier.height(8.dp))
                    Text("Keep Screen On", style = MaterialTheme.typography.bodyMedium, color = palette.text)
                    Spacer(Modifier.height(6.dp))
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .horizontalScroll(rememberScrollState()),
                        horizontalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        KeepScreenOnMode.entries.forEach { mode ->
                            FilterChip(
                                selected = settings.keepScreenOnMode == mode,
                                onClick = { scope.launch { settingsRepository.setKeepScreenOnMode(mode) } },
                                label = { Text(mode.displayName) }
                            )
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun SectionHeader(title: String) {
    val palette = LocalReaderPalette.current
    Text(
        text = title,
        style = MaterialTheme.typography.titleSmall,
        fontWeight = FontWeight.SemiBold,
        color = palette.accent
    )
}

@Composable
private fun SwitchSetting(
    title: String,
    subtitle: String,
    checked: Boolean,
    onCheckedChange: (Boolean) -> Unit
) {
    val palette = LocalReaderPalette.current
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .padding(vertical = 8.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.SpaceBetween
    ) {
        Column(modifier = Modifier.weight(1f).padding(end = 12.dp)) {
            Text(title, style = MaterialTheme.typography.bodyMedium, color = palette.text)
            Text(subtitle, style = MaterialTheme.typography.bodySmall, color = palette.textMuted)
        }
        Switch(checked = checked, onCheckedChange = onCheckedChange)
    }
}

@Composable
private fun SliderSetting(
    label: String,
    valueLabel: String,
    value: Float,
    valueRange: ClosedFloatingPointRange<Float>,
    onValueChange: (Float) -> Unit
) {
    val palette = LocalReaderPalette.current
    Column(modifier = Modifier.fillMaxWidth().padding(vertical = 4.dp)) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceBetween
        ) {
            Text(label, style = MaterialTheme.typography.bodyMedium, color = palette.text)
            Text(valueLabel, style = MaterialTheme.typography.bodySmall, color = palette.accent)
        }
        Slider(
            value = value.coerceIn(valueRange.start, valueRange.endInclusive),
            onValueChange = onValueChange,
            valueRange = valueRange
        )
    }
}
