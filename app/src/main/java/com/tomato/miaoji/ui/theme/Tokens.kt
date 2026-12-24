package com.tomato.miaoji.ui.theme

import androidx.compose.animation.core.CubicBezierEasing
import androidx.compose.animation.core.FiniteAnimationSpec
import androidx.compose.animation.core.spring
import androidx.compose.animation.core.tween
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.MotionScheme
import androidx.compose.material3.Shapes
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.style.BaselineShift
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.IntSize
import androidx.compose.ui.unit.dp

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

// M3 Expressive 圆角刻度：整体上提一档（medium 16 / large 24 / extraLarge 32 / extraLargeIncreased 36），
// 卡片、分组、按钮组和弹窗都更圆润，按下时再从这里收紧，回弹的形变幅度也随之变大
object Radius {
    val xs = 6.dp
    val s = 10.dp
    val m = 16.dp
    val l = 20.dp
    val lx = 24.dp
    val xl = 32.dp
    val xxl = 36.dp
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

// 悬浮快记令牌：悬浮球三档直径（设置里的小、中、大）、弧形菜单半径与按钮尺寸、窗口留白、贴边与半隐藏比例、闲置多久贴边、弧上按钮错峰
object FloatTokens {
    val sizes = listOf(44.dp, 52.dp, 60.dp)
    val arcRadius = 124.dp
    val arcItem = 52.dp
    val arcLabelGap = 10.dp // 按钮名字离按钮内沿的距离（名字放在靠屏幕中间的一侧）
    val glowExtra = 120.dp // 柔光晕比按钮外沿多出的半径，菜单背后的亮雾从球心向外渐隐
    val pad = 20.dp // 悬浮球窗口四周留白，放得下阴影（6dp 模糊加偏移）不被裁
    val edge = 4.dp // 贴边时离屏幕边缘的距离
    val trashBottom = 112.dp // 拖动时出现的收起靶，圆心离屏幕底边的距离
    val trashSize = 56.dp // 收起靶直径
    val trashReach = 80.dp // 球心进入这个半径就算拖进靶里
    val panelGap = 12.dp // 悬浮写作面板顶边与球的间距
    val panelMargin = 12.dp // 悬浮写作面板左右与底部的留白
    const val DOCK_HIDE = 0.5f
    const val DOCK_DELAY_MS = 2600L
    const val STAGGER_MS = 34L
    const val SCRIM = 0.16f // 菜单遮罩很淡，主要靠柔光晕把底下的应用压下去
    const val GLOW_ALPHA = 0.97f // 柔光晕中心的不透明度
    const val GLOW_TINT = 0.04f // 柔光晕里混入主色的比例，让光晕和应用表面同一色调
    const val HOVER_SCALE = 1.2f // 按住滑过时当前按钮放大
    const val PANEL_BALL_Y = 0.2f // 打开写作面板时球移到屏幕高度的这个位置
    const val PANEL_SCRIM = 0.28f // 写作面板背后的遮罩
}

val MiaoShapes =
    Shapes(
        extraSmall = RoundedCornerShape(Radius.xs),
        small = RoundedCornerShape(Radius.s),
        medium = RoundedCornerShape(Radius.m),
        large = RoundedCornerShape(Radius.lx),
        extraLarge = RoundedCornerShape(Radius.xl),
        largeIncreased = RoundedCornerShape(28.dp),
        extraLargeIncreased = RoundedCornerShape(Radius.xxl),
        extraExtraLarge = RoundedCornerShape(Radius.huge),
    )

// M3 缓动曲线（用于淡入淡出等无需弹性的场合）
object Easing {
    val emphasized = CubicBezierEasing(0.2f, 0f, 0f, 1f)
    val emphasizedDecelerate = CubicBezierEasing(0.05f, 0.7f, 0.1f, 1f)
    val emphasizedAccelerate = CubicBezierEasing(0.3f, 0f, 0.8f, 0.15f)
    val standard = CubicBezierEasing(0.2f, 0f, 0f, 1f)
    val standardDecelerate = CubicBezierEasing(0f, 0f, 0f, 1f)
    val standardAccelerate = CubicBezierEasing(0.3f, 0f, 1f, 1f)

    // 后台 Web 与分享页的 --spring（cubic-bezier(.34, 1.4, .55, 1)）：越过终点约 8% 再落回，两端同一个“弹一下”
    val webSpring = CubicBezierEasing(0.34f, 1.4f, 0.55f, 1f)

    // CSS transition 的默认 ease（分享页 dialog::backdrop 的 200ms 淡入淡出用的就是它）
    val cssEase = CubicBezierEasing(0.25f, 0.1f, 0.25f, 1f)

    // 分享页收起：transform 仍按 400ms 强调减速过渡，200ms 时窗口关闭。取这条曲线的前一半并归一，
    // 200ms 内走完同样的形状（起步快、末段由窗口关闭带走）
    val sheetDrop =
        androidx.compose.animation.core.Easing { t ->
            emphasizedDecelerate.transform(t * 0.5f) / emphasizedDecelerate.transform(0.5f)
        }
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

// 喵记自己的 M3 Expressive 运动方案：在官方 expressive 弹簧的基础上调得更有弹性、收得更干脆。
// 空间弹簧（位置、尺寸、形状）带明显的越过再落回；效果弹簧（透明度、颜色）保持临界阻尼不晃。
// 根主题把它交给 MaterialExpressiveTheme，所有 M3 组件（按钮形变、开关、按钮组、浮动工具栏、加载指示器）
// 和 Motion.* 令牌都读同一套，换一处就是全 App 一起换手感。
@androidx.compose.runtime.Immutable
object MiaoMotionScheme : MotionScheme {
    // 快：按压、勾选、徽标、图标换形。阻尼 0.58 → 约 10% 越过
    const val FAST_DAMPING = 0.58f
    const val FAST_STIFFNESS = 900f
    // 默认：卡片展开、弹窗、换页、浮层
    const val DEFAULT_DAMPING = 0.72f
    const val DEFAULT_STIFFNESS = 420f
    // 慢：整屏转场、大面积形变
    const val SLOW_DAMPING = 0.78f
    const val SLOW_STIFFNESS = 220f

    override fun <T> defaultSpatialSpec(): FiniteAnimationSpec<T> =
        spring(DEFAULT_DAMPING, DEFAULT_STIFFNESS)

    override fun <T> fastSpatialSpec(): FiniteAnimationSpec<T> = spring(FAST_DAMPING, FAST_STIFFNESS)

    override fun <T> slowSpatialSpec(): FiniteAnimationSpec<T> = spring(SLOW_DAMPING, SLOW_STIFFNESS)

    override fun <T> defaultEffectsSpec(): FiniteAnimationSpec<T> = spring(1f, 1600f)

    override fun <T> fastEffectsSpec(): FiniteAnimationSpec<T> = spring(1f, 3800f)

    override fun <T> slowEffectsSpec(): FiniteAnimationSpec<T> = spring(1f, 800f)
}

// 动效令牌：弹簧直接取自 MaterialTheme 同一套 MotionScheme（根主题为喵记 expressive），列表等高频动画用 standard 免得满屏回弹
object Motion {
    val expressiveScheme: MotionScheme = MiaoMotionScheme
    val standardScheme = MotionScheme.standard()

    fun <T> enter(ms: Int = Duration.medium4): FiniteAnimationSpec<T> =
        tween(ms, easing = Easing.emphasizedDecelerate)

    fun <T> exit(ms: Int = Duration.short4): FiniteAnimationSpec<T> =
        tween(ms, easing = Easing.emphasizedAccelerate)

    fun <T> standard(ms: Int = Duration.medium2): FiniteAnimationSpec<T> =
        tween(ms, easing = Easing.standard)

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
    val offsetSpatial
        get() =
            spring(
                dampingRatio = SpatialDamping,
                stiffness = SpatialStiffness,
                visibilityThreshold = IntOffset(1, 1),
            )

    val sizeSpatial
        get() =
            spring(
                dampingRatio = SpatialDamping,
                stiffness = SpatialStiffness,
                visibilityThreshold = IntSize(1, 1),
            )

    // 列表增删重排、换页位移：比默认空间弹簧更快收住，只留一点越过，长列表不会满屏晃
    // 列表项增删：新项用效果弹簧淡入，被删的项 150ms 线性淡出，同时其余项按空间弹簧补位
    val itemFadeIn: FiniteAnimationSpec<Float>
        get() = spring(1f, 1600f)

    val itemFadeOut: FiniteAnimationSpec<Float>
        get() = tween(Duration.short3, easing = androidx.compose.animation.core.LinearEasing)

    private const val SpatialDamping = 0.8f
    private const val SpatialStiffness = 520f

    // 列表入场错峰，单项延迟上限避免长列表等待
    fun stagger(index: Int, step: Int = 28, cap: Int = 8) = index.coerceIn(0, cap) * step
}

// 与后台 Web（website/admin/admin.css）同一套编排：同名的距离、时长、缩放，两端换页、弹窗、浮入、按压读起来是同一个产品
object Choreo {
    const val PAGE_IN_MS = 420 // page-in / title-in：新页从下方浮上、标题从左滑入
    const val TOOLS_IN_MS = 320 // 顶栏工具晚 60ms 淡入
    const val TOOLS_DELAY_MS = 60
    const val RISE_MS = 460 // rise：分组错峰浮入
    const val STAGGER_MS = 40
    const val STAGGER_CAP = 7
    const val LEAVE_MS = 110 // is-leaving：旧页快速淡出
    const val POP_OUT_MS = 160 // pop-out / slide-out：浮层收起
    const val THEME_MS = 480 // 主题色在两套配色之间过渡
    const val PICK_MS = 460 // cg-pick：选中项先下沉再长成整圆，对勾弹出
    const val TICK_DELAY_MS = 60L
    // 底部弹窗：与分享页（server/share/page.css .sheet + page.js closeLayer）一致：400ms 强调减速自底升起、
    // 遮罩 200ms ease 淡入；收起沿同一条曲线回落，200ms 时关窗
    const val SHEET_IN_MS = 400
    const val SHEET_OUT_MS = 200
    const val SCRIM_MS = 200
    const val SWATCH_MS = 520 // 色板外形由圆变六瓣曲奇并转 45°（.swatch-shape）
    // 色板中央的小勾：外形转到一半时淡入放大，取消时更快淡出
    const val CHECK_IN_MS = 240
    const val CHECK_DELAY_MS = 120
    const val CHECK_OUT_MS = 140
    const val MODE_CHECK_MS = 420 // 模式卡片右上角对勾从 0 弹出（.mode-check）
    val pageRise = 28.dp
    val titleShift = 16.dp
    val rise = 20.dp
    val push = 32.dp // push-in / push-back：前进从右侧推入，返回从左侧回来
    val popRise = 8.dp
    const val POP_SCALE = 0.88f
    const val POP_OUT_SCALE = 0.96f
    const val PICK_DIP = 0.94f
    const val BADGE_FROM = 0f

    fun stagger(index: Int) = index.coerceIn(0, STAGGER_CAP) * STAGGER_MS
}

// 第三方品牌色：只用于对应平台的入口图标与浅色底
object Brand {
    val qq = Color(0xFF12B7F5)
    val bilibili = Color(0xFFFB7299)
}

// 汉字旁的数字：西文数字坐在基线上，字面中心比同字号汉字偏高，整体下移一点与汉字视觉居中
object MixedTextTokens {
    val digitShift = BaselineShift(-0.1f)
}

// 分享面板：分享方式选项的最小高度与图标、提交中收成圆形的按钮直径、生成成功的对勾
object ShareSheetTokens {
    val optionHeight = 104.dp
    val optionIcon = 32.dp
    val busyButton = 56.dp
    val doneMark = 64.dp
}
