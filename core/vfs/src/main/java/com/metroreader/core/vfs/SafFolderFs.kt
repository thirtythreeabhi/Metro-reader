package com.metroreader.core.vfs

import android.content.Context
import android.net.Uri
import android.os.ParcelFileDescriptor
import android.provider.DocumentsContract
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import java.io.ByteArrayOutputStream
import java.io.File
import java.io.FileInputStream
import java.io.InputStream
import java.nio.ByteBuffer
import java.nio.channels.FileChannel
import java.util.concurrent.ConcurrentHashMap

class SafFolderFs(
    private val context: Context,
    private val treeUri: Uri,
    override val rootId: String,
    private val cacheManager: ArchiveCacheManager
) : VirtualFs {

    private val resolver = context.contentResolver
    private val rootDocId: String = DocumentsContract.getTreeDocumentId(treeUri)

    // Maps normalized VPath -> DocumentId for fast lookup
    private val docIdCache = ConcurrentHashMap<VPath, String>().apply {
        put(VPath.ROOT, rootDocId)
    }
    private val entryCache = ConcurrentHashMap<VPath, VEntry>()

    override suspend fun list(path: VPath): List<VEntry> = withContext(Dispatchers.IO) {
        val parentDocId = resolveDocId(path) ?: return@withContext emptyList()
        val childrenUri = DocumentsContract.buildChildDocumentsUriUsingTree(treeUri, parentDocId)
        val projection = arrayOf(
            DocumentsContract.Document.COLUMN_DOCUMENT_ID,
            DocumentsContract.Document.COLUMN_DISPLAY_NAME,
            DocumentsContract.Document.COLUMN_MIME_TYPE,
            DocumentsContract.Document.COLUMN_SIZE,
            DocumentsContract.Document.COLUMN_LAST_MODIFIED
        )
        val results = ArrayList<VEntry>()
        resolver.query(childrenUri, projection, null, null, null)?.use { cursor ->
            val idIdx = cursor.getColumnIndex(DocumentsContract.Document.COLUMN_DOCUMENT_ID)
            val nameIdx = cursor.getColumnIndex(DocumentsContract.Document.COLUMN_DISPLAY_NAME)
            val mimeIdx = cursor.getColumnIndex(DocumentsContract.Document.COLUMN_MIME_TYPE)
            val sizeIdx = cursor.getColumnIndex(DocumentsContract.Document.COLUMN_SIZE)
            val modIdx = cursor.getColumnIndex(DocumentsContract.Document.COLUMN_LAST_MODIFIED)

            while (cursor.moveToNext()) {
                val docId = cursor.getString(idIdx) ?: continue
                val name = cursor.getString(nameIdx) ?: continue
                val mime = if (mimeIdx >= 0) cursor.getString(mimeIdx) else null
                val isDir = mime == DocumentsContract.Document.MIME_TYPE_DIR
                val size = if (sizeIdx >= 0 && !cursor.isNull(sizeIdx)) cursor.getLong(sizeIdx) else null
                val mod = if (modIdx >= 0 && !cursor.isNull(modIdx)) cursor.getLong(modIdx) else null

                val childPath = runCatching { path.resolve(name) }.getOrNull() ?: continue
                docIdCache[childPath] = docId
                val entry = VEntry(
                    path = childPath,
                    name = name,
                    isDirectory = isDir,
                    sizeBytes = if (isDir) null else size,
                    modifiedEpochMs = mod
                )
                entryCache[childPath] = entry
                results.add(entry)
            }
        }
        results.sortedWith(NaturalSort.entryComparator)
    }

    override suspend fun stat(path: VPath): VEntry? = withContext(Dispatchers.IO) {
        if (path.isRoot) {
            return@withContext VEntry(VPath.ROOT, "", isDirectory = true, sizeBytes = null, modifiedEpochMs = null)
        }
        entryCache[path]?.let { return@withContext it }
        val parent = path.parent ?: VPath.ROOT
        list(parent)
        entryCache[path]
    }

    override suspend fun open(path: VPath): SeekableSource = withContext(Dispatchers.IO) {
        val docId = resolveDocId(path) ?: throw IllegalArgumentException("File not found: $path")
        val docUri = DocumentsContract.buildDocumentUriUsingTree(treeUri, docId)

        // Try PFD first for zero-copy seekable channel
        val pfd = runCatching { resolver.openFileDescriptor(docUri, "r") }.getOrNull()
        if (pfd != null) {
            val statSize = pfd.statSize
            if (statSize >= 0) {
                return@withContext PfdSeekableSource(pfd, docUri, context)
            }
            pfd.close()
        }

        // Fallback: stream into memory if <= 2 MB, otherwise spill to a temp file
        val input = resolver.openInputStream(docUri)
            ?: throw IllegalStateException("Cannot open stream for $path")
        input.use { stream ->
            val maxMemBytes = 2 * 1024 * 1024
            val memOut = ByteArrayOutputStream()
            val buf = ByteArray(32 * 1024)
            var total = 0
            while (total <= maxMemBytes) {
                val n = stream.read(buf)
                if (n < 0) {
                    return@withContext ByteArraySeekableSource(memOut.toByteArray())
                }
                memOut.write(buf, 0, n)
                total += n
            }
            val tmp = cacheManager.createTempStreamFile()
            tmp.outputStream().use { out ->
                memOut.writeTo(out)
                stream.copyTo(out)
            }
            FileSeekableSource(tmp, deleteOnClose = true)
        }
    }

    private suspend fun resolveDocId(path: VPath): String? {
        docIdCache[path]?.let { return it }
        var current = VPath.ROOT
        for (segment in path.segments) {
            val next = current.resolve(segment)
            if (!docIdCache.containsKey(next)) {
                list(current)
            }
            if (!docIdCache.containsKey(next)) {
                return null
            }
            current = next
        }
        return docIdCache[path]
    }

    private class PfdSeekableSource(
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
