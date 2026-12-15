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
}
