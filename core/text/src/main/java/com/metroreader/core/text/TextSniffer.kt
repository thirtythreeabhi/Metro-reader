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
    val encoding: DetectedEncoding,
    val detectedType: String? = null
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
                SniffResult(FileKind.BINARY, DetectedEncoding.UTF_8_BOM, detectBinaryType(sample, len, fileName))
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
                return SniffResult(FileKind.BINARY, DetectedEncoding.LATIN_1, detectBinaryType(sample, len, fileName))
            }
        }

        // Try strict UTF-8 decoding (ignoring incomplete trailing multi-byte sequence at sample boundary)
        val utf8Valid = isLikelyUtf8(sample, len)
        val encoding = if (utf8Valid) DetectedEncoding.UTF_8 else DetectedEncoding.LATIN_1

        if (hasSuspiciousControlDensity(sample, 0, len, isUtf16 = false)) {
            return SniffResult(FileKind.BINARY, encoding, detectBinaryType(sample, len, fileName))
        }

        return SniffResult(FileKind.TEXT, encoding)
    }

    fun detectBinaryType(sample: ByteArray, len: Int, fileName: String): String {
        if (len >= 4 && sample[0] == 0x50.toByte() && sample[1] == 0x4B.toByte() && sample[2] == 0x03.toByte() && sample[3] == 0x04.toByte()) {
            return "ZIP / JAR / APK Archive"
        }
        if (len >= 2 && sample[0] == 0x1F.toByte() && sample[1] == 0x8B.toByte()) {
            return "GZIP Archive"
        }
        if (len >= 4 && sample[0] == 0x25.toByte() && sample[1] == 0x50.toByte() && sample[2] == 0x44.toByte() && sample[3] == 0x46.toByte()) {
            return "PDF Document"
        }
        if (len >= 4 && sample[0] == 0x7F.toByte() && sample[1] == 0x45.toByte() && sample[2] == 0x4C.toByte() && sample[3] == 0x46.toByte()) {
            return "ELF Executable / Library"
        }
        if (len >= 4 && sample[0] == 0xCA.toByte() && sample[1] == 0xFE.toByte() && sample[2] == 0xBA.toByte() && sample[3] == 0xBE.toByte()) {
            return "Java Class / Mach-O"
        }
        if (len >= 4 && sample[0] == 0x00.toByte() && sample[1] == 0x61.toByte() && sample[2] == 0x73.toByte() && sample[3] == 0x6D.toByte()) {
            return "WebAssembly Binary"
        }
        if (len >= 16 && String(sample, 0, 15, Charsets.US_ASCII) == "SQLite format 3") {
            return "SQLite Database"
        }
        if (len >= 4 && sample[0] == 0x00.toByte() && sample[1] == 0x01.toByte() && sample[2] == 0x00.toByte() && sample[3] == 0x00.toByte()) {
            return "TrueType Font"
        }
        val ext = fileName.substringAfterLast('.', "").uppercase()
        return if (ext.isNotEmpty()) "$ext Binary" else "Binary Data"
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
