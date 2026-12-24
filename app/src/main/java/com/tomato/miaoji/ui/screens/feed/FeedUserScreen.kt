package com.tomato.miaoji.ui.screens.feed

import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.slideInVertically
import androidx.compose.animation.slideOutVertically
import androidx.compose.animation.togetherWith
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBars
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.windowInsetsPadding
import androidx.compose.foundation.lazy.staggeredgrid.LazyVerticalStaggeredGrid
import androidx.compose.foundation.lazy.staggeredgrid.StaggeredGridCells
import androidx.compose.foundation.lazy.staggeredgrid.StaggeredGridItemSpan
import androidx.compose.foundation.lazy.staggeredgrid.rememberLazyStaggeredGridState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.ArrowBack
import androidx.compose.material.icons.rounded.Block
import androidx.compose.material.icons.outlined.Flag
import androidx.compose.material.icons.rounded.BookmarkBorder
import androidx.compose.material.icons.rounded.Edit
import androidx.compose.material.icons.rounded.EditNote
import androidx.compose.material.icons.rounded.GridView
import androidx.compose.material.icons.rounded.PersonOff
import androidx.compose.material.icons.rounded.ViewAgenda
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.derivedStateOf
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.layout.layout
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.selected
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.tomato.miaoji.MiaojiApp
import com.tomato.miaoji.data.ApiException
import com.tomato.miaoji.data.FeedProfile
import com.tomato.miaoji.ui.LocalNav
import com.tomato.miaoji.ui.Route
import com.tomato.miaoji.ui.kit.Buzz
import com.tomato.miaoji.ui.kit.EmptyState
import com.tomato.miaoji.ui.kit.FilledTonalButton
import com.tomato.miaoji.ui.kit.IconButton
import com.tomato.miaoji.ui.kit.MorphIcon
import com.tomato.miaoji.ui.kit.RollingNumber
import com.tomato.miaoji.ui.kit.pageColor
import com.tomato.miaoji.ui.kit.pressScale
import com.tomato.miaoji.ui.kit.rememberBuzz
import com.tomato.miaoji.ui.kit.tapped
import com.tomato.miaoji.ui.theme.Dim
import com.tomato.miaoji.ui.theme.Motion
import com.tomato.miaoji.ui.theme.Radius
import com.tomato.miaoji.ui.theme.Space
import kotlinx.coroutines.launch

/** 个人主页：头图随滚动视差上移，头像靠左压在头图下沿；下面是日记与（本人可见的）收藏。 */
@Composable
fun FeedUserScreen(uid: Long) {
    val app = MiaojiApp.instance
    val nav = LocalNav.current
    val scope = rememberCoroutineScope()
    val buzz = rememberBuzz()
    val settings by app.prefs.settings.collectAsState()
    val me by app.account.user.collectAsState()
    var profile by remember(uid) { mutableStateOf<FeedProfile?>(null) }
    var error by remember(uid) { mutableStateOf<String?>(null) }
    var tab by rememberSaveable(uid) { mutableIntStateOf(0) }
    var reporting by remember { mutableStateOf(false) }
    val isMe = me?.id == uid
    val grid = settings.feedGrid
    val removed by app.feed.removed.collectAsState()
    val patches by app.feed.patches.collectAsState()

    suspend fun load() {
        try {
            profile = app.feed.user(uid)
            error = null
        } catch (e: ApiException) {
            error = e.message
        }
    }
    LaunchedEffect(uid, me?.coverVer, me?.avatarVer, me?.nickname, me?.bio) { load() }

    val posts = rememberPaged("u$uid") { c -> app.feed.userPosts(uid, c) }
    val favs = rememberPaged("f$uid") { c -> if (isMe) app.feed.favorites(c) else com.tomato.miaoji.data.FeedPage(emptyList(), "") }
    val state = rememberLazyStaggeredGridState()
    // 头部滚动量：头部滚出列表后按无穷远处理，头像停在顶栏里
    val pos = { if (state.firstVisibleItemIndex == 0) state.firstVisibleItemScrollOffset.toFloat() else 1e6f }
    val geo = rememberHeroGeometry(Space.l + Space.m)

    Box(Modifier.fillMaxSize().background(pageColor()).testTag("feed_user_screen")) {
        val p = profile
        if (p == null && error != null) {
            Column(Modifier.fillMaxSize().windowInsetsPadding(WindowInsets.statusBars)) {
                Spacer(Modifier.height(Dim.bar))
                ErrorBlock(error!!, { scope.launch { load() } })
            }
        } else
            LazyVerticalStaggeredGrid(
                columns = if (grid) StaggeredGridCells.Adaptive(156.dp) else StaggeredGridCells.Adaptive(600.dp),
                state = state,
                modifier = Modifier.fillMaxSize(),
                contentPadding = androidx.compose.foundation.layout.PaddingValues(start = Space.l, end = Space.l, bottom = Space.x6),
                verticalItemSpacing = Space.m,
                horizontalArrangement = Arrangement.spacedBy(Space.m),
            ) {
                item(key = "head", span = StaggeredGridItemSpan.FullLine) {
                    ProfileHeader(p, uid, isMe, geo, pos) { n -> profile = profile?.copy(following = n.first, followers = n.second) }
                }
                item(key = "tabs", span = StaggeredGridItemSpan.FullLine) {
                    Row(Modifier.fillMaxWidth().padding(top = Space.l), verticalAlignment = Alignment.CenterVertically) {
                        val labels = if (isMe) listOf("日记", "收藏") else listOf("日记")
                        com.tomato.miaoji.ui.kit.ConnectedChoice(
                            labels,
                            tab,
                            onSelect = { tab = it },
                            modifier = Modifier.weight(1f),
                            icons = if (isMe) listOf(Icons.Rounded.EditNote, Icons.Rounded.BookmarkBorder) else listOf(Icons.Rounded.EditNote),
                            fill = false,
                            tagPrefix = "user_tab",
                        )
                        IconButton(onClick = { buzz(Buzz.Segment); app.prefs.update { it.copy(feedGrid = !grid) } }) {
                            MorphIcon(
                                if (grid) Icons.Rounded.ViewAgenda else Icons.Rounded.GridView,
                                if (grid) "切换为列表" else "切换为宫格",
                                tint = MaterialTheme.colorScheme.onSurfaceVariant,
                            )
                        }
                    }
                }
                val paged = if (tab == 1 && isMe) favs else posts
                if (p?.banned == true)
                    item(key = "ban", span = StaggeredGridItemSpan.FullLine) {
                        EmptyState(Icons.Rounded.Block, "该账号已被封禁，日记暂不可见", Modifier.padding(top = Space.x4))
                    }
                else if (!paged.loaded && paged.error != null)
                    item(key = "err", span = StaggeredGridItemSpan.FullLine) {
                        ErrorBlock(paged.error!!, { scope.launch { paged.refresh() } })
                    }
                else
                    postItems(
                        paged,
                        grid,
                        removed,
                        patch = { x -> patches[x.id]?.let { q -> x.copy(likes = q.likes, liked = q.liked, favs = q.favs, faved = q.faved, comments = q.comments) } ?: x },
                        empty = {
                            if (tab == 1) EmptyState(Icons.Rounded.BookmarkBorder, "还没有收藏的日记", Modifier.padding(top = Space.x4))
                            else
                                EmptyState(Icons.Rounded.EditNote, "还没有分享的日记", Modifier.padding(top = Space.x4)) {
                                    if (isMe) FilledTonalButton(onClick = tapped { nav.home() }) { Text("去挑一篇日记") }
                                }
                        },
                        onMore = { scope.launch { paged.more() } },
                        onRetry = { scope.launch { if (paged.items.isEmpty()) paged.refresh() else paged.more() } },
                        showAuthor = tab == 1,
                    )
            }

        // 顶栏：平时透明、只有返回键；头像飞进顶栏后由小头像接手，昵称滑入
        HeroBar(
            geo,
            pos,
            profile?.nickname.orEmpty(),
            onBack = { nav.back() },
            mini = { FeedAvatar(profile?.brief ?: com.tomato.miaoji.data.FeedAuthor(uid, "喵", 0), Hero.Mini) },
            cover = { m -> CoverBanner(uid, profile?.coverVer ?: 0, m) },
        ) {
            if (me?.id != uid && profile != null)
                IconButton(onClick = tapped { if (requireFeedSignIn(nav)) reporting = true }, modifier = Modifier.testTag("user_report")) {
                    Icon(Icons.Outlined.Flag, "举报", tint = MaterialTheme.colorScheme.onSurface)
                }
        }
        if (reporting) ReportDialog("user", uid.toString()) { reporting = false }
    }
}

@Composable
private fun ProfileHeader(
    p: FeedProfile?,
    uid: Long,
    isMe: Boolean,
    geo: HeroGeometry,
    pos: () -> Float,
    onFollow: (Pair<Boolean, Int>) -> Unit,
) {
    val nav = LocalNav.current
    val scheme = MaterialTheme.colorScheme
    // 头图满宽（越过列表左右留白），头像嵌在波浪下沿的凹口里；关注或编辑资料是昵称签名下方的一整条主操作
    Column(Modifier.fillMaxWidth().bleed(Space.l)) {
        HeroCover(uid, p?.coverVer ?: 0, geo, pos, Modifier.testTag("user_cover"))
        HeroSheet {
            Box(Modifier.padding(start = Space.l + Space.m, end = Space.l).pullUp(Hero.Lift)) {
                HeroAvatar(geo, pos) { inner ->
                    FeedAvatar(p?.brief ?: com.tomato.miaoji.data.FeedAuthor(uid, "喵", 0), inner, onClick = if (isMe) ({ nav.go(Route.Profile) }) else null)
                }
            }
            // 大号昵称与签名在头像下方；往上滑时昵称整块飞进顶栏变成标题，“关注了你”与签名随之淡出
            Column(Modifier.padding(start = Space.l + Space.m, end = Space.l, top = Space.m)) {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    HeroName(
                        p?.nickname ?: " ",
                        geo,
                        pos,
                        Modifier.weight(1f, fill = false).semantics { heading() },
                    )
                    if (p?.followsMe == true && !isMe)
                        Text(
                            "关注了你",
                            style = MaterialTheme.typography.labelMedium,
                            color = scheme.onTertiaryContainer,
                            modifier = Modifier.padding(start = Space.s).graphicsLayer { alpha = 1f - geo.name(pos()) * 2f }.clip(CircleShape).background(scheme.tertiaryContainer).padding(horizontal = Space.s, vertical = 3.dp),
                        )
                }
                if (!p?.bio.isNullOrBlank())
                    Text(
                        p!!.bio,
                        style = MaterialTheme.typography.bodyMedium,
                        color = scheme.onSurfaceVariant,
                        maxLines = 3,
                        overflow = TextOverflow.Ellipsis,
                        modifier = Modifier.padding(top = Space.xxs).graphicsLayer { alpha = 1f - geo.name(pos()) },
                    )
            }
            // 主操作：M3E 中号按钮占满整行，按下圆角收紧；关注切换时颜色、图标、文字一起换
            if (p != null)
                Box(Modifier.fillMaxWidth().padding(start = Space.l, end = Space.l, top = Space.l)) {
                    if (isMe) EditProfileButton(Modifier.fillMaxWidth().testTag("user_edit_profile")) { nav.go(Route.Profile) }
                    else FollowButton(uid, p.following, Modifier.fillMaxWidth().testTag("user_follow"), large = true) { on, n -> onFollow(on to n) }
                }
            if (p != null)
                StatStrip(
                    listOf(
                        StatItem(p.posts.toString(), "日记"),
                        StatItem(p.followingCount.toString(), "关注") { nav.go(Route.FeedPeople(uid, followers = false)) },
                        StatItem(p.followers.toString(), "粉丝") { nav.go(Route.FeedPeople(uid, followers = true)) },
                        StatItem(p.likes.toString(), "获赞"),
                    ),
                    Modifier.padding(start = Space.l, end = Space.l, top = Space.l),
                )
        }
    }
}

@OptIn(androidx.compose.material3.ExperimentalMaterial3ExpressiveApi::class)
@Composable
private fun EditProfileButton(modifier: Modifier, onClick: () -> Unit) {
    val h = androidx.compose.material3.ButtonDefaults.MediumContainerHeight
    androidx.compose.material3.FilledTonalButton(
        onClick = tapped(action = onClick),
        shapes = androidx.compose.material3.ButtonDefaults.shapesFor(h),
        modifier = modifier.heightIn(min = h),
        contentPadding = androidx.compose.material3.ButtonDefaults.contentPaddingFor(h),
        interactionSource = com.tomato.miaoji.ui.kit.rememberHeldSource(),
    ) {
        Icon(Icons.Rounded.Edit, null, modifier = Modifier.size(androidx.compose.material3.ButtonDefaults.iconSizeFor(h)))
        Spacer(Modifier.width(androidx.compose.material3.ButtonDefaults.iconSpacingFor(h)))
        Text("编辑资料", style = androidx.compose.material3.ButtonDefaults.textStyleFor(h))
    }
}

/** 一组统计数字：一整条圆角底板，数字在上、名称在下，中间用短竖线分隔；可点的格子按下时圆角收紧、轻压。 */
class StatItem(val value: String?, val label: String, val tag: String? = null, val onClick: (() -> Unit)? = null)

@Composable
fun StatStrip(items: List<StatItem>, modifier: Modifier = Modifier) {
    val scheme = MaterialTheme.colorScheme
    Row(
        modifier.fillMaxWidth()
            .clip(RoundedCornerShape(Radius.lx))
            .background(scheme.surfaceContainerLow)
            .padding(Space.xs)
            .height(androidx.compose.foundation.layout.IntrinsicSize.Min),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        items.forEachIndexed { i, item ->
            if (i > 0)
                Box(Modifier.width(1.dp).fillMaxHeight(0.42f).background(scheme.outlineVariant))
            StatCell(item, Modifier.weight(1f))
        }
    }
}

@Composable
private fun StatCell(item: StatItem, modifier: Modifier) {
    val scheme = MaterialTheme.colorScheme
    val source = remember { com.tomato.miaoji.ui.kit.HeldInteractionSource() }
    val corner = com.tomato.miaoji.ui.kit.pressCorner(source, Radius.l, Radius.s)
    val click = item.onClick
    Column(
        modifier
            .then(if (click != null) Modifier.pressScale(source, 0.94f) else Modifier)
            .clip(RoundedCornerShape(corner))
            .then(
                if (click != null)
                    Modifier.clickable(source, androidx.compose.material3.ripple(), onClick = tapped(action = click))
                else Modifier
            )
            .padding(vertical = Space.m)
            .semantics(mergeDescendants = true) {}
            .let { m -> item.tag?.let { m.testTag(it) } ?: m },
        horizontalAlignment = Alignment.CenterHorizontally,
    ) {
        val v = item.value
        if (v == null) Text("–", style = MaterialTheme.typography.titleLarge, color = scheme.outline)
        else com.tomato.miaoji.ui.kit.RollingText(v, style = MaterialTheme.typography.titleLarge, fontWeight = FontWeight.Black, color = scheme.onSurface)
        // 大字号下名称可折成两行，按均衡断行不留孤字，不截字
        Text(item.label, style = MaterialTheme.typography.labelMedium.copy(lineBreak = androidx.compose.ui.text.style.LineBreak.Heading), color = scheme.onSurfaceVariant, maxLines = 2, textAlign = androidx.compose.ui.text.style.TextAlign.Center)
    }
}

/** 头图：有图时显示图片，没有时用主题色的斜向渐变，两者底部都压一层渐变保证上面的头像清晰。 */
@Composable
fun CoverBanner(uid: Long, ver: Int, modifier: Modifier, local: android.graphics.Bitmap? = null) {
    val scheme = MaterialTheme.colorScheme
    val bmp by androidx.compose.runtime.produceState<android.graphics.Bitmap?>(local, uid, ver, local) {
        value = local ?: MiaojiApp.instance.feed.cover(uid, ver)
    }
    Box(
        modifier.background(
            Brush.linearGradient(listOf(scheme.primaryContainer, scheme.tertiaryContainer, scheme.secondaryContainer))
        )
    ) {
        AnimatedContent(bmp, transitionSpec = { fadeIn(Motion.defaultEffects()) togetherWith fadeOut(Motion.fastEffects()) }, label = "cover") { b ->
            if (b != null) {
                val img = remember(b) { b.asImageBitmap() }
                Image(img, "头图", contentScale = ContentScale.Crop, modifier = Modifier.fillMaxSize())
            } else Box(Modifier.fillMaxSize())
        }
        Box(Modifier.fillMaxSize().background(Brush.verticalGradient(0.5f to Color.Transparent, 1f to Color.Black.copy(alpha = 0.18f))))
    }
}

/** 关注与粉丝列表。 */
@Composable
fun FeedPeopleScreen(uid: Long, followers: Boolean) {
    val app = MiaojiApp.instance
    val nav = LocalNav.current
    val scope = rememberCoroutineScope()
    val paged = rememberPaged("people$uid$followers") { c -> app.feed.people(uid, followers, c) }
    com.tomato.miaoji.ui.kit.PageScaffold(if (followers) "粉丝" else "关注", scrollable = false) {
        androidx.compose.foundation.lazy.LazyColumn(Modifier.fillMaxSize()) {
            if (paged.loaded && paged.items.isEmpty())
                item { EmptyState(Icons.Rounded.PersonOff, if (followers) "还没有粉丝" else "还没有关注任何人", Modifier.padding(top = Space.x5)) }
            items(paged.items.size, key = { paged.items[it].author.id }) { i ->
                val u = paged.items[i]
                if (i >= paged.items.size - 4) LaunchedEffect(paged.items.size) { paged.more() }
                PersonRow(u)
            }
            item { ListFoot(paged) { scope.launch { if (paged.items.isEmpty()) paged.refresh() else paged.more() } } }
        }
    }
}

@Composable
fun PersonRow(u: com.tomato.miaoji.data.FeedPerson) {
    val nav = LocalNav.current
    Row(
        Modifier.fillMaxWidth()
            .clickable(onClick = tapped { nav.go(Route.FeedUser(u.author.id)) })
            .padding(horizontal = Space.l, vertical = Space.m),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        FeedAvatar(u.author, 48.dp)
        Column(Modifier.weight(1f).padding(horizontal = Space.m)) {
            Text(u.author.nickname, style = MaterialTheme.typography.titleMedium, maxLines = 1, overflow = TextOverflow.Ellipsis)
            if (u.bio.isNotBlank())
                Text(u.bio, style = MaterialTheme.typography.bodyMedium, color = MaterialTheme.colorScheme.onSurfaceVariant, maxLines = 1, overflow = TextOverflow.Ellipsis)
        }
        FollowButton(u.author.id, u.following, compact = true)
    }
}

// 让头部越过网格左右内边距铺满整宽
fun Modifier.bleed(h: androidx.compose.ui.unit.Dp): Modifier =
    this.then(
        Modifier.layout { m, c ->
            val extra = h.roundToPx() * 2
            val w = c.maxWidth + extra
            val pl = m.measure(c.copy(minWidth = w, maxWidth = w))
            layout(c.maxWidth, pl.height) { pl.place(-extra / 2, 0) }
        }
    )

fun Modifier.pullUp(by: androidx.compose.ui.unit.Dp): Modifier =
    this.then(
        Modifier.layout { m, c ->
            val px = by.roundToPx()
            val pl = m.measure(c)
            layout(pl.width, (pl.height - px).coerceAtLeast(0)) { pl.place(0, -px) }
        }
    )
