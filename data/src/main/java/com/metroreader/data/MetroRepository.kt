package com.metroreader.data

import android.content.Context
import android.content.Intent
import android.net.Uri
import android.provider.OpenableColumns
import androidx.documentfile.provider.DocumentFile
import com.metroreader.core.vfs.ArchiveCacheManager
import com.metroreader.core.vfs.SafFolderFs
import com.metroreader.core.vfs.SingleFileFs
import com.metroreader.core.vfs.TarGzFs
import com.metroreader.core.vfs.TarIndexRecord
import com.metroreader.core.vfs.VirtualFs
import com.metroreader.core.vfs.ZipFs
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.withContext
import org.json.JSONArray
import org.json.JSONObject
import java.io.File
import java.security.MessageDigest

class MetroRepository(
    private val context: Context,
    private val db: MetroDatabase,
    val settings: SettingsRepository,
    val cacheManager: ArchiveCacheManager = ArchiveCacheManager(context)
) {
    private val rootDao = db.projectRootDao()
    private val posDao = db.readingPositionDao()
    private val recentDao = db.recentFileDao()
    private val readDao = db.readFileDao()
    private val bookmarkDao = db.bookmarkDao()
    private val archiveIndexDao = db.archiveIndexDao()

    fun observeRoots(): Flow<List<ProjectRootEntity>> = rootDao.observeAll()
    fun observeReadPaths(rootId: String): Flow<Set<String>> = readDao.observePaths(rootId).map { it.toHashSet() }
    fun observeReadCounts(): Flow<Map<String, Int>> = readDao.observeCounts().map { rows -> rows.associate { it.rootId to it.count } }

    suspend fun setFilesRead(rootId: String, paths: Collection<String>, read: Boolean) = withContext(Dispatchers.IO) {
        if (paths.isEmpty()) return@withContext
        if (read) {
            val now = System.currentTimeMillis()
            readDao.insertAll(paths.map { ReadFileEntity(rootId, it, now) })
        } else {
            // Stay under SQLite's bound-variable limit
            paths.chunked(500).forEach { readDao.deletePaths(rootId, it) }
        }
    }

    suspend fun resetReadMarks(rootId: String) = withContext(Dispatchers.IO) { readDao.deleteForRoot(rootId) }

    fun observeAllRecents(): Flow<List<RecentFileEntity>> = recentDao.observeAll()
    fun observeRecentsForRoot(rootId: String): Flow<List<RecentFileEntity>> = recentDao.observeForRoot(rootId)
    fun observeBookmarksForRoot(rootId: String): Flow<List<BookmarkEntity>> = bookmarkDao.observeForRoot(rootId)
    fun observeBookmarksForFile(rootId: String, path: String): Flow<List<BookmarkEntity>> = bookmarkDao.observeForFile(rootId, path)

    suspend fun getMostRecentRoot(): ProjectRootEntity? = rootDao.getMostRecent()
    suspend fun getRoot(rootId: String): ProjectRootEntity? = rootDao.getById(rootId)

    suspend fun addFolderRoot(treeUri: Uri): ProjectRootEntity = withContext(Dispatchers.IO) {
        takePersistablePermission(treeUri)
        val doc = DocumentFile.fromTreeUri(context, treeUri)
        val name = doc?.name ?: treeUri.lastPathSegment ?: "Folder"
        val rootId = hashId("FOLDER:$treeUri")
        val existing = rootDao.getById(rootId)
        val entity = ProjectRootEntity(
            rootId = rootId,
            displayName = name,
            sourceType = RootSourceType.FOLDER.name,
            uriString = treeUri.toString(),
            sizeBytes = null,
            lastReadPath = existing?.lastReadPath,
            lastOpenedEpochMs = System.currentTimeMillis(),
            isUnavailable = false
        )
        rootDao.upsert(entity)
        entity
    }

    suspend fun downloadAndAddRepo(
        rawUrl: String,
        onProgress: (downloadedBytes: Long, totalBytes: Long?) -> Unit
    ): ProjectRootEntity {
        val token = settings.githubToken.first()
        val result = RepoDownloader.download(context, rawUrl, token, onProgress)
        val fileUri = Uri.fromFile(result.file)
        val rootId = hashId("${result.sourceType.name}:${result.repoUrl}")
        val existing = withContext(Dispatchers.IO) { rootDao.getById(rootId) }
        val entity = ProjectRootEntity(
            rootId = rootId,
            displayName = result.displayName,
            sourceType = result.sourceType.name,
            uriString = fileUri.toString(),
            sizeBytes = result.file.length(),
            lastReadPath = existing?.lastReadPath,
            lastOpenedEpochMs = System.currentTimeMillis(),
            isUnavailable = false,
            downloadUrl = rawUrl.trim(),
            remoteFingerprint = result.remoteFingerprint
        )
        withContext(Dispatchers.IO) {
            archiveIndexDao.deleteForRoot(rootId)
            cacheManager.clearTarEntries(rootId)
            rootDao.upsert(entity)
        }
        return entity
    }

    fun downloadUrlFor(root: ProjectRootEntity): String? {
        root.downloadUrl?.let { return it }
        if (root.sourceType != RootSourceType.ZIP.name || Uri.parse(root.uriString).scheme != "file") return null
        val candidate = "https://github.com/${root.displayName}"
        return candidate.takeIf {
            RepoDownloader.parseRepoUrl(it) != null && hashId("ZIP:$it") == root.rootId
        }
    }

    /** SHA of the version currently on disk: the stored one, else the one embedded in the archive. */
    private fun localSha(root: ProjectRootEntity): String? {
        root.remoteFingerprint?.takeIf { RepoDownloader.SHA_REGEX.matches(it) }?.let { return it }
        val uri = Uri.parse(root.uriString)
        if (uri.scheme != "file") return null
        return uri.path?.let { RepoDownloader.zipCommitSha(File(it)) }
    }

    private suspend fun checkOne(root: ProjectRootEntity, token: String): UpdateStatus {
        val now = System.currentTimeMillis()
        val url = downloadUrlFor(root) ?: return UpdateStatus(UpdateStatus.Kind.FAILED, now, message = "Not a downloaded repo")
        val head = RepoDownloader.fetchRemoteFingerprint(url, token)
        val latest = head.fingerprint
            ?: return UpdateStatus(UpdateStatus.Kind.FAILED, now, message = head.error ?: "Check failed")

        val isSha = RepoDownloader.SHA_REGEX.matches(latest)
        val baseline: String? = if (isSha) {
            localSha(root)?.also { sha ->
                if (sha != root.remoteFingerprint) rootDao.updateRemoteFingerprint(root.rootId, sha)
            }
        } else {
            root.remoteFingerprint?.takeIf { it == latest || "etag:$it" == latest }?.let { latest }
        }
        return when {
            baseline == null -> UpdateStatus(
                UpdateStatus.Kind.UNKNOWN, now, newSha = latest.takeIf { isSha },
                message = "Can't tell what you have locally. Update once to enable change tracking."
            )
            baseline == latest -> UpdateStatus(UpdateStatus.Kind.UP_TO_DATE, now, newSha = latest.takeIf { isSha })
            else -> UpdateStatus(UpdateStatus.Kind.AVAILABLE, now, newSha = latest.takeIf { isSha })
        }
    }

    /** Checks each downloaded repo and reports its status as soon as it is known. */
    suspend fun checkForUpdates(
        roots: List<ProjectRootEntity>,
        onStatus: (rootId: String, status: UpdateStatus) -> Unit
    ) = withContext(Dispatchers.IO) {
        val token = settings.githubToken.first()
        for (root in roots) {
            if (downloadUrlFor(root) == null) continue
            onStatus(root.rootId, checkOne(root, token))
        }
    }

    /** Files and commits between what is on disk and [newSha] (GitHub only). */
    suspend fun loadChanges(root: ProjectRootEntity, newSha: String): Result<RepoChanges> = withContext(Dispatchers.IO) {
        val url = downloadUrlFor(root) ?: return@withContext Result.failure(IllegalStateException("Not a downloaded repo"))
        val (owner, repo) = RepoDownloader.parseRepoUrl(url)?.githubOwnerRepo
            ?: return@withContext Result.failure(IllegalStateException("Change details are only available for GitHub repos"))
        val base = localSha(root)
            ?: return@withContext Result.failure(IllegalStateException("Local version unknown"))
        RepoDownloader.fetchChanges(owner, repo, base, newSha, settings.githubToken.first())
    }

    /**
     * Re-checks [root] and only downloads when the remote really changed,
     * so an update never silently re-downloads identical content.
     */
    suspend fun updateRepo(
        root: ProjectRootEntity,
        onProgress: (downloadedBytes: Long, totalBytes: Long?) -> Unit
    ): UpdateOutcome = withContext(Dispatchers.IO) {
        val url = downloadUrlFor(root)
            ?: return@withContext UpdateOutcome(root.displayName, UpdateOutcome.Kind.FAILED, "Not a downloaded repo")
        val status = checkOne(root, settings.githubToken.first())
        when (status.kind) {
            UpdateStatus.Kind.UP_TO_DATE ->
                UpdateOutcome(root.displayName, UpdateOutcome.Kind.UP_TO_DATE)
            UpdateStatus.Kind.FAILED ->
                UpdateOutcome(root.displayName, UpdateOutcome.Kind.FAILED, status.message)
            UpdateStatus.Kind.AVAILABLE, UpdateStatus.Kind.UNKNOWN -> {
                val changes = status.newSha
                    ?.takeIf { status.kind == UpdateStatus.Kind.AVAILABLE }
                    ?.let { loadChanges(root, it).getOrNull() }
                try {
                    downloadAndAddRepo(url, onProgress)
                    // Files the update touched are no longer "read": modified, removed, and the old name of renames
                    val touched = changes?.files.orEmpty()
                        .filter { it.status != "added" }
                        .flatMap { listOfNotNull(it.path, it.previousPath) }
                        .distinct()
                    val readBefore = if (touched.isEmpty()) emptySet() else readDao.getPaths(root.rootId).toHashSet()
                    val toClear = touched.filter { it in readBefore }
                    if (toClear.isNotEmpty()) setFilesRead(root.rootId, toClear, false)
                    val note = when {
                        status.kind == UpdateStatus.Kind.UNKNOWN -> "Change tracking is now enabled; read marks were kept"
                        changes == null -> "Couldn't list changed files; read marks were kept"
                        changes.truncated -> "Very large update: read marks were only cleared for the first ${changes.files.size} files"
                        else -> null
                    }
                    UpdateOutcome(
                        root.displayName, UpdateOutcome.Kind.UPDATED,
                        message = note,
                        changes = changes,
                        unmarkedCount = toClear.size
                    )
                } catch (e: Exception) {
                    UpdateOutcome(root.displayName, UpdateOutcome.Kind.FAILED, e.message ?: "Download failed")
                }
            }
        }
    }

    suspend fun addDocumentRoot(docUri: Uri, takePersistable: Boolean = true): ProjectRootEntity = withContext(Dispatchers.IO) {
        if (takePersistable) {
            takePersistablePermission(docUri)
        }
        val (name, size) = queryDisplayNameAndSize(docUri)
        val sourceType = detectSourceType(docUri, name)
        val rootId = hashId("${sourceType.name}:$docUri")
        val existing = rootDao.getById(rootId)
        val entity = ProjectRootEntity(
            rootId = rootId,
            displayName = name,
            sourceType = sourceType.name,
            uriString = docUri.toString(),
            sizeBytes = size,
            lastReadPath = existing?.lastReadPath,
            lastOpenedEpochMs = System.currentTimeMillis(),
            isUnavailable = false
        )
        rootDao.upsert(entity)
        entity
    }

    suspend fun relinkRoot(oldRootId: String, newUri: Uri): ProjectRootEntity? = withContext(Dispatchers.IO) {
        val old = rootDao.getById(oldRootId) ?: return@withContext null
        takePersistablePermission(newUri)
        val (name, size) = if (old.sourceType == RootSourceType.FOLDER.name) {
            (DocumentFile.fromTreeUri(context, newUri)?.name ?: old.displayName) to null
        } else {
            queryDisplayNameAndSize(newUri)
        }
        val updated = old.copy(
            displayName = name,
            uriString = newUri.toString(),
            sizeBytes = size ?: old.sizeBytes,
            isUnavailable = false,
            lastOpenedEpochMs = System.currentTimeMillis()
        )
        rootDao.upsert(updated)
        updated
    }

    suspend fun findMatchingArchiveRoot(docUri: Uri, existingRoots: List<ProjectRootEntity>): ProjectRootEntity? = withContext(Dispatchers.IO) {
        val (name, _) = queryDisplayNameAndSize(docUri)
        val lower = name.lowercase()
        val sourceType = when {
            lower.endsWith(".zip") -> RootSourceType.ZIP
            lower.endsWith(".tar.gz") || lower.endsWith(".tgz") -> RootSourceType.TAR_GZ
            else -> return@withContext null
        }
        val candidateRootId = hashId("${sourceType.name}:$docUri")
        if (existingRoots.any { it.rootId == candidateRootId }) return@withContext null
        val normalized = normalizeProjectName(name)
        if (normalized.isBlank()) return@withContext null
        existingRoots.firstOrNull { root ->
            root.sourceType == sourceType.name && normalizeProjectName(root.displayName) == normalized
        }
    }

    private fun normalizeProjectName(fileName: String): String {
        var s = fileName.lowercase()
        s = s.removeSuffix(".tar.gz").removeSuffix(".tgz").removeSuffix(".zip")
        s = s.replace(Regex("""\s*\(\d+\)$"""), "")
        s = s.replace(Regex("""-(main|master)$"""), "")
        return s.trim()
    }

    suspend fun removeRoot(root: ProjectRootEntity) = withContext(Dispatchers.IO) {
        val uri = Uri.parse(root.uriString)
        if (uri.scheme == "file" && !uri.path.isNullOrBlank()) {
            val file = File(uri.path!!)
            val reposDir = File(context.filesDir, "repos")
            if (file.absolutePath.startsWith(reposDir.absolutePath)) {
                runCatching { file.delete() }
            }
        } else {
            runCatching {
                context.contentResolver.releasePersistableUriPermission(uri, Intent.FLAG_GRANT_READ_URI_PERMISSION)
            }
        }
        rootDao.deleteById(root.rootId)
        posDao.deleteForRoot(root.rootId)
        recentDao.deleteForRoot(root.rootId)
        bookmarkDao.deleteForRoot(root.rootId)
        readDao.deleteForRoot(root.rootId)
        archiveIndexDao.deleteForRoot(root.rootId)
    }

    suspend fun openVirtualFs(
        root: ProjectRootEntity,
        confirmLargeArchive: Boolean = false,
        onCopyProgress: ((bytesCopied: Long, totalBytes: Long?) -> Unit)? = null
    ): VirtualFs = withContext(Dispatchers.IO) {
        val uri = Uri.parse(root.uriString)
        val type = runCatching { RootSourceType.valueOf(root.sourceType) }.getOrDefault(RootSourceType.SINGLE_FILE)
        try {
            val fs = when (type) {
                RootSourceType.FOLDER -> {
                    val doc = DocumentFile.fromTreeUri(context, uri)
                    if (doc == null || !doc.exists()) {
                        throw IllegalStateException("Folder unavailable")
                    }
                    SafFolderFs(context, uri, root.rootId, cacheManager)
                }
                RootSourceType.ZIP -> ZipFs.openUri(context, uri, root.rootId, cacheManager, confirmLargeArchive, onCopyProgress)
                RootSourceType.TAR_GZ -> {
                    val cachedIndex = archiveIndexDao.get(root.rootId)
                    if (cachedIndex != null) {
                        val records = decodeTarRecords(cachedIndex.entriesJson)
                        if (records.isNotEmpty()) {
                            TarGzFs.restoreFromIndex(context, uri, root.rootId, cacheManager, cachedIndex.collapsedRootName, records)
                        } else {
                            streamAndCacheTarGz(uri, root.rootId, confirmLargeArchive)
                        }
                    } else {
                        streamAndCacheTarGz(uri, root.rootId, confirmLargeArchive)
                    }
                }
                RootSourceType.SINGLE_FILE -> SingleFileFs(context, uri, root.rootId, cacheManager)
            }
            if (root.isUnavailable) {
                rootDao.setUnavailable(root.rootId, false)
            }
            fs
        } catch (e: Exception) {
            if (e is com.metroreader.core.vfs.ArchiveSafetyException) throw e
            rootDao.setUnavailable(root.rootId, true)
            throw e
        }
    }

    private suspend fun streamAndCacheTarGz(uri: Uri, rootId: String, confirmLargeArchive: Boolean): TarGzFs {
        val fs = TarGzFs.openUri(context, uri, rootId, cacheManager, confirmLargeArchive)
        val json = encodeTarRecords(fs.indexRecords)
        archiveIndexDao.upsert(
            ArchiveIndexEntity(
                rootId = rootId,
                collapsedRootName = fs.collapsedRootName,
                entriesJson = json,
                updatedEpochMs = System.currentTimeMillis()
            )
        )
        return fs
    }

    private fun encodeTarRecords(records: List<TarIndexRecord>): String {
        val arr = JSONArray()
        for (r in records) {
            val obj = JSONObject()
            obj.put("n", r.rawName)
            obj.put("d", r.isDir)
            obj.put("s", r.size)
            obj.put("m", r.modMs)
            if (r.cachedFilePath != null) obj.put("c", r.cachedFilePath)
            arr.put(obj)
        }
        return arr.toString()
    }

    private fun decodeTarRecords(json: String): List<TarIndexRecord> = runCatching {
        val arr = JSONArray(json)
        val out = ArrayList<TarIndexRecord>(arr.length())
        for (i in 0 until arr.length()) {
            val obj = arr.getJSONObject(i)
            out.add(
                TarIndexRecord(
                    rawName = obj.getString("n"),
                    isDir = obj.getBoolean("d"),
                    size = obj.getLong("s"),
                    modMs = obj.getLong("m"),
                    cachedFilePath = if (obj.has("c")) obj.getString("c") else null
                )
            )
        }
        out
    }.getOrDefault(emptyList())

    suspend fun recordFileOpened(rootId: String, relativePath: String, fileName: String) {
        val now = System.currentTimeMillis()
        rootDao.updateLastRead(rootId, relativePath, now)
        recentDao.upsert(RecentFileEntity(rootId, relativePath, fileName, now))
        recentDao.trimRoot(rootId)
        recentDao.trimGlobal()
    }

    suspend fun savePosition(
        rootId: String,
        relativePath: String,
        firstVisibleLine: Int,
        firstVisibleOffsetPx: Int,
        foldedLines: Set<Int>,
        mdFirstVisibleBlock: Int = 0,
        mdFirstVisibleOffsetPx: Int = 0
    ) {
        posDao.upsert(
            ReadingPositionEntity(
                rootId = rootId,
                relativePath = relativePath,
                firstVisibleLine = firstVisibleLine,
                firstVisibleOffsetPx = firstVisibleOffsetPx,
                foldedLinesCsv = foldedLines.sorted().joinToString(","),
                updatedEpochMs = System.currentTimeMillis(),
                mdFirstVisibleBlock = mdFirstVisibleBlock,
                mdFirstVisibleOffsetPx = mdFirstVisibleOffsetPx
            )
        )
    }

    suspend fun loadPosition(rootId: String, relativePath: String): ReadingPositionEntity? =
        posDao.get(rootId, relativePath)

    suspend fun addBookmark(rootId: String, relativePath: String, lineNumber: Int, label: BookmarkLabel, snippet: String) {
        bookmarkDao.insert(
            BookmarkEntity(
                rootId = rootId,
                relativePath = relativePath,
                lineNumber = lineNumber,
                label = label.text,
                snippet = snippet.take(120),
                createdEpochMs = System.currentTimeMillis()
            )
        )
    }

    suspend fun removeBookmark(id: Long) = bookmarkDao.deleteById(id)

    suspend fun refreshRootAvailability(roots: List<ProjectRootEntity>) = withContext(Dispatchers.IO) {
        for (root in roots) {
            val uri = runCatching { Uri.parse(root.uriString) }.getOrNull()
            val available = if (uri == null) {
                false
            } else if (uri.scheme == "file" && !uri.path.isNullOrBlank()) {
                File(uri.path!!).exists()
            } else {
                val type = runCatching { RootSourceType.valueOf(root.sourceType) }.getOrDefault(RootSourceType.SINGLE_FILE)
                if (type == RootSourceType.FOLDER) {
                    runCatching { DocumentFile.fromTreeUri(context, uri)?.exists() == true }.getOrDefault(false)
                } else {
                    runCatching {
                        context.contentResolver.openAssetFileDescriptor(uri, "r")?.use { true } ?: false
                    }.getOrDefault(false)
                }
            }
            if (root.isUnavailable != !available) {
                rootDao.setUnavailable(root.rootId, !available)
            }
        }
    }

    private fun detectSourceType(uri: Uri, name: String): RootSourceType {
        val lower = name.lowercase()
        when {
            lower.endsWith(".zip") -> return RootSourceType.ZIP
            lower.endsWith(".tar.gz") || lower.endsWith(".tgz") -> return RootSourceType.TAR_GZ
        }
        val mime = runCatching { context.contentResolver.getType(uri)?.lowercase() }.getOrNull()
        when (mime) {
            "application/zip", "application/x-zip-compressed" -> return RootSourceType.ZIP
            "application/gzip", "application/x-gzip", "application/x-tar" -> return RootSourceType.TAR_GZ
        }
        val magic = ByteArray(4)
        val read = runCatching {
            context.contentResolver.openInputStream(uri)?.use { it.read(magic) } ?: 0
        }.getOrDefault(0)
        if (read >= 4 && magic[0] == 0x50.toByte() && magic[1] == 0x4B.toByte() && magic[2] == 0x03.toByte() && magic[3] == 0x04.toByte()) {
            return RootSourceType.ZIP
        }
        if (read >= 2 && magic[0] == 0x1F.toByte() && magic[1] == 0x8B.toByte()) {
            return RootSourceType.TAR_GZ
        }
        return RootSourceType.SINGLE_FILE
    }

    private fun takePersistablePermission(uri: Uri) {
        runCatching {
            context.contentResolver.takePersistableUriPermission(uri, Intent.FLAG_GRANT_READ_URI_PERMISSION)
        }
    }

    private fun queryDisplayNameAndSize(uri: Uri): Pair<String, Long?> {
        var name = uri.lastPathSegment ?: "file"
        var size: Long? = null
        context.contentResolver.query(uri, arrayOf(OpenableColumns.DISPLAY_NAME, OpenableColumns.SIZE), null, null, null)
            ?.use { cursor ->
                if (cursor.moveToFirst()) {
                    val nIdx = cursor.getColumnIndex(OpenableColumns.DISPLAY_NAME)
                    val sIdx = cursor.getColumnIndex(OpenableColumns.SIZE)
                    if (nIdx >= 0 && !cursor.isNull(nIdx)) name = cursor.getString(nIdx)
                    if (sIdx >= 0 && !cursor.isNull(sIdx)) size = cursor.getLong(sIdx)
                }
            }
        return name to size
    }

    private fun hashId(raw: String): String {
        val bytes = MessageDigest.getInstance("SHA-256").digest(raw.toByteArray())
        return bytes.joinToString("") { "%02x".format(it) }.take(24)
    }
}
