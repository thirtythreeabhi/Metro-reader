package com.metroreader.core.vfs

import android.content.Context
import java.io.File
import java.security.MessageDigest

class ArchiveCacheManager(baseCacheDir: File) {
    constructor(context: Context) : this(context.cacheDir)

    private val archiveCacheDir = File(baseCacheDir, "archives").apply { mkdirs() }
    private val tarEntryCacheDir = File(baseCacheDir, "targz_entries").apply { mkdirs() }

    companion object {
        const val MAX_ARCHIVE_CACHE_BYTES = 500L * 1024 * 1024 // 500MB
        const val MAX_TAR_ENTRY_CACHE_BYTES = 50L * 1024 * 1024 // 50MB
        const val TAR_SMALL_ENTRY_LIMIT_BYTES = 256L * 1024 // 256KB
    }

    fun getCachedArchiveFile(key: String): File {
        val hash = sha256(key)
        val file = File(archiveCacheDir, "$hash.bin")
        if (file.exists()) {
            file.setLastModified(System.currentTimeMillis())
        }
        return file
    }

    fun enforceArchiveCacheCap() {
        enforceLruCap(archiveCacheDir, MAX_ARCHIVE_CACHE_BYTES)
    }

    fun getTarEntryFile(rootKey: String, entryPath: String): File {
        val dir = File(tarEntryCacheDir, sha256(rootKey)).apply { mkdirs() }
        val file = File(dir, sha256(entryPath))
        if (file.exists()) {
            file.setLastModified(System.currentTimeMillis())
        }
        return file
    }

    fun enforceTarEntryCacheCap() {
        enforceLruCap(tarEntryCacheDir, MAX_TAR_ENTRY_CACHE_BYTES)
    }

    fun clearTarEntries(rootKey: String) {
        File(tarEntryCacheDir, sha256(rootKey)).deleteRecursively()
    }

    fun createTempStreamFile(): File {
        val dir = File(archiveCacheDir, "tmp").apply { mkdirs() }
        return File.createTempFile("stream_", ".tmp", dir)
    }

    private fun enforceLruCap(root: File, maxBytes: Long) {
        val files = root.walkTopDown().filter { it.isFile }.toList()
        var total = files.sumOf { it.length() }
        if (total <= maxBytes) return
        val sorted = files.sortedBy { it.lastModified() }
        for (f in sorted) {
            if (total <= maxBytes) break
            val len = f.length()
            if (f.delete()) {
                total -= len
            }
        }
    }

    private fun sha256(input: String): String {
        val digest = MessageDigest.getInstance("SHA-256").digest(input.toByteArray())
        return digest.joinToString("") { "%02x".format(it) }.take(32)
    }
}
