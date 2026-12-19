package com.tomato.miaoji.data

// Markdown 里夹带的 HTML（常见于 GitHub README）：块级标签拆成段落、标题、列表，行内标签转成 Markdown 记号，其余标签去掉只留文字
internal object HtmlMd {
    private const val KNOWN =
        "a|abbr|b|strong|i|em|u|s|del|ins|code|kbd|sub|sup|br|img|p|div|span|center|h[1-6]|ul|ol|li|table|thead|tbody|tfoot|tr|td|th|details|summary|blockquote|pre|hr|picture|source|font|small|big|mark|section|article|header|footer|figure|figcaption|video|audio|iframe|nav|dl|dt|dd"
    private val IC = setOf(RegexOption.IGNORE_CASE)
    private val start = Regex("""^(<!--|</?($KNOWN)(\s[^>]*)?/?>)""", IC)
    private val anyTag = Regex("""</?($KNOWN)(\s[^>]*)?/?>""", IC)
    private val comment = Regex("""<!--[\s\S]*?-->""")
    private val img = Regex("""<img\b[^>]*>""", IC)
    private val link = Regex("""<a\b([^>]*)>([\s\S]*?)</a>""", IC)
    private val br = Regex("""<br\s*/?>""", IC)
    private val bold = Regex("""</?(b|strong)\b[^>]*>""", IC)
    private val code = Regex("""</?(code|kbd)\b[^>]*>""", IC)
    private val strike = Regex("""</?(s|del)\b[^>]*>""", IC)
    private val block =
        Regex(
            """<(/?)(p|div|h[1-6]|ul|ol|li|hr|table|tr|blockquote|details|summary|center|pre|dt|dd)\b([^>]*)>""",
            IC,
        )
    private val space = Regex("""[ \t\r\n]+""")
    private const val BR = '\u2028'

    fun startsBlock(t: String): Boolean = t.startsWith("<") && start.containsMatchIn(t)

    fun hasTag(s: String): Boolean =
        s.contains('<') && (anyTag.containsMatchIn(s) || s.contains("<!--"))

    private fun attr(tag: String, name: String): String? =
        Regex("""\b$name\s*=\s*("([^"]*)"|'([^']*)'|([^\s>]+))""", IC).find(tag)?.let { m ->
            m.groupValues[2].ifEmpty { m.groupValues[3] }.ifEmpty { m.groupValues[4] }
        }

    private fun entities(s: String) =
        s.replace("&nbsp;", " ")
            .replace("&lt;", "<")
            .replace("&gt;", ">")
            .replace("&quot;", "\"")
            .replace("&#39;", "'")
            .replace("&apos;", "'")
            .replace("&amp;", "&")

    // 行内标签转 Markdown；远程图片在阅读视图里按链接显示，本地相对路径的图片读不到，只留替代文字
    private fun inlineRaw(s: String): String {
        var t = comment.replace(s, "")
        t =
            img.replace(t) { m ->
                val src = attr(m.value, "src").orEmpty()
                val alt = attr(m.value, "alt").orEmpty()
                if (src.startsWith("http")) " [${alt.ifBlank { "图片链接" }}]($src) " else ""
            }
        t =
            link.replace(t) { m ->
                val href = attr(m.groupValues[1], "href")
                val inner = m.groupValues[2].trim()
                if (href.isNullOrBlank() || inner.isBlank() || inner.contains("](")) inner
                else "[$inner]($href)"
            }
        t = br.replace(t, BR.toString())
        t = bold.replace(t, "**")
        t = code.replace(t, "`")
        t = strike.replace(t, "~~")
        t = anyTag.replace(t, "")
        return entities(t)
    }

    // 段落里零星的行内标签：保留原有换行
    fun inline(s: String): String = inlineRaw(s).replace(BR, '\n')

    // 一整段 HTML 块转成 Markdown 块；line 用块所在的原始行号，便于大纲和定位
    fun blocks(startLine: Int, html: String): List<Md> {
        val out = ArrayList<Md>()
        val src = comment.replace(html, "")
        val lastLine = startLine + html.count { it == '\n' }.coerceAtLeast(1) - 1
        var heading = 0
        var item = false
        var centerBox = false
        var centerP = false
        var pos = 0
        val buf = StringBuilder()
        fun lineAt(p: Int) =
            (startLine + src.substring(0, p.coerceAtMost(src.length)).count { it == '\n' })
                .coerceAtMost(lastLine)
        fun emit(at: Int) {
            val text =
                inlineRaw(buf.toString())
                    .replace(space, " ")
                    .replace(BR, '\n')
                    .lines()
                    .joinToString("\n") { it.trim() }
                    .trim()
            buf.clear()
            if (text.isEmpty()) return
            val line = lineAt(at)
            out +=
                when {
                    heading > 0 -> Md.Heading(line, heading, text.replace('\n', ' '))
                    item -> Md.Item(line, 0, false, 0, false, false, text)
                    else -> Md.Para(line, text, center = centerBox || centerP)
                }
        }
        for (m in block.findAll(src)) {
            buf.append(src, pos, m.range.first)
            emit(pos)
            pos = m.range.last + 1
            val close = m.groupValues[1] == "/"
            val name = m.groupValues[2].lowercase()
            val attrs = m.groupValues[3]
            val centered =
                attr(attrs, "align")?.equals("center", true) == true ||
                    attrs.replace(" ", "").contains("text-align:center")
            when {
                name == "hr" -> out += Md.Rule(lineAt(m.range.first))
                name.length == 2 && name[0] == 'h' && name[1].isDigit() ->
                    heading = if (close) 0 else name[1].digitToInt()
                name == "li" -> item = !close
                name == "center" || name == "div" ->
                    centerBox = !close && (name == "center" || centered)
                name == "p" -> centerP = !close && centered
            }
        }
        buf.append(src.substring(pos))
        emit(pos)
        return out
    }
}
