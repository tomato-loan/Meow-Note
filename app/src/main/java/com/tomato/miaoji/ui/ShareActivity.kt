package com.tomato.miaoji.ui

import android.content.Context
import android.content.Intent
import android.graphics.Bitmap
import android.net.ConnectivityManager
import android.net.NetworkCapabilities
import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.BackHandler
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.core.Animatable
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.scaleIn
import androidx.compose.animation.togetherWith
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.navigationBars
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.layout.windowInsetsPadding
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.automirrored.rounded.NoteAdd
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Check
import androidx.compose.material.icons.rounded.CloudOff
import androidx.compose.material.icons.rounded.ErrorOutline
import androidx.compose.material.icons.rounded.Link
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.produceState
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.ExperimentalComposeUiApi
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.layout.onSizeChanged
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.semantics.LiveRegionMode
import androidx.compose.ui.semantics.liveRegion
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.semantics.testTagsAsResourceId
import androidx.compose.ui.text.style.TextOverflow
import com.tomato.miaoji.MiaojiApp
import com.tomato.miaoji.data.Blocks
import com.tomato.miaoji.data.Clip
import com.tomato.miaoji.data.Note
import com.tomato.miaoji.data.ShareIntake
import com.tomato.miaoji.data.SharePayload
import com.tomato.miaoji.ui.kit.Busy
import com.tomato.miaoji.ui.kit.Button
import com.tomato.miaoji.ui.kit.Buzz
import com.tomato.miaoji.ui.kit.FilledTonalButton
import com.tomato.miaoji.ui.kit.TextButton
import com.tomato.miaoji.ui.kit.rememberBuzz
import com.tomato.miaoji.ui.kit.tapped
import com.tomato.miaoji.ui.theme.Choreo
import com.tomato.miaoji.ui.theme.Dim
import com.tomato.miaoji.ui.theme.Easing
import androidx.compose.animation.core.LinearEasing
import androidx.compose.animation.core.tween
import com.tomato.miaoji.ui.theme.MiaojiTheme
import com.tomato.miaoji.ui.theme.Motion
import com.tomato.miaoji.ui.theme.Radius
import com.tomato.miaoji.ui.theme.Space
import kotlinx.coroutines.launch

// 分享收件：微信、浏览器等应用点“分享 → 喵记”时打开的半屏面板。内容立刻存成笔记，用户可直接回到原应用，也可打开这条笔记
class ShareActivity : ComponentActivity() {
    private val status = mutableStateOf<ShareStatus>(ShareStatus.Saving)
    private val kind = mutableStateOf(ShareKind.Text)

    override fun onCreate(savedInstanceState: Bundle?) {
        enableEdgeToEdge()
        super.onCreate(savedInstanceState)
        val restored = savedInstanceState?.getString(KEY_NOTE)
        if (restored != null) {
            // 进程被回收后回到这里：笔记早已存好，只恢复结果，不重复保存
            kind.value =
                ShareKind.entries.getOrElse(savedInstanceState.getInt(KEY_KIND)) { ShareKind.Text }
            status.value =
                ShareStatus.Saved(restored, savedInstanceState.getString(KEY_LINE).orEmpty())
        } else intake(intent)
        setContent {
            val settings by MiaojiApp.instance.prefs.settings.collectAsState()
            MiaojiTheme(settings) {
                SharePanel(
                    kind.value,
                    status.value,
                    onRetry = ::retryTitle,
                    onOpen = ::openNote,
                    onUndo = ::undo,
                    onDone = ::finishQuietly,
                )
            }
        }
    }

    override fun onSaveInstanceState(outState: Bundle) {
        super.onSaveInstanceState(outState)
        val st = status.value
        val id = st.noteId ?: return
        val line =
            when (st) {
                is ShareStatus.Saved -> st.line
                else ->
                    MiaojiApp.instance.store
                        .note(id)
                        ?.let { n ->
                            n.title.ifBlank { n.plain.lineSequence().firstOrNull().orEmpty() }
                        }
                        .orEmpty()
            }
        outState.putString(KEY_NOTE, id)
        outState.putString(KEY_LINE, line.take(80))
        outState.putInt(KEY_KIND, kind.value.ordinal)
    }

    override fun onResume() {
        super.onResume()
        SystemMotion.refresh(this)
    }

    private fun intake(i: Intent) {
        val app = MiaojiApp.instance
        val p = ShareIntake.parse(i)
        if (p == null) {
            status.value = ShareStatus.Failed("没有收到可保存的内容，请回到原应用重新分享")
            return
        }
        kind.value =
            when (p) {
                is SharePayload.Link -> ShareKind.Link
                is SharePayload.Images -> ShareKind.Images
                is SharePayload.Text -> ShareKind.Text
            }
        app.whenLoaded {
            when (p) {
                is SharePayload.Text -> {
                    val n = ShareIntake.textNote(p)
                    store(n)
                    status.value = ShareStatus.Saved(n.id, p.text.lineSequence().first().take(60))
                }
                is SharePayload.Link -> {
                    val n = ShareIntake.linkDraft(p)
                    store(n)
                    link = p
                    linkDraft = n
                    status.value = ShareStatus.Fetching(n.id, p.url, p.subject)
                    fetchTitle()
                }
                is SharePayload.Images ->
                    app.scope.launch {
                        val names =
                            p.uris.mapNotNull { u ->
                                runCatching { app.media.import(u) }
                                    .onFailure { app.log("分享图片读取失败：${it.message}") }
                                    .getOrNull()
                            }
                        if (names.isEmpty()) {
                            status.value = ShareStatus.Failed("图片读不出来，没有保存。可以在原应用里先存到相册，再从相册分享")
                            return@launch
                        }
                        val n = ShareIntake.imageNote(names, p.text)
                        store(n)
                        val skipped = p.uris.size - names.size
                        status.value =
                            ShareStatus.Saved(
                                n.id,
                                if (skipped > 0) "${names.size} 张图片，另有 $skipped 张读不出来"
                                else "${names.size} 张图片",
                                names,
                            )
                    }
            }
        }
    }

    private fun store(n: Note) {
        val app = MiaojiApp.instance
        app.store.saveNote(n)
        app.prefs.addWords(Blocks.wordCount(n))
        app.prefs.touchDay()
        app.log("分享存入笔记 ${n.id}")
    }

    private var link: SharePayload.Link? = null
    private var linkDraft: Note? = null

    // 读网页标题：笔记已经存下，这一步只补标题和摘要；用户若已动过这条笔记就不再覆盖
    private fun fetchTitle() {
        val app = MiaojiApp.instance
        val p = link ?: return
        val draft = linkDraft ?: return
        status.value = ShareStatus.Fetching(draft.id, p.url, p.subject)
        app.scope.launch {
            val clip = runCatching {
                Clip.fetch(p.url)
            }.onFailure { app.log("分享链接读取失败：${p.url} ${it.message}") }.getOrNull()
            if (clip == null || clip.title.isBlank()) {
                status.value =
                    if (!online(this@ShareActivity)) ShareStatus.Offline(draft.id, p.url, p.subject)
                    else ShareStatus.NoTitle(draft.id, p.url, p.subject)
                return@launch
            }
            val now = app.store.note(draft.id)
            if (now != null && now.body == draft.body && now.title == draft.title) {
                val updated = now.copy(title = clip.title.take(80), body = clip.toMarkdown(p.note))
                app.store.saveNote(updated)
                linkDraft = updated
            }
            status.value =
                ShareStatus.Saved(
                    draft.id,
                    clip.title.take(80),
                    site = clip.site.ifBlank { host(p.url) },
                )
        }
    }

    private fun retryTitle() = fetchTitle()

    private fun openNote(id: String) {
        startActivity(
            Intent(this, MainActivity::class.java)
                .setAction(Intent.ACTION_VIEW)
                .putExtra("open_kind", "note")
                .putExtra("open_id", id)
                .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_CLEAR_TOP)
        )
        finishQuietly()
    }

    // 撤销：分享错了就把刚存的笔记移到回收站（可在回收站找回），然后关闭面板
    private fun undo(id: String) {
        MiaojiApp.instance.store.trash(listOf(id))
        MiaojiApp.instance.log("撤销分享笔记 $id")
        android.widget.Toast.makeText(this, "已撤销，这条笔记移到了回收站", android.widget.Toast.LENGTH_SHORT)
            .show()
        finishQuietly()
    }

    private fun finishQuietly() {
        finish()
        @Suppress("DEPRECATION") overridePendingTransition(0, 0)
    }

    companion object {
        private const val KEY_NOTE = "note"
        private const val KEY_LINE = "line"
        private const val KEY_KIND = "kind"

        fun online(ctx: Context): Boolean {
            val cm = ctx.getSystemService(ConnectivityManager::class.java) ?: return true
            val caps = cm.getNetworkCapabilities(cm.activeNetwork) ?: return false
            return caps.hasCapability(NetworkCapabilities.NET_CAPABILITY_VALIDATED)
        }

        fun host(url: String) = runCatching {
            java.net.URL(url).host.removePrefix("www.")
        }.getOrDefault(url)
    }
}

enum class ShareKind {
    Link,
    Images,
    Text,
}

sealed interface ShareStatus {
    data object Saving : ShareStatus

    data class Fetching(val id: String, val url: String, val subject: String) : ShareStatus

    data class Offline(val id: String, val url: String, val subject: String) : ShareStatus

    data class NoTitle(val id: String, val url: String, val subject: String) : ShareStatus

    data class Saved(
        val id: String,
        val line: String,
        val images: List<String> = emptyList(),
        val site: String = "",
    ) : ShareStatus

    data class Failed(val message: String) : ShareStatus
}

internal val ShareStatus.noteId: String?
    get() =
        when (this) {
            is ShareStatus.Fetching -> id
            is ShareStatus.Offline -> id
            is ShareStatus.NoTitle -> id
            is ShareStatus.Saved -> id
            else -> null
        }

@OptIn(ExperimentalComposeUiApi::class)
@Composable
private fun SharePanel(
    kind: ShareKind,
    status: ShareStatus,
    onRetry: () -> Unit,
    onOpen: (String) -> Unit,
    onUndo: (String) -> Unit,
    onDone: () -> Unit,
) {
    val scheme = MaterialTheme.colorScheme
    val reduce by SystemMotion.reduced
    val scope = rememberCoroutineScope()
    val buzz = rememberBuzz()
    // 面板从底部升起；收起时先落下再关闭页面
    val rise = remember { Animatable(if (reduce) 0f else 1f) }
    var height by remember { mutableStateOf(0f) }
    var closing by remember { mutableStateOf(false) }
    // 与应用内所有底部弹窗、分享页同一套：400ms 强调减速升起、遮罩 200ms 线性淡入；收起 200ms 强调加速落下
    val scrimIn = remember { Animatable(if (reduce) 1f else 0f) }
    LaunchedEffect(Unit) {
        if (!reduce) {
            // 冷启动时窗口头几帧常被挤掉：等面板真正画出两帧再起步，升起全程都看得见
            repeat(2) { androidx.compose.runtime.withFrameNanos {} }
            launch { scrimIn.animateTo(1f, tween(Choreo.SCRIM_MS, easing = LinearEasing)) }
            rise.animateTo(0f, tween(Choreo.SHEET_IN_MS, easing = Easing.emphasizedDecelerate))
        }
    }
    fun close(then: () -> Unit) {
        if (closing) return
        closing = true
        scope.launch {
            if (!reduce) {
                launch { scrimIn.animateTo(0f, tween(Choreo.SCRIM_MS, easing = LinearEasing)) }
                rise.animateTo(1f, tween(Choreo.SHEET_OUT_MS, easing = Easing.emphasizedAccelerate))
            }
            then()
        }
    }
    BackHandler { close(onDone) }
    // 保存成功时给一下确认震感
    val saved = status.noteId != null
    LaunchedEffect(saved) { if (saved) buzz(Buzz.Confirm) }

    Box(Modifier.fillMaxSize().semantics { testTagsAsResourceId = true }) {
        Box(
            Modifier.fillMaxSize()
                .graphicsLayer { alpha = minOf(scrimIn.value, 1f - rise.value).coerceIn(0f, 1f) }
                .background(scheme.scrim.copy(alpha = ShareScrim))
                .clickable(interactionSource = null, indication = null) { close(onDone) }
                .testTag("share_scrim")
        )
        Surface(
            color = scheme.surfaceContainerLow,
            shape = RoundedCornerShape(topStart = Radius.xl, topEnd = Radius.xl),
            modifier =
                Modifier.align(Alignment.BottomCenter)
                    .widthIn(max = SharePanelMaxWidth)
                    .fillMaxWidth()
                    .onSizeChanged { height = it.height.toFloat() }
                    .graphicsLayer { translationY = rise.value * height.coerceAtLeast(size.height) }
                    .testTag("share_panel"),
        ) {
            Column(
                Modifier.fillMaxWidth()
                    .windowInsetsPadding(WindowInsets.navigationBars)
                    .padding(start = Space.xxl, end = Space.xxl, top = Space.xxl, bottom = Space.l)
            ) {
                StatusLine(status, onUndo = { id -> close { onUndo(id) } })
                Spacer(Modifier.size(Space.l))
                Preview(kind, status, onRetry)
                Spacer(Modifier.size(Space.xxl))
                Row(
                    Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(Space.m),
                ) {
                    val id = status.noteId
                    if (id != null)
                        FilledTonalButton(
                            onClick = tapped { close { onOpen(id) } },
                            modifier =
                                Modifier.weight(1f)
                                    .heightIn(min = ShareButtonHeight)
                                    .testTag("share_open"),
                        ) {
                            Text("打开笔记", style = MaterialTheme.typography.titleMedium)
                        }
                    Button(
                        onClick = tapped(Buzz.Back) { close(onDone) },
                        modifier =
                            Modifier.weight(1f)
                                .heightIn(min = ShareButtonHeight)
                                .testTag("share_done"),
                    ) {
                        Text(
                            if (status is ShareStatus.Failed) "返回" else "完成",
                            style = MaterialTheme.typography.titleMedium,
                        )
                    }
                }
            }
        }
    }
}

// 顶部一行：保存中是加载形状，存好后换成主色圆点里的对勾（弹一下），失败是错误色
@Composable
private fun StatusLine(status: ShareStatus, onUndo: (String) -> Unit) {
    val scheme = MaterialTheme.colorScheme
    val failed = status is ShareStatus.Failed
    Row(
        verticalAlignment = Alignment.CenterVertically,
        modifier = Modifier.semantics { liveRegion = LiveRegionMode.Polite },
    ) {
        AnimatedContent(
            targetState =
                when {
                    failed -> 2
                    status == ShareStatus.Saving -> 0
                    else -> 1
                },
            transitionSpec = {
                (scaleIn(Motion.fastSpatial(), 0.4f) + fadeIn(Motion.fastEffects())).togetherWith(
                    fadeOut(Motion.fastEffects())
                )
            },
            label = "shareMark",
        ) { s ->
            Box(
                Modifier.size(ShareMark)
                    .clip(CircleShape)
                    .background(
                        if (s == 2) scheme.errorContainer
                        else if (s == 1) scheme.primary else scheme.surfaceContainerHigh
                    ),
                contentAlignment = Alignment.Center,
            ) {
                when (s) {
                    0 -> Busy(size = Dim.iconS)
                    1 ->
                        Icon(
                            Icons.AutoMirrored.Rounded.NoteAdd,
                            null,
                            tint = scheme.onPrimary,
                            modifier = Modifier.size(Dim.iconS),
                        )
                    else ->
                        Icon(
                            Icons.Rounded.ErrorOutline,
                            null,
                            tint = scheme.onErrorContainer,
                            modifier = Modifier.size(Dim.iconS),
                        )
                }
            }
        }
        Spacer(Modifier.size(Space.m))
        Text(
            when (status) {
                ShareStatus.Saving -> "正在存入喵记"
                is ShareStatus.Failed -> "没能保存"
                else -> "已存入喵记"
            },
            style = MaterialTheme.typography.titleLarge,
            color = scheme.onSurface,
            modifier = Modifier.weight(1f).testTag("share_status"),
        )
        status.noteId?.let { id ->
            TextButton(
                onClick = tapped { onUndo(id) },
                modifier = Modifier.heightIn(min = Dim.touch).testTag("share_undo"),
            ) {
                Text("撤销")
            }
        }
    }
}

@Composable
private fun Preview(kind: ShareKind, status: ShareStatus, onRetry: () -> Unit) {
    val scheme = MaterialTheme.colorScheme
    val box =
        Modifier.fillMaxWidth()
            .clip(RoundedCornerShape(Radius.l))
            .background(scheme.surfaceContainerHigh)
            .padding(Space.l)
    when (status) {
        is ShareStatus.Failed ->
            Text(
                status.message,
                style = MaterialTheme.typography.bodyLarge,
                color = scheme.onSurfaceVariant,
                modifier = Modifier.testTag("share_error"),
            )
        ShareStatus.Saving ->
            Text(
                if (kind == ShareKind.Images) "正在读取图片" else "正在保存",
                style = MaterialTheme.typography.bodyLarge,
                color = scheme.onSurfaceVariant,
            )
        is ShareStatus.Fetching,
        is ShareStatus.Offline,
        is ShareStatus.NoTitle -> {
            val (url, subject) =
                when (status) {
                    is ShareStatus.Fetching -> status.url to status.subject
                    is ShareStatus.Offline -> status.url to status.subject
                    is ShareStatus.NoTitle -> status.url to status.subject
                    else -> "" to ""
                }
            Column(box.testTag("share_preview")) {
                LinkHead(subject.ifBlank { ShareActivity.host(url) }, url)
                Spacer(Modifier.size(Space.m))
                Row(verticalAlignment = Alignment.CenterVertically) {
                    when (status) {
                        is ShareStatus.Fetching -> {
                            Busy(size = Dim.iconS)
                            Spacer(Modifier.size(Space.s))
                            Text(
                                "正在读取网页标题",
                                style = MaterialTheme.typography.bodyMedium,
                                color = scheme.onSurfaceVariant,
                                modifier = Modifier.testTag("share_fetching"),
                            )
                        }
                        else -> {
                            Icon(
                                if (status is ShareStatus.Offline) Icons.Rounded.CloudOff
                                else Icons.Rounded.Link,
                                null,
                                tint = scheme.onSurfaceVariant,
                                modifier = Modifier.size(Dim.iconS),
                            )
                            Spacer(Modifier.size(Space.s))
                            Text(
                                if (status is ShareStatus.Offline) "没联网，先按链接存下了"
                                else "这个网页没给出标题，先按链接存下了",
                                style = MaterialTheme.typography.bodyMedium,
                                color = scheme.onSurfaceVariant,
                                modifier = Modifier.weight(1f).testTag("share_notitle"),
                            )
                            TextButton(
                                onClick = tapped(action = onRetry),
                                modifier = Modifier.heightIn(min = Dim.touch).testTag("share_retry"),
                            ) {
                                Text("重新读取")
                            }
                        }
                    }
                }
            }
        }
        is ShareStatus.Saved ->
            when {
                status.images.isNotEmpty() ->
                    Column(box.testTag("share_preview")) {
                        Row(horizontalArrangement = Arrangement.spacedBy(Space.s)) {
                            status.images.take(ShareThumbs).forEachIndexed { i, name ->
                                Box {
                                    Thumb(name)
                                    val more = status.images.size - ShareThumbs
                                    if (i == ShareThumbs - 1 && more > 0)
                                        Box(
                                            Modifier.size(ShareThumb)
                                                .clip(RoundedCornerShape(Radius.m))
                                                .background(
                                                    scheme.scrim.copy(alpha = ShareMoreScrim)
                                                ),
                                            contentAlignment = Alignment.Center,
                                        ) {
                                            Text(
                                                "+$more",
                                                style = MaterialTheme.typography.titleMedium,
                                                color = scheme.inverseOnSurface,
                                            )
                                        }
                                }
                            }
                        }
                        Spacer(Modifier.size(Space.m))
                        Text(
                            status.line,
                            style = MaterialTheme.typography.bodyMedium,
                            color = scheme.onSurfaceVariant,
                        )
                    }
                kind == ShareKind.Link ->
                    Column(box.testTag("share_preview")) {
                        LinkHead(status.line, status.site)
                        // 与笔记里的标签一致：链接笔记都带 #剪藏
                        com.tomato.miaoji.ui.kit.Tag(
                            "#剪藏",
                            modifier = Modifier.padding(top = Space.s),
                        )
                    }
                else ->
                    Text(
                        status.line,
                        style = MaterialTheme.typography.bodyLarge,
                        color = scheme.onSurface,
                        maxLines = 3,
                        overflow = TextOverflow.Ellipsis,
                        modifier = box.testTag("share_preview"),
                    )
            }
    }
}

@Composable
private fun LinkHead(title: String, sub: String) {
    val scheme = MaterialTheme.colorScheme
    Text(
        title,
        style = MaterialTheme.typography.titleMedium,
        color = scheme.onSurface,
        maxLines = 2,
        overflow = TextOverflow.Ellipsis,
        modifier = Modifier.testTag("share_title"),
    )
    if (sub.isNotBlank() && sub != title)
        Text(
            sub,
            style = MaterialTheme.typography.bodyMedium,
            color = scheme.onSurfaceVariant,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
            modifier = Modifier.padding(top = Space.xxs),
        )
}

@Composable
private fun Thumb(name: String) {
    val bmp by
        produceState<Bitmap?>(null, name) { value = MiaojiApp.instance.media.load(name, ThumbPx) }
    val scheme = MaterialTheme.colorScheme
    Box(
        Modifier.size(ShareThumb)
            .clip(RoundedCornerShape(Radius.m))
            .background(scheme.surfaceContainerHighest)
    ) {
        bmp?.let {
            Image(
                it.asImageBitmap(),
                "分享的图片",
                Modifier.fillMaxSize(),
                contentScale = ContentScale.Crop,
            )
        }
    }
}

// 分享面板令牌：遮罩强度、最大宽度、状态圆点、缩略图尺寸与张数、按钮高度
private const val ShareScrim = 0.32f
private const val ShareMoreScrim = 0.5f
private val SharePanelMaxWidth = Space.readable
private val ShareMark = Dim.avatarS
private val ShareThumb = Dim.dial
private const val ShareThumbs = 4
private const val ThumbPx = 240
private val ShareButtonHeight = Dim.dial
