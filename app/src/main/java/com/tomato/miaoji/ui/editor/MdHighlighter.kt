package com.tomato.miaoji.ui.editor

import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.AnnotatedString
import androidx.compose.ui.text.SpanStyle
import androidx.compose.ui.text.buildAnnotatedString
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.OffsetMapping
import androidx.compose.ui.text.input.TransformedText
import androidx.compose.ui.text.input.VisualTransformation
import androidx.compose.ui.text.style.TextDecoration
import androidx.compose.ui.unit.TextUnit
import androidx.compose.ui.unit.sp

data class MdPalette(
    val text: Color,
    val accent: Color,
    val marker: Color,
    val dim: Color,
    val codeBg: Color,
    val mark: Color,
    val found: Color,
    val base: TextUnit,
)

private val headingRe = Regex("""^(#{1,6}) """)
private val taskRe = Regex("""^(\s*)([-*+] )(\[[ xX]] )""")
private val listRe = Regex("""^(\s*)([-*+]|\d{1,3}[.)]) """)
private val quoteRe = Regex("""^(\s*)(>) ?""")
private val ruleRe = Regex("""^\s*([-*_])(\s*\1){2,}\s*$""")
private val boldRe = Regex("""(\*\*|__)(?=\S)(.+?)(?<=\S)\1""")
private val italicRe = Regex("""(?<![\w*])\*(?!\s)([^*\n]+?)\*(?!\w)""")
private val strikeRe = Regex("""~~(.+?)~~""")
private val markRe = Regex("""==(.+?)==""")
private val codeRe = Regex("""`([^`\n]+)`""")
private val linkRe = Regex("""!?\[([^\]\n]*)]\(([^)\n]*)\)""")
private val wikiRe = Regex("""\[\[([^\[\]\n]+)]]""")
private val tagRe = Regex("""(?<=^|[\s，。、；：（(])#[\p{L}\p{N}_/\-]{1,24}""")
private val pipeRe = Regex("""\|""")

// 编辑态的 Markdown 着色：只改样式不改字符，偏移映射保持一一对应
// 按行缓存样式，输入时只重算改动的那一行；长文可先在后台 warm 好再交给输入框
class MdHighlighter(private val p: MdPalette, private val query: String) : VisualTransformation {
    private class Span(val style: SpanStyle, val start: Int, val end: Int)

    private class Result(val input: String, val output: AnnotatedString)

    @Volatile private var last: Result? = null
    private val lines =
        object : LinkedHashMap<String, List<Span>>(256, 0.75f, true) {
            override fun removeEldestEntry(eldest: MutableMap.MutableEntry<String, List<Span>>?) =
                size > 4000
        }

    override fun filter(text: AnnotatedString): TransformedText =
        TransformedText(styled(text.text), OffsetMapping.Identity)

    // 在后台线程预先算好整段样式
    fun warm(s: String) {
        styled(s)
    }

    private fun styled(s: String): AnnotatedString {
        last?.let { if (it.input == s) return it.output }
        return style(s).also { last = Result(s, it) }
    }

    private fun style(s: String): AnnotatedString = buildAnnotatedString {
        append(s)
        var pos = 0
        var fence = false
        for (raw in s.split('\n')) {
            val l = raw.removePrefix(Z)
            val off = pos + (raw.length - l.length)
            val end = pos + raw.length
            val trimmed = l.trimStart()
            when {
                trimmed.startsWith("```") || trimmed.startsWith("~~~") -> {
                    addStyle(
                        SpanStyle(
                            color = p.dim,
                            fontFamily = FontFamily.Monospace,
                            background = p.codeBg,
                        ),
                        off,
                        end,
                    )
                    fence = !fence
                }
                fence ->
                    addStyle(
                        SpanStyle(
                            fontFamily = FontFamily.Monospace,
                            background = p.codeBg,
                            fontSize = p.base * 0.9f,
                        ),
                        off,
                        end,
                    )
                else -> for (sp in lineSpans(l)) addStyle(sp.style, off + sp.start, off + sp.end)
            }
            pos = end + 1
        }
        if (query.isNotEmpty()) {
            var i = s.indexOf(query, 0, true)
            while (i >= 0) {
                addStyle(SpanStyle(background = p.found, color = p.text), i, i + query.length)
                i = s.indexOf(query, i + query.length, true)
            }
        }
    }

    private fun lineSpans(l: String): List<Span> {
        if (l.isBlank()) return emptyList()
        synchronized(lines) { lines[l] }
            ?.let {
                return it
            }
        val out = ArrayList<Span>()
        fun add(st: SpanStyle, a: Int, b: Int) {
            out += Span(st, a, b)
        }
        val end = l.length
        val trimmed = l.trimStart()
        val marker = SpanStyle(color = p.marker, fontWeight = FontWeight.Normal)
        headingRe.find(l)?.let { m ->
            val level = m.groupValues[1].length
            val scale =
                when (level) {
                    1 -> 1.5f
                    2 -> 1.32f
                    3 -> 1.18f
                    4 -> 1.08f
                    else -> 1f
                }
            add(
                SpanStyle(fontWeight = FontWeight.Bold, fontSize = p.base * scale, color = p.text),
                0,
                end,
            )
            add(marker, 0, m.value.length)
        }
        if (ruleRe.matches(l)) add(SpanStyle(color = p.dim, letterSpacing = 4.sp), 0, end)
        quoteRe
            .find(l)
            ?.takeIf { trimmed.startsWith(">") }
            ?.let { m ->
                add(SpanStyle(color = p.accent, fontStyle = FontStyle.Italic), 0, end)
                add(
                    SpanStyle(color = p.accent, fontWeight = FontWeight.Black),
                    m.groups[2]!!.range.first,
                    m.groups[2]!!.range.last + 1,
                )
            }
        val task = taskRe.find(l)
        if (task != null) {
            val done = task.groupValues[3].contains('x', true)
            add(
                SpanStyle(color = p.accent, fontWeight = FontWeight.Bold),
                task.groups[2]!!.range.first,
                task.range.last + 1,
            )
            if (done)
                add(
                    SpanStyle(color = p.dim, textDecoration = TextDecoration.LineThrough),
                    task.range.last + 1,
                    end,
                )
        } else
            listRe.find(l)?.let { m ->
                add(
                    SpanStyle(color = p.accent, fontWeight = FontWeight.Bold),
                    m.groups[2]!!.range.first,
                    m.groups[2]!!.range.last + 1,
                )
            }
        if (trimmed.startsWith("|"))
            pipeRe.findAll(l).forEach { add(marker, it.range.first, it.range.last + 1) }
        boldRe.findAll(l).forEach { m ->
            add(SpanStyle(fontWeight = FontWeight.Bold), m.range.first, m.range.last + 1)
            add(marker, m.range.first, m.range.first + 2)
            add(marker, m.range.last - 1, m.range.last + 1)
        }
        italicRe.findAll(l).forEach { m ->
            add(SpanStyle(fontStyle = FontStyle.Italic), m.range.first, m.range.last + 1)
            add(marker, m.range.first, m.range.first + 1)
            add(marker, m.range.last, m.range.last + 1)
        }
        strikeRe.findAll(l).forEach { m ->
            add(
                SpanStyle(textDecoration = TextDecoration.LineThrough, color = p.dim),
                m.range.first,
                m.range.last + 1,
            )
        }
        markRe.findAll(l).forEach { m ->
            add(SpanStyle(background = p.mark), m.range.first + 2, m.range.last - 1)
            add(marker, m.range.first, m.range.first + 2)
            add(marker, m.range.last - 1, m.range.last + 1)
        }
        codeRe.findAll(l).forEach { m ->
            add(
                SpanStyle(fontFamily = FontFamily.Monospace, background = p.codeBg),
                m.range.first,
                m.range.last + 1,
            )
        }
        linkRe.findAll(l).forEach { m ->
            val g2 = m.groups[2]!!.range
            add(
                SpanStyle(color = p.accent, textDecoration = TextDecoration.Underline),
                m.groups[1]!!.range.first,
                m.groups[1]!!.range.last + 1,
            )
            add(SpanStyle(color = p.dim, fontSize = p.base * 0.85f), g2.first - 1, g2.last + 2)
        }
        wikiRe.findAll(l).forEach { m ->
            add(
                SpanStyle(color = p.accent, fontWeight = FontWeight.SemiBold),
                m.range.first,
                m.range.last + 1,
            )
            add(marker, m.range.first, m.range.first + 2)
            add(marker, m.range.last - 1, m.range.last + 1)
        }
        tagRe.findAll(l).forEach { m ->
            add(
                SpanStyle(color = p.accent, background = p.accent.copy(alpha = 0.12f)),
                m.range.first,
                m.range.last + 1,
            )
        }
        synchronized(lines) { lines[l] = out }
        return out
    }
}
