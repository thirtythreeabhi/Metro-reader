package com.metroreader.feature.tree

import com.metroreader.core.vfs.VEntry
import com.metroreader.core.vfs.VPath
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class GitIgnoreMatcherTest {

    private fun entry(path: String, isDir: Boolean = false) = VEntry(
        path = VPath.parse(path),
        name = path.substringAfterLast('/'),
        isDirectory = isDir,
        sizeBytes = if (isDir) null else 10L,
        modifiedEpochMs = null
    )

    @Test
    fun `hides default ignored directories unless showIgnored is true`() {
        val matcher = GitIgnoreMatcher.EMPTY
        assertTrue(matcher.isIgnored(entry(".git", isDir = true), showIgnored = false))
        assertTrue(matcher.isIgnored(entry("node_modules", isDir = true), showIgnored = false))
        assertFalse(matcher.isIgnored(entry(".git", isDir = true), showIgnored = true))
    }

    @Test
    fun `applies gitignore globs, directory-only rules, and negation`() {
        val matcher = GitIgnoreMatcher.parse(
            """
            # comment
            *.log
            !important.log
            dist_out/
            src/generated/**
            """.trimIndent()
        )
        assertTrue(matcher.isIgnored(entry("debug.log"), showIgnored = false))
        assertFalse(matcher.isIgnored(entry("important.log"), showIgnored = false))
        assertTrue(matcher.isIgnored(entry("dist_out", isDir = true), showIgnored = false))
        assertFalse(matcher.isIgnored(entry("dist_out", isDir = false), showIgnored = false))
        assertTrue(matcher.isIgnored(entry("src/generated/Foo.kt"), showIgnored = false))
    }
}
