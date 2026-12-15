package com.metroreader.feature.reader

import android.graphics.BitmapFactory
import android.provider.Settings
import android.webkit.WebView
import androidx.activity.compose.BackHandler
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.slideInVertically
import androidx.compose.animation.slideOutVertically
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.ExperimentalFoundationApi
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.combinedClickable
import androidx.compose.foundation.gestures.awaitEachGesture
import androidx.compose.foundation.gestures.awaitFirstDown
import androidx.compose.foundation.gestures.calculateZoom
import androidx.compose.foundation.gestures.detectDragGestures
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.gestures.scrollBy
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyListState
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.selection.SelectionContainer
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.outlined.ArrowBack
import androidx.compose.material.icons.automirrored.outlined.FormatListBulleted
import androidx.compose.material.icons.outlined.AccountTree
import androidx.compose.material.icons.outlined.ChevronRight
import androidx.compose.material.icons.outlined.Close
import androidx.compose.material.icons.outlined.Code
import androidx.compose.material.icons.outlined.Description
import androidx.compose.material.icons.outlined.ExpandMore
import androidx.compose.material.icons.outlined.InsertDriveFile
import androidx.compose.material.icons.outlined.KeyboardArrowDown
import androidx.compose.material.icons.outlined.KeyboardArrowUp
import androidx.compose.material.icons.outlined.Lock
import androidx.compose.material.icons.outlined.MoreVert
import androidx.compose.material.icons.outlined.Pause
import androidx.compose.material.icons.outlined.PlayArrow
import androidx.compose.material.icons.outlined.SwapHoriz
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.derivedStateOf
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateListOf
import androidx.compose.runtime.mutableStateMapOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.runtime.snapshotFlow
import androidx.compose.runtime.withFrameNanos
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.input.pointer.PointerEventPass
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.layout.onSizeChanged
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalLifecycleOwner
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.viewinterop.AndroidView
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.LifecycleEventObserver
import androidx.compose.ui.text.AnnotatedString
import androidx.compose.ui.text.ParagraphStyle
import androidx.compose.ui.text.SpanStyle
import androidx.compose.ui.text.TextLayoutResult
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.buildAnnotatedString
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextIndent
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.metroreader.core.design.CodeFontFamily
import com.metroreader.core.design.LocalReaderPalette
import com.metroreader.core.design.ReaderPalette
import com.metroreader.core.highlight.Language
import com.metroreader.core.highlight.LanguageDetector
import com.metroreader.core.highlight.LexerState
import com.metroreader.core.highlight.LexerRegistry
import com.metroreader.core.highlight.TokenSpan
import com.metroreader.core.outline.FoldExtractor
import com.metroreader.core.outline.FoldRegion
import com.metroreader.core.outline.OutlineExtractor
import com.metroreader.core.outline.OutlineSymbol
import com.metroreader.core.text.FileKind
import com.metroreader.core.text.SizeTier
import com.metroreader.core.text.TextDocument
import com.metroreader.core.text.TextLine
import com.metroreader.core.vfs.VEntry
import com.metroreader.core.vfs.VPath
import com.metroreader.core.vfs.VirtualFs
import com.metroreader.data.BookmarkEntity
import com.metroreader.data.BookmarkLabel
import com.metroreader.data.KeepScreenOnMode
import com.metroreader.data.MetroRepository
import com.metroreader.data.ProjectRootEntity
import com.metroreader.data.ReaderSettings
import com.metroreader.data.VolumePagingUnit
import com.metroreader.feature.handsfree.TouchLockOverlay
import com.metroreader.feature.handsfree.VolumeCommand
import com.metroreader.feature.markdown.MarkdownView
import com.metroreader.feature.tree.FileTreeSheet
import com.metroreader.feature.tree.FuzzyFinderSheet
import com.metroreader.feature.tree.GitIgnoreMatcher
import com.metroreader.feature.tree.QuickSwitcherSheet
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.SharedFlow
import kotlinx.coroutines.launch
import kotlinx.coroutines.delay
import kotlinx.coroutines.withContext
import kotlin.math.roundToInt

@Composable
fun ReaderScreen(
    root: ProjectRootEntity,
    fs: VirtualFs,
    initialPath: VPath,
    repository: MetroRepository,
    volumeCommands: SharedFlow<VolumeCommand>,
    onHandsFreeStateChanged: (isAutoScrolling: Boolean, isTouchLocked: Boolean) -> Unit,
    onKeepScreenOnChanged: (Boolean) -> Unit,
    onOrientationLockChanged: (Boolean) -> Unit,
    onOpenSettings: () -> Unit,
    onExitReader: () -> Unit
) {
    val palette = LocalReaderPalette.current
    val scope = rememberCoroutineScope()
    val settings by repository.settings.settings.collectAsState(initial = ReaderSettings())
    val recentsForRoot by repository.observeRecentsForRoot(root.rootId).collectAsState(initial = emptyList())
    val bookmarksForRoot by repository.observeBookmarksForRoot(root.rootId).collectAsState(initial = emptyList())

    var currentPath by remember { mutableStateOf(initialPath) }
    val backStack = remember { mutableStateListOf<ReaderBackEntry>() }

    var loadState by remember { mutableStateOf<ReaderLoadState>(ReaderLoadState.Loading) }
    var activeDocument by remember { mutableStateOf<TextDocument?>(null) }
    val spansByLine = remember { mutableStateMapOf<Int, List<TokenSpan>>() }
    val expandedLongLines = remember { mutableStateMapOf<Int, TextLine>() }
    var languageOverride by remember(currentPath) { mutableStateOf<Language?>(null) }

    var foldedLines by remember(currentPath) { mutableStateOf(emptySet<Int>()) }
    var activeLine by remember(currentPath) { mutableIntStateOf(0) }
    var selectedIdentifier by remember(currentPath) { mutableStateOf<String?>(null) }
    var identifierLines by remember(currentPath) { mutableStateOf<List<Int>>(emptyList()) }
    var identifierIdx by remember(currentPath) { mutableIntStateOf(0) }
    var searchState by remember(currentPath) { mutableStateOf(SearchQueryState()) }
    var volumeJumpOccurrences by remember(currentPath) { mutableStateOf(false) }
    var renderMarkdown by remember(currentPath) { mutableStateOf(true) }
    var showLanguagePicker by remember { mutableStateOf(false) }

    var isAutoScrolling by remember { mutableStateOf(false) }
    var isTouchLocked by remember { mutableStateOf(false) }
    var barsVisible by remember { mutableStateOf(true) }

    // Sheets & dialogs
    var showTreeSheet by remember { mutableStateOf(false) }
    var treeInitialDir by remember { mutableStateOf(VPath.ROOT) }
    var showQuickSwitcher by remember { mutableStateOf(false) }
    var showFuzzyFinder by remember { mutableStateOf(false) }
    var showOutlineSheet by remember { mutableStateOf(false) }
    var showFindSheet by remember { mutableStateOf(false) }
    var showBookmarksSheet by remember { mutableStateOf(false) }
    var showOptionsSheet by remember { mutableStateOf(false) }
    var bookmarkTargetLine by remember { mutableStateOf<Pair<Int, String>?>(null) }

    var gitIgnoreMatcher by remember { mutableStateOf(GitIgnoreMatcher.EMPTY) }
    var allProjectFiles by remember { mutableStateOf<List<VEntry>>(emptyList()) }
    var siblingFiles by remember { mutableStateOf<List<VEntry>>(emptyList()) }
    var sameStemFiles by remember { mutableStateOf<List<VEntry>>(emptyList()) }

    val listState = rememberLazyListState()
    val mdListState = rememberLazyListState()
    var pendingRestorePos by remember { mutableStateOf<Pair<Int, Int>?>(null) }

    // Sync hands-free state to Activity / VolumeKeyController
    LaunchedEffect(isAutoScrolling, isTouchLocked) {
        onHandsFreeStateChanged(isAutoScrolling, isTouchLocked)
    }

    LaunchedEffect(settings.keepScreenOnMode, isAutoScrolling) {
        val keepOn = when (settings.keepScreenOnMode) {
            KeepScreenOnMode.ALWAYS_IN_READER -> true
            KeepScreenOnMode.AUTO_SCROLL_ONLY -> isAutoScrolling
            KeepScreenOnMode.OFF -> false
        }
        onKeepScreenOnChanged(keepOn)
    }

    LaunchedEffect(settings.orientationLocked) {
        onOrientationLockChanged(settings.orientationLocked)
    }

    val lifecycleOwner = LocalLifecycleOwner.current
    DisposableEffect(lifecycleOwner) {
        val observer = LifecycleEventObserver { _, event ->
            if (event == Lifecycle.Event.ON_PAUSE) {
                isAutoScrolling = false
            }
        }
        lifecycleOwner.lifecycle.addObserver(observer)
        onDispose {
            lifecycleOwner.lifecycle.removeObserver(observer)
        }
    }

    DisposableEffect(Unit) {
        onDispose {
            onKeepScreenOnChanged(false)
            onOrientationLockChanged(false)
            onHandsFreeStateChanged(false, false)
            activeDocument?.close()
        }
    }

    // Load .gitignore once per project root
    LaunchedEffect(fs) {
        withContext(Dispatchers.IO) {
            runCatching {
                val gi = fs.open(VPath.parse(".gitignore"))
                gi.use { src ->
                    val text = src.openStream().bufferedReader().readText()
                    gitIgnoreMatcher = GitIgnoreMatcher.parse(text)
                }
            }
        }
    }

    // Load file whenever currentPath or languageOverride changes
    LaunchedEffect(fs, currentPath, languageOverride) {
        loadState = ReaderLoadState.Loading
        spansByLine.clear()
        expandedLongLines.clear()
        activeDocument?.close()
        activeDocument = null

        val result = withContext(Dispatchers.IO) {
            runCatching {
                val entry = fs.stat(currentPath)
                val seekable = fs.open(currentPath)
                val doc = TextDocument.open(currentPath.name, SeekableTextSourceAdapter(seekable))
                val sampleLines = if (doc.sniffResult.kind == FileKind.TEXT && doc.lineCount > 0) {
                    doc.readLines(0, minOf(30, doc.lineCount)).map { it.text }
                } else {
                    emptyList()
                }
                val detectedLang = languageOverride ?: LanguageDetector.detect(currentPath.name, sampleLines)
                val isMd = detectedLang == Language.MARKDOWN && doc.sizeTier == SizeTier.NORMAL && doc.sniffResult.kind == FileKind.TEXT
                val fullMd = if (isMd) {
                    doc.readLines(0, doc.lineCount).joinToString("\n") { it.text }
                } else null

                val allLinesForOutline = if (doc.sniffResult.kind == FileKind.TEXT && doc.sizeTier == SizeTier.NORMAL && doc.lineCount <= 25_000) {
                    doc.readLines(0, doc.lineCount).map { it.text }
                } else {
                    emptyList()
                }
                val symbols = if (allLinesForOutline.isNotEmpty()) {
                    OutlineExtractor.extract(allLinesForOutline, detectedLang)
                } else emptyList()
                val folds = if (allLinesForOutline.isNotEmpty()) {
                    FoldExtractor.extractFoldRegions(allLinesForOutline, detectedLang)
                } else emptyList()

                val saved = repository.loadPosition(root.rootId, currentPath.value)
                repository.recordFileOpened(root.rootId, currentPath.value, currentPath.name)

                Triple(
                    LoadedFileState(
                        path = currentPath,
                        fileName = currentPath.name,
                        fileKind = doc.sniffResult.kind,
                        detectedType = doc.sniffResult.detectedType,
                        sizeBytes = entry?.sizeBytes ?: seekable.size,
                        sizeTier = doc.sizeTier,
                        encodingName = doc.encoding.displayName,
                        language = detectedLang,
                        document = doc,
                        fullMarkdownText = fullMd,
                        outlineSymbols = symbols,
                        foldRegions = folds
                    ),
                    saved,
                    allLinesForOutline
                )
            }
        }

        result.onSuccess { (loaded, saved, allLines) ->
            activeDocument = loaded.document
            loadState = ReaderLoadState.Ready(loaded)
            if (saved != null) {
                val restoredFolds = saved.foldedLinesCsv
                    .split(',')
                    .mapNotNull { it.trim().toIntOrNull() }
                    .toSet()
                foldedLines = restoredFolds
                pendingRestorePos = saved.firstVisibleLine to saved.firstVisibleOffsetPx
            } else {
                foldedLines = emptySet()
                pendingRestorePos = 0 to 0
            }

            // Background syntax highlighting pass (normal size tier only, visible-window-first)
            if (loaded.fileKind == FileKind.TEXT &&
                loaded.sizeTier == SizeTier.NORMAL &&
                loaded.language != Language.PLAIN &&
                loaded.document != null &&
                loaded.document.lineCount > 0
            ) {
                val doc = loaded.document
                val totalLines = doc.lineCount
                launch(Dispatchers.Default) {
                    val lexer = LexerRegistry.forLanguage(loaded.language)
                    val lineStates = arrayOfNulls<LexerState>(totalLines + 1)
                    lineStates[0] = LexerState.INITIAL
                    val visStart = (pendingRestorePos?.first ?: listState.firstVisibleItemIndex).coerceIn(0, totalLines - 1)
                    val visEnd = (visStart + 80).coerceAtMost(totalLines)

                    // Lex up to visEnd first so the visible window is highlighted immediately
                    var state = LexerState.INITIAL
                    val visBatch = HashMap<Int, List<TokenSpan>>(128)
                    for (i in 0 until visEnd) {
                        val text = allLines.getOrNull(i) ?: doc.readLine(i).text
                        val lexed = lexer.lexLine(text, state)
                        state = lexed.endState
                        lineStates[i + 1] = state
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

                    // Continue lexing remaining lines in batches
                    val batch = HashMap<Int, List<TokenSpan>>(256)
                    for (i in visEnd until totalLines) {
                        val text = allLines.getOrNull(i) ?: doc.readLine(i).text
                        val lexed = lexer.lexLine(text, state)
                        state = lexed.endState
                        lineStates[i + 1] = state
                        if (lexed.spans.isNotEmpty()) {
                            batch[i] = lexed.spans
                        }
                        if (batch.size >= 200 || i == totalLines - 1) {
                            val snapshot = HashMap(batch)
                            batch.clear()
                            withContext(Dispatchers.Main) {
                                spansByLine.putAll(snapshot)
                            }
                        }
                    }
                }
            }
        }.onFailure { err ->
            loadState = ReaderLoadState.Error(err.message ?: "Failed to open file")
        }
    }

    // Sibling and same-stem files for quick switcher (including cross-directory matches when indexed)
    LaunchedEffect(currentPath, fs, allProjectFiles) {
        withContext(Dispatchers.IO) {
            runCatching {
                val parent = currentPath.parent ?: VPath.ROOT
                val siblings = fs.list(parent).filter { !it.isDirectory && it.path != currentPath }
                val stem = currentPath.name.substringBeforeLast('.')
                val pool = if (allProjectFiles.isNotEmpty()) {
                    allProjectFiles.filter { !it.isDirectory && it.path != currentPath }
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
                siblingFiles = siblings
                sameStemFiles = stems
            }
        }
    }

    val readyFile = (loadState as? ReaderLoadState.Ready)?.file

    // Visible line mapping accounting for folded regions
    val visibleLineIndices by remember(readyFile, foldedLines) {
        derivedStateOf {
            val total = readyFile?.document?.lineCount ?: 0
            if (total == 0) return@derivedStateOf emptyList()
            if (foldedLines.isEmpty()) {
                (0 until total).toList()
            } else {
                val foldMap = readyFile?.foldRegions?.associateBy { it.startLine }.orEmpty()
                val out = ArrayList<Int>(total)
                var i = 0
                while (i < total) {
                    out.add(i)
                    val region = if (i in foldedLines) foldMap[i] else null
                    i = if (region != null && region.endLine > i) region.endLine + 1 else i + 1
                }
                out
            }
        }
    }

    // Restore scroll position once visibleLineIndices is ready
    LaunchedEffect(pendingRestorePos, visibleLineIndices) {
        val target = pendingRestorePos ?: return@LaunchedEffect
        if (visibleLineIndices.isEmpty()) return@LaunchedEffect
        val visIdx = visibleLineIndices.indexOfFirst { it >= target.first }.let { if (it < 0) 0 else it }
        listState.scrollToItem(visIdx, target.second)
        activeLine = target.first
        pendingRestorePos = null
    }

    // Save reading position as user scrolls
    LaunchedEffect(listState, currentPath, foldedLines, visibleLineIndices) {
        snapshotFlow {
            Triple(listState.firstVisibleItemIndex, listState.firstVisibleItemScrollOffset, listState.isScrollInProgress)
        }.collect { (visIdx, offsetPx, scrolling) ->
            val realLine = visibleLineIndices.getOrNull(visIdx) ?: visIdx
            activeLine = realLine
            if (!scrolling && readyFile != null) {
                repository.savePosition(root.rootId, currentPath.value, realLine, offsetPx, foldedLines)
            }
        }
    }

    // Auto-hide top bar on downward scroll
    var lastScrollIdx by remember { mutableIntStateOf(0) }
    var lastScrollOffset by remember { mutableIntStateOf(0) }
    LaunchedEffect(listState) {
        snapshotFlow { listState.firstVisibleItemIndex to listState.firstVisibleItemScrollOffset }
            .collect { (idx, off) ->
                val delta = (idx - lastScrollIdx) * 1000 + (off - lastScrollOffset)
                if (delta > 120) barsVisible = false
                else if (delta < -120) barsVisible = true
                lastScrollIdx = idx
                lastScrollOffset = off
            }
    }

    fun navigateTo(path: VPath, pushBack: Boolean = true, targetLine: Int? = null) {
        if (path == currentPath) {
            if (targetLine != null) {
                scope.launch {
                    val visIdx = visibleLineIndices.indexOfFirst { it >= targetLine }.coerceAtLeast(0)
                    listState.animateScrollToItem(visIdx)
                }
            }
            return
        }
        if (pushBack) {
            backStack.add(
                ReaderBackEntry(
                    path = currentPath,
                    firstVisibleLine = activeLine,
                    firstVisibleOffsetPx = listState.firstVisibleItemScrollOffset
                )
            )
        }
        isAutoScrolling = false
        currentPath = path
        if (targetLine != null) {
            pendingRestorePos = targetLine to 0
        }
    }

    fun jumpToLine(line: Int) {
        val clamped = line.coerceIn(0, (readyFile?.document?.lineCount ?: 1) - 1)
        activeLine = clamped
        val visIdx = visibleLineIndices.indexOfFirst { it >= clamped }.let { if (it < 0) 0 else it }
        scope.launch {
            listState.animateScrollToItem(visIdx)
        }
    }

    // System back pops file back stack first
    BackHandler(enabled = backStack.isNotEmpty() || isTouchLocked) {
        if (isTouchLocked) return@BackHandler
        val prev = backStack.removeAt(backStack.lastIndex)
        isAutoScrolling = false
        currentPath = prev.path
        pendingRestorePos = prev.firstVisibleLine to prev.firstVisibleOffsetPx
    }

    // Auto-scroll loop (smooth pixel scrolling, or gentle line-step when reduce-motion is active)
    val density = LocalDensity.current
    val context = LocalContext.current
    val reduceMotion = remember(context) {
        runCatching {
            Settings.Global.getFloat(
                context.contentResolver,
                Settings.Global.ANIMATOR_DURATION_SCALE,
                1f
            ) == 0f
        }.getOrDefault(false)
    }
    LaunchedEffect(isAutoScrolling, settings.autoScrollSpeedLpm, settings.fontSizeSp, settings.lineHeightMultiplier, reduceMotion, renderMarkdown, readyFile) {
        if (!isAutoScrolling) return@LaunchedEffect
        val isMarkdownRendered = readyFile?.language == Language.MARKDOWN && renderMarkdown && readyFile.fullMarkdownText != null
        val targetListState = if (isMarkdownRendered) mdListState else listState
        val lineHeightPx = with(density) { (settings.fontSizeSp * settings.lineHeightMultiplier).sp.toPx() }
        if (reduceMotion) {
            while (isAutoScrolling) {
                val intervalMs = (60_000L / settings.autoScrollSpeedLpm.coerceAtLeast(1)).coerceAtLeast(100L)
                delay(intervalMs)
                if (!isAutoScrolling) break
                val consumed = targetListState.scrollBy(lineHeightPx)
                if (consumed < 0.5f && !targetListState.canScrollForward) {
                    isAutoScrolling = false
                }
            }
        } else {
            var lastNanos = 0L
            while (isAutoScrolling) {
                withFrameNanos { frameNanos ->
                    if (lastNanos != 0L) {
                        val dtSec = (frameNanos - lastNanos) / 1_000_000_000f
                        val pxPerSec = (settings.autoScrollSpeedLpm / 60f) * lineHeightPx
                        val dy = pxPerSec * dtSec
                        val consumed = targetListState.dispatchRawDelta(dy)
                        if (consumed < 0.01f && !targetListState.canScrollForward) {
                            isAutoScrolling = false
                        }
                    }
                    lastNanos = frameNanos
                }
            }
        }
    }

    // Volume key command handling
    LaunchedEffect(volumeCommands, readyFile, visibleLineIndices, settings) {
        volumeCommands.collect { cmd ->
            when (cmd) {
                VolumeCommand.UnlockTouchLock -> isTouchLocked = false
                VolumeCommand.ToggleAutoScroll -> {
                    val next = !isAutoScrolling
                    isAutoScrolling = next
                    if (next && settings.autoLockOnAutoScroll) {
                        isTouchLocked = true
                    }
                }
                VolumeCommand.SpeedUpAutoScroll -> {
                    val nextSpeed = ((settings.autoScrollSpeedLpm * 1.1f).roundToInt()).coerceIn(20, 400)
                    repository.settings.setAutoScrollSpeedLpm(nextSpeed)
                }
                VolumeCommand.SlowDownAutoScroll -> {
                    val nextSpeed = ((settings.autoScrollSpeedLpm * 0.9f).roundToInt()).coerceIn(20, 400)
                    repository.settings.setAutoScrollSpeedLpm(nextSpeed)
                }
                VolumeCommand.PageNext, VolumeCommand.PagePrev -> {
                    val isNext = cmd == VolumeCommand.PageNext
                    if (volumeJumpOccurrences && (searchState.matchLines.isNotEmpty() || identifierLines.isNotEmpty())) {
                        if (searchState.matchLines.isNotEmpty()) {
                            val nextIdx = if (isNext) {
                                (searchState.currentMatchIdx + 1) % searchState.matchLines.size
                            } else {
                                (searchState.currentMatchIdx - 1).let { if (it < 0) searchState.matchLines.lastIndex else it }
                            }
                            searchState = searchState.copy(currentMatchIdx = nextIdx)
                            jumpToLine(searchState.matchLines[nextIdx])
                        } else if (identifierLines.isNotEmpty()) {
                            identifierIdx = if (isNext) {
                                (identifierIdx + 1) % identifierLines.size
                            } else {
                                (identifierIdx - 1).let { if (it < 0) identifierLines.lastIndex else it }
                            }
                            jumpToLine(identifierLines[identifierIdx])
                        }
                    } else if (readyFile?.language == Language.MARKDOWN && renderMarkdown && readyFile.fullMarkdownText != null) {
                        val viewportPx = mdListState.layoutInfo.viewportSize.height.toFloat().coerceAtLeast(300f)
                        val delta = viewportPx * 0.85f * (if (isNext) 1f else -1f)
                        mdListState.scrollBy(delta)
                    } else {
                        val visibleCount = listState.layoutInfo.visibleItemsInfo.size.coerceAtLeast(5)
                        val step = when (settings.volumePagingUnit) {
                            VolumePagingUnit.PAGE -> (visibleCount - 2).coerceAtLeast(1)
                            VolumePagingUnit.HALF_PAGE -> (visibleCount / 2).coerceAtLeast(1)
                            VolumePagingUnit.LINES -> settings.volumePagingLines
                        }
                        val targetVis = if (isNext) {
                            (listState.firstVisibleItemIndex + step).coerceAtMost((visibleLineIndices.size - 1).coerceAtLeast(0))
                        } else {
                            (listState.firstVisibleItemIndex - step).coerceAtLeast(0)
                        }
                        listState.scrollToItem(targetVis)
                        activeLine = visibleLineIndices.getOrNull(targetVis) ?: targetVis
                    }
                }
                VolumeCommand.SymbolNext, VolumeCommand.SymbolPrev -> {
                    val symbols = readyFile?.outlineSymbols.orEmpty()
                    if (symbols.isNotEmpty()) {
                        val target = if (cmd == VolumeCommand.SymbolNext) {
                            symbols.firstOrNull { it.line > activeLine } ?: symbols.first()
                        } else {
                            symbols.lastOrNull { it.line < activeLine } ?: symbols.last()
                        }
                        jumpToLine(target.line)
                    }
                }
            }
        }
    }

    // Collect all project files lazily for FuzzyFinder
    fun openFuzzyFinder() {
        showFuzzyFinder = true
        if (allProjectFiles.isEmpty()) {
            scope.launch(Dispatchers.IO) {
                val collected = ArrayList<VEntry>()
                suspend fun walk(dir: VPath, depth: Int) {
                    if (depth > 8 || collected.size > 5000) return
                    val children = fs.list(dir)
                    for (entry in children) {
                        if (entry.isDirectory) {
                            if (!gitIgnoreMatcher.isIgnored(entry, settings.showIgnoredFiles)) {
                                walk(entry.path, depth + 1)
                            }
                        } else {
                            if (!gitIgnoreMatcher.isIgnored(entry, settings.showIgnoredFiles)) {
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
    }

    // Run identifier occurrence scan
    fun selectIdentifier(word: String?) {
        selectedIdentifier = word
        if (word.isNullOrBlank() || readyFile?.document == null) {
            identifierLines = emptyList()
            identifierIdx = 0
            return
        }
        val doc = readyFile.document
        scope.launch(Dispatchers.Default) {
            val regex = Regex("""\b${Regex.escape(word)}\b""")
            val matches = ArrayList<Int>()
            val maxScan = minOf(doc.lineCount, 25_000)
            for (i in 0 until maxScan) {
                val text = doc.readLine(i).text
                if (regex.containsMatchIn(text)) {
                    matches.add(i)
                }
            }
            withContext(Dispatchers.Main) {
                identifierLines = matches
                identifierIdx = matches.indexOfFirst { it >= activeLine }.coerceAtLeast(0)
            }
        }
    }

    // Run in-file search
    fun performSearch(query: String, caseSensitive: Boolean, wholeWord: Boolean) {
        val doc = readyFile?.document
        if (query.isEmpty() || doc == null) {
            searchState = SearchQueryState(query, caseSensitive, wholeWord)
            return
        }
        scope.launch(Dispatchers.Default) {
            val matches = ArrayList<Int>()
            val pattern = if (wholeWord) {
                val opts = if (caseSensitive) emptySet() else setOf(RegexOption.IGNORE_CASE)
                Regex("""\b${Regex.escape(query)}\b""", opts)
            } else null

            for (i in 0 until doc.lineCount) {
                val text = doc.readLine(i).text
                val hit = if (pattern != null) {
                    pattern.containsMatchIn(text)
                } else {
                    text.contains(query, ignoreCase = !caseSensitive)
                }
                if (hit) matches.add(i)
            }
            withContext(Dispatchers.Main) {
                val firstIdx = matches.indexOfFirst { it >= activeLine }.coerceAtLeast(0)
                searchState = SearchQueryState(query, caseSensitive, wholeWord, matches, firstIdx)
                matches.getOrNull(firstIdx)?.let(::jumpToLine)
            }
        }
    }

    val foldMap = remember(readyFile) {
        readyFile?.foldRegions?.associateBy { it.startLine }.orEmpty()
    }
    val fileBookmarks = remember(bookmarksForRoot, currentPath) {
        bookmarksForRoot.filter { it.relativePath == currentPath.value }
    }
    val bookmarkedLines = remember(fileBookmarks) {
        fileBookmarks.map { it.lineNumber }.toSet()
    }

    Box(
        modifier = Modifier
            .fillMaxSize()
            .background(palette.background)
            .pointerInput(isAutoScrolling, isTouchLocked) {
                // Pause auto-scroll on any touch (only when not touch-locked)
                if (isAutoScrolling && !isTouchLocked) {
                    awaitPointerEventScope {
                        while (true) {
                            val ev = awaitPointerEvent(PointerEventPass.Initial)
                            if (ev.changes.any { it.pressed }) {
                                isAutoScrolling = false
                            }
                        }
                    }
                }
            }
    ) {
        Column(modifier = Modifier.fillMaxSize()) {
            // Minimal top breadcrumb bar
            AnimatedVisibility(
                visible = barsVisible,
                enter = slideInVertically { -it } + fadeIn(),
                exit = slideOutVertically { -it } + fadeOut()
            ) {
                Surface(
                    color = palette.surface,
                    tonalElevation = 0.dp
                ) {
                    Column {
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .statusBarsPadding()
                                .padding(horizontal = 4.dp, vertical = 4.dp),
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            IconButton(onClick = {
                                if (backStack.isNotEmpty()) {
                                    val prev = backStack.removeAt(backStack.lastIndex)
                                    currentPath = prev.path
                                    pendingRestorePos = prev.firstVisibleLine to prev.firstVisibleOffsetPx
                                } else {
                                    onExitReader()
                                }
                            }) {
                                Icon(
                                    Icons.AutoMirrored.Outlined.ArrowBack,
                                    contentDescription = "Back",
                                    tint = palette.text
                                )
                            }

                            // Clickable pill breadcrumbs
                            Row(
                                modifier = Modifier
                                    .weight(1f)
                                    .horizontalScroll(rememberScrollState()),
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                val segments = currentPath.segments
                                Surface(
                                    onClick = {
                                        treeInitialDir = VPath.ROOT
                                        showTreeSheet = true
                                    },
                                    color = palette.surfaceElevated,
                                    shape = RoundedCornerShape(8.dp)
                                ) {
                                    Text(
                                        text = root.displayName,
                                        color = palette.textMuted,
                                        style = MaterialTheme.typography.labelSmall,
                                        modifier = Modifier.padding(horizontal = 8.dp, vertical = 4.dp)
                                    )
                                }
                                segments.forEachIndexed { idx, seg ->
                                    Icon(
                                        Icons.Outlined.ChevronRight,
                                        contentDescription = null,
                                        tint = palette.textMuted,
                                        modifier = Modifier.size(14.dp)
                                    )
                                    val isLast = idx == segments.lastIndex
                                    Text(
                                        text = seg,
                                        color = if (isLast) palette.text else palette.textMuted,
                                        fontWeight = if (isLast) FontWeight.SemiBold else FontWeight.Normal,
                                        style = MaterialTheme.typography.labelMedium,
                                        modifier = Modifier
                                            .clip(RoundedCornerShape(8.dp))
                                            .clickable(enabled = !isLast) {
                                                treeInitialDir = VPath.parse(segments.take(idx + 1).joinToString("/"))
                                                showTreeSheet = true
                                            }
                                            .padding(horizontal = 6.dp, vertical = 5.dp)
                                    )
                                }
                            }

                            if (readyFile?.language == Language.MARKDOWN && readyFile.fullMarkdownText != null) {
                                Surface(
                                    onClick = { renderMarkdown = !renderMarkdown },
                                    color = palette.accentMuted,
                                    shape = RoundedCornerShape(10.dp),
                                    border = BorderStroke(1.dp, palette.accent.copy(alpha = 0.35f)),
                                    modifier = Modifier.padding(end = 8.dp)
                                ) {
                                    Row(
                                        modifier = Modifier.padding(horizontal = 10.dp, vertical = 6.dp),
                                        verticalAlignment = Alignment.CenterVertically
                                    ) {
                                        Icon(
                                            if (renderMarkdown) Icons.Outlined.Code else Icons.Outlined.Description,
                                            contentDescription = null,
                                            tint = palette.accent,
                                            modifier = Modifier.size(15.dp)
                                        )
                                        Spacer(Modifier.width(4.dp))
                                        Text(
                                            text = if (renderMarkdown) "Source" else "Render",
                                            style = MaterialTheme.typography.labelSmall,
                                            color = palette.accent,
                                            fontWeight = FontWeight.SemiBold
                                        )
                                    }
                                }
                            }
                        }
                        HorizontalDivider(color = palette.borderSubtle)
                    }
                }
            }

            // Main content area
            Box(
                modifier = Modifier
                    .weight(1f)
                    .fillMaxWidth()
            ) {
                when (val state = loadState) {
                    ReaderLoadState.Loading -> {
                        CircularProgressIndicator(
                            modifier = Modifier.align(Alignment.Center),
                            color = palette.accent
                        )
                    }
                    is ReaderLoadState.Error -> {
                        Column(
                            modifier = Modifier
                                .align(Alignment.Center)
                                .padding(24.dp),
                            horizontalAlignment = Alignment.CenterHorizontally
                        ) {
                            Text("Could not open file", style = MaterialTheme.typography.titleMedium, color = palette.text)
                            Spacer(Modifier.height(6.dp))
                            Text(state.message, style = MaterialTheme.typography.bodySmall, color = palette.textMuted)
                        }
                    }
                    is ReaderLoadState.Ready -> {
                        val file = state.file
                        when (file.fileKind) {
                            FileKind.IMAGE -> ImageFileViewer(fs = fs, path = file.path, palette = palette)
                            FileKind.BINARY -> BinaryFileCard(file = file, palette = palette)
                            FileKind.TEXT -> {
                                if (file.language == Language.MARKDOWN && renderMarkdown && file.fullMarkdownText != null) {
                                    MarkdownView(
                                        markdownText = file.fullMarkdownText,
                                        fs = fs,
                                        currentDir = file.path.parent ?: VPath.ROOT,
                                        fontSizeSp = settings.fontSizeSp,
                                        listState = mdListState,
                                        onOpenRelativeLink = { target -> navigateTo(target) }
                                    )
                                } else {
                                    Column(modifier = Modifier.fillMaxSize()) {
                                        if (file.sizeTier != SizeTier.NORMAL) {
                                            Surface(color = palette.surfaceElevated) {
                                                Text(
                                                    text = if (file.sizeTier == SizeTier.PAGED_HUGE) {
                                                        "Large file (>20MB) • Streaming plain mode (${file.encodingName})"
                                                    } else {
                                                        "Large file (>2MB) • Plain mode (${file.encodingName})"
                                                    },
                                                    color = palette.textMuted,
                                                    style = MaterialTheme.typography.labelSmall,
                                                    modifier = Modifier
                                                        .fillMaxWidth()
                                                        .padding(horizontal = 12.dp, vertical = 6.dp)
                                                )
                                            }
                                        }

                                        Box(
                                            modifier = Modifier
                                                .weight(1f)
                                                .pointerInput(settings.fontSizeSp) {
                                                    awaitEachGesture {
                                                        awaitFirstDown(requireUnconsumed = false)
                                                        do {
                                                            val event = awaitPointerEvent()
                                                            if (event.changes.count { it.pressed } >= 2) {
                                                                val zoom = event.calculateZoom()
                                                                if (zoom != 1f) {
                                                                    val nextSize = (settings.fontSizeSp * zoom).coerceIn(10f, 22f)
                                                                    scope.launch { repository.settings.setFontSize(nextSize) }
                                                                    event.changes.forEach { it.consume() }
                                                                }
                                                            }
                                                        } while (event.changes.any { it.pressed })
                                                    }
                                                }
                                        ) {
                                            CodeViewerBody(
                                                doc = file.document!!,
                                                visibleLineIndices = visibleLineIndices,
                                                spansByLine = spansByLine,
                                                expandedLongLines = expandedLongLines,
                                                foldMap = foldMap,
                                                foldedLines = foldedLines,
                                                bookmarkedLines = bookmarkedLines,
                                                activeLine = activeLine,
                                                selectedIdentifier = selectedIdentifier,
                                                searchState = searchState,
                                                settings = settings,
                                                palette = palette,
                                                listState = listState,
                                                onToggleFold = { startLine ->
                                                    foldedLines = if (startLine in foldedLines) {
                                                        foldedLines - startLine
                                                    } else {
                                                        foldedLines + startLine
                                                    }
                                                },
                                                onExpandLongLine = { lineNum ->
                                                    scope.launch(Dispatchers.IO) {
                                                        val full = file.document.readLine(lineNum, allowFullLongLine = true)
                                                        withContext(Dispatchers.Main) {
                                                            expandedLongLines[lineNum] = full
                                                        }
                                                    }
                                                },
                                                onLongPressLineNumber = { lineNum, text ->
                                                    bookmarkTargetLine = lineNum to text
                                                },
                                                onTapIdentifier = { word ->
                                                    selectIdentifier(if (word == selectedIdentifier) null else word)
                                                },
                                                onTapEmpty = { barsVisible = !barsVisible }
                                            )

                                            // Right-edge minimap scrollbar
                                            MinimapScrollbar(
                                                totalLines = file.document.lineCount,
                                                activeLine = activeLine,
                                                outlineLines = file.outlineSymbols.map { it.line },
                                                occurrenceLines = identifierLines,
                                                searchLines = searchState.matchLines,
                                                bookmarkLines = fileBookmarks.map { it.lineNumber },
                                                palette = palette,
                                                onScrubToLine = { jumpToLine(it) },
                                                modifier = Modifier
                                                    .align(Alignment.CenterEnd)
                                                    .fillMaxHeight()
                                                    .width(14.dp)
                                            )
                                        }
                                    }
                                }
                            }
                        }
                    }
                }

                // Floating occurrence / search jump pill
                if (selectedIdentifier != null || searchState.matchLines.isNotEmpty()) {
                    val isSearch = searchState.matchLines.isNotEmpty()
                    val label = if (isSearch) {
                        "\"${searchState.query}\" (${searchState.currentMatchIdx + 1}/${searchState.matchLines.size})"
                    } else {
                        val occCount = identifierLines.size
                        val pos = if (occCount > 0) "${identifierIdx + 1}/$occCount" else "0"
                        "$selectedIdentifier ($pos)"
                    }
                    Surface(
                        modifier = Modifier
                            .align(Alignment.BottomCenter)
                            .padding(bottom = 12.dp, start = 16.dp, end = 24.dp),
                        shape = RoundedCornerShape(24.dp),
                        color = palette.surfaceElevated,
                        border = BorderStroke(1.dp, palette.border),
                        tonalElevation = 6.dp
                    ) {
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            modifier = Modifier.padding(horizontal = 8.dp, vertical = 2.dp)
                        ) {
                            Text(
                                text = label,
                                color = palette.text,
                                style = MaterialTheme.typography.labelSmall,
                                fontFamily = CodeFontFamily,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis,
                                modifier = Modifier.padding(horizontal = 6.dp)
                            )
                            Text(
                                text = if (volumeJumpOccurrences) "Vol:Hits" else "Vol:Page",
                                color = if (volumeJumpOccurrences) palette.accent else palette.textMuted,
                                style = MaterialTheme.typography.labelSmall,
                                fontWeight = FontWeight.SemiBold,
                                modifier = Modifier
                                    .clickable { volumeJumpOccurrences = !volumeJumpOccurrences }
                                    .padding(horizontal = 8.dp, vertical = 12.dp)
                            )
                            IconButton(
                                modifier = Modifier.size(48.dp),
                                onClick = {
                                    if (isSearch) {
                                        val prev = (searchState.currentMatchIdx - 1).let {
                                            if (it < 0) searchState.matchLines.lastIndex else it
                                        }
                                        searchState = searchState.copy(currentMatchIdx = prev)
                                        jumpToLine(searchState.matchLines[prev])
                                    } else if (identifierLines.isNotEmpty()) {
                                        identifierIdx = (identifierIdx - 1).let {
                                            if (it < 0) identifierLines.lastIndex else it
                                        }
                                        jumpToLine(identifierLines[identifierIdx])
                                    }
                                }
                            ) {
                                Icon(Icons.Outlined.KeyboardArrowUp, contentDescription = "Previous", modifier = Modifier.size(20.dp))
                            }
                            IconButton(
                                modifier = Modifier.size(48.dp),
                                onClick = {
                                    if (isSearch) {
                                        val next = (searchState.currentMatchIdx + 1) % searchState.matchLines.size
                                        searchState = searchState.copy(currentMatchIdx = next)
                                        jumpToLine(searchState.matchLines[next])
                                    } else if (identifierLines.isNotEmpty()) {
                                        identifierIdx = (identifierIdx + 1) % identifierLines.size
                                        jumpToLine(identifierLines[identifierIdx])
                                    }
                                }
                            ) {
                                Icon(Icons.Outlined.KeyboardArrowDown, contentDescription = "Next", modifier = Modifier.size(20.dp))
                            }
                            IconButton(
                                modifier = Modifier.size(48.dp),
                                onClick = {
                                    if (isSearch) searchState = SearchQueryState() else selectIdentifier(null)
                                }
                            ) {
                                Icon(Icons.Outlined.Close, contentDescription = "Clear", modifier = Modifier.size(18.dp))
                            }
                        }
                    }
                }
            }

            // Bottom thumb-zone bar
            Surface(
                color = palette.surface,
                tonalElevation = 0.dp
            ) {
                Column {
                    HorizontalDivider(color = palette.borderSubtle)
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .navigationBarsPadding()
                            .padding(horizontal = 6.dp, vertical = 6.dp),
                        horizontalArrangement = Arrangement.SpaceEvenly,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        IconButton(onClick = {
                            treeInitialDir = currentPath.parent ?: VPath.ROOT
                            showTreeSheet = true
                        }) {
                            Icon(Icons.Outlined.AccountTree, contentDescription = "File tree", tint = palette.text)
                        }
                        IconButton(onClick = { showOutlineSheet = true }) {
                            Icon(Icons.AutoMirrored.Outlined.FormatListBulleted, contentDescription = "Outline", tint = palette.text)
                        }
                        IconButton(onClick = { showQuickSwitcher = true }) {
                            Icon(Icons.Outlined.SwapHoriz, contentDescription = "Quick switcher", tint = palette.text)
                        }
                        Surface(
                            onClick = {
                                val next = !isAutoScrolling
                                isAutoScrolling = next
                                if (next && settings.autoLockOnAutoScroll) {
                                    isTouchLocked = true
                                }
                            },
                            shape = RoundedCornerShape(12.dp),
                            color = if (isAutoScrolling) palette.accentMuted else Color.Transparent,
                            border = if (isAutoScrolling) BorderStroke(1.dp, palette.accent.copy(alpha = 0.45f)) else null
                        ) {
                            Row(
                                modifier = Modifier.padding(horizontal = 10.dp, vertical = 10.dp),
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                Icon(
                                    if (isAutoScrolling) Icons.Outlined.Pause else Icons.Outlined.PlayArrow,
                                    contentDescription = if (isAutoScrolling) "Pause auto-scroll" else "Start auto-scroll",
                                    tint = if (isAutoScrolling) palette.accent else palette.text,
                                    modifier = Modifier.size(20.dp)
                                )
                                if (isAutoScrolling) {
                                    Spacer(Modifier.width(4.dp))
                                    Text(
                                        text = "${settings.autoScrollSpeedLpm}",
                                        color = palette.accent,
                                        style = MaterialTheme.typography.labelSmall,
                                        fontWeight = FontWeight.Bold
                                    )
                                }
                            }
                        }
                        IconButton(onClick = { isTouchLocked = true }) {
                            Icon(Icons.Outlined.Lock, contentDescription = "Touch lock", tint = palette.text)
                        }
                        if (readyFile != null) {
                            Surface(
                                onClick = { showLanguagePicker = true },
                                shape = RoundedCornerShape(10.dp),
                                color = palette.surfaceElevated,
                                border = BorderStroke(1.dp, palette.borderSubtle)
                            ) {
                                Text(
                                    text = readyFile.language.displayName,
                                    color = palette.accent,
                                    style = MaterialTheme.typography.labelSmall,
                                    maxLines = 1,
                                    modifier = Modifier.padding(horizontal = 8.dp, vertical = 8.dp)
                                )
                            }
                        }
                        IconButton(onClick = { showOptionsSheet = true }) {
                            Icon(Icons.Outlined.MoreVert, contentDescription = "More options", tint = palette.text)
                        }
                    }
                }
            }
        }

        // Touch lock overlay (covers entire screen, consumes all touches)
        if (isTouchLocked) {
            TouchLockOverlay(onUnlock = { isTouchLocked = false })
        }
    }

    // Bottom sheets & dialogs
    if (showTreeSheet) {
        FileTreeSheet(
            fs = fs,
            projectName = root.displayName,
            currentFilePath = currentPath,
            initialDir = treeInitialDir,
            showIgnoredFiles = settings.showIgnoredFiles,
            gitIgnoreMatcher = gitIgnoreMatcher,
            onToggleShowIgnored = { show ->
                scope.launch { repository.settings.setShowIgnoredFiles(show) }
            },
            onSelectFile = { navigateTo(it) },
            onOpenFuzzyFinder = { openFuzzyFinder() },
            onDismiss = { showTreeSheet = false }
        )
    }

    if (showQuickSwitcher) {
        QuickSwitcherSheet(
            recentFiles = recentsForRoot,
            siblingFiles = siblingFiles,
            sameStemFiles = sameStemFiles,
            currentFilePath = currentPath,
            onSelectFile = { navigateTo(it) },
            onDismiss = { showQuickSwitcher = false }
        )
    }

    if (showFuzzyFinder) {
        FuzzyFinderSheet(
            allFiles = allProjectFiles,
            onSelectFile = { navigateTo(it) },
            onDismiss = { showFuzzyFinder = false }
        )
    }

    if (showOutlineSheet && readyFile != null) {
        OutlineSheet(
            symbols = readyFile.outlineSymbols,
            onJumpToLine = { jumpToLine(it) },
            onDismiss = { showOutlineSheet = false }
        )
    }

    if (showFindSheet) {
        FindInFileSheet(
            searchState = searchState,
            onSearch = { q, cs, ww -> performSearch(q, cs, ww) },
            onNextMatch = {
                if (searchState.matchLines.isNotEmpty()) {
                    val next = (searchState.currentMatchIdx + 1) % searchState.matchLines.size
                    searchState = searchState.copy(currentMatchIdx = next)
                    jumpToLine(searchState.matchLines[next])
                }
            },
            onPrevMatch = {
                if (searchState.matchLines.isNotEmpty()) {
                    val prev = (searchState.currentMatchIdx - 1).let {
                        if (it < 0) searchState.matchLines.lastIndex else it
                    }
                    searchState = searchState.copy(currentMatchIdx = prev)
                    jumpToLine(searchState.matchLines[prev])
                }
            },
            onClear = { searchState = SearchQueryState() },
            onDismiss = { showFindSheet = false }
        )
    }

    if (showBookmarksSheet) {
        BookmarksSheet(
            bookmarks = bookmarksForRoot.sortedByDescending { it.relativePath == currentPath.value },
            onSelectBookmark = { bm ->
                val p = VPath.parse(bm.relativePath)
                navigateTo(p, targetLine = bm.lineNumber)
            },
            onRemoveBookmark = { bm ->
                scope.launch { repository.removeBookmark(bm.id) }
            },
            onDismiss = { showBookmarksSheet = false }
        )
    }

    bookmarkTargetLine?.let { (lineNum, snippet) ->
        AddBookmarkDialog(
            lineNumber = lineNum,
            snippet = snippet,
            onConfirm = { label ->
                scope.launch {
                    repository.addBookmark(root.rootId, currentPath.value, lineNum, label, snippet)
                }
                bookmarkTargetLine = null
            },
            onDismiss = { bookmarkTargetLine = null }
        )
    }

    if (showOptionsSheet && readyFile != null) {
        ReaderOptionsSheet(
            settings = settings,
            currentLanguage = readyFile.language,
            hasFoldRegions = readyFile.foldRegions.isNotEmpty(),
            onFontSizeDelta = { delta ->
                scope.launch { repository.settings.setFontSize(settings.fontSizeSp + delta) }
            },
            onToggleSoftWrap = { wrap ->
                scope.launch { repository.settings.setSoftWrap(wrap) }
            },
            onToggleLineNumbers = { show ->
                scope.launch { repository.settings.setShowLineNumbers(show) }
            },
            onToggleIndentGuides = { show ->
                scope.launch { repository.settings.setShowIndentGuides(show) }
            },
            onToggleReadingRuler = { show ->
                scope.launch { repository.settings.setReadingRulerEnabled(show) }
            },
            onToggleOrientationLock = { locked ->
                scope.launch { repository.settings.setOrientationLocked(locked) }
            },
            onSelectTheme = { mode ->
                scope.launch { repository.settings.setThemeMode(mode) }
            },
            onSelectLanguage = { lang ->
                languageOverride = lang
            },
            onFoldAllToSignatures = {
                foldedLines = readyFile.foldRegions.map { it.startLine }.toSet()
            },
            onUnfoldAll = {
                foldedLines = emptySet()
            },
            onOpenFind = { showFindSheet = true },
            onOpenBookmarks = { showBookmarksSheet = true },
            onOpenSettings = onOpenSettings,
            onDismiss = { showOptionsSheet = false }
        )
    }

    if (showLanguagePicker && readyFile != null) {
        AlertDialog(
            onDismissRequest = { showLanguagePicker = false },
            title = { Text("Override Language") },
            text = {
                LazyColumn(modifier = Modifier.height(340.dp)) {
                    itemsIndexed(Language.entries) { _, lang ->
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .clickable {
                                    languageOverride = lang
                                    showLanguagePicker = false
                                }
                                .padding(vertical = 10.dp, horizontal = 8.dp)
                        ) {
                            Text(
                                text = lang.displayName,
                                fontWeight = if (lang == readyFile.language) FontWeight.Bold else FontWeight.Normal,
                                color = if (lang == readyFile.language) palette.accent else palette.text
                            )
                        }
                    }
                }
            },
            confirmButton = {
                TextButton(onClick = { showLanguagePicker = false }) { Text("Close") }
            }
        )
    }
}

@OptIn(ExperimentalFoundationApi::class)
@Composable
private fun CodeViewerBody(
    doc: TextDocument,
    visibleLineIndices: List<Int>,
    spansByLine: Map<Int, List<TokenSpan>>,
    expandedLongLines: Map<Int, TextLine>,
    foldMap: Map<Int, FoldRegion>,
    foldedLines: Set<Int>,
    bookmarkedLines: Set<Int>,
    activeLine: Int,
    selectedIdentifier: String?,
    searchState: SearchQueryState,
    settings: ReaderSettings,
    palette: ReaderPalette,
    listState: LazyListState,
    onToggleFold: (Int) -> Unit,
    onExpandLongLine: (Int) -> Unit,
    onLongPressLineNumber: (Int, String) -> Unit,
    onTapIdentifier: (String) -> Unit,
    onTapEmpty: () -> Unit
) {
    val lineDigits = remember(doc.lineCount) { doc.lineCount.coerceAtLeast(1).toString().length.coerceAtLeast(2) }
    val gutterWidth: Dp = if (settings.showLineNumbers) {
        (lineDigits * 9 + 22).dp
    } else {
        16.dp
    }
    val horizontalScroll = rememberScrollState()
    val fontScale = LocalDensity.current.fontScale.coerceAtLeast(0.5f)
    val effectiveCodeFontSp = settings.fontSizeSp / fontScale
    val codeTextStyle = TextStyle(
        fontFamily = CodeFontFamily,
        fontSize = effectiveCodeFontSp.sp,
        lineHeight = (effectiveCodeFontSp * settings.lineHeightMultiplier).sp,
        letterSpacing = settings.letterSpacingSp.sp,
        color = palette.text
    )

    val identRegex = remember(selectedIdentifier) {
        selectedIdentifier?.let { Regex("""\b${Regex.escape(it)}\b""") }
    }
    val searchRegex = remember(searchState.query, searchState.caseSensitive, searchState.wholeWord) {
        if (searchState.query.isEmpty()) null
        else {
            val opts = if (searchState.caseSensitive) emptySet() else setOf(RegexOption.IGNORE_CASE)
            val pattern = if (searchState.wholeWord) """\b${Regex.escape(searchState.query)}\b""" else Regex.escape(searchState.query)
            Regex(pattern, opts)
        }
    }

    SelectionContainer {
        LazyColumn(
            state = listState,
            modifier = Modifier.fillMaxSize(),
            contentPadding = PaddingValues(top = 6.dp, bottom = 96.dp, end = 16.dp)
        ) {
            itemsIndexed(
                items = visibleLineIndices,
                key = { _, lineNum -> lineNum }
            ) { _, lineNum ->
                var textLine by remember(doc, lineNum, expandedLongLines[lineNum]) {
                    mutableStateOf(expandedLongLines[lineNum])
                }
                LaunchedEffect(doc, lineNum, expandedLongLines[lineNum]) {
                    if (expandedLongLines.containsKey(lineNum)) {
                        textLine = expandedLongLines[lineNum]
                    } else if (textLine == null) {
                        textLine = withContext(Dispatchers.IO) { doc.readLine(lineNum) }
                    }
                }

                val loaded = textLine
                val rawText = loaded?.text ?: ""
                val expanded = remember(rawText, settings.tabWidth, settings.showWhitespace) {
                    buildExpandedLine(rawText, settings.tabWidth, settings.showWhitespace)
                }
                val displayText = expanded.displayText
                val isActive = settings.readingRulerEnabled && lineNum == activeLine
                val isFoldStart = foldMap.containsKey(lineNum)
                val isFolded = lineNum in foldedLines
                val isBookmarked = lineNum in bookmarkedLines
                val spans = spansByLine[lineNum]

                val annotated = remember(
                    displayText,
                    expanded,
                    spans,
                    selectedIdentifier,
                    searchState.query,
                    searchState.caseSensitive,
                    searchState.wholeWord,
                    settings.showWhitespace,
                    settings.softWrap,
                    effectiveCodeFontSp,
                    palette
                ) {
                    val indentChars = expanded.leadingEnd.coerceAtMost(24)
                    buildAnnotatedString {
                        if (settings.softWrap && indentChars > 0) {
                            pushStyle(
                                ParagraphStyle(
                                    textIndent = TextIndent(
                                        firstLine = 0.sp,
                                        restLine = (indentChars * effectiveCodeFontSp * 0.6f).sp
                                    )
                                )
                            )
                        }
                        append(displayText)
                        spans?.forEach { span ->
                            val s = expanded.mapRawIndex(span.start).coerceIn(0, displayText.length)
                            val e = expanded.mapRawIndex(span.end).coerceIn(s, displayText.length)
                            if (e > s) addStyle(palette.styleFor(span.type), s, e)
                        }
                        if (settings.showWhitespace) {
                            expanded.whitespaceRanges.forEach { range ->
                                if (range.first < range.last && range.last <= displayText.length) {
                                    addStyle(SpanStyle(color = palette.gutterText.copy(alpha = 0.55f)), range.first, range.last)
                                }
                            }
                            if (expanded.trailingStart < displayText.length) {
                                addStyle(
                                    SpanStyle(background = palette.occurrenceHighlight.copy(alpha = 0.25f)),
                                    expanded.trailingStart,
                                    displayText.length
                                )
                            }
                            if (expanded.hasMixedIndent && expanded.leadingEnd > 0) {
                                addStyle(
                                    SpanStyle(background = palette.searchMatchHighlight.copy(alpha = 0.35f)),
                                    0,
                                    expanded.leadingEnd
                                )
                            }
                        }
                        identRegex?.findAll(displayText)?.forEach { m ->
                            addStyle(SpanStyle(background = palette.occurrenceHighlight), m.range.first, m.range.last + 1)
                        }
                        searchRegex?.findAll(displayText)?.forEach { m ->
                            addStyle(SpanStyle(background = palette.searchMatchHighlight), m.range.first, m.range.last + 1)
                        }
                        if (settings.softWrap && indentChars > 0) {
                            pop()
                        }
                    }
                }

                val indentCols = remember(displayText, settings.tabWidth) {
                    var c = 0
                    while (c < displayText.length && (displayText[c] == ' ' || displayText[c] == '·' || displayText[c] == '→')) c++
                    c / settings.tabWidth
                }

                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .background(if (isActive) palette.readingRulerBg else Color.Transparent)
                        .semantics(mergeDescendants = true) {
                            contentDescription = "Line ${lineNum + 1}: $rawText"
                        }
                        .padding(vertical = 1.dp),
                    verticalAlignment = Alignment.Top
                ) {
                    // Gutter
                    Row(
                        modifier = Modifier
                            .width(gutterWidth)
                            .background(if (isActive) palette.gutterActiveLineBg else palette.gutterBackground)
                            .combinedClickable(
                                onClick = {
                                    if (isFoldStart) onToggleFold(lineNum)
                                },
                                onLongClick = {
                                    onLongPressLineNumber(lineNum, rawText)
                                }
                            )
                            .padding(horizontal = 4.dp, vertical = 1.dp),
                        horizontalArrangement = Arrangement.End,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        if (isBookmarked) {
                            Box(
                                modifier = Modifier
                                    .size(6.dp)
                                    .background(palette.accent, RoundedCornerShape(3.dp))
                            )
                            Spacer(Modifier.width(3.dp))
                        }
                        if (settings.showLineNumbers) {
                            Text(
                                text = (lineNum + 1).toString(),
                                style = codeTextStyle.copy(
                                    color = if (isActive) palette.text else palette.gutterText,
                                    fontSize = (settings.fontSizeSp - 2f).coerceAtLeast(9f).sp
                                ),
                                maxLines = 1
                            )
                        }
                        if (isFoldStart) {
                            Icon(
                                imageVector = if (isFolded) Icons.Outlined.ChevronRight else Icons.Outlined.ExpandMore,
                                contentDescription = if (isFolded) "Unfold" else "Fold",
                                tint = palette.gutterText,
                                modifier = Modifier.size(14.dp)
                            )
                        } else {
                            Spacer(Modifier.width(4.dp))
                        }
                    }

                    // Code text + indent guides
                    var layoutResult by remember { mutableStateOf<TextLayoutResult?>(null) }
                    val charWidthPx = with(LocalDensity.current) { (settings.fontSizeSp * 0.6f).sp.toPx() }

                    Column(
                        modifier = Modifier
                            .weight(1f)
                            .then(if (!settings.softWrap) Modifier.horizontalScroll(horizontalScroll) else Modifier)
                            .drawBehind {
                                drawLine(
                                    color = palette.borderSubtle,
                                    start = Offset(0f, 0f),
                                    end = Offset(0f, size.height),
                                    strokeWidth = 1.dp.toPx()
                                )
                                if (settings.showIndentGuides && indentCols > 0) {
                                    val stepPx = settings.tabWidth * charWidthPx
                                    for (lvl in 1..indentCols) {
                                        val x = lvl * stepPx
                                        if (x < size.width) {
                                            drawLine(
                                                color = palette.indentGuide,
                                                start = Offset(x, 0f),
                                                end = Offset(x, size.height),
                                                strokeWidth = 1f
                                            )
                                        }
                                    }
                                }
                            }
                            .padding(start = 6.dp)
                    ) {
                        Text(
                            text = annotated,
                            style = codeTextStyle,
                            softWrap = settings.softWrap,
                            onTextLayout = { layoutResult = it },
                            modifier = Modifier.pointerInput(displayText) {
                                detectTapGestures(
                                    onTap = { offset ->
                                        val res = layoutResult
                                        if (res != null && displayText.isNotEmpty()) {
                                            val charIdx = res.getOffsetForPosition(offset)
                                                .coerceIn(0, displayText.length - 1)
                                            val word = extractIdentifierAt(displayText, charIdx)
                                            if (word != null) {
                                                onTapIdentifier(word)
                                            } else {
                                                onTapEmpty()
                                            }
                                        } else {
                                            onTapEmpty()
                                        }
                                    }
                                )
                            }
                        )
                        if (loaded?.isTruncated == true) {
                            Text(
                                text = "Show full line (${loaded.fullLength} chars)",
                                color = palette.accent,
                                style = MaterialTheme.typography.labelSmall,
                                modifier = Modifier
                                    .clickable { onExpandLongLine(lineNum) }
                                    .padding(vertical = 2.dp)
                            )
                        }
                        if (isFolded) {
                            val region = foldMap[lineNum]
                            val hiddenCount = if (region != null) (region.endLine - region.startLine) else 0
                            if (hiddenCount > 0) {
                                Text(
                                    text = "  ⋯ $hiddenCount folded lines (tap gutter to expand)",
                                    color = palette.textMuted,
                                    style = MaterialTheme.typography.labelSmall,
                                    modifier = Modifier
                                        .clickable { onToggleFold(lineNum) }
                                        .padding(vertical = 2.dp)
                                )
                            }
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun MinimapScrollbar(
    totalLines: Int,
    activeLine: Int,
    outlineLines: List<Int>,
    occurrenceLines: List<Int>,
    searchLines: List<Int>,
    bookmarkLines: List<Int>,
    palette: ReaderPalette,
    onScrubToLine: (Int) -> Unit,
    modifier: Modifier = Modifier
) {
    if (totalLines <= 0) return
    var heightPx by remember { mutableIntStateOf(1) }

    Canvas(
        modifier = modifier
            .onSizeChanged { heightPx = it.height.coerceAtLeast(1) }
            .pointerInput(totalLines, heightPx) {
                detectTapGestures { offset ->
                    val frac = (offset.y / heightPx.toFloat()).coerceIn(0f, 1f)
                    onScrubToLine((frac * (totalLines - 1)).roundToInt())
                }
            }
            .pointerInput(totalLines, heightPx) {
                detectDragGestures { change, _ ->
                    change.consume()
                    val frac = (change.position.y / heightPx.toFloat()).coerceIn(0f, 1f)
                    onScrubToLine((frac * (totalLines - 1)).roundToInt())
                }
            }
    ) {
        val h = size.height
        val w = size.width
        val denom = (totalLines - 1).coerceAtLeast(1).toFloat()

        // Outline ticks
        outlineLines.forEach { ln ->
            val y = (ln / denom) * h
            drawRect(palette.textMuted.copy(alpha = 0.45f), Offset(2f, y), Size(w - 4f, 2f))
        }
        // Bookmark ticks
        bookmarkLines.forEach { ln ->
            val y = (ln / denom) * h
            drawRect(palette.accent, Offset(1f, y), Size(w - 2f, 3f))
        }
        // Occurrence ticks
        occurrenceLines.forEach { ln ->
            val y = (ln / denom) * h
            drawRect(palette.occurrenceHighlight.copy(alpha = 0.9f), Offset(0f, y), Size(w, 3f))
        }
        // Search ticks
        searchLines.forEach { ln ->
            val y = (ln / denom) * h
            drawRect(palette.searchMatchHighlight.copy(alpha = 0.95f), Offset(0f, y), Size(w, 3f))
        }
        // Active thumb indicator
        val thumbY = (activeLine / denom) * h
        drawRect(palette.accent, Offset(0f, (thumbY - 6f).coerceAtLeast(0f)), Size(w, 12f))
    }
}

@Composable
private fun ImageFileViewer(
    fs: VirtualFs,
    path: VPath,
    palette: ReaderPalette
) {
    val isSvg = remember(path) { path.name.endsWith(".svg", ignoreCase = true) }
    var bitmap by remember(path) { mutableStateOf<ImageBitmap?>(null) }
    var svgContent by remember(path) { mutableStateOf<String?>(null) }
    var failed by remember(path) { mutableStateOf(false) }

    LaunchedEffect(path, isSvg) {
        failed = false
        if (isSvg) {
            svgContent = withContext(Dispatchers.IO) {
                runCatching {
                    fs.open(path).use { src ->
                        src.openStream().use { stream ->
                            val bytes = stream.readBytes()
                            if (bytes.size <= 2 * 1024 * 1024) bytes.toString(Charsets.UTF_8) else null
                        }
                    }
                }.getOrNull()
            }
            if (svgContent == null) failed = true
        } else {
            bitmap = withContext(Dispatchers.IO) {
                runCatching {
                    fs.open(path).use { src ->
                        src.openStream().use { stream ->
                            BitmapFactory.decodeStream(stream)?.asImageBitmap()
                        }
                    }
                }.getOrNull()
            }
            if (bitmap == null) failed = true
        }
    }

    Box(
        modifier = Modifier
            .fillMaxSize()
            .background(palette.background),
        contentAlignment = Alignment.Center
    ) {
        val bmp = bitmap
        val svg = svgContent
        when {
            svg != null -> {
                AndroidView(
                    factory = { ctx ->
                        WebView(ctx).apply {
                            settings.javaScriptEnabled = false
                            settings.allowFileAccess = false
                            settings.allowContentAccess = false
                            settings.blockNetworkLoads = true
                            settings.builtInZoomControls = true
                            settings.displayZoomControls = false
                            setBackgroundColor(android.graphics.Color.TRANSPARENT)
                        }
                    },
                    update = { webView ->
                        val html = """
                            <!DOCTYPE html>
                            <html><head><meta name="viewport" content="width=device-width,initial-scale=1"/>
                            <style>html,body{margin:0;padding:16px;display:flex;align-items:center;justify-content:center;min-height:100vh;background:transparent;box-sizing:border-box;}svg{max-width:100%;height:auto;}</style>
                            </head><body>$svg</body></html>
                        """.trimIndent()
                        webView.loadDataWithBaseURL(null, html, "text/html", "UTF-8", null)
                    },
                    modifier = Modifier.fillMaxSize()
                )
            }
            bmp != null -> {
                Image(
                    bitmap = bmp,
                    contentDescription = path.name,
                    contentScale = ContentScale.Fit,
                    modifier = Modifier
                        .fillMaxSize()
                        .padding(16.dp)
                )
            }
            failed -> {
                Text("Unable to preview image (${path.name})", color = palette.textMuted)
            }
            else -> {
                CircularProgressIndicator(color = palette.accent)
            }
        }
    }
}

@Composable
private fun BinaryFileCard(
    file: LoadedFileState,
    palette: ReaderPalette
) {
    Box(
        modifier = Modifier
            .fillMaxSize()
            .background(palette.background),
        contentAlignment = Alignment.Center
    ) {
        Column(
            horizontalAlignment = Alignment.CenterHorizontally,
            modifier = Modifier.padding(24.dp)
        ) {
            Icon(Icons.Outlined.InsertDriveFile, contentDescription = null, tint = palette.textMuted, modifier = Modifier.size(48.dp))
            Spacer(Modifier.height(12.dp))
            Text("Binary file", style = MaterialTheme.typography.titleMedium, color = palette.text)
            Spacer(Modifier.height(4.dp))
            val sizeLabel = file.sizeBytes?.let { formatBytes(it) } ?: "Unknown size"
            val typeLabel = file.detectedType?.let { "$it • " } ?: ""
            Text("${file.fileName} • $typeLabel$sizeLabel", style = MaterialTheme.typography.bodySmall, color = palette.textMuted)
        }
    }
}

private data class ExpandedLine(
    val displayText: String,
    val rawToDisplay: IntArray?,
    val whitespaceRanges: List<IntRange>,
    val trailingStart: Int,
    val leadingEnd: Int,
    val hasMixedIndent: Boolean
) {
    fun mapRawIndex(rawIdx: Int): Int {
        val map = rawToDisplay ?: return rawIdx
        return map[rawIdx.coerceIn(0, map.lastIndex)]
    }
}

private fun buildExpandedLine(raw: String, tabWidth: Int, showWhitespace: Boolean): ExpandedLine {
    if (!showWhitespace && !raw.contains('\t')) {
        return ExpandedLine(raw, null, emptyList(), raw.length, 0, false)
    }
    val sb = StringBuilder(raw.length + 16)
    val map = IntArray(raw.length + 1)
    val wsRanges = ArrayList<IntRange>()
    var hasTabInIndent = false
    var hasSpaceInIndent = false
    var inIndent = true
    var leadingEnd = 0

    for (i in raw.indices) {
        map[i] = sb.length
        val c = raw[i]
        if (c == '\t') {
            if (inIndent) hasTabInIndent = true
            val start = sb.length
            if (showWhitespace) {
                sb.append('→')
                repeat((tabWidth - 1).coerceAtLeast(0)) { sb.append(' ') }
                wsRanges.add(start..(start + 1))
            } else {
                repeat(tabWidth) { sb.append(' ') }
            }
        } else if (c == ' ') {
            if (inIndent) hasSpaceInIndent = true
            val start = sb.length
            if (showWhitespace) {
                sb.append('·')
                wsRanges.add(start..(start + 1))
            } else {
                sb.append(' ')
            }
        } else {
            if (inIndent) {
                inIndent = false
                leadingEnd = sb.length
            }
            sb.append(c)
        }
    }
    map[raw.length] = sb.length
    val display = sb.toString()
    var trailingStart = display.length
    if (showWhitespace) {
        while (trailingStart > 0 && (display[trailingStart - 1] == '·' || display[trailingStart - 1] == '→' || display[trailingStart - 1] == ' ')) {
            trailingStart--
        }
    }
    return ExpandedLine(
        displayText = display,
        rawToDisplay = map,
        whitespaceRanges = wsRanges,
        trailingStart = trailingStart,
        leadingEnd = leadingEnd,
        hasMixedIndent = hasTabInIndent && hasSpaceInIndent
    )
}

private fun extractIdentifierAt(line: String, index: Int): String? {
    if (index !in line.indices) return null
    val ch = line[index]
    if (!ch.isLetterOrDigit() && ch != '_') return null
    var start = index
    while (start > 0 && (line[start - 1].isLetterOrDigit() || line[start - 1] == '_')) start--
    var end = index + 1
    while (end < line.length && (line[end].isLetterOrDigit() || line[end] == '_')) end++
    val token = line.substring(start, end)
    return if (token.length >= 2 && !token.all { it.isDigit() }) token else null
}

private fun formatBytes(bytes: Long): String = when {
    bytes >= 1_048_576 -> "%.1f MB".format(bytes / 1_048_576.0)
    bytes >= 1024 -> "%.1f KB".format(bytes / 1024.0)
    else -> "$bytes B"
}
