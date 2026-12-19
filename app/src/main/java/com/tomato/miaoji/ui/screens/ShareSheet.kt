package com.tomato.miaoji.ui.screens

import android.content.ClipData
import android.content.ClipboardManager
import android.content.Context
import android.content.Intent
import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.expandVertically
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.shrinkVertically
import androidx.compose.animation.togetherWith
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.selection.selectable
import androidx.compose.foundation.selection.selectableGroup
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Check
import androidx.compose.material.icons.rounded.ContentCopy
import androidx.compose.material.icons.rounded.Lock
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.input.PasswordVisualTransformation
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.tomato.miaoji.MiaojiApp
import com.tomato.miaoji.data.ApiException
import com.tomato.miaoji.data.Note
import com.tomato.miaoji.data.NoteShare
import com.tomato.miaoji.data.NoteShareKind
import com.tomato.miaoji.data.NoteShareTheme
import com.tomato.miaoji.data.NoteShareTtl
import com.tomato.miaoji.data.ShareText
import com.tomato.miaoji.ui.LocalNav
import com.tomato.miaoji.ui.Navigator
import com.tomato.miaoji.ui.Route
import com.tomato.miaoji.ui.kit.*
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

fun sendShareLinks(ctx: Context, links: List<NoteShare>) {
    val i =
        Intent(Intent.ACTION_SEND)
            .setType("text/plain")
            .putExtra(Intent.EXTRA_TEXT, shareText(links))
    ctx.startActivity(Intent.createChooser(i, "分享链接").addFlags(Intent.FLAG_ACTIVITY_NEW_TASK))
}

private fun shareText(links: List<NoteShare>) =
    if (links.size == 1) links.first().url
    else links.joinToString("\n") { "${it.title.ifBlank { "无标题" }}\n${it.url}" }

fun NoteShareTheme.swatch(): Pair<Color, Color> =
    when (this) {
        NoteShareTheme.Md3 -> SharePageSwatch.md3 to Color.White
        NoteShareTheme.Paper -> SharePageSwatch.paper to SharePageSwatch.paperInk
        NoteShareTheme.Night -> SharePageSwatch.night to SharePageSwatch.nightInk
        NoteShareTheme.Mint -> SharePageSwatch.mint to Color.White
        NoteShareTheme.Sakura -> SharePageSwatch.sakura to Color.White
    }

// 分享面板：选分享页或直链、主题、有效期和访问密码，生成后可复制或发送链接
@Composable
fun NoteShareSheet(notes: List<Note>, onDismiss: () -> Unit) {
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
    var theme by
        rememberSaveable(existing?.id) { mutableStateOf(existing?.theme ?: NoteShareTheme.Md3) }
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
                        theme,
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
                fadeIn(Motion.defaultEffects()) togetherWith fadeOut(Motion.fastEffects())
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
                    onSend = {
                        runCatching { sendShareLinks(ctx, made) }
                            .onFailure { nav.toast("没有可分享的应用") }
                    },
                    onOpen = { url -> if (!openUrl(ctx, url)) nav.toast("没有可打开链接的应用") },
                )
            else
                Column(Modifier.fillMaxWidth().verticalScroll(rememberScrollState())) {
                    ConnectedToggle(
                        count = NoteShareKind.entries.size,
                        selected = kind.ordinal,
                        onSelect = { kind = NoteShareKind.entries[it] },
                        fill = true,
                        modifier =
                            Modifier.padding(start = Space.page, end = Space.page, top = Space.l)
                                .testTag("share_kind_toggle"),
                        label = { NoteShareKind.entries[it].label },
                    )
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
                    if (kind == NoteShareKind.Page) {
                        ShareLabel("主题")
                        ThemePicker(theme, Modifier.padding(horizontal = Space.page)) {
                            buzz(Buzz.Segment)
                            theme = it
                        }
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
                    if (kind == NoteShareKind.Page) {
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
        if (result == null)
            Button(
                onClick = tapped { submit() },
                enabled = !busy && !rawBlocked,
                modifier =
                    Modifier.fillMaxWidth()
                        .padding(horizontal = Space.page, vertical = Space.l)
                        .heightIn(min = Dim.touch)
                        .testTag("share_create_button"),
            ) {
                if (busy)
                    CircularProgressIndicator(
                        Modifier.size(Dim.iconS),
                        strokeWidth = 2.dp,
                        color = LocalContentColor.current,
                    )
                else Text(if (existing != null) "更新链接" else "生成链接")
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

// 主题色块：圆形色样在上、名称在下，选中加主色描边与对勾
@Composable
fun ThemePicker(
    selected: NoteShareTheme,
    modifier: Modifier = Modifier,
    onPick: (NoteShareTheme) -> Unit,
) {
    val scheme = MaterialTheme.colorScheme
    Row(
        modifier.fillMaxWidth().selectableGroup(),
        horizontalArrangement = Arrangement.SpaceBetween,
    ) {
        NoteShareTheme.entries.forEach { t ->
            val on = t == selected
            val (fill, ink) = t.swatch()
            Column(
                Modifier.clip(RoundedCornerShape(Radius.m))
                    .selectable(on, role = Role.RadioButton) { onPick(t) }
                    .widthIn(min = Dim.touch)
                    .padding(vertical = Space.xs)
                    .testTag("share_theme_${t.key}"),
                horizontalAlignment = Alignment.CenterHorizontally,
            ) {
                Box(
                    Modifier.size(Dim.avatarS)
                        .clip(CircleShape)
                        .background(fill)
                        .border(
                            if (on) 3.dp else 1.dp,
                            if (on) scheme.primary else scheme.outlineVariant,
                            CircleShape,
                        ),
                    contentAlignment = Alignment.Center,
                ) {
                    if (on)
                        Icon(
                            Icons.Rounded.Check,
                            null,
                            tint = ink,
                            modifier = Modifier.size(Dim.iconS),
                        )
                }
                Text(
                    t.label,
                    style = MaterialTheme.typography.labelLarge,
                    color = if (on) scheme.primary else scheme.onSurfaceVariant,
                    modifier = Modifier.padding(top = Space.xs),
                )
            }
        }
    }
}

// 生成结果：每条链接一行可单独复制，底部复制全部与发送
@Composable
private fun ShareResult(
    links: List<NoteShare>,
    onCopy: () -> Unit,
    onSend: () -> Unit,
    onOpen: (String) -> Unit,
) {
    val ctx = LocalContext.current
    val nav = LocalNav.current
    val scheme = MaterialTheme.colorScheme
    Column(Modifier.fillMaxWidth()) {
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
            if (links.size == 1)
                OutlinedButton(
                    onClick = tapped { onOpen(links.first().url) },
                    modifier =
                        Modifier.weight(1f).heightIn(min = Dim.touch).testTag("share_open_button"),
                ) {
                    Text("打开")
                }
            FilledTonalButton(
                onClick = tapped(action = onCopy),
                modifier =
                    Modifier.weight(1f).heightIn(min = Dim.touch).testTag("share_copy_button"),
            ) {
                Text(if (links.size == 1) "复制链接" else "复制全部")
            }
            Button(
                onClick = tapped(action = onSend),
                modifier =
                    Modifier.weight(1f).heightIn(min = Dim.touch).testTag("share_send_button"),
            ) {
                Text("发送")
            }
        }
    }
}
