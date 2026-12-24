package com.tomato.miaoji.ui.kit

import androidx.activity.compose.BackHandler
import androidx.compose.animation.*
import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.VectorConverter
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.animateDpAsState
import androidx.compose.foundation.background
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.isSpecified
import kotlinx.coroutines.launch
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.ArrowBack
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.graphics.BlendMode
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.CompositingStrategy
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.layout.boundsInRoot
import androidx.compose.ui.layout.layout
import androidx.compose.ui.layout.onGloballyPositioned
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalSoftwareKeyboardController
import androidx.compose.ui.semantics.*
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import com.tomato.miaoji.ui.LocalReduceMotion
import com.tomato.miaoji.ui.theme.Motion
import com.tomato.miaoji.ui.theme.Radius
import com.tomato.miaoji.ui.theme.Space
import kotlin.math.roundToInt

class CoachStep(val target: String, val title: String, val text: String)

class CoachState {
    val targets = mutableStateMapOf<String, Rect>()
}

// 只在教程显示期间记录位置，普通滚动不订阅坐标。
fun Modifier.coachTarget(state: CoachState?, id: String): Modifier =
    if (state == null) this else onGloballyPositioned { state.targets[id] = it.boundsInRoot() }

@Composable
fun CoachOverlay(
    state: CoachState,
    steps: List<CoachStep>,
    reveal: suspend (String) -> Unit = {},
    onFinish: () -> Unit,
) {
    var current by rememberSaveable { mutableStateOf(steps.first().target) }
    val index = steps.indexOfFirst { it.target == current }.coerceAtLeast(0)
    val step = steps[index]
    val buzz = rememberBuzz()
    val reduce = LocalReduceMotion.current
    val keyboard = LocalSoftwareKeyboardController.current
    val scheme = MaterialTheme.colorScheme
    val pad = with(LocalDensity.current) { Space.xs.toPx() }
    var origin by remember { mutableStateOf(Offset.Zero) }
    val hole = remember { Animatable(Rect.Zero, Rect.VectorConverter) }
    val target = state.targets[step.target]
    val progress by
        animateFloatAsState(
            (index + 1f) / steps.size,
            Motion.calmSpatial(),
            label = "guideProgress",
        )
    val latestReveal by rememberUpdatedState(reveal)
    val safe = WindowInsets.safeDrawing
    // 打开时遮罩淡入、聚光圈从目标中心张开；每到一步，聚光圈落定后向外扩散一圈光环（只播一次，不循环）
    val dim = remember { Animatable(if (reduce) 1f else 0f) }
    LaunchedEffect(Unit) { dim.animateTo(1f, androidx.compose.animation.core.tween(320, easing = com.tomato.miaoji.ui.theme.Easing.emphasizedDecelerate)) }
    val pulse = remember { Animatable(1f) }
    // 引导卡片跟着聚光圈换位置时弹簧滑过去，不再瞬移
    val cardPos = remember { Animatable(Offset.Unspecified, Offset.VectorConverter) }
    val cardTarget = remember { mutableStateOf(Offset.Unspecified) }
    LaunchedEffect(Unit) {
        snapshotFlow { cardTarget.value }.collect { t ->
            if (!t.isSpecified) return@collect
            if (reduce || !cardPos.value.isSpecified) cardPos.snapTo(t)
            else launch { cardPos.animateTo(t, Motion.defaultSpatial()) }
        }
    }
    LaunchedEffect(step.target) {
        keyboard?.hide()
        latestReveal(step.target)
    }
    LaunchedEffect(step.target, target, origin, pad, reduce) {
        if (target == null || target.isEmpty) return@LaunchedEffect
        val box = target.inflate(pad).translate(-origin)
        if (reduce) hole.snapTo(box)
        else {
            // 第一次从目标中心的一个点张开，之后在目标之间带弹性滑动并变形
            if (hole.value.isEmpty) hole.snapTo(Rect(box.center, box.center))
            pulse.snapTo(1f)
            hole.animateTo(box, Motion.defaultSpatial())
            pulse.snapTo(0f)
            pulse.animateTo(1f, androidx.compose.animation.core.tween(PulseMs, easing = com.tomato.miaoji.ui.theme.Easing.emphasizedDecelerate))
        }
    }
    fun move(delta: Int) {
        val next = steps.getOrNull(index + delta)
        if (next == null) {
            buzz(Buzz.Confirm)
            onFinish()
        } else {
            buzz(Buzz.Segment)
            current = next.target
        }
    }
    BackHandler(onBack = onFinish)
    Box(
        Modifier.fillMaxSize()
            .onGloballyPositioned { origin = it.boundsInRoot().topLeft }
            .semantics { paneTitle = "新手引导" }
            .graphicsLayer { compositingStrategy = CompositingStrategy.Offscreen }
            .drawBehind {
                drawRect(scheme.scrim.copy(alpha = 0.62f * dim.value))
                val h = hole.value
                if (h.width > 0f || h.height > 0f) {
                    val radius = CornerRadius(minOf(28.dp.toPx(), h.height / 2f, h.width / 2f))
                    drawRoundRect(
                        Color.Black,
                        h.topLeft,
                        h.size,
                        radius,
                        blendMode = BlendMode.Clear,
                    )
                    drawRoundRect(
                        scheme.primaryContainer,
                        h.topLeft,
                        h.size,
                        radius,
                        style = Stroke(2.dp.toPx()),
                    )
                    // 扩散光环：从聚光圈边缘向外 14dp，边走边淡
                    val q = pulse.value
                    if (q < 1f) {
                        val grow = 14.dp.toPx() * q
                        val r = h.inflate(grow)
                        drawRoundRect(
                            scheme.primaryContainer.copy(alpha = 0.9f * (1f - q)),
                            r.topLeft,
                            r.size,
                            CornerRadius(minOf(28.dp.toPx() + grow, r.height / 2f, r.width / 2f)),
                            style = Stroke((3.dp.toPx() * (1f - q)).coerceAtLeast(0.5f)),
                        )
                    }
                }
            }
    ) {
        Box(
            Modifier.matchParentSize()
                .clickable(interactionSource = null, indication = null) { move(1) }
                .clearAndSetSemantics {}
        )
        val margin = Space.m
        Surface(
            Modifier.layout { measurable, c ->
                val gap = margin.roundToPx()
                val top = safe.getTop(this) + gap
                val bottom = c.maxHeight - safe.getBottom(this) - gap
                val h = hole.value
                val above = h.top.roundToInt() - gap - top
                val below = bottom - h.bottom.roundToInt() - gap
                val side = maxOf(h.left.roundToInt(), c.maxWidth - h.right.roundToInt()) - 2 * gap
                val beside =
                    !h.isEmpty &&
                        maxOf(above, below) < 206.dp.roundToPx() &&
                        side >= 300.dp.roundToPx()
                val width =
                    minOf(400.dp.roundToPx(), if (beside) side else c.maxWidth - 2 * gap)
                        .coerceAtLeast(0)
                val room =
                    if (beside || h.isEmpty) bottom - top
                    else maxOf(above, below, 184.dp.roundToPx())
                val p =
                    measurable.measure(
                        c.copy(
                            minWidth = width,
                            maxWidth = width,
                            minHeight = 0,
                            maxHeight = minOf(room, bottom - top).coerceAtLeast(0),
                        )
                    )
                layout(c.maxWidth, c.maxHeight) {
                    val x =
                        if (!beside) (c.maxWidth - width) / 2
                        else if (h.center.x < c.maxWidth / 2) c.maxWidth - width - gap else gap
                    val y =
                        when {
                            beside || h.isEmpty -> (top + bottom - p.height) / 2
                            below >= above -> h.bottom.roundToInt() + gap
                            else -> h.top.roundToInt() - gap - p.height
                        }
                    val tgt = Offset(x.toFloat(), y.coerceIn(top, maxOf(top, bottom - p.height)).toFloat())
                    if (cardTarget.value != tgt) cardTarget.value = tgt
                    val at = cardPos.value.takeIf { it.isSpecified } ?: tgt
                    p.place(at.x.roundToInt(), at.y.roundToInt())
                }
            }
            .graphicsLayer {
                // 卡片随遮罩一起浮现：从略小处放大
                alpha = dim.value
                val k = 0.92f + 0.08f * dim.value
                scaleX = k
                scaleY = k
            },
            shape = RoundedCornerShape(Radius.xl),
            color = scheme.surfaceContainerLow,
        ) {
            Column(Modifier.padding(horizontal = Space.l, vertical = Space.s)) {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Text(
                        "${index + 1} / ${steps.size}",
                        style = MaterialTheme.typography.labelLarge,
                        color = scheme.primary,
                    )
                    StepDots(steps.size, index, Modifier.weight(1f).padding(horizontal = Space.m))
                    TextButton(onClick = tapped(Buzz.Back, onFinish)) { Text("跳过") }
                }
                AnimatedContent(
                    step,
                    modifier =
                        Modifier.weight(1f, fill = false).semantics {
                            liveRegion = LiveRegionMode.Polite
                        },
                    transitionSpec = {
                        val dir =
                            if (steps.indexOf(targetState) >= steps.indexOf(initialState)) 1 else -1
                        if (reduce) EnterTransition.None.togetherWith(ExitTransition.None)
                        else
                            (slideInHorizontally(Motion.defaultSpatial()) { it / 8 * dir } +
                                    fadeIn(Motion.defaultEffects()))
                                .togetherWith(
                                    slideOutHorizontally(Motion.fastSpatial()) { -it / 8 * dir } +
                                        fadeOut(Motion.fastEffects())
                                )
                    },
                    label = "guideText",
                ) { item ->
                    Column(
                        Modifier.fillMaxWidth().verticalScroll(rememberScrollState()),
                        verticalArrangement = Arrangement.spacedBy(Space.xs),
                    ) {
                        Text(
                            item.title,
                            style = MaterialTheme.typography.titleLarge,
                            fontWeight = FontWeight.Bold,
                            modifier = Modifier.semantics { heading() },
                        )
                        Text(
                            item.text,
                            style = MaterialTheme.typography.bodyLarge,
                            color = scheme.onSurfaceVariant,
                        )
                    }
                }
                Row(
                    Modifier.fillMaxWidth().padding(top = Space.s),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    if (index > 0)
                        IconButton(onClick = { move(-1) }) {
                            Icon(Icons.AutoMirrored.Rounded.ArrowBack, "上一步")
                        }
                    Spacer(Modifier.weight(1f))
                    Button(onClick = { move(1) }) {
                        Text(if (index == steps.lastIndex) "知道了" else "下一步")
                    }
                }
            }
        }
    }
}

private const val PulseMs = 900

// 步骤圆点：当前一步伸长成胶囊并换成主色，走过的点留在浅主色；切换时宽度和颜色按弹簧过渡。点多放不下时整体缩小间距
@Composable
private fun StepDots(count: Int, current: Int, modifier: Modifier) {
    val scheme = MaterialTheme.colorScheme
    BoxWithConstraints(modifier, contentAlignment = Alignment.CenterStart) {
        val gap = if (count <= 1) 0.dp else minOf(6.dp, (maxWidth - 22.dp - 6.dp * (count - 1)) / (count - 1)).coerceAtLeast(2.dp)
        Row(horizontalArrangement = Arrangement.spacedBy(gap), verticalAlignment = Alignment.CenterVertically) {
            repeat(count) { i ->
                val w by animateDpAsState(if (i == current) 22.dp else 6.dp, Motion.defaultSpatial(), label = "dotW")
                val c by animateColorAsState(
                    when {
                        i == current -> scheme.primary
                        i < current -> scheme.primary.copy(alpha = 0.45f)
                        else -> scheme.outlineVariant
                    },
                    Motion.defaultEffects(),
                    label = "dotC",
                )
                Box(Modifier.size(w, 6.dp).clip(CircleShape).background(c))
            }
        }
    }
}
