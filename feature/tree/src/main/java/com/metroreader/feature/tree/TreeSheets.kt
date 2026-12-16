package com.metroreader.feature.tree

import androidx.compose.foundation.ExperimentalFoundationApi
import androidx.compose.foundation.clickable
import androidx.compose.foundation.combinedClickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.CheckCircle
import androidx.compose.material.icons.outlined.ChevronRight
import androidx.compose.material.icons.outlined.Code
import androidx.compose.material.icons.outlined.Description
import androidx.compose.material.icons.outlined.Folder
import androidx.compose.material.icons.outlined.FolderOpen
import androidx.compose.material.icons.outlined.History
import androidx.compose.material.icons.outlined.Image
import androidx.compose.material.icons.outlined.RestartAlt
import androidx.compose.material.icons.outlined.Search
import androidx.compose.material.icons.outlined.Visibility
import androidx.compose.material.icons.outlined.VisibilityOff
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FilterChip
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.OutlinedTextFieldDefaults
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.rememberModalBottomSheetState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateMapOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.platform.LocalSoftwareKeyboardController
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.metroreader.core.design.LocalReaderPalette
import com.metroreader.core.vfs.VEntry
import com.metroreader.core.vfs.VPath
import com.metroreader.core.vfs.VirtualFs
import com.metroreader.data.RecentFileEntity
import kotlinx.coroutines.launch

private data class TreeRow(
    val entry: VEntry,
    val depth: Int,
    val isExpanded: Boolean
)

@OptIn(ExperimentalMaterial3Api::class, ExperimentalFoundationApi::class)
@Composable
fun FileTreeSheet(
    fs: VirtualFs,
    projectName: String,
    currentFilePath: VPath?,
    initialDir: VPath,
    showIgnoredFiles: Boolean,
    gitIgnoreMatcher: GitIgnoreMatcher,
    readPaths: Set<String>,
    allFiles: List<VEntry>,
    onSetRead: (List<VPath>, Boolean) -> Unit,
    onResetAllRead: () -> Unit,
    onToggleShowIgnored: (Boolean) -> Unit,
    onSelectFile: (VPath) -> Unit,
    onOpenFuzzyFinder: () -> Unit,
    onDismiss: () -> Unit
) {
    val palette = LocalReaderPalette.current
    val sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = false)
    val scope = rememberCoroutineScope()

    var focusDir by remember { mutableStateOf(initialDir) }
    val expandedDirs = remember { mutableStateMapOf<VPath, Boolean>() }
    val childrenCache = remember { mutableStateMapOf<VPath, List<VEntry>>() }
    var folderForRead by remember { mutableStateOf<VPath?>(null) }
    var confirmReset by remember { mutableStateOf(false) }

    // Per-folder (read, total) counts from the project-wide file list; "" is the project root.
    val folderCounts = remember(allFiles, readPaths) {
        val map = HashMap<String, IntArray>()
        for (f in allFiles) {
            val isRead = f.path.value in readPaths
            var dir = f.path.parent
            while (dir != null) {
                val c = map.getOrPut(dir.value) { IntArray(2) }
                c[1]++
                if (isRead) c[0]++
                dir = dir.parent
            }
        }
        map
    }
    val projectCounts = folderCounts[""]

    LaunchedEffect(focusDir, fs) {
        if (!childrenCache.containsKey(focusDir)) {
            childrenCache[focusDir] = fs.list(focusDir)
        }
        // Auto-expand ancestors of currentFilePath if inside focusDir
        var p = currentFilePath?.parent
        while (p != null && !p.isRoot) {
            expandedDirs[p] = true
            if (!childrenCache.containsKey(p)) {
                childrenCache[p] = fs.list(p)
            }
            p = p.parent
        }
    }

    fun buildRows(dir: VPath, depth: Int): List<TreeRow> {
        val list = childrenCache[dir].orEmpty()
        val out = ArrayList<TreeRow>(list.size)
        for (entry in list) {
            if (gitIgnoreMatcher.isIgnored(entry, showIgnoredFiles)) continue
            val isExp = entry.isDirectory && (expandedDirs[entry.path] == true)
            out.add(TreeRow(entry, depth, isExp))
            if (isExp) {
                out.addAll(buildRows(entry.path, depth + 1))
            }
        }
        return out
    }

    val rows = remember(focusDir, childrenCache.toMap(), expandedDirs.toMap(), showIgnoredFiles) {
        buildRows(focusDir, 0)
    }

    folderForRead?.let { dir ->
        val counts = folderCounts[dir.value]
        val total = counts?.get(1) ?: 0
        AlertDialog(
            onDismissRequest = { folderForRead = null },
            title = { Text(dir.name.ifEmpty { "Folder" }) },
            text = {
                Text(
                    if (allFiles.isEmpty()) "Still indexing files. Try again in a moment."
                    else "$total file${if (total == 1) "" else "s"} in this folder (${counts?.get(0) ?: 0} read)."
                )
            },
            confirmButton = {
                TextButton(
                    enabled = total > 0,
                    onClick = {
                        onSetRead(filesUnder(allFiles, dir), true)
                        folderForRead = null
                    }
                ) { Text("Mark all read") }
            },
            dismissButton = {
                Row {
                    TextButton(
                        enabled = (counts?.get(0) ?: 0) > 0,
                        onClick = {
                            onSetRead(filesUnder(allFiles, dir), false)
                            folderForRead = null
                        }
                    ) { Text("Mark all unread") }
                    TextButton(onClick = { folderForRead = null }) { Text("Cancel") }
                }
            }
        )
    }

    if (confirmReset) {
        AlertDialog(
            onDismissRequest = { confirmReset = false },
            title = { Text("Reset read marks?") },
            text = { Text("All ${readPaths.size} read mark${if (readPaths.size == 1) "" else "s"} in this project will be cleared.") },
            confirmButton = {
                TextButton(onClick = {
                    confirmReset = false
                    onResetAllRead()
                }) { Text("Reset", color = palette.danger) }
            },
            dismissButton = { TextButton(onClick = { confirmReset = false }) { Text("Cancel") } }
        )
    }

    ModalBottomSheet(
        onDismissRequest = onDismiss,
        sheetState = sheetState,
        containerColor = palette.surface
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .heightIn(min = 360.dp, max = 640.dp)
        ) {
            // Header + controls
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 16.dp, vertical = 4.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.SpaceBetween
            ) {
                Column(modifier = Modifier.weight(1f)) {
                    Text(
                        text = projectName,
                        style = MaterialTheme.typography.titleMedium,
                        fontWeight = FontWeight.SemiBold,
                        color = palette.text,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                    if (projectCounts != null) {
                        Text(
                            text = "${projectCounts[0]} of ${projectCounts[1]} files read",
                            style = MaterialTheme.typography.labelSmall,
                            color = palette.textMuted
                        )
                    }
                }
                Row(verticalAlignment = Alignment.CenterVertically) {
                    IconButton(onClick = { confirmReset = true }, enabled = readPaths.isNotEmpty()) {
                        Icon(
                            imageVector = Icons.Outlined.RestartAlt,
                            contentDescription = "Reset read marks",
                            tint = if (readPaths.isNotEmpty()) palette.textMuted else palette.textMuted.copy(alpha = 0.35f)
                        )
                    }
                    IconButton(onClick = { onToggleShowIgnored(!showIgnoredFiles) }) {
                        Icon(
                            imageVector = if (showIgnoredFiles) Icons.Outlined.Visibility else Icons.Outlined.VisibilityOff,
                            contentDescription = if (showIgnoredFiles) "Hide ignored files" else "Show ignored files",
                            tint = palette.textMuted
                        )
                    }
                    IconButton(onClick = {
                        onDismiss()
                        onOpenFuzzyFinder()
                    }) {
                        Icon(
                            imageVector = Icons.Outlined.Search,
                            contentDescription = "Fuzzy file finder",
                            tint = palette.accent
                        )
                    }
                }
            }

            // Breadcrumb bar
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .horizontalScroll(rememberScrollState())
                    .padding(horizontal = 16.dp, vertical = 6.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                Text(
                    text = "root",
                    style = MaterialTheme.typography.labelMedium,
                    color = if (focusDir.isRoot) palette.accent else palette.textMuted,
                    fontWeight = if (focusDir.isRoot) FontWeight.Bold else FontWeight.Normal,
                    modifier = Modifier
                        .clickable { focusDir = VPath.ROOT }
                        .padding(horizontal = 4.dp, vertical = 2.dp)
                )
                val segs = focusDir.segments
                segs.forEachIndexed { idx, seg ->
                    Icon(
                        Icons.Outlined.ChevronRight,
                        contentDescription = null,
                        tint = palette.textMuted,
                        modifier = Modifier.size(16.dp)
                    )
                    val target = VPath.parse(segs.take(idx + 1).joinToString("/"))
                    val isLast = idx == segs.lastIndex
                    Text(
                        text = seg,
                        style = MaterialTheme.typography.labelMedium,
                        color = if (isLast) palette.accent else palette.textMuted,
                        fontWeight = if (isLast) FontWeight.Bold else FontWeight.Normal,
                        modifier = Modifier
                            .clickable { focusDir = target }
                            .padding(horizontal = 4.dp, vertical = 2.dp)
                    )
                }
            }

            HorizontalDivider(color = palette.surfaceElevated)

            LazyColumn(
                modifier = Modifier
                    .fillMaxWidth()
                    .weight(1f)
            ) {
                items(rows, key = { it.entry.path.value }) { row ->
                    val entry = row.entry
                    val isCurrent = entry.path == currentFilePath
                    val a11yDesc = if (entry.isDirectory) {
                        "Folder ${entry.name}, ${if (row.isExpanded) "expanded" else "collapsed"}"
                    } else {
                        "File ${entry.name}"
                    }
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .semantics(mergeDescendants = true) { contentDescription = a11yDesc }
                            .combinedClickable(
                                onClick = {
                                    if (entry.isDirectory) {
                                        val next = !row.isExpanded
                                        expandedDirs[entry.path] = next
                                        if (next && !childrenCache.containsKey(entry.path)) {
                                            scope.launch {
                                                childrenCache[entry.path] = fs.list(entry.path)
                                            }
                                        }
                                    } else {
                                        onSelectFile(entry.path)
                                        onDismiss()
                                    }
                                },
                                onLongClick = {
                                    if (entry.isDirectory) {
                                        folderForRead = entry.path
                                    } else {
                                        onSetRead(listOf(entry.path), entry.path.value !in readPaths)
                                    }
                                }
                            )
                            .padding(
                                start = (16 + row.depth * 18).dp,
                                end = 16.dp,
                                top = 11.dp,
                                bottom = 11.dp
                            ),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Icon(
                            imageVector = iconForEntry(entry, row.isExpanded),
                            contentDescription = null,
                            tint = when {
                                isCurrent -> palette.accent
                                entry.isDirectory -> palette.accent.copy(alpha = 0.85f)
                                else -> palette.textMuted
                            },
                            modifier = Modifier.size(20.dp)
                        )
                        Spacer(modifier = Modifier.width(10.dp))
                        val fileRead = !entry.isDirectory && entry.path.value in readPaths
                        val counts = if (entry.isDirectory) folderCounts[entry.path.value] else null
                        Text(
                            text = entry.name,
                            style = MaterialTheme.typography.bodyMedium,
                            color = when {
                                isCurrent -> palette.accent
                                fileRead -> palette.textMuted
                                else -> palette.text
                            },
                            fontWeight = if (isCurrent) FontWeight.SemiBold else FontWeight.Normal,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis,
                            modifier = Modifier.weight(1f)
                        )
                        if (counts != null && counts[1] > 0) {
                            if (counts[0] == counts[1]) {
                                ReadCheck()
                            } else if (counts[0] > 0) {
                                Text(
                                    text = "${counts[0]}/${counts[1]}",
                                    style = MaterialTheme.typography.labelSmall,
                                    color = palette.textMuted
                                )
                            }
                        } else if (fileRead) {
                            ReadCheck()
                        }
                    }
                }
            }
        }
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun QuickSwitcherSheet(
    recentFiles: List<RecentFileEntity>,
    siblingFiles: List<VEntry>,
    sameStemFiles: List<VEntry>,
    currentFilePath: VPath?,
    readPaths: Set<String> = emptySet(),
    onSelectFile: (VPath) -> Unit,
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
                .heightIn(max = 540.dp)
                .padding(bottom = 16.dp)
        ) {
            Text(
                text = "Quick Switcher",
                style = MaterialTheme.typography.titleMedium,
                fontWeight = FontWeight.SemiBold,
                color = palette.text,
                modifier = Modifier.padding(horizontal = 16.dp, vertical = 8.dp)
            )
            LazyColumn(modifier = Modifier.fillMaxWidth()) {
                if (sameStemFiles.isNotEmpty()) {
                    item { SectionHeader("Related (Same Stem)") }
                    items(sameStemFiles, key = { "stem:${it.path.value}" }) { entry ->
                        SwitcherRow(
                            title = entry.name,
                            subtitle = entry.path.value,
                            isCurrent = entry.path == currentFilePath,
                            isRead = entry.path.value in readPaths,
                            onClick = {
                                onSelectFile(entry.path)
                                onDismiss()
                            }
                        )
                    }
                }
                if (recentFiles.isNotEmpty()) {
                    item { SectionHeader("Recent in Project") }
                    items(recentFiles, key = { "rec:${it.relativePath}" }) { rec ->
                        val p = VPath.parse(rec.relativePath)
                        SwitcherRow(
                            title = rec.fileName,
                            subtitle = rec.relativePath,
                            isCurrent = p == currentFilePath,
                            isRead = rec.relativePath in readPaths,
                            isRecent = true,
                            onClick = {
                                onSelectFile(p)
                                onDismiss()
                            }
                        )
                    }
                }
                if (siblingFiles.isNotEmpty()) {
                    item { SectionHeader("Siblings in Folder") }
                    items(siblingFiles, key = { "sib:${it.path.value}" }) { entry ->
                        SwitcherRow(
                            title = entry.name,
                            subtitle = entry.path.value,
                            isCurrent = entry.path == currentFilePath,
                            isRead = entry.path.value in readPaths,
                            onClick = {
                                onSelectFile(entry.path)
                                onDismiss()
                            }
                        )
                    }
                }
            }
        }
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun FuzzyFinderSheet(
    allFiles: List<VEntry>,
    readPaths: Set<String> = emptySet(),
    onSelectFile: (VPath) -> Unit,
    onDismiss: () -> Unit
) {
    val palette = LocalReaderPalette.current
    var query by remember { mutableStateOf("") }
    val focusRequester = remember { FocusRequester() }
    val keyboard = LocalSoftwareKeyboardController.current

    LaunchedEffect(Unit) {
        focusRequester.requestFocus()
    }

    val filtered = remember(query, allFiles) {
        if (query.isBlank()) {
            allFiles.take(60)
        } else {
            val q = query.trim().lowercase()
            allFiles.mapNotNull { entry ->
                val score = fuzzyScore(q, entry.path.value.lowercase())
                if (score > 0) entry to score else null
            }.sortedByDescending { it.second }.take(60).map { it.first }
        }
    }

    ModalBottomSheet(
        onDismissRequest = {
            keyboard?.hide()
            onDismiss()
        },
        containerColor = palette.surface
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .fillMaxHeight(0.8f)
                .padding(horizontal = 16.dp)
        ) {
            OutlinedTextField(
                value = query,
                onValueChange = { query = it },
                placeholder = { Text("Fuzzy find file path...") },
                singleLine = true,
                shape = RoundedCornerShape(14.dp),
                colors = OutlinedTextFieldDefaults.colors(
                    focusedBorderColor = palette.accent,
                    unfocusedBorderColor = palette.border
                ),
                leadingIcon = { Icon(Icons.Outlined.Search, contentDescription = null) },
                modifier = Modifier
                    .fillMaxWidth()
                    .focusRequester(focusRequester)
            )
            Spacer(modifier = Modifier.height(8.dp))
            LazyColumn(modifier = Modifier.weight(1f)) {
                items(filtered, key = { it.path.value }) { entry ->
                    SwitcherRow(
                        title = entry.name,
                        subtitle = entry.path.value,
                        isCurrent = false,
                        isRead = entry.path.value in readPaths,
                        onClick = {
                            keyboard?.hide()
                            onSelectFile(entry.path)
                            onDismiss()
                        }
                    )
                }
            }
        }
    }
}

private fun filesUnder(files: List<VEntry>, dir: VPath): List<VPath> {
    val prefix = if (dir.isRoot) "" else dir.value + "/"
    return files.mapNotNull { f -> f.path.takeIf { it.value.startsWith(prefix) } }
}

@Composable
private fun ReadCheck() {
    val palette = LocalReaderPalette.current
    Icon(
        imageVector = Icons.Outlined.CheckCircle,
        contentDescription = "Read",
        tint = palette.accent,
        modifier = Modifier.padding(start = 8.dp).size(16.dp)
    )
}

@Composable
private fun SectionHeader(title: String) {
    val palette = LocalReaderPalette.current
    Text(
        text = title,
        style = MaterialTheme.typography.labelMedium,
        color = palette.accent,
        fontWeight = FontWeight.SemiBold,
        modifier = Modifier.padding(horizontal = 16.dp, vertical = 8.dp)
    )
}

@Composable
private fun SwitcherRow(
    title: String,
    subtitle: String,
    isCurrent: Boolean,
    isRecent: Boolean = false,
    isRead: Boolean = false,
    onClick: () -> Unit
) {
    val palette = LocalReaderPalette.current
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .clickable(onClick = onClick)
            .padding(horizontal = 16.dp, vertical = 10.dp),
        verticalAlignment = Alignment.CenterVertically
    ) {
        Icon(
            imageVector = if (isRecent) Icons.Outlined.History else Icons.Outlined.Description,
            contentDescription = null,
            tint = if (isCurrent) palette.accent else palette.textMuted,
            modifier = Modifier.size(18.dp)
        )
        Spacer(modifier = Modifier.width(10.dp))
        Column(modifier = Modifier.weight(1f)) {
            Text(
                text = title,
                style = MaterialTheme.typography.bodyMedium,
                color = if (isCurrent) palette.accent else palette.text,
                fontWeight = if (isCurrent) FontWeight.SemiBold else FontWeight.Normal,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis
            )
            Text(
                text = subtitle,
                style = MaterialTheme.typography.labelSmall,
                color = palette.textMuted,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis
            )
        }
        if (isRead) ReadCheck()
    }
}

private fun iconForEntry(entry: VEntry, isExpanded: Boolean) = when {
    entry.isDirectory -> if (isExpanded) Icons.Outlined.FolderOpen else Icons.Outlined.Folder
    entry.name.substringAfterLast('.', "").lowercase() in setOf("png", "jpg", "jpeg", "gif", "webp", "svg") ->
        Icons.Outlined.Image
    entry.name.substringAfterLast('.', "").lowercase() in setOf("kt", "java", "py", "js", "ts", "go", "rs", "c", "cpp", "cs", "swift") ->
        Icons.Outlined.Code
    else -> Icons.Outlined.Description
}

private fun fuzzyScore(query: String, target: String): Int {
    if (query.isEmpty()) return 1
    var qi = 0
    var score = 0
    var consecutive = 0
    for (ti in target.indices) {
        if (qi < query.length && target[ti] == query[qi]) {
            qi++
            consecutive++
            score += 1 + consecutive * 2
            if (ti == 0 || target[ti - 1] == '/' || target[ti - 1] == '.' || target[ti - 1] == '_') {
                score += 5
            }
        } else {
            consecutive = 0
        }
    }
    return if (qi == query.length) score else 0
}
