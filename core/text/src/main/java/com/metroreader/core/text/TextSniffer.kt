package com.metroreader.core.text

import java.nio.ByteBuffer
import java.nio.charset.Charset
import java.nio.charset.CodingErrorAction

enum class DetectedEncoding(val charset: Charset, val bomBytes: Int, val displayName: String) {
    UTF_8(Charsets.UTF_8, 0, "UTF-8"),
    UTF_8_BOM(Charsets.UTF_8, 3, "UTF-8 BOM"),
    UTF_16_LE(Charsets.UTF_16LE, 2, "UTF-16 LE"),
    UTF_16_BE(Charsets.UTF_16BE, 2, "UTF-16 BE"),
    LATIN_1(Charsets.ISO_8859_1, 0, "ISO-8859-1")
}

enum class FileKind {
    TEXT,
    IMAGE,
    BINARY
}

data class SniffResult(
    val kind: FileKind,
    val encoding: DetectedEncoding
)

object TextSniffer {
    private val imageExtensions = setOf("png", "jpg", "jpeg", "gif", "webp", "svg")

    fun isImageExtension(fileName: String): Boolean {
        val ext = fileName.substringAfterLast('.', "").lowercase()
        return ext in imageExtensions
    }

    fun sniff(sample: ByteArray, length: Int, fileName: String): SniffResult {
        if (isImageExtension(fileName)) {
            return SniffResult(FileKind.IMAGE, DetectedEncoding.UTF_8)
        }
        val len = minOf(length, sample.size)
        if (len == 0) {
            return SniffResult(FileKind.TEXT, DetectedEncoding.UTF_8)
        }

        // Check BOMs
        if (len >= 3 && sample[0] == 0xEF.toByte() && sample[1] == 0xBB.toByte() && sample[2] == 0xBF.toByte()) {
            return if (hasSuspiciousControlDensity(sample, 3, len, isUtf16 = false)) {
                SniffResult(FileKind.BINARY, DetectedEncoding.UTF_8_BOM)
            } else {
                SniffResult(FileKind.TEXT, DetectedEncoding.UTF_8_BOM)
            }
        }
        if (len >= 2 && sample[0] == 0xFF.toByte() && sample[1] == 0xFE.toByte()) {
            return SniffResult(FileKind.TEXT, DetectedEncoding.UTF_16_LE)
        }
        if (len >= 2 && sample[0] == 0xFE.toByte() && sample[1] == 0xFF.toByte()) {
            return SniffResult(FileKind.TEXT, DetectedEncoding.UTF_16_BE)
        }

        // NUL byte check for non-UTF16
        for (i in 0 until len) {
            if (sample[i] == 0.toByte()) {
                return SniffResult(FileKind.BINARY, DetectedEncoding.LATIN_1)
            }
        }

        // Try strict UTF-8 decoding (ignoring incomplete trailing multi-byte sequence at sample boundary)
        val utf8Valid = isLikelyUtf8(sample, len)
        val encoding = if (utf8Valid) DetectedEncoding.UTF_8 else DetectedEncoding.LATIN_1

        if (hasSuspiciousControlDensity(sample, 0, len, isUtf16 = false)) {
            return SniffResult(FileKind.BINARY, encoding)
        }

        return SniffResult(FileKind.TEXT, encoding)
    }

    private fun isLikelyUtf8(sample: ByteArray, len: Int): Boolean {
        // Trim up to 3 trailing bytes in case sample cut mid-character
        val decoder = Charsets.UTF_8.newDecoder()
            .onMalformedInput(CodingErrorAction.REPORT)
            .onUnmappableCharacter(CodingErrorAction.REPORT)
        val trimEnd = maxOf(0, len - 3)
        val checkLen = if (len > 4) trimEnd else len
        return try {
            decoder.decode(ByteBuffer.wrap(sample, 0, checkLen))
            true
        } catch (_: Exception) {
            false
        }
    }

    private fun hasSuspiciousControlDensity(sample: ByteArray, start: Int, len: Int, isUtf16: Boolean): Boolean {
        if (isUtf16 || len <= start) return false
        var controlCount = 0
        for (i in start until len) {
            val b = sample[i].toInt() and 0xFF
            if (b < 0x20 && b != 0x09 && b != 0x0A && b != 0x0D && b != 0x0C) {
                controlCount++
            }
        }
        return controlCount * 20 > (len - start) // > 5% non-whitespace control chars
    }
}
