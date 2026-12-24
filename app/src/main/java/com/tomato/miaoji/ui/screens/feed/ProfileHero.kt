@file:OptIn(androidx.compose.material3.ExperimentalMaterial3ExpressiveApi::class)

package com.tomato.miaoji.ui.screens.feed

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxScope
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBars
import androidx.compose.foundation.layout.windowInsetsPadding
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.ArrowBack
import androidx.compose.material3.MaterialTheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.Stable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Outline
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.PathOperation
import androidx.compose.ui.graphics.Shape
import androidx.compose.ui.graphics.TransformOrigin
import androidx.compose.ui.graphics.asComposePath
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.layout.layout
import androidx.compose.ui.layout.onGloballyPositioned
import androidx.compose.ui.layout.positionInRoot
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Density
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.LayoutDirection
import androidx.compose.ui.unit.dp
import androidx.graphics.shapes.Morph
import androidx.graphics.shapes.toPath
import com.tomato.miaoji.ui.LocalReduceMotion
import com.tomato.miaoji.ui.kit.LocalBackdrop
import com.tomato.miaoji.ui.theme.Dim
import com.tomato.miaoji.ui.theme.Space

/*
 * 个人主页与个人中心共用的头部「波浪头图」：
 * 头图满宽铺到状态栏下，下沿是一条波浪线；头像不套描边环，而是嵌在头图下沿挖出的圆形凹口里，一半在图上一半在页上。
 * 往上滑时是一条连起来的动作：
 * 1. 头像从九瓣曲奇变圆、转动、缩小并斜着飞进顶栏；它离开的凹口跟着合拢；
 *    下沿波浪一边横向流动一边压低波幅，在顶栏亮出之前抻成一条直线，与顶栏下沿接上。
 * 2. 大号昵称不淡出，而是整块沿滚动上移、缩小、向右滑到顶栏小头像旁边，原样变成顶栏标题。
 * 3. 头图慢半拍上移、放大、模糊压暗；昵称到位时顶栏亮出一条模糊的头图，头图像是被收进了顶栏。
 * 全程由同一个滚动量驱动，往回滑完全可逆；起止点取自实际布局位置，宽屏居中排版也能对准。
 */

/** 头部各段尺寸 */
object Hero {
    val Cover = 236.dp
    val Avatar = 104.dp
    val Ring = 5.dp
    // 头像上沿高出头图下沿的距离：头像中心落在下沿上方 20dp
    val Lift = 72.dp
    val Mini = 32.dp
    // 凹口比头像外框再宽出的一圈
    val NotchGap = 4.dp
    // 下沿波浪：静止时的波幅（波峰到中线）与目标波长，波长按实际宽度取整数个波
    val Wave = 9.dp
    val WaveLength = 92.dp
    // 顶栏里小头像的中心：返回键 48dp + 左右留白（实际位置量到之前的估计值）
    val MiniCenterX = Space.xs + Dim.touch + Space.s + Mini / 2
}

/** 头部滚动几何：头像、昵称、头图的起点在布局后量出来，终点是顶栏里的小头像和标题位 */
@Stable
class HeroGeometry(density: Density, statusTop: Float, startPad: Dp) {
    private val px = { d: Dp -> with(density) { d.toPx() } }
    private val avatarPx = px(Hero.Avatar)
    val coverPx = statusTop + px(Hero.Cover)
    val barCenterY = statusTop + px(Dim.bar) / 2f
    val barBottom = statusTop + px(Dim.bar)
    private val fade = px(40.dp)
    val miniScale = Hero.Mini / Hero.Avatar
    val notchPx = avatarPx / 2f + px(Hero.NotchGap)
    val wavePx = px(Hero.Wave)
    val waveLenPx = px(Hero.WaveLength)

    // 头像静止时（滚动为 0）在根坐标里的中心
    var avatarX by mutableFloatStateOf(px(startPad) + avatarPx / 2f)
    var avatarY by mutableFloatStateOf(coverPx - px(Hero.Lift) + avatarPx / 2f)
    // 头图静止时左上角在根坐标里的位置
    var coverX by mutableFloatStateOf(0f)
    var coverY by mutableFloatStateOf(0f)
    // 顶栏小头像中心
    var miniX by mutableFloatStateOf(px(Hero.MiniCenterX))
    var miniY by mutableFloatStateOf(barCenterY)
    // 大昵称静止时的左沿、竖直中心、宽度；顶栏标题位的左沿与可用宽度
    var nameX by mutableFloatStateOf(px(startPad))
    var nameY by mutableFloatStateOf(0f)
    var nameW by mutableFloatStateOf(0f)
    var titleX by mutableFloatStateOf(px(Hero.MiniCenterX) + px(Hero.Mini) / 2f + px(Space.m))
    var titleW by mutableFloatStateOf(0f)

    val flyDistance get() = (avatarY - miniY).coerceAtLeast(1f)
    val dx get() = miniX - avatarX

    fun avatar(scroll: Float) = (scroll / flyDistance).coerceIn(0f, 1f)

    // 昵称走到顶栏标题位所需的滚动量
    val nameDistance get() = if (nameY <= 0f) Float.MAX_VALUE else (nameY - barCenterY).coerceAtLeast(1f)

    fun name(scroll: Float) = (scroll / nameDistance).coerceIn(0f, 1f)

    // 顶栏底色（模糊头图条）在昵称到位前的最后一段显出
    fun bar(scroll: Float): Float {
        val d = nameDistance
        if (d == Float.MAX_VALUE) return ((scroll - (coverPx - barBottom - fade)) / fade).coerceIn(0f, 1f)
        return ((scroll - (d - fade)) / fade).coerceIn(0f, 1f)
    }

    // 头图本身的进度：模糊、压暗、下沿圆角拉平
    fun cover(scroll: Float) = (scroll / (coverPx - barBottom).coerceAtLeast(1f)).coerceIn(0f, 1f)

    // 波浪进度：在头图进度走到 WaveFlat 时已拉成直线（早于顶栏底色亮出），缓入缓出
    fun wave(scroll: Float): Float {
        val t = (cover(scroll) / WaveFlat).coerceIn(0f, 1f)
        return t * t * (3f - 2f * t)
    }

    // 凹口半径：随头像离开先快后慢地合拢，头像飞到一半多时已经闭合
    fun notch(scroll: Float): Float {
        val p = avatar(scroll)
        val k = (1f - p / NotchClose).coerceIn(0f, 1f)
        return notchPx * k * k * (3f - 2f * k)
    }
}

@Composable
fun rememberHeroGeometry(startPad: Dp): HeroGeometry {
    val density = LocalDensity.current
    val top = WindowInsets.statusBars.getTop(density).toFloat()
    return remember(density, top, startPad) { HeroGeometry(density, top, startPad) }
}

/**
 * 满宽头图：下沿两角大圆角，头像处挖出圆形凹口；图片慢半拍上移（视差），随进度放大一点并模糊、压暗。
 * 顶部一层底色渐变保证返回键与状态栏图标清楚。
 */
@Composable
fun HeroCover(
    uid: Long,
    ver: Int,
    geo: HeroGeometry,
    scroll: () -> Float,
    modifier: Modifier = Modifier,
    local: android.graphics.Bitmap? = null,
    overlay: @Composable BoxScope.() -> Unit = {},
) {
    val density = LocalDensity.current
    val blurMax = with(density) { CoverBlur.toPx() }
    val reduce = LocalReduceMotion.current
    val surface = MaterialTheme.colorScheme.surface
    val statusTop = WindowInsets.statusBars
    Box(
        modifier.fillMaxWidth()
            .height(with(density) { geo.coverPx.toDp() })
            .onGloballyPositioned { c ->
                val s = scroll()
                if (s < Unknown) {
                    val o = c.positionInRoot()
                    geo.coverX = o.x
                    geo.coverY = o.y + s
                }
            }
            .graphicsLayer {
                val s = scroll().coerceAtLeast(0f)
                val w = geo.wave(s)
                shape =
                    NotchShape(
                        amp = geo.wavePx * (1f - w),
                        length = geo.waveLenPx,
                        phase = if (reduce) 0f else w * WaveTravel,
                        cx = geo.avatarX + geo.dx * geo.avatar(s) - geo.coverX,
                        cy = geo.avatarY - geo.coverY,
                        r = geo.notch(s),
                    )
                clip = true
            }
    ) {
        CoverBanner(
            uid,
            ver,
            Modifier.fillMaxSize().graphicsLayer {
                val s = scroll().coerceAtLeast(0f)
                val p = geo.cover(s)
                translationY = s * Parallax
                val k = 1f + p * CoverZoom
                scaleX = k
                scaleY = k
                transformOrigin = TransformOrigin(0.5f, 1f)
                renderEffect =
                    if (!reduce && android.os.Build.VERSION.SDK_INT >= 31 && p > 0.02f)
                        androidx.compose.ui.graphics.BlurEffect(blurMax * p, blurMax * p, androidx.compose.ui.graphics.TileMode.Clamp)
                    else null
            },
            local,
        )
        // 滚动时压暗，模糊后的头图退成背景
        Box(Modifier.fillMaxSize().graphicsLayer { alpha = geo.cover(scroll()) * DimMax }.background(Color.Black))
        // 顶部底色渐变：只在状态栏与顶栏的高度内，保证上面的图标可读
        Box(
            Modifier.fillMaxWidth()
                .height(with(density) { (statusTop.getTop(density) + Dim.bar.toPx()).toDp() + Space.l })
                .background(Brush.verticalGradient(listOf(surface.copy(alpha = TopScrim), surface.copy(alpha = 0f))))
        )
        overlay()
    }
}

/** 头图下方的内容：不再压住头图，头图自己的圆角下沿与凹口就是分界 */
@Composable
fun HeroSheet(modifier: Modifier = Modifier, content: @Composable ColumnScope.() -> Unit) {
    Column(modifier.fillMaxWidth(), content = content)
}

/**
 * 头像：嵌在头图凹口里，形状由九瓣曲奇按进度变圆并转动；进度到 1 时恰好缩到顶栏小头像的大小和位置，
 * 此时隐藏、由顶栏里的小头像接手。
 */
@Composable
fun HeroAvatar(
    geo: HeroGeometry,
    scroll: () -> Float,
    modifier: Modifier = Modifier,
    content: @Composable BoxScope.(Dp) -> Unit,
) {
    val morph = remember { Morph(androidx.compose.material3.MaterialShapes.Cookie9Sided, androidx.compose.material3.MaterialShapes.Circle) }
    Box(
        modifier.size(Hero.Avatar)
            .onGloballyPositioned { c ->
                val s = scroll()
                if (s < Unknown) {
                    val o = c.positionInRoot()
                    geo.avatarX = o.x + c.size.width / 2f
                    geo.avatarY = o.y + c.size.height / 2f + s
                }
            }
            .graphicsLayer {
                val p = geo.avatar(scroll())
                translationX = geo.dx * p
                val k = 1f + (geo.miniScale - 1f) * p
                scaleX = k
                scaleY = k
                alpha = if (p >= 1f) 0f else 1f
            },
        contentAlignment = Alignment.Center,
    ) {
        Box(
            Modifier.size(Hero.Avatar - Hero.Ring * 2).graphicsLayer {
                val p = geo.avatar(scroll())
                shape = MorphShape(morph, p, p * Turn)
                clip = true
            },
            contentAlignment = Alignment.Center,
        ) {
            content(Hero.Avatar - Hero.Ring * 2)
        }
    }
}

/**
 * 大号昵称在内容里的占位：负责排版、点按与读屏，字本身由顶栏里的飞行标题画出（见 [HeroBar]），
 * 这样昵称一路飞进顶栏时始终在最上层，不会被顶栏底色盖住。
 */
@Composable
fun HeroName(
    text: String,
    geo: HeroGeometry,
    scroll: () -> Float,
    modifier: Modifier = Modifier,
) {
    androidx.compose.material3.Text(
        text,
        style = heroNameStyle(),
        maxLines = 1,
        overflow = TextOverflow.Ellipsis,
        color = Color.Transparent,
        modifier =
            modifier.onGloballyPositioned { c ->
                val s = scroll()
                if (s < Unknown) {
                    val o = c.positionInRoot()
                    geo.nameX = o.x
                    geo.nameY = o.y + c.size.height / 2f + s
                    geo.nameW = c.size.width.toFloat()
                }
            },
    )
}

@Composable
private fun heroNameStyle(): TextStyle = MaterialTheme.typography.displaySmall.copy(fontWeight = FontWeight.Black)

/** 由 Morph 在某一进度下的轮廓生成的形状；Material 形状以单位方框为坐标，按尺寸放大并绕中心转动 */
class MorphShape(private val morph: Morph, private val progress: Float, private val turn: Float = 0f) : Shape {
    override fun createOutline(size: Size, layoutDirection: LayoutDirection, density: Density): Outline {
        val path = morph.toPath(progress)
        val m = android.graphics.Matrix()
        m.postRotate(turn, 0.5f, 0.5f)
        m.postScale(size.width, size.height)
        path.transform(m)
        return Outline.Generic(path.asComposePath())
    }
}

/**
 * 头图轮廓：上、左、右三边是直边，下沿是一条正弦波浪线（整数个波，两端落在同一相位），
 * 波幅 amp 为 0 时就是直线；(cx, cy) 处再减去半径 r 的圆形凹口。
 * 波浪整体落在头图高度之内：中线在 height - amp，波谷正好贴住下沿。
 */
class NotchShape(
    private val amp: Float,
    private val length: Float,
    private val phase: Float,
    private val cx: Float,
    private val cy: Float,
    private val r: Float,
) : Shape {
    override fun createOutline(size: Size, layoutDirection: LayoutDirection, density: Density): Outline {
        val w = size.width
        val h = size.height
        val a = amp.coerceIn(0f, h / 4f)
        val base =
            Path().apply {
                moveTo(0f, 0f)
                lineTo(w, 0f)
                if (a < 0.5f) {
                    lineTo(w, h)
                    lineTo(0f, h)
                } else {
                    val waves = maxOf(2, kotlin.math.round(w / length.coerceAtLeast(1f)).toInt())
                    val k = (2.0 * Math.PI * waves / w).toFloat()
                    val steps = maxOf(waves * 24, 48)
                    for (i in steps downTo 0) {
                        val x = w * i / steps
                        lineTo(x, h - a + a * kotlin.math.sin(k * x + phase))
                    }
                }
                close()
            }
        if (r < 0.5f) return Outline.Generic(base)
        val hole = Path().apply { addOval(Rect(cx - r, cy - r, cx + r, cy + r)) }
        return Outline.Generic(Path.combine(PathOperation.Difference, base, hole))
    }
}

private const val Parallax = 0.5f
private const val CoverZoom = 0.08f
private const val DimMax = 0.32f
private const val TopScrim = 0.6f
private const val Turn = 40f
private const val NotchClose = 0.7f
// 波浪在头图进度到这里时拉平；拉平过程中向右流动的相位（弧度）
private const val WaveFlat = 0.82f
private const val WaveTravel = 3.1416f
// 列表头部滚出后滚动量按无穷远给出，此时不再更新量到的起点
private const val Unknown = 1e5f
private val CoverBlur = 18.dp
private const val BarTint = 0.62f

/**
 * 头部顶栏：平时透明，只有返回键；昵称快到位时亮出一条模糊的头图作底（没有头图时是主题渐变），
 * 头像飞到位后小头像原位接手。大号昵称由这里画：从内容里的位置跟着滚动上移，同时缩小、右移，落成标题。
 */
@Composable
fun HeroBar(
    geo: HeroGeometry,
    scroll: () -> Float,
    title: String,
    onBack: () -> Unit,
    mini: @Composable () -> Unit,
    cover: (@Composable (Modifier) -> Unit)? = null,
    actions: @Composable androidx.compose.foundation.layout.RowScope.() -> Unit = {},
) {
    val scheme = MaterialTheme.colorScheme
    val density = LocalDensity.current
    val reduce = LocalReduceMotion.current
    val big = heroNameStyle()
    val small = MaterialTheme.typography.titleLarge
    val ratio = small.fontSize.value / big.fontSize.value
    val blurPx = with(density) { BarBlur.toPx() }
    Box(Modifier.fillMaxWidth()) {
        if (cover != null)
            Box(Modifier.matchParentSize().graphicsLayer { alpha = geo.bar(scroll()); clip = true }) {
                cover(
                    Modifier.fillMaxSize().graphicsLayer {
                        if (!reduce && android.os.Build.VERSION.SDK_INT >= 31)
                            renderEffect = androidx.compose.ui.graphics.BlurEffect(blurPx, blurPx, androidx.compose.ui.graphics.TileMode.Clamp)
                    }
                )
                Box(Modifier.fillMaxSize().background(scheme.surface.copy(alpha = BarTint)))
            }
        else com.tomato.miaoji.ui.kit.BarGlass(progress = { geo.bar(scroll()) }, modifier = Modifier.matchParentSize())
        androidx.compose.foundation.layout.Row(
            Modifier.fillMaxWidth()
                .windowInsetsPadding(WindowInsets.statusBars)
                .height(Dim.bar)
                .padding(horizontal = Space.xs),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            com.tomato.miaoji.ui.kit.IconButton(onClick = com.tomato.miaoji.ui.kit.tapped(com.tomato.miaoji.ui.kit.Buzz.Back, onBack)) {
                androidx.compose.material3.Icon(
                    Icons.AutoMirrored.Rounded.ArrowBack,
                    "返回",
                    tint = scheme.onSurface,
                )
            }
            Box(
                Modifier.padding(start = Space.s)
                    .size(Hero.Mini)
                    .onGloballyPositioned { c ->
                        val o = c.positionInRoot()
                        geo.miniX = o.x + c.size.width / 2f
                        geo.miniY = o.y + c.size.height / 2f
                    }
                    .graphicsLayer { alpha = if (geo.avatar(scroll()) >= 1f) 1f else 0f }
            ) { mini() }
            // 标题位：只量位置和宽度，字由下面的飞行标题画
            Box(
                Modifier.weight(1f).padding(start = Space.m).height(Dim.bar).onGloballyPositioned { c ->
                    geo.titleX = c.positionInRoot().x
                    geo.titleW = c.size.width.toFloat()
                }
            )
            actions()
        }
        // 飞行标题：大号昵称从内容里的位置出发，竖直方向跟着滚动走到顶栏中线后停住，横向同步滑到标题位并缩到标题字号
        if (title.isNotEmpty() && geo.nameY > 0f)
            androidx.compose.material3.Text(
                title,
                style = big,
                color = scheme.onSurface,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
                modifier =
                    Modifier.clearAndSetSemantics {}
                        .layout { m, c ->
                            // 宽度与内容里的昵称一致；缩小后若比标题位宽，就在大字号下按比例收窄，落定时省略号正好在标题位末端
                            val slot = if (geo.titleW > 0f) geo.titleW / ratio else Float.MAX_VALUE
                            val w = minOf(geo.nameW, slot).toInt().coerceAtLeast(0)
                            val pl = m.measure(c.copy(minWidth = 0, maxWidth = w.coerceAtLeast(1)))
                            layout(pl.width, pl.height) { pl.place(0, 0) }
                        }
                        .graphicsLayer {
                            val s = scroll()
                            val t = geo.name(s)
                            val e = t * t * (3f - 2f * t)
                            val k = 1f + (ratio - 1f) * e
                            transformOrigin = TransformOrigin(0f, 0.5f)
                            scaleX = k
                            scaleY = k
                            val cy = maxOf(geo.barCenterY, geo.nameY - s)
                            translationY = cy - size.height / 2f
                            translationX = geo.nameX + (geo.titleX - geo.nameX) * e
                        },
            )
    }
}

private val BarBlur = 20.dp
