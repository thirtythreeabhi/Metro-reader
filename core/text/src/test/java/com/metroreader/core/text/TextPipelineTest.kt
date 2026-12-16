package com.metroreader.core.text

import kotlinx.coroutines.test.runTest
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test
import java.io.ByteArrayInputStream
import java.io.InputStream

class TextPipelineTest {

    @Test
    fun `TextSniffer detects encodings and binary files`() {
        val utf8 = "fun main() = println(\"hello\")".toByteArray(Charsets.UTF_8)
        assertEquals(SniffResult(FileKind.TEXT, DetectedEncoding.UTF_8), TextSniffer.sniff(utf8, utf8.size, "Main.kt"))

        val utf8Bom = byteArrayOf(0xEF.toByte(), 0xBB.toByte(), 0xBF.toByte()) + "hello".toByteArray()
        assertEquals(SniffResult(FileKind.TEXT, DetectedEncoding.UTF_8_BOM), TextSniffer.sniff(utf8Bom, utf8Bom.size, "a.txt"))

        val utf16Le = byteArrayOf(0xFF.toByte(), 0xFE.toByte(), 'a'.code.toByte(), 0x00)
        assertEquals(SniffResult(FileKind.TEXT, DetectedEncoding.UTF_16_LE), TextSniffer.sniff(utf16Le, utf16Le.size, "a.txt"))

        val utf16Be = byteArrayOf(0xFE.toByte(), 0xFF.toByte(), 0x00, 'a'.code.toByte())
        assertEquals(SniffResult(FileKind.TEXT, DetectedEncoding.UTF_16_BE), TextSniffer.sniff(utf16Be, utf16Be.size, "a.txt"))

        val latin1 = byteArrayOf('c'.code.toByte(), 'a'.code.toByte(), 'f'.code.toByte(), 0xE9.toByte())
        assertEquals(SniffResult(FileKind.TEXT, DetectedEncoding.LATIN_1), TextSniffer.sniff(latin1, latin1.size, "a.txt"))

        val binary = byteArrayOf(0x41, 0x42, 0x00, 0x43)
        assertEquals(FileKind.BINARY, TextSniffer.sniff(binary, binary.size, "data.bin").kind)

        val pdfMagic = "%PDF-1.7\u0000".toByteArray()
        val pdfSniff = TextSniffer.sniff(pdfMagic, pdfMagic.size, "manual.pdf")
        assertEquals(FileKind.BINARY, pdfSniff.kind)
        assertEquals("PDF Document", pdfSniff.detectedType)

        val image = byteArrayOf(0x89.toByte(), 0x50, 0x4E, 0x47)
        assertEquals(FileKind.IMAGE, TextSniffer.sniff(image, image.size, "logo.png").kind)
    }

    @Test
    fun `LineIndex handles LF, CRLF, mixed endings, and no trailing newline`() {
        val mixed = "line1\nline2\r\nline3\rline4".toByteArray(Charsets.UTF_8)
        val index = LineIndex.buildFromStream(ByteArrayInputStream(mixed), DetectedEncoding.UTF_8)
        assertEquals(4, index.lineCount)
        assertEquals(0L, index.offsets[0])
        assertEquals(6L, index.offsets[1])
        assertEquals(13L, index.offsets[2])
        assertEquals(19L, index.offsets[3])
    }

    @Test
    fun `LineIndex handles empty input`() {
        val index = LineIndex.buildFromStream(ByteArrayInputStream(ByteArray(0)), DetectedEncoding.UTF_8)
        assertEquals(1, index.lineCount)
        assertEquals(0L, index.totalBytes)
    }

    @Test
    fun `TextDocument truncates minified lines over 5000 chars and expands on request`() = runTest {
        val longLine = "a".repeat(6000)
        val bytes = "$longLine\nshort".toByteArray(Charsets.UTF_8)
        val source = object : TextByteSource {
            override val size: Long = bytes.size.toLong()
            override suspend fun readAt(position: Long, buffer: ByteArray, offset: Int, length: Int): Int {
                if (position >= bytes.size) return -1
                val n = minOf(length, bytes.size - position.toInt())
                System.arraycopy(bytes, position.toInt(), buffer, offset, n)
                return n
            }
            override suspend fun openStream(): InputStream = ByteArrayInputStream(bytes)
            override fun close() {}
        }
        val doc = TextDocument.open("bundle.min.js", source)
        val truncated = doc.readLine(0, allowFullLongLine = false)
        assertTrue(truncated.isTruncated)
        assertEquals(TextDocument.MAX_DISPLAY_LINE_CHARS, truncated.text.length)

        val full = doc.readLine(0, allowFullLongLine = true)
        assertFalse(full.isTruncated)
        assertEquals(6000, full.text.length)
        doc.close()
    }

    @Test
    fun `LineIndex tracks maxLineBytes and TextDocument handles UTF-8 truncation, batch reads, and close`() = runTest {
        // 4999 'a' + 3-byte UTF-8 euro sign ('€') -> total 5002 bytes, > 5000 chars?
        // Actually MAX_DISPLAY_LINE_CHARS * 4 = 20000 bytes. Let's make a line > 20000 bytes ending in multi-byte UTF-8 at byte 19999..20001.
        val prefix = "a".repeat(19_999)
        val euro = "€" // 3 bytes: E2 82 AC -> bytes 19999, 20000, 20001
        val longUtf8Line = prefix + euro + "tail"
        val content = "$longUtf8Line\nsecond\nthird"
        val bytes = content.toByteArray(Charsets.UTF_8)
        val source = object : TextByteSource {
            override val size: Long = bytes.size.toLong()
            override suspend fun readAt(position: Long, buffer: ByteArray, offset: Int, length: Int): Int {
                if (position >= bytes.size) return -1
                val n = minOf(length, bytes.size - position.toInt())
                System.arraycopy(bytes, position.toInt(), buffer, offset, n)
                return n
            }
            override suspend fun openStream(): InputStream = ByteArrayInputStream(bytes)
            override fun close() {}
        }
        val doc = TextDocument.open("utf8.txt", source)
        assertTrue(doc.lineIndex.maxLineBytes >= 20_000)

        val truncated = doc.readLine(0, allowFullLongLine = false)
        assertTrue(truncated.isTruncated)
        assertFalse(truncated.text.contains('\uFFFD'))

        val batch = doc.readLinesBatch(1, 2)
        assertEquals(2, batch.size)
        assertEquals("second", batch[0].text)
        assertEquals("third", batch[1].text)

        doc.close()
        assertEquals("", doc.readLine(1).text)
        assertTrue(doc.readLinesBatch(0, 2).isEmpty())
    }
}
