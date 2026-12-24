package com.tomato.miaoji.data

// Markdown 解析：按行切块，供阅读视图、大纲、标签和列表预览共用
sealed interface Md {
    val line: Int

    data class Heading(override val line: Int, val level: Int, val text: String) : Md

    data class Para(override val line: Int, val text: String, val center: Boolean = false) : Md

    data class Quote(override val line: Int, val text: String, val callout: String? = null) : Md

    data class Item(
        override val line: Int,
        val indent: Int,
        val ordered: Boolean,
        val number: Int,
        val task: Boolean,
        val done: Boolean,
        val text: String,
    ) : Md

    data class Code(override val line: Int, val lang: String, val text: String) : Md

    data class Table(
        override val line: Int,
        val head: List<String>,
        val align: List<Int>,
        val rows: List<List<String>>,
    ) : Md

    data class Rule(override val line: Int) : Md

    data class Image(override val line: Int, val alt: String, val src: String) : Md
}

data class OutlineEntry(val level: Int, val text: String, val line: Int)

object Markdown {
    private val heading = Regex("""^(#{1,6})\s+(.*)$""")
    private val item = Regex("""^(\s*)([-*+]|\d{1,3}[.)])\s+(\[[ xX]]\s*)?(.*)$""")
    private val rule = Regex("""^\s*([-*_])(\s*\1){2,}\s*$""")
    private val image = Regex("""^!\[([^\]]*)]\(([^)\s]+)\)\s*$""")
    private val tableSep = Regex("""^\s*\|?\s*:?-{2,}:?\s*(\|\s*:?-{2,}:?\s*)*\|?\s*$""")
    private val callout = Regex("""^\[!(\w+)]\s*(.*)$""")
    internal val tag =
        Regex("""(?:^|(?<=[\s，。、；：（(]))#([\p{L}\p{N}_/\-]{1,24})(?=$|[\s，。、；：）)!！?？,.])""")
    private val wiki = Regex("""\[\[([^\[\]|]{1,80})(?:\|([^\[\]]{1,80}))?]]""")
    private val inlineMarks = Regex("""(\*\*|__|~~|==|`)""")
    private val link = Regex("""!?\[([^\]]*)]\(([^)]*)\)""")

    fun parse(src: String): List<Md> {
        val lines = src.split('\n')
        val out = ArrayList<Md>()
        var i = 0
        val para = StringBuilder()
        var paraStart = -1
        fun flush() {
            if (paraStart >= 0)
                out +=
                    para.toString().trimEnd().let { p ->
                        Md.Para(paraStart, if (HtmlMd.hasTag(p)) HtmlMd.inline(p) else p)
                    }
            para.clear()
            paraStart = -1
        }
        while (i < lines.size) {
            val l = lines[i]
            val t = l.trimStart()
            when {
                t.startsWith("```") || t.startsWith("~~~") -> {
                    flush()
                    val fence = t.take(3)
                    val lang = t.drop(3).trim()
                    val start = i
                    val body = StringBuilder()
                    i++
                    while (i < lines.size && !lines[i].trimStart().startsWith(fence)) {
                        if (body.isNotEmpty()) body.append('\n')
                        body.append(lines[i])
                        i++
                    }
                    out += Md.Code(start, lang, body.toString())
                }
                l.isBlank() -> flush()
                // 夹在 Markdown 里的 HTML 块（到空行为止）
                HtmlMd.startsBlock(t) -> {
                    flush()
                    val start = i
                    val html = StringBuilder()
                    while (i < lines.size && lines[i].isNotBlank()) {
                        html.append(lines[i]).append('\n')
                        i++
                    }
                    i--
                    out += HtmlMd.blocks(start, html.toString())
                }
                heading.matches(t) -> {
                    flush()
                    val m = heading.matchEntire(t)!!
                    out +=
                        Md.Heading(i, m.groupValues[1].length, m.groupValues[2].trimEnd('#', ' '))
                }
                rule.matches(l) -> {
                    flush()
                    out += Md.Rule(i)
                }
                image.matches(t) -> {
                    flush()
                    val m = image.matchEntire(t)!!
                    out += Md.Image(i, m.groupValues[1], m.groupValues[2])
                }
                t.startsWith(">") -> {
                    flush()
                    val start = i
                    val q = ArrayList<String>()
                    while (i < lines.size && lines[i].trimStart().startsWith(">")) {
                        q += lines[i].trimStart().removePrefix(">").removePrefix(" ")
                        i++
                    }
                    i--
                    val first = callout.matchEntire(q.first())
                    if (first != null)
                        out +=
                            Md.Quote(
                                start,
                                (listOf(first.groupValues[2]) + q.drop(1))
                                    .joinToString("\n")
                                    .trim(),
                                first.groupValues[1].lowercase(),
                            )
                    else out += Md.Quote(start, q.joinToString("\n"))
                }
                t.startsWith("|") && i + 1 < lines.size && tableSep.matches(lines[i + 1]) -> {
                    flush()
                    val start = i
                    val head = cells(l)
                    val align =
                        cells(lines[i + 1]).map { c ->
                            val s = c.trim()
                            when {
                                s.startsWith(":") && s.endsWith(":") -> 1
                                s.endsWith(":") -> 2
                                else -> 0
                            }
                        }
                    i += 2
                    val rows = ArrayList<List<String>>()
                    while (i < lines.size && lines[i].trimStart().startsWith("|")) {
                        rows += cells(lines[i])
                        i++
                    }
                    i--
                    out += Md.Table(start, head, align, rows)
                }
                item.matches(l) -> {
                    flush()
                    val m = item.matchEntire(l)!!
                    val marker = m.groupValues[2]
                    val box = m.groupValues[3]
                    out +=
                        Md.Item(
                            line = i,
                            indent = m.groupValues[1].replace("\t", "    ").length / 2,
                            ordered = marker.first().isDigit(),
                            number = marker.trimEnd('.', ')').toIntOrNull() ?: 0,
                            task = box.isNotEmpty(),
                            done = box.contains('x', ignoreCase = true),
                            text =
                                m.groupValues[4].let {
                                    if (HtmlMd.hasTag(it)) HtmlMd.inline(it) else it
                                },
                        )
                }
                else -> {
                    if (paraStart < 0) paraStart = i else para.append('\n')
                    para.append(l)
                }
            }
            i++
        }
        flush()
        return out
    }

    private val taskLine = Regex("""^\s*(?:[-*+]|\d{1,3}[.)])\s+\[([ xX])]""")

    // 轻量统计清单项（总数, 已完成）：逐行扫描，跳过代码块和引用，与 parse 的识别规则一致
    fun countTasks(src: String): Pair<Int, Int> {
        if ('[' !in src) return 0 to 0
        var total = 0
        var done = 0
        var fence: String? = null
        for (l in src.lineSequence()) {
            val t = l.trimStart()
            if (fence != null) {
                if (t.startsWith(fence)) fence = null
                continue
            }
            if (t.startsWith("```") || t.startsWith("~~~")) {
                fence = t.take(3)
                continue
            }
            if (t.startsWith(">") || '[' !in t) continue
            val m = taskLine.find(l) ?: continue
            total++
            if (m.groupValues[1] != " ") done++
        }
        return total to done
    }

    // 预览只需开头：在约 limit 字处按行截断，交给 parse
    fun head(src: String, limit: Int = 1500): String {
        if (src.length <= limit) return src
        val cut = src.lastIndexOf('\n', limit)
        return src.substring(0, if (cut > 0) cut else limit)
    }

    private fun cells(l: String): List<String> =
        l.trim().removePrefix("|").removeSuffix("|").split('|').map { it.trim() }

    fun outline(src: String): List<OutlineEntry> =
        parse(src).filterIsInstance<Md.Heading>().map {
            OutlineEntry(it.level, strip(it.text), it.line)
        }

    fun tags(src: String): Set<String> {
        if ('#' !in src) return emptySet()
        return buildSet {
            forEachTagLine(src) { _, line -> tag.findAll(line).forEach { add(it.groupValues[1]) } }
        }
    }

    // 查找和批量改写共用同一套边界。代码用等长空格遮住，保留原文位置。
    private val inlineCode = Regex("""`+[^`]*`+""")

    internal inline fun forEachTagLine(src: String, visit: (Int, String) -> Unit) {
        var fence: String? = null
        var start = 0
        while (start < src.length) {
            val end = src.indexOf('\n', start).let { if (it < 0) src.length else it }
            val line = src.substring(start, end)
            val t = line.trimStart()
            val open = fence
            if (open != null) {
                if (t.startsWith(open)) fence = null
            } else if (t.startsWith("```") || t.startsWith("~~~")) {
                fence = t.take(3)
            } else if ('#' in line && !heading.matches(t)) {
                visit(
                    start,
                    if ('`' in line) inlineCode.replace(line) { " ".repeat(it.value.length) }
                    else line,
                )
            }
            start = end + 1
        }
    }

    /**
     * 去掉正文里与 tags 同名的标签（不分大小写），用于喵见详情：话题已在文末单独列出，正文不再重复。
     * 只剩标签的行整行去掉；代码块、行内代码和标题行里的 # 不动。
     */
    fun dropTags(src: String, tags: Collection<String>): String {
        if (tags.isEmpty() || '#' !in src) return src
        val want = tags.map { it.lowercase() }.toSet()
        val cuts = ArrayList<IntRange>()
        forEachTagLine(src) { start, line ->
            tag.findAll(line).forEach { m -> if (m.groupValues[1].lowercase() in want) cuts += (start + m.range.first)..(start + m.range.last) }
        }
        if (cuts.isEmpty()) return src
        val out = StringBuilder(src.length)
        var start = 0
        var ci = 0
        var first = true
        while (start <= src.length) {
            val end = src.indexOf('\n', start).let { if (it < 0) src.length else it }
            val line = StringBuilder()
            var touched = false
            var i = start
            while (i < end) {
                while (ci < cuts.size && cuts[ci].last < i) ci++
                if (ci < cuts.size && i in cuts[ci]) {
                    touched = true
                    i = cuts[ci].last + 1
                    continue
                }
                line.append(src[i])
                i++
            }
            val kept = if (touched) line.toString().replace(Regex("[ \t]{2,}"), " ").trimEnd() else line.toString()
            if (!(touched && kept.isBlank())) {
                if (!first) out.append('\n')
                out.append(kept)
                first = false
            }
            if (end >= src.length) break
            start = end + 1
        }
        return out.toString()
    }

    fun wikiLinks(src: String): List<String> =
        wiki.findAll(src).map { it.groupValues[1].trim() }.toList()

    // 去掉标记，只留可读文字，用于卡片预览、搜索、分享
    fun strip(s: String): String {
        var r = link.replace(s) { m -> if (m.value.startsWith("!")) "" else m.groupValues[1] }
        r = wiki.replace(r) { it.groupValues[2].ifBlank { it.groupValues[1] } }
        r = inlineMarks.replace(r, "")
        r = r.replace(Regex("""(?<![\w*])\*(?!\s)([^*\n]+?)\*(?!\w)"""), "$1")
        return r
    }

    fun plain(src: String): String =
        parse(src)
            .mapNotNull {
                when (it) {
                    is Md.Heading -> strip(it.text)
                    is Md.Para -> it.text.lines().joinToString("\n") { l -> strip(l) }
                    is Md.Quote -> strip(it.text)
                    is Md.Item ->
                        "  ".repeat(it.indent) +
                            (if (it.task) (if (it.done) "☑ " else "☐ ")
                            else if (it.ordered) "${it.number}. " else "• ") +
                            strip(it.text)
                    is Md.Code -> it.text
                    is Md.Table ->
                        (listOf(it.head) + it.rows).joinToString("\n") { r ->
                            r.joinToString("  ") { c -> strip(c) }
                        }
                    is Md.Rule -> null
                    is Md.Image -> null
                }
            }
            .joinToString("\n")
            .trim()

    fun readMinutes(words: Int) = (words / 400).coerceAtLeast(1)

    // 切换第 line 行的任务勾选状态
    fun toggleTask(src: String, line: Int): String {
        val lines = src.split('\n').toMutableList()
        val l = lines.getOrNull(line) ?: return src
        lines[line] =
            when {
                l.contains("[ ]") -> l.replaceFirst("[ ]", "[x]")
                l.contains("[x]") -> l.replaceFirst("[x]", "[ ]")
                l.contains("[X]") -> l.replaceFirst("[X]", "[ ]")
                else -> l
            }
        return lines.joinToString("\n")
    }
}
