package com.metroreader.feature.markdown

sealed interface MdInline {
    data class Plain(val text: String) : MdInline
    data class Bold(val children: List<MdInline>) : MdInline
    data class Italic(val children: List<MdInline>) : MdInline
    data class Code(val text: String) : MdInline
    data class Link(val text: String, val url: String) : MdInline
    data class ImageBadge(val alt: String, val url: String) : MdInline
}

data class MdListItem(
    val inlines: List<MdInline>,
    val orderedIndex: Int? = null,
    val checked: Boolean? = null,
    val indentLevel: Int = 0
)

sealed interface MdBlock {
    val sourceLine: Int

    data class Heading(val level: Int, val inlines: List<MdInline>, override val sourceLine: Int = 0) : MdBlock
    data class Paragraph(val inlines: List<MdInline>, override val sourceLine: Int = 0) : MdBlock
    data class CodeBlock(val language: String?, val code: String, override val sourceLine: Int = 0) : MdBlock
    data class BulletList(val items: List<MdListItem>, override val sourceLine: Int = 0) : MdBlock
    data class BlockQuote(val inlines: List<MdInline>, override val sourceLine: Int = 0) : MdBlock
    data class Table(
        val headers: List<List<MdInline>>,
        val rows: List<List<List<MdInline>>>,
        override val sourceLine: Int = 0
    ) : MdBlock
    data class HorizontalRule(override val sourceLine: Int = 0) : MdBlock
    data class Image(val alt: String, val url: String, override val sourceLine: Int = 0) : MdBlock
}

object MarkdownParser {
    private val headingRegex = Regex("""^(#{1,6})\s+(.+?)\s*#*$""")
    private val hrRegex = Regex("""^\s*(?:[-*_]\s*){3,}$""")
    private val ulRegex = Regex("""^\s*[-*+]\s+(.*)$""")
    private val olRegex = Regex("""^\s*(\d+)\.\s+(.*)$""")
    private val taskRegex = Regex("""^\[( |x|X)\]\s+(.*)$""")
    private val imageLineRegex = Regex("""^!\[([^\]]*)\]\(([^)\s]+)(?:\s+"[^"]*")?\)\s*$""")

    fun parse(markdown: String): List<MdBlock> {
        val lines = markdown.replace("\r\n", "\n").replace('\r', '\n').split('\n')
        val blocks = ArrayList<MdBlock>()
        var i = 0

        while (i < lines.size) {
            val startLine = i
            val line = lines[i]
            val trimmed = line.trim()

            if (trimmed.isEmpty()) {
                i++
                continue
            }

            // Fenced code block
            if (trimmed.startsWith("```") || trimmed.startsWith("~~~")) {
                val fence = if (trimmed.startsWith("```")) "```" else "~~~"
                val lang = trimmed.removePrefix(fence).trim().ifEmpty { null }
                val codeLines = ArrayList<String>()
                i++
                while (i < lines.size && !lines[i].trim().startsWith(fence)) {
                    codeLines.add(lines[i])
                    i++
                }
                if (i < lines.size) i++
                blocks.add(MdBlock.CodeBlock(lang, codeLines.joinToString("\n"), sourceLine = startLine))
                continue
            }

            // Heading
            val headingMatch = headingRegex.matchEntire(trimmed)
            if (headingMatch != null) {
                val level = headingMatch.groupValues[1].length
                blocks.add(MdBlock.Heading(level, parseInlines(headingMatch.groupValues[2]), sourceLine = startLine))
                i++
                continue
            }

            // Horizontal rule
            if (hrRegex.matches(trimmed)) {
                blocks.add(MdBlock.HorizontalRule(sourceLine = startLine))
                i++
                continue
            }

            // Standalone image
            val imgMatch = imageLineRegex.matchEntire(trimmed)
            if (imgMatch != null) {
                blocks.add(MdBlock.Image(imgMatch.groupValues[1], imgMatch.groupValues[2], sourceLine = startLine))
                i++
                continue
            }

            // Blockquote
            if (trimmed.startsWith(">")) {
                val quoteLines = ArrayList<String>()
                while (i < lines.size && lines[i].trim().startsWith(">")) {
                    quoteLines.add(lines[i].trim().removePrefix(">").trimStart())
                    i++
                }
                blocks.add(MdBlock.BlockQuote(parseInlines(quoteLines.joinToString(" ")), sourceLine = startLine))
                continue
            }

            // Table (header | sep | rows)
            if (trimmed.contains('|') && i + 1 < lines.size && isTableSeparator(lines[i + 1])) {
                val headers = splitTableRow(trimmed).map { parseInlines(it) }
                i += 2
                val rows = ArrayList<List<List<MdInline>>>()
                while (i < lines.size && lines[i].trim().contains('|') && lines[i].trim().isNotEmpty()) {
                    rows.add(splitTableRow(lines[i].trim()).map { parseInlines(it) })
                    i++
                }
                blocks.add(MdBlock.Table(headers, rows, sourceLine = startLine))
                continue
            }

            // Unordered or ordered list
            if (ulRegex.matches(line) || olRegex.matches(line)) {
                val items = ArrayList<MdListItem>()
                while (i < lines.size) {
                    val cur = lines[i]
                    val ulMatch = ulRegex.matchEntire(cur)
                    val olMatch = olRegex.matchEntire(cur)
                    var indentSpaces = 0
                    for (ch in cur) {
                        if (ch == ' ') indentSpaces++
                        else if (ch == '\t') indentSpaces += 4
                        else break
                    }
                    val indentLevel = (indentSpaces / 2).coerceIn(0, 4)
                    if (ulMatch != null) {
                        val content = ulMatch.groupValues[1]
                        val task = taskRegex.matchEntire(content)
                        if (task != null) {
                            val checked = task.groupValues[1].equals("x", ignoreCase = true)
                            items.add(MdListItem(parseInlines(task.groupValues[2]), checked = checked, indentLevel = indentLevel))
                        } else {
                            items.add(MdListItem(parseInlines(content), indentLevel = indentLevel))
                        }
                        i++
                    } else if (olMatch != null) {
                        val idx = olMatch.groupValues[1].toIntOrNull() ?: 1
                        items.add(MdListItem(parseInlines(olMatch.groupValues[2]), orderedIndex = idx, indentLevel = indentLevel))
                        i++
                    } else {
                        break
                    }
                }
                blocks.add(MdBlock.BulletList(items, sourceLine = startLine))
                continue
            }

            // Paragraph
            val paraLines = ArrayList<String>()
            while (i < lines.size) {
                val cur = lines[i]
                val t = cur.trim()
                if (t.isEmpty() ||
                    t.startsWith("```") ||
                    t.startsWith("~~~") ||
                    t.startsWith(">") ||
                    headingRegex.matches(t) ||
                    hrRegex.matches(t) ||
                    ulRegex.matches(cur) ||
                    olRegex.matches(cur) ||
                    imageLineRegex.matches(t)
                ) {
                    break
                }
                paraLines.add(t)
                i++
            }
            if (paraLines.isNotEmpty()) {
                blocks.add(MdBlock.Paragraph(parseInlines(paraLines.joinToString(" ")), sourceLine = startLine))
            } else {
                i++
            }
        }
        return blocks
    }

    fun findBlockIndexForLine(blocks: List<MdBlock>, line: Int): Int {
        if (blocks.isEmpty()) return 0
        var low = 0
        var high = blocks.lastIndex
        var ans = 0
        while (low <= high) {
            val mid = (low + high) ushr 1
            if (blocks[mid].sourceLine <= line) {
                ans = mid
                low = mid + 1
            } else {
                high = mid - 1
            }
        }
        return ans
    }

    private fun isTableSeparator(line: String): Boolean {
        val t = line.trim().trim('|').trim()
        if (!t.contains('-')) return false
        return t.split('|').all { cell ->
            val c = cell.trim()
            c.isNotEmpty() && c.all { it == '-' || it == ':' }
        }
    }

    private fun splitTableRow(line: String): List<String> {
        var s = line.trim()
        if (s.startsWith("|")) s = s.drop(1)
        if (s.endsWith("|")) s = s.dropLast(1)
        return s.split('|').map { it.trim() }
    }

    fun parseInlines(text: String): List<MdInline> {
        val out = ArrayList<MdInline>()
        val sb = StringBuilder()
        var i = 0

        fun flushPlain() {
            if (sb.isNotEmpty()) {
                out.add(MdInline.Plain(sb.toString()))
                sb.setLength(0)
            }
        }

        while (i < text.length) {
            when {
                text[i] == '`' -> {
                    val close = text.indexOf('`', i + 1)
                    if (close > i) {
                        flushPlain()
                        out.add(MdInline.Code(text.substring(i + 1, close)))
                        i = close + 1
                    } else {
                        sb.append(text[i++])
                    }
                }
                text.startsWith("**", i) -> {
                    val close = text.indexOf("**", i + 2)
                    if (close > i + 1) {
                        flushPlain()
                        out.add(MdInline.Bold(parseInlines(text.substring(i + 2, close))))
                        i = close + 2
                    } else {
                        sb.append(text[i++])
                    }
                }
                text[i] == '*' || text[i] == '_' -> {
                    val delim = text[i]
                    val close = text.indexOf(delim, i + 1)
                    if (close > i + 1 && !text[i + 1].isWhitespace()) {
                        flushPlain()
                        out.add(MdInline.Italic(parseInlines(text.substring(i + 1, close))))
                        i = close + 1
                    } else {
                        sb.append(text[i++])
                    }
                }
                text[i] == '!' && i + 1 < text.length && text[i + 1] == '[' -> {
                    val closeBracket = text.indexOf(']', i + 2)
                    if (closeBracket > i + 1 && closeBracket + 1 < text.length && text[closeBracket + 1] == '(') {
                        val closeParen = text.indexOf(')', closeBracket + 2)
                        if (closeParen > closeBracket + 1) {
                            flushPlain()
                            val alt = text.substring(i + 2, closeBracket).ifBlank { "image" }
                            val url = text.substring(closeBracket + 2, closeParen).trim()
                            out.add(MdInline.ImageBadge(alt, url))
                            i = closeParen + 1
                            continue
                        }
                    }
                    sb.append(text[i++])
                }
                text[i] == '[' -> {
                    // Handle linked image badge: [![alt](img)](href)
                    if (text.startsWith("[![", i)) {
                        val imgCloseBracket = text.indexOf(']', i + 3)
                        if (imgCloseBracket > i + 2 && imgCloseBracket + 1 < text.length && text[imgCloseBracket + 1] == '(') {
                            val imgCloseParen = text.indexOf(')', imgCloseBracket + 2)
                            if (imgCloseParen > imgCloseBracket + 1 &&
                                imgCloseParen + 2 < text.length &&
                                text[imgCloseParen + 1] == ']' &&
                                text[imgCloseParen + 2] == '('
                            ) {
                                val linkCloseParen = text.indexOf(')', imgCloseParen + 3)
                                if (linkCloseParen > imgCloseParen + 2) {
                                    flushPlain()
                                    val alt = text.substring(i + 3, imgCloseBracket).ifBlank { "badge" }
                                    val href = text.substring(imgCloseParen + 3, linkCloseParen).trim()
                                    out.add(MdInline.Link(alt, href))
                                    i = linkCloseParen + 1
                                    continue
                                }
                            }
                        }
                    }
                    val closeBracket = text.indexOf(']', i + 1)
                    if (closeBracket > i && closeBracket + 1 < text.length && text[closeBracket + 1] == '(') {
                        val closeParen = text.indexOf(')', closeBracket + 2)
                        if (closeParen > closeBracket + 1) {
                            flushPlain()
                            val label = text.substring(i + 1, closeBracket)
                            val url = text.substring(closeBracket + 2, closeParen).trim()
                            out.add(MdInline.Link(label, url))
                            i = closeParen + 1
                            continue
                        }
                    }
                    sb.append(text[i++])
                }
                else -> sb.append(text[i++])
            }
        }
        flushPlain()
        return out
    }
}
