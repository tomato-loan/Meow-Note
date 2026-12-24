package com.tomato.miaoji.ui.screens

import android.content.ClipData
import android.content.ClipboardManager
import android.content.Context
import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.SizeTransform
import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.animateDpAsState
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.expandVertically
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.scaleIn
import androidx.compose.animation.shrinkVertically
import androidx.compose.animation.slideInVertically
import androidx.compose.animation.togetherWith
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.interaction.collectIsPressedAsState
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.selection.selectable
import androidx.compose.foundation.selection.selectableGroup
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.text.TextAutoSize
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.Article
import androidx.compose.material.icons.automirrored.rounded.ArrowForward
import androidx.compose.material.icons.rounded.Check
import androidx.compose.material.icons.rounded.Forum
import androidx.compose.material.icons.rounded.ContentCopy
import androidx.compose.material.icons.rounded.Link
import androidx.compose.material.icons.rounded.Lock
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.input.PasswordVisualTransformation
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.tomato.miaoji.MiaojiApp
import com.tomato.miaoji.data.ApiException
import com.tomato.miaoji.data.Note
import com.tomato.miaoji.data.NoteShare
import com.tomato.miaoji.data.NoteShareKind
import com.tomato.miaoji.data.NoteShareTtl
import com.tomato.miaoji.data.ShareText
import com.tomato.miaoji.ui.LocalNav
import com.tomato.miaoji.ui.Navigator
import com.tomato.miaoji.ui.Route
import com.tomato.miaoji.ui.kit.*
import com.tomato.miaoji.ui.kit.OutlinedTextField
import com.tomato.miaoji.ui.kit.Button
import com.tomato.miaoji.ui.kit.IconButton
import com.tomato.miaoji.ui.kit.OutlinedButton
import com.tomato.miaoji.ui.theme.*
import kotlinx.coroutines.launch

// 分享需要登录：未登录时跳到登录页并提示，返回 false
fun requireSignIn(nav: Navigator): Boolean {
    if (MiaojiApp.instance.account.user.value != null) return true
    nav.go(Route.Auth())
    nav.toast("需要登录后使用")
    return false
}

// 挑出能分享的笔记：私密笔记和空白笔记不分享，全部不能分享时给出提示并返回空
fun shareableNotes(nav: Navigator, notes: List<Note>): List<Note> {
    val picked = notes.filter { !it.secret && !it.isEmpty }
    when {
        picked.isEmpty() && notes.any { it.secret } -> nav.toast("私密笔记不能分享")
        picked.isEmpty() -> nav.toast("空白笔记无法分享")
        picked.size < notes.size && notes.any { it.secret } -> nav.toast("已跳过私密笔记")
    }
    return picked
}

fun copyShareLinks(ctx: Context, links: List<NoteShare>) {
    ctx.getSystemService(ClipboardManager::class.java)
        ?.setPrimaryClip(ClipData.newPlainText("喵记分享", shareText(links)))
}

private fun shareText(links: List<NoteShare>) =
    if (links.size == 1) links.first().url
    else links.joinToString("\n") { "${it.title.ifBlank { "无标题" }}\n${it.url}" }

// 分享面板：选分享页或直链、有效期和访问密码，生成后可复制或打开链接；表单与结果之间、各选项之间都用 MotionScheme 弹簧过渡
@Composable
fun NoteShareSheet(notes: List<Note>, onDismiss: () -> Unit) {
    var toFeed by remember { mutableStateOf(false) }
    if (toFeed) {
        com.tomato.miaoji.ui.screens.feed.FeedPublishSheet(notes, onDismiss)
        return
    }
    val app = MiaojiApp.instance
    val nav = LocalNav.current
    val ctx = LocalContext.current
    val scope = rememberCoroutineScope()
    val buzz = rememberBuzz()
    val sheet = rememberSheetState(onDismiss)
    val links by app.shares.links.collectAsState()
    val single = notes.singleOrNull()

    var kind by rememberSaveable { mutableStateOf(NoteShareKind.Page) }
    val existing = single?.let { n -> links.firstOrNull { it.noteId == n.id && it.kind == kind } }
    var ttl by rememberSaveable { mutableStateOf(NoteShareTtl.Day) }
    var locked by rememberSaveable(existing?.id) { mutableStateOf(existing?.locked == true) }
    var password by rememberSaveable { mutableStateOf("") }
    var busy by remember { mutableStateOf(false) }
    var result by remember { mutableStateOf<List<NoteShare>?>(null) }
    val notPlain = remember(notes) { notes.count { !ShareText.isPlain(it.body) } }
    val rawBlocked = kind == NoteShareKind.Raw && notPlain > 0

    fun submit() {
        val keepPassword = locked && password.isEmpty() && existing?.locked == true
        val problem =
            when {
                kind == NoteShareKind.Page &&
                    locked &&
                    !keepPassword &&
                    password.length !in 4..32 -> "访问密码需为 4 到 32 位"
                else -> null
            }
        if (problem != null) {
            buzz(Buzz.Error)
            nav.toast(problem)
            return
        }
        busy = true
        scope.launch {
            try {
                result =
                    app.shares.create(
                        notes,
                        kind,
                        ttl,
                        when {
                            kind == NoteShareKind.Raw -> ""
                            keepPassword -> null
                            locked -> password
                            else -> ""
                        },
                    )
                buzz(Buzz.Confirm)
            } catch (e: ApiException) {
                buzz(Buzz.Error)
                nav.toast(e.message ?: "分享失败")
            } finally {
                busy = false
            }
        }
    }

    MiaoSheet(sheet, Modifier.testTag("share_sheet")) {
        Text(
            if (single != null) "分享" else "分享 ${notes.size} 条笔记",
            style = MaterialTheme.typography.titleLarge,
            modifier = Modifier.padding(horizontal = Space.page),
        )
        AnimatedContent(
            result,
            modifier = Modifier.weight(1f, fill = false),
            transitionSpec = {
                (fadeIn(Motion.defaultEffects()) +
                    slideInVertically(Motion.defaultSpatial()) { it / 6 } +
                    scaleIn(Motion.defaultSpatial(), initialScale = 0.94f)) togetherWith
                    fadeOut(Motion.fastEffects()) using
                    SizeTransform(clip = false) { _, _ -> Motion.sizeSpatial }
            },
            label = "shareResult",
        ) { made ->
            if (made != null)
                ShareResult(
                    made,
                    onCopy = {
                        copyShareLinks(ctx, made)
                        nav.toast(if (made.size == 1) "已复制链接" else "已复制 ${made.size} 条链接")
                    },
                    onOpen = { url -> if (!openUrl(ctx, url)) nav.toast("没有可打开链接的应用") },
                )
            else
                Column(Modifier.fillMaxWidth().verticalScroll(rememberScrollState())) {
                    FeedShareTile(notes) { toFeed = true }
                    ShareLabel("分享链接")
                    Row(
                        Modifier.fillMaxWidth()
                            .padding(start = Space.page, end = Space.page)
                            .selectableGroup()
                            .testTag("share_kind_toggle"),
                        horizontalArrangement = Arrangement.spacedBy(Space.m),
                    ) {
                        NoteShareKind.entries.forEach { k ->
                            ShareKindOption(
                                k,
                                selected = k == kind,
                                modifier = Modifier.weight(1f),
                            ) {
                                if (k != kind) {
                                    buzz(Buzz.Segment)
                                    kind = k
                                }
                            }
                        }
                    }
                    AnimatedVisibility(
                        rawBlocked,
                        enter = expandVertically(Motion.defaultSpatial()) + fadeIn(),
                        exit = shrinkVertically(Motion.calmSpatial()) + fadeOut(),
                    ) {
                        Text(
                            if (single != null) "这篇笔记含有图片或 Markdown 格式，直链只支持纯文本"
                            else "$notPlain 条笔记含有图片或 Markdown 格式，直链只支持纯文本",
                            style = MaterialTheme.typography.bodyMedium,
                            color = MaterialTheme.colorScheme.error,
                            modifier =
                                Modifier.padding(
                                        start = Space.page,
                                        end = Space.page,
                                        top = Space.m,
                                    )
                                    .testTag("share_raw_warning"),
                        )
                    }
                    ShareLabel("有效期")
                    ConnectedToggle(
                        count = NoteShareTtl.entries.size,
                        selected = ttl.ordinal,
                        onSelect = { ttl = NoteShareTtl.entries[it] },
                        fill = true,
                        modifier =
                            Modifier.padding(horizontal = Space.page).testTag("share_ttl_toggle"),
                        label = { NoteShareTtl.entries[it].label },
                    )
                    AnimatedVisibility(
                        kind == NoteShareKind.Page,
                        enter = expandVertically(Motion.defaultSpatial()) + fadeIn(),
                        exit = shrinkVertically(Motion.calmSpatial()) + fadeOut(),
                    ) {
                        Column {
                            Spacer(Modifier.size(Space.l))
                            Group {
                                SwitchRow(
                                    "访问密码",
                                    locked,
                                    icon = Icons.Rounded.Lock,
                                    modifier = Modifier.testTag("share_password_switch"),
                                ) {
                                    locked = it
                                }
                            }
                            AnimatedVisibility(
                                locked,
                                enter = expandVertically(Motion.defaultSpatial()) + fadeIn(),
                                exit = shrinkVertically(Motion.calmSpatial()) + fadeOut(),
                            ) {
                                OutlinedTextField(
                                    password,
                                    { password = it.take(32) },
                                    label = { Text("访问密码") },
                                    singleLine = true,
                                    visualTransformation = PasswordVisualTransformation(),
                                    keyboardOptions =
                                        KeyboardOptions(keyboardType = KeyboardType.Password),
                                    shape = MaterialTheme.shapes.large,
                                    modifier =
                                        Modifier.fillMaxWidth()
                                            .padding(
                                                start = Space.page,
                                                end = Space.page,
                                                top = Space.m,
                                            )
                                            .testTag("share_password_field"),
                                )
                            }
                        }
                    }
                }
        }
        AnimatedVisibility(
            result == null,
            enter = fadeIn(Motion.defaultEffects()),
            exit = shrinkVertically(Motion.calmSpatial()) + fadeOut(Motion.fastEffects()),
        ) {
            ShareCreateButton(
                label = if (existing != null) "更新链接" else "生成链接",
                busy = busy,
                enabled = !rawBlocked,
                onClick = tapped { submit() },
            )
        }
    }
}

@Composable
private fun ShareLabel(text: String) {
    Text(
        text,
        style = MaterialTheme.typography.titleSmall,
        color = MaterialTheme.colorScheme.primary,
        modifier =
            Modifier.padding(
                start = Space.page,
                end = Space.page,
                top = Space.xl,
                bottom = Space.s,
            ),
    )
}

// 分享方式选项：选中时容器转为主色容器、圆角放大、图标弹到满尺寸；按下时圆角先收紧，跟手反馈
@Composable
private fun ShareKindOption(
    kind: NoteShareKind,
    selected: Boolean,
    modifier: Modifier = Modifier,
    onClick: () -> Unit,
) {
    val scheme = MaterialTheme.colorScheme
    val interaction = remember { com.tomato.miaoji.ui.kit.HeldInteractionSource() }
    val pressed by interaction.collectIsPressedAsState()
    val radius by
        animateDpAsState(
            when {
                pressed -> Radius.m
                selected -> Radius.xl
                else -> Radius.lx
            },
            Motion.fastSpatial(),
            label = "kindRadius",
        )
    val container by
        animateColorAsState(
            if (selected) scheme.primaryContainer else scheme.surfaceContainerHigh,
            Motion.defaultEffects(),
            label = "kindContainer",
        )
    val content by
        animateColorAsState(
            if (selected) scheme.onPrimaryContainer else scheme.onSurfaceVariant,
            Motion.defaultEffects(),
            label = "kindContent",
        )
    val iconScale by
        animateFloatAsState(
            if (selected) 1f else 0.84f,
            Motion.fastSpatial(),
            label = "kindIcon",
        )
    Column(
        modifier
            .clip(RoundedCornerShape(radius))
            .background(container)
            .selectable(
                selected,
                interactionSource = interaction,
                indication = ripple(),
                role = Role.RadioButton,
                onClick = onClick,
            )
            .heightIn(min = ShareSheetTokens.optionHeight)
            .padding(vertical = Space.l)
            .testTag("share_kind_${kind.key}"),
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.Center,
    ) {
        Icon(
            if (kind == NoteShareKind.Page) Icons.AutoMirrored.Rounded.Article
            else Icons.Rounded.Link,
            null,
            tint = content,
            modifier =
                Modifier.size(ShareSheetTokens.optionIcon).graphicsLayer {
                    scaleX = iconScale
                    scaleY = iconScale
                },
        )
        Text(
            kind.label,
            style = MaterialTheme.typography.titleSmall,
            color = content,
            modifier = Modifier.padding(top = Space.s),
        )
    }
}

// 生成按钮：提交中收成圆形并转圈，完成后随表单一起收起
@Composable
private fun ShareCreateButton(label: String, busy: Boolean, enabled: Boolean, onClick: () -> Unit) {
    BoxWithConstraints(
        Modifier.fillMaxWidth().padding(horizontal = Space.page, vertical = Space.l),
        contentAlignment = Alignment.Center,
    ) {
        val width by
            animateDpAsState(
                if (busy) ShareSheetTokens.busyButton else maxWidth,
                Motion.defaultSpatial(),
                label = "createWidth",
            )
        Button(
            onClick = onClick,
            enabled = enabled && !busy,
            contentPadding = PaddingValues(0.dp),
            colors =
                ButtonDefaults.buttonColors(
                    disabledContainerColor =
                        if (busy) MaterialTheme.colorScheme.primary
                        else MaterialTheme.colorScheme.onSurface.copy(alpha = 0.12f),
                    disabledContentColor =
                        if (busy) MaterialTheme.colorScheme.onPrimary
                        else MaterialTheme.colorScheme.onSurface.copy(alpha = 0.38f),
                ),
            modifier =
                Modifier.width(width)
                    .height(ShareSheetTokens.busyButton)
                    .testTag("share_create_button"),
        ) {
            AnimatedContent(
                busy,
                transitionSpec = {
                    (fadeIn(Motion.defaultEffects()) + scaleIn(Motion.fastSpatial())) togetherWith
                        fadeOut(Motion.fastEffects())
                },
                label = "createContent",
            ) { loading ->
                if (loading)
                    CircularProgressIndicator(
                        Modifier.size(Dim.iconS),
                        strokeWidth = 2.dp,
                        color = LocalContentColor.current,
                    )
                else Text(label, maxLines = 1)
            }
        }
    }
}

// 生成结果：每条链接一行可单独复制，底部复制链接与打开（多条时只有复制全部）
@Composable
private fun ShareResult(links: List<NoteShare>, onCopy: () -> Unit, onOpen: (String) -> Unit) {
    val ctx = LocalContext.current
    val nav = LocalNav.current
    val scheme = MaterialTheme.colorScheme
    // 生成成功的对勾：从小弹到满尺寸（fast spatial 带微回弹）
    val mark = remember { Animatable(0.4f) }
    LaunchedEffect(Unit) { mark.animateTo(1f, Motion.fastSpatial()) }
    Column(Modifier.fillMaxWidth()) {
        Box(
            Modifier.padding(top = Space.l)
                .align(Alignment.CenterHorizontally)
                .graphicsLayer {
                    scaleX = mark.value
                    scaleY = mark.value
                }
                .size(ShareSheetTokens.doneMark)
                .clip(CircleShape)
                .background(scheme.primaryContainer)
                .testTag("share_done_mark"),
            contentAlignment = Alignment.Center,
        ) {
            Icon(
                Icons.Rounded.Link,
                null,
                tint = scheme.onPrimaryContainer,
                modifier = Modifier.size(ShareSheetTokens.optionIcon),
            )
        }
        Column(
            Modifier.weight(1f, fill = false)
                .verticalScroll(rememberScrollState())
                .padding(horizontal = Space.page, vertical = Space.l),
            verticalArrangement = Arrangement.spacedBy(Space.s),
        ) {
            links.forEach { s ->
                Row(
                    Modifier.fillMaxWidth()
                        .clip(RoundedCornerShape(Radius.l))
                        .background(scheme.surfaceContainerHigh)
                        .padding(start = Space.l, top = Space.s, bottom = Space.s, end = Space.xs)
                        .testTag("share_result_row"),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    Column(Modifier.weight(1f)) {
                        if (links.size > 1)
                            Text(
                                s.title.ifBlank { "无标题" },
                                style = MaterialTheme.typography.titleSmall,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis,
                            )
                        Text(
                            s.url,
                            style = MaterialTheme.typography.bodyLarge,
                            color = scheme.primary,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis,
                        )
                    }
                    IconButton(
                        onClick =
                            tapped {
                                copyShareLinks(ctx, listOf(s))
                                nav.toast("已复制链接")
                            }
                    ) {
                        Icon(Icons.Rounded.ContentCopy, "复制链接", tint = scheme.onSurfaceVariant)
                    }
                }
            }
        }
        Row(
            Modifier.fillMaxWidth().padding(horizontal = Space.page, vertical = Space.l),
            horizontalArrangement = Arrangement.spacedBy(Space.m),
        ) {
            OutlinedButton(
                onClick = tapped(action = onCopy),
                modifier =
                    Modifier.weight(1f).heightIn(min = Dim.touch).testTag("share_copy_button"),
            ) {
                ShareActionLabel(if (links.size == 1) "复制链接" else "复制全部")
            }
            if (links.size == 1)
                Button(
                    onClick = tapped { onOpen(links.first().url) },
                    modifier =
                        Modifier.weight(1f).heightIn(min = Dim.touch).testTag("share_open_button"),
                ) {
                    ShareActionLabel("打开")
                }
        }
    }
}

// 链接操作按钮的文字：始终一行居中，大字体放不下时按步缩小字号，不折行
@Composable
internal fun ShareActionLabel(text: String) {
    Text(
        text,
        maxLines = 1,
        textAlign = TextAlign.Center,
        autoSize =
            TextAutoSize.StepBased(maxFontSize = MaterialTheme.typography.labelLarge.fontSize),
    )
}

// 分享面板顶部的喵见入口：发到社区让喵友看到、点赞和评论
@Composable
private fun FeedShareTile(notes: List<Note>, onClick: () -> Unit) {
    val published by MiaojiApp.instance.feed.published.collectAsState()
    val already = notes.size == 1 && notes[0].id in published
    val scheme = MaterialTheme.colorScheme
    val source = remember { com.tomato.miaoji.ui.kit.HeldInteractionSource() }
    androidx.compose.foundation.layout.Row(
        Modifier.fillMaxWidth()
            .padding(start = Space.page, end = Space.page, top = Space.l)
            .pressScale(source, 0.97f)
            .clip(androidx.compose.foundation.shape.RoundedCornerShape(com.tomato.miaoji.ui.theme.Radius.xl))
            .background(scheme.primaryContainer)
            .clickable(source, null, onClick = com.tomato.miaoji.ui.kit.tapped(action = onClick))
            .padding(Space.l)
            .testTag("share_to_feed"),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        androidx.compose.foundation.layout.Box(
            Modifier.size(48.dp).clip(com.tomato.miaoji.ui.kit.BlobShape).background(scheme.primary),
            contentAlignment = Alignment.Center,
        ) {
            Icon(Icons.Rounded.Forum, null, tint = scheme.onPrimary)
        }
        Column(Modifier.weight(1f).padding(start = Space.l)) {
            Text(if (already) "已分享到喵见" else "分享到喵见", style = MaterialTheme.typography.titleMedium, color = scheme.onPrimaryContainer)
            Text(
                if (already) "点按更新话题或撤下" else "让喵友看到、点赞和评论",
                style = MaterialTheme.typography.bodyMedium,
                color = scheme.onPrimaryContainer.copy(alpha = 0.8f),
            )
        }
        Icon(Icons.AutoMirrored.Rounded.ArrowForward, null, tint = scheme.onPrimaryContainer)
    }
}
