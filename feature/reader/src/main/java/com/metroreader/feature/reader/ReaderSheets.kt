package com.metroreader.feature.reader

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.Bookmark
import androidx.compose.material.icons.outlined.Class
import androidx.compose.material.icons.outlined.Close
import androidx.compose.material.icons.outlined.DeleteOutline
import androidx.compose.material.icons.outlined.Functions
import androidx.compose.material.icons.outlined.KeyboardArrowDown
import androidx.compose.material.icons.outlined.KeyboardArrowUp
import androidx.compose.material.icons.outlined.Search
import androidx.compose.material.icons.outlined.Tag
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FilterChip
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.OutlinedTextFieldDefaults
import androidx.compose.material3.Surface
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.platform.LocalSoftwareKeyboardController
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.metroreader.core.design.CodeFontFamily
import com.metroreader.core.design.DarkPalette
import com.metroreader.core.design.LightPalette
import com.metroreader.core.design.LocalReaderPalette
import com.metroreader.core.design.OledPalette
import com.metroreader.core.design.ReaderThemeMode
import com.metroreader.core.design.SepiaPalette
import com.metroreader.core.highlight.Language
import com.metroreader.core.outline.OutlineSymbol
import com.metroreader.core.outline.SymbolKind
import com.metroreader.data.BookmarkEntity
import com.metroreader.data.BookmarkLabel
import com.metroreader.data.ReaderSettings

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun OutlineSheet(
    symbols: List<OutlineSymbol>,
    onJumpToLine: (Int) -> Unit,
    onDismiss: () -> Unit
) {
    val palette = LocalReaderPalette.current
    ModalBottomSheet(
        onDismissRequest = onDismiss,
        containerColor = palette.surface
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .heightIn(max = 520.dp)
                .padding(bottom = 16.dp)
        ) {
            Text(
                text = "Outline (${symbols.size})",
                style = MaterialTheme.typography.titleMedium,
                fontWeight = FontWeight.SemiBold,
                color = palette.text,
                modifier = Modifier.padding(horizontal = 16.dp, vertical = 8.dp)
            )
            HorizontalDivider(color = palette.surfaceElevated)
            if (symbols.isEmpty()) {
                Text(
                    text = "No symbols found in this file.",
                    color = palette.textMuted,
                    style = MaterialTheme.typography.bodyMedium,
                    modifier = Modifier.padding(24.dp)
                )
            } else {
                LazyColumn {
                    items(symbols) { sym ->
                        val icon = when (sym.kind) {
                            SymbolKind.CLASS, SymbolKind.INTERFACE -> Icons.Outlined.Class
                            SymbolKind.FUNCTION -> Icons.Outlined.Functions
                            SymbolKind.HEADING, SymbolKind.SECTION -> Icons.Outlined.Tag
                        }
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .semantics(mergeDescendants = true) {
                                    contentDescription = "${sym.kind.name.lowercase()} ${sym.name}, line ${sym.line + 1}"
                                }
                                .clickable {
                                    onJumpToLine(sym.line)
                                    onDismiss()
                                }
                                .padding(
                                    start = (16 + sym.level.coerceAtMost(4) * 14).dp,
                                    end = 16.dp,
                                    top = 11.dp,
                                    bottom = 11.dp
                                ),
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Icon(icon, contentDescription = null, tint = palette.accent, modifier = Modifier.size(18.dp))
                            Spacer(Modifier.width(10.dp))
                            Text(
                                text = sym.name,
                                color = palette.text,
                                style = MaterialTheme.typography.bodyMedium,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis,
                                modifier = Modifier.weight(1f)
                            )
                            Text(
                                text = "L${sym.line + 1}",
                                color = palette.textMuted,
                                style = MaterialTheme.typography.labelSmall,
                                fontFamily = CodeFontFamily
                            )
                        }
                    }
                }
            }
        }
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun FindInFileSheet(
    searchState: SearchQueryState,
    onSearch: (String, Boolean, Boolean) -> Unit,
    onNextMatch: () -> Unit,
    onPrevMatch: () -> Unit,
    onClear: () -> Unit,
    onDismiss: () -> Unit
) {
    val palette = LocalReaderPalette.current
    var query by remember(searchState.query) { mutableStateOf(searchState.query) }
    var caseSensitive by remember(searchState.caseSensitive) { mutableStateOf(searchState.caseSensitive) }
    var wholeWord by remember(searchState.wholeWord) { mutableStateOf(searchState.wholeWord) }
    val focusRequester = remember { FocusRequester() }
    val keyboard = LocalSoftwareKeyboardController.current

    LaunchedEffect(Unit) {
        focusRequester.requestFocus()
    }

    ModalBottomSheet(
        onDismissRequest = onDismiss,
        containerColor = palette.surface
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 16.dp, vertical = 8.dp)
                .padding(bottom = 16.dp),
            verticalArrangement = Arrangement.spacedBy(10.dp)
        ) {
            Text(
                text = "Find in File",
                style = MaterialTheme.typography.titleMedium,
                fontWeight = FontWeight.SemiBold,
                color = palette.text
            )
            OutlinedTextField(
                value = query,
                onValueChange = { query = it },
                singleLine = true,
                placeholder = { Text("Search text…") },
                shape = RoundedCornerShape(14.dp),
                colors = OutlinedTextFieldDefaults.colors(
                    focusedBorderColor = palette.accent,
                    unfocusedBorderColor = palette.border
                ),
                leadingIcon = { Icon(Icons.Outlined.Search, contentDescription = null) },
                trailingIcon = {
                    if (query.isNotEmpty()) {
                        IconButton(onClick = {
                            query = ""
                            onClear()
                        }) {
                            Icon(Icons.Outlined.Close, contentDescription = "Clear")
                        }
                    }
                },
                keyboardOptions = KeyboardOptions(imeAction = ImeAction.Search),
                keyboardActions = KeyboardActions(
                    onSearch = {
                        keyboard?.hide()
                        onSearch(query, caseSensitive, wholeWord)
                    }
                ),
                modifier = Modifier
                    .fillMaxWidth()
                    .focusRequester(focusRequester)
            )
            Row(
                horizontalArrangement = Arrangement.spacedBy(8.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                FilterChip(
                    selected = caseSensitive,
                    onClick = {
                        caseSensitive = !caseSensitive
                        if (query.isNotEmpty()) onSearch(query, caseSensitive, wholeWord)
                    },
                    label = { Text("Aa") }
                )
                FilterChip(
                    selected = wholeWord,
                    onClick = {
                        wholeWord = !wholeWord
                        if (query.isNotEmpty()) onSearch(query, caseSensitive, wholeWord)
                    },
                    label = { Text("Whole word") }
                )
                Spacer(Modifier.weight(1f))
                Button(
                    onClick = {
                        keyboard?.hide()
                        onSearch(query, caseSensitive, wholeWord)
                    }
                ) {
                    Text("Find")
                }
            }
            if (searchState.isSearching) {
                val progressText = if (searchState.totalLines > 0) {
                    "Searching… ${searchState.scannedLines}/${searchState.totalLines} lines"
                } else {
                    "Searching…"
                }
                Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
                    Text(
                        text = progressText,
                        color = palette.textMuted,
                        style = MaterialTheme.typography.bodySmall
                    )
                    if (searchState.totalLines > 0) {
                        LinearProgressIndicator(
                            progress = {
                                (searchState.scannedLines.toFloat() / searchState.totalLines.toFloat()).coerceIn(0f, 1f)
                            },
                            modifier = Modifier.fillMaxWidth()
                        )
                    } else {
                        LinearProgressIndicator(modifier = Modifier.fillMaxWidth())
                    }
                }
            } else if (searchState.query.isNotEmpty()) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    val countText = if (searchState.matchLines.isEmpty()) {
                        "No matches"
                    } else {
                        "${searchState.currentMatchIdx + 1} of ${searchState.matchLines.size} lines"
                    }
                    Text(
                        text = countText,
                        color = palette.textMuted,
                        style = MaterialTheme.typography.bodySmall,
                        modifier = Modifier.weight(1f)
                    )
                    IconButton(
                        onClick = onPrevMatch,
                        enabled = searchState.matchLines.isNotEmpty()
                    ) {
                        Icon(Icons.Outlined.KeyboardArrowUp, contentDescription = "Previous match")
                    }
                    IconButton(
                        onClick = onNextMatch,
                        enabled = searchState.matchLines.isNotEmpty()
                    ) {
                        Icon(Icons.Outlined.KeyboardArrowDown, contentDescription = "Next match")
                    }
                }
            }
        }
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun BookmarksSheet(
    bookmarks: List<BookmarkEntity>,
    onSelectBookmark: (BookmarkEntity) -> Unit,
    onRemoveBookmark: (BookmarkEntity) -> Unit,
    onDismiss: () -> Unit
) {
    val palette = LocalReaderPalette.current
    ModalBottomSheet(
        onDismissRequest = onDismiss,
        containerColor = palette.surface
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .heightIn(max = 500.dp)
                .padding(bottom = 16.dp)
        ) {
            Text(
                text = "Bookmarks (${bookmarks.size})",
                style = MaterialTheme.typography.titleMedium,
                fontWeight = FontWeight.SemiBold,
                color = palette.text,
                modifier = Modifier.padding(horizontal = 16.dp, vertical = 8.dp)
            )
            HorizontalDivider(color = palette.surfaceElevated)
            if (bookmarks.isEmpty()) {
                Text(
                    text = "Long-press any line number to add a bookmark.",
                    color = palette.textMuted,
                    style = MaterialTheme.typography.bodyMedium,
                    modifier = Modifier.padding(24.dp)
                )
            } else {
                LazyColumn {
                    items(bookmarks, key = { it.id }) { bm ->
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .semantics(mergeDescendants = true) {
                                    contentDescription = "Bookmark ${bm.label} at ${bm.relativePath} line ${bm.lineNumber + 1}"
                                }
                                .clickable {
                                    onSelectBookmark(bm)
                                    onDismiss()
                                }
                                .padding(horizontal = 16.dp, vertical = 10.dp),
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Icon(Icons.Outlined.Bookmark, contentDescription = null, tint = palette.accent, modifier = Modifier.size(18.dp))
                            Spacer(Modifier.width(10.dp))
                            Column(modifier = Modifier.weight(1f)) {
                                Text(
                                    text = "[${bm.label}] ${bm.relativePath}:${bm.lineNumber + 1}",
                                    color = palette.text,
                                    style = MaterialTheme.typography.bodySmall,
                                    fontWeight = FontWeight.SemiBold,
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis
                                )
                                if (bm.snippet.isNotBlank()) {
                                    Text(
                                        text = bm.snippet,
                                        color = palette.textMuted,
                                        style = MaterialTheme.typography.bodySmall,
                                        fontFamily = CodeFontFamily,
                                        maxLines = 1,
                                        overflow = TextOverflow.Ellipsis
                                    )
                                }
                            }
                            IconButton(onClick = { onRemoveBookmark(bm) }) {
                                Icon(Icons.Outlined.DeleteOutline, contentDescription = "Remove bookmark", tint = palette.textMuted)
                            }
                        }
                    }
                }
            }
        }
    }
}

@Composable
fun AddBookmarkDialog(
    lineNumber: Int,
    snippet: String,
    onConfirm: (BookmarkLabel) -> Unit,
    onDismiss: () -> Unit
) {
    val palette = LocalReaderPalette.current
    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text("Bookmark Line ${lineNumber + 1}") },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                if (snippet.isNotBlank()) {
                    Text(
                        text = snippet.trim().take(80),
                        fontFamily = CodeFontFamily,
                        style = MaterialTheme.typography.bodySmall,
                        color = palette.textMuted,
                        maxLines = 2,
                        overflow = TextOverflow.Ellipsis
                    )
                }
                Text("Choose a label:", style = MaterialTheme.typography.labelMedium)
                BookmarkLabel.entries.forEach { label ->
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .clickable { onConfirm(label) }
                            .padding(vertical = 10.dp, horizontal = 8.dp),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Icon(Icons.Outlined.Bookmark, contentDescription = null, tint = palette.accent, modifier = Modifier.size(18.dp))
                        Spacer(Modifier.width(10.dp))
                        Text(label.text, style = MaterialTheme.typography.bodyMedium)
                    }
                }
            }
        },
        confirmButton = {},
        dismissButton = {
            TextButton(onClick = onDismiss) { Text("Cancel") }
        }
    )
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun ReaderOptionsSheet(
    settings: ReaderSettings,
    currentLanguage: Language,
    hasFoldRegions: Boolean,
    isCurrentFileRead: Boolean,
    onToggleCurrentFileRead: () -> Unit,
    onFontSizeDelta: (Float) -> Unit,
    onToggleSoftWrap: (Boolean) -> Unit,
    onToggleLineNumbers: (Boolean) -> Unit,
    onToggleIndentGuides: (Boolean) -> Unit,
    onToggleReadingRuler: (Boolean) -> Unit,
    onToggleOrientationLock: (Boolean) -> Unit,
    onSelectTheme: (ReaderThemeMode) -> Unit,
    onSelectLanguage: (Language) -> Unit,
    onFoldAllToSignatures: () -> Unit,
    onUnfoldAll: () -> Unit,
    onOpenFind: () -> Unit,
    onOpenBookmarks: () -> Unit,
    onOpenSettings: () -> Unit,
    onDismiss: () -> Unit
) {
    val palette = LocalReaderPalette.current
    var showLanguagePicker by remember { mutableStateOf(false) }

    ModalBottomSheet(
        onDismissRequest = onDismiss,
        containerColor = palette.surface
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 16.dp)
                .padding(bottom = 24.dp),
            verticalArrangement = Arrangement.spacedBy(10.dp)
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                TextButton(onClick = {
                    onDismiss()
                    onOpenFind()
                }) { Text("Find in file") }
                TextButton(onClick = {
                    onDismiss()
                    onOpenBookmarks()
                }) { Text("Bookmarks") }
                Spacer(Modifier.weight(1f))
                TextButton(onClick = {
                    onDismiss()
                    onOpenSettings()
                }) { Text("All Settings") }
            }

            TextButton(onClick = {
                onToggleCurrentFileRead()
                onDismiss()
            }) {
                Text(if (isCurrentFileRead) "Mark this file as unread" else "Mark this file as read")
            }

            HorizontalDivider(color = palette.surfaceElevated)

            // Font size +/-
            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically
            ) {
                Text("Font size", color = palette.text, modifier = Modifier.weight(1f))
                TextButton(onClick = { onFontSizeDelta(-1f) }) { Text("A-") }
                Text("${settings.fontSizeSp.toInt()}sp", color = palette.textMuted, fontFamily = CodeFontFamily)
                TextButton(onClick = { onFontSizeDelta(+1f) }) { Text("A+") }
            }

            // Theme selector swatches
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .horizontalScroll(rememberScrollState()),
                horizontalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                ReaderThemeMode.entries.forEach { mode ->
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
                    val selected = settings.themeMode == mode
                    Surface(
                        onClick = { onSelectTheme(mode) },
                        shape = RoundedCornerShape(12.dp),
                        color = if (selected) palette.accentMuted else palette.surfaceElevated,
                        border = BorderStroke(if (selected) 1.5.dp else 1.dp, if (selected) palette.accent else palette.borderSubtle)
                    ) {
                        Row(
                            modifier = Modifier.padding(horizontal = 10.dp, vertical = 7.dp),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(6.dp)
                        ) {
                            Box(
                                modifier = Modifier
                                    .size(14.dp)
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
                                color = if (selected) palette.accent else palette.text,
                                maxLines = 1
                            )
                        }
                    }
                }
            }

            OptionSwitchRow("Soft wrap", settings.softWrap, onToggleSoftWrap)
            OptionSwitchRow("Line numbers", settings.showLineNumbers, onToggleLineNumbers)
            OptionSwitchRow("Indent guides", settings.showIndentGuides, onToggleIndentGuides)
            OptionSwitchRow("Reading ruler", settings.readingRulerEnabled, onToggleReadingRuler)
            OptionSwitchRow("Lock orientation", settings.orientationLocked, onToggleOrientationLock)

            if (hasFoldRegions) {
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    TextButton(onClick = {
                        onFoldAllToSignatures()
                        onDismiss()
                    }) { Text("Fold all to signatures") }
                    TextButton(onClick = {
                        onUnfoldAll()
                        onDismiss()
                    }) { Text("Unfold all") }
                }
            }

            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .clickable { showLanguagePicker = true }
                    .padding(vertical = 8.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                Text("Language", color = palette.text, modifier = Modifier.weight(1f))
                Text(currentLanguage.displayName, color = palette.accent)
            }
        }
    }

    if (showLanguagePicker) {
        AlertDialog(
            onDismissRequest = { showLanguagePicker = false },
            title = { Text("Override Language") },
            text = {
                LazyColumn(modifier = Modifier.heightIn(max = 360.dp)) {
                    items(Language.entries) { lang ->
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .clickable {
                                    onSelectLanguage(lang)
                                    showLanguagePicker = false
                                }
                                .padding(vertical = 10.dp, horizontal = 8.dp)
                        ) {
                            Text(
                                text = lang.displayName,
                                fontWeight = if (lang == currentLanguage) FontWeight.Bold else FontWeight.Normal,
                                color = if (lang == currentLanguage) palette.accent else palette.text
                            )
                        }
                    }
                }
            },
            confirmButton = {
                TextButton(onClick = { showLanguagePicker = false }) { Text("Close") }
            }
        )
    }
}

@Composable
private fun OptionSwitchRow(
    label: String,
    checked: Boolean,
    onCheckedChange: (Boolean) -> Unit
) {
    val palette = LocalReaderPalette.current
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .clickable { onCheckedChange(!checked) }
            .padding(vertical = 2.dp),
        verticalAlignment = Alignment.CenterVertically
    ) {
        Text(label, color = palette.text, modifier = Modifier.weight(1f))
        Switch(checked = checked, onCheckedChange = onCheckedChange)
    }
}
