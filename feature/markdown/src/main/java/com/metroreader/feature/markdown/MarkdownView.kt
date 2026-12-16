package com.metroreader.feature.markdown

import android.graphics.BitmapFactory
import android.webkit.WebView
import androidx.compose.foundation.Image
import androidx.compose.foundation.ScrollState
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyListState
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.ClickableText
import androidx.compose.foundation.text.selection.SelectionContainer
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.CheckBox
import androidx.compose.material.icons.outlined.CheckBoxOutlineBlank
import androidx.compose.material.icons.outlined.ContentCopy
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.produceState
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalClipboardManager
import androidx.compose.ui.text.AnnotatedString
import androidx.compose.ui.text.SpanStyle
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.buildAnnotatedString
import androidx.compose.ui.text.font.FontStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextDecoration
import androidx.compose.ui.text.withStyle
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.viewinterop.AndroidView
import com.metroreader.core.design.CodeFontFamily
import com.metroreader.core.design.LocalReaderPalette
import com.metroreader.core.design.ReaderPalette
import com.metroreader.core.highlight.Language
import com.metroreader.core.highlight.LanguageDetector
import com.metroreader.core.highlight.LexerState
import com.metroreader.core.highlight.LexerRegistry
import com.metroreader.core.vfs.VPath
import com.metroreader.core.vfs.VirtualFs
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext

@Composable
fun MarkdownView(
    markdownText: String,
    fs: VirtualFs?,
    currentDir: VPath,
    fontSizeSp: Float,
    listState: LazyListState = rememberLazyListState(),
    parsedBlocks: List<MdBlock>? = null,
    contentPadding: PaddingValues = PaddingValues(horizontal = 16.dp, vertical = 14.dp),
    onOpenRelativeLink: (VPath) -> Unit,
    modifier: Modifier = Modifier
) {
    val palette = LocalReaderPalette.current
    val clipboard = LocalClipboardManager.current
    val blocksState by produceState<List<MdBlock>?>(
        initialValue = parsedBlocks,
        key1 = markdownText,
        key2 = parsedBlocks
    ) {
        value = parsedBlocks ?: withContext(Dispatchers.Default) {
            MarkdownParser.parse(markdownText)
        }
    }
    val blocks = blocksState
    val blockHScroll = remember(markdownText) { mutableMapOf<Int, Int>() }
    var externalLinkDialogUrl by remember { mutableStateOf<String?>(null) }

    val handleLinkClick: (String) -> Unit = { url ->
        val isExternal = url.startsWith("http://", ignoreCase = true) ||
            url.startsWith("https://", ignoreCase = true) ||
            url.startsWith("mailto:", ignoreCase = true)
        if (isExternal) {
            externalLinkDialogUrl = url
        } else {
            val clean = url.substringBefore('#')
            if (clean.isNotEmpty()) {
                VPath.resolveLink(currentDir, clean)?.let(onOpenRelativeLink)
            }
        }
    }

    if (blocks == null) {
        Box(
            modifier = modifier
                .fillMaxSize()
                .background(palette.background),
            contentAlignment = Alignment.Center
        ) {
            CircularProgressIndicator(color = palette.accent)
        }
    } else {
        SelectionContainer {
            LazyColumn(
                state = listState,
                modifier = modifier
                    .fillMaxSize()
                    .background(palette.background),
                contentPadding = contentPadding,
                verticalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                itemsIndexed(blocks) { idx, block ->
                    val needsHScroll = block is MdBlock.CodeBlock || block is MdBlock.Table
                    val hScrollState = if (needsHScroll) {
                        remember(idx, markdownText) { ScrollState(blockHScroll[idx] ?: 0) }.also { state ->
                            DisposableEffect(idx, markdownText, state) {
                                onDispose { blockHScroll[idx] = state.value }
                            }
                        }
                    } else null
                    MarkdownBlockItem(
                        block = block,
                        fs = fs,
                        currentDir = currentDir,
                        fontSizeSp = fontSizeSp,
                        palette = palette,
                        hScrollState = hScrollState,
                        onLinkClick = handleLinkClick
                    )
                }
                item { Spacer(modifier = Modifier.height(72.dp)) }
            }
        }
    }

    externalLinkDialogUrl?.let { url ->
        AlertDialog(
            onDismissRequest = { externalLinkDialogUrl = null },
            title = { Text("External Link") },
            text = {
                Text(
                    text = url,
                    style = MaterialTheme.typography.bodyMedium,
                    color = palette.text
                )
            },
            confirmButton = {
                TextButton(onClick = {
                    clipboard.setText(AnnotatedString(url))
                    externalLinkDialogUrl = null
                }) {
                    Icon(Icons.Outlined.ContentCopy, contentDescription = null, modifier = Modifier.size(18.dp))
                    Spacer(Modifier.width(6.dp))
                    Text("Copy URL")
                }
            },
            dismissButton = {
                TextButton(onClick = { externalLinkDialogUrl = null }) {
                    Text("Close")
                }
            }
        )
    }
}

@Composable
private fun MarkdownBlockItem(
    block: MdBlock,
    fs: VirtualFs?,
    currentDir: VPath,
    fontSizeSp: Float,
    palette: ReaderPalette,
    hScrollState: ScrollState?,
    onLinkClick: (String) -> Unit
) {
    when (block) {
        is MdBlock.Heading -> {
            val size = when (block.level) {
                1 -> (fontSizeSp + 8f).sp
                2 -> (fontSizeSp + 5f).sp
                3 -> (fontSizeSp + 3f).sp
                4 -> (fontSizeSp + 1.5f).sp
                else -> fontSizeSp.sp
            }
            Column {
                InlineText(
                    inlines = block.inlines,
                    baseStyle = TextStyle(
                        color = palette.text,
                        fontSize = size,
                        fontWeight = FontWeight.Bold,
                        lineHeight = size * 1.3f
                    ),
                    palette = palette,
                    onLinkClick = onLinkClick
                )
                if (block.level <= 2) {
                    Spacer(Modifier.height(4.dp))
                    HorizontalDivider(color = palette.surfaceElevated)
                }
            }
        }

        is MdBlock.Paragraph -> {
            InlineText(
                inlines = block.inlines,
                baseStyle = TextStyle(
                    color = palette.text,
                    fontSize = fontSizeSp.sp,
                    lineHeight = (fontSizeSp * 1.5f).sp
                ),
                palette = palette,
                onLinkClick = onLinkClick
            )
        }

        is MdBlock.CodeBlock -> {
            val lang = remember(block.language) {
                block.language?.let { langId ->
                    Language.entries.firstOrNull {
                        it.id.equals(langId, ignoreCase = true) ||
                            it.displayName.equals(langId, ignoreCase = true)
                    } ?: LanguageDetector.detect("file.$langId")
                } ?: Language.PLAIN
            }
            val highlighted = remember(block.code, lang, palette) {
                highlightCodeBlock(block.code, lang, palette)
            }
            Surface(
                shape = RoundedCornerShape(8.dp),
                color = palette.surface,
                modifier = Modifier
                    .fillMaxWidth()
                    .border(1.dp, palette.surfaceElevated, RoundedCornerShape(8.dp))
            ) {
                Box(
                    modifier = Modifier
                        .horizontalScroll(hScrollState ?: rememberScrollState())
                        .padding(12.dp)
                ) {
                    Text(
                        text = highlighted,
                        fontFamily = CodeFontFamily,
                        fontSize = (fontSizeSp - 1f).coerceAtLeast(10f).sp,
                        lineHeight = ((fontSizeSp - 1f).coerceAtLeast(10f) * 1.4f).sp,
                        color = palette.text
                    )
                }
            }
        }

        is MdBlock.BulletList -> {
            Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                block.items.forEach { item ->
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(start = (item.indentLevel * 16).dp),
                        verticalAlignment = Alignment.Top
                    ) {
                        when {
                            item.checked != null -> {
                                Icon(
                                    imageVector = if (item.checked) Icons.Outlined.CheckBox else Icons.Outlined.CheckBoxOutlineBlank,
                                    contentDescription = if (item.checked) "Checked" else "Unchecked",
                                    tint = if (item.checked) palette.accent else palette.textMuted,
                                    modifier = Modifier
                                        .padding(top = 2.dp, end = 8.dp)
                                        .size(18.dp)
                                )
                            }
                            item.orderedIndex != null -> {
                                Text(
                                    text = "${item.orderedIndex}.",
                                    color = palette.textMuted,
                                    fontSize = fontSizeSp.sp,
                                    modifier = Modifier.padding(end = 8.dp)
                                )
                            }
                            else -> {
                                Text(
                                    text = "•",
                                    color = palette.accent,
                                    fontSize = fontSizeSp.sp,
                                    fontWeight = FontWeight.Bold,
                                    modifier = Modifier.padding(start = 4.dp, end = 8.dp)
                                )
                            }
                        }
                        InlineText(
                            inlines = item.inlines,
                            baseStyle = TextStyle(
                                color = palette.text,
                                fontSize = fontSizeSp.sp,
                                lineHeight = (fontSizeSp * 1.45f).sp
                            ),
                            palette = palette,
                            onLinkClick = onLinkClick,
                            modifier = Modifier.weight(1f)
                        )
                    }
                }
            }
        }

        is MdBlock.BlockQuote -> {
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .clip(RoundedCornerShape(4.dp))
                    .background(palette.surface)
                    .padding(vertical = 8.dp, horizontal = 10.dp)
            ) {
                Box(
                    modifier = Modifier
                        .width(3.dp)
                        .height(20.dp)
                        .background(palette.accent)
                )
                Spacer(Modifier.width(10.dp))
                InlineText(
                    inlines = block.inlines,
                    baseStyle = TextStyle(
                        color = palette.textMuted,
                        fontSize = fontSizeSp.sp,
                        fontStyle = FontStyle.Italic,
                        lineHeight = (fontSizeSp * 1.45f).sp
                    ),
                    palette = palette,
                    onLinkClick = onLinkClick
                )
            }
        }

        is MdBlock.Table -> {
            Surface(
                shape = RoundedCornerShape(6.dp),
                color = palette.surface,
                modifier = Modifier
                    .fillMaxWidth()
                    .border(1.dp, palette.surfaceElevated, RoundedCornerShape(6.dp))
                    .horizontalScroll(hScrollState ?: rememberScrollState())
            ) {
                Column(modifier = Modifier.padding(8.dp)) {
                    Row(horizontalArrangement = Arrangement.spacedBy(16.dp)) {
                        block.headers.forEach { cell ->
                            InlineText(
                                inlines = cell,
                                baseStyle = TextStyle(
                                    color = palette.text,
                                    fontSize = (fontSizeSp - 0.5f).sp,
                                    fontWeight = FontWeight.Bold
                                ),
                                palette = palette,
                                onLinkClick = onLinkClick,
                                modifier = Modifier.width(120.dp)
                            )
                        }
                    }
                    HorizontalDivider(
                        color = palette.surfaceElevated,
                        modifier = Modifier.padding(vertical = 6.dp)
                    )
                    block.rows.forEach { row ->
                        Row(
                            horizontalArrangement = Arrangement.spacedBy(16.dp),
                            modifier = Modifier.padding(vertical = 3.dp)
                        ) {
                            row.forEach { cell ->
                                InlineText(
                                    inlines = cell,
                                    baseStyle = TextStyle(
                                        color = palette.text,
                                        fontSize = (fontSizeSp - 0.5f).sp
                                    ),
                                    palette = palette,
                                    onLinkClick = onLinkClick,
                                    modifier = Modifier.width(120.dp)
                                )
                            }
                        }
                    }
                }
            }
        }

        is MdBlock.HorizontalRule -> {
            HorizontalDivider(
                color = palette.surfaceElevated,
                modifier = Modifier.padding(vertical = 4.dp)
            )
        }

        is MdBlock.Image -> {
            MarkdownImage(
                alt = block.alt,
                url = block.url,
                fs = fs,
                currentDir = currentDir,
                palette = palette
            )
        }
    }
}

@Composable
private fun MarkdownImage(
    alt: String,
    url: String,
    fs: VirtualFs?,
    currentDir: VPath,
    palette: ReaderPalette
) {
    val isSvg = remember(url) { url.substringBefore('?').endsWith(".svg", ignoreCase = true) }
    var bitmap by remember(url, fs, currentDir) { mutableStateOf<ImageBitmap?>(null) }
    var svgContent by remember(url, fs, currentDir) { mutableStateOf<String?>(null) }

    LaunchedEffect(url, fs, currentDir, isSvg) {
        if (fs == null || url.startsWith("http://", true) || url.startsWith("https://", true)) {
            return@LaunchedEffect
        }
        if (isSvg) {
            svgContent = withContext(Dispatchers.IO) {
                runCatching {
                    val target = VPath.resolveLink(currentDir, url) ?: return@runCatching null
                    fs.open(target).use { source ->
                        source.openStream().use { stream ->
                            val bytes = stream.readBytes()
                            if (bytes.size <= 2 * 1024 * 1024) bytes.toString(Charsets.UTF_8) else null
                        }
                    }
                }.getOrNull()
            }
        } else {
            bitmap = withContext(Dispatchers.IO) {
                runCatching {
                    val target = VPath.resolveLink(currentDir, url) ?: return@runCatching null
                    fs.open(target).use { source ->
                        source.openStream().use { stream ->
                            BitmapFactory.decodeStream(stream)?.asImageBitmap()
                        }
                    }
                }.getOrNull()
            }
        }
    }

    val bmp = bitmap
    val svg = svgContent
    if (svg != null) {
        AndroidView(
            factory = { ctx ->
                WebView(ctx).apply {
                    settings.javaScriptEnabled = false
                    settings.allowFileAccess = false
                    settings.allowContentAccess = false
                    settings.blockNetworkLoads = true
                    setBackgroundColor(android.graphics.Color.TRANSPARENT)
                }
            },
            update = { webView ->
                val html = """
                    <!DOCTYPE html><html><head><meta name="viewport" content="width=device-width,initial-scale=1"/>
                    <style>html,body{margin:0;padding:0;background:transparent;}svg{max-width:100%;height:auto;display:block;}</style>
                    </head><body>$svg</body></html>
                """.trimIndent()
                webView.loadDataWithBaseURL(null, html, "text/html", "UTF-8", null)
            },
            modifier = Modifier
                .fillMaxWidth()
                .height(220.dp)
                .clip(RoundedCornerShape(8.dp))
        )
    } else if (bmp != null) {
        Image(
            bitmap = bmp,
            contentDescription = alt.ifEmpty { url },
            contentScale = ContentScale.Fit,
            modifier = Modifier
                .fillMaxWidth()
                .clip(RoundedCornerShape(8.dp))
        )
    } else {
        Surface(
            color = palette.surface,
            shape = RoundedCornerShape(6.dp),
            modifier = Modifier.fillMaxWidth()
        ) {
            Text(
                text = "[Image: ${alt.ifEmpty { url }}]",
                color = palette.textMuted,
                style = MaterialTheme.typography.bodySmall,
                modifier = Modifier.padding(10.dp)
            )
        }
    }
}

@Suppress("DEPRECATION")
@Composable
private fun InlineText(
    inlines: List<MdInline>,
    baseStyle: TextStyle,
    palette: ReaderPalette,
    onLinkClick: (String) -> Unit,
    modifier: Modifier = Modifier
) {
    val annotated = remember(inlines, palette) {
        buildAnnotatedString {
            fun appendInlines(list: List<MdInline>) {
                list.forEach { item ->
                    when (item) {
                        is MdInline.Plain -> append(item.text)
                        is MdInline.Bold -> withStyle(SpanStyle(fontWeight = FontWeight.Bold)) {
                            appendInlines(item.children)
                        }
                        is MdInline.Italic -> withStyle(SpanStyle(fontStyle = FontStyle.Italic)) {
                            appendInlines(item.children)
                        }
                        is MdInline.Code -> withStyle(
                            SpanStyle(
                                fontFamily = CodeFontFamily,
                                background = palette.surfaceElevated,
                                color = palette.accent
                            )
                        ) {
                            append(" ${item.text} ")
                        }
                        is MdInline.Link -> {
                            pushStringAnnotation(tag = "URL", annotation = item.url)
                            withStyle(
                                SpanStyle(
                                    color = palette.accent,
                                    textDecoration = TextDecoration.Underline
                                )
                            ) {
                                append(item.text)
                            }
                            pop()
                        }
                        is MdInline.ImageBadge -> {
                            pushStringAnnotation(tag = "URL", annotation = item.url)
                            withStyle(
                                SpanStyle(
                                    color = palette.accent,
                                    background = palette.surfaceElevated,
                                    fontWeight = FontWeight.Medium
                                )
                            ) {
                                append(" [${item.alt}] ")
                            }
                            pop()
                        }
                    }
                }
            }
            appendInlines(inlines)
        }
    }

    ClickableText(
        text = annotated,
        style = baseStyle,
        modifier = modifier,
        onClick = { offset ->
            annotated.getStringAnnotations("URL", offset, offset)
                .firstOrNull()
                ?.let { onLinkClick(it.item) }
        }
    )
}

private fun highlightCodeBlock(code: String, language: Language, palette: ReaderPalette): AnnotatedString {
    val lexer = LexerRegistry.forLanguage(language)
    val lines = code.split('\n')
    return buildAnnotatedString {
        var state = LexerState.INITIAL
        lines.forEachIndexed { idx, line ->
            val lexed = lexer.lexLine(line, state)
            state = lexed.endState
            val baseStart = length
            append(line)
            lexed.spans.forEach { span ->
                val s = span.start.coerceIn(0, line.length)
                val e = span.end.coerceIn(s, line.length)
                if (e > s) {
                    addStyle(palette.styleFor(span.type), baseStart + s, baseStart + e)
                }
            }
            if (idx < lines.lastIndex) append('\n')
        }
    }
}
