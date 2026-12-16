package com.metroreader.app

import android.content.Intent
import android.content.pm.ActivityInfo
import android.net.Uri
import android.os.Build
import android.os.Bundle
import android.view.KeyEvent
import android.view.WindowManager
import androidx.activity.ComponentActivity
import androidx.activity.compose.BackHandler
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.key
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import com.metroreader.core.design.LocalReaderPalette
import com.metroreader.core.design.MetroReaderTheme
import com.metroreader.core.vfs.ArchiveSafetyException
import com.metroreader.core.vfs.SingleFileFs
import com.metroreader.core.vfs.VPath
import com.metroreader.core.vfs.VirtualFs
import com.metroreader.data.ProjectRootEntity
import com.metroreader.data.ReaderSettings
import com.metroreader.data.RootSourceType
import com.metroreader.data.UpdateOutcome
import com.metroreader.data.UpdateStatus
import com.metroreader.feature.handsfree.VolumeCommand
import com.metroreader.feature.handsfree.VolumeKeyController
import com.metroreader.feature.library.LibraryScreen
import com.metroreader.feature.reader.ReaderScreen
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.flow.MutableSharedFlow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

private data class ActiveReaderSession(
    val root: ProjectRootEntity,
    val fs: VirtualFs,
    val initialPath: VPath,
    val sessionId: Long = System.nanoTime()
)

class MainActivity : ComponentActivity() {

    private val volumeCommands = MutableSharedFlow<VolumeCommand>(extraBufferCapacity = 16)
    private val volumeKeyController = VolumeKeyController { cmd ->
        volumeCommands.tryEmit(cmd)
    }
    private val incomingUriFlow = MutableStateFlow<Uri?>(null)

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        enableEdgeToEdge()
        extractIncomingUri(intent)?.let { incomingUriFlow.value = it }

        val app = application as MetroApplication
        val repository = app.repository

        setContent {
            val settings by repository.settings.settings.collectAsState(initial = ReaderSettings())
            val roots by repository.observeRoots().collectAsState(initial = emptyList())
            val allRecents by repository.observeAllRecents().collectAsState(initial = emptyList())
            val incomingUri by incomingUriFlow.collectAsState()
            val scope = rememberCoroutineScope()

            var activeSession by remember { mutableStateOf<ActiveReaderSession?>(null) }
            var savedRootId by rememberSaveable { mutableStateOf<String?>(null) }
            var savedFilePath by rememberSaveable { mutableStateOf<String?>(null) }
            var userExitedToLibrary by rememberSaveable { mutableStateOf(false) }
            var showSettings by remember { mutableStateOf(false) }
            var isLoadingProject by remember { mutableStateOf(false) }
            var copyProgressBytes by remember { mutableStateOf<Long?>(null) }
            var downloadProgress by remember { mutableStateOf<Pair<Long, Long?>?>(null) }
            var downloadJob by remember { mutableStateOf<Job?>(null) }
            var pendingLargeArchive by remember { mutableStateOf<Pair<ProjectRootEntity, Boolean>?>(null) }
            var pendingSameProjectMatch by remember { mutableStateOf<Pair<Uri, ProjectRootEntity>?>(null) }
            var errorMessage by remember { mutableStateOf<String?>(null) }
            var rootToRelink by remember { mutableStateOf<ProjectRootEntity?>(null) }
            val readCounts by repository.observeReadCounts().collectAsState(initial = emptyMap())
            var updateStatuses by remember { mutableStateOf<Map<String, UpdateStatus>>(emptyMap()) }
            var isCheckingUpdates by remember { mutableStateOf(false) }
            var updatingRootIds by remember { mutableStateOf<Set<String>>(emptySet()) }
            var updateReport by remember { mutableStateOf<List<UpdateOutcome>?>(null) }

            // Sync volume key controller with active screen & settings
            LaunchedEffect(activeSession, showSettings, settings) {
                volumeKeyController.isActive = activeSession != null && !showSettings
                volumeKeyController.volumePagingEnabled = settings.volumePagingEnabled
                volumeKeyController.doublePressAutoScrollEnabled = settings.volumeDoublePressAutoScroll
                volumeKeyController.invertKeys = settings.invertVolumeKeys
                volumeKeyController.longPressOutlineJump = settings.volumeLongPressOutlineJump
            }

            // Close VirtualFs whenever a session ends or is replaced
            DisposableEffect(activeSession) {
                val sessionToClose = activeSession
                onDispose {
                    sessionToClose?.fs?.close()
                }
            }

            fun openRoot(
                root: ProjectRootEntity,
                resumeLast: Boolean,
                confirmLarge: Boolean = false,
                explicitPath: VPath? = null
            ) {
                scope.launch {
                    isLoadingProject = true
                    copyProgressBytes = null
                    try {
                        val fs = repository.openVirtualFs(
                            root = root,
                            confirmLargeArchive = confirmLarge,
                            onCopyProgress = { copied, _ -> copyProgressBytes = copied }
                        )
                        val initialPath = explicitPath ?: withContext(Dispatchers.IO) {
                            resolveInitialPath(fs, root, resumeLast)
                        }
                        if (initialPath == null) {
                            fs.close()
                            errorMessage = "No readable files found in ${root.displayName}."
                        } else {
                            userExitedToLibrary = false
                            savedRootId = root.rootId
                            savedFilePath = initialPath.value
                            activeSession = ActiveReaderSession(root, fs, initialPath)
                        }
                    } catch (e: ArchiveSafetyException) {
                        pendingLargeArchive = root to resumeLast
                    } catch (e: Exception) {
                        errorMessage = e.message ?: "Unable to open ${root.displayName}"
                    } finally {
                        isLoadingProject = false
                        copyProgressBytes = null
                    }
                }
            }

            fun downloadAndOpenRepo(rawUrl: String) {
                downloadJob?.cancel()
                downloadProgress = 0L to null
                downloadJob = scope.launch {
                    try {
                        val root = repository.downloadAndAddRepo(rawUrl) { downloaded, total ->
                            downloadProgress = downloaded to total
                        }
                        updateStatuses = updateStatuses + (root.rootId to
                            UpdateStatus(UpdateStatus.Kind.UP_TO_DATE, System.currentTimeMillis()))
                        downloadProgress = null
                        openRoot(root, resumeLast = false)
                    } catch (_: CancellationException) {
                        downloadProgress = null
                    } catch (e: Exception) {
                        downloadProgress = null
                        errorMessage = e.message ?: "Failed to download repository"
                    } finally {
                        downloadJob = null
                    }
                }
            }

            // Proactively check stale-root availability when Library loads
            LaunchedEffect(roots.size) {
                if (roots.isNotEmpty()) {
                    repository.refreshRootAvailability(roots)
                }
            }

            fun checkUpdates(force: Boolean) {
                if (isCheckingUpdates) return
                val now = System.currentTimeMillis()
                // Auto-checks are throttled so GitHub's unauthenticated rate limit isn't burned
                val toCheck = roots.filter {
                    force || updateStatuses[it.rootId]?.let { st -> now - st.checkedAtMs < 5 * 60_000L } != true
                }
                if (toCheck.isEmpty()) return
                scope.launch {
                    isCheckingUpdates = true
                    try {
                        repository.checkForUpdates(toCheck) { id, st -> updateStatuses = updateStatuses + (id to st) }
                    } finally {
                        isCheckingUpdates = false
                    }
                }
            }

            fun updateRoots(targets: List<ProjectRootEntity>) {
                if (targets.isEmpty()) return
                scope.launch {
                    updatingRootIds = updatingRootIds + targets.map { it.rootId }
                    val outcomes = ArrayList<UpdateOutcome>()
                    for (r in targets) {
                        val outcome = try {
                            repository.updateRepo(r) { _, _ -> }
                        } catch (e: CancellationException) {
                            throw e
                        } catch (e: Exception) {
                            UpdateOutcome(r.displayName, UpdateOutcome.Kind.FAILED, e.message)
                        }
                        if (outcome.kind != UpdateOutcome.Kind.FAILED) {
                            updateStatuses = updateStatuses + (r.rootId to
                                UpdateStatus(UpdateStatus.Kind.UP_TO_DATE, System.currentTimeMillis()))
                        }
                        outcomes.add(outcome)
                        updatingRootIds = updatingRootIds - r.rootId
                    }
                    updateReport = outcomes
                }
            }

            // Check remote repo updates when the Library screen is shown or the project list changes
            val rootIdSet = roots.mapTo(HashSet()) { it.rootId }
            LaunchedEffect(rootIdSet, activeSession == null) {
                if (activeSession == null && roots.isNotEmpty()) checkUpdates(force = false)
            }

            // Cold-start auto-resume to last-read file, or restore saved session after process/config recreation
            LaunchedEffect(Unit) {
                if (activeSession == null && incomingUri == null && !userExitedToLibrary) {
                    val targetRoot = savedRootId?.let { repository.getRoot(it) }
                        ?: repository.getMostRecentRoot()?.takeIf { !it.lastReadPath.isNullOrBlank() && !it.isUnavailable }
                    if (targetRoot != null) {
                        val explicit = savedFilePath?.let { runCatching { VPath.parse(it) }.getOrNull() }
                        openRoot(targetRoot, resumeLast = true, explicitPath = explicit)
                    }
                }
            }

            // Handle external "Open with" / Share intents
            LaunchedEffect(incomingUri) {
                val uri = incomingUri ?: return@LaunchedEffect
                incomingUriFlow.value = null
                isLoadingProject = true
                try {
                    val root = repository.addDocumentRoot(uri, takePersistable = false)
                    openRoot(root, resumeLast = true)
                } catch (e: Exception) {
                    isLoadingProject = false
                    errorMessage = e.message ?: "Unable to open shared file"
                }
            }

            val folderPicker = rememberLauncherForActivityResult(
                ActivityResultContracts.OpenDocumentTree()
            ) { uri ->
                if (uri != null) {
                    scope.launch {
                        val root = repository.addFolderRoot(uri)
                        openRoot(root, resumeLast = false)
                    }
                }
            }

            val filePicker = rememberLauncherForActivityResult(
                ActivityResultContracts.OpenDocument()
            ) { uri ->
                if (uri != null) {
                    scope.launch {
                        val match = repository.findMatchingArchiveRoot(uri, roots)
                        if (match != null) {
                            pendingSameProjectMatch = uri to match
                        } else {
                            val root = repository.addDocumentRoot(uri, takePersistable = true)
                            openRoot(root, resumeLast = false)
                        }
                    }
                }
            }

            val relinkFolderPicker = rememberLauncherForActivityResult(
                ActivityResultContracts.OpenDocumentTree()
            ) { uri ->
                val target = rootToRelink
                rootToRelink = null
                if (uri != null && target != null) {
                    scope.launch {
                        repository.relinkRoot(target.rootId, uri)?.let { updated ->
                            openRoot(updated, resumeLast = true)
                        }
                    }
                }
            }

            val relinkFilePicker = rememberLauncherForActivityResult(
                ActivityResultContracts.OpenDocument()
            ) { uri ->
                val target = rootToRelink
                rootToRelink = null
                if (uri != null && target != null) {
                    scope.launch {
                        repository.relinkRoot(target.rootId, uri)?.let { updated ->
                            openRoot(updated, resumeLast = true)
                        }
                    }
                }
            }

            MetroReaderTheme(mode = settings.themeMode) {
                Box(modifier = Modifier.fillMaxSize()) {
                    val session = activeSession
                    if (session != null) {
                        key(session.sessionId) {
                            ReaderScreen(
                                root = session.root,
                                fs = session.fs,
                                initialPath = session.initialPath,
                                repository = repository,
                                volumeCommands = volumeCommands,
                                sessionKey = "${session.root.rootId}:${session.sessionId}",
                                onCurrentPathChanged = { path -> savedFilePath = path.value },
                                onHandsFreeStateChanged = { autoScrolling, touchLocked ->
                                    volumeKeyController.isAutoScrolling = autoScrolling
                                    volumeKeyController.isTouchLocked = touchLocked
                                },
                                onKeepScreenOnChanged = { keepOn ->
                                    setKeepScreenOn(keepOn)
                                },
                                onOrientationLockChanged = { locked ->
                                    setOrientationLocked(locked)
                                },
                                onOpenSettings = { showSettings = true },
                                onExitReader = {
                                    volumeKeyController.isActive = false
                                    setKeepScreenOn(false)
                                    setOrientationLocked(false)
                                    userExitedToLibrary = true
                                    savedRootId = null
                                    savedFilePath = null
                                    activeSession = null
                                }
                            )
                        }
                    } else {
                        LibraryScreen(
                            roots = roots,
                            recentFiles = allRecents,
                            onOpenFolder = { folderPicker.launch(null) },
                            onOpenFileOrArchive = { filePicker.launch(arrayOf("*/*")) },
                            onDownloadRepoUrl = { url -> downloadAndOpenRepo(url) },
                            canUpdate = { root -> repository.downloadUrlFor(root) != null },
                            updateStatuses = updateStatuses,
                            readCounts = readCounts,
                            isCheckingUpdates = isCheckingUpdates,
                            updatingRootIds = updatingRootIds,
                            updateReport = updateReport,
                            onCheckUpdates = { checkUpdates(force = true) },
                            onUpdateRoots = { updateRoots(it) },
                            onDismissUpdateReport = { updateReport = null },
                            loadChanges = { root, sha -> repository.loadChanges(root, sha) },
                            onOpenRoot = { root, resumeLast ->
                                openRoot(root, resumeLast = resumeLast)
                            },
                            onOpenRecent = { rec ->
                                val root = roots.firstOrNull { it.rootId == rec.rootId }
                                if (root != null) {
                                    val path = runCatching { VPath.parse(rec.relativePath) }.getOrNull()
                                    openRoot(root, resumeLast = true, explicitPath = path)
                                }
                            },
                            onRelinkRoot = { root ->
                                rootToRelink = root
                                if (root.sourceType == RootSourceType.FOLDER.name) {
                                    relinkFolderPicker.launch(null)
                                } else {
                                    relinkFilePicker.launch(arrayOf("*/*"))
                                }
                            },
                            onRemoveRoot = { root ->
                                scope.launch { repository.removeRoot(root) }
                            },
                            onOpenSettings = { showSettings = true }
                        )
                    }

                    if (showSettings) {
                        BackHandler { showSettings = false }
                        SettingsScreen(
                            settings = settings,
                            settingsRepository = repository.settings,
                            onBack = { showSettings = false }
                        )
                    }

                    if (isLoadingProject || downloadProgress != null) {
                        LoadingOverlay(
                            copyProgressBytes = copyProgressBytes,
                            downloadProgress = downloadProgress,
                            onCancelDownload = {
                                downloadJob?.cancel()
                                downloadProgress = null
                            }
                        )
                    }
                }

                pendingSameProjectMatch?.let { (uri, existingRoot) ->
                    AlertDialog(
                        onDismissRequest = { pendingSameProjectMatch = null },
                        title = { Text("Same Project Detected") },
                        text = {
                            Text("This archive matches \"${existingRoot.displayName}\". Treat as the same project to keep your reading positions and bookmarks?")
                        },
                        confirmButton = {
                            TextButton(onClick = {
                                pendingSameProjectMatch = null
                                scope.launch {
                                    val updated = repository.relinkRoot(existingRoot.rootId, uri)
                                    if (updated != null) {
                                        openRoot(updated, resumeLast = true)
                                    }
                                }
                            }) {
                                Text("Treat as Same Project")
                            }
                        },
                        dismissButton = {
                            TextButton(onClick = {
                                pendingSameProjectMatch = null
                                scope.launch {
                                    val root = repository.addDocumentRoot(uri, takePersistable = true)
                                    openRoot(root, resumeLast = false)
                                }
                            }) {
                                Text("Open as New")
                            }
                        }
                    )
                }

                pendingLargeArchive?.let { (root, resumeLast) ->
                    AlertDialog(
                        onDismissRequest = { pendingLargeArchive = null },
                        title = { Text("Large Archive") },
                        text = {
                            Text("This archive exceeds the safety threshold (over 20,000 entries or 2 GB uncompressed). Open anyway?")
                        },
                        confirmButton = {
                            TextButton(onClick = {
                                pendingLargeArchive = null
                                openRoot(root, resumeLast = resumeLast, confirmLarge = true)
                            }) {
                                Text("Open Anyway")
                            }
                        },
                        dismissButton = {
                            TextButton(onClick = { pendingLargeArchive = null }) {
                                Text("Cancel")
                            }
                        }
                    )
                }

                errorMessage?.let { msg ->
                    AlertDialog(
                        onDismissRequest = { errorMessage = null },
                        title = { Text("Unable to Open") },
                        text = { Text(msg) },
                        confirmButton = {
                            TextButton(onClick = { errorMessage = null }) {
                                Text("OK")
                            }
                        }
                    )
                }
            }
        }
    }

    override fun onNewIntent(intent: Intent) {
        super.onNewIntent(intent)
        setIntent(intent)
        extractIncomingUri(intent)?.let { incomingUriFlow.value = it }
    }

    override fun dispatchKeyEvent(event: KeyEvent): Boolean {
        if (volumeKeyController.handleKeyEvent(event)) {
            return true
        }
        return super.dispatchKeyEvent(event)
    }

    private fun setKeepScreenOn(keepOn: Boolean) {
        if (keepOn) {
            window.addFlags(WindowManager.LayoutParams.FLAG_KEEP_SCREEN_ON)
        } else {
            window.clearFlags(WindowManager.LayoutParams.FLAG_KEEP_SCREEN_ON)
        }
    }

    private fun setOrientationLocked(locked: Boolean) {
        requestedOrientation = if (locked) {
            ActivityInfo.SCREEN_ORIENTATION_LOCKED
        } else {
            ActivityInfo.SCREEN_ORIENTATION_UNSPECIFIED
        }
    }

    private fun extractIncomingUri(intent: Intent?): Uri? {
        if (intent == null) return null
        return when (intent.action) {
            Intent.ACTION_VIEW -> intent.data
            Intent.ACTION_SEND -> {
                if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
                    intent.getParcelableExtra(Intent.EXTRA_STREAM, Uri::class.java)
                } else {
                    @Suppress("DEPRECATION")
                    intent.getParcelableExtra(Intent.EXTRA_STREAM)
                }
            }
            else -> null
        }
    }
}

@Composable
private fun LoadingOverlay(
    copyProgressBytes: Long? = null,
    downloadProgress: Pair<Long, Long?>? = null,
    onCancelDownload: (() -> Unit)? = null
) {
    val palette = LocalReaderPalette.current
    Box(
        modifier = Modifier.fillMaxSize(),
        contentAlignment = Alignment.Center
    ) {
        when {
            downloadProgress != null -> {
                val (downloaded, total) = downloadProgress
                val mbDown = "%.1f MB".format(downloaded / (1024.0 * 1024.0))
                val label = if (total != null && total > 0L) {
                    val mbTotal = "%.1f MB".format(total / (1024.0 * 1024.0))
                    "Downloading repository… $mbDown / $mbTotal"
                } else {
                    "Downloading repository… $mbDown"
                }
                Surface(
                    shape = RoundedCornerShape(16.dp),
                    color = palette.surface,
                    border = BorderStroke(1.dp, palette.border),
                    tonalElevation = 6.dp,
                    modifier = Modifier.widthIn(min = 260.dp, max = 320.dp)
                ) {
                    Column(
                        modifier = Modifier.padding(20.dp),
                        horizontalAlignment = Alignment.CenterHorizontally
                    ) {
                        Text(label, style = MaterialTheme.typography.bodyMedium, color = palette.text)
                        Spacer(Modifier.height(12.dp))
                        if (total != null && total > 0L) {
                            LinearProgressIndicator(
                                progress = { (downloaded.toFloat() / total.toFloat()).coerceIn(0f, 1f) },
                                modifier = Modifier.fillMaxWidth()
                            )
                        } else {
                            LinearProgressIndicator(modifier = Modifier.fillMaxWidth())
                        }
                        if (onCancelDownload != null) {
                            Spacer(Modifier.height(8.dp))
                            TextButton(onClick = onCancelDownload) { Text("Cancel") }
                        }
                    }
                }
            }
            copyProgressBytes != null -> {
                Surface(
                    shape = RoundedCornerShape(16.dp),
                    color = palette.surface,
                    border = BorderStroke(1.dp, palette.border),
                    tonalElevation = 6.dp
                ) {
                    Column(
                        modifier = Modifier.padding(20.dp),
                        horizontalAlignment = Alignment.CenterHorizontally
                    ) {
                        Text("Caching archive… ${copyProgressBytes / (1024 * 1024)} MB", color = palette.text)
                        Spacer(Modifier.height(10.dp))
                        LinearProgressIndicator()
                    }
                }
            }
            else -> CircularProgressIndicator()
        }
    }
}

private suspend fun resolveInitialPath(
    fs: VirtualFs,
    root: ProjectRootEntity,
    resumeLast: Boolean
): VPath? {
    if (fs is SingleFileFs) {
        return fs.getFileEntry().path
    }
    val lastPath = root.lastReadPath
    if (resumeLast && !lastPath.isNullOrBlank()) {
        val candidate = runCatching { VPath.parse(lastPath) }.getOrNull()
        if (candidate != null) {
            val stat = runCatching { fs.stat(candidate) }.getOrNull()
            if (stat != null && !stat.isDirectory) {
                return candidate
            }
        }
    }
    val rootEntries = runCatching { fs.list(VPath.ROOT) }.getOrDefault(emptyList())
    rootEntries.firstOrNull { !it.isDirectory && it.name.equals("README.md", ignoreCase = true) }
        ?.let { return it.path }
    rootEntries.firstOrNull { !it.isDirectory && it.name.endsWith(".md", ignoreCase = true) }
        ?.let { return it.path }
    rootEntries.firstOrNull { !it.isDirectory }
        ?.let { return it.path }

    // Shallow BFS for the first readable file
    val ignoredDirs = setOf(".git", "node_modules", "build", "dist", ".gradle", "__pycache__", "target", "vendor")
    val queue = ArrayDeque<VPath>()
    rootEntries.filter { it.isDirectory && it.name !in ignoredDirs }.forEach { queue.add(it.path) }
    var visited = 0
    while (queue.isNotEmpty() && visited < 40) {
        val dir = queue.removeFirst()
        visited++
        val children = runCatching { fs.list(dir) }.getOrDefault(emptyList())
        children.firstOrNull { !it.isDirectory }?.let { return it.path }
        children.filter { it.isDirectory && it.name !in ignoredDirs }.forEach { queue.add(it.path) }
    }
    return null
}
