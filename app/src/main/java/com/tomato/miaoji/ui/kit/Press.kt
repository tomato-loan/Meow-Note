package com.tomato.miaoji.ui.kit

import android.os.SystemClock
import androidx.compose.foundation.interaction.Interaction
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.interaction.PressInteraction
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.channels.BufferOverflow
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableSharedFlow
import kotlinx.coroutines.launch

/**
 * 点按也能看全按压动效的交互源。
 *
 * 系统的点按在列表里会推迟“按下”，快速轻点时按下和松开几乎同一帧发出，按压改形、缩放这类 M3 Expressive
 * 反馈来不及动就已经结束，只有长按才看得到。这里把松开（或取消）推迟到按下后至少 [PressHoldMs]，
 * 轻点一下也会完整走一遍“压下去 → 弹回来”。只推迟交互事件，点击回调照常立即执行。
 */
class HeldInteractionSource : MutableInteractionSource {
    private val flow =
        MutableSharedFlow<Interaction>(extraBufferCapacity = 16, onBufferOverflow = BufferOverflow.DROP_OLDEST)
    private val pressedAt = HashMap<PressInteraction.Press, Long>()

    override val interactions: Flow<Interaction> = flow

    private fun wait(i: Interaction): Long {
        val press =
            when (i) {
                is PressInteraction.Release -> i.press
                is PressInteraction.Cancel -> i.press
                else -> return 0L
            }
        val at = synchronized(pressedAt) { pressedAt.remove(press) } ?: return 0L
        return (PressHoldMs - (SystemClock.uptimeMillis() - at)).coerceAtLeast(0L)
    }

    private fun mark(i: Interaction) {
        if (i is PressInteraction.Press) synchronized(pressedAt) { pressedAt[i] = SystemClock.uptimeMillis() }
    }

    override suspend fun emit(interaction: Interaction) {
        mark(interaction)
        val w = wait(interaction)
        if (w > 0) {
            // 不挂起调用方（点击处理在它之后），另起协程补发
            PressScope.launch {
                delay(w)
                flow.emit(interaction)
            }
            return
        }
        flow.emit(interaction)
    }

    override fun tryEmit(interaction: Interaction): Boolean {
        mark(interaction)
        val w = wait(interaction)
        if (w > 0) {
            PressScope.launch {
                delay(w)
                flow.emit(interaction)
            }
            return true
        }
        return flow.tryEmit(interaction)
    }
}

private val PressScope = CoroutineScope(SupervisorJob() + Dispatchers.Main.immediate)

/**
 * 轻点保留的最短按压时长。设为 0：轻点时不再强行补出长按才有的压形、缩放动效，
 * 按住不放时这些反馈照常随手指出现
 */
const val PressHoldMs = 0L

@Composable
fun rememberHeldSource(): MutableInteractionSource = remember { HeldInteractionSource() }
