package com.metroreader.core.outline

import com.metroreader.core.highlight.Language
import org.junit.Assert.assertEquals
import org.junit.Test

class OutlineExtractorTest {

    @Test
    fun `extracts Kotlin classes and functions`() {
        val lines = listOf(
            "package com.example",
            "data class User(val id: Int)",
            "interface Repo {",
            "    suspend fun load(): User",
            "}"
        )
        val symbols = OutlineExtractor.extract(lines, Language.KOTLIN)
        assertEquals(3, symbols.size)
        assertEquals("User" to SymbolKind.CLASS, symbols[0].name to symbols[0].kind)
        assertEquals("Repo" to SymbolKind.INTERFACE, symbols[1].name to symbols[1].kind)
        assertEquals("load" to SymbolKind.FUNCTION, symbols[2].name to symbols[2].kind)
    }

    @Test
    fun `extracts Markdown headings`() {
        val lines = listOf(
            "# Title",
            "Some body text",
            "## Section Two"
        )
        val symbols = OutlineExtractor.extract(lines, Language.MARKDOWN)
        assertEquals(2, symbols.size)
        assertEquals("Title", symbols[0].name)
        assertEquals(1, symbols[0].level)
        assertEquals("Section Two", symbols[1].name)
        assertEquals(2, symbols[1].level)
    }
}
