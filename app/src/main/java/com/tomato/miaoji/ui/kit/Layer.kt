package com.tomato.miaoji.ui.kit

import android.view.WindowManager
import androidx.activity.compose.BackHandler
import androidx.compose.animation.core.Animatable
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxScope
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.ime
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawing
import androidx.compose.foundation.layout.windowInsetsPadding
import androidx.compose.material3.MaterialTheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.Stable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.runtime.snapshotFlow
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalFocusManager
import androidx.compose.ui.platform.LocalSoftwareKeyboardController
import androidx.compose.ui.platform.LocalView
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties
import androidx.compose.ui.window.DialogWindowProvider
import androidx.compose.ui.window.SecureFlagPolicy
import androidx.core.view.WindowCompat
import com.tomato.miaoji.ui.theme.LocalDark
import com.tomato.miaoji.ui.theme.Motion
import com.tomato.miaoji.ui.theme.Space
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.launch
import kotlinx.coroutines.withTimeoutOrNull

// 遮罩不透明度：对话框与底部弹窗共用
const val ScrimAlpha = 0.32f

// 浮层窗口统一配置：关闭系统遮罩和窗口动画，遮罩与内容由同一条进度驱动，避免两套动画错位闪烁
@Composable
internal fun BareWindow() {
    val view = LocalView.current
    val window = (view.parent as? DialogWindowProvider)?.window
    val dark = LocalDark.current
    DisposableEffect(window, dark) {
        window?.apply {
            clearFlags(WindowManager.LayoutParams.FLAG_DIM_BEHIND)
            setDimAmount(0f)
            setWindowAnimations(0)
            WindowCompat.getInsetsController(this, view).apply {
                isAppearanceLightStatusBars = !dark
                isAppearanceLightNavigationBars = !dark
            }
        }
        onDispose {}
    }
}

// 打开浮层前收起主窗口的键盘并清除焦点，等键盘完全收起再显示浮层，避免浮层随键盘下落或关闭后键盘弹回
@Composable
internal fun rememberHostSettled(): Boolean {
    val focus = LocalFocusManager.current
    val keyboard = LocalSoftwareKeyboardController.current
    val density = LocalDensity.current
    val ime = WindowInsets.ime
    val open = ime.getBottom(density) > 0
    var ready by remember { mutableStateOf(!open) }
    LaunchedEffect(Unit) {
        keyboard?.hide()
        focus.clearFocus(force = true)
        if (!ready) {
            withTimeoutOrNull(500) { snapshotFlow { ime.getBottom(density) }.first { it == 0 } }
            ready = true
        }
    }
    return ready
}

// 浮层进度：0 为隐藏，1 为完全展开；close() 播完退场再回调
@Stable
class OverlayState
internal constructor(private val scope: CoroutineScope, private val onDismiss: () -> Unit) {
    val progress = Animatable(0f)
    var closing by mutableStateOf(false)
        private set

    internal fun open() = scope.launch { progress.animateTo(1f, Motion.defaultSpatial()) }

    fun close(then: () -> Unit = {}) {
        if (closing) return
        closing = true
        scope.launch {
            progress.animateTo(
                0f,
                androidx.compose.animation.core.tween(
                    com.tomato.miaoji.ui.theme.Choreo.POP_OUT_MS,
                    easing = com.tomato.miaoji.ui.theme.Easing.emphasizedAccelerate,
                ),
            )
            onDismiss()
            then()
        }
    }
}

@Composable
fun rememberOverlayState(onDismiss: () -> Unit): OverlayState {
    val scope = rememberCoroutineScope()
    val latest by rememberUpdatedState(onDismiss)
    return remember { OverlayState(scope) { latest() } }
}

// 居中浮层骨架：全屏透明窗口 + 自绘遮罩，卡片在安全区和键盘之上居中，尺寸变化在同一帧内完成布局
@Composable
fun DialogFrame(
    state: OverlayState,
    dismissible: Boolean = true,
    margin: Dp = Space.xxl,
    content: @Composable BoxScope.() -> Unit,
) {
    if (!rememberHostSettled()) return
    LaunchedEffect(Unit) { state.open() }
    Dialog(
        onDismissRequest = { if (dismissible) state.close() },
        properties =
            DialogProperties(
                usePlatformDefaultWidth = false,
                decorFitsSystemWindows = false,
                dismissOnBackPress = false,
                dismissOnClickOutside = false,
            ),
    ) {
        BareWindow()
        // 预测性返回：返回手势拉动时卡片跟着收小、遮罩变淡，松手即关闭，取消则弹回
        androidx.activity.compose.PredictiveBackHandler(enabled = dismissible) { events ->
            try {
                events.collect { e -> state.progress.snapTo(1f - e.progress * DialogBackPeek) }
                state.close()
            } catch (e: kotlin.coroutines.cancellation.CancellationException) {
                state.progress.animateTo(1f, Motion.fastSpatial())
                throw e
            }
        }
        val scrim = MaterialTheme.colorScheme.scrim
        Box(Modifier.fillMaxSize()) {
            Box(
                Modifier.fillMaxSize()
                    .graphicsLayer { alpha = state.progress.value.coerceIn(0f, 1f) }
                    .background(scrim.copy(alpha = ScrimAlpha))
                    .clickable(interactionSource = null, indication = null, enabled = dismissible) {
                        state.close()
                    }
            )
            Box(
                Modifier.fillMaxSize()
                    .windowInsetsPadding(WindowInsets.safeDrawing)
                    .imePadding()
                    .padding(margin),
                contentAlignment = Alignment.Center,
                content = content,
            )
            ToastLayer(Modifier.align(Alignment.BottomCenter))
        }
    }
}

// 全屏覆盖层：独立窗口，始终位于底部弹窗等其他窗口之上
@Composable
fun FullscreenLayer(
    onBack: (() -> Unit)?,
    secure: Boolean = false,
    content: @Composable () -> Unit,
) {
    if (!rememberHostSettled()) return
    Dialog(
        onDismissRequest = { onBack?.invoke() },
        properties =
            DialogProperties(
                usePlatformDefaultWidth = false,
                decorFitsSystemWindows = false,
                dismissOnBackPress = false,
                dismissOnClickOutside = false,
                securePolicy = if (secure) SecureFlagPolicy.SecureOn else SecureFlagPolicy.Inherit,
            ),
    ) {
        BareWindow()
        BackHandler(enabled = true) { onBack?.invoke() }
        val p = remember { Animatable(0f) }
        LaunchedEffect(Unit) { p.animateTo(1f, Motion.defaultSpatial()) }
        Box(
            Modifier.fillMaxSize().graphicsLayer {
                alpha = p.value.coerceIn(0f, 1f)
                val s = 1.06f - 0.06f * p.value
                scaleX = s
                scaleY = s
            }
        ) {
            content()
            ToastLayer(Modifier.align(Alignment.BottomCenter))
        }
    }
}

// 返回手势拉满时对话框退到打开进度的这个比例（缩小、变淡），不会直接消失
private const val DialogBackPeek = 0.35f
