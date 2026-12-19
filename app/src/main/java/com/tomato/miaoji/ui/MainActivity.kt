package com.tomato.miaoji.ui

import android.content.Intent
import android.net.Uri
import android.os.Build
import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.PredictiveBackHandler
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.EnterTransition
import androidx.compose.animation.ExitTransition
import androidx.compose.animation.ExperimentalSharedTransitionApi
import androidx.compose.animation.SharedTransitionLayout
import androidx.compose.animation.core.Animatable
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.scaleIn
import androidx.compose.animation.scaleOut
import androidx.compose.animation.slideInHorizontally
import androidx.compose.animation.slideOutHorizontally
import androidx.compose.animation.togetherWith
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.navigationBars
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.statusBars
import androidx.compose.foundation.layout.windowInsetsPadding
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.rounded.EditNote
import androidx.compose.material3.Button
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Snackbar
import androidx.compose.material3.SnackbarHost
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.VerticalDivider
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.saveable.rememberSaveableStateHolder
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.semantics.testTagsAsResourceId
import androidx.compose.ui.unit.dp
import com.tomato.miaoji.MiaojiApp
import com.tomato.miaoji.data.newId
import com.tomato.miaoji.quick.Actions
import com.tomato.miaoji.ui.kit.BusyBlock
import com.tomato.miaoji.ui.kit.FullscreenLayer
import com.tomato.miaoji.ui.kit.LocalAnimScope
import com.tomato.miaoji.ui.kit.LocalSharedScope
import com.tomato.miaoji.ui.screens.AppLockScreen
import com.tomato.miaoji.ui.screens.AuthScreen
import com.tomato.miaoji.ui.screens.DeveloperScreen
import com.tomato.miaoji.ui.screens.EditorScreen
import com.tomato.miaoji.ui.screens.FoldersScreen
import com.tomato.miaoji.ui.screens.HistoryScreen
import com.tomato.miaoji.ui.screens.HomeScreen
import com.tomato.miaoji.ui.screens.LogScreen
import com.tomato.miaoji.ui.screens.PinPad
import com.tomato.miaoji.ui.screens.ProfileScreen
import com.tomato.miaoji.ui.screens.SearchScreen
import com.tomato.miaoji.ui.screens.SettingsScreen
import com.tomato.miaoji.ui.screens.StatsScreen
import com.tomato.miaoji.ui.screens.TodoSheet
import com.tomato.miaoji.ui.screens.TrashScreen
import com.tomato.miaoji.ui.screens.UpdateDialog
import com.tomato.miaoji.ui.theme.Easing
import com.tomato.miaoji.ui.theme.MiaojiTheme
import com.tomato.miaoji.ui.theme.Motion
import com.tomato.miaoji.ui.theme.Radius
import com.tomato.miaoji.ui.theme.Space
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.launch

class MainActivity : ComponentActivity() {
    private val incoming = mutableStateOf<Intent?>(null)

    override fun onCreate(savedInstanceState: Bundle?) {
        enableEdgeToEdge()
        super.onCreate(savedInstanceState)
        if (savedInstanceState == null) incoming.value = intent
        setContent {
            val settings by MiaojiApp.instance.prefs.settings.collectAsState()
            MiaojiTheme(settings) { AppRoot(incoming) }
        }
    }

    // 所有“打开别的页面等结果”（相机、相册、文件选择）都走这里：这时不算离开喵记，不显示悬浮球
    @Deprecated("ActivityResult API 内部仍调用此方法")
    override fun startActivityForResult(intent: Intent, requestCode: Int, options: Bundle?) {
        com.tomato.miaoji.quick.FloatBall.holdForResult()
        @Suppress("DEPRECATION") super.startActivityForResult(intent, requestCode, options)
    }

    override fun onNewIntent(intent: Intent) {
        super.onNewIntent(intent)
        incoming.value = intent
    }

    override fun onStart() {
        super.onStart()
        Session.onStart()
        MiaojiApp.instance.sync.schedule(1200)
    }

    override fun onResume() {
        super.onResume()
        SystemMotion.refresh(this)
        MiaojiApp.instance.prefs.refreshToday()
    }

    override fun onStop() {
        super.onStop()
        Session.onStop()
    }
}

private fun routeFor(intent: Intent, nav: Navigator, openTodo: () -> Unit, openQuick: () -> Unit) {
    val app = MiaojiApp.instance
    when (intent.action) {
        Intent.ACTION_SEND -> {
            val text =
                listOfNotNull(
                        intent.getStringExtra(Intent.EXTRA_SUBJECT),
                        intent.getStringExtra(Intent.EXTRA_TEXT),
                    )
                    .joinToString("\n")
            val stream =
                if (Build.VERSION.SDK_INT >= 33)
                    intent.getParcelableExtra(Intent.EXTRA_STREAM, Uri::class.java)
                else @Suppress("DEPRECATION") intent.getParcelableExtra(Intent.EXTRA_STREAM)
            if (stream != null && intent.type?.startsWith("image/") == true) {
                app.scope.launch {
                    val name = runCatching { app.media.import(stream) }.getOrNull()
                    if (name == null) nav.toast("图片无法读取")
                    else nav.go(Route.Editor(newId(), "share", text = text, image = name))
                }
            } else if (text.isNotBlank()) {
                val url = com.tomato.miaoji.data.Clip.firstUrl(text)
                if (url == null) nav.go(Route.Editor(newId(), "share", text = text))
                else
                    app.scope.launch {
                        nav.toast("正在读取网页标题")
                        val note = text.replace(url, "").trim()
                        val clip = runCatching {
                            com.tomato.miaoji.data.Clip.fetch(url)
                        }
                            .onFailure { app.log("剪藏失败：$url ${it.message}") }
                            .getOrNull()
                        if (clip == null) {
                            nav.go(Route.Editor(newId(), "share", text = text))
                            nav.toast("无法读取网页标题，已保存链接")
                        } else
                            nav.go(
                                Route.Editor(
                                    newId(),
                                    "share",
                                    title = clip.title.take(80),
                                    text = clip.toMarkdown(note),
                                )
                            )
                    }
            }
        }
        com.tomato.miaoji.data.ACTION_QUICK -> openQuick()
        Actions.NEW_NOTE -> nav.go(Route.Editor(newId(), "share"))
        Actions.NEW_TODO -> {
            nav.home()
            openTodo()
        }
        Actions.SEARCH -> nav.go(Route.Search())
        Actions.SCAN -> if (nav.current !is Route.Scan) nav.go(Route.Scan(auto = true))
        Actions.DAILY -> com.tomato.miaoji.ui.screens.openDaily(nav)
        Actions.VOICE -> nav.go(Route.Editor(newId(), "voice"))
        Actions.CHECKLIST -> nav.go(Route.Editor(newId(), "share", text = "- [ ] "))
        Intent.ACTION_VIEW -> {
            val kind = intent.getStringExtra("open_kind")
            val id = intent.getStringExtra("open_id")
            if (kind == "note" && id != null && app.store.note(id) != null)
                nav.go(Route.Editor(id, "share"))
        }
    }
}

@OptIn(ExperimentalSharedTransitionApi::class)
@Composable
private fun AppRoot(incoming: androidx.compose.runtime.MutableState<Intent?>) {
    val app = MiaojiApp.instance
    val scope = rememberCoroutineScope()
    val nav = rememberNavigator(scope)
    val holder = rememberSaveableStateHolder()
    val loaded by app.store.loaded.collectAsState()
    val loadFailed by app.store.loadFailed.collectAsState()
    if (!loaded) {
        Surface(Modifier.fillMaxSize()) {
            Box(Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
                if (loadFailed)
                    Column(horizontalAlignment = Alignment.CenterHorizontally) {
                        Text("无法读取本机笔记，请检查存储空间")
                        Button(onClick = { app.store.load() }) { Text("重试") }
                    }
                else BusyBlock()
            }
        }
        return
    }
    var quickTodo by remember { mutableStateOf(false) }
    var quick by remember { mutableStateOf(false) }
    val backProgress = remember { Animatable(0f) }
    val window = rememberWindowClass()
    val reduce by SystemMotion.reduced
    val locked by Session.appLocked
    val pin by Session.pin
    var update by remember { mutableStateOf<com.tomato.miaoji.data.Release?>(null) }
    val ctx = androidx.compose.ui.platform.LocalContext.current
    val activityFinish = {
        (ctx as? android.app.Activity)?.moveTaskToBack(true)
        Unit
    }

    LaunchedEffect(Unit) {
        kotlinx.coroutines.delay(1200)
        update = runCatching { app.updater.check() }.getOrNull()
    }

    // 悬浮快记默认开启，但要系统授权才能显示：只提示一次，告诉用户去哪里开
    LaunchedEffect(locked) {
        if (locked) return@LaunchedEffect
        kotlinx.coroutines.delay(FloatHintDelay)
        val p = app.prefs
        if (
            p.floatHinted ||
                !p.settings.value.floatBall ||
                p.settings.value.tour and com.tomato.miaoji.data.Tour.HOME == 0 ||
                com.tomato.miaoji.quick.FloatBall.canDraw(ctx)
        )
            return@LaunchedEffect
        p.floatHinted = true
        nav.toast("允许喵记显示在其他应用上层，离开喵记也能随手记一笔", "去开启") {
            runCatching {
                ctx.startActivity(com.tomato.miaoji.quick.FloatBall.permissionIntent(ctx))
            }
        }
    }

    LaunchedEffect(incoming.value) {
        val i = incoming.value ?: return@LaunchedEffect
        incoming.value = null
        // 从悬浮球、快捷方式进来的新动作：先收起上次没关的速记弹窗，免得盖住新页面
        if (i.action != Intent.ACTION_MAIN && i.action != Intent.ACTION_VIEW) {
            quickTodo = false
            quick = false
        }
        routeFor(i, nav, openTodo = { quickTodo = true }, openQuick = { quick = true })
    }

    PredictiveBackHandler(enabled = nav.stack.size > 1 && !locked && pin == null) { events ->
        try {
            events.collect { backProgress.snapTo(it.progress) }
            nav.back()
            backProgress.snapTo(0f)
        } catch (e: CancellationException) {
            backProgress.animateTo(0f, Motion.fastSpatial())
            throw e
        }
    }

    val hostView = androidx.compose.ui.platform.LocalView.current
    com.tomato.miaoji.ui.kit.Haptics.enabled = app.prefs.settings.collectAsState().value.haptics
    val gated = remember(hostView) { com.tomato.miaoji.ui.kit.GatedHaptics(hostView) }
    nav.buzz =
        remember(hostView) {
            { k: com.tomato.miaoji.ui.kit.Buzz ->
                com.tomato.miaoji.ui.kit.Haptics.play(hostView, k)
            }
        }
    val appSettings by app.prefs.settings.collectAsState()
    CompositionLocalProvider(
        LocalNav provides nav,
        LocalWindowClass provides window,
        LocalReduceMotion provides reduce,
        androidx.compose.ui.platform.LocalHapticFeedback provides gated,
        com.tomato.miaoji.ui.kit.LocalBackdrop provides (appSettings.wallpaper != 0L),
    ) {
        Surface(
            color = MaterialTheme.colorScheme.surface,
            contentColor = MaterialTheme.colorScheme.onSurface,
            modifier = Modifier.semantics { testTagsAsResourceId = true },
        ) {
            Box(Modifier.fillMaxSize()) {
                com.tomato.miaoji.ui.kit.WallpaperLayer(appSettings)
                // 宽屏（≥840dp）左侧常驻笔记列表，右侧显示其余页面；窄屏为单栏堆栈
                val home = remember {
                    androidx.compose.runtime.movableContentOf {
                        holder.SaveableStateProvider(Route.Home.toString()) { HomeScreen() }
                    }
                }
                val stackView: @Composable (Modifier, Boolean) -> Unit = { mod, pane ->
                    SharedTransitionLayout(mod) {
                        AnimatedContent(
                            targetState = nav.current,
                            contentKey = { r ->
                                if (r is Route.Editor) "editor-${r.id}" else r::class.simpleName
                            },
                            transitionSpec = {
                                val editor =
                                    targetState is Route.Editor || initialState is Route.Editor
                                val search =
                                    targetState is Route.Search || initialState is Route.Search
                                when {
                                    reduce -> EnterTransition.None.togetherWith(ExitTransition.None)
                                    editor || search || pane ->
                                        fadeIn(Motion.enter(300))
                                            .togetherWith(fadeOut(Motion.exit(150)))
                                    nav.forward.value ->
                                        (slideInHorizontally(Motion.offsetSpatial) { it / 4 } +
                                                fadeIn(Motion.defaultEffects()))
                                            .togetherWith(
                                                slideOutHorizontally(Motion.offsetSpatial) {
                                                    -it / 8
                                                } +
                                                    fadeOut(Motion.fastEffects()) +
                                                    scaleOut(Motion.defaultSpatial(), 0.96f)
                                            )
                                    else ->
                                        (slideInHorizontally(Motion.offsetSpatial) { -it / 8 } +
                                                fadeIn(Motion.defaultEffects()) +
                                                scaleIn(Motion.defaultSpatial(), 0.96f))
                                            .togetherWith(
                                                slideOutHorizontally(Motion.offsetSpatial) {
                                                    it / 4
                                                } + fadeOut(Motion.fastEffects())
                                            )
                                }.apply { targetContentZIndex = nav.stack.size.toFloat() }
                            },
                            label = "nav",
                        ) { route ->
                            if (route == Route.Home && pane) {
                                PanePlaceholder()
                                return@AnimatedContent
                            }
                            val top = route == nav.current && nav.stack.size > 1
                            CompositionLocalProvider(
                                LocalSharedScope provides this@SharedTransitionLayout,
                                LocalAnimScope provides this,
                            ) {
                                Box(
                                    Modifier.fillMaxSize().graphicsLayer {
                                        if (top && backProgress.value > 0f) {
                                            val p =
                                                Easing.emphasizedDecelerate.transform(
                                                    backProgress.value
                                                )
                                            scaleX = 1f - 0.08f * p
                                            scaleY = scaleX
                                            translationX = 24.dp.toPx() * p
                                            shape = RoundedCornerShape(Radius.xxl * p)
                                            clip = true
                                        }
                                    }
                                ) {
                                    if (route == Route.Home) {
                                        home()
                                        return@Box
                                    }
                                    val pageKey =
                                        if (route is Route.Editor) "editor-${route.id}"
                                        else route.toString()
                                    DisposableEffect(pageKey) {
                                        onDispose {
                                            if (route !in nav.stack) holder.removeState(pageKey)
                                        }
                                    }
                                    holder.SaveableStateProvider(pageKey) {
                                        val backdrop =
                                            appSettings.wallpaper != 0L &&
                                                (!appSettings.wallHomeOnly || route == Route.Home)
                                        CompositionLocalProvider(
                                            com.tomato.miaoji.ui.kit.LocalBackdrop provides backdrop
                                        ) {
                                            Screen(route)
                                        }
                                    }
                                }
                            }
                        }
                    }
                }
                // 旋转改变分栏时保留同一个详情容器，输入框和弹窗不随布局分支重建。
                Row(Modifier.fillMaxSize()) {
                    if (window.twoPane) {
                        Box(Modifier.weight(0.42f).fillMaxHeight()) { home() }
                        VerticalDivider(color = MaterialTheme.colorScheme.outlineVariant)
                    }
                    stackView(Modifier.weight(0.58f).fillMaxHeight(), window.twoPane)
                }

                SnackbarHost(
                    nav.snack,
                    Modifier.align(Alignment.BottomCenter)
                        .windowInsetsPadding(WindowInsets.navigationBars)
                        .imePadding()
                        .padding(bottom = 96.dp, start = Space.l, end = Space.l),
                ) {
                    Snackbar(
                        it,
                        shape = RoundedCornerShape(Radius.l),
                        containerColor = MaterialTheme.colorScheme.inverseSurface,
                    )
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
        if (locked) FullscreenLayer(onBack = { activityFinish() }) { AppLockScreen() }
        update?.takeIf { !locked }?.let { r -> UpdateDialog(r, onDismiss = { update = null }) }
        if (quickTodo) TodoSheet(initial = null, onDismiss = { quickTodo = false })
        if (quick) com.tomato.miaoji.ui.screens.QuickCaptureSheet(onDismiss = { quick = false })
    }
}

// 启动后多久提示开启悬浮快记，避开更新弹窗和新手引导的第一眼
private const val FloatHintDelay = 4000L

@Composable
private fun PanePlaceholder() {
    com.tomato.miaoji.ui.kit.EmptyState(
        androidx.compose.material.icons.Icons.Rounded.EditNote,
        "选择一条笔记",
        Modifier.fillMaxSize().windowInsetsPadding(WindowInsets.statusBars).padding(top = Space.x7),
    )
}

@Composable
internal fun Screen(route: Route) {
    val id =
        when (route) {
            is Route.Editor -> route.id
            is Route.Revisions -> route.id
            else -> null
        }
    if (id != null && !Session.secretUnlocked.value) {
        val app = MiaojiApp.instance
        val secret =
            remember(id) { app.store.note(id)?.secret ?: (route as? Route.Editor)?.secret == true }
        if (secret) {
            val activity =
                androidx.compose.ui.platform.LocalContext.current as? android.app.Activity
            val nav = LocalNav.current
            Box(Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
                Column(horizontalAlignment = Alignment.CenterHorizontally) {
                    Button(onClick = { Session.unlockSecret(activity) {} }) { Text("解锁私密笔记") }
                    androidx.compose.material3.TextButton(onClick = { nav.back() }) { Text("返回") }
                }
            }
            return
        }
    }
    when (route) {
        Route.Home -> HomeScreen()
        is Route.Editor -> EditorScreen(route)
        is Route.Search -> SearchScreen(route.query)
        Route.Stats -> StatsScreen()
        Route.Folders -> FoldersScreen()
        Route.Trash -> TrashScreen()
        Route.Settings -> SettingsScreen()
        is Route.Auth -> AuthScreen(route.mode)
        Route.Profile -> ProfileScreen()
        Route.Shares -> com.tomato.miaoji.ui.screens.SharesScreen()
        Route.Developer -> DeveloperScreen()
        Route.History -> HistoryScreen()
        is Route.Logs -> LogScreen(route.crash)
        is Route.Revisions -> com.tomato.miaoji.ui.screens.RevisionsScreen(route.id)
        Route.Calendar -> com.tomato.miaoji.ui.screens.CalendarScreen()
        Route.Tags -> com.tomato.miaoji.ui.screens.TagsScreen()
        Route.Attachments -> com.tomato.miaoji.ui.screens.AttachmentsScreen()
        Route.DevOptions -> com.tomato.miaoji.ui.screens.DevOptionsScreen()
        Route.Data -> com.tomato.miaoji.ui.screens.DataScreen()
        is Route.Scan -> com.tomato.miaoji.ui.screens.ScanScreen(route)
    }
}
