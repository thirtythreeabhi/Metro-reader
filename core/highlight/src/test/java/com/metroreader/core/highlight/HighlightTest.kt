package com.metroreader.core.highlight

import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class HighlightTest {

    @Test
    fun `LanguageDetector detects by extension, special filename, shebang, and content`() {
        assertEquals(Language.KOTLIN, LanguageDetector.detect("Main.kt"))
        assertEquals(Language.SHELL, LanguageDetector.detect("Makefile"))
        assertEquals(Language.PYTHON, LanguageDetector.detect("script", listOf("#!/usr/bin/env python3")))
        assertEquals(Language.JSON, LanguageDetector.detect("config", listOf("{ \"key\": 1 }")))
    }

    @Test
    fun `Kotlin lexer preserves block comment state across lines`() {
        val lexer = LexerRegistry.forLanguage(Language.KOTLIN)
        val line1 = lexer.lexLine("/* start comment", LexerState.INITIAL)
        assertEquals(LexerState.MODE_BLOCK_COMMENT, line1.endState.mode)
        assertTrue(line1.spans.any { it.type == TokenType.COMMENT })

        val line2 = lexer.lexLine("still inside comment */ val x = 1", line1.endState)
        assertEquals(LexerState.MODE_NORMAL, line2.endState.mode)
        assertTrue(line2.spans.any { it.type == TokenType.COMMENT })
        assertTrue(line2.spans.any { it.type == TokenType.KEYWORD })
        assertTrue(line2.spans.any { it.type == TokenType.NUMBER })
    }

    @Test
    fun `Python lexer handles triple-quoted multiline strings and decorators`() {
        val lexer = LexerRegistry.forLanguage(Language.PYTHON)
        val dec = lexer.lexLine("@dataclass", LexerState.INITIAL)
        assertTrue(dec.spans.any { it.type == TokenType.ANNOTATION })

        val line1 = lexer.lexLine("doc = \"\"\"hello", LexerState.INITIAL)
        assertEquals(LexerState.MODE_TRIPLE_DOUBLE_QUOTE, line1.endState.mode)
        val line2 = lexer.lexLine("world\"\"\"", line1.endState)
        assertEquals(LexerState.MODE_NORMAL, line2.endState.mode)
        assertTrue(line2.spans.any { it.type == TokenType.STRING })
    }

    @Test
    fun `HTML lexer preserves multiline comments`() {
        val lexer = LexerRegistry.forLanguage(Language.HTML)
        val l1 = lexer.lexLine("<!-- start", LexerState.INITIAL)
        assertEquals(LexerState.MODE_HTML_COMMENT, l1.endState.mode)
        val l2 = lexer.lexLine("end --><div>", l1.endState)
        assertEquals(LexerState.MODE_NORMAL, l2.endState.mode)
        assertTrue(l2.spans.any { it.type == TokenType.COMMENT })
        assertTrue(l2.spans.any { it.type == TokenType.KEYWORD })
    }

    @Test
    fun `JSON and SQL lexers highlight keys, booleans, and case-insensitive keywords`() {
        val json = LexerRegistry.forLanguage(Language.JSON).lexLine("""  "name": "metro", "ok": true""", LexerState.INITIAL)
        assertTrue(json.spans.any { it.type == TokenType.TYPE })
        assertTrue(json.spans.any { it.type == TokenType.STRING })
        assertTrue(json.spans.any { it.type == TokenType.KEYWORD })

        val sql = LexerRegistry.forLanguage(Language.SQL).lexLine("select id from users -- comment", LexerState.INITIAL)
        assertTrue(sql.spans.any { it.type == TokenType.KEYWORD })
        assertTrue(sql.spans.any { it.type == TokenType.COMMENT })
    }
}
