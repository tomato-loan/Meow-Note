package com.tomato.miaoji.ui.editor

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.expandVertically
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.shrinkVertically
import androidx.compose.animation.togetherWith
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.FormatIndentDecrease
import androidx.compose.material.icons.automirrored.rounded.FormatIndentIncrease
import androidx.compose.material.icons.automirrored.rounded.FormatListBulleted
import androidx.compose.material.icons.automirrored.rounded.Toc
import androidx.compose.material.icons.rounded.AccessTime
import androidx.compose.material.icons.rounded.AddLink
import androidx.compose.material.icons.rounded.AddPhotoAlternate
import androidx.compose.material.icons.rounded.BorderColor
import androidx.compose.material.icons.rounded.Brush
import androidx.compose.material.icons.rounded.CheckBox
import androidx.compose.material.icons.rounded.Code
import androidx.compose.material.icons.rounded.Dashboard
import androidx.compose.material.icons.rounded.DataObject
import androidx.compose.material.icons.rounded.DocumentScanner
import androidx.compose.material.icons.rounded.Event
import androidx.compose.material.icons.rounded.FindReplace
import androidx.compose.material.icons.rounded.FormatBold
import androidx.compose.material.icons.rounded.FormatItalic
import androidx.compose.material.icons.rounded.FormatListNumbered
import androidx.compose.material.icons.rounded.FormatQuote
import androidx.compose.material.icons.rounded.FormatStrikethrough
import androidx.compose.material.icons.rounded.HorizontalRule
import androidx.compose.material.icons.rounded.Keyboard
import androidx.compose.material.icons.rounded.KeyboardHide
import androidx.compose.material.icons.rounded.Lightbulb
import androidx.compose.material.icons.rounded.Link
import androidx.compose.material.icons.rounded.Mic
import androidx.compose.material.icons.rounded.PhotoCamera
import androidx.compose.material.icons.rounded.Superscript
import androidx.compose.material.icons.rounded.TableChart
import androidx.compose.material.icons.rounded.Tag
import androidx.compose.material.icons.rounded.TextFields
import androidx.compose.material.icons.rounded.Title
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import com.tomato.miaoji.ui.kit.Buzz
import com.tomato.miaoji.ui.kit.pressScale
import com.tomato.miaoji.ui.kit.rememberBuzz
import com.tomato.miaoji.ui.kit.rise
import com.tomato.miaoji.ui.kit.tapped
import com.tomato.miaoji.ui.theme.Dim
import com.tomato.miaoji.ui.theme.Motion
import com.tomato.miaoji.ui.theme.Radius
import com.tomato.miaoji.ui.theme.Space

data class Tool(
    val id: String,
    val label: String,
    val icon: ImageVector? = null,
    val glyph: String? = null,
    val keys: String = "",
)

object Tools {
    val h1 = Tool("h1", "一级标题", glyph = "H1", keys = "bt1 标题 heading")
    val h2 = Tool("h2", "二级标题", glyph = "H2", keys = "bt2 标题 heading")
    val h3 = Tool("h3", "三级标题", glyph = "H3", keys = "bt3 标题 heading")
    val h4 = Tool("h4", "四级标题", glyph = "H4", keys = "bt4")
    val h5 = Tool("h5", "五级标题", glyph = "H5", keys = "bt5")
    val h6 = Tool("h6", "六级标题", glyph = "H6", keys = "bt6")
    val heading = Tool("heading", "标题", Icons.Rounded.Title)
    val bold = Tool("bold", "粗体", Icons.Rounded.FormatBold, keys = "ct jc 加粗")
    val italic = Tool("italic", "斜体", Icons.Rounded.FormatItalic, keys = "xt")
    val strike = Tool("strike", "删除线", Icons.Rounded.FormatStrikethrough, keys = "scx")
    val mark = Tool("mark", "高亮", Icons.Rounded.BorderColor, keys = "gl")
    val code = Tool("code", "行内代码", Icons.Rounded.Code, keys = "dm")
    val sup = Tool("sup", "上标", Icons.Rounded.Superscript, keys = "sb")
    val quote = Tool("quote", "引用", Icons.Rounded.FormatQuote, keys = "yy")
    val callout = Tool("callout", "提示块", Icons.Rounded.Lightbulb, keys = "tsk callout")
    val codeBlock = Tool("codeblock", "代码块", Icons.Rounded.DataObject, keys = "dmk")
    val rule = Tool("rule", "分割线", Icons.Rounded.HorizontalRule, keys = "fgx")
    val table = Tool("table", "表格", Icons.Rounded.TableChart, keys = "bg")
    val bullet =
        Tool("bullet", "无序列表", Icons.AutoMirrored.Rounded.FormatListBulleted, keys = "lb wx")
    val ordered = Tool("ordered", "有序列表", Icons.Rounded.FormatListNumbered, keys = "bh yx")
    val task = Tool("task", "待办清单", Icons.Rounded.CheckBox, keys = "db qd todo")
    val indent = Tool("indent", "缩进", Icons.AutoMirrored.Rounded.FormatIndentIncrease, keys = "sj")
    val outdent =
        Tool("outdent", "取消缩进", Icons.AutoMirrored.Rounded.FormatIndentDecrease, keys = "qxsj")
    val link = Tool("link", "链接", Icons.Rounded.Link, keys = "lj")
    val wiki = Tool("wiki", "双向链接", Icons.Rounded.AddLink, keys = "sxlj wiki")
    val tag = Tool("tag", "标签", Icons.Rounded.Tag, keys = "bq")
    val image = Tool("image", "图片", Icons.Rounded.AddPhotoAlternate, keys = "tp")
    val camera = Tool("camera", "拍照", Icons.Rounded.PhotoCamera, keys = "pz")
    val scan = Tool("scan", "拍照识字", Icons.Rounded.DocumentScanner, keys = "pzsz sz ocr")
    val sketch = Tool("sketch", "涂鸦", Icons.Rounded.Brush, keys = "ty")
    val voice = Tool("voice", "语音输入", Icons.Rounded.Mic, keys = "yy sr")
    val date = Tool("date", "日期", Icons.Rounded.Event, keys = "rq")
    val time = Tool("time", "时间", Icons.Rounded.AccessTime, keys = "sj")
    val template = Tool("template", "模板", Icons.Rounded.Dashboard, keys = "mb")
    val find = Tool("find", "查找替换", Icons.Rounded.FindReplace, keys = "cz th")
    val outline = Tool("outline", "大纲", Icons.AutoMirrored.Rounded.Toc, keys = "dg ml")

    val primary =
        listOf(
            heading,
            bold,
            task,
            bullet,
            ordered,
            quote,
            codeBlock,
            link,
            image,
            scan,
            voice,
            italic,
            strike,
            mark,
        )

    val groups =
        listOf(
            "标题" to listOf(h1, h2, h3, h4, h5, h6),
            "文字" to listOf(bold, italic, strike, mark, code, sup),
            "段落" to listOf(quote, callout, codeBlock, rule, table),
            "列表" to listOf(task, bullet, ordered, indent, outdent),
            "插入" to
                listOf(link, wiki, tag, image, camera, scan, sketch, voice, date, time, template),
            "工具" to listOf(outline, find),
        )

    val slash =
        listOf(
            h1,
            h2,
            h3,
            task,
            bullet,
            ordered,
            quote,
            callout,
            codeBlock,
            table,
            rule,
            image,
            camera,
            scan,
            sketch,
            voice,
            date,
            time,
            template,
            wiki,
            tag,
        )

    fun match(q: String): List<Tool> {
        if (q.isEmpty()) return slash
        val k = q.lowercase()
        return slash.filter {
            k in it.label || k in it.keys || it.glyph?.lowercase()?.contains(k) == true
        }
    }
}

// 编辑工具栏：左侧工具箱切换完整面板，中间常用项横滑，右侧键盘键始终在位，图标随键盘状态变换
@Composable
fun EditorToolbar(
    panel: Boolean,
    keyboardOpen: Boolean,
    toolboxModifier: Modifier,
    onPanel: () -> Unit,
    onKeyboard: () -> Unit,
    onTool: (Tool) -> Unit,
) {
    val scheme = MaterialTheme.colorScheme
    val buzz = rememberBuzz()
    Row(
        Modifier.fillMaxWidth().height(ToolbarHeight).padding(horizontal = Space.s),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Box(toolboxModifier) {
            PanelToggle(panel) {
                buzz(if (panel) Buzz.Off else Buzz.On)
                onPanel()
            }
        }
        Spacer(Modifier.width(Space.xs))
        Box(Modifier.size(1.dp, Dim.icon).background(scheme.outlineVariant))
        Row(
            Modifier.weight(1f)
                .horizontalScroll(rememberScrollState())
                .padding(horizontal = Space.xs),
            horizontalArrangement = Arrangement.spacedBy(Space.xxs),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Tools.primary.forEach { t ->
                ToolButton(
                    t,
                    onClick = {
                        buzz(Buzz.Key)
                        onTool(t)
                    },
                )
            }
        }
        Box(Modifier.size(1.dp, Dim.icon).background(scheme.outlineVariant))
        Spacer(Modifier.width(Space.xs))
        KeyboardKey(keyboardOpen) {
            buzz(Buzz.Tap)
            onKeyboard()
        }
    }
}

private val ToolbarHeight = 56.dp
private val ToolSize = 44.dp

// 键盘键：键盘在场时为收起，不在场时为弹出；图标翻转过渡，表示方向相反
@Composable
private fun KeyboardKey(open: Boolean, onClick: () -> Unit) {
    val scheme = MaterialTheme.colorScheme
    val source = remember { com.tomato.miaoji.ui.kit.HeldInteractionSource() }
    val turn by animateFloatAsState(if (open) 0f else 180f, Motion.defaultSpatial(), label = "kbk")
    Box(
        Modifier.size(ToolSize)
            .pressScale(source, 0.86f)
            .clip(RoundedCornerShape(Radius.m))
            .clickable(
                interactionSource = source,
                indication = androidx.compose.material3.ripple(),
                onClick = tapped(action = onClick),
            ),
        contentAlignment = Alignment.Center,
    ) {
        Icon(
            if (turn < 90f) Icons.Rounded.KeyboardHide else Icons.Rounded.Keyboard,
            if (open) "收起键盘" else "弹出键盘",
            tint = scheme.onSurfaceVariant,
            modifier =
                Modifier.size(22.dp).graphicsLayer {
                    rotationX = if (turn < 90f) turn else turn - 180f
                },
        )
    }
}

@Composable
private fun PanelToggle(open: Boolean, onClick: () -> Unit) {
    val scheme = MaterialTheme.colorScheme
    val source = remember { com.tomato.miaoji.ui.kit.HeldInteractionSource() }
    val bg by
        androidx.compose.animation.animateColorAsState(
            if (open) scheme.primary else scheme.secondaryContainer,
            Motion.defaultEffects(),
            label = "pt",
        )
    val fg by
        androidx.compose.animation.animateColorAsState(
            if (open) scheme.onPrimary else scheme.onSecondaryContainer,
            Motion.defaultEffects(),
            label = "ptf",
        )
    val corner by
        androidx.compose.animation.core.animateDpAsState(
            if (open) Radius.m else ToolSize / 2,
            Motion.fastSpatial(),
            label = "ptc",
        )
    Box(
        Modifier.size(ToolSize)
            .pressScale(source, 0.88f)
            .clip(RoundedCornerShape(corner))
            .background(bg)
            .clickable(
                interactionSource = source,
                indication = androidx.compose.material3.ripple(),
                onClick = tapped(action = onClick),
            ),
        contentAlignment = Alignment.Center,
    ) {
        androidx.compose.animation.AnimatedContent(
            open,
            transitionSpec = {
                (androidx.compose.animation.scaleIn(Motion.bouncy(), 0.4f) + fadeIn()).togetherWith(
                    androidx.compose.animation.scaleOut(Motion.fastSpatial(), 0.4f) + fadeOut()
                )
            },
            label = "pti",
        ) { o ->
            Icon(
                if (o) Icons.Rounded.Keyboard else Icons.Rounded.TextFields,
                if (o) "返回键盘" else "展开工具箱",
                tint = fg,
                modifier = Modifier.size(22.dp),
            )
        }
    }
}

@Composable
fun ToolButton(t: Tool, selected: Boolean = false, onClick: () -> Unit) {
    val scheme = MaterialTheme.colorScheme
    val source = remember { com.tomato.miaoji.ui.kit.HeldInteractionSource() }
    Box(
        Modifier.size(44.dp)
            .pressScale(source, 0.86f)
            .clip(RoundedCornerShape(Radius.m))
            .background(
                if (selected) scheme.secondaryContainer
                else androidx.compose.ui.graphics.Color.Transparent
            )
            .clickable(
                interactionSource = source,
                indication = androidx.compose.material3.ripple(),
                onClick = tapped(action = onClick),
            ),
        contentAlignment = Alignment.Center,
    ) {
        if (t.icon != null)
            Icon(t.icon, t.label, tint = scheme.onSurfaceVariant, modifier = Modifier.size(22.dp))
        else
            Text(
                t.glyph ?: "",
                style = MaterialTheme.typography.titleSmall,
                fontWeight = FontWeight.Black,
                color = scheme.onSurfaceVariant,
            )
    }
}

// 完整格式面板：填满键盘让出的空间，按用途分组，入场错峰
@OptIn(ExperimentalLayoutApi::class)
@Composable
fun FormatPanel(visible: Boolean, onTool: (Tool) -> Unit) {
    AnimatedVisibility(
        visible,
        enter = fadeIn(Motion.defaultEffects()),
        exit = fadeOut(Motion.fastEffects()),
    ) {
        val scheme = MaterialTheme.colorScheme
        val buzz = rememberBuzz()
        androidx.compose.foundation.layout.BoxWithConstraints(Modifier.fillMaxSize()) {
            val cols = (maxWidth / 80.dp).toInt().coerceIn(4, 9)
            Column(
                Modifier.fillMaxSize()
                    .verticalScroll(rememberScrollState())
                    .padding(horizontal = Space.l, vertical = Space.s)
            ) {
                var n = 0
                Tools.groups.forEach { (name, tools) ->
                    Text(
                        name,
                        style = MaterialTheme.typography.labelLarge,
                        color = scheme.primary,
                        modifier =
                            Modifier.padding(start = Space.xs, top = Space.m, bottom = Space.s),
                    )
                    tools.chunked(cols).forEach { row ->
                        Row(
                            Modifier.fillMaxWidth().padding(bottom = Space.s),
                            horizontalArrangement = Arrangement.spacedBy(Space.s),
                        ) {
                            row.forEach { t ->
                                val i = n++
                                PanelCell(t, Modifier.weight(1f).rise(i, visible)) {
                                    buzz(Buzz.Key)
                                    onTool(t)
                                }
                            }
                            repeat(cols - row.size) { Spacer(Modifier.weight(1f)) }
                        }
                    }
                }
                Spacer(Modifier.height(Space.l))
            }
        }
    }
}

@Composable
private fun PanelCell(t: Tool, modifier: Modifier, onClick: () -> Unit) {
    val scheme = MaterialTheme.colorScheme
    val source = remember { com.tomato.miaoji.ui.kit.HeldInteractionSource() }
    Column(
        modifier
            .pressScale(source, 0.9f)
            .clip(RoundedCornerShape(Radius.l))
            .background(scheme.surfaceContainerHighest)
            .clickable(
                interactionSource = source,
                indication = androidx.compose.material3.ripple(),
                onClick = tapped(action = onClick),
            )
            .padding(horizontal = Space.xs, vertical = Space.m),
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.spacedBy(Space.xs),
    ) {
        if (t.icon != null)
            Icon(t.icon, null, tint = scheme.onSurface, modifier = Modifier.size(24.dp))
        else
            Text(
                t.glyph ?: "",
                style = MaterialTheme.typography.titleMedium,
                fontWeight = FontWeight.Black,
                color = scheme.onSurface,
            )
        Text(
            t.label,
            style = MaterialTheme.typography.labelMedium,
            color = scheme.onSurfaceVariant,
            maxLines = 1,
        )
    }
}

// 斜杠命令面板：输入 / 后按关键词或拼音首字母过滤
@Composable
fun SlashPalette(query: String?, onPick: (Tool) -> Unit) {
    val list = remember(query) { query?.let { Tools.match(it) }.orEmpty() }
    AnimatedVisibility(
        query != null && list.isNotEmpty(),
        enter =
            fadeIn(Motion.fastEffects()) +
                expandVertically(Motion.fastSpatial(), expandFrom = Alignment.Bottom),
        exit =
            fadeOut(Motion.fastEffects()) +
                shrinkVertically(Motion.calmSpatial(), shrinkTowards = Alignment.Bottom),
    ) {
        val scheme = MaterialTheme.colorScheme
        Surface(
            color = scheme.surfaceContainerHigh,
            shape = RoundedCornerShape(Radius.xl),
            shadowElevation = 6.dp,
            modifier = Modifier.padding(horizontal = Space.l, vertical = Space.s).fillMaxWidth(),
        ) {
            Column(
                Modifier.heightIn(max = 232.dp)
                    .verticalScroll(rememberScrollState())
                    .padding(vertical = Space.s)
            ) {
                list.forEachIndexed { i, t ->
                    Row(
                        Modifier.fillMaxWidth()
                            .clickable { onPick(t) }
                            .heightIn(min = 48.dp)
                            .padding(horizontal = Space.l),
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        Box(
                            Modifier.size(32.dp)
                                .clip(RoundedCornerShape(Radius.s))
                                .background(
                                    if (i == 0) scheme.primaryContainer
                                    else scheme.surfaceContainerHighest
                                ),
                            contentAlignment = Alignment.Center,
                        ) {
                            if (t.icon != null)
                                Icon(
                                    t.icon,
                                    null,
                                    tint =
                                        if (i == 0) scheme.onPrimaryContainer
                                        else scheme.onSurfaceVariant,
                                    modifier = Modifier.size(18.dp),
                                )
                            else
                                Text(
                                    t.glyph ?: "",
                                    style = MaterialTheme.typography.labelLarge,
                                    fontWeight = FontWeight.Black,
                                    color =
                                        if (i == 0) scheme.onPrimaryContainer
                                        else scheme.onSurfaceVariant,
                                )
                        }
                        Spacer(Modifier.width(Space.m))
                        Text(t.label, style = MaterialTheme.typography.bodyLarge)
                    }
                }
            }
        }
    }
}

@Composable
fun Pill(text: String, selected: Boolean, onClick: () -> Unit) {
    val scheme = MaterialTheme.colorScheme
    Box(
        Modifier.clip(CircleShape)
            .background(if (selected) scheme.secondaryContainer else scheme.surfaceContainerHighest)
            .clickable(onClick = tapped(action = onClick))
            .heightIn(min = 36.dp)
            .padding(horizontal = Space.m),
        contentAlignment = Alignment.Center,
    ) {
        Text(
            text,
            style = MaterialTheme.typography.labelLarge,
            color = if (selected) scheme.onSecondaryContainer else scheme.onSurfaceVariant,
        )
    }
}
