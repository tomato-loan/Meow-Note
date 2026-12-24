@file:OptIn(androidx.compose.material3.ExperimentalMaterial3ExpressiveApi::class)

package com.tomato.miaoji.ui.screens.feed

import com.tomato.miaoji.ui.kit.centeredDigits
import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.SizeTransform
import androidx.compose.animation.scaleIn
import androidx.compose.animation.scaleOut
import androidx.compose.animation.animateContentSize
import androidx.compose.foundation.verticalScroll
import androidx.compose.foundation.relocation.bringIntoViewRequester
import androidx.compose.ui.focus.onFocusEvent
import androidx.compose.ui.semantics.stateDescription
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.togetherWith
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBars
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.windowInsetsPadding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.staggeredgrid.LazyVerticalStaggeredGrid
import androidx.compose.foundation.lazy.staggeredgrid.StaggeredGridCells
import androidx.compose.foundation.lazy.staggeredgrid.StaggeredGridItemSpan
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.ArrowBack
import androidx.compose.material.icons.rounded.Bookmark
import androidx.compose.material.icons.rounded.ChatBubble
import androidx.compose.material.icons.rounded.Close
import androidx.compose.material.icons.rounded.DoneAll
import androidx.compose.material.icons.rounded.Favorite
import androidx.compose.material.icons.rounded.Forum
import androidx.compose.material.icons.rounded.GridView
import androidx.compose.material.icons.rounded.NotificationsNone
import androidx.compose.material.icons.rounded.PersonAdd
import androidx.compose.material.icons.rounded.Reply
import androidx.compose.material.icons.rounded.Search
import androidx.compose.material.icons.rounded.SearchOff
import androidx.compose.material.icons.rounded.Tag
import androidx.compose.material.icons.rounded.ViewAgenda
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextField
import androidx.compose.material3.TextFieldDefaults
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateListOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.LocalSoftwareKeyboardController
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.semantics.selected
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.tomato.miaoji.MiaojiApp
import com.tomato.miaoji.data.ApiException
import com.tomato.miaoji.data.FeedNotice
import com.tomato.miaoji.data.FeedPerson
import com.tomato.miaoji.data.FeedPost
import com.tomato.miaoji.data.Note
import com.tomato.miaoji.data.NoticeKind
import com.tomato.miaoji.ui.LocalNav
import com.tomato.miaoji.ui.Route
import com.tomato.miaoji.ui.kit.Busy
import com.tomato.miaoji.ui.kit.Buzz
import com.tomato.miaoji.ui.kit.EmptyState
import com.tomato.miaoji.ui.kit.Fmt
import com.tomato.miaoji.ui.kit.IconButton
import com.tomato.miaoji.ui.kit.MiaoSheet
import com.tomato.miaoji.ui.kit.MorphIcon
import com.tomato.miaoji.ui.kit.PageScaffold
import com.tomato.miaoji.ui.kit.TextButton
import com.tomato.miaoji.ui.kit.pageColor
import com.tomato.miaoji.ui.kit.rememberBuzz
import com.tomato.miaoji.ui.kit.rememberSheetState
import com.tomato.miaoji.ui.kit.rise
import com.tomato.miaoji.ui.kit.pressScale
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.animation.slideInVertically
import com.tomato.miaoji.ui.kit.tapped
import com.tomato.miaoji.ui.theme.Dim
import com.tomato.miaoji.ui.theme.Motion
import com.tomato.miaoji.ui.theme.Radius
import com.tomato.miaoji.ui.theme.Space
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.ui.semantics.liveRegion
import androidx.compose.material.icons.rounded.ChatBubbleOutline
import androidx.compose.material.icons.rounded.Check
import androidx.compose.foundation.selection.toggleable
import androidx.compose.foundation.border

// ---------- 话题页 ----------

@Composable
fun FeedTopicScreen(name: String) {
    val app = MiaojiApp.instance
    val scope = rememberCoroutineScope()
    val buzz = rememberBuzz()
    val settings by app.prefs.settings.collectAsState()
    val removed by app.feed.removed.collectAsState()
    val patches by app.feed.patches.collectAsState()
    var total by remember(name) { mutableIntStateOf(-1) }
    val paged = rememberPaged("topic:$name") { c -> app.feed.topic(name, c).also { if (c.isEmpty()) total = it.second }.first }
    val grid = settings.feedGrid
    PostGridPage(
        title = "#$name",
        subtitle = if (total >= 0) "$total 篇日记" else null,
        grid = grid,
        onGrid = {
            buzz(Buzz.Segment)
            app.prefs.update { it.copy(feedGrid = !grid) }
        },
    ) {
        if (!paged.loaded && paged.error != null)
            item(span = StaggeredGridItemSpan.FullLine) { ErrorBlock(paged.error!!, { scope.launch { paged.refresh() } }) }
        else
            postItems(
                paged,
                grid,
                removed,
                patch = { x -> patches[x.id]?.let { q -> x.copy(likes = q.likes, liked = q.liked, favs = q.favs, faved = q.faved, comments = q.comments) } ?: x },
                empty = { EmptyState(Icons.Rounded.Tag, "这个话题还没有日记", Modifier.padding(top = Space.x5)) },
                onMore = { scope.launch { paged.more() } },
                onRetry = { scope.launch { if (paged.items.isEmpty()) paged.refresh() else paged.more() } },
            )
    }
}

@Composable
private fun PostGridPage(
    title: String,
    subtitle: String?,
    grid: Boolean,
    onGrid: () -> Unit,
    content: androidx.compose.foundation.lazy.staggeredgrid.LazyStaggeredGridScope.() -> Unit,
) {
    val nav = LocalNav.current
    Column(Modifier.fillMaxSize().background(pageColor())) {
        Row(
            Modifier.fillMaxWidth().windowInsetsPadding(WindowInsets.statusBars).heightIn(min = Dim.bar).padding(horizontal = Space.xs),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            IconButton(onClick = tapped(Buzz.Back) { nav.back() }) { Icon(Icons.AutoMirrored.Rounded.ArrowBack, "返回") }
            Column(Modifier.weight(1f).padding(start = Space.xs)) {
                Text(title, style = MaterialTheme.typography.titleLarge, fontWeight = FontWeight.Black, maxLines = 1, overflow = TextOverflow.Ellipsis)
                if (subtitle != null) Text(subtitle, style = MaterialTheme.typography.labelMedium, color = MaterialTheme.colorScheme.onSurfaceVariant)
            }
            IconButton(onClick = onGrid) {
                MorphIcon(if (grid) Icons.Rounded.ViewAgenda else Icons.Rounded.GridView, if (grid) "切换为列表" else "切换为宫格")
            }
        }
        LazyVerticalStaggeredGrid(
            columns = if (grid) StaggeredGridCells.Adaptive(156.dp) else StaggeredGridCells.Adaptive(600.dp),
            modifier = Modifier.fillMaxSize(),
            contentPadding = PaddingValues(start = Space.l, end = Space.l, top = Space.s, bottom = Space.x6),
            verticalItemSpacing = Space.m,
            horizontalArrangement = Arrangement.spacedBy(Space.m),
            content = content,
        )
    }
}

// ---------- 搜索 ----------

@Composable
fun FeedSearchScreen(initial: String) {
    val app = MiaojiApp.instance
    val nav = LocalNav.current
    val scope = rememberCoroutineScope()
    val keyboard = LocalSoftwareKeyboardController.current
    val settings by app.prefs.settings.collectAsState()
    val patches by app.feed.patches.collectAsState()
    var q by rememberSaveable { mutableStateOf(initial) }
    var submitted by rememberSaveable { mutableStateOf(initial) }
    var people by remember { mutableStateOf<List<FeedPerson>>(emptyList()) }
    val focus = remember { FocusRequester() }
    val history = remember { mutableStateListOf<String>().apply { addAll(searchHistory()) } }
    LaunchedEffect(Unit) { if (initial.isEmpty()) runCatching { focus.requestFocus() } }
    val paged =
        rememberPaged("search:$submitted") { c ->
            if (submitted.isBlank()) com.tomato.miaoji.data.FeedPage(emptyList(), "")
            else app.feed.search(submitted, c).also { if (c.isEmpty()) people = it.second }.first
        }
    // 输入停顿 400 毫秒后自动搜索
    LaunchedEffect(q) {
        delay(400)
        if (q.trim() != submitted) submitted = q.trim()
    }
    fun commit(v: String) {
        val t = v.trim()
        if (t.isEmpty()) return
        q = t
        submitted = t
        keyboard?.hide()
        history.remove(t)
        history.add(0, t)
        while (history.size > 10) history.removeAt(history.lastIndex)
        saveHistory(history)
    }
    Column(Modifier.fillMaxSize().background(pageColor()).testTag("feed_search_screen")) {
        Row(
            Modifier.fillMaxWidth().windowInsetsPadding(WindowInsets.statusBars).padding(horizontal = Space.xs, vertical = Space.s),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            IconButton(onClick = tapped(Buzz.Back) { nav.back() }) { Icon(Icons.AutoMirrored.Rounded.ArrowBack, "返回") }
            TextField(
                q,
                { q = it.take(40) },
                placeholder = { Text("搜索日记、话题或喵友") },
                singleLine = true,
                leadingIcon = { Icon(Icons.Rounded.Search, null) },
                trailingIcon = {
                    if (q.isNotEmpty())
                        IconButton(onClick = { q = ""; submitted = ""; runCatching { focus.requestFocus() } }) { Icon(Icons.Rounded.Close, "清空") }
                },
                shape = CircleShape,
                colors =
                    TextFieldDefaults.colors(
                        focusedIndicatorColor = Color.Transparent,
                        unfocusedIndicatorColor = Color.Transparent,
                        focusedContainerColor = MaterialTheme.colorScheme.surfaceContainerHigh,
                        unfocusedContainerColor = MaterialTheme.colorScheme.surfaceContainerHigh,
                    ),
                keyboardOptions = KeyboardOptions(imeAction = ImeAction.Search),
                keyboardActions = KeyboardActions(onSearch = { commit(q) }),
                modifier = Modifier.weight(1f).padding(end = Space.s).focusRequester(focus).testTag("feed_search_input"),
            )
        }
        // 未搜索 ⇄ 结果：整块交叉淡入并轻轻上浮；每次搜到新结果，喵友卡片从左到右依次弹入，日记卡片随后依次浮起
        val reduce = com.tomato.miaoji.ui.LocalReduceMotion.current
        androidx.compose.animation.AnimatedContent(
            submitted,
            modifier = Modifier.fillMaxSize(),
            transitionSpec = {
                if (reduce) androidx.compose.animation.EnterTransition.None togetherWith androidx.compose.animation.ExitTransition.None
                else
                    (fadeIn(Motion.defaultEffects()) + slideInVertically(Motion.defaultSpatial()) { it / 20 })
                        .togetherWith(fadeOut(Motion.fastEffects()))
            },
            contentKey = { it.isBlank() },
            label = "feedSearch",
        ) { sub ->
            if (sub.isBlank()) {
                Column(Modifier.fillMaxSize()) {
                    if (history.isNotEmpty()) {
                        Row(Modifier.fillMaxWidth().padding(start = Space.xl, end = Space.s, top = Space.s), verticalAlignment = Alignment.CenterVertically) {
                            Text("最近搜索", style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.Bold, modifier = Modifier.weight(1f))
                            TextButton(onClick = tapped { history.clear(); saveHistory(history) }) { Text("清除") }
                        }
                        FlowRow(Modifier.padding(horizontal = Space.l), horizontalArrangement = Arrangement.spacedBy(Space.s), verticalArrangement = Arrangement.spacedBy(Space.s)) {
                            history.forEachIndexed { i, h -> Box(Modifier.rise(i, "h-$h")) { TopicChip(h, onClick = { commit(h) }) } }
                        }
                    } else EmptyState(Icons.Rounded.Search, "试试搜一个话题", Modifier.padding(top = Space.x5))
                }
            } else {
                val grid = settings.feedGrid
                LazyVerticalStaggeredGrid(
                    columns = if (grid) StaggeredGridCells.Adaptive(156.dp) else StaggeredGridCells.Adaptive(600.dp),
                    modifier = Modifier.fillMaxSize(),
                    contentPadding = PaddingValues(start = Space.l, end = Space.l, bottom = Space.x6),
                    verticalItemSpacing = Space.m,
                    horizontalArrangement = Arrangement.spacedBy(Space.m),
                ) {
                    if (people.isNotEmpty())
                        item(key = "people", span = StaggeredGridItemSpan.FullLine) {
                            Column {
                                SearchSection("喵友", people.size)
                                LazyRow(
                                    horizontalArrangement = Arrangement.spacedBy(Space.m),
                                    contentPadding = PaddingValues(horizontal = Space.xxs),
                                ) {
                                    items(people.size, key = { people[it].author.id }) { i ->
                                        PersonCard(people[i], Modifier.personIn(i, submitted + people[i].author.id).animateItem())
                                    }
                                }
                                SearchSection("日记", null, Modifier.padding(top = Space.l))
                            }
                        }
                    if (!paged.loaded && paged.loading)
                        item(span = StaggeredGridItemSpan.FullLine) { Box(Modifier.fillMaxWidth().padding(Space.x5), contentAlignment = Alignment.Center) { Busy() } }
                    else if (!paged.loaded && paged.error != null)
                        item(span = StaggeredGridItemSpan.FullLine) { ErrorBlock(paged.error!!, { scope.launch { paged.refresh() } }) }
                    else
                        postItems(
                            paged,
                            grid,
                            emptySet(),
                            patch = { x -> patches[x.id]?.let { qq -> x.copy(likes = qq.likes, liked = qq.liked) } ?: x },
                            empty = { if (people.isEmpty()) EmptyState(Icons.Rounded.SearchOff, "没有找到“$submitted”相关的内容", Modifier.padding(top = Space.x5)) },
                            onMore = { scope.launch { paged.more() } },
                            onRetry = { scope.launch { if (paged.items.isEmpty()) paged.refresh() else paged.more() } },
                        )
                }
            }
        }
    }
}

// 结果分组标题：粗体名称，喵友带一枚计数胶囊
@Composable
private fun SearchSection(title: String, count: Int?, modifier: Modifier = Modifier) {
    val scheme = MaterialTheme.colorScheme
    Row(modifier.padding(horizontal = Space.xs, vertical = Space.s), verticalAlignment = Alignment.CenterVertically) {
        Text(title, style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.Bold)
        if (count != null)
            Box(
                Modifier.padding(start = Space.s).clip(CircleShape).background(scheme.secondaryContainer).padding(horizontal = Space.s, vertical = 2.dp),
                contentAlignment = Alignment.Center,
            ) {
                com.tomato.miaoji.ui.kit.RollingNumber(
                    count.toLong(),
                    style = MaterialTheme.typography.labelMedium.centeredDigits(),
                    color = scheme.onSecondaryContainer,
                    optical = false,
                )
            }
    }
}

// 喵友卡片入场：从略小、偏右处带弹簧弹到原位并淡入，一张比一张晚一点；同一组结果只播一次
@Composable
private fun Modifier.personIn(index: Int, key: String): Modifier {
    if (com.tomato.miaoji.ui.LocalReduceMotion.current) return this
    val p = remember(key) { androidx.compose.animation.core.Animatable(0f) }
    LaunchedEffect(key) {
        delay((index.coerceAtMost(6) * 45).toLong())
        p.animateTo(1f, Motion.bouncy())
    }
    return graphicsLayer {
        val v = p.value
        alpha = v.coerceIn(0f, 1f)
        val k = 0.82f + 0.18f * v
        scaleX = k
        scaleY = k
        translationX = (1f - v) * 32.dp.toPx()
    }
}

@Composable
private fun PersonCard(u: FeedPerson, modifier: Modifier = Modifier) {
    val nav = LocalNav.current
    val source = remember { com.tomato.miaoji.ui.kit.HeldInteractionSource() }
    val corner = com.tomato.miaoji.ui.kit.pressCorner(source, Radius.xl, Radius.l)
    Column(
        modifier
            .width(132.dp)
            .pressScale(source, 0.95f)
            .clip(RoundedCornerShape(corner))
            .background(MaterialTheme.colorScheme.surfaceContainerLow)
            .clickable(source, androidx.compose.material3.ripple(), onClick = tapped { nav.go(Route.FeedUser(u.author.id)) })
            .padding(Space.m),
        horizontalAlignment = Alignment.CenterHorizontally,
    ) {
        FeedAvatar(u.author, 56.dp)
        Text(u.author.nickname, style = MaterialTheme.typography.titleSmall, maxLines = 1, overflow = TextOverflow.Ellipsis, modifier = Modifier.padding(top = Space.s))
        Text("${u.followers} 粉丝", style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
        Spacer(Modifier.height(Space.s))
        FollowButton(u.author.id, u.following, compact = true)
    }
}

private fun searchHistory(): List<String> =
    MiaojiApp.instance.getSharedPreferences("feed", android.content.Context.MODE_PRIVATE)
        .getString("search_history", "")
        .orEmpty()
        .split('\n')
        .filter { it.isNotBlank() }

private fun saveHistory(h: List<String>) =
    MiaojiApp.instance.getSharedPreferences("feed", android.content.Context.MODE_PRIVATE)
        .edit()
        .putString("search_history", h.joinToString("\n"))
        .apply()

// ---------- 消息 ----------

private val NoticeFilters = listOf("全部", "评论", "赞和收藏", "关注")
private val NoticeFilterIcons =
    listOf(
        Icons.Rounded.NotificationsNone,
        Icons.Rounded.ChatBubble,
        Icons.Rounded.Favorite,
        Icons.Rounded.PersonAdd,
    )

@Composable
fun FeedNoticesScreen() {
    val app = MiaojiApp.instance
    val nav = LocalNav.current
    val scope = rememberCoroutineScope()
    val buzz = rememberBuzz()
    val unread by app.feed.unread.collectAsState()
    var filter by rememberSaveable { mutableIntStateOf(0) }
    val paged = rememberPaged("notices") { c -> app.feed.notices(c) }
    // 进入后把未读标为已读；列表里保留本次打开时的未读高亮
    LaunchedEffect(paged.loaded) { if (paged.loaded && unread > 0) runCatching { app.feed.readAll() } }
    PageScaffold("消息", scrollable = false) {
        com.tomato.miaoji.ui.kit.ConnectedChoice(
            NoticeFilters,
            filter,
            onSelect = { filter = it },
            modifier = Modifier.fillMaxWidth().padding(horizontal = Space.l, vertical = Space.s),
            icons = NoticeFilterIcons,
            tagPrefix = "notice_filter",
        )
        val shown =
            paged.items.filter {
                when (filter) {
                    1 -> it.kind == NoticeKind.Comment || it.kind == NoticeKind.Reply
                    2 -> it.kind == NoticeKind.Like || it.kind == NoticeKind.Fav
                    3 -> it.kind == NoticeKind.Follow
                    else -> true
                }
            }
        LazyColumn(Modifier.fillMaxSize(), contentPadding = PaddingValues(bottom = Space.x6)) {
            if (!paged.loaded && paged.loading)
                item { Box(Modifier.fillMaxWidth().padding(Space.x5), contentAlignment = Alignment.Center) { com.tomato.miaoji.ui.kit.BusyBlock() } }
            else if (!paged.loaded && paged.error != null)
                item { ErrorBlock(paged.error!!, { scope.launch { paged.refresh() } }) }
            else if (paged.loaded && shown.isEmpty())
                item { EmptyState(Icons.Rounded.NotificationsNone, if (filter == 0) "还没有消息" else "这一类还没有消息", Modifier.padding(top = Space.x5), replay = filter) }
            items(shown.size, key = { shown[it].id }) { i ->
                if (i >= shown.size - 4) LaunchedEffect(shown.size) { paged.more() }
                NoticeRow(shown[i], Modifier.animateItem().rise(i, shown[i].id))
            }
            if (paged.loaded) item { ListFoot(paged) { scope.launch { paged.more() } } }
        }
    }
}

@Composable
private fun NoticeRow(n: FeedNotice, modifier: Modifier) {
    val nav = LocalNav.current
    val scheme = MaterialTheme.colorScheme
    val (icon, tint, verb) =
        when (n.kind) {
            NoticeKind.Like -> Triple(Icons.Rounded.Favorite, scheme.error, "赞了你的日记")
            NoticeKind.Fav -> Triple(Icons.Rounded.Bookmark, scheme.tertiary, "收藏了你的日记")
            NoticeKind.Comment -> Triple(Icons.Rounded.ChatBubble, scheme.primary, "评论了你的日记")
            NoticeKind.Reply -> Triple(Icons.Rounded.Reply, scheme.primary, "回复了你")
            NoticeKind.Follow -> Triple(Icons.Rounded.PersonAdd, scheme.secondary, "关注了你")
        }
    Row(
        modifier
            .fillMaxWidth()
            .clickable(
                onClick =
                    tapped {
                        if (n.kind == NoticeKind.Follow || n.postId.isEmpty()) nav.go(Route.FeedUser(n.actor.id))
                        else nav.go(Route.FeedPost(n.postId))
                    }
            )
            .background(if (!n.read) scheme.primaryContainer.copy(alpha = 0.25f) else Color.Transparent)
            .padding(horizontal = Space.l, vertical = Space.m),
        verticalAlignment = Alignment.Top,
    ) {
        Box {
            FeedAvatar(n.actor, 44.dp, onClick = { nav.go(Route.FeedUser(n.actor.id)) })
            Box(
                Modifier.align(Alignment.BottomEnd).size(20.dp).clip(CircleShape).background(scheme.surface).padding(2.dp).clip(CircleShape).background(tint),
                contentAlignment = Alignment.Center,
            ) {
                Icon(icon, null, tint = scheme.surface, modifier = Modifier.size(11.dp))
            }
        }
        Column(Modifier.weight(1f).padding(horizontal = Space.m)) {
            Text(
                androidx.compose.ui.text.buildAnnotatedString {
                    pushStyle(androidx.compose.ui.text.SpanStyle(fontWeight = FontWeight.Bold))
                    append(n.actor.nickname)
                    pop()
                    append(" ")
                    append(verb)
                },
                style = MaterialTheme.typography.bodyMedium,
                maxLines = 2,
                overflow = TextOverflow.Ellipsis,
            )
            if ((n.kind == NoticeKind.Comment || n.kind == NoticeKind.Reply) && n.text.isNotBlank())
                Text(
                    n.text,
                    style = MaterialTheme.typography.bodyLarge,
                    maxLines = 3,
                    overflow = TextOverflow.Ellipsis,
                    modifier = Modifier.padding(top = Space.xxs),
                )
            Text(Fmt.relative(n.created * 1000), style = MaterialTheme.typography.labelSmall, color = scheme.outline, modifier = Modifier.padding(top = Space.xxs))
        }
        if (n.postCover.isNotEmpty())
            FeedImage(n.postUid, n.postCover, 240, Modifier.size(52.dp).clip(RoundedCornerShape(Radius.s)))
        else if (n.postTitle.isNotEmpty())
            Text(
                n.postTitle,
                style = MaterialTheme.typography.labelSmall,
                color = scheme.onSurfaceVariant,
                maxLines = 3,
                overflow = TextOverflow.Ellipsis,
                modifier = Modifier.width(60.dp).clip(RoundedCornerShape(Radius.s)).background(scheme.surfaceContainerHigh).padding(Space.xs),
            )
    }
}

// ---------- 发布 ----------

/** 把日记分享到喵见：选话题（日记里的标签会预先带上），可预览卡片；已分享的日记可更新或撤下。 */
@Composable
fun FeedPublishSheet(notes: List<Note>, onDismiss: () -> Unit) {
    val app = MiaojiApp.instance
    val nav = LocalNav.current
    val scope = rememberCoroutineScope()
    val buzz = rememberBuzz()
    val sheet = rememberSheetState(onDismiss)
    val published by app.feed.published.collectAsState()
    val single = notes.singleOrNull()
    val existing = single?.let { published[it.id] }
    // 打开时是否已分享过：决定标题和完成提示，发布后不随之改变
    val wasPublished = remember(notes) { existing != null }
    val initialTopics =
        remember(notes) {
            (single?.let { app.feed.topicsOf(it.id) } ?: notes.flatMap { it.tags }.distinct()).take(5)
        }
    val topics = remember(notes) { mutableStateListOf<String>().apply { addAll(initialTopics) } }
    var input by remember { mutableStateOf("") }
    var busy by remember { mutableStateOf(false) }
    var done by remember { mutableStateOf<List<FeedPost>?>(null) }
    // 评论开关：已分享过的单篇沿用上次的设置，新分享默认开放
    var commentsOn by remember(notes) { mutableStateOf(single?.takeIf { existing != null }?.let { app.feed.commentsOf(it.id) } ?: true) }
    // 表单上显示的“是否已分享”：发布进行中和发布成功后冻结，免得刚发布完、表单退场的那几帧按钮先变成“更新”并冒出“从喵见撤下”
    var formExisting by remember { mutableStateOf(existing) }
    if (!busy && done == null) formExisting = existing
    val keyboard = androidx.compose.ui.platform.LocalSoftwareKeyboardController.current
    val focus = androidx.compose.ui.platform.LocalFocusManager.current

    fun addTopic(raw: String) {
        val t = raw.trim().trimStart('#').replace(Regex("[\\s#,，]"), "")
        if (t.isEmpty()) return
        when {
            t.length > 20 -> nav.toast("话题不超过 20 个字")
            topics.size >= 5 -> nav.toast("最多 5 个话题")
            t !in topics -> {
                buzz(Buzz.On)
                topics += t
            }
        }
        input = ""
    }

    MiaoSheet(sheet, Modifier.testTag("feed_publish_sheet")) {
        // 分享成功：表单缩小淡出，结果从稍小处弹起；高度随内容弹性伸缩
        AnimatedContent(
            done,
            transitionSpec = {
                (scaleIn(Motion.defaultSpatial(), initialScale = 0.9f) + fadeIn(Motion.defaultEffects()))
                    .togetherWith(scaleOut(Motion.fastSpatial(), targetScale = 0.94f) + fadeOut(Motion.fastEffects()))
                    .using(SizeTransform(clip = false) { _, _ -> Motion.defaultSpatial() })
            },
            label = "pub",
        ) { made ->
            if (made != null)
                Column(Modifier.fillMaxWidth().padding(horizontal = Space.page), horizontalAlignment = Alignment.CenterHorizontally) {
                    EmptyState(Icons.Rounded.Forum, if (wasPublished) "已更新喵见上的日记" else "已分享到喵见", Modifier.padding(top = Space.l))
                    Row(Modifier.padding(vertical = Space.l), horizontalArrangement = Arrangement.spacedBy(Space.m)) {
                        com.tomato.miaoji.ui.kit.OutlinedButton(onClick = tapped { sheet.close() }) { Text("完成") }
                        com.tomato.miaoji.ui.kit.Button(
                            onClick =
                                tapped {
                                    sheet.close { made.firstOrNull()?.let { nav.go(Route.FeedPost(it.id)) } }
                                }
                        ) {
                            Text("去看看")
                        }
                    }
                }
            else
                Column(Modifier.fillMaxWidth()) {
                // 表单单独滚动，按钮行钉在底部：输入法弹起、面板变矮时话题输入框滚进可见区，不会被切掉一半
                val form = rememberScrollState()
                Column(Modifier.fillMaxWidth().weight(1f, fill = false).verticalScroll(form)) {
                    Text(
                        when {
                            wasPublished -> "更新喵见上的日记"
                            single != null -> "分享到喵见"
                            else -> "把 ${notes.size} 篇日记分享到喵见"
                        },
                        style = MaterialTheme.typography.titleLarge,
                        modifier = Modifier.padding(horizontal = Space.page),
                    )
                    if (single != null) PreviewCard(single) else PreviewStack(notes)
                    Text("话题", style = MaterialTheme.typography.titleSmall, color = MaterialTheme.colorScheme.primary, modifier = Modifier.padding(start = Space.page, top = Space.l, bottom = Space.s))
                    FlowRow(
                        Modifier.padding(horizontal = Space.page),
                        horizontalArrangement = Arrangement.spacedBy(Space.s),
                        verticalArrangement = Arrangement.spacedBy(Space.s),
                    ) {
                        topics.forEach { t ->
                            val src = remember { com.tomato.miaoji.ui.kit.HeldInteractionSource() }
                            Surface(
                                onClick = tapped(Buzz.Off) { topics.remove(t) },
                                shape = com.tomato.miaoji.ui.kit.pressPill(src),
                                color = MaterialTheme.colorScheme.secondaryContainer,
                                interactionSource = src,
                                modifier = Modifier.heightIn(min = 36.dp),
                            ) {
                                Row(Modifier.padding(start = Space.m, end = Space.s), verticalAlignment = Alignment.CenterVertically) {
                                    Text("#$t", style = MaterialTheme.typography.labelLarge, modifier = Modifier.padding(vertical = Space.s))
                                    Icon(Icons.Rounded.Close, "移除话题 $t", modifier = Modifier.padding(start = Space.xs).size(16.dp))
                                }
                            }
                        }
                    }
                    val topicView = remember { androidx.compose.foundation.relocation.BringIntoViewRequester() }
                    if (topics.size < 5)
                        TextField(
                            input,
                            { v ->
                                if (v.endsWith(" ") || v.endsWith("，") || v.endsWith(",")) addTopic(v) else input = v.take(21)
                            },
                            placeholder = { Text("添加话题，回车确认") },
                            leadingIcon = { Icon(Icons.Rounded.Tag, null) },
                            singleLine = true,
                            keyboardOptions = KeyboardOptions(imeAction = ImeAction.Done),
                            keyboardActions = KeyboardActions(onDone = { addTopic(input) }),
                            shape = RoundedCornerShape(Radius.l),
                            colors =
                                TextFieldDefaults.colors(
                                    focusedIndicatorColor = Color.Transparent,
                                    unfocusedIndicatorColor = Color.Transparent,
                                ),
                            modifier =
                                Modifier.fillMaxWidth()
                                    .padding(horizontal = Space.page, vertical = Space.s)
                                    .bringIntoViewRequester(topicView)
                                    .onFocusEvent { f ->
                                        if (f.isFocused)
                                            scope.launch {
                                                // 等输入法把面板顶起来、高度定下来再滚，否则滚到的是旧位置
                                                kotlinx.coroutines.delay(320)
                                                topicView.bringIntoView()
                                            }
                                    }
                                    .testTag("feed_topic_input"),
                        )
                    // 评论开关：关掉后喵见上不能再评论，已有的评论保留。图标固定，整行按住时圆角收紧、松手弹回（与设置页开关同一手感）
                    Box(Modifier.padding(horizontal = Space.page, vertical = Space.s)) {
                        com.tomato.miaoji.ui.kit.SwitchRow(
                            "允许评论",
                            commentsOn,
                            icon = Icons.Rounded.ChatBubbleOutline,
                            container = MaterialTheme.colorScheme.surfaceContainerHigh,
                            modifier = Modifier.testTag("feed_comments_switch"),
                        ) { commentsOn = it }
                    }
                }
                    Row(
                        Modifier.fillMaxWidth().padding(horizontal = Space.page, vertical = Space.l),
                        horizontalArrangement = Arrangement.spacedBy(Space.m),
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        if (formExisting != null)
                            TextButton(
                                onClick =
                                    tapped {
                                        if (busy) return@tapped
                                        val pid = existing ?: return@tapped
                                        busy = true
                                        scope.launch {
                                            try {
                                                app.feed.unpublish(single!!.id, pid)
                                                nav.toast("已从喵见撤下")
                                                sheet.close()
                                            } catch (e: ApiException) {
                                                nav.toast(e.message ?: "撤下失败")
                                            } finally {
                                                busy = false
                                            }
                                        }
                                    }
                            ) {
                                Text("从喵见撤下", color = MaterialTheme.colorScheme.error)
                            }
                        Spacer(Modifier.weight(1f))
                        com.tomato.miaoji.ui.kit.Button(
                            onClick = {
                                if (busy) return@Button
                                buzz(Buzz.Tap)
                                if (input.isNotBlank()) addTopic(input)
                                busy = true
                                scope.launch {
                                    val started = System.currentTimeMillis()
                                    try {
                                        val made = notes.map { n -> app.feed.publish(n, topics.toList(), commentsOn) }
                                        // 网络很快时也让加载指示器完整变形一轮，按下去有看得见的回应，再切到结果
                                        kotlinx.coroutines.delay((MinBusyMs - (System.currentTimeMillis() - started)).coerceAtLeast(0))
                                        buzz(Buzz.Confirm)
                                        focus.clearFocus()
                                        keyboard?.hide()
                                        done = made
                                    } catch (e: ApiException) {
                                        buzz(Buzz.Error)
                                        nav.toast(e.message ?: "分享失败")
                                    } finally {
                                        busy = false
                                    }
                                }
                            },
                            // 按下后按钮不变灰：文字缩走、M3 Expressive 的变形加载指示器弹进来，宽度随之弹性收拢
                            modifier =
                                Modifier.testTag("feed_publish_confirm")
                                    .animateContentSize(Motion.defaultSpatial())
                                    .semantics { if (busy) stateDescription = "正在分享" },
                        ) {
                            AnimatedContent(
                                busy,
                                transitionSpec = {
                                    (scaleIn(Motion.fastSpatial(), initialScale = 0.5f) + fadeIn(Motion.fastEffects()))
                                        .togetherWith(scaleOut(Motion.fastSpatial(), targetScale = 0.5f) + fadeOut(Motion.fastEffects()))
                                        .using(SizeTransform(clip = false))
                                },
                                contentAlignment = Alignment.Center,
                                label = "pubBusy",
                            ) { b ->
                                if (b)
                                    androidx.compose.material3.LoadingIndicator(
                                        Modifier.size(24.dp),
                                        color = MaterialTheme.colorScheme.onPrimary,
                                    )
                                else Text(if (formExisting != null) "更新" else "分享")
                            }
                        }
                    }
                }
        }
    }
}

// 单篇预览：按喵见卡片的样子排——有图时左侧是首图，没有图时是摘录色块；右侧标题与摘录
@Composable
private fun PreviewCard(n: Note) {
    val scheme = MaterialTheme.colorScheme
    val first = n.images.firstOrNull()
    Row(
        Modifier.fillMaxWidth()
            .padding(horizontal = Space.page, vertical = Space.s)
            .clip(RoundedCornerShape(Radius.xl))
            .background(scheme.surfaceContainerHighest)
            .padding(Space.s)
            .height(androidx.compose.foundation.layout.IntrinsicSize.Min),
    ) {
        Box(
            Modifier.width(PreviewThumb).fillMaxHeight().heightIn(min = PreviewThumb).clip(RoundedCornerShape(Radius.l)).background(scheme.tertiaryContainer),
            contentAlignment = Alignment.BottomStart,
        ) {
            if (first != null) com.tomato.miaoji.ui.kit.LocalImage(first, 360, Modifier.matchParentSize())
            else
                Text(
                    n.plain.replace(Regex("\\s+"), " ").take(24).ifBlank { n.title },
                    style = MaterialTheme.typography.labelLarge,
                    fontWeight = FontWeight.Bold,
                    color = scheme.onTertiaryContainer,
                    maxLines = 4,
                    overflow = TextOverflow.Ellipsis,
                    modifier = Modifier.padding(Space.s),
                )
        }
        Column(Modifier.weight(1f).padding(start = Space.m, end = Space.s, top = Space.xs, bottom = Space.xs)) {
            Text(n.title.ifBlank { "无标题" }, style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.Bold, maxLines = 2, overflow = TextOverflow.Ellipsis)
            Text(
                n.plain.replace(Regex("\\s+"), " ").take(120),
                style = MaterialTheme.typography.bodyMedium,
                color = scheme.onSurfaceVariant,
                maxLines = 3,
                overflow = TextOverflow.Ellipsis,
                modifier = Modifier.padding(top = Space.xxs),
            )
        }
    }
}

// 多篇预览：一排小卡片依次从右侧弹入，横向可滑
@Composable
private fun PreviewStack(notes: List<Note>) {
    val scheme = MaterialTheme.colorScheme
    androidx.compose.foundation.lazy.LazyRow(
        Modifier.fillMaxWidth().padding(vertical = Space.s),
        contentPadding = PaddingValues(horizontal = Space.page),
        horizontalArrangement = Arrangement.spacedBy(Space.s),
    ) {
        items(notes.size, key = { notes[it].id }) { i ->
            val n = notes[i]
            val first = n.images.firstOrNull()
            Column(
                Modifier.width(StackCard)
                    .rise(i, "pub-${n.id}")
                    .clip(RoundedCornerShape(Radius.lx))
                    .background(scheme.surfaceContainerHighest)
            ) {
                Box(Modifier.fillMaxWidth().height(StackCover).background(if (i % 2 == 0) scheme.tertiaryContainer else scheme.primaryContainer), contentAlignment = Alignment.BottomStart) {
                    if (first != null) com.tomato.miaoji.ui.kit.LocalImage(first, 360, Modifier.matchParentSize())
                    else
                        Text(
                            n.plain.replace(Regex("\\s+"), " ").take(24).ifBlank { n.title },
                            style = MaterialTheme.typography.labelLarge,
                            fontWeight = FontWeight.Bold,
                            color = if (i % 2 == 0) scheme.onTertiaryContainer else scheme.onPrimaryContainer,
                            maxLines = 3,
                            overflow = TextOverflow.Ellipsis,
                            modifier = Modifier.padding(Space.s),
                        )
                }
                Text(
                    n.title.ifBlank { "无标题" },
                    style = MaterialTheme.typography.labelLarge,
                    maxLines = 2,
                    overflow = TextOverflow.Ellipsis,
                    modifier = Modifier.padding(Space.s),
                )
            }
        }
    }
}

private val PreviewThumb = 92.dp
private val StackCard = 124.dp
private val StackCover = 96.dp

/** 从喵见的发布按钮进入：挑一篇或几篇日记。点按勾选，标题旁的计数随之弹动，底部“下一步”进入分享设置。 */
@Composable
fun FeedPickNoteSheet(onDismiss: () -> Unit, onPick: (List<Note>) -> Unit) {
    val app = MiaojiApp.instance
    val nav = LocalNav.current
    val buzz = rememberBuzz()
    val sheet = rememberSheetState(onDismiss)
    val notes by app.store.notes.collectAsState()
    val published by app.feed.published.collectAsState()
    val list = remember(notes) { notes.filter { it.trashedAt == 0L && !it.secret && !it.isEmpty }.sortedByDescending { it.updated }.take(60) }
    val picked = remember { mutableStateListOf<String>() }
    MiaoSheet(sheet, Modifier.testTag("feed_pick_sheet")) {
        Row(Modifier.fillMaxWidth().padding(horizontal = Space.page), verticalAlignment = Alignment.CenterVertically) {
            Text("挑日记分享到喵见", style = MaterialTheme.typography.titleLarge, modifier = Modifier.weight(1f))
            androidx.compose.animation.AnimatedVisibility(
                picked.isNotEmpty(),
                enter = scaleIn(Motion.fastSpatial(), initialScale = 0.4f) + fadeIn(Motion.fastEffects()),
                exit = scaleOut(Motion.fastSpatial(), targetScale = 0.4f) + fadeOut(Motion.fastEffects()),
            ) {
                com.tomato.miaoji.ui.kit.CircleBadge("已选 ${picked.size}", Modifier.semantics { liveRegion = androidx.compose.ui.semantics.LiveRegionMode.Polite })
            }
        }
        if (list.isEmpty())
            EmptyState(Icons.Rounded.Forum, "还没有可以分享的日记", Modifier.padding(vertical = Space.x4))
        else {
            LazyColumn(
                Modifier.fillMaxWidth().weight(1f, fill = false).heightIn(max = 520.dp).padding(top = Space.m),
                contentPadding = PaddingValues(start = Space.page, end = Space.page, bottom = Space.s),
                verticalArrangement = Arrangement.spacedBy(PickGap),
            ) {
                items(list.size, key = { list[it].id }) { i ->
                    val n = list[i]
                    PickRow(
                        n,
                        selected = n.id in picked,
                        shared = n.id in published,
                        first = i == 0,
                        last = i == list.size - 1,
                        modifier = Modifier.animateItem(),
                    ) {
                        if (n.id in picked) {
                            buzz(Buzz.Off)
                            picked.remove(n.id)
                        } else if (picked.size >= MaxPick) nav.toast("一次最多选 $MaxPick 篇")
                        else {
                            buzz(Buzz.On)
                            picked.add(n.id)
                        }
                    }
                }
            }
            Row(
                Modifier.fillMaxWidth().padding(horizontal = Space.page, vertical = Space.l),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                // 全选按列表顺序取前 MaxPick 篇（与单选上限一致）；已选满时只剩清空
                val cap = minOf(list.size, MaxPick)
                androidx.compose.animation.AnimatedVisibility(picked.size < cap, enter = fadeIn(Motion.fastEffects()), exit = fadeOut(Motion.fastEffects())) {
                    TextButton(
                        onClick =
                            tapped(Buzz.On) {
                                list.take(cap).forEach { if (it.id !in picked && picked.size < cap) picked.add(it.id) }
                            },
                        modifier = Modifier.testTag("feed_pick_all"),
                    ) {
                        Text("全选")
                    }
                }
                androidx.compose.animation.AnimatedVisibility(picked.isNotEmpty(), enter = fadeIn(Motion.fastEffects()), exit = fadeOut(Motion.fastEffects())) {
                    TextButton(onClick = tapped(Buzz.Off) { picked.clear() }) { Text("清空") }
                }
                Spacer(Modifier.weight(1f))
                com.tomato.miaoji.ui.kit.Button(
                    onClick = tapped {
                        val chosen = list.filter { it.id in picked }
                        if (chosen.isNotEmpty()) sheet.close { onPick(chosen) }
                    },
                    enabled = picked.isNotEmpty(),
                    modifier = Modifier.testTag("feed_pick_next"),
                ) {
                    Text("下一步")
                }
            }
        }
    }
}

// 待选日记：分段列表里的一行，首图或首字缩略在左、勾选圈在右；选中时整行换成次要容器色、圆角张开，勾选圈弹出对勾
@Composable
private fun PickRow(
    n: Note,
    selected: Boolean,
    shared: Boolean,
    first: Boolean,
    last: Boolean,
    modifier: Modifier,
    onToggle: () -> Unit,
) {
    val scheme = MaterialTheme.colorScheme
    val src = remember { com.tomato.miaoji.ui.kit.HeldInteractionSource() }
    val outer = Radius.lx
    val inner by androidx.compose.animation.core.animateDpAsState(if (selected) Radius.lx else Radius.xs, Motion.defaultSpatial(), label = "pickCorner")
    val bg by androidx.compose.animation.animateColorAsState(if (selected) scheme.secondaryContainer else scheme.surfaceContainerHigh, Motion.defaultEffects(), label = "pickBg")
    val fg = if (selected) scheme.onSecondaryContainer else scheme.onSurface
    val thumbCorner by androidx.compose.animation.core.animateDpAsState(if (selected) PickThumb / 2 else Radius.m, Motion.defaultSpatial(), label = "pickThumb")
    Row(
        modifier.fillMaxWidth()
            .pressScale(src, 0.98f)
            .clip(
                RoundedCornerShape(
                    topStart = if (first) outer else inner,
                    topEnd = if (first) outer else inner,
                    bottomStart = if (last) outer else inner,
                    bottomEnd = if (last) outer else inner,
                )
            )
            .background(bg)
            .toggleable(selected, src, androidx.compose.material3.ripple(), role = androidx.compose.ui.semantics.Role.Checkbox) { onToggle() }
            .padding(Space.s)
            .testTag("feed_pick_row"),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        val img = n.images.firstOrNull()
        Box(
            Modifier.size(PickThumb).clip(RoundedCornerShape(thumbCorner)).background(scheme.tertiaryContainer),
            contentAlignment = Alignment.Center,
        ) {
            if (img != null) com.tomato.miaoji.ui.kit.LocalImage(img, 200, Modifier.matchParentSize())
            else
                Text(
                    n.title.ifBlank { n.plain }.trim().take(1).ifBlank { "记" },
                    style = MaterialTheme.typography.titleLarge,
                    fontWeight = FontWeight.Black,
                    color = scheme.onTertiaryContainer,
                )
        }
        Column(Modifier.weight(1f).padding(horizontal = Space.m)) {
            Text(
                n.title.ifBlank { n.plain.take(20).ifBlank { "无标题" } },
                style = MaterialTheme.typography.titleMedium,
                color = fg,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
            )
            Row(verticalAlignment = Alignment.CenterVertically, modifier = Modifier.padding(top = Space.xxs)) {
                Text(Fmt.relative(n.updated), style = MaterialTheme.typography.labelMedium, color = fg.copy(alpha = 0.72f))
                if (shared)
                    Text(
                        "已分享",
                        style = MaterialTheme.typography.labelSmall,
                        color = scheme.onTertiaryContainer,
                        modifier = Modifier.padding(start = Space.s).clip(CircleShape).background(scheme.tertiaryContainer).padding(horizontal = Space.s, vertical = 1.dp),
                    )
            }
        }
        // 勾选圈：未选是描边圆，选中时填满主色并弹出对勾
        val fill by androidx.compose.animation.core.animateFloatAsState(if (selected) 1f else 0f, Motion.fastSpatial(), label = "pickFill")
        Box(
            Modifier.padding(end = Space.xs)
                .size(PickCheck)
                .clip(CircleShape)
                .border(2.dp, scheme.outline.copy(alpha = 1f - fill), CircleShape)
                .graphicsLayer { },
            contentAlignment = Alignment.Center,
        ) {
            Box(
                Modifier.matchParentSize().graphicsLayer {
                    scaleX = fill
                    scaleY = fill
                }.clip(CircleShape).background(scheme.primary)
            )
            if (selected)
                Icon(
                    Icons.Rounded.Check,
                    null,
                    tint = scheme.onPrimary,
                    modifier = Modifier.size(16.dp).graphicsLayer {
                        scaleX = fill
                        scaleY = fill
                    },
                )
        }
    }
}

private val PickThumb = 52.dp
private val PickCheck = 26.dp
private val PickGap = 2.dp
private const val MaxPick = 20

private const val MinBusyMs = 520L
