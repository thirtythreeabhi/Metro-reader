package com.metroreader.feature.reader

import com.metroreader.core.highlight.Language
import com.metroreader.core.highlight.TokenSpan
import com.metroreader.core.outline.FoldRegion
import com.metroreader.core.outline.OutlineSymbol
import com.metroreader.core.text.FileKind
import com.metroreader.core.text.SizeTier
import com.metroreader.core.text.TextByteSource
import com.metroreader.core.text.TextDocument
import com.metroreader.core.vfs.SeekableSource
import com.metroreader.core.vfs.VPath
import com.metroreader.feature.markdown.MdBlock
import java.io.InputStream

internal class SeekableTextSourceAdapter(
    private val seekable: SeekableSource
) : TextByteSource {
    override val size: Long? get() = seekable.size

    override suspend fun readAt(position: Long, buffer: ByteArray, offset: Int, length: Int): Int =
        seekable.read(position, buffer, offset, length)

    override suspend fun openStream(): InputStream = seekable.openStream()

    override fun close() = seekable.close()
}

data class ReaderBackEntry(
    val path: VPath,
    val firstVisibleLine: Int,
    val firstVisibleOffsetPx: Int,
    val mdFirstVisibleBlock: Int = 0,
    val mdFirstVisibleOffsetPx: Int = 0,
    val wasMarkdownRendered: Boolean = false
)

data class PendingRestorePosition(
    val codeLine: Int = 0,
    val codeOffsetPx: Int = 0,
    val mdBlock: Int = 0,
    val mdOffsetPx: Int = 0
)

data class SearchQueryState(
    val query: String = "",
    val caseSensitive: Boolean = false,
    val wholeWord: Boolean = false,
    val matchLines: List<Int> = emptyList(),
    val currentMatchIdx: Int = 0,
    val isSearching: Boolean = false,
    val scannedLines: Int = 0,
    val totalLines: Int = 0
)

data class LoadedFileState(
    val path: VPath,
    val fileName: String,
    val fileKind: FileKind,
    val detectedType: String? = null,
    val sizeBytes: Long?,
    val sizeTier: SizeTier,
    val encodingName: String,
    val language: Language,
    val document: TextDocument?,
    val fullMarkdownText: String?,
    val parsedMarkdownBlocks: List<MdBlock>? = null,
    val inMemoryLines: List<String>? = null,
    val outlineSymbols: List<OutlineSymbol>,
    val foldRegions: List<FoldRegion>,
    val spansByLine: Map<Int, List<TokenSpan>> = emptyMap()
)

class VisibleLineMap(
    val totalLines: Int,
    private val foldedMap: IntArray? = null
) {
    val size: Int get() = foldedMap?.size ?: totalLines

    fun isEmpty(): Boolean = size == 0

    fun lineAt(visIdx: Int): Int {
        if (size == 0) return 0
        val clamped = visIdx.coerceIn(0, size - 1)
        return foldedMap?.get(clamped) ?: clamped
    }

    fun visibleIndexForLine(line: Int): Int {
        if (size == 0) return 0
        val map = foldedMap ?: return line.coerceIn(0, totalLines - 1)
        var low = 0
        var high = map.size - 1
        while (low <= high) {
            val mid = (low + high) ushr 1
            val v = map[mid]
            when {
                v < line -> low = mid + 1
                v > line -> high = mid - 1
                else -> return mid
            }
        }
        return low.coerceIn(0, map.size - 1)
    }

    companion object {
        fun build(totalLines: Int, foldedLines: Set<Int>, foldRegions: List<FoldRegion>): VisibleLineMap {
            if (totalLines <= 0) return VisibleLineMap(0, null)
            if (foldedLines.isEmpty() || foldRegions.isEmpty()) return VisibleLineMap(totalLines, null)
            val foldMap = foldRegions.associateBy { it.startLine }
            val temp = IntArray(totalLines)
            var outLen = 0
            var i = 0
            while (i < totalLines) {
                temp[outLen++] = i
                val region = if (i in foldedLines) foldMap[i] else null
                i = if (region != null && region.endLine > i) region.endLine + 1 else i + 1
            }
            return VisibleLineMap(totalLines, temp.copyOf(outLen))
        }
    }
}

fun buildWholeWordRegex(query: String, caseSensitive: Boolean): Regex {
    val opts = if (caseSensitive) emptySet() else setOf(RegexOption.IGNORE_CASE)
    val prefix = if (query.isNotEmpty() && (query.first().isLetterOrDigit() || query.first() == '_')) """(?<!\w)""" else ""
    val suffix = if (query.isNotEmpty() && (query.last().isLetterOrDigit() || query.last() == '_')) """(?!\w)""" else ""
    return Regex("""$prefix${Regex.escape(query)}$suffix""", opts)
}

sealed interface ReaderLoadState {
    data object Loading : ReaderLoadState
    data class Error(val message: String) : ReaderLoadState
    data class Ready(val file: LoadedFileState) : ReaderLoadState
}
