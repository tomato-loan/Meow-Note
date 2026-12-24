@file:OptIn(androidx.compose.material3.ExperimentalMaterial3ExpressiveApi::class)

package com.tomato.miaoji.ui.screens.feed

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.scaleIn
import androidx.compose.animation.scaleOut
import androidx.compose.animation.togetherWith
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.lazy.grid.GridCells
import androidx.compose.foundation.lazy.grid.GridItemSpan
import androidx.compose.foundation.lazy.grid.LazyVerticalGrid
import androidx.compose.foundation.lazy.staggeredgrid.LazyVerticalStaggeredGrid
import androidx.compose.foundation.lazy.staggeredgrid.StaggeredGridCells
import androidx.compose.foundation.lazy.staggeredgrid.StaggeredGridItemSpan
import androidx.compose.foundation.lazy.staggeredgrid.rememberLazyStaggeredGridState
import androidx.compose.foundation.pager.HorizontalPager
import androidx.compose.foundation.pager.PagerState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.ArrowBack
import androidx.compose.material.icons.rounded.Forum
import androidx.compose.material.icons.rounded.GridView
import androidx.compose.material.icons.rounded.Group
import androidx.compose.material.icons.rounded.NewReleases
import androidx.compose.material.icons.rounded.Notifications
import androidx.compose.material.icons.rounded.NotificationsNone
import androidx.compose.material.icons.rounded.Search
import androidx.compose.material.icons.rounded.Tag
import androidx.compose.material.icons.rounded.ViewAgenda
import androidx.compose.material3.Badge
import androidx.compose.material3.BadgedBox
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.pulltorefresh.PullToRefreshBox
import androidx.compose.material3.pulltorefresh.PullToRefreshDefaults
import androidx.compose.material3.pulltorefresh.rememberPullToRefreshState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.layout.onSizeChanged
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.selected
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import com.tomato.miaoji.MiaojiApp
import com.tomato.miaoji.data.FeedTopic
import com.tomato.miaoji.ui.LocalNav
import com.tomato.miaoji.ui.Route
import com.tomato.miaoji.ui.kit.Buzz
import com.tomato.miaoji.ui.kit.EmptyState
import com.tomato.miaoji.ui.kit.FilledTonalButton
import com.tomato.miaoji.ui.kit.IconButton
import com.tomato.miaoji.ui.kit.MorphIcon
import com.tomato.miaoji.ui.kit.pressScale
import com.tomato.miaoji.ui.kit.rememberBuzz
import com.tomato.miaoji.ui.kit.rise
import com.tomato.miaoji.ui.kit.tapped
import com.tomato.miaoji.ui.theme.Dim
import com.tomato.miaoji.ui.theme.Motion
import com.tomato.miaoji.ui.theme.Radius
import com.tomato.miaoji.ui.theme.Space
import com.tomato.miaoji.ui.kit.Fmt
import androidx.compose.material.icons.rounded.Schedule
import androidx.compose.material.icons.rounded.LocalFireDepartment
import com.tomato.miaoji.ui.screens.counter
import kotlinx.coroutines.launch

/**
 * 喵见当前分区列表的滚动情况，交给首页：顶栏随它上隐、回到顶部按钮据它出现并滚回顶端。
 * 每个分区列表出现时把自己挂上来，换分区后由新列表接替。
 */
class FeedScroll {
    var index by mutableStateOf({ 0 })
    var offset by mutableStateOf({ 0 })
    var toTop: suspend (Boolean) -> Unit = {}
}

@Composable
private fun AttachScroll(scroll: FeedScroll?, index: () -> Int, offset: () -> Int, toTop: suspend (Boolean) -> Unit) {
    if (scroll == null) return
    androidx.compose.runtime.DisposableEffect(scroll) {
        scroll.index = index
        scroll.offset = offset
        scroll.toTop = toTop
        onDispose {}
    }
}

val FeedTabs = listOf("最新", "关注", "话题")
private val FeedTabIcons = listOf(Icons.Rounded.NewReleases, Icons.Rounded.Group, Icons.Rounded.Tag)

/**
 * 喵见的三个分区：最新、关注、话题。都在同一页里操作：点顶部三段连体按钮原地换内容，不能左右滑动翻页。
 * 换分区时旧内容稍微缩小淡出、新内容从略小处浮起（M3 淡入穿透），每个分区的滚动位置各自保留。
 */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun FeedPages(tab: Int, top: Dp, wide: Boolean, onTab: (Int) -> Unit, modifier: Modifier = Modifier, scroll: FeedScroll? = null) {
    val app = MiaojiApp.instance
    val settings by app.prefs.settings.collectAsState()
    val user by app.account.user.collectAsState()
    val holder = androidx.compose.runtime.saveable.rememberSaveableStateHolder()
    val reduce = com.tomato.miaoji.ui.LocalReduceMotion.current
    var topicsByLatest by androidx.compose.runtime.saveable.rememberSaveable { mutableStateOf(false) }
    val density = androidx.compose.ui.platform.LocalDensity.current
    var barH by remember { mutableStateOf(FeedBarGuess) }
    // 分区按钮条不再放进每个分区的列表里（换分区时整条跟着内容淡出又浮起，看着像闪了一下），
    // 而是浮在三个分区之上只画一份：位置跟随当前分区列表的滚动，换分区时按钮条原地不动，只有选中块滑过去
    Box(modifier.fillMaxSize()) {
    CompositionLocalProvider(LocalFeedBar provides barH) {
    androidx.compose.animation.AnimatedContent(
        tab,
        modifier = Modifier.fillMaxSize(),
        transitionSpec = {
            if (reduce) androidx.compose.animation.EnterTransition.None togetherWith androidx.compose.animation.ExitTransition.None
            else
                (fadeIn(androidx.compose.animation.core.tween(210, delayMillis = 90, easing = com.tomato.miaoji.ui.theme.Easing.emphasizedDecelerate)) +
                        scaleIn(Motion.defaultSpatial(), initialScale = 0.96f))
                    .togetherWith(fadeOut(androidx.compose.animation.core.tween(90, easing = com.tomato.miaoji.ui.theme.Easing.emphasizedAccelerate)))
        },
        label = "feedTab",
    ) { p ->
        holder.SaveableStateProvider("feed-tab-$p") {
            val pageMod = Modifier.fillMaxSize()
            when (p) {
                0 -> PostStream(pageMod, top, wide, settings.feedGrid, 0, onTab, key = "latest", scroll = scroll) { c -> app.feed.latest(c) }
                1 ->
                    if (user == null) SignInHint(pageMod, top, onTab, scroll)
                    else
                        PostStream(pageMod, top, wide, settings.feedGrid, 1, onTab, key = "following:${user?.id}", emptyText = "还没有分享的日记", scroll = scroll) { c ->
                            app.feed.following(c)
                        }
                else -> TopicsPage(pageMod, top, wide, onTab, scroll, topicsByLatest)
            }
        }
    }
    }
    val buzz = rememberBuzz()
    val sc = scroll
    Box(
        Modifier.fillMaxWidth()
            .padding(start = Space.l, end = Space.l)
            .onSizeChanged { barH = with(density) { it.height.toDp() } }
            .graphicsLayer {
                // 列表第 0 项是顶部留白、第 1 项是按钮条占位；滚过占位后按钮条随之移出屏幕
                val i = sc?.index?.invoke() ?: 0
                val o = (sc?.offset?.invoke() ?: 0).toFloat()
                translationY =
                    when (i) {
                        0 -> top.toPx() - o
                        1 -> -o
                        else -> -size.height - top.toPx()
                    }
            }
            .testTag("feed_tab_bar")
    ) {
        FeedTabBar(tab, onTab) {
            androidx.compose.animation.AnimatedContent(
                tab == 2,
                transitionSpec = {
                    (scaleIn(Motion.fastSpatial(), initialScale = 0.6f) + fadeIn(Motion.fastEffects()))
                        .togetherWith(scaleOut(Motion.fastSpatial(), targetScale = 0.6f) + fadeOut(Motion.fastEffects()))
                },
                label = "feedBarAction",
            ) { topics ->
                if (topics)
                    IconButton(
                        onClick = {
                            buzz(Buzz.Segment)
                            topicsByLatest = !topicsByLatest
                        },
                        modifier = Modifier.testTag("feed_topic_sort"),
                    ) {
                        MorphIcon(
                            if (topicsByLatest) Icons.Rounded.Schedule else Icons.Rounded.LocalFireDepartment,
                            if (topicsByLatest) "按最近更新排序，点按改为按热度" else "按热度排序，点按改为按最近更新",
                            tint = MaterialTheme.colorScheme.onSurfaceVariant,
                        )
                    }
                else {
                    val grid = settings.feedGrid
                    IconButton(
                        onClick = {
                            buzz(Buzz.Segment)
                            app.prefs.update { it.copy(feedGrid = !grid) }
                        },
                        modifier = Modifier.testTag("feed_layout_toggle"),
                    ) {
                        MorphIcon(
                            if (grid) Icons.Rounded.ViewAgenda else Icons.Rounded.GridView,
                            if (grid) "切换为列表" else "切换为宫格",
                            tint = MaterialTheme.colorScheme.onSurfaceVariant,
                        )
                    }
                }
            }
        }
    }
    }
}

// 分区按钮条的高度：各分区列表里留出同样高的占位
private val LocalFeedBar = androidx.compose.runtime.staticCompositionLocalOf { FeedBarGuess }
private val FeedBarGuess = 52.dp

@Composable
private fun FeedBarSpace() {
    Spacer(Modifier.fillMaxWidth().height(LocalFeedBar.current))
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun PostStream(
    modifier: Modifier,
    top: Dp,
    wide: Boolean,
    grid: Boolean,
    page: Int,
    onTab: (Int) -> Unit,
    key: String,
    emptyText: String = "还没有分享的日记",
    scroll: FeedScroll? = null,
    load: suspend (String) -> com.tomato.miaoji.data.FeedPage<com.tomato.miaoji.data.FeedPost>,
) {
    val app = MiaojiApp.instance
    val scope = rememberCoroutineScope()
    val paged = rememberPaged(key) { load(it) }
    val removed by app.feed.removed.collectAsState()
    val patches by app.feed.patches.collectAsState()
    val state = rememberLazyStaggeredGridState()
    AttachScroll(scroll, { state.firstVisibleItemIndex }, { state.firstVisibleItemScrollOffset }) { r ->
        if (r) state.scrollToItem(0) else state.animateScrollToItem(0)
    }
    val pull = rememberPullToRefreshState()
    PullToRefreshBox(
        isRefreshing = paged.refreshing,
        onRefresh = { scope.launch { paged.refresh() } },
        state = pull,
        modifier = modifier,
        indicator = {
            PullToRefreshDefaults.LoadingIndicator(
                state = pull,
                isRefreshing = paged.refreshing,
                // 指示器落在分区按钮条下方，不被浮在上面的按钮条挡住
                modifier = Modifier.align(Alignment.TopCenter).padding(top = top + LocalFeedBar.current),
                containerColor = Color.Transparent,
                elevation = 0.dp,
            )
        },
    ) {
        val cells =
            if (grid) StaggeredGridCells.Adaptive(if (wide) 220.dp else 156.dp)
            else StaggeredGridCells.Adaptive(if (wide) 420.dp else 600.dp)
        LazyVerticalStaggeredGrid(
            columns = cells,
            state = state,
            modifier = Modifier.fillMaxSize().testTag("feed_list"),
            contentPadding = FeedGridPadding,
            verticalItemSpacing = Space.m,
            horizontalArrangement = Arrangement.spacedBy(Space.m),
        ) {
            item(key = "top", span = StaggeredGridItemSpan.FullLine) { Spacer(Modifier.height(top)) }
            item(key = "bar", span = StaggeredGridItemSpan.FullLine) { FeedBarSpace() }
            if (!paged.loaded && paged.loading)
                items(6, key = { "sk$it" }) { Skeleton(it, grid) }
            else if (!paged.loaded && paged.error != null)
                item(key = "err", span = StaggeredGridItemSpan.FullLine) {
                    ErrorBlock(paged.error!!, { scope.launch { paged.refresh() } })
                }
            else
                postItems(
                    paged,
                    grid,
                    removed,
                    patch = { p -> patches[p.id]?.let { q -> p.copy(likes = q.likes, liked = q.liked, favs = q.favs, faved = q.faved, comments = q.comments) } ?: p },
                    empty = { EmptyState(Icons.Rounded.Forum, emptyText, Modifier.padding(top = Space.x5)) },
                    onMore = { scope.launch { paged.more() } },
                    onRetry = { scope.launch { if (paged.items.isEmpty()) paged.refresh() else paged.more() } },
                )
        }
    }
}

// 列表顶部：最新、关注、话题三段连体按钮（M3 Expressive 按钮组），右侧是宫格、列表切换
@Composable
fun FeedTabBar(page: Int, onTab: (Int) -> Unit, trailing: (@Composable () -> Unit)? = null) {
    Row(
        Modifier.fillMaxWidth().padding(bottom = Space.xs),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        com.tomato.miaoji.ui.kit.ConnectedChoice(
            FeedTabs,
            page,
            onSelect = onTab,
            modifier = Modifier.weight(1f).widthIn(max = 420.dp),
            icons = FeedTabIcons,
            tagPrefix = "feed_tab",
        )
        if (trailing != null) {
            Spacer(Modifier.width(Space.xs))
            trailing()
        }
    }
}

// 首次加载的占位：与真实卡片同形，按顺序轻轻呼吸
@Composable
private fun Skeleton(i: Int, grid: Boolean) {
    val t = androidx.compose.animation.core.rememberInfiniteTransition(label = "sk")
    val a by
        t.animateFloat(
            0.5f,
            1f,
            androidx.compose.animation.core.infiniteRepeatable(
                androidx.compose.animation.core.tween(900, delayMillis = i * 80),
                androidx.compose.animation.core.RepeatMode.Reverse,
            ),
            label = "ska",
        )
    val h = if (grid) listOf(220, 160, 190, 240, 170, 210)[i % 6].dp else 132.dp
    Box(
        Modifier.fillMaxWidth()
            .height(h)
            .graphicsLayer { alpha = a }
            .clip(RoundedCornerShape(Radius.lx))
            .background(MaterialTheme.colorScheme.surfaceContainerHigh)
    )
}

@Composable
private fun SignInHint(modifier: Modifier, top: Dp, onTab: (Int) -> Unit, scroll: FeedScroll? = null) {
    val nav = LocalNav.current
    AttachScroll(scroll, { 0 }, { 0 }) {}
    Column(modifier.padding(top = top).padding(FeedGridPadding), horizontalAlignment = Alignment.CenterHorizontally) {
        FeedBarSpace()
        EmptyState(Icons.Rounded.Group, "登录后查看关注的人的日记", Modifier.padding(top = Space.x5)) {
            FilledTonalButton(onClick = tapped { nav.go(Route.Auth()) }) { Text("登录") }
        }
    }
}

// 话题：右上角按钮在“热度”与“最新”两种排序间切换（图标随之形变），排在第一的话题放成大封面卡，
// 其余话题是一组连体圆角行：左侧封面方块、右侧话题名与篇数或最近更新；换排序时各行带弹簧滑到新位置
@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun TopicsPage(modifier: Modifier, top: Dp, wide: Boolean, onTab: (Int) -> Unit, scroll: FeedScroll?, byLatest: Boolean) {
    val app = MiaojiApp.instance
    val scope = rememberCoroutineScope()
    val buzz = rememberBuzz()
    var topics by remember { mutableStateOf<List<FeedTopic>?>(null) }
    var error by remember { mutableStateOf<String?>(null) }
    var refreshing by remember { mutableStateOf(false) }
    suspend fun load() {
        try {
            topics = app.feed.topics()
            error = null
        } catch (e: com.tomato.miaoji.data.ApiException) {
            error = e.message
        }
    }
    LaunchedEffect(Unit) { load() }
    val pull = rememberPullToRefreshState()
    val sorted =
        remember(topics, byLatest) {
            topics?.let { l -> if (byLatest) l.sortedByDescending { it.last } else l.sortedByDescending { it.posts } }
        }
    PullToRefreshBox(
        isRefreshing = refreshing,
        onRefresh = {
            scope.launch {
                refreshing = true
                load()
                refreshing = false
            }
        },
        state = pull,
        modifier = modifier,
        indicator = {
            PullToRefreshDefaults.LoadingIndicator(
                state = pull,
                isRefreshing = refreshing,
                // 指示器落在分区按钮条下方，不被浮在上面的按钮条挡住
                modifier = Modifier.align(Alignment.TopCenter).padding(top = top + LocalFeedBar.current),
                containerColor = Color.Transparent,
                elevation = 0.dp,
            )
        },
    ) {
        val listState = androidx.compose.foundation.lazy.rememberLazyListState()
        AttachScroll(scroll, { listState.firstVisibleItemIndex }, { listState.firstVisibleItemScrollOffset }) { r ->
            if (r) listState.scrollToItem(0) else listState.animateScrollToItem(0)
        }
        androidx.compose.foundation.lazy.LazyColumn(
            Modifier.fillMaxSize().testTag("feed_topics"),
            state = listState,
            contentPadding = FeedGridPadding,
        ) {
            item(key = "top") { Spacer(Modifier.height(top)) }
            item(key = "bar") { FeedBarSpace() }
            val list = sorted
            when {
                list == null && error != null ->
                    item(key = "err") { ErrorBlock(error!!, { scope.launch { load() } }) }
                list == null ->
                    item(key = "busy") {
                        Box(Modifier.fillMaxWidth().padding(Space.x5), contentAlignment = Alignment.Center) {
                            com.tomato.miaoji.ui.kit.BusyBlock()
                        }
                    }
                list.isEmpty() ->
                    item(key = "empty") {
                        EmptyState(Icons.Rounded.Tag, "还没有话题", Modifier.padding(top = Space.x5))
                    }
                else -> {
                    item(key = "hero") {
                        androidx.compose.animation.AnimatedContent(
                            list.first(),
                            modifier = Modifier.padding(top = Space.xs, bottom = Space.m),
                            transitionSpec = {
                                (fadeIn(Motion.defaultEffects()) + scaleIn(Motion.defaultSpatial(), initialScale = 0.94f))
                                    .togetherWith(fadeOut(Motion.fastEffects()))
                            },
                            contentKey = { it.name },
                            label = "topicHero",
                        ) { t -> TopicHero(t, byLatest) }
                    }
                    val rest = list.drop(1)
                    items(rest.size, key = { "t-" + rest[it].name }) { i ->
                        TopicRow(
                            rest[i],
                            i,
                            first = i == 0,
                            last = i == rest.lastIndex,
                            byLatest = byLatest,
                            modifier = Modifier.animateItem(fadeInSpec = null, fadeOutSpec = null, placementSpec = Motion.offsetSpatial),
                        )
                    }
                }
            }
        }
    }
}

@Composable
private fun TopicHero(t: FeedTopic, byLatest: Boolean) {
    val nav = LocalNav.current
    val source = remember { com.tomato.miaoji.ui.kit.HeldInteractionSource() }
    val scheme = MaterialTheme.colorScheme
    val corner = com.tomato.miaoji.ui.kit.pressCorner(source, Radius.xxl, Radius.l)
    Box(
        Modifier.fillMaxWidth()
            .aspectRatio(1.9f)
            .rise(0, "hero-" + t.name)
            .pressScale(source, 0.97f)
            .clip(RoundedCornerShape(corner))
            .background(scheme.primaryContainer)
            .clickable(source, null, onClick = tapped { nav.go(Route.FeedTopic(t.name)) })
            .semantics { contentDescription = "话题 ${t.name}，${t.posts} 篇日记" }
    ) {
        if (t.cover.isNotEmpty()) {
            FeedImage(t.coverUid, t.cover, 1080, Modifier.fillMaxSize())
            Box(Modifier.fillMaxSize().background(coverScrim(Color.Black)))
        }
        val fg = if (t.cover.isNotEmpty()) Color.White else scheme.onPrimaryContainer
        Text(
            if (byLatest) "最新" else "最热",
            style = MaterialTheme.typography.labelLarge,
            color = scheme.onTertiary,
            modifier =
                Modifier.align(Alignment.TopStart)
                    .padding(Space.l)
                    .clip(CircleShape)
                    .background(scheme.tertiary)
                    .padding(horizontal = Space.m, vertical = Space.xs),
        )
        Column(Modifier.align(Alignment.BottomStart).padding(Space.xl)) {
            Text(
                "#" + t.name,
                style = MaterialTheme.typography.headlineLarge,
                fontWeight = FontWeight.Black,
                color = fg,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
            )
            Text(
                if (byLatest && t.last > 0) "${Fmt.relative(t.last * 1000)} 更新" else "${t.posts} 篇日记",
                style = MaterialTheme.typography.titleSmall,
                color = fg.copy(alpha = 0.86f),
            )
        }
    }
}

@Composable
private fun TopicRow(t: FeedTopic, index: Int, first: Boolean, last: Boolean, byLatest: Boolean, modifier: Modifier) {
    val nav = LocalNav.current
    val source = remember { com.tomato.miaoji.ui.kit.HeldInteractionSource() }
    val scheme = MaterialTheme.colorScheme
    val outer = Radius.xl
    val inner = com.tomato.miaoji.ui.kit.pressCorner(source, Radius.xs, Radius.l)
    val shape =
        RoundedCornerShape(
            topStart = if (first) outer else inner,
            topEnd = if (first) outer else inner,
            bottomStart = if (last) outer else inner,
            bottomEnd = if (last) outer else inner,
        )
    Row(
        modifier
            .padding(bottom = 3.dp)
            .fillMaxWidth()
            .rise(index + 1, "t-" + t.name)
            .pressScale(source, 0.98f)
            .clip(shape)
            .background(scheme.surfaceContainerLow)
            .clickable(source, androidx.compose.material3.ripple(), onClick = tapped { nav.go(Route.FeedTopic(t.name)) })
            .padding(Space.m)
            .semantics(mergeDescendants = true) {},
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Box(
            Modifier.size(56.dp).clip(RoundedCornerShape(Radius.l)).background(scheme.secondaryContainer),
            contentAlignment = Alignment.Center,
        ) {
            if (t.cover.isNotEmpty()) FeedImage(t.coverUid, t.cover, 240, Modifier.fillMaxSize())
            else
                Text(
                    "#",
                    style = MaterialTheme.typography.headlineSmall,
                    fontWeight = FontWeight.Black,
                    color = scheme.onSecondaryContainer,
                )
        }
        Column(Modifier.weight(1f).padding(start = Space.l)) {
            Text(
                t.name,
                style = MaterialTheme.typography.titleMedium,
                fontWeight = FontWeight.Bold,
                color = scheme.onSurface,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
            )
            androidx.compose.animation.AnimatedContent(
                byLatest,
                transitionSpec = { counter(!byLatest) },
                label = "topicMeta",
            ) { latest ->
                Text(
                    if (latest && t.last > 0) "${Fmt.relative(t.last * 1000)} 更新" else "${t.posts} 篇日记",
                    style = MaterialTheme.typography.bodyMedium,
                    color = scheme.onSurfaceVariant,
                    maxLines = 1,
                )
            }
        }
    }
}

/** 顶栏右侧在喵见模式下的两枚按钮：消息（带未读数）与搜索。 */
@Composable
fun FeedHeaderActions(onNotices: () -> Unit, onSearch: () -> Unit) {
    val unread by MiaojiApp.instance.feed.unread.collectAsState()
    val scheme = MaterialTheme.colorScheme
    IconButton(onClick = tapped(action = onNotices), modifier = Modifier.testTag("feed_notices_button")) {
        BadgedBox(
            badge = {
                AnimatedVisibility(unread > 0, enter = scaleIn(Motion.bouncy()) + fadeIn(), exit = scaleOut() + fadeOut()) {
                    Badge { Text(if (unread > 99) "99+" else "$unread") }
                }
            }
        ) {
            Icon(
                if (unread > 0) Icons.Rounded.Notifications else Icons.Rounded.NotificationsNone,
                if (unread > 0) "消息，$unread 条未读" else "消息",
                tint = if (unread > 0) scheme.primary else scheme.onSurfaceVariant,
            )
        }
    }
    IconButton(onClick = tapped(action = onSearch), modifier = Modifier.testTag("feed_search_button")) {
        Icon(Icons.Rounded.Search, "搜索喵见", tint = scheme.onSurfaceVariant)
    }
}
