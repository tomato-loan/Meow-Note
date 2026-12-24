package com.tomato.miaoji.ui.kit

import com.tomato.miaoji.ui.screens.feed.feedCardBounds

import android.graphics.Bitmap
import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.animateDpAsState
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.foundation.ExperimentalFoundationApi
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.combinedClickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.interaction.collectIsPressedAsState
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Check
import androidx.compose.material.icons.rounded.Lock
import androidx.compose.material.icons.rounded.NotificationsActive
import androidx.compose.material.icons.rounded.PushPin
import androidx.compose.ui.platform.testTag
import androidx.compose.material.icons.rounded.Share
import androidx.compose.material.icons.rounded.Star
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.produceState
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.drawWithCache
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.text.SpanStyle
import androidx.compose.ui.text.buildAnnotatedString
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextDecoration
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.text.withStyle
import androidx.compose.ui.unit.dp
import com.tomato.miaoji.MiaojiApp
import com.tomato.miaoji.data.Markdown
import com.tomato.miaoji.data.Md
import com.tomato.miaoji.data.Note
import com.tomato.miaoji.ui.theme.LocalDark
import com.tomato.miaoji.ui.theme.Motion
import com.tomato.miaoji.ui.theme.Radius
import com.tomato.miaoji.ui.theme.Space
import com.tomato.miaoji.ui.theme.noteAccent
import com.tomato.miaoji.ui.theme.noteColor

@Composable
fun rememberImage(name: String, maxSide: Int): Bitmap? {
    val source = LocalImageSource.current
    val bmp by
        produceState<Bitmap?>(null, name, maxSide, source) {
            if (source != null) {
                value = source(name, maxSide)
                return@produceState
            }
            // 本机图片可能还没到（同步刚拉下笔记、图片仍在下载）：先取一次，取不到就等新图片到达后再取，
            // 以前只取一次，取空了卡片就一直没有图
            val media = MiaojiApp.instance.media
            media.arrivals.collect {
                if (value == null) value = media.load(name, maxSide)
            }
        }
    return bmp
}

// 图片来源：默认读本机图库；喵见里阅读别人的日记时换成按作者下载的远程图片
val LocalImageSource =
    androidx.compose.runtime.staticCompositionLocalOf<(suspend (String, Int) -> Bitmap?)?> { null }

@Composable
fun LocalImage(
    name: String,
    maxSide: Int,
    modifier: Modifier = Modifier,
    contentScale: ContentScale = ContentScale.Crop,
) {
    LocalImage(rememberImage(name, maxSide), modifier, contentScale)
}

// 已取到（或暂未加载）的位图直接上屏，交给调用方决定何时开始解码
@Composable
fun LocalImage(
    bmp: Bitmap?,
    modifier: Modifier = Modifier,
    contentScale: ContentScale = ContentScale.Crop,
) {
    val a by
        animateFloatAsState(if (bmp != null) 1f else 0f, Motion.defaultEffects(), label = "img")
    Box(modifier.background(MaterialTheme.colorScheme.surfaceContainerHighest)) {
        if (bmp != null) {
            val img = remember(bmp) { bmp.asImageBitmap() }
            Image(
                img,
                null,
                contentScale = contentScale,
                modifier = Modifier.matchParentSize().graphicsLayer { alpha = a },
            )
        }
    }
}

@OptIn(ExperimentalFoundationApi::class)
@Composable
fun NoteCard(
    note: Note,
    compact: Boolean,
    selected: Boolean,
    showImages: Boolean,
    highlight: String = "",
    reveal: Boolean = false,
    // 已经以链接分享或发到喵见：底部多一枚分享标记
    shared: Boolean = false,
    modifier: Modifier = Modifier,
    // 卡片底部追加的一行，我的分享用来放分享方式与有效期
    footer: (@Composable () -> Unit)? = null,
    onClick: () -> Unit,
    onLongClick: () -> Unit,
) {
    val dark = LocalDark.current
    val scheme = MaterialTheme.colorScheme
    val bg by
        animateColorAsState(
            if (selected) scheme.secondaryContainer
            else noteColor(note.color, dark, scheme.surfaceContainerLow),
            Motion.defaultEffects(),
            label = "card",
        )
    val source = remember { com.tomato.miaoji.ui.kit.HeldInteractionSource() }
    // 按下时圆角收紧（同后台 .tile:active），选中时长成大圆角，两种形变走同一条弹簧
    val pressed by source.collectIsPressedAsState()
    val corner by
        animateDpAsState(
            when {
                selected -> Radius.xxl
                pressed && !com.tomato.miaoji.ui.LocalReduceMotion.current -> Radius.s
                else -> Radius.lx
            },
            Motion.fastSpatial(),
            label = "corner",
        )
    val shape = RoundedCornerShape(corner)
    val locked = note.secret && !reveal
    val image = if (showImages && !locked) note.images.firstOrNull() else null
    val accent = noteAccent(note.color, dark, scheme.primary)
    val cover = if (note.bg.isNotEmpty() && !locked) rememberImage(note.bg, 480) else null
    val veil = scheme.surfaceContainerLow.copy(alpha = if (dark) 0.72f else 0.66f)

    Column(
        modifier
            .feedCardBounds("note-${note.id}")
            .tilt()
            .pressScale(source, 0.95f)
            .clip(shape)
            .background(bg)
            .then(if (cover != null) Modifier.cover(cover, veil) else Modifier)
            .then(if (selected) Modifier.border(2.dp, scheme.primary, shape) else Modifier)
            .combinedClickable(
                interactionSource = source,
                indication = androidx.compose.material3.ripple(),
                onClick = {
                    com.tomato.miaoji.ui.screens.feed.FeedCardBounds.arm("note-${note.id}")
                    onClick()
                },
                onLongClick = onLongClick,
            )
    ) {
        if (image != null) {
            LocalImage(
                image,
                480,
                Modifier.fillMaxWidth()
                    .aspectRatio(if (compact) 1.5f else 2.4f)
                    .padding(Space.s)
                    .clip(RoundedCornerShape(Radius.l)),
            )
        }
        Column(
            Modifier.padding(
                start = Space.l,
                end = Space.l,
                top = if (image != null) Space.xs else Space.l,
                bottom = Space.m,
            ),
            verticalArrangement = Arrangement.spacedBy(Space.s),
        ) {
            if (note.title.isNotBlank()) {
                Text(
                    remember(note.title, highlight, accent) {
                        highlighted(note.title, highlight, accent)
                    },
                    style = MaterialTheme.typography.titleMedium,
                    fontWeight = FontWeight.Bold,
                    color = scheme.onSurface,
                    maxLines = 2,
                    overflow = TextOverflow.Ellipsis,
                )
            }
            if (locked) {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Box(
                        Modifier.size(28.dp).clip(BadgeShape).background(scheme.tertiaryContainer),
                        contentAlignment = Alignment.Center,
                    ) {
                        Icon(
                            Icons.Rounded.Lock,
                            null,
                            tint = scheme.onTertiaryContainer,
                            modifier = Modifier.size(14.dp),
                        )
                    }
                    Spacer(Modifier.size(Space.s))
                    Text(
                        "私密内容",
                        style = MaterialTheme.typography.bodyMedium,
                        color = scheme.onSurfaceVariant,
                    )
                }
            } else Preview(note, compact, highlight, accent)
            if (!locked && note.tags.isNotEmpty()) {
                Row(horizontalArrangement = Arrangement.spacedBy(Space.xs)) {
                    note.tags.take(if (compact) 2 else 4).forEach { Tag("#$it", tint = accent) }
                }
            }
            Row(
                Modifier.fillMaxWidth().padding(top = Space.xxs),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(Space.s),
            ) {
                Text(
                    Fmt.relative(note.updated),
                    style = MaterialTheme.typography.labelMedium,
                    color = scheme.onSurfaceVariant,
                    modifier = Modifier.weight(1f),
                    maxLines = 1,
                )
                if (note.checkTotal > 0 && !locked)
                    Progress(note.checkDone, note.checkTotal, accent, bar = !compact)
                if (note.remindAt > System.currentTimeMillis())
                    Icon(
                        Icons.Rounded.NotificationsActive,
                        "有提醒",
                        tint = scheme.tertiary,
                        modifier = Modifier.size(16.dp),
                    )
                if (shared)
                    Icon(
                        Icons.Rounded.Share,
                        "已分享",
                        tint = scheme.secondary,
                        modifier = Modifier.size(16.dp).testTag("note_shared_mark"),
                    )
                if (note.starred)
                    Icon(
                        Icons.Rounded.Star,
                        "已收藏",
                        tint = scheme.tertiary,
                        modifier = Modifier.size(16.dp),
                    )
                if (note.pinned)
                    Icon(
                        Icons.Rounded.PushPin,
                        "已置顶",
                        tint = accent,
                        modifier = Modifier.size(16.dp),
                    )
            }
            footer?.invoke()
        }
    }
}

// 清单进度：短进度条加数字
@Composable
private fun Progress(done: Int, total: Int, accent: Color, bar: Boolean = true) {
    val p by animateFloatAsState(done / total.toFloat(), Motion.defaultSpatial(), label = "prog")
    Row(verticalAlignment = Alignment.CenterVertically) {
        // 宫格窄卡只留数字，避免挤掉左侧“x 分钟前”
        if (bar) {
            Box(
                Modifier.size(28.dp, 6.dp).clip(CircleShape).background(accent.copy(alpha = 0.18f))
            ) {
                Box(Modifier.fillMaxHeight().fillMaxWidth(p).clip(CircleShape).background(accent))
            }
            Spacer(Modifier.size(Space.xs))
        }
        Text("$done/$total", style = MaterialTheme.typography.labelMedium, color = accent)
    }
}

@Composable
private fun Preview(note: Note, compact: Boolean, q: String, accent: Color) {
    val scheme = MaterialTheme.colorScheme
    val preview = remember(note.id, note.updated, note.body.length) { PreviewCache.of(note) }
    val texts = preview.text
    val checks = preview.checks
    val body = remember(texts, q, accent) { highlighted(texts, q, accent) }
    if (texts.isNotBlank()) {
        Text(
            body,
            style = MaterialTheme.typography.bodyMedium,
            color = scheme.onSurfaceVariant,
            maxLines = if (compact) 6 else 3,
            overflow = TextOverflow.Ellipsis,
        )
    }
    if (checks.isNotEmpty()) {
        val limit = if (compact) 4 else 3
        Column(verticalArrangement = Arrangement.spacedBy(Space.xs)) {
            checks.take(limit).forEach { c ->
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Box(
                        Modifier.size(16.dp)
                            .clip(RoundedCornerShape(5.dp))
                            .then(
                                if (c.done) Modifier.background(accent)
                                else
                                    Modifier.border(
                                        1.5.dp,
                                        scheme.outline,
                                        RoundedCornerShape(5.dp),
                                    )
                            ),
                        contentAlignment = Alignment.Center,
                    ) {
                        if (c.done)
                            Icon(
                                Icons.Rounded.Check,
                                null,
                                tint = scheme.surface,
                                modifier = Modifier.size(12.dp),
                            )
                    }
                    Spacer(Modifier.size(Space.s))
                    Text(
                        Markdown.strip(c.text).ifBlank { " " },
                        style = MaterialTheme.typography.bodyMedium,
                        color = if (c.done) scheme.outline else scheme.onSurface,
                        textDecoration = if (c.done) TextDecoration.LineThrough else null,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                    )
                }
            }
        }
    }
    if (texts.isBlank() && checks.isEmpty() && note.title.isBlank()) {
        Text("空白笔记", style = MaterialTheme.typography.bodyMedium, color = scheme.outline)
    }
}

private val tagOnly = Regex("""^(#[\p{L}\p{N}_/\-]+\s*)+$""")

// 卡片预览：只解析正文开头约 1500 字，结果按 (id, updated) 缓存，列表滚动和重组时不再重复解析
private class CardPreview(val text: String, val checks: List<Md.Item>)

private object PreviewCache {
    private val cache = android.util.LruCache<String, CardPreview>(256)

    fun of(note: Note): CardPreview {
        val key = "${note.id}@${note.updated}#${note.body.length}"
        cache.get(key)?.let {
            return it
        }
        return build(note.body).also { cache.put(key, it) }
    }

    private fun build(body: String): CardPreview {
        val md = Markdown.parse(Markdown.head(body))
        val text =
            md.mapNotNull {
                    when (it) {
                        is Md.Heading -> Markdown.strip(it.text)
                        is Md.Para ->
                            it.text
                                .lines()
                                .filterNot { l -> tagOnly.matches(l.trim()) }
                                .joinToString("\n") { l -> Markdown.strip(l) }
                        is Md.Quote -> Markdown.strip(it.text)
                        is Md.Item ->
                            if (it.task) null
                            else
                                (if (it.ordered) "${it.number}. " else "• ") +
                                    Markdown.strip(it.text)
                        is Md.Code -> it.text.lines().firstOrNull()
                        is Md.Table -> it.head.joinToString("  ")
                        else -> null
                    }
                }
                .joinToString("\n")
                .take(400)
                .lines()
                .filter { it.isNotBlank() }
                .joinToString("\n")
        return CardPreview(text, md.filterIsInstance<Md.Item>().filter { it.task }.take(4))
    }
}

fun highlighted(text: String, q: String, accent: Color) = buildAnnotatedString {
    if (q.isBlank()) {
        append(text)
        return@buildAnnotatedString
    }
    var i = 0
    val lower = text.lowercase()
    val k = q.lowercase()
    while (i < text.length) {
        val j = lower.indexOf(k, i)
        if (j < 0) {
            append(text.substring(i))
            break
        }
        append(text.substring(i, j))
        withStyle(SpanStyle(color = accent, background = accent.copy(alpha = 0.16f))) {
            append(text.substring(j, j + k.length))
        }
        i = j + k.length
    }
}


// 背景图按 Crop 方式铺满卡片，再盖一层半透明底色保证文字可读
private fun Modifier.cover(bmp: Bitmap, veil: Color): Modifier = drawWithCache {
    val img = bmp.asImageBitmap()
    val scale = maxOf(size.width / img.width, size.height / img.height)
    val w = (size.width / scale).toInt().coerceIn(1, img.width)
    val h = (size.height / scale).toInt().coerceIn(1, img.height)
    val src = androidx.compose.ui.unit.IntOffset((img.width - w) / 2, (img.height - h) / 2)
    onDrawBehind {
        drawImage(
            img,
            src,
            androidx.compose.ui.unit.IntSize(w, h),
            dstSize = androidx.compose.ui.unit.IntSize(size.width.toInt(), size.height.toInt()),
        )
        drawRect(veil)
    }
}
