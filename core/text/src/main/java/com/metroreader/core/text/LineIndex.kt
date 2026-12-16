package com.metroreader.core.text

import java.io.InputStream

/**
 * Compact line-offset index storing start byte offset of each line in a [LongArray].
 * Memory cost: ~8 bytes per line.
 */
class LineIndex(
    val offsets: LongArray,
    val lineCount: Int,
    val totalBytes: Long,
    val bomBytes: Int,
    val maxLineBytes: Int = 0
) {
    /**
     * Returns [startOffset, endOffsetExclusive] in bytes (including any trailing \r or \n,
     * which [TextDocument.readLine] strips) for [lineIndex].
     */
    fun lineByteRange(lineIndex: Int): LongRange {
        val start = offsets[lineIndex]
        val end = if (lineIndex + 1 < lineCount) offsets[lineIndex + 1] else totalBytes
        return start until end
    }

    companion object {
        fun buildFromStream(
            stream: InputStream,
            encoding: DetectedEncoding,
            onPartialIndex: ((LineIndex) -> Unit)? = null
        ): LineIndex {
            val bom = encoding.bomBytes
            var capacity = 256
            var offsets = LongArray(capacity)
            var count = 0
            var maxLineBytes = 0
            var partialEmitted = false

            fun addOffset(off: Long) {
                if (count > 0) {
                    val prevLen = (off - offsets[count - 1]).coerceAtLeast(0L).coerceAtMost(Int.MAX_VALUE.toLong()).toInt()
                    if (prevLen > maxLineBytes) maxLineBytes = prevLen
                }
                if (count == capacity) {
                    capacity = capacity * 2
                    offsets = offsets.copyOf(capacity)
                }
                offsets[count++] = off
                if (!partialEmitted && onPartialIndex != null && (count >= 2000 || off >= 256 * 1024)) {
                    partialEmitted = true
                    onPartialIndex(
                        LineIndex(
                            offsets = offsets.copyOf(count),
                            lineCount = count,
                            totalBytes = off,
                            bomBytes = bom,
                            maxLineBytes = maxLineBytes
                        )
                    )
                }
            }

            val isUtf16 = encoding == DetectedEncoding.UTF_16_LE || encoding == DetectedEncoding.UTF_16_BE
            val buf = ByteArray(64 * 1024)
            var totalRead = 0L
            var hasAnyContentAfterBom = false
            var endedWithNewline = false

            addOffset(bom.toLong())

            if (!isUtf16) {
                var prevWasCr = false
                while (true) {
                    val n = stream.read(buf)
                    if (n <= 0) break
                    for (i in 0 until n) {
                        val pos = totalRead + i
                        if (pos < bom) continue
                        hasAnyContentAfterBom = true
                        val b = buf[i]
                        if (prevWasCr) {
                            prevWasCr = false
                            if (b == '\n'.code.toByte()) {
                                // CRLF: line starts right after LF
                                addOffset(pos + 1)
                                endedWithNewline = true
                                continue
                            } else {
                                // Standalone CR
                                addOffset(pos)
                            }
                        }
                        if (b == '\n'.code.toByte()) {
                            addOffset(pos + 1)
                            endedWithNewline = true
                        } else if (b == '\r'.code.toByte()) {
                            prevWasCr = true
                            endedWithNewline = true
                        } else {
                            endedWithNewline = false
                        }
                    }
                    totalRead += n
                }
                if (prevWasCr) {
                    addOffset(totalRead)
                }
            } else {
                // UTF-16: 2-byte code units
                val le = encoding == DetectedEncoding.UTF_16_LE
                var pendingByte: Int = -1
                var prevWasCr = false
                while (true) {
                    val n = stream.read(buf)
                    if (n <= 0) break
                    for (i in 0 until n) {
                        val pos = totalRead + i
                        if (pos < bom) continue
                        hasAnyContentAfterBom = true
                        val b = buf[i].toInt() and 0xFF
                        if (pendingByte == -1) {
                            pendingByte = b
                        } else {
                            val ch = if (le) (b shl 8) or pendingByte else (pendingByte shl 8) or b
                            pendingByte = -1
                            val unitEndPos = pos + 1
                            if (prevWasCr) {
                                prevWasCr = false
                                if (ch == '\n'.code) {
                                    addOffset(unitEndPos)
                                    endedWithNewline = true
                                    continue
                                } else {
                                    addOffset(unitEndPos - 2)
                                }
                            }
                            if (ch == '\n'.code) {
                                addOffset(unitEndPos)
                                endedWithNewline = true
                            } else if (ch == '\r'.code) {
                                prevWasCr = true
                                endedWithNewline = true
                            } else {
                                endedWithNewline = false
                            }
                        }
                    }
                    totalRead += n
                }
                if (prevWasCr) {
                    addOffset(totalRead)
                }
            }

            // If the file ended with a newline, the trailing offset we added would represent an empty line
            // after the final newline; keep at least 1 line for empty files, otherwise trim trailing empty slot.
            val finalCount = if (hasAnyContentAfterBom && endedWithNewline && count > 1) {
                count - 1
            } else {
                count
            }
            if (finalCount > 0) {
                val lastLen = (totalRead - offsets[finalCount - 1]).coerceAtLeast(0L).coerceAtMost(Int.MAX_VALUE.toLong()).toInt()
                if (lastLen > maxLineBytes) maxLineBytes = lastLen
            }

            return LineIndex(
                offsets = offsets.copyOf(finalCount),
                lineCount = finalCount,
                totalBytes = totalRead,
                bomBytes = bom,
                maxLineBytes = maxLineBytes
            )
        }
    }
}
