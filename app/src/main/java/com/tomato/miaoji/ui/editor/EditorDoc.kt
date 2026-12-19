package com.tomato.miaoji.ui.editor

import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.Stable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateListOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.runtime.withFrameNanos
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.text.TextRange
import androidx.compose.ui.text.input.TextFieldValue

// 段首零宽字符：在段落开头按退格时，借它判断要与上一段合并
const val Z = "\u200B"

// 长文切段的目标字数：低于输入框“长段落”阈值，切出的段可直接挂载
private const val CHUNK = 1500

private val localImage = Regex("""^!\[(?:img|sketch)]\(([A-Za-z0-9_\-]+\.(?:jpg|png|webp))\)$""")
private val taskLine = Regex("""^(\s*)([-*+]) \[[ xX]] (.*)$""")
private val orderedLine = Regex("""^(\s*)(\d{1,3})([.)]) (.*)$""")
private val bulletLine = Regex("""^(\s*)([-*+]) (.*)$""")
private val quoteLine = Regex("""^(\s*)> ?(.*)$""")
private val anyMarker = Regex("""^(\s*)(?:[-*+] \[[ xX]] |[-*+] |\d{1,3}[.)] |> )""")
private val headingMarker = Regex("""^#{1,6} """)
private val slashRe = Regex("""(?:^|\s)/([\p{L}\p{N}]{0,10})$""")

enum class SegKind {
    Text,
    Image,
}

@Stable
class Seg(val key: Long, val kind: SegKind, text: String = "", val image: String = "") {
    var value by mutableStateOf(TextFieldValue(Z + text, TextRange(Z.length + text.length)))
    val focus = FocusRequester()
    val text: String
        get() = value.text.removePrefix(Z)

    val selStart: Int
        get() = (value.selection.min - Z.length).coerceIn(0, text.length)

    val selEnd: Int
        get() = (value.selection.max - Z.length).coerceIn(0, text.length)

    fun set(t: String, start: Int, end: Int = start) {
        value =
            TextFieldValue(
                Z + t,
                TextRange(
                    Z.length + start.coerceIn(0, t.length),
                    Z.length + end.coerceIn(0, t.length),
                ),
            )
    }

    fun line(): String {
        val t = text
        val c = selStart
        val s = t.lastIndexOf('\n', c - 1) + 1
        val e = t.indexOf('\n', c).let { if (it < 0) t.length else it }
        return t.substring(s, e)
    }
}

class EditorDoc(title: String, body: String) {
    private var seq = 0L
    val segs = mutableStateListOf<Seg>()
    var title by mutableStateOf(TextFieldValue(title))
    var focusedKey by mutableStateOf<Long?>(null)
    var pendingFocus by mutableStateOf<Triple<Long, Int, Int>?>(null)

    init {
        load(body)
    }

    fun load(body: String) {
        segs.clear()
        val buf = ArrayList<String>()
        fun flush() {
            if (buf.isNotEmpty()) {
                chunks(buf).forEach { segs += text(it) }
                buf.clear()
            }
        }
        for (l in body.split('\n')) {
            val m = localImage.matchEntire(l.trim())
            if (m != null) {
                flush()
                segs += Seg(seq++, SegKind.Image, image = m.groupValues[1])
            } else buf += l
        }
        flush()
        ensureTail()
    }

    // 长文按空行切成若干文字段，每段单独排版，避免几万字挤在一个输入框里整篇测量；代码块内不切，拼回正文时与原文一致
    private fun chunks(lines: List<String>): List<String> {
        if (lines.sumOf { it.length + 1 } <= CHUNK) return listOf(lines.joinToString("\n"))
        val out = ArrayList<String>()
        var from = 0
        var size = 0
        var fence = false
        for (i in lines.indices) {
            val l = lines[i]
            if (l.trimStart().let { it.startsWith("```") || it.startsWith("~~~") }) fence = !fence
            size += l.length + 1
            val cut =
                !fence && i < lines.lastIndex && (size >= CHUNK && l.isBlank() || size >= CHUNK * 3)
            if (cut) {
                out += lines.subList(from, i + 1).joinToString("\n")
                from = i + 1
                size = 0
            }
        }
        if (from < lines.size) out += lines.subList(from, lines.size).joinToString("\n")
        return out
    }

    private fun text(t: String = "") = Seg(seq++, SegKind.Text, t)

    fun ensureTail() {
        if (segs.isEmpty() || segs.last().kind == SegKind.Image) segs += text()
    }

    fun body(): String =
        segs
            .joinToString("\n") { if (it.kind == SegKind.Image) "![img](${it.image})" else it.text }
            .trimEnd()

    val focused: Seg?
        get() = segs.firstOrNull { it.key == focusedKey && it.kind == SegKind.Text }

    // 没有焦点时落到最后一个文字段，保证工具栏总有作用对象
    private fun target(): Seg =
        focused ?: segs.lastOrNull { it.kind == SegKind.Text } ?: text().also { segs += it }

    fun focus(s: Seg, start: Int = s.text.length, end: Int = start) {
        pendingFocus = Triple(s.key, start, end)
    }

    fun slashQuery(): String? {
        val s = focused ?: return null
        if (s.selStart != s.selEnd) return null
        val before = s.text.substring(0, s.selStart)
        val line = before.substringAfterLast('\n')
        return slashRe.find(line)?.groupValues?.get(1)
    }

    fun consumeSlash() {
        val s = focused ?: return
        val q = slashQuery() ?: return
        val c = s.selStart
        val from = c - q.length - 1
        s.set(s.text.removeRange(from, c), from)
    }

    fun onChange(s: Seg, v: TextFieldValue) {
        val i = segs.indexOf(s)
        if (i < 0) return
        if (!v.text.startsWith(Z)) {
            mergeUp(i, v.text)
            return
        }
        val old = s.value
        val sel = v.selection
        val fixed =
            if (sel.start < Z.length || sel.end < Z.length)
                v.copy(
                    selection =
                        TextRange(
                            sel.start.coerceAtLeast(Z.length),
                            sel.end.coerceAtLeast(Z.length),
                        )
                )
            else v
        if (
            fixed.text.length == old.text.length + 1 &&
                fixed.selection.collapsed &&
                fixed.selection.start > Z.length &&
                fixed.text[fixed.selection.start - 1] == '\n' &&
                old.text == fixed.text.removeRange(fixed.selection.start - 1, fixed.selection.start)
        ) {
            s.value = fixed
            continueList(s)
            return
        }
        s.value = fixed
    }

    // 回车时延续列表、序号、任务和引用；空项回车则结束列表
    private fun continueList(s: Seg) {
        val t = s.text
        val c = s.selStart
        val prevEnd = c - 1
        val prevStart = t.lastIndexOf('\n', prevEnd - 1) + 1
        val prev = t.substring(prevStart, prevEnd)
        val (marker, empty) =
            taskLine.matchEntire(prev)?.let {
                "${it.groupValues[1]}${it.groupValues[2]} [ ] " to it.groupValues[3].isBlank()
            }
                ?: orderedLine.matchEntire(prev)?.let {
                    "${it.groupValues[1]}${it.groupValues[2].toInt() + 1}${it.groupValues[3]} " to
                        it.groupValues[4].isBlank()
                }
                ?: bulletLine.matchEntire(prev)?.let {
                    "${it.groupValues[1]}${it.groupValues[2]} " to it.groupValues[3].isBlank()
                }
                ?: quoteLine
                    .matchEntire(prev)
                    ?.takeIf { prev.trimStart().startsWith(">") }
                    ?.let { "${it.groupValues[1]}> " to it.groupValues[2].isBlank() }
                ?: return
        if (empty) {
            val nt = t.substring(0, prevStart) + t.substring(c)
            s.set(nt, prevStart)
        } else {
            s.set(t.substring(0, c) + marker + t.substring(c), c + marker.length)
        }
        focus(s, s.selStart)
    }

    private fun mergeUp(i: Int, raw: String) {
        val s = segs[i]
        val t = raw.removePrefix(Z)
        val prev = segs.getOrNull(i - 1)
        when {
            prev == null -> s.set(t, 0)
            prev.kind == SegKind.Image -> {
                segs.removeAt(i - 1)
                val before = segs.getOrNull(i - 2)
                if (before != null && before.kind == SegKind.Text) {
                    val join = before.text.length
                    before.set(before.text + "\n" + t, join + 1)
                    segs.remove(s)
                    focus(before, join + 1)
                } else {
                    s.set(t, 0)
                    focus(s, 0)
                }
            }
            else -> {
                val join = prev.text.length
                prev.set(prev.text + t, join)
                segs.removeAt(i)
                focus(prev, join)
            }
        }
    }

    private fun lineBounds(t: String, a: Int, b: Int): Pair<Int, Int> {
        val start = t.lastIndexOf('\n', a - 1) + 1
        val end = t.indexOf('\n', b).let { if (it < 0) t.length else it }
        return start to end
    }

    // 对选区覆盖的每一行做变换；单行时光标随前缀长度平移
    private fun mapLines(f: (List<String>) -> List<String>) {
        val s = target()
        val t = s.text
        val (a, b) = lineBounds(t, s.selStart, s.selEnd)
        val old = t.substring(a, b).split('\n')
        val new = f(old)
        val joined = new.joinToString("\n")
        val nt = t.substring(0, a) + joined + t.substring(b)
        if (old.size == 1) {
            val delta = new[0].length - old[0].length
            val c = (s.selStart + delta).coerceIn(a, a + new[0].length)
            val e = (s.selEnd + delta).coerceIn(a, a + new[0].length)
            s.set(nt, c, e)
        } else s.set(nt, a, a + joined.length)
        focus(s, s.selStart, s.selEnd)
    }

    fun heading(level: Int) = mapLines { lines ->
        lines.map { l ->
            val cur = headingMarker.find(l)?.value?.trim()?.length ?: 0
            val bare = l.replaceFirst(headingMarker, "")
            if (cur == level) bare else "#".repeat(level) + " " + bare
        }
    }

    fun linePrefix(kind: String) = mapLines { lines ->
        val has =
            when (kind) {
                "task" -> lines.all { taskLine.matches(it) }
                "ordered" -> lines.all { orderedLine.matches(it) }
                "bullet" -> lines.all { bulletLine.matches(it) && !taskLine.matches(it) }
                "quote" -> lines.all { it.trimStart().startsWith(">") }
                else -> false
            }
        lines.mapIndexed { idx, l ->
            val indent = l.takeWhile { it == ' ' }
            val bare = l.replaceFirst(anyMarker, "$1").trimStart().replaceFirst(headingMarker, "")
            if (has) indent + bare
            else
                indent +
                    when (kind) {
                        "task" -> "- [ ] "
                        "ordered" -> "${idx + 1}. "
                        "bullet" -> "- "
                        else -> "> "
                    } +
                    bare
        }
    }

    fun toggleTaskAtCursor() = mapLines { lines ->
        lines.map { l ->
            when {
                l.contains("- [ ] ") -> l.replaceFirst("- [ ] ", "- [x] ")
                l.contains("- [x] ") || l.contains("- [X] ") ->
                    l.replaceFirst(Regex("- \\[[xX]] "), "- [ ] ")
                else -> l
            }
        }
    }

    fun indent(out: Boolean) = mapLines { lines ->
        lines.map {
            if (out) it.removePrefix("  ").let { x -> if (x == it) it.removePrefix(" ") else x }
            else "  $it"
        }
    }

    fun wrap(l: String, r: String = l, placeholder: String = "") {
        val s = target()
        val t = s.text
        val a = s.selStart
        val b = s.selEnd
        if (a >= l.length && t.startsWith(l, a - l.length) && t.startsWith(r, b)) {
            s.set(
                t.removeRange(b, b + r.length).removeRange(a - l.length, a),
                a - l.length,
                b - l.length,
            )
        } else if (a == b) {
            s.set(
                t.substring(0, a) + l + placeholder + r + t.substring(a),
                a + l.length,
                a + l.length + placeholder.length,
            )
        } else {
            s.set(
                t.substring(0, a) + l + t.substring(a, b) + r + t.substring(b),
                a + l.length,
                b + l.length,
            )
        }
        focus(s, s.selStart, s.selEnd)
    }

    fun link() {
        val s = target()
        val sel = s.text.substring(s.selStart, s.selEnd)
        if (sel.startsWith("http")) {
            val a = s.selStart
            replaceSelection("[链接文字]($sel)")
            s.set(s.text, a + 1, a + 5)
            focus(s, a + 1, a + 5)
        } else {
            val a = s.selStart
            val label = sel.ifEmpty { "链接文字" }
            replaceSelection("[$label](https://)")
            val c = a + label.length + 3 + 8
            s.set(s.text, c)
            focus(s, c)
        }
    }

    fun replaceSelection(r: String) {
        val s = target()
        val t = s.text
        val a = s.selStart
        val b = s.selEnd
        s.set(t.substring(0, a) + r + t.substring(b), a + r.length)
        focus(s, s.selStart)
    }

    fun insertText(r: String) = replaceSelection(r)

    // 块级内容独占一行，caret 为插入后光标在块内的偏移
    fun insertBlock(block: String, caret: Int = block.length) {
        val s = target()
        val t = s.text
        val a = s.selStart
        val b = s.selEnd
        val lead = if (a > 0 && t[a - 1] != '\n') "\n" else ""
        val trail = if (b < t.length && t[b] != '\n') "\n" else ""
        val nt = t.substring(0, a) + lead + block + trail + t.substring(b)
        val c = a + lead.length + caret
        s.set(nt, c)
        focus(s, c)
    }

    fun insertImage(name: String) {
        val s = focused ?: segs.lastOrNull { it.kind == SegKind.Text }
        if (s == null) {
            segs += Seg(seq++, SegKind.Image, image = name)
            ensureTail()
            return
        }
        val i = segs.indexOf(s)
        val t = s.text
        val c = s.selStart
        val before = t.substring(0, c).trimEnd('\n')
        val after = t.substring(c).trimStart('\n')
        val img = Seg(seq++, SegKind.Image, image = name)
        val tail = text(after)
        if (before.isEmpty() && i > 0) {
            segs.removeAt(i)
            segs.addAll(i, listOf(img, tail))
        } else {
            s.set(before, before.length)
            segs.addAll(i + 1, listOf(img, tail))
        }
        focus(tail, 0)
    }

    fun removeImage(s: Seg) {
        val i = segs.indexOf(s)
        if (i < 0) return
        segs.removeAt(i)
        val a = segs.getOrNull(i - 1)
        val b = segs.getOrNull(i)
        if (a != null && b != null && a.kind == SegKind.Text && b.kind == SegKind.Text) {
            a.set(a.text + "\n" + b.text, a.text.length)
            segs.remove(b)
        }
        ensureTail()
    }

    fun count(q: String, ignoreCase: Boolean = true): Int {
        if (q.isEmpty()) return 0
        val body = body()
        var n = 0
        var i = body.indexOf(q, 0, ignoreCase)
        while (i >= 0) {
            n++
            i = body.indexOf(q, i + q.length, ignoreCase)
        }
        return n
    }

    fun replaceAll(q: String, r: String, ignoreCase: Boolean = true): Int {
        val n = count(q, ignoreCase)
        if (n > 0) load(body().replace(q, r, ignoreCase))
        return n
    }

    fun replaceFirst(q: String, r: String, ignoreCase: Boolean = true): Boolean {
        val s =
            segs.firstOrNull { it.kind == SegKind.Text && it.text.contains(q, ignoreCase) }
                ?: return false
        val i = s.text.indexOf(q, 0, ignoreCase)
        s.set(s.text.substring(0, i) + r + s.text.substring(i + q.length), i + r.length)
        focus(s, i, i + r.length)
        return true
    }

    // 把正文第 line 行映射到所在文字段与段内偏移，用于大纲跳转
    fun locate(line: Int): Pair<Seg, Int>? {
        var at = 0
        for (s in segs) {
            val n = if (s.kind == SegKind.Image) 1 else s.text.count { it == '\n' } + 1
            if (line < at + n) {
                if (s.kind == SegKind.Image) return null
                val local = line - at
                var off = 0
                repeat(local) { off = s.text.indexOf('\n', off) + 1 }
                return s to off
            }
            at += n
        }
        return null
    }
}

// 编辑态逐帧挂载文字段：首帧只放开头一屏，页面转场结束后每帧追加约一段；要聚焦尚未挂载的段时一次放全
@Composable
fun rememberSegLimit(doc: EditorDoc): Int {
    var shown by
        remember(doc) {
            var n = 0
            var c = 0
            while (n < doc.segs.size && c < FIRST_CHARS) {
                c += weight(doc.segs[n])
                n++
            }
            mutableIntStateOf(n.coerceAtLeast(1))
        }
    val entered = com.tomato.miaoji.ui.kit.rememberEntered()
    LaunchedEffect(doc, entered) {
        if (!entered) return@LaunchedEffect
        while (shown < doc.segs.size) {
            withFrameNanos {}
            var budget = BATCH_CHARS
            var n = shown
            while (n < doc.segs.size && budget > 0) {
                budget -= weight(doc.segs[n])
                n++
            }
            shown = n
        }
        shown = Int.MAX_VALUE
    }
    LaunchedEffect(doc.pendingFocus) {
        val key = doc.pendingFocus?.first ?: return@LaunchedEffect
        if (doc.segs.indexOfFirst { it.key == key } >= shown) shown = Int.MAX_VALUE
    }
    return shown
}

private fun weight(s: Seg) = if (s.kind == SegKind.Image) 400 else s.value.text.length

private const val FIRST_CHARS = 1200
private const val BATCH_CHARS = 700
