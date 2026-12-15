package com.metroreader.core.vfs

import java.io.Closeable
import java.io.InputStream

/**
 * Normalized, relative virtual path. Never contains ".." or leading/trailing slashes.
 * Root is represented by [ROOT] (empty segments).
 */
@JvmInline
value class VPath private constructor(val value: String) {
    val isRoot: Boolean get() = value.isEmpty()

    val name: String
        get() = if (value.isEmpty()) "" else value.substringAfterLast('/')

    val parent: VPath?
        get() = when {
            value.isEmpty() -> null
            '/' !in value -> ROOT
            else -> VPath(value.substringBeforeLast('/'))
        }

    val segments: List<String>
        get() = if (value.isEmpty()) emptyList() else value.split('/')

    fun resolve(child: String): VPath {
        val normalizedChild = normalize(child)
        return if (value.isEmpty()) {
            normalizedChild
        } else if (normalizedChild.isRoot) {
            this
        } else {
            parse("$value/${normalizedChild.value}")
        }
    }

    fun resolveRelative(relativePath: String): VPath? {
        val combined = if (isRoot) relativePath else "$value/$relativePath"
        return runCatching { parse(combined) }.getOrNull()
    }

    override fun toString(): String = value

    companion object {
        val ROOT = VPath("")

        /**
         * Normalizes [raw] and rejects zip-slip ("..") or NUL bytes.
         * Throws [SecurityException] if any segment is "..".
         */
        fun parse(raw: String): VPath {
            if ('\u0000' in raw) {
                throw SecurityException("NUL byte in path: $raw")
            }
            val replaced = raw.replace('\\', '/')
            val parts = replaced.split('/')
            val clean = ArrayList<String>(parts.size)
            for (part in parts) {
                when (part) {
                    "", "." -> continue
                    ".." -> throw SecurityException("Path traversal ('..') rejected: $raw")
                    else -> clean.add(part)
                }
            }
            return VPath(clean.joinToString("/"))
        }

        fun normalize(raw: String): VPath = parse(raw)

        /**
         * Resolves a relative link (like `../docs/README.md`) from a base file's directory,
         * clamping/rejecting escapes above root.
         */
        fun resolveLink(fromDir: VPath, link: String): VPath? {
            if ('\u0000' in link) return null
            val stack = fromDir.segments.toMutableList()
            for (part in link.replace('\\', '/').split('/')) {
                when (part) {
                    "", "." -> continue
                    ".." -> {
                        if (stack.isEmpty()) return null
                        stack.removeAt(stack.lastIndex)
                    }
                    else -> stack.add(part)
                }
            }
            return VPath(stack.joinToString("/"))
        }
    }
}

data class VEntry(
    val path: VPath,
    val name: String,
    val isDirectory: Boolean,
    val sizeBytes: Long?,
    val modifiedEpochMs: Long?
)

interface SeekableSource : Closeable {
    val size: Long?
    suspend fun read(position: Long, buffer: ByteArray, offset: Int = 0, length: Int = buffer.size - offset): Int
    suspend fun openStream(): InputStream
}

interface VirtualFs : Closeable {
    val rootId: String
    suspend fun list(path: VPath): List<VEntry>
    suspend fun open(path: VPath): SeekableSource
    suspend fun stat(path: VPath): VEntry?
    override fun close() {}
}

class ArchiveSafetyException(
    val entryCount: Int,
    val totalUncompressedBytes: Long
) : Exception("Archive exceeds safety threshold: $entryCount entries, $totalUncompressedBytes bytes")

object NaturalSort {
    val entryComparator: Comparator<VEntry> = Comparator { a, b ->
        if (a.isDirectory != b.isDirectory) {
            if (a.isDirectory) -1 else 1
        } else {
            compareNatural(a.name, b.name)
        }
    }

    fun compareNatural(a: String, b: String): Int {
        var ia = 0
        var ib = 0
        val la = a.length
        val lb = b.length
        while (ia < la && ib < lb) {
            val ca = a[ia]
            val cb = b[ib]
            if (ca.isDigit() && cb.isDigit()) {
                var za = ia
                while (za < la && a[za] == '0') za++
                var zb = ib
                while (zb < lb && b[zb] == '0') zb++

                var ea = za
                while (ea < la && a[ea].isDigit()) ea++
                var eb = zb
                while (eb < lb && b[eb].isDigit()) eb++

                val lenA = ea - za
                val lenB = eb - zb
                if (lenA != lenB) return lenA.compareTo(lenB)

                for (k in 0 until lenA) {
                    val d = a[za + k].compareTo(b[zb + k])
                    if (d != 0) return d
                }
                // Same numeric value; shorter leading zeros first
                val totalA = ea - ia
                val totalB = eb - ib
                if (totalA != totalB) return totalA.compareTo(totalB)
                ia = ea
                ib = eb
            } else {
                val cmp = ca.lowercaseChar().compareTo(cb.lowercaseChar())
                if (cmp != 0) return cmp
                val exact = ca.compareTo(cb)
                if (exact != 0) return exact
                ia++
                ib++
            }
        }
        return (la - ia).compareTo(lb - ib)
    }
}

/**
 * Helper to detect and strip a single top-level directory (e.g. GitHub's `repo-main/`).
 */
object ArchiveRootCollapser {
    fun detectSingleRootPrefix(paths: Iterable<VPath>): String? {
        var candidate: String? = null
        var hasRootFile = false
        for (p in paths) {
            if (p.isRoot) continue
            val first = p.segments.firstOrNull() ?: continue
            if (p.segments.size == 1) {
                // Could be a top-level file or the single top-level directory itself.
                // We can't tell from VPath alone unless we know it's a dir, so caller passes only file paths or dir+file.
            }
            if (candidate == null) {
                candidate = first
            } else if (candidate != first) {
                return null
            }
        }
        return if (hasRootFile) null else candidate
    }

    fun detectSingleRootPrefixFromEntries(entries: Iterable<Pair<VPath, Boolean>>): String? {
        var candidate: String? = null
        for ((path, isDir) in entries) {
            if (path.isRoot) continue
            val segs = path.segments
            if (segs.size == 1 && !isDir) {
                // A file directly at root means we cannot collapse
                return null
            }
            val first = segs.first()
            if (candidate == null) {
                candidate = first
            } else if (candidate != first) {
                return null
            }
        }
        return candidate
    }
}
