package com.metroreader.feature.markdown

import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class MarkdownParserTest {

    @Test
    fun `parses headings, task lists, tables, code blocks, and links`() {
        val md = """
            # Main Title

            - [x] Done task
            - [ ] Open task

            | Col1 | Col2 |
            | :--- | ---: |
            | `a`  | **b** |

            ```kotlin
            val x = 1
            ```

            See [docs](docs/README.md).
        """.trimIndent()

        val blocks = MarkdownParser.parse(md)
        assertTrue(blocks[0] is MdBlock.Heading)
        assertEquals(1, (blocks[0] as MdBlock.Heading).level)

        val list = blocks[1] as MdBlock.BulletList
        assertEquals(true, list.items[0].checked)
        assertEquals(false, list.items[1].checked)

        val table = blocks[2] as MdBlock.Table
        assertEquals(2, table.headers.size)
        assertEquals(1, table.rows.size)

        val code = blocks[3] as MdBlock.CodeBlock
        assertEquals("kotlin", code.language)
        assertEquals("val x = 1", code.code)

        val para = blocks[4] as MdBlock.Paragraph
        assertTrue(para.inlines.any { it is MdInline.Link && it.url == "docs/README.md" })
    }

    @Test
    fun `parses nested list indent levels and linked image badges`() {
        val md = """
            - Top item
              - Nested item
                - Deep item

            [![Build Status](https://img.shields.io/badge/build-passing-green)](https://ci.example.com)
        """.trimIndent()
        val blocks = MarkdownParser.parse(md)
        val list = blocks[0] as MdBlock.BulletList
        assertEquals(0, list.items[0].indentLevel)
        assertEquals(1, list.items[1].indentLevel)
        assertEquals(2, list.items[2].indentLevel)

        val para = blocks[1] as MdBlock.Paragraph
        assertTrue(para.inlines.any { it is MdInline.Link && it.text == "Build Status" && it.url == "https://ci.example.com" })
    }

    @Test
    fun `records sourceLine on blocks and maps lines to block indices`() {
        val md = """
            # Title

            First paragraph.

            ```kotlin
            val a = 1
            ```

            Second paragraph.
        """.trimIndent()
        val blocks = MarkdownParser.parse(md)
        assertEquals(0, blocks[0].sourceLine)
        assertEquals(2, blocks[1].sourceLine)
        assertEquals(4, blocks[2].sourceLine)
        assertEquals(8, blocks[3].sourceLine)

        assertEquals(0, MarkdownParser.findBlockIndexForLine(blocks, 0))
        assertEquals(1, MarkdownParser.findBlockIndexForLine(blocks, 2))
        assertEquals(2, MarkdownParser.findBlockIndexForLine(blocks, 5))
        assertEquals(3, MarkdownParser.findBlockIndexForLine(blocks, 100))
    }
}
