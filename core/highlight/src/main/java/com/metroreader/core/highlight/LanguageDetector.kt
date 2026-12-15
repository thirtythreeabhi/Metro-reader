package com.metroreader.core.highlight

object LanguageDetector {
    private val extMap = mapOf(
        "kt" to Language.KOTLIN,
        "kts" to Language.KOTLIN,
        "java" to Language.JAVA,
        "js" to Language.JAVASCRIPT,
        "jsx" to Language.JAVASCRIPT,
        "mjs" to Language.JAVASCRIPT,
        "cjs" to Language.JAVASCRIPT,
        "ts" to Language.TYPESCRIPT,
        "tsx" to Language.TYPESCRIPT,
        "mts" to Language.TYPESCRIPT,
        "cts" to Language.TYPESCRIPT,
        "py" to Language.PYTHON,
        "pyw" to Language.PYTHON,
        "pyi" to Language.PYTHON,
        "go" to Language.GO,
        "rs" to Language.RUST,
        "c" to Language.CPP,
        "h" to Language.CPP,
        "cpp" to Language.CPP,
        "cc" to Language.CPP,
        "cxx" to Language.CPP,
        "hpp" to Language.CPP,
        "hh" to Language.CPP,
        "hxx" to Language.CPP,
        "cs" to Language.CSHARP,
        "swift" to Language.SWIFT,
        "rb" to Language.RUBY,
        "rake" to Language.RUBY,
        "gemspec" to Language.RUBY,
        "php" to Language.PHP,
        "phtml" to Language.PHP,
        "sh" to Language.SHELL,
        "bash" to Language.SHELL,
        "zsh" to Language.SHELL,
        "fish" to Language.SHELL,
        "html" to Language.HTML,
        "htm" to Language.HTML,
        "css" to Language.CSS,
        "scss" to Language.CSS,
        "less" to Language.CSS,
        "json" to Language.JSON,
        "jsonc" to Language.JSON,
        "jsonl" to Language.JSON,
        "yml" to Language.YAML,
        "yaml" to Language.YAML,
        "toml" to Language.TOML,
        "xml" to Language.XML,
        "xsd" to Language.XML,
        "plist" to Language.XML,
        "svg" to Language.XML,
        "sql" to Language.SQL,
        "md" to Language.MARKDOWN,
        "markdown" to Language.MARKDOWN,
        "mdx" to Language.MARKDOWN,
        "gradle" to Language.JAVA
    )

    private val specialNames = mapOf(
        "makefile" to Language.SHELL,
        "dockerfile" to Language.SHELL,
        "jenkinsfile" to Language.JAVA,
        "gemfile" to Language.RUBY,
        "rakefile" to Language.RUBY,
        "podfile" to Language.RUBY,
        "cargo.lock" to Language.TOML,
        ".gitignore" to Language.SHELL,
        ".bashrc" to Language.SHELL,
        ".zshrc" to Language.SHELL
    )

    fun detect(fileName: String, firstLines: List<String> = emptyList()): Language {
        val lowerName = fileName.lowercase()
        specialNames[lowerName]?.let { return it }

        val ext = lowerName.substringAfterLast('.', "")
        if (ext.isNotEmpty()) {
            extMap[ext]?.let { return it }
        }

        // Shebang detection
        val firstLine = firstLines.firstOrNull()?.trim() ?: ""
        if (firstLine.startsWith("#!")) {
            return when {
                "python" in firstLine -> Language.PYTHON
                "node" in firstLine || "deno" in firstLine || "bun" in firstLine -> Language.JAVASCRIPT
                "ruby" in firstLine -> Language.RUBY
                "php" in firstLine -> Language.PHP
                "bash" in firstLine || "sh" in firstLine || "zsh" in firstLine -> Language.SHELL
                else -> Language.SHELL
            }
        }

        // Content heuristics
        val joined = firstLines.take(5).joinToString("\n").trimStart()
        return when {
            joined.startsWith("<?xml") -> Language.XML
            joined.startsWith("<!DOCTYPE html", ignoreCase = true) || joined.startsWith("<html", ignoreCase = true) -> Language.HTML
            joined.startsWith("<?php") -> Language.PHP
            joined.startsWith("{") && joined.contains("\"") -> Language.JSON
            else -> Language.PLAIN
        }
    }
}
