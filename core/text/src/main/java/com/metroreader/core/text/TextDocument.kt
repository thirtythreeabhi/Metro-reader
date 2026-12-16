package com.metroreader.core.text

import java.io.Closeable
import java.io.InputStream

interface TextByteSource : Closeable {
    val size: Long?
    suspend fun readAt(position: Long, buffer: ByteArray, offset: Int = 0, length: Int = buffer.size - offset): Int
    suspend fun openStream(): InputStream
}

enum class SizeTier {
    NORMAL,       // <= 2MB: full highlighting
    PLAIN_LARGE,  // > 2MB..20MB: plain mode with banner
    PAGED_HUGE    // > 20MB: paged streaming, plain mode
}

data class TextLine(
    val lineNumber: Int, // 0-based
    val text: String,
    val isTruncated: Boolean = false,
    val fullLength: Int = text.length
)

class TextDocument(
    val fileName: String,
    val sniffResult: SniffResult,
    lineIndex: LineIndex,
    val sizeTier: SizeTier,
    private val source: TextByteSource
) : Closeable {

    @Volatile
    var lineIndex: LineIndex = lineIndex
        private set

    @Volatile
    private var isClosed: Boolean = false

    val lineCount: Int get() = lineIndex.lineCount
    val encoding: DetectedEncoding get() = sniffResult.encoding

    fun updateLineIndex(newIndex: LineIndex) {
        lineIndex = newIndex
    }

    companion object {
        const val PLAIN_THRESHOLD_BYTES = 2L * 1024 * 1024
        const val PAGED_THRESHOLD_BYTES = 20L * 1024 * 1024
        const val MAX_DISPLAY_LINE_CHARS = 5_000
        private const val BATCH_READ_MAX_BYTES = 512 * 1024

        suspend fun open(
            fileName: String,
            source: TextByteSource,
            onPartialIndex: ((TextDocument) -> Unit)? = null
        ): TextDocument {
            val sample = ByteArray(8192)
            val sampleLen = runCatching { source.readAt(0L, sample, 0, sample.size) }.getOrDefault(0).coerceAtLeast(0)
            val sniff = TextSniffer.sniff(sample, sampleLen, fileName)

            if (sniff.kind != FileKind.TEXT) {
                return TextDocument(
                    fileName = fileName,
                    sniffResult = sniff,
                    lineIndex = LineIndex(longArrayOf(0L), 0, source.size ?: 0L, 0),
                    sizeTier = SizeTier.NORMAL,
                    source = source
                )
            }

            var docRef: TextDocument? = null
            val totalEst = source.size ?: 0L
            val estTier = when {
                totalEst > PAGED_THRESHOLD_BYTES -> SizeTier.PAGED_HUGE
                totalEst > PLAIN_THRESHOLD_BYTES -> SizeTier.PLAIN_LARGE
                else -> SizeTier.NORMAL
            }

            val lineIndex = source.openStream().use { stream ->
                LineIndex.buildFromStream(stream, sniff.encoding) { partial ->
                    if (onPartialIndex != null) {
                        val d = docRef ?: TextDocument(fileName, sniff, partial, estTier, source).also { docRef = it }
                        d.updateLineIndex(partial)
                        onPartialIndex(d)
                    }
                }
            }
            val total = lineIndex.totalBytes
            val tier = when {
                total > PAGED_THRESHOLD_BYTES -> SizeTier.PAGED_HUGE
                total > PLAIN_THRESHOLD_BYTES -> SizeTier.PLAIN_LARGE
                else -> SizeTier.NORMAL
            }
            val existing = docRef
            if (existing != null) {
                existing.updateLineIndex(lineIndex)
                return existing
            }
            return TextDocument(fileName, sniff, lineIndex, tier, source)
        }
    }

    suspend fun readLine(lineIndexNum: Int, allowFullLongLine: Boolean = false): TextLine {
        val idxSnapshot = lineIndex
        if (isClosed || lineIndexNum < 0 || lineIndexNum >= idxSnapshot.lineCount) {
            return TextLine(lineIndexNum, "")
        }
        val range = idxSnapshot.lineByteRange(lineIndexNum)
        val byteLen = (range.last - range.first + 1).toInt().coerceAtLeast(0)
        if (byteLen == 0) return TextLine(lineIndexNum, "")

        val maxReadBytes = if (allowFullLongLine) byteLen else minOf(byteLen, MAX_DISPLAY_LINE_CHARS * 4)
        val buf = ByteArray(maxReadBytes)
        val read = runCatching { source.readAt(range.first, buf, 0, maxReadBytes) }.getOrDefault(0).coerceAtLeast(0)
        if (read == 0) return TextLine(lineIndexNum, "")
        return decodeLineFromBuffer(lineIndexNum, buf, 0, read, byteLen, maxReadBytes, allowFullLongLine)
    }

    suspend fun readLines(startLine: Int, count: Int): List<TextLine> {
        if (isClosed) return emptyList()
        val end = minOf(lineCount, startLine + count)
        val out = ArrayList<TextLine>(maxOf(0, end - startLine))
        for (i in maxOf(0, startLine) until end) {
            out.add(readLine(i))
        }
        return out
    }

    suspend fun readLinesBatch(startLine: Int, count: Int): List<TextLine> {
        val idxSnapshot = lineIndex
        val totalLines = idxSnapshot.lineCount
        if (isClosed || totalLines == 0 || startLine >= totalLines || count <= 0) {
            return emptyList()
        }
        val actualStart = startLine.coerceAtLeast(0)
        val requestedEnd = minOf(totalLines, actualStart + count)
        val startOffset = idxSnapshot.offsets[actualStart]

        var batchEnd = actualStart
        while (batchEnd < requestedEnd) {
            val lineEnd = if (batchEnd + 1 < totalLines) idxSnapshot.offsets[batchEnd + 1] else idxSnapshot.totalBytes
            if (batchEnd > actualStart && (lineEnd - startOffset) > BATCH_READ_MAX_BYTES) {
                break
            }
            batchEnd++
        }

        val endOffset = if (batchEnd < totalLines) idxSnapshot.offsets[batchEnd] else idxSnapshot.totalBytes
        val spanBytes = (endOffset - startOffset).toInt().coerceAtLeast(0)
        if (spanBytes <= 0) {
            return (actualStart until batchEnd).map { TextLine(it, "") }
        }
        if (spanBytes > BATCH_READ_MAX_BYTES && batchEnd == actualStart + 1) {
            return listOf(readLine(actualStart))
        }

        val buf = ByteArray(spanBytes)
        val totalRead = runCatching { source.readAt(startOffset, buf, 0, spanBytes) }.getOrDefault(0).coerceAtLeast(0)
        if (totalRead == 0) {
            return (actualStart until batchEnd).map { TextLine(it, "") }
        }

        val out = ArrayList<TextLine>(batchEnd - actualStart)
        for (i in actualStart until batchEnd) {
            val range = idxSnapshot.lineByteRange(i)
            val relStart = (range.first - startOffset).toInt().coerceIn(0, totalRead)
            val relEnd = ((range.last + 1) - startOffset).toInt().coerceIn(relStart, totalRead)
            val byteLen = relEnd - relStart
            if (byteLen <= 0) {
                out.add(TextLine(i, ""))
            } else {
                val maxBytes = minOf(byteLen, MAX_DISPLAY_LINE_CHARS * 4)
                out.add(decodeLineFromBuffer(i, buf, relStart, maxBytes, byteLen, maxBytes, allowFullLongLine = false))
            }
        }
        return out
    }

    suspend fun readAllText(): String? {
        if (isClosed) return null
        return runCatching {
            source.openStream().use { stream ->
                val bytes = stream.readBytes()
                val bom = encoding.bomBytes.coerceIn(0, bytes.size)
                String(bytes, bom, bytes.size - bom, encoding.charset)
            }
        }.getOrNull()
    }

    private fun decodeLineFromBuffer(
        lineIndexNum: Int,
        buf: ByteArray,
        offset: Int,
        read: Int,
        byteLen: Int,
        maxReadBytes: Int,
        allowFullLongLine: Boolean
    ): TextLine {
        val truncatedByBytes = !allowFullLongLine && byteLen > maxReadBytes
        val safeLen = if (truncatedByBytes) {
            trimIncompleteTrailingCodeUnit(buf, offset, read)
        } else {
            read
        }
        var decoded = String(buf, offset, safeLen, encoding.charset)
        // Strip trailing \r or \n
        if (decoded.endsWith("\r\n")) {
            decoded = decoded.substring(0, decoded.length - 2)
        } else if (decoded.endsWith("\n") || decoded.endsWith("\r")) {
            decoded = decoded.substring(0, decoded.length - 1)
        }

        if (!allowFullLongLine && (decoded.length > MAX_DISPLAY_LINE_CHARS || truncatedByBytes)) {
            val truncated = decoded.take(MAX_DISPLAY_LINE_CHARS)
            return TextLine(lineIndexNum, truncated, isTruncated = true, fullLength = maxOf(decoded.length, byteLen))
        }
        return TextLine(lineIndexNum, decoded, isTruncated = false, fullLength = decoded.length)
    }

    private fun trimIncompleteTrailingCodeUnit(buf: ByteArray, offset: Int, len: Int): Int {
        if (len <= 0) return 0
        return when (encoding) {
            DetectedEncoding.UTF_8, DetectedEncoding.UTF_8_BOM -> {
                var i = len - 1
                while (i >= 0 && (len - i) <= 4) {
                    val b = buf[offset + i].toInt() and 0xFF
                    if ((b and 0x80) == 0) {
                        return len
                    }
                    if ((b and 0xC0) == 0xC0) {
                        val expectedLen = when {
                            (b and 0xE0) == 0xC0 -> 2
                            (b and 0xF0) == 0xE0 -> 3
                            (b and 0xF8) == 0xF0 -> 4
                            else -> 1
                        }
                        return if ((len - i) < expectedLen) i else len
                    }
                    i--
                }
                len
            }
            DetectedEncoding.UTF_16_LE, DetectedEncoding.UTF_16_BE -> {
                var safe = len and 1.inv()
                if (safe >= 2) {
                    val b0 = buf[offset + safe - 2].toInt() and 0xFF
                    val b1 = buf[offset + safe - 1].toInt() and 0xFF
                    val unit = if (encoding == DetectedEncoding.UTF_16_LE) (b1 shl 8) or b0 else (b0 shl 8) or b1
                    if (unit in 0xD800..0xDBFF) {
                        safe -= 2
                    }
                }
                safe
            }
            DetectedEncoding.LATIN_1 -> len
        }
    }

    override fun close() {
        isClosed = true
        runCatching { source.close() }
    }
}
