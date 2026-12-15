package com.metroreader.core.vfs

import android.content.Context
import android.net.Uri
import android.os.ParcelFileDescriptor
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.withContext
import org.apache.commons.compress.archivers.zip.ZipArchiveEntry
import org.apache.commons.compress.archivers.zip.ZipFile
import java.io.File
import java.io.FileInputStream
import java.nio.channels.FileChannel
import java.nio.file.StandardOpenOption

class ZipFs private constructor(
    override val rootId: String,
    private val zipFile: ZipFile,
    private val pfdToClose: ParcelFileDescriptor?,
    private val cacheManager: ArchiveCacheManager?,
    val collapsedRootName: String?,
    private val dirIndex: Map<VPath, List<VEntry>>,
    private val entryIndex: Map<VPath, IndexedZipEntry>
) : VirtualFs {

    private data class IndexedZipEntry(
        val vEntry: VEntry,
        val zipEntry: ZipArchiveEntry
    )

    private val zipMutex = Mutex()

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
        val size = indexed.zipEntry.size
        zipMutex.withLock {
            zipFile.getInputStream(indexed.zipEntry).use { input ->
                if (size in 0..(2L * 1024 * 1024)) {
                    ByteArraySeekableSource(input.readBytes())
                } else {
                    val tmp = cacheManager?.createTempStreamFile()
                        ?: File.createTempFile("zip_entry_", ".tmp")
                    tmp.outputStream().use { out -> input.copyTo(out) }
                    FileSeekableSource(tmp, deleteOnClose = true)
                }
            }
        }
    }

    override fun close() {
        runCatching { zipFile.close() }
        runCatching { pfdToClose?.close() }
    }

    companion object {
        const val MAX_SAFE_ENTRIES = 20_000
        const val MAX_SAFE_UNCOMPRESSED_BYTES = 2L * 1024 * 1024 * 1024 // 2GB

        suspend fun openUri(
            context: Context,
            uri: Uri,
            rootId: String,
            cacheManager: ArchiveCacheManager,
            confirmLargeArchive: Boolean = false,
            onCopyProgress: ((bytesCopied: Long, totalBytes: Long?) -> Unit)? = null
        ): ZipFs = withContext(Dispatchers.IO) {
            if (uri.scheme == "file" && !uri.path.isNullOrBlank()) {
                return@withContext openFile(File(uri.path!!), rootId, cacheManager, confirmLargeArchive)
            }
            var pfd: ParcelFileDescriptor? = null
            var zipFile: ZipFile? = null

            val pfdAttempt = runCatching { context.contentResolver.openFileDescriptor(uri, "r") }.getOrNull()
            if (pfdAttempt != null) {
                val channelAttempt = runCatching {
                    val ch = FileInputStream(pfdAttempt.fileDescriptor).channel
                    // Verify channel is actually seekable
                    ch.size()
                    ZipFile.builder().setSeekableByteChannel(ch).get()
                }.getOrNull()
                if (channelAttempt != null) {
                    pfd = pfdAttempt
                    zipFile = channelAttempt
                } else {
                    runCatching { pfdAttempt.close() }
                }
            }

            if (zipFile == null) {
                // Non-seekable provider fallback: copy once to LRU cache
                val cached = cacheManager.getCachedArchiveFile(uri.toString())
                if (!cached.exists() || cached.length() == 0L) {
                    val tmp = File(cached.parentFile, "${cached.name}.part")
                    context.contentResolver.openInputStream(uri)?.use { input ->
                        tmp.outputStream().use { out ->
                            val buf = ByteArray(64 * 1024)
                            var copied = 0L
                            while (true) {
                                val n = input.read(buf)
                                if (n < 0) break
                                out.write(buf, 0, n)
                                copied += n
                                onCopyProgress?.invoke(copied, null)
                            }
                        }
                    } ?: throw IllegalStateException("Cannot open ZIP URI: $uri")
                    tmp.renameTo(cached)
                    cacheManager.enforceArchiveCacheCap()
                }
                val ch = FileChannel.open(cached.toPath(), StandardOpenOption.READ)
                zipFile = ZipFile.builder().setSeekableByteChannel(ch).get()
            }

            buildIndex(rootId, zipFile, pfd, cacheManager, confirmLargeArchive)
        }

        suspend fun openFile(
            file: File,
            rootId: String,
            cacheManager: ArchiveCacheManager? = null,
            confirmLargeArchive: Boolean = false
        ): ZipFs = withContext(Dispatchers.IO) {
            val ch = FileChannel.open(file.toPath(), StandardOpenOption.READ)
            val zipFile = ZipFile.builder().setSeekableByteChannel(ch).get()
            buildIndex(rootId, zipFile, null, cacheManager, confirmLargeArchive)
        }

        private fun buildIndex(
            rootId: String,
            zipFile: ZipFile,
            pfd: ParcelFileDescriptor?,
            cacheManager: ArchiveCacheManager?,
            confirmLargeArchive: Boolean
        ): ZipFs {
            val rawEntries = ArrayList<Pair<VPath, ZipArchiveEntry>>()
            var totalUncompressed = 0L
            var count = 0

            val enumEntries = zipFile.entries
            while (enumEntries.hasMoreElements()) {
                val ze = enumEntries.nextElement()
                count++
                if (ze.size > 0) totalUncompressed += ze.size
                if (!confirmLargeArchive && (count > MAX_SAFE_ENTRIES || totalUncompressed > MAX_SAFE_UNCOMPRESSED_BYTES)) {
                    runCatching { zipFile.close() }
                    runCatching { pfd?.close() }
                    throw ArchiveSafetyException(count, totalUncompressed)
                }
                // VPath.parse throws SecurityException on zip-slip (".."); skip unsafe entries
                val parsed = try {
                    VPath.parse(ze.name)
                } catch (_: SecurityException) {
                    continue
                }
                if (!parsed.isRoot) {
                    rawEntries.add(parsed to ze)
                }
            }

            // Detect single top-level directory (e.g. GitHub `repo-main/`)
            val singleRoot = ArchiveRootCollapser.detectSingleRootPrefixFromEntries(
                rawEntries.map { it.first to it.second.isDirectory }
            )

            val entryIndex = HashMap<VPath, IndexedZipEntry>(rawEntries.size)
            val dirChildren = HashMap<VPath, MutableMap<String, VEntry>>()

            fun ensureDir(dirPath: VPath, modTime: Long?) {
                if (dirPath.isRoot) return
                if (!entryIndex.containsKey(dirPath)) {
                    val syntheticZip = ZipArchiveEntry("${dirPath.value}/")
                    val vEntry = VEntry(
                        path = dirPath,
                        name = dirPath.name,
                        isDirectory = true,
                        sizeBytes = null,
                        modifiedEpochMs = modTime
                    )
                    entryIndex[dirPath] = IndexedZipEntry(vEntry, syntheticZip)
                    val parent = dirPath.parent ?: VPath.ROOT
                    dirChildren.getOrPut(parent) { HashMap() }.putIfAbsent(vEntry.name, vEntry)
                    ensureDir(parent, modTime)
                }
            }

            for ((rawPath, ze) in rawEntries) {
                val collapsedPath = if (singleRoot != null) {
                    val segs = rawPath.segments
                    if (segs.size <= 1) continue // Skip the collapsed root dir itself
                    VPath.parse(segs.drop(1).joinToString("/"))
                } else {
                    rawPath
                }

                val modTime = ze.time.takeIf { it > 0 }
                if (ze.isDirectory) {
                    ensureDir(collapsedPath, modTime)
                } else {
                    val parent = collapsedPath.parent ?: VPath.ROOT
                    ensureDir(parent, null)
                    val vEntry = VEntry(
                        path = collapsedPath,
                        name = collapsedPath.name,
                        isDirectory = false,
                        sizeBytes = ze.size.takeIf { it >= 0 },
                        modifiedEpochMs = modTime
                    )
                    entryIndex[collapsedPath] = IndexedZipEntry(vEntry, ze)
                    dirChildren.getOrPut(parent) { HashMap() }[vEntry.name] = vEntry
                }
            }

            val sortedDirIndex = HashMap<VPath, List<VEntry>>(dirChildren.size)
            for ((dir, map) in dirChildren) {
                sortedDirIndex[dir] = map.values.sortedWith(NaturalSort.entryComparator)
            }

            return ZipFs(
                rootId = rootId,
                zipFile = zipFile,
                pfdToClose = pfd,
                cacheManager = cacheManager,
                collapsedRootName = singleRoot,
                dirIndex = sortedDirIndex,
                entryIndex = entryIndex
            )
        }
    }
}
