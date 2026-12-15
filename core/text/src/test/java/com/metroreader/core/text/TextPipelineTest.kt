package com.metroreader.core.text

import org.junit.Assert.assertEquals
import org.junit.Test
import java.io.ByteArrayInputStream

class TextPipelineTest {

    @Test
    fun `TextSniffer detects encodings and binary files`() {
        val utf8 = "fun main() = println(\"hello\")".toByteArray(Charsets.UTF_8)
        assertEquals(SniffResult(FileKind.TEXT, DetectedEncoding.UTF_8), TextSniffer.sniff(utf8, utf8.size, "Main.kt"))

        val utf8Bom = byteArrayOf(0xEF.toByte(), 0xBB.toByte(), 0xBF.toByte()) + "hello".toByteArray()
        assertEquals(SniffResult(FileKind.TEXT, DetectedEncoding.UTF_8_BOM), TextSniffer.sniff(utf8Bom, utf8Bom.size, "a.txt"))

        val utf16Le = byteArrayOf(0xFF.toByte(), 0xFE.toByte(), 'a'.code.toByte(), 0x00)
        assertEquals(SniffResult(FileKind.TEXT, DetectedEncoding.UTF_16_LE), TextSniffer.sniff(utf16Le, utf16Le.size, "a.txt"))

        val binary = byteArrayOf(0x41, 0x42, 0x00, 0x43)
        assertEquals(FileKind.BINARY, TextSniffer.sniff(binary, binary.size, "data.bin").kind)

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
}
