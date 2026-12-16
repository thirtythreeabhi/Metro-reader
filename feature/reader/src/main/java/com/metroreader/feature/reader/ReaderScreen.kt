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
import androidx.compose.foundation.gestures.Orientation
import androidx.compose.foundation.gestures.awaitEachGesture
import androidx.compose.foundation.gestures.awaitFirstDown
import androidx.compose.foundation.gestures.calculateZoom
import androidx.compose.foundation.gestures.detectDragGestures
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.gestures.rememberScrollableState
import androidx.compose.foundation.gestures.scrollBy
import androidx.compose.foundation.gestures.scrollable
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
import androidx.compose.foundation.text.selection.DisableSelection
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
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.runtime.snapshotFlow
import androidx.compose.runtime.withFrameNanos
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.clipToBounds
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.input.nestedscroll.NestedScrollConnection
import androidx.compose.ui.input.nestedscroll.NestedScrollSource
import androidx.compose.ui.input.nestedscroll.nestedScroll
import androidx.compose.ui.input.pointer.PointerEventPass
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.layout.layout
import androidx.compose.ui.layout.onSizeChanged
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalLifecycleOwner
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.ParagraphStyle
import androidx.compose.ui.text.SpanStyle
import androidx.compose.ui.text.TextLayoutResult
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.buildAnnotatedString
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.rememberTextMeasurer
import androidx.compose.ui.text.style.TextIndent
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Constraints
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.viewinterop.AndroidView
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.LifecycleEventObserver
import androidx.lifecycle.viewmodel.compose.viewModel
import com.metroreader.core.design.CodeFontFamily
import com.metroreader.core.design.LocalReaderPalette
import com.metroreader.core.design.ReaderPalette
import com.metroreader.core.highlight.Language
import com.metroreader.core.highlight.TokenSpan
import com.metroreader.core.outline.FoldRegion
import com.metroreader.core.text.FileKind
import com.metroreader.core.text.SizeTier
import com.metroreader.core.text.TextDocument
import com.metroreader.core.text.TextLine
import com.metroreader.core.vfs.VPath
import com.metroreader.core.vfs.VirtualFs
import com.metroreader.data.KeepScreenOnMode
import com.metroreader.data.MetroRepository
import com.metroreader.data.ProjectRootEntity
import com.metroreader.data.ReaderSettings
import com.metroreader.data.VolumePagingUnit
import com.metroreader.feature.handsfree.TouchLockOverlay
import com.metroreader.feature.handsfree.VolumeCommand
import com.metroreader.feature.markdown.MarkdownParser
import com.metroreader.feature.markdown.MarkdownView
import com.metroreader.feature.tree.FileTreeSheet
import com.metroreader.feature.tree.FuzzyFinderSheet
import com.metroreader.feature.tree.QuickSwitcherSheet
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.SharedFlow
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import kotlin.math.roundToInt

private val GUTTER_FOLD_SLOT = 14.dp

@Composable
fun ReaderScreen(
    root: ProjectRootEntity,
    fs: VirtualFs,
    initialPath: VPath,
    repository: MetroRepository,
    volumeCommands: SharedFlow<VolumeCommand>,
    sessionKey: String = "${root.rootId}:${initialPath.value}",
    onCurrentPathChanged: (VPath) -> Unit = {},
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
    val readPaths by repository.observeReadPaths(root.rootId).collectAsState(initial = emptySet())

    val vm: ReaderViewModel = viewModel(key = sessionKey) {
        ReaderViewModel(root, fs, initialPath, repository)
    }

    LaunchedEffect(vm.currentPath) {
        onCurrentPathChanged(vm.currentPath)
    }

    var livePinchFontSizeSp by remember { mutableStateOf<Float?>(null) }
    val effectiveSettings = remember(settings, livePinchFontSizeSp) {
        livePinchFontSizeSp?.let { settings.copy(fontSizeSp = it) } ?: settings
    }

    var showLanguagePicker by remember { mutableStateOf(false) }
    var isAutoScrolling by remember { mutableStateOf(false) }
    var isTouchLocked by remember { mutableStateOf(false) }
    var barsVisible by remember { mutableStateOf(true) }
    var topBarHeightPx by remember { mutableIntStateOf(0) }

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

    val listState = remember(vm.currentPath) { LazyListState() }
    val mdListState = remember(vm.currentPath) { LazyListState() }

    LaunchedEffect(vm.currentPath) {
        barsVisible = true
    }

    LaunchedEffect(vm.currentPath, vm.allProjectFiles) {
        vm.refreshSiblingsAndStems()
    }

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
        }
    }

    val readyFile = (vm.loadState as? ReaderLoadState.Ready)?.file
    val isMarkdownRendered = readyFile?.language == Language.MARKDOWN &&
        vm.renderMarkdown &&
        readyFile.fullMarkdownText != null

    val visibleLineMap by remember(readyFile, vm.foldedLines, vm.partialIndexRevision) {
        derivedStateOf {
            val total = readyFile?.document?.lineCount ?: vm.activeDocument?.lineCount ?: 0
            VisibleLineMap.build(total, vm.foldedLines, readyFile?.foldRegions.orEmpty())
        }
    }

    // Restore scroll position once visibleLineMap / markdown blocks are ready
    LaunchedEffect(vm.pendingRestorePos, visibleLineMap, isMarkdownRendered) {
        val target = vm.pendingRestorePos ?: return@LaunchedEffect
        if (isMarkdownRendered) {
            val blockCount = readyFile?.parsedMarkdownBlocks?.size ?: 0
            if (blockCount > 0) {
                mdListState.scrollToItem(
                    target.mdBlock.coerceIn(0, blockCount - 1),
                    target.mdOffsetPx.coerceAtLeast(0)
                )
            }
            vm.activeLine = target.codeLine
            vm.pendingRestorePos = null
        } else if (!visibleLineMap.isEmpty()) {
            val visIdx = visibleLineMap.visibleIndexForLine(target.codeLine)
            listState.scrollToItem(visIdx, target.codeOffsetPx.coerceAtLeast(0))
            vm.activeLine = target.codeLine
            vm.pendingRestorePos = null
        }
    }

    // Prefetch visible window lines in a single batched read
    LaunchedEffect(readyFile, visibleLineMap, listState) {
        val doc = readyFile?.document ?: return@LaunchedEffect
        if (visibleLineMap.isEmpty()) return@LaunchedEffect
        snapshotFlow { listState.firstVisibleItemIndex }
            .collect { firstVis ->
                val centerLine = visibleLineMap.lineAt(firstVis)
                vm.prefetchWindow(doc, centerLine, windowSize = 80)
            }
    }

    // Save reading position as user scrolls (both code and rendered markdown)
    LaunchedEffect(listState, mdListState, vm.currentPath, vm.foldedLines, visibleLineMap, isMarkdownRendered) {
        snapshotFlow {
            if (isMarkdownRendered) {
                Triple(mdListState.firstVisibleItemIndex, mdListState.firstVisibleItemScrollOffset, mdListState.isScrollInProgress)
            } else {
                Triple(listState.firstVisibleItemIndex, listState.firstVisibleItemScrollOffset, listState.isScrollInProgress)
            }
        }.collect { (idx, offsetPx, scrolling) ->
            if (isMarkdownRendered) {
                val blockLine = readyFile?.parsedMarkdownBlocks?.getOrNull(idx)?.sourceLine ?: vm.activeLine
                vm.activeLine = blockLine
                if (!scrolling && readyFile != null) {
                    repository.savePosition(
                        rootId = root.rootId,
                        relativePath = vm.currentPath.value,
                        firstVisibleLine = vm.activeLine,
                        firstVisibleOffsetPx = listState.firstVisibleItemScrollOffset,
                        foldedLines = vm.foldedLines,
                        mdFirstVisibleBlock = idx,
                        mdFirstVisibleOffsetPx = offsetPx
                    )
                }
            } else {
                val realLine = visibleLineMap.lineAt(idx)
                vm.activeLine = realLine
                if (!scrolling && readyFile != null) {
                    repository.savePosition(
                        rootId = root.rootId,
                        relativePath = vm.currentPath.value,
                        firstVisibleLine = realLine,
                        firstVisibleOffsetPx = offsetPx,
                        foldedLines = vm.foldedLines,
                        mdFirstVisibleBlock = mdListState.firstVisibleItemIndex,
                        mdFirstVisibleOffsetPx = mdListState.firstVisibleItemScrollOffset
                    )
                }
            }
        }
    }

    // NestedScrollConnection for smooth toolbar auto-hide across both lists
    val nestedScrollConnection = remember {
        object : NestedScrollConnection {
            var accumY = 0f
            override fun onPreScroll(available: Offset, source: NestedScrollSource): Offset {
                if (source == NestedScrollSource.UserInput) {
                    accumY += available.y
                    if (accumY < -60f) {
                        barsVisible = false
                        accumY = 0f
                    } else if (accumY > 60f) {
                        barsVisible = true
                        accumY = 0f
                    }
                }
                return Offset.Zero
            }
        }
    }

    fun navigateTo(path: VPath, pushBack: Boolean = true, targetLine: Int? = null) {
        if (path == vm.currentPath) {
            if (targetLine != null) {
                scope.launch {
                    if (isMarkdownRendered && readyFile?.parsedMarkdownBlocks != null) {
                        val blockIdx = MarkdownParser.findBlockIndexForLine(readyFile.parsedMarkdownBlocks, targetLine)
                        mdListState.animateScrollToItem(blockIdx)
                    } else {
                        val visIdx = visibleLineMap.visibleIndexForLine(targetLine)
                        listState.animateScrollToItem(visIdx)
                    }
                }
            }
            return
        }
        isAutoScrolling = false
        vm.navigateTo(
            path = path,
            currentCodeOffsetPx = listState.firstVisibleItemScrollOffset,
            currentMdBlock = mdListState.firstVisibleItemIndex,
            currentMdOffsetPx = mdListState.firstVisibleItemScrollOffset,
            wasMarkdownRendered = isMarkdownRendered,
            pushBack = pushBack,
            targetLine = targetLine
        )
    }

    fun jumpToLine(line: Int, animated: Boolean = true) {
        val total = readyFile?.document?.lineCount ?: 1
        val clamped = line.coerceIn(0, (total - 1).coerceAtLeast(0))
        vm.activeLine = clamped
        scope.launch {
            if (isMarkdownRendered && readyFile?.parsedMarkdownBlocks != null) {
                val blockIdx = MarkdownParser.findBlockIndexForLine(readyFile.parsedMarkdownBlocks, clamped)
                if (animated) mdListState.animateScrollToItem(blockIdx) else mdListState.scrollToItem(blockIdx)
            } else {
                val visIdx = visibleLineMap.visibleIndexForLine(clamped)
                if (animated) listState.animateScrollToItem(visIdx) else listState.scrollToItem(visIdx)
            }
        }
    }

    fun handleBack(exitIfEmpty: Boolean) {
        if (isTouchLocked) return
        isAutoScrolling = false
        if (!vm.popBack() && exitIfEmpty) {
            onExitReader()
        }
    }

    // System back pops file back stack first
    BackHandler(enabled = vm.backStack.isNotEmpty() || isTouchLocked) {
        handleBack(exitIfEmpty = false)
    }

    // Shared measured typography metrics for code view, auto-scroll, and volume paging
    val density = LocalDensity.current
    val fontScale = density.fontScale.coerceAtLeast(0.5f)
    val effectiveCodeFontSp = effectiveSettings.fontSizeSp / fontScale
    val codeTextStyle = remember(effectiveCodeFontSp, effectiveSettings.lineHeightMultiplier, effectiveSettings.letterSpacingSp, palette.text) {
        TextStyle(
            fontFamily = CodeFontFamily,
            fontSize = effectiveCodeFontSp.sp,
            lineHeight = (effectiveCodeFontSp * effectiveSettings.lineHeightMultiplier).sp,
            letterSpacing = effectiveSettings.letterSpacingSp.sp,
            color = palette.text
        )
    }
    val textMeasurer = rememberTextMeasurer()
    val measuredLineHeightPx = remember(codeTextStyle, textMeasurer) {
        textMeasurer.measure("Mg", codeTextStyle).size.height.toFloat().coerceAtLeast(16f)
    }
    val measuredCharWidthPx = remember(codeTextStyle, textMeasurer) {
        (textMeasurer.measure("00000000", codeTextStyle).size.width / 8f).coerceAtLeast(6f)
    }

    // Auto-scroll loop (smooth pixel scrolling, or gentle line-step when reduce-motion is active)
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
    LaunchedEffect(isAutoScrolling, settings.autoScrollSpeedLpm, measuredLineHeightPx, reduceMotion, isMarkdownRendered, readyFile) {
        if (!isAutoScrolling) return@LaunchedEffect
        val targetListState = if (isMarkdownRendered) mdListState else listState
        if (reduceMotion) {
            while (isAutoScrolling) {
                val intervalMs = (60_000L / settings.autoScrollSpeedLpm.coerceAtLeast(1)).coerceAtLeast(100L)
                delay(intervalMs)
                if (!isAutoScrolling) break
                val consumed = targetListState.scrollBy(measuredLineHeightPx)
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
                        val pxPerSec = (settings.autoScrollSpeedLpm / 60f) * measuredLineHeightPx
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

    // Volume key command handling (collect once; read latest values via rememberUpdatedState)
    val currentSettingsState by rememberUpdatedState(settings)
    val currentReadyFileState by rememberUpdatedState(readyFile)
    val currentIsMdState by rememberUpdatedState(isMarkdownRendered)
    val currentLineHeightState by rememberUpdatedState(measuredLineHeightPx)
    val currentMdListState by rememberUpdatedState(mdListState)
    LaunchedEffect(volumeCommands) {
        volumeCommands.collect { cmd ->
            val curSettings = currentSettingsState
            val curReady = currentReadyFileState
            val curIsMd = currentIsMdState
            val curLinePx = currentLineHeightState
            val curMdState = currentMdListState
            when (cmd) {
                VolumeCommand.UnlockTouchLock -> isTouchLocked = false
                VolumeCommand.ToggleAutoScroll -> {
                    val next = !isAutoScrolling
                    isAutoScrolling = next
                    if (next && curSettings.autoLockOnAutoScroll) {
                        isTouchLocked = true
                    }
                }
                VolumeCommand.SpeedUpAutoScroll -> {
                    val nextSpeed = ((curSettings.autoScrollSpeedLpm * 1.1f).roundToInt()).coerceIn(20, 400)
                    repository.settings.setAutoScrollSpeedLpm(nextSpeed)
                }
                VolumeCommand.SlowDownAutoScroll -> {
                    val nextSpeed = ((curSettings.autoScrollSpeedLpm * 0.9f).roundToInt()).coerceIn(20, 400)
                    repository.settings.setAutoScrollSpeedLpm(nextSpeed)
                }
                VolumeCommand.PageNext, VolumeCommand.PagePrev -> {
                    val isNext = cmd == VolumeCommand.PageNext
                    if (vm.volumeJumpOccurrences && (vm.searchState.matchLines.isNotEmpty() || vm.identifierLines.isNotEmpty())) {
                        if (vm.searchState.matchLines.isNotEmpty()) {
                            val nextIdx = if (isNext) {
                                (vm.searchState.currentMatchIdx + 1) % vm.searchState.matchLines.size
                            } else {
                                (vm.searchState.currentMatchIdx - 1).let { if (it < 0) vm.searchState.matchLines.lastIndex else it }
                            }
                            vm.searchState = vm.searchState.copy(currentMatchIdx = nextIdx)
                            jumpToLine(vm.searchState.matchLines[nextIdx])
                        } else if (vm.identifierLines.isNotEmpty()) {
                            vm.identifierIdx = if (isNext) {
                                (vm.identifierIdx + 1) % vm.identifierLines.size
                            } else {
                                (vm.identifierIdx - 1).let { if (it < 0) vm.identifierLines.lastIndex else it }
                            }
                            jumpToLine(vm.identifierLines[vm.identifierIdx])
                        }
                    } else {
                        val targetState = if (curIsMd) curMdState else listState
                        val viewportPx = targetState.layoutInfo.viewportSize.height.toFloat().coerceAtLeast(300f)
                        val stepPx = when (curSettings.volumePagingUnit) {
                            VolumePagingUnit.PAGE -> (viewportPx - curLinePx * 2f).coerceAtLeast(curLinePx)
                            VolumePagingUnit.HALF_PAGE -> (viewportPx * 0.5f).coerceAtLeast(curLinePx)
                            VolumePagingUnit.LINES -> curSettings.volumePagingLines * curLinePx
                        }
                        targetState.scrollBy(if (isNext) stepPx else -stepPx)
                    }
                }
                VolumeCommand.SymbolNext, VolumeCommand.SymbolPrev -> {
                    val symbols = curReady?.outlineSymbols.orEmpty()
                    if (symbols.isNotEmpty()) {
                        val target = if (cmd == VolumeCommand.SymbolNext) {
                            symbols.firstOrNull { it.line > vm.activeLine } ?: symbols.first()
                        } else {
                            symbols.lastOrNull { it.line < vm.activeLine } ?: symbols.last()
                        }
                        jumpToLine(target.line)
                    }
                }
            }
        }
    }

    val foldMap = remember(readyFile) {
        readyFile?.foldRegions?.associateBy { it.startLine }.orEmpty()
    }
    val fileBookmarks = remember(bookmarksForRoot, vm.currentPath) {
        bookmarksForRoot.filter { it.relativePath == vm.currentPath.value }
    }
    val bookmarkedLines = remember(fileBookmarks) {
        fileBookmarks.map { it.lineNumber }.toSet()
    }

    val topBarPaddingDp = with(density) { topBarHeightPx.toDp() }

    Box(
        modifier = Modifier
            .fillMaxSize()
            .background(palette.background)
    ) {
        Column(modifier = Modifier.fillMaxSize()) {
            // Main content area (with top bar overlaid so hiding it doesn't shift text)
            Box(
                modifier = Modifier
                    .weight(1f)
                    .fillMaxWidth()
                    .nestedScroll(nestedScrollConnection)
                    .pointerInput(isAutoScrolling, isTouchLocked) {
                        // Pause auto-scroll on any touch inside content area (not bottom bar)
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
                when (val state = vm.loadState) {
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
                            FileKind.IMAGE -> ImageFileViewer(
                                fs = fs,
                                path = file.path,
                                palette = palette,
                                modifier = Modifier.padding(top = topBarPaddingDp)
                            )
                            FileKind.BINARY -> BinaryFileCard(
                                file = file,
                                palette = palette,
                                modifier = Modifier.padding(top = topBarPaddingDp)
                            )
                            FileKind.TEXT -> {
                                if (file.language == Language.MARKDOWN && vm.renderMarkdown && file.fullMarkdownText != null) {
                                    MarkdownView(
                                        markdownText = file.fullMarkdownText,
                                        fs = fs,
                                        currentDir = file.path.parent ?: VPath.ROOT,
                                        fontSizeSp = effectiveSettings.fontSizeSp,
                                        listState = mdListState,
                                        parsedBlocks = file.parsedMarkdownBlocks,
                                        contentPadding = PaddingValues(
                                            start = 16.dp,
                                            end = 16.dp,
                                            top = topBarPaddingDp + 14.dp,
                                            bottom = 14.dp
                                        ),
                                        onOpenRelativeLink = { target -> navigateTo(target) }
                                    )
                                } else {
                                    val persistedFontSize by rememberUpdatedState(settings.fontSizeSp)
                                    Column(
                                        modifier = Modifier
                                            .fillMaxSize()
                                            .padding(top = topBarPaddingDp)
                                    ) {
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

                                        Row(
                                            modifier = Modifier
                                                .weight(1f)
                                                .fillMaxWidth()
                                                .pointerInput(Unit) {
                                                    awaitEachGesture {
                                                        awaitFirstDown(requireUnconsumed = false)
                                                        var pinching = false
                                                        var currentSize = persistedFontSize
                                                        do {
                                                            val event = awaitPointerEvent()
                                                            if (event.changes.count { it.pressed } >= 2) {
                                                                val zoom = event.calculateZoom()
                                                                if (zoom != 1f) {
                                                                    pinching = true
                                                                    currentSize = (currentSize * zoom).coerceIn(10f, 22f)
                                                                    livePinchFontSizeSp = currentSize
                                                                    event.changes.forEach { it.consume() }
                                                                }
                                                            }
                                                        } while (event.changes.any { it.pressed })
                                                        if (pinching) {
                                                            val finalSize = currentSize
                                                            livePinchFontSizeSp = null
                                                            scope.launch { repository.settings.setFontSize(finalSize) }
                                                        }
                                                    }
                                                }
                                        ) {
                                            CodeViewerBody(
                                                doc = file.document!!,
                                                visibleLineMap = visibleLineMap,
                                                lineCache = vm.lineCache,
                                                spansByLine = vm.spansByLine,
                                                expandedLongLines = vm.expandedLongLines,
                                                foldMap = foldMap,
                                                foldedLines = vm.foldedLines,
                                                bookmarkedLines = bookmarkedLines,
                                                activeLine = vm.activeLine,
                                                selectedIdentifier = vm.selectedIdentifier,
                                                searchState = vm.searchState,
                                                settings = effectiveSettings,
                                                effectiveCodeFontSp = effectiveCodeFontSp,
                                                codeTextStyle = codeTextStyle,
                                                measuredCharWidthPx = measuredCharWidthPx,
                                                palette = palette,
                                                listState = listState,
                                                onToggleFold = { startLine ->
                                                    vm.foldedLines = if (startLine in vm.foldedLines) {
                                                        vm.foldedLines - startLine
                                                    } else {
                                                        vm.foldedLines + startLine
                                                    }
                                                },
                                                onExpandLongLine = { lineNum ->
                                                    vm.expandLongLine(file.document, lineNum)
                                                },
                                                onLongPressLineNumber = { lineNum, text ->
                                                    bookmarkTargetLine = lineNum to text
                                                },
                                                onTapIdentifier = { word ->
                                                    vm.selectIdentifier(if (word == vm.selectedIdentifier) null else word)
                                                },
                                                onTapEmpty = { barsVisible = !barsVisible },
                                                modifier = Modifier
                                                    .weight(1f)
                                                    .fillMaxHeight()
                                            )

                                            MinimapScrollbar(
                                                visibleLineMap = visibleLineMap,
                                                activeLine = vm.activeLine,
                                                outlineLines = file.outlineSymbols.map { it.line },
                                                occurrenceLines = vm.identifierLines,
                                                searchLines = vm.searchState.matchLines,
                                                bookmarkLines = fileBookmarks.map { it.lineNumber },
                                                palette = palette,
                                                onTapToLine = { jumpToLine(it, animated = true) },
                                                onDragToLine = { jumpToLine(it, animated = false) },
                                                modifier = Modifier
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

                // Overlaid top breadcrumb bar
                androidx.compose.animation.AnimatedVisibility(
                    visible = barsVisible,
                    enter = slideInVertically { -it } + fadeIn(),
                    exit = slideOutVertically { -it } + fadeOut(),
                    modifier = Modifier.align(Alignment.TopCenter)
                ) {
                    Surface(
                        color = palette.surface,
                        tonalElevation = 0.dp,
                        modifier = Modifier.onSizeChanged { topBarHeightPx = it.height }
                    ) {
                        Column {
                            Row(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .statusBarsPadding()
                                    .padding(horizontal = 4.dp, vertical = 4.dp),
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                IconButton(onClick = { handleBack(exitIfEmpty = true) }) {
                                    Icon(
                                        Icons.AutoMirrored.Outlined.ArrowBack,
                                        contentDescription = "Back",
                                        tint = palette.text
                                    )
                                }

                                Row(
                                    modifier = Modifier
                                        .weight(1f)
                                        .horizontalScroll(rememberScrollState()),
                                    verticalAlignment = Alignment.CenterVertically
                                ) {
                                    val segments = vm.currentPath.segments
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
                                        onClick = { vm.renderMarkdown = !vm.renderMarkdown },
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
                                                if (vm.renderMarkdown) Icons.Outlined.Code else Icons.Outlined.Description,
                                                contentDescription = null,
                                                tint = palette.accent,
                                                modifier = Modifier.size(15.dp)
                                            )
                                            Spacer(Modifier.width(4.dp))
                                            Text(
                                                text = if (vm.renderMarkdown) "Source" else "Render",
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

                // Floating occurrence / search jump pill
                if (vm.selectedIdentifier != null || vm.searchState.matchLines.isNotEmpty()) {
                    val isSearch = vm.searchState.matchLines.isNotEmpty()
                    val label = if (isSearch) {
                        "\"${vm.searchState.query}\" (${vm.searchState.currentMatchIdx + 1}/${vm.searchState.matchLines.size})"
                    } else {
                        val occCount = vm.identifierLines.size
                        val pos = if (occCount > 0) "${vm.identifierIdx + 1}/$occCount" else "0"
                        val capNote = if (vm.identifierScanTruncated) " • first 25k lines" else ""
                        "${vm.selectedIdentifier} ($pos$capNote)"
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
                                modifier = Modifier
                                    .weight(1f, fill = false)
                                    .padding(horizontal = 6.dp)
                            )
                            Text(
                                text = if (vm.volumeJumpOccurrences) "Vol:Hits" else "Vol:Page",
                                color = if (vm.volumeJumpOccurrences) palette.accent else palette.textMuted,
                                style = MaterialTheme.typography.labelSmall,
                                fontWeight = FontWeight.SemiBold,
                                modifier = Modifier
                                    .clickable { vm.volumeJumpOccurrences = !vm.volumeJumpOccurrences }
                                    .padding(horizontal = 8.dp, vertical = 12.dp)
                            )
                            IconButton(
                                modifier = Modifier.size(48.dp),
                                onClick = {
                                    if (isSearch) {
                                        val prev = (vm.searchState.currentMatchIdx - 1).let {
                                            if (it < 0) vm.searchState.matchLines.lastIndex else it
                                        }
                                        vm.searchState = vm.searchState.copy(currentMatchIdx = prev)
                                        jumpToLine(vm.searchState.matchLines[prev])
                                    } else if (vm.identifierLines.isNotEmpty()) {
                                        vm.identifierIdx = (vm.identifierIdx - 1).let {
                                            if (it < 0) vm.identifierLines.lastIndex else it
                                        }
                                        jumpToLine(vm.identifierLines[vm.identifierIdx])
                                    }
                                }
                            ) {
                                Icon(Icons.Outlined.KeyboardArrowUp, contentDescription = "Previous", modifier = Modifier.size(20.dp))
                            }
                            IconButton(
                                modifier = Modifier.size(48.dp),
                                onClick = {
                                    if (isSearch) {
                                        val next = (vm.searchState.currentMatchIdx + 1) % vm.searchState.matchLines.size
                                        vm.searchState = vm.searchState.copy(currentMatchIdx = next)
                                        jumpToLine(vm.searchState.matchLines[next])
                                    } else if (vm.identifierLines.isNotEmpty()) {
                                        vm.identifierIdx = (vm.identifierIdx + 1) % vm.identifierLines.size
                                        jumpToLine(vm.identifierLines[vm.identifierIdx])
                                    }
                                }
                            ) {
                                Icon(Icons.Outlined.KeyboardArrowDown, contentDescription = "Next", modifier = Modifier.size(20.dp))
                            }
                            IconButton(
                                modifier = Modifier.size(48.dp),
                                onClick = {
                                    if (isSearch) vm.clearSearch() else vm.selectIdentifier(null)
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
                            treeInitialDir = vm.currentPath.parent ?: VPath.ROOT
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
                                if (isAutoScrolling) {
                                    isAutoScrolling = false
                                } else {
                                    isAutoScrolling = true
                                    if (settings.autoLockOnAutoScroll) {
                                        isTouchLocked = true
                                    }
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

        if (isTouchLocked) {
            TouchLockOverlay(onUnlock = { isTouchLocked = false })
        }
    }

    // Bottom sheets & dialogs
    // Folder read-counts need the project-wide file list
    LaunchedEffect(showTreeSheet) {
        if (showTreeSheet) vm.loadAllProjectFilesIfNeeded(settings.showIgnoredFiles)
    }

    if (showTreeSheet) {
        FileTreeSheet(
            fs = fs,
            projectName = root.displayName,
            currentFilePath = vm.currentPath,
            initialDir = treeInitialDir,
            showIgnoredFiles = settings.showIgnoredFiles,
            gitIgnoreMatcher = vm.gitIgnoreMatcher,
            readPaths = readPaths,
            allFiles = vm.allProjectFiles,
            onSetRead = { paths, read ->
                scope.launch { repository.setFilesRead(root.rootId, paths.map { it.value }, read) }
            },
            onResetAllRead = { scope.launch { repository.resetReadMarks(root.rootId) } },
            onToggleShowIgnored = { show ->
                scope.launch { repository.settings.setShowIgnoredFiles(show) }
            },
            onSelectFile = { navigateTo(it) },
            onOpenFuzzyFinder = {
                showFuzzyFinder = true
                vm.loadAllProjectFilesIfNeeded(settings.showIgnoredFiles)
            },
            onDismiss = { showTreeSheet = false }
        )
    }

    if (showQuickSwitcher) {
        QuickSwitcherSheet(
            recentFiles = recentsForRoot,
            siblingFiles = vm.siblingFiles,
            sameStemFiles = vm.sameStemFiles,
            currentFilePath = vm.currentPath,
            readPaths = readPaths,
            onSelectFile = { navigateTo(it) },
            onDismiss = { showQuickSwitcher = false }
        )
    }

    if (showFuzzyFinder) {
        FuzzyFinderSheet(
            allFiles = vm.allProjectFiles,
            readPaths = readPaths,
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
            searchState = vm.searchState,
            onSearch = { q, cs, ww ->
                vm.performSearch(q, cs, ww) { firstLine -> jumpToLine(firstLine) }
            },
            onNextMatch = {
                if (vm.searchState.matchLines.isNotEmpty()) {
                    val next = (vm.searchState.currentMatchIdx + 1) % vm.searchState.matchLines.size
                    vm.searchState = vm.searchState.copy(currentMatchIdx = next)
                    jumpToLine(vm.searchState.matchLines[next])
                }
            },
            onPrevMatch = {
                if (vm.searchState.matchLines.isNotEmpty()) {
                    val prev = (vm.searchState.currentMatchIdx - 1).let {
                        if (it < 0) vm.searchState.matchLines.lastIndex else it
                    }
                    vm.searchState = vm.searchState.copy(currentMatchIdx = prev)
                    jumpToLine(vm.searchState.matchLines[prev])
                }
            },
            onClear = { vm.clearSearch() },
            onDismiss = { showFindSheet = false }
        )
    }

    if (showBookmarksSheet) {
        BookmarksSheet(
            bookmarks = bookmarksForRoot.sortedByDescending { it.relativePath == vm.currentPath.value },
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
                    repository.addBookmark(root.rootId, vm.currentPath.value, lineNum, label, snippet)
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
            isCurrentFileRead = vm.currentPath.value in readPaths,
            onToggleCurrentFileRead = {
                val path = vm.currentPath.value
                scope.launch { repository.setFilesRead(root.rootId, listOf(path), path !in readPaths) }
            },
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
                vm.overrideLanguage(lang)
            },
            onFoldAllToSignatures = {
                vm.foldedLines = readyFile.foldRegions.map { it.startLine }.toSet()
            },
            onUnfoldAll = {
                vm.foldedLines = emptySet()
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
                                    vm.overrideLanguage(lang)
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
    visibleLineMap: VisibleLineMap,
    lineCache: Map<Int, TextLine>,
    spansByLine: Map<Int, List<TokenSpan>>,
    expandedLongLines: Map<Int, TextLine>,
    foldMap: Map<Int, FoldRegion>,
    foldedLines: Set<Int>,
    bookmarkedLines: Set<Int>,
    activeLine: Int,
    selectedIdentifier: String?,
    searchState: SearchQueryState,
    settings: ReaderSettings,
    effectiveCodeFontSp: Float,
    codeTextStyle: TextStyle,
    measuredCharWidthPx: Float,
    palette: ReaderPalette,
    listState: LazyListState,
    onToggleFold: (Int) -> Unit,
    onExpandLongLine: (Int) -> Unit,
    onLongPressLineNumber: (Int, String) -> Unit,
    onTapIdentifier: (String) -> Unit,
    onTapEmpty: () -> Unit,
    modifier: Modifier = Modifier
) {
    val density = LocalDensity.current
    val textMeasurer = rememberTextMeasurer()
    val lineDigits = remember(doc.lineCount) { doc.lineCount.coerceAtLeast(1).toString().length.coerceAtLeast(2) }
    val gutterTextStyle = remember(codeTextStyle, effectiveCodeFontSp) {
        codeTextStyle.copy(fontSize = (effectiveCodeFontSp - 2f).coerceAtLeast(9f).sp)
    }
    val gutterWidth: Dp = remember(settings.showLineNumbers, lineDigits, gutterTextStyle, density) {
        if (settings.showLineNumbers) {
            val sampleNum = "9".repeat(lineDigits)
            val numWidthPx = textMeasurer.measure(sampleNum, gutterTextStyle).size.width
            with(density) { numWidthPx.toDp() } + 8.dp + GUTTER_FOLD_SLOT + 16.dp
        } else {
            16.dp
        }
    }

    var horizontalOffsetPx by remember(doc) { mutableFloatStateOf(0f) }
    var codeAreaWidthPx by remember { mutableIntStateOf(1) }
    var maxContentWidthPx by remember(doc, measuredCharWidthPx) {
        val estChars = minOf(doc.lineIndex.maxLineBytes, TextDocument.MAX_DISPLAY_LINE_CHARS).coerceAtLeast(1)
        mutableFloatStateOf(estChars * measuredCharWidthPx + 48f)
    }

    LaunchedEffect(settings.softWrap) {
        if (settings.softWrap) {
            horizontalOffsetPx = 0f
        }
    }

    val horizontalScrollState = rememberScrollableState { delta ->
        val maxScroll = (maxContentWidthPx - codeAreaWidthPx).coerceAtLeast(0f)
        val prev = horizontalOffsetPx
        val next = (prev - delta).coerceIn(0f, maxScroll)
        horizontalOffsetPx = next
        prev - next
    }

    val identRegex = remember(selectedIdentifier) {
        selectedIdentifier?.let { buildWholeWordRegex(it, caseSensitive = true) }
    }
    val searchRegex = remember(searchState.query, searchState.caseSensitive, searchState.wholeWord) {
        if (searchState.query.isEmpty()) null
        else if (searchState.wholeWord) buildWholeWordRegex(searchState.query, searchState.caseSensitive)
        else {
            val opts = if (searchState.caseSensitive) emptySet() else setOf(RegexOption.IGNORE_CASE)
            Regex(Regex.escape(searchState.query), opts)
        }
    }

    val scrollContainerModifier = if (!settings.softWrap) {
        modifier.scrollable(
            orientation = Orientation.Horizontal,
            state = horizontalScrollState
        )
    } else {
        modifier
    }

    SelectionContainer(modifier = scrollContainerModifier) {
        LazyColumn(
            state = listState,
            modifier = Modifier.fillMaxSize(),
            contentPadding = PaddingValues(top = 6.dp, bottom = 96.dp, end = 6.dp)
        ) {
            items(
                count = visibleLineMap.size,
                key = { idx -> visibleLineMap.lineAt(idx) }
            ) { idx ->
                val lineNum = visibleLineMap.lineAt(idx)
                val cachedLine = expandedLongLines[lineNum] ?: lineCache[lineNum]
                var fallbackLine by remember(doc, lineNum) { mutableStateOf<TextLine?>(null) }
                LaunchedEffect(doc, lineNum, cachedLine) {
                    if (cachedLine == null && fallbackLine == null) {
                        fallbackLine = withContext(Dispatchers.IO) { doc.readLine(lineNum) }
                    }
                }

                val loaded = cachedLine ?: fallbackLine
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
                    measuredCharWidthPx,
                    palette
                ) {
                    val indentChars = expanded.leadingEnd.coerceAtMost(24)
                    val indentPx = indentChars * measuredCharWidthPx
                    val indentSp = with(density) { indentPx.toSp() }
                    buildAnnotatedString {
                        if (settings.softWrap && indentChars > 0) {
                            pushStyle(
                                ParagraphStyle(
                                    textIndent = TextIndent(
                                        firstLine = 0.sp,
                                        restLine = indentSp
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
                    // Gutter excluded from text selection
                    DisableSelection {
                        Row(
                            modifier = Modifier
                                .width(gutterWidth)
                                .background(if (isActive) palette.gutterActiveLineBg else palette.gutterBackground)
                                .drawBehind {
                                    // Bookmark dot is drawn in the gutter's left margin so it never shifts the number
                                    if (isBookmarked) {
                                        drawCircle(
                                            color = palette.accent,
                                            radius = 3.dp.toPx(),
                                            center = Offset(7.dp.toPx(), size.height / 2f)
                                        )
                                    }
                                }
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
                            if (settings.showLineNumbers) {
                                Text(
                                    text = (lineNum + 1).toString(),
                                    style = gutterTextStyle.copy(
                                        color = if (isActive) palette.text else palette.gutterText
                                    ),
                                    maxLines = 1
                                )
                            }
                            if (isFoldStart) {
                                Icon(
                                    imageVector = if (isFolded) Icons.Outlined.ChevronRight else Icons.Outlined.ExpandMore,
                                    contentDescription = if (isFolded) "Expand fold" else "Collapse fold",
                                    tint = palette.gutterText,
                                    modifier = Modifier.size(GUTTER_FOLD_SLOT)
                                )
                            } else if (settings.showLineNumbers) {
                                // Reserve the chevron slot so numbers align on every line
                                Spacer(Modifier.size(GUTTER_FOLD_SLOT))
                            }
                        }
                    }

                    // Fixed 1dp gutter divider outside the horizontally shifted code area
                    var layoutResult by remember { mutableStateOf<TextLayoutResult?>(null) }

                    Box(
                        modifier = Modifier
                            .weight(1f)
                            .onSizeChanged { codeAreaWidthPx = it.width.coerceAtLeast(1) }
                            .drawBehind {
                                drawLine(
                                    color = palette.borderSubtle,
                                    start = Offset(0f, 0f),
                                    end = Offset(0f, size.height),
                                    strokeWidth = 1.dp.toPx()
                                )
                            }
                            .clipToBounds()
                    ) {
                        Column(
                            modifier = Modifier
                                .fillMaxWidth()
                                .graphicsLayer {
                                    translationX = if (!settings.softWrap) -horizontalOffsetPx else 0f
                                }
                                .padding(start = 6.dp)
                                .drawBehind {
                                    if (settings.showIndentGuides && indentCols > 0) {
                                        val stepPx = settings.tabWidth * measuredCharWidthPx
                                        for (lvl in 1..indentCols) {
                                            val x = lvl * stepPx
                                            drawLine(
                                                color = palette.indentGuide,
                                                start = Offset(x, 0f),
                                                end = Offset(x, size.height),
                                                strokeWidth = 1f
                                            )
                                        }
                                    }
                                }
                        ) {
                            val textMeasureModifier = if (!settings.softWrap) {
                                Modifier.layout { measurable, constraints ->
                                    val placeable = measurable.measure(
                                        constraints.copy(minWidth = 0, maxWidth = Constraints.Infinity)
                                    )
                                    layout(constraints.maxWidth, placeable.height) {
                                        placeable.placeRelative(0, 0)
                                    }
                                }
                            } else {
                                Modifier.fillMaxWidth()
                            }

                            Text(
                                text = annotated,
                                style = codeTextStyle,
                                softWrap = settings.softWrap,
                                onTextLayout = { res ->
                                    layoutResult = res
                                    if (!settings.softWrap) {
                                        val needed = res.size.width.toFloat() + 48f
                                        if (needed > maxContentWidthPx) {
                                            maxContentWidthPx = needed
                                        }
                                    }
                                },
                                modifier = textMeasureModifier.pointerInput(displayText) {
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
}

@Composable
private fun MinimapScrollbar(
    visibleLineMap: VisibleLineMap,
    activeLine: Int,
    outlineLines: List<Int>,
    occurrenceLines: List<Int>,
    searchLines: List<Int>,
    bookmarkLines: List<Int>,
    palette: ReaderPalette,
    onTapToLine: (Int) -> Unit,
    onDragToLine: (Int) -> Unit,
    modifier: Modifier = Modifier
) {
    val visCount = visibleLineMap.size
    if (visCount <= 0) return
    var heightPx by remember { mutableIntStateOf(1) }

    Canvas(
        modifier = modifier
            .onSizeChanged { heightPx = it.height.coerceAtLeast(1) }
            .pointerInput(visibleLineMap, heightPx) {
                detectTapGestures { offset ->
                    val frac = (offset.y / heightPx.toFloat()).coerceIn(0f, 1f)
                    val visIdx = (frac * (visCount - 1)).roundToInt()
                    onTapToLine(visibleLineMap.lineAt(visIdx))
                }
            }
            .pointerInput(visibleLineMap, heightPx) {
                detectDragGestures { change, _ ->
                    change.consume()
                    val frac = (change.position.y / heightPx.toFloat()).coerceIn(0f, 1f)
                    val visIdx = (frac * (visCount - 1)).roundToInt()
                    onDragToLine(visibleLineMap.lineAt(visIdx))
                }
            }
    ) {
        val h = size.height
        val w = size.width
        val denom = (visCount - 1).coerceAtLeast(1).toFloat()

        // Outline ticks
        outlineLines.forEach { ln ->
            val y = (visibleLineMap.visibleIndexForLine(ln) / denom) * h
            drawRect(palette.textMuted.copy(alpha = 0.45f), Offset(2f, y), Size(w - 4f, 2f))
        }
        // Bookmark ticks
        bookmarkLines.forEach { ln ->
            val y = (visibleLineMap.visibleIndexForLine(ln) / denom) * h
            drawRect(palette.accent, Offset(1f, y), Size(w - 2f, 3f))
        }
        // Occurrence ticks
        occurrenceLines.forEach { ln ->
            val y = (visibleLineMap.visibleIndexForLine(ln) / denom) * h
            drawRect(palette.occurrenceHighlight.copy(alpha = 0.9f), Offset(0f, y), Size(w, 3f))
        }
        // Search ticks
        searchLines.forEach { ln ->
            val y = (visibleLineMap.visibleIndexForLine(ln) / denom) * h
            drawRect(palette.searchMatchHighlight.copy(alpha = 0.95f), Offset(0f, y), Size(w, 3f))
        }
        // Active thumb indicator
        val activeVisIdx = visibleLineMap.visibleIndexForLine(activeLine)
        val thumbY = (activeVisIdx / denom) * h
        drawRect(palette.accent, Offset(0f, (thumbY - 6f).coerceAtLeast(0f)), Size(w, 12f))
    }
}

@Composable
private fun ImageFileViewer(
    fs: VirtualFs,
    path: VPath,
    palette: ReaderPalette,
    modifier: Modifier = Modifier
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
        modifier = modifier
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
    palette: ReaderPalette,
    modifier: Modifier = Modifier
) {
    Box(
        modifier = modifier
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
