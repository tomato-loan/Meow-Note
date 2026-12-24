package com.tomato.miaoji.quick

import android.content.Intent
import android.os.Build
import android.os.Bundle
import android.view.WindowManager
import android.widget.Toast
import androidx.activity.ComponentActivity
import androidx.activity.compose.BackHandler
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.EnterTransition
import androidx.compose.animation.ExitTransition
import androidx.compose.animation.core.Animatable
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.togetherWith
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.WindowInsetsSides
import androidx.compose.foundation.layout.consumeWindowInsets
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.navigationBars
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.only
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.statusBars
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.layout.windowInsetsPadding
import androidx.compose.foundation.layout.wrapContentHeight
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.MutableState
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.saveable.rememberSaveableStateHolder
import androidx.compose.runtime.setValue
import androidx.compose.runtime.snapshotFlow
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.TransformOrigin
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalView
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.semantics.testTagsAsResourceId
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.dp
import com.tomato.miaoji.MiaojiApp
import com.tomato.miaoji.data.ACTION_QUICK
import com.tomato.miaoji.data.newId
import com.tomato.miaoji.ui.LocalNav
import com.tomato.miaoji.ui.LocalReduceMotion
import com.tomato.miaoji.ui.LocalWindowClass
import com.tomato.miaoji.ui.Route
import com.tomato.miaoji.ui.Screen
import com.tomato.miaoji.ui.Session
import com.tomato.miaoji.ui.SystemMotion
import com.tomato.miaoji.ui.kit.FullscreenLayer
import com.tomato.miaoji.ui.kit.LocalInlineSheet
import com.tomato.miaoji.ui.rememberNavigator
import com.tomato.miaoji.ui.rememberWindowClass
import com.tomato.miaoji.ui.screens.AppLockScreen
import com.tomato.miaoji.ui.screens.PinPad
import com.tomato.miaoji.ui.screens.QuickCaptureSheet
import com.tomato.miaoji.ui.screens.TodoSheet
import com.tomato.miaoji.ui.screens.openDaily
import com.tomato.miaoji.ui.theme.FloatTokens
import com.tomato.miaoji.ui.theme.MiaojiTheme
import com.tomato.miaoji.ui.theme.Motion
import com.tomato.miaoji.ui.theme.Radius
import com.tomato.miaoji.ui.theme.Space
import kotlin.math.roundToInt
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.launch

// 悬浮写作面板：在当前应用之上弹出，面板从悬浮球里长出来，里面就是喵记的编辑器、待办、闪念、拍照识字与搜索本身，
// 工具箱、语音、插图都在。写完点球或返回就收起，回到原来的应用，不打开喵记主界面。
class QuickPanelActivity : ComponentActivity() {
    private val incoming = mutableStateOf<Intent?>(null)
    // 打开相机、相册等待结果时面板会短暂不可见，这时不收起
    private var awaitingResult = false

    override fun onCreate(savedInstanceState: Bundle?) {
        enableEdgeToEdge()
        super.onCreate(savedInstanceState)
        if (Build.VERSION.SDK_INT >= 28)
            window.attributes =
                window.attributes.apply {
                    layoutInDisplayCutoutMode =
                        WindowManager.LayoutParams.LAYOUT_IN_DISPLAY_CUTOUT_MODE_SHORT_EDGES
                }
        if (savedInstanceState == null) incoming.value = intent
        val anchor = intent.getFloatArrayExtra(EXTRA_ANCHOR)
        setContent {
            val settings by MiaojiApp.instance.prefs.settings.collectAsState()
            MiaojiTheme(settings) { PanelRoot(anchor, incoming) { finishPanel() } }
        }
    }

    override fun onNewIntent(intent: Intent) {
        super.onNewIntent(intent)
        incoming.value = intent
    }

    @Deprecated("ActivityResult API 内部仍调用此方法")
    override fun startActivityForResult(intent: Intent, requestCode: Int, options: Bundle?) {
        awaitingResult = true
        FloatBall.holdForResult()
        @Suppress("DEPRECATION") super.startActivityForResult(intent, requestCode, options)
    }

    override fun onStart() {
        super.onStart()
        awaitingResult = false
        Session.onStart()
        FloatBall.panelOpen.value = true
    }

    override fun onResume() {
        super.onResume()
        SystemMotion.refresh(this)
    }

    override fun onStop() {
        super.onStop()
        Session.onStop()
        // 用户切走了（回桌面、进别的应用），面板跟着收起；编辑器在暂停时已经保存
        if (!awaitingResult && !isChangingConfigurations && !isFinishing) finishPanel()
    }

    override fun onDestroy() {
        super.onDestroy()
        if (isFinishing) FloatBall.panelClosed()
    }

    private fun finishPanel() {
        FloatBall.panelClosed()
        finish()
        @Suppress("DEPRECATION") overridePendingTransition(0, 0)
    }

    companion object {
        const val EXTRA_ANCHOR = "anchor"
    }
}

// 面板里的待办、闪念直接用应用里的同一个弹窗内容
private const val SHEET_TODO = "todo"
private const val SHEET_QUICK = "quick"

@Composable
private fun PanelRoot(anchor: FloatArray?, incoming: MutableState<Intent?>, onFinish: () -> Unit) {
    val app = MiaojiApp.instance
    val scope = rememberCoroutineScope()
    val nav = rememberNavigator(scope)
    val holder = rememberSaveableStateHolder()
    val view = LocalView.current
    val reduce by SystemMotion.reduced
    val window = rememberWindowClass()
    val loaded by app.store.loaded.collectAsState()
    val locked by Session.appLocked
    val pin by Session.pin
    var sheet by rememberSaveable { mutableStateOf("") }
    var routed by rememberSaveable { mutableStateOf(false) }
    var closing by remember { mutableStateOf(false) }
    val reveal = remember { Animatable(if (reduce) 1f else 0f) }
    val fade = remember { Animatable(if (reduce) 1f else 0f) }

    fun close() {
        if (closing) return
        closing = true
        scope.launch {
            if (!reduce) {
                launch { fade.animateTo(0f, Motion.fastEffects()) }
                reveal.animateTo(0f, Motion.fastEffects())
            }
            onFinish()
        }
    }

    // 面板收起时的提示改用系统 Toast，跟着面板消失就看不到了
    nav.onToast = { msg ->
        if (closing || (nav.current == Route.Home && sheet.isEmpty())) {
            Toast.makeText(app, msg, Toast.LENGTH_SHORT).show()
            true
        } else false
    }

    LaunchedEffect(Unit) {
        if (!reduce) {
            launch { fade.animateTo(1f, Motion.defaultEffects()) }
            reveal.animateTo(1f, Motion.defaultSpatial())
        }
    }

    // 把悬浮球选中的功能放进面板；面板开着时又从球上选了别的功能，就换成新的
    LaunchedEffect(incoming.value, loaded) {
        val i = incoming.value ?: return@LaunchedEffect
        if (!loaded) return@LaunchedEffect
        incoming.value = null
        nav.home()
        sheet = ""
        when (i.action) {
            Actions.NEW_NOTE -> nav.go(Route.Editor(newId(), "share"))
            Actions.CHECKLIST -> nav.go(Route.Editor(newId(), "share", text = "- [ ] "))
            Actions.VOICE -> nav.go(Route.Editor(newId(), "voice"))
            Actions.DAILY -> openDaily(nav)
            Actions.SCAN -> nav.go(Route.Scan(auto = true))
            Actions.SEARCH -> nav.go(Route.Search())
            Actions.NEW_TODO -> sheet = SHEET_TODO
            ACTION_QUICK -> sheet = SHEET_QUICK
            else -> nav.go(Route.Editor(newId(), "share"))
        }
        routed = true
    }

    // 写完返回到最底层（编辑器点返回、待办闪念保存后关上）就收起面板
    LaunchedEffect(routed) {
        if (!routed) return@LaunchedEffect
        snapshotFlow { nav.current == Route.Home && sheet.isEmpty() && incoming.value == null }
            .first { it }
        close()
    }

    // 点悬浮球：收起面板
    val closeAsk by FloatBall.panelCloseRequest
    val closeAt = remember { closeAsk }
    LaunchedEffect(closeAsk) { if (closeAsk != closeAt) close() }

    BackHandler(nav.stack.size > 1 && !locked && pin == null) { nav.back() }

    val hostView = view
    val gated = remember(hostView) { com.tomato.miaoji.ui.kit.GatedHaptics(hostView) }
    nav.buzz =
        remember(hostView) {
            { k: com.tomato.miaoji.ui.kit.Buzz ->
                com.tomato.miaoji.ui.kit.Haptics.play(hostView, k)
            }
        }
    val density = LocalDensity.current
    val scheme = MaterialTheme.colorScheme

    CompositionLocalProvider(
        LocalNav provides nav,
        LocalWindowClass provides window,
        LocalReduceMotion provides reduce,
        androidx.compose.ui.platform.LocalHapticFeedback provides gated,
        com.tomato.miaoji.ui.kit.LocalBackdrop provides false,
    ) {
        BoxWithConstraints(Modifier.fillMaxSize().semantics { testTagsAsResourceId = true }) {
            val statusTop = WindowInsets.statusBars.getTop(density)
            // 面板顶边：紧贴悬浮球下方；没有球的位置时放在状态栏下面
            val topPx =
                anchor?.let { it[1] + it[2] / 2f + with(density) { FloatTokens.panelGap.toPx() } }
                    ?: (statusTop + with(density) { Space.x5.toPx() })
            // 屏幕矮（手机横放）时面板直接从状态栏下开始，给写作留出高度
            val short = with(density) { constraints.maxHeight.toDp() } < ShortScreen
            val maxTop = constraints.maxHeight * MaxTopFraction
            val top =
                if (short) statusTop.toFloat() else topPx.coerceIn(statusTop.toFloat(), maxTop)
            val originX = anchor?.let { it[0] / constraints.maxWidth.coerceAtLeast(1) } ?: 0.5f
            // 新建待办、闪念这类短表单：面板高度跟内容走，不留下方空白
            val fitContent = loaded && !locked && nav.current == Route.Home && sheet.isNotEmpty()
            val originY =
                anchor?.let { (it[1] - top) / (constraints.maxHeight - top).coerceAtLeast(1f) }
                    ?: 0f

            // 遮罩：点空白处收起
            Box(
                Modifier.fillMaxSize()
                    .graphicsLayer { alpha = fade.value.coerceIn(0f, 1f) }
                    .background(scheme.scrim.copy(alpha = FloatTokens.PANEL_SCRIM))
                    .clickable(
                        interactionSource = null,
                        indication = null,
                        onClickLabel = "收起写作面板",
                    ) {
                        close()
                    }
                    .testTag("panel_scrim")
            )
            Box(
                // 悬浮卡片：四角都是大圆角，离开导航栏留出同样的边距，不再像被截断的底部面板；
                // 位置只由悬浮球锚点决定，键盘升降时面板固定不动
                Modifier.fillMaxSize()
                    .offset { IntOffset(0, top.roundToInt()) }
                    .windowInsetsPadding(WindowInsets.navigationBars.only(WindowInsetsSides.Bottom))
                    .padding(
                        start = FloatTokens.panelMargin,
                        end = FloatTokens.panelMargin,
                        bottom = FloatTokens.panelMargin,
                    ),
                contentAlignment = Alignment.TopCenter,
            ) {
                Surface(
                    color = scheme.surface,
                    shape = RoundedCornerShape(Radius.xxl),
                    shadowElevation = PanelShadow,
                    modifier =
                        Modifier.widthIn(max = PanelMaxWidth)
                            .fillMaxWidth()
                            .padding(
                                bottom = if (fitContent) 0.dp else with(density) { top.toDp() }
                            )
                            .then(
                                if (fitContent) Modifier.wrapContentHeight(Alignment.Top)
                                else Modifier.fillMaxSize()
                            )
                            // 面板从球的位置长出来：缩放的原点就是球心
                            .graphicsLayer {
                                val p = reveal.value
                                transformOrigin =
                                    TransformOrigin(
                                        originX.coerceIn(0f, 1f),
                                        originY.coerceIn(-1f, 1f).coerceAtLeast(0f),
                                    )
                                scaleX = RevealFrom + (1f - RevealFrom) * p
                                scaleY = scaleX
                                alpha = fade.value.coerceIn(0f, 1f)
                            }
                            .consumeWindowInsets(WindowInsets.statusBars)
                            .testTag("quick_panel"),
                ) {
                    Box(if (fitContent) Modifier.fillMaxWidth() else Modifier.fillMaxSize()) {
                        when {
                            !loaded ->
                                Box(Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
                                    com.tomato.miaoji.ui.kit.BusyBlock()
                                }
                            locked -> AppLockScreen()
                            else ->
                                AnimatedContent(
                                    targetState = nav.current,
                                    contentKey = { r ->
                                        if (r is Route.Editor) "editor-${r.id}"
                                        else r::class.simpleName
                                    },
                                    transitionSpec = {
                                        if (reduce)
                                            EnterTransition.None.togetherWith(ExitTransition.None)
                                        else
                                            fadeIn(Motion.defaultEffects())
                                                .togetherWith(fadeOut(Motion.fastEffects()))
                                    },
                                    label = "panel",
                                ) { route ->
                                    if (route == Route.Home) {
                                        CompositionLocalProvider(LocalInlineSheet provides true) {
                                            when (sheet) {
                                                SHEET_TODO ->
                                                    TodoSheet(
                                                        initial = null,
                                                        onDismiss = { close() },
                                                    )
                                                SHEET_QUICK ->
                                                    QuickCaptureSheet(onDismiss = { close() })
                                                else -> Box(Modifier.fillMaxSize())
                                            }
                                        }
                                    } else {
                                        val key =
                                            if (route is Route.Editor) "panel-editor-${route.id}"
                                            else "panel-$route"
                                        val gap =
                                            WindowInsets.navigationBars.getBottom(density) +
                                                with(density) { FloatTokens.panelMargin.roundToPx() }
                                        CompositionLocalProvider(
                                            com.tomato.miaoji.ui.screens.LocalImeGap provides gap
                                        ) {
                                            holder.SaveableStateProvider(key) { Screen(route) }
                                        }
                                    }
                                }
                        }
                        // 有弹窗时提示条改由最上层弹窗窗口绘制，见 ToastLayer
                        if (nav.toastLayers.isEmpty())
                            com.tomato.miaoji.ui.kit.ToastHost(
                                nav.snack,
                                // 短表单的高度只跟内容走，提示条不能把键盘高度垫进面板里
                                Modifier.align(Alignment.BottomCenter)
                                    .windowInsetsPadding(WindowInsets.navigationBars)
                                    .then(if (fitContent) Modifier else Modifier.imePadding())
                                    .padding(bottom = Space.x7, start = Space.l, end = Space.l),
                            )
                    }
                }
            }
        }
        pin?.let { req ->
            FullscreenLayer(onBack = { Session.pin.value = null }) {
                androidx.compose.runtime.key(req) {
                    PinPad(
                        req.title,
                        req.mode,
                        onCancel = { Session.pin.value = null },
                        showBiometric = false,
                        onBiometric = {},
                    ) {
                        Session.pin.value = null
                        req.onSuccess()
                    }
                }
            }
        }
    }
}

// 写作面板令牌：最宽多少（平板上不铺满）、顶边最低能到屏幕的哪个位置、从球里长出时的起始缩放、阴影
private val PanelMaxWidth = 640.dp
private const val MaxTopFraction = 0.4f
// 低于这个高度视为横放的手机
private val ShortScreen = 500.dp
private const val RevealFrom = 0.12f
private val PanelShadow = 8.dp
