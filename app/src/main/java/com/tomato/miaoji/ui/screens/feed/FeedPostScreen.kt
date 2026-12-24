package com.tomato.miaoji.ui.screens.feed

import androidx.compose.material.icons.outlined.Flag
import androidx.compose.foundation.gestures.animateScrollBy
import androidx.compose.animation.slideIn
import androidx.compose.animation.slideOut
import androidx.compose.material.icons.automirrored.rounded.Toc
import androidx.compose.material.icons.rounded.ArrowDownward
import androidx.compose.material.icons.rounded.CommentsDisabled
import androidx.compose.foundation.verticalScroll
import androidx.compose.animation.expandHorizontally
import androidx.compose.animation.shrinkHorizontally
import androidx.compose.foundation.gestures.awaitEachGesture
import androidx.compose.foundation.gestures.awaitFirstDown
import androidx.compose.material.icons.rounded.ContentCopy
import androidx.compose.ui.input.pointer.pointerInput
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.graphics.ImageDecoder
import android.net.Uri
import android.os.Build
import androidx.activity.compose.BackHandler
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.PickVisualMediaRequest
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.expandVertically
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.scaleIn
import androidx.compose.animation.scaleOut
import androidx.compose.animation.shrinkVertically
import androidx.compose.animation.slideInVertically
import androidx.compose.animation.slideOutVertically
import androidx.compose.animation.togetherWith
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.combinedClickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.IntrinsicSize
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
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.navigationBars
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBars
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.layout.windowInsetsPadding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.ArrowBack
import androidx.compose.material.icons.automirrored.rounded.Send
import androidx.compose.material.icons.rounded.AddPhotoAlternate
import androidx.compose.material.icons.rounded.Bookmark
import androidx.compose.material.icons.rounded.BookmarkBorder
import androidx.compose.material.icons.rounded.ChatBubbleOutline
import androidx.compose.material.icons.rounded.Close
import androidx.compose.material.icons.rounded.Delete
import androidx.compose.material.icons.rounded.Edit
import androidx.compose.material.icons.rounded.Favorite
import androidx.compose.material.icons.rounded.FavoriteBorder
import androidx.compose.material.icons.rounded.MoreVert
import androidx.compose.material.icons.rounded.Reply
import androidx.compose.material.icons.rounded.SearchOff
import androidx.compose.material.icons.rounded.VisibilityOff
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextField
import androidx.compose.material3.TextFieldDefaults
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.derivedStateOf
import androidx.compose.runtime.getValue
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
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalSoftwareKeyboardController
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.stateDescription
import androidx.compose.animation.core.animateFloat
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.tomato.miaoji.MiaojiApp
import com.tomato.miaoji.data.ApiException
import com.tomato.miaoji.data.FeedComment
import com.tomato.miaoji.data.FeedPost
import com.tomato.miaoji.ui.LocalNav
import com.tomato.miaoji.ui.LocalReduceMotion
import com.tomato.miaoji.ui.Route
import com.tomato.miaoji.ui.kit.Busy
import com.tomato.miaoji.ui.kit.Buzz
import com.tomato.miaoji.ui.kit.ConfirmDialog
import com.tomato.miaoji.ui.kit.EmptyState
import com.tomato.miaoji.ui.kit.FilledTonalButton
import com.tomato.miaoji.ui.kit.Fmt
import com.tomato.miaoji.ui.kit.IconButton
import com.tomato.miaoji.ui.kit.LocalImageSource
import com.tomato.miaoji.ui.kit.MdActions
import com.tomato.miaoji.ui.kit.ProgressiveMarkdown
import com.tomato.miaoji.ui.kit.RollingNumber
import com.tomato.miaoji.ui.kit.TextButton
import com.tomato.miaoji.ui.kit.lookaheadSized
import com.tomato.miaoji.ui.kit.pageColor
import com.tomato.miaoji.ui.kit.pressScale
import com.tomato.miaoji.ui.kit.rise
import com.tomato.miaoji.ui.kit.rememberBuzz
import com.tomato.miaoji.ui.kit.sharedContainer
import com.tomato.miaoji.ui.kit.tapped
import com.tomato.miaoji.ui.theme.Dim
import com.tomato.miaoji.ui.theme.Motion
import com.tomato.miaoji.ui.theme.Radius
import com.tomato.miaoji.ui.theme.Space
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

@Composable
fun FeedPostScreen(route: Route.FeedPost) {
    val app = MiaojiApp.instance
    val nav = LocalNav.current
    val scope = rememberCoroutineScope()
    val buzz = rememberBuzz()
    val id = route.id
    val cached = remember(id) { app.feed.patches.value[id] }
    var post by remember(id) { mutableStateOf(cached?.takeIf { it.body.isNotEmpty() }) }
    var error by remember(id) { mutableStateOf<String?>(null) }
    var missing by remember(id) { mutableStateOf(false) }
    val comments = remember(id) { mutableStateListOf<FeedComment>() }
    var commentCursor by remember(id) { mutableStateOf("") }
    var commentsLoaded by remember(id) { mutableStateOf(false) }
    var commentsLoading by remember(id) { mutableStateOf(false) }
    var commentError by remember(id) { mutableStateOf<String?>(null) }
    var composer by rememberSaveable(id) { mutableStateOf(route.comment) }
    var replyTo by remember(id) { mutableStateOf<FeedComment?>(null) }
    var menu by remember { mutableStateOf(false) }
    var confirmUnpublish by remember { mutableStateOf(false) }
    var confirmDelete by remember { mutableStateOf<FeedComment?>(null) }
    var viewer by remember { mutableStateOf<Pair<Long, Pair<List<String>, Int>>?>(null) }
    var reportPost by remember { mutableStateOf(false) }
    var reportComment by remember { mutableStateOf<FeedComment?>(null) }
    var outline by remember { mutableStateOf(false) }
    // 正文各标题在屏幕上的纵坐标，大纲据此跳转
    val headingY = remember(id) { androidx.compose.runtime.mutableStateMapOf<Int, Float>() }
    val list = rememberLazyListState()
    val density = androidx.compose.ui.platform.LocalDensity.current
    val barBottomPx = WindowInsets.statusBars.getTop(density) + with(density) { (Dim.bar + Space.m).toPx() }

    suspend fun loadPost() {
        try {
            post = app.feed.post(id)
            error = null
        } catch (e: ApiException) {
            if (e.code == "post_missing" || e.code == "http_404") missing = true else error = e.message
        }
    }

    suspend fun loadComments(more: Boolean) {
        if (commentsLoading) return
        commentsLoading = true
        try {
            val (items, cur, total) = app.feed.comments(id, if (more) commentCursor else "")
            if (!more) comments.clear()
            comments.addAll(items.filter { c -> comments.none { it.id == c.id } })
            commentCursor = cur
            commentsLoaded = true
            commentError = null
            post?.let { p -> if (p.comments != total) post = p.copy(comments = total).also { app.feed.patch(it) } }
        } catch (e: ApiException) {
            commentError = e.message
        } finally {
            commentsLoading = false
        }
    }

    LaunchedEffect(id) {
        loadPost()
        if (!missing) loadComments(false)
    }

    val p = post
    // 话题已在文末单独列出，正文里同名的标签不再重复显示
    val body = remember(p?.body, p?.topics) { p?.let { com.tomato.miaoji.data.Markdown.dropTags(it.body, it.topics) }.orEmpty() }
    val outlineEntries = remember(body) { com.tomato.miaoji.data.Markdown.outline(body) }
    // 阅读进度：读到评论区标题（第 3 项）记满，滑不动了也记满
    val readProgress by remember {
        derivedStateOf {
            val first = list.layoutInfo.visibleItemsInfo.firstOrNull()
            when {
                !list.canScrollForward -> 1f
                first == null -> 0f
                else -> ((first.index + if (first.size > 0) -first.offset.toFloat() / first.size else 0f) / CommentsIndex).coerceIn(0f, 1f)
            }
        }
    }
    val shape = RoundedCornerShape(Radius.lx)
    val imageSource: suspend (String, Int) -> Bitmap? =
        remember(p?.author?.id) { { name, max -> app.feed.image(p?.author?.id ?: 0, name, max) } }
    val showBar by remember { derivedStateOf { list.firstVisibleItemIndex > 0 || list.firstVisibleItemScrollOffset > 120 } }

    BackHandler(composer) {
        composer = false
        replyTo = null
    }

    Box(
        Modifier.fillMaxSize()
            .feedCardMorph(route.origin)
            .background(pageColor())
            .background(MaterialTheme.colorScheme.surface)
            .testTag("feed_post_screen")
    ) {
        when {
            missing ->
                Column(Modifier.fillMaxSize().windowInsetsPadding(WindowInsets.statusBars)) {
                    BackRow()
                    EmptyState(Icons.Rounded.SearchOff, "这篇日记已不在喵见", Modifier.padding(top = Space.x6))
                }
            p == null && error != null ->
                Column(Modifier.fillMaxSize().windowInsetsPadding(WindowInsets.statusBars)) {
                    BackRow()
                    ErrorBlock(error!!, { scope.launch { loadPost(); loadComments(false) } }, Modifier.padding(top = Space.x5))
                }
            p == null ->
                Column(Modifier.fillMaxSize().windowInsetsPadding(WindowInsets.statusBars)) {
                    BackRow()
                    Box(Modifier.fillMaxWidth().padding(top = Space.x6), contentAlignment = Alignment.Center) {
                        com.tomato.miaoji.ui.kit.BusyBlock()
                    }
                }
            else ->
                LazyColumn(
                    state = list,
                    modifier = Modifier.fillMaxSize().lookaheadSized(),
                    contentPadding =
                        PaddingValues(bottom = 120.dp),
                    horizontalAlignment = Alignment.CenterHorizontally,
                ) {
                    item(key = "status") { Spacer(Modifier.windowInsetsPadding(WindowInsets.statusBars).height(Dim.bar)) }
                    // 标题领头（大号、粗体），作者信息收进下方一张色块卡片，点整张卡进作者主页
                    item(key = "author") {
                        Column(Modifier.widthIn(max = Space.readable).fillMaxWidth().padding(horizontal = Space.xl)) {
                            if (p.title.isNotBlank())
                                Text(
                                    p.title,
                                    style = MaterialTheme.typography.headlineMedium,
                                    fontWeight = FontWeight.Black,
                                    modifier = Modifier.padding(top = Space.s, bottom = Space.l).rise(0, "ptitle"),
                                )
                            AuthorRow(p, Modifier.rise(1, "pauthor"))
                        }
                    }
                    item(key = "body") {
                        Column(Modifier.widthIn(max = Space.readable).fillMaxWidth().padding(horizontal = Space.xl)) {
                            CompositionLocalProvider(LocalImageSource provides imageSource) {
                                ProgressiveMarkdown(
                                    body,
                                    MaterialTheme.colorScheme.primary,
                                    MdActions(
                                        onTag = { t -> nav.go(Route.FeedTopic(t.removePrefix("#"))) },
                                        onImage = { name ->
                                            val i = p.images.indexOf(name).coerceAtLeast(0)
                                            viewer = p.author.id to (p.images.ifEmpty { listOf(name) } to i)
                                        },
                                    ),
                                    Modifier.padding(top = Space.xl),
                                    onHeadingPlaced = { line, y -> headingY[line] = y },
                                )
                            }
                            if (p.topics.isNotEmpty())
                                FlowRow(
                                    Modifier.padding(top = Space.xl),
                                    horizontalArrangement = Arrangement.spacedBy(Space.s),
                                    verticalArrangement = Arrangement.spacedBy(Space.s),
                                ) {
                                    p.topics.forEach { TopicChip(it) }
                                }
                            // 分享时间与编辑时间各占一段，靠间距分开，窄屏放不下时编辑时间换到下一行
                            FlowRow(
                                Modifier.padding(top = Space.l),
                                horizontalArrangement = Arrangement.spacedBy(Space.l),
                                verticalArrangement = Arrangement.spacedBy(Space.xxs),
                            ) {
                                Text(
                                    "分享于 " + Fmt.full(p.created * 1000),
                                    style = MaterialTheme.typography.labelMedium,
                                    color = MaterialTheme.colorScheme.outline,
                                )
                                if (p.updated - p.created > 60)
                                    Text(
                                        "编辑于 " + Fmt.relative(p.updated * 1000),
                                        style = MaterialTheme.typography.labelMedium,
                                        color = MaterialTheme.colorScheme.outline,
                                    )
                            }
                        }
                    }
                    // 评论区：标题右侧是计数胶囊（数字单独居中，不做与汉字并排时的光学下移），
                    // 下面一张写评论的入口卡，点开即弹出输入框；没有评论时入口下方给一个小空态
                    item(key = "chead") {
                        Row(
                            Modifier.widthIn(max = Space.readable).fillMaxWidth().padding(start = Space.xl, end = Space.xl, top = Space.x4, bottom = Space.m),
                            verticalAlignment = Alignment.CenterVertically,
                        ) {
                            Text("评论", style = MaterialTheme.typography.titleLarge, fontWeight = FontWeight.Black)
                            Box(
                                Modifier.padding(start = Space.s)
                                    .height(CountPillHeight)
                                    .widthIn(min = CountPillHeight)
                                    .clip(CircleShape)
                                    .background(MaterialTheme.colorScheme.secondaryContainer)
                                    .padding(horizontal = Space.s)
                                    .testTag("feed_comment_count"),
                                contentAlignment = Alignment.Center,
                            ) {
                                RollingNumber(
                                    p.comments.toLong(),
                                    style = MaterialTheme.typography.labelLarge.copy(
                                        lineHeightStyle = androidx.compose.ui.text.style.LineHeightStyle(
                                            androidx.compose.ui.text.style.LineHeightStyle.Alignment.Center,
                                            androidx.compose.ui.text.style.LineHeightStyle.Trim.Both,
                                        ),
                                    ),
                                    color = MaterialTheme.colorScheme.onSecondaryContainer,
                                    fontWeight = FontWeight.Bold,
                                    optical = false,
                                )
                            }
                        }
                    }
                    item(key = "centry") {
                        if (p.commentsOn)
                            CommentEntry(
                                Modifier.widthIn(max = Space.readable).padding(horizontal = Space.xl).padding(bottom = Space.s)
                            ) { if (requireFeedSignIn(nav)) { replyTo = null; composer = true } }
                        else
                            // 作者关闭了评论：入口换成一条不可点的说明，已有评论照常显示
                            Row(
                                Modifier.widthIn(max = Space.readable)
                                    .fillMaxWidth()
                                    .padding(horizontal = Space.xl)
                                    .padding(bottom = Space.s)
                                    .heightIn(min = 56.dp)
                                    .clip(CircleShape)
                                    .background(MaterialTheme.colorScheme.surfaceContainer)
                                    .padding(horizontal = Space.l)
                                    .testTag("feed_comments_off"),
                                verticalAlignment = Alignment.CenterVertically,
                            ) {
                                Icon(Icons.Rounded.CommentsDisabled, null, tint = MaterialTheme.colorScheme.onSurfaceVariant)
                                Text(
                                    "作者关闭了评论",
                                    style = MaterialTheme.typography.bodyLarge,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                                    modifier = Modifier.padding(start = Space.m),
                                )
                            }
                    }
                    if (commentsLoaded && comments.isEmpty())
                        item(key = "cempty") {
                            EmptyState(
                                Icons.Rounded.ChatBubbleOutline,
                                "还没有评论",
                                Modifier.widthIn(max = Space.readable).padding(vertical = Space.l),
                                compact = true,
                            )
                        }
                    items(comments.size, key = { "c" + comments[it].id }) { i ->
                        val c = comments[i]
                        if (i >= comments.size - 3 && commentCursor.isNotEmpty())
                            LaunchedEffect(comments.size) { loadComments(true) }
                        CommentThread(
                            c,
                            postAuthor = p.author.id,
                            canModerate = p.mine,
                            modifier = Modifier.widthIn(max = Space.readable).animateItem(),
                            onReply = { target ->
                                if (!p.commentsOn) nav.toast("作者关闭了评论")
                                else if (requireFeedSignIn(nav)) {
                                    replyTo = target
                                    composer = true
                                }
                            },
                            onDelete = { confirmDelete = it },
                            onReport = { if (requireFeedSignIn(nav)) reportComment = it },
                            onImage = { uid, imgs, idx -> viewer = uid to (imgs to idx) },
                            onChanged = { updated -> comments[i] = updated },
                        )
                    }
                    item(key = "cfoot") {
                        Box(Modifier.fillMaxWidth().heightIn(min = Dim.touch), contentAlignment = Alignment.Center) {
                            when {
                                commentError != null ->
                                    TextButton(onClick = tapped { scope.launch { loadComments(commentsLoaded) } }) {
                                        Text("评论加载失败，点按重试")
                                    }
                                commentsLoading -> Busy()
                            }
                        }
                    }
                }
        }

        // 顶栏：滚动后浮出作者，带返回与更多
        if (p != null)
            PostTopBar(p, showBar, menu, onMenu = { menu = it }, onUnpublish = { confirmUnpublish = true }, onReport = { if (requireFeedSignIn(nav)) reportPost = true })

        if (p != null)
            ReadingBar(
                p,
                composer = composer,
                progress = { readProgress },
                atEnd = readProgress >= 0.999f,
                hasOutline = outlineEntries.isNotEmpty(),
                modifier = Modifier.align(Alignment.BottomCenter),
                onOutline = { outline = true },
                onJump = { up -> scope.launch { if (up) list.animateScrollToItem(0) else list.animateScrollToItem(CommentsIndex) } },
                onChanged = { post = it },
            )

        AnimatedVisibility(
            composer && p != null,
            modifier = Modifier.align(Alignment.BottomCenter),
            enter = slideInVertically(Motion.defaultSpatial()) { it } + fadeIn(Motion.fastEffects()),
            exit = slideOutVertically(Motion.calmSpatial()) { it } + fadeOut(Motion.fastEffects()),
        ) {
            CommentComposer(
                postId = id,
                replyTo = replyTo,
                onClose = {
                    composer = false
                    replyTo = null
                },
            ) { c, total ->
                buzz(Buzz.Confirm)
                if (c.rootId == 0L) {
                    comments.add(0, c)
                    scope.launch { list.animateScrollToItem(3) }
                } else {
                    val idx = comments.indexOfFirst { it.id == c.rootId }
                    if (idx >= 0) {
                        val root = comments[idx]
                        comments[idx] = root.copy(replies = root.replies + c, replyCount = root.replyCount + 1)
                    }
                }
                post = post?.copy(comments = total)?.also { app.feed.patch(it) }
                composer = false
                replyTo = null
                nav.toast(if (c.rootId == 0L) "评论已发布" else "回复已发布")
            }
        }
    }

    viewer?.let { (uid, v) -> FeedImageViewer(uid, v.first, v.second) { viewer = null } }

    if (outline)
        OutlineSheet(outlineEntries, onDismiss = { outline = false }) { e ->
            scope.launch {
                // 正文项不在屏幕上时先滚回正文，等它排好版再按标题坐标精确跳转；顶部留出顶栏的高度
                if (list.layoutInfo.visibleItemsInfo.none { it.key == "body" }) {
                    list.scrollToItem(2)
                    androidx.compose.runtime.withFrameNanos {}
                }
                headingY[e.line]?.let { y ->
                    val top = barBottomPx
                    list.animateScrollBy(y - top, Motion.defaultSpatial())
                }
            }
        }
    if (reportPost && p != null) ReportDialog("post", p.id) { reportPost = false }
    reportComment?.let { c -> ReportDialog("comment", c.id.toString()) { reportComment = null } }

    if (confirmUnpublish && p != null)
        ConfirmDialog(
            "从喵见撤下",
            "日记本身不受影响，这篇的点赞、收藏和评论会一起删除。",
            "撤下",
            danger = true,
            onDismiss = { confirmUnpublish = false },
        ) {
            scope.launch {
                try {
                    app.feed.unpublish(app.feed.published.value.entries.firstOrNull { it.value == p.id }?.key, p.id)
                    nav.back()
                    nav.toast("已从喵见撤下")
                } catch (e: ApiException) {
                    nav.toast(e.message ?: "撤下失败")
                }
            }
        }

    confirmDelete?.let { c ->
        ConfirmDialog(
            "删除评论",
            if (c.rootId == 0L && c.replyCount > 0) "这条评论下的 ${c.replyCount} 条回复也会一起删除。" else "删除后无法恢复。",
            "删除",
            danger = true,
            onDismiss = { confirmDelete = null },
        ) {
            scope.launch {
                try {
                    val total = app.feed.deleteComment(c.id)
                    if (c.rootId == 0L) comments.removeAll { it.id == c.id }
                    else {
                        val idx = comments.indexOfFirst { it.id == c.rootId }
                        if (idx >= 0) {
                            val root = comments[idx]
                            comments[idx] = root.copy(replies = root.replies.filterNot { it.id == c.id }, replyCount = (root.replyCount - 1).coerceAtLeast(0))
                        }
                    }
                    post = post?.copy(comments = total)?.also { app.feed.patch(it) }
                    nav.toast("评论已删除")
                } catch (e: ApiException) {
                    nav.toast(e.message ?: "删除失败")
                }
            }
        }
    }
}

@Composable
private fun BackRow() {
    val nav = LocalNav.current
    Row(Modifier.height(Dim.bar).padding(horizontal = Space.xs), verticalAlignment = Alignment.CenterVertically) {
        IconButton(onClick = tapped(Buzz.Back) { nav.back() }) { Icon(Icons.AutoMirrored.Rounded.ArrowBack, "返回") }
    }
}

@Composable
private fun AuthorRow(p: FeedPost, modifier: Modifier) {
    val nav = LocalNav.current
    val scheme = MaterialTheme.colorScheme
    val source = remember { com.tomato.miaoji.ui.kit.HeldInteractionSource() }
    val corner = com.tomato.miaoji.ui.kit.pressCorner(source, Radius.xl, Radius.l)
    Row(
        modifier.fillMaxWidth()
            .pressScale(source, 0.98f)
            .clip(RoundedCornerShape(corner))
            .background(scheme.surfaceContainerLow)
            .clickable(source, androidx.compose.material3.ripple()) { nav.go(Route.FeedUser(p.author.id)) }
            .padding(start = Space.m, end = Space.s, top = Space.m, bottom = Space.m)
            .testTag("feed_post_author"),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        FeedAvatar(p.author, 44.dp, onClick = { nav.go(Route.FeedUser(p.author.id)) })
        Column(Modifier.weight(1f).padding(start = Space.m)) {
            Text(p.author.nickname, style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.Bold, maxLines = 1, overflow = TextOverflow.Ellipsis)
            Text(
                Fmt.relative(p.created * 1000),
                style = MaterialTheme.typography.labelMedium,
                color = scheme.onSurfaceVariant,
            )
        }
        if (!p.mine) FollowButton(p.author.id, p.following, compact = true)
    }
}

@Composable
private fun PostTopBar(p: FeedPost, raised: Boolean, menu: Boolean, onMenu: (Boolean) -> Unit, onUnpublish: () -> Unit, onReport: () -> Unit) {
    val nav = LocalNav.current
    val app = MiaojiApp.instance
    val bg by animateFloatAsState(if (raised) 1f else 0f, Motion.defaultEffects(), label = "bar")
    Box(Modifier.fillMaxWidth()) {
    // 底色：有背景图时是重绘背景的玻璃，否则是容器色
    com.tomato.miaoji.ui.kit.BarGlass(progress = { bg }, modifier = Modifier.matchParentSize())
    Row(
        Modifier.fillMaxWidth()
            .windowInsetsPadding(WindowInsets.statusBars)
            .height(Dim.bar)
            .padding(horizontal = Space.xs),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        IconButton(onClick = tapped(Buzz.Back) { nav.back() }) { Icon(Icons.AutoMirrored.Rounded.ArrowBack, "返回") }
        // 滚过作者行后，作者头像和名字从下方升到顶栏
        AnimatedVisibility(
            raised,
            modifier = Modifier.weight(1f),
            enter = slideInVertically(Motion.defaultSpatial()) { it / 2 } + fadeIn(Motion.fastEffects()),
            exit = slideOutVertically(Motion.fastSpatial()) { it / 2 } + fadeOut(Motion.fastEffects()),
        ) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                FeedAvatar(p.author, 32.dp, onClick = { nav.go(Route.FeedUser(p.author.id)) })
                Text(
                    p.author.nickname,
                    style = MaterialTheme.typography.titleMedium,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                    modifier = Modifier.padding(start = Space.s).weight(1f, fill = false),
                )
                if (!p.mine) {
                    Spacer(Modifier.width(Space.s))
                    FollowButton(p.author.id, p.following, compact = true)
                }
            }
        }
        if (!raised) Spacer(Modifier.weight(1f))
        if (!p.mine)
            IconButton(onClick = tapped(action = onReport), modifier = Modifier.testTag("feed_post_report")) {
                Icon(Icons.Outlined.Flag, "举报")
            }
        if (p.mine)
            Box {
                IconButton(onClick = tapped { onMenu(true) }, modifier = Modifier.testTag("feed_post_menu")) {
                    Icon(Icons.Rounded.MoreVert, "更多")
                }
                val noteId = app.feed.published.value.entries.firstOrNull { it.value == p.id }?.key ?: p.noteId
                com.tomato.miaoji.ui.kit.Menu(
                    menu,
                    onDismiss = { onMenu(false) },
                    entries =
                        buildList {
                            if (noteId.isNotEmpty() && app.store.note(noteId) != null)
                                add(
                                    com.tomato.miaoji.ui.kit.MenuEntry("编辑这篇日记", Icons.Rounded.Edit) {
                                        onMenu(false)
                                        nav.go(Route.Editor(noteId, "feed-$noteId"))
                                    }
                                )
                            add(
                                com.tomato.miaoji.ui.kit.MenuEntry("从喵见撤下", Icons.Rounded.VisibilityOff, danger = true, group = 1) {
                                    onMenu(false)
                                    onUnpublish()
                                }
                            )
                        },
                )
            }
    }
    }
}

// 评论区标题所在的列表项：0 顶栏留白、1 标题与作者、2 正文、3 评论标题
private const val CommentsIndex = 3
private val CountPillHeight = 28.dp

// 底部阅读工具栏（与分享页阅读工具条同一表达的 M3 Expressive 浮动工具栏）：大纲、点赞、收藏，
// 最右是带波浪阅读进度环的圆钮，没读到评论区时箭头朝下、点按跳到评论区，到了之后箭头转向上、点按回到顶部
@OptIn(androidx.compose.material3.ExperimentalMaterial3ExpressiveApi::class)
@Composable
private fun ReadingBar(
    p: FeedPost,
    composer: Boolean,
    progress: () -> Float,
    atEnd: Boolean,
    hasOutline: Boolean,
    modifier: Modifier,
    onOutline: () -> Unit,
    onJump: (Boolean) -> Unit,
    onChanged: (FeedPost) -> Unit,
) {
    val lift by animateFloatAsState(if (composer) 1f else 0f, Motion.defaultSpatial(), label = "lift")
    val scheme = MaterialTheme.colorScheme
    val buzz = rememberBuzz()
    Surface(
        modifier =
            modifier
                .windowInsetsPadding(WindowInsets.navigationBars)
                .padding(bottom = Space.l)
                .graphicsLayer {
                    alpha = 1f - lift
                    translationY = lift * 80f
                }
                .testTag("feed_action_bar"),
        shape = CircleShape,
        color = scheme.surfaceContainer,
        shadowElevation = 6.dp,
    ) {
        Row(
            Modifier.padding(start = Space.s, end = Space.xs, top = Space.xs, bottom = Space.xs),
            horizontalArrangement = Arrangement.spacedBy(2.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            if (hasOutline)
                IconButton(onClick = tapped(action = onOutline), modifier = Modifier.testTag("feed_outline_button")) {
                    Icon(Icons.AutoMirrored.Rounded.Toc, "大纲", tint = scheme.onSurfaceVariant)
                }
            LikeButton(p, chip = true, onChanged = onChanged)
            FavButton(p, onChanged)
            Spacer(Modifier.width(Space.xxs))
            JumpPill(progress, atEnd) {
                buzz(Buzz.Tap)
                onJump(atEnd)
            }
        }
    }
}

/**
 * 工具栏最右的跳转钮：一枚胶囊，读到哪里，主色就像水一样从左往右灌到哪里，水面边缘带一道慢慢起伏的波；
 * 箭头在水里的那一半换成反色。读到评论区时水灌满、胶囊略微变宽，箭头转向上，点按回到顶部。
 */
@Composable
private fun JumpPill(progress: () -> Float, atEnd: Boolean, onClick: () -> Unit) {
    val scheme = MaterialTheme.colorScheme
    val src = remember { com.tomato.miaoji.ui.kit.HeldInteractionSource() }
    val turn by animateFloatAsState(if (atEnd) 180f else 0f, Motion.defaultSpatial(), label = "jumpTurn")
    val width by androidx.compose.animation.core.animateDpAsState(if (atEnd) JumpWide else JumpW, Motion.defaultSpatial(), label = "jumpW")
    val shown by animateFloatAsState(progress().coerceIn(0f, 1f), Motion.defaultSpatial(), label = "jumpFill")
    val reduce = com.tomato.miaoji.ui.LocalReduceMotion.current
    val phase =
        if (reduce) remember { mutableStateOf(0f) }
        else
            androidx.compose.animation.core.rememberInfiniteTransition(label = "wave").animateFloat(
                0f,
                (2 * Math.PI).toFloat(),
                androidx.compose.animation.core.infiniteRepeatable(androidx.compose.animation.core.tween(2400, easing = androidx.compose.animation.core.LinearEasing)),
                label = "wavePhase",
            )
    val pill = com.tomato.miaoji.ui.kit.pressPill(src)
    val pct = (shown * 100).toInt()
    Box(
        Modifier.height(JumpH)
            .width(width)
            .pressScale(src, 0.92f)
            .clip(pill)
            .background(scheme.primaryContainer)
            .clickable(src, androidx.compose.material3.ripple(), onClick = onClick)
            .semantics {
                contentDescription = if (atEnd) "回到顶部" else "跳到评论区"
                stateDescription = "已读 $pct%"
            }
            .testTag("feed_jump_button"),
        contentAlignment = Alignment.Center,
    ) {
        val amp = with(androidx.compose.ui.platform.LocalDensity.current) { WaveAmp.toPx() }
        // 水：按进度裁出左侧一段，右缘是起伏的波
        val icon = @Composable { tint: Color ->
            Icon(
                Icons.Rounded.ArrowDownward,
                null,
                tint = tint,
                modifier = Modifier.size(Dim.icon).graphicsLayer { rotationZ = turn },
            )
        }
        icon(scheme.onPrimaryContainer)
        Box(
            Modifier.matchParentSize()
                .graphicsLayer {
                    clip = true
                    shape = WaterShape(if (atEnd) 1f else shown, phase.value, amp)
                }
                .background(scheme.primary),
            contentAlignment = Alignment.Center,
        ) { icon(scheme.onPrimary) }
    }
}

// 水面：左侧按进度填满，右缘是一道正弦波；满格或空格时波收平
private class WaterShape(private val f: Float, private val phase: Float, private val amp: Float) : androidx.compose.ui.graphics.Shape {
    override fun createOutline(
        size: androidx.compose.ui.geometry.Size,
        layoutDirection: androidx.compose.ui.unit.LayoutDirection,
        density: androidx.compose.ui.unit.Density,
    ): androidx.compose.ui.graphics.Outline {
        val edge = size.width * f
        val path = androidx.compose.ui.graphics.Path()
        path.moveTo(0f, 0f)
        val steps = 24
        val flat = f <= 0f || f >= 1f
        for (i in 0..steps) {
            val y = size.height * i / steps
            val wave = if (flat) 0f else amp * kotlin.math.sin(phase + y / size.height * 2f * Math.PI.toFloat())
            path.lineTo((edge + wave).coerceIn(0f, size.width), y)
        }
        path.lineTo(0f, size.height)
        path.close()
        return androidx.compose.ui.graphics.Outline.Generic(path)
    }
}

private val JumpW = 64.dp
private val JumpWide = 76.dp
private val JumpH = 48.dp
private val WaveAmp = 3.dp


// 评论区里写评论的入口：一整条胶囊，左边是自己的头像（未登录时是笔形图标），点按弹出输入框；按下时圆角收紧、轻压
@Composable
private fun CommentEntry(modifier: Modifier, onClick: () -> Unit) {
    val scheme = MaterialTheme.colorScheme
    val me by MiaojiApp.instance.account.user.collectAsState()
    val src = remember { com.tomato.miaoji.ui.kit.HeldInteractionSource() }
    Row(
        modifier.fillMaxWidth()
            .heightIn(min = 56.dp)
            .pressScale(src, 0.98f)
            .clip(com.tomato.miaoji.ui.kit.pressPill(src))
            .background(scheme.surfaceContainerHigh)
            .clickable(src, androidx.compose.material3.ripple(), onClick = tapped(action = onClick))
            .padding(start = Space.s, end = Space.l, top = Space.s, bottom = Space.s)
            .testTag("feed_comment_entry"),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        val u = me
        if (u != null) FeedAvatar(com.tomato.miaoji.data.FeedAuthor(u.id, u.nickname, u.avatarVer), 40.dp)
        else
            Box(Modifier.size(40.dp).clip(CircleShape).background(scheme.primaryContainer), contentAlignment = Alignment.Center) {
                Icon(Icons.Rounded.Edit, null, tint = scheme.onPrimaryContainer, modifier = Modifier.size(20.dp))
            }
        Text(
            "说说你的想法…",
            style = MaterialTheme.typography.bodyLarge,
            color = scheme.onSurfaceVariant,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
            modifier = Modifier.weight(1f).padding(start = Space.m),
        )
    }
}

// 大纲：正文的各级标题，点按跳到对应位置
@Composable
private fun OutlineSheet(entries: List<com.tomato.miaoji.data.OutlineEntry>, onDismiss: () -> Unit, onPick: (com.tomato.miaoji.data.OutlineEntry) -> Unit) {
    val scheme = MaterialTheme.colorScheme
    val st = com.tomato.miaoji.ui.kit.rememberSheetState(onDismiss)
    com.tomato.miaoji.ui.kit.MiaoSheet(st) {
        Text(
            "大纲",
            style = MaterialTheme.typography.titleLarge,
            modifier = Modifier.padding(horizontal = Space.page, vertical = Space.s),
        )
        Column(
            Modifier.fillMaxWidth()
                .heightIn(max = 420.dp)
                .verticalScroll(rememberScrollState())
                .padding(bottom = Space.l)
        ) {
            entries.forEachIndexed { i, e ->
                Row(
                    Modifier.fillMaxWidth()
                        .rise(i)
                        .clickable { st.close { onPick(e) } }
                        .heightIn(min = 48.dp)
                        .padding(start = Space.page + 16.dp * (e.level - 1), end = Space.page)
                        .testTag("feed_outline_$i"),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    Box(
                        Modifier.size(if (e.level == 1) 10.dp else 6.dp)
                            .clip(CircleShape)
                            .background(if (e.level == 1) scheme.primary else scheme.outline)
                    )
                    Spacer(Modifier.width(Space.m))
                    Text(
                        e.text,
                        style = if (e.level == 1) MaterialTheme.typography.titleMedium else MaterialTheme.typography.bodyLarge,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                    )
                }
            }
        }
    }
}

@Composable
private fun FavButton(p: FeedPost, onChanged: (FeedPost) -> Unit) {
    val app = MiaojiApp.instance
    val nav = LocalNav.current
    val scope = rememberCoroutineScope()
    val buzz = rememberBuzz()
    var faved by remember(p.id, p.faved) { mutableStateOf(p.faved) }
    var count by remember(p.id, p.favs) { mutableStateOf(p.favs) }
    var busy by remember { mutableStateOf(false) }
    val drop = remember { Animatable(0f) }
    val reduce = LocalReduceMotion.current
    val tint by animateColorAsState(
        if (faved) MaterialTheme.colorScheme.onTertiaryContainer else MaterialTheme.colorScheme.onSurfaceVariant,
        Motion.defaultEffects(),
        label = "fav",
    )
    val source = remember { com.tomato.miaoji.ui.kit.HeldInteractionSource() }
    Row(
        Modifier.countChip(faved, MaterialTheme.colorScheme.tertiaryContainer, source)
            .clickable(source, null) {
                if (busy || !requireFeedSignIn(nav)) return@clickable
                val on = !faved
                faved = on
                count = (count + if (on) 1 else -1).coerceAtLeast(0)
                buzz(if (on) Buzz.On else Buzz.Off)
                busy = true
                scope.launch {
                    // 收藏时书签从上方落下再回弹
                    if (on && !reduce) {
                        drop.snapTo(-10f)
                        launch { drop.animateTo(0f, androidx.compose.animation.core.spring(0.4f, 600f)) }
                    }
                    try {
                        onChanged(app.feed.fav(p.copy(faved = !on, favs = p.favs), on).also { count = it.favs })
                        if (on) nav.toast("已收藏，可在个人主页查看")
                    } catch (e: ApiException) {
                        faved = !on
                        count = (count + if (on) -1 else 1).coerceAtLeast(0)
                        nav.toast(e.message ?: "操作失败")
                    } finally {
                        busy = false
                    }
                }
            }
            .height(Dim.touch)
            .padding(horizontal = Space.m)
            .semantics { contentDescription = if (faved) "取消收藏，$count 人收藏" else "收藏，$count 人收藏" }
            .testTag("feed_fav_button"),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Icon(
            if (faved) Icons.Rounded.Bookmark else Icons.Rounded.BookmarkBorder,
            null,
            tint = tint,
            modifier = Modifier.graphicsLayer { translationY = drop.value * density },
        )
        Spacer(Modifier.width(Space.xxs))
        RollingNumber(count.toLong(), style = MaterialTheme.typography.labelLarge, color = tint, optical = false)
    }
}

// ---------- 评论 ----------

@Composable
private fun CommentThread(
    c: FeedComment,
    postAuthor: Long,
    canModerate: Boolean,
    modifier: Modifier,
    onReply: (FeedComment) -> Unit,
    onDelete: (FeedComment) -> Unit,
    onReport: (FeedComment) -> Unit,
    onImage: (Long, List<String>, Int) -> Unit,
    onChanged: (FeedComment) -> Unit,
) {
    val app = MiaojiApp.instance
    val scope = rememberCoroutineScope()
    var expanding by remember { mutableStateOf(false) }
    var cursor by remember(c.id) { mutableStateOf("") }
    val more = c.replyCount - c.replies.size
    Column(modifier.fillMaxWidth()) {
        CommentItem(c, postAuthor, canModerate, false, onReply, onDelete, onReport, onImage) { onChanged(it) }
        if (c.replies.isNotEmpty() || more > 0)
            Column(
                Modifier.padding(start = 64.dp, end = Space.xl)
                    .clip(RoundedCornerShape(Radius.m))
                    .background(MaterialTheme.colorScheme.surfaceContainerLow)
                    .padding(vertical = Space.xs)
            ) {
                c.replies.forEach { r ->
                    CommentItem(r, postAuthor, canModerate, true, onReply, onDelete, onReport, onImage) { updated ->
                        onChanged(c.copy(replies = c.replies.map { if (it.id == updated.id) updated else it }))
                    }
                }
                if (more > 0)
                    TextButton(
                        onClick =
                            tapped {
                                if (expanding) return@tapped
                                expanding = true
                                scope.launch {
                                    try {
                                        val after = cursor.ifEmpty { c.replies.lastOrNull()?.id?.toString().orEmpty() }
                                        val page = app.feed.replies(c.id, after)
                                        cursor = page.cursor
                                        onChanged(c.copy(replies = c.replies + page.items.filter { n -> c.replies.none { it.id == n.id } }))
                                    } catch (e: ApiException) {
                                    } finally {
                                        expanding = false
                                    }
                                }
                            },
                        modifier = Modifier.padding(start = Space.xs),
                    ) {
                        if (expanding) Busy(size = 18.dp) else Text("展开 $more 条回复")
                    }
            }
        Spacer(Modifier.height(Space.s))
    }
}

@Composable
private fun CommentItem(
    c: FeedComment,
    postAuthor: Long,
    canModerate: Boolean,
    reply: Boolean,
    onReply: (FeedComment) -> Unit,
    onDelete: (FeedComment) -> Unit,
    onReport: (FeedComment) -> Unit,
    onImage: (Long, List<String>, Int) -> Unit,
    onChanged: (FeedComment) -> Unit,
) {
    val nav = LocalNav.current
    val app = MiaojiApp.instance
    val scope = rememberCoroutineScope()
    val buzz = rememberBuzz()
    var menu by remember { mutableStateOf(false) }
    // 记下按下的位置：长按菜单从手指按住的地方弹出，而不是固定在评论左上角
    var touch by remember { mutableStateOf(androidx.compose.ui.geometry.Offset.Zero) }
    Box {
        Row(
            Modifier.fillMaxWidth()
                .pointerInput(Unit) {
                    awaitEachGesture {
                        val down =
                            awaitFirstDown(
                                requireUnconsumed = false,
                                pass = androidx.compose.ui.input.pointer.PointerEventPass.Initial,
                            )
                        touch = down.position
                    }
                }
                .combinedClickable(
                    onClick = { onReply(c) },
                    onLongClick = {
                        buzz(Buzz.Select)
                        menu = true
                    },
                )
                .padding(start = if (reply) Space.m else Space.xl, end = Space.s, top = Space.s, bottom = Space.xs)
                .testTag("feed_comment_${c.id}")
        ) {
            FeedAvatar(c.author, if (reply) 26.dp else 36.dp, onClick = { nav.go(Route.FeedUser(c.author.id)) })
            Column(Modifier.weight(1f).padding(start = Space.m)) {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Text(
                        c.author.nickname,
                        style = MaterialTheme.typography.labelLarge,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                        modifier = Modifier.weight(1f, fill = false),
                    )
                    if (c.author.id == postAuthor)
                        Text(
                            "作者",
                            style = MaterialTheme.typography.labelSmall,
                            color = MaterialTheme.colorScheme.onPrimary,
                            modifier =
                                Modifier.padding(start = Space.xs)
                                    .clip(CircleShape)
                                    .background(MaterialTheme.colorScheme.primary)
                                    .padding(horizontal = Space.s, vertical = 1.dp),
                        )
                }
                val target = c.replyUser
                Text(
                    androidx.compose.ui.text.buildAnnotatedString {
                        if (target != null && c.replyTo != c.rootId) {
                            append("回复 ")
                            pushStyle(androidx.compose.ui.text.SpanStyle(color = MaterialTheme.colorScheme.primary))
                            append("@" + target.nickname)
                            pop()
                            append("：")
                        }
                        append(c.text)
                    },
                    style = MaterialTheme.typography.bodyLarge,
                    modifier = Modifier.padding(top = Space.xxs),
                )
                if (c.images.isNotEmpty())
                    Row(
                        Modifier.padding(top = Space.s).horizontalScroll(rememberScrollState()),
                        horizontalArrangement = Arrangement.spacedBy(Space.s),
                    ) {
                        c.images.forEachIndexed { i, name ->
                            FeedImage(
                                c.author.id,
                                name,
                                480,
                                Modifier.size(if (c.images.size == 1) 160.dp else 96.dp)
                                    .clip(RoundedCornerShape(Radius.m))
                                    .clickable { onImage(c.author.id, c.images, i) },
                                description = "评论图片 ${i + 1}",
                            )
                        }
                    }
                Row(verticalAlignment = Alignment.CenterVertically, modifier = Modifier.padding(top = Space.xxs)) {
                    Text(
                        Fmt.relative(c.created * 1000),
                        style = MaterialTheme.typography.labelSmall,
                        color = MaterialTheme.colorScheme.outline,
                    )
                    Text(
                        "回复",
                        style = MaterialTheme.typography.labelMedium,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        modifier =
                            Modifier.padding(start = Space.m)
                                .clip(CircleShape)
                                .clickable { onReply(c) }
                                .padding(horizontal = Space.s, vertical = Space.xs),
                    )
                }
            }
            CommentLike(c) { onChanged(it) }
        }
        val density = androidx.compose.ui.platform.LocalDensity.current
        com.tomato.miaoji.ui.kit.Menu(
            menu,
            onDismiss = { menu = false },
            at = with(density) { androidx.compose.ui.unit.DpOffset(touch.x.toDp(), touch.y.toDp()) },
            entries =
                buildList {
                    add(
                        com.tomato.miaoji.ui.kit.MenuEntry("回复", Icons.Rounded.Reply) {
                            menu = false
                            onReply(c)
                        }
                    )
                    add(
                        com.tomato.miaoji.ui.kit.MenuEntry("复制", Icons.Rounded.ContentCopy) {
                            menu = false
                            app.getSystemService(android.content.ClipboardManager::class.java)
                                ?.setPrimaryClip(android.content.ClipData.newPlainText("评论", c.text))
                            nav.toast("已复制")
                        }
                    )
                    if (!c.mine)
                        add(
                            com.tomato.miaoji.ui.kit.MenuEntry("举报", Icons.Outlined.Flag, group = 1) {
                                menu = false
                                onReport(c)
                            }
                        )
                    if (c.mine || canModerate)
                        add(
                            com.tomato.miaoji.ui.kit.MenuEntry("删除", Icons.Rounded.Delete, danger = true, group = 1) {
                                menu = false
                                onDelete(c)
                            }
                        )
                },
        )
    }
}

@Composable
private fun CommentLike(c: FeedComment, onChanged: (FeedComment) -> Unit) {
    val app = MiaojiApp.instance
    val nav = LocalNav.current
    val scope = rememberCoroutineScope()
    val buzz = rememberBuzz()
    var busy by remember { mutableStateOf(false) }
    val tint by animateColorAsState(
        if (c.liked) MaterialTheme.colorScheme.error else MaterialTheme.colorScheme.outline,
        Motion.defaultEffects(),
        label = "cl",
    )
    Row(
        Modifier.clip(CircleShape)
            .clickable {
                if (busy || !requireFeedSignIn(nav)) return@clickable
                val on = !c.liked
                buzz(if (on) Buzz.On else Buzz.Off)
                onChanged(c.copy(liked = on, likes = (c.likes + if (on) 1 else -1).coerceAtLeast(0)))
                busy = true
                scope.launch {
                    try {
                        val n = app.feed.likeComment(c.id, on)
                        onChanged(c.copy(liked = on, likes = n))
                    } catch (e: ApiException) {
                        onChanged(c)
                        nav.toast(e.message ?: "操作失败")
                    } finally {
                        busy = false
                    }
                }
            }
            .heightIn(min = Dim.touch)
            .widthIn(min = Dim.touch)
            .padding(horizontal = Space.s)
            .semantics { contentDescription = if (c.liked) "取消点赞评论" else "点赞评论" },
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.Center,
    ) {
        AnimatedContent(
            c.liked,
            transitionSpec = { (scaleIn(Motion.bouncy(), 0.3f) + fadeIn()) togetherWith (scaleOut(Motion.fastSpatial(), 0.6f) + fadeOut()) },
            label = "clh",
        ) { on ->
            Icon(if (on) Icons.Rounded.Favorite else Icons.Rounded.FavoriteBorder, null, tint = tint, modifier = Modifier.size(18.dp))
        }
        // 点赞数放在爱心右边，数字变化时逐位滚动
        androidx.compose.animation.AnimatedVisibility(
            c.likes > 0,
            enter = expandHorizontally(Motion.fastSpatial()) + fadeIn(Motion.fastEffects()),
            exit = shrinkHorizontally(Motion.fastSpatial()) + fadeOut(Motion.fastEffects()),
        ) {
            com.tomato.miaoji.ui.kit.RollingNumber(
                c.likes.toLong(),
                Modifier.padding(start = Space.xs),
                style = MaterialTheme.typography.labelMedium,
                color = tint,
            )
        }
    }
}

/** 写评论：输入框随输入法升起，可配最多三张图，回复时顶部显示回复对象。 */
@Composable
private fun CommentComposer(
    postId: String,
    replyTo: FeedComment?,
    onClose: () -> Unit,
    onSent: (FeedComment, Int) -> Unit,
) {
    val app = MiaojiApp.instance
    val nav = LocalNav.current
    val ctx = LocalContext.current
    val scope = rememberCoroutineScope()
    val buzz = rememberBuzz()
    val keyboard = LocalSoftwareKeyboardController.current
    var text by rememberSaveable(postId) { mutableStateOf("") }
    val images = remember(postId) { mutableStateListOf<Bitmap>() }
    var sending by remember { mutableStateOf(false) }
    var progress by remember { mutableStateOf(0f) }
    val focus = remember { FocusRequester() }
    LaunchedEffect(replyTo) {
        runCatching { focus.requestFocus() }
        keyboard?.show()
    }
    val pick =
        rememberLauncherForActivityResult(ActivityResultContracts.PickMultipleVisualMedia(MAX_IMAGES)) { uris ->
            scope.launch {
                val room = MAX_IMAGES - images.size
                if (uris.size > room) nav.toast("最多配 $MAX_IMAGES 张图")
                uris.take(room).forEach { u -> decode(ctx, u)?.let { images += it } ?: nav.toast("有图片无法读取，已跳过") }
            }
        }
    val canSend = (text.isNotBlank() || images.isNotEmpty()) && !sending
    val sendSrc = remember { com.tomato.miaoji.ui.kit.HeldInteractionSource() }
    Surface(
        Modifier.fillMaxWidth().imePadding().testTag("feed_composer"),
        shape = RoundedCornerShape(topStart = Radius.xl, topEnd = Radius.xl),
        color = MaterialTheme.colorScheme.surfaceContainerHigh,
        shadowElevation = 8.dp,
    ) {
        Column(Modifier.windowInsetsPadding(WindowInsets.navigationBars).padding(Space.m)) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                AnimatedContent(replyTo, modifier = Modifier.weight(1f), label = "rt") { r ->
                    Text(
                        if (r != null) "回复 @${r.author.nickname}" else "写评论",
                        style = MaterialTheme.typography.titleSmall,
                        color = if (r != null) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.onSurface,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                        modifier = Modifier.padding(start = Space.s),
                    )
                }
                IconButton(onClick = tapped(Buzz.Back, onClose)) { Icon(Icons.Rounded.Close, "收起") }
            }
            TextField(
                text,
                { text = it.take(500) },
                placeholder = { Text(if (replyTo != null) "友善回复，温暖彼此" else "说说你的想法…") },
                modifier = Modifier.fillMaxWidth().heightIn(min = 72.dp, max = 180.dp).focusRequester(focus).testTag("feed_comment_input"),
                shape = RoundedCornerShape(Radius.l),
                colors =
                    TextFieldDefaults.colors(
                        focusedIndicatorColor = Color.Transparent,
                        unfocusedIndicatorColor = Color.Transparent,
                        focusedContainerColor = MaterialTheme.colorScheme.surfaceContainerLowest,
                        unfocusedContainerColor = MaterialTheme.colorScheme.surfaceContainerLowest,
                    ),
                keyboardOptions = KeyboardOptions(imeAction = ImeAction.Default),
                supportingText =
                    if (text.length > 400) ({ Text("${text.length} / 500") }) else null,
            )
            AnimatedVisibility(images.isNotEmpty(), enter = expandVertically(Motion.defaultSpatial()) + fadeIn(), exit = shrinkVertically() + fadeOut()) {
                Row(Modifier.padding(top = Space.s), horizontalArrangement = Arrangement.spacedBy(Space.s)) {
                    images.forEachIndexed { i, bmp ->
                        Box(Modifier.size(72.dp)) {
                            val img = remember(bmp) { bmp.asImageBitmap() }
                            Image(img, "已选图片 ${i + 1}", contentScale = ContentScale.Crop, modifier = Modifier.fillMaxSize().clip(RoundedCornerShape(Radius.m)))
                            Box(
                                Modifier.align(Alignment.TopEnd)
                                    .padding(2.dp)
                                    .size(24.dp)
                                    .clip(CircleShape)
                                    .background(Color.Black.copy(alpha = 0.55f))
                                    .clickable { if (!sending) images.removeAt(i) },
                                contentAlignment = Alignment.Center,
                            ) {
                                Icon(Icons.Rounded.Close, "移除图片 ${i + 1}", tint = Color.White, modifier = Modifier.size(16.dp))
                            }
                        }
                    }
                }
            }
            Row(Modifier.padding(top = Space.s), verticalAlignment = Alignment.CenterVertically) {
                IconButton(
                    onClick =
                        tapped {
                            if (images.size >= MAX_IMAGES) nav.toast("最多配 $MAX_IMAGES 张图")
                            else pick.launch(PickVisualMediaRequest(ActivityResultContracts.PickVisualMedia.ImageOnly))
                        },
                    enabled = !sending,
                    modifier = Modifier.testTag("feed_comment_image"),
                ) {
                    Icon(Icons.Rounded.AddPhotoAlternate, "配图（${images.size}/$MAX_IMAGES）")
                }
                Text(
                    if (sending && images.isNotEmpty()) "正在上传图片 ${(progress * 100).toInt()}%" else "${images.size}/$MAX_IMAGES",
                    style = MaterialTheme.typography.labelMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    modifier = Modifier.weight(1f),
                )
                com.tomato.miaoji.ui.kit.Button(
                    onClick = {
                        if (!canSend) return@Button
                        buzz(Buzz.Confirm)
                        sending = true
                        progress = 0f
                        scope.launch {
                            try {
                                val (c, total) = app.feed.comment(postId, text.trim(), images.toList(), replyTo?.id ?: 0L) { progress = it }
                                text = ""
                                images.clear()
                                keyboard?.hide()
                                onSent(c, total)
                            } catch (e: ApiException) {
                                buzz(Buzz.Error)
                                nav.toast(e.message ?: "发送失败，内容已保留")
                            } finally {
                                sending = false
                            }
                        }
                    },
                    enabled = canSend,
                    interactionSource = sendSrc,
                    modifier = Modifier.pressScale(sendSrc, 0.9f).testTag("feed_comment_send"),
                ) {
                    // 点下发送：纸飞机向右上飞出，加载形状从中心弹出；发送失败或结束时纸飞机从左侧飞回
                    AnimatedContent(
                        sending,
                        transitionSpec = {
                            if (targetState)
                                (scaleIn(Motion.fastSpatial(), initialScale = 0.4f) + fadeIn(Motion.fastEffects()))
                                    .togetherWith(
                                        slideOut(Motion.fastSpatial()) { androidx.compose.ui.unit.IntOffset(it.width * 2, -it.height) } +
                                            fadeOut(Motion.fastEffects())
                                    )
                            else
                                (slideIn(Motion.defaultSpatial()) { androidx.compose.ui.unit.IntOffset(-it.width * 2, 0) } + fadeIn(Motion.fastEffects()))
                                    .togetherWith(scaleOut(Motion.fastSpatial(), targetScale = 0.4f) + fadeOut(Motion.fastEffects()))
                        },
                        label = "sendIcon",
                    ) { busy ->
                        if (busy) Busy(size = 18.dp, color = MaterialTheme.colorScheme.onPrimary)
                        else Icon(Icons.AutoMirrored.Rounded.Send, null, modifier = Modifier.size(18.dp))
                    }
                    Spacer(Modifier.width(Space.s))
                    AnimatedContent(
                        if (sending) "发送中" else "发送",
                        transitionSpec = {
                            (slideInVertically(Motion.fastSpatial()) { it } + fadeIn(Motion.fastEffects()))
                                .togetherWith(slideOutVertically(Motion.fastSpatial()) { -it } + fadeOut(Motion.fastEffects()))
                                .using(androidx.compose.animation.SizeTransform(clip = false))
                        },
                        label = "sendText",
                    ) { t -> Text(t) }
                }
            }
        }
    }
}

private const val MAX_IMAGES = 3

private suspend fun decode(ctx: android.content.Context, uri: Uri): Bitmap? =
    withContext(Dispatchers.IO) {
        runCatching {
                if (Build.VERSION.SDK_INT >= 28)
                    ImageDecoder.decodeBitmap(ImageDecoder.createSource(ctx.contentResolver, uri)) { d, info, _ ->
                        val side = maxOf(info.size.width, info.size.height)
                        if (side > 2000) d.setTargetSampleSize(side / 1600)
                        d.allocator = ImageDecoder.ALLOCATOR_SOFTWARE
                    }
                else
                    ctx.contentResolver.openInputStream(uri)?.use {
                        BitmapFactory.decodeStream(it, null, BitmapFactory.Options().apply { inSampleSize = 2 })
                    }
            }
            .getOrNull()
    }
