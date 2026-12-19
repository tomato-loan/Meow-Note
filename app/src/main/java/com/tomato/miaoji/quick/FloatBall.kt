package com.tomato.miaoji.quick

import android.app.Activity
import android.app.Application
import android.content.Context
import android.content.Intent
import android.content.res.Configuration
import android.graphics.PixelFormat
import android.net.Uri
import android.os.Build
import android.os.Bundle
import android.os.Handler
import android.os.Looper
import android.provider.Settings
import android.view.Gravity
import android.view.WindowManager
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.ui.platform.ComposeView
import androidx.compose.ui.platform.ViewCompositionStrategy
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.LifecycleOwner
import androidx.lifecycle.LifecycleRegistry
import androidx.lifecycle.ViewModelStore
import androidx.lifecycle.ViewModelStoreOwner
import androidx.lifecycle.setViewTreeLifecycleOwner
import androidx.lifecycle.setViewTreeViewModelStoreOwner
import androidx.savedstate.SavedStateRegistry
import androidx.savedstate.SavedStateRegistryController
import androidx.savedstate.SavedStateRegistryOwner
import androidx.savedstate.setViewTreeSavedStateRegistryOwner
import com.tomato.miaoji.MiaojiApp
import com.tomato.miaoji.ui.MainActivity

// 悬浮快记：喵记退到后台后，在其他应用之上显示一颗悬浮球；回到喵记时收起。
// 只在本次进程里打开过喵记主界面之后出现，系统未授予“显示在其他应用上层”权限时不出现。
object FloatBall {
    private var host: FloatHost? = null
    // 当前可见的本应用页面；用集合而不是计数，页面被系统直接销毁时也能正确移除
    private val visibleActivities = HashSet<Int>()
    private val started: Int
        get() = visibleActivities.size

    private var mainSeen = false
    // 长按悬浮球可以先收起，直到下次离开喵记
    private var dismissed = false
    // 喵记打开相机、相册等页面等结果时不算离开，悬浮球不出来挡着
    private var waitingResult = false

    fun holdForResult() {
        waitingResult = true
    }

    private val main = Handler(Looper.getMainLooper())
    private val later = Runnable { evaluate() }
    private lateinit var app: Application

    fun install(a: Application) {
        app = a
        a.registerActivityLifecycleCallbacks(
            object : Application.ActivityLifecycleCallbacks {
                override fun onActivityStarted(activity: Activity) {
                    // 悬浮写作面板是悬浮球自己弹出来的，不算“回到喵记”：球留在原处，可点它收起面板
                    if (activity is QuickPanelActivity) {
                        waitingResult = false
                        main.removeCallbacks(later)
                        evaluate()
                        return
                    }
                    visibleActivities += System.identityHashCode(activity)
                    if (activity is MainActivity) mainSeen = true
                    dismissed = false
                    waitingResult = false
                    main.removeCallbacks(later)
                    evaluate()
                }

                override fun onActivityStopped(activity: Activity) = gone(activity)

                override fun onActivityDestroyed(activity: Activity) = gone(activity)

                override fun onActivityCreated(activity: Activity, savedInstanceState: Bundle?) {}

                // 系统照片选择器是半屏弹窗，关掉后页面只恢复不重新开始：在这里也清掉“等结果”，否则离开喵记时球不出来
                override fun onActivityResumed(activity: Activity) {
                    if (waitingResult) {
                        waitingResult = false
                        evaluate()
                    }
                }

                override fun onActivityPaused(activity: Activity) {}

                override fun onActivitySaveInstanceState(activity: Activity, outState: Bundle) {}
            }
        )
    }

    private fun gone(activity: Activity) {
        if (activity is QuickPanelActivity && activity.isFinishing) panelClosed()
        if (!visibleActivities.remove(System.identityHashCode(activity))) return
        // 页面之间切换时也会短暂没有可见页面，稍等再判断，免得悬浮球闪一下
        if (started == 0) {
            main.removeCallbacks(later)
            main.postDelayed(later, LEAVE_DELAY_MS)
        }
    }

    fun canDraw(ctx: Context): Boolean = Build.VERSION.SDK_INT < 23 || Settings.canDrawOverlays(ctx)

    fun permissionIntent(ctx: Context): Intent =
        Intent(Settings.ACTION_MANAGE_OVERLAY_PERMISSION, Uri.parse("package:" + ctx.packageName))
            .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)

    val visible: Boolean
        get() = host != null

    fun evaluate() {
        if (!::app.isInitialized) return
        val s = MiaojiApp.instance.prefs.settings.value
        val want =
            started == 0 && mainSeen && !dismissed && !waitingResult && s.floatBall && canDraw(app)
        if (want != (host != null))
            android.util.Log.i(
                "Miaoji",
                "悬浮球 ${if (want) "显示" else "收起"}：可见页面 $started，开关 ${s.floatBall}，授权 ${canDraw(app)}",
            )
        if (want && host == null) {
            host =
                runCatching { FloatHost(app).also { it.attach() } }
                    .onFailure { MiaojiApp.instance.log("悬浮球无法显示：${it.message}") }
                    .getOrNull()
        } else if (!want) {
            host?.detach()
            host = null
        }
    }

    // 长按：这次先收起，下次离开喵记时再出现
    internal fun dismissForNow() {
        dismissed = true
        evaluate()
    }

    internal fun launch(a: QuickAction) {
        val ctx = app
        runCatching { ctx.startActivity(a.intent(ctx)) }
            .onFailure { MiaojiApp.instance.log("悬浮球打开失败：${it.message}") }
    }

    // ---------- 悬浮写作面板 ----------
    // 选中弧上的功能后不回到喵记，而是在当前应用之上弹出写作面板：球先移到面板右上角，面板从球里长出来
    val panelOpen = mutableStateOf(false)
    // 球点击时请求面板收起（面板播完收起动画再关）
    val panelCloseRequest = androidx.compose.runtime.mutableIntStateOf(0)

    internal fun openPanel(a: QuickAction) {
        val h = host
        val anchor = h?.panelAnchor()
        panelOpen.value = true
        val i =
            Intent(app, QuickPanelActivity::class.java)
                .setAction(a.action)
                .addFlags(
                    Intent.FLAG_ACTIVITY_NEW_TASK or
                        Intent.FLAG_ACTIVITY_CLEAR_TOP or
                        Intent.FLAG_ACTIVITY_NO_ANIMATION
                )
        if (anchor != null) i.putExtra(QuickPanelActivity.EXTRA_ANCHOR, anchor)
        runCatching { app.startActivity(i) }
            .onFailure {
                panelOpen.value = false
                MiaojiApp.instance.log("悬浮面板打开失败：${it.message}")
                launch(a)
            }
    }

    // 面板关掉后，球回到原来的位置
    internal fun panelClosed() {
        if (panelOpen.value) panelOpen.value = false
    }

    internal fun requestPanelClose() {
        panelCloseRequest.intValue++
    }

    // 面板定位用：球的目标位置（屏幕像素），面板的顶边紧贴球下方
    fun anchorNow(): FloatArray? = host?.panelAnchor()

    private const val LEAVE_DELAY_MS = 400L
}

// 悬浮窗宿主：两个挂在 WindowManager 上的 ComposeView。
// 球窗口只有球那么大，可拖动、贴边；轻点后另开一个铺满屏幕的菜单窗口画半弧菜单，
// 菜单窗口画出第一帧后才隐藏球窗口，收起时先让球窗口露出来再移除菜单窗口，切换时球不会闪到别处。
internal class FloatHost(private val ctx: Context) :
    LifecycleOwner, SavedStateRegistryOwner, ViewModelStoreOwner {
    private val registry = LifecycleRegistry(this)
    private val saved = SavedStateRegistryController.create(this)
    override val lifecycle: Lifecycle
        get() = registry

    override val savedStateRegistry: SavedStateRegistry
        get() = saved.savedStateRegistry

    override val viewModelStore = ViewModelStore()

    private val wm = ctx.getSystemService(WindowManager::class.java)
    val density = ctx.resources.displayMetrics.density
    private val prefs = MiaojiApp.instance.prefs

    // 屏幕与位置状态（像素）。wx/wy 为球窗口左上角
    val screenW = mutableIntStateOf(0)
    val screenH = mutableIntStateOf(0)
    val wx = mutableFloatStateOf(0f)
    val wy = mutableFloatStateOf(0f)
    val right = mutableStateOf(prefs.floatRight)
    // 菜单是否处于展开（为 false 时菜单窗口播放收起动画，播完后移除）
    val expanded = mutableStateOf(false)
    // 长按打开菜单时手指还按在球上：此时手指在屏幕上的位置（像素），松手的次数；菜单据此做“按住滑动、松手即选”
    val holding = mutableStateOf(false)
    val pointer = mutableStateOf<androidx.compose.ui.geometry.Offset?>(null)
    val released = androidx.compose.runtime.mutableIntStateOf(0)
    // 拖动球时屏幕底部出现的收起靶：shown 为是否显示，hot 为球是否已经进入靶区
    val trashShown = mutableStateOf(false)
    val trashHot = mutableStateOf(false)
    // 面板打开前球所在的纵坐标，面板收起后回到这里
    var restoreY = Float.NaN
    // 打开菜单那一刻球所在的横坐标（可能是贴边半隐藏的位置），菜单里的球从这里滑出来
    var openFromX = 0f

    private fun overlayParams(flags: Int) =
        WindowManager.LayoutParams(
                WindowManager.LayoutParams.WRAP_CONTENT,
                WindowManager.LayoutParams.WRAP_CONTENT,
                if (Build.VERSION.SDK_INT >= 26) WindowManager.LayoutParams.TYPE_APPLICATION_OVERLAY
                else @Suppress("DEPRECATION") WindowManager.LayoutParams.TYPE_PHONE,
                flags,
                PixelFormat.TRANSLUCENT,
            )
            .apply {
                gravity = Gravity.TOP or Gravity.START
                if (Build.VERSION.SDK_INT >= 28)
                    layoutInDisplayCutoutMode =
                        WindowManager.LayoutParams.LAYOUT_IN_DISPLAY_CUTOUT_MODE_SHORT_EDGES
                if (Build.VERSION.SDK_INT >= 30) fitInsetsTypes = 0
                title = "喵记悬浮快记"
            }

    private val params = overlayParams(COLLAPSED_FLAGS)
    private val menuParams =
        overlayParams(EXPANDED_FLAGS).apply {
            width = WindowManager.LayoutParams.MATCH_PARENT
            height = WindowManager.LayoutParams.MATCH_PARENT
            x = 0
            y = 0
        }

    // ComposeView 不能继承，外面包一层接管旋转
    private inner class Frame : android.widget.FrameLayout(ctx) {
        override fun onConfigurationChanged(newConfig: Configuration) {
            super.onConfigurationChanged(newConfig)
            if (this === view) {
                measureScreen()
                closeMenuNow()
                place()
            }
        }
    }

    private val view = Frame()
    private var menu: Frame? = null
    private var trash: Frame? = null
    private val trashParams =
        overlayParams(COLLAPSED_FLAGS or WindowManager.LayoutParams.FLAG_NOT_TOUCHABLE).apply {
            width = WindowManager.LayoutParams.MATCH_PARENT
            height = WindowManager.LayoutParams.MATCH_PARENT
            x = 0
            y = 0
        }

    // 收起靶：拖动开始时加一个不接触摸的全屏窗口画靶，松手后移除
    fun showTrash(on: Boolean) {
        trashShown.value = on
        if (on && trash == null) {
            val t = Frame()
            t.host { TrashRoot(this) }
            trash = t
            runCatching { wm.addView(t, trashParams) }.onFailure { trash = null }
        }
    }

    fun trashGone() {
        trash?.let { runCatching { wm.removeViewImmediate(it) } }
        trash = null
    }

    // 收起靶的圆心（像素）与吸附半径
    fun trashCenter() =
        androidx.compose.ui.geometry.Offset(
            screenW.intValue / 2f,
            screenH.intValue - com.tomato.miaoji.ui.theme.FloatTokens.trashBottom.value * density,
        )

    fun trashRadius() = com.tomato.miaoji.ui.theme.FloatTokens.trashReach.value * density

    fun ballCenter() =
        androidx.compose.ui.geometry.Offset(
            wx.floatValue + windowPx() / 2f,
            wy.floatValue + windowPx() / 2f,
        )

    // 面板锚点：[球心 x, 球心 y, 球直径, 是否在右侧]；球心 y 取面板打开后球要去的位置
    fun panelAnchor(): FloatArray {
        val y = panelBallY()
        return floatArrayOf(
            edgeX(right.value, false) + windowPx() / 2f,
            y + windowPx() / 2f,
            ballPx(),
            if (right.value) 1f else 0f,
        )
    }

    // 面板打开时球的位置：放到屏幕上部，给下面的面板留出至少三分之二屏高
    fun panelBallY(): Float {
        val y = if (restoreY.isNaN()) wy.floatValue else restoreY
        return clampY(
            minOf(
                y,
                screenH.intValue * com.tomato.miaoji.ui.theme.FloatTokens.PANEL_BALL_Y -
                    windowPx() / 2f,
            )
        )
    }

    fun endHold() {
        holding.value = false
        // 松手位置留给菜单判断落在哪个按钮上，菜单读完再清掉
        released.intValue++
        if (menu != null) view.visibility = android.view.View.INVISIBLE
    }

    private fun Frame.host(content: @androidx.compose.runtime.Composable () -> Unit) {
        setViewTreeLifecycleOwner(this@FloatHost)
        setViewTreeSavedStateRegistryOwner(this@FloatHost)
        setViewTreeViewModelStoreOwner(this@FloatHost)
        val c = ComposeView(ctx)
        c.setViewCompositionStrategy(ViewCompositionStrategy.DisposeOnDetachedFromWindow)
        c.setContent(content)
        addView(
            c,
            android.widget.FrameLayout.LayoutParams(
                android.widget.FrameLayout.LayoutParams.MATCH_PARENT,
                android.widget.FrameLayout.LayoutParams.MATCH_PARENT,
            ),
        )
    }

    fun attach() {
        saved.performAttach()
        saved.performRestore(null)
        registry.handleLifecycleEvent(Lifecycle.Event.ON_CREATE)
        view.host { BallRoot(this) }
        measureScreen()
        place()
        wm.addView(view, params)
        registry.handleLifecycleEvent(Lifecycle.Event.ON_START)
        registry.handleLifecycleEvent(Lifecycle.Event.ON_RESUME)
    }

    fun detach() {
        registry.handleLifecycleEvent(Lifecycle.Event.ON_DESTROY)
        menu?.let { m ->
            backCallback(m, false)
            runCatching { wm.removeViewImmediate(m) }
        }
        menu = null
        trashGone()
        runCatching { wm.removeViewImmediate(view) }
        viewModelStore.clear()
    }

    // 打开菜单：加上全屏菜单窗口，等它画出第一帧再隐藏球窗口
    fun openMenu(hold: Boolean = false) {
        holding.value = hold
        if (menu != null) {
            expanded.value = true
            return
        }
        openFromX = wx.floatValue
        expanded.value = true
        val m = Frame()
        m.host { MenuRoot(this) }
        menu = m
        runCatching { wm.addView(m, menuParams) }
            .onFailure {
                menu = null
                expanded.value = false
                return
            }
        val listener =
            object : android.view.ViewTreeObserver.OnDrawListener {
                override fun onDraw() {
                    m.post {
                        runCatching { m.viewTreeObserver.removeOnDrawListener(this) }
                        // 再等一帧，确保菜单那一帧已经上屏
                        // 长按打开时手指还在球窗口上，等松手（endHold）再藏球，否则会丢掉这次手势
                        m.postOnAnimation {
                            if (menu === m && !holding.value)
                                view.visibility = android.view.View.INVISIBLE
                        }
                    }
                }
            }
        m.viewTreeObserver.addOnDrawListener(listener)
        backCallback(m, true)
    }

    // 收起动画播完后调用：先让球窗口露出来，下一帧再移除菜单窗口
    fun menuClosed() {
        pointer.value = null
        val m = menu ?: return
        wx.floatValue = edgeX(right.value, false)
        relayout()
        view.visibility = android.view.View.VISIBLE
        backCallback(m, false)
        view.postOnAnimation {
            view.post {
                if (menu === m) {
                    runCatching { wm.removeViewImmediate(m) }
                    menu = null
                }
            }
        }
    }

    private fun closeMenuNow() {
        expanded.value = false
        holding.value = false
        menu?.let { m ->
            backCallback(m, false)
            runCatching { wm.removeViewImmediate(m) }
        }
        menu = null
        view.visibility = android.view.View.VISIBLE
    }

    private fun measureScreen() {
        if (Build.VERSION.SDK_INT >= 30) {
            val b = wm.currentWindowMetrics.bounds
            screenW.intValue = b.width()
            screenH.intValue = b.height()
        } else {
            val m = android.util.DisplayMetrics()
            @Suppress("DEPRECATION") wm.defaultDisplay.getRealMetrics(m)
            screenW.intValue = m.widthPixels
            screenH.intValue = m.heightPixels
        }
    }

    fun ballPx(): Float = FloatGeometry.ballDp(prefs.settings.value.floatSize) * density

    fun padPx(): Float = com.tomato.miaoji.ui.theme.FloatTokens.pad.value * density

    fun windowPx(): Int = (ballPx() + padPx() * 2).toInt()

    // 贴边时球窗口左上角的横坐标；docked 为真时球体一部分藏到屏幕外
    fun edgeX(onRight: Boolean, docked: Boolean): Float {
        val ball = ballPx()
        val pad = padPx()
        val edge = com.tomato.miaoji.ui.theme.FloatTokens.edge.value * density
        val hide =
            if (docked) ball * com.tomato.miaoji.ui.theme.FloatTokens.DOCK_HIDE + edge else 0f
        return if (onRight) screenW.intValue - edge - ball - pad + hide else edge - pad - hide
    }

    fun clampY(y: Float): Float {
        val margin = FloatGeometry.VERTICAL_MARGIN_DP * density
        return y.coerceIn(margin, (screenH.intValue - windowPx() - margin).coerceAtLeast(margin))
    }

    // 按保存的贴边方向与纵向比例放到位
    fun place() {
        right.value = prefs.floatRight
        wx.floatValue = edgeX(right.value, false)
        wy.floatValue = clampY(prefs.floatY * screenH.intValue - windowPx() / 2f)
        relayout()
    }

    fun saveSide(onRight: Boolean) {
        right.value = onRight
        prefs.floatRight = onRight
        prefs.floatY =
            ((wy.floatValue + windowPx() / 2f) / screenH.intValue.coerceAtLeast(1)).coerceIn(0f, 1f)
    }

    fun relayout() {
        params.width = windowPx()
        params.height = windowPx()
        params.x = wx.floatValue.toInt()
        params.y = wy.floatValue.toInt()
        if (view.isAttachedToWindow) runCatching { wm.updateViewLayout(view, params) }
        // 贴在屏幕边上时，球正好落在系统“边缘返回”手势区里；声明排除区，按住拖动才不会被当成返回
        if (Build.VERSION.SDK_INT >= 29)
            view.systemGestureExclusionRects =
                listOf(android.graphics.Rect(0, 0, windowPx(), windowPx()))
    }

    // 应用开启了预测性返回，Android 13 起返回键不再作为按键送达窗口，菜单打开时登记返回回调
    private var back: Any? = null

    private fun backCallback(v: android.view.View, on: Boolean) {
        if (Build.VERSION.SDK_INT < 33) return
        val dispatcher = v.findOnBackInvokedDispatcher()
        (back as? android.window.OnBackInvokedCallback)?.let {
            runCatching { dispatcher?.unregisterOnBackInvokedCallback(it) }
            back = null
        }
        if (on)
            v.post {
                val d = v.findOnBackInvokedDispatcher() ?: return@post
                if (menu == null || back != null) return@post
                val cb = android.window.OnBackInvokedCallback { expanded.value = false }
                d.registerOnBackInvokedCallback(
                    android.window.OnBackInvokedDispatcher.PRIORITY_DEFAULT,
                    cb,
                )
                back = cb
            }
    }

    companion object {
        private const val BASE =
            WindowManager.LayoutParams.FLAG_LAYOUT_IN_SCREEN or
                WindowManager.LayoutParams.FLAG_LAYOUT_NO_LIMITS or
                WindowManager.LayoutParams.FLAG_HARDWARE_ACCELERATED
        // 球窗口不抢焦点，键盘和返回键都留给下面的应用
        const val COLLAPSED_FLAGS = BASE or WindowManager.LayoutParams.FLAG_NOT_FOCUSABLE
        // 菜单窗口接管返回键，用来收起菜单
        const val EXPANDED_FLAGS = BASE
    }
}

object FloatGeometry {
    fun ballDp(size: Int): Float =
        com.tomato.miaoji.ui.theme.FloatTokens.sizes
            .getOrElse(size) { com.tomato.miaoji.ui.theme.FloatTokens.sizes[1] }
            .value

    const val VERTICAL_MARGIN_DP = 56f
}
