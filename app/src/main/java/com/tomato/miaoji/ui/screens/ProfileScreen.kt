package com.tomato.miaoji.ui.screens

import com.tomato.miaoji.ui.kit.centeredDigits
import com.tomato.miaoji.ui.kit.valueSwap
import com.tomato.miaoji.ui.kit.popIn
import com.tomato.miaoji.ui.kit.spinWhile
import com.tomato.miaoji.ui.kit.iconPress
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
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBars
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.statusBars
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.layout.windowInsetsPadding
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.automirrored.rounded.ArrowBack
import androidx.compose.material.icons.rounded.Forum
import androidx.compose.material.icons.rounded.HideImage
import androidx.compose.material.icons.rounded.Notifications
import androidx.compose.material.icons.rounded.PhotoLibrary
import androidx.compose.material.icons.rounded.Wallpaper
import androidx.compose.material3.Surface
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import com.tomato.miaoji.ui.kit.pressScale
import com.tomato.miaoji.ui.theme.Dim
import com.tomato.miaoji.ui.screens.feed.pullUp
import androidx.compose.foundation.layout.Box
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
import com.tomato.miaoji.ui.kit.OutlinedTextField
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

    // 头图：选图后按 16:9 裁切上传；未设置时是主题色渐变
    var coverBusy by remember { mutableStateOf(false) }
    var coverLocal by remember { mutableStateOf<android.graphics.Bitmap?>(null) }
    var coverMenu by remember { mutableStateOf(false) }
    var stats by remember { mutableStateOf<com.tomato.miaoji.data.FeedProfile?>(null) }
    val unread by app.feed.unread.collectAsState()
    LaunchedEffect(u.id) {
        runCatching { stats = app.feed.user(u.id) }
        runCatching { app.feed.refreshUnread() }
    }
    val pickCover =
        rememberLauncherForActivityResult(ActivityResultContracts.PickVisualMedia()) { uri ->
            if (uri != null) {
                coverBusy = true
                scope.launch {
                    try {
                        val bmp = decodePicked(ctx, uri, 2400) ?: throw ApiException("bad_image", "图片无法读取")
                        val (ver, bytes) = app.account.uploadCover(bmp)
                        app.feed.putCover(u.id, ver, bytes)
                        coverLocal = BitmapFactory.decodeByteArray(bytes, 0, bytes.size)
                        nav.toast("头图已更新")
                    } catch (e: ApiException) {
                        nav.toast(e.message ?: "上传失败")
                    } catch (e: Exception) {
                        nav.toast("图片无法读取，请换一张")
                    }
                    coverBusy = false
                }
            }
        }
    fun chooseCover() {
        if (!coverBusy) pickCover.launch(PickVisualMediaRequest(ActivityResultContracts.PickVisualMedia.ImageOnly))
    }
    fun chooseAvatar() {
        if (!uploading) pick.launch(PickVisualMediaRequest(ActivityResultContracts.PickVisualMedia.ImageOnly))
    }

    val scroll = androidx.compose.foundation.rememberScrollState()
    val scheme = MaterialTheme.colorScheme
    Box(Modifier.fillMaxSize().background(com.tomato.miaoji.ui.kit.pageColor()).testTag("profile_screen")) {
        val geo = com.tomato.miaoji.ui.screens.feed.rememberHeroGeometry(Space.l + Space.m)
        val pos = { scroll.value.toFloat() }
        Column(
            Modifier.fillMaxSize()
                .verticalScroll(scroll)
                .windowInsetsPadding(WindowInsets.navigationBars)
                .padding(bottom = Space.x5),
            horizontalAlignment = Alignment.CenterHorizontally,
        ) {
            // 头图满宽铺到状态栏下，“更换头图”按钮在头图右下角；内容面板压住头图下沿
            com.tomato.miaoji.ui.screens.feed.HeroCover(
                u.id,
                u.coverVer,
                geo,
                pos,
                Modifier.clickable(onClick = com.tomato.miaoji.ui.kit.tapped { coverMenu = true })
                    .semantics { contentDescription = "头图，点按更换" }
                    .testTag("profile_cover"),
                local = coverLocal,
            ) {
                if (coverBusy)
                    Box(Modifier.fillMaxSize().background(Color.Black.copy(alpha = 0.3f)), contentAlignment = Alignment.Center) {
                        com.tomato.miaoji.ui.kit.BusyBlock()
                    }
                val coverSrc = remember { com.tomato.miaoji.ui.kit.HeldInteractionSource() }
                Surface(
                    onClick = com.tomato.miaoji.ui.kit.tapped { coverMenu = true },
                    shape = com.tomato.miaoji.ui.kit.pressPill(coverSrc),
                    interactionSource = coverSrc,
                    color = Color.Black.copy(alpha = 0.42f),
                    contentColor = Color.White,
                    modifier =
                        Modifier.align(Alignment.BottomEnd)
                            .padding(
                                end = Space.l,
                                // 让开下沿波浪的波谷，按钮整颗落在图上
                                bottom = Space.m + com.tomato.miaoji.ui.screens.feed.Hero.Wave * 2,
                            )
                            // 头图收起时跟着淡出，不压在状态栏图标上
                            .graphicsLayer { alpha = (1f - geo.cover(pos()) * 1.6f).coerceIn(0f, 1f) }
                            .testTag("profile_cover_button"),
                ) {
                    Row(Modifier.padding(horizontal = Space.m, vertical = Space.s), verticalAlignment = Alignment.CenterVertically) {
                        Icon(Icons.Rounded.Wallpaper, null, modifier = Modifier.size(18.dp))
                        Spacer(Modifier.width(Space.xs))
                        Text(if (u.coverVer > 0) "更换头图" else "设置头图", style = MaterialTheme.typography.labelLarge)
                    }
                    com.tomato.miaoji.ui.kit.Menu(
                        coverMenu,
                        onDismiss = { coverMenu = false },
                        entries =
                            buildList {
                                add(
                                    com.tomato.miaoji.ui.kit.MenuEntry("从相册选择", Icons.Rounded.PhotoLibrary) {
                                        coverMenu = false
                                        chooseCover()
                                    }
                                )
                                if (u.coverVer > 0)
                                    add(
                                        com.tomato.miaoji.ui.kit.MenuEntry("恢复默认", Icons.Rounded.HideImage, group = 1) {
                                            coverMenu = false
                                            call("已恢复默认头图") {
                                                app.account.removeCover()
                                                app.feed.dropCover(u.id)
                                                coverLocal = null
                                            }
                                        }
                                    )
                            },
                    )
                }
            }
            com.tomato.miaoji.ui.screens.feed.HeroSheet {
            Column(
                Modifier.align(Alignment.CenterHorizontally).widthIn(max = Space.readable).fillMaxWidth().padding(horizontal = Space.l)
            ) {
                // 头像嵌在头图下沿的凹口里（右下角是换头像的相机钮），往上滑时缩小飞进顶栏、凹口随之合拢
                Box(
                    Modifier.padding(start = Space.m)
                        .pullUp(com.tomato.miaoji.ui.screens.feed.Hero.Lift)
                        .testTag("profile_avatar")
                ) {
                    com.tomato.miaoji.ui.screens.feed.HeroAvatar(geo, pos) { inner ->
                        Avatar(avatar, u.nickname, inner, onClick = { chooseAvatar() })
                        if (uploading) BusyBlock()
                    }
                    val camSrc = remember { com.tomato.miaoji.ui.kit.HeldInteractionSource() }
                    Box(
                        Modifier.align(Alignment.BottomEnd)
                            .offset(x = 8.dp, y = 4.dp)
                            .graphicsLayer { alpha = 1f - geo.avatar(pos()) * 3f }
                            .pressScale(camSrc, 0.88f)
                            .size(Dim.touch)
                            .clip(CircleShape)
                            .clickable(camSrc, null) { chooseAvatar() },
                        contentAlignment = Alignment.Center,
                    ) {
                        Box(
                            Modifier.size(34.dp)
                                .clip(CircleShape)
                                .background(if (com.tomato.miaoji.ui.kit.LocalBackdrop.current) scheme.surfaceContainerHigh else com.tomato.miaoji.ui.kit.pageColor())
                                .padding(3.dp)
                                .clip(CircleShape)
                                .background(scheme.primary),
                            contentAlignment = Alignment.Center,
                        ) {
                            Icon(Icons.Rounded.CameraAlt, "更换头像", tint = scheme.onPrimary, modifier = Modifier.size(16.dp))
                        }
                    }
                }
                // 大号昵称与签名在头像下方左对齐；往上滑时昵称整块飞进顶栏变成标题，改名笔与签名随之淡出
                Column(Modifier.padding(start = Space.m, top = Space.m)) {
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        com.tomato.miaoji.ui.screens.feed.HeroName(
                            u.nickname,
                            geo,
                            pos,
                            Modifier.weight(1f, fill = false).clickable { editName = true },
                        )
                        com.tomato.miaoji.ui.kit.IconButton(
                            onClick = { editName = true },
                            modifier = Modifier.graphicsLayer { alpha = 1f - geo.name(pos()) * 2f },
                        ) {
                            Icon(Icons.Rounded.Edit, "修改昵称", tint = scheme.onSurfaceVariant, modifier = Modifier.size(18.dp))
                        }
                    }
                    Text(
                        u.bio.ifBlank { "点按写一句个性签名" },
                        style = MaterialTheme.typography.bodyMedium,
                        color = if (u.bio.isBlank()) scheme.outline else scheme.onSurfaceVariant,
                        maxLines = 3,
                        overflow = androidx.compose.ui.text.style.TextOverflow.Ellipsis,
                        modifier =
                            Modifier.graphicsLayer { alpha = 1f - geo.name(pos()) }
                                .clip(androidx.compose.foundation.shape.RoundedCornerShape(com.tomato.miaoji.ui.theme.Radius.s))
                                .clickable { editBio = true }
                                .padding(vertical = Space.xxs),
                    )
                }
                // 喵见数据：日记、关注、粉丝、获赞，点日记进主页、点关注或粉丝看名单
                val st = stats
                com.tomato.miaoji.ui.screens.feed.StatStrip(
                    listOf(
                        com.tomato.miaoji.ui.screens.feed.StatItem(st?.posts?.toString(), "喵见日记") { nav.go(com.tomato.miaoji.ui.Route.FeedUser(u.id)) },
                        com.tomato.miaoji.ui.screens.feed.StatItem(st?.followingCount?.toString(), "关注") { nav.go(com.tomato.miaoji.ui.Route.FeedPeople(u.id, false)) },
                        com.tomato.miaoji.ui.screens.feed.StatItem(st?.followers?.toString(), "粉丝") { nav.go(com.tomato.miaoji.ui.Route.FeedPeople(u.id, true)) },
                        com.tomato.miaoji.ui.screens.feed.StatItem(st?.likes?.toString(), "获赞"),
                    ),
                    Modifier.padding(top = Space.l),
                )
                // 快捷入口：2×2 连体网格（M3 Expressive），外侧大圆角、相邻处小圆角，按下的那块圆角收紧
                Column(Modifier.fillMaxWidth().padding(top = Space.l), verticalArrangement = Arrangement.spacedBy(TileGap)) {
                    Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(TileGap)) {
                        ProfileTile(Icons.Rounded.Forum, "我的主页", "日记与收藏", scheme.primaryContainer, scheme.onPrimaryContainer, Modifier.weight(1f).testTag("profile_feed_home"), corners = TileCorners(tl = true)) {
                            nav.go(com.tomato.miaoji.ui.Route.FeedUser(u.id))
                        }
                        ProfileTile(
                            Icons.Rounded.Notifications,
                            "消息",
                            if (unread > 0) "$unread 条未读" else "没有新消息",
                            scheme.tertiaryContainer,
                            scheme.onTertiaryContainer,
                            Modifier.weight(1f),
                            badge = unread,
                            corners = TileCorners(tr = true),
                        ) {
                            nav.go(com.tomato.miaoji.ui.Route.FeedNotices)
                        }
                    }
                    Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(TileGap)) {
                        ProfileTile(Icons.Rounded.Link, "我的分享", if (shares.isEmpty()) "分享页与直链" else "${shares.size} 个链接", scheme.secondaryContainer, scheme.onSecondaryContainer, Modifier.weight(1f).testTag("profile_shares_row"), corners = TileCorners(bl = true)) {
                            nav.go(com.tomato.miaoji.ui.Route.Shares)
                        }
                        var syncKick by remember { mutableStateOf(0) }
                        ProfileTile(
                            Icons.Rounded.Sync,
                            if (sync.running) "正在同步" else "云同步",
                            when {
                                sync.error != null -> sync.error!!
                                sync.lastSync > 0 -> Fmt.relative(sync.lastSync)
                                else -> "尚未同步"
                            },
                            scheme.surfaceContainerHigh,
                            scheme.onSurface,
                            Modifier.weight(1f),
                            spinning = sync.running,
                            kick = syncKick,
                            corners = TileCorners(br = true),
                        ) {
                            syncKick++
                            if (!sync.running) app.sync.now()
                        }
                    }
                }
                // 本机写作数据
                com.tomato.miaoji.ui.screens.feed.StatStrip(
                    listOf(
                        com.tomato.miaoji.ui.screens.feed.StatItem("${live.size}", "笔记"),
                        com.tomato.miaoji.ui.screens.feed.StatItem(if (words >= 10000) "%.1f 万".format(words / 10000.0) else "$words", "字"),
                        com.tomato.miaoji.ui.screens.feed.StatItem("${todos.count { it.done }}", "完成待办"),
                    ),
                    Modifier.padding(top = Space.l),
                )
            }
            }

            Column(Modifier.widthIn(max = Space.readable).fillMaxWidth()) {
                SectionLabel("资料")
                Group {
                    ListRow("昵称", Icons.Rounded.Badge, value = u.nickname) { editName = true }
                    ListRow("个性签名", Icons.Rounded.Edit, value = u.bio.ifBlank { "未填写" }) { editBio = true }
                    ListRow("邮箱", Icons.Rounded.Email, value = u.email)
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
        }

        // 顶栏：平时透明、只有返回键；头像飞进来后由小头像接手，昵称滑入
        com.tomato.miaoji.ui.screens.feed.HeroBar(
            geo,
            pos,
            u.nickname,
            onBack = { nav.back() },
            mini = { Avatar(avatar, u.nickname, com.tomato.miaoji.ui.screens.feed.Hero.Mini) },
            cover = { m -> com.tomato.miaoji.ui.screens.feed.CoverBanner(u.id, u.coverVer, m, coverLocal) },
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
private fun ProfileStat(n: Int?, label: String, modifier: Modifier, onClick: (() -> Unit)?) {
    Column(
        modifier
            .clip(androidx.compose.foundation.shape.RoundedCornerShape(com.tomato.miaoji.ui.theme.Radius.l))
            .then(if (onClick != null) Modifier.clickable(onClick = com.tomato.miaoji.ui.kit.tapped(action = onClick)) else Modifier)
            .padding(vertical = Space.s),
        horizontalAlignment = Alignment.CenterHorizontally,
    ) {
        androidx.compose.animation.AnimatedContent(n, label = "pstat") { v ->
            if (v == null) Text("–", style = MaterialTheme.typography.titleLarge, color = MaterialTheme.colorScheme.outline)
            else
                com.tomato.miaoji.ui.kit.RollingNumber(
                    v.toLong(),
                    style = MaterialTheme.typography.titleLarge,
                    fontWeight = androidx.compose.ui.text.font.FontWeight.Black,
                )
        }
        Text(label, style = MaterialTheme.typography.labelMedium, color = MaterialTheme.colorScheme.onSurfaceVariant, maxLines = 1)
    }
}

// 快捷入口块：左上图标放在花形底上，下面两行字。
// 按下时整块圆角收紧、略缩，花形底转一点并放大；点按后图标甩一下；进行中（spinning）时图标持续转圈、花形底反向慢转；
// 标题和副标题换字时旧字上滑淡出、新字从下面接上
@Composable
private fun ProfileTile(
    icon: androidx.compose.ui.graphics.vector.ImageVector,
    title: String,
    sub: String,
    bg: Color,
    fg: Color,
    modifier: Modifier,
    badge: Int = 0,
    spinning: Boolean = false,
    kick: Int = 0,
    corners: TileCorners = TileCorners(true, true, true, true),
    onClick: () -> Unit,
) {
    val source = remember { com.tomato.miaoji.ui.kit.HeldInteractionSource() }
    val outer = com.tomato.miaoji.ui.kit.pressCorner(source, com.tomato.miaoji.ui.theme.Radius.xl, com.tomato.miaoji.ui.theme.Radius.l)
    val inner = com.tomato.miaoji.ui.kit.pressCorner(source, TileInner, com.tomato.miaoji.ui.theme.Radius.xs)
    Column(
        modifier
            .pressScale(source, 0.95f)
            .clip(
                androidx.compose.foundation.shape.RoundedCornerShape(
                    topStart = if (corners.tl) outer else inner,
                    topEnd = if (corners.tr) outer else inner,
                    bottomEnd = if (corners.br) outer else inner,
                    bottomStart = if (corners.bl) outer else inner,
                )
            )
            .background(bg)
            .clickable(source, null, onClick = com.tomato.miaoji.ui.kit.tapped(action = onClick))
            .padding(Space.l)
    ) {
        Box {
            Box(
                Modifier.size(44.dp)
                    .iconPress(source, scale = 1.1f, turn = 22f)
                    .spinWhile(spinning, periodMs = 2600)
                    .clip(com.tomato.miaoji.ui.kit.BlobShape)
                    .background(fg.copy(alpha = 0.12f))
            )
            Icon(
                icon,
                null,
                tint = fg,
                modifier =
                    Modifier.align(Alignment.Center)
                        .spinWhile(spinning, kick)
                        .iconPress(source),
            )
            if (badge > 0)
                androidx.compose.material3.Badge(Modifier.align(Alignment.TopEnd).popIn(badge)) {
                    com.tomato.miaoji.ui.kit.RollingText(
                        if (badge > 99) "99+" else "$badge",
                        style = androidx.compose.material3.LocalTextStyle.current.centeredDigits(),
                        optical = false,
                    )
                }
        }
        androidx.compose.animation.AnimatedContent(
            title,
            transitionSpec = { valueSwap() },
            label = "tileTitle",
            modifier = Modifier.padding(top = Space.m),
        ) { t -> Text(t, style = MaterialTheme.typography.titleMedium, color = fg, maxLines = 1) }
        androidx.compose.animation.AnimatedContent(
            sub,
            transitionSpec = { valueSwap() },
            label = "tileSub",
        ) { t ->
            Text(t, style = MaterialTheme.typography.labelMedium, color = fg.copy(alpha = 0.75f), maxLines = 1, overflow = androidx.compose.ui.text.style.TextOverflow.Ellipsis)
        }
    }
}

// 连体网格里一块的哪几个角在外侧（外侧用大圆角，相邻处用小圆角）
private data class TileCorners(val tl: Boolean = false, val tr: Boolean = false, val br: Boolean = false, val bl: Boolean = false)

private val TileInner = 10.dp
private val TileGap = 4.dp

private suspend fun decodePicked(ctx: android.content.Context, uri: android.net.Uri, max: Int): android.graphics.Bitmap? =
    withContext(Dispatchers.IO) {
        if (Build.VERSION.SDK_INT >= 28)
            ImageDecoder.decodeBitmap(ImageDecoder.createSource(ctx.contentResolver, uri)) { d, info, _ ->
                val side = maxOf(info.size.width, info.size.height)
                if (side > max) d.setTargetSampleSize(side / max)
                d.allocator = ImageDecoder.ALLOCATOR_SOFTWARE
            }
        else
            ctx.contentResolver.openInputStream(uri)?.use {
                BitmapFactory.decodeStream(it, null, BitmapFactory.Options().apply { inSampleSize = 2 })
            }
    }

@Composable
private fun Stat(value: String, label: String, modifier: Modifier) {
    Column(
        modifier.padding(vertical = Space.xs),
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
