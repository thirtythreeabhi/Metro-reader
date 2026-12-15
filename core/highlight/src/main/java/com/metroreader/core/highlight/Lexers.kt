package com.metroreader.core.highlight

object LexerRegistry {
    fun forLanguage(language: Language): LineLexer = when (language) {
        Language.KOTLIN -> kotlinLexer
        Language.JAVA -> javaLexer
        Language.JAVASCRIPT -> jsLexer
        Language.TYPESCRIPT -> tsLexer
        Language.PYTHON -> pythonLexer
        Language.GO -> goLexer
        Language.RUST -> rustLexer
        Language.CPP -> cppLexer
        Language.CSHARP -> csharpLexer
        Language.SWIFT -> swiftLexer
        Language.RUBY -> rubyLexer
        Language.PHP -> phpLexer
        Language.SHELL -> shellLexer
        Language.HTML -> htmlLexer
        Language.CSS -> cssLexer
        Language.JSON -> jsonLexer
        Language.YAML -> yamlLexer
        Language.TOML -> tomlLexer
        Language.XML -> xmlLexer
        Language.SQL -> sqlLexer
        Language.MARKDOWN -> markdownLexer
        Language.PLAIN -> PlainLexer
    }

    private object PlainLexer : LineLexer {
        override fun lexLine(line: String, startState: LexerState) = LexedLine(emptyList(), LexerState.INITIAL)
    }

    private data class CodeConfig(
        val keywords: Set<String>,
        val types: Set<String>,
        val lineComment: String? = "//",
        val hashComment: Boolean = false,
        val dashDashComment: Boolean = false,
        val blockComment: Boolean = true,
        val nestedBlockComments: Boolean = false,
        val tripleDoubleQuote: Boolean = false,
        val tripleSingleQuote: Boolean = false,
        val backtickString: Boolean = false,
        val singleQuoteString: Boolean = true,
        val annotationAt: Boolean = false,
        val preprocessorHash: Boolean = false,
        val caseInsensitive: Boolean = false
    )

    private class GenericCodeLexer(private val cfg: CodeConfig) : LineLexer {
        override fun lexLine(line: String, startState: LexerState): LexedLine {
            val len = line.length
            if (len == 0) return LexedLine(emptyList(), startState)
            val spans = ArrayList<TokenSpan>(16)
            var i = 0
            var state = startState

            while (i < len) {
                when (state.mode) {
                    LexerState.MODE_BLOCK_COMMENT -> {
                        val start = i
                        var depth = state.depth.coerceAtLeast(1)
                        while (i < len) {
                            if (cfg.nestedBlockComments && i + 1 < len && line[i] == '/' && line[i + 1] == '*') {
                                depth++
                                i += 2
                            } else if (i + 1 < len && line[i] == '*' && line[i + 1] == '/') {
                                depth--
                                i += 2
                                if (depth == 0) {
                                    state = LexerState.INITIAL
                                    break
                                }
                            } else {
                                i++
                            }
                        }
                        if (depth > 0) {
                            state = LexerState(LexerState.MODE_BLOCK_COMMENT, depth)
                        }
                        spans.add(TokenSpan(start, i, TokenType.COMMENT))
                    }

                    LexerState.MODE_TRIPLE_DOUBLE_QUOTE -> {
                        val start = i
                        while (i < len) {
                            if (line[i] == '\\' && i + 1 < len) {
                                i += 2
                            } else if (i + 2 < len && line[i] == '"' && line[i + 1] == '"' && line[i + 2] == '"') {
                                i += 3
                                state = LexerState.INITIAL
                                break
                            } else {
                                i++
                            }
                        }
                        spans.add(TokenSpan(start, i, TokenType.STRING))
                    }

                    LexerState.MODE_TRIPLE_SINGLE_QUOTE -> {
                        val start = i
                        while (i < len) {
                            if (line[i] == '\\' && i + 1 < len) {
                                i += 2
                            } else if (i + 2 < len && line[i] == '\'' && line[i + 1] == '\'' && line[i + 2] == '\'') {
                                i += 3
                                state = LexerState.INITIAL
                                break
                            } else {
                                i++
                            }
                        }
                        spans.add(TokenSpan(start, i, TokenType.STRING))
                    }

                    LexerState.MODE_BACKTICK_STRING -> {
                        val start = i
                        while (i < len) {
                            if (line[i] == '\\' && i + 1 < len) {
                                i += 2
                            } else if (line[i] == '`') {
                                i++
                                state = LexerState.INITIAL
                                break
                            } else {
                                i++
                            }
                        }
                        spans.add(TokenSpan(start, i, TokenType.STRING))
                    }

                    else -> {
                        val c = line[i]
                        if (c.isWhitespace()) {
                            i++
                            continue
                        }
                        // Line comments
                        if (cfg.lineComment == "//" && i + 1 < len && c == '/' && line[i + 1] == '/') {
                            spans.add(TokenSpan(i, len, TokenType.COMMENT))
                            i = len
                            continue
                        }
                        if (cfg.dashDashComment && i + 1 < len && c == '-' && line[i + 1] == '-') {
                            spans.add(TokenSpan(i, len, TokenType.COMMENT))
                            i = len
                            continue
                        }
                        if (cfg.hashComment && c == '#') {
                            spans.add(TokenSpan(i, len, TokenType.COMMENT))
                            i = len
                            continue
                        }
                        // Block comment start
                        if (cfg.blockComment && i + 1 < len && c == '/' && line[i + 1] == '*') {
                            state = LexerState(LexerState.MODE_BLOCK_COMMENT, 1)
                            val start = i
                            i += 2
                            var depth = 1
                            while (i < len) {
                                if (cfg.nestedBlockComments && i + 1 < len && line[i] == '/' && line[i + 1] == '*') {
                                    depth++
                                    i += 2
                                } else if (i + 1 < len && line[i] == '*' && line[i + 1] == '/') {
                                    depth--
                                    i += 2
                                    if (depth == 0) {
                                        state = LexerState.INITIAL
                                        break
                                    }
                                } else {
                                    i++
                                }
                            }
                            if (depth > 0) state = LexerState(LexerState.MODE_BLOCK_COMMENT, depth)
                            spans.add(TokenSpan(start, i, TokenType.COMMENT))
                            continue
                        }
                        // Triple quotes
                        if (cfg.tripleDoubleQuote && i + 2 < len && c == '"' && line[i + 1] == '"' && line[i + 2] == '"') {
                            val start = i
                            i += 3
                            state = LexerState(LexerState.MODE_TRIPLE_DOUBLE_QUOTE)
                            while (i < len) {
                                if (line[i] == '\\' && i + 1 < len) {
                                    i += 2
                                } else if (i + 2 < len && line[i] == '"' && line[i + 1] == '"' && line[i + 2] == '"') {
                                    i += 3
                                    state = LexerState.INITIAL
                                    break
                                } else {
                                    i++
                                }
                            }
                            spans.add(TokenSpan(start, i, TokenType.STRING))
                            continue
                        }
                        if (cfg.tripleSingleQuote && i + 2 < len && c == '\'' && line[i + 1] == '\'' && line[i + 2] == '\'') {
                            val start = i
                            i += 3
                            state = LexerState(LexerState.MODE_TRIPLE_SINGLE_QUOTE)
                            while (i < len) {
                                if (line[i] == '\\' && i + 1 < len) {
                                    i += 2
                                } else if (i + 2 < len && line[i] == '\'' && line[i + 1] == '\'' && line[i + 2] == '\'') {
                                    i += 3
                                    state = LexerState.INITIAL
                                    break
                                } else {
                                    i++
                                }
                            }
                            spans.add(TokenSpan(start, i, TokenType.STRING))
                            continue
                        }
                        // Backtick string
                        if (cfg.backtickString && c == '`') {
                            val start = i
                            i++
                            state = LexerState(LexerState.MODE_BACKTICK_STRING)
                            while (i < len) {
                                if (line[i] == '\\' && i + 1 < len) {
                                    i += 2
                                } else if (line[i] == '`') {
                                    i++
                                    state = LexerState.INITIAL
                                    break
                                } else {
                                    i++
                                }
                            }
                            spans.add(TokenSpan(start, i, TokenType.STRING))
                            continue
                        }
                        // Normal string "..." or '...'
                        if (c == '"' || (cfg.singleQuoteString && c == '\'')) {
                            val quote = c
                            val start = i
                            i++
                            while (i < len) {
                                if (line[i] == '\\' && i + 1 < len) {
                                    i += 2
                                } else if (line[i] == quote) {
                                    i++
                                    break
                                } else {
                                    i++
                                }
                            }
                            spans.add(TokenSpan(start, i, TokenType.STRING))
                            continue
                        }
                        // Annotations / Decorators (@Foo)
                        if (cfg.annotationAt && c == '@') {
                            val start = i
                            i++
                            while (i < len && (line[i].isLetterOrDigit() || line[i] == '_' || line[i] == '.')) i++
                            spans.add(TokenSpan(start, i, TokenType.ANNOTATION))
                            continue
                        }
                        // Preprocessor (#include, #define, etc.)
                        if (cfg.preprocessorHash && c == '#') {
                            val start = i
                            i++
                            while (i < len && (line[i].isLetterOrDigit() || line[i] == '_')) i++
                            spans.add(TokenSpan(start, i, TokenType.ANNOTATION))
                            continue
                        }
                        // Numbers
                        if (c.isDigit() || (c == '.' && i + 1 < len && line[i + 1].isDigit())) {
                            val start = i
                            if (c == '0' && i + 1 < len && (line[i + 1] == 'x' || line[i + 1] == 'X' || line[i + 1] == 'b' || line[i + 1] == 'B')) {
                                i += 2
                                while (i < len && (line[i].isLetterOrDigit() || line[i] == '_')) i++
                            } else {
                                while (i < len && (line[i].isDigit() || line[i] == '_' || line[i] == '.')) i++
                                if (i < len && (line[i] == 'e' || line[i] == 'E')) {
                                    i++
                                    if (i < len && (line[i] == '+' || line[i] == '-')) i++
                                    while (i < len && line[i].isDigit()) i++
                                }
                                while (i < len && line[i] in charArrayOf('f', 'F', 'd', 'D', 'l', 'L', 'u', 'U')) i++
                            }
                            spans.add(TokenSpan(start, i, TokenType.NUMBER))
                            continue
                        }
                        // Identifiers / Keywords / Types
                        if (c.isLetter() || c == '_') {
                            val start = i
                            while (i < len && (line[i].isLetterOrDigit() || line[i] == '_')) i++
                            val word = line.substring(start, i)
                            val lookup = if (cfg.caseInsensitive) word.lowercase() else word
                            when {
                                lookup in cfg.keywords -> spans.add(TokenSpan(start, i, TokenType.KEYWORD))
                                lookup in cfg.types -> spans.add(TokenSpan(start, i, TokenType.TYPE))
                                word[0].isUpperCase() && word.any { it.isLowerCase() } ->
                                    spans.add(TokenSpan(start, i, TokenType.TYPE))
                            }
                            continue
                        }
                        // Operators
                        if (c in "+-*/%=<>!&|^~?:") {
                            val start = i
                            while (i < len && line[i] in "+-*/%=<>!&|^~?:") i++
                            spans.add(TokenSpan(start, i, TokenType.OPERATOR))
                            continue
                        }
                        i++
                    }
                }
            }
            return LexedLine(spans, state)
        }
    }

    private class XmlHtmlLexer : LineLexer {
        override fun lexLine(line: String, startState: LexerState): LexedLine {
            val len = line.length
            val spans = ArrayList<TokenSpan>()
            var i = 0
            var state = startState
            while (i < len) {
                if (state.mode == LexerState.MODE_HTML_COMMENT) {
                    val start = i
                    val endIdx = line.indexOf("-->", i)
                    if (endIdx >= 0) {
                        i = endIdx + 3
                        state = LexerState.INITIAL
                    } else {
                        i = len
                    }
                    spans.add(TokenSpan(start, i, TokenType.COMMENT))
                } else if (i + 3 < len && line.startsWith("<!--", i)) {
                    val start = i
                    val endIdx = line.indexOf("-->", i + 4)
                    if (endIdx >= 0) {
                        i = endIdx + 3
                    } else {
                        i = len
                        state = LexerState(LexerState.MODE_HTML_COMMENT)
                    }
                    spans.add(TokenSpan(start, i, TokenType.COMMENT))
                } else if (line[i] == '<') {
                    val start = i
                    i++
                    if (i < len && (line[i] == '/' || line[i] == '!' || line[i] == '?')) i++
                    while (i < len && (line[i].isLetterOrDigit() || line[i] in "-_:")) i++
                    spans.add(TokenSpan(start, i, TokenType.KEYWORD))
                } else if (line[i] == '"' || line[i] == '\'') {
                    val q = line[i]
                    val start = i
                    i++
                    while (i < len && line[i] != q) i++
                    if (i < len) i++
                    spans.add(TokenSpan(start, i, TokenType.STRING))
                } else if (line[i] == '&') {
                    val start = i
                    i++
                    while (i < len && (line[i].isLetterOrDigit() || line[i] == '#')) i++
                    if (i < len && line[i] == ';') i++
                    spans.add(TokenSpan(start, i, TokenType.ANNOTATION))
                } else {
                    i++
                }
            }
            return LexedLine(spans, state)
        }
    }

    private class JsonLexer : LineLexer {
        override fun lexLine(line: String, startState: LexerState): LexedLine {
            val len = line.length
            val spans = ArrayList<TokenSpan>()
            var i = 0
            while (i < len) {
                val c = line[i]
                when {
                    c == '"' -> {
                        val start = i
                        i++
                        while (i < len) {
                            if (line[i] == '\\' && i + 1 < len) i += 2
                            else if (line[i] == '"') {
                                i++
                                break
                            } else i++
                        }
                        // Check if followed by ':' -> key (TYPE) vs value (STRING)
                        var j = i
                        while (j < len && line[j].isWhitespace()) j++
                        val type = if (j < len && line[j] == ':') TokenType.TYPE else TokenType.STRING
                        spans.add(TokenSpan(start, i, type))
                    }
                    c == '/' && i + 1 < len && line[i + 1] == '/' -> {
                        spans.add(TokenSpan(i, len, TokenType.COMMENT))
                        i = len
                    }
                    c.isDigit() || (c == '-' && i + 1 < len && line[i + 1].isDigit()) -> {
                        val start = i
                        i++
                        while (i < len && (line[i].isDigit() || line[i] in ".eE+-")) i++
                        spans.add(TokenSpan(start, i, TokenType.NUMBER))
                    }
                    c.isLetter() -> {
                        val start = i
                        while (i < len && line[i].isLetter()) i++
                        val w = line.substring(start, i)
                        if (w == "true" || w == "false" || w == "null") {
                            spans.add(TokenSpan(start, i, TokenType.KEYWORD))
                        }
                    }
                    else -> i++
                }
            }
            return LexedLine(spans, LexerState.INITIAL)
        }
    }

    private class YamlTomlLexer(private val isToml: Boolean) : LineLexer {
        override fun lexLine(line: String, startState: LexerState): LexedLine {
            val len = line.length
            val spans = ArrayList<TokenSpan>()
            var i = 0
            while (i < len && line[i].isWhitespace()) i++
            if (i < len && line[i] == '#') {
                spans.add(TokenSpan(i, len, TokenType.COMMENT))
                return LexedLine(spans, LexerState.INITIAL)
            }
            if (isToml && i < len && line[i] == '[') {
                val end = line.indexOf(']', i)
                if (end > i) {
                    spans.add(TokenSpan(i, end + 1, TokenType.KEYWORD))
                    return LexedLine(spans, LexerState.INITIAL)
                }
            }
            // Key before ':' or '='
            val sep = if (isToml) '=' else ':'
            val sepIdx = line.indexOf(sep, i)
            if (sepIdx > i && !line.substring(i, sepIdx).contains('"')) {
                spans.add(TokenSpan(i, sepIdx, TokenType.TYPE))
                i = sepIdx + 1
            }
            while (i < len) {
                val c = line[i]
                when {
                    c == '#' -> {
                        spans.add(TokenSpan(i, len, TokenType.COMMENT))
                        i = len
                    }
                    c == '"' || c == '\'' -> {
                        val q = c
                        val start = i
                        i++
                        while (i < len) {
                            if (line[i] == '\\' && i + 1 < len) i += 2
                            else if (line[i] == q) {
                                i++
                                break
                            } else i++
                        }
                        spans.add(TokenSpan(start, i, TokenType.STRING))
                    }
                    c.isDigit() -> {
                        val start = i
                        while (i < len && (line[i].isDigit() || line[i] in "._-")) i++
                        spans.add(TokenSpan(start, i, TokenType.NUMBER))
                    }
                    c.isLetter() -> {
                        val start = i
                        while (i < len && line[i].isLetter()) i++
                        val w = line.substring(start, i)
                        if (w == "true" || w == "false" || w == "null") {
                            spans.add(TokenSpan(start, i, TokenType.KEYWORD))
                        }
                    }
                    else -> i++
                }
            }
            return LexedLine(spans, LexerState.INITIAL)
        }
    }

    private class MarkdownSourceLexer : LineLexer {
        override fun lexLine(line: String, startState: LexerState): LexedLine {
            val trimmed = line.trimStart()
            val spans = ArrayList<TokenSpan>()
            var state = startState
            if (trimmed.startsWith("```")) {
                state = if (state.mode == LexerState.MODE_BACKTICK_STRING) LexerState.INITIAL else LexerState(LexerState.MODE_BACKTICK_STRING)
                spans.add(TokenSpan(0, line.length, TokenType.ANNOTATION))
                return LexedLine(spans, state)
            }
            if (state.mode == LexerState.MODE_BACKTICK_STRING) {
                spans.add(TokenSpan(0, line.length, TokenType.STRING))
                return LexedLine(spans, state)
            }
            if (trimmed.startsWith("#")) {
                spans.add(TokenSpan(0, line.length, TokenType.KEYWORD))
            } else if (trimmed.startsWith(">")) {
                spans.add(TokenSpan(0, line.length, TokenType.COMMENT))
            } else if (trimmed.startsWith("- ") || trimmed.startsWith("* ")) {
                val idx = line.indexOf(trimmed[0])
                spans.add(TokenSpan(idx, idx + 1, TokenType.OPERATOR))
            }
            return LexedLine(spans, state)
        }
    }

    // Language configurations
    private val kotlinLexer = GenericCodeLexer(
        CodeConfig(
            keywords = setOf(
                "as", "break", "class", "continue", "do", "else", "false", "for", "fun", "if", "in",
                "interface", "is", "null", "object", "package", "return", "super", "this", "throw",
                "true", "try", "typealias", "typeof", "val", "var", "when", "while", "by", "catch",
                "constructor", "delegate", "dynamic", "field", "file", "finally", "get", "import",
                "init", "param", "property", "receiver", "set", "setparam", "where", "actual",
                "abstract", "annotation", "companion", "const", "crossinline", "data", "enum",
                "expect", "external", "final", "infix", "inline", "inner", "internal", "lateinit",
                "noinline", "open", "operator", "out", "override", "private", "protected", "public",
                "reified", "sealed", "suspend", "tailrec", "vararg", "it"
            ),
            types = setOf("Int", "Long", "Short", "Byte", "Float", "Double", "Boolean", "Char", "String", "Unit", "Any", "Nothing", "List", "Map", "Set"),
            nestedBlockComments = true,
            tripleDoubleQuote = true,
            annotationAt = true
        )
    )

    private val javaLexer = GenericCodeLexer(
        CodeConfig(
            keywords = setOf(
                "abstract", "assert", "boolean", "break", "byte", "case", "catch", "char", "class",
                "const", "continue", "default", "do", "double", "else", "enum", "extends", "final",
                "finally", "float", "for", "goto", "if", "implements", "import", "instanceof", "int",
                "interface", "long", "native", "new", "package", "private", "protected", "public",
                "return", "short", "static", "strictfp", "super", "switch", "synchronized", "this",
                "throw", "throws", "transient", "try", "void", "volatile", "while", "true", "false",
                "null", "var", "record", "sealed", "permits", "yield"
            ),
            types = setOf("String", "Object", "Integer", "Long", "Boolean", "List", "Map", "Set", "Optional"),
            tripleDoubleQuote = true,
            annotationAt = true
        )
    )

    private val jsLexer = GenericCodeLexer(
        CodeConfig(
            keywords = setOf(
                "async", "await", "break", "case", "catch", "class", "const", "continue", "debugger",
                "default", "delete", "do", "else", "export", "extends", "false", "finally", "for",
                "from", "function", "if", "import", "in", "instanceof", "let", "new", "null", "of",
                "return", "static", "super", "switch", "this", "throw", "true", "try", "typeof",
                "undefined", "var", "void", "while", "with", "yield"
            ),
            types = setOf("Array", "Object", "Promise", "Map", "Set", "String", "Number", "Boolean", "Symbol"),
            backtickString = true,
            annotationAt = true
        )
    )

    private val tsLexer = GenericCodeLexer(
        CodeConfig(
            keywords = setOf(
                "abstract", "any", "as", "async", "await", "boolean", "break", "case", "catch", "class",
                "const", "continue", "debugger", "declare", "default", "delete", "do", "else", "enum",
                "export", "extends", "false", "finally", "for", "from", "function", "if", "implements",
                "import", "in", "infer", "instanceof", "interface", "is", "keyof", "let", "module",
                "namespace", "never", "new", "null", "number", "object", "of", "override", "private",
                "protected", "public", "readonly", "return", "static", "string", "super", "switch",
                "this", "throw", "true", "try", "type", "typeof", "undefined", "unknown", "var", "void",
                "while", "with", "yield"
            ),
            types = setOf("Array", "Promise", "Record", "Partial", "Required", "Readonly", "Pick", "Omit"),
            backtickString = true,
            annotationAt = true
        )
    )

    private val pythonLexer = GenericCodeLexer(
        CodeConfig(
            keywords = setOf(
                "False", "None", "True", "and", "as", "assert", "async", "await", "break", "class",
                "continue", "def", "del", "elif", "else", "except", "finally", "for", "from", "global",
                "if", "import", "in", "is", "lambda", "nonlocal", "not", "or", "pass", "raise",
                "return", "try", "while", "with", "yield", "match", "case", "self"
            ),
            types = setOf("int", "float", "str", "bool", "list", "dict", "set", "tuple", "bytes", "object"),
            lineComment = null,
            hashComment = true,
            blockComment = false,
            tripleDoubleQuote = true,
            tripleSingleQuote = true,
            annotationAt = true
        )
    )

    private val goLexer = GenericCodeLexer(
        CodeConfig(
            keywords = setOf(
                "break", "case", "chan", "const", "continue", "default", "defer", "else", "fallthrough",
                "for", "func", "go", "goto", "if", "import", "interface", "map", "package", "range",
                "return", "select", "struct", "switch", "type", "var", "true", "false", "nil", "iota"
            ),
            types = setOf(
                "bool", "byte", "complex64", "complex128", "error", "float32", "float64", "int", "int8",
                "int16", "int32", "int64", "rune", "string", "uint", "uint8", "uint16", "uint32", "uint64", "uintptr", "any"
            ),
            backtickString = true
        )
    )

    private val rustLexer = GenericCodeLexer(
        CodeConfig(
            keywords = setOf(
                "as", "async", "await", "break", "const", "continue", "crate", "dyn", "else", "enum",
                "extern", "false", "fn", "for", "if", "impl", "in", "let", "loop", "match", "mod",
                "move", "mut", "pub", "ref", "return", "self", "Self", "static", "struct", "super",
                "trait", "true", "type", "unsafe", "use", "where", "while"
            ),
            types = setOf(
                "bool", "char", "f32", "f64", "i8", "i16", "i32", "i64", "i128", "isize", "str",
                "u8", "u16", "u32", "u64", "u128", "usize", "String", "Vec", "Option", "Result", "Box"
            ),
            nestedBlockComments = true,
            singleQuoteString = false // lifetimes use 'a
        )
    )

    private val cppLexer = GenericCodeLexer(
        CodeConfig(
            keywords = setOf(
                "alignas", "alignof", "auto", "bool", "break", "case", "catch", "char", "class", "const",
                "constexpr", "continue", "default", "delete", "do", "double", "else", "enum", "explicit",
                "export", "extern", "false", "float", "for", "friend", "goto", "if", "inline", "int",
                "long", "mutable", "namespace", "new", "noexcept", "nullptr", "operator", "override",
                "private", "protected", "public", "register", "return", "short", "signed", "sizeof",
                "static", "static_cast", "struct", "switch", "template", "this", "throw", "true", "try",
                "typedef", "typename", "union", "unsigned", "using", "virtual", "void", "volatile", "while"
            ),
            types = setOf("size_t", "uint8_t", "uint16_t", "uint32_t", "uint64_t", "int32_t", "int64_t", "string", "vector", "map"),
            preprocessorHash = true
        )
    )

    private val csharpLexer = GenericCodeLexer(
        CodeConfig(
            keywords = setOf(
                "abstract", "as", "async", "await", "base", "bool", "break", "byte", "case", "catch",
                "char", "checked", "class", "const", "continue", "decimal", "default", "delegate", "do",
                "double", "else", "enum", "event", "explicit", "extern", "false", "finally", "fixed",
                "float", "for", "foreach", "goto", "if", "implicit", "in", "int", "interface", "internal",
                "is", "lock", "long", "namespace", "new", "null", "object", "operator", "out", "override",
                "params", "private", "protected", "public", "readonly", "record", "ref", "return",
                "sbyte", "sealed", "short", "sizeof", "stackalloc", "static", "string", "struct", "switch",
                "this", "throw", "true", "try", "typeof", "uint", "ulong", "unchecked", "unsafe", "ushort",
                "using", "var", "virtual", "void", "volatile", "while"
            ),
            types = setOf("String", "Int32", "Int64", "Boolean", "List", "Dictionary", "Task"),
            preprocessorHash = true
        )
    )

    private val swiftLexer = GenericCodeLexer(
        CodeConfig(
            keywords = setOf(
                "associatedtype", "class", "deinit", "enum", "extension", "fileprivate", "func", "import",
                "init", "inout", "internal", "let", "open", "operator", "private", "precedencegroup",
                "protocol", "public", "rethrows", "static", "struct", "subscript", "typealias", "var",
                "break", "case", "catch", "continue", "default", "defer", "do", "else", "fallthrough",
                "for", "guard", "if", "in", "repeat", "return", "throw", "switch", "where", "while",
                "as", "Any", "false", "is", "nil", "self", "Self", "super", "throws", "true", "try", "async", "await"
            ),
            types = setOf("Int", "Double", "Float", "Bool", "String", "Array", "Dictionary", "Set"),
            nestedBlockComments = true,
            tripleDoubleQuote = true,
            annotationAt = true
        )
    )

    private val rubyLexer = GenericCodeLexer(
        CodeConfig(
            keywords = setOf(
                "BEGIN", "END", "alias", "and", "begin", "break", "case", "class", "def", "defined?",
                "do", "else", "elsif", "end", "ensure", "false", "for", "if", "in", "module", "next",
                "nil", "not", "or", "redo", "rescue", "retry", "return", "self", "super", "then", "true",
                "undef", "unless", "until", "when", "while", "yield", "require", "require_relative"
            ),
            types = setOf("String", "Array", "Hash", "Integer", "Float", "Symbol"),
            lineComment = null,
            hashComment = true,
            blockComment = false
        )
    )

    private val phpLexer = GenericCodeLexer(
        CodeConfig(
            keywords = setOf(
                "abstract", "and", "array", "as", "break", "callable", "case", "catch", "class", "clone",
                "const", "continue", "declare", "default", "die", "do", "echo", "else", "elseif", "empty",
                "enddeclare", "endfor", "endforeach", "endif", "endswitch", "endwhile", "eval", "exit",
                "extends", "final", "finally", "fn", "for", "foreach", "function", "global", "goto", "if",
                "implements", "include", "include_once", "instanceof", "insteadof", "interface", "isset",
                "list", "match", "namespace", "new", "or", "print", "private", "protected", "public",
                "readonly", "require", "require_once", "return", "static", "switch", "throw", "trait",
                "try", "unset", "use", "var", "while", "xor", "yield", "true", "false", "null"
            ),
            types = setOf("int", "float", "string", "bool", "array", "object", "mixed", "void"),
            hashComment = true
        )
    )

    private val shellLexer = GenericCodeLexer(
        CodeConfig(
            keywords = setOf(
                "if", "then", "else", "elif", "fi", "case", "esac", "for", "select", "while", "until",
                "do", "done", "in", "function", "time", "coproc", "local", "export", "readonly",
                "declare", "typeset", "unset", "shift", "return", "exit", "break", "continue", "true", "false"
            ),
            types = setOf("echo", "cd", "pwd", "ls", "grep", "sed", "awk", "find", "curl", "cat"),
            lineComment = null,
            hashComment = true,
            blockComment = false,
            backtickString = true
        )
    )

    private val sqlLexer = GenericCodeLexer(
        CodeConfig(
            keywords = setOf(
                "select", "from", "where", "insert", "into", "values", "update", "set", "delete",
                "create", "table", "alter", "drop", "index", "view", "join", "inner", "left", "right",
                "outer", "on", "as", "and", "or", "not", "null", "is", "in", "like", "between", "order",
                "by", "asc", "desc", "group", "having", "limit", "offset", "union", "all", "distinct",
                "primary", "key", "foreign", "references", "default", "constraint", "case", "when", "then", "else", "end"
            ),
            types = setOf("int", "integer", "bigint", "varchar", "text", "boolean", "timestamp", "date", "float", "decimal", "json", "jsonb"),
            lineComment = null,
            dashDashComment = true,
            caseInsensitive = true
        )
    )

    private val htmlLexer = XmlHtmlLexer()
    private val xmlLexer = XmlHtmlLexer()
    private val cssLexer = GenericCodeLexer(
        CodeConfig(
            keywords = setOf("important", "media", "import", "keyframes", "from", "to", "var", "calc", "rgb", "rgba"),
            types = setOf("px", "em", "rem", "vh", "vw", "auto", "none", "block", "flex", "grid", "solid"),
            lineComment = null,
            annotationAt = true
        )
    )
    private val jsonLexer = JsonLexer()
    private val yamlLexer = YamlTomlLexer(isToml = false)
    private val tomlLexer = YamlTomlLexer(isToml = true)
    private val markdownLexer = MarkdownSourceLexer()
}
