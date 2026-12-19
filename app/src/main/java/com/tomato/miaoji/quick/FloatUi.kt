@file:OptIn(androidx.compose.material3.ExperimentalMaterial3ExpressiveApi::class)

package com.tomato.miaoji.quick

import android.annotation.SuppressLint
import android.graphics.Bitmap
import android.view.MotionEvent
import android.view.ViewConfiguration
import android.widget.Toast
import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.gestures.awaitEachGesture
import androidx.compose.foundation.gestures.awaitFirstDown
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Add
import androidx.compose.material.icons.rounded.Close
import androidx.compose.material.icons.rounded.KeyboardArrowDown
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialShapes
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.produceState
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.ExperimentalComposeUiApi
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.shadow
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.CompositingStrategy
import androidx.compose.ui.graphics.Outline
import androidx.compose.ui.graphics.Shape
import androidx.compose.ui.graphics.asComposePath
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.lerp
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.input.pointer.pointerInteropFilter
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.layout.layout
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalView
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.semantics.CustomAccessibilityAction
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.customActions
import androidx.compose.ui.semantics.onClick
import androidx.compose.ui.semantics.onLongClick
import androidx.compose.ui.semantics.role
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.semantics.testTag
import androidx.compose.ui.semantics.testTagsAsResourceId
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.Density
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.LayoutDirection
import androidx.compose.ui.unit.dp
import androidx.graphics.shapes.Morph
import androidx.graphics.shapes.toPath
import com.tomato.miaoji.MiaojiApp
import com.tomato.miaoji.data.Settings
import com.tomato.miaoji.ui.LocalReduceMotion
import com.tomato.miaoji.ui.SystemMotion
import com.tomato.miaoji.ui.kit.Buzz
import com.tomato.miaoji.ui.kit.Haptics
import com.tomato.miaoji.ui.theme.Dim
import com.tomato.miaoji.ui.theme.FloatTokens
import com.tomato.miaoji.ui.theme.MiaojiTheme
import com.tomato.miaoji.ui.theme.Motion
import com.tomato.miaoji.ui.theme.Space
import kotlin.math.PI
import kotlin.math.cos
import kotlin.math.hypot
import kotlin.math.max
import kotlin.math.min
import kotlin.math.roundToInt
import kotlin.math.sin
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch

@Composable
private fun Themed(content: @Composable (Settings, Boolean) -> Unit) {
    val s by MiaojiApp.instance.prefs.settings.collectAsState()
    val ctx = LocalView.current.context
    remember { SystemMotion.refresh(ctx) }
    val reduce by SystemMotion.reduced
    MiaojiTheme(s) {
        CompositionLocalProvider(LocalReduceMotion provides reduce) { content(s, reduce) }
    }
}

@Composable
internal fun BallRoot(host: FloatHost) = Themed { s, reduce -> BallWindow(host, s, reduce) }

@Composable
internal fun MenuRoot(host: FloatHost) = Themed { s, reduce -> MenuWindow(host, s, reduce) }

@Composable
internal fun TrashRoot(host: FloatHost) = Themed { _, reduce -> TrashWindow(host, reduce) }

// 自定义悬浮球图片（没有设置或读不出来时为空）
@Composable
private fun rememberBallImage(name: String): Bitmap? {
    val ctx = LocalView.current.context
    val bmp by produceState<Bitmap?>(null, name) { value = FloatImage.load(ctx, name) }
    return bmp
}

// 球面：设置了自定义图片就显示图片（可裁成圆形，也可按原图轮廓显示透明背景的图），否则是主色四角曲奇加一个加号。
// open 为菜单展开进度：默认样式由曲奇化圆、加号转成关闭；自定义图片保持原样，角上浮出一个小关闭标
@Composable
internal fun BallFace(
    s: Settings,
    size: Dp,
    open: Float = 0f,
    iconShift: Float = 0f,
    modifier: Modifier = Modifier,
) {
    val scheme = MaterialTheme.colorScheme
    val img = rememberBallImage(s.floatImage)
    if (img != null) {
        Box(modifier.size(size)) {
            val bmp = remember(img) { img.asImageBitmap() }
            if (s.floatImageCut)
                Image(
                    bmp,
                    null,
                    contentScale = ContentScale.Crop,
                    modifier =
                        Modifier.fillMaxSize()
                            .shadow(BallShadow, CircleShape)
                            .clip(CircleShape)
                            .background(scheme.surfaceContainerHigh),
                )
            else
                Image(bmp, null, contentScale = ContentScale.Fit, modifier = Modifier.fillMaxSize())
            if (open > 0.01f)
                Box(
                    Modifier.align(Alignment.TopEnd)
                        .size(CloseBadge)
                        .graphicsLayer {
                            alpha = open.coerceIn(0f, 1f)
                            scaleX = 0.5f + 0.5f * open
                            scaleY = scaleX
                        }
                        .clip(CircleShape)
                        .background(scheme.inverseSurface),
                    contentAlignment = Alignment.Center,
                ) {
                    Icon(
                        Icons.Rounded.Close,
                        null,
                        tint = scheme.inverseOnSurface,
                        modifier = Modifier.size(CloseBadge * 0.7f),
                    )
                }
        }
        return
    }
    val morph = remember { Morph(MaterialShapes.Cookie4Sided, MaterialShapes.Circle) }
    val p = open.coerceIn(0f, 1f)
    val shape = remember(p) { MorphShape(morph, p) }
    Box(
        modifier
            .size(size)
            .graphicsLayer { rotationZ = 45f * p }
            .shadow(BallShadow, shape)
            .clip(shape)
            .background(scheme.primary),
        contentAlignment = Alignment.Center,
    ) {
        Icon(
            Icons.Rounded.Add,
            null,
            tint = scheme.onPrimary,
            modifier =
                Modifier.size(Dim.icon).graphicsLayer {
                    rotationZ = 90f * p
                    translationX = iconShift * size.toPx()
                },
        )
    }
}

// 收起时的悬浮球：可拖动，松手吸附到最近的一侧；拖动时底部出现收起靶，拖进去松手就先收起；
// 轻点展开半弧菜单，长按展开后不松手直接滑到想要的功能上松开
@SuppressLint("ClickableViewAccessibility")
@OptIn(ExperimentalComposeUiApi::class)
@Composable
private fun BallWindow(host: FloatHost, s: Settings, reduce: Boolean) {
    val view = LocalView.current
    val scope = rememberCoroutineScope()
    val expanded by host.expanded
    val panel by FloatBall.panelOpen
    val ballDp = FloatGeometry.ballDp(s.floatSize).dp
    val slideX = remember { Animatable(0f) }
    val slideY = remember { Animatable(0f) }
    var docked by remember { mutableStateOf(false) }
    var touching by remember { mutableStateOf(false) }
    var settle by remember { mutableIntStateOf(0) }
    var leaving by remember { mutableStateOf(false) }
    val right = host.right.value

    LaunchedEffect(s.floatSize) {
        host.place()
        docked = false
        settle++
    }
    // 菜单收起后球回到贴边位置，重新开始闲置计时
    LaunchedEffect(expanded) {
        if (!expanded) {
            docked = false
            settle++
        }
    }

    suspend fun moveX(target: Float, bouncy: Boolean) {
        if (reduce) {
            host.wx.floatValue = target
            host.relayout()
            return
        }
        slideX.snapTo(host.wx.floatValue)
        slideX.animateTo(target, if (bouncy) Motion.defaultSpatial() else Motion.calmSpatial()) {
            host.wx.floatValue = value
            host.relayout()
        }
    }
    suspend fun moveY(target: Float) {
        if (reduce) {
            host.wy.floatValue = target
            host.relayout()
            return
        }
        slideY.snapTo(host.wy.floatValue)
        slideY.animateTo(target, Motion.defaultSpatial()) {
            host.wy.floatValue = value
            host.relayout()
        }
    }

    // 写作面板打开时，球移到屏幕上部当面板的“把手”；面板关掉后回到原处
    LaunchedEffect(panel) {
        if (panel) {
            if (host.restoreY.isNaN()) host.restoreY = host.wy.floatValue
            docked = false
            coroutineScope {
                launch { moveX(host.edgeX(right, false), bouncy = true) }
                launch { moveY(host.panelBallY()) }
            }
        } else if (!host.restoreY.isNaN()) {
            val y = host.restoreY
            host.restoreY = Float.NaN
            moveY(host.clampY(y))
            settle++
        }
    }

    LaunchedEffect(settle, touching, expanded, s.floatDock, right, panel) {
        if (expanded || touching || !s.floatDock || docked || panel) return@LaunchedEffect
        delay(FloatTokens.DOCK_DELAY_MS)
        moveX(host.edgeX(right, true), bouncy = false)
        docked = true
    }

    fun open(hold: Boolean) {
        Haptics.play(view, if (hold) Buzz.Select else Buzz.On)
        docked = false
        host.openMenu(hold)
    }
    fun dismiss() {
        Haptics.play(view, Buzz.Confirm)
        Toast.makeText(view.context, "悬浮球先收起了，下次离开喵记时再出现", Toast.LENGTH_SHORT).show()
        FloatBall.dismissForNow()
    }
    fun tap() {
        if (panel) {
            Haptics.play(view, Buzz.Back)
            FloatBall.requestPanelClose()
        } else open(false)
    }

    val ballAlpha by
        animateFloatAsState(
            if (touching || panel) 1f else s.floatAlpha,
            Motion.defaultEffects(),
            label = "ballAlpha",
        )
    var pressed by remember { mutableStateOf(false) }
    val hot by host.trashHot
    val press by
        animateFloatAsState(
            when {
                leaving -> 0f
                hot -> TrashBallScale
                pressed -> BallPressed
                else -> 1f
            },
            if (leaving) Motion.fastEffects() else Motion.fastSpatial(),
            label = "ballPress",
        )
    val slop = remember { ViewConfiguration.get(view.context).scaledTouchSlop.toFloat() }
    val longPress = remember { ViewConfiguration.getLongPressTimeout().toLong() }
    val gesture = remember { BallGesture() }
    // 默认样式贴边时加号随球体一起藏进屏幕边缘，不再挪到露出的那一半
    val shift = 0f

    Box(
        Modifier.fillMaxSize().semantics { testTagsAsResourceId = true },
        contentAlignment = Alignment.Center,
    ) {
        Box(
            Modifier
                // 离屏合成层四周留出阴影的位置，避免阴影被层的边界裁成方块
                .size(ballDp + BallShadowRoom * 2)
                .graphicsLayer {
                    // 整颗球（含阴影）先离屏合成再整体变透明，半透明时不会透出阴影的方块
                    compositingStrategy = CompositingStrategy.Offscreen
                    alpha = ballAlpha * (if (leaving) press else 1f)
                    scaleX = press
                    scaleY = press
                }
                .padding(BallShadowRoom)
                .semantics {
                    role = Role.Button
                    contentDescription = if (panel) "收起写作面板" else "喵记快记，轻点展开快捷功能"
                    onClick {
                        tap()
                        true
                    }
                    onLongClick {
                        if (!panel) open(false)
                        true
                    }
                    customActions =
                        listOf(
                            CustomAccessibilityAction("收起悬浮球") {
                                dismiss()
                                true
                            }
                        )
                }
                .testTag("float_ball")
                .pointerInteropFilter { e ->
                    when (e.actionMasked) {
                        MotionEvent.ACTION_DOWN -> {
                            gesture.down(e.rawX, e.rawY)
                            pressed = true
                            touching = true
                            if (docked) docked = false
                            gesture.longJob = scope.launch {
                                delay(longPress)
                                if (!gesture.dragging && !panel) {
                                    gesture.long = true
                                    pressed = false
                                    open(hold = true)
                                    host.pointer.value = Offset(e.rawX, e.rawY)
                                }
                            }
                        }
                        MotionEvent.ACTION_MOVE ->
                            if (gesture.long) {
                                host.pointer.value = Offset(e.rawX, e.rawY)
                            } else {
                                val dx = e.rawX - gesture.lastX
                                val dy = e.rawY - gesture.lastY
                                if (
                                    !gesture.dragging &&
                                        gesture.moved(e.rawX, e.rawY) > slop &&
                                        !panel
                                ) {
                                    gesture.dragging = true
                                    gesture.longJob?.cancel()
                                    pressed = false
                                    Haptics.play(view, Buzz.DragStart)
                                    host.showTrash(true)
                                }
                                if (gesture.dragging) {
                                    host.wx.floatValue += dx
                                    host.wy.floatValue = host.clampY(host.wy.floatValue + dy)
                                    host.relayout()
                                    val near =
                                        (host.ballCenter() - host.trashCenter()).getDistance() <
                                            host.trashRadius()
                                    if (near != host.trashHot.value) {
                                        host.trashHot.value = near
                                        Haptics.play(
                                            view,
                                            if (near) Buzz.Threshold else Buzz.ThresholdBack,
                                        )
                                    }
                                }
                                gesture.lastX = e.rawX
                                gesture.lastY = e.rawY
                            }
                        MotionEvent.ACTION_UP,
                        MotionEvent.ACTION_CANCEL -> {
                            gesture.longJob?.cancel()
                            pressed = false
                            when {
                                gesture.long -> {
                                    touching = false
                                    host.endHold()
                                }
                                gesture.dragging -> {
                                    val toTrash = host.trashHot.value
                                    host.showTrash(false)
                                    host.trashHot.value = false
                                    if (toTrash) {
                                        leaving = true
                                        scope.launch {
                                            delay(TrashLeaveMs)
                                            dismiss()
                                        }
                                    } else {
                                        val center = host.wx.floatValue + host.windowPx() / 2f
                                        val toRight = center > host.screenW.intValue / 2f
                                        host.saveSide(toRight)
                                        Haptics.play(view, Buzz.DragEnd)
                                        scope.launch {
                                            moveX(host.edgeX(toRight, false), bouncy = true)
                                            touching = false
                                            settle++
                                        }
                                    }
                                }
                                e.actionMasked == MotionEvent.ACTION_UP -> {
                                    touching = false
                                    tap()
                                }
                                else -> {
                                    touching = false
                                    scope.launch { moveX(host.edgeX(right, false), bouncy = true) }
                                    settle++
                                }
                            }
                            gesture.reset()
                        }
                    }
                    true
                },
            contentAlignment = Alignment.Center,
        ) {
            BallFace(s, ballDp, iconShift = shift)
        }
    }
}

// 收起靶：拖动悬浮球时从底部弹出一个圆形关闭键，球进入靶区时靶放大变成警示色
@Composable
private fun TrashWindow(host: FloatHost, reduce: Boolean) {
    val scheme = MaterialTheme.colorScheme
    val shown by host.trashShown
    val hot by host.trashHot
    val appear = remember { Animatable(0f) }
    LaunchedEffect(shown) {
        if (shown) {
            if (reduce) appear.snapTo(1f) else appear.animateTo(1f, Motion.defaultSpatial())
        } else {
            if (!reduce) appear.animateTo(0f, Motion.fastEffects())
            host.trashGone()
        }
    }
    val grow by
        animateFloatAsState(
            if (hot) TrashHotScale else 1f,
            Motion.fastSpatial(),
            label = "trashGrow",
        )
    // 收起不是删除：不用红色，拖进去时换成主色
    val bg = lerp(scheme.inverseSurface, scheme.primary, if (hot) 1f else 0f)
    val fg = if (hot) scheme.onError else scheme.inverseOnSurface
    val density = LocalDensity.current
    val c = host.trashCenter()
    val sizePx = with(density) { FloatTokens.trashSize.toPx() }
    Box(Modifier.fillMaxSize().semantics { testTagsAsResourceId = true }) {
        // 靶后面的一层底部暗光，让靶在浅色页面上也看得清
        Canvas(Modifier.fillMaxSize()) {
            val a = appear.value.coerceIn(0f, 1f)
            drawRect(
                Brush.verticalGradient(
                    listOf(Color.Transparent, scheme.scrim.copy(alpha = TrashShade * a)),
                    startY = size.height - TrashShadeHeight.toPx(),
                    endY = size.height,
                ),
                topLeft = Offset(0f, size.height - TrashShadeHeight.toPx()),
                size = Size(size.width, TrashShadeHeight.toPx()),
            )
        }
        Box(
            Modifier.offset {
                    IntOffset((c.x - sizePx / 2f).roundToInt(), (c.y - sizePx / 2f).roundToInt())
                }
                .size(FloatTokens.trashSize)
                .graphicsLayer {
                    val a = appear.value
                    alpha = a.coerceIn(0f, 1f)
                    scaleX = (0.4f + 0.6f * a) * grow
                    scaleY = scaleX
                    translationY = (1f - a) * sizePx
                }
                .shadow(ItemShadow, CircleShape)
                .clip(CircleShape)
                .background(bg)
                .testTag("float_trash"),
            contentAlignment = Alignment.Center,
        ) {
            Icon(
                Icons.Rounded.KeyboardArrowDown,
                "拖到这里收起悬浮球",
                tint = fg,
                modifier = Modifier.size(Dim.icon),
            )
        }
    }
}

// 展开的半弧菜单（全屏窗口）：一团从球心向外渐隐的柔光把底下的应用压暗压淡，按钮沿半弧依次飞出，名字落在靠屏幕中间的一侧。
// 手指按住在弧上滑动时，经过的按钮放大并染成主色，松手即打开；轻点按钮也可以
@Composable
private fun MenuWindow(host: FloatHost, s: Settings, reduce: Boolean) {
    val scheme = MaterialTheme.colorScheme
    val density = LocalDensity.current
    val view = LocalView.current
    val actions = remember(s.floatActions) { QuickAction.of(s.floatActions) }
    var expanded by host.expanded
    val ballDp = FloatGeometry.ballDp(s.floatSize).dp
    val ballPx = with(density) { ballDp.toPx() }
    val padPx = with(density) { FloatTokens.pad.toPx() }

    // open 管位置、半径与形变（spatial，可回弹），fade 管透明度（effects，不回弹），每个按钮各自一条弹簧
    val open = remember { Animatable(0f) }
    val fade = remember { Animatable(0f) }
    val lift = remember { Animatable(0f) }
    val items = remember(actions.size) { List(actions.size) { Animatable(0f) } }
    val hoverAnim = remember(actions.size) { List(actions.size) { Animatable(0f) } }
    val right = host.right.value
    val targetX = host.edgeX(right, false)
    val slideX = remember { Animatable(host.openFromX) }

    val screenH = host.screenH.intValue.toFloat()
    val itemPx = with(density) { FloatTokens.arcItem.toPx() }
    val marginPx = with(density) { (Space.x3 + Space.l).toPx() }
    val idealR =
        with(density) {
            (if (actions.size <= 3) FloatTokens.arcRadius - Space.l else FloatTokens.arcRadius)
                .toPx()
        }
    val radius = max(with(density) { 76.dp.toPx() }, min(idealR, screenH / 2f - marginPx - itemPx))
    val reach = radius + itemPx

    // 当前手指下的按钮：按住球滑动时来自球窗口，菜单打开后在菜单上按住滑动时来自本窗口
    var local by remember { mutableStateOf<Offset?>(null) }
    var hovered by remember { mutableStateOf(-1) }

    LaunchedEffect(expanded) {
        if (expanded) {
            val cy = host.wy.floatValue + padPx + ballPx / 2f
            val target =
                cy.coerceIn(reach + marginPx, max(reach + marginPx, screenH - reach - marginPx)) -
                    cy
            if (reduce) {
                slideX.snapTo(targetX)
                open.snapTo(1f)
                fade.snapTo(1f)
                lift.snapTo(target)
                items.forEach { it.snapTo(1f) }
                return@LaunchedEffect
            }
            coroutineScope {
                launch { slideX.animateTo(targetX, Motion.defaultSpatial()) }
                launch { fade.animateTo(1f, Motion.defaultEffects()) }
                launch { lift.animateTo(target, Motion.defaultSpatial()) }
                launch { open.animateTo(1f, Motion.defaultSpatial()) }
                items.forEachIndexed { i, a ->
                    launch {
                        delay(i * FloatTokens.STAGGER_MS)
                        a.animateTo(1f, Motion.defaultSpatial())
                    }
                }
            }
        } else {
            if (!reduce)
                coroutineScope {
                    launch { fade.animateTo(0f, Motion.fastEffects()) }
                    launch { open.animateTo(0f, Motion.fastEffects()) }
                    launch { lift.animateTo(0f, Motion.fastEffects()) }
                    launch { slideX.animateTo(targetX, Motion.fastEffects()) }
                    items.forEach { a -> launch { a.animateTo(0f, Motion.fastEffects()) } }
                }
            host.menuClosed()
        }
    }

    val cx = slideX.value + padPx + ballPx / 2f
    val cy = host.wy.floatValue + padPx + ballPx / 2f + lift.value

    // 第 i 个按钮的方向：自上而下排在朝屏幕中间的半弧上
    fun dir(i: Int): Offset {
        val n = actions.size
        val off = (i + 0.5f) * 180f / n
        val deg = if (right) 270f - off else -90f + off
        val rad = deg * PI.toFloat() / 180f
        return Offset(cos(rad), sin(rad))
    }
    fun itemCenter(i: Int) = Offset(cx, cy) + dir(i) * (radius * items[i].value)
    fun hitTest(p: Offset?): Int {
        if (p == null) return -1
        var best = -1
        var bestD = Float.MAX_VALUE
        actions.indices.forEach { i ->
            val d = (itemCenter(i) - p).getDistance()
            if (d < itemPx * HitReach && d < bestD) {
                best = i
                bestD = d
            }
        }
        return best
    }

    // 跟随手指更新高亮，换到另一个按钮时轻震一下
    val held by host.pointer
    val now = hitTest(held ?: local)
    LaunchedEffect(now) {
        if (now != hovered) {
            if (now >= 0) Haptics.play(view, Buzz.DragPass)
            hovered = now
        }
    }
    LaunchedEffect(hovered) {
        hoverAnim.forEachIndexed { i, a ->
            launch {
                val t = if (i == hovered) 1f else 0f
                if (reduce) a.snapTo(t) else a.animateTo(t, Motion.fastSpatial())
            }
        }
    }

    fun collapse() {
        host.holding.value = false
        expanded = false
    }
    fun pick(i: Int) {
        val a = actions.getOrNull(i) ?: return
        Haptics.play(view, Buzz.Confirm)
        collapse()
        FloatBall.openPanel(a)
    }

    // 长按球滑过来松手：落在按钮上就打开它，落在别处菜单留着，可以再点
    val releasedAt = remember { host.released.intValue }
    val released by host.released
    LaunchedEffect(released) {
        if (released == releasedAt) return@LaunchedEffect
        val at = hitTest(host.pointer.value)
        host.pointer.value = null
        if (at >= 0) pick(at)
    }

    Box(
        Modifier.fillMaxSize()
            .semantics { testTagsAsResourceId = true }
            .pointerInput(actions, right) {
                awaitEachGesture {
                    val down = awaitFirstDown()
                    local = down.position
                    var moved = false
                    while (true) {
                        val ev = awaitPointerEvent()
                        val c = ev.changes.firstOrNull { it.id == down.id } ?: break
                        if (!c.pressed) break
                        if (
                            (c.position - down.position).getDistance() > viewConfiguration.touchSlop
                        )
                            moved = true
                        local = c.position
                        c.consume()
                    }
                    val at = hitTest(local)
                    local = null
                    when {
                        at >= 0 -> pick(at)
                        !moved -> collapse()
                    }
                }
            }
    ) {
        // 柔光与弧线：柔光从球心长出并向外渐隐，弧线沿按钮的轨道画开
        // 光晕取应用最亮的表面色，再带一点主色，和应用里的表面同源；深色模式下自然变暗
        val glow = lerp(scheme.surfaceContainerLowest, scheme.primary, FloatTokens.GLOW_TINT)
        // 弧线用主色细线，像一笔描出来
        val track = scheme.primary
        val glowExtra = with(density) { FloatTokens.glowExtra.toPx() }
        val strokePx = with(density) { 2.dp.toPx() }
        Canvas(Modifier.fillMaxSize()) {
            val o = open.value
            val f = fade.value.coerceIn(0f, 1f)
            drawRect(scheme.scrim.copy(alpha = FloatTokens.SCRIM * f))
            val c = Offset(cx, cy)
            val r = (reach + glowExtra) * o.coerceAtLeast(0.01f)
            drawCircle(
                Brush.radialGradient(
                    0f to glow.copy(alpha = FloatTokens.GLOW_ALPHA * f),
                    // 按钮和名字所在的一圈保持几乎不透明，底下应用的图标文字不跟名字抢；再往外才渐隐
                    (reach / r.coerceAtLeast(1f)).coerceIn(0.3f, 0.9f) to
                        glow.copy(alpha = FloatTokens.GLOW_ALPHA * 0.96f * f),
                    1f to glow.copy(alpha = 0f),
                    center = c,
                    radius = r,
                ),
                r,
                c,
            )
            val n = items.size.coerceAtLeast(1)
            val inset = 90f / n
            val span = 180f - inset * 2
            val sweep = span * (items.lastOrNull()?.value ?: 0f).coerceIn(0f, 1f)
            if (sweep > 0f)
                drawArc(
                    track.copy(alpha = f * TrackAlpha),
                    if (right) 270f - inset else -90f + inset,
                    if (right) -sweep else sweep,
                    false,
                    c - Offset(radius, radius),
                    Size(radius * 2, radius * 2),
                    style = Stroke(strokePx),
                )
        }

        val labelGapPx =
            with(density) { (FloatTokens.arcItem / 2 + FloatTokens.arcLabelGap).toPx() }
        actions.forEachIndexed { i, a ->
            val h = hoverAnim[i].value
            val bg = lerp(scheme.surfaceContainerLowest, scheme.primary, h.coerceIn(0f, 1f))
            val fg = lerp(scheme.onSurfaceVariant, scheme.onPrimary, h.coerceIn(0f, 1f))
            Box(
                Modifier.offset {
                        val p = itemCenter(i)
                        IntOffset(
                            (p.x - itemPx / 2f).roundToInt(),
                            (p.y - itemPx / 2f).roundToInt(),
                        )
                    }
                    .graphicsLayer {
                        val p = items[i].value
                        alpha = (p.coerceIn(0f, 1f) * fade.value).coerceIn(0f, 1f)
                        scaleX = (0.35f + 0.65f * p) * (1f + (FloatTokens.HOVER_SCALE - 1f) * h)
                        scaleY = scaleX
                        rotationZ = (1f - p) * (if (right) -70f else 70f)
                    }
                    .size(FloatTokens.arcItem)
                    .shadow(ItemShadow, CircleShape)
                    .clip(CircleShape)
                    .background(bg)
                    .semantics {
                        role = Role.Button
                        contentDescription = a.label
                        onClick(a.label) {
                            pick(i)
                            true
                        }
                    }
                    .testTag("float_action_${a.key}"),
                contentAlignment = Alignment.Center,
            ) {
                Icon(a.icon, null, tint = fg, modifier = Modifier.size(Dim.icon))
            }
            Text(
                a.label,
                style =
                    MaterialTheme.typography.labelLarge.copy(
                        fontWeight = if (h > 0.5f) FontWeight.Bold else FontWeight.SemiBold
                    ),
                color = lerp(scheme.onSurface, scheme.primary, h.coerceIn(0f, 1f)),
                maxLines = 1,
                modifier =
                    Modifier
                        // 名字已经是按钮的读屏描述，这里不再重复朗读；留一个测试标签方便检查位置
                        .layout { m, c ->
                            val pl = m.measure(c.copy(minWidth = 0, minHeight = 0))
                            layout(c.maxWidth, c.maxHeight) {
                                val p = itemCenter(i)
                                val grow = 1f + (FloatTokens.HOVER_SCALE - 1f) * h
                                val gap = labelGapPx * grow
                                val x = if (right) p.x - gap - pl.width else p.x + gap
                                pl.place(x.roundToInt(), (p.y - pl.height / 2f).roundToInt())
                            }
                        }
                        // 放在 layout 之后，读屏和测试拿到的是文字本身的位置
                        .clearAndSetSemantics { testTag = "float_label_${a.key}" }
                        .graphicsLayer {
                            alpha = (items[i].value.coerceIn(0f, 1f) * fade.value).coerceIn(0f, 1f)
                        },
            )
        }

        // 球：默认样式由曲奇化圆并转成关闭，自定义图片角上浮出关闭标；点它收起
        Box(
            Modifier.offset {
                    IntOffset((cx - ballPx / 2f).roundToInt(), (cy - ballPx / 2f).roundToInt())
                }
                .size(ballDp)
                .semantics {
                    role = Role.Button
                    contentDescription = "收起快捷菜单"
                    onClick("收起快捷菜单") {
                        collapse()
                        true
                    }
                }
                .testTag("float_ball_open")
        ) {
            BallFace(s, ballDp, open = open.value)
        }
    }
}

private class BallGesture {
    var startX = 0f
    var startY = 0f
    var lastX = 0f
    var lastY = 0f
    var dragging = false
    var long = false
    var longJob: kotlinx.coroutines.Job? = null

    fun down(x: Float, y: Float) {
        startX = x
        startY = y
        lastX = x
        lastY = y
        dragging = false
        long = false
    }

    fun moved(x: Float, y: Float) = hypot(x - startX, y - startY)

    fun reset() {
        dragging = false
        long = false
        longJob = null
    }
}

// 圆形到四角曲奇形的形变：取 MaterialShapes 的归一化轮廓，按当前尺寸缩放
private class MorphShape(private val morph: Morph, private val progress: Float) : Shape {
    override fun createOutline(
        size: Size,
        layoutDirection: LayoutDirection,
        density: Density,
    ): Outline {
        val p = morph.toPath(progress)
        val m = android.graphics.Matrix().apply { setScale(size.width, size.height) }
        p.transform(m)
        return Outline.Generic(p.asComposePath())
    }
}

// 悬浮球令牌：按压缩放、阴影、关闭小标、弧线浓度、按钮命中范围（按钮直径的倍数）、收起靶相关
private const val BallPressed = 0.88f
private val BallShadow = 6.dp
// 球的离屏层向外多留的空间，放得下 BallShadow 的模糊和下偏移
private val BallShadowRoom = 14.dp
private val ItemShadow = 3.dp
private val CloseBadge = 18.dp
private const val TrackAlpha = 0.45f
private const val HitReach = 0.95f
private const val TrashBallScale = 0.82f
private const val TrashHotScale = 1.25f
private const val TrashShade = 0.28f
private val TrashShadeHeight = 220.dp
private const val TrashLeaveMs = 160L
