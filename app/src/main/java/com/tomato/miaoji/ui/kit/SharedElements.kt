package com.tomato.miaoji.ui.kit

import androidx.compose.animation.AnimatedVisibilityScope
import androidx.compose.animation.BoundsTransform
import androidx.compose.animation.ExperimentalSharedTransitionApi
import androidx.compose.animation.SharedTransitionScope
import androidx.compose.animation.core.spring
import androidx.compose.runtime.Composable
import androidx.compose.runtime.compositionLocalOf
import androidx.compose.runtime.getValue
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.graphics.Shape
import com.tomato.miaoji.ui.LocalReduceMotion
import com.tomato.miaoji.ui.LocalWindowClass
import com.tomato.miaoji.ui.theme.Duration
import com.tomato.miaoji.ui.theme.Motion

@OptIn(ExperimentalSharedTransitionApi::class)
val LocalSharedScope = compositionLocalOf<SharedTransitionScope?> { null }
val LocalAnimScope = compositionLocalOf<AnimatedVisibilityScope?> { null }

@OptIn(ExperimentalSharedTransitionApi::class)
private val containerBounds = BoundsTransform { _: Rect, _: Rect ->
    spring(dampingRatio = 0.92f, stiffness = 420f)
}

// 容器变换：列表卡片与详情页共享边界
@OptIn(ExperimentalSharedTransitionApi::class)
@Composable
fun Modifier.sharedContainer(key: String, shape: Shape): Modifier {
    val shared = LocalSharedScope.current ?: return this
    val anim = LocalAnimScope.current ?: return this
    return with(shared) {
        this@sharedContainer.sharedBounds(
            rememberSharedContentState(key),
            animatedVisibilityScope = anim,
            boundsTransform = containerBounds,
            clipInOverlayDuringTransition = OverlayClip(shape),
        )
    }
}

// 搜索框两端已有本地圆角。只随框裁切，避免移动时叠加上一帧的浮层裁切路径。
@OptIn(ExperimentalSharedTransitionApi::class)
private val searchBounds = BoundsTransform { _, _ -> Motion.standard(Duration.medium4) }

@OptIn(ExperimentalSharedTransitionApi::class)
@Composable
internal fun Modifier.sharedSearchBar(): Modifier {
    if (LocalReduceMotion.current || LocalWindowClass.current.twoPane) return this
    val shared = LocalSharedScope.current ?: return this
    val anim = LocalAnimScope.current ?: return this
    return with(shared) {
        this@sharedSearchBar.sharedBounds(
            rememberSharedContentState("search"),
            animatedVisibilityScope = anim,
            boundsTransform = searchBounds,
            resizeMode = SharedTransitionScope.ResizeMode.RemeasureToBounds,
        )
    }
}

// 容器变换期间内容按最终尺寸只测量一次，边界变化只裁切不重排，长笔记打开时不再逐帧排版
@OptIn(ExperimentalSharedTransitionApi::class)
@Composable
fun Modifier.lookaheadSized(): Modifier {
    val shared = LocalSharedScope.current ?: return this
    return with(shared) { this@lookaheadSized.skipToLookaheadSize() }
}

// 浮在共享元素之上的控件（底栏、主按钮）：转场时滑出画面，返回时滑回，避免被展开中的卡片盖住
@OptIn(ExperimentalSharedTransitionApi::class)
@Composable
fun Modifier.floatAboveShared(z: Float = 2f): Modifier {
    val shared = LocalSharedScope.current ?: return this
    val anim = LocalAnimScope.current ?: return this
    return with(shared) {
        with(anim) {
            this@floatAboveShared.renderInSharedTransitionScopeOverlay(zIndexInOverlay = z)
                .animateEnterExit(
                    enter =
                        androidx.compose.animation.fadeIn(
                            com.tomato.miaoji.ui.theme.Motion.defaultEffects()
                        ) +
                            androidx.compose.animation.slideInVertically(
                                com.tomato.miaoji.ui.theme.Motion.offsetSpatial
                            ) {
                                it
                            },
                    exit =
                        androidx.compose.animation.fadeOut(
                            com.tomato.miaoji.ui.theme.Motion.fastEffects()
                        ) +
                            androidx.compose.animation.slideOutVertically(
                                com.tomato.miaoji.ui.theme.Motion.offsetSpatial
                            ) {
                                it
                            },
                )
        }
    }
}

// 当前页面的进场转场是否已结束；不在转场容器里时视为已结束，最长等 timeoutMs 兜底
@Composable
fun rememberEntered(timeoutMs: Long = 700): Boolean {
    val anim = LocalAnimScope.current ?: return true
    var late by androidx.compose.runtime.remember { androidx.compose.runtime.mutableStateOf(false) }
    androidx.compose.runtime.LaunchedEffect(Unit) {
        kotlinx.coroutines.delay(timeoutMs)
        late = true
    }
    return late || anim.transition.currentState == androidx.compose.animation.EnterExitState.Visible
}

// 随页面退场先行淡出：返回时除共享元素外的内容在转场开始就利落消失，不与下层页面交叠闪动
@Composable
fun Modifier.exitFirst(): Modifier {
    val anim = LocalAnimScope.current ?: return this
    return with(anim) {
        this@exitFirst.animateEnterExit(
            enter =
                androidx.compose.animation.fadeIn(
                    com.tomato.miaoji.ui.theme.Motion.defaultEffects()
                ),
            exit =
                androidx.compose.animation.fadeOut(
                    androidx.compose.animation.core.tween(
                        com.tomato.miaoji.ui.theme.Duration.short2
                    )
                ),
        )
    }
}

// 当前页面是否正在退场
@Composable
fun rememberExiting(): Boolean {
    val anim = LocalAnimScope.current ?: return false
    return anim.transition.targetState == androidx.compose.animation.EnterExitState.PostExit
}
