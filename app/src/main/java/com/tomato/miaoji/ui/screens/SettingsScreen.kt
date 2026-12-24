package com.tomato.miaoji.ui.screens

import android.app.Activity
import android.content.Intent
import android.os.Build
import android.provider.Settings as SysSettings
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.KeyboardArrowRight
import androidx.compose.material.icons.rounded.*
import androidx.compose.material.icons.rounded.AddBox
import androidx.compose.material.icons.rounded.AutoDelete
import androidx.compose.material.icons.rounded.Backup
import androidx.compose.material.icons.rounded.Bolt
import androidx.compose.material.icons.rounded.Check
import androidx.compose.material.icons.rounded.Code
import androidx.compose.material.icons.rounded.DeleteOutline
import androidx.compose.material.icons.rounded.DeveloperMode
import androidx.compose.material.icons.rounded.DocumentScanner
import androidx.compose.material.icons.rounded.EmojiEvents
import androidx.compose.material.icons.rounded.EventRepeat
import androidx.compose.material.icons.rounded.Fingerprint
import androidx.compose.material.icons.rounded.Folder
import androidx.compose.material.icons.rounded.Home
import androidx.compose.material.icons.rounded.Image
import androidx.compose.material.icons.rounded.Info
import androidx.compose.material.icons.rounded.Language
import androidx.compose.material.icons.rounded.Lock
import androidx.compose.material.icons.rounded.NotificationsActive
import androidx.compose.material.icons.rounded.Password
import androidx.compose.material.icons.rounded.PhotoLibrary
import androidx.compose.material.icons.rounded.Schedule
import androidx.compose.material.icons.rounded.School
import androidx.compose.material.icons.rounded.Sync
import androidx.compose.material.icons.rounded.Tag
import androidx.compose.material.icons.rounded.Wifi
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.ui.draw.drawWithContent
import androidx.compose.foundation.relocation.bringIntoViewRequester
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.unit.dp
import com.tomato.miaoji.BuildConfig
import com.tomato.miaoji.MiaojiApp
import com.tomato.miaoji.R
import com.tomato.miaoji.data.Backup
import com.tomato.miaoji.data.DailyReview
import com.tomato.miaoji.data.QuickCapture
import com.tomato.miaoji.data.Reminders
import com.tomato.miaoji.ui.LocalNav
import com.tomato.miaoji.ui.PinMode
import com.tomato.miaoji.ui.PinRequest
import com.tomato.miaoji.ui.Route
import com.tomato.miaoji.ui.Session
import com.tomato.miaoji.ui.kit.Avatar
import com.tomato.miaoji.ui.kit.Fmt
import com.tomato.miaoji.ui.kit.Group
import com.tomato.miaoji.ui.kit.InputDialog
import com.tomato.miaoji.ui.kit.ListRow
import com.tomato.miaoji.ui.kit.PageScaffold
import com.tomato.miaoji.ui.kit.SectionLabel
import com.tomato.miaoji.ui.kit.SwitchRow
import com.tomato.miaoji.ui.kit.pressScale
import com.tomato.miaoji.ui.kit.tapped
import com.tomato.miaoji.ui.theme.Dim
import com.tomato.miaoji.ui.theme.Radius
import com.tomato.miaoji.ui.theme.Space

/** 设置页打开时要定位并点亮的区域：设提醒却缺权限时，带用户来这里 */
object SettingsFocus {
    var remind by mutableStateOf(false)
}

/**
 * 刚设好笔记或待办的提醒后调用：缺通知授权且从没问过时先弹一次系统授权；
 * 其余缺口（通知被关、不能准点、后台受限）直接带到设置里的提醒一栏并点亮它。悬浮面板里没有设置页，就打开对应的系统页
 */
fun guardReminder(activity: Activity?, nav: com.tomato.miaoji.ui.Navigator, inline: Boolean = false, leave: () -> Unit = {}) {
    val ctx = activity ?: return
    val g = Reminders.gate(ctx) ?: return
    val app = MiaojiApp.instance
    if (g == Reminders.Gate.Notify && Build.VERSION.SDK_INT >= 33 && !Reminders.canNotify(ctx) && !app.prefs.notifyAsked) {
        app.prefs.notifyAsked = true
        activity.requestPermissions(arrayOf(android.Manifest.permission.POST_NOTIFICATIONS), 7)
        return
    }
    if (inline) {
        Reminders.fix(ctx, g)
        return
    }
    leave()
    SettingsFocus.remind = true
    nav.go(Route.Settings)
}

@Composable
fun SettingsScreen() {
    val app = MiaojiApp.instance
    val nav = LocalNav.current
    val ctx = LocalContext.current
    val activity = ctx as? Activity
    val s by app.prefs.settings.collectAsState()
    val user by app.account.user.collectAsState()
    val avatar by app.account.avatar.collectAsState()
    val sync by app.sync.state.collectAsState()
    val notes by app.store.notes.collectAsState()
    val folders by app.store.folders.collectAsState()

    var goalDialog by rememberSaveable { mutableStateOf(false) }
    var cards by rememberSaveable { mutableStateOf(false) }
    var diary by rememberSaveable { mutableStateOf(false) }
    var reviewTime by remember { mutableStateOf(false) }

    PageScaffold("设置") {
        ProfileCard(
            user?.nickname,
            user?.email,
            avatar,
            syncText =
                when {
                    user == null -> null
                    sync.running -> "正在同步"
                    sync.error != null -> "同步失败"
                    sync.lastSync > 0 -> "${Fmt.relative(sync.lastSync)}同步"
                    else -> null
                },
            error = user != null && sync.error != null,
            running = user != null && sync.running,
        ) {
            nav.go(if (user != null) Route.Profile else Route.Auth())
        }

        SectionLabel("外观")
        Group {
            com.tomato.miaoji.ui.kit.GroupItem { AppearancePanel(s) }
            ListRow("首页卡片", Icons.Rounded.ViewCarousel) { cards = true }
            SwitchRow("列表显示图片", s.showPreviewImages, Icons.Rounded.Image) { v ->
                app.prefs.update { it.copy(showPreviewImages = v) }
            }
        }

        SectionLabel("背景图")
        Group {
            com.tomato.miaoji.ui.kit.GroupItem { WallpaperPanel(s) }
            androidx.compose.animation.AnimatedVisibility(s.wallpaper != 0L) {
                SwitchRow("仅首页显示", s.wallHomeOnly, Icons.Rounded.Home) { v ->
                    app.prefs.update { it.copy(wallHomeOnly = v) }
                }
            }
        }

        SectionLabel("写作")
        Group {
            ListRow("今日日记格式", Icons.Rounded.AutoStories, value = s.diaryStyle.label) {
                diary = true
            }
            ListRow("每日目标", Icons.Rounded.EmojiEvents, value = "${s.dailyGoal} 字") {
                goalDialog = true
            }
            SwitchRow("默认阅读模式", s.openInReader, Icons.Rounded.AutoStories) { v ->
                app.prefs.update { it.copy(openInReader = v) }
            }
            // 拍照识字默认先交给云端识别（照片识别完即丢弃），关掉后只在手机上识别
            SwitchRow(
                "拍照识字用云端识别",
                s.cloudOcr,
                Icons.Rounded.DocumentScanner,
                modifier = Modifier.testTag("settings_cloud_ocr"),
            ) { v ->
                app.prefs.update { it.copy(cloudOcr = v) }
            }
        }

        SectionLabel("整理")
        Group {
            ListRow(
                "文件夹",
                Icons.Rounded.Folder,
                value = folders.size.takeIf { it > 0 }?.let { "$it" },
            ) {
                nav.go(Route.Folders)
            }
            ListRow("标签", Icons.Rounded.Tag) { nav.go(Route.Tags) }
            ListRow("附件", Icons.Rounded.PhotoLibrary, value = Fmt.bytes(app.media.sizeBytes())) {
                nav.go(Route.Attachments)
            }
            ListRow(
                "回收站",
                Icons.Rounded.DeleteOutline,
                value = notes.count { it.trashedAt > 0 }.takeIf { it > 0 }?.let { "$it 条" },
            ) {
                nav.go(Route.Trash)
            }
            var trashMenu by remember { mutableStateOf(false) }
            ListRow(
                "回收站自动清理",
                Icons.Rounded.AutoDelete,
                value = if (s.trashDays > 0) "${s.trashDays} 天后" else "不自动清理",
                trailing = {
                    Box {
                        Icon(
                            Icons.AutoMirrored.Rounded.KeyboardArrowRight,
                            null,
                            tint = MaterialTheme.colorScheme.outline,
                        )
                        com.tomato.miaoji.ui.kit.Menu(
                            trashMenu,
                            onDismiss = { trashMenu = false },
                            entries =
                                listOf(7, 30, 90, 0).map { d ->
                                    com.tomato.miaoji.ui.kit.MenuEntry(
                                        if (d > 0) "$d 天后清理" else "不自动清理",
                                        if (d > 0) Icons.Rounded.AutoDelete else Icons.Rounded.DoNotDisturbOn,
                                        selected = s.trashDays == d,
                                        group = if (d > 0) 0 else 1,
                                    ) {
                                        trashMenu = false
                                        app.prefs.update { it.copy(trashDays = d) }
                                        if (d > 0) app.store.purgeNow()
                                        nav.toast(
                                            if (d > 0) "回收站中超过 $d 天的笔记会被清除" else "回收站不再自动清理"
                                        )
                                    }
                                },
                        )
                    }
                },
            ) {
                trashMenu = true
            }
        }

        SectionLabel("提醒")
        // 从设提醒处跳过来时：滚到这一栏并让它闪两下
        val remindFocus = remember { androidx.compose.foundation.relocation.BringIntoViewRequester() }
        val flash = remember { androidx.compose.animation.core.Animatable(0f) }
        LaunchedEffect(Unit) {
            if (SettingsFocus.remind) {
                SettingsFocus.remind = false
                kotlinx.coroutines.delay(320)
                remindFocus.bringIntoView()
                repeat(2) {
                    flash.animateTo(1f, com.tomato.miaoji.ui.theme.Motion.defaultEffects())
                    flash.animateTo(0f, com.tomato.miaoji.ui.theme.Motion.slowEffects())
                }
            }
        }
        val flashColor = MaterialTheme.colorScheme.primary
        Group(
            Modifier.bringIntoViewRequester(remindFocus).drawWithContent {
                drawContent()
                if (flash.value > 0f) {
                    val inset = Space.page.toPx()
                    drawRoundRect(
                        flashColor.copy(alpha = 0.18f * flash.value),
                        androidx.compose.ui.geometry.Offset(inset, 0f),
                        androidx.compose.ui.geometry.Size(size.width - inset * 2, size.height),
                        androidx.compose.ui.geometry.CornerRadius(Radius.xl.toPx()),
                    )
                }
            }
        ) {
            // 笔记与待办提醒始终开启、不可关闭；这里只显示还缺哪一项，并给出补上的按钮，保证划掉后台也能按时响
            var gate by remember { mutableStateOf(Reminders.gate(ctx)) }
            androidx.lifecycle.compose.LifecycleResumeEffect(Unit) {
                gate = Reminders.gate(ctx)
                onPauseOrDispose {}
            }
            val g = gate
            ListRow(
                "笔记与待办提醒",
                if (g == null) Icons.Rounded.AlarmOn else Icons.Rounded.AlarmOff,
                value = if (g == null) "始终开启" else null,
                subtitle =
                    when (g) {
                        null -> null
                        Reminders.Gate.Notify -> "通知已关闭"
                        Reminders.Gate.Exact -> "不能准点提醒"
                        Reminders.Gate.Background -> "后台受限"
                    },
                trailing =
                    if (g == null) null
                    else ({
                        com.tomato.miaoji.ui.kit.FilledTonalButton(
                            onClick = com.tomato.miaoji.ui.kit.tapped { Reminders.fix(ctx, g) },
                            contentPadding = androidx.compose.foundation.layout.PaddingValues(horizontal = Space.l),
                            modifier = Modifier.testTag("reminder_unrestrict"),
                        ) {
                            Text(
                                when (g) {
                                    Reminders.Gate.Notify -> "开启通知"
                                    Reminders.Gate.Exact -> "允许"
                                    Reminders.Gate.Background -> "解除限制"
                                },
                                maxLines = 1,
                            )
                        }
                    }),
                onClick = if (g == null) null else ({ Reminders.fix(ctx, g) }),
            )
            SwitchRow("通知栏闪念", s.quickCapture, Icons.Rounded.Bolt) { v ->
                if (v && !Reminders.canNotify(ctx) && Build.VERSION.SDK_INT >= 33)
                    activity?.requestPermissions(
                        arrayOf(android.Manifest.permission.POST_NOTIFICATIONS),
                        8,
                    )
                app.prefs.update { it.copy(quickCapture = v) }
                QuickCapture.sync(ctx, v)
                nav.toast(if (v) "已开启通知栏闪念" else "已关闭通知栏闪念")
            }
            SwitchRow("每日回顾", s.dailyReview, Icons.Rounded.EventRepeat) { v ->
                if (v && !Reminders.canNotify(ctx) && Build.VERSION.SDK_INT >= 33)
                    activity?.requestPermissions(
                        arrayOf(android.Manifest.permission.POST_NOTIFICATIONS),
                        8,
                    )
                app.prefs.update { it.copy(dailyReview = v) }
                DailyReview.schedule(ctx, v, s.reviewMinutes)
            }
            androidx.compose.animation.AnimatedVisibility(
                s.dailyReview,
                enter =
                    androidx.compose.animation.expandVertically(
                        com.tomato.miaoji.ui.theme.Motion.defaultSpatial()
                    ) + androidx.compose.animation.fadeIn(),
                exit =
                    androidx.compose.animation.shrinkVertically(
                        com.tomato.miaoji.ui.theme.Motion.calmSpatial()
                    ) + androidx.compose.animation.fadeOut(),
            ) {
                ListRow(
                    "回顾时间",
                    Icons.Rounded.Schedule,
                    value = "%02d:%02d".format(s.reviewMinutes / 60, s.reviewMinutes % 60),
                ) {
                    reviewTime = true
                }
            }
            if (Build.VERSION.SDK_INT >= 33)
                ListRow("添加快速设置磁贴", Icons.Rounded.AddBox) {
                    val sbm = ctx.getSystemService(android.app.StatusBarManager::class.java)
                    runCatching {
                        sbm.requestAddTileService(
                            android.content.ComponentName(
                                ctx,
                                com.tomato.miaoji.data.QuickTile::class.java,
                            ),
                            "喵记闪念",
                            android.graphics.drawable.Icon.createWithResource(
                                ctx,
                                R.drawable.ic_tile_quick_note,
                            ),
                            ctx.mainExecutor,
                        ) { code ->
                            nav.toast(
                                when (code) {
                                    android.app.StatusBarManager
                                        .TILE_ADD_REQUEST_RESULT_TILE_ADDED -> "已添加到快速设置"
                                    android.app.StatusBarManager
                                        .TILE_ADD_REQUEST_RESULT_TILE_ALREADY_ADDED -> "快速设置中已有此磁贴"
                                    else -> "未添加"
                                }
                            )
                        }
                    }
                        .onFailure { nav.toast("无法自动添加，请在快速设置的编辑页手动添加") }
                }
        }

        FloatSection(s)

        SectionLabel("安全")
        Group {
            SwitchRow("应用锁", s.appLock, Icons.Rounded.Lock) { on ->
                if (on) {
                    val enable = {
                        app.prefs.update { it.copy(appLock = true) }
                        nav.toast("已开启应用锁")
                    }
                    if (app.prefs.pinHash.isEmpty())
                        Session.pin.value = PinRequest(PinMode.Create, "设置 4 位数字密码", enable)
                    else Session.verify(activity, "开启应用锁", enable)
                } else
                    Session.verify(activity, "关闭应用锁") {
                        app.prefs.update { it.copy(appLock = false) }
                    }
            }
            if (activity != null && Session.biometricAvailable(activity)) {
                SwitchRow("指纹或面容解锁", s.biometric, Icons.Rounded.Fingerprint) { v ->
                    app.prefs.update { it.copy(biometric = v) }
                }
            }
            ListRow(
                if (app.prefs.pinHash.isEmpty()) "设置数字密码" else "修改数字密码",
                Icons.Rounded.Password,
            ) {
                val create = {
                    Session.pin.value =
                        PinRequest(PinMode.Create, "设置新的 4 位数字密码") { nav.toast("密码已更新") }
                }
                if (app.prefs.pinHash.isEmpty()) create()
                else Session.pin.value = PinRequest(PinMode.Verify, "输入当前密码", create)
            }
        }

        SectionLabel("同步与备份")
        Group {
            SwitchRow("自动同步", s.autoSync, Icons.Rounded.Sync, enabled = user != null) { v ->
                app.prefs.update { it.copy(autoSync = v) }
            }
            SwitchRow(
                "仅 Wi-Fi 同步",
                s.wifiOnly,
                Icons.Rounded.Wifi,
                enabled = user != null && s.autoSync,
            ) { v ->
                app.prefs.update { it.copy(wifiOnly = v) }
            }
            ListRow("数据与备份", Icons.Rounded.Backup) { nav.go(Route.Data) }
        }

        SectionLabel("通用")
        Group {
            SwitchRow("触感反馈", s.haptics, Icons.Rounded.Vibration) { v ->
                com.tomato.miaoji.ui.kit.Haptics.enabled = v
                app.prefs.update { it.copy(haptics = v) }
            }
            ListRow("重新查看新手引导", Icons.Rounded.School) {
                app.prefs.update { it.copy(tour = 0) }
                nav.home()
            }
        }

        SectionLabel("关于")
        Group {
            val latest by app.updater.latest.collectAsState()
            ListRow(
                "版本",
                Icons.Rounded.Info,
                value = BuildConfig.VERSION_NAME,
                trailing = if (latest?.isNewer == true) ({ UpdateDot() }) else null,
            ) {
                nav.go(Route.History)
            }
            ListRow("开发者", Icons.Rounded.Code, value = "番茄酱诶") { nav.go(Route.Developer) }
            ListRow("官网", Icons.Rounded.Language) {
                if (!openUrl(ctx, BuildConfig.SITE_BASE)) nav.toast("没有可打开链接的应用")
            }
            ListRow("开发者选项", Icons.Rounded.DeveloperMode) { nav.go(Route.DevOptions) }
        }
    }

    if (cards) HomeCardsSheet { cards = false }
    if (diary) DiaryStyleSheet { diary = false }
    if (goalDialog)
        InputDialog(
            "每日目标",
            initial = "${s.dailyGoal}",
            label = "字数，50 到 20000",
            keyboard = KeyboardType.Number,
            maxLength = 5,
            validate = { if (it.toIntOrNull() in 50..20000) null else "请输入 50 到 20000 之间的整数" },
            onDismiss = { goalDialog = false },
        ) { v ->
            app.prefs.update { it.copy(dailyGoal = v.toInt()) }
            nav.toast("每日目标已设为 ${v.toInt()} 字")
        }
    if (reviewTime)
        com.tomato.miaoji.ui.kit.TimeDialog(
            "回顾时间",
            s.reviewMinutes,
            onDismiss = { reviewTime = false },
        ) { m ->
            app.prefs.update { it.copy(reviewMinutes = m) }
            DailyReview.schedule(ctx, true, m)
            nav.toast("每天 ${"%02d:%02d".format(m / 60, m % 60)} 推送回顾")
        }
}

// 账号卡：圆形头像右下角挂同步状态徽标（正常为主色云朵，同步中为同步箭头，失败为错误色），昵称一行、状态一行，整卡可点
@Composable
private fun ProfileCard(
    name: String?,
    email: String?,
    avatar: android.graphics.Bitmap?,
    syncText: String?,
    error: Boolean,
    running: Boolean,
    onClick: () -> Unit,
) {
    val scheme = MaterialTheme.colorScheme
    val source = remember { com.tomato.miaoji.ui.kit.HeldInteractionSource() }
    val cardColor = scheme.surfaceContainerHigh
    Row(
        Modifier.padding(horizontal = Space.page)
            .fillMaxWidth()
            .pressScale(source, 0.97f)
            .clip(RoundedCornerShape(Radius.xl))
            .background(cardColor)
            .clickable(
                interactionSource = source,
                indication = androidx.compose.material3.ripple(),
                onClick = tapped(action = onClick),
            )
            .heightIn(min = Dim.row + Space.x3)
            .padding(start = Space.l, end = Space.m, top = Space.l, bottom = Space.l),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Box {
            Avatar(avatar, name ?: "喵", ProfileAvatar)
            if (syncText != null) {
                val badge by
                    androidx.compose.animation.animateColorAsState(
                        if (error) scheme.error else scheme.primary,
                        com.tomato.miaoji.ui.theme.Motion.defaultEffects(),
                        label = "syncBadge",
                    )
                Box(
                    Modifier.align(Alignment.BottomEnd)
                        .offset(x = Space.xs, y = Space.xs)
                        .size(SyncBadge)
                        .border(Space.xxs, cardColor, CircleShape)
                        .padding(Space.xxs)
                        .clip(CircleShape)
                        .background(badge),
                    contentAlignment = Alignment.Center,
                ) {
                    val icon =
                        when {
                            error -> Icons.Rounded.CloudOff
                            running -> Icons.Rounded.Sync
                            else -> Icons.Rounded.CloudDone
                        }
                    Icon(
                        icon,
                        null,
                        tint = if (error) scheme.onError else scheme.onPrimary,
                        modifier = Modifier.size(Dim.iconXs),
                    )
                }
            }
        }
        Spacer(Modifier.size(Space.l))
        Column(Modifier.weight(1f)) {
            Text(
                name ?: "登录喵记",
                style = MaterialTheme.typography.titleLarge,
                color = scheme.onSurface,
                maxLines = 1,
                overflow = androidx.compose.ui.text.style.TextOverflow.Ellipsis,
            )
            val sub = syncText ?: email ?: if (name == null) "登录后笔记会同步到云端" else null
            if (sub != null)
                Text(
                    sub,
                    style = MaterialTheme.typography.bodyMedium,
                    color = if (error) scheme.error else scheme.onSurfaceVariant,
                    maxLines = 1,
                    overflow = androidx.compose.ui.text.style.TextOverflow.Ellipsis,
                    modifier = Modifier.padding(top = Space.xxs),
                )
        }
        Icon(Icons.AutoMirrored.Rounded.KeyboardArrowRight, null, tint = scheme.onSurfaceVariant)
    }
}

// 账号卡令牌：头像 56dp，同步徽标 22dp（含 2dp 描边与卡片底色隔开）
private val ProfileAvatar = Dim.dial
private val SyncBadge = 24.dp

// 设置页顶部的两枚快捷入口：色调图标加标题，按压轻缩
@Composable
private fun UpdateDot() {
    val scheme = MaterialTheme.colorScheme
    Row(verticalAlignment = Alignment.CenterVertically) {
        Text(
            "可更新",
            style = MaterialTheme.typography.labelLarge,
            color = scheme.onPrimary,
            modifier =
                Modifier.clip(CircleShape)
                    .background(scheme.primary)
                    .padding(horizontal = Space.m, vertical = Space.xs),
        )
    }
}
