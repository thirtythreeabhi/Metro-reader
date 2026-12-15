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
import com.metroreader.core.vfs.VirtualFs
import com.metroreader.core.vfs.ZipFs
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.withContext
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
    private val bookmarkDao = db.bookmarkDao()

    fun observeRoots(): Flow<List<ProjectRootEntity>> = rootDao.observeAll()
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

    suspend fun addDocumentRoot(docUri: Uri, takePersistable: Boolean = true): ProjectRootEntity = withContext(Dispatchers.IO) {
        if (takePersistable) {
            takePersistablePermission(docUri)
        }
        val (name, size) = queryDisplayNameAndSize(docUri)
        val lower = name.lowercase()
        val sourceType = when {
            lower.endsWith(".zip") -> RootSourceType.ZIP
            lower.endsWith(".tar.gz") || lower.endsWith(".tgz") -> RootSourceType.TAR_GZ
            else -> RootSourceType.SINGLE_FILE
        }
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

    suspend fun removeRoot(root: ProjectRootEntity) = withContext(Dispatchers.IO) {
        runCatching {
            val uri = Uri.parse(root.uriString)
            context.contentResolver.releasePersistableUriPermission(uri, Intent.FLAG_GRANT_READ_URI_PERMISSION)
        }
        rootDao.deleteById(root.rootId)
        posDao.deleteForRoot(root.rootId)
        recentDao.deleteForRoot(root.rootId)
        bookmarkDao.deleteForRoot(root.rootId)
    }

    suspend fun openVirtualFs(
        root: ProjectRootEntity,
        confirmLargeArchive: Boolean = false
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
                RootSourceType.ZIP -> ZipFs.openUri(context, uri, root.rootId, cacheManager, confirmLargeArchive)
                RootSourceType.TAR_GZ -> TarGzFs.openUri(context, uri, root.rootId, cacheManager, confirmLargeArchive)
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
        foldedLines: Set<Int>
    ) {
        posDao.upsert(
            ReadingPositionEntity(
                rootId = rootId,
                relativePath = relativePath,
                firstVisibleLine = firstVisibleLine,
                firstVisibleOffsetPx = firstVisibleOffsetPx,
                foldedLinesCsv = foldedLines.sorted().joinToString(","),
                updatedEpochMs = System.currentTimeMillis()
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
