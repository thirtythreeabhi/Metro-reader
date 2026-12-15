package com.metroreader.core.outline

import com.metroreader.core.highlight.Language
import com.metroreader.core.highlight.LexerRegistry
import com.metroreader.core.highlight.LexerState
import com.metroreader.core.highlight.TokenSpan
import com.metroreader.core.highlight.TokenType

enum class SymbolKind {
    CLASS,
    INTERFACE,
    FUNCTION,
    HEADING,
    SECTION
}

data class OutlineSymbol(
    val name: String,
    val kind: SymbolKind,
    val line: Int, // 0-based
    val level: Int
)

data class FoldRegion(
    val startLine: Int,
    val endLine: Int,
    val level: Int
)

object OutlineExtractor {
    private val kotlinRegex = Regex("""^\s*(?:(?:public|private|protected|internal|abstract|open|sealed|data|inline|suspend|override)\s+)*(class|interface|object|enum\s+class|fun)\s+([A-Za-z_][A-Za-z0-9_<>.]*)""")
    private val javaCSharpRegex = Regex("""^\s*(?:(?:public|private|protected|internal|static|final|abstract|sealed|async|override|virtual)\s+)*(class|interface|enum|record|struct)\s+([A-Za-z_][A-Za-z0-9_]*)""")
    private val javaMethodRegex = Regex("""^\s*(?:(?:public|private|protected|internal|static|final|abstract|async|override|synchronized)\s+)+[A-Za-z_][A-Za-z0-9_<>\[\]]*\s+([A-Za-z_][A-Za-z0-9_]*)\s*\(""")
    private val jsTsClassRegex = Regex("""^\s*(?:export\s+)?(?:default\s+)?(?:abstract\s+)?(class|interface|type|enum)\s+([A-Za-z_$][A-Za-z0-9_$]*)""")
    private val jsTsFuncRegex = Regex("""^\s*(?:export\s+)?(?:default\s+)?(?:async\s+)?function\s+([A-Za-z_$][A-Za-z0-9_$]*)""")
    private val pythonClassRegex = Regex("""^(\s*)class\s+([A-Za-z_][A-Za-z0-9_]*)""")
    private val pythonDefRegex = Regex("""^(\s*)(?:async\s+)?def\s+([A-Za-z_][A-Za-z0-9_]*)""")
    private val goRegex = Regex("""^\s*(?:func\s+(?:\([^)]+\)\s*)?([A-Za-z_][A-Za-z0-9_]*)|type\s+([A-Za-z_][A-Za-z0-9_]*)\s+(struct|interface))""")
    private val rustRegex = Regex("""^\s*(?:pub(?:\([^)]*\))?\s+)?(?:async\s+)?(fn|struct|enum|trait|impl|mod)\s+([A-Za-z_][A-Za-z0-9_<>]*)""")
    private val swiftRegex = Regex("""^\s*(?:(?:public|private|internal|fileprivate|open|static)\s+)*(class|struct|enum|protocol|func|extension)\s+([A-Za-z_][A-Za-z0-9_]*)""")
    private val rubyRegex = Regex("""^(\s*)(class|module|def)\s+([A-Za-z_][A-Za-z0-9_?!:=.]*)""")
    private val phpRegex = Regex("""^\s*(?:(?:public|private|protected|static|abstract|final)\s+)*(class|interface|trait|function)\s+([A-Za-z_][A-Za-z0-9_]*)""")
    private val markdownHeadingRegex = Regex("""^(#{1,6})\s+(.+?)\s*#*$""")
    private val tomlSectionRegex = Regex("""^\s*\[([^\]]+)\]""")
    private val shellFuncRegex = Regex("""^\s*(?:function\s+)?([A-Za-z_][A-Za-z0-9_]*)\s*\(\s*\)\s*\{?""")
    private val sqlCreateRegex = Regex("""^\s*CREATE\s+(?:OR\s+REPLACE\s+)?(?:TEMP(?:ORARY)?\s+)?(?:UNIQUE\s+)?(TABLE|VIEW|FUNCTION|PROCEDURE|INDEX|TRIGGER)\s+(?:IF\s+NOT\s+EXISTS\s+)?([A-Za-z_"`\[][A-Za-z0-9_."`\[\]]*)""", RegexOption.IGNORE_CASE)
    private val yamlTopKeyRegex = Regex("""^([A-Za-z_][A-Za-z0-9_.-]*)\s*:""")
    private val jsonTopKeyRegex = Regex("""^\s{0,4}"([^"]+)"\s*:""")
    private val htmlLandmarkRegex = Regex("""<(h[1-6]|section|article|header|footer|nav|main|form)\b[^>]*?(?:id\s*=\s*["']([^"']+)["'])?""", RegexOption.IGNORE_CASE)
    private val cssRuleRegex = Regex("""^\s*(@media\s+[^{]+|@keyframes\s+[A-Za-z0-9_-]+|[.#]?[A-Za-z_][A-Za-z0-9_.,:\s>*+\[\]=~"-]*)\s*\{""")

    private fun isInsideCommentOrString(spans: List<TokenSpan>, index: Int): Boolean {
        return spans.any { span ->
            index in span.start until span.end &&
                (span.type == TokenType.COMMENT || span.type == TokenType.STRING)
        }
    }

    fun extract(lines: List<String>, language: Language): List<OutlineSymbol> {
        val out = ArrayList<OutlineSymbol>()
        val lexer = LexerRegistry.forLanguage(language)
        var lexerState = LexerState.INITIAL
        for (i in lines.indices) {
            val line = lines[i]
            val startState = lexerState
            val lexed = lexer.lexLine(line, startState)
            lexerState = lexed.endState
            if (line.isBlank()) continue
            if (startState.mode != LexerState.MODE_NORMAL) continue

            fun addIfCode(name: String, kind: SymbolKind, matchStart: Int, level: Int) {
                if (language != Language.MARKDOWN &&
                    language != Language.JSON &&
                    language != Language.HTML &&
                    language != Language.XML &&
                    isInsideCommentOrString(lexed.spans, matchStart)
                ) {
                    return
                }
                out.add(OutlineSymbol(name, kind, i, level))
            }

            when (language) {
                Language.KOTLIN -> {
                    kotlinRegex.find(line)?.let { m ->
                        val kw = m.groupValues[1]
                        val name = m.groupValues[2]
                        val kind = when {
                            kw.startsWith("interface") -> SymbolKind.INTERFACE
                            kw == "fun" -> SymbolKind.FUNCTION
                            else -> SymbolKind.CLASS
                        }
                        addIfCode(name, kind, m.range.first, indentLevel(line))
                    }
                }
                Language.JAVA, Language.CSHARP, Language.CPP -> {
                    val cls = javaCSharpRegex.find(line)
                    if (cls != null) {
                        val kw = cls.groupValues[1]
                        val kind = if (kw == "interface") SymbolKind.INTERFACE else SymbolKind.CLASS
                        addIfCode(cls.groupValues[2], kind, cls.range.first, indentLevel(line))
                    } else {
                        javaMethodRegex.find(line)?.let { m ->
                            val name = m.groupValues[1]
                            if (name !in setOf("if", "for", "while", "switch", "catch")) {
                                addIfCode(name, SymbolKind.FUNCTION, m.range.first, indentLevel(line))
                            }
                        }
                    }
                }
                Language.JAVASCRIPT, Language.TYPESCRIPT -> {
                    val cls = jsTsClassRegex.find(line)
                    if (cls != null) {
                        val kind = if (cls.groupValues[1] == "interface") SymbolKind.INTERFACE else SymbolKind.CLASS
                        addIfCode(cls.groupValues[2], kind, cls.range.first, indentLevel(line))
                    } else {
                        jsTsFuncRegex.find(line)?.let { m ->
                            addIfCode(m.groupValues[1], SymbolKind.FUNCTION, m.range.first, indentLevel(line))
                        }
                    }
                }
                Language.PYTHON -> {
                    pythonClassRegex.find(line)?.let { m ->
                        addIfCode(m.groupValues[2], SymbolKind.CLASS, m.range.first, m.groupValues[1].length / 4)
                    } ?: pythonDefRegex.find(line)?.let { m ->
                        addIfCode(m.groupValues[2], SymbolKind.FUNCTION, m.range.first, m.groupValues[1].length / 4)
                    }
                }
                Language.GO -> {
                    goRegex.find(line)?.let { m ->
                        val fnName = m.groupValues[1]
                        val typeName = m.groupValues[2]
                        if (fnName.isNotEmpty()) {
                            addIfCode(fnName, SymbolKind.FUNCTION, m.range.first, 0)
                        } else if (typeName.isNotEmpty()) {
                            val kind = if (m.groupValues[3] == "interface") SymbolKind.INTERFACE else SymbolKind.CLASS
                            addIfCode(typeName, kind, m.range.first, 0)
                        }
                    }
                }
                Language.RUST -> {
                    rustRegex.find(line)?.let { m ->
                        val kw = m.groupValues[1]
                        val kind = when (kw) {
                            "fn" -> SymbolKind.FUNCTION
                            "trait" -> SymbolKind.INTERFACE
                            else -> SymbolKind.CLASS
                        }
                        addIfCode(m.groupValues[2], kind, m.range.first, indentLevel(line))
                    }
                }
                Language.SWIFT -> {
                    swiftRegex.find(line)?.let { m ->
                        val kw = m.groupValues[1]
                        val kind = when (kw) {
                            "func" -> SymbolKind.FUNCTION
                            "protocol" -> SymbolKind.INTERFACE
                            else -> SymbolKind.CLASS
                        }
                        addIfCode(m.groupValues[2], kind, m.range.first, indentLevel(line))
                    }
                }
                Language.RUBY -> {
                    rubyRegex.find(line)?.let { m ->
                        val kw = m.groupValues[2]
                        val kind = if (kw == "def") SymbolKind.FUNCTION else SymbolKind.CLASS
                        addIfCode(m.groupValues[3], kind, m.range.first, m.groupValues[1].length / 2)
                    }
                }
                Language.PHP -> {
                    phpRegex.find(line)?.let { m ->
                        val kw = m.groupValues[1]
                        val kind = when (kw) {
                            "function" -> SymbolKind.FUNCTION
                            "interface" -> SymbolKind.INTERFACE
                            else -> SymbolKind.CLASS
                        }
                        addIfCode(m.groupValues[2], kind, m.range.first, indentLevel(line))
                    }
                }
                Language.MARKDOWN -> {
                    markdownHeadingRegex.find(line)?.let { m ->
                        out.add(OutlineSymbol(m.groupValues[2], SymbolKind.HEADING, i, m.groupValues[1].length))
                    }
                }
                Language.TOML -> {
                    tomlSectionRegex.find(line)?.let { m ->
                        addIfCode(m.groupValues[1], SymbolKind.SECTION, m.range.first, 0)
                    }
                }
                Language.SHELL -> {
                    shellFuncRegex.find(line)?.let { m ->
                        addIfCode(m.groupValues[1], SymbolKind.FUNCTION, m.range.first, 0)
                    }
                }
                Language.SQL -> {
                    sqlCreateRegex.find(line)?.let { m ->
                        val objType = m.groupValues[1].uppercase()
                        val kind = if (objType == "FUNCTION" || objType == "PROCEDURE") SymbolKind.FUNCTION else SymbolKind.CLASS
                        addIfCode("${m.groupValues[2]} ($objType)", kind, m.range.first, 0)
                    }
                }
                Language.YAML -> {
                    yamlTopKeyRegex.find(line)?.let { m ->
                        addIfCode(m.groupValues[1], SymbolKind.SECTION, m.range.first, 0)
                    }
                }
                Language.JSON -> {
                    jsonTopKeyRegex.find(line)?.let { m ->
                        out.add(OutlineSymbol(m.groupValues[1], SymbolKind.SECTION, i, 0))
                    }
                }
                Language.HTML, Language.XML -> {
                    htmlLandmarkRegex.find(line)?.let { m ->
                        val tag = m.groupValues[1]
                        val id = m.groupValues[2]
                        val label = if (id.isNotEmpty()) "<$tag#$id>" else "<$tag>"
                        out.add(OutlineSymbol(label, SymbolKind.SECTION, i, indentLevel(line)))
                    }
                }
                Language.CSS -> {
                    cssRuleRegex.find(line)?.let { m ->
                        addIfCode(m.groupValues[1].trim(), SymbolKind.SECTION, m.range.first, indentLevel(line))
                    }
                }
                else -> {}
            }
        }
        return out
    }

    private fun indentLevel(line: String): Int {
        var spaces = 0
        for (c in line) {
            when (c) {
                ' ' -> spaces++
                '\t' -> spaces += 4
                else -> break
            }
        }
        return spaces / 4
    }
}

object FoldExtractor {
    private val indentLanguages = setOf(Language.PYTHON, Language.YAML)
    private val rubyStartRegex = Regex("""^\s*(?:class|module|def|if|unless|case|while|until|for|begin)\b|.*\bdo\s*(?:\|[^|]*\|)?\s*$""")
    private val rubyEndRegex = Regex("""^\s*end\b""")

    fun extractFoldRegions(lines: List<String>, language: Language): List<FoldRegion> {
        return when (language) {
            in indentLanguages -> extractByIndent(lines)
            Language.RUBY -> extractRuby(lines)
            else -> extractByBraces(lines)
        }
    }

    private fun extractRuby(lines: List<String>): List<FoldRegion> {
        val regions = ArrayList<FoldRegion>()
        val stack = ArrayDeque<Pair<Int, Int>>() // startLine, level
        for (i in lines.indices) {
            val line = lines[i]
            val trimmed = line.trim()
            if (trimmed.isEmpty() || trimmed.startsWith("#")) continue
            if (rubyEndRegex.containsMatchIn(trimmed)) {
                if (stack.isNotEmpty()) {
                    val (startLine, level) = stack.removeLast()
                    if (i > startLine + 1) {
                        regions.add(FoldRegion(startLine, i, level))
                    }
                }
            } else if (rubyStartRegex.containsMatchIn(trimmed)) {
                stack.addLast(i to stack.size)
            }
        }
        return regions.sortedBy { it.startLine }
    }

    private fun extractByBraces(lines: List<String>): List<FoldRegion> {
        val regions = ArrayList<FoldRegion>()
        val stack = ArrayDeque<Pair<Int, Int>>() // startLine, level
        for (i in lines.indices) {
            val line = lines[i]
            var inString = false
            var quote = '"'
            var j = 0
            while (j < line.length) {
                val c = line[j]
                if (inString) {
                    if (c == '\\') {
                        j += 2
                        continue
                    } else if (c == quote) {
                        inString = false
                    }
                } else {
                    if (c == '/' && j + 1 < line.length && line[j + 1] == '/') break
                    if (c == '"' || c == '\'') {
                        inString = true
                        quote = c
                    } else if (c == '{') {
                        stack.addLast(i to stack.size)
                    } else if (c == '}') {
                        if (stack.isNotEmpty()) {
                            val (startLine, level) = stack.removeLast()
                            if (i > startLine + 1) {
                                regions.add(FoldRegion(startLine, i, level))
                            }
                        }
                    }
                }
                j++
            }
        }
        return regions.sortedBy { it.startLine }
    }

    private fun extractByIndent(lines: List<String>): List<FoldRegion> {
        val regions = ArrayList<FoldRegion>()
        val stack = ArrayDeque<Pair<Int, Int>>() // startLine, indentSpaces
        for (i in lines.indices) {
            val line = lines[i]
            if (line.isBlank()) continue
            var indent = 0
            for (c in line) {
                if (c == ' ') indent++
                else if (c == '\t') indent += 4
                else break
            }
            while (stack.isNotEmpty() && indent <= stack.last().second) {
                val (startLine, _) = stack.removeLast()
                var end = i - 1
                while (end > startLine && lines[end].isBlank()) end--
                if (end > startLine) {
                    regions.add(FoldRegion(startLine, end, stack.size))
                }
            }
            if (line.trimEnd().endsWith(":")) {
                stack.addLast(i to indent)
            }
        }
        while (stack.isNotEmpty()) {
            val (startLine, _) = stack.removeLast()
            var end = lines.lastIndex
            while (end > startLine && lines[end].isBlank()) end--
            if (end > startLine) {
                regions.add(FoldRegion(startLine, end, stack.size))
            }
        }
        return regions.sortedBy { it.startLine }
    }
}
