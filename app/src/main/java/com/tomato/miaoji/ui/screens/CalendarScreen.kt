package com.tomato.miaoji.ui.screens

import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.scaleIn
import androidx.compose.animation.scaleOut
import androidx.compose.animation.slideInVertically
import androidx.compose.animation.togetherWith
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.pager.HorizontalPager
import androidx.compose.foundation.pager.rememberPagerState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.KeyboardArrowLeft
import androidx.compose.material.icons.automirrored.rounded.KeyboardArrowRight
import androidx.compose.material.icons.rounded.CalendarMonth
import androidx.compose.material.icons.rounded.CheckCircle
import androidx.compose.material.icons.rounded.EditNote
import androidx.compose.material.icons.rounded.NoteAdd
import androidx.compose.material.icons.rounded.RadioButtonUnchecked
import androidx.compose.material.icons.rounded.Today
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.derivedStateOf
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.runtime.snapshotFlow
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.util.lerp
import com.tomato.miaoji.MiaojiApp
import com.tomato.miaoji.data.Markdown
import com.tomato.miaoji.data.Note
import com.tomato.miaoji.data.Reminders
import com.tomato.miaoji.data.Todo
import com.tomato.miaoji.ui.LocalNav
import com.tomato.miaoji.ui.LocalWindowClass
import com.tomato.miaoji.ui.Route
import com.tomato.miaoji.ui.Session
import com.tomato.miaoji.ui.WidthClass
import com.tomato.miaoji.ui.kit.ActionPill
import com.tomato.miaoji.ui.kit.BadgeShape
import com.tomato.miaoji.ui.kit.Buzz
import com.tomato.miaoji.ui.kit.EmptyState
import com.tomato.miaoji.ui.kit.PageScaffold
import com.tomato.miaoji.ui.kit.pressScale
import com.tomato.miaoji.ui.kit.rememberBuzz
import com.tomato.miaoji.ui.kit.rise
import com.tomato.miaoji.ui.kit.tapped
import com.tomato.miaoji.ui.theme.Motion
import com.tomato.miaoji.ui.theme.Radius
import com.tomato.miaoji.ui.theme.Space
import java.util.Calendar
import kotlin.math.absoluteValue
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.drop
import kotlinx.coroutines.launch

// 日期编码为 yyyyMMdd 整数，月份编码为 年×12+月，避免在绘制中反复格式化字符串
private fun dayCode(c: Calendar) =
    c.get(Calendar.YEAR) * 10000 + (c.get(Calendar.MONTH) + 1) * 100 + c.get(Calendar.DAY_OF_MONTH)

private fun dayCode(t: Long) = dayCode(Calendar.getInstance().apply { timeInMillis = t })

private fun monthOf(code: Int) = (code / 10000) * 12 + (code / 100 % 100 - 1)

private class DayItems {
    val created = ArrayList<Note>(2)
    val edited = ArrayList<Note>(2)
    val todos = ArrayList<Todo>(2)
    val count
        get() = created.size + edited.size + todos.size

    val notes
        get() = created.size + edited.size
}

private const val START_YEAR = 1970

private fun rowsOf(month: Int): Int {
    val c =
        Calendar.getInstance().apply {
            clear()
            set(month / 12, month % 12, 1)
        }
    val lead = (c.get(Calendar.DAY_OF_WEEK) + 5) % 7
    return (lead + c.getActualMaximum(Calendar.DAY_OF_MONTH) + 6) / 7
}

private const val PAGES = (2100 - START_YEAR) * 12

// 日历：左右翻月跟手，格子底色深浅表示当天记录量，下方列出当天的笔记与待办
@Composable
fun CalendarScreen() {
    val app = MiaojiApp.instance
    val nav = LocalNav.current
    val buzz = rememberBuzz()
    val notes by app.store.notes.collectAsState()
    val todos by app.store.todos.collectAsState()
    val secretOk by Session.secretUnlocked
    val today = remember { dayCode(System.currentTimeMillis()) }
    var selected by rememberSaveable { mutableIntStateOf(today) }

    val index =
        remember(notes, todos, secretOk) {
            val m = HashMap<Int, DayItems>(256)
            val c = Calendar.getInstance()
            notes.forEach { n ->
                if (n.trashedAt != 0L || (n.secret && !secretOk) || n.isEmpty) return@forEach
                c.timeInMillis = n.created
                val a = dayCode(c)
                c.timeInMillis = n.updated
                val b = dayCode(c)
                m.getOrPut(a, ::DayItems).created += n
                if (b != a) m.getOrPut(b, ::DayItems).edited += n
            }
            // 待办归到截止日；没有截止时间的归到完成日或创建日
            todos.forEach { t ->
                if (t.deleted) return@forEach
                c.timeInMillis =
                    when {
                        t.dueAt > 0 -> t.dueAt
                        t.done && t.doneAt > 0 -> t.doneAt
                        else -> t.created
                    }
                m.getOrPut(dayCode(c), ::DayItems).todos += t
            }
            m
        }

    val first = remember { monthOf(today) - START_YEAR * 12 }
    val pager = rememberPagerState(initialPage = monthOf(selected) - START_YEAR * 12) { PAGES }
    val scope = rememberCoroutineScope()
    val month by remember { derivedStateOf { pager.currentPage + START_YEAR * 12 } }
    LaunchedEffect(pager) {
        snapshotFlow { pager.settledPage }
            .distinctUntilChanged()
            .drop(1)
            .collect { page ->
                buzz(Buzz.Tick)
                // 翻到别的月份时选中项随之移动：本月回到今天，其他月份选 1 日，统计与当日列表保持一致
                val m = page + START_YEAR * 12
                if (monthOf(selected) != m)
                    selected =
                        if (m == monthOf(today)) today
                        else (m / 12) * 10000 + (m % 12 + 1) * 100 + 1
            }
    }
    val window = LocalWindowClass.current
    val wide = window.width != WidthClass.Compact && !window.twoPane
    val away = pager.currentPage != first || selected != today

    PageScaffold(
        "日历",
        actions = {
            AnimatedVisibility(
                away,
                enter = scaleIn(Motion.bouncy()) + fadeIn(),
                exit = scaleOut() + fadeOut(),
            ) {
                IconButton(
                    onClick =
                        tapped {
                            buzz(Buzz.Segment)
                            selected = today
                            scope.launch { pager.animateScrollToPage(first) }
                        }
                ) {
                    Icon(Icons.Rounded.Today, "回到今天")
                }
            }
        },
    ) {
        val grid: @Composable (Modifier) -> Unit = { mod ->
            Column(mod) {
                Row(
                    Modifier.fillMaxWidth().padding(start = Space.page, end = Space.xs),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    AnimatedContent(
                        month,
                        transitionSpec = { counter(targetState > initialState) },
                        label = "m",
                        modifier = Modifier.weight(1f),
                    ) { m ->
                        Row(verticalAlignment = Alignment.Bottom) {
                            Text(
                                "${m % 12 + 1} 月",
                                style = MaterialTheme.typography.headlineLarge,
                                color = MaterialTheme.colorScheme.onSurface,
                            )
                            Spacer(Modifier.width(Space.s))
                            Text(
                                "${m / 12}",
                                style = MaterialTheme.typography.titleLarge,
                                color = MaterialTheme.colorScheme.outline,
                                modifier = Modifier.padding(bottom = Space.xxs),
                            )
                        }
                    }
                    IconButton(
                        onClick =
                            tapped {
                                scope.launch { pager.animateScrollToPage(pager.currentPage - 1) }
                            }
                    ) {
                        Icon(Icons.AutoMirrored.Rounded.KeyboardArrowLeft, "上个月")
                    }
                    IconButton(
                        onClick =
                            tapped {
                                scope.launch { pager.animateScrollToPage(pager.currentPage + 1) }
                            }
                    ) {
                        Icon(Icons.AutoMirrored.Rounded.KeyboardArrowRight, "下个月")
                    }
                }
                Row(Modifier.fillMaxWidth().padding(horizontal = Space.m, vertical = Space.s)) {
                    "一二三四五六日"
                        .forEach {
                            Text(
                                "$it",
                                style = MaterialTheme.typography.labelLarge,
                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                                textAlign = TextAlign.Center,
                                modifier = Modifier.weight(1f),
                            )
                        }
                }
                BoxWithConstraints(Modifier.fillMaxWidth().padding(horizontal = Space.m)) {
                    val cell = minOf(maxWidth / 7, 64.dp)
                    val rows = remember(month) { rowsOf(month) }
                    val h by
                        androidx.compose.animation.core.animateDpAsState(
                            cell * rows,
                            Motion.defaultSpatial(),
                            label = "rows",
                        )
                    HorizontalPager(
                        pager,
                        Modifier.fillMaxWidth().height(h),
                        beyondViewportPageCount = 1,
                        key = { it },
                        verticalAlignment = Alignment.Top,
                    ) { page ->
                        MonthGrid(
                            page + START_YEAR * 12,
                            selected,
                            today,
                            index,
                            cell,
                            Modifier.graphicsLayer {
                                val off =
                                    ((pager.currentPage - page) + pager.currentPageOffsetFraction)
                                        .absoluteValue
                                        .coerceIn(0f, 1f)
                                alpha = lerp(1f, 0.3f, off)
                                val s = lerp(1f, 0.92f, off)
                                scaleX = s
                                scaleY = s
                            },
                        ) { code ->
                            if (code != selected) buzz(Buzz.Segment)
                            selected = code
                            val m = monthOf(code) - START_YEAR * 12
                            if (m != pager.currentPage)
                                scope.launch { pager.animateScrollToPage(m) }
                        }
                    }
                }
                DaySummary(selected, index[selected])
            }
        }
        val list: @Composable (Modifier) -> Unit = { mod ->
            DayList(
                selected,
                index[selected],
                mod,
                onOpen = { nav.go(Route.Editor(it.id, "note-${it.id}")) },
                onToggle = { t ->
                    val n =
                        t.copy(
                            done = !t.done,
                            doneAt = if (!t.done) System.currentTimeMillis() else 0,
                        )
                    buzz(if (n.done) Buzz.Check else Buzz.Uncheck)
                    app.store.saveTodo(n)
                    if (n.done) Reminders.cancel(app, "todo", n.id)
                    else if (n.dueAt > System.currentTimeMillis())
                        Reminders.set(app, "todo", n.id, n.dueAt)
                },
                onWrite = { openDaily(nav) },
            )
        }
        if (wide)
            Row(Modifier.fillMaxWidth()) {
                grid(Modifier.weight(1f))
                list(Modifier.weight(1f))
            }
        else {
            grid(Modifier.fillMaxWidth())
            list(Modifier.fillMaxWidth())
        }
    }
}

@Composable
private fun MonthGrid(
    month: Int,
    selected: Int,
    today: Int,
    index: Map<Int, DayItems>,
    cell: androidx.compose.ui.unit.Dp,
    modifier: Modifier,
    onPick: (Int) -> Unit,
) {
    val scheme = MaterialTheme.colorScheme
    val layout =
        remember(month) {
            val c =
                Calendar.getInstance().apply {
                    clear()
                    set(month / 12, month % 12, 1)
                }
            val lead = (c.get(Calendar.DAY_OF_WEEK) + 5) % 7
            lead to c.getActualMaximum(Calendar.DAY_OF_MONTH)
        }
    val (lead, days) = layout
    val base = (month / 12) * 10000 + (month % 12 + 1) * 100
    Column(modifier.fillMaxWidth()) {
        repeat((lead + days + 6) / 7) { r ->
            Row(Modifier.fillMaxWidth().height(cell)) {
                repeat(7) { c ->
                    val d = r * 7 + c - lead + 1
                    if (d !in 1..days) Spacer(Modifier.weight(1f))
                    else {
                        val code = base + d
                        DayCell(
                            d,
                            code == selected,
                            code == today,
                            index[code],
                            scheme,
                            Modifier.weight(1f),
                        ) {
                            onPick(code)
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun DayCell(
    d: Int,
    isSel: Boolean,
    isToday: Boolean,
    items: DayItems?,
    scheme: androidx.compose.material3.ColorScheme,
    modifier: Modifier,
    onClick: () -> Unit,
) {
    val heat =
        when (items?.notes ?: 0) {
            0 -> 0f
            1 -> 0.14f
            in 2..3 -> 0.26f
            else -> 0.4f
        }
    val bg =
        when {
            isSel -> scheme.primary
            heat > 0f -> scheme.primary.copy(alpha = heat)
            else -> Color.Transparent
        }
    val fg =
        when {
            isSel -> scheme.onPrimary
            isToday -> scheme.primary
            else -> scheme.onSurface
        }
    val source = remember { androidx.compose.foundation.interaction.MutableInteractionSource() }
    Box(
        modifier
            .fillMaxSize()
            .padding(Space.xxs)
            .pressScale(source, 0.86f)
            .clip(if (isSel) BadgeShape else RoundedCornerShape(Radius.m))
            .background(bg)
            .then(
                if (isToday && !isSel)
                    Modifier.border(2.dp, scheme.primary, RoundedCornerShape(Radius.m))
                else Modifier
            )
            .clickable(
                interactionSource = source,
                indication = androidx.compose.material3.ripple(),
                onClick = tapped(action = onClick),
            )
            .semantics { contentDescription = "$d 日" + (items?.let { "，${it.count} 项" } ?: "") },
        contentAlignment = Alignment.Center,
    ) {
        Text(
            "$d",
            style = MaterialTheme.typography.titleMedium,
            color = fg,
            fontWeight = if (isToday || isSel) FontWeight.Black else FontWeight.Medium,
        )
        if (items != null && items.todos.isNotEmpty()) {
            Box(
                Modifier.align(Alignment.BottomCenter)
                    .padding(bottom = Space.xs)
                    .size(5.dp)
                    .clip(CircleShape)
                    .background(if (isSel) scheme.onPrimary else scheme.tertiary)
            )
        }
    }
}

// 选中日合计：新建、修改、待办、已完成，随点选日期实时变化
@Composable
private fun DaySummary(code: Int, items: DayItems?) {
    val scheme = MaterialTheme.colorScheme
    val sum =
        listOf(
            "新建" to (items?.created?.size ?: 0),
            "修改" to (items?.edited?.size ?: 0),
            "待办" to (items?.todos?.count { !it.done } ?: 0),
            "已完成" to (items?.todos?.count { it.done } ?: 0),
        )
    Row(
        Modifier.padding(horizontal = Space.l, vertical = Space.m)
            .fillMaxWidth()
            .clip(RoundedCornerShape(Radius.xl))
            .background(scheme.surfaceContainerLow)
            .padding(vertical = Space.m)
            .semantics {
                contentDescription =
                    "${code / 100 % 100} 月 ${code % 100} 日：" +
                        sum.joinToString("，") { "${it.first} ${it.second}" }
            }
    ) {
        sum.forEach { (k, v) ->
            Column(Modifier.weight(1f), horizontalAlignment = Alignment.CenterHorizontally) {
                AnimatedContent(
                    code to v,
                    transitionSpec = { counter(targetState.second >= initialState.second) },
                    label = "sum",
                ) { (_, n) ->
                    Text(
                        "$n",
                        style = MaterialTheme.typography.headlineSmall,
                        color = scheme.onSurface,
                    )
                }
                Text(
                    k,
                    style = MaterialTheme.typography.labelLarge,
                    color = scheme.onSurfaceVariant,
                )
            }
        }
    }
}

@Composable
private fun DayList(
    code: Int,
    items: DayItems?,
    modifier: Modifier,
    onOpen: (Note) -> Unit,
    onToggle: (Todo) -> Unit,
    onWrite: () -> Unit,
) {
    val scheme = MaterialTheme.colorScheme
    AnimatedContent(
        code,
        modifier = modifier,
        transitionSpec = {
            (fadeIn(Motion.defaultEffects()) + slideInVertically(Motion.offsetSpatial) { it / 12 })
                .togetherWith(fadeOut(Motion.fastEffects()))
        },
        label = "day",
    ) { key ->
        Column(Modifier.fillMaxWidth().padding(horizontal = Space.l)) {
            val c =
                Calendar.getInstance().apply {
                    clear()
                    set(key / 10000, key / 100 % 100 - 1, key % 100)
                }
            val week = "日一二三四五六"[c.get(Calendar.DAY_OF_WEEK) - 1]
            Text(
                "${key / 100 % 100} 月 ${key % 100} 日  周$week",
                style = MaterialTheme.typography.titleLarge,
                color = scheme.onSurface,
                modifier = Modifier.padding(start = Space.xs, top = Space.m, bottom = Space.s),
            )
            if (items == null || items.count == 0) {
                if (key == dayCode(System.currentTimeMillis())) {
                    EmptyState(Icons.Rounded.CalendarMonth, "今天还没有记录") {
                        ActionPill("写今日日记", Icons.Rounded.NoteAdd, onClick = onWrite)
                    }
                } else EmptyState(Icons.Rounded.CalendarMonth, "这天没有记录")
                return@Column
            }
            var i = 0
            items.created.forEach { n ->
                DayRow(
                    Icons.Rounded.EditNote,
                    n.title.ifBlank { Markdown.strip(n.plain).take(30) },
                    "新建",
                    Modifier.rise(i++),
                ) {
                    onOpen(n)
                }
            }
            items.edited.forEach { n ->
                DayRow(
                    Icons.Rounded.EditNote,
                    n.title.ifBlank { Markdown.strip(n.plain).take(30) },
                    "修改",
                    Modifier.rise(i++),
                ) {
                    onOpen(n)
                }
            }
            items.todos.forEach { t ->
                DayRow(
                    if (t.done) Icons.Rounded.CheckCircle else Icons.Rounded.RadioButtonUnchecked,
                    t.text,
                    when {
                        t.done -> "已完成"
                        t.dueAt > 0 -> "到期"
                        else -> "待办"
                    },
                    Modifier.rise(i++),
                    done = t.done,
                ) {
                    onToggle(t)
                }
            }
        }
    }
}

@Composable
private fun DayRow(
    icon: ImageVector,
    title: String,
    kind: String,
    modifier: Modifier,
    done: Boolean = false,
    onClick: () -> Unit,
) {
    val scheme = MaterialTheme.colorScheme
    val source = remember { androidx.compose.foundation.interaction.MutableInteractionSource() }
    Row(
        modifier
            .padding(vertical = Space.xxs)
            .fillMaxWidth()
            .pressScale(source, 0.97f)
            .clip(RoundedCornerShape(Radius.lx))
            .background(scheme.surfaceContainerLow)
            .clickable(
                interactionSource = source,
                indication = androidx.compose.material3.ripple(),
                onClick = tapped(action = onClick),
            )
            .heightIn(min = 60.dp)
            .padding(horizontal = Space.l, vertical = Space.s),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Icon(
            icon,
            null,
            tint =
                if (done) scheme.outline else if (kind == "到期") scheme.tertiary else scheme.primary,
        )
        Spacer(Modifier.width(Space.m))
        Text(
            title.ifBlank { "无标题" },
            style = MaterialTheme.typography.bodyLarge,
            maxLines = 2,
            overflow = TextOverflow.Ellipsis,
            modifier = Modifier.weight(1f),
            color = if (done) scheme.onSurfaceVariant else scheme.onSurface,
            textDecoration =
                if (done) androidx.compose.ui.text.style.TextDecoration.LineThrough else null,
        )
        Spacer(Modifier.width(Space.s))
        Text(
            kind,
            style = MaterialTheme.typography.labelLarge,
            color = if (kind == "到期") scheme.tertiary else scheme.onSurfaceVariant,
        )
    }
}
