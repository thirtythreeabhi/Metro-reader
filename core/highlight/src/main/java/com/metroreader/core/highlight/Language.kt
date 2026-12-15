package com.metroreader.core.highlight

enum class Language(val id: String, val displayName: String) {
    KOTLIN("kotlin", "Kotlin"),
    JAVA("java", "Java"),
    JAVASCRIPT("javascript", "JavaScript"),
    TYPESCRIPT("typescript", "TypeScript"),
    PYTHON("python", "Python"),
    GO("go", "Go"),
    RUST("rust", "Rust"),
    CPP("cpp", "C/C++"),
    CSHARP("csharp", "C#"),
    SWIFT("swift", "Swift"),
    RUBY("ruby", "Ruby"),
    PHP("php", "PHP"),
    SHELL("shell", "Shell"),
    HTML("html", "HTML"),
    CSS("css", "CSS"),
    JSON("json", "JSON"),
    YAML("yaml", "YAML"),
    TOML("toml", "TOML"),
    XML("xml", "XML"),
    SQL("sql", "SQL"),
    MARKDOWN("markdown", "Markdown"),
    PLAIN("plain", "Plain Text")
}

enum class TokenType {
    KEYWORD,
    TYPE,
    STRING,
    COMMENT,
    NUMBER,
    ANNOTATION,
    OPERATOR
}

data class TokenSpan(
    val start: Int,
    val end: Int,
    val type: TokenType
)

/**
 * Per-line lexer state carried from line N-1 to line N.
 */
data class LexerState(
    val mode: Int = MODE_NORMAL,
    val depth: Int = 0
) {
    companion object {
        const val MODE_NORMAL = 0
        const val MODE_BLOCK_COMMENT = 1
        const val MODE_TRIPLE_DOUBLE_QUOTE = 2
        const val MODE_TRIPLE_SINGLE_QUOTE = 3
        const val MODE_BACKTICK_STRING = 4
        const val MODE_RAW_STRING = 5
        const val MODE_HTML_COMMENT = 6

        val INITIAL = LexerState(MODE_NORMAL, 0)
    }
}

data class LexedLine(
    val spans: List<TokenSpan>,
    val endState: LexerState
)

interface LineLexer {
    fun lexLine(line: String, startState: LexerState): LexedLine
}
