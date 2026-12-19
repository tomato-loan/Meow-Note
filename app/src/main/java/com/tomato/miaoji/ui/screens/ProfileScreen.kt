package com.tomato.miaoji.ui.screens

import android.graphics.BitmapFactory
import android.graphics.ImageDecoder
import android.os.Build
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.PickVisualMediaRequest
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.Logout
import androidx.compose.material.icons.rounded.Badge
import androidx.compose.material.icons.rounded.CameraAlt
import androidx.compose.material.icons.rounded.Edit
import androidx.compose.material.icons.rounded.Email
import androidx.compose.material.icons.rounded.Link
import androidx.compose.material.icons.rounded.NoAccounts
import androidx.compose.material.icons.rounded.Password
import androidx.compose.material.icons.rounded.Sync
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.input.PasswordVisualTransformation
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import com.tomato.miaoji.MiaojiApp
import com.tomato.miaoji.data.ApiException
import com.tomato.miaoji.data.Blocks
import com.tomato.miaoji.ui.LocalNav
import com.tomato.miaoji.ui.kit.Avatar
import com.tomato.miaoji.ui.kit.BusyBlock
import com.tomato.miaoji.ui.kit.Fmt
import com.tomato.miaoji.ui.kit.Group
import com.tomato.miaoji.ui.kit.InputDialog
import com.tomato.miaoji.ui.kit.ListRow
import com.tomato.miaoji.ui.kit.MiaoDialog
import com.tomato.miaoji.ui.kit.PageScaffold
import com.tomato.miaoji.ui.kit.SectionLabel
import com.tomato.miaoji.ui.theme.Space
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

@Composable
fun ProfileScreen() {
    val app = MiaojiApp.instance
    val nav = LocalNav.current
    val ctx = LocalContext.current
    val scope = rememberCoroutineScope()
    val user by app.account.user.collectAsState()
    val avatar by app.account.avatar.collectAsState()
    val sync by app.sync.state.collectAsState()
    val notes by app.store.notes.collectAsState()
    val todos by app.store.todos.collectAsState()
    val shares by app.shares.links.collectAsState()
    var editName by remember { mutableStateOf(false) }
    var editBio by remember { mutableStateOf(false) }
    var changePw by remember { mutableStateOf(false) }
    var logout by remember { mutableStateOf(false) }
    var deleteAcc by remember { mutableStateOf(false) }
    var uploading by remember { mutableStateOf(false) }

    val u = user
    LaunchedEffect(u) { if (u == null) nav.back() }
    if (u == null) return

    val live = remember(notes) { notes.filter { it.trashedAt == 0L } }
    val words = remember(live) { live.sumOf { Blocks.wordCount(it) } }

    fun call(ok: String? = null, block: suspend () -> Unit) {
        scope.launch {
            try {
                block()
                ok?.let { nav.toast(it) }
            } catch (e: ApiException) {
                nav.toast(e.message ?: "操作失败")
            }
        }
    }

    val pick =
        rememberLauncherForActivityResult(ActivityResultContracts.PickVisualMedia()) { uri ->
            if (uri != null) {
                uploading = true
                scope.launch {
                    try {
                        val bmp =
                            withContext(Dispatchers.IO) {
                                if (Build.VERSION.SDK_INT >= 28)
                                    ImageDecoder.decodeBitmap(
                                        ImageDecoder.createSource(ctx.contentResolver, uri)
                                    ) { d, info, _ ->
                                        val side = maxOf(info.size.width, info.size.height)
                                        if (side > 1200) d.setTargetSampleSize(side / 1200)
                                        d.allocator = ImageDecoder.ALLOCATOR_SOFTWARE
                                    }
                                else
                                    ctx.contentResolver.openInputStream(uri)?.use {
                                        BitmapFactory.decodeStream(
                                            it,
                                            null,
                                            BitmapFactory.Options().apply { inSampleSize = 2 },
                                        )
                                    }
                            } ?: throw ApiException("bad_image", "图片无法读取")
                        app.account.uploadAvatar(bmp)
                        nav.toast("头像已更新")
                    } catch (e: ApiException) {
                        nav.toast(e.message ?: "上传失败")
                    } catch (e: Exception) {
                        nav.toast("图片无法读取，请换一张")
                    }
                    uploading = false
                }
            }
        }

    PageScaffold("个人中心") {
        Column(
            Modifier.fillMaxWidth().padding(horizontal = Space.page),
            horizontalAlignment = Alignment.CenterHorizontally,
        ) {
            Box(contentAlignment = Alignment.Center) {
                Avatar(
                    avatar,
                    u.nickname,
                    136.dp,
                    onClick = {
                        if (!uploading)
                            pick.launch(
                                PickVisualMediaRequest(
                                    ActivityResultContracts.PickVisualMedia.ImageOnly
                                )
                            )
                    },
                )
                if (uploading) BusyBlock()
            }
            Box(
                Modifier.padding(top = Space.s)
                    .size(36.dp)
                    .clip(CircleShape)
                    .background(MaterialTheme.colorScheme.secondaryContainer)
                    .clickable {
                        pick.launch(
                            PickVisualMediaRequest(
                                ActivityResultContracts.PickVisualMedia.ImageOnly
                            )
                        )
                    },
                contentAlignment = Alignment.Center,
            ) {
                Icon(
                    Icons.Rounded.CameraAlt,
                    "更换头像",
                    tint = MaterialTheme.colorScheme.onSecondaryContainer,
                    modifier = Modifier.size(18.dp),
                )
            }
            Spacer(Modifier.size(Space.m))
            Text(
                u.nickname,
                style = MaterialTheme.typography.headlineMedium,
                textAlign = TextAlign.Center,
            )
            Text(
                u.bio.ifBlank { "还没有签名" },
                style = MaterialTheme.typography.bodyLarge,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                textAlign = TextAlign.Center,
                modifier = Modifier.padding(top = Space.xs),
            )
            Spacer(Modifier.size(Space.xxl))
            Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(Space.m)) {
                Stat("${live.size}", "笔记", Modifier.weight(1f))
                Stat(
                    if (words >= 10000) "%.1f 万".format(words / 10000.0) else "$words",
                    "字",
                    Modifier.weight(1f),
                )
                Stat("${todos.count { it.done }}", "完成待办", Modifier.weight(1f))
            }
        }

        SectionLabel("资料")
        Group {
            ListRow("昵称", Icons.Rounded.Badge, value = u.nickname) { editName = true }
            ListRow("个性签名", Icons.Rounded.Edit, value = u.bio.ifBlank { "未填写" }) { editBio = true }
            ListRow("邮箱", Icons.Rounded.Email, value = u.email)
        }
        SectionLabel("分享")
        Group {
            ListRow(
                "我的分享",
                Icons.Rounded.Link,
                value = shares.size.takeIf { it > 0 }?.toString(),
                modifier = Modifier.testTag("profile_shares_row"),
            ) {
                nav.go(com.tomato.miaoji.ui.Route.Shares)
            }
        }
        SectionLabel("同步")
        Group {
            ListRow(
                if (sync.running) "正在同步" else "立即同步",
                Icons.Rounded.Sync,
                value =
                    when {
                        sync.error != null -> sync.error
                        sync.lastSync > 0 -> Fmt.relative(sync.lastSync)
                        else -> "尚未同步"
                    },
                enabled = !sync.running,
            ) {
                app.sync.now()
            }
        }
        SectionLabel("账号")
        Group {
            ListRow("修改密码", Icons.Rounded.Password) { changePw = true }
            ListRow("退出登录", Icons.AutoMirrored.Rounded.Logout) { logout = true }
            ListRow("注销账号", Icons.Rounded.NoAccounts, danger = true) { deleteAcc = true }
        }
        Text(
            "注册于 ${Fmt.full(u.created * 1000)}",
            style = MaterialTheme.typography.bodyMedium,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
            modifier = Modifier.padding(horizontal = Space.content, vertical = Space.l),
        )
    }

    if (editName)
        InputDialog("修改昵称", u.nickname, "昵称", onDismiss = { editName = false }) { v ->
            call("昵称已更新") { app.account.updateProfile(v, u.bio) }
        }
    if (editBio)
        InputDialog("个性签名", u.bio, "签名", maxLength = 60, onDismiss = { editBio = false }) { v ->
            call("签名已更新") { app.account.updateProfile(u.nickname, v) }
        }
    if (changePw)
        PasswordDialog(onDismiss = { changePw = false }) { old, new ->
            call("密码已修改") { app.account.changePassword(old, new) }
        }
    if (logout) {
        MiaoDialog(
            onDismiss = { logout = false },
            title = "退出登录",
            confirm = "保留并退出",
            dismiss = "清除并退出",
            dismissDanger = true,
            onDismissButton = {
                call("已退出并清除本机数据") {
                    app.account.logout()
                    app.store.wipe()
                }
            },
            onConfirm = { call("已退出登录") { app.account.logout() } },
        ) {
            Text("清除将删除本机的笔记、待办和历史版本，云端数据不受影响。")
        }
    }
    if (deleteAcc) {
        var pw by remember { mutableStateOf("") }
        MiaoDialog(
            onDismiss = { deleteAcc = false },
            title = "注销账号",
            danger = true,
            confirm = "永久注销",
            check = { if (pw.isEmpty()) "请输入当前密码" else null },
            onConfirm = { call("账号已注销") { app.account.deleteAccount(pw) } },
        ) {
            Text("云端的笔记、待办和头像将被永久删除，本机数据保留。输入密码以确认。")
            Spacer(Modifier.size(Space.l))
            OutlinedTextField(
                pw,
                { pw = it.take(64) },
                label = { Text("密码") },
                singleLine = true,
                visualTransformation = PasswordVisualTransformation(),
                shape = MaterialTheme.shapes.large,
                modifier = Modifier.fillMaxWidth(),
            )
        }
    }
}

@Composable
private fun Stat(value: String, label: String, modifier: Modifier) {
    Column(
        modifier
            .clip(MaterialTheme.shapes.extraLarge)
            .background(MaterialTheme.colorScheme.surfaceContainerLow)
            .padding(vertical = Space.l),
        horizontalAlignment = Alignment.CenterHorizontally,
    ) {
        Text(
            value,
            style = MaterialTheme.typography.headlineSmall,
            color = MaterialTheme.colorScheme.primary,
            maxLines = 1,
        )
        Text(
            label,
            style = MaterialTheme.typography.bodyMedium,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
        )
    }
}

@Composable
private fun PasswordDialog(onDismiss: () -> Unit, onConfirm: (String, String) -> Unit) {
    var old by remember { mutableStateOf("") }
    var new by remember { mutableStateOf("") }
    val problem = if (new.isEmpty()) null else pwProblem(new)
    MiaoDialog(
        onDismiss = onDismiss,
        title = "修改密码",
        confirm = "修改",
        check = {
            when {
                old.isEmpty() -> "请输入当前密码"
                new.isEmpty() -> "请输入新密码"
                else -> problem
            }
        },
        onConfirm = { onConfirm(old, new) },
    ) {
        Column(verticalArrangement = Arrangement.spacedBy(Space.m)) {
            OutlinedTextField(
                old,
                { old = it.take(64) },
                label = { Text("当前密码") },
                singleLine = true,
                visualTransformation = PasswordVisualTransformation(),
                shape = MaterialTheme.shapes.large,
                modifier = Modifier.fillMaxWidth(),
            )
            OutlinedTextField(
                new,
                { new = it.take(64) },
                label = { Text("新密码") },
                singleLine = true,
                visualTransformation = PasswordVisualTransformation(),
                isError = problem != null,
                shape = MaterialTheme.shapes.large,
                modifier = Modifier.fillMaxWidth(),
            )
        }
    }
}
