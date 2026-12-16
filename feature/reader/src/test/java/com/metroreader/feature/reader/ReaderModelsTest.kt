package com.metroreader.feature.reader

import com.metroreader.core.outline.FoldRegion
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class ReaderModelsTest {

    @Test
    fun `VisibleLineMap maps unfolded and folded lines accurately`() {
        val unfolded = VisibleLineMap.build(totalLines = 100, foldedLines = emptySet(), foldRegions = emptyList())
        assertEquals(100, unfolded.size)
        assertEquals(42, unfolded.lineAt(42))
        assertEquals(42, unfolded.visibleIndexForLine(42))

        val regions = listOf(
            FoldRegion(startLine = 5, endLine = 14, level = 0),
            FoldRegion(startLine = 90, endLine = 99, level = 0)
        )
        val folded = VisibleLineMap.build(totalLines = 100, foldedLines = setOf(5, 90), foldRegions = regions)
        // Hidden: 6..14 (9 lines) + 91..99 (9 lines) = 18 hidden -> 82 visible
        assertEquals(82, folded.size)
        assertEquals(5, folded.lineAt(5))
        assertEquals(15, folded.lineAt(6))
        // Jumping into middle of first fold goes to next visible line (15 at index 6)
        assertEquals(6, folded.visibleIndexForLine(10))
        // Jumping into fold at EOF clamps to last visible index (81), not 0
        assertEquals(81, folded.visibleIndexForLine(95))
    }

    @Test
    fun `buildWholeWordRegex matches symbol-containing queries`() {
        val regex = buildWholeWordRegex("foo(", caseSensitive = true)
        assertTrue(regex.containsMatchIn("val x = foo(1)"))
        assertFalse(regex.containsMatchIn("val x = barfoo(1)"))
    }
}
