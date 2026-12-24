@file:OptIn(androidx.compose.foundation.layout.ExperimentalLayoutApi::class)

package com.tomato.miaoji.ui.screens

import androidx.compose.ui.draw.drawBehind
import androidx.compose.animation.core.Animatable
import android.app.Activity
import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.animateContentSize
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.slideInVertically
import androidx.compose.animation.slideOutVertically
import androidx.compose.animation.togetherWith
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.ime
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.relocation.bringIntoViewRequester
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.selection.toggleable
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Add
import androidx.compose.material.icons.rounded.Bolt
import androidx.compose.material.icons.rounded.Celebration
import androidx.compose.material.icons.rounded.Check
import androidx.compose.material.icons.rounded.Checklist
import androidx.compose.material.icons.rounded.Close
import androidx.compose.material.icons.rounded.Delete
import androidx.compose.material.icons.rounded.ExpandMore
import androidx.compose.material.icons.rounded.Flag
import androidx.compose.material.icons.rounded.Schedule
import androidx.compose.material.icons.rounded.TaskAlt
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.SwipeToDismissBox
import androidx.compose.material3.SwipeToDismissBoxValue
import androidx.compose.material3.Text
import androidx.compose.material3.TextField
import androidx.compose.material3.TextFieldDefaults
import androidx.compose.material3.rememberSwipeToDismissBoxState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.key
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableLongStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.runtime.snapshotFlow
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.composed
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.drawWithContent
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.focus.onFocusChanged
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.semantics.stateDescription
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.style.TextDecoration
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.tomato.miaoji.MiaojiApp
import com.tomato.miaoji.data.Reminders
import com.tomato.miaoji.data.Step
import com.tomato.miaoji.data.Todo
import com.tomato.miaoji.ui.LocalNav
import com.tomato.miaoji.ui.kit.Button
import com.tomato.miaoji.ui.kit.Buzz
import com.tomato.miaoji.ui.kit.DateTimeDialog
import com.tomato.miaoji.ui.kit.EmptyState
import com.tomato.miaoji.ui.kit.Fmt
import com.tomato.miaoji.ui.kit.IconButton
import com.tomato.miaoji.ui.kit.MiaoSheet
import com.tomato.miaoji.ui.kit.ProgressRing
import com.tomato.miaoji.ui.kit.Tag
import com.tomato.miaoji.ui.kit.TextButton
import com.tomato.miaoji.ui.kit.pressScale
import com.tomato.miaoji.ui.kit.rememberBuzz
import com.tomato.miaoji.ui.kit.rememberSheetState
import com.tomato.miaoji.ui.kit.rise
import com.tomato.miaoji.ui.kit.tapped
import com.tomato.miaoji.ui.kit.tilt
import com.tomato.miaoji.ui.theme.Dim
import com.tomato.miaoji.ui.theme.MixedTextTokens
import com.tomato.miaoji.ui.theme.Motion
import com.tomato.miaoji.ui.theme.Radius
import com.tomato.miaoji.ui.theme.Space
import java.util.Calendar
import kotlinx.coroutines.launch

// 按截止时间分组：已逾期、今天、明天、以后、未设时间
private fun sections(
    open: List<Todo>,
    now: Long = System.currentTimeMillis(),
): List<Pair<String, List<Todo>>> {
    val groups = open.groupBy { t ->
        when {
            t.dueAt == 0L -> "未设时间"
            Reminders.overdue(t.dueAt, now) -> "已逾期"
            t.dueAt < now -> "今天"
            Fmt.sameDay(t.dueAt, now) -> "今天"
            Fmt.sameDay(t.dueAt, now + 86_400_000) -> "明天"
            else -> "以后"
        }
    }
    return listOf("已逾期", "今天", "明天", "以后", "未设时间").mapNotNull { k -> groups[k]?.let { k to it } }
}

private fun openOrder(list: List<Todo>) =
    list.sortedWith(
        compareByDescending<Todo> { it.important }
            .thenBy { if (it.dueAt == 0L) Long.MAX_VALUE else it.dueAt }
            .thenByDescending { it.created }
    )

@Composable
fun TodoPage(
    todos: List<Todo>,
    state: androidx.compose.foundation.lazy.LazyListState,
    top: androidx.compose.ui.unit.Dp,
    wide: Boolean,
    modifier: Modifier = Modifier,
) {
    val app = MiaojiApp.instance
    val nav = LocalNav.current
    val buzz = rememberBuzz()
    var showDone by rememberSaveable { mutableStateOf(false) }
    var editing by remember { mutableStateOf<Todo?>(null) }
    val open = remember(todos) { openOrder(todos.filter { !it.done }) }
    val done = remember(todos) { todos.filter { it.done }.sortedByDescending { it.doneAt } }

    fun toggle(t: Todo) {
        val n = t.copy(done = !t.done, doneAt = if (!t.done) System.currentTimeMillis() else 0)
        buzz(if (n.done) Buzz.Check else Buzz.Uncheck)
        app.store.saveTodo(n)
        if (n.done) Reminders.cancel(app, "todo", n.id)
        else if (n.dueAt > 0) Reminders.set(app, "todo", n.id, n.dueAt)
    }

    fun remove(t: Todo) {
        app.store.deleteTodos(listOf(t.id))
        Reminders.cancel(app, "todo", t.id)
        nav.toast("已删除待办", "撤销") { restoreTodo(t) }
    }

    CompositionLocalProvider(com.tomato.miaoji.ui.kit.LocalRiseMemory provides todoRise) {
        Box(modifier, contentAlignment = Alignment.TopCenter) {
            LazyColumn(
                Modifier.fillMaxSize().then(if (wide) Modifier.widthIn(max = 760.dp) else Modifier),
                state = state,
                contentPadding =
                    PaddingValues(
                        start = Space.l,
                        end = Space.l,
                        bottom = Space.dockClear + Space.l,
                    ),
                verticalArrangement = Arrangement.spacedBy(Space.s),
            ) {
                item(key = "top", contentType = "top") { Spacer(Modifier.height(top)) }
                item(key = "hero", contentType = "hero") { TodoHero(open, done) }
                if (open.isEmpty()) {
                    item(key = "empty", contentType = "empty") {
                        if (done.isEmpty()) EmptyState(Icons.Rounded.TaskAlt, "没有待办")
                        else EmptyState(Icons.Rounded.Celebration, "全部完成")
                    }
                }
                val groups = sections(open)
                val dated = groups.any { it.first != "未设时间" }
                var index = 0
                groups.forEach { (title, list) ->
                    // 未设时间的分组不显示标题，与带时间的分组之间只留间距
                    if (title != "未设时间")
                        item(key = "sec-$title", contentType = "section") {
                            Row(
                                Modifier.fillMaxWidth()
                                    .animateItem(fadeInSpec = Motion.itemFadeIn, placementSpec = Motion.offsetSpatial, fadeOutSpec = Motion.itemFadeOut)
                                    .padding(top = Space.s, start = Space.xs),
                                verticalAlignment = Alignment.CenterVertically,
                            ) {
                                Text(
                                    title,
                                    style = MaterialTheme.typography.titleMedium,
                                    color =
                                        if (title == "已逾期") MaterialTheme.colorScheme.error
                                        else MaterialTheme.colorScheme.primary,
                                )
                                Spacer(Modifier.width(Space.s))
                                Text(
                                    "${list.size}",
                                    style =
                                        MaterialTheme.typography.titleMedium.copy(
                                            baselineShift = MixedTextTokens.digitShift
                                        ),
                                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                                    modifier = Modifier.testTag("todo_section_count"),
                                )
                            }
                        }
                    else if (dated)
                        item(key = "sec-gap", contentType = "section") {
                            Spacer(Modifier.height(Space.xs))
                        }
                    list.forEach { t ->
                        val i = index++
                        item(key = t.id, contentType = "todo") {
                            SwipeTodo(
                                t,
                                Modifier.animateItem(fadeInSpec = Motion.itemFadeIn, placementSpec = Motion.offsetSpatial, fadeOutSpec = Motion.itemFadeOut)
                                    .rise(i, t.id),
                                onToggle = { toggle(t) },
                                onDelete = { remove(t) },
                                onEdit = { editing = t },
                                onStar = {
                                    buzz(if (t.important) Buzz.Off else Buzz.On)
                                    app.store.saveTodo(t.copy(important = !t.important))
                                },
                            )
                        }
                    }
                }
                if (done.isNotEmpty()) {
                    item(key = "doneHeader", contentType = "section") {
                        val rot by
                            animateFloatAsState(
                                if (showDone) 180f else 0f,
                                Motion.defaultSpatial(),
                                label = "chev",
                            )
                        val source = remember { com.tomato.miaoji.ui.kit.HeldInteractionSource() }
                        Row(
                            Modifier.fillMaxWidth()
                                .animateItem(fadeInSpec = Motion.itemFadeIn, placementSpec = Motion.offsetSpatial, fadeOutSpec = Motion.itemFadeOut)
                                .padding(top = Space.l)
                                .pressScale(source, 0.98f)
                                .clip(RoundedCornerShape(Radius.lx))
                                .clickable(
                                    interactionSource = source,
                                    indication = androidx.compose.material3.ripple(),
                                ) {
                                    buzz(Buzz.Segment)
                                    showDone = !showDone
                                }
                                .heightIn(min = Dim.touch)
                                .padding(horizontal = Space.xs),
                            verticalAlignment = Alignment.CenterVertically,
                        ) {
                            Text(
                                "已完成",
                                style = MaterialTheme.typography.titleMedium,
                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                            )
                            Spacer(Modifier.width(Space.s))
                            Text(
                                "${done.size}",
                                style = MaterialTheme.typography.titleMedium,
                                color = MaterialTheme.colorScheme.outline,
                                modifier = Modifier.weight(1f),
                            )
                            Icon(
                                Icons.Rounded.ExpandMore,
                                if (showDone) "收起" else "展开",
                                tint = MaterialTheme.colorScheme.onSurfaceVariant,
                                modifier = Modifier.graphicsLayer { rotationZ = rot },
                            )
                        }
                    }
                    if (showDone) {
                        items(done, key = { it.id }, contentType = { "todo" }) { t ->
                            SwipeTodo(
                                t,
                                Modifier.animateItem(fadeInSpec = Motion.itemFadeIn, placementSpec = Motion.offsetSpatial, fadeOutSpec = Motion.itemFadeOut),
                                onToggle = { toggle(t) },
                                onDelete = { remove(t) },
                                onEdit = { editing = t },
                                onStar = {},
                            )
                        }
                        item(key = "clearDone", contentType = "section") {
                            TextButton(
                                onClick =
                                    tapped {
                                        val ids = done.map { it.id }
                                        val backup = done
                                        buzz(Buzz.Danger)
                                        app.store.deleteTodos(ids)
                                        nav.toast("已清除 ${ids.size} 项", "撤销") {
                                            backup.forEach { app.store.saveTodo(it) }
                                        }
                                    },
                                modifier = Modifier.animateItem(fadeInSpec = Motion.itemFadeIn, placementSpec = Motion.offsetSpatial, fadeOutSpec = Motion.itemFadeOut),
                            ) {
                                Text("清除已完成")
                            }
                        }
                    }
                }
            }
        }
    }
    editing?.let { TodoSheet(initial = it, onDismiss = { editing = null }) }
}

private val todoRise = com.tomato.miaoji.ui.kit.RiseMemory()

// 待办概况：左侧大号未完成数，右侧完成率环，下方按今天、逾期、重要列出计数
@Composable
private fun TodoHero(open: List<Todo>, done: List<Todo>) {
    val scheme = MaterialTheme.colorScheme
    val now = System.currentTimeMillis()
    val today = open.count { it.dueAt > 0 && Fmt.sameDay(it.dueAt, now) && !Reminders.overdue(it.dueAt, now) }
    val overdue = open.count { Reminders.overdue(it.dueAt, now) }
    val important = open.count { it.important }
    val total = open.size + done.size
    val ratio = if (total == 0) 0f else done.size / total.toFloat()
    val source = remember { com.tomato.miaoji.ui.kit.HeldInteractionSource() }
    Column(
        Modifier.fillMaxWidth()
            .padding(bottom = Space.s)
            .tilt(4f)
            .pressScale(source, 0.98f)
            .clip(RoundedCornerShape(Radius.xxl))
            .background(scheme.primaryContainer)
            .clickable(interactionSource = source, indication = null) {}
            .padding(Space.xl)
    ) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            Column(Modifier.weight(1f)) {
                Text(
                    "进行中",
                    style = MaterialTheme.typography.titleSmall,
                    color = scheme.onPrimaryContainer.copy(alpha = 0.78f),
                )
                Row(verticalAlignment = Alignment.Bottom) {
                    com.tomato.miaoji.ui.kit.RollingNumber(
                        open.size.toLong(),
                        style = MaterialTheme.typography.displayMedium,
                        fontWeight = FontWeight.Black,
                        color = scheme.onPrimaryContainer,
                    )
                    Text(
                        "项",
                        style = MaterialTheme.typography.titleMedium,
                        color = scheme.onPrimaryContainer.copy(alpha = 0.78f),
                        modifier = Modifier.padding(start = Space.xs, bottom = Space.s),
                    )
                }
            }
            ProgressRing(ratio, scheme.onPrimaryContainer, Dim.avatarM + Space.s) {
                Text(
                    "${(ratio * 100).toInt()}%",
                    style = MaterialTheme.typography.titleSmall,
                    fontWeight = FontWeight.Bold,
                    color = scheme.onPrimaryContainer,
                )
            }
        }
        Spacer(Modifier.height(Space.l))
        Row(horizontalArrangement = Arrangement.spacedBy(Space.s)) {
            HeroChip("今天", today, scheme.onPrimaryContainer, Modifier.weight(1f))
            HeroChip(
                "逾期",
                overdue,
                if (overdue > 0) scheme.error else scheme.onPrimaryContainer,
                Modifier.weight(1f),
            )
            HeroChip("重要", important, scheme.onPrimaryContainer, Modifier.weight(1f))
        }
    }
}

@Composable
private fun HeroChip(
    label: String,
    n: Int,
    color: androidx.compose.ui.graphics.Color,
    modifier: Modifier,
) {
    Row(
        modifier
            .clip(RoundedCornerShape(Radius.l))
            .background(color.copy(alpha = 0.08f))
            .heightIn(min = Dim.touch)
            .padding(horizontal = Space.m),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Text(
            label,
            style = MaterialTheme.typography.labelLarge,
            color = color.copy(alpha = 0.78f),
            modifier = Modifier.weight(1f),
            maxLines = 1,
        )
        com.tomato.miaoji.ui.kit.RollingNumber(
            n.toLong(),
            style = MaterialTheme.typography.titleMedium,
            fontWeight = FontWeight.Black,
            color = color,
        )
    }
}

// 撤销删除：写回原待办并恢复未到期的提醒
private fun restoreTodo(t: Todo) {
    val app = MiaojiApp.instance
    app.store.saveTodo(t)
    if (!t.done && t.dueAt > System.currentTimeMillis()) Reminders.set(app, "todo", t.id, t.dueAt)
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun SwipeTodo(
    t: Todo,
    modifier: Modifier,
    onToggle: () -> Unit,
    onDelete: () -> Unit,
    onEdit: () -> Unit,
    onStar: () -> Unit,
) {
    // 滑动状态随待办版本重建：撤销后同 key 复活的条目不会带着上次的“已删除”状态再触发一次
    val state = key(t.updated) { rememberSwipeToDismissBoxState() }
    val buzz = rememberBuzz()
    var fired by remember(state) { mutableStateOf(false) }
    var crossed by remember(state) { mutableStateOf(false) }
    var asking by remember(state) { mutableStateOf(false) }
    val scope = androidx.compose.runtime.rememberCoroutineScope()
    LaunchedEffect(state, state.currentValue) {
        if (fired) return@LaunchedEffect
        when (state.currentValue) {
            // 快速甩动时 target/current 可能在同一帧变化，拖动中的阈值震动来不及触发，删除时补一次
            SwipeToDismissBoxValue.EndToStart -> {
                fired = true
                if (!crossed) buzz(Buzz.Threshold)
                asking = true
            }
            SwipeToDismissBoxValue.StartToEnd -> {
                fired = true
                onToggle()
                state.snapTo(SwipeToDismissBoxValue.Settled)
            }
            else -> Unit
        }
    }
    // 拖动越过或退回阈值时各震一次
    LaunchedEffect(state) {
        var target = state.targetValue
        var current = state.currentValue
        snapshotFlow { state.targetValue to state.currentValue }
            .collect { (t2, c2) ->
                if (
                    t2 != target &&
                        c2 == SwipeToDismissBoxValue.Settled &&
                        current == SwipeToDismissBoxValue.Settled &&
                        !fired
                ) {
                    crossed = t2 != SwipeToDismissBoxValue.Settled
                    buzz(if (crossed) Buzz.Threshold else Buzz.ThresholdBack)
                }
                target = t2
                current = c2
            }
    }
    SwipeToDismissBox(
        state = state,
        modifier = modifier,
        backgroundContent = {
            val dir = state.dismissDirection
            val scheme = MaterialTheme.colorScheme
            val color =
                if (dir == SwipeToDismissBoxValue.EndToStart) scheme.errorContainer
                else scheme.primaryContainer
            // 只在真正滑动时画底色：按住缩小的卡片边缘不再透出蓝色
            if (dir != SwipeToDismissBoxValue.Settled)
                Row(
                    Modifier.fillMaxSize()
                        .clip(RoundedCornerShape(Radius.lx))
                        .background(color)
                        .padding(horizontal = Space.xxl),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement =
                        if (dir == SwipeToDismissBoxValue.EndToStart) Arrangement.End
                        else Arrangement.Start,
                ) {
                    if (dir == SwipeToDismissBoxValue.EndToStart)
                        Icon(Icons.Rounded.Delete, "删除", tint = scheme.onErrorContainer)
                    else if (dir == SwipeToDismissBoxValue.StartToEnd)
                        Text(
                            "完成",
                            style = MaterialTheme.typography.labelLarge,
                            color = scheme.onPrimaryContainer,
                        )
                }
        },
    ) {
        TodoRow(t, onToggle, onEdit, onStar)
    }
    // 左滑删除先确认：取消或返回时卡片弹回原位，可以再次左滑
    if (asking)
        com.tomato.miaoji.ui.kit.ConfirmDialog(
            title = "删除这条待办？",
            text =
                "“${t.text.take(ConfirmPreview)}${if (t.text.length > ConfirmPreview) "…" else ""}”${if (t.steps.isNotEmpty()) "和它的 ${t.steps.size} 个子步骤" else ""}会被删除，删除后可在底部提示里撤销。",
            confirm = "删除",
            danger = true,
            onDismiss = {
                if (asking) {
                    asking = false
                    scope.launch {
                        state.reset()
                        fired = false
                        crossed = false
                    }
                }
            },
            onConfirm = {
                asking = false
                onDelete()
            },
        )
}

// 列表里的子步骤计数：点一下就地展开或收起子步骤，箭头随之翻转；触控区补足 48dp
@Composable
private fun StepToggle(done: Int, total: Int, open: Boolean, onClick: () -> Unit) {
    val scheme = MaterialTheme.colorScheme
    val all = done == total
    val rot by animateFloatAsState(if (open) 180f else 0f, Motion.fastSpatial(), label = "stepChev")
    val source = remember { com.tomato.miaoji.ui.kit.HeldInteractionSource() }
    val tint = if (all) scheme.primary else scheme.onSurfaceVariant
    // 外层保证 48dp 可点高度，里面是和时间标签同款的浅底胶囊；图标按字号缩放，大字下不显得缩水
    val icon =
        with(androidx.compose.ui.platform.LocalDensity.current) {
            MaterialTheme.typography.labelLarge.fontSize.toDp() * StepIconScale
        }
    val pill by
        animateColorAsState(
            if (open) scheme.secondaryContainer else scheme.surfaceContainerHigh,
            Motion.fastEffects(),
            label = "stepPill",
        )
    Box(
        Modifier.heightIn(min = Dim.touch)
            .pressScale(source, 0.94f)
            .clickable(
                interactionSource = source,
                indication = null,
                role = Role.Button,
                onClick = tapped(Buzz.Segment, onClick),
            )
            .semantics { stateDescription = if (open) "已展开" else "已收起" },
        contentAlignment = Alignment.Center,
    ) {
        Row(
            Modifier.clip(CircleShape)
                .background(pill)
                .padding(start = Space.s, end = Space.xs, top = Space.xxs, bottom = Space.xxs),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Icon(Icons.Rounded.Checklist, null, tint = tint, modifier = Modifier.size(icon))
            Spacer(Modifier.width(Space.xs))
            Text(
                "子步骤 $done/$total",
                style = MaterialTheme.typography.labelLarge,
                color = tint,
                maxLines = 1,
                softWrap = false,
            )
            Icon(
                Icons.Rounded.ExpandMore,
                null,
                tint = tint,
                modifier = Modifier.size(icon * 1.25f).graphicsLayer { rotationZ = rot },
            )
        }
    }
}

// 子步骤开关图标相对字号的倍数
private const val StepIconScale = 1.15f

// 删除确认框里引用待办原文的最大字数
private const val ConfirmPreview = 40

@Composable
private fun TodoRow(t: Todo, onToggle: () -> Unit, onEdit: () -> Unit, onStar: () -> Unit) {
    val scheme = MaterialTheme.colorScheme
    val app = MiaojiApp.instance
    val buzz = rememberBuzz()
    var stepsOpen by rememberSaveable(t.id) { mutableStateOf(false) }
    val onStep: (Int) -> Unit = { i ->
        val st = t.steps[i]
        buzz(if (st.done) Buzz.Uncheck else Buzz.Check)
        app.store.saveTodo(
            t.copy(steps = t.steps.toMutableList().also { it[i] = st.copy(done = !st.done) })
        )
    }
    val overdue = !t.done && Reminders.overdue(t.dueAt)
    val source = remember { com.tomato.miaoji.ui.kit.HeldInteractionSource() }
    Row(
        Modifier.fillMaxWidth()
            .pressScale(source, 0.98f)
            .clip(RoundedCornerShape(Radius.lx))
            .background(scheme.surfaceContainerLow)
            .clickable(
                interactionSource = source,
                indication = androidx.compose.material3.ripple(),
            ) {
                onEdit()
            }
            .heightIn(min = TodoRowMin)
            .padding(start = Space.xs, end = Space.xs, top = Space.xs, bottom = Space.xs),
        verticalAlignment = Alignment.Top,
    ) {
        CheckCircle(t.done, description = if (t.done) "标为未完成" else "完成", onClick = onToggle)
        Column(
            Modifier.weight(1f)
                .padding(start = Space.xs, end = Space.xs, top = Space.m, bottom = Space.xs),
            verticalArrangement = Arrangement.spacedBy(Space.xs),
        ) {
            val color by
                animateColorAsState(
                    if (t.done) scheme.outline else scheme.onSurface,
                    Motion.defaultEffects(),
                    label = "todoText",
                )
            // 完成时删除线从左向右划过
            val strike by
                animateFloatAsState(
                    if (t.done) 1f else 0f,
                    Motion.defaultSpatial(),
                    label = "strike",
                )
            var layout by remember {
                mutableStateOf<androidx.compose.ui.text.TextLayoutResult?>(null)
            }
            Text(
                t.text,
                style = MaterialTheme.typography.bodyLarge,
                color = color,
                maxLines = 3,
                overflow = TextOverflow.Ellipsis,
                onTextLayout = { layout = it },
                modifier =
                    Modifier.drawWithContent {
                        drawContent()
                        val l = layout ?: return@drawWithContent
                        if (strike <= 0.01f) return@drawWithContent
                        for (line in 0 until l.lineCount) {
                            val y = (l.getLineTop(line) + l.getLineBottom(line)) / 2
                            val w = l.getLineRight(line) - l.getLineLeft(line)
                            val total =
                                (0 until l.lineCount)
                                    .sumOf { (l.getLineRight(it) - l.getLineLeft(it)).toDouble() }
                                    .toFloat()
                            val before =
                                (0 until line)
                                    .sumOf { (l.getLineRight(it) - l.getLineLeft(it)).toDouble() }
                                    .toFloat()
                            val p = ((strike * total - before) / w).coerceIn(0f, 1f)
                            if (p > 0f)
                                drawLine(
                                    color,
                                    androidx.compose.ui.geometry.Offset(l.getLineLeft(line), y),
                                    androidx.compose.ui.geometry.Offset(
                                        l.getLineLeft(line) + w * p,
                                        y,
                                    ),
                                    2.dp.toPx(),
                                )
                        }
                    },
            )
            // 大字号下时间和子步骤放不下一行时整体换行，不把文字挤成竖排
            if ((t.dueAt > 0 && !t.done) || t.steps.isNotEmpty())
                androidx.compose.foundation.layout.FlowRow(
                    horizontalArrangement = Arrangement.spacedBy(Space.s),
                    itemVerticalAlignment = Alignment.CenterVertically,
                ) {
                    if (t.dueAt > 0 && !t.done)
                        Tag(
                            Fmt.due(t.dueAt),
                            Icons.Rounded.Schedule,
                            tint = if (overdue) scheme.error else scheme.onSurfaceVariant,
                        )
                    if (t.steps.isNotEmpty())
                        StepToggle(t.steps.count { it.done }, t.steps.size, stepsOpen) {
                            stepsOpen = !stepsOpen
                        }
                }
            // 子步骤就地展开：在列表里直接勾选，不用进编辑页
            androidx.compose.animation.AnimatedVisibility(
                visible = stepsOpen && t.steps.isNotEmpty(),
                enter =
                    androidx.compose.animation.expandVertically(Motion.defaultSpatial()) +
                        fadeIn(Motion.fastEffects()),
                exit =
                    androidx.compose.animation.shrinkVertically(Motion.fastSpatial()) +
                        fadeOut(Motion.fastEffects()),
            ) {
                Column {
                    t.steps.forEachIndexed { i, st ->
                        Row(
                            Modifier.fillMaxWidth().heightIn(min = Dim.touch),
                            verticalAlignment = Alignment.CenterVertically,
                        ) {
                            CheckCircle(st.done, description = st.text) { onStep(i) }
                            Text(
                                st.text,
                                style = MaterialTheme.typography.bodyMedium,
                                color = if (st.done) scheme.outline else scheme.onSurface,
                                textDecoration = if (st.done) TextDecoration.LineThrough else null,
                                maxLines = 2,
                                overflow = TextOverflow.Ellipsis,
                                modifier = Modifier.weight(1f),
                            )
                        }
                    }
                }
            }
        }
        if (!t.done) {
            IconButton(onClick = tapped(action = onStar)) {
                Icon(
                    Icons.Rounded.Flag,
                    if (t.important) "取消重要" else "标为重要",
                    tint = if (t.important) scheme.tertiary else scheme.outlineVariant,
                )
            }
        }
    }
}

// 勾选圆：底色从圆心弹开填满，对勾随后一笔画出来；勾上的那一下外圈荡开一道淡环。
// 取消勾选时对勾先收回、底色再缩走。减少动态时直接切到终态。
@Composable
fun CheckCircle(checked: Boolean, description: String? = null, onClick: () -> Unit) {
    val scheme = MaterialTheme.colorScheme
    val tap = tapped(action = onClick)
    val reduce = com.tomato.miaoji.ui.LocalReduceMotion.current
    val fill = remember { Animatable(if (checked) 1f else 0f) }
    val tick = remember { Animatable(if (checked) 1f else 0f) }
    val ring = remember { Animatable(0f) }
    var settled by remember { mutableStateOf(checked) }
    LaunchedEffect(checked) {
        if (checked == settled) return@LaunchedEffect
        settled = checked
        if (reduce) {
            fill.snapTo(if (checked) 1f else 0f)
            tick.snapTo(if (checked) 1f else 0f)
            return@LaunchedEffect
        }
        kotlinx.coroutines.coroutineScope {
            if (checked) {
                launch { fill.animateTo(1f, Motion.bouncy()) }
                launch {
                    kotlinx.coroutines.delay(CheckTickDelay)
                    tick.animateTo(
                        1f,
                        androidx.compose.animation.core.tween(
                            CheckDrawMs,
                            easing = com.tomato.miaoji.ui.theme.Easing.emphasizedDecelerate,
                        ),
                    )
                }
                launch {
                    ring.snapTo(0f)
                    ring.animateTo(
                        1f,
                        androidx.compose.animation.core.tween(
                            CheckRingMs,
                            easing = com.tomato.miaoji.ui.theme.Easing.standardDecelerate,
                        ),
                    )
                    ring.snapTo(0f)
                }
            } else {
                launch { tick.animateTo(0f, Motion.fastEffects()) }
                launch { fill.animateTo(0f, Motion.fastSpatial()) }
            }
        }
    }
    val outline by
        animateColorAsState(
            if (checked) scheme.primary else scheme.outline,
            Motion.defaultEffects(),
            label = "checkOutline",
        )
    val primary = scheme.primary
    val onPrimary = scheme.onPrimary
    val source = remember { com.tomato.miaoji.ui.kit.HeldInteractionSource() }
    val path = remember { androidx.compose.ui.graphics.Path() }
    val part = remember { androidx.compose.ui.graphics.Path() }
    val measure = remember { androidx.compose.ui.graphics.PathMeasure() }
    Box(
        Modifier.size(48.dp)
            .pressScale(source, 0.85f)
            .toggleable(
                value = checked,
                interactionSource = source,
                indication = androidx.compose.material3.ripple(bounded = false),
                role = androidx.compose.ui.semantics.Role.Checkbox,
                onValueChange = { tap() },
            )
            .then(
                if (description != null) Modifier.semantics { contentDescription = description }
                else Modifier
            )
            .drawBehind {
                val c = center
                val r = CheckSize.toPx() / 2f
                val stroke = CheckStroke.toPx()
                // 外圈荡开的淡环
                val g = ring.value
                if (g > 0f)
                    drawCircle(
                        primary.copy(alpha = (1f - g) * CheckRingAlpha),
                        radius = r + (CheckRingReach.toPx() * g),
                        center = c,
                        style = androidx.compose.ui.graphics.drawscope.Stroke(stroke * (1f - g) + 1f),
                    )
                // 轮廓圈：填满后被底色盖住
                drawCircle(
                    outline,
                    radius = r - stroke / 2f,
                    center = c,
                    style = androidx.compose.ui.graphics.drawscope.Stroke(stroke),
                )
                val f = fill.value
                if (f > 0f) drawCircle(primary, radius = r * f.coerceAtMost(1.1f), center = c)
                val t = tick.value
                if (t > 0f) {
                    path.reset()
                    path.moveTo(c.x - r * 0.42f, c.y + r * 0.02f)
                    path.lineTo(c.x - r * 0.1f, c.y + r * 0.34f)
                    path.lineTo(c.x + r * 0.46f, c.y - r * 0.3f)
                    measure.setPath(path, false)
                    part.reset()
                    measure.getSegment(0f, measure.length * t, part, true)
                    drawPath(
                        part,
                        onPrimary,
                        style =
                            androidx.compose.ui.graphics.drawscope.Stroke(
                                width = CheckStroke.toPx() * 1.1f,
                                cap = androidx.compose.ui.graphics.StrokeCap.Round,
                                join = androidx.compose.ui.graphics.StrokeJoin.Round,
                            ),
                    )
                }
            },
        contentAlignment = Alignment.Center,
    ) {}
}

private val CheckSize = 24.dp
private val CheckStroke = 2.dp
private val CheckRingReach = 10.dp
private const val CheckRingAlpha = 0.5f
private const val CheckTickDelay = 70L
private const val CheckDrawMs = 220
private const val CheckRingMs = 420

// 快捷时间：今天 18:00（已过则顺延到明天）、明天 09:00、下周一 09:00
private fun quickTimes(now: Long = System.currentTimeMillis()): List<Pair<String, Long>> {
    fun at(daysAhead: Int, hour: Int) =
        Calendar.getInstance()
            .apply {
                timeInMillis = now
                add(Calendar.DAY_OF_YEAR, daysAhead)
                set(Calendar.HOUR_OF_DAY, hour)
                set(Calendar.MINUTE, 0)
                set(Calendar.SECOND, 0)
                set(Calendar.MILLISECOND, 0)
            }
            .timeInMillis
    val tonight = at(0, 18)
    val monday =
        Calendar.getInstance()
            .apply { timeInMillis = now }
            .let { c ->
                val d = (Calendar.MONDAY - c.get(Calendar.DAY_OF_WEEK) + 7) % 7
                at(if (d == 0) 7 else d, 9)
            }
    return listOfNotNull(
        if (tonight > now) "今晚" to tonight else null,
        "明早" to at(1, 9),
        "下周一" to monday,
    )
}

@Composable
fun TodoSheet(initial: Todo?, onDismiss: () -> Unit) {
    val app = MiaojiApp.instance
    val nav = LocalNav.current
    val activity = LocalContext.current as? Activity
    val sheet = rememberSheetState(onDismiss)
    val buzz = rememberBuzz()
    var text by rememberSaveable { mutableStateOf(initial?.text ?: "") }
    var due by rememberSaveable { mutableLongStateOf(initial?.dueAt ?: 0L) }
    var important by rememberSaveable { mutableStateOf(initial?.important ?: false) }
    var pickDate by remember { mutableStateOf(false) }
    var added by remember { mutableIntStateOf(0) }
    var steps by
        rememberSaveable(stateSaver = StepsSaver) { mutableStateOf(initial?.steps ?: emptyList()) }
    var step by rememberSaveable { mutableStateOf("") }
    // 子步骤收在选项里：已有子步骤时默认展开，否则点“子步骤”选项再展开
    var showSteps by rememberSaveable { mutableStateOf(initial?.steps?.isNotEmpty() == true) }
    val focus = remember { FocusRequester() }
    val stepFocus = remember { FocusRequester() }
    var focusStep by remember { mutableStateOf(false) }
    LaunchedEffect(focusStep, showSteps) {
        if (focusStep && showSteps) {
            runCatching { stepFocus.requestFocus() }
            focusStep = false
        }
    }
    // 打开时不自动聚焦输入框、不弹键盘：先看清快捷时间等选项，点输入框才开始打字

    val inlineSheet = com.tomato.miaoji.ui.kit.LocalInlineSheet.current
    fun askNotify() {
        if (
            activity != null &&
                !Reminders.canNotify(activity) &&
                android.os.Build.VERSION.SDK_INT >= 33 &&
                !app.prefs.notifyAsked
        ) {
            app.prefs.notifyAsked = true
            activity.requestPermissions(arrayOf(android.Manifest.permission.POST_NOTIFICATIONS), 7)
        }
    }

    fun save() {
        if (text.isBlank()) return
        val all = if (step.isNotBlank()) steps + Step(step.trim()) else steps
        val t =
            (initial ?: Todo(text = text.trim())).copy(
                text = text.trim(),
                dueAt = due,
                important = important,
                steps = all,
            )
        app.store.saveTodo(t)
        buzz(Buzz.Confirm)
        if (due > System.currentTimeMillis() && !t.done) {
            Reminders.set(app, "todo", t.id, due)
            guardReminder(activity, nav, inline = inlineSheet) { sheet.close() }
        } else Reminders.cancel(app, "todo", t.id)
        if (initial == null) {
            text = ""
            due = 0
            important = false
            steps = emptyList()
            step = ""
            showSteps = false
            added++
            runCatching { focus.requestFocus() }
        } else sheet.close()
    }

    MiaoSheet(sheet) {
        // 内容区单独滚动，“添加/保存”钉在底表底部：横屏弹出键盘时按钮也始终可见
        Column(
            Modifier.fillMaxWidth()
                .weight(1f, fill = false)
                .verticalScroll(rememberScrollState())
                .padding(horizontal = Space.page)
        ) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Text(
                    if (initial == null) "新建待办" else "编辑待办",
                    style = MaterialTheme.typography.titleLarge,
                    modifier = Modifier.weight(1f),
                )
                AnimatedContent(
                    added,
                    transitionSpec = {
                        (slideInVertically(Motion.fastSpatial()) { it } +
                                fadeIn(Motion.fastEffects()))
                            .togetherWith(
                                slideOutVertically(Motion.fastSpatial()) { -it } +
                                    fadeOut(Motion.fastEffects())
                            )
                    },
                    label = "added",
                ) { n ->
                    if (n > 0)
                        Tag("已添加 $n 项", tint = MaterialTheme.colorScheme.primary)
                }
                Spacer(Modifier.width(com.tomato.miaoji.ui.kit.LocalSheetCloseInset.current))
                if (initial != null) {
                    IconButton(
                        onClick =
                            tapped {
                                buzz(Buzz.Danger)
                                app.store.deleteTodos(listOf(initial.id))
                                Reminders.cancel(app, "todo", initial.id)
                                sheet.close { nav.toast("已删除待办", "撤销") { restoreTodo(initial) } }
                            }
                    ) {
                        Icon(Icons.Rounded.Delete, "删除", tint = MaterialTheme.colorScheme.error)
                    }
                }
            }
            Spacer(Modifier.size(Space.l))
            TextField(
                text,
                { v ->
                    if (v.contains('\n')) {
                        text = v.replace("\n", "")
                        save()
                    } else if (v.length <= 500) text = v
                },
                placeholder = { Text("要做什么") },
                modifier = Modifier.fillMaxWidth().focusRequester(focus),
                shape = RoundedCornerShape(Radius.l),
                textStyle = MaterialTheme.typography.bodyLarge,
                keyboardOptions = KeyboardOptions(imeAction = ImeAction.Done),
                keyboardActions = KeyboardActions(onDone = { save() }),
                colors =
                    TextFieldDefaults.colors(
                        focusedIndicatorColor = androidx.compose.ui.graphics.Color.Transparent,
                        unfocusedIndicatorColor = androidx.compose.ui.graphics.Color.Transparent,
                        focusedContainerColor = MaterialTheme.colorScheme.surfaceContainerHighest,
                        unfocusedContainerColor = MaterialTheme.colorScheme.surfaceContainerHighest,
                    ),
            )
            Spacer(Modifier.size(Space.m))
            Row(
                Modifier.fillMaxWidth().horizontalScroll(rememberScrollState()),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(Space.s),
            ) {
                SheetChip("重要", Icons.Rounded.Flag, important) {
                    buzz(if (important) Buzz.Off else Buzz.On)
                    important = !important
                }
                SheetChip(
                    if (steps.isEmpty()) "子步骤" else "子步骤 ${steps.size}",
                    Icons.Rounded.Checklist,
                    showSteps || steps.isNotEmpty(),
                ) {
                    buzz(Buzz.Segment)
                    if (!showSteps) {
                        showSteps = true
                        focusStep = true
                    } else if (steps.isEmpty() && step.isBlank()) showSteps = false
                    else focusStep = true
                }
                SheetChip(if (due > 0) Fmt.due(due) else "提醒时间", Icons.Rounded.Schedule, due > 0) {
                    pickDate = true
                }
                if (due == 0L)
                    quickTimes().forEach { (label, at) ->
                        SheetChip(label, Icons.Rounded.Bolt, false) {
                            buzz(Buzz.Segment)
                            due = at
                            askNotify()
                        }
                    }
                else
                    SheetChip("清除", Icons.Rounded.Close, false) {
                        buzz(Buzz.Off)
                        due = 0
                    }
            }
            androidx.compose.animation.AnimatedVisibility(
                visible = showSteps,
                enter =
                    androidx.compose.animation.expandVertically(Motion.defaultSpatial()) +
                        fadeIn(Motion.fastEffects()),
                exit =
                    androidx.compose.animation.shrinkVertically(Motion.fastSpatial()) +
                        fadeOut(Motion.fastEffects()),
            ) {
                StepList(
                    steps,
                    step,
                    stepFocus,
                    onStep = { step = it.take(200) },
                    onChange = { steps = it },
                ) {
                    if (step.isNotBlank()) {
                        steps = steps + Step(step.trim())
                        step = ""
                    }
                }
            }
        }
        Button(
            onClick = tapped { save() },
            enabled = text.isNotBlank(),
            modifier =
                Modifier.fillMaxWidth()
                    .padding(horizontal = Space.page, vertical = Space.m)
                    .heightIn(min = 52.dp),
        ) {
            Text(if (initial == null) "添加" else "保存", style = MaterialTheme.typography.titleMedium)
        }
    }

    if (pickDate) {
        DateTimeDialog(
            due,
            clearLabel = if (due > 0) "清除提醒" else null,
            onDismiss = { pickDate = false },
            onClear = { due = 0 },
        ) {
            due = it
            askNotify()
        }
    }
}

@Composable
fun SheetChip(
    text: String,
    icon: androidx.compose.ui.graphics.vector.ImageVector,
    active: Boolean,
    onClick: () -> Unit,
) {
    val scheme = MaterialTheme.colorScheme
    val bg by
        animateColorAsState(
            if (active) scheme.tertiaryContainer else scheme.surfaceContainerHighest,
            Motion.defaultEffects(),
            label = "sc",
        )
    val fg = if (active) scheme.onTertiaryContainer else scheme.onSurfaceVariant
    Row(
        Modifier.clip(CircleShape)
            .background(bg)
            .clickable(onClick = tapped(action = onClick))
            .heightIn(min = 40.dp)
            .padding(horizontal = Space.m),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Icon(icon, null, tint = fg, modifier = Modifier.size(18.dp))
        Spacer(Modifier.width(Space.xs))
        Text(text, style = MaterialTheme.typography.labelLarge, color = fg)
    }
}

// 子步骤在旋转、进程回收后保留：存成“文字+完成状态”的扁平列表
private val StepsSaver =
    androidx.compose.runtime.saveable.listSaver<List<Step>, Any>(
        save = { list -> list.flatMap { listOf(it.text, it.done) } },
        restore = { flat -> flat.chunked(2).map { Step(it[0] as String, it[1] as Boolean) } },
    )

// 子步骤：拆分一项待办，逐步勾选
@Composable
private fun StepList(
    steps: List<Step>,
    draft: String,
    focus: FocusRequester,
    onStep: (String) -> Unit,
    onChange: (List<Step>) -> Unit,
    onAdd: () -> Unit,
) {
    val scheme = MaterialTheme.colorScheme
    val buzz = rememberBuzz()
    Column(Modifier.fillMaxWidth().padding(top = Space.m).animateContentSize(Motion.sizeSpatial)) {
        steps.forEachIndexed { i, st ->
            Row(
                Modifier.fillMaxWidth().heightIn(min = 48.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                CheckCircle(st.done, description = st.text) {
                    buzz(if (st.done) Buzz.Uncheck else Buzz.Check)
                    onChange(steps.toMutableList().also { it[i] = st.copy(done = !st.done) })
                }
                Text(
                    st.text,
                    style = MaterialTheme.typography.bodyLarge,
                    color = if (st.done) scheme.outline else scheme.onSurface,
                    textDecoration = if (st.done) TextDecoration.LineThrough else null,
                    modifier = Modifier.weight(1f),
                )
                IconButton(
                    onClick = tapped(Buzz.Back) { onChange(steps.filterIndexed { j, _ -> j != i }) }
                ) {
                    Icon(Icons.Rounded.Close, "删除步骤", tint = scheme.onSurfaceVariant)
                }
            }
        }
        Row(
            Modifier.fillMaxWidth()
                .heightIn(min = 48.dp)
                .clip(RoundedCornerShape(Radius.l))
                .background(scheme.surfaceContainerHighest)
                .padding(start = Space.m),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Icon(Icons.Rounded.Add, null, tint = scheme.primary)
            Spacer(Modifier.width(Space.m))
            androidx.compose.foundation.text.BasicTextField(
                draft,
                { v -> if (v.contains('\n')) onAdd() else onStep(v) },
                singleLine = true,
                textStyle = MaterialTheme.typography.bodyLarge.copy(color = scheme.onSurface),
                cursorBrush = androidx.compose.ui.graphics.SolidColor(scheme.primary),
                keyboardOptions = KeyboardOptions(imeAction = ImeAction.Next),
                keyboardActions = KeyboardActions(onNext = { onAdd() }),
                modifier =
                    Modifier.weight(1f).focusRequester(focus).bringIntoViewOnFocus(steps.size),
                decorationBox = { inner ->
                    Box {
                        if (draft.isEmpty())
                            Text(
                                "添加子步骤，回车继续下一步",
                                style = MaterialTheme.typography.bodyLarge,
                                color = scheme.onSurfaceVariant,
                            )
                        inner()
                    }
                },
            )
            if (draft.isNotBlank()) TextButton(onClick = tapped(action = onAdd)) { Text("添加") }
        }
    }
}

// 待办行最小高度：单行文字加 48dp 勾选区，上下各留 4dp
private val TodoRowMin = 56.dp

// 输入框获得焦点、键盘弹起改变可视区域、或刚回车加了一步（trigger 变化）时把自己滚进视野，横屏小高度下也能看到正在输入的内容
@OptIn(androidx.compose.foundation.ExperimentalFoundationApi::class)
private fun Modifier.bringIntoViewOnFocus(trigger: Any?): Modifier = composed {
    val req = remember { androidx.compose.foundation.relocation.BringIntoViewRequester() }
    var focused by remember { mutableStateOf(false) }
    val ime = WindowInsets.ime.getBottom(androidx.compose.ui.platform.LocalDensity.current)
    LaunchedEffect(focused, ime, trigger) {
        if (focused) {
            kotlinx.coroutines.delay(BringIntoViewDelay)
            req.bringIntoView()
        }
    }
    this.bringIntoViewRequester(req).onFocusChanged { focused = it.isFocused }
}

// 等键盘动画落定后再滚动，避免滚到半途的位置
private const val BringIntoViewDelay = 120L
