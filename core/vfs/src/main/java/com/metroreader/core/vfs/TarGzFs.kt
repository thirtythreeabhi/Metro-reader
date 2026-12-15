package com.metroreader.core.vfs

import android.content.Context
import android.net.Uri
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import org.apache.commons.compress.archivers.tar.TarArchiveInputStream
import org.apache.commons.compress.compressors.gzip.GzipCompressorInputStream
import java.io.File
import java.io.InputStream

class TarGzFs private constructor(
    override val rootId: String,
    private val streamOpener: () -> InputStream,
    private val cacheManager: ArchiveCacheManager,
    val collapsedRootName: String?,
    private val dirIndex: Map<VPath, List<VEntry>>,
    private val entryIndex: Map<VPath, IndexedTarEntry>
) : VirtualFs {

    private data class IndexedTarEntry(
        val vEntry: VEntry,
        val rawArchiveName: String,
        val cachedFile: File?
    )

    override suspend fun list(path: VPath): List<VEntry> = dirIndex[path].orEmpty()

    override suspend fun stat(path: VPath): VEntry? {
        if (path.isRoot) {
            return VEntry(VPath.ROOT, "", isDirectory = true, sizeBytes = null, modifiedEpochMs = null)
        }
        return entryIndex[path]?.vEntry
    }

    override suspend fun open(path: VPath): SeekableSource = withContext(Dispatchers.IO) {
        val indexed = entryIndex[path] ?: throw IllegalArgumentException("Entry not found: $path")
        if (indexed.vEntry.isDirectory) {
            throw IllegalArgumentException("Cannot open directory: $path")
        }
        val cached = indexed.cachedFile
        if (cached != null && cached.exists()) {
            return@withContext FileSeekableSource(cached, deleteOnClose = false)
        }

        // Re-stream archive to extract this large entry
        TarArchiveInputStream(GzipCompressorInputStream(streamOpener().buffered())).use { tar ->
            while (true) {
                val entry = tar.nextEntry ?: break
                if (entry.name == indexed.rawArchiveName) {
                    val tmp = cacheManager.createTempStreamFile()
                    tmp.outputStream().use { out -> tar.copyTo(out) }
                    return@withContext FileSeekableSource(tmp, deleteOnClose = true)
                }
            }
        }
        throw IllegalStateException("Entry disappeared from tar.gz: $path")
    }

    companion object {
        suspend fun openUri(
            context: Context,
            uri: Uri,
            rootId: String,
            cacheManager: ArchiveCacheManager,
            confirmLargeArchive: Boolean = false
        ): TarGzFs = withContext(Dispatchers.IO) {
            // If provider isn't reliably re-openable, cache archive first if needed;
            // ContentResolver.openInputStream(uri) can be called multiple times for SAF URIs.
            val opener = {
                context.contentResolver.openInputStream(uri)
                    ?: throw IllegalStateException("Cannot open tar.gz URI: $uri")
            }
            indexStream(rootId, uri.toString(), opener, cacheManager, confirmLargeArchive)
        }

        suspend fun openFile(
            file: File,
            rootId: String,
            cacheManager: ArchiveCacheManager,
            confirmLargeArchive: Boolean = false
        ): TarGzFs = withContext(Dispatchers.IO) {
            indexStream(rootId, file.absolutePath, { file.inputStream() }, cacheManager, confirmLargeArchive)
        }

        private fun indexStream(
            rootId: String,
            rootKey: String,
            opener: () -> InputStream,
            cacheManager: ArchiveCacheManager,
            confirmLargeArchive: Boolean
        ): TarGzFs {
            data class RawTarMeta(
                val parsedPath: VPath,
                val rawName: String,
                val isDir: Boolean,
                val size: Long,
                val modMs: Long,
                val cachedFile: File?
            )

            val rawList = ArrayList<RawTarMeta>()
            var totalUncompressed = 0L
            var count = 0
            var cachedTotal = 0L

            TarArchiveInputStream(GzipCompressorInputStream(opener().buffered())).use { tar ->
                while (true) {
                    val entry = tar.nextEntry ?: break
                    count++
                    val size = entry.size.coerceAtLeast(0L)
                    totalUncompressed += size
                    if (!confirmLargeArchive &&
                        (count > ZipFs.MAX_SAFE_ENTRIES || totalUncompressed > ZipFs.MAX_SAFE_UNCOMPRESSED_BYTES)
                    ) {
                        throw ArchiveSafetyException(count, totalUncompressed)
                    }
                    val parsed = VPath.parse(entry.name)
                    if (parsed.isRoot) continue

                    var cachedFile: File? = null
                    if (!entry.isDirectory &&
                        size <= ArchiveCacheManager.TAR_SMALL_ENTRY_LIMIT_BYTES &&
                        cachedTotal + size <= ArchiveCacheManager.MAX_TAR_ENTRY_CACHE_BYTES
                    ) {
                        val target = cacheManager.getTarEntryFile(rootKey, entry.name)
                        target.outputStream().use { out -> tar.copyTo(out) }
                        cachedTotal += target.length()
                        cachedFile = target
                    }
                    rawList.add(
                        RawTarMeta(
                            parsedPath = parsed,
                            rawName = entry.name,
                            isDir = entry.isDirectory,
                            size = size,
                            modMs = entry.modTime?.time ?: 0L,
                            cachedFile = cachedFile
                        )
                    )
                }
            }
            cacheManager.enforceTarEntryCacheCap()

            val singleRoot = ArchiveRootCollapser.detectSingleRootPrefixFromEntries(
                rawList.map { it.parsedPath to it.isDir }
            )

            val entryIndex = HashMap<VPath, IndexedTarEntry>(rawList.size)
            val dirChildren = HashMap<VPath, MutableMap<String, VEntry>>()

            fun ensureDir(dirPath: VPath, modMs: Long?) {
                if (dirPath.isRoot) return
                if (!entryIndex.containsKey(dirPath)) {
                    val vEntry = VEntry(dirPath, dirPath.name, isDirectory = true, sizeBytes = null, modifiedEpochMs = modMs)
                    entryIndex[dirPath] = IndexedTarEntry(vEntry, dirPath.value, null)
                    val parent = dirPath.parent ?: VPath.ROOT
                    dirChildren.getOrPut(parent) { HashMap() }.putIfAbsent(vEntry.name, vEntry)
                    ensureDir(parent, modMs)
                }
            }

            for (meta in rawList) {
                val collapsed = if (singleRoot != null) {
                    val segs = meta.parsedPath.segments
                    if (segs.size <= 1) continue
                    VPath.parse(segs.drop(1).joinToString("/"))
                } else {
                    meta.parsedPath
                }
                val modMs = meta.modMs.takeIf { it > 0 }
                if (meta.isDir) {
                    ensureDir(collapsed, modMs)
                } else {
                    val parent = collapsed.parent ?: VPath.ROOT
                    ensureDir(parent, null)
                    val vEntry = VEntry(collapsed, collapsed.name, isDirectory = false, sizeBytes = meta.size, modifiedEpochMs = modMs)
                    entryIndex[collapsed] = IndexedTarEntry(vEntry, meta.rawName, meta.cachedFile)
                    dirChildren.getOrPut(parent) { HashMap() }[vEntry.name] = vEntry
                }
            }

            val sortedDirIndex = HashMap<VPath, List<VEntry>>(dirChildren.size)
            for ((dir, map) in dirChildren) {
                sortedDirIndex[dir] = map.values.sortedWith(NaturalSort.entryComparator)
            }

            return TarGzFs(
                rootId = rootId,
                streamOpener = opener,
                cacheManager = cacheManager,
                collapsedRootName = singleRoot,
                dirIndex = sortedDirIndex,
                entryIndex = entryIndex
            )
        }
    }
}
