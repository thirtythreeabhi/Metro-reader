package com.metroreader.feature.library

import androidx.compose.foundation.ExperimentalFoundationApi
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
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.Archive
import androidx.compose.material.icons.outlined.Description
import androidx.compose.material.icons.outlined.Folder
import androidx.compose.material.icons.outlined.History
import androidx.compose.material.icons.outlined.LinkOff
import androidx.compose.material.icons.outlined.PlayArrow
import androidx.compose.material.icons.outlined.Settings
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.FilledTonalButton
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.metroreader.core.design.LocalReaderPalette
import com.metroreader.data.ProjectRootEntity
import com.metroreader.data.RecentFileEntity
import com.metroreader.data.RootSourceType

@Composable
fun LibraryScreen(
    roots: List<ProjectRootEntity>,
    recentFiles: List<RecentFileEntity> = emptyList(),
    onOpenFolder: () -> Unit,
    onOpenFileOrArchive: () -> Unit,
    onOpenRoot: (ProjectRootEntity, Boolean) -> Unit, // (root, resumeLast)
    onOpenRecent: (RecentFileEntity) -> Unit = {},
    onRelinkRoot: (ProjectRootEntity) -> Unit,
    onRemoveRoot: (ProjectRootEntity) -> Unit,
    onOpenSettings: () -> Unit
) {
    val palette = LocalReaderPalette.current
    var rootToDelete by remember { mutableStateOf<ProjectRootEntity?>(null) }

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
            // Minimal header
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 20.dp, vertical = 16.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.SpaceBetween
            ) {
                Column {
                    Text(
                        text = "Metro Reader",
                        style = MaterialTheme.typography.headlineSmall,
                        fontWeight = FontWeight.Bold,
                        color = palette.text
                    )
                    Text(
                        text = "Offline, zero-touch code viewer",
                        style = MaterialTheme.typography.bodySmall,
                        color = palette.textMuted
                    )
                }
                IconButton(onClick = onOpenSettings) {
                    Icon(
                        imageVector = Icons.Outlined.Settings,
                        contentDescription = "Settings",
                        tint = palette.text
                    )
                }
            }

            // Roots list
            Box(modifier = Modifier.weight(1f).fillMaxWidth()) {
                if (roots.isEmpty()) {
                    Column(
                        modifier = Modifier
                            .fillMaxSize()
                            .padding(32.dp),
                        verticalArrangement = Arrangement.Center,
                        horizontalAlignment = Alignment.CenterHorizontally
                    ) {
                        Icon(
                            imageVector = Icons.Outlined.Folder,
                            contentDescription = null,
                            modifier = Modifier.size(56.dp),
                            tint = palette.textMuted
                        )
                        Spacer(modifier = Modifier.height(16.dp))
                        Text(
                            text = "No projects yet",
                            style = MaterialTheme.typography.titleMedium,
                            color = palette.text
                        )
                        Spacer(modifier = Modifier.height(8.dp))
                        Text(
                            text = "Open a folder, a GitHub .zip / .tar.gz archive, or a single source file using the buttons below.",
                            style = MaterialTheme.typography.bodyMedium,
                            color = palette.textMuted
                        )
                    }
                } else {
                    LazyColumn(
                        contentPadding = PaddingValues(horizontal = 16.dp, vertical = 8.dp),
                        verticalArrangement = Arrangement.spacedBy(10.dp)
                    ) {
                        items(roots, key = { it.rootId }) { root ->
                            RootCard(
                                root = root,
                                onClick = { onOpenRoot(root, false) },
                                onResume = { onOpenRoot(root, true) },
                                onRelink = { onRelinkRoot(root) },
                                onLongPress = { rootToDelete = root }
                            )
                        }
                        if (recentFiles.isNotEmpty()) {
                            item {
                                Spacer(modifier = Modifier.height(8.dp))
                                Text(
                                    text = "Recent Files",
                                    style = MaterialTheme.typography.titleSmall,
                                    fontWeight = FontWeight.SemiBold,
                                    color = palette.accent,
                                    modifier = Modifier.padding(horizontal = 4.dp, vertical = 4.dp)
                                )
                            }
                            items(recentFiles.take(15), key = { "rec:${it.rootId}:${it.relativePath}" }) { rec ->
                                val rootName = roots.firstOrNull { it.rootId == rec.rootId }?.displayName ?: "Project"
                                Surface(
                                    onClick = { onOpenRecent(rec) },
                                    color = palette.surface,
                                    shape = RoundedCornerShape(10.dp),
                                    modifier = Modifier.fillMaxWidth()
                                ) {
                                    Row(
                                        modifier = Modifier
                                            .fillMaxWidth()
                                            .padding(horizontal = 12.dp, vertical = 10.dp),
                                        verticalAlignment = Alignment.CenterVertically
                                    ) {
                                        Icon(
                                            imageVector = Icons.Outlined.History,
                                            contentDescription = null,
                                            tint = palette.textMuted,
                                            modifier = Modifier.size(18.dp)
                                        )
                                        Spacer(modifier = Modifier.width(10.dp))
                                        Column(modifier = Modifier.weight(1f)) {
                                            Text(
                                                text = rec.fileName,
                                                style = MaterialTheme.typography.bodyMedium,
                                                color = palette.text,
                                                maxLines = 1,
                                                overflow = TextOverflow.Ellipsis
                                            )
                                            Text(
                                                text = "$rootName • ${rec.relativePath}",
                                                style = MaterialTheme.typography.labelSmall,
                                                color = palette.textMuted,
                                                maxLines = 1,
                                                overflow = TextOverflow.Ellipsis
                                            )
                                        }
                                    }
                                }
                            }
                        }
                    }
                }
            }

            // Bottom thumb-zone action bar
            Surface(
                color = palette.surface,
                tonalElevation = 3.dp,
                shadowElevation = 6.dp
            ) {
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(horizontal = 16.dp, vertical = 14.dp),
                    horizontalArrangement = Arrangement.spacedBy(12.dp)
                ) {
                    Button(
                        onClick = onOpenFolder,
                        modifier = Modifier
                            .weight(1f)
                            .height(50.dp),
                        shape = RoundedCornerShape(14.dp)
                    ) {
                        Icon(Icons.Outlined.Folder, contentDescription = null, modifier = Modifier.size(20.dp))
                        Spacer(modifier = Modifier.width(8.dp))
                        Text("Open Folder", maxLines = 1)
                    }
                    FilledTonalButton(
                        onClick = onOpenFileOrArchive,
                        modifier = Modifier
                            .weight(1f)
                            .height(50.dp),
                        shape = RoundedCornerShape(14.dp)
                    ) {
                        Icon(Icons.Outlined.Archive, contentDescription = null, modifier = Modifier.size(20.dp))
                        Spacer(modifier = Modifier.width(8.dp))
                        Text("File / ZIP", maxLines = 1)
                    }
                }
            }
        }
    }

    rootToDelete?.let { target ->
        AlertDialog(
            onDismissRequest = { rootToDelete = null },
            title = { Text("Remove ${target.displayName}?") },
            text = { Text("This removes the project from your library and releases its folder/file permission.") },
            confirmButton = {
                TextButton(
                    onClick = {
                        onRemoveRoot(target)
                        rootToDelete = null
                    }
                ) {
                    Text("Remove")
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

@OptIn(ExperimentalFoundationApi::class)
@Composable
private fun RootCard(
    root: ProjectRootEntity,
    onClick: () -> Unit,
    onResume: () -> Unit,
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

    Card(
        modifier = Modifier
            .fillMaxWidth()
            .combinedClickable(
                onClick = { if (root.isUnavailable) onRelink() else onClick() },
                onLongClick = onLongPress
            ),
        colors = CardDefaults.cardColors(containerColor = palette.surface),
        shape = RoundedCornerShape(14.dp)
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(14.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            Icon(
                imageVector = if (root.isUnavailable) Icons.Outlined.LinkOff else icon,
                contentDescription = null,
                tint = if (root.isUnavailable) MaterialTheme.colorScheme.error else palette.accent,
                modifier = Modifier.size(28.dp)
            )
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
                val sizeLabel = root.sizeBytes?.let { " • ${formatBytes(it)}" } ?: ""
                Text(
                    text = if (root.isUnavailable) "${sourceType.displayName} • Unavailable" else "${sourceType.displayName}$sizeLabel",
                    style = MaterialTheme.typography.bodySmall,
                    color = if (root.isUnavailable) MaterialTheme.colorScheme.error else palette.textMuted
                )
                if (!root.lastReadPath.isNullOrBlank()) {
                    Text(
                        text = "last read: ${root.lastReadPath}",
                        style = MaterialTheme.typography.labelSmall,
                        color = palette.textMuted,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                }
            }
            Spacer(modifier = Modifier.width(8.dp))
            if (root.isUnavailable) {
                OutlinedButton(onClick = onRelink, contentPadding = PaddingValues(horizontal = 12.dp, vertical = 6.dp)) {
                    Text("Re-link")
                }
            } else if (!root.lastReadPath.isNullOrBlank()) {
                FilledTonalButton(onClick = onResume, contentPadding = PaddingValues(horizontal = 12.dp, vertical = 6.dp)) {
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
