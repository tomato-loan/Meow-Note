package com.tomato.miaoji.ui.screens

import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.togetherWith
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.awaitEachGesture
import androidx.compose.foundation.gestures.awaitFirstDown
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.MenuBook
import androidx.compose.material.icons.automirrored.rounded.Notes
import androidx.compose.material.icons.rounded.EmojiEvents
import androidx.compose.material.icons.rounded.LocalFireDepartment
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.material3.ripple
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.tomato.miaoji.MiaojiApp
import com.tomato.miaoji.data.Stats
import com.tomato.miaoji.ui.LocalNav
import com.tomato.miaoji.ui.Route
import com.tomato.miaoji.ui.kit.*
import com.tomato.miaoji.ui.kit.pressScale
import com.tomato.miaoji.ui.kit.tilt
import com.tomato.miaoji.ui.theme.Dim
import com.tomato.miaoji.ui.theme.Motion
import com.tomato.miaoji.ui.theme.Radius
import com.tomato.miaoji.ui.theme.Space
import java.util.Calendar
import kotlin.math.roundToInt

private val weekNames = "日一二三四五六"

private data class DayWords(val label: String, val date: String, val words: Int, val today: Boolean)

// 写作统计：连续天数、今日目标、近 14 天字数、近 20 周热力图、动笔时段与常用标签
@Composable
fun StatsScreen() {
    val app = MiaojiApp.instance
    val notes by app.store.notes.collectAsState()
    val s = remember(notes) { Stats.compute(notes, app.prefs.activity()) }
    val words = remember(notes) { app.prefs.words() }
    val goal = app.prefs.settings.collectAsState().value.dailyGoal
    val today = words[Stats.dayKey(System.currentTimeMillis())] ?: 0

    PageScaffold("写作统计") {
        Overview(s.streak, s.longest, s.notes, s.words)
        Spacer(Modifier.height(Space.m))
        Goal(today, goal, Modifier.padding(horizontal = Space.l).rise(2))

        SectionLabel("近 14 天")
        Trend(words, goal)

        SectionLabel("近 20 周")
        Heatmap(s.days)

        SectionLabel("动笔时段")
        Panel {
            Text(
                slotName(s.topHour) + "最常动笔，高峰在 ${s.topHour} 点",
                style = MaterialTheme.typography.titleMedium,
            )
            Spacer(Modifier.height(Space.l))
            Hours(s.hours, s.topHour)
        }

        if (s.tags.isNotEmpty()) {
            SectionLabel("常用标签")
            TopTags(s.tags.take(6))
        }
    }
}

private fun slotName(h: Int) =
    when (h) {
        in 5..10 -> "早晨"
        in 11..13 -> "中午"
        in 14..17 -> "下午"
        in 18..22 -> "晚上"
        else -> "深夜"
    }

@Composable
private fun Panel(modifier: Modifier = Modifier, content: @Composable ColumnScope.() -> Unit) {
    Column(
        modifier
            .padding(horizontal = Space.l)
            .fillMaxWidth()
            .clip(RoundedCornerShape(Radius.xl))
            .background(MaterialTheme.colorScheme.surfaceContainerLow)
            .padding(Space.l),
        content = content,
    )
}

// 总览：两行两列的数字卡，色块区分连续类与总量类
@Composable
private fun Overview(streak: Int, longest: Int, notes: Int, words: Int) {
    val scheme = MaterialTheme.colorScheme
    val big = words >= 100_000
    val tiles =
        listOf(
            Tile(
                Icons.Rounded.LocalFireDepartment,
                "连续记录",
                streak,
                "天",
                scheme.primaryContainer,
                scheme.onPrimaryContainer,
            ),
            Tile(
                Icons.Rounded.EmojiEvents,
                "最长连续",
                longest,
                "天",
                scheme.tertiaryContainer,
                scheme.onTertiaryContainer,
            ),
            Tile(
                Icons.AutoMirrored.Rounded.Notes,
                "笔记",
                notes,
                "条",
                scheme.surfaceContainerHigh,
                scheme.onSurface,
            ),
            Tile(
                Icons.AutoMirrored.Rounded.MenuBook,
                "总字数",
                if (big) words / 10_000 else words,
                if (big) "万字" else "字",
                scheme.surfaceContainerHigh,
                scheme.onSurface,
            ),
        )
    Column(
        Modifier.padding(horizontal = Space.l),
        verticalArrangement = Arrangement.spacedBy(Space.m),
    ) {
        tiles.chunked(2).forEachIndexed { r, row ->
            Row(horizontalArrangement = Arrangement.spacedBy(Space.m)) {
                row.forEachIndexed { c, t -> StatTile(t, Modifier.weight(1f).rise(r * 2 + c)) }
            }
        }
    }
}

private class Tile(
    val icon: ImageVector,
    val label: String,
    val value: Int,
    val unit: String,
    val bg: Color,
    val fg: Color,
)

@Composable
private fun StatTile(t: Tile, modifier: Modifier) {
    val n = remember { Animatable(0f) }
    LaunchedEffect(t.value) { n.animateTo(t.value.toFloat(), Motion.slowSpatial()) }
    val source = remember { com.tomato.miaoji.ui.kit.HeldInteractionSource() }
    Column(
        modifier
            .tilt(6f)
            .pressScale(source, 0.96f)
            .clip(RoundedCornerShape(Radius.xxl))
            .background(t.bg)
            .clickable(interactionSource = source, indication = ripple()) {}
            .padding(Space.xl)
    ) {
        Box(
            Modifier.size(Dim.avatarS).clip(BadgeShape).background(t.fg.copy(alpha = 0.08f)),
            contentAlignment = Alignment.Center,
        ) {
            Icon(t.icon, null, tint = t.fg, modifier = Modifier.size(Dim.iconS))
        }
        Spacer(Modifier.height(Space.l))
        Text(
            t.label,
            style = MaterialTheme.typography.titleSmall,
            color = t.fg.copy(alpha = 0.78f),
            maxLines = 1,
        )
        Row(verticalAlignment = Alignment.Bottom) {
            Text(
                "${n.value.roundToInt()}",
                style = MaterialTheme.typography.displaySmall,
                fontWeight = FontWeight.Black,
                color = t.fg,
                maxLines = 1,
            )
            Text(
                t.unit,
                style = MaterialTheme.typography.titleMedium,
                color = t.fg.copy(alpha = 0.78f),
                maxLines = 1,
                modifier = Modifier.padding(start = Space.xs, bottom = Space.xs + Space.xxs),
            )
        }
    }
}

// 今日目标：粗进度条，达成后整条换成主色并显示完成
@Composable
private fun Goal(today: Int, goal: Int, modifier: Modifier) {
    val scheme = MaterialTheme.colorScheme
    val p = (today.toFloat() / goal.coerceAtLeast(1)).coerceIn(0f, 1f)
    val grow by animateFloatAsState(p, Motion.slowSpatial(), label = "goal")
    Column(
        modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(Radius.xl))
            .background(scheme.surfaceContainerLow)
            .padding(Space.l)
    ) {
        Row(verticalAlignment = Alignment.Bottom) {
            Text(
                "今日",
                style = MaterialTheme.typography.titleMedium,
                color = scheme.onSurfaceVariant,
                modifier = Modifier.weight(1f),
            )
            com.tomato.miaoji.ui.kit.RollingNumber(
                today.toLong(),
                style = MaterialTheme.typography.headlineSmall,
                fontWeight = FontWeight.Black,
                color = scheme.onSurface,
            )
            Text(
                " / $goal 字",
                style = MaterialTheme.typography.titleMedium,
                color = scheme.onSurfaceVariant,
                modifier = Modifier.padding(bottom = Space.xxs),
            )
        }
        Spacer(Modifier.height(Space.m))
        Box(
            Modifier.fillMaxWidth()
                .height(Space.m)
                .clip(CircleShape)
                .background(scheme.surfaceContainerHighest)
        ) {
            Box(
                Modifier.fillMaxHeight()
                    .fillMaxWidth(grow.coerceAtLeast(0.02f))
                    .clip(CircleShape)
                    .background(if (p >= 1f) scheme.primary else scheme.tertiary)
            )
        }
    }
}

// 近 14 天字数：按住横扫可逐日查看，经过每根柱子轻震一次
@Composable
private fun Trend(words: Map<String, Int>, goal: Int) {
    val scheme = MaterialTheme.colorScheme
    val buzz = rememberBuzz()
    val days =
        remember(words) {
            val c = Calendar.getInstance()
            val now = System.currentTimeMillis()
            (13 downTo 0).map { d ->
                val t = now - d * 86_400_000L
                c.timeInMillis = t
                DayWords(
                    weekNames[c.get(Calendar.DAY_OF_WEEK) - 1].toString(),
                    "${c.get(Calendar.MONTH) + 1} 月 ${c.get(Calendar.DAY_OF_MONTH)} 日",
                    words[Stats.dayKey(t)] ?: 0,
                    d == 0,
                )
            }
        }
    val total = days.sumOf { it.words }
    val peak = days.maxOf { it.words }
    val top = maxOf(peak, 1).toFloat()
    var pick by remember { mutableIntStateOf(13) }
    val grow = remember { Animatable(0f) }
    LaunchedEffect(Unit) { grow.animateTo(1f, Motion.slowSpatial()) }
    Panel {
        AnimatedContent(
            pick,
            transitionSpec = {
                fadeIn(Motion.fastEffects()).togetherWith(fadeOut(Motion.fastEffects()))
            },
            label = "pick",
        ) { i ->
            val d = days[i]
            Row(verticalAlignment = Alignment.Bottom) {
                Text(
                    "${d.words}",
                    style = MaterialTheme.typography.headlineMedium,
                    fontWeight = FontWeight.Black,
                    color = scheme.onSurface,
                )
                Text(
                    " 字",
                    style = MaterialTheme.typography.titleMedium,
                    color = scheme.onSurfaceVariant,
                    modifier = Modifier.padding(bottom = Space.xs),
                )
                Spacer(Modifier.weight(1f))
                Text(
                    if (d.today) "今天" else d.date,
                    style = MaterialTheme.typography.titleMedium,
                    color = if (d.today) scheme.primary else scheme.onSurfaceVariant,
                    modifier = Modifier.padding(bottom = Space.xs),
                )
            }
        }
        Spacer(Modifier.height(Space.l))
        if (total == 0) {
            Box(Modifier.fillMaxWidth().height(120.dp), contentAlignment = Alignment.Center) {
                Text(
                    "这两周还没有新增字数",
                    style = MaterialTheme.typography.bodyLarge,
                    color = scheme.onSurfaceVariant,
                )
            }
        } else {
            Canvas(
                Modifier.fillMaxWidth().height(120.dp).pointerInput(days) {
                    awaitEachGesture {
                        val down = awaitFirstDown()
                        fun at(x: Float) =
                            (x / size.width * days.size).toInt().coerceIn(0, days.lastIndex)
                        fun move(x: Float) {
                            val i = at(x)
                            if (i != pick) {
                                pick = i
                                buzz(Buzz.Tick)
                            }
                        }
                        move(down.position.x)
                        while (true) {
                            val e = awaitPointerEvent()
                            val c = e.changes.firstOrNull { it.id == down.id } ?: break
                            if (!c.pressed) break
                            if (
                                kotlin.math.abs(c.position.x - c.previousPosition.x) >
                                    kotlin.math.abs(c.position.y - c.previousPosition.y)
                            )
                                c.consume()
                            move(c.position.x)
                        }
                    }
                }
            ) {
                val w = size.width / days.size
                if (goal <= peak * 1.6f) {
                    val gy = size.height * (1 - goal / maxOf(top, goal.toFloat()))
                    val dash =
                        androidx.compose.ui.graphics.PathEffect.dashPathEffect(
                            floatArrayOf(4.dp.toPx(), 6.dp.toPx())
                        )
                    drawLine(
                        scheme.outline,
                        Offset(0f, gy),
                        Offset(size.width, gy),
                        1.dp.toPx(),
                        pathEffect = dash,
                    )
                }
                val scale = maxOf(top, if (goal <= peak * 1.6f) goal.toFloat() else top)
                days.forEachIndexed { i, d ->
                    val t = (grow.value * 1.8f - i * 0.06f).coerceIn(0f, 1f)
                    val h = (size.height * d.words / scale * t).coerceAtLeast(4.dp.toPx())
                    val color =
                        when {
                            i == pick -> scheme.primary
                            d.words >= goal -> scheme.primary.copy(alpha = 0.55f)
                            d.words > 0 -> scheme.secondary.copy(alpha = 0.45f)
                            else -> scheme.surfaceContainerHighest
                        }
                    drawRoundRect(
                        color,
                        topLeft = Offset(i * w + w * 0.18f, size.height - h),
                        size = Size(w * 0.64f, h),
                        cornerRadius = CornerRadius(w * 0.32f),
                    )
                }
            }
        }
        Row(Modifier.fillMaxWidth().padding(top = Space.s)) {
            days.forEachIndexed { i, d ->
                Text(
                    if (d.today) "今" else d.label,
                    style = MaterialTheme.typography.labelLarge,
                    modifier = Modifier.weight(1f),
                    textAlign = TextAlign.Center,
                    color = if (i == pick) scheme.primary else scheme.onSurfaceVariant,
                    fontWeight = if (i == pick) FontWeight.Bold else FontWeight.Normal,
                    maxLines = 1,
                )
            }
        }
    }
}

// 热力图：每列一周，单一主色按深浅分四级；点按格子查看当天
@Composable
private fun Heatmap(days: Map<String, Int>) {
    val scheme = MaterialTheme.colorScheme
    val buzz = rememberBuzz()
    val weeks = 20
    val cells =
        remember(days) {
            val c = Calendar.getInstance()
            val todayDow = (c.get(Calendar.DAY_OF_WEEK) + 5) % 7
            c.add(Calendar.DAY_OF_YEAR, -(weeks - 1) * 7 - todayDow)
            List(weeks * 7) { i ->
                val k = Stats.dayKey(c.timeInMillis)
                val label = "${c.get(Calendar.MONTH) + 1} 月 ${c.get(Calendar.DAY_OF_MONTH)} 日"
                val future = i > (weeks - 1) * 7 + todayDow
                c.add(Calendar.DAY_OF_YEAR, 1)
                label to (if (future) -1 else days[k] ?: 0)
            }
        }
    val active = cells.count { it.second > 0 }
    val ramp =
        listOf(
            scheme.surfaceContainerHighest,
            scheme.primary.copy(alpha = 0.3f),
            scheme.primary.copy(alpha = 0.6f),
            scheme.primary,
        )
    fun level(v: Int) =
        when {
            v <= 0 -> 0
            v == 1 -> 1
            v <= 3 -> 2
            else -> 3
        }
    var pick by remember { mutableIntStateOf(-1) }
    val grow = remember { Animatable(0f) }
    LaunchedEffect(Unit) { grow.animateTo(1f, Motion.slowSpatial()) }
    Panel {
        val p = cells.getOrNull(pick)
        Text(
            if (p == null) "$active 天有记录"
            else "${p.first}，${if (p.second > 0) "${p.second} 次编辑" else "没有记录"}",
            style = MaterialTheme.typography.titleMedium,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
        )
        Spacer(Modifier.height(Space.m))
        Canvas(
            Modifier.fillMaxWidth().aspectRatio(weeks / 7f).pointerInput(cells) {
                awaitEachGesture {
                    val down = awaitFirstDown()
                    val gap = 3.dp.toPx()
                    val side = (size.width - gap * (weeks - 1)) / weeks
                    val col = (down.position.x / (side + gap)).toInt().coerceIn(0, weeks - 1)
                    val row = (down.position.y / (side + gap)).toInt().coerceIn(0, 6)
                    val i = col * 7 + row
                    if (cells[i].second >= 0) {
                        pick = if (pick == i) -1 else i
                        buzz(Buzz.Segment)
                    }
                }
            }
        ) {
            val gap = 3.dp.toPx()
            val side = (size.width - gap * (weeks - 1)) / weeks
            cells.forEachIndexed { i, (_, v) ->
                if (v < 0) return@forEachIndexed
                val col = i / 7
                val row = i % 7
                val t = (grow.value * weeks * 1.2f - col).coerceIn(0f, 1f)
                val s = side * t * if (i == pick) 1.12f else 1f
                drawRoundRect(
                    if (i == pick) scheme.tertiary else ramp[level(v)],
                    topLeft =
                        Offset(
                            col * (side + gap) + (side - s) / 2,
                            row * (side + gap) + (side - s) / 2,
                        ),
                    size = Size(s, s),
                    cornerRadius = CornerRadius(side * 0.3f),
                )
            }
        }
    }
}

// 动笔时段：24 根细柱，峰值时段用主色，其余按次数深浅
@Composable
private fun Hours(hours: IntArray, top: Int) {
    val scheme = MaterialTheme.colorScheme
    val max = (hours.maxOrNull() ?: 0).coerceAtLeast(1)
    val grow = remember { Animatable(0f) }
    LaunchedEffect(Unit) { grow.animateTo(1f, Motion.defaultSpatial()) }
    Canvas(Modifier.fillMaxWidth().height(88.dp)) {
        val w = size.width / 24
        hours.forEachIndexed { h, v ->
            val bh = (size.height * v / max * grow.value).coerceAtLeast(4.dp.toPx())
            val c =
                if (h == top) scheme.primary
                else scheme.primary.copy(alpha = 0.18f + 0.4f * v / max)
            drawRoundRect(
                c,
                topLeft = Offset(h * w + w * 0.18f, size.height - bh),
                size = Size(w * 0.64f, bh),
                cornerRadius = CornerRadius(w * 0.32f),
            )
        }
    }
    Row(Modifier.fillMaxWidth().padding(top = Space.s)) {
        listOf("0 点", "6 点", "12 点", "18 点").forEach {
            Text(
                it,
                style = MaterialTheme.typography.labelLarge,
                color = scheme.onSurfaceVariant,
                modifier = Modifier.weight(1f),
            )
        }
    }
}

// 常用标签：排行列表，条长为相对次数，点按进入搜索
@Composable
private fun TopTags(tags: List<Pair<String, Int>>) {
    val nav = LocalNav.current
    val scheme = MaterialTheme.colorScheme
    val buzz = rememberBuzz()
    val top = tags.first().second.coerceAtLeast(1)
    Column(
        Modifier.padding(horizontal = Space.l),
        verticalArrangement = Arrangement.spacedBy(Space.xs),
    ) {
        tags.forEachIndexed { i, (t, n) ->
            val grow = remember { Animatable(0f) }
            LaunchedEffect(Unit) {
                kotlinx.coroutines.delay(Motion.stagger(i).toLong())
                grow.animateTo(n.toFloat() / top, Motion.slowSpatial())
            }
            Row(
                Modifier.fillMaxWidth()
                    .clip(RoundedCornerShape(Radius.l))
                    .clickable { nav.go(Route.Search("#$t")) }
                    .heightIn(min = 48.dp)
                    .padding(horizontal = Space.s),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Text(
                    "${i + 1}",
                    style = MaterialTheme.typography.titleMedium,
                    color = if (i == 0) scheme.primary else scheme.outline,
                    modifier = Modifier.width(Space.xxl),
                )
                Text(
                    "#$t",
                    style = MaterialTheme.typography.bodyLarge,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                    modifier = Modifier.weight(0.42f),
                )
                Box(
                    Modifier.weight(0.5f)
                        .height(Space.s)
                        .clip(CircleShape)
                        .background(scheme.surfaceContainerHighest)
                ) {
                    Box(
                        Modifier.fillMaxHeight()
                            .fillMaxWidth(grow.value.coerceIn(0.02f, 1f))
                            .clip(CircleShape)
                            .background(if (i == 0) scheme.primary else scheme.secondary)
                    )
                }
                Text(
                    "$n",
                    style = MaterialTheme.typography.titleMedium,
                    textAlign = TextAlign.End,
                    modifier = Modifier.width(Space.x4),
                )
            }
        }
    }
}
