package com.tomato.miaoji.ui.screens

import android.app.Activity
import android.content.ClipData
import android.content.ClipboardManager
import androidx.compose.animation.*
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.selection.SelectionContainer
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.ArrowForward
import androidx.compose.material.icons.rounded.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalWindowInfo
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.tomato.miaoji.BuildConfig
import com.tomato.miaoji.MiaojiApp
import com.tomato.miaoji.data.ApiException
import com.tomato.miaoji.data.DownloadState
import com.tomato.miaoji.data.Release
import com.tomato.miaoji.ui.LocalNav
import com.tomato.miaoji.ui.kit.*
import com.tomato.miaoji.ui.kit.Button
import com.tomato.miaoji.ui.kit.IconButton
import com.tomato.miaoji.ui.kit.TextButton
import com.tomato.miaoji.ui.kit.tapped
import com.tomato.miaoji.ui.theme.Motion
import com.tomato.miaoji.ui.theme.Radius
import com.tomato.miaoji.ui.theme.Space
import kotlinx.coroutines.launch

// 网络不可用时展示的内置版本记录
private val builtinHistory =
    listOf(
        Release(
            1000,
            "1.0.1",
            "2026-12-15",
            "登录失败时说明原因：邮箱未注册可直接去注册，密码不对可直接找回\n邮箱域名疑似写错时给出改正建议，首尾空格自动去掉\n获取验证码后显示收件邮箱，填错一眼能看出来\n开发者页新增开源许可，源代码改用 MIT 许可证\n装过测试版的手机可直接覆盖安装，数据保留",
            "",
        ),
        Release(
            1,
            "1.0.0",
            "2026-12-15",
            "喵记正式上线\n笔记：Markdown 编辑、标签、双向链接、模板与今日日记\n待办：按逾期、今天、明天分组，支持提醒\n云同步：登录后笔记同步到云端，不登录也可本地使用\n个性化：主题色、深色模式与自定义背景图\n备份：导出与恢复、WebDAV 备份",
            "",
        ),
    )

@Composable
fun HistoryScreen() {
    val app = MiaojiApp.instance
    val nav = LocalNav.current
    val scope = rememberCoroutineScope()
    val remote by app.updater.history.collectAsState()
    var checking by remember { mutableStateOf(false) }
    var status by remember { mutableStateOf<String?>(null) }
    var found by remember { mutableStateOf<Release?>(null) }

    fun check(manual: Boolean) {
        if (checking) return
        checking = true
        scope.launch {
            try {
                val r = app.updater.check()
                status = if (r != null) "发现新版本 ${r.versionName}" else "已是最新版本"
                if (r != null && manual) found = r
            } catch (_: Exception) {
                status = "无法连接更新服务器"
                if (manual) nav.toast("检查更新失败，请检查网络连接")
            }
            checking = false
        }
    }
    LaunchedEffect(Unit) { if (remote.isEmpty()) check(manual = false) }

    val list = remote.ifEmpty { builtinHistory }
    val latest by app.updater.latest.collectAsState()
    val scheme = MaterialTheme.colorScheme
    var expanded by remember { mutableStateOf(setOf(BuildConfig.VERSION_CODE)) }
    PageScaffold("历史版本") {
        Column(
            Modifier.padding(horizontal = Space.l)
                .fillMaxWidth()
                .clip(RoundedCornerShape(Radius.xxl))
                .background(scheme.surfaceContainerHigh)
                .padding(Space.xl)
        ) {
            Text(
                BuildConfig.VERSION_NAME,
                style = MaterialTheme.typography.displayLarge,
                color = scheme.onSurface,
            )
            AnimatedContent(
                when {
                    checking -> "正在检查更新"
                    status != null -> status!!
                    latest?.isNewer == true -> "可更新到 ${latest!!.versionName}"
                    else -> "当前版本"
                },
                transitionSpec = {
                    (slideInVertically(Motion.fastSpatial()) { it / 2 } +
                            fadeIn(Motion.fastEffects()))
                        .togetherWith(
                            slideOutVertically(Motion.fastSpatial()) { -it / 2 } +
                                fadeOut(Motion.fastEffects())
                        )
                },
                label = "status",
            ) {
                Text(
                    it,
                    style = MaterialTheme.typography.titleMedium,
                    color = scheme.onSurfaceVariant,
                )
            }
            Spacer(Modifier.height(Space.xl))
            val update = latest?.takeIf { it.isNewer }
            Button(
                onClick = tapped { if (update != null) found = update else check(manual = true) },
                enabled = !checking,
                modifier = Modifier.fillMaxWidth().heightIn(min = 56.dp),
            ) {
                if (checking)
                    com.tomato.miaoji.ui.kit.Busy(color = MaterialTheme.colorScheme.onPrimary)
                else {
                    com.tomato.miaoji.ui.kit.MorphIcon(
                        if (update != null) Icons.Rounded.Download else Icons.Rounded.Refresh,
                        null,
                        size = 20.dp,
                    )
                    Spacer(Modifier.width(Space.s))
                    Text(
                        if (update != null) "更新到 ${update.versionName}" else "检查更新",
                        style = MaterialTheme.typography.titleMedium,
                    )
                }
            }
        }

        SectionLabel("更新记录")
        Column(Modifier.padding(horizontal = Space.l)) {
            list.forEachIndexed { i, r ->
                ReleaseItem(
                    r,
                    open = r.versionCode in expanded,
                    last = i == list.lastIndex,
                    modifier = Modifier.rise(i),
                ) {
                    expanded =
                        if (r.versionCode in expanded) expanded - r.versionCode
                        else expanded + r.versionCode
                }
            }
        }
    }

    found?.let { UpdateDialog(it, onDismiss = { found = null }) }
}

// 版本节点：左侧时间轴，右侧卡片可展开查看全部改动；当前版本的节点为曲奇形
@Composable
private fun ReleaseItem(
    r: Release,
    open: Boolean,
    last: Boolean,
    modifier: Modifier,
    onToggle: () -> Unit,
) {
    val scheme = MaterialTheme.colorScheme
    val buzz = rememberBuzz()
    val current = r.versionCode == BuildConfig.VERSION_CODE
    val lines =
        remember(r.content) {
            r.content.lines().map { it.trim().removePrefix("-").trim() }.filter { it.isNotEmpty() }
        }
    val turn by animateFloatAsState(if (open) 180f else 0f, Motion.defaultSpatial(), label = "chev")
    val source = remember { com.tomato.miaoji.ui.kit.HeldInteractionSource() }
    // 时间轴竖线画在整行背后、随行高走：卡片展开收起时整行跟着 animateContentSize 平滑伸缩，
    // 竖线不会先跳到新高度再等卡片追上（以前固定为固有高度，收起时左侧会先缩一下、卡片也没有过渡）
    val rail = scheme.outlineVariant
    Row(
        modifier.fillMaxWidth().drawBehind {
            if (!last) {
                val x = Space.x3.toPx() / 2f
                drawLine(rail, androidx.compose.ui.geometry.Offset(x, Space.x3.toPx()), androidx.compose.ui.geometry.Offset(x, size.height), 2.dp.toPx())
            }
        }
    ) {
        Box(Modifier.width(Space.x3), contentAlignment = Alignment.TopCenter) {
            Box(
                Modifier.padding(top = Space.l + Space.xxs)
                    .size(if (current) 20.dp else 12.dp)
                    .clip(if (current) BadgeShape else CircleShape)
                    .background(if (current) scheme.primary else scheme.outline)
            )
        }
        Column(
            Modifier.weight(1f)
                .padding(start = Space.s, bottom = Space.m)
                .pressScale(source, 0.98f)
                .clip(RoundedCornerShape(Radius.xl))
                .background(if (current) scheme.primaryContainer else scheme.surfaceContainerLow)
                .clickable(
                    interactionSource = source,
                    indication = androidx.compose.material3.ripple(),
                ) {
                    onToggle()
                }
                .animateContentSize(Motion.sizeSpatial)
                .padding(horizontal = Space.l, vertical = Space.m)
        ) {
            val fg = if (current) scheme.onPrimaryContainer else scheme.onSurface
            val sub =
                if (current) scheme.onPrimaryContainer.copy(alpha = 0.78f)
                else scheme.onSurfaceVariant
            Row(verticalAlignment = Alignment.CenterVertically) {
                Text(r.versionName, style = MaterialTheme.typography.titleLarge, color = fg)
                if (current) {
                    Spacer(Modifier.width(Space.s))
                    Tag("当前", tint = fg)
                } else if (r.isNewer) {
                    Spacer(Modifier.width(Space.s))
                    Tag("可更新", tint = scheme.tertiary)
                }
                Spacer(Modifier.weight(1f))
                if (r.time.isNotBlank())
                    Text(r.time, style = MaterialTheme.typography.bodyMedium, color = sub)
                Icon(
                    Icons.Rounded.ExpandMore,
                    if (open) "收起" else "展开",
                    tint = sub,
                    modifier = Modifier.padding(start = Space.xs).graphicsLayer { rotationZ = turn },
                )
            }
            val shownLines = if (open) lines else lines.take(1)
            Column(
                Modifier.padding(top = Space.s),
                verticalArrangement = Arrangement.spacedBy(Space.s),
            ) {
                shownLines.forEach { line ->
                    Row {
                        Box(
                            Modifier.padding(top = 10.dp, end = Space.m)
                                .size(6.dp)
                                .clip(CircleShape)
                                .background(if (current) fg else scheme.primary)
                        )
                        Text(
                            line,
                            style = MaterialTheme.typography.bodyLarge,
                            color = fg,
                            maxLines = if (open) Int.MAX_VALUE else 1,
                            overflow = androidx.compose.ui.text.style.TextOverflow.Ellipsis,
                        )
                    }
                }
            }
        }
    }
}

@Composable
fun UpdateDialog(r: Release, onDismiss: () -> Unit) {
    val app = MiaojiApp.instance
    val ctx = LocalContext.current
    val activity = ctx as? Activity
    val scope = rememberCoroutineScope()
    val scheme = MaterialTheme.colorScheme
    val state by app.updater.download.collectAsState()
    var needPermission by remember { mutableStateOf(false) }
    val running = state is DownloadState.Running

    fun install() {
        val f = (state as? DownloadState.Ready)?.file ?: return
        if (!app.updater.canInstall(ctx)) {
            needPermission = true
            return
        }
        runCatching { app.updater.install(ctx, f) }.onFailure { app.log("唤起安装器失败：${it.message}") }
    }

    val overlay =
        com.tomato.miaoji.ui.kit.rememberOverlayState {
            app.updater.reset()
            onDismiss()
        }
    fun close() {
        if (!running) overlay.close()
    }

    LaunchedEffect(state) { if (state is DownloadState.Ready) install() }

    com.tomato.miaoji.ui.kit.DialogFrame(overlay, dismissible = !running) {
        val focused = LocalWindowInfo.current.isWindowFocused
        LaunchedEffect(focused) {
            if (focused && needPermission && app.updater.canInstall(ctx)) {
                needPermission = false
                install()
            }
        }
        Surface(
            shape = AlertDialogDefaults.shape,
            color = AlertDialogDefaults.containerColor,
            modifier =
                Modifier.widthIn(max = com.tomato.miaoji.ui.kit.DialogMaxWidth)
                    .fillMaxWidth()
                    .graphicsLayer {
                        val v = overlay.progress.value
                        alpha = v.coerceIn(0f, 1f)
                        scaleX = 0.9f + 0.1f * v
                        scaleY = scaleX
                        translationY = (1f - v) * 32.dp.toPx()
                    },
        ) {
            Column {
                Box(
                    Modifier.fillMaxWidth()
                        .padding(Space.s)
                        .clip(RoundedCornerShape(Radius.xl))
                        .background(scheme.primaryContainer)
                        .padding(Space.xl)
                ) {
                    Column {
                        Row(verticalAlignment = Alignment.CenterVertically) {
                            Box(
                                Modifier.size(40.dp).clip(BadgeShape).background(scheme.primary),
                                contentAlignment = Alignment.Center,
                            ) {
                                Icon(
                                    Icons.Rounded.Download,
                                    null,
                                    tint = scheme.onPrimary,
                                    modifier = Modifier.size(20.dp),
                                )
                            }
                            Spacer(Modifier.width(Space.m))
                            Column {
                                Text(
                                    "发现新版本",
                                    style = MaterialTheme.typography.titleMedium,
                                    color = scheme.onPrimaryContainer,
                                )
                                if (r.time.isNotBlank())
                                    Text(
                                        r.time,
                                        style = MaterialTheme.typography.bodyMedium,
                                        color = scheme.onPrimaryContainer.copy(alpha = 0.75f),
                                    )
                            }
                        }
                        Row(Modifier.padding(top = Space.l), verticalAlignment = Alignment.Bottom) {
                            Text(
                                BuildConfig.VERSION_NAME,
                                style = MaterialTheme.typography.titleLarge,
                                color = scheme.onPrimaryContainer.copy(alpha = 0.55f),
                                modifier = Modifier.padding(bottom = Space.s),
                            )
                            Icon(
                                Icons.AutoMirrored.Rounded.ArrowForward,
                                null,
                                tint = scheme.onPrimaryContainer.copy(alpha = 0.55f),
                                modifier =
                                    Modifier.padding(horizontal = Space.s, vertical = Space.s)
                                        .size(20.dp),
                            )
                            Text(
                                r.versionName,
                                style = MaterialTheme.typography.displayMedium,
                                fontWeight = FontWeight.Black,
                                color = scheme.onPrimaryContainer,
                            )
                        }
                    }
                }
                val lines =
                    r.content.lines().filter { it.isNotBlank() }.ifEmpty { listOf("修复问题并提升稳定性") }
                Column(
                    Modifier.heightIn(max = 300.dp)
                        .verticalScroll(rememberScrollState())
                        .padding(horizontal = Space.xl, vertical = Space.l),
                    verticalArrangement = Arrangement.spacedBy(Space.m),
                ) {
                    lines.forEachIndexed { i, line ->
                        Row(Modifier.rise(i), verticalAlignment = Alignment.Top) {
                            Box(
                                Modifier.padding(top = 9.dp)
                                    .size(8.dp)
                                    .clip(CircleShape)
                                    .background(if (i == 0) scheme.primary else scheme.outline)
                            )
                            Spacer(Modifier.width(Space.m))
                            Text(
                                line.trim(),
                                style = MaterialTheme.typography.bodyLarge,
                                color = scheme.onSurface,
                            )
                        }
                    }
                }
                AnimatedVisibility(
                    state is DownloadState.Failed || needPermission,
                    enter = expandVertically(Motion.defaultSpatial()) + fadeIn(),
                    exit = shrinkVertically(Motion.calmSpatial()) + fadeOut(),
                ) {
                    val failed = state as? DownloadState.Failed
                    Row(
                        Modifier.padding(horizontal = Space.l)
                            .fillMaxWidth()
                            .clip(RoundedCornerShape(Radius.l))
                            .background(
                                if (failed != null) scheme.errorContainer
                                else scheme.secondaryContainer
                            )
                            .padding(Space.l),
                        verticalAlignment = Alignment.Top,
                    ) {
                        Icon(
                            if (failed != null) Icons.Rounded.ErrorOutline
                            else Icons.Rounded.InstallMobile,
                            null,
                            tint =
                                if (failed != null) scheme.onErrorContainer
                                else scheme.onSecondaryContainer,
                            modifier = Modifier.size(20.dp),
                        )
                        Spacer(Modifier.width(Space.m))
                        Text(
                            failed?.message ?: "安装更新需要允许喵记安装应用。开启后返回，安装会自动继续。",
                            style = MaterialTheme.typography.bodyMedium,
                            color =
                                if (failed != null) scheme.onErrorContainer
                                else scheme.onSecondaryContainer,
                        )
                    }
                }
                Row(
                    Modifier.fillMaxWidth()
                        .padding(start = Space.l, end = Space.l, bottom = Space.l, top = Space.m),
                    horizontalArrangement = Arrangement.spacedBy(Space.m),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    TextButton(
                        enabled = !running,
                        onClick = { close() },
                        modifier = Modifier.heightIn(min = 52.dp),
                    ) {
                        Text("以后再说")
                    }
                    ProgressButton(
                        modifier = Modifier.weight(1f),
                        progress = (state as? DownloadState.Running)?.progress,
                        label =
                            when {
                                needPermission -> "去开启"
                                state is DownloadState.Ready -> "安装"
                                state is DownloadState.Failed -> "重新下载"
                                running ->
                                    (state as DownloadState.Running).let { s ->
                                        if (s.total > 0)
                                            "${(s.progress * 100).toInt()}%  ${Fmt.bytes(s.bytes)}"
                                        else "已下载 ${Fmt.bytes(s.bytes)}"
                                    }
                                else -> "立即更新"
                            },
                        icon =
                            when {
                                needPermission || state is DownloadState.Ready ->
                                    Icons.Rounded.InstallMobile
                                state is DownloadState.Failed -> Icons.Rounded.Refresh
                                else -> Icons.Rounded.Download
                            },
                    ) {
                        when {
                            needPermission && activity != null ->
                                app.updater.openInstallPermission(activity)
                            state is DownloadState.Ready -> install()
                            !running -> scope.launch { app.updater.fetch(r) }
                        }
                    }
                }
            }
        }
    }
}

// 主按钮兼作进度条：下载时底色按进度填充
@Composable
private fun ProgressButton(
    modifier: Modifier,
    progress: Float?,
    label: String,
    icon: androidx.compose.ui.graphics.vector.ImageVector,
    onClick: () -> Unit,
) {
    val scheme = MaterialTheme.colorScheme
    val p by animateFloatAsState(progress ?: 1f, Motion.defaultEffects(), label = "pb")
    val corner by
        androidx.compose.animation.core.animateDpAsState(
            if (progress != null) Radius.l else 26.dp,
            Motion.fastSpatial(),
            label = "pbc",
        )
    val source = remember { com.tomato.miaoji.ui.kit.HeldInteractionSource() }
    Box(
        modifier
            .heightIn(min = 52.dp)
            .pressScale(source, 0.96f)
            .clip(RoundedCornerShape(corner))
            .background(
                if (progress != null) scheme.primary.copy(alpha = 0.18f) else scheme.primary
            )
            .clickable(
                interactionSource = source,
                indication = androidx.compose.material3.ripple(),
                enabled = progress == null,
                onClick = tapped(action = onClick),
            ),
        contentAlignment = Alignment.CenterStart,
    ) {
        if (progress != null)
            Box(Modifier.matchParentSize().fillMaxWidth(p).background(scheme.primary))
        Row(
            Modifier.fillMaxWidth().padding(horizontal = Space.l),
            horizontalArrangement = Arrangement.Center,
            verticalAlignment = Alignment.CenterVertically,
        ) {
            AnimatedContent(
                icon,
                label = "pbi",
                transitionSpec = {
                    (scaleIn(Motion.bouncy(), 0.4f) + fadeIn()).togetherWith(scaleOut() + fadeOut())
                },
            ) {
                Icon(it, null, tint = scheme.onPrimary, modifier = Modifier.size(18.dp))
            }
            Spacer(Modifier.width(Space.s))
            Text(
                label,
                style = MaterialTheme.typography.titleSmall,
                color = scheme.onPrimary,
                maxLines = 1,
            )
        }
    }
}

@Composable
fun LogScreen(crash: Boolean) {
    val app = MiaojiApp.instance
    val nav = LocalNav.current
    val ctx = LocalContext.current
    val scope = rememberCoroutineScope()
    var text by remember { mutableStateOf(if (crash) app.crashLog() else app.runLog()) }
    var uploading by remember { mutableStateOf(false) }
    var uploaded by remember { mutableStateOf<String?>(null) }
    var confirmClear by remember { mutableStateOf(false) }
    val title = if (crash) "崩溃记录" else "运行日志"

    Box(Modifier.fillMaxSize()) {
        PageScaffold(
            title,
            actions = {
                IconButton(
                    enabled = text.isNotBlank(),
                    onClick =
                        tapped {
                            ctx.getSystemService(ClipboardManager::class.java)
                                ?.setPrimaryClip(ClipData.newPlainText(title, text))
                            nav.toast("已复制$title")
                        },
                ) {
                    Icon(Icons.Rounded.ContentCopy, "复制")
                }
                IconButton(enabled = text.isNotBlank(), onClick = tapped { confirmClear = true }) {
                    Icon(Icons.Rounded.DeleteSweep, "清除")
                }
            },
        ) {
            if (text.isBlank()) {
                EmptyState(
                    if (crash) Icons.Rounded.TaskAlt else Icons.Rounded.CheckCircle,
                    if (crash) "没有崩溃记录" else "暂无运行日志",
                )
            } else {
                Surface(
                    color = MaterialTheme.colorScheme.surfaceContainerLow,
                    shape = RoundedCornerShape(Radius.xl),
                    modifier = Modifier.padding(horizontal = Space.l).fillMaxWidth(),
                ) {
                    SelectionContainer {
                        Text(
                            text.takeLast(60_000),
                            style =
                                MaterialTheme.typography.bodyMedium.copy(
                                    fontFamily = FontFamily.Monospace,
                                    fontSize = 13.sp,
                                    lineHeight = 20.sp,
                                ),
                            modifier =
                                Modifier.horizontalScroll(rememberScrollState()).padding(Space.l),
                        )
                    }
                }
                Spacer(Modifier.height(96.dp))
            }
        }
        if (text.isNotBlank()) {
            Button(
                enabled = !uploading,
                onClick =
                    tapped {
                        uploading = true
                        scope.launch {
                            try {
                                uploaded =
                                    app.updater.uploadLog(if (crash) "crash" else "run", text)
                                nav.toast("已上传$title")
                            } catch (e: ApiException) {
                                nav.toast(e.message ?: "上传失败")
                            } catch (e: Exception) {
                                nav.toast("上传失败，请稍后再试")
                            }
                            uploading = false
                        }
                    },
                modifier =
                    Modifier.align(Alignment.BottomCenter)
                        .windowInsetsPadding(WindowInsets.navigationBars)
                        .padding(Space.l)
                        .widthIn(max = 480.dp)
                        .fillMaxWidth()
                        .heightIn(min = 56.dp),
            ) {
                AnimatedContent(
                    when {
                        uploading -> 1
                        uploaded != null -> 2
                        else -> 0
                    },
                    transitionSpec = {
                        (scaleIn(Motion.bouncy(), 0.6f) + fadeIn(Motion.fastEffects()))
                            .togetherWith(fadeOut(Motion.fastEffects()))
                    },
                    label = "up",
                ) { s ->
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        when (s) {
                            1 ->
                                com.tomato.miaoji.ui.kit.Busy(
                                    color = MaterialTheme.colorScheme.onPrimary
                                )
                            2 ->
                                Icon(
                                    Icons.Rounded.CheckCircle,
                                    null,
                                    modifier = Modifier.size(20.dp),
                                )
                            else ->
                                Icon(
                                    Icons.Rounded.CloudUpload,
                                    null,
                                    modifier = Modifier.size(20.dp),
                                )
                        }
                        Spacer(Modifier.width(Space.s))
                        Text(
                            when (s) {
                                1 -> "正在上传"
                                2 -> "已上传，可再次上传"
                                else -> "上传到服务器"
                            },
                            style = MaterialTheme.typography.titleMedium,
                            textAlign = TextAlign.Center,
                        )
                    }
                }
            }
        }
    }

    if (confirmClear) {
        ConfirmDialog(
            "清除$title",
            "清除后无法恢复。已上传到服务器的副本不受影响。",
            "清除",
            danger = true,
            onDismiss = { confirmClear = false },
        ) {
            if (crash) app.crashFile.delete() else app.clearRunLog()
            text = ""
            uploaded = null
            nav.toast("已清除$title")
        }
    }
}
