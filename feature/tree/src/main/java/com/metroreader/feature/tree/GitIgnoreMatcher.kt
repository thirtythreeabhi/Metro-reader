package com.metroreader.feature.tree

import com.metroreader.core.vfs.VEntry

class GitIgnoreMatcher(gitignoreLines: List<String> = emptyList()) {
    private data class Rule(
        val regex: Regex,
        val dirOnly: Boolean,
        val negated: Boolean,
        val matchFullPath: Boolean
    )

    private val rules: List<Rule> = gitignoreLines
        .map { it.trim() }
        .filter { it.isNotEmpty() && !it.startsWith("#") }
        .mapNotNull { raw ->
            val negated = raw.startsWith("!")
            var pattern = if (negated) raw.substring(1) else raw
            val dirOnly = pattern.endsWith("/")
            if (dirOnly) pattern = pattern.dropLast(1)
            if (pattern.isEmpty()) return@mapNotNull null
            val anchored = pattern.startsWith("/")
            if (anchored) pattern = pattern.substring(1)
            val hasSlash = '/' in pattern
            val regex = globToRegex(pattern)
            Rule(regex, dirOnly, negated, anchored || hasSlash)
        }

    fun isIgnored(entry: VEntry, showIgnored: Boolean): Boolean {
        if (showIgnored) return false
        if (entry.isDirectory && entry.name in DEFAULT_IGNORED_DIRS) return true
        if (rules.isEmpty()) return false

        var ignored = false
        val pathStr = entry.path.value
        for (rule in rules) {
            if (rule.dirOnly && !entry.isDirectory) continue
            val target = if (rule.matchFullPath) pathStr else entry.name
            if (rule.regex.matches(target)) {
                ignored = !rule.negated
            }
        }
        return ignored
    }

    private fun globToRegex(glob: String): Regex {
        val sb = StringBuilder("^")
        var i = 0
        while (i < glob.length) {
            when (val c = glob[i]) {
                '*' -> {
                    if (i + 1 < glob.length && glob[i + 1] == '*') {
                        sb.append(".*")
                        i += 2
                        if (i < glob.length && glob[i] == '/') i++
                        continue
                    } else {
                        sb.append("[^/]*")
                    }
                }
                '?' -> sb.append("[^/]")
                '.', '+', '(', ')', '|', '^', '$', '@', '%', '[', ']', '{', '}', '\\' -> {
                    sb.append('\\').append(c)
                }
                else -> sb.append(c)
            }
            i++
        }
        sb.append('$')
        return Regex(sb.toString())
    }

    companion object {
        val EMPTY = GitIgnoreMatcher()

        fun parse(text: String): GitIgnoreMatcher = GitIgnoreMatcher(text.lines())

        val DEFAULT_IGNORED_DIRS = setOf(
            ".git", "node_modules", "build", "dist", ".gradle", "__pycache__", "target", "vendor"
        )
    }
}
