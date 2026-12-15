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
    val firstVisibleOffsetPx: Int
)

data class SearchQueryState(
    val query: String = "",
    val caseSensitive: Boolean = false,
    val wholeWord: Boolean = false,
    val matchLines: List<Int> = emptyList(),
    val currentMatchIdx: Int = 0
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
    val outlineSymbols: List<OutlineSymbol>,
    val foldRegions: List<FoldRegion>,
    val spansByLine: Map<Int, List<TokenSpan>> = emptyMap()
)

sealed interface ReaderLoadState {
    data object Loading : ReaderLoadState
    data class Error(val message: String) : ReaderLoadState
    data class Ready(val file: LoadedFileState) : ReaderLoadState
}
