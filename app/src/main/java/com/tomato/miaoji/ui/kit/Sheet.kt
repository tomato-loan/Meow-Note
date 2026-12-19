package com.tomato.miaoji.ui.kit

import androidx.activity.compose.BackHandler
import androidx.compose.animation.core.Animatable
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.Orientation
import androidx.compose.foundation.gestures.draggable
import androidx.compose.foundation.gestures.rememberDraggableState
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.navigationBars
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBars
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.layout.windowInsetsPadding
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.rounded.Close
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.Stable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.input.nestedscroll.NestedScrollConnection
import androidx.compose.ui.input.nestedscroll.NestedScrollSource
import androidx.compose.ui.input.nestedscroll.nestedScroll
import androidx.compose.ui.layout.onSizeChanged
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalView
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.semantics.testTagsAsResourceId
import androidx.compose.ui.unit.Velocity
import androidx.compose.ui.unit.dp
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties
import com.tomato.miaoji.ui.theme.Dim
import com.tomato.miaoji.ui.theme.Motion
import com.tomato.miaoji.ui.theme.Radius
import com.tomato.miaoji.ui.theme.Space
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.launch

// 底部弹窗控制器：close() 先播放收起动画，再回调 onDismiss
@Stable
class SheetState
internal constructor(
    private val scope: CoroutineScope,
    private val onDismiss: () -> Unit,
    private val view: android.view.View? = null,
    private val inline: Boolean = false,
) {
    internal val offset = Animatable(1f)
    internal var height by mutableFloatStateOf(0f)
    internal var closing by mutableStateOf(false)
    internal var dragging by mutableStateOf(false)

    val progress: Float
        get() = 1f - offset.value

    fun close(then: () -> Unit = {}) {
        if (closing) return
        closing = true
        // 面板里的弹窗收起即收起整个悬浮面板：直接交给面板整体淡出，避免内容先消失只剩白块
        if (inline) {
            onDismiss()
            then()
            return
        }
        scope.launch {
            offset.animateTo(1f, Motion.fastSpatial())
            onDismiss()
            then()
        }
    }

    internal fun dragBy(dy: Float) {
        if (height <= 0f) return
        val before = offset.value
        val after = (before + dy / height).coerceIn(0f, 1f)
        if (view != null && (before - 0.35f) * (after - 0.35f) < 0f)
            Haptics.play(view, if (after > before) Buzz.Threshold else Buzz.ThresholdBack)
        scope.launch { offset.snapTo(after) }
    }

    internal fun settle(velocity: Float) {
        dragging = false
        if (velocity > 1400f || offset.value > 0.35f) close()
        else
            scope.launch {
                offset.animateTo(
                    0f,
                    Motion.defaultSpatial(),
                    initialVelocity = -velocity / height.coerceAtLeast(1f),
                )
            }
    }
}

@Composable
fun rememberSheetState(onDismiss: () -> Unit): SheetState {
    val scope = rememberCoroutineScope()
    val view = androidx.compose.ui.platform.LocalView.current
    val inline = LocalInlineSheet.current
    return remember { SheetState(scope, onDismiss, view, inline) }
}

// 为真时底部弹窗直接画在所在的容器里（悬浮写作面板用它把待办、闪念弹窗原样放进面板），弹窗里再开的弹窗照常是独立窗口
val LocalInlineSheet = androidx.compose.runtime.staticCompositionLocalOf { false }

// 面板里右上角关闭按钮占的宽度：标题行右侧的内容要让开它
val LocalSheetCloseInset = androidx.compose.runtime.staticCompositionLocalOf { 0.dp }

@Composable
private fun InlineSheet(
    state: SheetState,
    modifier: Modifier,
    content: @Composable ColumnScope.() -> Unit,
) {
    BackHandler { state.close() }
    val scheme = MaterialTheme.colorScheme
    val density = LocalDensity.current
    // 关闭键图标中心对齐标题首行垂直中心：标题行高一半减去按钮一半
    val closeLift =
        with(density) { MaterialTheme.typography.titleLarge.lineHeight.toDp() / 2 } - Dim.touch / 2
    Column(modifier.fillMaxWidth().padding(top = Space.l, bottom = Space.l)) {
        // 面板里没有下拉收起的把手，右上角给一个明确的关闭按钮
        androidx.compose.foundation.layout.Box(Modifier.weight(1f, fill = false)) {
            CompositionLocalProvider(
                LocalInlineSheet provides false,
                LocalSegmentColor provides scheme.surfaceContainerHigh,
                LocalSheetCloseInset provides Dim.touch,
            ) {
                Column(content = content)
            }
            androidx.compose.material3.IconButton(
                onClick = { state.close() },
                modifier =
                    Modifier.align(androidx.compose.ui.Alignment.TopEnd)
                        .offset(y = closeLift)
                        .padding(end = Space.s)
                        .testTag("panel_close"),
            ) {
                androidx.compose.material3.Icon(
                    androidx.compose.material.icons.Icons.Rounded.Close,
                    "关闭",
                    tint = scheme.onSurfaceVariant,
                )
            }
        }
    }
}

// 自绘底部弹窗：独立窗口、跟随键盘、拖拽有阻尼且不越界，避免系统弹窗满屏时的抖动
@Composable
fun MiaoSheet(
    state: SheetState,
    modifier: Modifier = Modifier,
    content: @Composable ColumnScope.() -> Unit,
) {
    if (LocalInlineSheet.current) {
        InlineSheet(state, modifier, content)
        return
    }
    if (!rememberHostSettled()) return
    Dialog(
        onDismissRequest = { state.close() },
        properties =
            DialogProperties(
                usePlatformDefaultWidth = false,
                decorFitsSystemWindows = false,
                dismissOnBackPress = false,
            ),
    ) {
        BareWindow()
        BackHandler { state.close() }
        LaunchedEffect(Unit) { state.offset.animateTo(0f, Motion.defaultSpatial()) }

        val scheme = MaterialTheme.colorScheme
        val nested =
            remember(state) {
                object : NestedScrollConnection {
                    override fun onPreScroll(
                        available: Offset,
                        source: NestedScrollSource,
                    ): Offset {
                        if (
                            available.y < 0 &&
                                state.offset.value > 0f &&
                                source == NestedScrollSource.UserInput
                        ) {
                            state.dragBy(available.y)
                            return Offset(0f, available.y)
                        }
                        return Offset.Zero
                    }

                    override fun onPostScroll(
                        consumed: Offset,
                        available: Offset,
                        source: NestedScrollSource,
                    ): Offset {
                        if (available.y > 0 && source == NestedScrollSource.UserInput) {
                            state.dragging = true
                            state.dragBy(available.y)
                            return Offset(0f, available.y)
                        }
                        return Offset.Zero
                    }

                    override suspend fun onPreFling(available: Velocity): Velocity {
                        if (state.offset.value > 0f) {
                            state.settle(available.y)
                            return available
                        }
                        return Velocity.Zero
                    }
                }
            }

        // 弹窗是独立窗口，测试标签要在这里再开一次才能被 UiAutomator 按 resource-id 找到
        BoxWithConstraints(Modifier.fillMaxSize().semantics { testTagsAsResourceId = true }) {
            val maxH = maxHeight
            Box(
                Modifier.fillMaxSize()
                    .graphicsLayer { alpha = (1f - state.offset.value).coerceIn(0f, 1f) }
                    .background(scheme.scrim.copy(alpha = ScrimAlpha))
                    .clickable(interactionSource = null, indication = null) { state.close() }
            )
            Box(
                Modifier.fillMaxSize()
                    .imePadding()
                    .windowInsetsPadding(WindowInsets.statusBars)
                    .padding(top = Space.x5),
                contentAlignment = Alignment.BottomCenter,
            ) {
                Surface(
                    color = scheme.surfaceContainerLow,
                    shape = RoundedCornerShape(topStart = Radius.xl, topEnd = Radius.xl),
                    modifier =
                        modifier
                            .widthIn(max = 640.dp)
                            .fillMaxWidth()
                            .heightIn(max = maxH)
                            .onSizeChanged { state.height = it.height.toFloat() }
                            // 弹簧收尾的回弹不越过停靠位置，避免最后一下往上顶再落回、底边露出一条缝
                            .graphicsLayer {
                                translationY =
                                    state.offset.value.coerceAtLeast(0f) *
                                        state.height.coerceAtLeast(size.height)
                            }
                            .nestedScroll(nested)
                            .draggable(
                                rememberDraggableState {
                                    state.dragging = true
                                    state.dragBy(it)
                                },
                                Orientation.Vertical,
                                onDragStopped = { v -> state.settle(v) },
                            ),
                ) {
                    Column(
                        Modifier.fillMaxWidth().windowInsetsPadding(WindowInsets.navigationBars)
                    ) {
                        Box(
                            Modifier.fillMaxWidth().padding(top = Space.m, bottom = Space.s),
                            contentAlignment = Alignment.Center,
                        ) {
                            Box(
                                Modifier.size(36.dp, 4.dp)
                                    .clip(CircleShape)
                                    .background(scheme.outlineVariant)
                            )
                        }
                        CompositionLocalProvider(
                            LocalSegmentColor provides scheme.surfaceContainerHigh
                        ) {
                            Column(Modifier.weight(1f, fill = false), content = content)
                        }
                    }
                }
            }
            ToastLayer(Modifier.align(Alignment.BottomCenter))
        }
    }
}
