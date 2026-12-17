package com.tomato.miaoji.ui.screens

import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.selection.selectable
import androidx.compose.foundation.selection.selectableGroup
import androidx.compose.foundation.selection.toggleable
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.ui.draw.clip
import com.tomato.miaoji.MiaojiApp
import com.tomato.miaoji.data.DiaryStyle
import com.tomato.miaoji.data.HomeCard
import com.tomato.miaoji.ui.kit.*
import com.tomato.miaoji.ui.theme.*

@Composable
fun HomeCardsSheet(onDismiss: () -> Unit) {
    val prefs = MiaojiApp.instance.prefs
    val settings by prefs.settings.collectAsState()
    val cards = remember(settings.cardOrder) { HomeCard.ordered(settings.cardOrder) }
    val sheet = rememberSheetState(onDismiss)
    val buzz = rememberBuzz()
    fun move(from: Int, to: Int) {
        val next = cards.toMutableList().apply { add(to, removeAt(from)) }
        prefs.update { it.copy(cardOrder = next.joinToString(",") { card -> card.name }) }
    }
    MiaoSheet(sheet) {
        Row(Modifier.fillMaxWidth().padding(horizontal = Space.l), verticalAlignment = Alignment.CenterVertically) {
            Text("首页卡片", style = MaterialTheme.typography.titleLarge, modifier = Modifier.weight(1f))
            TextButton(onClick = tapped { prefs.update { it.copy(cardOrder = "", hiddenCards = emptySet()) } }) { Text("恢复默认") }
        }
        LazyColumn(Modifier.fillMaxWidth().weight(1f, fill = false), contentPadding = PaddingValues(horizontal = Space.s, vertical = Space.s)) {
            itemsIndexed(cards, key = { _, card -> card.name }, contentType = { _, _ -> "card" }) { index, card ->
                val visible = card.name !in settings.hiddenCards
                Row(Modifier.fillMaxWidth().animateItem(), verticalAlignment = Alignment.CenterVertically) {
                    Row(Modifier.weight(1f).heightIn(min = Dim.row).toggleable(visible, role = Role.Checkbox) { checked ->
                        buzz(if (checked) Buzz.On else Buzz.Off)
                        prefs.update { it.copy(hiddenCards = if (checked) it.hiddenCards - card.name else it.hiddenCards + card.name) }
                    }, verticalAlignment = Alignment.CenterVertically) {
                        Checkbox(visible, onCheckedChange = null, modifier = Modifier.padding(horizontal = Space.m))
                        Text(card.label, style = MaterialTheme.typography.titleMedium, modifier = Modifier.weight(1f))
                    }
                    IconButton(enabled = index > 0, onClick = tapped { move(index, index - 1) }) { Icon(Icons.Rounded.ArrowUpward, "上移${card.label}") }
                    IconButton(enabled = index < cards.lastIndex, onClick = tapped { move(index, index + 1) }) { Icon(Icons.Rounded.ArrowDownward, "下移${card.label}") }
                }
            }
        }
        Button(onClick = tapped { sheet.close() }, modifier = Modifier.fillMaxWidth().padding(horizontal = Space.l, vertical = Space.s).heightIn(min = Dim.touch)) { Text("完成") }
    }
}

// 今日日记格式：每种格式一张可选卡片，卡片里直接预览写日记时会自动填入的内容；点选即保存，选中卡片换成次色容器并亮出勾
@Composable
fun DiaryStyleSheet(onDismiss: () -> Unit) {
    val prefs = MiaojiApp.instance.prefs
    val settings by prefs.settings.collectAsState()
    val sheet = rememberSheetState(onDismiss)
    val buzz = rememberBuzz()
    // 点选即保存：先让勾和选中色走完，再自动收起，不需要额外的“完成”按钮
    var picked by remember { mutableIntStateOf(0) }
    LaunchedEffect(picked) { if (picked > 0) { kotlinx.coroutines.delay(DiaryCloseDelay); sheet.close() } }
    // 矮屏（横屏手机）收起预览，只留图标、名称和一句说明，三种格式一屏内都能看到、点到
    val compact = androidx.compose.ui.platform.LocalConfiguration.current.screenHeightDp < CompactHeightDp
    MiaoSheet(sheet) {
        LazyColumn(
            Modifier.fillMaxWidth().weight(1f, fill = false).selectableGroup(),
            contentPadding = PaddingValues(start = Space.page, end = Space.page, bottom = Space.l),
            verticalArrangement = Arrangement.spacedBy(Space.m),
        ) {
            item(key = "title", contentType = "heading") {
                Column(Modifier.padding(start = Space.xs, bottom = Space.xs)) {
                    Text("今日日记格式", style = MaterialTheme.typography.titleLarge)
                    Text("点一下即可切换，只影响之后新建的今日日记", style = MaterialTheme.typography.bodyMedium,
                        color = MaterialTheme.colorScheme.onSurfaceVariant, modifier = Modifier.padding(top = Space.xxs))
                }
            }
            itemsIndexed(DiaryStyle.entries, key = { _, style -> style.name }, contentType = { _, _ -> "style" }) { _, style ->
                DiaryStyleCard(style, settings.diaryStyle == style, compact) {
                    if (settings.diaryStyle != style) { buzz(Buzz.Segment); prefs.update { it.copy(diaryStyle = style) } }
                    picked++
                }
            }
        }
    }
}

private val DiaryStyle.icon get() = when (this) {
    DiaryStyle.Classic -> Icons.Rounded.QuestionAnswer
    DiaryStyle.Line -> Icons.Rounded.ShortText
    DiaryStyle.Evening -> Icons.Rounded.Bedtime
}

private val DiaryStyle.hint get() = when (this) {
    DiaryStyle.Classic -> "三个问题带你回顾这一天"
    DiaryStyle.Line -> "只放一个标签，想写多少写多少"
    DiaryStyle.Evening -> "睡前复盘，顺手写下明天的待办"
}

@Composable
private fun DiaryStyleCard(style: DiaryStyle, selected: Boolean, compact: Boolean, onClick: () -> Unit) {
    val scheme = MaterialTheme.colorScheme
    val source = remember { androidx.compose.foundation.interaction.MutableInteractionSource() }
    val bg by androidx.compose.animation.animateColorAsState(if (selected) scheme.secondaryContainer else scheme.surfaceContainerLow, Motion.defaultEffects(), label = "dsBg")
    val ring by androidx.compose.animation.animateColorAsState(if (selected) scheme.primary else androidx.compose.ui.graphics.Color.Transparent, Motion.defaultEffects(), label = "dsRing")
    val fg = if (selected) scheme.onSecondaryContainer else scheme.onSurface
    val shape = androidx.compose.foundation.shape.RoundedCornerShape(Radius.xl)
    Column(
        Modifier.fillMaxWidth().pressScale(source, 0.98f).clip(shape)
            .background(bg).border(androidx.compose.ui.unit.Dp(2f), ring, shape)
            .selectable(selected, interactionSource = source, indication = ripple(), role = Role.RadioButton, onClick = onClick)
            .padding(Space.l),
    ) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            IconTile(style.icon, tint = if (selected) scheme.onPrimary else scheme.onSecondaryContainer, container = if (selected) scheme.primary else scheme.secondaryContainer)
            Column(Modifier.weight(1f).padding(horizontal = Space.m)) {
                Text(style.label, style = MaterialTheme.typography.titleMedium, color = fg)
                Text(style.hint, style = MaterialTheme.typography.bodyMedium, color = if (selected) fg.copy(alpha = 0.8f) else scheme.onSurfaceVariant)
            }
            androidx.compose.animation.AnimatedVisibility(
                selected,
                enter = androidx.compose.animation.scaleIn(Motion.fastSpatial()) + androidx.compose.animation.fadeIn(Motion.fastEffects()),
                exit = androidx.compose.animation.scaleOut(Motion.fastSpatial()) + androidx.compose.animation.fadeOut(Motion.fastEffects()),
            ) { Icon(Icons.Rounded.CheckCircle, "已选", tint = scheme.primary) }
        }
        androidx.compose.animation.AnimatedVisibility(
            !compact,
            enter = androidx.compose.animation.expandVertically(Motion.defaultSpatial()) + androidx.compose.animation.fadeIn(Motion.defaultEffects()),
            exit = androidx.compose.animation.shrinkVertically(Motion.defaultSpatial()) + androidx.compose.animation.fadeOut(Motion.defaultEffects()),
        ) { DiaryPreview(style.body(), Modifier.padding(top = Space.m)) }
    }
}

// 模板预览：标签行、小标题、待办框按日记里的样子缩小显示，空行折叠
@Composable
private fun DiaryPreview(body: String, modifier: Modifier) {
    val scheme = MaterialTheme.colorScheme
    val lines = remember(body) { body.lines().map { it.trimEnd() }.filter { it.isNotBlank() }.take(PreviewLines) }
    Column(
        modifier.fillMaxWidth().clip(androidx.compose.foundation.shape.RoundedCornerShape(Radius.m)).background(scheme.surfaceContainerLowest.copy(alpha = 0.7f))
            .padding(horizontal = Space.m, vertical = Space.s)
            .clearAndSetSemantics { contentDescription = "预览：" + lines.joinToString("，") { it.trimStart('#', ' ', '-', '[', ']') } },
        verticalArrangement = Arrangement.spacedBy(Space.xxs),
    ) {
        lines.forEach { l ->
            when {
                l.startsWith("## ") -> Text(l.removePrefix("## "), style = MaterialTheme.typography.titleSmall, color = scheme.onSurface)
                l.startsWith("#") -> Row(horizontalArrangement = Arrangement.spacedBy(Space.xs)) {
                    l.split(" ").filter { it.startsWith("#") }.forEach { Tag(it, tint = scheme.primary) }
                }
                l.startsWith("- [ ]") -> Row(verticalAlignment = Alignment.CenterVertically) {
                    Icon(Icons.Rounded.RadioButtonUnchecked, null, tint = scheme.outline, modifier = Modifier.size(Dim.iconXs))
                    Spacer(Modifier.size(Space.xs))
                    Text(l.removePrefix("- [ ]").trim().ifEmpty { "待办" }, style = MaterialTheme.typography.bodySmall, color = scheme.onSurfaceVariant)
                }
                else -> Text(l, style = MaterialTheme.typography.bodySmall, color = scheme.onSurfaceVariant)
            }
        }
        if (lines.size == 1) Text("从这里开始写……", style = MaterialTheme.typography.bodySmall, color = scheme.outline)
    }
}

// 选中后自动收起前的停留时长（毫秒），让选中动效能被看清
private const val DiaryCloseDelay = 320L

// 低于此高度（dp）视为矮屏，日记格式卡片不显示预览
private const val CompactHeightDp = 480

// 预览最多显示的非空行数
private const val PreviewLines = 6
