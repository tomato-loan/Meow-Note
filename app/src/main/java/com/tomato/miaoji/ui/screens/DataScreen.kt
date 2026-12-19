package com.tomato.miaoji.ui.screens

import android.content.pm.PackageManager
import android.net.Uri
import android.os.Build
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Backup
import androidx.compose.material.icons.rounded.Cloud
import androidx.compose.material.icons.rounded.CloudDownload
import androidx.compose.material.icons.rounded.CloudUpload
import androidx.compose.material.icons.rounded.Description
import androidx.compose.material.icons.rounded.DriveFolderUpload
import androidx.compose.material.icons.rounded.EnhancedEncryption
import androidx.compose.material.icons.rounded.Lock
import androidx.compose.material.icons.rounded.Restore
import androidx.compose.material.icons.rounded.Settings
import androidx.compose.material.icons.rounded.Warning
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.input.PasswordVisualTransformation
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.core.content.ContextCompat
import com.tomato.miaoji.MiaojiApp
import com.tomato.miaoji.data.Backup
import com.tomato.miaoji.data.DavException
import com.tomato.miaoji.data.DavFile
import com.tomato.miaoji.data.Importer
import com.tomato.miaoji.data.WebDav
import com.tomato.miaoji.data.WrongPasswordException
import com.tomato.miaoji.ui.LocalNav
import com.tomato.miaoji.ui.kit.Busy
import com.tomato.miaoji.ui.kit.Fmt
import com.tomato.miaoji.ui.kit.Group
import com.tomato.miaoji.ui.kit.ListRow
import com.tomato.miaoji.ui.kit.MiaoDialog
import com.tomato.miaoji.ui.kit.MiaoSheet
import com.tomato.miaoji.ui.kit.PageScaffold
import com.tomato.miaoji.ui.kit.SectionLabel
import com.tomato.miaoji.ui.kit.rememberSheetState
import com.tomato.miaoji.ui.theme.Radius
import com.tomato.miaoji.ui.theme.Space
import java.io.File
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

private const val LOCAL_NETWORK = "android.permission.ACCESS_LOCAL_NETWORK"

private fun isLocalHost(h: String): Boolean =
    h.endsWith(".local") ||
        Regex("""^(10\.|192\.168\.|169\.254\.|172\.(1[6-9]|2\d|3[01])\.)""").containsMatchIn(h)

private fun friendly(e: Throwable): String =
    when (e) {
        is WrongPasswordException,
        is DavException,
        is Backup.NeedPassword -> e.message ?: "操作失败"
        is java.net.UnknownHostException -> "找不到服务器，请检查地址和网络"
        is java.net.SocketTimeoutException,
        is java.net.ConnectException -> "连接服务器超时，请检查地址、端口和网络"
        is javax.net.ssl.SSLException -> "安全连接失败，请确认服务器证书有效"
        else -> e.message ?: "操作失败，请稍后再试"
    }

// 数据与备份：本地备份（可加密）、WebDAV 云备份、导入 Markdown / Obsidian
@Composable
fun DataScreen() {
    val app = MiaojiApp.instance
    val nav = LocalNav.current
    val ctx = LocalContext.current
    val scope = rememberCoroutineScope()
    val scheme = MaterialTheme.colorScheme
    var busy by remember { mutableStateOf<String?>(null) }
    var askExportPw by remember { mutableStateOf(false) }
    var exportPw by remember { mutableStateOf<CharArray?>(null) }
    var restoreUri by remember { mutableStateOf<Uri?>(null) }
    var restoreNeedsPw by remember { mutableStateOf(false) }
    var davConfig by remember { mutableStateOf(false) }
    var davFiles by remember { mutableStateOf<List<DavFile>?>(null) }
    var davRestore by remember { mutableStateOf<DavFile?>(null) }
    var davPw by remember { mutableStateOf<DavFile?>(null) }
    var dav by remember { mutableStateOf(app.prefs.webdav) }
    var lastDav by rememberSaveable { mutableStateOf(app.prefs.lastDavBackup) }

    fun task(label: String, block: suspend () -> String) {
        if (busy != null) return
        busy = label
        scope.launch {
            val msg = runCatching {
                block()
            }
                .getOrElse {
                    app.log("$label 失败：${it.javaClass.simpleName} ${it.message}")
                    "$label 失败：${friendly(it)}"
                }
            busy = null
            nav.toast(msg)
        }
    }

    val exporter =
        rememberLauncherForActivityResult(
            ActivityResultContracts.CreateDocument("application/octet-stream")
        ) { uri ->
            val pw = exportPw
            exportPw = null
            if (uri != null)
                task(if (pw != null) "加密备份" else "导出备份") {
                    val n = Backup.export(ctx, uri, app.store, app.media, pw)
                    pw?.fill(' ')
                    if (pw != null) "已加密导出 $n 条笔记，请牢记密码" else "已导出 $n 条笔记"
                }
        }
    val restorer =
        rememberLauncherForActivityResult(ActivityResultContracts.OpenDocument()) { uri ->
            if (uri != null)
                scope.launch {
                    restoreUri = uri
                    restoreNeedsPw =
                        runCatching { Backup.isEncrypted(ctx, uri) }.getOrDefault(false)
                }
        }
    val folderPicker =
        rememberLauncherForActivityResult(ActivityResultContracts.OpenDocumentTree()) { uri ->
            if (uri != null)
                task("导入") {
                    val r = Importer(ctx, app.store, app.media).fromTree(uri)
                    "已导入 ${r.notes} 条笔记、${r.images} 张图片" +
                        (if (r.folders > 0) "，新建 ${r.folders} 个文件夹" else "") +
                        (if (r.skipped > 0) "，跳过 ${r.skipped} 个重复或无法读取的文件" else "")
                }
        }
    val filePicker =
        rememberLauncherForActivityResult(ActivityResultContracts.OpenMultipleDocuments()) { uris ->
            if (uris.isNotEmpty())
                task("导入") {
                    val r = Importer(ctx, app.store, app.media).fromFiles(uris)
                    "已导入 ${r.notes} 条笔记" + (if (r.skipped > 0) "，跳过 ${r.skipped} 个" else "")
                }
        }

    fun client() = WebDav(dav.first, dav.second, dav.third)

    fun connectAndSave(cfg: Triple<String, String, String>) =
        task("连接 WebDAV") {
            WebDav(cfg.first, cfg.second, cfg.third).connect()
            app.prefs.webdav = cfg
            dav = cfg
            "连接成功，已保存设置"
        }
    var pendingDav by remember { mutableStateOf<Triple<String, String, String>?>(null) }
    val localNet =
        rememberLauncherForActivityResult(ActivityResultContracts.RequestPermission()) { ok ->
            pendingDav?.let { cfg ->
                if (ok) connectAndSave(cfg)
                else nav.toast("未允许访问局域网设备，无法连接局域网内的 WebDAV。可在系统设置中开启后重试")
            }
            pendingDav = null
        }

    PageScaffold("数据与备份") {
        busy?.let { b ->
            Row(
                Modifier.padding(horizontal = Space.page, vertical = Space.s),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Busy()
                Spacer(Modifier.width(Space.m))
                Text(
                    "正在$b，请勿退出",
                    style = MaterialTheme.typography.bodyLarge,
                    color = scheme.primary,
                )
            }
        }
        SectionLabel("本机备份")
        Group {
            ListRow("导出备份", Icons.Rounded.Backup, enabled = busy == null) {
                exportPw = null
                exporter.launch(Backup.fileName())
            }
            ListRow("导出加密备份", Icons.Rounded.EnhancedEncryption, enabled = busy == null) {
                askExportPw = true
            }
            ListRow("从备份恢复", Icons.Rounded.Restore, enabled = busy == null) {
                restorer.launch(arrayOf("*/*"))
            }
        }

        SectionLabel("WebDAV 云备份")
        Group {
            ListRow("服务器", Icons.Rounded.Settings, value = dav.first.ifBlank { "未配置" }) {
                davConfig = true
            }
            if (dav.first.isNotBlank()) {
                ListRow(
                    "立即备份",
                    Icons.Rounded.CloudUpload,
                    value = if (lastDav > 0) Fmt.relative(lastDav) else null,
                    enabled = busy == null,
                ) {
                    task("备份到 WebDAV") {
                        val c = client()
                        c.connect()
                        val f = File(ctx.cacheDir, Backup.fileName())
                        try {
                            val n =
                                withContext(Dispatchers.IO) {
                                    f.outputStream().use { Backup.write(it, app.store, app.media) }
                                }
                            c.upload(f.name, f)
                            app.prefs.lastDavBackup = System.currentTimeMillis()
                            lastDav = app.prefs.lastDavBackup
                            app.log("WebDAV 备份 ${f.name}，${Fmt.bytes(f.length())}")
                            "已备份 $n 条笔记到 WebDAV"
                        } finally {
                            f.delete()
                        }
                    }
                }
                ListRow("从云端恢复", Icons.Rounded.CloudDownload, enabled = busy == null) {
                    task("读取 WebDAV") {
                        val list = client().list()
                        davFiles = list
                        if (list.isEmpty()) "WebDAV 目录中还没有喵记备份" else "找到 ${list.size} 个备份"
                    }
                }
            }
        }
        if (dav.first.startsWith("http://"))
            Row(
                Modifier.padding(horizontal = Space.page + Space.xs, vertical = Space.s),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Icon(
                    Icons.Rounded.Warning,
                    null,
                    tint = scheme.error,
                    modifier = Modifier.size(18.dp),
                )
                Spacer(Modifier.width(Space.s))
                Text(
                    "当前地址未加密，仅建议在局域网使用",
                    style = MaterialTheme.typography.bodyMedium,
                    color = scheme.error,
                )
            }

        SectionLabel("导入")
        Group {
            ListRow(
                "导入文件夹",
                Icons.Rounded.DriveFolderUpload,
                value = "Obsidian",
                enabled = busy == null,
            ) {
                folderPicker.launch(null)
            }
            ListRow("导入文件", Icons.Rounded.Description, value = "Markdown", enabled = busy == null) {
                filePicker.launch(arrayOf("text/*", "application/octet-stream"))
            }
        }
    }

    if (askExportPw)
        PasswordDialog(
            "设置备份密码",
            "密码不会保存，遗忘后备份无法恢复。",
            confirm = "导出",
            confirmTwice = true,
            onDismiss = { askExportPw = false },
        ) { pw ->
            exportPw = pw
            exporter.launch(Backup.fileName(encrypted = true))
        }
    restoreUri?.let { uri ->
        if (restoreNeedsPw)
            PasswordDialog(
                "输入备份密码",
                "这是加密备份，输入导出时设置的密码。",
                confirm = "恢复",
                onDismiss = { restoreUri = null },
            ) { pw ->
                restoreUri = null
                task("恢复") {
                    val n = Backup.import(ctx, uri, app.store, app.media, pw)
                    pw.fill(' ')
                    "已恢复 $n 条笔记"
                }
            }
        else
            com.tomato.miaoji.ui.kit.ConfirmDialog(
                "从备份恢复",
                "备份中的笔记会合并到本机，同一条笔记以备份为准。",
                "恢复",
                onDismiss = { restoreUri = null },
            ) {
                task("恢复") { "已恢复 ${Backup.import(ctx, uri, app.store, app.media)} 条笔记" }
            }
    }
    if (davConfig)
        DavDialog(dav, onDismiss = { davConfig = false }) { cfg ->
            // Android 17 起访问局域网地址需要运行时权限
            val host = runCatching { java.net.URI(cfg.first).host }.getOrNull().orEmpty()
            if (
                Build.VERSION.SDK_INT >= 37 &&
                    isLocalHost(host) &&
                    ContextCompat.checkSelfPermission(ctx, LOCAL_NETWORK) !=
                        PackageManager.PERMISSION_GRANTED
            ) {
                pendingDav = cfg
                localNet.launch(LOCAL_NETWORK)
            } else connectAndSave(cfg)
        }
    davFiles
        ?.takeIf { it.isNotEmpty() }
        ?.let { files ->
            val st = rememberSheetState { davFiles = null }
            MiaoSheet(st) {
                Text(
                    "选择要恢复的备份",
                    style = MaterialTheme.typography.titleLarge,
                    modifier = Modifier.padding(horizontal = Space.page, vertical = Space.s),
                )
                Column(
                    Modifier.fillMaxWidth()
                        .verticalScroll(rememberScrollState())
                        .padding(bottom = Space.l)
                ) {
                    files.take(30).forEach { f ->
                        Row(
                            Modifier.fillMaxWidth()
                                .clickable {
                                    st.close {
                                        if (f.name.endsWith(".mjenc")) davPw = f else davRestore = f
                                    }
                                }
                                .heightIn(min = 64.dp)
                                .padding(horizontal = Space.page),
                            verticalAlignment = Alignment.CenterVertically,
                        ) {
                            Icon(
                                if (f.name.endsWith(".mjenc")) Icons.Rounded.Lock
                                else Icons.Rounded.Cloud,
                                null,
                                tint = scheme.primary,
                            )
                            Spacer(Modifier.width(Space.l))
                            Column(Modifier.weight(1f)) {
                                Text(
                                    f.name,
                                    style = MaterialTheme.typography.bodyLarge,
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis,
                                )
                                Text(
                                    Fmt.bytes(f.size),
                                    style = MaterialTheme.typography.bodyMedium,
                                    color = scheme.onSurfaceVariant,
                                )
                            }
                        }
                    }
                }
            }
        }
    fun davRestoreRun(f: DavFile, pw: CharArray?) =
        task("从 WebDAV 恢复") {
            val tmp = File(ctx.cacheDir, "dav-restore.bin")
            try {
                client().download(f.name, tmp)
                val n =
                    withContext(Dispatchers.IO) {
                        tmp.inputStream().use { Backup.read(it, app.store, app.media, pw) }
                    }
                pw?.fill(' ')
                "已从 ${f.name} 恢复 $n 条笔记"
            } finally {
                tmp.delete()
            }
        }
    davRestore?.let { f ->
        com.tomato.miaoji.ui.kit.ConfirmDialog(
            "从 WebDAV 恢复",
            "${f.name} 中的笔记会合并到本机，同一条笔记以备份为准。",
            "恢复",
            onDismiss = { davRestore = null },
        ) {
            davRestoreRun(f, null)
        }
    }
    davPw?.let { f ->
        PasswordDialog("输入备份密码", f.name, confirm = "恢复", onDismiss = { davPw = null }) { pw ->
            davRestoreRun(f, pw)
        }
    }
}

@Composable
private fun PasswordDialog(
    title: String,
    hint: String,
    confirm: String,
    confirmTwice: Boolean = false,
    onDismiss: () -> Unit,
    onOk: (CharArray) -> Unit,
) {
    var a by remember { mutableStateOf("") }
    var b by remember { mutableStateOf("") }
    val problem =
        when {
            a.isEmpty() -> null
            confirmTwice && a.length < 6 -> "密码至少 6 位"
            confirmTwice && b.isNotEmpty() && a != b -> "两次输入的密码不一致"
            else -> null
        }
    MiaoDialog(
        onDismiss,
        title,
        confirm = confirm,
        check = {
            problem
                ?: if (a.isEmpty()) "请输入密码" else if (confirmTwice && a != b) "两次输入的密码不一致" else null
        },
        onConfirm = { onOk(a.toCharArray()) },
    ) {
        Text(hint)
        Spacer(Modifier.size(Space.m))
        OutlinedTextField(
            a,
            { a = it.take(64) },
            label = { Text("密码") },
            singleLine = true,
            shape = RoundedCornerShape(Radius.l),
            visualTransformation = PasswordVisualTransformation(),
            keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Password),
            modifier = Modifier.fillMaxWidth(),
        )
        if (confirmTwice) {
            Spacer(Modifier.size(Space.s))
            OutlinedTextField(
                b,
                { b = it.take(64) },
                label = { Text("再次输入") },
                singleLine = true,
                shape = RoundedCornerShape(Radius.l),
                visualTransformation = PasswordVisualTransformation(),
                keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Password),
                modifier = Modifier.fillMaxWidth(),
            )
        }
    }
}

@Composable
private fun DavDialog(
    cur: Triple<String, String, String>,
    onDismiss: () -> Unit,
    onSave: (Triple<String, String, String>) -> Unit,
) {
    var url by remember { mutableStateOf(cur.first.ifBlank { "https://" }) }
    var user by remember { mutableStateOf(cur.second) }
    var pass by remember { mutableStateOf(cur.third) }
    val valid = Regex("""^https?://[^\s/]+.*""").matches(url.trim())
    MiaoDialog(
        onDismiss,
        "WebDAV 服务器",
        confirm = "测试并保存",
        check = {
            when {
                !valid -> "请填写以 http 或 https 开头的地址"
                user.isBlank() -> "请填写用户名"
                pass.isEmpty() -> "请填写密码"
                else -> null
            }
        },
        onConfirm = { onSave(Triple(url.trim(), user.trim(), pass)) },
    ) {
        OutlinedTextField(
            url,
            { url = it.trim().take(300) },
            label = { Text("地址") },
            placeholder = { Text("https://dav.jianguoyun.com/dav/喵记/") },
            singleLine = true,
            shape = RoundedCornerShape(Radius.l),
            keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Uri),
            modifier = Modifier.fillMaxWidth(),
        )
        Spacer(Modifier.size(Space.s))
        OutlinedTextField(
            user,
            { user = it.take(120) },
            label = { Text("用户名") },
            singleLine = true,
            shape = RoundedCornerShape(Radius.l),
            modifier = Modifier.fillMaxWidth(),
        )
        Spacer(Modifier.size(Space.s))
        OutlinedTextField(
            pass,
            { pass = it.take(200) },
            label = { Text("密码或应用专用密码") },
            singleLine = true,
            shape = RoundedCornerShape(Radius.l),
            visualTransformation = PasswordVisualTransformation(),
            keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Password),
            modifier = Modifier.fillMaxWidth(),
        )
    }
}
