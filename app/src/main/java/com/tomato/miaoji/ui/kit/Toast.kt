package com.tomato.miaoji.ui.kit

import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.LinearEasing
import androidx.compose.animation.core.tween
import androidx.compose.animation.togetherWith
import androidx.compose.foundation.gestures.Orientation
import androidx.compose.foundation.gestures.draggable
import androidx.compose.foundation.gestures.rememberDraggableState
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.navigationBars
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.windowInsetsPadding
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Snackbar
import androidx.compose.material3.SnackbarData
import androidx.compose.material3.SnackbarDuration
import androidx.compose.material3.SnackbarHost
import androidx.compose.material3.SnackbarHostState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.drawWithContent
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.drawscope.clipPath
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.layout.onSizeChanged
import androidx.compose.ui.platform.LocalAccessibilityManager
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.unit.dp
import com.tomato.miaoji.ui.LocalNav
import com.tomato.miaoji.ui.LocalReduceMotion
import com.tomato.miaoji.ui.theme.Choreo
import com.tomato.miaoji.ui.theme.Easing
import com.tomato.miaoji.ui.theme.Motion
import com.tomato.miaoji.ui.theme.Radius
import com.tomato.miaoji.ui.theme.Space
import kotlin.math.abs
import kotlinx.coroutines.launch

// 提示条的统一样式：主界面和各个弹窗窗口共用。
// 不再用 SnackbarHost 自带的“原地淡入淡出 + 轻微缩放”，由这里自己编排：
// 新提示从底边弹簧升起（越过一点再落回）并从 85% 放大，收起时向下沉并缩小淡出；
// 一条替换另一条时旧的下沉、新的同时升起，不会在原地闪一下。计时与 SnackbarHost 同一算法。
@Composable
fun ToastHost(state: SnackbarHostState, modifier: Modifier = Modifier) {
    val current = state.currentSnackbarData
    val a11y = LocalAccessibilityManager.current
    val swiped = remember { java.util.Collections.newSetFromMap(java.util.WeakHashMap<SnackbarData, Boolean>()) }
    LaunchedEffect(current) {
        val data = current ?: return@LaunchedEffect
        val total = toastTotal(data, a11y)
        if (total != Long.MAX_VALUE) {
            kotlinx.coroutines.delay(total)
            data.dismiss()
        }
    }
    val reduce = LocalReduceMotion.current
    androidx.compose.animation.AnimatedContent(
        targetState = current,
        modifier = modifier,
        contentAlignment = androidx.compose.ui.Alignment.BottomCenter,
        transitionSpec = {
            val enter =
                if (reduce || targetState == null) androidx.compose.animation.EnterTransition.None
                else
                    androidx.compose.animation.slideInVertically(Motion.defaultSpatial()) { it } +
                        androidx.compose.animation.scaleIn(
                            Motion.fastSpatial(),
                            initialScale = ToastFrom,
                            transformOrigin = androidx.compose.ui.graphics.TransformOrigin(0.5f, 1f),
                        ) +
                        androidx.compose.animation.fadeIn(Motion.fastEffects())
            val gone = initialState?.let { it in swiped } == true
            val exit =
                if (reduce || initialState == null || gone) androidx.compose.animation.ExitTransition.None
                else
                    androidx.compose.animation.slideOutVertically(
                        tween(Choreo.POP_OUT_MS + 40, easing = Easing.emphasizedAccelerate)
                    ) { it / 2 } +
                        androidx.compose.animation.scaleOut(
                            tween(Choreo.POP_OUT_MS + 40, easing = Easing.emphasizedAccelerate),
                            targetScale = ToastOutScale,
                            transformOrigin = androidx.compose.ui.graphics.TransformOrigin(0.5f, 1f),
                        ) +
                        androidx.compose.animation.fadeOut(tween(Choreo.POP_OUT_MS, easing = LinearEasing))
            (enter togetherWith exit).using(androidx.compose.animation.SizeTransform(clip = false))
        },
        label = "toast",
    ) { data ->
        if (data != null) Toast(data, onSwiped = { swiped.add(data) })
    }
}

private fun toastTotal(
    data: SnackbarData,
    a11y: androidx.compose.ui.platform.AccessibilityManager?,
): Long {
    val base =
        when (data.visuals.duration) {
            SnackbarDuration.Short -> ShortMs
            SnackbarDuration.Long -> LongMs
            SnackbarDuration.Indefinite -> Long.MAX_VALUE
        }
    if (base == Long.MAX_VALUE) return base
    return a11y?.calculateRecommendedTimeoutMillis(
        base,
        containsIcons = true,
        containsText = true,
        containsControls = data.visuals.actionLabel != null,
    ) ?: base
}

// 一条提示：从下方弹起浮入；左右滑走即可关掉；带“撤销”等操作时底边有一条随时间缩短的细线，
// 线走完提示就收起，撤销还剩多久一眼可见。线的时长与 SnackbarHost 实际计时同一算法（含读屏放宽的时长）。
@Composable
private fun Toast(data: SnackbarData, onSwiped: () -> Unit) {
    val scope = rememberCoroutineScope()
    val density = LocalDensity.current
    val buzz = rememberBuzz()
    val drag = remember(data) { Animatable(0f) }
    val left = remember(data) { Animatable(1f) }
    val width = remember(data) { floatArrayOf(1f) }
    val hasAction = data.visuals.actionLabel != null
    val a11y = LocalAccessibilityManager.current
    val total = remember(data, a11y) { toastTotal(data, a11y) }
    LaunchedEffect(data) {
        if (hasAction && total != Long.MAX_VALUE)
            left.animateTo(0f, tween(total.toInt(), easing = LinearEasing))
    }
    val bar = MaterialTheme.colorScheme.inversePrimary
    val shape = RoundedCornerShape(Radius.l)
    val crossed = remember(data) { booleanArrayOf(false) }
    val offset = remember(data) { floatArrayOf(0f) }
    Snackbar(
        data,
        modifier =
            // 拖动手势必须放在位移图层的外面：手势若在图层里面，坐标会随提示条一起平移，
            // 手指每移动一点都被抵消，只有很用力地甩才划得走。放在外面后提示条完全跟手。
            Modifier.onSizeChanged { width[0] = it.width.coerceAtLeast(1).toFloat() }
                .draggable(
                    rememberDraggableState { d ->
                        // 先同步记下位移再交给动画值，越线判断不会落后一帧
                        offset[0] += d
                        val now = offset[0]
                        scope.launch { drag.snapTo(now) }
                        val over = abs(now) > with(density) { SwipeMin.toPx() }
                        if (over != crossed[0]) {
                            crossed[0] = over
                            buzz(if (over) Buzz.Threshold else Buzz.ThresholdBack)
                        }
                    },
                    Orientation.Horizontal,
                    onDragStarted = {
                        // 接住正在回弹的提示条：从它当前的位置继续跟手
                        drag.stop()
                        offset[0] = drag.value
                    },
                    onDragStopped = { v ->
                        // 只要真的横向滑动过（越过很短的一段距离，或松手时还带着一点速度）就直接划走，
                        // 不再要求滑过三分之一宽或用力甩；往回拖到原位附近、速度也很小才算取消
                        val minMove = with(density) { SwipeMin.toPx() }
                        val minSpeed = with(density) { FlingAway.toPx() }
                        val away = abs(offset[0]) > minMove || abs(v) > minSpeed
                        if (away) {
                            // 划走：带着手指的速度继续飞出屏幕，同时立刻让出位置；不等飞完再收起，下一条提示也不会被它挡住
                            val dir = if ((if (abs(v) > minSpeed) v else offset[0]) > 0f) 1f else -1f
                            onSwiped()
                            crossed[0] = false
                            kotlinx.coroutines.coroutineScope {
                                launch {
                                    drag.animateTo(
                                        dir * width[0] * 1.3f,
                                        androidx.compose.animation.core.spring(1f, 1400f),
                                        initialVelocity = if (kotlin.math.sign(v) == dir) v else 0f,
                                    )
                                }
                                launch {
                                    kotlinx.coroutines.delay(SwipeDismissDelay)
                                    data.dismiss()
                                }
                            }
                        } else {
                            offset[0] = 0f
                            crossed[0] = false
                            drag.animateTo(0f, Motion.bouncy(), initialVelocity = v)
                        }
                    },
                )
                .graphicsLayer {
                    // 跟手横滑：边走边朝滑动方向轻微倾斜、略缩小，越远越淡
                    val f = (drag.value / width[0]).coerceIn(-1.2f, 1.2f)
                    translationX = drag.value
                    rotationZ = f * SwipeTilt
                    val s = 1f - abs(f) * 0.06f
                    scaleX = s
                    scaleY = s
                    alpha = (1f - abs(f) * 0.9f).coerceIn(0f, 1f)
                }
                .drawWithContent {
                    drawContent()
                    if (hasAction && total != Long.MAX_VALUE) {
                        // Snackbar 自己在外面留了一圈边距，细线画在卡片本体里、沿卡片圆角裁切
                        val p = SnackbarInset.toPx()
                        val h = BarHeight.toPx()
                        val r = Radius.l.toPx()
                        val card =
                            androidx.compose.ui.graphics.Path().apply {
                                addRoundRect(
                                    androidx.compose.ui.geometry.RoundRect(
                                        p,
                                        p,
                                        size.width - p,
                                        size.height - p,
                                        androidx.compose.ui.geometry.CornerRadius(r),
                                    )
                                )
                            }
                        clipPath(card) {
                            drawRect(
                                bar,
                                Offset(p, size.height - p - h),
                                Size((size.width - 2 * p) * left.value, h),
                            )
                        }
                    }
                },
        shape = shape,
        containerColor = MaterialTheme.colorScheme.inverseSurface,
    )
}

// 与 Material 3 SnackbarHost 内部计时一致
private const val ShortMs = 4000L
private const val LongMs = 10000L
private const val ToastFrom = 0.85f
private const val ToastOutScale = 0.92f
private const val SwipeTilt = 6f
// 横滑超过这段距离（或松手速度超过 FlingAway）就划走
private val SwipeMin = 24.dp
private val FlingAway = 120.dp
private const val SwipeDismissDelay = 140L
private val BarHeight = 3.dp
// Material 3 Snackbar(data) 内部给卡片外加的边距
private val SnackbarInset = 12.dp

// 弹窗是独立窗口，会盖住主界面的提示条：每个弹窗窗口登记一层，只有最上面那层画提示条
@Composable
fun ToastLayer(modifier: Modifier = Modifier) {
    val nav = LocalNav.current
    val token = remember { Any() }
    DisposableEffect(nav) {
        nav.toastLayers.add(token)
        onDispose { nav.toastLayers.remove(token) }
    }
    if (nav.toastLayers.lastOrNull() === token)
        ToastHost(
            nav.snack,
            modifier.windowInsetsPadding(WindowInsets.navigationBars).imePadding().padding(Space.l),
        )
}
