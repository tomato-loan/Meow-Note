package com.tomato.miaoji.ui.screens

import androidx.activity.compose.BackHandler
import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.scaleIn
import androidx.compose.animation.scaleOut
import androidx.compose.animation.slideInVertically
import androidx.compose.animation.slideOutVertically
import androidx.compose.animation.togetherWith
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.staggeredgrid.StaggeredGridItemSpan
import androidx.compose.foundation.lazy.staggeredgrid.itemsIndexed
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.ContentCopy
import androidx.compose.material.icons.rounded.Edit
import androidx.compose.material.icons.rounded.Link
import androidx.compose.material.icons.rounded.LinkOff
import androidx.compose.material.icons.rounded.Lock
import androidx.compose.material.icons.rounded.Timer
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.tomato.miaoji.MiaojiApp
import com.tomato.miaoji.data.ApiException
import com.tomato.miaoji.data.Note
import com.tomato.miaoji.data.NoteShare
import com.tomato.miaoji.data.NoteShareKind
import com.tomato.miaoji.data.NoteShareTtl
import com.tomato.miaoji.ui.LocalNav
import com.tomato.miaoji.ui.Route
import com.tomato.miaoji.ui.kit.*
import com.tomato.miaoji.ui.theme.*
import kotlinx.coroutines.launch

// 我的分享：和首页一样的宫格或列表；点按打开操作面板，长按进入多选，可批量改有效期或撤销
@Composable
fun SharesScreen() {
    val app = MiaojiApp.instance
    val nav = LocalNav.current
    val ctx = LocalContext.current
    val scope = rememberCoroutineScope()
    val buzz = rememberBuzz()
    val user by app.account.user.collectAsState()
    val links by app.shares.links.collectAsState()
    val notes by app.store.notes.collectAsState()
    val settings by app.prefs.settings.collectAsState()
    var loading by remember { mutableStateOf(links.isEmpty()) }
    var selection by remember { mutableStateOf(setOf<String>()) }
    var picked by remember { mutableStateOf<String?>(null) }
    var revoking by remember { mutableStateOf<Set<String>?>(null) }
    var ttlMenu by remember { mutableStateOf(false) }
    val selecting = selection.isNotEmpty()

    LaunchedEffect(user) { if (user == null) nav.back() }
    LaunchedEffect(Unit) {
        try {
            app.shares.refresh()
        } catch (e: ApiException) {
            nav.toast(e.message ?: "加载失败")
        }
        loading = false
    }
    BackHandler(selecting) { selection = emptySet() }

    fun call(ok: String, block: suspend () -> Unit) {
        scope.launch {
            try {
                block()
                buzz(Buzz.Confirm)
                nav.toast(ok)
            } catch (e: ApiException) {
                buzz(Buzz.Error)
                nav.toast(e.message ?: "操作失败")
            }
        }
    }

    val byNote = remember(notes) { notes.associateBy { it.id } }
    val rise = remember { RiseMemory() }
    Box(Modifier.fillMaxSize()) {
        CompositionLocalProvider(LocalRiseMemory provides rise, LocalSharedScope provides null) {
            PageGridScaffold(
                if (selecting) "已选 ${selection.size} 项" else "我的分享",
                columns = if (settings.grid) 2 else 1,
                actions = {
                    if (selecting) {
                        val all = selection.size == links.size
                        TextButton(
                            onClick =
                                tapped {
                                    selection = if (all) emptySet() else links.map { it.id }.toSet()
                                }
                        ) {
                            Text(if (all) "全不选" else "全选")
                        }
                    } else if (links.isNotEmpty())
                        LayoutToggle(settings.grid) { g ->
                            rise.seen.addAll(links.map { it.id })
                            app.prefs.update { it.copy(grid = g) }
                        }
                },
            ) {
                if (links.isEmpty())
                    item(key = "empty", span = StaggeredGridItemSpan.FullLine) {
                        if (loading)
                            Box(
                                Modifier.fillMaxWidth().padding(vertical = Space.x7),
                                contentAlignment = Alignment.Center,
                            ) {
                                CircularProgressIndicator()
                            }
                        else EmptyState(Icons.Rounded.Link, "暂无分享")
                    }
                itemsIndexed(links, key = { _, s -> s.id }, contentType = { _, _ -> "share" }) {
                    i,
                    s ->
                    val selected = s.id in selection
                    val card =
                        byNote[s.noteId]?.copy(secret = false)
                            ?: Note(
                                id = s.noteId,
                                title = s.title,
                                created = s.created * 1000,
                                updated = s.updated * 1000,
                            )
                    Box(
                        Modifier.animateItem(
                                fadeInSpec = null,
                                placementSpec = Motion.offsetSpatial,
                            )
                            .rise(i, s.id)
                    ) {
                        NoteCard(
                            card,
                            compact = settings.grid,
                            selected = selected,
                            showImages = settings.showPreviewImages,
                            modifier = Modifier.testTag("share_card"),
                            footer = { ShareFooter(s) },
                            onClick = {
                                if (selecting) {
                                    buzz(if (selected) Buzz.Off else Buzz.On)
                                    selection = if (selected) selection - s.id else selection + s.id
                                } else picked = s.id
                            },
                            onLongClick = {
                                buzz(Buzz.Select)
                                selection = if (selected) selection - s.id else selection + s.id
                            },
                        )
                        androidx.compose.animation.AnimatedVisibility(
                            selected,
                            Modifier.align(Alignment.TopEnd).padding(Space.s),
                            enter = scaleIn(Motion.bouncy()) + fadeIn(),
                            exit = scaleOut(Motion.fastSpatial()) + fadeOut(),
                        ) {
                            SelectBadge()
                        }
                    }
                }
            }
        }

        AnimatedVisibility(
            selecting,
            modifier = Modifier.align(Alignment.BottomCenter),
            enter = slideInVertically(Motion.defaultSpatial()) { it } + fadeIn(),
            exit = slideOutVertically(Motion.calmSpatial()) { it } + fadeOut(),
        ) {
            Surface(
                shape = RoundedCornerShape(Radius.xxl),
                color = MaterialTheme.colorScheme.surfaceContainerHighest,
                shadowElevation = 6.dp,
                modifier =
                    Modifier.windowInsetsPadding(WindowInsets.navigationBars)
                        .padding(Space.l)
                        .widthIn(max = 480.dp)
                        .fillMaxWidth(),
            ) {
                Row(Modifier.padding(Space.xs)) {
                    BarAction(
                        Icons.Rounded.ContentCopy,
                        "复制链接",
                        Modifier.weight(1f).testTag("shares_copy_button"),
                    ) {
                        copyShareLinks(ctx, links.filter { it.id in selection })
                        nav.toast("已复制 ${selection.size} 条链接")
                    }
                    Box(Modifier.weight(1f)) {
                        BarAction(
                            Icons.Rounded.Timer,
                            "有效期",
                            Modifier.fillMaxWidth().testTag("shares_ttl_button"),
                        ) {
                            ttlMenu = true
                        }
                        DropdownMenu(
                            ttlMenu,
                            onDismissRequest = { ttlMenu = false },
                            shape = RoundedCornerShape(Radius.l),
                        ) {
                            NoteShareTtl.entries.forEach { t ->
                                DropdownMenuItem(
                                    text = { Text(t.label) },
                                    onClick =
                                        tapped {
                                            ttlMenu = false
                                            val ids = selection
                                            selection = emptySet()
                                            call("已修改有效期") { app.shares.update(ids, ttl = t) }
                                        },
                                )
                            }
                        }
                    }
                    BarAction(
                        Icons.Rounded.LinkOff,
                        "撤销",
                        Modifier.weight(1f).testTag("shares_revoke_button"),
                        tint = MaterialTheme.colorScheme.error,
                    ) {
                        revoking = selection
                    }
                }
            }
        }
    }

    picked
        ?.let { id -> links.firstOrNull { it.id == id } }
        ?.let { s ->
            ShareActionsSheet(
                s,
                onDismiss = { picked = null },
                onEdit =
                    byNote[s.noteId]
                        ?.takeIf { it.trashedAt == 0L }
                        ?.let { { nav.go(Route.Editor(s.noteId, "share-${s.id}")) } },
                onRevoke = { revoking = setOf(s.id) },
                onUpdate = { ttl, password ->
                    call("已保存") { app.shares.update(listOf(s.id), ttl, password) }
                },
            )
        }

    revoking?.let { ids ->
        ConfirmDialog(
            title = if (ids.size == 1) "撤销分享" else "撤销 ${ids.size} 个分享",
            text = "撤销后链接立即失效，再次分享会生成新链接。",
            confirm = "撤销",
            danger = true,
            onDismiss = { revoking = null },
        ) {
            selection = emptySet()
            picked = null
            call(if (ids.size == 1) "已撤销分享" else "已撤销 ${ids.size} 个分享") {
                app.shares.revoke(ids)
            }
        }
    }
}

// 卡片底部：分享方式、有效期、是否加密与浏览次数；宫格卡片窄时自动换行
@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun ShareFooter(s: NoteShare) {
    val scheme = MaterialTheme.colorScheme
    FlowRow(
        Modifier.fillMaxWidth().padding(top = Space.xxs),
        horizontalArrangement = Arrangement.spacedBy(Space.xs),
        verticalArrangement = Arrangement.spacedBy(Space.xs),
        itemVerticalAlignment = Alignment.CenterVertically,
    ) {
        Tag(s.kind.label, tint = scheme.primary)
        Tag(
            shareExpiry(s),
            tint = if (s.expired || s.gone) scheme.error else scheme.onSurfaceVariant,
        )
        if (s.locked)
            Icon(
                Icons.Rounded.Lock,
                "已加密",
                tint = scheme.onSurfaceVariant,
                modifier = Modifier.size(Dim.iconXs),
            )
        Text(
            "${s.views} 次浏览",
            style = MaterialTheme.typography.labelMedium,
            color = scheme.onSurfaceVariant,
            maxLines = 1,
        )
    }
}

// 有效期选项与上方显示一致：永久对永久，剩余天数正好是某个选项的天数时选中它；不足一天按 1 天
fun shareTtl(s: NoteShare): NoteShareTtl? {
    if (s.gone) return null
    if (s.expires == 0L) return NoteShareTtl.Forever
    val left = s.expires - System.currentTimeMillis() / 1000
    if (left <= 0) return null
    val days = ((left + 86_399) / 86_400).toInt()
    return NoteShareTtl.entries.firstOrNull { it.days == days }
}

fun shareExpiry(s: NoteShare): String {
    if (s.gone) return "已删除"
    if (s.expires == 0L) return "永久"
    val left = s.expires - System.currentTimeMillis() / 1000
    val hours = (left + 3599) / 3600
    return when {
        left <= 0 -> "已过期"
        left < 3600 -> "剩 ${(left / 60).coerceAtLeast(1)} 分钟"
        hours < 24 -> "剩 $hours 小时"
        else -> "剩 ${(left + 86_399) / 86_400} 天"
    }
}

// 单个分享的操作面板：链接、复制、打开、改有效期、访问密码、撤销；有效期选中项与剩余时间随改动弹簧过渡
@Composable
private fun ShareActionsSheet(
    s: NoteShare,
    onDismiss: () -> Unit,
    onEdit: (() -> Unit)?,
    onRevoke: () -> Unit,
    onUpdate: (NoteShareTtl?, String?) -> Unit,
) {
    val ctx = LocalContext.current
    val nav = LocalNav.current
    val sheet = rememberSheetState(onDismiss)
    val scheme = MaterialTheme.colorScheme
    var password by remember { mutableStateOf<Boolean?>(null) }
    // 刚点的选项先亮起；服务器返回新的到期时间后改按剩余天数对应
    var pickedTtl by remember(s.id, s.expires) { mutableStateOf<NoteShareTtl?>(null) }
    val shownTtl = pickedTtl ?: shareTtl(s)
    MiaoSheet(sheet, Modifier.testTag("share_actions_sheet")) {
        Column(
            Modifier.fillMaxWidth().weight(1f, fill = false).verticalScroll(rememberScrollState())
        ) {
            Text(
                s.title.ifBlank { "无标题" },
                style = MaterialTheme.typography.titleLarge,
                maxLines = 2,
                overflow = TextOverflow.Ellipsis,
                modifier = Modifier.padding(horizontal = Space.page),
            )
            Text(
                s.url,
                style = MaterialTheme.typography.bodyLarge,
                color = scheme.primary,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
                modifier = Modifier.padding(horizontal = Space.page, vertical = Space.xs),
            )
            Row(
                Modifier.fillMaxWidth().padding(horizontal = Space.page, vertical = Space.m),
                horizontalArrangement = Arrangement.spacedBy(Space.m),
            ) {
                OutlinedButton(
                    onClick =
                        tapped {
                            copyShareLinks(ctx, listOf(s))
                            nav.toast("已复制链接")
                        },
                    modifier =
                        Modifier.weight(1f)
                            .heightIn(min = Dim.touch)
                            .testTag("share_actions_copy_button"),
                ) {
                    ShareActionLabel("复制链接")
                }
                Button(
                    onClick = tapped { if (!openUrl(ctx, s.url)) nav.toast("没有可打开链接的应用") },
                    modifier =
                        Modifier.weight(1f)
                            .heightIn(min = Dim.touch)
                            .testTag("share_actions_open_button"),
                ) {
                    ShareActionLabel("打开")
                }
            }
            Text(
                "有效期",
                style = MaterialTheme.typography.titleSmall,
                color = scheme.primary,
                modifier =
                    Modifier.padding(
                        start = Space.page,
                        end = Space.page,
                        top = Space.l,
                        bottom = Space.s,
                    ),
            )
            AnimatedContent(
                shareExpiry(s),
                transitionSpec = {
                    (slideInVertically(Motion.fastSpatial()) { it / 2 } +
                        fadeIn(Motion.defaultEffects())) togetherWith
                        (slideOutVertically(Motion.fastSpatial()) { -it / 2 } +
                            fadeOut(Motion.fastEffects()))
                },
                modifier = Modifier.padding(horizontal = Space.page),
                label = "shareExpiry",
            ) { text ->
                Text(
                    text,
                    style = MaterialTheme.typography.bodyMedium,
                    color = scheme.onSurfaceVariant,
                )
            }
            ConnectedToggle(
                count = NoteShareTtl.entries.size,
                selected = shownTtl?.ordinal ?: -1,
                onSelect = {
                    val t = NoteShareTtl.entries[it]
                    pickedTtl = t
                    onUpdate(t, null)
                },
                fill = true,
                modifier =
                    Modifier.padding(horizontal = Space.page, vertical = Space.s)
                        .testTag("share_actions_ttl"),
                label = { NoteShareTtl.entries[it].label },
            )
            Spacer(Modifier.size(Space.l))
            Group {
                onEdit?.let { edit -> ListRow("编辑笔记", Icons.Rounded.Edit) { sheet.close(edit) } }
                if (s.kind == NoteShareKind.Page)
                    ListRow(
                        if (s.locked) "修改访问密码" else "设置访问密码",
                        Icons.Rounded.Lock,
                        modifier = Modifier.testTag("share_password_row"),
                    ) {
                        password = true
                    }
                if (s.kind == NoteShareKind.Page && s.locked)
                    ListRow("取消访问密码", Icons.Rounded.Lock) { onUpdate(null, "") }
                ListRow(
                    "撤销分享",
                    Icons.Rounded.LinkOff,
                    danger = true,
                    modifier = Modifier.testTag("share_revoke_row"),
                ) {
                    onRevoke()
                }
            }
            Spacer(Modifier.size(Space.l))
        }
    }
    if (password == true) {
        var value by remember { mutableStateOf("") }
        val focus = remember { FocusRequester() }
        LaunchedEffect(Unit) { focus.requestFocus() }
        MiaoDialog(
            onDismiss = { password = null },
            title = "访问密码",
            confirm = "保存",
            check = { if (value.length !in 4..32) "访问密码需为 4 到 32 位" else null },
            onConfirm = { onUpdate(null, value) },
        ) {
            OutlinedTextField(
                value,
                { value = it.take(32) },
                label = { Text("访问密码") },
                singleLine = true,
                visualTransformation =
                    androidx.compose.ui.text.input.PasswordVisualTransformation(),
                shape = MaterialTheme.shapes.large,
                modifier = Modifier.fillMaxWidth().focusRequester(focus),
            )
        }
    }
}
