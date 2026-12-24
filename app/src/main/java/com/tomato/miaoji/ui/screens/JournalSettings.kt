package com.tomato.miaoji.ui.screens

import androidx.compose.animation.togetherWith
import androidx.compose.foundation.background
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
import androidx.compose.ui.draw.clip
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.semantics.contentDescription
import com.tomato.miaoji.MiaojiApp
import com.tomato.miaoji.data.DiaryStyle
import com.tomato.miaoji.data.HomeCard
import com.tomato.miaoji.ui.kit.*
import com.tomato.miaoji.ui.kit.Button
import com.tomato.miaoji.ui.kit.IconButton
import com.tomato.miaoji.ui.kit.TextButton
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
        Row(
            Modifier.fillMaxWidth().padding(horizontal = Space.l),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Text(
                "首页卡片",
                style = MaterialTheme.typography.titleLarge,
                modifier = Modifier.weight(1f),
            )
            TextButton(
                onClick =
                    tapped { prefs.update { it.copy(cardOrder = "", hiddenCards = emptySet()) } }
            ) {
                Text("恢复默认")
            }
        }
        LazyColumn(
            Modifier.fillMaxWidth().weight(1f, fill = false),
            contentPadding = PaddingValues(horizontal = Space.s, vertical = Space.s),
        ) {
            itemsIndexed(cards, key = { _, card -> card.name }, contentType = { _, _ -> "card" }) {
                index,
                card ->
                val visible = card.name !in settings.hiddenCards
                Row(
                    Modifier.fillMaxWidth().animateItem(fadeInSpec = Motion.itemFadeIn, placementSpec = Motion.offsetSpatial, fadeOutSpec = Motion.itemFadeOut),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    Row(
                        Modifier.weight(1f).heightIn(min = Dim.row).toggleable(
                            visible,
                            role = Role.Checkbox,
                        ) { checked ->
                            buzz(if (checked) Buzz.On else Buzz.Off)
                            prefs.update {
                                it.copy(
                                    hiddenCards =
                                        if (checked) it.hiddenCards - card.name
                                        else it.hiddenCards + card.name
                                )
                            }
                        },
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        Checkbox(
                            visible,
                            onCheckedChange = null,
                            modifier = Modifier.padding(horizontal = Space.m),
                        )
                        Text(
                            card.label,
                            style = MaterialTheme.typography.titleMedium,
                            modifier = Modifier.weight(1f),
                        )
                    }
                    IconButton(enabled = index > 0, onClick = tapped { move(index, index - 1) }) {
                        Icon(Icons.Rounded.ArrowUpward, "上移${card.label}")
                    }
                    IconButton(
                        enabled = index < cards.lastIndex,
                        onClick = tapped { move(index, index + 1) },
                    ) {
                        Icon(Icons.Rounded.ArrowDownward, "下移${card.label}")
                    }
                }
            }
        }
        Button(
            onClick = tapped { sheet.close() },
            modifier =
                Modifier.fillMaxWidth()
                    .padding(horizontal = Space.l, vertical = Space.s)
                    .heightIn(min = Dim.touch),
        ) {
            Text("完成")
        }
    }
}

// 今日日记格式：上方三个格式并排点选，下方一张纸面预览当前格式写日记时会填入的内容；点选即保存，“完成”收起
@Composable
fun DiaryStyleSheet(onDismiss: () -> Unit) {
    val prefs = MiaojiApp.instance.prefs
    val settings by prefs.settings.collectAsState()
    val sheet = rememberSheetState(onDismiss)
    val buzz = rememberBuzz()
    // 矮屏（横屏手机）不显示预览，三个格式和“完成”一屏内都能点到
    val compact =
        androidx.compose.ui.platform.LocalConfiguration.current.screenHeightDp < CompactHeightDp
    MiaoSheet(sheet) {
        Text(
            "今日日记格式",
            style = MaterialTheme.typography.titleLarge,
            modifier = Modifier.padding(horizontal = Space.page),
        )
        Row(
            Modifier.fillMaxWidth()
                .padding(start = Space.page, end = Space.page, top = Space.l)
                .selectableGroup(),
            horizontalArrangement = Arrangement.spacedBy(Space.s),
        ) {
            DiaryStyle.entries.forEach { style ->
                DiaryStyleChoice(style, settings.diaryStyle == style, Modifier.weight(1f)) {
                    if (settings.diaryStyle != style) {
                        buzz(Buzz.Segment)
                        prefs.update { it.copy(diaryStyle = style) }
                    }
                }
            }
        }
        if (!compact)
            androidx.compose.animation.AnimatedContent(
                settings.diaryStyle,
                modifier = Modifier.weight(1f, fill = false),
                transitionSpec = {
                    androidx.compose.animation.fadeIn(Motion.defaultEffects()) togetherWith
                        androidx.compose.animation.fadeOut(Motion.fastEffects())
                },
                label = "diaryPreview",
            ) { style ->
                DiaryPaper(
                    style.body(),
                    Modifier.padding(start = Space.page, end = Space.page, top = Space.l),
                )
            }
        Button(
            onClick = tapped { sheet.close() },
            modifier =
                Modifier.fillMaxWidth()
                    .padding(horizontal = Space.page, vertical = Space.l)
                    .heightIn(min = Dim.touch)
                    .testTag("diary_style_done"),
        ) {
            Text("完成")
        }
    }
}

private val DiaryStyle.icon
    get() =
        when (this) {
            DiaryStyle.Classic -> Icons.Rounded.QuestionAnswer
            DiaryStyle.Line -> Icons.Rounded.ShortText
            DiaryStyle.Evening -> Icons.Rounded.Bedtime
        }

// 格式选项：图标在上、名称在下的方块，选中换成主色容器
@Composable
private fun DiaryStyleChoice(
    style: DiaryStyle,
    selected: Boolean,
    modifier: Modifier,
    onClick: () -> Unit,
) {
    val scheme = MaterialTheme.colorScheme
    val source = remember { com.tomato.miaoji.ui.kit.HeldInteractionSource() }
    val bg by
        androidx.compose.animation.animateColorAsState(
            if (selected) scheme.primaryContainer else scheme.surfaceContainerHigh,
            Motion.defaultEffects(),
            label = "dsBg",
        )
    val fg by
        androidx.compose.animation.animateColorAsState(
            if (selected) scheme.onPrimaryContainer else scheme.onSurfaceVariant,
            Motion.defaultEffects(),
            label = "dsFg",
        )
    Column(
        modifier
            .pressScale(source, 0.96f)
            .clip(androidx.compose.foundation.shape.RoundedCornerShape(Radius.xl))
            .background(bg)
            .selectable(
                selected,
                interactionSource = source,
                indication = ripple(),
                role = Role.RadioButton,
                onClick = onClick,
            )
            .heightIn(min = Dim.touch * 2)
            .padding(vertical = Space.m, horizontal = Space.s)
            .testTag("diary_style_" + style.name.lowercase()),
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.spacedBy(Space.s, Alignment.CenterVertically),
    ) {
        Icon(style.icon, null, tint = fg)
        Text(style.label, style = MaterialTheme.typography.bodyLarge, color = fg, maxLines = 1)
    }
}

// 纸面预览：小标题、标签、待办框按日记里的样子显示，空行折叠
@Composable
private fun DiaryPaper(body: String, modifier: Modifier) {
    val scheme = MaterialTheme.colorScheme
    val lines =
        remember(body) {
            body.lines().map { it.trimEnd() }.filter { it.isNotBlank() }.take(PreviewLines)
        }
    Column(
        modifier
            .fillMaxWidth()
            .clip(androidx.compose.foundation.shape.RoundedCornerShape(Radius.xl))
            .background(scheme.surfaceContainerLow)
            .padding(Space.xl)
            .clearAndSetSemantics {
                contentDescription =
                    "预览：" + lines.joinToString("，") { it.trimStart('#', ' ', '-', '[', ']') }
            },
        verticalArrangement = Arrangement.spacedBy(Space.m),
    ) {
        lines.forEach { l ->
            when {
                l.startsWith("## ") ->
                    Text(
                        l.removePrefix("## "),
                        style = MaterialTheme.typography.titleMedium,
                        color = scheme.onSurface,
                    )
                l.startsWith("#") ->
                    Row(horizontalArrangement = Arrangement.spacedBy(Space.xs)) {
                        l.split(" ")
                            .filter { it.startsWith("#") }
                            .forEach { Tag(it, tint = scheme.primary) }
                    }
                l.startsWith("- [ ]") ->
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Icon(
                            Icons.Rounded.RadioButtonUnchecked,
                            null,
                            tint = scheme.outline,
                            modifier = Modifier.size(Dim.iconS),
                        )
                        Spacer(Modifier.size(Space.s))
                        Text(
                            l.removePrefix("- [ ]").trim().ifEmpty { "待办" },
                            style = MaterialTheme.typography.bodyLarge,
                            color = scheme.onSurfaceVariant,
                        )
                    }
                else ->
                    Text(
                        l,
                        style = MaterialTheme.typography.bodyLarge,
                        color = scheme.onSurfaceVariant,
                    )
            }
        }
        if (lines.size == 1)
            Text("从这里开始写……", style = MaterialTheme.typography.bodyLarge, color = scheme.outline)
    }
}

// 低于此高度（dp）视为矮屏，不显示预览
private const val CompactHeightDp = 480

// 预览最多显示的非空行数
private const val PreviewLines = 8
