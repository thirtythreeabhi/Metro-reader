package com.metroreader.core.outline

import com.metroreader.core.highlight.Language
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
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

    @Test
    fun `extracts Python, Go, and Rust symbols`() {
        val py = OutlineExtractor.extract(listOf("class Foo:", "    async def bar(self):"), Language.PYTHON)
        assertEquals(listOf("Foo", "bar"), py.map { it.name })

        val go = OutlineExtractor.extract(listOf("type Server struct {", "func (s *Server) Start() {"), Language.GO)
        assertEquals(listOf("Server", "Start"), go.map { it.name })

        val rust = OutlineExtractor.extract(listOf("pub trait Reader {", "pub async fn open() {"), Language.RUST)
        assertEquals(listOf("Reader", "open"), rust.map { it.name })
    }

    @Test
    fun `ignores commented-out symbols and extracts SQL, YAML, and JSON`() {
        val ktWithComments = listOf(
            "// fun fakeCommented()",
            "/* class InsideBlock {",
            "fun alsoInsideBlock() {}",
            "*/",
            "fun realFunction() {}"
        )
        val ktSymbols = OutlineExtractor.extract(ktWithComments, Language.KOTLIN)
        assertEquals(listOf("realFunction"), ktSymbols.map { it.name })

        val sql = OutlineExtractor.extract(listOf("CREATE TABLE users (id INT);", "CREATE VIEW active_users AS SELECT 1;"), Language.SQL)
        assertEquals(2, sql.size)

        val yaml = OutlineExtractor.extract(listOf("name: metro", "  nested: true", "dependencies:"), Language.YAML)
        assertEquals(listOf("name", "dependencies"), yaml.map { it.name })

        val json = OutlineExtractor.extract(listOf("{", """  "version": "1.0",""", """  "private": true"""), Language.JSON)
        assertEquals(listOf("version", "private"), json.map { it.name })
    }

    @Test
    fun `FoldExtractor handles braces, Python indentation, and Ruby blocks`() {
        val ktFolds = FoldExtractor.extractFoldRegions(
            listOf("fun a() {", "  val x = 1", "  val y = 2", "}"),
            Language.KOTLIN
        )
        assertEquals(1, ktFolds.size)
        assertEquals(0, ktFolds[0].startLine)
        assertEquals(3, ktFolds[0].endLine)

        val pyFolds = FoldExtractor.extractFoldRegions(
            listOf("def f():", "    x = 1", "    return x", "y = 2"),
            Language.PYTHON
        )
        assertEquals(1, pyFolds.size)
        assertEquals(0, pyFolds[0].startLine)
        assertEquals(2, pyFolds[0].endLine)

        val rbFolds = FoldExtractor.extractFoldRegions(
            listOf("class App", "  def run", "    puts 1", "  end", "end"),
            Language.RUBY
        )
        assertTrue(rbFolds.any { it.startLine == 0 && it.endLine == 4 })
        assertTrue(rbFolds.any { it.startLine == 1 && it.endLine == 3 })
    }
}
