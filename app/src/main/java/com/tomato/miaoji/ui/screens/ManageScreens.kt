package com.tomato.miaoji.ui.screens

import android.app.ActivityManager
import android.content.ClipData
import android.content.ClipboardManager
import android.content.Intent
import android.content.pm.PackageManager
import android.os.Build
import androidx.compose.foundation.ExperimentalFoundationApi
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.combinedClickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.BugReport
import androidx.compose.material.icons.rounded.Build
import androidx.compose.material.icons.rounded.ContentCopy
import androidx.compose.material.icons.rounded.DeleteSweep
import androidx.compose.material.icons.rounded.Image
import androidx.compose.material.icons.rounded.IosShare
import androidx.compose.material.icons.rounded.LinkOff
import androidx.compose.material.icons.rounded.Receipt
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.platform.LocalConfiguration
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.unit.dp
import androidx.core.content.FileProvider
import com.tomato.miaoji.BuildConfig
import com.tomato.miaoji.MiaojiApp
import com.tomato.miaoji.data.Note
import com.tomato.miaoji.data.Reminders
import com.tomato.miaoji.data.TestContent
import com.tomato.miaoji.ui.LocalNav
import com.tomato.miaoji.ui.LocalWindowClass
import com.tomato.miaoji.ui.Route
import com.tomato.miaoji.ui.kit.Buzz
import com.tomato.miaoji.ui.kit.ConfirmDialog
import com.tomato.miaoji.ui.kit.EmptyState
import com.tomato.miaoji.ui.kit.Fmt
import com.tomato.miaoji.ui.kit.Group
import com.tomato.miaoji.ui.kit.IconButton
import com.tomato.miaoji.ui.kit.ListRow
import com.tomato.miaoji.ui.kit.LocalImage
import com.tomato.miaoji.ui.kit.PageScaffold
import com.tomato.miaoji.ui.kit.Pill
import com.tomato.miaoji.ui.kit.SectionLabel
import com.tomato.miaoji.ui.kit.SwitchRow
import com.tomato.miaoji.ui.kit.rise
import com.tomato.miaoji.ui.kit.tapped
import com.tomato.miaoji.ui.theme.Dim
import com.tomato.miaoji.ui.theme.Radius
import com.tomato.miaoji.ui.theme.Space
import java.io.File
import java.security.MessageDigest
import java.util.zip.ZipEntry
import java.util.zip.ZipOutputStream
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

// 附件管理：所有图片、占用空间、被哪些笔记引用，可一键清理未被引用的图片
@OptIn(ExperimentalFoundationApi::class)
@Composable
fun AttachmentsScreen() {
    val app = MiaojiApp.instance
    val nav = LocalNav.current
    val scheme = MaterialTheme.colorScheme
    val scope = rememberCoroutineScope()
    val notes by app.store.notes.collectAsState()
    var files by remember { mutableStateOf<List<File>?>(null) }
    var orphansOnly by remember { mutableStateOf(false) }
    var confirm by remember { mutableStateOf(false) }
    var tick by remember { mutableIntStateOf(0) }
    LaunchedEffect(tick) {
        files =
            withContext(Dispatchers.IO) {
                app.media.dir.listFiles()?.sortedByDescending { it.lastModified() } ?: emptyList()
            }
    }
    val refs =
        remember(notes) {
            val m = HashMap<String, MutableList<Note>>()
            notes
                .filter { it.trashedAt >= 0 }
                .forEach { n -> n.files.forEach { m.getOrPut(it) { ArrayList() } += n } }
            m
        }
    val all = files ?: emptyList()
    val orphans = all.filter { refs[it.name].isNullOrEmpty() }
    val shown = if (orphansOnly) orphans else all
    val cols =
        when (LocalWindowClass.current.width) {
            com.tomato.miaoji.ui.WidthClass.Compact -> 3
            com.tomato.miaoji.ui.WidthClass.Medium -> 4
            else -> 6
        }

    PageScaffold(
        "附件",
        actions = {
            androidx.compose.animation.AnimatedVisibility(
                orphans.isNotEmpty(),
                enter =
                    androidx.compose.animation.scaleIn(com.tomato.miaoji.ui.theme.Motion.bouncy()) +
                        androidx.compose.animation.fadeIn(),
                exit = androidx.compose.animation.scaleOut() + androidx.compose.animation.fadeOut(),
            ) {
                IconButton(onClick = tapped { confirm = true }) {
                    Icon(Icons.Rounded.DeleteSweep, "清理未引用图片")
                }
            }
        },
    ) {
        Row(
            Modifier.fillMaxWidth().padding(horizontal = Space.l).padding(bottom = Space.m),
            horizontalArrangement = Arrangement.spacedBy(Space.s),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            com.tomato.miaoji.ui.kit.ConnectedChoice(
                listOf("全部", "未引用"),
                if (orphansOnly) 1 else 0,
                onSelect = { orphansOnly = it == 1 },
                icons = listOf(null, Icons.Rounded.LinkOff),
                counts = listOf(all.size, orphans.size),
                fill = false,
            )
            Spacer(Modifier.weight(1f))
            Text(
                Fmt.bytes(all.sumOf { it.length() }),
                style = MaterialTheme.typography.titleSmall,
                color = scheme.onSurfaceVariant,
            )
        }
        if (files != null && shown.isEmpty()) {
            EmptyState(
                Icons.Rounded.Image,
                if (orphansOnly) "没有未引用的图片" else "还没有图片",
                replay = orphansOnly,
            )
        }
        shown.chunked(cols).forEachIndexed { r, row ->
            Row(
                Modifier.fillMaxWidth().padding(horizontal = Space.l, vertical = Space.xs),
                horizontalArrangement = Arrangement.spacedBy(Space.s),
            ) {
                row.forEachIndexed { c, f ->
                    val used = refs[f.name].orEmpty()
                    Box(
                        Modifier.weight(1f)
                            .aspectRatio(1f)
                            .rise(r * cols + c)
                            .clip(RoundedCornerShape(Radius.l))
                            .background(scheme.surfaceContainerHighest)
                            .combinedClickable(
                                onClick = {
                                    used.firstOrNull()?.let {
                                        nav.go(Route.Editor(it.id, "attach"))
                                    } ?: nav.toast("这张图片没有被任何笔记引用")
                                }
                            )
                    ) {
                        LocalImage(f.name, 360, Modifier.fillMaxSize())
                        if (used.isEmpty())
                            Box(
                                Modifier.align(Alignment.TopEnd)
                                    .padding(Space.s)
                                    .size(Dim.touch - Space.l)
                                    .clip(CircleShape)
                                    .background(scheme.errorContainer),
                                contentAlignment = Alignment.Center,
                            ) {
                                Icon(
                                    Icons.Rounded.LinkOff,
                                    "未引用",
                                    tint = scheme.onErrorContainer,
                                    modifier = Modifier.size(Dim.iconXs),
                                )
                            }
                    }
                }
                repeat(cols - row.size) { Spacer(Modifier.weight(1f)) }
            }
        }
    }
    if (confirm)
        ConfirmDialog(
            "清理 ${orphans.size} 张图片",
            "这些图片没有被任何笔记（包括回收站）引用，删除后无法恢复。",
            "清理",
            danger = true,
            onDismiss = { confirm = false },
        ) {
            scope.launch {
                val freed =
                    withContext(Dispatchers.IO) {
                        orphans.sumOf { f ->
                            val n = f.length()
                            if (f.delete()) {
                                app.media.evict(f.name)
                                n
                            } else 0L
                        }
                    }
                app.log("附件清理：释放 ${Fmt.bytes(freed)}")
                nav.toast("已清理，释放 ${Fmt.bytes(freed)}")
                tick++
            }
        }
}

// 开发者选项：调试信息、日志查看与导出、版本与构建信息
@Composable
fun DevOptionsScreen() {
    val app = MiaojiApp.instance
    val nav = LocalNav.current
    val ctx = LocalContext.current
    val scope = rememberCoroutineScope()
    val conf = LocalConfiguration.current
    val window = LocalWindowClass.current
    val notes by app.store.notes.collectAsState()
    val folders by app.store.folders.collectAsState()
    val todos by app.store.todos.collectAsState()
    val sync by app.sync.state.collectAsState()
    val settings by app.prefs.settings.collectAsState()
    var askTest by remember { mutableStateOf(false) }
    var revisions by remember { mutableIntStateOf(-1) }
    LaunchedEffect(Unit) { revisions = runCatching { app.store.revisionCount() }.getOrDefault(0) }

    val signature = remember {
        runCatching {
                val info =
                    if (Build.VERSION.SDK_INT >= 28)
                        ctx.packageManager
                            .getPackageInfo(
                                ctx.packageName,
                                PackageManager.GET_SIGNING_CERTIFICATES,
                            )
                            .signingInfo
                            ?.apkContentsSigners
                    else
                        @Suppress("DEPRECATION")
                        ctx.packageManager
                            .getPackageInfo(ctx.packageName, PackageManager.GET_SIGNATURES)
                            .signatures
                MessageDigest.getInstance("SHA-256")
                    .digest(info!!.first().toByteArray())
                    .joinToString(":") { "%02X".format(it) }
                    .take(47) + "…"
            }
            .getOrDefault("无法读取")
    }
    val am = ctx.getSystemService(ActivityManager::class.java)
    val rt = Runtime.getRuntime()
    val device =
        listOf(
            "设备" to "${Build.MANUFACTURER} ${Build.MODEL}",
            "系统" to "Android ${Build.VERSION.RELEASE}，API ${Build.VERSION.SDK_INT}",
            "CPU 架构" to Build.SUPPORTED_ABIS.joinToString("，"),
            "屏幕" to
                "${conf.screenWidthDp}×${conf.screenHeightDp} dp，${conf.densityDpi} dpi，${window.width.name}",
            "字体缩放" to "系统 ${conf.fontScale}，应用 ${app.prefs.settings.value.fontScale}",
            "内存" to
                "已用 ${Fmt.bytes(rt.totalMemory() - rt.freeMemory())}，上限 ${Fmt.bytes(rt.maxMemory())}，${am?.memoryClass ?: 0} MB 档",
            "通知权限" to if (Reminders.canNotify(ctx)) "已允许" else "未允许",
            "动态取色" to if (Build.VERSION.SDK_INT >= 31) "支持" else "不支持",
        )
    val storage =
        listOf(
            "数据库" to Fmt.bytes(app.store.dbBytes()),
            "图片" to Fmt.bytes(app.media.sizeBytes()),
            "同步" to
                (sync.error?.let { "失败：$it" }
                    ?: if (sync.lastSync > 0) Fmt.full(sync.lastSync) else "未同步"),
        )
    val counts =
        listOf(
            "笔记" to notes.count { it.trashedAt == 0L },
            "回收站" to notes.count { it.trashedAt > 0 },
            "文件夹" to folders.size,
            "待办" to todos.size,
            "历史" to revisions.coerceAtLeast(0),
        )
    val build =
        listOf(
            "构建时间" to Fmt.full(BuildConfig.BUILD_TIME),
            "包名" to BuildConfig.APPLICATION_ID,
            "SDK" to
                "min ${ctx.applicationInfo.minSdkVersion}，target ${ctx.applicationInfo.targetSdkVersion}",
            "签名 SHA-256" to signature,
            "接口地址" to BuildConfig.API_BASE,
        )
    fun text() =
        (listOf(
                "== 喵记调试信息",
                "版本：${BuildConfig.VERSION_NAME}（${BuildConfig.VERSION_CODE}，${BuildConfig.BUILD_TYPE}）",
            ) +
                device.map { "${it.first}：${it.second}" } +
                storage.map { "${it.first}：${it.second}" } +
                counts.map { "${it.first}：${it.second}" } +
                listOf("", "== 构建") +
                build.map { "${it.first}：${it.second}" })
            .joinToString("\n")
    fun copy(label: String, v: String) {
        ctx.getSystemService(ClipboardManager::class.java)
            ?.setPrimaryClip(ClipData.newPlainText(label, v))
        nav.toast("已复制$label")
    }
    fun export() {
        scope.launch {
            runCatching {
                val f =
                    withContext(Dispatchers.IO) {
                        val dir =
                            File(ctx.cacheDir, "share").apply {
                                mkdirs()
                                listFiles()?.forEach { it.delete() }
                            }
                        File(
                                dir,
                                "喵记日志-${Fmt.stamp(System.currentTimeMillis()).replace(Regex("[ :]"), "-")}.zip",
                            )
                            .also { out ->
                                ZipOutputStream(out.outputStream()).use { z ->
                                    z.putNextEntry(ZipEntry("debug.txt"))
                                    z.write(text().toByteArray())
                                    z.closeEntry()
                                    z.putNextEntry(ZipEntry("run.log"))
                                    z.write(app.runLog().toByteArray())
                                    z.closeEntry()
                                    z.putNextEntry(ZipEntry("crash.txt"))
                                    z.write(app.crashLog().toByteArray())
                                    z.closeEntry()
                                }
                            }
                    }
                val uri = FileProvider.getUriForFile(ctx, ctx.packageName + ".files", f)
                ctx.startActivity(
                    Intent.createChooser(
                        Intent(Intent.ACTION_SEND)
                            .setType("application/zip")
                            .putExtra(Intent.EXTRA_STREAM, uri)
                            .addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION),
                        "导出日志",
                    )
                )
            }
                .onFailure { nav.toast("导出失败：${it.message ?: "未知原因"}") }
        }
    }
    val crashes = remember { app.crashLog().split("==== ").count { it.isNotBlank() } }
    val scheme = MaterialTheme.colorScheme

    PageScaffold("开发者选项") {
        // 版本主区：版本号、构建类型与一个主操作
        Column(
            Modifier.padding(horizontal = Space.l)
                .fillMaxWidth()
                .clip(RoundedCornerShape(Radius.xxl))
                .background(scheme.surfaceContainerHigh)
                .padding(Space.xl)
                .rise(0)
        ) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Text(
                    "版本",
                    style = MaterialTheme.typography.titleMedium,
                    color = scheme.onSurfaceVariant,
                    modifier = Modifier.weight(1f),
                )
                com.tomato.miaoji.ui.kit.Tag(BuildConfig.BUILD_TYPE, tint = scheme.primary)
            }
            Row(verticalAlignment = Alignment.Bottom) {
                Text(
                    BuildConfig.VERSION_NAME,
                    style = MaterialTheme.typography.displayMedium,
                    color = scheme.onSurface,
                )
                Text(
                    "  ${BuildConfig.VERSION_CODE}",
                    style = MaterialTheme.typography.titleLarge,
                    color = scheme.outline,
                    modifier = Modifier.padding(bottom = Space.s),
                )
            }
            Spacer(Modifier.size(Space.l))
            Row(horizontalArrangement = Arrangement.spacedBy(Space.m)) {
                androidx.compose.material3.Button(
                    onClick = tapped { export() },
                    modifier = Modifier.weight(1f).heightIn(min = Dim.touch + Space.xs),
                ) {
                    Icon(Icons.Rounded.IosShare, null, modifier = Modifier.size(Dim.iconS))
                    Spacer(Modifier.width(Space.s))
                    Text("导出日志")
                }
                androidx.compose.material3.FilledTonalButton(
                    onClick = tapped { copy("调试信息", text()) },
                    modifier = Modifier.weight(1f).heightIn(min = Dim.touch + Space.xs),
                ) {
                    Icon(Icons.Rounded.ContentCopy, null, modifier = Modifier.size(Dim.iconS))
                    Spacer(Modifier.width(Space.s))
                    Text("复制信息")
                }
            }
        }

        SectionLabel("数据")
        Group {
            storage.forEach { (k, v) -> InfoRow(k, v) { copy(k, v) } }
            SwitchRow(
                "插入测试文章",
                settings.testContent,
                modifier = Modifier.testTag("test_content_switch"),
                titleColor = MaterialTheme.colorScheme.onSurfaceVariant,
            ) { on ->
                if (on) askTest = true else app.prefs.update { it.copy(testContent = false) }
            }
        }
        if (askTest)
            ConfirmDialog(
                "插入测试文章",
                "该功能仅开发者测试使用，开启后已有数据将全部删除，更替为测试内容！",
                "开启",
                danger = true,
                onDismiss = { askTest = false },
            ) {
                askTest = false
                scope.launch {
                    runCatching { TestContent.install(ctx, app.store, app.media) }
                        .onSuccess { app.prefs.update { it.copy(testContent = true) } }
                        .onFailure { nav.toast("替换失败：${it.message ?: "未知原因"}") }
                }
            }

        SectionLabel("日志")
        Group {
            ListRow("运行日志", Icons.Rounded.Receipt, value = Fmt.bytes(app.logFile.length())) {
                nav.go(Route.Logs(crash = false))
            }
            ListRow(
                "崩溃记录",
                Icons.Rounded.BugReport,
                value = if (crashes > 0) "$crashes 条" else "无",
            ) {
                nav.go(Route.Logs(crash = true))
            }
        }

        SectionLabel("设备")
        Group { device.forEach { (k, v) -> InfoRow(k, v) { copy(k, v) } } }

        SectionLabel("构建")
        Group { build.forEach { (k, v) -> InfoRow(k, v) { copy(k, v) } } }
    }
}

// 键值行：键在左、值在右，点按复制值
@Composable
private fun InfoRow(k: String, v: String, onCopy: () -> Unit) {
    val scheme = MaterialTheme.colorScheme
    val buzz = com.tomato.miaoji.ui.kit.rememberBuzz()
    val mono = v.contains(':') && v.length > 30
    // 与 ListRow 同一套分段卡片底色，组内各行连成一张卡
    val segment =
        if (com.tomato.miaoji.ui.kit.LocalInGroup.current)
            Modifier.clip(RoundedCornerShape(Radius.xs))
                .background(com.tomato.miaoji.ui.kit.segmentColor())
        else Modifier.padding(horizontal = Space.xs).clip(RoundedCornerShape(Radius.lx))
    Row(
        Modifier.fillMaxWidth()
            .then(segment)
            .clickable(onClickLabel = "复制$k") {
                buzz(com.tomato.miaoji.ui.kit.Buzz.Confirm)
                onCopy()
            }
            .heightIn(min = Dim.row)
            .padding(horizontal = Space.l, vertical = Space.m),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Text(
            k,
            style = MaterialTheme.typography.bodyLarge,
            color = scheme.onSurfaceVariant,
            modifier = Modifier.widthIn(min = 72.dp, max = 120.dp).padding(end = Space.m),
        )
        Text(
            v,
            style =
                MaterialTheme.typography.bodyLarge.copy(
                    fontFamily = if (mono) FontFamily.Monospace else FontFamily.Default
                ),
            color = scheme.onSurface,
            textAlign = androidx.compose.ui.text.style.TextAlign.End,
            modifier = Modifier.weight(1f),
        )
    }
}
