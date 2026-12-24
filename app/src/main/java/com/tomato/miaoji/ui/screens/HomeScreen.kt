@file:OptIn(androidx.compose.material3.ExperimentalMaterial3ExpressiveApi::class)

package com.tomato.miaoji.ui.screens

import androidx.compose.material3.Surface
import com.tomato.miaoji.ui.kit.pressScale
import androidx.compose.runtime.derivedStateOf
import androidx.compose.foundation.layout.heightIn
import androidx.compose.ui.zIndex
import androidx.compose.material.icons.rounded.ArrowUpward
import android.app.Activity
import androidx.activity.compose.BackHandler
import androidx.compose.animation.*
import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.animate
import androidx.compose.animation.core.animateDpAsState
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.detectHorizontalDragGestures
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.interaction.collectIsDraggedAsState
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyListState
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.lazy.staggeredgrid.LazyVerticalStaggeredGrid
import androidx.compose.foundation.lazy.staggeredgrid.StaggeredGridCells
import androidx.compose.foundation.lazy.staggeredgrid.StaggeredGridItemSpan
import androidx.compose.foundation.lazy.staggeredgrid.items
import androidx.compose.foundation.lazy.staggeredgrid.itemsIndexed
import androidx.compose.foundation.lazy.staggeredgrid.rememberLazyStaggeredGridState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.CallMerge
import androidx.compose.material.icons.automirrored.rounded.DriveFileMove
import androidx.compose.material.icons.rounded.*
import androidx.compose.material3.*
import androidx.compose.material3.FloatingActionButton
import androidx.compose.material3.pulltorefresh.PullToRefreshBox
import androidx.compose.material3.pulltorefresh.PullToRefreshDefaults
import androidx.compose.runtime.*
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.isSpecified
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.luminance
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.input.nestedscroll.NestedScrollConnection
import androidx.compose.ui.input.nestedscroll.NestedScrollSource
import androidx.compose.ui.input.nestedscroll.nestedScroll
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.boundsInRoot
import androidx.compose.ui.layout.layout
import androidx.compose.ui.layout.onGloballyPositioned
import androidx.compose.ui.layout.onSizeChanged
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.selected
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.Velocity
import androidx.compose.ui.unit.dp
import com.tomato.miaoji.MiaojiApp
import com.tomato.miaoji.data.HomeCard
import com.tomato.miaoji.data.Markdown
import com.tomato.miaoji.data.Merge
import com.tomato.miaoji.data.Note
import com.tomato.miaoji.data.OnThisDay
import com.tomato.miaoji.data.Query
import com.tomato.miaoji.data.SmartFolder
import com.tomato.miaoji.data.SortMode
import com.tomato.miaoji.data.Stats
import com.tomato.miaoji.data.Templates
import com.tomato.miaoji.data.Tour
import com.tomato.miaoji.data.dailyNote
import com.tomato.miaoji.data.newId
import com.tomato.miaoji.ui.LocalNav
import com.tomato.miaoji.ui.LocalReduceMotion
import com.tomato.miaoji.ui.Route
import com.tomato.miaoji.ui.Session
import com.tomato.miaoji.ui.kit.*
import com.tomato.miaoji.ui.kit.Buzz
import com.tomato.miaoji.ui.kit.IconButton
import com.tomato.miaoji.ui.kit.TextButton
import com.tomato.miaoji.ui.kit.coachTarget
import com.tomato.miaoji.ui.kit.tapped
import com.tomato.miaoji.ui.theme.*
import kotlin.math.roundToInt
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.drop
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.launch

const val FILTER_ALL = "all"
const val FILTER_STAR = "star"
const val FILTER_SECRET = "secret"

const val SMART = "smart:"

private val homeRise = RiseMemory()

fun visibleNotes(
    all: List<Note>,
    filter: String,
    sort: SortMode,
    smart: List<SmartFolder> = emptyList(),
    folderName: (String?) -> String? = { null },
): List<Note> {
    val query =
        if (filter.startsWith(SMART))
            smart.firstOrNull { SMART + it.id == filter }?.let { Query.parse(it.query) }
        else null
    val base =
        all.filter { it.trashedAt == 0L }
            .filter {
                when {
                    filter == FILTER_ALL -> !it.secret
                    filter == FILTER_STAR -> it.starred && !it.secret
                    filter == FILTER_SECRET -> it.secret
                    query != null -> !it.secret && query.matches(it, folderName)
                    else -> it.folderId == filter && !it.secret
                }
            }
    val sorted =
        when (sort) {
            SortMode.Updated -> base.sortedByDescending { it.updated }
            SortMode.Created -> base.sortedByDescending { it.created }
            SortMode.Title -> base.sortedBy { it.title.ifBlank { it.plain }.lowercase() }
        }
    return sorted.sortedByDescending { it.pinned }
}

// 今日日记：同一天只建一条，已存在则直接打开
fun openDaily(nav: com.tomato.miaoji.ui.Navigator) {
    val app = MiaojiApp.instance
    val title = Templates.dailyTitle
    val today = Stats.dayKey(System.currentTimeMillis())
    if (!app.store.loaded.value) {
        nav.toast("正在读取日记，请稍后再试")
        return
    }
    val hit = dailyNote(app.store.notes.value, app.prefs.dailyId, title, today)
    val id = hit?.id ?: newId()
    app.prefs.dailyId = id
    if (hit != null) nav.go(Route.Editor(id, "daily"))
    else
        nav.go(
            Route.Editor(
                id,
                "daily",
                title = title,
                text = app.prefs.settings.value.diaryStyle.body(),
            )
        )
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun HomeScreen() {
    val app = MiaojiApp.instance
    val nav = LocalNav.current
    val activity = LocalContext.current as? Activity
    val density = LocalDensity.current
    val notes by app.store.notes.collectAsState()
    val folders by app.store.folders.collectAsState()
    val todos by app.store.todos.collectAsState()
    val settings by app.prefs.settings.collectAsState()
    val user by app.account.user.collectAsState()
    val avatar by app.account.avatar.collectAsState()
    val sync by app.sync.state.collectAsState()
    val unlocked by Session.secretUnlocked

    var tab by rememberSaveable { mutableIntStateOf(0) }
    // 喵见模式：首页切换为社区内容，顶栏和浮动工具栏随之变形
    var feed by rememberSaveable { mutableStateOf(false) }
    // 喵见三个分区（最新、关注、话题）在同一页里切换，不再左右滑动翻页
    var feedTab by rememberSaveable { mutableIntStateOf(0) }
    val feedScroll = remember { com.tomato.miaoji.ui.screens.feed.FeedScroll() }
    // 已分享的笔记：有仍有效的分享链接，或已经发到喵见
    val shareLinks by app.shares.links.collectAsState()
    val publishedNotes by app.feed.published.collectAsState()
    val sharedIds =
        remember(shareLinks, publishedNotes) {
            val now = System.currentTimeMillis() / 1000
            shareLinks.filter { !it.gone && (it.expires == 0L || it.expires > now) }.map { it.noteId }.toSet() +
                publishedNotes.keys
        }
    var pickNote by remember { mutableStateOf(false) }
    var publishNote by remember { mutableStateOf<List<com.tomato.miaoji.data.Note>?>(null) }
    var filter by rememberSaveable { mutableStateOf(FILTER_ALL) }
    var selection by remember { mutableStateOf(setOf<String>()) }
    var shareSheet by remember { mutableStateOf<List<Note>?>(null) }
    var confirmDelete by remember { mutableStateOf(false) }
    var moveMenu by remember { mutableStateOf(false) }
    var sortMenu by rememberSaveable { mutableStateOf(false) }
    var cardsSheet by rememberSaveable { mutableStateOf(false) }
    var addTodo by remember { mutableStateOf(false) }
    var dial by remember { mutableStateOf(false) }
    var shuffle by rememberSaveable { mutableIntStateOf(0) }
    var confirmMerge by remember { mutableStateOf(false) }
    var removeSmart by remember { mutableStateOf<SmartFolder?>(null) }
    val smart by app.prefs.smart.collectAsState()
    val wordsToday by app.prefs.wordsToday.collectAsState()

    if (
        filter != FILTER_ALL &&
            filter != FILTER_STAR &&
            filter != FILTER_SECRET &&
            folders.none { it.id == filter } &&
            smart.none { SMART + it.id == filter }
    )
        filter = FILTER_ALL
    if (filter == FILTER_SECRET && !unlocked) filter = FILTER_ALL

    val folderName: (String?) -> String? = { id -> folders.firstOrNull { it.id == id }?.name }
    val shown =
        remember(notes, filter, settings.sort, smart, folders) {
            visibleNotes(notes, filter, settings.sort, smart, folderName)
        }
    val day by app.prefs.today.collectAsState()
    val onThisDay = remember(notes, day) { OnThisDay.find(notes).firstOrNull() }
    val insight = remember(notes, day) { Stats.compute(notes, app.prefs.activity()) }
    val old =
        remember(notes, day) {
            val cutoff = System.currentTimeMillis() - 3 * 86_400_000L
            notes.filter { it.trashedAt == 0L && !it.secret && !it.isEmpty && it.updated < cutoff }
        }
    val recall =
        if (old.isEmpty()) null else old[((day.hashCode() + shuffle) and Int.MAX_VALUE) % old.size]
    val daily =
        remember(notes, day) { dailyNote(notes, app.prefs.dailyId, Templates.dailyTitle, day) }
    val cards =
        remember(settings.cardOrder, settings.hiddenCards, onThisDay != null) {
            HomeCard.ordered(settings.cardOrder).filter {
                it.name !in settings.hiddenCards &&
                    (it != HomeCard.Anniversary || onThisDay != null)
            }
        }
    val strip = key(settings.cardOrder, settings.hiddenCards) { rememberLazyListState() }
    val filtersState = rememberLazyListState()
    val reduce = LocalReduceMotion.current
    val selecting = selection.isNotEmpty()
    val gridState = rememberLazyStaggeredGridState()
    val todoState = androidx.compose.foundation.lazy.rememberLazyListState()
    val pager = androidx.compose.foundation.pager.rememberPagerState(initialPage = tab) { 2 }
    val scope = rememberCoroutineScope()
    val buzz = rememberBuzz()
    val page by remember { derivedStateOf { pager.targetPage } }
    fun goTab(t: Int) {
        scope.launch { pager.animateScrollToPage(t, animationSpec = Motion.defaultSpatial()) }
    }
    LaunchedEffect(pager) {
        snapshotFlow { pager.settledPage }
            .collect { p ->
                if (p != tab) {
                    tab = p
                    selection = emptySet()
                    dial = false
                }
            }
    }
    // 手指拖动翻页越过中线时轻震一次，程序翻页不震
    val pageDragged by pager.interactionSource.collectIsDraggedAsState()
    LaunchedEffect(pager) {
        snapshotFlow { pager.currentPage }.collect { if (pageDragged) buzz(Buzz.Threshold) }
    }

    // 下滑隐藏底栏，上滑立即回来
    var dockHide by remember { mutableFloatStateOf(0f) }
    val dockMax = with(density) { 140.dp.toPx() }
    // 回到顶部按钮的意图：往回划过一小段就亮出，之后只有继续往下划过一大段才收起，
    // 不再跟着底栏的每一下抖动出现消失（以前划两下就没了）
    var toTopWanted by remember { mutableStateOf(false) }
    val revealPx = with(density) { ToTopRevealDp.toPx() }
    val dismissPx = with(density) { ToTopDismissDp.toPx() }
    val hideDock =
        remember(dockMax, revealPx, dismissPx) {
            object : NestedScrollConnection {
                var up = 0f
                var down = 0f
                override fun onPreScroll(available: Offset, source: NestedScrollSource): Offset {
                    if (kotlin.math.abs(available.y) > kotlin.math.abs(available.x)) {
                        dockHide = (dockHide - available.y).coerceIn(0f, dockMax)
                        if (available.y > 0f) {
                            up += available.y
                            down = 0f
                            if (up > revealPx) toTopWanted = true
                        } else if (available.y < 0f) {
                            down -= available.y
                            up = 0f
                            if (down > dismissPx) toTopWanted = false
                        }
                    }
                    return Offset.Zero
                }
            }
        }
    LaunchedEffect(page) {
        animate(dockHide, 0f, animationSpec = Motion.defaultSpatial()) { v, _ -> dockHide = v }
    }
    val listScrolling = gridState.isScrollInProgress || todoState.isScrollInProgress
    LaunchedEffect(listScrolling) {
        if (!listScrolling) {
            val back = if (page == 0) gridState.canScrollBackward else todoState.canScrollBackward
            val target = if (dockHide > dockMax / 2 && back) dockMax else 0f
            animate(dockHide, target, animationSpec = Motion.defaultSpatial()) { v, _ ->
                dockHide = v
            }
        }
    }

    LaunchedEffect(feed) {
        animate(dockHide, 0f, animationSpec = Motion.defaultSpatial()) { v, _ -> dockHide = v }
        if (feed) runCatching { app.feed.refreshUnread() }
    }
    fun goFeedTab(t: Int) {
        feedTab = t
    }

    // 只在首页位于最上层时接管返回：打开详情等页面后，首页在换页转场里还会保留一段时间（喵见卡片变换要留到详情长满），
    // 这时它的返回处理若仍生效，会抢走详情页的返回手势——第一次返回看似没反应（其实把首页切回了笔记），第二次才退出详情
    val onTop = nav.stack.size == 1
    BackHandler(onTop && feed && !selecting && !dial) {
        if (feedTab != 0) goFeedTab(0) else feed = false
    }
    BackHandler(onTop && !feed && (selecting || dial || page == 1)) {
        when {
            dial -> dial = false
            selecting -> selection = emptySet()
            else -> goTab(0)
        }
    }

    fun newNote(text: String = "", origin: String = "fab") {
        val folder = filter.takeIf {
            it != FILTER_ALL && it != FILTER_STAR && it != FILTER_SECRET && !it.startsWith(SMART)
        }
        nav.go(
            Route.Editor(
                id = newId(),
                origin = origin,
                folder = folder ?: "",
                secret = filter == FILTER_SECRET,
                text = text,
            )
        )
    }

    // 顶栏固定在翻页之上，随当前页滚动收起；两页之间按翻页进度插值
    // 搜索返回的第一帧就使用原来的顶栏高度，避免共享边界先落到估算位置。
    var headerPx by rememberSaveable(density.density, density.fontScale) { mutableIntStateOf(0) }
    // 顶栏测量前先按常规高度占位，避免列表锚定到第二项导致顶栏被推出屏幕
    val headerDp =
        if (headerPx == 0) 132.dp + with(density) { WindowInsets.statusBars.getTop(this).toDp() }
        else with(density) { headerPx.toDp() }
    // 喵见当前分区列表把顶栏推上去的距离，算法与笔记页相同
    fun feedCollapsed(): Float {
        val index = feedScroll.index()
        return if (index > 0) headerPx.toFloat()
        else feedScroll.offset().toFloat().coerceAtMost(headerPx.toFloat())
    }
    fun collapsed(p: Int): Float {
        val index = if (p == 0) gridState.firstVisibleItemIndex else todoState.firstVisibleItemIndex
        val offset =
            if (p == 0) gridState.firstVisibleItemScrollOffset
            else todoState.firstVisibleItemScrollOffset
        return if (index > 0) headerPx.toFloat()
        else offset.toFloat().coerceAtMost(headerPx.toFloat())
    }
    var shortScreen by remember { mutableStateOf(false) }

    val guiding = settings.tour and Tour.HOME == 0 && !selecting && !feed && nav.current == Route.Home
    val coach = if (guiding) remember { CoachState() } else null
    LaunchedEffect(guiding) {
        if (guiding) {
            pager.scrollToPage(0)
            gridState.scrollToItem(0)
            dockHide = 0f
        }
    }
    var fabCenter by remember { mutableStateOf(Offset.Unspecified) }
    var rootOrigin by remember { mutableStateOf(Offset.Zero) }
    Box(
        Modifier.fillMaxSize()
            .background(com.tomato.miaoji.ui.kit.pageColor())
            .onGloballyPositioned { rootOrigin = it.boundsInRoot().topLeft }
    ) {
        val pull = androidx.compose.material3.pulltorefresh.rememberPullToRefreshState()
        // 下拉越过刷新阈值时震一次
        LaunchedEffect(pull) {
            snapshotFlow { pull.distanceFraction >= 1f }
                .distinctUntilChanged()
                .drop(1)
                .collect { over ->
                    if (over && !app.sync.state.value.running) buzz(Buzz.Threshold)
                }
        }
        // 喵记与喵见两套内容：切换时旧内容缩小下沉淡出，新内容从稍小的尺寸弹起，像同一张纸翻了个面
        AnimatedContent(
            feed,
            modifier = Modifier.fillMaxSize(),
            transitionSpec = {
                if (reduce) EnterTransition.None togetherWith ExitTransition.None
                else
                    (fadeIn(Motion.defaultEffects()) +
                            androidx.compose.animation.scaleIn(Motion.defaultSpatial(), initialScale = 0.92f) +
                            slideInVertically(Motion.defaultSpatial()) { it / 14 })
                        .togetherWith(
                            fadeOut(Motion.fastEffects()) +
                                androidx.compose.animation.scaleOut(Motion.fastSpatial(), targetScale = 0.96f)
                        )
            },
            label = "space",
        ) { inFeed ->
        if (inFeed)
            BoxWithConstraints(Modifier.fillMaxSize().nestedScroll(hideDock)) {
                com.tomato.miaoji.ui.screens.feed.FeedPages(feedTab, headerDp, maxWidth >= 600.dp, onTab = { goFeedTab(it) }, scroll = feedScroll)
            }
        else
            PullToRefreshBox(
                isRefreshing = sync.running,
                state = pull,
                onRefresh = { if (user != null) app.sync.now() else nav.go(Route.Auth()) },
                modifier = Modifier.fillMaxSize().nestedScroll(hideDock),
                indicator = {
                    // Standalone 样式：去掉圆形底座与投影，只留会变形的加载形状
                    PullToRefreshDefaults.LoadingIndicator(
                        state = pull,
                        isRefreshing = sync.running,
                        modifier = Modifier.align(Alignment.TopCenter).padding(top = headerDp),
                        containerColor = androidx.compose.ui.graphics.Color.Transparent,
                        elevation = 0.dp,
                    )
                },
            ) {
                BoxWithConstraints(Modifier.fillMaxSize()) {
                    val wide = maxWidth >= 600.dp
                    val short = maxHeight < 520.dp
                    SideEffect { shortScreen = short }
                    val cell =
                        if (settings.grid) StaggeredGridCells.Adaptive(if (wide) 220.dp else 156.dp)
                        else StaggeredGridCells.Adaptive(if (wide) 420.dp else 600.dp)
                    androidx.compose.foundation.pager.HorizontalPager(
                        pager,
                        Modifier.fillMaxSize(),
                        beyondViewportPageCount = 1,
                        userScrollEnabled = !selecting && !dial,
                        key = { it },
                    ) { p ->
                        // 翻页时离场页轻微缩小变淡，表达前后层级
                        val pageMod =
                            Modifier.fillMaxSize()
                                .then(
                                    if (short)
                                        Modifier.windowInsetsPadding(WindowInsets.navigationBars)
                                            .padding(bottom = Dim.fab + Space.l)
                                    else Modifier
                                )
                                .graphicsLayer {
                                    val a =
                                        kotlin.math
                                            .abs(
                                                (pager.currentPage - p) +
                                                    pager.currentPageOffsetFraction
                                            )
                                            .coerceIn(0f, 1f)
                                    alpha = 1f - 0.4f * a
                                    val sc = 1f - 0.05f * a
                                    scaleX = sc
                                    scaleY = sc
                                    clip = true
                                }
                        if (p == 0)
                            CompositionLocalProvider(LocalRiseMemory provides homeRise) {
                                LazyVerticalStaggeredGrid(
                                    columns = cell,
                                    state = gridState,
                                    modifier = pageMod,
                                    contentPadding =
                                        PaddingValues(
                                            start = Space.l,
                                            end = Space.l,
                                            bottom = if (short) Space.l else Space.dockClear + Space.l,
                                        ),
                                    verticalItemSpacing = if (short) Space.s else Space.m,
                                    horizontalArrangement = Arrangement.spacedBy(Space.m),
                                ) {
                                    item(
                                        key = "top",
                                        span = StaggeredGridItemSpan.FullLine,
                                        contentType = "top",
                                    ) {
                                        Spacer(Modifier.height(headerDp))
                                    }
                                    if (cards.isNotEmpty())
                                        item(
                                            key = "today",
                                            span = StaggeredGridItemSpan.FullLine,
                                            contentType = "today",
                                        ) {
                                            TodayStrip(
                                                cards,
                                                strip,
                                                coach,
                                                short,
                                                insight.streak,
                                                recall,
                                                wordsToday,
                                                settings.dailyGoal,
                                                onThisDay,
                                                daily != null,
                                                onDaily = { openDaily(nav) },
                                                onStats = { nav.go(Route.Stats) },
                                                onRecall = { n ->
                                                    nav.go(Route.Editor(n.id, "note-${n.id}"))
                                                },
                                                onShuffle = if (old.size > 1) ({ shuffle++ }) else null,
                                                onCalendar = { nav.go(Route.Calendar) },
                                            )
                                        }
                                    item(
                                        key = "tools",
                                        span = StaggeredGridItemSpan.FullLine,
                                        contentType = "tools",
                                    ) {
                                        val search: @Composable (Modifier) -> Unit = { mod ->
                                            SearchPill(mod.coachTarget(coach, "search")) {
                                                nav.go(Route.Search())
                                            }
                                        }
                                        val filters: @Composable (Modifier) -> Unit = { mod ->
                                            FilterRow(
                                                modifier = mod,
                                                state = filtersState,
                                                coach = coach,
                                                filter = filter,
                                                folders =
                                                    smart.map { SMART + it.id to it.name } +
                                                        folders.map { it.id to it.name },
                                                smartIds = smart.map { SMART + it.id }.toSet(),
                                                onLongPick = { id ->
                                                    smart
                                                        .firstOrNull { SMART + it.id == id }
                                                        ?.let { removeSmart = it }
                                                },
                                                counts =
                                                    remember(notes) {
                                                        notes
                                                            .filter { it.trashedAt == 0L && !it.secret }
                                                            .groupingBy { it.folderId ?: "" }
                                                            .eachCount()
                                                    },
                                                allCount =
                                                    remember(notes) {
                                                        notes.count { it.trashedAt == 0L && !it.secret }
                                                    },
                                                onPick = { f ->
                                                    if (f == FILTER_SECRET)
                                                        Session.unlockSecret(activity) {
                                                            filter = FILTER_SECRET
                                                        }
                                                    else filter = f
                                                },
                                                onManage = { nav.go(Route.Folders) },
                                                onSort = { sortMenu = true },
                                            ) {
                                                SortMenu(
                                                    sortMenu,
                                                    settings.sort,
                                                    settings.grid,
                                                    onDismiss = { sortMenu = false },
                                                    onCards = { cardsSheet = true },
                                                    onTags = { nav.go(Route.Tags) },
                                                    onSort = { s ->
                                                        app.prefs.update { it.copy(sort = s) }
                                                    },
                                                    onGrid = { g ->
                                                        homeRise.seen.addAll(shown.map { it.id })
                                                        app.prefs.update { it.copy(grid = g) }
                                                    },
                                                )
                                            }
                                        }
                                        if (short && wide) {
                                            Row(
                                                Modifier.fillMaxWidth(),
                                                verticalAlignment = Alignment.CenterVertically,
                                                horizontalArrangement = Arrangement.spacedBy(Space.m),
                                            ) {
                                                search(Modifier.weight(0.43f))
                                                filters(Modifier.weight(0.57f))
                                            }
                                        } else
                                            Column(
                                                verticalArrangement =
                                                    Arrangement.spacedBy(
                                                        if (short) Space.s else Space.m
                                                    )
                                            ) {
                                                search(Modifier)
                                                filters(Modifier)
                                            }
                                    }
                                    if (shown.isEmpty())
                                        item(
                                            key = "empty",
                                            span = StaggeredGridItemSpan.FullLine,
                                            contentType = "empty",
                                        ) {
                                            when (filter) {
                                                FILTER_ALL ->
                                                    EmptyState(
                                                        Icons.Rounded.EditNote,
                                                        "还没有笔记",
                                                        replay = filter,
                                                        compact = shortScreen,
                                                    )
                                                FILTER_STAR ->
                                                    EmptyState(
                                                        Icons.Rounded.Star,
                                                        "没有收藏的笔记",
                                                        replay = filter,
                                                        compact = shortScreen,
                                                    )
                                                FILTER_SECRET ->
                                                    EmptyState(
                                                        Icons.Rounded.Lock,
                                                        "没有私密笔记",
                                                        replay = filter,
                                                        compact = shortScreen,
                                                    )
                                                else ->
                                                    if (filter.startsWith(SMART))
                                                        EmptyState(
                                                            Icons.Rounded.AutoAwesome,
                                                            "没有符合条件的笔记",
                                                            replay = filter,
                                                            compact = shortScreen,
                                                        )
                                                    else
                                                        EmptyState(
                                                            Icons.Rounded.FolderOpen,
                                                            "这个文件夹是空的",
                                                            replay = filter,
                                                            compact = shortScreen,
                                                        )
                                            }
                                        }
                                    itemsIndexed(
                                        shown,
                                        key = { _, n -> n.id },
                                        contentType = { _, _ -> "note" },
                                    ) { index, n ->
                                        val selected = n.id in selection
                                        Box(
                                            Modifier.animateItem(
                                                    fadeInSpec = null,
                                                    fadeOutSpec = null,
                                                    placementSpec = Motion.offsetSpatial,
                                                )
                                                .rise(index, n.id)
                                        ) {
                                            NoteCard(
                                                note = n,
                                                compact = settings.grid,
                                                selected = selected,
                                                showImages = settings.showPreviewImages,
                                                reveal = filter == FILTER_SECRET,
                                                shared = n.id in sharedIds,
                                                onClick = {
                                                    if (selecting) {
                                                        buzz(if (selected) Buzz.Off else Buzz.On)
                                                        selection =
                                                            if (selected) selection - n.id
                                                            else selection + n.id
                                                    } else nav.go(Route.Editor(n.id, "note-${n.id}"))
                                                },
                                                onLongClick = {
                                                    buzz(Buzz.Select)
                                                    selection =
                                                        if (selected) selection - n.id
                                                        else selection + n.id
                                                },
                                            )
                                        }
                                    }
                                }
                            }
                        else
                            TodoPage(
                                todos = todos,
                                state = todoState,
                                top = headerDp,
                                wide = wide,
                                modifier = pageMod,
                            )
                    }
                }
            }
        }

        // 状态栏遮罩：内容滚到顶栏下方时渐显，避免文字与状态栏重叠
        val backdrop = com.tomato.miaoji.ui.kit.LocalBackdrop.current
        // 有背景图时喵见与笔记页一样：顶栏透明露出背景图，内容滚到顶栏下方才在状态栏处渐显玻璃
        val covered by remember(backdrop) {
            derivedStateOf {
                (feed && !backdrop) ||
                    (headerPx > 0 && (if (feed) feedCollapsed() else collapsed(page)) >= headerPx * 0.6f)
            }
        }
        val shade by
            animateFloatAsState(if (covered) 1f else 0f, Motion.defaultEffects(), label = "shade")
        val shadeColor = MaterialTheme.colorScheme.surface
        // 有背景图时状态栏底用“玻璃”：重绘背后的背景图再模糊、压一层半透明底色，不再是一整条纯色
        val headerGlass by animateFloatAsState(if (feed && !backdrop) 1f else 0f, Motion.defaultEffects(), label = "headerGlass")
        val statusInsets = WindowInsets.statusBars
        if (backdrop)
            com.tomato.miaoji.ui.kit.BarGlass(
                progress = { maxOf(shade, headerGlass) },
                modifier =
                    Modifier.fillMaxWidth().layout { m, c ->
                        // 玻璃固定在屏幕顶端，高度跟着顶栏收起而变矮，背景图不随顶栏一起移动
                        val status = statusInsets.getTop(this)
                        val shift =
                            if (feed) feedCollapsed()
                            else collapsed(pager.currentPage)
                        val full = if (headerGlass > 0f) (headerPx - shift).toInt() else 0
                        val h = maxOf(status, (full * headerGlass).toInt()).coerceAtLeast(0)
                        val pl = m.measure(c.copy(minHeight = h, maxHeight = h))
                        layout(pl.width, h) { pl.place(0, 0) }
                    },
            )
        else
            Box(
                Modifier.fillMaxWidth()
                    .windowInsetsTopHeight(WindowInsets.statusBars)
                    .graphicsLayer { alpha = shade }
                    .background(shadeColor)
            )

        val headerBg by
            androidx.compose.animation.animateColorAsState(
                if (feed && !backdrop) shadeColor else shadeColor.copy(alpha = 0f),
                Motion.defaultEffects(),
                label = "headerBg",
            )
        // 底色放进图层里，跟随顶栏一起上移淡出；放在图层外会留在原地，喵见滚动时顶部空出一大块并盖住下拉加载指示器
        Box(
            Modifier.fillMaxWidth()
                .onSizeChanged { headerPx = it.height }
                .graphicsLayer {
                    val f = pager.currentPageOffsetFraction
                    val cur = pager.currentPage
                    val next = (cur + if (f >= 0f) 1 else -1).coerceIn(0, 1)
                    val shift =
                        if (feed) feedCollapsed()
                        else collapsed(cur) + (collapsed(next) - collapsed(cur)) * kotlin.math.abs(f)
                    translationY = -shift
                    alpha = 1f - (shift / headerPx.coerceAtLeast(1)) * 0.9f
                }
                .background(headerBg)
                .padding(horizontal = Space.l)
        ) {
            Header(
                compact = shortScreen,
                coach = coach,
                user = user?.nickname,
                avatar = avatar,
                syncing = sync.running,
                syncError = sync.error != null,
                signedIn = user != null,
                onSync = { if (user != null) app.sync.now() else nav.go(Route.Auth()) },
                onAvatar = { nav.go(if (user != null) Route.Profile else Route.Auth()) },
                onSettings = { nav.go(Route.Settings) },
                feed = feed,
                onNotices = { if (com.tomato.miaoji.ui.screens.feed.requireFeedSignIn(nav)) nav.go(Route.FeedNotices) },
                onSearch = { nav.go(Route.FeedSearch()) },
            )
        }

        AnimatedVisibility(
            selecting,
            modifier = Modifier.align(Alignment.TopCenter),
            enter =
                slideInVertically(Motion.defaultSpatial()) { -it } +
                    fadeIn(Motion.defaultEffects()),
            exit = slideOutVertically(Motion.calmSpatial()) { -it } + fadeOut(Motion.fastEffects()),
        ) {
            Surface(
                color = MaterialTheme.colorScheme.surfaceContainerHigh,
                shape = RoundedCornerShape(bottomStart = Radius.xl, bottomEnd = Radius.xl),
                shadowElevation = 3.dp,
            ) {
                Row(
                    Modifier.fillMaxWidth()
                        .windowInsetsPadding(WindowInsets.statusBars)
                        .height(Dim.bar)
                        .padding(horizontal = Space.xs),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    IconButton(onClick = tapped(Buzz.Back) { selection = emptySet() }) {
                        Icon(Icons.Rounded.Close, "退出多选")
                    }
                    Spacer(Modifier.width(Space.xs))
                    Text("已选", style = MaterialTheme.typography.titleLarge)
                    com.tomato.miaoji.ui.kit.RollingNumber(
                        selection.size.toLong(),
                        style = MaterialTheme.typography.titleLarge,
                        fontWeight = FontWeight.Black,
                        color = MaterialTheme.colorScheme.primary,
                        modifier = Modifier.padding(horizontal = Space.xs),
                    )
                    Text(
                        "项",
                        style = MaterialTheme.typography.titleLarge,
                        modifier = Modifier.weight(1f),
                    )
                    val all = selection.size == shown.size && shown.isNotEmpty()
                    TextButton(
                        onClick =
                            tapped {
                                buzz(if (all) Buzz.Off else Buzz.On)
                                selection = if (all) emptySet() else shown.map { it.id }.toSet()
                            }
                    ) {
                        Text(if (all) "全不选" else "全选", style = MaterialTheme.typography.titleSmall)
                    }
                }
            }
        }

        // 速拨菜单打开时的遮罩
        val scrim by
            animateFloatAsState(if (dial) 1f else 0f, Motion.defaultEffects(), label = "scrim")
        if (scrim > 0.01f)
            Box(
                Modifier.fillMaxSize()
                    .graphicsLayer { alpha = scrim }
                    .background(
                        MaterialTheme.colorScheme.scrim.copy(
                            alpha =
                                if (MaterialTheme.colorScheme.surface.luminance() < 0.5f)
                                    DialScrimDark
                                else DialScrim
                        )
                    )
                    .clickable(interactionSource = null, indication = null) { dial = false }
            )

        // 回到顶部：滑得很深后一往回划，顶栏下方弹出一枚小胶囊；点一下平滑滚回最上面，滚到顶自己收起
        val deep by remember {
            derivedStateOf {
                if (feed) feedScroll.index() >= ToTopAfterFeed
                else {
                    val i =
                        if (pager.currentPage == 0) gridState.firstVisibleItemIndex
                        else todoState.firstVisibleItemIndex
                    i >= ToTopAfter
                }
            }
        }
        LaunchedEffect(deep, feed, page) { if (!deep) toTopWanted = false }
        androidx.compose.animation.AnimatedVisibility(
            visible = deep && toTopWanted && !selecting && !dial,
            modifier =
                Modifier.align(Alignment.TopCenter).padding(top = headerDp + Space.s).zIndex(2f),
            enter =
                androidx.compose.animation.scaleIn(Motion.fastSpatial(), initialScale = 0.6f) +
                    slideInVertically(Motion.fastSpatial()) { -it } +
                    fadeIn(Motion.fastEffects()),
            exit =
                androidx.compose.animation.scaleOut(Motion.fastEffects(), targetScale = 0.8f) +
                    fadeOut(Motion.fastEffects()),
        ) {
            val src = remember { com.tomato.miaoji.ui.kit.HeldInteractionSource() }
            Surface(
                onClick = {
                    buzz(Buzz.Tap)
                    scope.launch {
                        if (feed) feedScroll.toTop(reduce)
                        else if (pager.currentPage == 0) {
                            if (reduce) gridState.scrollToItem(0)
                            else gridState.animateScrollToItem(0)
                        } else {
                            if (reduce) todoState.scrollToItem(0)
                            else todoState.animateScrollToItem(0)
                        }
                    }
                },
                shape = com.tomato.miaoji.ui.kit.pressPill(src),
                color = MaterialTheme.colorScheme.secondaryContainer,
                contentColor = MaterialTheme.colorScheme.onSecondaryContainer,
                shadowElevation = 3.dp,
                interactionSource = src,
                modifier = Modifier.pressScale(src, 0.92f),
            ) {
                Row(
                    Modifier.heightIn(min = Dim.touch - Space.s)
                        .padding(start = Space.m, end = Space.l),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    Icon(
                        Icons.Rounded.ArrowUpward,
                        null,
                        modifier = Modifier.size(Dim.iconS),
                    )
                    Spacer(Modifier.width(Space.xs))
                    Text("回到顶部", style = MaterialTheme.typography.labelLarge)
                }
            }
        }

        // 底部：常态为分区切换与新建，多选时换成等宽操作条
        AnimatedContent(
            if (selecting) 2 else 0,
            modifier =
                Modifier.align(Alignment.BottomCenter)
                    .fillMaxWidth()
                    .floatAboveShared()
                    .graphicsLayer { translationY = if (selecting || dial) 0f else dockHide },
            transitionSpec = {
                if (targetState == 2 || initialState == 2)
                    (slideInVertically(Motion.defaultSpatial()) { it / 2 } +
                            fadeIn(Motion.defaultEffects()))
                        .togetherWith(
                            slideOutVertically(Motion.calmSpatial()) { it / 2 } +
                                fadeOut(Motion.fastEffects())
                        )
                // 喵记 ⇄ 喵见：工具栏和主按钮按共享边界原地变形，内容交叉淡入
                else fadeIn(Motion.defaultEffects()) togetherWith fadeOut(Motion.fastEffects())
            },
            contentAlignment = Alignment.BottomCenter,
            label = "bottom",
        ) { mode ->
            CompositionLocalProvider(LocalSpaceScope provides this) {
            if (mode == 2)
                SelectionBar(
                    count = selection.size,
                    onPin = {
                        val pin = shown.filter { it.id in selection }.any { !it.pinned }
                        buzz(Buzz.Confirm)
                        app.store.updateNotes(selection) { it.copy(pinned = pin) }
                        nav.toast(if (pin) "已置顶" else "已取消置顶")
                        selection = emptySet()
                    },
                    moveMenu = moveMenu,
                    onMove = { moveMenu = true },
                    onMoveDismiss = { moveMenu = false },
                    folders = folders,
                    onMoveTo = { f ->
                        buzz(Buzz.Confirm)
                        app.store.updateNotes(selection) { it.copy(folderId = f?.id) }
                        moveMenu = false
                        nav.toast(if (f == null) "已移出文件夹" else "已移动到“${f.name}”")
                        selection = emptySet()
                    },
                    onMerge = {
                        if (selection.size >= 2) {
                            confirmMerge = true
                        } else {
                            buzz(Buzz.Error)
                            nav.toast("至少选择 2 条笔记才能合并")
                        }
                    },
                    onShare = {
                        if (requireSignIn(nav)) {
                            val picked = shareableNotes(nav, shown.filter { it.id in selection })
                            if (picked.isNotEmpty()) {
                                shareSheet = picked
                                selection = emptySet()
                            }
                        }
                    },
                    onDelete = { confirmDelete = true },
                )
            else
                Row(
                    Modifier.fillMaxWidth()
                        .windowInsetsPadding(WindowInsets.navigationBars)
                        .padding(start = Space.l, end = Space.l, bottom = Space.l)
                        .dockArrive(),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    // 速拨展开时切换条淡出，给左侧标签让位
                    // 笔记、待办、喵见三段同一条轨道：切到喵见时指示块滑到第三段，工具栏本身不再换形，只有顶栏文案和图标换
                    Dock(
                        pager,
                        feed,
                        Modifier.coachTarget(coach, "dock").graphicsLayer { alpha = 1f - scrim },
                        onTab = {
                            if (feed) {
                                feed = false
                                scope.launch { pager.scrollToPage(it) }
                            } else goTab(it)
                        },
                        onFeed = {
                            buzz(Buzz.Segment)
                            selection = emptySet()
                            dial = false
                            if (feed && feedTab != 0) goFeedTab(0)
                            feed = true
                        },
                    )
                    Spacer(Modifier.weight(1f))
                    // 主按钮：喵记是新建（待办页为加待办），喵见换成分享日记；两者原地缩放换形
                    AnimatedContent(
                        feed,
                        transitionSpec = {
                            (scaleIn(Motion.fastSpatial(), initialScale = 0.6f) + fadeIn(Motion.fastEffects()))
                                .togetherWith(scaleOut(Motion.fastSpatial(), targetScale = 0.6f) + fadeOut(Motion.fastEffects()))
                                .using(SizeTransform(clip = false))
                        },
                        label = "fabSwap",
                    ) { inFeed ->
                    if (inFeed)
                        PublishFab(Modifier) {
                            buzz(Buzz.Fab)
                            if (com.tomato.miaoji.ui.screens.feed.requireFeedSignIn(nav)) pickNote = true
                        }
                    else
                    Fab(
                        open = dial,
                        isTodo = page == 1,
                        modifier =
                            Modifier.onGloballyPositioned { fabCenter = it.boundsInRoot().center }
                                .coachTarget(coach, "fab"),
                        onClick = {
                            buzz(Buzz.Fab)
                            if (page == 1) addTodo = true else if (dial) dial = false else newNote()
                        },
                        onLongClick = {
                            if (page == 0) {
                                buzz(Buzz.Select)
                                dial = !dial
                            }
                        },
                    )
                    }
                }
            }
        }

        // 速拨：五个动作在主按钮上方竖排展开，最常用的今日日记离手指最近
        VerticalDial(
            open = dial,
            center = fabCenter - rootOrigin,
            items =
                listOf(
                    DialItem(Icons.Rounded.DocumentScanner, "拍照识字", tag = "dial_scan") {
                        nav.go(Route.Scan())
                    },
                    DialItem(Icons.Rounded.Checklist, "清单笔记") { newNote(text = "- [ ] ") },
                    DialItem(Icons.Rounded.Dashboard, "从模板新建") { newNote(origin = "template") },
                    DialItem(Icons.Rounded.Mic, "语音速记") { newNote(origin = "voice") },
                    DialItem(Icons.Rounded.Today, "今日日记") { openDaily(nav) },
                ),
            onPick = { d ->
                buzz(Buzz.Fab)
                dial = false
                d.onClick()
            },
        )

        if (coach != null && page == 0 && headerPx > 0 && rememberEntered()) {
            val scrollCards = strip.canScrollForward || strip.canScrollBackward
            val scrollFilters = filtersState.canScrollForward || filtersState.canScrollBackward
            val steps =
                remember(cards, old.size, scrollCards, scrollFilters) {
                    homeTour(cards, old.size, scrollCards, scrollFilters)
                }
            CoachOverlay(
                coach,
                steps,
                reveal = { target ->
                    val cardIndex = cards.indexOfFirst { it.name == target }
                    val row =
                        if (shortScreen && target in listOf("search", "filters", "sort"))
                            (if (cards.isEmpty()) 1 else 2)
                        else 0
                    if (
                        gridState.firstVisibleItemIndex != row ||
                            gridState.firstVisibleItemScrollOffset > 0
                    ) {
                        if (reduce) gridState.scrollToItem(row)
                        else gridState.animateScrollToItem(row)
                    }
                    if (cardIndex >= 0) {
                        if (reduce) strip.scrollToItem(cardIndex)
                        else strip.animateScrollToItem(cardIndex)
                    }
                },
            ) {
                app.prefs.update { it.copy(tour = it.tour or Tour.HOME) }
                scope.launch {
                    if (cards.isNotEmpty()) strip.scrollToItem(0)
                    gridState.scrollToItem(0)
                }
            }
        }
    }

    if (cardsSheet) HomeCardsSheet { cardsSheet = false }
    if (pickNote)
        com.tomato.miaoji.ui.screens.feed.FeedPickNoteSheet(onDismiss = { pickNote = false }) { n ->
            publishNote = n
        }
    publishNote?.let { ns ->
        com.tomato.miaoji.ui.screens.feed.FeedPublishSheet(ns) { publishNote = null }
    }
    shareSheet?.let { picked -> NoteShareSheet(picked) { shareSheet = null } }
    if (addTodo) TodoSheet(initial = null, onDismiss = { addTodo = false })

    if (confirmMerge) {
        ConfirmDialog(
            title = "合并 ${selection.size} 条笔记",
            text = "按创建时间顺序合成一条新笔记，原笔记移入回收站，可撤销。",
            confirm = "合并",
            onDismiss = { confirmMerge = false },
        ) {
            val picked = notes.filter { it.id in selection }
            if (picked.size >= 2) {
                val merged = Merge.notes(picked)
                app.store.saveNote(merged)
                app.store.trash(picked.map { it.id })
                selection = emptySet()
                app.log("合并 ${picked.size} 条笔记")
                nav.go(Route.Editor(merged.id, "merge"))
                nav.toast("已合并 ${picked.size} 条笔记", "撤销") {
                    // 合并后的笔记还开着时先退出编辑器，避免关闭时把它写回
                    if ((nav.current as? Route.Editor)?.id == merged.id) nav.back()
                    homeRise.seen.removeAll(picked.map { it.id }.toSet())
                    app.store.restore(picked.map { it.id })
                    app.store.trash(listOf(merged.id))
                }
            }
        }
    }
    removeSmart?.let { sf ->
        ConfirmDialog(
            "删除智能文件夹“${sf.name}”",
            "只删除这个筛选条件，笔记不受影响。",
            "删除",
            danger = true,
            onDismiss = { removeSmart = null },
        ) {
            app.prefs.smartFolders = app.prefs.smartFolders.filterNot { it.id == sf.id }
            if (filter == SMART + sf.id) filter = FILTER_ALL
            nav.toast("已删除智能文件夹")
        }
    }

    if (confirmDelete) {
        ConfirmDialog(
            title = "删除 ${selection.size} 条笔记",
            text = "笔记会移入回收站，30 天后自动清除。",
            confirm = "删除",
            danger = true,
            onDismiss = { confirmDelete = false },
        ) {
            val ids = selection
            app.store.trash(ids)
            selection = emptySet()
            nav.toast("已移入回收站", "撤销") {
                homeRise.seen.removeAll(ids)
                app.store.restore(ids)
            }
        }
    }
}

private fun homeTour(
    cards: List<HomeCard>,
    recallCount: Int,
    scrollCards: Boolean,
    scrollFilters: Boolean,
) = buildList {
    add(CoachStep("fab", "新建笔记", "轻点加号写笔记。长按可选今日日记、语音速记、模板、清单或拍照识字。"))
    add(CoachStep("dock", "笔记、待办和喵见", "点按或按住左右拖动切换。待办页点加号添加任务，喵见里看大家分享的日记。"))
    cards.forEachIndexed { index, card ->
        val intro = if (index == 0 && scrollCards) "左右滑动切换卡片。" else ""
        val text =
            when (card) {
                HomeCard.Streak -> "每七天一圈。点开看写作统计。"
                HomeCard.Goal -> "左边是今天新增的字数，右边是每日目标。目标可以在设置里改。"
                HomeCard.Anniversary -> "点开查看往月或往年同一天的笔记。"
                HomeCard.Recall ->
                    when {
                        recallCount == 0 -> "超过三天没改动的普通笔记会出现在这里。点卡片也能写日记。"
                        recallCount == 1 -> "点一下重读旧笔记。私密笔记不会出现在这里。"
                        else -> "点标题重读旧笔记，点交叉箭头换一篇。私密笔记不会出现在这里。"
                    }
                HomeCard.Calendar -> "左右翻月，点日期查看那天的笔记和待办。"
                HomeCard.Daily -> "点这里写日记。今天写过了就接着写，格式可以在设置里换。"
            }
        add(CoachStep(card.name, card.label, intro + text))
    }
    add(CoachStep("search", "搜索笔记和待办", "输入 #旅行 查标签。点问号查看搜索条件，点星光图标保存搜索。"))
    add(CoachStep("filters", if (scrollFilters) "左右滑动找分类" else "切换分类", "点分类查看笔记。点右侧的文件夹图标管理文件夹。"))
    add(CoachStep("sort", "调整首页", "选择排序或切换宫格与列表。这里还能管理标签、调整卡片顺序。"))
    add(CoachStep("sync", "查看同步状态", "点云朵登录或手动同步。同步失败时，联网后再点一次重试。"))
    add(CoachStep("settings", "设置和账号", "点齿轮更换主题、选择日记格式或重看教程。点头像管理账号。"))
}

fun counter(up: Boolean): ContentTransform =
    (slideInVertically(Motion.fastSpatial()) { if (up) it else -it } + fadeIn(Motion.fastEffects()))
        .togetherWith(
            slideOutVertically(Motion.fastSpatial()) { if (up) -it else it } +
                fadeOut(Motion.fastEffects())
        )

// 首页顶栏：软件名称、同步状态、设置与头像
@Composable
fun Header(
    user: String?,
    avatar: android.graphics.Bitmap?,
    syncing: Boolean,
    syncError: Boolean,
    signedIn: Boolean,
    onSync: () -> Unit,
    onAvatar: () -> Unit,
    onSettings: () -> Unit,
    compact: Boolean = false,
    coach: CoachState? = null,
    feed: Boolean = false,
    onNotices: () -> Unit = {},
    onSearch: () -> Unit = {},
) {
    val scheme = MaterialTheme.colorScheme
    val reduce = LocalReduceMotion.current
    Row(
        Modifier.fillMaxWidth()
            .windowInsetsPadding(WindowInsets.statusBars)
            .padding(
                top = if (compact) Space.xxs else Space.m,
                bottom = if (compact) 0.dp else Space.l,
            ),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        // 名称：“喵”字不动，第二个字在“记”与“见”之间翻转——旧字向下沉没，新字从上方带弹性落下并略微转正
        val titleStyle =
            if (compact) MaterialTheme.typography.headlineLarge
            else MaterialTheme.typography.displaySmall
        Row(
            Modifier.weight(1f)
                .padding(start = Space.xs)
                .semantics(mergeDescendants = true) {
                    heading()
                    contentDescription = if (feed) "喵见" else "喵记"
                },
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Text("喵", style = titleStyle, fontWeight = FontWeight.Black, color = scheme.onSurface)
            AnimatedContent(
                feed,
                transitionSpec = {
                    if (reduce) fadeIn() togetherWith fadeOut()
                    else
                        (slideInVertically(Motion.bouncy()) { -it } +
                                fadeIn(Motion.fastEffects()) +
                                scaleIn(Motion.bouncy(), initialScale = 0.6f))
                            .togetherWith(
                                slideOutVertically(Motion.fastSpatial()) { it } +
                                    fadeOut(Motion.fastEffects()) +
                                    scaleOut(Motion.fastSpatial(), targetScale = 0.7f)
                            )
                },
                label = "title",
            ) { f ->
                val tilt = remember { androidx.compose.animation.core.Animatable(if (reduce) 0f else -14f) }
                LaunchedEffect(Unit) { tilt.animateTo(0f, Motion.bouncy()) }
                Text(
                    if (f) "见" else "记",
                    style = titleStyle,
                    fontWeight = FontWeight.Black,
                    color = if (f) scheme.primary else scheme.onSurface,
                    modifier = Modifier.graphicsLayer { rotationZ = tilt.value },
                )
            }
        }
        // 右侧按钮：喵记是同步与设置，喵见换成消息与搜索；一组缩小转走，另一组弹出。头像不动
        AnimatedContent(
            feed,
            transitionSpec = {
                if (reduce) fadeIn() togetherWith fadeOut()
                else
                    (scaleIn(Motion.bouncy(), initialScale = 0.3f) + fadeIn(Motion.fastEffects()) +
                            slideInHorizontally(Motion.defaultSpatial()) { it / 3 })
                        .togetherWith(scaleOut(Motion.fastSpatial(), targetScale = 0.3f) + fadeOut(Motion.fastEffects()))
            },
            label = "actions",
        ) { f ->
            Row(verticalAlignment = Alignment.CenterVertically) {
                if (f)
                    com.tomato.miaoji.ui.screens.feed.FeedHeaderActions(onNotices, onSearch)
                else
                    NoteHeaderActions(coach, syncing, signedIn, syncError, onSync, onSettings)
            }
        }
        Avatar(
            avatar,
            user ?: "喵",
            Dim.avatarS + Space.xs,
            Modifier.padding(start = Space.xs),
            onClick = onAvatar,
        )
    }
}

@Composable
private fun NoteHeaderActions(
    coach: CoachState?,
    syncing: Boolean,
    signedIn: Boolean,
    syncError: Boolean,
    onSync: () -> Unit,
    onSettings: () -> Unit,
) {
    val scheme = MaterialTheme.colorScheme
        IconButton(
            modifier = Modifier.coachTarget(coach, "sync"),
            onClick = tapped(action = onSync),
        ) {
            AnimatedContent(
                when {
                    syncing -> 0
                    !signedIn -> 1
                    syncError -> 2
                    else -> 3
                },
                transitionSpec = {
                    (scaleIn(Motion.bouncy(), 0.5f) + fadeIn()).togetherWith(
                        scaleOut(Motion.fastSpatial(), 0.5f) + fadeOut()
                    )
                },
                label = "sync",
            ) { s ->
                when (s) {
                    0 -> Busy()
                    1 -> Icon(Icons.Rounded.CloudOff, "未登录，点按登录", tint = scheme.onSurfaceVariant)
                    2 -> Icon(Icons.Rounded.CloudSync, "同步失败，点按重试", tint = scheme.error)
                    else -> Icon(Icons.Rounded.CloudDone, "已同步", tint = scheme.primary)
                }
            }
        }
        IconButton(
            modifier = Modifier.coachTarget(coach, "settings"),
            onClick = tapped(action = onSettings),
        ) {
            Icon(Icons.Rounded.Settings, "设置", tint = scheme.onSurfaceVariant)
        }
}

// 喵见的主按钮：挑一篇日记分享到社区
@Composable
private fun PublishFab(modifier: Modifier, onClick: () -> Unit) {
    val source = remember { com.tomato.miaoji.ui.kit.HeldInteractionSource() }
    val spin = remember { androidx.compose.animation.core.Animatable(-90f) }
    val reduce = LocalReduceMotion.current
    LaunchedEffect(Unit) { if (reduce) spin.snapTo(0f) else spin.animateTo(0f, Motion.bouncy()) }
    FloatingActionButton(
        onClick = onClick,
        modifier = modifier.pressScale(source, 0.9f).testTag("feed_publish_fab"),
        shape = RoundedCornerShape(Radius.l),
        containerColor = MaterialTheme.colorScheme.tertiaryContainer,
        contentColor = MaterialTheme.colorScheme.onTertiaryContainer,
        interactionSource = source,
    ) {
        Icon(
            Icons.Rounded.EditNote,
            "分享日记到喵见",
            modifier = Modifier.size(Dim.icon).graphicsLayer { rotationZ = spin.value },
        )
    }
}

private val LocalSpaceScope =
    androidx.compose.runtime.compositionLocalOf<androidx.compose.animation.AnimatedVisibilityScope?> { null }

// 喵记与喵见两条浮动工具栏共用一个边界：切换时由一条伸缩成另一条
@OptIn(androidx.compose.animation.ExperimentalSharedTransitionApi::class)
@Composable
private fun Modifier.sharedSpace(key: String): Modifier {
    if (LocalReduceMotion.current) return this
    val shared = com.tomato.miaoji.ui.kit.LocalSharedScope.current ?: return this
    val anim = LocalSpaceScope.current ?: return this
    return with(shared) {
        this@sharedSpace.sharedBounds(
            rememberSharedContentState("space-$key"),
            animatedVisibilityScope = anim,
            boundsTransform = androidx.compose.animation.BoundsTransform { _, _ -> Motion.defaultSpatial() },
            resizeMode = androidx.compose.animation.SharedTransitionScope.ResizeMode.RemeasureToBounds,
            clipInOverlayDuringTransition = OverlayClip(CircleShape),
        )
    }
}

// 横滑到行尾时不把剩余位移和惯性传给待办页。上下滚动仍交给笔记列表。
private object HomeRowScroll : NestedScrollConnection {
    override fun onPostScroll(consumed: Offset, available: Offset, source: NestedScrollSource) =
        Offset(available.x, 0f)

    override suspend fun onPostFling(consumed: Velocity, available: Velocity) =
        Velocity(available.x, 0f)
}

@Composable
private fun TodayStrip(
    cards: List<HomeCard>,
    strip: LazyListState,
    coach: CoachState?,
    short: Boolean,
    streak: Int,
    recall: Note?,
    words: Int,
    goal: Int,
    onThisDay: Pair<String, Note>?,
    hasDaily: Boolean,
    onDaily: () -> Unit,
    onStats: () -> Unit,
    onRecall: (Note) -> Unit,
    onShuffle: (() -> Unit)?,
    onCalendar: () -> Unit,
) {
    val scheme = MaterialTheme.colorScheme
    val scale = LocalDensity.current.fontScale.coerceAtLeast(1f)
    val compact = short && scale <= 1.15f
    val height = if (compact) 76.dp else 96.dp + 66.dp * (scale - 1f)
    LazyRow(
        Modifier.fillMaxWidth().nestedScroll(HomeRowScroll).layout { m, c ->
            val wide = c.copy(maxWidth = c.maxWidth + (Space.l * 2).roundToPx())
            val p = m.measure(wide)
            layout(c.maxWidth, p.height) { p.place(-Space.l.roundToPx(), 0) }
        },
        state = strip,
        contentPadding = PaddingValues(horizontal = Space.l),
        horizontalArrangement = Arrangement.spacedBy(Space.m),
    ) {
        items(cards, key = { it.name }, contentType = { it.name }) { card ->
            val accent = card == HomeCard.Streak || card == HomeCard.Daily
            val color = if (accent) scheme.onPrimaryContainer else scheme.onSurface
            val note = if (card == HomeCard.Anniversary) onThisDay?.second else recall
            val click =
                when (card) {
                    HomeCard.Streak,
                    HomeCard.Goal -> onStats
                    HomeCard.Daily -> onDaily
                    HomeCard.Calendar -> onCalendar
                    HomeCard.Recall,
                    HomeCard.Anniversary -> if (note == null) onDaily else ({ onRecall(note) })
                }
            StripCard(
                if (accent) scheme.primaryContainer else scheme.surfaceContainerHigh,
                Modifier.height(height).coachTarget(coach, card.name),
                compact,
                click,
            ) {
                when (card) {
                    HomeCard.Streak,
                    HomeCard.Goal ->
                        Row(verticalAlignment = Alignment.CenterVertically) {
                            val days = card == HomeCard.Streak
                            if (days) StreakRing(streak) else GoalRing(words, goal)
                            Spacer(Modifier.width(Space.s))
                            StripValue(
                                card.label,
                                if (days) "$streak" else "$words",
                                if (days) "天" else "/ $goal",
                                color,
                                compact,
                            )
                        }
                    HomeCard.Recall,
                    HomeCard.Anniversary ->
                        if (note != null) {
                            StripNote(
                                if (card == HomeCard.Recall) Icons.Rounded.History
                                else Icons.Rounded.EventRepeat,
                                card.label,
                                note,
                                color,
                                if (card == HomeCard.Recall) onShuffle else null,
                            )
                        } else StripLabel(Icons.Rounded.History, "回顾", "写日记", color)
                    HomeCard.Calendar ->
                        StripLabel(Icons.Rounded.CalendarMonth, "日历", Fmt.weekday(), color)
                    HomeCard.Daily ->
                        StripLabel(
                            Icons.Rounded.AutoStories,
                            "今日日记",
                            if (hasDaily) "接着写" else "写一篇",
                            color,
                        )
                }
            }
        }
    }
}

@Composable
private fun StripValue(
    label: String,
    value: String,
    unit: String,
    color: androidx.compose.ui.graphics.Color,
    compact: Boolean,
) {
    Column {
        Text(label, style = MaterialTheme.typography.titleSmall, color = color.copy(alpha = 0.78f))
        Row(verticalAlignment = Alignment.Bottom) {
            com.tomato.miaoji.ui.kit.RollingText(
                value,
                style =
                    if (compact) MaterialTheme.typography.headlineSmall
                    else MaterialTheme.typography.headlineLarge,
                fontWeight = FontWeight.Black,
                color = color,
            )
            Text(
                " $unit",
                style = MaterialTheme.typography.titleSmall,
                color = color.copy(alpha = 0.78f),
                modifier = Modifier.padding(bottom = Space.xs + Space.xxs),
            )
        }
    }
}

@Composable
private fun StripLabel(
    icon: ImageVector,
    label: String,
    detail: String,
    color: androidx.compose.ui.graphics.Color,
) {
    Row(
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(Space.m),
    ) {
        Icon(icon, null, tint = color, modifier = Modifier.size(Space.x3))
        Column {
            Text(
                label,
                style = MaterialTheme.typography.titleSmall,
                color = color.copy(alpha = 0.8f),
            )
            Text(
                detail,
                style = MaterialTheme.typography.titleMedium,
                fontWeight = FontWeight.Bold,
                color = color,
            )
        }
    }
}

@Composable
private fun StripNote(
    icon: ImageVector,
    label: String,
    note: Note,
    color: androidx.compose.ui.graphics.Color,
    onShuffle: (() -> Unit)?,
) {
    Column(Modifier.width(188.dp)) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            Icon(
                icon,
                null,
                tint = MaterialTheme.colorScheme.primary,
                modifier = Modifier.size(Dim.iconS),
            )
            Spacer(Modifier.width(Space.s))
            Text(
                label,
                style = MaterialTheme.typography.titleSmall,
                color = color.copy(alpha = 0.78f),
                modifier = Modifier.weight(1f),
                maxLines = 1,
            )
            if (onShuffle != null) {
                val turn = remember { Animatable(0f) }
                val scope = rememberCoroutineScope()
                Box(
                    Modifier.size(32.dp).clip(CircleShape).clickable {
                        onShuffle()
                        scope.launch {
                            turn.snapTo(0f)
                            turn.animateTo(1f, Motion.defaultSpatial())
                        }
                    },
                    contentAlignment = Alignment.Center,
                ) {
                    Icon(
                        Icons.Rounded.Shuffle,
                        "换一条",
                        tint = color,
                        modifier =
                            Modifier.size(Dim.iconS).graphicsLayer {
                                rotationY = turn.value * 180f
                            },
                    )
                }
            }
        }
        Text(
            note.title.ifBlank { Markdown.strip(note.plain).take(40) },
            style = MaterialTheme.typography.titleMedium,
            color = color,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
            modifier = Modifier.padding(top = Space.xs),
        )
    }
}

// 今日字数环：完成目标后环变满
@Composable
private fun GoalRing(words: Int, goal: Int) {
    val color = MaterialTheme.colorScheme.primary
    ProgressRing(words.toFloat() / goal.coerceAtLeast(1), color, RingSize) {
        // 达标那一刻笔尖转成奖杯
        com.tomato.miaoji.ui.kit.MorphIcon(
            if (words >= goal) Icons.Rounded.EmojiEvents else Icons.Rounded.Edit,
            null,
            tint = color,
        )
    }
}

@Composable
private fun StripCard(
    color: androidx.compose.ui.graphics.Color,
    modifier: Modifier,
    compact: Boolean,
    onClick: () -> Unit,
    content: @Composable () -> Unit,
) {
    val source = remember { com.tomato.miaoji.ui.kit.HeldInteractionSource() }
    Box(
        modifier
            .tilt(8f)
            .pressScale(source, 0.95f)
            .clip(RoundedCornerShape(if (compact) Radius.lx else Radius.xl))
            .background(color)
            .clickable(
                interactionSource = source,
                indication = ripple(),
                onClick = tapped(action = onClick),
            )
            .padding(horizontal = Space.m, vertical = if (compact) Space.s else Space.m),
        contentAlignment = Alignment.CenterStart,
    ) {
        content()
    }
}

// 连续天数环：以 7 天为一圈
@Composable
private fun StreakRing(streak: Int) {
    val color = MaterialTheme.colorScheme.onPrimaryContainer
    val week = ((streak % 7).takeIf { it != 0 || streak == 0 } ?: 7) / 7f
    ProgressRing(week, color, RingSize) {
        Icon(
            Icons.Rounded.LocalFireDepartment,
            null,
            tint = color,
            modifier = Modifier.size(Dim.icon),
        )
    }
}

private val RingSize = Dim.touch + Space.s

@Composable
private fun SearchPill(modifier: Modifier, onClick: () -> Unit) {
    val shape = RoundedCornerShape(Radius.huge)
    val source = remember { com.tomato.miaoji.ui.kit.HeldInteractionSource() }
    val scheme = MaterialTheme.colorScheme
    Row(
        modifier
            .fillMaxWidth()
            .sharedSearchBar()
            .pressScale(source, 0.98f)
            .clip(shape)
            .background(scheme.surfaceContainerHigh)
            .clickable(
                interactionSource = source,
                indication = ripple(),
                onClick = tapped(action = onClick),
            )
            .heightIn(min = 56.dp)
            .padding(horizontal = Space.xl),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Icon(Icons.Rounded.Search, null, tint = scheme.onSurfaceVariant)
        Spacer(Modifier.width(Space.m))
        Text(
            "搜索笔记、待办或 #标签",
            style = MaterialTheme.typography.bodyLarge,
            color = scheme.onSurfaceVariant,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
        )
    }
}

@Composable
private fun FilterRow(
    modifier: Modifier,
    state: LazyListState,
    coach: CoachState?,
    filter: String,
    folders: List<Pair<String, String>>,
    smartIds: Set<String>,
    onLongPick: (String) -> Unit,
    counts: Map<String, Int>,
    allCount: Int,
    onPick: (String) -> Unit,
    onManage: () -> Unit,
    onSort: () -> Unit,
    menu: @Composable () -> Unit,
) {
    val scheme = MaterialTheme.colorScheme
    val chips = buildList {
        add(Triple(FILTER_ALL, "全部", allCount))
        add(Triple(FILTER_STAR, "收藏", -1))
        folders.forEach { (id, name) ->
            add(Triple(id, name, if (id in smartIds) -1 else counts[id] ?: 0))
        }
        add(Triple(FILTER_SECRET, "私密", -1))
    }
    Row(modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
        Row(
            Modifier.weight(1f).coachTarget(coach, "filters"),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            LazyRow(
                Modifier.weight(1f).heightIn(min = Dim.touch).nestedScroll(HomeRowScroll),
                state = state,
                horizontalArrangement = Arrangement.spacedBy(Space.s),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                items(chips, key = { it.first }, contentType = { "filter" }) { (id, name, count) ->
                    Pill(
                        name,
                        if (count >= 0) count else null,
                        id == filter,
                        when {
                            id == FILTER_SECRET -> Icons.Rounded.Lock
                            id == FILTER_STAR -> Icons.Rounded.Star
                            id in smartIds -> Icons.Rounded.AutoAwesome
                            else -> null
                        },
                        onLongClick = if (id in smartIds) ({ onLongPick(id) }) else null,
                    ) {
                        onPick(id)
                    }
                }
            }
            IconButton(onClick = tapped(action = onManage)) {
                Icon(Icons.Rounded.CreateNewFolder, "管理文件夹", tint = scheme.primary)
            }
        }
        Box {
            IconButton(
                modifier = Modifier.coachTarget(coach, "sort"),
                onClick = tapped(action = onSort),
            ) {
                Icon(Icons.Rounded.Tune, "排序与布局")
            }
            menu()
        }
    }
}

@Composable
private fun SortMenu(
    open: Boolean,
    sort: SortMode,
    grid: Boolean,
    onDismiss: () -> Unit,
    onCards: () -> Unit,
    onTags: () -> Unit,
    onSort: (SortMode) -> Unit,
    onGrid: (Boolean) -> Unit,
) {
    com.tomato.miaoji.ui.kit.Menu(
        open,
        onDismiss = onDismiss,
        entries =
            listOf(
                Triple(SortMode.Updated, "按修改时间", Icons.Rounded.Update),
                Triple(SortMode.Created, "按创建时间", Icons.Rounded.Today),
                Triple(SortMode.Title, "按标题", Icons.Rounded.SortByAlpha),
            ).map { (m, label, ic) ->
                com.tomato.miaoji.ui.kit.MenuEntry(label, ic, selected = m == sort) {
                    onSort(m)
                    onDismiss()
                }
            } +
                listOf(
                    com.tomato.miaoji.ui.kit.MenuEntry(
                        if (grid) "切换为列表" else "切换为宫格",
                        if (grid) Icons.Rounded.ViewAgenda else Icons.Rounded.GridView,
                        group = 1,
                    ) {
                        onGrid(!grid)
                        onDismiss()
                    },
                    com.tomato.miaoji.ui.kit.MenuEntry("首页卡片", Icons.Rounded.ViewCarousel, group = 1) {
                        onDismiss()
                        onCards()
                    },
                    com.tomato.miaoji.ui.kit.MenuEntry("标签", Icons.Rounded.Tag, group = 1) {
                        onDismiss()
                        onTags()
                    },
                ),
    )
}

// 分区切换：笔记、待办、喵见三段同一条轨道。指示块跟随翻页进度（喵见时滑到第三段）并朝移动方向拉伸，始终限制在轨道内；
// 按住后左右拖动，三段都能拖过去：笔记与待办之间直接带动翻页，拖到第三段松手进入喵见，从喵见往回拖松手回到笔记或待办
@Composable
private fun Dock(
    pager: androidx.compose.foundation.pager.PagerState,
    feed: Boolean,
    modifier: Modifier,
    onTab: (Int) -> Unit,
    onFeed: () -> Unit,
) {
    val scheme = MaterialTheme.colorScheme
    val buzz = rememberBuzz()
    val density = LocalDensity.current
    // 窄屏上三段要和主按钮并排放下：按屏宽收窄每段，最宽仍是原来的尺寸
    val screen = androidx.compose.ui.platform.LocalConfiguration.current.screenWidthDp.dp
    val itemWidth = ((screen - DockReserve) / 3).coerceIn(DockItemMin, DockItemWidth)
    val span = with(density) { itemWidth.toPx() }
    val scope = rememberCoroutineScope()
    val select by rememberUpdatedState(onTab)
    val openFeed by rememberUpdatedState(onFeed)
    val inFeed by rememberUpdatedState(feed)
    var held by remember { mutableStateOf(false) }
    val lift by animateFloatAsState(if (held) 1f else 0f, Motion.fastSpatial(), label = "lift")
    // 进出喵见：指示块从当前分区弹簧滑到第三段（或滑回来），中途按距离拉伸。
    // 拖动松手进出喵见时指示块已经在终点，这时直接落定，不再从头滑一遍
    val toFeed = remember { androidx.compose.animation.core.Animatable(if (feed) 1f else 0f) }
    val settled = remember { mutableStateOf(false) }
    LaunchedEffect(feed) {
        val t = if (feed) 1f else 0f
        if (settled.value) {
            settled.value = false
            toFeed.snapTo(t)
        } else toFeed.animateTo(t, Motion.defaultSpatial())
    }
    // 按住拖动时指示块直接跟手（单位：段，0 笔记、1 待办、2 喵见），内容随指示块实时切换：
    // 笔记与待办之间直接带动翻页，越过待办与喵见之间的中线就把喵见显示出来，往回越过又换回待办；松手吸附到最近一段
    val drag = remember { androidx.compose.animation.core.Animatable(0f) }
    var dragging by remember { mutableStateOf(false) }
    val indicator = scheme.primary
    fun pagePos() = (pager.currentPage + pager.currentPageOffsetFraction).coerceIn(0f, 1f)
    fun restPos() = (pagePos() + (2f - pagePos()) * toFeed.value).coerceIn(0f, 2f)
    fun pos() = if (dragging) drag.value else restPos()
    fun tap(i: Int) {
        buzz(if (feed || pager.targetPage != i) Buzz.Segment else Buzz.Tap)
        select(i)
    }
    Surface(
        modifier =
            modifier
                .graphicsLayer {
                    val s = 1f + 0.03f * lift
                    scaleX = s
                    scaleY = s
                }
                .pointerInput(pager) {
                    var last = 0f
                    var cur = 0f
                    fun follow(p: Float) {
                        val showFeed = p > 1.5f
                        if (showFeed && !inFeed) {
                            settled.value = true
                            openFeed()
                        } else if (!showFeed && inFeed) {
                            settled.value = true
                            select(1)
                        }
                        if (!showFeed && !inFeed) {
                            val target = p.coerceIn(0f, 1f)
                            val pageSize = pager.layoutInfo.pageSize + pager.layoutInfo.pageSpacing
                            if (pageSize > 0) pager.dispatchRawDelta((target - pagePos()) * pageSize)
                        }
                    }
                    detectHorizontalDragGestures(
                        onDragStart = {
                            held = true
                            val p = restPos()
                            cur = p
                            scope.launch { drag.snapTo(p) }
                            dragging = true
                            last = p
                            buzz(Buzz.DragStart)
                        },
                        onDragEnd = {
                            held = false
                            val now = cur
                            val t = kotlin.math.round(now).toInt().coerceIn(0, 2)
                            val from = if (inFeed) 2 else pager.settledPage
                            buzz(if (t != from) Buzz.Segment else Buzz.DragEnd)
                            scope.launch {
                                if (t < 2) launch { pager.animateScrollToPage(t, animationSpec = Motion.calmSpatial()) }
                                drag.animateTo(t.toFloat(), Motion.calmSpatial())
                                settled.value = false
                                toFeed.snapTo(if (t == 2) 1f else 0f)
                                dragging = false
                            }
                        },
                        onDragCancel = {
                            held = false
                            scope.launch {
                                val t = kotlin.math.round(cur).toInt().coerceIn(0, 2)
                                if (t < 2) launch { pager.animateScrollToPage(t, animationSpec = Motion.calmSpatial()) }
                                drag.animateTo(t.toFloat(), Motion.calmSpatial())
                                settled.value = false
                                toFeed.snapTo(if (t == 2) 1f else 0f)
                                dragging = false
                            }
                        },
                    ) { change, dx ->
                        change.consume()
                        val now = (cur + dx / span).coerceIn(0f, 2f)
                        cur = now
                        scope.launch { drag.snapTo(now) }
                        follow(now)
                        // 越过两段之间的中线时轻轻一震
                        if (kotlin.math.round(last) != kotlin.math.round(now)) buzz(Buzz.DragPass)
                        last = now
                    }
                },
        shape = CircleShape,
        color = scheme.surfaceContainerHighest,
        shadowElevation = (3 + 3 * lift).dp,
    ) {
        Row(
            Modifier.padding(Space.xs).drawBehind {
                val p = pos()
                val tf = toFeed.value
                val travel = (1f - kotlin.math.abs(tf * 2f - 1f)).coerceIn(0f, 1f)
                val frac = (p - kotlin.math.floor(p)).let { if (p >= 2f) 0f else it }
                val stretch =
                    span *
                        (DockStretch * (1f - kotlin.math.abs(frac * 2f - 1f)).let { if (frac == 0f) 0f else it } +
                            DockStretch * 2f * travel +
                            DockLift * lift)
                val left = (p * span - stretch / 2f).coerceIn(0f, size.width - span)
                val right = (p * span + span + stretch / 2f).coerceIn(span, size.width)
                drawRoundRect(
                    indicator,
                    Offset(left, 0f),
                    androidx.compose.ui.geometry.Size(right - left, size.height),
                    androidx.compose.ui.geometry.CornerRadius(size.height / 2f),
                )
            }
        ) {
            val p = pos()
            DockItem(Icons.Rounded.EditNote, "笔记", (1f - kotlin.math.abs(p - 0f)).coerceIn(0f, 1f), itemWidth, "dock_notes") { tap(0) }
            DockItem(Icons.Rounded.TaskAlt, "待办", (1f - kotlin.math.abs(p - 1f)).coerceIn(0f, 1f), itemWidth, "dock_todos") { tap(1) }
            DockItem(Icons.Rounded.Explore, "喵见", (1f - kotlin.math.abs(p - 2f)).coerceIn(0f, 1f), itemWidth, "dock_feed") {
                openFeed()
            }
        }
    }
}

// 冷启动进入首页时，底部工具栏和主按钮从屏幕下沿带弹簧升上来，一眼看到切换与新建在哪里；同一次运行只播一次
private var dockArrived = false

@Composable
private fun Modifier.dockArrive(): Modifier {
    if (LocalReduceMotion.current || dockArrived) return this
    val p = remember { androidx.compose.animation.core.Animatable(0f) }
    LaunchedEffect(Unit) {
        kotlinx.coroutines.delay(DockArriveDelay)
        p.animateTo(1f, Motion.bouncy())
        dockArrived = true
    }
    return graphicsLayer {
        val v = p.value
        translationY = (1f - v) * DockArriveRise.toPx()
        alpha = v.coerceIn(0f, 1f)
    }
}

private const val DockArriveDelay = 160L
private val DockArriveRise = 96.dp

private val DockItemWidth = 92.dp
private val DockItemMin = 64.dp
// 主按钮、两侧页边距和工具栏内边距合计占去的宽度
private val DockReserve = 56.dp + Space.l * 3 + Space.xs * 2
private val DockItemHeight = 52.dp
private const val DockStretch = 0.12f
private const val DockLift = 0.04f

@Composable
private fun DockItem(icon: ImageVector, label: String, active: Float, width: Dp, tag: String, onClick: () -> Unit) {
    val scheme = MaterialTheme.colorScheme
    val fg =
        androidx.compose.ui.graphics.lerp(
            scheme.onSurfaceVariant,
            scheme.onPrimary,
            active.coerceIn(0f, 1f),
        )
    val source = remember { com.tomato.miaoji.ui.kit.HeldInteractionSource() }
    Row(
        Modifier.size(width, DockItemHeight)
            .pressScale(source, 0.92f)
            .clip(CircleShape)
            .clickable(
                interactionSource = source,
                indication = null,
                onClick = tapped(action = onClick),
            )
            .semantics { selected = active > 0.5f }
            .testTag(tag),
        horizontalArrangement = Arrangement.Center,
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Icon(
            icon,
            null,
            tint = fg,
            modifier =
                Modifier.size(20.dp).graphicsLayer {
                    val s = 1f + 0.1f * active
                    scaleX = s
                    scaleY = s
                },
        )
        Spacer(Modifier.width(Space.xs))
        Text(label, style = MaterialTheme.typography.titleSmall, color = fg, maxLines = 1, softWrap = false)
    }
}

// 多选操作条：五个等宽操作，图标在上文字在下
@Composable
private fun SelectionBar(
    count: Int,
    onPin: () -> Unit,
    moveMenu: Boolean,
    onMove: () -> Unit,
    onMoveDismiss: () -> Unit,
    folders: List<com.tomato.miaoji.data.Folder>,
    onMoveTo: (com.tomato.miaoji.data.Folder?) -> Unit,
    onMerge: () -> Unit,
    onShare: () -> Unit,
    onDelete: () -> Unit,
) {
    val scheme = MaterialTheme.colorScheme
    Surface(
        shape = RoundedCornerShape(Radius.xxl),
        color = scheme.surfaceContainerHighest,
        shadowElevation = 6.dp,
        modifier =
            Modifier.windowInsetsPadding(WindowInsets.navigationBars)
                .padding(horizontal = Space.l, vertical = Space.l)
                .widthIn(max = 480.dp)
                .fillMaxWidth(),
    ) {
        Row(Modifier.padding(Space.xs)) {
            BarAction(Icons.Rounded.PushPin, "置顶", Modifier.weight(1f), onClick = onPin)
            Box(Modifier.weight(1f)) {
                BarAction(
                    Icons.AutoMirrored.Rounded.DriveFileMove,
                    "移动",
                    Modifier.fillMaxWidth(),
                    onClick = onMove,
                )
                com.tomato.miaoji.ui.kit.Menu(
                    moveMenu,
                    onDismiss = onMoveDismiss,
                    above = true,
                    entries =
                        listOf(com.tomato.miaoji.ui.kit.MenuEntry("不放入文件夹", Icons.Rounded.FolderOff) { onMoveTo(null) }) +
                            folders.map { f ->
                                com.tomato.miaoji.ui.kit.MenuEntry(f.name, Icons.Rounded.Folder, group = 1) { onMoveTo(f) }
                            },
                )
            }
            BarAction(
                Icons.AutoMirrored.Rounded.CallMerge,
                "合并",
                Modifier.weight(1f),
                enabled = count >= 2,
                onClick = onMerge,
            )
            BarAction(
                Icons.Rounded.Share,
                "分享",
                Modifier.weight(1f).testTag("selection_share_button"),
                onClick = onShare,
            )
            BarAction(
                Icons.Rounded.Delete,
                "删除",
                Modifier.weight(1f),
                tint = scheme.error,
                onClick = onDelete,
            )
        }
    }
}

@Composable
internal fun BarAction(
    icon: ImageVector,
    label: String,
    modifier: Modifier,
    enabled: Boolean = true,
    tint: androidx.compose.ui.graphics.Color = MaterialTheme.colorScheme.onSurface,
    onClick: () -> Unit,
) {
    val source = remember { com.tomato.miaoji.ui.kit.HeldInteractionSource() }
    val a by animateFloatAsState(if (enabled) 1f else 0.38f, Motion.defaultEffects(), label = "bar")
    Column(
        modifier
            .pressScale(source, 0.9f)
            .clip(RoundedCornerShape(Radius.xl))
            .clickable(
                interactionSource = source,
                indication = ripple(),
                onClick = tapped(action = onClick),
            )
            .heightIn(min = 64.dp)
            .padding(vertical = Space.s)
            .graphicsLayer { alpha = a },
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.spacedBy(Space.xs, Alignment.CenterVertically),
    ) {
        Icon(icon, null, tint = tint)
        Text(label, style = MaterialTheme.typography.labelLarge, color = tint, maxLines = 1)
    }
}

private class DialItem(
    val icon: ImageVector,
    val label: String,
    val tag: String = "",
    val onClick: () -> Unit,
)

// 竖排速拨：动作在主按钮正上方右对齐排成一列，离手指最近的是今日日记；展开时自下而上错峰弹出，收起时一起淡出
@Composable
private fun VerticalDial(
    open: Boolean,
    center: Offset,
    items: List<DialItem>,
    onPick: (DialItem) -> Unit,
) {
    if (!center.isSpecified) return
    val density = LocalDensity.current
    val life = remember { Animatable(0f) }
    LaunchedEffect(open) { life.animateTo(if (open) 1f else 0f, Motion.fastEffects()) }
    if (life.value <= 0.001f && !open) return
    // 横屏等矮屏：五个选项排不下时改用 48dp 高、4dp 间距，免得最上面一项钻到状态栏下
    val compact =
        androidx.compose.ui.platform.LocalConfiguration.current.screenHeightDp < DialCompactHeight
    val right = center.x + with(density) { (Dim.dial / 2).toPx() }
    val bottom = center.y - with(density) { (Dim.dial / 2 + Space.l).toPx() }
    Box(Modifier.fillMaxSize()) {
        Column(
            Modifier.layout { m, c ->
                val p = m.measure(c.copy(minWidth = 0, minHeight = 0))
                layout(c.maxWidth, c.maxHeight) {
                    p.place(
                        (right - p.width).roundToInt().coerceAtLeast(0),
                        (bottom - p.height).roundToInt().coerceAtLeast(0),
                    )
                }
            },
            horizontalAlignment = Alignment.End,
            verticalArrangement = Arrangement.spacedBy(if (compact) Space.xs else Space.s),
        ) {
            items.forEachIndexed { i, d ->
                DialEntry(d, open, items.size - 1 - i, compact) { onPick(d) }
            }
        }
    }
}

private const val DialScrim = 0.42f
// 深色模式下遮罩加深，避免背后卡片文字从速拨项之间透出来
private const val DialScrimDark = 0.6f

// 速拨项：图标加文字的胶囊按钮，整颗可点；位移和缩放走 spatial 弹簧，透明度走 effects 不回弹
@Composable
private fun DialEntry(
    d: DialItem,
    open: Boolean,
    order: Int,
    compact: Boolean,
    onClick: () -> Unit,
) {
    val scheme = MaterialTheme.colorScheme
    val reduce = com.tomato.miaoji.ui.LocalReduceMotion.current
    val move = remember { Animatable(0f) }
    val fade = remember { Animatable(0f) }
    LaunchedEffect(open) {
        val target = if (open) 1f else 0f
        if (reduce) {
            move.snapTo(target)
            fade.snapTo(target)
            return@LaunchedEffect
        }
        if (open) kotlinx.coroutines.delay(order * DialStagger)
        kotlinx.coroutines.coroutineScope {
            launch {
                move.animateTo(target, if (open) Motion.fastSpatial() else Motion.fastEffects())
            }
            launch { fade.animateTo(target, Motion.fastEffects()) }
        }
    }
    val source = remember { com.tomato.miaoji.ui.kit.HeldInteractionSource() }
    val rise = with(LocalDensity.current) { DialRise.toPx() }
    Row(
        Modifier.graphicsLayer {
                alpha = fade.value.coerceIn(0f, 1f)
                translationY = (1f - move.value) * rise
                scaleX = 0.72f + 0.28f * move.value
                scaleY = scaleX
                transformOrigin = androidx.compose.ui.graphics.TransformOrigin(1f, 0.5f)
            }
            .pressScale(source, 0.94f)
            .clip(CircleShape)
            .background(scheme.primaryContainer)
            .clickable(
                interactionSource = source,
                indication = ripple(),
                enabled = open,
                role = androidx.compose.ui.semantics.Role.Button,
                onClick = tapped(action = onClick),
            )
            .heightIn(min = if (compact) Dim.touch else Dim.dial)
            .padding(start = Space.xl, end = Space.xxl)
            .then(if (d.tag.isNotEmpty()) Modifier.testTag(d.tag) else Modifier),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Icon(d.icon, null, tint = scheme.onPrimaryContainer, modifier = Modifier.size(Dim.icon))
        Spacer(Modifier.size(Space.m))
        Text(
            d.label,
            style = MaterialTheme.typography.titleMedium,
            color = scheme.onPrimaryContainer,
            maxLines = 1,
        )
    }
}

// 速拨令牌：入场上浮距离与逐项错峰
private val DialRise = 24.dp
private const val DialStagger = 30L
// 屏幕高度低于这个值（dp）时速拨改用紧凑排列
private const val DialCompactHeight = 560

// 回到顶部：滚过多少项才出现；底栏收起不到这个比例（正在往回划）才显示
private const val ToTopAfter = 12
private const val ToTopAfterFeed = 8
private val ToTopRevealDp = 56.dp
private val ToTopDismissDp = 420.dp

// 主按钮：点按新建，长按展开竖排速拨；展开时圆角变大并旋转为关闭
@Composable
private fun Fab(
    open: Boolean,
    isTodo: Boolean,
    modifier: Modifier,
    onClick: () -> Unit,
    onLongClick: () -> Unit,
) {
    val scheme = MaterialTheme.colorScheme
    val source = remember { com.tomato.miaoji.ui.kit.HeldInteractionSource() }
    val rot by
        animateFloatAsState(
            if (open) 135f else if (isTodo) 90f else 0f,
            Motion.defaultSpatial(),
            label = "fabr",
        )
    val corner by
        animateDpAsState(if (open) Radius.xxl else Radius.l, Motion.fastSpatial(), label = "fabc")
    val bg by
        androidx.compose.animation.animateColorAsState(
            if (open) scheme.primary else scheme.primaryContainer,
            Motion.defaultEffects(),
            label = "fabbg",
        )
    val fg by
        androidx.compose.animation.animateColorAsState(
            if (open) scheme.onPrimary else scheme.onPrimaryContainer,
            Motion.defaultEffects(),
            label = "fabfg",
        )
    val shape = RoundedCornerShape(corner)
    FloatingActionButton(
        onClick = onClick,
        modifier =
            modifier
                .sharedContainer("fab", shape)
                .pressScale(source, 0.9f)
                .onLongPress(onLongClick),
        shape = shape,
        containerColor = bg,
        contentColor = fg,
        interactionSource = source,
    ) {
        Icon(
            Icons.Rounded.Add,
            if (isTodo) "新建待办" else "新建笔记，长按查看更多",
            modifier = Modifier.size(Dim.icon).graphicsLayer { rotationZ = rot },
        )
    }
}
