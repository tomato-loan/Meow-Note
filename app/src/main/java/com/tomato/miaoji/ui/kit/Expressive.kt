package com.tomato.miaoji.ui.kit

import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.animateDpAsState
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.tween
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.interaction.collectIsPressedAsState
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.wrapContentWidth
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Check
import androidx.compose.material3.Icon
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.Stable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.runtime.staticCompositionLocalOf
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clipToBounds
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.CompositingStrategy
import androidx.compose.ui.graphics.TransformOrigin
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import com.tomato.miaoji.ui.LocalReduceMotion
import com.tomato.miaoji.ui.theme.Choreo
import com.tomato.miaoji.ui.theme.Easing
import com.tomato.miaoji.ui.theme.Motion
import com.tomato.miaoji.ui.theme.Space
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch

// 进页编排：一页里的分组、分区标题按出现顺序领号，依次自下而上浮入（后台 Web 的 rise）。
// 同一页只播一次：返回到这页、旋转或深浅色切换后直接停在终态，不重复播。
@Stable
class Entrance internal constructor(private val play: Boolean) {
    private var next = 0
    private val born = android.os.SystemClock.uptimeMillis()

    // 只在进页这一小段时间内领号；之后才组合出来的内容（懒加载列表滚回来的项、展开的分组）直接显示，不再补播
    val live: Boolean
        get() = play && android.os.SystemClock.uptimeMillis() - born < EntranceWindowMs

    internal fun take(): Int = next++
}

private const val EntranceWindowMs = 600L

val LocalEntrance = staticCompositionLocalOf<Entrance?> { null }

// 页面骨架调用：首次进入为真，之后为假
@Composable
fun rememberEntrance(): Entrance {
    val reduce = LocalReduceMotion.current
    var played by rememberSaveable { mutableStateOf(false) }
    val entrance = remember { Entrance(play = !played && !reduce) }
    LaunchedEffect(Unit) { played = true }
    return entrance
}

// 领号浮入：没有编排（不在页面骨架里）或已播过时什么都不做
@Composable
fun Modifier.entrance(distance: Dp = Choreo.rise): Modifier {
    val clock = LocalEntrance.current ?: return this
    val live = remember { clock.live }
    if (!live) return this
    val index = remember { clock.take() }
    val a = remember { Animatable(0f) }
    // 位移单独走空间弹簧：分组浮上来时越过一点再落回，透明度仍是不回弹的强调减速
    val y = remember { Animatable(1f) }
    LaunchedEffect(Unit) {
        delay(Choreo.stagger(index).toLong())
        launch { y.animateTo(0f, Motion.defaultSpatial()) }
        a.animateTo(1f, tween(Choreo.RISE_MS, easing = Easing.emphasizedDecelerate))
    }
    return graphicsLayer {
        val v = a.value
        alpha = v
        translationY = y.value * distance.toPx()
        // 逐个绘制指令乘透明度，不为每个分组开离屏缓冲；软件渲染的设备上同时浮入多组也不卡
        compositingStrategy = CompositingStrategy.ModulateAlpha
    }
}

// 标题从左侧滑入（title-in），工具区随后淡入；只在本页首次进入时播放
@Composable
fun Modifier.titleIn(): Modifier {
    val clock = LocalEntrance.current ?: return this
    if (!remember { clock.live }) return this
    val a = remember { Animatable(0f) }
    LaunchedEffect(Unit) {
        a.animateTo(1f, tween(Choreo.PAGE_IN_MS, easing = Easing.emphasizedDecelerate))
    }
    return graphicsLayer {
        val v = a.value
        alpha = v
        translationX = (1f - v) * -Choreo.titleShift.toPx()
        // 逐个绘制指令乘透明度，不为每个分组开离屏缓冲；软件渲染的设备上同时浮入多组也不卡
        compositingStrategy = CompositingStrategy.ModulateAlpha
    }
}

// 页面内容整体从下方浮上（page-in），与分组的错峰浮入叠在一起
@Composable
fun Modifier.pageIn(): Modifier {
    val clock = LocalEntrance.current ?: return this
    if (!remember { clock.live }) return this
    val a = remember { Animatable(0f) }
    val y = remember { Animatable(1f) }
    LaunchedEffect(Unit) {
        launch { y.animateTo(0f, Motion.slowSpatial()) }
        a.animateTo(1f, tween(Choreo.PAGE_IN_MS, easing = Easing.emphasizedDecelerate))
    }
    return graphicsLayer {
        val v = a.value
        alpha = (v * 1.6f).coerceAtMost(1f)
        translationY = y.value * Choreo.pageRise.toPx()
        // 逐个绘制指令乘透明度，不为每个分组开离屏缓冲；软件渲染的设备上同时浮入多组也不卡
        compositingStrategy = CompositingStrategy.ModulateAlpha
    }
}

@Composable
fun Modifier.toolsIn(): Modifier {
    val clock = LocalEntrance.current ?: return this
    if (!remember { clock.live }) return this
    val a = remember { Animatable(0f) }
    LaunchedEffect(Unit) {
        delay(Choreo.TOOLS_DELAY_MS.toLong())
        a.animateTo(1f, tween(Choreo.TOOLS_IN_MS, easing = Easing.standard))
    }
    return graphicsLayer {
        alpha = a.value
        compositingStrategy = CompositingStrategy.ModulateAlpha
    }
}

// 按压改形：按下时圆角收到 pressed，松手按表达弹簧回弹（后台 Web .row:active 的 border-radius 过渡）
@Composable
fun pressCorner(source: MutableInteractionSource, rest: Dp, pressed: Dp): Dp {
    val p by source.collectIsPressedAsState()
    val reduce = LocalReduceMotion.current
    val c by
        animateDpAsState(
            if (p && !reduce) pressed else rest,
            Motion.fastSpatial(),
            label = "pressCorner",
        )
    return c
}

// 按下时尾部箭头朝前推一点，提示这一行会进下一页
@Composable
fun Modifier.nudgeOnPress(source: MutableInteractionSource, distance: Dp = Space.xs): Modifier {
    val p by source.collectIsPressedAsState()
    if (LocalReduceMotion.current) return this
    val x by animateFloatAsState(if (p) 1f else 0f, Motion.fastSpatial(), label = "nudge")
    return graphicsLayer { translationX = x * distance.toPx() }
}

// 徽标弹出（badge-in）：首次出现从 0 弹到原大；数值变化时轻轻一跳
@Composable
fun Modifier.popIn(key: Any? = Unit): Modifier {
    if (LocalReduceMotion.current) return this
    val first = remember { Animatable(0f) }
    val bump = remember { Animatable(1f) }
    var seen by remember { mutableStateOf(false) }
    LaunchedEffect(Unit) { first.animateTo(1f, Motion.bouncy()) }
    LaunchedEffect(key) {
        if (!seen) {
            seen = true
            return@LaunchedEffect
        }
        bump.snapTo(1.18f)
        bump.animateTo(1f, Motion.bouncy())
    }
    return graphicsLayer {
        val s = first.value * bump.value
        scaleX = s
        scaleY = s
    }
}

// 选中时的下沉回弹（cg-pick 45% 处 .94）：由未选中变为选中时播放一次
@Composable
fun Modifier.pickDip(selected: Boolean): Modifier {
    if (LocalReduceMotion.current) return this
    val s = remember { Animatable(1f) }
    var last by remember { mutableStateOf(selected) }
    LaunchedEffect(selected) {
        if (selected && !last) {
            s.animateTo(Choreo.PICK_DIP, tween(Choreo.PICK_MS * 45 / 100, easing = Easing.standard))
            s.animateTo(1f, Motion.bouncy())
        }
        last = selected
    }
    return graphicsLayer {
        scaleX = s.value
        scaleY = s.value
    }
}

// 图标随按压回应：按住时图标略放大并朝一侧转一点，松手按快速空间弹簧回正。行、块、入口共用，
// 让“按下去”不只是底色变化，图标本身也有动作
@Composable
fun Modifier.iconPress(source: MutableInteractionSource, scale: Float = IconPressScale, turn: Float = IconPressTurn): Modifier {
    val p by source.collectIsPressedAsState()
    if (LocalReduceMotion.current) return this
    val v by animateFloatAsState(if (p) 1f else 0f, Motion.fastSpatial(), label = "iconPress")
    return graphicsLayer {
        val s = 1f + (scale - 1f) * v
        scaleX = s
        scaleY = s
        rotationZ = turn * v
    }
}

// 进行中转圈：active 时匀速转，停下时按弹簧转到最近的整圈落定，不会停在歪的角度；kick 每变一次额外甩一圈，
// 点按后即使任务瞬间完成也看得到一下回应
@Composable
fun Modifier.spinWhile(active: Boolean, kick: Int = 0, periodMs: Int = SpinPeriodMs): Modifier {
    if (LocalReduceMotion.current) return this
    val rot = remember { Animatable(0f) }
    var seenKick by remember { mutableStateOf(kick) }
    LaunchedEffect(active, kick) {
        if (kick != seenKick) {
            seenKick = kick
            if (!active) {
                rot.animateTo(rot.value + 360f, Motion.defaultSpatial())
            }
        }
        if (active) {
            while (true) {
                rot.animateTo(
                    rot.value + 360f,
                    tween(periodMs, easing = androidx.compose.animation.core.LinearEasing),
                )
            }
        } else {
            val target = kotlin.math.ceil(rot.value / 360f) * 360f
            rot.animateTo(target, Motion.defaultSpatial())
        }
    }
    return graphicsLayer { rotationZ = rot.value }
}

private const val IconPressScale = 1.12f
private const val IconPressTurn = -8f
private const val SpinPeriodMs = 900

// 胶囊按钮的按压改形：平时整颗胶囊，按住收成小圆角方块，松手按快速空间弹簧回圆（M3 Expressive 形状对）
@Composable
fun pressPill(source: MutableInteractionSource): androidx.compose.ui.graphics.Shape =
    androidx.compose.foundation.shape.RoundedCornerShape(
        pressCorner(source, PillRest, com.tomato.miaoji.ui.theme.Radius.s)
    )

private val PillRest = 100.dp
