package com.metroreader.app

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.outlined.ArrowBack
import androidx.compose.material3.FilterChip
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Slider
import androidx.compose.material3.Surface
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.input.PasswordVisualTransformation
import kotlinx.coroutines.flow.first
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import com.metroreader.core.design.DarkPalette
import com.metroreader.core.design.LightPalette
import com.metroreader.core.design.LocalReaderPalette
import com.metroreader.core.design.OledPalette
import com.metroreader.core.design.ReaderThemeMode
import com.metroreader.core.design.SepiaPalette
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
                Spacer(Modifier.width(6.dp))
                Text(
                    text = "Settings",
                    style = MaterialTheme.typography.titleLarge,
                    fontWeight = FontWeight.Bold,
                    color = palette.text
                )
            }
            HorizontalDivider(color = palette.borderSubtle)

            LazyColumn(
                modifier = Modifier.fillMaxSize(),
                contentPadding = PaddingValues(16.dp),
                verticalArrangement = Arrangement.spacedBy(16.dp)
            ) {
                item {
                    SettingsSectionCard(title = "Appearance") {
                        Text("Theme", style = MaterialTheme.typography.bodyMedium, color = palette.text)
                        Spacer(Modifier.height(8.dp))
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .horizontalScroll(rememberScrollState()),
                            horizontalArrangement = Arrangement.spacedBy(10.dp)
                        ) {
                            ReaderThemeMode.entries.forEach { mode ->
                                ThemeSwatchChip(
                                    mode = mode,
                                    selected = settings.themeMode == mode,
                                    onClick = { scope.launch { settingsRepository.setThemeMode(mode) } }
                                )
                            }
                        }
                        Spacer(Modifier.height(14.dp))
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
                }

                item {
                    SettingsSectionCard(title = "Code View") {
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
                        Spacer(Modifier.height(4.dp))
                        SwitchSetting(
                            title = "Show Ignored Files",
                            subtitle = "Include .git, node_modules, build, and .gitignore entries in tree",
                            checked = settings.showIgnoredFiles,
                            onCheckedChange = { scope.launch { settingsRepository.setShowIgnoredFiles(it) } }
                        )
                    }
                }

                item {
                    SettingsSectionCard(title = "Hands-Free Reading") {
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
                                title = "Double-Press Down for Auto-Scroll",
                                subtitle = "Turn off for instant Volume Down paging",
                                checked = settings.volumeDoublePressAutoScroll,
                                onCheckedChange = { scope.launch { settingsRepository.setVolumeDoublePressAutoScroll(it) } }
                            )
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
                item {
                    SettingsSectionCard(title = "GitHub") {
                        var token by remember { mutableStateOf("") }
                        LaunchedEffect(Unit) { token = settingsRepository.githubToken.first() }
                        Text(
                            "Access token (optional)",
                            style = MaterialTheme.typography.bodyMedium,
                            color = palette.text
                        )
                        Text(
                            "Raises GitHub's API rate limit for update checks. Needs no scopes for public repos. Stored unencrypted on this device.",
                            style = MaterialTheme.typography.bodySmall,
                            color = palette.textMuted
                        )
                        Spacer(Modifier.height(8.dp))
                        OutlinedTextField(
                            value = token,
                            onValueChange = {
                                token = it
                                scope.launch { settingsRepository.setGithubToken(it) }
                            },
                            singleLine = true,
                            visualTransformation = PasswordVisualTransformation(),
                            placeholder = { Text("ghp_…") },
                            modifier = Modifier.fillMaxWidth()
                        )
                    }
                }
                item {
                    val context = LocalContext.current
                    val (versionName, versionCode) = remember {
                        runCatching {
                            val info = context.packageManager.getPackageInfo(context.packageName, 0)
                            (info.versionName ?: "unknown") to info.longVersionCode
                        }.getOrDefault("unknown" to 0L)
                    }
                    SettingsSectionCard(title = "About") {
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.SpaceBetween
                        ) {
                            Text("Metro Reader", style = MaterialTheme.typography.bodyMedium, color = palette.text)
                            Text(
                                "v$versionName · build $versionCode",
                                style = MaterialTheme.typography.bodyMedium,
                                color = palette.textMuted
                            )
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun SettingsSectionCard(
    title: String,
    content: @Composable ColumnScope.() -> Unit
) {
    val palette = LocalReaderPalette.current
    Column(modifier = Modifier.fillMaxWidth()) {
        Text(
            text = title.uppercase(),
            style = MaterialTheme.typography.labelSmall,
            fontWeight = FontWeight.SemiBold,
            color = palette.accent,
            modifier = Modifier.padding(start = 4.dp, bottom = 8.dp)
        )
        Surface(
            color = palette.surface,
            shape = RoundedCornerShape(16.dp),
            border = BorderStroke(1.dp, palette.borderSubtle),
            modifier = Modifier.fillMaxWidth()
        ) {
            Column(
                modifier = Modifier.padding(16.dp),
                content = content
            )
        }
    }
}

@Composable
private fun ThemeSwatchChip(
    mode: ReaderThemeMode,
    selected: Boolean,
    onClick: () -> Unit
) {
    val palette = LocalReaderPalette.current
    val swatchBg = when (mode) {
        ReaderThemeMode.SYSTEM -> palette.surfaceElevated
        ReaderThemeMode.DARK -> DarkPalette.background
        ReaderThemeMode.OLED -> OledPalette.background
        ReaderThemeMode.LIGHT -> LightPalette.background
        ReaderThemeMode.SEPIA -> SepiaPalette.background
    }
    val swatchAccent = when (mode) {
        ReaderThemeMode.SYSTEM -> palette.accent
        ReaderThemeMode.DARK -> DarkPalette.accent
        ReaderThemeMode.OLED -> OledPalette.accent
        ReaderThemeMode.LIGHT -> LightPalette.accent
        ReaderThemeMode.SEPIA -> SepiaPalette.accent
    }
    Surface(
        onClick = onClick,
        shape = RoundedCornerShape(12.dp),
        color = if (selected) palette.accentMuted else palette.surfaceElevated,
        border = BorderStroke(if (selected) 1.5.dp else 1.dp, if (selected) palette.accent else palette.borderSubtle)
    ) {
        Row(
            modifier = Modifier.padding(horizontal = 10.dp, vertical = 8.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            Box(
                modifier = Modifier
                    .size(18.dp)
                    .clip(CircleShape)
                    .background(swatchBg)
                    .border(1.5.dp, swatchAccent, CircleShape)
            )
            Text(
                text = when (mode) {
                    ReaderThemeMode.SYSTEM -> "Auto"
                    ReaderThemeMode.DARK -> "Dark"
                    ReaderThemeMode.OLED -> "OLED"
                    ReaderThemeMode.LIGHT -> "Light"
                    ReaderThemeMode.SEPIA -> "Sepia"
                },
                style = MaterialTheme.typography.labelMedium,
                color = if (selected) palette.accent else palette.text
            )
        }
    }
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
            .clickable { onCheckedChange(!checked) }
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
            Text(valueLabel, style = MaterialTheme.typography.bodySmall, color = palette.accent, fontWeight = FontWeight.SemiBold)
        }
        Slider(
            value = value.coerceIn(valueRange.start, valueRange.endInclusive),
            onValueChange = onValueChange,
            valueRange = valueRange
        )
    }
}
