@file:OptIn(androidx.compose.material3.ExperimentalMaterial3ExpressiveApi::class)

package com.tomato.miaoji.ui.screens.feed

import com.tomato.miaoji.ui.kit.pickDip
import androidx.compose.foundation.selection.selectable
import androidx.compose.foundation.selection.selectableGroup
import androidx.compose.animation.slideOutVertically
import androidx.compose.animation.slideInVertically
import android.graphics.Bitmap
import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.animateContentSize
import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.scaleIn
import androidx.compose.animation.scaleOut
import androidx.compose.animation.togetherWith
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.interaction.collectIsPressedAsState
import androidx.compose.ui.platform.testTag
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.detectTransformGestures
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxScope
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawing
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.windowInsetsPadding
import androidx.compose.foundation.lazy.staggeredgrid.LazyStaggeredGridScope
import androidx.compose.foundation.lazy.staggeredgrid.StaggeredGridItemSpan
import androidx.compose.foundation.pager.HorizontalPager
import androidx.compose.foundation.pager.rememberPagerState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Check
import androidx.compose.material.icons.rounded.ChatBubbleOutline
import androidx.compose.material.icons.rounded.Close
import androidx.compose.material.icons.rounded.CloudOff
import androidx.compose.material.icons.rounded.Favorite
import androidx.compose.material.icons.rounded.FavoriteBorder
import androidx.compose.material.icons.rounded.PersonAdd
import androidx.compose.material.icons.rounded.PhotoLibrary
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.Stable
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.produceState
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import com.tomato.miaoji.MiaojiApp
import com.tomato.miaoji.data.ApiException
import com.tomato.miaoji.data.FeedAuthor
import com.tomato.miaoji.data.FeedPage
import com.tomato.miaoji.data.FeedPost
import com.tomato.miaoji.ui.LocalNav
import com.tomato.miaoji.ui.LocalReduceMotion
import com.tomato.miaoji.ui.Route
import com.tomato.miaoji.ui.kit.Avatar
import com.tomato.miaoji.ui.kit.Busy
import com.tomato.miaoji.ui.kit.Buzz
import com.tomato.miaoji.ui.kit.EmptyState
import com.tomato.miaoji.ui.kit.FilledTonalButton
import com.tomato.miaoji.ui.kit.Fmt
import com.tomato.miaoji.ui.kit.IconButton
import com.tomato.miaoji.ui.kit.RollingNumber
import com.tomato.miaoji.ui.kit.TextButton
import com.tomato.miaoji.ui.kit.pressScale
import com.tomato.miaoji.ui.kit.rememberBuzz
import com.tomato.miaoji.ui.kit.sharedContainer
import com.tomato.miaoji.ui.kit.tapped
import com.tomato.miaoji.ui.theme.Dim
import com.tomato.miaoji.ui.theme.Motion
import com.tomato.miaoji.ui.theme.Radius
import com.tomato.miaoji.ui.theme.Space
import kotlinx.coroutines.launch

// ---------- 图片 ----------

@Composable
fun rememberFeedImage(uid: Long, name: String, maxSide: Int): Bitmap? {
    val bmp by
        produceState<Bitmap?>(null, uid, name, maxSide) {
            value = if (name.isEmpty()) null else MiaojiApp.instance.feed.image(uid, name, maxSide)
        }
    return bmp
}

@Composable
fun rememberFeedAvatar(a: FeedAuthor): Bitmap? {
    val me = MiaojiApp.instance.account.user.value
    val mine by MiaojiApp.instance.account.avatar.collectAsState()
    if (me != null && me.id == a.id) return mine
    val bmp by
        produceState<Bitmap?>(null, a.id, a.avatarVer) {
            value = MiaojiApp.instance.feed.avatar(a)
        }
    return bmp
}

@Composable
fun FeedAvatar(a: FeedAuthor, size: Dp, modifier: Modifier = Modifier, onClick: (() -> Unit)? = null) {
    Avatar(rememberFeedAvatar(a), a.nickname, size, modifier, onClick)
}

// 渐显的远程图：加载完成前是带主题色的底，加载后淡入
@Composable
fun FeedImage(
    uid: Long,
    name: String,
    maxSide: Int,
    modifier: Modifier = Modifier,
    contentScale: ContentScale = ContentScale.Crop,
    description: String? = null,
) {
    val bmp = rememberFeedImage(uid, name, maxSide)
    val a by animateFloatAsState(if (bmp != null) 1f else 0f, Motion.defaultEffects(), label = "img")
    Box(modifier.background(MaterialTheme.colorScheme.surfaceContainerHigh)) {
        if (bmp != null) {
            val img = remember(bmp) { bmp.asImageBitmap() }
            Image(
                img,
                description,
                contentScale = contentScale,
                modifier = Modifier.fillMaxSize().graphicsLayer { alpha = a },
            )
        }
    }
}

// ---------- 分页 ----------

/** 一个可下拉刷新、滚到底继续加载的列表。load(cursor) 返回一页；空游标表示没有更多。 */
@Stable
class Paged<T>(private val load: suspend (String) -> FeedPage<T>) {
    // 每个列表各自一个来源标记：同一篇日记同时出现在“最新”“关注”、话题或主页里时，
    // 打开与返回的容器变换只和点开它的那张卡片配对，不会缩回到另一页里的同名卡片上
    val origin: String = "s" + (nextOrigin++)
    var items by mutableStateOf<List<T>>(emptyList())
    var cursor by mutableStateOf("")
    var loading by mutableStateOf(false)
    var refreshing by mutableStateOf(false)
    var error by mutableStateOf<String?>(null)
    var loaded by mutableStateOf(false)
    private var gen = 0

    val end: Boolean
        get() = loaded && cursor.isEmpty()

    suspend fun refresh(silent: Boolean = false) {
        val g = ++gen
        if (loaded && !silent) refreshing = true
        if (!loaded) loading = true
        try {
            val p = load("")
            if (g != gen) return
            items = p.items
            cursor = p.cursor
            error = null
            loaded = true
        } catch (e: ApiException) {
            if (g == gen) error = e.message ?: "加载失败"
        } finally {
            if (g == gen) {
                loading = false
                refreshing = false
            }
        }
    }

    suspend fun more() {
        if (loading || refreshing || cursor.isEmpty()) return
        val g = gen
        loading = true
        try {
            val p = load(cursor)
            if (g != gen) return
            items = items + p.items
            cursor = p.cursor
            error = null
        } catch (e: ApiException) {
            if (g == gen) error = e.message ?: "加载失败"
        } finally {
            if (g == gen) loading = false
        }
    }

    fun update(f: (List<T>) -> List<T>) {
        items = f(items)
    }
}

@Composable
fun <T> rememberPaged(vararg keys: Any?, load: suspend (String) -> FeedPage<T>): Paged<T> {
    val p = remember(*keys) { Paged(load) }
    LaunchedEffect(p) { if (!p.loaded) p.refresh() }
    return p
}

private var nextOrigin = 0

// ---------- 帖子列表 ----------

/** 帖子在宫格或列表里的条目，附带列表尾部的加载、出错与到底提示。 */
fun LazyStaggeredGridScope.postItems(
    paged: Paged<FeedPost>,
    grid: Boolean,
    removed: Set<String>,
    patch: (FeedPost) -> FeedPost,
    empty: @Composable () -> Unit,
    onMore: () -> Unit,
    onRetry: () -> Unit,
    showAuthor: Boolean = true,
) {
    val shown = paged.items.filter { it.id !in removed }
    if (paged.loaded && shown.isEmpty() && paged.error == null) {
        item(key = "empty", span = StaggeredGridItemSpan.FullLine) { empty() }
        return
    }
    items(shown.size, key = { "p-" + shown[it].id }, contentType = { if (grid) "pg" else "pl" }) { i ->
        val p = patch(shown[i])
        if (i >= shown.size - 4) LaunchedEffect(shown.size) { onMore() }
        Box(Modifier.animateItem(fadeInSpec = null, fadeOutSpec = null, placementSpec = Motion.offsetSpatial)) {
            if (grid) PostTile(p, i, showAuthor, paged.origin) else PostRow(p, i, showAuthor, paged.origin)
        }
    }
    item(key = "foot", span = StaggeredGridItemSpan.FullLine, contentType = "foot") {
        ListFoot(paged, onRetry)
    }
}

@Composable
fun ListFoot(paged: Paged<*>, onRetry: () -> Unit) {
    Box(Modifier.fillMaxWidth().heightIn(min = Dim.touch + Space.l), contentAlignment = Alignment.Center) {
        when {
            paged.error != null && paged.items.isNotEmpty() ->
                TextButton(onClick = tapped(action = onRetry)) { Text("加载失败，点按重试") }
            paged.error != null -> ErrorBlock(paged.error!!, onRetry)
            paged.loading && !paged.refreshing -> Busy()
            paged.end && paged.items.isNotEmpty() -> ListEnd()
        }
    }
}

// 列表到头的标记：不写字，两段细线夹着一枚小曲奇，曲奇转着弹进来、细线从中间向两侧展开
@Composable
private fun ListEnd() {
    val reduce = com.tomato.miaoji.ui.LocalReduceMotion.current
    val pop = remember { androidx.compose.animation.core.Animatable(if (reduce) 1f else 0f) }
    val line = remember { androidx.compose.animation.core.Animatable(if (reduce) 1f else 0f) }
    LaunchedEffect(Unit) {
        if (reduce) return@LaunchedEffect
        launch { pop.animateTo(1f, Motion.bouncy()) }
        line.animateTo(1f, Motion.defaultSpatial())
    }
    val scheme = MaterialTheme.colorScheme
    Row(
        Modifier.semantics { contentDescription = "已经到底了" },
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Box(
            Modifier.width(40.dp)
                .height(2.dp)
                .graphicsLayer {
                    scaleX = line.value
                    transformOrigin = androidx.compose.ui.graphics.TransformOrigin(1f, 0.5f)
                }
                .clip(CircleShape)
                .background(scheme.outlineVariant)
        )
        Box(
            Modifier.padding(horizontal = Space.m)
                .size(28.dp)
                .graphicsLayer {
                    scaleX = pop.value
                    scaleY = pop.value
                    rotationZ = (1f - pop.value) * -60f
                }
                .clip(com.tomato.miaoji.ui.kit.BlobShape)
                .background(scheme.secondaryContainer),
            contentAlignment = Alignment.Center,
        ) {
            Icon(Icons.Rounded.Check, null, tint = scheme.onSecondaryContainer, modifier = Modifier.size(16.dp))
        }
        Box(
            Modifier.width(40.dp)
                .height(2.dp)
                .graphicsLayer {
                    scaleX = line.value
                    transformOrigin = androidx.compose.ui.graphics.TransformOrigin(0f, 0.5f)
                }
                .clip(CircleShape)
                .background(scheme.outlineVariant)
        )
    }
}

@Composable
fun ErrorBlock(msg: String, onRetry: () -> Unit, modifier: Modifier = Modifier) {
    EmptyState(Icons.Rounded.CloudOff, msg, modifier.padding(vertical = Space.x3)) {
        FilledTonalButton(onClick = tapped(action = onRetry)) { Text("重试") }
    }
}

// 没有配图的日记用纸片样式：大字摘录铺在按帖子换色的底上，宫格里一眼能分出每篇
@Composable
private fun paperColors(seed: String): Pair<Color, Color> {
    val s = MaterialTheme.colorScheme
    val k = (seed.hashCode() and Int.MAX_VALUE) % 4
    return when (k) {
        0 -> s.primaryContainer to s.onPrimaryContainer
        1 -> s.secondaryContainer to s.onSecondaryContainer
        2 -> s.tertiaryContainer to s.onTertiaryContainer
        else -> s.surfaceContainerHighest to s.onSurface
    }
}

private fun clampRatio(r: Float) = if (r <= 0f) 1f else r.coerceIn(0.66f, 1.6f)

// 宫格卡片：首图按原比例（限制在竖 2:3 到横 8:5 之间），下方标题、作者与点赞
@Composable
fun PostTile(p: FeedPost, index: Int, showAuthor: Boolean = true, origin: String = "") {
    val nav = LocalNav.current
    val shape = RoundedCornerShape(Radius.lx)
    val source = remember { com.tomato.miaoji.ui.kit.HeldInteractionSource() }
    Column(
        Modifier.fillMaxWidth()
            .feedCardBounds(feedOrigin(origin, p.id))
            .pressScale(source, 0.97f)
            .clip(shape)
            .background(MaterialTheme.colorScheme.surfaceContainerLow)
            .clickable(source, null, onClick = tapped { nav.go(Route.FeedPost(p.id, origin = feedOrigin(origin, p.id))) })
            .semantics { contentDescription = "日记：${p.heading}，${p.author.nickname}" }
    ) {
        if (p.cover.isNotEmpty())
            Box {
                FeedImage(
                    p.author.id,
                    p.cover,
                    720,
                    Modifier.fillMaxWidth().aspectRatio(clampRatio(p.coverRatio)),
                )
                if (p.imageCount > 1) CountBadge(p.imageCount)
            }
        else {
            val (bg, fg) = paperColors(p.id)
            Box(
                Modifier.fillMaxWidth().heightIn(min = 120.dp).background(bg).padding(Space.l),
                contentAlignment = Alignment.BottomStart,
            ) {
                Text(
                    "“",
                    style = MaterialTheme.typography.displayLarge,
                    color = fg.copy(alpha = 0.25f),
                    fontWeight = FontWeight.Black,
                    modifier = Modifier.align(Alignment.TopStart),
                )
                Text(
                    p.excerpt.ifBlank { p.title }.take(90),
                    style = MaterialTheme.typography.titleMedium,
                    color = fg,
                    maxLines = 5,
                    overflow = TextOverflow.Ellipsis,
                    modifier = Modifier.padding(top = Space.x3),
                )
            }
        }
        Column(Modifier.padding(start = Space.m, end = Space.xs, top = Space.s, bottom = Space.xs)) {
            if (p.title.isNotBlank())
                Text(
                    p.title,
                    style = MaterialTheme.typography.titleSmall,
                    maxLines = 2,
                    overflow = TextOverflow.Ellipsis,
                    modifier = Modifier.padding(end = Space.s),
                )
            Row(verticalAlignment = Alignment.CenterVertically) {
                if (showAuthor) {
                    FeedAvatar(p.author, 20.dp)
                    Text(
                        p.author.nickname,
                        style = MaterialTheme.typography.labelMedium,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                        modifier = Modifier.weight(1f).padding(start = Space.xs),
                    )
                } else
                    Text(
                        Fmt.relative(p.created * 1000),
                        style = MaterialTheme.typography.labelMedium,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        modifier = Modifier.weight(1f),
                    )
                LikeButton(p, small = true)
            }
        }
    }
}

@Composable
private fun BoxScope.CountBadge(n: Int) {
    Row(
        Modifier.align(Alignment.TopEnd)
            .padding(Space.s)
            .clip(CircleShape)
            .background(Color.Black.copy(alpha = 0.45f))
            .padding(horizontal = Space.s, vertical = Space.xxs),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Icon(Icons.Rounded.PhotoLibrary, null, tint = Color.White, modifier = Modifier.size(12.dp))
        Spacer(Modifier.width(Space.xxs))
        Text("$n", style = MaterialTheme.typography.labelSmall, color = Color.White)
    }
}

// 列表卡片：左侧作者、标题与三行摘录，右侧缩略图
@Composable
fun PostRow(p: FeedPost, index: Int, showAuthor: Boolean = true, origin: String = "") {
    val nav = LocalNav.current
    val shape = RoundedCornerShape(Radius.lx)
    val source = remember { com.tomato.miaoji.ui.kit.HeldInteractionSource() }
    Column(
        Modifier.fillMaxWidth()
            .feedCardBounds(feedOrigin(origin, p.id))
            .pressScale(source, 0.98f)
            .clip(shape)
            .background(MaterialTheme.colorScheme.surfaceContainerLow)
            .clickable(source, null, onClick = tapped { nav.go(Route.FeedPost(p.id, origin = feedOrigin(origin, p.id))) })
            .padding(start = Space.l, top = Space.l, end = Space.s, bottom = Space.xs)
    ) {
        if (showAuthor)
            Row(verticalAlignment = Alignment.CenterVertically, modifier = Modifier.padding(end = Space.s)) {
                FeedAvatar(p.author, 28.dp, onClick = { nav.go(Route.FeedUser(p.author.id)) })
                Column(Modifier.weight(1f).padding(start = Space.s)) {
                    Text(p.author.nickname, style = MaterialTheme.typography.labelLarge, maxLines = 1, overflow = TextOverflow.Ellipsis)
                    Text(
                        Fmt.relative(p.created * 1000),
                        style = MaterialTheme.typography.labelSmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                }
            }
        Row(Modifier.padding(top = if (showAuthor) Space.m else 0.dp, end = Space.s)) {
            Column(Modifier.weight(1f)) {
                if (p.title.isNotBlank())
                    Text(p.title, style = MaterialTheme.typography.titleMedium, maxLines = 2, overflow = TextOverflow.Ellipsis)
                if (p.excerpt.isNotBlank())
                    Text(
                        p.excerpt,
                        style = MaterialTheme.typography.bodyMedium,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        maxLines = 3,
                        overflow = TextOverflow.Ellipsis,
                        modifier = Modifier.padding(top = Space.xxs),
                    )
            }
            if (p.cover.isNotEmpty())
                FeedImage(
                    p.author.id,
                    p.cover,
                    360,
                    Modifier.padding(start = Space.m).size(88.dp).clip(RoundedCornerShape(Radius.m)),
                )
        }
        Row(verticalAlignment = Alignment.CenterVertically) {
            Row(Modifier.weight(1f), horizontalArrangement = Arrangement.spacedBy(Space.xs)) {
                p.topics.take(2).forEach { TopicChip(it, small = true) }
            }
            Icon(
                Icons.Rounded.ChatBubbleOutline,
                null,
                tint = MaterialTheme.colorScheme.onSurfaceVariant,
                modifier = Modifier.size(16.dp),
            )
            Text(
                "${p.comments}",
                style = MaterialTheme.typography.labelMedium,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                modifier = Modifier.padding(start = Space.xxs, end = Space.xs).semantics { contentDescription = "${p.comments} 条评论" },
            )
            LikeButton(p, small = true)
        }
    }
}

@Composable
fun TopicChip(name: String, small: Boolean = false, onClick: (() -> Unit)? = null) {
    val nav = LocalNav.current
    val click = onClick ?: { nav.go(Route.FeedTopic(name)) }
    val src = remember { com.tomato.miaoji.ui.kit.HeldInteractionSource() }
    Surface(
        onClick = tapped(action = click),
        shape = com.tomato.miaoji.ui.kit.pressPill(src),
        color = MaterialTheme.colorScheme.secondaryContainer,
        contentColor = MaterialTheme.colorScheme.onSecondaryContainer,
        interactionSource = src,
        modifier = Modifier.heightIn(min = if (small) 28.dp else 36.dp).pressScale(src, 0.94f),
    ) {
        Box(Modifier.padding(horizontal = if (small) Space.s else Space.m), contentAlignment = Alignment.Center) {
            Text(
                "#$name",
                style = if (small) MaterialTheme.typography.labelMedium else MaterialTheme.typography.labelLarge,
                maxLines = 1,
                modifier = Modifier.padding(vertical = if (small) Space.xs else Space.s),
            )
        }
    }
}

// ---------- 互动按钮 ----------

/**
 * 底部操作条里的计数按钮外形（M3 Expressive 可切换按钮）：未选中是透明的胶囊，选中后填上对应的容器色、圆角收成圆角方形；
 * 按下时圆角再收紧一档并略微压扁，轻点也能看到完整回弹。
 */
@Composable
fun Modifier.countChip(active: Boolean, container: Color, source: androidx.compose.foundation.interaction.MutableInteractionSource): Modifier {
    val pressed by source.collectIsPressedAsState()
    val reduce = LocalReduceMotion.current
    val bg by animateColorAsState(if (active) container else container.copy(alpha = 0f), Motion.defaultEffects(), label = "chipBg")
    val corner by
        androidx.compose.animation.core.animateDpAsState(
            when {
                reduce -> ChipRound
                pressed -> ChipPressed
                active -> ChipActive
                else -> ChipRound
            },
            Motion.fastSpatial(),
            label = "chipCorner",
        )
    val squash by animateFloatAsState(if (pressed && !reduce) 0.94f else 1f, Motion.fastSpatial(), label = "chipSquash")
    return graphicsLayer {
            scaleX = squash
            scaleY = squash
        }
        .clip(RoundedCornerShape(corner))
        .background(bg)
}

private val ChipRound = 24.dp
private val ChipActive = 14.dp
private val ChipPressed = 8.dp

/** 点赞：心形按下即变，弹一下并迸出一圈；数字滚动更新。请求失败回滚。 */
@Composable
fun LikeButton(p: FeedPost, small: Boolean = false, chip: Boolean = false, onChanged: (FeedPost) -> Unit = {}) {
    val app = MiaojiApp.instance
    val nav = LocalNav.current
    val scope = rememberCoroutineScope()
    val buzz = rememberBuzz()
    var liked by remember(p.id, p.liked) { mutableStateOf(p.liked) }
    var count by remember(p.id, p.likes) { mutableStateOf(p.likes) }
    var busy by remember { mutableStateOf(false) }
    val pop = remember { Animatable(1f) }
    val reduce = LocalReduceMotion.current
    val tint by animateColorAsState(
        when {
            liked && chip -> MaterialTheme.colorScheme.onErrorContainer
            liked -> MaterialTheme.colorScheme.error
            else -> MaterialTheme.colorScheme.onSurfaceVariant
        },
        Motion.defaultEffects(),
        label = "like",
    )
    val source = com.tomato.miaoji.ui.kit.rememberHeldSource()
    Row(
        (if (chip) Modifier.countChip(liked, MaterialTheme.colorScheme.errorContainer, source) else Modifier.clip(CircleShape))
            .clickable(source, if (chip) null else androidx.compose.material3.ripple()) {
                if (busy) return@clickable
                if (!requireFeedSignIn(nav)) return@clickable
                val on = !liked
                liked = on
                count = (count + if (on) 1 else -1).coerceAtLeast(0)
                buzz(if (on) Buzz.On else Buzz.Off)
                busy = true
                scope.launch {
                    if (on && !reduce) {
                        pop.snapTo(0.6f)
                        launch { pop.animateTo(1f, androidx.compose.animation.core.spring(0.35f, 700f)) }
                    }
                    try {
                        onChanged(app.feed.like(p.copy(liked = !on, likes = p.likes), on).also { count = it.likes })
                    } catch (e: ApiException) {
                        liked = !on
                        count = (count + if (on) -1 else 1).coerceAtLeast(0)
                        nav.toast(e.message ?: "操作失败")
                    } finally {
                        busy = false
                    }
                }
            }
            .heightIn(min = if (small) 36.dp else Dim.touch)
            .padding(horizontal = if (small) Space.s else Space.m)
            .semantics { contentDescription = if (liked) "取消点赞，已有 $count 个赞" else "点赞，已有 $count 个赞" }
            .testTag("feed_like_button"),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Icon(
            if (liked) Icons.Rounded.Favorite else Icons.Rounded.FavoriteBorder,
            null,
            tint = tint,
            modifier =
                Modifier.size(if (small) 16.dp else Dim.icon).graphicsLayer {
                    scaleX = pop.value
                    scaleY = pop.value
                },
        )
        Spacer(Modifier.width(Space.xxs))
        RollingNumber(
            count.toLong(),
            style = if (small) MaterialTheme.typography.labelMedium else MaterialTheme.typography.labelLarge,
            color = tint,
            optical = !chip,
        )
    }
}

/** 关注按钮：未关注是实心主色“关注”，关注后收成浅色“已关注”并带勾，宽度跟着内容弹性变化。 */
@Composable
fun FollowButton(
    uid: Long,
    initial: Boolean,
    modifier: Modifier = Modifier,
    compact: Boolean = false,
    large: Boolean = false,
    onChanged: (Boolean, Int) -> Unit = { _, _ -> },
) {
    val app = MiaojiApp.instance
    val nav = LocalNav.current
    val scope = rememberCoroutineScope()
    val buzz = rememberBuzz()
    val shared by app.feed.follows.collectAsState()
    var on by remember(uid, initial) { mutableStateOf(initial) }
    LaunchedEffect(shared[uid]) { shared[uid]?.let { on = it } }
    var busy by remember { mutableStateOf(false) }
    val me = app.account.user.value?.id
    if (me == uid) return
    // M3 Expressive 切换按钮：按住时整颗胶囊的圆角收紧成方圆、松手按弹簧回弹；
    // 关注后换成选中形状与次级色，图标在 + 人像与对勾之间转着换形，宽度随文字弹性伸缩
    val scheme = MaterialTheme.colorScheme
    // large：个人主页的整行主操作，用 M3E 中号按钮尺寸（高度、内边距、图标与字号都取中号规格）
    val height = if (large) androidx.compose.material3.ButtonDefaults.MediumContainerHeight else if (compact) 36.dp else 40.dp
    androidx.compose.material3.ToggleButton(
        checked = on,
        onCheckedChange = { next ->
            if (busy || !requireFeedSignIn(nav)) return@ToggleButton
            on = next
            buzz(if (next) Buzz.Confirm else Buzz.Off)
            busy = true
            scope.launch {
                try {
                    onChanged(next, app.feed.follow(uid, next))
                } catch (e: ApiException) {
                    on = !next
                    nav.toast(e.message ?: "操作失败")
                } finally {
                    busy = false
                }
            }
        },
        modifier = modifier.heightIn(min = height).animateContentSize(Motion.defaultSpatial()).pickDip(on),
        shapes = androidx.compose.material3.ToggleButtonDefaults.shapesFor(height),
        colors =
            androidx.compose.material3.ToggleButtonDefaults.colors(
                containerColor = scheme.primary,
                contentColor = scheme.onPrimary,
                checkedContainerColor = scheme.secondaryContainer,
                checkedContentColor = scheme.onSecondaryContainer,
            ),
        contentPadding = if (large) androidx.compose.material3.ButtonDefaults.contentPaddingFor(height) else PaddingValues(horizontal = if (compact) Space.m else Space.l),
        interactionSource = com.tomato.miaoji.ui.kit.rememberHeldSource(),
    ) {
        com.tomato.miaoji.ui.kit.MorphIcon(
            if (on) Icons.Rounded.Check else Icons.Rounded.PersonAdd,
            null,
            size = if (large) androidx.compose.material3.ButtonDefaults.iconSizeFor(height) else 18.dp,
        )
        Spacer(Modifier.width(if (large) androidx.compose.material3.ButtonDefaults.iconSpacingFor(height) else Space.xs))
        AnimatedContent(
            on,
            transitionSpec = {
                (slideInVertically(Motion.fastSpatial()) { it / 2 } + fadeIn(Motion.fastEffects())) togetherWith
                    (slideOutVertically(Motion.fastSpatial()) { -it / 2 } + fadeOut(Motion.fastEffects()))
            },
            label = "ftx",
        ) { f -> Text(if (f) "已关注" else "关注", style = if (large) androidx.compose.material3.ButtonDefaults.textStyleFor(height) else MaterialTheme.typography.labelLarge, maxLines = 1) }
    }
}

fun requireFeedSignIn(nav: com.tomato.miaoji.ui.Navigator): Boolean {
    if (MiaojiApp.instance.account.user.value != null) return true
    nav.go(Route.Auth())
    nav.toast("登录后才能参与喵见")
    return false
}

// ---------- 看图 ----------

/** 全屏看图：左右滑动切换，双指缩放。 */
@Composable
fun FeedImageViewer(uid: Long, images: List<String>, start: Int, onClose: () -> Unit) {
    com.tomato.miaoji.ui.kit.FullscreenLayer(onBack = onClose) {
        val pager = rememberPagerState(initialPage = start.coerceIn(0, (images.size - 1).coerceAtLeast(0))) { images.size }
        Box(Modifier.fillMaxSize().background(Color.Black)) {
            HorizontalPager(pager, Modifier.fillMaxSize(), key = { images[it] }) { i ->
                ZoomImage(uid, images[i])
            }
            Row(
                Modifier.fillMaxWidth().windowInsetsPadding(WindowInsets.safeDrawing).padding(Space.xs),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                IconButton(onClick = tapped(Buzz.Back, onClose)) { Icon(Icons.Rounded.Close, "关闭", tint = Color.White) }
                Spacer(Modifier.weight(1f))
                if (images.size > 1)
                    Text(
                        "${pager.currentPage + 1} / ${images.size}",
                        color = Color.White,
                        style = MaterialTheme.typography.labelLarge,
                        modifier = Modifier.padding(end = Space.l),
                    )
            }
        }
    }
}

@Composable
private fun ZoomImage(uid: Long, name: String) {
    val bmp = rememberFeedImage(uid, name, 2560)
    var scale by remember { mutableStateOf(1f) }
    var offset by remember { mutableStateOf(androidx.compose.ui.geometry.Offset.Zero) }
    Box(Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
        if (bmp == null) Busy(color = Color.White)
        else {
            val img = remember(bmp) { bmp.asImageBitmap() }
            Image(
                img,
                null,
                contentScale = ContentScale.Fit,
                modifier =
                    Modifier.fillMaxSize()
                        .pointerInput(Unit) {
                            detectTransformGestures { _, pan, zoom, _ ->
                                scale = (scale * zoom).coerceIn(1f, 5f)
                                offset = if (scale == 1f) androidx.compose.ui.geometry.Offset.Zero else offset + pan
                            }
                        }
                        .graphicsLayer {
                            scaleX = scale
                            scaleY = scale
                            translationX = offset.x
                            translationY = offset.y
                        },
            )
        }
    }
}

// 头图底部渐变，让上面的文字和按钮在任何图片上都清晰
fun coverScrim(c: Color) = Brush.verticalGradient(0f to Color.Transparent, 0.55f to c.copy(alpha = 0.15f), 1f to c.copy(alpha = 0.92f))

val FeedGridPadding = PaddingValues(start = Space.l, end = Space.l, bottom = Space.dockClear + Space.l)

// 卡片与详情页容器变换的配对键：带上来源列表，见 Paged.origin
fun feedOrigin(origin: String, id: String) = if (origin.isEmpty()) "feed-$id" else "feed-$origin-$id"

// ---------- 举报 ----------

private val ReportReasons = listOf("违法违规", "色情低俗", "广告引流", "侵犯权益", "其他")

/** 举报日记、评论或用户：选一个原因，可补充说明，提交后进入后台举报队列。kind 为 post、comment 或 user。 */
@Composable
fun ReportDialog(kind: String, target: String, onDismiss: () -> Unit) {
    val app = MiaojiApp.instance
    val nav = LocalNav.current
    var reason by androidx.compose.runtime.saveable.rememberSaveable { mutableStateOf<String?>(null) }
    var detail by androidx.compose.runtime.saveable.rememberSaveable { mutableStateOf("") }
    val what = when (kind) { "post" -> "这篇日记"; "comment" -> "这条评论"; else -> "这个用户" }
    com.tomato.miaoji.ui.kit.MiaoDialog(
        onDismiss,
        "举报$what",
        confirm = "提交举报",
        check = { if (reason == null) "请选择一个原因" else null },
        onConfirm = {
            val r = reason ?: return@MiaoDialog
            val d = detail.trim()
            // 对话框随即收起，提交在页面的协程里继续；同一对象未处理的举报后端只记一条，重复点不会刷屏
            app.scope.launch {
                try {
                    app.feed.report(kind, target, r, d)
                    nav.toast("已提交举报")
                } catch (e: com.tomato.miaoji.data.ApiException) {
                    nav.toast(e.message ?: "举报失败，请重试")
                }
            }
        },
    ) {
        Column(Modifier.selectableGroup()) {
            ReportReasons.forEach { r ->
                val on = reason == r
                Row(
                    Modifier.fillMaxWidth()
                        .heightIn(min = Dim.touch)
                        .clip(RoundedCornerShape(Radius.l))
                        .selectable(selected = on, role = androidx.compose.ui.semantics.Role.RadioButton) { reason = r }
                        .padding(horizontal = Space.xs),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    androidx.compose.material3.RadioButton(selected = on, onClick = null)
                    Text(r, style = MaterialTheme.typography.bodyLarge, modifier = Modifier.padding(start = Space.m))
                }
            }
        }
        com.tomato.miaoji.ui.kit.OutlinedTextField(
            detail,
            { detail = it.take(500) },
            label = { Text("补充说明（选填）") },
            minLines = 2,
            maxLines = 5,
            modifier = Modifier.fillMaxWidth().padding(top = Space.m).testTag("report_detail"),
        )
    }
}
