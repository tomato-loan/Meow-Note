package com.tomato.miaoji.ui.screens

import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.PickVisualMediaRequest
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.expandVertically
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.shrinkVertically
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.selection.toggleable
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Apps
import androidx.compose.material.icons.rounded.ArrowDownward
import androidx.compose.material.icons.rounded.ArrowUpward
import androidx.compose.material.icons.rounded.Crop
import androidx.compose.material.icons.rounded.FormatPaint
import androidx.compose.material.icons.rounded.Image
import androidx.compose.material.icons.rounded.Layers
import androidx.compose.material.icons.rounded.MyLocation
import androidx.compose.material.icons.rounded.TouchApp
import androidx.compose.material.icons.rounded.VerticalSplit
import androidx.compose.material3.Button
import androidx.compose.material3.Checkbox
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Slider
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.semantics.stateDescription
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.LifecycleResumeEffect
import com.tomato.miaoji.MiaojiApp
import com.tomato.miaoji.data.FloatDefaults
import com.tomato.miaoji.data.Settings
import com.tomato.miaoji.quick.FloatBall
import com.tomato.miaoji.quick.FloatGeometry
import com.tomato.miaoji.quick.FloatImage
import com.tomato.miaoji.quick.QuickAction
import com.tomato.miaoji.ui.LocalNav
import com.tomato.miaoji.ui.kit.Buzz
import com.tomato.miaoji.ui.kit.ConnectedToggle
import com.tomato.miaoji.ui.kit.Group
import com.tomato.miaoji.ui.kit.GroupItem
import com.tomato.miaoji.ui.kit.ListRow
import com.tomato.miaoji.ui.kit.MiaoSheet
import com.tomato.miaoji.ui.kit.SectionLabel
import com.tomato.miaoji.ui.kit.SwitchRow
import com.tomato.miaoji.ui.kit.rememberBuzz
import com.tomato.miaoji.ui.kit.rememberSheetState
import com.tomato.miaoji.ui.kit.tapped
import com.tomato.miaoji.ui.theme.Dim
import com.tomato.miaoji.ui.theme.Motion
import com.tomato.miaoji.ui.theme.Radius
import com.tomato.miaoji.ui.theme.Space
import kotlinx.coroutines.launch

private val FloatSizeNames = listOf("小", "中", "大")

// 设置页“悬浮快记”分组：总开关、权限、外观（透明度与大小）、贴边隐藏、弧上的快捷功能、位置复原
@Composable
fun FloatSection(s: Settings) {
    val app = MiaojiApp.instance
    val nav = LocalNav.current
    val ctx = LocalContext.current
    var granted by remember { mutableStateOf(FloatBall.canDraw(ctx)) }
    // 从系统设置授权回来时刷新
    LifecycleResumeEffect(Unit) {
        granted = FloatBall.canDraw(ctx)
        onPauseOrDispose {}
    }
    var actionsSheet by rememberSaveable { mutableStateOf(false) }
    val scope = rememberCoroutineScope()
    // 自定义悬浮球：从相册挑一张图（透明背景的贴纸、头像都行）
    val pickBall =
        rememberLauncherForActivityResult(ActivityResultContracts.PickVisualMedia()) { uri ->
            if (uri != null)
                scope.launch {
                    runCatching { FloatImage.save(ctx, uri) }
                        .onSuccess { name ->
                            app.prefs.update { it.copy(floatImage = name) }
                            nav.toast("悬浮球换好了")
                        }
                        .onFailure { nav.toast("这张图片读不出来，换一张试试") }
                }
        }
    fun askPermission() = runCatching {
        ctx.startActivity(FloatBall.permissionIntent(ctx))
    }.onFailure { nav.toast("请在系统设置的应用权限里开启“显示在其他应用上层”") }

    SectionLabel("悬浮快记")
    Group {
        SwitchRow(
            "悬浮快记",
            s.floatBall,
            Icons.Rounded.TouchApp,
            modifier = Modifier.testTag("float_switch"),
        ) { v ->
            app.prefs.update { it.copy(floatBall = v) }
            if (v && !granted) askPermission() else nav.toast(if (v) "离开喵记时会出现悬浮球" else "已关闭悬浮快记")
        }
        AnimatedVisibility(
            s.floatBall,
            enter = expandVertically(Motion.defaultSpatial()) + fadeIn(Motion.defaultEffects()),
            exit = shrinkVertically(Motion.calmSpatial()) + fadeOut(Motion.fastEffects()),
        ) {
            Column(verticalArrangement = Arrangement.spacedBy(Space.xxs)) {
                if (!granted) GroupItem { PermissionCard { askPermission() } }
                GroupItem { FloatLook(s, enabled = granted) }
                ListRow(
                    "悬浮球图片",
                    Icons.Rounded.Image,
                    value = if (s.floatImage.isEmpty()) "默认" else "自定义",
                    enabled = granted,
                    modifier = Modifier.testTag("float_image"),
                ) {
                    runCatching {
                            pickBall.launch(
                                PickVisualMediaRequest(
                                    ActivityResultContracts.PickVisualMedia.ImageOnly
                                )
                            )
                        }
                        .onFailure { nav.toast("没有找到可选照片的应用") }
                }
                if (s.floatImage.isNotEmpty()) {
                    SwitchRow(
                        "裁成圆形",
                        s.floatImageCut,
                        Icons.Rounded.Crop,
                        enabled = granted,
                        modifier = Modifier.testTag("float_image_cut"),
                    ) { v ->
                        app.prefs.update { it.copy(floatImageCut = v) }
                    }
                    ListRow(
                        "换回默认样式",
                        Icons.Rounded.FormatPaint,
                        enabled = granted,
                        trailing = {},
                        modifier = Modifier.testTag("float_image_reset"),
                    ) {
                        FloatImage.clear(ctx)
                        app.prefs.update { it.copy(floatImage = "") }
                        nav.toast("已换回默认样式")
                    }
                }
                SwitchRow(
                    "闲置时贴边半隐藏",
                    s.floatDock,
                    Icons.Rounded.VerticalSplit,
                    enabled = granted,
                    modifier = Modifier.testTag("float_dock"),
                ) { v ->
                    app.prefs.update { it.copy(floatDock = v) }
                }
                ListRow(
                    "快捷功能",
                    Icons.Rounded.Apps,
                    value = "${QuickAction.of(s.floatActions).size} 个",
                    enabled = granted,
                    modifier = Modifier.testTag("float_actions"),
                ) {
                    actionsSheet = true
                }
                ListRow(
                    "恢复默认位置",
                    Icons.Rounded.MyLocation,
                    enabled = granted,
                    trailing = {},
                    modifier = Modifier.testTag("float_reset"),
                ) {
                    app.prefs.floatRight = true
                    app.prefs.floatY = DefaultFloatY
                    nav.toast("悬浮球已放回屏幕右侧")
                }
            }
        }
    }
    if (actionsSheet) FloatActionsSheet { actionsSheet = false }
}

// 没有悬浮窗权限时的提醒：开关虽然开着，但悬浮球出不来，给一颗明确的按钮去系统设置开启
@Composable
private fun PermissionCard(onGrant: () -> Unit) {
    val scheme = MaterialTheme.colorScheme
    Row(
        Modifier.fillMaxWidth()
            .background(scheme.tertiaryContainer)
            .padding(Space.l)
            .testTag("float_permission"),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Icon(
            Icons.Rounded.Layers,
            null,
            tint = scheme.onTertiaryContainer,
            modifier = Modifier.size(Dim.icon),
        )
        Spacer(Modifier.width(Space.m))
        Column(Modifier.weight(1f)) {
            Text(
                "还差一步",
                style = MaterialTheme.typography.titleMedium,
                color = scheme.onTertiaryContainer,
            )
            Text(
                "允许显示在其他应用上层",
                style = MaterialTheme.typography.bodyMedium,
                color = scheme.onTertiaryContainer,
            )
        }
        Spacer(Modifier.width(Space.m))
        Button(
            onClick = tapped(action = onGrant),
            modifier = Modifier.heightIn(min = Dim.touch).testTag("float_permission_grant"),
        ) {
            Text("去开启")
        }
    }
}

// 默认纵向位置：屏幕偏下，单手拇指够得着
private const val DefaultFloatY = 0.62f

// 外观面板：左边是实时预览（压在几行“别的应用”的文字上，能看出透明度），右边调透明度和大小
@Composable
private fun FloatLook(s: Settings, enabled: Boolean) {
    val app = MiaojiApp.instance
    val scheme = MaterialTheme.colorScheme
    val buzz = rememberBuzz()
    var alpha by remember(s.floatAlpha) { mutableFloatStateOf(s.floatAlpha) }
    Row(
        Modifier.fillMaxWidth()
            .graphicsLayer { this.alpha = if (enabled) 1f else LookDisabledAlpha }
            .padding(Space.l),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        // 预览：模拟一屏别的应用（白底、图块和几行字），上面压着真实颜色和形状的悬浮球
        Box(
            Modifier.size(PreviewBox)
                .clip(RoundedCornerShape(Radius.l))
                .background(scheme.surfaceContainerLowest)
                .semantics { contentDescription = "悬浮球预览" }
        ) {
            Column(
                Modifier.fillMaxWidth().padding(Space.m),
                verticalArrangement = Arrangement.spacedBy(Space.s),
            ) {
                Box(
                    Modifier.fillMaxWidth()
                        .height(PreviewImage)
                        .clip(RoundedCornerShape(Radius.s))
                        .background(scheme.surfaceContainerHighest)
                )
                repeat(3) { i ->
                    Box(
                        Modifier.fillMaxWidth(if (i % 2 == 0) 1f else 0.7f)
                            .height(Space.s)
                            .clip(CircleShape)
                            .background(scheme.outlineVariant)
                    )
                }
            }
            val d = FloatGeometry.ballDp(s.floatSize).dp
            com.tomato.miaoji.quick.BallFace(
                s,
                d,
                modifier =
                    Modifier.align(Alignment.CenterEnd).padding(end = Space.s).graphicsLayer {
                        this.alpha = alpha
                    },
            )
        }
        Spacer(Modifier.width(Space.l))
        Column(Modifier.weight(1f)) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Text(
                    "不透明度",
                    style = MaterialTheme.typography.titleMedium,
                    modifier = Modifier.weight(1f),
                )
                Text(
                    "${(alpha * 100).toInt()}%",
                    style = MaterialTheme.typography.titleMedium,
                    color = scheme.primary,
                )
            }
            Slider(
                value = alpha,
                onValueChange = { v ->
                    val before = (alpha * 10).toInt()
                    alpha = v
                    if ((v * 10).toInt() != before) buzz(Buzz.Tick)
                },
                onValueChangeFinished = { app.prefs.update { it.copy(floatAlpha = alpha) } },
                valueRange = FloatDefaults.MIN_ALPHA..1f,
                enabled = enabled,
                modifier =
                    Modifier.fillMaxWidth().testTag("float_alpha").semantics {
                        stateDescription = "${(alpha * 100).toInt()}%"
                    },
            )
            Text(
                "大小",
                style = MaterialTheme.typography.titleMedium,
                modifier = Modifier.padding(top = Space.s, bottom = Space.s),
            )
            ConnectedToggle(
                3,
                s.floatSize,
                { i -> if (enabled) app.prefs.update { it.copy(floatSize = i) } },
                Modifier.fillMaxWidth().testTag("float_size"),
                fill = true,
                label = { FloatSizeNames[it] },
            )
        }
    }
}

private val PreviewBox = 112.dp
private val PreviewImage = 28.dp
private const val LookDisabledAlpha = 0.38f

// 快捷功能：勾选要放在弧上的功能（2 到 5 个），已选的按弧上从上到下的顺序排在前面，可上下移动
@Composable
fun FloatActionsSheet(onDismiss: () -> Unit) {
    val prefs = MiaojiApp.instance.prefs
    val nav = LocalNav.current
    val settings by prefs.settings.collectAsState()
    val chosen = QuickAction.of(settings.floatActions)
    val rows = chosen + QuickAction.entries.filter { it !in chosen }
    val sheet = rememberSheetState(onDismiss)
    val buzz = rememberBuzz()
    fun save(list: List<QuickAction>) = prefs.update {
        it.copy(floatActions = list.map { a -> a.key })
    }
    MiaoSheet(sheet) {
        Row(
            Modifier.fillMaxWidth().padding(horizontal = Space.l),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Text(
                "快捷功能",
                style = MaterialTheme.typography.titleLarge,
                modifier = Modifier.weight(1f),
            )
            TextButton(
                onClick = tapped { save(QuickAction.of(FloatDefaults.ACTIONS)) },
                modifier = Modifier.testTag("float_actions_default"),
            ) {
                Text("恢复默认")
            }
        }
        LazyColumn(
            Modifier.fillMaxWidth().weight(1f, fill = false),
            contentPadding = PaddingValues(horizontal = Space.s, vertical = Space.s),
        ) {
            itemsIndexed(rows, key = { _, a -> a.key }) { _, a ->
                val index = chosen.indexOf(a)
                val on = index >= 0
                Row(
                    // 选满时没勾选的行保持正常颜色，点了才提示先取消一个，免得看起来像坏了
                    Modifier.fillMaxWidth()
                        .animateItem(
                            fadeInSpec = null,
                            fadeOutSpec = null,
                            placementSpec = Motion.offsetSpatial,
                        ),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    Row(
                        Modifier.weight(1f)
                            .heightIn(min = Dim.row)
                            .toggleable(on, role = Role.Checkbox) { checked ->
                                when {
                                    checked && chosen.size >= FloatDefaults.MAX_ACTIONS -> {
                                        buzz(Buzz.Error)
                                        nav.toast("弧上最多放 ${FloatDefaults.MAX_ACTIONS} 个，先取消一个")
                                    }
                                    !checked && chosen.size <= FloatDefaults.MIN_ACTIONS -> {
                                        buzz(Buzz.Error)
                                        nav.toast("至少保留 ${FloatDefaults.MIN_ACTIONS} 个")
                                    }
                                    else -> {
                                        buzz(if (checked) Buzz.On else Buzz.Off)
                                        save(if (checked) chosen + a else chosen - a)
                                    }
                                }
                            }
                            .testTag("float_pick_${a.key}"),
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        Checkbox(
                            on,
                            onCheckedChange = null,
                            modifier = Modifier.padding(horizontal = Space.m),
                        )
                        Icon(
                            a.icon,
                            null,
                            tint = MaterialTheme.colorScheme.onSurfaceVariant,
                            modifier = Modifier.size(Dim.icon),
                        )
                        Spacer(Modifier.width(Space.m))
                        Text(
                            a.label,
                            style = MaterialTheme.typography.titleMedium,
                            modifier = Modifier.weight(1f),
                        )
                    }
                    if (on) {
                        IconButton(
                            enabled = index > 0,
                            onClick =
                                tapped {
                                    save(
                                        chosen.toMutableList().apply {
                                            add(index - 1, removeAt(index))
                                        }
                                    )
                                },
                        ) {
                            Icon(Icons.Rounded.ArrowUpward, "上移${a.label}")
                        }
                        IconButton(
                            enabled = index < chosen.lastIndex,
                            onClick =
                                tapped {
                                    save(
                                        chosen.toMutableList().apply {
                                            add(index + 1, removeAt(index))
                                        }
                                    )
                                },
                        ) {
                            Icon(Icons.Rounded.ArrowDownward, "下移${a.label}")
                        }
                    } else Spacer(Modifier.width(Dim.touch * 2).fillMaxHeight())
                }
            }
        }
        Button(
            onClick = tapped { sheet.close() },
            modifier =
                Modifier.fillMaxWidth()
                    .padding(horizontal = Space.l, vertical = Space.s)
                    .heightIn(min = Dim.touch)
                    .testTag("float_actions_done"),
        ) {
            Text("完成")
        }
    }
}
