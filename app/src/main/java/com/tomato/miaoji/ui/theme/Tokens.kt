package com.tomato.miaoji.ui.theme

import androidx.compose.animation.core.CubicBezierEasing
import androidx.compose.animation.core.FiniteAnimationSpec
import androidx.compose.animation.core.spring
import androidx.compose.animation.core.tween
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.MotionScheme
import androidx.compose.material3.Shapes
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.IntSize
import androidx.compose.ui.unit.dp
import androidx.compose.ui.graphics.Color

// 4dp 网格间距
object Space {
    val xxs = 2.dp
    val xs = 4.dp
    val s = 8.dp
    val m = 12.dp
    val l = 16.dp
    val xl = 20.dp
    val xxl = 24.dp
    val x3 = 32.dp
    val x4 = 40.dp
    val x5 = 48.dp
    val x6 = 64.dp
    val x7 = 80.dp
    // 两条纵向基线：page 为页面外边距（卡片、容器、大标题），content 为内容基线（分组标题、列表内容、页脚）
    val page = 16.dp
    val content = 32.dp
    val readable = 720.dp
    val dockClear = 128.dp
}

// M3 Expressive 圆角刻度（large 20 / extraLarge 32）
object Radius {
    val xs = 4.dp
    val s = 8.dp
    val m = 12.dp
    val l = 16.dp
    val lx = 20.dp
    val xl = 28.dp
    val xxl = 32.dp
    val huge = 48.dp
}

// 尺寸令牌：触控目标、图标、头像
object Dim {
    val touch = 48.dp
    val icon = 24.dp
    val iconS = 18.dp
    val iconXs = 16.dp
    val row = 60.dp
    val bar = 64.dp
    val fab = 64.dp
    val chip = 36.dp
    val dial = 56.dp
    val avatarS = 40.dp
    val avatarM = 64.dp
    val avatarL = 128.dp
}

val MiaoShapes = Shapes(
    extraSmall = RoundedCornerShape(Radius.xs),
    small = RoundedCornerShape(Radius.s),
    medium = RoundedCornerShape(Radius.m),
    large = RoundedCornerShape(Radius.lx),
    extraLarge = RoundedCornerShape(Radius.xxl),
)

// M3 缓动曲线（用于淡入淡出等无需弹性的场合）
object Easing {
    val emphasized = CubicBezierEasing(0.2f, 0f, 0f, 1f)
    val emphasizedDecelerate = CubicBezierEasing(0.05f, 0.7f, 0.1f, 1f)
    val emphasizedAccelerate = CubicBezierEasing(0.3f, 0f, 0.8f, 0.15f)
    val standard = CubicBezierEasing(0.2f, 0f, 0f, 1f)
    val standardDecelerate = CubicBezierEasing(0f, 0f, 0f, 1f)
    val standardAccelerate = CubicBezierEasing(0.3f, 0f, 1f, 1f)
}

object Duration {
    const val short1 = 50
    const val short2 = 100
    const val short3 = 150
    const val short4 = 200
    const val medium1 = 250
    const val medium2 = 300
    const val medium4 = 400
    const val long1 = 450
    const val long2 = 500
    const val long4 = 600
    const val extraLong2 = 800
}

// 动效令牌：弹簧直接取自 MaterialTheme 同一套 MotionScheme（根主题为 expressive），列表等高频动画用 standard 免得满屏回弹
object Motion {
    val expressiveScheme = MotionScheme.expressive()
    val standardScheme = MotionScheme.standard()

    fun <T> enter(ms: Int = Duration.medium4): FiniteAnimationSpec<T> = tween(ms, easing = Easing.emphasizedDecelerate)
    fun <T> exit(ms: Int = Duration.short4): FiniteAnimationSpec<T> = tween(ms, easing = Easing.emphasizedAccelerate)
    fun <T> standard(ms: Int = Duration.medium2): FiniteAnimationSpec<T> = tween(ms, easing = Easing.standard)

    fun <T> fastSpatial(): FiniteAnimationSpec<T> = expressiveScheme.fastSpatialSpec()
    fun <T> defaultSpatial(): FiniteAnimationSpec<T> = expressiveScheme.defaultSpatialSpec()
    fun <T> slowSpatial(): FiniteAnimationSpec<T> = expressiveScheme.slowSpatialSpec()
    fun <T> calmSpatial(): FiniteAnimationSpec<T> = standardScheme.defaultSpatialSpec()
    fun <T> fastEffects(): FiniteAnimationSpec<T> = expressiveScheme.fastEffectsSpec()
    fun <T> defaultEffects(): FiniteAnimationSpec<T> = expressiveScheme.defaultEffectsSpec()
    fun <T> slowEffects(): FiniteAnimationSpec<T> = expressiveScheme.slowEffectsSpec()
    fun <T> bouncy(): FiniteAnimationSpec<T> = expressiveScheme.fastSpatialSpec()
    fun <T> expressive(): FiniteAnimationSpec<T> = expressiveScheme.defaultSpatialSpec()

    // animateItem / animateContentSize 需要像素级收尾阈值，取 standard defaultSpatial 的同一组令牌值
    val offsetSpatial get() = spring(dampingRatio = SpatialDamping, stiffness = SpatialStiffness, visibilityThreshold = IntOffset(1, 1))
    val sizeSpatial get() = spring(dampingRatio = SpatialDamping, stiffness = SpatialStiffness, visibilityThreshold = IntSize(1, 1))
    private const val SpatialDamping = 0.9f
    private const val SpatialStiffness = 700f

    // 列表入场错峰，单项延迟上限避免长列表等待
    fun stagger(index: Int, step: Int = 28, cap: Int = 8) = index.coerceIn(0, cap) * step
}

// 第三方品牌色：只用于对应平台的入口图标与浅色底
object Brand {
    val qq = Color(0xFF12B7F5)
    val bilibili = Color(0xFFFB7299)
}
