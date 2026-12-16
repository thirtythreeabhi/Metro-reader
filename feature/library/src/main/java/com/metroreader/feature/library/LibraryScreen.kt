package com.metroreader.feature.library

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.ExperimentalFoundationApi
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.combinedClickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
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
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.Archive
import androidx.compose.material.icons.outlined.Close
import androidx.compose.material.icons.outlined.CloudDownload
import androidx.compose.material.icons.outlined.Code
import androidx.compose.material.icons.outlined.ContentPaste
import androidx.compose.material.icons.outlined.Description
import androidx.compose.material.icons.outlined.Folder
import androidx.compose.material.icons.outlined.Link
import androidx.compose.material.icons.outlined.LinkOff
import androidx.compose.material.icons.outlined.PlayArrow
import androidx.compose.material.icons.outlined.Settings
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FilledTonalButton
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.OutlinedTextFieldDefaults
import androidx.compose.material3.Surface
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
import androidx.compose.ui.platform.LocalClipboardManager
import androidx.compose.ui.platform.LocalSoftwareKeyboardController
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.metroreader.core.design.CodeFontFamily
import com.metroreader.core.design.LocalReaderPalette
import com.metroreader.data.ProjectRootEntity
import com.metroreader.data.RecentFileEntity
import com.metroreader.data.RepoDownloader
import com.metroreader.data.RootSourceType

@Composable
fun LibraryScreen(
    roots: List<ProjectRootEntity>,
    recentFiles: List<RecentFileEntity> = emptyList(),
    onOpenFolder: () -> Unit,
    onOpenFileOrArchive: () -> Unit,
    onDownloadRepoUrl: (String) -> Unit = {},
    downloadUrlFor: (ProjectRootEntity) -> String?,
    onOpenRoot: (ProjectRootEntity, Boolean) -> Unit, // (root, resumeLast)
    onOpenRecent: (RecentFileEntity) -> Unit = {},
    onRelinkRoot: (ProjectRootEntity) -> Unit,
    onRemoveRoot: (ProjectRootEntity) -> Unit,
    onOpenSettings: () -> Unit
) {
    val palette = LocalReaderPalette.current
    val clipboard = LocalClipboardManager.current
    var rootToDelete by remember { mutableStateOf<ProjectRootEntity?>(null) }
    var showRepoUrlSheet by remember { mutableStateOf(false) }

    val clipboardRepoCandidate = remember(roots) {
        clipboard.getText()?.text?.trim()?.takeIf { RepoDownloader.isRecognizableRepoInput(it) }
    }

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
            // Modern header
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 20.dp, vertical = 14.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.SpaceBetween
            ) {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Box(
                        modifier = Modifier
                            .size(40.dp)
                            .clip(RoundedCornerShape(12.dp))
                            .background(palette.accentMuted)
                            .border(1.dp, palette.accent.copy(alpha = 0.35f), RoundedCornerShape(12.dp)),
                        contentAlignment = Alignment.Center
                    ) {
                        Icon(
                            imageVector = Icons.Outlined.Code,
                            contentDescription = null,
                            tint = palette.accent,
                            modifier = Modifier.size(22.dp)
                        )
                    }
                    Spacer(Modifier.width(12.dp))
                    Column {
                        Text(
                            text = "Metro Reader",
                            style = MaterialTheme.typography.titleLarge,
                            fontWeight = FontWeight.Bold,
                            color = palette.text
                        )
                        Text(
                            text = "Zero-touch code & docs reader",
                            style = MaterialTheme.typography.bodySmall,
                            color = palette.textMuted
                        )
                    }
                }
                Surface(
                    onClick = onOpenSettings,
                    shape = CircleShape,
                    color = palette.surface,
                    border = BorderStroke(1.dp, palette.borderSubtle),
                    modifier = Modifier.size(42.dp)
                ) {
                    Box(contentAlignment = Alignment.Center) {
                        Icon(
                            imageVector = Icons.Outlined.Settings,
                            contentDescription = "Settings",
                            tint = palette.text,
                            modifier = Modifier.size(20.dp)
                        )
                    }
                }
            }

            // Prominent Paste Repo URL bar
            Surface(
                onClick = { showRepoUrlSheet = true },
                color = palette.surface,
                shape = RoundedCornerShape(14.dp),
                border = BorderStroke(1.dp, palette.border),
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 16.dp)
            ) {
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(horizontal = 14.dp, vertical = 12.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Icon(
                        imageVector = Icons.Outlined.Link,
                        contentDescription = null,
                        tint = palette.accent,
                        modifier = Modifier.size(20.dp)
                    )
                    Spacer(Modifier.width(10.dp))
                    Text(
                        text = "Paste GitHub URL or owner/repo…",
                        style = MaterialTheme.typography.bodyMedium,
                        color = palette.textMuted,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                        modifier = Modifier.weight(1f)
                    )
                    Surface(
                        color = palette.accentMuted,
                        shape = RoundedCornerShape(8.dp)
                    ) {
                        Text(
                            text = "Clone ZIP",
                            style = MaterialTheme.typography.labelSmall,
                            color = palette.accent,
                            fontWeight = FontWeight.SemiBold,
                            modifier = Modifier.padding(horizontal = 8.dp, vertical = 4.dp)
                        )
                    }
                }
            }

            // 1-tap clipboard repo suggestion
            if (clipboardRepoCandidate != null) {
                Spacer(Modifier.height(8.dp))
                Surface(
                    onClick = { onDownloadRepoUrl(clipboardRepoCandidate) },
                    color = palette.accentMuted,
                    shape = RoundedCornerShape(12.dp),
                    border = BorderStroke(1.dp, palette.accent.copy(alpha = 0.4f)),
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(horizontal = 16.dp)
                ) {
                    Row(
                        modifier = Modifier.padding(horizontal = 12.dp, vertical = 9.dp),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Icon(
                            imageVector = Icons.Outlined.CloudDownload,
                            contentDescription = null,
                            tint = palette.accent,
                            modifier = Modifier.size(18.dp)
                        )
                        Spacer(Modifier.width(8.dp))
                        Text(
                            text = "Open copied repo: $clipboardRepoCandidate",
                            style = MaterialTheme.typography.labelMedium,
                            color = palette.accent,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis,
                            modifier = Modifier.weight(1f)
                        )
                    }
                }
            }

            Spacer(Modifier.height(10.dp))

            // Main scrollable area
            Box(modifier = Modifier.weight(1f).fillMaxWidth()) {
                if (roots.isEmpty()) {
                    Column(
                        modifier = Modifier
                            .fillMaxSize()
                            .padding(32.dp),
                        verticalArrangement = Arrangement.Center,
                        horizontalAlignment = Alignment.CenterHorizontally
                    ) {
                        Box(
                            modifier = Modifier
                                .size(68.dp)
                                .clip(RoundedCornerShape(20.dp))
                                .background(palette.surface)
                                .border(1.dp, palette.borderSubtle, RoundedCornerShape(20.dp)),
                            contentAlignment = Alignment.Center
                        ) {
                            Icon(
                                imageVector = Icons.Outlined.Folder,
                                contentDescription = null,
                                modifier = Modifier.size(34.dp),
                                tint = palette.accent
                            )
                        }
                        Spacer(modifier = Modifier.height(16.dp))
                        Text(
                            text = "No projects yet",
                            style = MaterialTheme.typography.titleMedium,
                            color = palette.text
                        )
                        Spacer(modifier = Modifier.height(6.dp))
                        Text(
                            text = "Paste a GitHub repo link above, or open a local folder, .zip, .tar.gz, or source file.",
                            style = MaterialTheme.typography.bodyMedium,
                            color = palette.textMuted
                        )
                    }
                } else {
                    LazyColumn(
                        contentPadding = PaddingValues(horizontal = 16.dp, vertical = 6.dp),
                        verticalArrangement = Arrangement.spacedBy(10.dp)
                    ) {
                        if (recentFiles.isNotEmpty()) {
                            item {
                                Text(
                                    text = "RECENT FILES",
                                    style = MaterialTheme.typography.labelSmall,
                                    color = palette.textMuted,
                                    fontWeight = FontWeight.SemiBold,
                                    modifier = Modifier.padding(start = 2.dp, bottom = 6.dp)
                                )
                                LazyRow(
                                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                                ) {
                                    items(recentFiles.take(15), key = { "rec:${it.rootId}:${it.relativePath}" }) { rec ->
                                        val rootName = roots.firstOrNull { it.rootId == rec.rootId }?.displayName ?: "Project"
                                        val ext = rec.fileName.substringAfterLast('.', "").uppercase().take(4)
                                        Surface(
                                            onClick = { onOpenRecent(rec) },
                                            color = palette.surface,
                                            shape = RoundedCornerShape(12.dp),
                                            border = BorderStroke(1.dp, palette.borderSubtle),
                                            modifier = Modifier.width(172.dp)
                                        ) {
                                            Column(modifier = Modifier.padding(10.dp)) {
                                                Row(verticalAlignment = Alignment.CenterVertically) {
                                                    if (ext.isNotEmpty()) {
                                                        Surface(
                                                            color = palette.accentMuted,
                                                            shape = RoundedCornerShape(6.dp)
                                                        ) {
                                                            Text(
                                                                text = ext,
                                                                style = MaterialTheme.typography.labelSmall,
                                                                fontFamily = CodeFontFamily,
                                                                color = palette.accent,
                                                                modifier = Modifier.padding(horizontal = 5.dp, vertical = 1.dp)
                                                            )
                                                        }
                                                        Spacer(Modifier.width(6.dp))
                                                    }
                                                    Text(
                                                        text = rec.fileName,
                                                        style = MaterialTheme.typography.bodySmall,
                                                        fontWeight = FontWeight.SemiBold,
                                                        color = palette.text,
                                                        maxLines = 1,
                                                        overflow = TextOverflow.Ellipsis
                                                    )
                                                }
                                                Spacer(Modifier.height(4.dp))
                                                Text(
                                                    text = rootName,
                                                    style = MaterialTheme.typography.labelSmall,
                                                    color = palette.textMuted,
                                                    maxLines = 1,
                                                    overflow = TextOverflow.Ellipsis
                                                )
                                            }
                                        }
                                    }
                                }
                                Spacer(Modifier.height(10.dp))
                            }
                        }

                        item {
                            Text(
                                text = "PROJECTS",
                                style = MaterialTheme.typography.labelSmall,
                                color = palette.textMuted,
                                fontWeight = FontWeight.SemiBold,
                                modifier = Modifier.padding(start = 2.dp, bottom = 2.dp)
                            )
                        }

                        items(roots, key = { it.rootId }) { root ->
                            RootCard(
                                root = root,
                                onClick = { onOpenRoot(root, false) },
                                onResume = { onOpenRoot(root, true) },
                                onUpdate = downloadUrlFor(root)?.let { url -> { onDownloadRepoUrl(url) } },
                                onRelink = { onRelinkRoot(root) },
                                onLongPress = { rootToDelete = root }
                            )
                        }
                    }
                }
            }

            // Bottom thumb-zone dock
            Surface(
                color = palette.surface,
                tonalElevation = 0.dp
            ) {
                Column {
                    HorizontalDivider(color = palette.borderSubtle)
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(horizontal = 14.dp, vertical = 12.dp),
                        horizontalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        Button(
                            onClick = { showRepoUrlSheet = true },
                            modifier = Modifier
                                .weight(1.1f)
                                .height(48.dp),
                            shape = RoundedCornerShape(13.dp),
                            contentPadding = PaddingValues(horizontal = 10.dp)
                        ) {
                            Icon(Icons.Outlined.CloudDownload, contentDescription = null, modifier = Modifier.size(18.dp))
                            Spacer(modifier = Modifier.width(6.dp))
                            Text("Repo URL", maxLines = 1, overflow = TextOverflow.Ellipsis)
                        }
                        FilledTonalButton(
                            onClick = onOpenFolder,
                            modifier = Modifier
                                .weight(0.95f)
                                .height(48.dp),
                            shape = RoundedCornerShape(13.dp),
                            colors = ButtonDefaults.filledTonalButtonColors(
                                containerColor = palette.surfaceElevated,
                                contentColor = palette.text
                            ),
                            contentPadding = PaddingValues(horizontal = 10.dp)
                        ) {
                            Icon(Icons.Outlined.Folder, contentDescription = null, modifier = Modifier.size(18.dp))
                            Spacer(modifier = Modifier.width(6.dp))
                            Text("Folder", maxLines = 1, overflow = TextOverflow.Ellipsis)
                        }
                        FilledTonalButton(
                            onClick = onOpenFileOrArchive,
                            modifier = Modifier
                                .weight(1f)
                                .height(48.dp),
                            shape = RoundedCornerShape(13.dp),
                            colors = ButtonDefaults.filledTonalButtonColors(
                                containerColor = palette.surfaceElevated,
                                contentColor = palette.text
                            ),
                            contentPadding = PaddingValues(horizontal = 10.dp)
                        ) {
                            Icon(Icons.Outlined.Archive, contentDescription = null, modifier = Modifier.size(18.dp))
                            Spacer(modifier = Modifier.width(6.dp))
                            Text("File / ZIP", maxLines = 1, overflow = TextOverflow.Ellipsis)
                        }
                    }
                }
            }
        }
    }

    if (showRepoUrlSheet) {
        RepoUrlSheet(
            onSubmit = { url ->
                showRepoUrlSheet = false
                onDownloadRepoUrl(url)
            },
            onDismiss = { showRepoUrlSheet = false }
        )
    }

    rootToDelete?.let { target ->
        AlertDialog(
            onDismissRequest = { rootToDelete = null },
            title = { Text("Remove ${target.displayName}?") },
            text = { Text("This removes the project from your library and releases its local file or permission.") },
            confirmButton = {
                TextButton(
                    onClick = {
                        onRemoveRoot(target)
                        rootToDelete = null
                    }
                ) {
                    Text("Remove", color = palette.danger)
                }
            },
            dismissButton = {
                TextButton(onClick = { rootToDelete = null }) {
                    Text("Cancel")
                }
            }
        )
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun RepoUrlSheet(
    onSubmit: (String) -> Unit,
    onDismiss: () -> Unit
) {
    val palette = LocalReaderPalette.current
    val clipboard = LocalClipboardManager.current
    val keyboard = LocalSoftwareKeyboardController.current
    val focusRequester = remember { FocusRequester() }
    var urlText by remember {
        mutableStateOf(
            clipboard.getText()?.text?.trim()?.takeIf { RepoDownloader.isRecognizableRepoInput(it) } ?: ""
        )
    }

    LaunchedEffect(Unit) {
        focusRequester.requestFocus()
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
                .padding(horizontal = 18.dp)
                .padding(bottom = 24.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            Text(
                text = "Open Repository by URL",
                style = MaterialTheme.typography.titleMedium,
                fontWeight = FontWeight.SemiBold,
                color = palette.text
            )
            Text(
                text = "Paste a GitHub/GitLab link, owner/repo shorthand, or a direct .zip / .tar.gz URL.",
                style = MaterialTheme.typography.bodySmall,
                color = palette.textMuted
            )
            OutlinedTextField(
                value = urlText,
                onValueChange = { urlText = it },
                singleLine = true,
                placeholder = { Text("https://github.com/owner/repo") },
                shape = RoundedCornerShape(14.dp),
                colors = OutlinedTextFieldDefaults.colors(
                    focusedBorderColor = palette.accent,
                    unfocusedBorderColor = palette.border
                ),
                trailingIcon = {
                    if (urlText.isNotEmpty()) {
                        IconButton(onClick = { urlText = "" }) {
                            Icon(Icons.Outlined.Close, contentDescription = "Clear")
                        }
                    }
                },
                keyboardOptions = KeyboardOptions(imeAction = ImeAction.Go),
                keyboardActions = KeyboardActions(
                    onGo = {
                        if (urlText.isNotBlank()) {
                            keyboard?.hide()
                            onSubmit(urlText.trim())
                        }
                    }
                ),
                modifier = Modifier
                    .fillMaxWidth()
                    .focusRequester(focusRequester)
            )
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(10.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                OutlinedButton(
                    onClick = {
                        clipboard.getText()?.text?.trim()?.let { urlText = it }
                    },
                    shape = RoundedCornerShape(12.dp),
                    border = BorderStroke(1.dp, palette.border),
                    modifier = Modifier.height(48.dp)
                ) {
                    Icon(Icons.Outlined.ContentPaste, contentDescription = null, modifier = Modifier.size(18.dp))
                    Spacer(Modifier.width(6.dp))
                    Text("Paste")
                }
                Button(
                    onClick = {
                        if (urlText.isNotBlank()) {
                            keyboard?.hide()
                            onSubmit(urlText.trim())
                        }
                    },
                    enabled = urlText.isNotBlank(),
                    shape = RoundedCornerShape(12.dp),
                    modifier = Modifier
                        .weight(1f)
                        .height(48.dp)
                ) {
                    Icon(Icons.Outlined.CloudDownload, contentDescription = null, modifier = Modifier.size(18.dp))
                    Spacer(Modifier.width(8.dp))
                    Text("Download & Open")
                }
            }
        }
    }
}

@OptIn(ExperimentalFoundationApi::class)
@Composable
private fun RootCard(
    root: ProjectRootEntity,
    onClick: () -> Unit,
    onResume: () -> Unit,
    onUpdate: (() -> Unit)?,
    onRelink: () -> Unit,
    onLongPress: () -> Unit
) {
    val palette = LocalReaderPalette.current
    val sourceType = runCatching { RootSourceType.valueOf(root.sourceType) }.getOrDefault(RootSourceType.SINGLE_FILE)
    val icon = when (sourceType) {
        RootSourceType.FOLDER -> Icons.Outlined.Folder
        RootSourceType.ZIP, RootSourceType.TAR_GZ -> Icons.Outlined.Archive
        RootSourceType.SINGLE_FILE -> Icons.Outlined.Description
    }

    Surface(
        modifier = Modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(16.dp))
            .combinedClickable(
                onClick = { if (root.isUnavailable) onRelink() else onClick() },
                onLongClick = onLongPress
            ),
        color = palette.surface,
        shape = RoundedCornerShape(16.dp),
        border = BorderStroke(1.dp, palette.borderSubtle)
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(14.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            Box(
                modifier = Modifier
                    .size(42.dp)
                    .clip(RoundedCornerShape(11.dp))
                    .background(if (root.isUnavailable) palette.danger.copy(alpha = 0.15f) else palette.accentMuted),
                contentAlignment = Alignment.Center
            ) {
                Icon(
                    imageVector = if (root.isUnavailable) Icons.Outlined.LinkOff else icon,
                    contentDescription = null,
                    tint = if (root.isUnavailable) palette.danger else palette.accent,
                    modifier = Modifier.size(22.dp)
                )
            }
            Spacer(modifier = Modifier.width(12.dp))
            Column(modifier = Modifier.weight(1f)) {
                Text(
                    text = root.displayName,
                    style = MaterialTheme.typography.titleMedium,
                    fontWeight = FontWeight.SemiBold,
                    color = palette.text,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
                Spacer(Modifier.height(3.dp))
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(6.dp)
                ) {
                    Surface(
                        color = palette.surfaceElevated,
                        shape = RoundedCornerShape(6.dp)
                    ) {
                        Text(
                            text = sourceType.displayName,
                            style = MaterialTheme.typography.labelSmall,
                            color = palette.textMuted,
                            modifier = Modifier.padding(horizontal = 6.dp, vertical = 2.dp)
                        )
                    }
                    if (root.isUnavailable) {
                        Text(
                            text = "Unavailable",
                            style = MaterialTheme.typography.labelSmall,
                            color = palette.danger
                        )
                    } else if (root.sizeBytes != null) {
                        Text(
                            text = formatBytes(root.sizeBytes!!),
                            style = MaterialTheme.typography.labelSmall,
                            color = palette.textMuted
                        )
                    }
                }
                if (!root.lastReadPath.isNullOrBlank()) {
                    Spacer(Modifier.height(4.dp))
                    Text(
                        text = root.lastReadPath!!,
                        style = MaterialTheme.typography.labelSmall,
                        fontFamily = CodeFontFamily,
                        color = palette.textMuted,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                }
            }
            Spacer(modifier = Modifier.width(8.dp))
            if (onUpdate != null) {
                TextButton(onClick = onUpdate) { Text("Update") }
            }
            if (root.isUnavailable) {
                OutlinedButton(
                    onClick = onRelink,
                    shape = RoundedCornerShape(10.dp),
                    contentPadding = PaddingValues(horizontal = 12.dp, vertical = 6.dp)
                ) {
                    Text("Re-link")
                }
            } else if (!root.lastReadPath.isNullOrBlank()) {
                FilledTonalButton(
                    onClick = onResume,
                    shape = RoundedCornerShape(10.dp),
                    colors = ButtonDefaults.filledTonalButtonColors(
                        containerColor = palette.accentMuted,
                        contentColor = palette.accent
                    ),
                    contentPadding = PaddingValues(horizontal = 12.dp, vertical = 6.dp)
                ) {
                    Icon(Icons.Outlined.PlayArrow, contentDescription = null, modifier = Modifier.size(16.dp))
                    Spacer(modifier = Modifier.width(4.dp))
                    Text("Resume")
                }
            }
        }
    }
}

private fun formatBytes(bytes: Long): String = when {
    bytes >= 1024L * 1024 * 1024 -> "%.1f GB".format(bytes / (1024.0 * 1024 * 1024))
    bytes >= 1024L * 1024 -> "%.1f MB".format(bytes / (1024.0 * 1024))
    bytes >= 1024L -> "%.1f KB".format(bytes / 1024.0)
    else -> "$bytes B"
}
