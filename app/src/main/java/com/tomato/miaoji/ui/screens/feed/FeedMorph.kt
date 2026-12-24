package com.tomato.miaoji.ui.screens.feed

import androidx.compose.animation.EnterExitState
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.spring
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.graphics.Outline
import androidx.compose.ui.graphics.Shape
import androidx.compose.ui.graphics.TransformOrigin
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.layout.boundsInRoot
import androidx.compose.ui.layout.onGloballyPositioned
import androidx.compose.ui.unit.Density
import androidx.compose.ui.unit.LayoutDirection
import androidx.compose.ui.unit.dp
import com.tomato.miaoji.ui.LocalReduceMotion
import com.tomato.miaoji.ui.LocalWindowClass
import com.tomato.miaoji.ui.kit.LocalAnimScope

/**
 * 喵见卡片 ⇄ 日记详情的容器变换。
 *
 * 以前用 SharedTransition 的 sharedBounds：卡片内容会被放大糊满屏、详情页又整页淡入淡出，
 * 返回时详情常常不缩回卡片，而是在原地整页淡掉，两层内容叠在一起闪一下。现在改成自己编排：
 * 列表里每张卡片记下自己在屏幕上的位置；详情页进出时，整页按“卡片宽度 → 满屏宽度”等比缩放、
 * 外框从卡片的圆角矩形长成整屏（返回时反过来缩回卡片），快到卡片时淡出、露出底下的卡片本身。
 * 全程只有一层在动，不重排详情内容，也不再依赖两个页面同时匹配共享元素。
 */
object FeedCardBounds {
    private val map = HashMap<String, Rect>()

    // 笔记卡片同一把钥匙（note-id）会出现在好几个列表里，只认最后一次被点开的那张，
    // 免得从日历、搜索等没有卡片的地方打开时，详情从别处残留的位置长出来
    private var armed: String? = null

    fun put(key: String, r: Rect) {
        if (r.width > 0f && r.height > 0f) map[key] = r
    }

    fun arm(key: String) {
        armed = key
    }

    fun get(key: String): Rect? = if (key.startsWith("note-") && key != armed) null else map[key]
}

/** 列表卡片：记录自己在屏幕上的位置，供详情页进出时对准 */
fun Modifier.feedCardBounds(key: String): Modifier =
    onGloballyPositioned { FeedCardBounds.put(key, it.boundsInRoot()) }

/** 详情页：随换页的进出编排，从卡片长成整页、返回时缩回卡片 */
@Composable
fun Modifier.feedCardMorph(key: String): Modifier {
    if (key.isEmpty() || LocalReduceMotion.current || LocalWindowClass.current.twoPane) return this
    val anim = LocalAnimScope.current ?: return this
    // 自己驱动进度：进入时从卡片弹性长成整页；页面开始退场时缩回卡片。
    // 退场期间页面由换页转场里一段“不变的淡出”（见 MainActivity 的 morphHold）保留到缩完为止
    // 从下一页返回到详情时页面是重新组合的，此时不该再从卡片长一遍，直接满屏
    val back = !com.tomato.miaoji.ui.LocalNav.current.forward.value
    val anim0 = remember { androidx.compose.animation.core.Animatable(if (back) 1f else 0f) }
    androidx.compose.runtime.LaunchedEffect(Unit) {
        if (back) return@LaunchedEffect
        // 详情页第一次排版（正文 Markdown、评论）很重，头几帧会卡住几百毫秒；
        // 先停在卡片位置，等页面真正画稳了再开始长大，免得动画时间被卡顿吃掉、看起来像瞬间切换
        var last = androidx.compose.runtime.withFrameNanos { it }
        var calm = 0
        var waited = 0L
        while (calm < 2 && waited < 900_000_000L) {
            val now = androidx.compose.runtime.withFrameNanos { it }
            val dt = now - last
            waited += dt
            calm = if (dt < 34_000_000L) calm + 1 else 0
            last = now
        }
        anim0.animateTo(1f, spring(0.86f, 380f))
    }
    androidx.compose.runtime.LaunchedEffect(anim) {
        androidx.compose.runtime.snapshotFlow { anim.transition.targetState }.collect { t ->
            if (t == EnterExitState.PostExit)
                anim0.animateTo(
                    0f,
                    androidx.compose.animation.core.tween(MORPH_OUT_MS, easing = com.tomato.miaoji.ui.theme.Easing.emphasizedDecelerate),
                )
        }
    }
    val progress by anim0.asState()
    val origin = remember { floatArrayOf(0f, 0f) }
    val corner = with(androidx.compose.ui.platform.LocalDensity.current) { MorphCorner.toPx() }
    return onGloballyPositioned {
            val r = it.boundsInRoot()
            origin[0] = r.left
            origin[1] = r.top
        }
        .graphicsLayer {
            val p = progress
            val card = FeedCardBounds.get(key)
            if (card == null || p >= 1f) return@graphicsLayer
            val w = size.width
            val h = size.height
            if (w <= 0f || h <= 0f) return@graphicsLayer
            // 卡片在本页坐标里的位置
            val cl = card.left - origin[0]
            val ct = card.top - origin[1]
            // 外框：卡片矩形 → 整页
            val left = lerp(cl, 0f, p)
            val top = lerp(ct, 0f, p)
            val right = lerp(cl + card.width, w, p)
            val bottom = lerp(ct + card.height, h, p)
            // 内容等比缩放到外框宽度，左上角对齐外框，超出外框高度的部分被裁掉
            val s = ((right - left) / w).coerceAtLeast(0.01f)
            transformOrigin = TransformOrigin(0f, 0f)
            scaleX = s
            scaleY = s
            translationX = left
            translationY = top
            val clipH = (bottom - top) / s
            val r = lerp(corner, 0f, p) / s
            shape = TopRoundedRect(clipH, r)
            clip = true
            // 靠近卡片的最后一段淡出，露出底下真正的卡片
            alpha = (p / FadeTail).coerceIn(0f, 1f)
        }
}

private fun lerp(a: Float, b: Float, t: Float) = a + (b - a) * t

// 从顶边起、高度为 height 的圆角矩形（宽度取整页）
private class TopRoundedRect(private val height: Float, private val radius: Float) : Shape {
    override fun createOutline(size: androidx.compose.ui.geometry.Size, layoutDirection: LayoutDirection, density: Density): Outline {
        val h = height.coerceIn(0f, size.height)
        return Outline.Rounded(
            androidx.compose.ui.geometry.RoundRect(
                0f,
                0f,
                size.width,
                h,
                androidx.compose.ui.geometry.CornerRadius(radius.coerceAtMost(minOf(size.width, h) / 2f)),
            )
        )
    }
}

private val MorphCorner = 24.dp
private const val FadeTail = 0.28f

/** 缩回卡片用时；换页转场按这个时长保留退场页面 */
const val MORPH_OUT_MS = 380

/** 退场保留：整段时间透明度不变，结束那一帧才移除，让详情页有时间缩回卡片 */
val morphHold: androidx.compose.animation.ExitTransition =
    androidx.compose.animation.fadeOut(
        androidx.compose.animation.core.tween(MORPH_OUT_MS + 40, easing = { t -> if (t >= 1f) 1f else 0f })
    )

/** 换页时详情是否由卡片变换接管（有来源卡片且不是宽屏分栏） */
fun feedMorphs(r: com.tomato.miaoji.ui.Route?): Boolean =
    when (r) {
        is com.tomato.miaoji.ui.Route.FeedPost -> r.origin.isNotEmpty() && FeedCardBounds.get(r.origin) != null
        is com.tomato.miaoji.ui.Route.Editor -> r.origin.startsWith("note-") && FeedCardBounds.get(r.origin) != null
        else -> false
    }

/** 打开详情时下层列表的保留：详情要先等首帧排版稳定（最多约 0.9 秒）再长大，列表留到整段结束 */
val morphHoldOpen: androidx.compose.animation.ExitTransition =
    androidx.compose.animation.fadeOut(
        androidx.compose.animation.core.tween(1700, easing = { t -> if (t >= 1f) 1f else 0f })
    )
