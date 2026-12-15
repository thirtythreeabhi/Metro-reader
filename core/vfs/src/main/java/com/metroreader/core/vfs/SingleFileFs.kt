package com.metroreader.core.vfs

import android.content.Context
import android.net.Uri
import android.os.ParcelFileDescriptor
import android.provider.OpenableColumns
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import java.io.FileInputStream
import java.io.InputStream
import java.nio.ByteBuffer
import java.nio.channels.FileChannel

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
        val pfd = runCatching { context.contentResolver.openFileDescriptor(fileUri, "r") }.getOrNull()
        if (pfd != null) {
            if (pfd.statSize >= 0) {
                return@withContext PfdSingleSeekableSource(pfd, fileUri, context)
            }
            runCatching { pfd.close() }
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

    private class PfdSingleSeekableSource(
        private val pfd: ParcelFileDescriptor,
        private val uri: Uri,
        private val context: Context
    ) : SeekableSource {
        private val fis = FileInputStream(pfd.fileDescriptor)
        private val channel: FileChannel = fis.channel
        override val size: Long? = pfd.statSize.takeIf { it >= 0 }

        override suspend fun read(position: Long, buffer: ByteArray, offset: Int, length: Int): Int =
            withContext(Dispatchers.IO) {
                val s = size
                if (position < 0 || (s != null && position >= s)) return@withContext -1
                val bb = ByteBuffer.wrap(buffer, offset, length)
                var total = 0
                var curPos = position
                while (total < length) {
                    val n = channel.read(bb, curPos)
                    if (n <= 0) break
                    total += n
                    curPos += n
                }
                if (total == 0) -1 else total
            }

        override suspend fun openStream(): InputStream = withContext(Dispatchers.IO) {
            context.contentResolver.openInputStream(uri) ?: FileInputStream(pfd.fileDescriptor)
        }

        override fun close() {
            runCatching { channel.close() }
            runCatching { fis.close() }
            runCatching { pfd.close() }
        }
    }
}
