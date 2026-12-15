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
    val lineIndex: LineIndex,
    val sizeTier: SizeTier,
    private val source: TextByteSource
) : Closeable {

    val lineCount: Int get() = lineIndex.lineCount
    val encoding: DetectedEncoding get() = sniffResult.encoding

    companion object {
        const val PLAIN_THRESHOLD_BYTES = 2L * 1024 * 1024
        const val PAGED_THRESHOLD_BYTES = 20L * 1024 * 1024
        const val MAX_DISPLAY_LINE_CHARS = 5_000

        suspend fun open(fileName: String, source: TextByteSource): TextDocument {
            val sample = ByteArray(8192)
            val sampleLen = source.readAt(0L, sample, 0, sample.size).coerceAtLeast(0)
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

            val lineIndex = source.openStream().use { stream ->
                LineIndex.buildFromStream(stream, sniff.encoding)
            }
            val total = lineIndex.totalBytes
            val tier = when {
                total > PAGED_THRESHOLD_BYTES -> SizeTier.PAGED_HUGE
                total > PLAIN_THRESHOLD_BYTES -> SizeTier.PLAIN_LARGE
                else -> SizeTier.NORMAL
            }
            return TextDocument(fileName, sniff, lineIndex, tier, source)
        }
    }

    suspend fun readLine(lineIndexNum: Int, allowFullLongLine: Boolean = false): TextLine {
        if (lineIndexNum < 0 || lineIndexNum >= lineCount) {
            return TextLine(lineIndexNum, "")
        }
        val range = lineIndex.lineByteRange(lineIndexNum)
        val byteLen = (range.last - range.first + 1).toInt().coerceAtLeast(0)
        if (byteLen == 0) return TextLine(lineIndexNum, "")

        val maxReadBytes = if (allowFullLongLine) byteLen else minOf(byteLen, MAX_DISPLAY_LINE_CHARS * 4)
        val buf = ByteArray(maxReadBytes)
        val read = source.readAt(range.first, buf, 0, maxReadBytes).coerceAtLeast(0)
        var decoded = String(buf, 0, read, encoding.charset)
        // Strip trailing \r or \n
        if (decoded.endsWith("\r\n")) {
            decoded = decoded.substring(0, decoded.length - 2)
        } else if (decoded.endsWith("\n") || decoded.endsWith("\r")) {
            decoded = decoded.substring(0, decoded.length - 1)
        }

        if (!allowFullLongLine && (decoded.length > MAX_DISPLAY_LINE_CHARS || byteLen > maxReadBytes)) {
            val truncated = decoded.take(MAX_DISPLAY_LINE_CHARS)
            return TextLine(lineIndexNum, truncated, isTruncated = true, fullLength = maxOf(decoded.length, byteLen))
        }
        return TextLine(lineIndexNum, decoded, isTruncated = false, fullLength = decoded.length)
    }

    suspend fun readLines(startLine: Int, count: Int): List<TextLine> {
        val end = minOf(lineCount, startLine + count)
        val out = ArrayList<TextLine>(maxOf(0, end - startLine))
        for (i in maxOf(0, startLine) until end) {
            out.add(readLine(i))
        }
        return out
    }

    override fun close() {
        source.close()
    }
}
