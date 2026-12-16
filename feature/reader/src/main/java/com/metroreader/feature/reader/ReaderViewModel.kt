package com.metroreader.feature.reader

import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateListOf
import androidx.compose.runtime.mutableStateMapOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.metroreader.core.highlight.Language
import com.metroreader.core.highlight.LanguageDetector
import com.metroreader.core.highlight.LexerRegistry
import com.metroreader.core.highlight.LexerState
import com.metroreader.core.highlight.TokenSpan
import com.metroreader.core.outline.FoldExtractor
import com.metroreader.core.outline.OutlineExtractor
import com.metroreader.core.text.FileKind
import com.metroreader.core.text.SizeTier
import com.metroreader.core.text.TextDocument
import com.metroreader.core.text.TextLine
import com.metroreader.core.vfs.VEntry
import com.metroreader.core.vfs.VPath
import com.metroreader.core.vfs.VirtualFs
import com.metroreader.data.MetroRepository
import com.metroreader.data.ProjectRootEntity
import com.metroreader.feature.markdown.MarkdownParser
import com.metroreader.feature.tree.GitIgnoreMatcher
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.cancelAndJoin
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

class ReaderViewModel(
    private val root: ProjectRootEntity,
    private val fs: VirtualFs,
    initialPath: VPath,
    private val repository: MetroRepository
) : ViewModel() {

    companion object {
        const val IDENTIFIER_SCAN_CAP = 25_000
        private const val LINE_CACHE_LIMIT = 800
    }

    var currentPath by mutableStateOf(initialPath)
        private set
    val backStack = mutableStateListOf<ReaderBackEntry>()

    var loadState by mutableStateOf<ReaderLoadState>(ReaderLoadState.Loading)
        private set
    var activeDocument by mutableStateOf<TextDocument?>(null)
        private set
    var partialIndexRevision by mutableIntStateOf(0)
        private set

    val spansByLine = mutableStateMapOf<Int, List<TokenSpan>>()
    val expandedLongLines = mutableStateMapOf<Int, TextLine>()
    val lineCache = mutableStateMapOf<Int, TextLine>()

    var languageOverride by mutableStateOf<Language?>(null)
    var foldedLines by mutableStateOf(emptySet<Int>())
    var activeLine by mutableIntStateOf(0)
    var selectedIdentifier by mutableStateOf<String?>(null)
        private set
    var identifierLines by mutableStateOf<List<Int>>(emptyList())
        private set
    var identifierIdx by mutableIntStateOf(0)
    var identifierScanTruncated by mutableStateOf(false)
        private set
    var searchState by mutableStateOf(SearchQueryState())
    var volumeJumpOccurrences by mutableStateOf(false)
    var renderMarkdown by mutableStateOf(true)
    var pendingRestorePos by mutableStateOf<PendingRestorePosition?>(null)

    var gitIgnoreMatcher by mutableStateOf(GitIgnoreMatcher.EMPTY)
        private set
    var allProjectFiles by mutableStateOf<List<VEntry>>(emptyList())
        private set
    var siblingFiles by mutableStateOf<List<VEntry>>(emptyList())
        private set
    var sameStemFiles by mutableStateOf<List<VEntry>>(emptyList())
        private set

    private var loadJob: Job? = null
    private var highlightJob: Job? = null
    private var searchJob: Job? = null
    private var identifierJob: Job? = null
    private var prefetchJob: Job? = null
    private var expandLineJob: Job? = null
    private var fuzzyJob: Job? = null

    init {
        viewModelScope.launch(Dispatchers.IO) {
            runCatching {
                val gi = fs.open(VPath.parse(".gitignore"))
                gi.use { src ->
                    val text = src.openStream().bufferedReader().readText()
                    val parsed = GitIgnoreMatcher.parse(text)
                    withContext(Dispatchers.Main) {
                        gitIgnoreMatcher = parsed
                    }
                }
            }
        }
        openCurrentFile(overrideLang = null, explicitRestore = null)
    }

    fun overrideLanguage(lang: Language) {
        languageOverride = lang
        openCurrentFile(overrideLang = lang, explicitRestore = null)
    }

    fun reloadCurrentFile() {
        openCurrentFile(overrideLang = languageOverride, explicitRestore = null)
    }

    private fun openCurrentFile(overrideLang: Language?, explicitRestore: PendingRestorePosition?) {
        val prevLoad = loadJob
        val pathToOpen = currentPath
        loadJob = viewModelScope.launch {
            prevLoad?.cancel()
            cancelAuxiliaryJobsAndJoin()
            activeDocument?.close()
            activeDocument = null
            spansByLine.clear()
            expandedLongLines.clear()
            lineCache.clear()
            loadState = ReaderLoadState.Loading

            val result = withContext(Dispatchers.IO) {
                runCatching {
                    val entry = fs.stat(pathToOpen)
                    val seekable = fs.open(pathToOpen)
                    val doc = TextDocument.open(
                        fileName = pathToOpen.name,
                        source = SeekableTextSourceAdapter(seekable),
                        onPartialIndex = { partialDoc ->
                            viewModelScope.launch(Dispatchers.Main) {
                                if (currentPath == pathToOpen && activeDocument == null) {
                                    activeDocument = partialDoc
                                    partialIndexRevision++
                                }
                            }
                        }
                    )

                    val isText = doc.sniffResult.kind == FileKind.TEXT
                    val allText = if (isText && doc.sizeTier == SizeTier.NORMAL) {
                        doc.readAllText()
                    } else null

                    val allLines: List<String>? = if (allText != null) {
                        allText.split(Regex("\r\n|\n|\r")).let { split ->
                            if (split.size > doc.lineCount && split.lastOrNull()?.isEmpty() == true) {
                                split.dropLast(1)
                            } else split
                        }
                    } else null

                    val sampleLines = when {
                        allLines != null -> allLines.take(30)
                        isText && doc.lineCount > 0 -> doc.readLinesBatch(0, minOf(30, doc.lineCount)).map { it.text }
                        else -> emptyList()
                    }
                    val detectedLang = overrideLang ?: LanguageDetector.detect(pathToOpen.name, sampleLines)

                    val isMd = detectedLang == Language.MARKDOWN && doc.sizeTier == SizeTier.NORMAL && isText
                    val fullMd = if (isMd) {
                        allText ?: doc.readLinesBatch(0, doc.lineCount).joinToString("\n") { it.text }
                    } else null
                    val parsedMdBlocks = if (fullMd != null) {
                        withContext(Dispatchers.Default) { MarkdownParser.parse(fullMd) }
                    } else null

                    val outlineLines = if (allLines != null && allLines.size <= IDENTIFIER_SCAN_CAP) {
                        allLines
                    } else emptyList()

                    val symbols = if (outlineLines.isNotEmpty()) {
                        withContext(Dispatchers.Default) { OutlineExtractor.extract(outlineLines, detectedLang) }
                    } else emptyList()
                    val folds = if (outlineLines.isNotEmpty()) {
                        withContext(Dispatchers.Default) { FoldExtractor.extractFoldRegions(outlineLines, detectedLang) }
                    } else emptyList()

                    val saved = repository.loadPosition(root.rootId, pathToOpen.value)
                    repository.recordFileOpened(root.rootId, pathToOpen.value, pathToOpen.name)

                    Triple(
                        LoadedFileState(
                            path = pathToOpen,
                            fileName = pathToOpen.name,
                            fileKind = doc.sniffResult.kind,
                            detectedType = doc.sniffResult.detectedType,
                            sizeBytes = entry?.sizeBytes ?: seekable.size,
                            sizeTier = doc.sizeTier,
                            encodingName = doc.encoding.displayName,
                            language = detectedLang,
                            document = doc,
                            fullMarkdownText = fullMd,
                            parsedMarkdownBlocks = parsedMdBlocks,
                            inMemoryLines = allLines,
                            outlineSymbols = symbols,
                            foldRegions = folds
                        ),
                        saved,
                        allLines.orEmpty()
                    )
                }
            }

            if (currentPath != pathToOpen) {
                result.getOrNull()?.first?.document?.close()
                return@launch
            }

            result.onSuccess { (loaded, saved, memLines) ->
                activeDocument = loaded.document
                partialIndexRevision++
                loadState = ReaderLoadState.Ready(loaded)
                if (explicitRestore != null) {
                    foldedLines = emptySet()
                    pendingRestorePos = explicitRestore
                } else if (saved != null) {
                    val restoredFolds = saved.foldedLinesCsv
                        .split(',')
                        .mapNotNull { it.trim().toIntOrNull() }
                        .toSet()
                    foldedLines = restoredFolds
                    pendingRestorePos = PendingRestorePosition(
                        codeLine = saved.firstVisibleLine,
                        codeOffsetPx = saved.firstVisibleOffsetPx,
                        mdBlock = saved.mdFirstVisibleBlock,
                        mdOffsetPx = saved.mdFirstVisibleOffsetPx
                    )
                } else {
                    foldedLines = emptySet()
                    pendingRestorePos = PendingRestorePosition()
                }

                // Populate lineCache for NORMAL tier files directly from inMemoryLines
                if (memLines.isNotEmpty() && memLines.size <= 5_000) {
                    memLines.forEachIndexed { idx, s ->
                        lineCache[idx] = TextLine(idx, s)
                    }
                }

                // Background syntax highlighting pass (normal size tier only, visible-window-first)
                if (loaded.fileKind == FileKind.TEXT &&
                    loaded.sizeTier == SizeTier.NORMAL &&
                    loaded.language != Language.PLAIN &&
                    loaded.document != null &&
                    loaded.document.lineCount > 0
                ) {
                    startHighlighting(loaded.document, loaded.language, memLines)
                }
            }.onFailure { err ->
                if (err !is CancellationException) {
                    loadState = ReaderLoadState.Error(err.message ?: "Failed to open file")
                }
            }
        }
    }

    private fun startHighlighting(doc: TextDocument, language: Language, allLines: List<String>) {
        highlightJob?.cancel()
        highlightJob = viewModelScope.launch(Dispatchers.Default) {
            val totalLines = doc.lineCount
            val lexer = LexerRegistry.forLanguage(language)
            val visStart = (pendingRestorePos?.codeLine ?: activeLine).coerceIn(0, totalLines - 1)
            val visEnd = (visStart + 80).coerceAtMost(totalLines)

            var state = LexerState.INITIAL
            val visBatch = HashMap<Int, List<TokenSpan>>(128)
            for (i in 0 until visEnd) {
                val text = allLines.getOrNull(i) ?: doc.readLine(i).text
                val lexed = lexer.lexLine(text, state)
                state = lexed.endState
                if (lexed.spans.isNotEmpty()) {
                    visBatch[i] = lexed.spans
                }
                if (i >= visStart && (visBatch.size >= 40 || i == visEnd - 1)) {
                    val snap = HashMap(visBatch)
                    visBatch.clear()
                    withContext(Dispatchers.Main) { spansByLine.putAll(snap) }
                }
            }
            if (visBatch.isNotEmpty()) {
                val snap = HashMap(visBatch)
                visBatch.clear()
                withContext(Dispatchers.Main) { spansByLine.putAll(snap) }
            }

            val batch = HashMap<Int, List<TokenSpan>>(256)
            for (i in visEnd until totalLines) {
                val text = allLines.getOrNull(i) ?: doc.readLine(i).text
                val lexed = lexer.lexLine(text, state)
                state = lexed.endState
                if (lexed.spans.isNotEmpty()) {
                    batch[i] = lexed.spans
                }
                if (batch.size >= 200 || i == totalLines - 1) {
                    val snapshot = HashMap(batch)
                    batch.clear()
                    withContext(Dispatchers.Main) { spansByLine.putAll(snapshot) }
                }
            }
        }
    }

    fun prefetchWindow(doc: TextDocument, centerLine: Int, windowSize: Int = 80) {
        val ready = (loadState as? ReaderLoadState.Ready)?.file ?: return
        if (ready.inMemoryLines != null && centerLine < ready.inMemoryLines.size) {
            val start = (centerLine - 20).coerceAtLeast(0)
            val end = minOf(ready.inMemoryLines.size, start + windowSize)
            var missing = false
            for (i in start until end) {
                if (!lineCache.containsKey(i)) {
                    missing = true
                    break
                }
            }
            if (missing) {
                for (i in start until end) {
                    if (!lineCache.containsKey(i)) {
                        val s = ready.inMemoryLines[i]
                        lineCache[i] = if (s.length > TextDocument.MAX_DISPLAY_LINE_CHARS) {
                            TextLine(i, s.take(TextDocument.MAX_DISPLAY_LINE_CHARS), isTruncated = true, fullLength = s.length)
                        } else {
                            TextLine(i, s)
                        }
                    }
                }
                pruneLineCache(centerLine)
            }
            return
        }

        val start = (centerLine - 20).coerceAtLeast(0)
        val end = minOf(doc.lineCount, start + windowSize)
        var anyMissing = false
        for (i in start until end) {
            if (!lineCache.containsKey(i)) {
                anyMissing = true
                break
            }
        }
        if (!anyMissing) return

        prefetchJob?.cancel()
        prefetchJob = viewModelScope.launch(Dispatchers.IO) {
            val lines = doc.readLinesBatch(start, end - start)
            withContext(Dispatchers.Main) {
                if (activeDocument === doc) {
                    lines.forEach { tl -> lineCache[tl.lineNumber] = tl }
                    pruneLineCache(centerLine)
                }
            }
        }
    }

    private fun pruneLineCache(centerLine: Int) {
        if (lineCache.size <= LINE_CACHE_LIMIT) return
        val keysToRemove = lineCache.keys.filter { kotlin.math.abs(it - centerLine) > LINE_CACHE_LIMIT / 2 }
        keysToRemove.forEach { lineCache.remove(it) }
    }

    fun expandLongLine(doc: TextDocument, lineNum: Int) {
        expandLineJob?.cancel()
        expandLineJob = viewModelScope.launch(Dispatchers.IO) {
            val full = doc.readLine(lineNum, allowFullLongLine = true)
            withContext(Dispatchers.Main) {
                if (activeDocument === doc) {
                    expandedLongLines[lineNum] = full
                }
            }
        }
    }

    fun refreshSiblingsAndStems() {
        val path = currentPath
        val filesSnapshot = allProjectFiles
        viewModelScope.launch(Dispatchers.IO) {
            runCatching {
                val parent = path.parent ?: VPath.ROOT
                val siblings = fs.list(parent).filter { !it.isDirectory && it.path != path }
                val stem = path.name.substringBeforeLast('.')
                val pool = if (filesSnapshot.isNotEmpty()) {
                    filesSnapshot.filter { !it.isDirectory && it.path != path }
                } else {
                    siblings
                }
                val stems = pool.filter {
                    val otherStem = it.name.substringBeforeLast('.')
                    otherStem == stem ||
                        otherStem == "${stem}Test" ||
                        otherStem == "${stem}Tests" ||
                        stem == "${otherStem}Test" ||
                        stem == "${otherStem}Tests" ||
                        otherStem == "${stem}Spec" ||
                        stem == "${otherStem}Spec"
                }
                withContext(Dispatchers.Main) {
                    siblingFiles = siblings
                    sameStemFiles = stems
                }
            }
        }
    }

    fun loadAllProjectFilesIfNeeded(showIgnoredFiles: Boolean) {
        if (allProjectFiles.isNotEmpty()) return
        fuzzyJob?.cancel()
        fuzzyJob = viewModelScope.launch(Dispatchers.IO) {
            val collected = ArrayList<VEntry>()
            suspend fun walk(dir: VPath, depth: Int) {
                if (depth > 8 || collected.size > 5000) return
                val children = fs.list(dir)
                for (entry in children) {
                    if (entry.isDirectory) {
                        if (!gitIgnoreMatcher.isIgnored(entry, showIgnoredFiles)) {
                            walk(entry.path, depth + 1)
                        }
                    } else {
                        if (!gitIgnoreMatcher.isIgnored(entry, showIgnoredFiles)) {
                            collected.add(entry)
                        }
                    }
                }
            }
            runCatching { walk(VPath.ROOT, 0) }
            withContext(Dispatchers.Main) {
                allProjectFiles = collected
            }
        }
    }

    fun selectIdentifier(word: String?) {
        identifierJob?.cancel()
        selectedIdentifier = word
        val ready = (loadState as? ReaderLoadState.Ready)?.file
        val doc = ready?.document
        if (word.isNullOrBlank() || doc == null) {
            identifierLines = emptyList()
            identifierIdx = 0
            identifierScanTruncated = false
            return
        }
        val targetPath = ready.path
        val memLines = ready.inMemoryLines
        val maxScan = minOf(doc.lineCount, IDENTIFIER_SCAN_CAP)
        val truncated = doc.lineCount > IDENTIFIER_SCAN_CAP
        identifierJob = viewModelScope.launch(Dispatchers.Default) {
            val regex = buildWholeWordRegex(word, caseSensitive = true)
            val matches = ArrayList<Int>()
            for (i in 0 until maxScan) {
                val text = memLines?.getOrNull(i) ?: doc.readLine(i).text
                if (regex.containsMatchIn(text)) {
                    matches.add(i)
                }
            }
            withContext(Dispatchers.Main) {
                if (currentPath == targetPath && selectedIdentifier == word) {
                    identifierLines = matches
                    identifierIdx = matches.indexOfFirst { it >= activeLine }.coerceAtLeast(0)
                    identifierScanTruncated = truncated
                }
            }
        }
    }

    fun performSearch(
        query: String,
        caseSensitive: Boolean,
        wholeWord: Boolean,
        onFirstMatch: (Int) -> Unit
    ) {
        searchJob?.cancel()
        val ready = (loadState as? ReaderLoadState.Ready)?.file
        val doc = ready?.document
        if (query.isEmpty() || doc == null) {
            searchState = SearchQueryState(query, caseSensitive, wholeWord)
            return
        }
        val targetPath = ready.path
        val total = doc.lineCount
        val memLines = ready.inMemoryLines
        searchState = SearchQueryState(
            query = query,
            caseSensitive = caseSensitive,
            wholeWord = wholeWord,
            isSearching = true,
            scannedLines = 0,
            totalLines = total
        )
        searchJob = viewModelScope.launch(Dispatchers.Default) {
            val matches = ArrayList<Int>()
            val pattern = if (wholeWord) buildWholeWordRegex(query, caseSensitive) else null
            for (i in 0 until total) {
                val text = memLines?.getOrNull(i) ?: doc.readLine(i).text
                val hit = if (pattern != null) {
                    pattern.containsMatchIn(text)
                } else {
                    text.contains(query, ignoreCase = !caseSensitive)
                }
                if (hit) matches.add(i)
                if (i % 500 == 0 && i > 0) {
                    withContext(Dispatchers.Main) {
                        if (currentPath == targetPath) {
                            searchState = searchState.copy(scannedLines = i)
                        }
                    }
                }
            }
            withContext(Dispatchers.Main) {
                if (currentPath == targetPath) {
                    val firstIdx = matches.indexOfFirst { it >= activeLine }.coerceAtLeast(0)
                    searchState = SearchQueryState(
                        query = query,
                        caseSensitive = caseSensitive,
                        wholeWord = wholeWord,
                        matchLines = matches,
                        currentMatchIdx = firstIdx,
                        isSearching = false,
                        scannedLines = total,
                        totalLines = total
                    )
                    matches.getOrNull(firstIdx)?.let(onFirstMatch)
                }
            }
        }
    }

    fun clearSearch() {
        searchJob?.cancel()
        searchState = SearchQueryState()
    }

    fun navigateTo(
        path: VPath,
        currentCodeOffsetPx: Int,
        currentMdBlock: Int,
        currentMdOffsetPx: Int,
        wasMarkdownRendered: Boolean,
        pushBack: Boolean = true,
        targetLine: Int? = null
    ) {
        if (path == currentPath) return
        if (pushBack) {
            backStack.add(
                ReaderBackEntry(
                    path = currentPath,
                    firstVisibleLine = activeLine,
                    firstVisibleOffsetPx = currentCodeOffsetPx,
                    mdFirstVisibleBlock = currentMdBlock,
                    mdFirstVisibleOffsetPx = currentMdOffsetPx,
                    wasMarkdownRendered = wasMarkdownRendered
                )
            )
        }
        resetFileScopedState()
        currentPath = path
        val explicit = targetLine?.let { PendingRestorePosition(codeLine = it, codeOffsetPx = 0) }
        openCurrentFile(overrideLang = null, explicitRestore = explicit)
    }

    fun popBack(): Boolean {
        if (backStack.isEmpty()) return false
        val prev = backStack.removeAt(backStack.lastIndex)
        resetFileScopedState()
        currentPath = prev.path
        renderMarkdown = prev.wasMarkdownRendered || true
        if (!prev.wasMarkdownRendered) {
            renderMarkdown = false
        }
        openCurrentFile(
            overrideLang = null,
            explicitRestore = PendingRestorePosition(
                codeLine = prev.firstVisibleLine,
                codeOffsetPx = prev.firstVisibleOffsetPx,
                mdBlock = prev.mdFirstVisibleBlock,
                mdOffsetPx = prev.mdFirstVisibleOffsetPx
            )
        )
        return true
    }

    private fun resetFileScopedState() {
        languageOverride = null
        foldedLines = emptySet()
        activeLine = 0
        selectedIdentifier = null
        identifierLines = emptyList()
        identifierIdx = 0
        identifierScanTruncated = false
        searchState = SearchQueryState()
        volumeJumpOccurrences = false
        renderMarkdown = true
    }

    private suspend fun cancelAuxiliaryJobsAndJoin() {
        val jobs = listOfNotNull(highlightJob, searchJob, identifierJob, prefetchJob, expandLineJob)
        jobs.forEach { it.cancel() }
        jobs.forEach { runCatching { it.join() } }
    }

    override fun onCleared() {
        loadJob?.cancel()
        highlightJob?.cancel()
        searchJob?.cancel()
        identifierJob?.cancel()
        prefetchJob?.cancel()
        expandLineJob?.cancel()
        fuzzyJob?.cancel()
        activeDocument?.close()
        activeDocument = null
        super.onCleared()
    }
}
