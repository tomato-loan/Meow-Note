package com.tomato.miaoji.ui.kit

import androidx.compose.animation.core.Animatable
import androidx.compose.foundation.gestures.awaitEachGesture
import androidx.compose.foundation.gestures.awaitFirstDown
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.input.pointer.PointerEventPass
import androidx.compose.ui.input.pointer.pointerInput
import com.tomato.miaoji.ui.LocalReduceMotion
import com.tomato.miaoji.ui.theme.Motion
import kotlinx.coroutines.launch

// 按住时卡片朝手指方向轻微倾斜，手指移动时跟随，松手弹回；只观察触摸，不拦截点按
@Composable
fun Modifier.tilt(max: Float = 6f): Modifier {
    if (LocalReduceMotion.current) return this
    val rx = remember { Animatable(0f) }
    val ry = remember { Animatable(0f) }
    val scope = rememberCoroutineScope()
    return this.pointerInput(Unit) {
            awaitEachGesture {
                val down =
                    awaitFirstDown(requireUnconsumed = false, pass = PointerEventPass.Initial)
                fun aim(p: Offset) {
                    val w = size.width.coerceAtLeast(1).toFloat()
                    val h = size.height.coerceAtLeast(1).toFloat()
                    scope.launch {
                        rx.animateTo(
                            ((p.y / h) - 0.5f).coerceIn(-0.5f, 0.5f) * -2f * max,
                            Motion.fastSpatial(),
                        )
                    }
                    scope.launch {
                        ry.animateTo(
                            ((p.x / w) - 0.5f).coerceIn(-0.5f, 0.5f) * 2f * max,
                            Motion.fastSpatial(),
                        )
                    }
                }
                aim(down.position)
                while (true) {
                    val e = awaitPointerEvent(PointerEventPass.Initial)
                    val c = e.changes.firstOrNull { it.id == down.id } ?: break
                    if (!c.pressed) break
                    aim(c.position)
                }
                scope.launch { rx.animateTo(0f, Motion.bouncy()) }
                scope.launch { ry.animateTo(0f, Motion.bouncy()) }
            }
        }
        .graphicsLayer {
            rotationX = rx.value
            rotationY = ry.value
            cameraDistance = 14f * density
        }
}
