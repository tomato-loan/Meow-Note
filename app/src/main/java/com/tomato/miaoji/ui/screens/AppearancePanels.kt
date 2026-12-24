package com.tomato.miaoji.ui.screens

import android.os.Build
import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.animateDpAsState
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.foundation.selection.selectable
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.AddPhotoAlternate
import androidx.compose.material.icons.rounded.Check
import androidx.compose.material.icons.rounded.Wallpaper
import androidx.compose.material3.ColorScheme
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Slider
import androidx.compose.material3.Text
import androidx.compose.material3.dynamicDarkColorScheme
import androidx.compose.material3.dynamicLightColorScheme
import androidx.compose.material3.rememberSliderState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.graphics.drawscope.clipPath
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import com.tomato.miaoji.MiaojiApp
import com.tomato.miaoji.data.Settings
import com.tomato.miaoji.data.ThemeMode
import com.tomato.miaoji.ui.kit.CookieShape
import com.tomato.miaoji.ui.kit.pressScale
import com.tomato.miaoji.ui.kit.tapped
import com.tomato.miaoji.ui.theme.Accents
import com.tomato.miaoji.ui.theme.Choreo
import com.tomato.miaoji.ui.theme.Easing
import com.tomato.miaoji.ui.theme.Dim
import com.tomato.miaoji.ui.theme.LocalDark
import com.tomato.miaoji.ui.theme.Motion
import com.tomato.miaoji.ui.theme.Radius
import com.tomato.miaoji.ui.theme.Space
import com.tomato.miaoji.ui.theme.schemeFor
import kotlinx.coroutines.launch

// 外观区：主题模式预览卡、主题色色盘、正文字号实时预览
@Composable
fun AppearancePanel(s: Settings) {
    val app = MiaojiApp.instance
    val dark = LocalDark.current
    val ctx = LocalContext.current
    val accent = Accents.getOrElse(s.accent) { Accents[0] }
    val light = remember(accent) { schemeFor(accent, false) }
    val night = remember(accent) { schemeFor(accent, true) }

    Column(Modifier.padding(horizontal = Space.l, vertical = Space.l)) {
        PanelTitle("主题模式")
        Row(horizontalArrangement = Arrangement.spacedBy(Space.m)) {
            listOf(ThemeMode.System to "跟随系统", ThemeMode.Light to "浅色", ThemeMode.Dark to "深色")
                .forEach { (m, label) ->
                    ModeCard(
                        label,
                        m,
                        light,
                        night,
                        selected = s.theme == m,
                        modifier = Modifier.weight(1f, fill = false).widthIn(max = 148.dp),
                    ) {
                        app.prefs.update { it.copy(theme = m) }
                    }
                }
        }

        Spacer(Modifier.height(Space.xxl))
        PanelTitle("主题色")
        val wallTint = s.wallpaper != 0L && s.wallHue >= 0f
        val options = buildList {
            if (wallTint) add(-2)
            if (Build.VERSION.SDK_INT >= 31) add(-1)
            addAll(Accents.indices)
        }
        options.chunked(4).forEach { row ->
            Row(Modifier.fillMaxWidth().padding(bottom = Space.s)) {
                row.forEach { i ->
                    val scheme =
                        when {
                            i == -2 ->
                                schemeFor(
                                    com.tomato.miaoji.ui.theme.Accent("背景图", s.wallHue, s.wallSat),
                                    dark,
                                )
                            i == -1 && Build.VERSION.SDK_INT >= 31 ->
                                if (dark) dynamicDarkColorScheme(ctx)
                                else dynamicLightColorScheme(ctx)
                            i < 0 -> light
                            else -> schemeFor(Accents[i], dark)
                        }
                    val fromWall = wallTint && s.wallAccent
                    val selected =
                        when (i) {
                            -2 -> !s.dynamicColor && fromWall
                            -1 -> s.dynamicColor
                            else -> !s.dynamicColor && !fromWall && s.accent == i
                        }
                    Swatch(
                        name =
                            when (i) {
                                -2 -> "背景图"
                                -1 -> "系统"
                                else -> Accents[i].name
                            },
                        scheme = scheme,
                        wallpaper = i < 0,
                        selected = selected,
                        modifier = Modifier.weight(1f),
                    ) {
                        app.prefs.update {
                            when (i) {
                                -2 -> it.copy(wallAccent = true, dynamicColor = false)
                                -1 -> it.copy(dynamicColor = true, wallAccent = false)
                                else ->
                                    it.copy(accent = i, dynamicColor = false, wallAccent = false)
                            }
                        }
                    }
                }
                repeat(4 - row.size) { Spacer(Modifier.weight(1f)) }
            }
        }

        Spacer(Modifier.height(Space.xl))
        Row(verticalAlignment = Alignment.CenterVertically) {
            PanelTitle("正文字号", Modifier.weight(1f))
            Text(
                "${(s.fontScale * 100).toInt()}%",
                style = MaterialTheme.typography.titleMedium,
                color = MaterialTheme.colorScheme.primary,
            )
        }
        Box(
            Modifier.fillMaxWidth()
                .clip(RoundedCornerShape(Radius.l))
                .background(MaterialTheme.colorScheme.surfaceContainerHigh)
                .padding(horizontal = Space.l, vertical = Space.m)
        ) {
            Text("轻点加号，记下此刻的想法。", style = MaterialTheme.typography.bodyLarge)
        }
        Row(
            verticalAlignment = Alignment.CenterVertically,
            modifier = Modifier.padding(top = Space.xs),
        ) {
            Text(
                "A",
                style = MaterialTheme.typography.labelLarge,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
            val fontState = rememberSliderState(s.fontScale, steps = 8, trackRange = 0.85f..1.3f)
            val tick = com.tomato.miaoji.ui.kit.rememberBuzz()
            Slider(
                state = fontState,
                onValueChange = { v ->
                    fontState.value = v
                    val r = Math.round(v * 20) / 20f
                    if (r != s.fontScale) tick(com.tomato.miaoji.ui.kit.Buzz.Tick)
                    app.prefs.update { it.copy(fontScale = r) }
                },
                modifier = Modifier.weight(1f).padding(horizontal = Space.m),
            )
            Text(
                "A",
                style = MaterialTheme.typography.titleLarge,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
        }
    }
}

@Composable
private fun PanelTitle(text: String, modifier: Modifier = Modifier) {
    Text(
        text,
        style = MaterialTheme.typography.titleMedium,
        modifier = modifier.padding(bottom = Space.m),
    )
}

@Composable
private fun ModeCard(
    label: String,
    mode: ThemeMode,
    light: ColorScheme,
    night: ColorScheme,
    selected: Boolean,
    modifier: Modifier,
    onClick: () -> Unit,
) {
    val scheme = MaterialTheme.colorScheme
    val source = remember { com.tomato.miaoji.ui.kit.HeldInteractionSource() }
    val ring by animateDpAsState(if (selected) 3.dp else 1.dp, Motion.fastSpatial(), label = "ring")
    val ringColor by
        animateColorAsState(
            if (selected) scheme.primary else scheme.outlineVariant,
            Motion.defaultEffects(),
            label = "ringc",
        )
    val shape = RoundedCornerShape(Radius.lx)
    Column(modifier, horizontalAlignment = Alignment.CenterHorizontally) {
        Box(
            Modifier.fillMaxWidth()
                .aspectRatio(0.78f)
                .pressScale(source, 0.94f)
                .clip(shape)
                .border(ring, ringColor, shape)
                .clickable(
                    interactionSource = source,
                    indication = androidx.compose.material3.ripple(),
                    onClick =
                        com.tomato.miaoji.ui.kit.tapped(
                            com.tomato.miaoji.ui.kit.Buzz.Segment,
                            onClick,
                        ),
                )
        ) {
            Canvas(Modifier.fillMaxSize().padding(ring)) {
                when (mode) {
                    ThemeMode.Light -> mockup(light)
                    ThemeMode.Dark -> mockup(night)
                    ThemeMode.System -> {
                        mockup(light)
                        val p =
                            Path().apply {
                                moveTo(size.width * 0.62f, 0f)
                                lineTo(size.width, 0f)
                                lineTo(size.width, size.height)
                                lineTo(size.width * 0.38f, size.height)
                                close()
                            }
                        clipPath(p) { mockup(night) }
                    }
                }
            }
        }
        Text(
            label,
            style = MaterialTheme.typography.labelLarge,
            color = if (selected) scheme.onSurface else scheme.onSurfaceVariant,
            fontWeight = if (selected) FontWeight.Bold else FontWeight.Medium,
            modifier = Modifier.padding(top = Space.s),
        )
    }
}

// 迷你界面示意：标题、两张卡片和悬浮按钮
private fun DrawScope.mockup(c: ColorScheme) {
    val w = size.width
    val h = size.height
    val u = w / 12f
    drawRect(c.surface)
    drawRoundRect(c.onSurface, Offset(u, u * 1.4f), Size(w * 0.42f, u * 1.1f), CornerRadius(u))
    drawRoundRect(
        c.surfaceContainerHigh,
        Offset(u, u * 3.4f),
        Size(w - 2 * u, u * 1.6f),
        CornerRadius(u * 0.8f),
    )
    val cardW = (w - 3 * u) / 2
    drawRoundRect(
        c.primaryContainer,
        Offset(u, u * 6f),
        Size(cardW, h * 0.34f),
        CornerRadius(u * 1.1f),
    )
    drawRoundRect(
        c.surfaceContainerHighest,
        Offset(2 * u + cardW, u * 6f),
        Size(cardW, h * 0.22f),
        CornerRadius(u * 1.1f),
    )
    drawRoundRect(c.primary, Offset(w - u * 4f, h - u * 4f), Size(u * 3f, u * 3f), CornerRadius(u))
    drawRoundRect(
        c.surfaceContainerHighest,
        Offset(u, h - u * 3.4f),
        Size(w * 0.46f, u * 2f),
        CornerRadius(u),
    )
}

@Composable
private fun Swatch(
    name: String,
    scheme: ColorScheme,
    wallpaper: Boolean,
    selected: Boolean,
    modifier: Modifier,
    onClick: () -> Unit,
) {
    val ui = MaterialTheme.colorScheme
    val source = remember { com.tomato.miaoji.ui.kit.HeldInteractionSource() }
    val reduce = com.tomato.miaoji.ui.LocalReduceMotion.current
    // 与后台 Web 主题色色板一致：外形 520ms 由圆变六瓣曲奇并转 45°，色盘反向转回；对勾 460ms 从 0 放大，随外形一起从斜 45° 转正
    val morph by
        animateFloatAsState(
            if (selected) 1f else 0f,
            if (reduce) androidx.compose.animation.core.snap()
            else androidx.compose.animation.core.tween(Choreo.SWATCH_MS, easing = Easing.webSpring),
            label = "morph",
        )
    val tick by
        animateFloatAsState(
            if (selected) 1f else 0f,
            if (reduce) androidx.compose.animation.core.snap()
            else androidx.compose.animation.core.tween(Choreo.PICK_MS, easing = Easing.webSpring),
            label = "tick",
        )
    val outer = CookieShape(lobes = 6, depth = 0.05f * morph.coerceIn(0f, 1f))
    // 外框底色 200ms 过渡（后台 Web .swatch-shape 的 background-color 200ms）
    val ring by
        androidx.compose.animation.animateColorAsState(
            if (selected) ui.onSurface.copy(alpha = 0.12f) else ui.surfaceContainerHigh,
            if (reduce) androidx.compose.animation.core.snap() else androidx.compose.animation.core.tween(200),
            label = "ring",
        )
    // 小勾：选中时在色盘中央淡入并从略小处放大，取消时淡出缩小；跟外形同步转正
    val check by
        animateFloatAsState(
            if (selected) 1f else 0f,
            when {
                reduce -> androidx.compose.animation.core.snap()
                selected -> androidx.compose.animation.core.tween(Choreo.CHECK_IN_MS, delayMillis = Choreo.CHECK_DELAY_MS, easing = Easing.emphasizedDecelerate)
                else -> androidx.compose.animation.core.tween(Choreo.CHECK_OUT_MS, easing = Easing.emphasizedAccelerate)
            },
            label = "check",
        )
    Column(
        modifier
            .selectable(
                selected = selected,
                interactionSource = source,
                indication = null,
                role = androidx.compose.ui.semantics.Role.RadioButton,
                onClick =
                    com.tomato.miaoji.ui.kit.tapped(com.tomato.miaoji.ui.kit.Buzz.Segment, onClick),
            )
            .padding(vertical = Space.s),
        horizontalAlignment = Alignment.CenterHorizontally,
    ) {
        Box(
            Modifier.size(60.dp)
                .pressScale(source, 0.9f)
                .graphicsLayer { rotationZ = 45f * morph }
                .clip(outer)
                .background(ring),
            contentAlignment = Alignment.Center,
        ) {
            Canvas(
                Modifier.size(44.dp).graphicsLayer { rotationZ = -45f * morph }.clip(CircleShape)
            ) {
                drawRect(scheme.primary, size = Size(size.width, size.height / 2))
                drawRect(
                    scheme.secondaryContainer,
                    Offset(0f, size.height / 2),
                    Size(size.width / 2, size.height / 2),
                )
                drawRect(
                    scheme.tertiaryContainer,
                    Offset(size.width / 2, size.height / 2),
                    Size(size.width / 2, size.height / 2),
                )
            }
            if (check > 0f)
                Box(
                    Modifier.graphicsLayer {
                            rotationZ = -45f * morph
                            alpha = check.coerceIn(0f, 1f)
                            val k = 0.6f + 0.4f * check
                            scaleX = k
                            scaleY = k
                        }
                        .size(26.dp)
                        .clip(CircleShape)
                        .background(scheme.primary),
                    contentAlignment = Alignment.Center,
                ) {
                    Icon(Icons.Rounded.Check, null, tint = scheme.onPrimary, modifier = Modifier.size(18.dp))
                }
            // 背景图取色的标记：未选中时常驻，选中后让位给对勾
            if (wallpaper && tick < 1f) {
                Box(
                    Modifier.graphicsLayer {
                            rotationZ = -45f * morph
                            alpha = (1f - tick).coerceIn(0f, 1f)
                        }
                        .size(24.dp)
                        .clip(CircleShape)
                        .background(scheme.surface.copy(alpha = 0.85f)),
                    contentAlignment = Alignment.Center,
                ) {
                    Icon(
                        Icons.Rounded.Wallpaper,
                        null,
                        tint = scheme.primary,
                        modifier = Modifier.size(16.dp),
                    )
                }
            }
        }
        Text(
            name,
            style = MaterialTheme.typography.labelLarge,
            color = if (selected) ui.onSurface else ui.onSurfaceVariant,
            fontWeight = if (selected) FontWeight.Bold else FontWeight.Medium,
            modifier = Modifier.padding(top = Space.s),
        )
    }
}

// 背景图：预览卡与全局背景走同一套渲染，遮罩拖动时实时生效；写笔记与笔记详情不显示背景图
@Composable
fun WallpaperPanel(s: Settings) {
    val app = MiaojiApp.instance
    val nav = com.tomato.miaoji.ui.LocalNav.current
    val scope = androidx.compose.runtime.rememberCoroutineScope()
    val scheme = MaterialTheme.colorScheme
    val buzz = com.tomato.miaoji.ui.kit.rememberBuzz()
    var busy by remember { androidx.compose.runtime.mutableStateOf(false) }
    var blur by
        remember(s.wallBlur) { androidx.compose.runtime.mutableFloatStateOf(s.wallBlur.toFloat()) }
    var dim by
        remember(s.wallDim) { androidx.compose.runtime.mutableFloatStateOf(s.wallDim.toFloat()) }
    val pick =
        androidx.activity.compose.rememberLauncherForActivityResult(
            androidx.activity.result.contract.ActivityResultContracts.PickVisualMedia()
        ) { uri ->
            if (uri == null) return@rememberLauncherForActivityResult
            busy = true
            scope.launch {
                runCatching { app.wallpaper.set(uri) }
                    .onSuccess { tint ->
                        app.prefs.update {
                            it.copy(
                                wallpaper = System.currentTimeMillis(),
                                wallHue = tint?.first ?: -1f,
                                wallSat = tint?.second ?: 0f,
                            )
                        }
                        buzz(com.tomato.miaoji.ui.kit.Buzz.Confirm)
                        nav.toast("背景图已更新")
                    }
                    .onFailure {
                        buzz(com.tomato.miaoji.ui.kit.Buzz.Error)
                        nav.toast("图片无法读取，请换一张")
                    }
                busy = false
            }
        }
    fun choose() =
        pick.launch(
            androidx.activity.result.PickVisualMediaRequest(
                androidx.activity.result.contract.ActivityResultContracts.PickVisualMedia.ImageOnly
            )
        )
    val has = s.wallpaper != 0L
    Column(Modifier.padding(horizontal = Space.l, vertical = Space.l)) {
        val source = remember { com.tomato.miaoji.ui.kit.HeldInteractionSource() }
        Box(
            Modifier.fillMaxWidth()
                .aspectRatio(if (has) 1.25f else 2.6f)
                .pressScale(source, 0.97f)
                .clip(RoundedCornerShape(Radius.xl))
                .border(1.dp, scheme.outlineVariant, RoundedCornerShape(Radius.xl))
                .clickable(
                    interactionSource = source,
                    indication = androidx.compose.material3.ripple(),
                ) {
                    if (!busy) choose()
                },
            contentAlignment = Alignment.Center,
        ) {
            if (has) {
                com.tomato.miaoji.ui.kit.WallView(
                    s.copy(wallDim = dim.toInt()),
                    Modifier.fillMaxSize(),
                )
                WallSample(Modifier.fillMaxSize())
            } else
                Column(
                    horizontalAlignment = Alignment.CenterHorizontally,
                    verticalArrangement = Arrangement.spacedBy(Space.s),
                ) {
                    Icon(
                        Icons.Rounded.AddPhotoAlternate,
                        null,
                        tint = scheme.primary,
                        modifier = Modifier.size(Dim.icon + Space.s),
                    )
                    Text(
                        "选择图片",
                        style = MaterialTheme.typography.titleMedium,
                        color = scheme.onSurface,
                    )
                }
            if (busy) com.tomato.miaoji.ui.kit.BusyBlock()
        }
        androidx.compose.animation.AnimatedVisibility(
            has,
            enter =
                androidx.compose.animation.expandVertically(Motion.sizeSpatial) +
                    androidx.compose.animation.fadeIn(Motion.defaultEffects()),
            exit =
                androidx.compose.animation.shrinkVertically(Motion.sizeSpatial) +
                    androidx.compose.animation.fadeOut(Motion.fastEffects()),
        ) {
            Column(
                Modifier.padding(top = Space.xl),
                verticalArrangement = Arrangement.spacedBy(Space.xl),
            ) {
                WallChoice("文字保护", com.tomato.miaoji.ui.kit.WallGuards, s.wallGuard) { v ->
                    app.prefs.update { it.copy(wallGuard = v) }
                }
                WallChoice("色调", com.tomato.miaoji.ui.kit.WallTones, s.wallTone) { v ->
                    app.prefs.update { it.copy(wallTone = v) }
                }
                WallChoice("取景", com.tomato.miaoji.ui.kit.WallFocus, s.wallFocus) { v ->
                    app.prefs.update { it.copy(wallFocus = v) }
                }
                Column {
                    WallSlider("模糊", "${blur.toInt()}", blur, 0f..100f, onChange = { blur = it }) {
                        app.prefs.update { it.copy(wallBlur = blur.toInt()) }
                    }
                    WallSlider("遮罩", "${dim.toInt()}%", dim, 0f..80f, onChange = { dim = it }) {
                        app.prefs.update { it.copy(wallDim = dim.toInt()) }
                    }
                }
                Row(
                    Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(Space.s),
                ) {
                    androidx.compose.material3.FilledTonalButton(
                        onClick = tapped { if (!busy) choose() },
                        modifier = Modifier.weight(1f),
                    ) {
                        Text("更换")
                    }
                    androidx.compose.material3.OutlinedButton(
                        onClick =
                            tapped {
                                buzz(com.tomato.miaoji.ui.kit.Buzz.Confirm)
                                app.wallpaper.clear()
                                app.prefs.update {
                                    it.copy(wallpaper = 0, wallAccent = false, wallHue = -1f)
                                }
                                nav.toast("已移除背景图")
                            },
                        modifier = Modifier.weight(1f),
                    ) {
                        Text("移除")
                    }
                }
            }
        }
    }
}

// 预览里的示意内容：与首页顶部相同的字号与色彩角色，用来直接判断文字是否清楚
@Composable
private fun WallSample(modifier: Modifier) {
    val scheme = MaterialTheme.colorScheme
    Column(modifier.padding(Space.l)) {
        Text(
            "喵记",
            style = MaterialTheme.typography.headlineMedium,
            fontWeight = FontWeight.Black,
            color = scheme.onSurface,
        )
        Spacer(Modifier.weight(1f))
        Text(
            "快捷条件",
            style = MaterialTheme.typography.titleSmall,
            color = scheme.primary,
            modifier = Modifier.padding(bottom = Space.s),
        )
        Box(
            Modifier.fillMaxWidth()
                .height(Space.x4)
                .clip(RoundedCornerShape(Radius.xl))
                .background(scheme.surfaceContainerHigh)
                .padding(horizontal = Space.l),
            contentAlignment = Alignment.CenterStart,
        ) {
            Text(
                "搜索笔记、待办或 #标签",
                style = MaterialTheme.typography.bodyMedium,
                color = scheme.onSurfaceVariant,
                maxLines = 1,
            )
        }
    }
}

private const val SliderStep = 5f

// 背景图的分段选项
@Composable
private fun WallChoice(
    label: String,
    options: List<String>,
    selected: Int,
    onSelect: (Int) -> Unit,
) {
    Column {
        PanelTitle(label)
        com.tomato.miaoji.ui.kit.ConnectedToggle(
            options.size,
            selected,
            onSelect,
            Modifier.fillMaxWidth(),
            fill = true,
            label = { options[it] },
        )
    }
}

@Composable
private fun WallSlider(
    label: String,
    value: String,
    v: Float,
    range: ClosedFloatingPointRange<Float>,
    onChange: (Float) -> Unit,
    onDone: () -> Unit,
) {
    Row(verticalAlignment = Alignment.CenterVertically) {
        Text(label, style = MaterialTheme.typography.titleMedium, modifier = Modifier.width(56.dp))
        val state = rememberSliderState(v, trackRange = range)
        val buzz = com.tomato.miaoji.ui.kit.rememberBuzz()
        // 每跨过 5 个刻度轻震一下，到达两端时再给一次段落震感
        Slider(
            state = state,
            onValueChange = {
                val before = (state.value / SliderStep).toInt()
                state.value = it
                onChange(it)
                if ((it / SliderStep).toInt() != before)
                    buzz(
                        if (it <= range.start || it >= range.endInclusive)
                            com.tomato.miaoji.ui.kit.Buzz.Segment
                        else com.tomato.miaoji.ui.kit.Buzz.Tick
                    )
            },
            onValueChangeFinished = onDone,
            modifier = Modifier.weight(1f).padding(horizontal = Space.s),
        )
        Text(
            value,
            style = MaterialTheme.typography.titleMedium,
            color = MaterialTheme.colorScheme.primary,
            modifier = Modifier.width(48.dp),
            textAlign = androidx.compose.ui.text.style.TextAlign.End,
        )
    }
}
