package com.tomato.miaoji.ui.kit

import android.content.ClipData
import android.content.ClipboardManager
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.IntrinsicSize
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Check
import androidx.compose.material.icons.rounded.ContentCopy
import androidx.compose.material.icons.rounded.Edit
import androidx.compose.material.icons.rounded.Info
import androidx.compose.material.icons.rounded.Lightbulb
import androidx.compose.material.icons.rounded.WarningAmber
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.key
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.produceState
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.runtime.withFrameNanos
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.layout.onGloballyPositioned
import androidx.compose.ui.layout.positionInParent
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.text.AnnotatedString
import androidx.compose.ui.text.LinkAnnotation
import androidx.compose.ui.text.SpanStyle
import androidx.compose.ui.text.TextLinkStyles
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.buildAnnotatedString
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.BaselineShift
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextDecoration
import androidx.compose.ui.text.withLink
import androidx.compose.ui.text.withStyle
import androidx.compose.ui.unit.Constraints
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.tomato.miaoji.data.CodeLexer
import com.tomato.miaoji.data.Markdown
import com.tomato.miaoji.data.Md
import com.tomato.miaoji.data.Tok
import com.tomato.miaoji.ui.theme.Radius
import com.tomato.miaoji.ui.theme.Space
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext

class MdActions(
    val onToggleTask: (Int) -> Unit = {},
    val onLink: (String) -> Unit = {},
    val onWiki: (String) -> Unit = {},
    val onTag: (String) -> Unit = {},
    val onImage: (String) -> Unit = {},
    val onTable: ((Md.Table) -> Unit)? = null,
    val onCopied: () -> Unit = {},
)

private val inlineRe =
    Regex(
        """(`[^`\n]+`)|(\*\*[^*\n]+?\*\*|__[^_\n]+?__)|(~~[^~\n]+?~~)|(==[^=\n]+?==)|(\[\[[^\[\]\n]+?]])|(\[[^\]\n]*]\([^)\s]+\))|((?<![\w*])\*(?!\s)[^*\n]+?\*(?!\w))|((?<=^|[\s，。、；：（(])#[\p{L}\p{N}_/\-]{1,24})|(\^[^^\s]{1,16}\^)"""
    )

// 行内语法转富文本：代码、粗体、删除线、高亮、双链、链接、斜体、标签、上标
fun inlineMd(
    src: String,
    accent: Color,
    codeBg: Color,
    mark: Color,
    act: MdActions,
): AnnotatedString = buildAnnotatedString {
    var i = 0
    val links = TextLinkStyles(SpanStyle(color = accent, textDecoration = TextDecoration.Underline))
    for (m in inlineRe.findAll(src)) {
        if (m.range.first < i) continue
        append(src.substring(i, m.range.first))
        val v = m.value
        when {
            m.groups[1] != null ->
                withStyle(
                    SpanStyle(
                        fontFamily = FontFamily.Monospace,
                        background = codeBg,
                        fontSize = 0.92.em(),
                    )
                ) {
                    append(" ${v.trim('`')} ")
                }
            m.groups[2] != null ->
                withStyle(SpanStyle(fontWeight = FontWeight.Bold)) {
                    append(inlineMd(v.substring(2, v.length - 2), accent, codeBg, mark, act))
                }
            m.groups[3] != null ->
                withStyle(SpanStyle(textDecoration = TextDecoration.LineThrough)) {
                    append(v.substring(2, v.length - 2))
                }
            m.groups[4] != null ->
                withStyle(SpanStyle(background = mark)) { append(v.substring(2, v.length - 2)) }
            m.groups[5] != null -> {
                val inner = v.substring(2, v.length - 2)
                val target = inner.substringBefore('|').trim()
                val label = inner.substringAfter('|', target).trim()
                withLink(LinkAnnotation.Clickable("wiki:$target", links) { act.onWiki(target) }) {
                    append(label)
                }
            }
            m.groups[6] != null -> {
                val label = v.substringAfter('[').substringBefore("](")
                val url = v.substringAfterLast("](").removeSuffix(")")
                withLink(LinkAnnotation.Clickable("url:$url", links) { act.onLink(url) }) {
                    append(label.ifBlank { url })
                }
            }
            m.groups[7] != null ->
                withStyle(SpanStyle(fontStyle = FontStyle.Italic)) {
                    append(v.substring(1, v.length - 1))
                }
            m.groups[8] != null -> {
                val t = v.removePrefix("#")
                withLink(
                    LinkAnnotation.Clickable(
                        "tag:$t",
                        TextLinkStyles(
                            SpanStyle(color = accent, background = accent.copy(alpha = 0.12f))
                        ),
                    ) {
                        act.onTag(t)
                    }
                ) {
                    append(" #$t ")
                }
            }
            m.groups[9] != null ->
                withStyle(
                    SpanStyle(baselineShift = BaselineShift.Superscript, fontSize = 0.75.em())
                ) {
                    append(v.trim('^'))
                }
            else -> append(v)
        }
        i = m.range.last + 1
    }
    if (i < src.length) append(src.substring(i))
}

private fun Double.em() =
    androidx.compose.ui.unit.TextUnit(this.toFloat(), androidx.compose.ui.unit.TextUnitType.Em)

// 阅读视图：逐块渲染，任务可直接勾选，代码块可复制，表格横向滚动
@Composable
fun MarkdownView(
    blocks: List<Md>,
    accent: Color,
    act: MdActions,
    modifier: Modifier = Modifier,
    onHeadingPlaced: ((Int, Float) -> Unit)? = null,
) {
    val scheme = MaterialTheme.colorScheme
    val bodyLarge = MaterialTheme.typography.bodyLarge
    val style =
        remember(bodyLarge, scheme.onSurface, scheme.surfaceContainerHighest) {
            MdStyle(
                bodyLarge.copy(color = scheme.onSurface),
                scheme.surfaceContainerHighest,
                Color(0xFFFFD54F).copy(alpha = 0.45f),
            )
        }
    Column(modifier, verticalArrangement = Arrangement.spacedBy(Space.s)) {
        blocks.forEach { b ->
            key(b.line, b::class) { MdBlock(b, accent, style, act, onHeadingPlaced) }
        }
    }
}

// 长笔记渐进渲染：首帧同步解析开头一屏，全文在后台解析；页面转场结束后每帧追加一批，避免打开时掉帧
@Composable
fun ProgressiveMarkdown(
    src: String,
    accent: Color,
    act: MdActions,
    modifier: Modifier = Modifier,
    onHeadingPlaced: ((Int, Float) -> Unit)? = null,
) {
    val quick = remember { Markdown.parse(Markdown.head(src, FIRST_SCREEN)) }
    val short = remember { src.length <= FIRST_SCREEN }
    val full by
        produceState(if (short) quick else null, src) {
            value = withContext(Dispatchers.Default) { Markdown.parse(src) }
        }
    val blocks = full ?: quick
    var shown by remember { mutableIntStateOf(if (short) Int.MAX_VALUE else quick.size) }
    val entered = rememberEntered()
    LaunchedEffect(full, entered) {
        val all = full ?: return@LaunchedEffect
        if (!entered) return@LaunchedEffect
        while (shown < all.size) {
            withFrameNanos {}
            var budget = BATCH_CHARS
            var n = shown
            while (n < all.size && budget > 0) {
                budget -= weight(all[n])
                n++
            }
            shown = n
        }
    }
    MarkdownView(
        if (shown >= blocks.size) blocks else blocks.subList(0, shown),
        accent,
        act,
        modifier,
        onHeadingPlaced,
    )
}

private const val FIRST_SCREEN = 700
private const val BATCH_CHARS = 500

// 每块的排版代价估算：表格和代码块按字数加权
private fun weight(b: Md): Int =
    when (b) {
        is Md.Table -> 300 + (b.rows.size + 1) * b.head.size * 40
        is Md.Code -> 200 + b.text.length * 2
        is Md.Para -> b.text.length
        is Md.Quote -> b.text.length + 60
        is Md.Image -> 400
        else -> 60
    }

private class MdStyle(val body: TextStyle, val codeBg: Color, val mark: Color)

@Composable
private fun MdBlock(
    b: Md,
    accent: Color,
    st: MdStyle,
    act: MdActions,
    onHeadingPlaced: ((Int, Float) -> Unit)?,
) {
    val scheme = MaterialTheme.colorScheme
    val type = MaterialTheme.typography
    val body = st.body
    val codeBg = st.codeBg
    val mark = st.mark
    when (b) {
        is Md.Heading -> {
            val style =
                when (b.level) {
                    1 -> type.headlineMedium
                    2 -> type.headlineSmall
                    3 -> type.titleLarge
                    4 -> type.titleMedium
                    else -> type.titleSmall
                }
            Column {
                Text(
                    remember(b.text, accent) { inlineMd(b.text, accent, codeBg, mark, act) },
                    style = style.copy(color = scheme.onSurface, fontWeight = FontWeight.Bold),
                    modifier =
                        Modifier.padding(top = if (b.level <= 2) Space.l else Space.s)
                            .then(
                                if (onHeadingPlaced != null)
                                    Modifier.onPlacedY { onHeadingPlaced(b.line, it) }
                                else Modifier
                            ),
                )
                if (b.level == 1)
                    Box(
                        Modifier.padding(top = Space.xxs + Space.s)
                            .size(40.dp, 4.dp)
                            .clip(CircleShape)
                            .background(accent)
                    )
            }
        }
        is Md.Para ->
            Text(
                remember(b.text, accent) { inlineMd(b.text, accent, codeBg, mark, act) },
                style = body,
                textAlign = if (b.center) TextAlign.Center else TextAlign.Unspecified,
                modifier = if (b.center) Modifier.fillMaxWidth() else Modifier,
            )
        is Md.Quote -> CalloutBlock(b, accent, body, codeBg, mark, act)
        is Md.Item -> ItemBlock(b, accent, body, codeBg, mark, act)
        is Md.Code -> CodeBlock(b, act)
        is Md.Table -> TableBlock(b, accent, body, codeBg, mark, act)
        is Md.Rule ->
            Box(
                Modifier.fillMaxWidth().padding(vertical = Space.m),
                contentAlignment = Alignment.Center,
            ) {
                Row(horizontalArrangement = Arrangement.spacedBy(Space.s)) {
                    repeat(3) {
                        Box(Modifier.size(6.dp).clip(CircleShape).background(scheme.outlineVariant))
                    }
                }
            }
        is Md.Image ->
            if (b.src.startsWith("http")) {
                Text(
                    remember(b.src) {
                        inlineMd(
                            "[${b.alt.ifBlank { "图片链接" }}](${b.src})",
                            accent,
                            codeBg,
                            mark,
                            act,
                        )
                    },
                    style = body,
                )
            } else {
                // 页面转场期间只占位，转场结束后再解码上屏，避免打开长文时解码大图、上传纹理挤占帧
                val entered = rememberEntered()
                val bmp = if (entered) rememberImage(b.src, 1440) else null
                val ratio = bmp?.let { (it.width.toFloat() / it.height).coerceIn(0.5f, 3f) } ?: 1.6f
                LocalImage(
                    bmp,
                    Modifier.fillMaxWidth()
                        .padding(vertical = Space.xs)
                        .androidAspect(ratio)
                        .clip(RoundedCornerShape(Radius.lx))
                        .clickable { act.onImage(b.src) },
                )
            }
    }
}

private fun Modifier.androidAspect(r: Float) = this.aspectRatio(r)

private fun Modifier.onPlacedY(cb: (Float) -> Unit): Modifier =
    this.onGloballyPositioned { cb(it.positionInParent().y) }

@Composable
private fun CalloutBlock(
    b: Md.Quote,
    accent: Color,
    body: TextStyle,
    codeBg: Color,
    mark: Color,
    act: MdActions,
) {
    val scheme = MaterialTheme.colorScheme
    val (icon, tint, label) =
        when (b.callout) {
            "tip",
            "hint" -> Triple(Icons.Rounded.Lightbulb, scheme.tertiary, "提示")
            "warning",
            "caution",
            "important" -> Triple(Icons.Rounded.WarningAmber, scheme.error, "注意")
            "note",
            "info" -> Triple(Icons.Rounded.Info, accent, "说明")
            else -> Triple(null, accent, "")
        }
    Row(
        Modifier.fillMaxWidth()
            .height(IntrinsicSize.Min)
            .clip(RoundedCornerShape(Radius.l))
            .background(tint.copy(alpha = if (icon != null) 0.10f else 0.06f))
    ) {
        Box(Modifier.width(4.dp).fillMaxHeight().background(tint))
        Column(Modifier.padding(horizontal = Space.l, vertical = Space.m)) {
            if (icon != null)
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    modifier = Modifier.padding(bottom = Space.xs),
                ) {
                    Icon(icon, null, tint = tint, modifier = Modifier.size(18.dp))
                    Spacer(Modifier.width(Space.s))
                    Text(label, style = MaterialTheme.typography.labelLarge, color = tint)
                }
            Text(
                remember(b.text, accent) { inlineMd(b.text, accent, codeBg, mark, act) },
                style = body.copy(color = scheme.onSurfaceVariant),
            )
        }
    }
}

@Composable
private fun ItemBlock(
    b: Md.Item,
    accent: Color,
    body: TextStyle,
    codeBg: Color,
    mark: Color,
    act: MdActions,
) {
    val scheme = MaterialTheme.colorScheme
    Row(
        Modifier.fillMaxWidth().padding(start = (b.indent * 20).dp),
        verticalAlignment = Alignment.Top,
    ) {
        Box(Modifier.width(28.dp).heightIn(min = 27.dp), contentAlignment = Alignment.CenterStart) {
            when {
                b.task ->
                    Box(
                        Modifier.size(20.dp)
                            .clip(RoundedCornerShape(6.dp))
                            .then(
                                if (b.done) Modifier.background(accent)
                                else Modifier.border(2.dp, scheme.outline, RoundedCornerShape(6.dp))
                            )
                            .clickable { act.onToggleTask(b.line) },
                        contentAlignment = Alignment.Center,
                    ) {
                        if (b.done)
                            Icon(
                                Icons.Rounded.Check,
                                "已完成",
                                tint = scheme.surface,
                                modifier = Modifier.size(14.dp),
                            )
                    }
                b.ordered ->
                    Text(
                        "${b.number}.",
                        style = body.copy(color = accent, fontWeight = FontWeight.SemiBold),
                    )
                else ->
                    Box(
                        Modifier.size(if (b.indent == 0) 7.dp else 6.dp)
                            .clip(if (b.indent % 2 == 0) CircleShape else RoundedCornerShape(1.dp))
                            .background(accent)
                    )
            }
        }
        Text(
            remember(b.text, accent) { inlineMd(b.text, accent, codeBg, mark, act) },
            style =
                body.copy(
                    color = if (b.done) scheme.outline else scheme.onSurface,
                    textDecoration = if (b.done) TextDecoration.LineThrough else null,
                ),
            modifier = Modifier.weight(1f),
        )
    }
}

// 代码块：语言标签、行号、关键字着色，一键复制
@Composable
private fun CodeBlock(b: Md.Code, act: MdActions) {
    val scheme = MaterialTheme.colorScheme
    val ctx = LocalContext.current
    var copied by remember { mutableStateOf(false) }
    LaunchedEffect(copied) {
        if (copied) {
            kotlinx.coroutines.delay(1600)
            copied = false
        }
    }
    val dark = com.tomato.miaoji.ui.theme.LocalDark.current
    val colors =
        remember(scheme, dark) {
            mapOf(
                Tok.Keyword to scheme.primary,
                Tok.Str to if (dark) Color(0xFF9CD69A) else Color(0xFF2E7D32),
                Tok.Comment to scheme.outline,
                Tok.Number to scheme.tertiary,
                Tok.Type to if (dark) Color(0xFFE6B673) else Color(0xFF8D5A00),
            )
        }
    // 着色在后台算，先显示纯文本
    val styled by
        produceState(AnnotatedString(b.text), b.text, b.lang, colors) {
            value =
                withContext(Dispatchers.Default) {
                    buildAnnotatedString {
                        append(b.text)
                        CodeLexer.lex(b.text, b.lang).forEach { sp ->
                            colors[sp.kind]?.let { c ->
                                addStyle(
                                    SpanStyle(
                                        color = c,
                                        fontStyle =
                                            if (sp.kind == Tok.Comment) FontStyle.Italic
                                            else FontStyle.Normal,
                                        fontWeight =
                                            if (sp.kind == Tok.Keyword) FontWeight.SemiBold
                                            else null,
                                    ),
                                    sp.start,
                                    sp.end,
                                )
                            }
                        }
                    }
                }
        }
    val lines = remember(b.text) { b.text.count { it == '\n' } + 1 }
    val numbers = remember(lines) { (1..lines).joinToString("\n") }
    val codeStyle =
        MaterialTheme.typography.bodyMedium.copy(
            fontFamily = FontFamily.Monospace,
            fontSize = 13.5.sp,
            lineHeight = 21.sp,
            color = scheme.onSurface,
        )
    Column(
        Modifier.fillMaxWidth()
            .clip(RoundedCornerShape(Radius.l))
            .background(scheme.surfaceContainerHighest)
    ) {
        Row(
            Modifier.fillMaxWidth().padding(start = Space.l, end = Space.xs),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Text(
                CodeLexer.label(b.lang),
                style = MaterialTheme.typography.labelLarge,
                color = scheme.onSurfaceVariant,
                modifier = Modifier.weight(1f),
            )
            Text("$lines 行", style = MaterialTheme.typography.labelMedium, color = scheme.outline)
            Box(
                Modifier.size(48.dp).clip(CircleShape).clickable {
                    ctx.getSystemService(ClipboardManager::class.java)
                        ?.setPrimaryClip(ClipData.newPlainText("代码", b.text))
                    copied = true
                    act.onCopied()
                },
                contentAlignment = Alignment.Center,
            ) {
                androidx.compose.animation.AnimatedContent(copied, label = "copy") { ok ->
                    Icon(
                        if (ok) Icons.Rounded.Check else Icons.Rounded.ContentCopy,
                        if (ok) "已复制" else "复制代码",
                        tint = if (ok) scheme.primary else scheme.onSurfaceVariant,
                        modifier = Modifier.size(18.dp),
                    )
                }
            }
        }
        Row(
            Modifier.horizontalScroll(rememberScrollState())
                .padding(end = Space.l, bottom = Space.l)
        ) {
            Text(
                numbers,
                style = codeStyle.copy(color = scheme.outline, textAlign = TextAlign.End),
                modifier = Modifier.padding(start = Space.m, end = Space.m),
            )
            Text(styled, style = codeStyle, softWrap = false)
        }
    }
}

// 表格：所有行共用列宽（取各列最宽内容，限制在上下限内），总宽不足时按比例撑满，超出时整表横向滚动；表头整行着色，空行不显示
@Composable
private fun TableBlock(
    b: Md.Table,
    accent: Color,
    body: TextStyle,
    codeBg: Color,
    mark: Color,
    act: MdActions,
) {
    val scheme = MaterialTheme.colorScheme
    val buzz = rememberBuzz()
    val rows = remember(b) { (listOf(b.head) + b.rows.filter { r -> r.any { it.isNotBlank() } }) }
    val cols = maxOf(b.head.size, rows.maxOfOrNull { it.size } ?: 0).coerceAtLeast(1)
    val cells =
        remember(b, accent) {
            rows.map { row ->
                List(cols) { c -> inlineMd(row.getOrElse(c) { "" }, accent, codeBg, mark, act) }
            }
        }
    val head = accent.copy(alpha = HeadTint)
    val zebra = scheme.surfaceContainerLow
    val line = scheme.outlineVariant
    val shape = RoundedCornerShape(Radius.l)
    var bands by remember(b) { mutableStateOf(IntArray(0)) }
    Column(Modifier.fillMaxWidth()) {
        BoxWithConstraints(Modifier.fillMaxWidth().clip(shape).border(1.dp, line, shape)) {
            val avail = constraints.maxWidth
            val density = LocalDensity.current
            val minCol = with(density) { CellMin.roundToPx() }
            val maxCol = with(density) { CellMax.roundToPx() }
            Box(Modifier.horizontalScroll(rememberScrollState())) {
                androidx.compose.ui.layout.Layout(
                    content = {
                        cells.forEachIndexed { r, row ->
                            row.forEachIndexed { c, text ->
                                Text(
                                    text,
                                    style =
                                        body.copy(
                                            fontWeight =
                                                if (r == 0) FontWeight.SemiBold
                                                else FontWeight.Normal,
                                            fontSize = CellText,
                                        ),
                                    textAlign =
                                        when (b.align.getOrElse(c) { 0 }) {
                                            1 -> TextAlign.Center
                                            2 -> TextAlign.End
                                            else -> TextAlign.Start
                                        },
                                    modifier =
                                        Modifier.padding(horizontal = Space.m, vertical = Space.s),
                                )
                            }
                        }
                    },
                    modifier =
                        Modifier.drawBehind {
                            // 表头整行着色，正文隔行浅底，行间一条细分隔线
                            var y = 0f
                            bands.forEachIndexed { r, h ->
                                if (r == 0)
                                    drawRect(head, Offset(0f, y), Size(size.width, h.toFloat()))
                                else if (r % 2 == 0)
                                    drawRect(zebra, Offset(0f, y), Size(size.width, h.toFloat()))
                                if (r > 0)
                                    drawLine(
                                        line,
                                        Offset(0f, y),
                                        Offset(size.width, y),
                                        strokeWidth = 1f,
                                    )
                                y += h
                            }
                        },
                ) { ms, _ ->
                    val widths =
                        IntArray(cols) { c ->
                            (0 until cells.size)
                                .maxOf { r -> ms[r * cols + c].maxIntrinsicWidth(Int.MAX_VALUE) }
                                .coerceIn(minCol, maxCol)
                        }
                    val total = widths.sum()
                    if (total < avail) {
                        val extra = avail - total
                        var given = 0
                        for (c in 0 until cols) {
                            val add =
                                if (c == cols - 1) extra - given else extra * widths[c] / total
                            widths[c] += add
                            given += add
                        }
                    }
                    val placed = ms.mapIndexed { i, m ->
                        m.measure(
                            Constraints(minWidth = widths[i % cols], maxWidth = widths[i % cols])
                        )
                    }
                    val heights =
                        IntArray(cells.size) { r ->
                            (0 until cols).maxOf { c -> placed[r * cols + c].height }
                        }
                    bands = heights
                    val w = widths.sum()
                    val h = heights.sum()
                    layout(w, h) {
                        var y = 0
                        for (r in cells.indices) {
                            var x = 0
                            for (c in 0 until cols) {
                                placed[r * cols + c].place(
                                    x,
                                    y + (heights[r] - placed[r * cols + c].height) / 2,
                                )
                                x += widths[c]
                            }
                            y += heights[r]
                        }
                    }
                }
            }
        }
        act.onTable?.let { edit ->
            TextButton(
                onClick = {
                    buzz(Buzz.Tap)
                    edit(b)
                },
                modifier = Modifier.align(Alignment.End),
                contentPadding = ButtonDefaults.TextButtonWithIconContentPadding,
            ) {
                Icon(Icons.Rounded.Edit, null, Modifier.size(ButtonDefaults.IconSize))
                Spacer(Modifier.width(ButtonDefaults.IconSpacing))
                Text("编辑表格")
            }
        }
    }
}

private val CellMin = 72.dp
private val CellMax = 260.dp
private val CellText = 15.sp
private const val HeadTint = 0.10f
