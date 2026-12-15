package com.metroreader.core.vfs

import android.content.Context
import android.net.Uri
import android.provider.OpenableColumns
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext

class SingleFileFs(
    private val context: Context,
    private val fileUri: Uri,
    override val rootId: String,
    private val cacheManager: ArchiveCacheManager
) : VirtualFs {

    private var cachedEntry: VEntry? = null

    fun getFileEntry(): VEntry {
        cachedEntry?.let { return it }
        var name = "file"
        var size: Long? = null
        context.contentResolver.query(fileUri, arrayOf(OpenableColumns.DISPLAY_NAME, OpenableColumns.SIZE), null, null, null)
            ?.use { cursor ->
                if (cursor.moveToFirst()) {
                    val nameIdx = cursor.getColumnIndex(OpenableColumns.DISPLAY_NAME)
                    val sizeIdx = cursor.getColumnIndex(OpenableColumns.SIZE)
                    if (nameIdx >= 0 && !cursor.isNull(nameIdx)) name = cursor.getString(nameIdx)
                    if (sizeIdx >= 0 && !cursor.isNull(sizeIdx)) size = cursor.getLong(sizeIdx)
                }
            }
        val path = VPath.parse(name)
        val entry = VEntry(path, name, isDirectory = false, sizeBytes = size, modifiedEpochMs = null)
        cachedEntry = entry
        return entry
    }

    override suspend fun list(path: VPath): List<VEntry> = withContext(Dispatchers.IO) {
        if (path.isRoot) listOf(getFileEntry()) else emptyList()
    }

    override suspend fun stat(path: VPath): VEntry? = withContext(Dispatchers.IO) {
        val entry = getFileEntry()
        when {
            path.isRoot -> VEntry(VPath.ROOT, "", isDirectory = true, sizeBytes = null, modifiedEpochMs = null)
            path == entry.path -> entry
            else -> null
        }
    }

    override suspend fun open(path: VPath): SeekableSource = withContext(Dispatchers.IO) {
        val entry = getFileEntry()
        if (path != entry.path && !path.isRoot) {
            throw IllegalArgumentException("File not found: $path")
        }
        val stream = context.contentResolver.openInputStream(fileUri)
            ?: throw IllegalStateException("Cannot open $fileUri")
        stream.use { input ->
            val size = entry.sizeBytes
            if (size != null && size <= 2L * 1024 * 1024) {
                ByteArraySeekableSource(input.readBytes())
            } else {
                val tmp = cacheManager.createTempStreamFile()
                tmp.outputStream().use { out -> input.copyTo(out) }
                FileSeekableSource(tmp, deleteOnClose = true)
            }
        }
    }
}
