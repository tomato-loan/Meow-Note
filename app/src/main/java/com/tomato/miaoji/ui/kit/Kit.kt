package com.tomato.miaoji.ui.kit

import android.graphics.Bitmap
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.animateDpAsState
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.awaitEachGesture
import androidx.compose.foundation.gestures.awaitFirstDown
import androidx.compose.foundation.gestures.waitForUpOrCancellation
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.interaction.collectIsPressedAsState
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.RowScope
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.asPaddingValues
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.navigationBars
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.layout.windowInsetsPadding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.selection.selectable
import androidx.compose.foundation.selection.toggleable
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.ArrowBack
import androidx.compose.material.icons.automirrored.rounded.KeyboardArrowRight
import androidx.compose.material.icons.rounded.Check
import androidx.compose.material.icons.rounded.Close
import androidx.compose.material.icons.rounded.GridView
import androidx.compose.material.icons.rounded.ViewAgenda
import androidx.compose.material3.AlertDialogDefaults
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FilterChipDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.LargeTopAppBar
import androidx.compose.material3.LocalContentColor
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ProvideTextStyle
import androidx.compose.material3.Surface
import androidx.compose.material3.Switch
import androidx.compose.material3.SwitchDefaults
import androidx.compose.material3.Text
import androidx.compose.material3.ToggleButtonDefaults
import androidx.compose.material3.ToggleButtonSize
import androidx.compose.material3.TopAppBarDefaults
import androidx.compose.material3.TopAppBarScrollBehavior
import androidx.compose.material3.contentColorFor
import androidx.compose.material3.ripple
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.animation.togetherWith
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Shape
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.takeOrElse
import androidx.compose.ui.graphics.isSpecified
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.input.nestedscroll.nestedScroll
import androidx.compose.ui.input.pointer.PointerEventPass
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.role
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import com.tomato.miaoji.ui.LocalNav
import com.tomato.miaoji.ui.theme.Dim
import com.tomato.miaoji.ui.theme.Motion
import com.tomato.miaoji.ui.theme.Radius
import com.tomato.miaoji.ui.theme.Space
import kotlinx.coroutines.launch

// 按压时轻微缩放，表达操作反馈（震动由具体操作决定，按下本身不震）
@Composable
fun Modifier.pressScale(source: MutableInteractionSource, pressed: Float = 0.94f): Modifier {
    val p by source.collectIsPressedAsState()
    // 减少动态时不缩放，按压反馈交给波纹与颜色
    if (com.tomato.miaoji.ui.LocalReduceMotion.current) return this
    val s by animateFloatAsState(if (p) pressed else 1f, Motion.fastSpatial(), label = "press")
    return graphicsLayer {
        scaleX = s
        scaleY = s
    }
}

// 二级页面骨架：LargeTopAppBar 随内容滚动折叠成小标题栏，折叠后顶栏换成容器底色
@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun PageScaffold(
    title: String,
    modifier: Modifier = Modifier,
    actions: @Composable RowScope.() -> Unit = {},
    scrollable: Boolean = true,
    content: @Composable ColumnScope.() -> Unit,
) {
    val behavior = TopAppBarDefaults.exitUntilCollapsedScrollBehavior()
    val entrance = rememberEntrance()
    Column(
        modifier.fillMaxSize().background(pageColor()).nestedScroll(behavior.nestedScrollConnection)
    ) {
        CompositionLocalProvider(LocalEntrance provides entrance) {
            PageBar(title, behavior, actions)
            Box(Modifier.fillMaxSize(), contentAlignment = Alignment.TopCenter) {
                Column(
                    Modifier.widthIn(max = Space.readable)
                        .fillMaxWidth()
                        .pageIn()
                        .then(
                            if (scrollable) Modifier.verticalScroll(rememberScrollState())
                            else Modifier
                        )
                        .windowInsetsPadding(WindowInsets.navigationBars)
                ) {
                    Spacer(Modifier.size(Space.s))
                    content()
                    Spacer(Modifier.size(Space.x5))
                }
            }
        }
    }
}

// 列表型二级页面：同样的折叠顶栏，内容是一个懒加载交错网格，切换列数时条目保持组合不重建
@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun PageGridScaffold(
    title: String,
    columns: Int,
    modifier: Modifier = Modifier,
    actions: @Composable RowScope.() -> Unit = {},
    content: androidx.compose.foundation.lazy.staggeredgrid.LazyStaggeredGridScope.() -> Unit,
) {
    val state = androidx.compose.foundation.lazy.staggeredgrid.rememberLazyStaggeredGridState()
    val navBottom = WindowInsets.navigationBars.asPaddingValues().calculateBottomPadding()
    val behavior = TopAppBarDefaults.exitUntilCollapsedScrollBehavior()
    val entrance = rememberEntrance()
    Column(
        modifier.fillMaxSize().background(pageColor()).nestedScroll(behavior.nestedScrollConnection)
    ) {
        CompositionLocalProvider(LocalEntrance provides entrance) {
            PageBar(title, behavior, actions)
            Box(Modifier.fillMaxSize(), contentAlignment = Alignment.TopCenter) {
                androidx.compose.foundation.lazy.staggeredgrid.LazyVerticalStaggeredGrid(
                    columns =
                        androidx.compose.foundation.lazy.staggeredgrid.StaggeredGridCells.Fixed(
                            columns
                        ),
                    state = state,
                    modifier = Modifier.widthIn(max = Space.readable).fillMaxSize().pageIn(),
                    contentPadding =
                        PaddingValues(
                            start = Space.page,
                            end = Space.page,
                            top = Space.s,
                            bottom = Space.x5 + navBottom,
                        ),
                    verticalItemSpacing = Space.m,
                    horizontalArrangement = Arrangement.spacedBy(Space.m),
                    content = content,
                )
            }
        }
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun PageBar(
    title: String,
    behavior: TopAppBarScrollBehavior,
    actions: @Composable RowScope.() -> Unit,
) {
    val nav = LocalNav.current
    val scheme = MaterialTheme.colorScheme
    val backdrop = LocalBackdrop.current
    // 有背景图时顶栏本身透明，滚动后显出的是重绘背景图的玻璃层，而不是一整条纯色
    Box {
        if (backdrop)
            BarGlass(
                progress = { maxOf(behavior.state.collapsedFraction, behavior.state.overlappedFraction).coerceIn(0f, 1f) },
                modifier = Modifier.matchParentSize(),
            )
        LargeTopAppBar(
            title = {
                Text(
                    title,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                    modifier = Modifier.titleIn(),
                )
            },
            navigationIcon = {
                IconButton(onClick = tapped(Buzz.Back) { nav.back() }) {
                    Icon(Icons.AutoMirrored.Rounded.ArrowBack, "返回")
                }
            },
            actions = {
                Row(Modifier.toolsIn(), verticalAlignment = Alignment.CenterVertically) { actions() }
            },
            colors =
                TopAppBarDefaults.topAppBarColors(
                    containerColor = pageColor(),
                    scrolledContainerColor = if (backdrop) Color.Transparent else scheme.surfaceContainer,
                ),
            scrollBehavior = behavior,
        )
    }
}



@Composable
fun SectionLabel(text: String, modifier: Modifier = Modifier) {
    Text(
        text,
        style = MaterialTheme.typography.titleSmall,
        color = MaterialTheme.colorScheme.primary,
        modifier =
            modifier
                .entrance()
                .padding(
                    start = Space.content,
                    end = Space.page,
                    top = Space.xxl,
                    bottom = Space.s,
                ),
    )
}

// 分段列表组：每项独立成段，段间 2dp 间隙，整组外角大圆、内角小圆（M3 Expressive segmented list）
@Composable
fun Group(modifier: Modifier = Modifier, content: @Composable ColumnScope.() -> Unit) {
    Column(
        modifier
            .entrance()
            .padding(horizontal = Space.page)
            .fillMaxWidth()
            .clip(RoundedCornerShape(Radius.xl)),
        verticalArrangement = Arrangement.spacedBy(SegmentGap),
    ) {
        CompositionLocalProvider(LocalInGroup provides true) { content() }
    }
}

// 组内的非列表内容（面板、预览）用它取得同样的分段底色
@Composable
fun GroupItem(modifier: Modifier = Modifier, content: @Composable ColumnScope.() -> Unit) {
    Column(
        modifier.fillMaxWidth().clip(RoundedCornerShape(Radius.xs)).background(segmentColor()),
        content = content,
    )
}

val LocalInGroup = androidx.compose.runtime.staticCompositionLocalOf { false }

// 分段底色：页面上取 surfaceContainerLow，底部弹窗等已在容器上时由宿主换成更高一级
val LocalSegmentColor = androidx.compose.runtime.compositionLocalOf<Color?> { null }

@Composable
fun segmentColor(): Color =
    LocalSegmentColor.current ?: MaterialTheme.colorScheme.surfaceContainerLow

private val SegmentGap = Space.xxs

// 图标底座：色调容器内的图标，给列表项一个可辨认的视觉锚点
@Composable
fun IconTile(
    icon: ImageVector,
    tint: Color = MaterialTheme.colorScheme.onSecondaryContainer,
    container: Color = MaterialTheme.colorScheme.secondaryContainer,
    size: Dp = 40.dp,
    shape: Shape = RoundedCornerShape(Radius.m),
) {
    Box(
        Modifier.size(size).clip(shape).background(container),
        contentAlignment = Alignment.Center,
    ) {
        Icon(icon, null, tint = tint, modifier = Modifier.size(size * 0.5f))
    }
}

// 设置类列表项：左侧线性图标，右侧数值或箭头
@Composable
fun ListRow(
    title: String,
    icon: ImageVector? = null,
    value: String? = null,
    enabled: Boolean = true,
    danger: Boolean = false,
    trailing: (@Composable () -> Unit)? = null,
    feedback: Buzz? = Buzz.Tap,
    iconPainter: androidx.compose.ui.graphics.painter.Painter? = null,
    modifier: Modifier = Modifier,
    subtitle: String? = null,
    onClick: (() -> Unit)? = null,
) {
    val buzz = rememberBuzz()
    val source = remember { com.tomato.miaoji.ui.kit.HeldInteractionSource() }
    val action =
        if (onClick != null)
            Modifier.clickable(
                interactionSource = source,
                indication = ripple(),
                enabled = enabled,
                role = Role.Button,
            ) {
                feedback?.let(buzz)
                onClick()
            }
        else Modifier
    RowFrame(modifier.then(action), enabled, source) {
        icon?.let { RowIcon(it, danger, source) }
        if (icon == null && iconPainter != null)
            Icon(
                iconPainter,
                null,
                tint = MaterialTheme.colorScheme.onSurfaceVariant,
                modifier = Modifier.size(Dim.icon),
            )
        RowTitle(
            title,
            if (danger) MaterialTheme.colorScheme.error else MaterialTheme.colorScheme.onSurface,
            subtitle,
        )
        RowTrailing(
            value,
            trailing,
            showArrow = onClick != null && !danger && subtitle == null,
            source = source,
        )
    }
}

// 开关列表项：整行可切换，按压态同步给开关，滑块带勾或叉图标
@Composable
fun SwitchRow(
    title: String,
    checked: Boolean,
    icon: ImageVector? = null,
    enabled: Boolean = true,
    modifier: Modifier = Modifier,
    titleColor: Color = Color.Unspecified,
    container: Color = Color.Unspecified,
    onChange: (Boolean) -> Unit,
) {
    val buzz = rememberBuzz()
    val source = remember { com.tomato.miaoji.ui.kit.HeldInteractionSource() }
    val action =
        Modifier.toggleable(
            value = checked,
            interactionSource = source,
            indication = ripple(),
            enabled = enabled,
            role = Role.Switch,
        ) { v ->
            buzz(if (v) Buzz.On else Buzz.Off)
            onChange(v)
        }
    RowFrame(modifier.then(action), enabled, source, container) {
        icon?.let { RowIcon(it, false, source) }
        RowTitle(title, titleColor.takeOrElse { MaterialTheme.colorScheme.onSurface })
        Switch(
            checked = checked,
            onCheckedChange = null,
            enabled = enabled,
            interactionSource = source,

        )
    }
}

// 行外框：组内每行自带分段底色与小圆角，波纹落在段内；不可用时整行降低不透明度
@Composable
private fun RowFrame(
    action: Modifier,
    enabled: Boolean,
    source: MutableInteractionSource,
    container: Color = Color.Unspecified,
    content: @Composable RowScope.() -> Unit,
) {
    val alpha by
        animateFloatAsState(
            if (enabled) 1f else DisabledAlpha,
            Motion.defaultEffects(),
            label = "rowa",
        )
    // 按压改形：组内小圆角段按下长成大圆角，单独的行按下收紧，与后台列表行同一手感
    val inGroup = LocalInGroup.current
    val corner =
        if (inGroup) pressCorner(source, Radius.xs, Radius.lx)
        else pressCorner(source, Radius.lx, Radius.s)
    val segment =
        if (inGroup) Modifier.clip(RoundedCornerShape(corner)).background(segmentColor())
        // 单独成块、自带底色的行（如弹窗里的开关）：底色随圆角一起收紧
        else if (container.isSpecified) Modifier.clip(RoundedCornerShape(corner)).background(container)
        else Modifier.padding(horizontal = Space.xs).clip(RoundedCornerShape(corner))
    Row(
        Modifier.fillMaxWidth()
            .then(segment)
            .then(action)
            .heightIn(min = Dim.row)
            .padding(horizontal = Space.l, vertical = Space.s)
            .graphicsLayer { this.alpha = alpha },
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(Space.l),
        content = content,
    )
}

@Composable
private fun RowScope.RowTitle(title: String, color: Color, subtitle: String? = null) {
    Column(
        Modifier.weight(1f).padding(vertical = if (subtitle != null) Space.xs else 0.dp),
        verticalArrangement = Arrangement.spacedBy(Space.xxs),
    ) {
        Text(
            title,
            style = MaterialTheme.typography.bodyLarge,
            color = color,
            maxLines = 2,
            overflow = TextOverflow.Ellipsis,
        )
        if (subtitle != null)
            Text(
                subtitle,
                style = MaterialTheme.typography.bodyMedium,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                maxLines = 2,
                overflow = TextOverflow.Ellipsis,
            )
    }
}

// 列表图标：只留 24dp 线性图标，不加底座；按住整行时图标略放大、转一点，松手弹回
@Composable
private fun RowIcon(icon: ImageVector, danger: Boolean, source: MutableInteractionSource) {
    val scheme = MaterialTheme.colorScheme
    Icon(
        icon,
        null,
        tint = if (danger) scheme.error else scheme.onSurfaceVariant,
        modifier = Modifier.size(Dim.icon).iconPress(source),
    )
}

@Composable
private fun RowTrailing(
    value: String?,
    trailing: (@Composable () -> Unit)?,
    showArrow: Boolean,
    source: MutableInteractionSource? = null,
) {
    Row(verticalAlignment = Alignment.CenterVertically) {
        // 数值换了（字号、主题、缓存大小）时旧值向上滑走、新值从下面接上，看得出刚才那一下改到了哪里
        if (value != null)
            androidx.compose.animation.AnimatedContent(
                value,
                transitionSpec = { valueSwap() },
                contentAlignment = Alignment.CenterEnd,
                label = "rowValue",
            ) { v ->
                Text(
                    v,
                    style = MaterialTheme.typography.bodyMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                    modifier = Modifier.widthIn(max = ValueMaxWidth),
                )
            }
        when {
            trailing != null -> {
                if (value != null) Spacer(Modifier.size(Space.m))
                trailing()
            }
            showArrow ->
                Icon(
                    Icons.AutoMirrored.Rounded.KeyboardArrowRight,
                    null,
                    tint = MaterialTheme.colorScheme.outline,
                    modifier =
                        Modifier.padding(start = Space.xs)
                            .then(if (source != null) Modifier.nudgeOnPress(source) else Modifier),
                )
        }
    }
}

private const val DisabledAlpha = 0.38f

// 行尾数值替换：短距离上滑 + 淡入淡出，尺寸变化跟着弹簧走
fun androidx.compose.animation.AnimatedContentTransitionScope<String>.valueSwap():
    androidx.compose.animation.ContentTransform =
    (androidx.compose.animation.slideInVertically(Motion.fastSpatial()) { it / 2 } +
            androidx.compose.animation.fadeIn(Motion.fastEffects()))
        .togetherWith(
            androidx.compose.animation.slideOutVertically(Motion.fastSpatial()) { -it / 2 } +
                androidx.compose.animation.fadeOut(Motion.fastEffects())
        )
        .using(androidx.compose.animation.SizeTransform(clip = false))
private val ValueMaxWidth = 180.dp

// 头像：正圆裁切，按下时轻缩回应；描一圈淡色轮廓，白底头像也不会和卡片底色糊在一起
@Composable
fun Avatar(
    bitmap: Bitmap?,
    name: String,
    size: Dp,
    modifier: Modifier = Modifier,
    onClick: (() -> Unit)? = null,
) {
    val source = remember { com.tomato.miaoji.ui.kit.HeldInteractionSource() }
    Box(
        modifier
            .size(size)
            .then(if (onClick != null) Modifier.pressScale(source, AvatarPressed) else Modifier)
            .clip(CircleShape)
            .background(MaterialTheme.colorScheme.primaryContainer)
            .border(
                AvatarRing,
                MaterialTheme.colorScheme.outlineVariant.copy(alpha = AvatarRingAlpha),
                CircleShape,
            )
            .then(
                if (onClick != null)
                    Modifier.clickable(
                        interactionSource = source,
                        indication = androidx.compose.material3.ripple(),
                        onClick = tapped(action = onClick),
                    )
                else Modifier
            ),
        contentAlignment = Alignment.Center,
    ) {
        if (bitmap != null) {
            val img = remember(bitmap) { bitmap.asImageBitmap() }
            Image(img, "头像", contentScale = ContentScale.Crop, modifier = Modifier.fillMaxSize())
        } else {
            Text(
                name.trim().take(1).ifEmpty { "喵" },
                color = MaterialTheme.colorScheme.onPrimaryContainer,
                style =
                    if (size > 56.dp) MaterialTheme.typography.headlineMedium
                    else MaterialTheme.typography.titleMedium,
                fontWeight = FontWeight.Bold,
            )
        }
    }
}

// 任意图片裁成正圆头像（开发者页、登录页标志），按下时轻缩
@Composable
fun CookieImage(
    painter: androidx.compose.ui.graphics.painter.Painter,
    description: String?,
    size: Dp,
    modifier: Modifier = Modifier,
) {
    val source = remember { com.tomato.miaoji.ui.kit.HeldInteractionSource() }
    Image(
        painter,
        description,
        contentScale = ContentScale.Crop,
        modifier =
            modifier
                .size(size)
                .pressScale(source, AvatarPressed)
                .clip(CircleShape)
                .border(
                    AvatarRing,
                    MaterialTheme.colorScheme.outlineVariant.copy(alpha = AvatarRingAlpha),
                    CircleShape,
                )
                .clickable(interactionSource = source, indication = null) {},
    )
}

// 头像令牌：按压缩放、轮廓线宽与透明度
private const val AvatarPressed = 0.94f
private val AvatarRing = 1.dp
private const val AvatarRingAlpha = 0.6f

// 空状态：四角曲奇图形弹入并轻微回转，文案随后浮入；replay 传当前筛选等内容 key，换筛选时即使文案相同也重播
@Composable
fun EmptyState(
    icon: ImageVector,
    title: String,
    modifier: Modifier = Modifier,
    replay: Any? = null,
    compact: Boolean = false,
    action: (@Composable () -> Unit)? = null,
) {
    val reduce = com.tomato.miaoji.ui.LocalReduceMotion.current
    val blob = BlobShape
    val enter = remember(title, icon, replay) { Animatable(if (reduce) 1f else 0f) }
    val text = remember(title, icon, replay) { Animatable(if (reduce) 1f else 0f) }
    LaunchedEffect(title, icon, replay) {
        if (reduce) return@LaunchedEffect
        kotlinx.coroutines.coroutineScope {
            launch { enter.animateTo(1f, Motion.bouncy()) }
            launch {
                kotlinx.coroutines.delay(90)
                text.animateTo(1f, Motion.defaultSpatial())
            }
        }
    }
    if (compact) {
        // 横屏等矮屏：图标与文字并排，避免被底部操作栏挡住
        Row(
            modifier.fillMaxWidth().padding(horizontal = Space.page, vertical = Space.s),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(Space.m),
        ) {
            Box(
                Modifier.size(44.dp)
                    .graphicsLayer {
                        alpha = enter.value.coerceIn(0f, 1f)
                        scaleX = 0.6f + 0.4f * enter.value
                        scaleY = scaleX
                    }
                    .clip(blob)
                    .background(MaterialTheme.colorScheme.tertiaryContainer),
                contentAlignment = Alignment.Center,
            ) {
                Icon(
                    icon,
                    null,
                    tint = MaterialTheme.colorScheme.onTertiaryContainer,
                    modifier = Modifier.size(22.dp),
                )
            }
            Text(
                title,
                style = MaterialTheme.typography.titleMedium,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                modifier = Modifier.weight(1f).graphicsLayer { alpha = text.value.coerceIn(0f, 1f) },
            )
            action?.invoke()
        }
        return
    }
    Column(
        modifier.fillMaxWidth().padding(horizontal = Space.x4, vertical = Space.x6),
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.spacedBy(Space.xl),
    ) {
        Box(
            Modifier.size(104.dp)
                .graphicsLayer {
                    val v = enter.value
                    scaleX = 0.5f + 0.5f * v
                    scaleY = scaleX
                    rotationZ = (1f - v) * -60f
                    alpha = v.coerceIn(0f, 1f)
                }
                .clip(blob)
                .background(MaterialTheme.colorScheme.tertiaryContainer),
            contentAlignment = Alignment.Center,
        ) {
            Icon(
                icon,
                null,
                tint = MaterialTheme.colorScheme.onTertiaryContainer,
                modifier =
                    Modifier.size(44.dp).graphicsLayer { rotationZ = (1f - enter.value) * 60f },
            )
        }
        Text(
            title,
            style = MaterialTheme.typography.titleLarge,
            color = MaterialTheme.colorScheme.onSurface,
            textAlign = androidx.compose.ui.text.style.TextAlign.Center,
            modifier =
                Modifier.graphicsLayer {
                    alpha = text.value.coerceIn(0f, 1f)
                    translationY = (1f - text.value) * 16.dp.toPx()
                },
        )
        action?.invoke()
    }
}

// 统一对话框：按 AlertDialog 规范取形状、色彩和间距，最多两个按钮（右侧主按钮，左侧次按钮可为破坏性操作），返回键和点外部即取消
@OptIn(ExperimentalLayoutApi::class)
@Composable
fun MiaoDialog(
    onDismiss: () -> Unit,
    title: String,
    danger: Boolean = false,
    dismissible: Boolean = true,
    confirm: String? = null,
    dismiss: String? = "取消",
    dismissDanger: Boolean = false,
    onDismissButton: () -> Unit = {},
    check: () -> String? = { null },
    onConfirm: () -> Unit = {},
    content: @Composable ColumnScope.() -> Unit,
) {
    val scheme = MaterialTheme.colorScheme
    val buzz = rememberBuzz()
    val scope = androidx.compose.runtime.rememberCoroutineScope()
    val state = rememberOverlayState(onDismiss)
    val shake = remember { Animatable(0f) }
    var error by remember { mutableStateOf<String?>(null) }
    val shown = if (error != null) check() else null
    DialogFrame(state, dismissible) {
        Surface(
            shape = AlertDialogDefaults.shape,
            color = AlertDialogDefaults.containerColor,
            tonalElevation = AlertDialogDefaults.TonalElevation,
            modifier =
                Modifier.widthIn(min = DialogMinWidth, max = DialogMaxWidth).graphicsLayer {
                    // 打开按后台 Web 的 pop（.88 + 8dp 上浮），收起按 pop-out（只缩到 .96 淡出）
                    val v = state.progress.value
                    alpha = v.coerceIn(0f, 1f)
                    val from =
                        if (state.closing) com.tomato.miaoji.ui.theme.Choreo.POP_OUT_SCALE
                        else com.tomato.miaoji.ui.theme.Choreo.POP_SCALE
                    scaleX = from + (1f - from) * v
                    scaleY = scaleX
                    translationY =
                        if (state.closing) 0f
                        else (1f - v) * com.tomato.miaoji.ui.theme.Choreo.popRise.toPx()
                    translationX = shake.value
                },
        ) {
            CompositionLocalProvider(
                LocalEntrance provides rememberEntrance(),
                LocalDialogError provides (shown != null),
            ) {
                Column(Modifier.padding(Space.xxl)) {
                    Text(
                        title,
                        style = MaterialTheme.typography.headlineSmall,
                        color = AlertDialogDefaults.titleContentColor,
                        modifier = Modifier.entrance(Space.s),
                    )
                    Spacer(Modifier.size(Space.l))
                    CompositionLocalProvider(
                        LocalContentColor provides AlertDialogDefaults.textContentColor
                    ) {
                        ProvideTextStyle(MaterialTheme.typography.bodyMedium) {
                            Column(
                                Modifier.weight(1f, fill = false)
                                    .entrance(Space.s)
                                    .verticalScroll(rememberScrollState()),
                                content = content,
                            )
                        }
                    }
                    AnimatedVisibility(
                        shown != null,
                        enter =
                            fadeIn(Motion.fastEffects()) +
                                androidx.compose.animation.expandVertically(
                                    Motion.sizeSpatial,
                                    expandFrom = Alignment.Top,
                                ),
                        exit =
                            fadeOut(Motion.fastEffects()) +
                                androidx.compose.animation.shrinkVertically(
                                    Motion.sizeSpatial,
                                    shrinkTowards = Alignment.Top,
                                ),
                    ) {
                        Text(
                            shown.orEmpty(),
                            style = MaterialTheme.typography.bodyMedium,
                            color = scheme.error,
                            modifier = Modifier.padding(top = Space.m),
                        )
                    }
                    FlowRow(
                        Modifier.fillMaxWidth().entrance(Space.s).padding(top = Space.xxl),
                        horizontalArrangement = Arrangement.spacedBy(Space.s, Alignment.End),
                        verticalArrangement = Arrangement.spacedBy(Space.s),
                    ) {
                        if (dismiss != null)
                            TextButton(
                                onClick = {
                                    if (!state.closing) {
                                        if (dismissDanger) buzz(Buzz.Danger)
                                        state.close(onDismissButton)
                                    }
                                },
                                colors =
                                    if (dismissDanger)
                                        ButtonDefaults.textButtonColors(contentColor = scheme.error)
                                    else ButtonDefaults.textButtonColors(),
                            ) {
                                Text(dismiss, maxLines = 1, softWrap = false)
                            }
                        if (confirm != null)
                            Button(
                                onClick =
                                    tapped {
                                        if (state.closing) return@tapped
                                        val e = check()
                                        if (e != null) {
                                            error = e
                                            buzz(Buzz.Error)
                                            scope.launch {
                                                shake.snapTo(0f)
                                                shake.animateTo(
                                                    0f,
                                                    Motion.fastSpatial(),
                                                    initialVelocity = ShakeVelocity,
                                                )
                                            }
                                        } else {
                                            buzz(if (danger) Buzz.Danger else Buzz.Confirm)
                                            onConfirm()
                                            state.close()
                                        }
                                    },
                                colors =
                                    if (danger)
                                        ButtonDefaults.buttonColors(
                                            containerColor = scheme.error,
                                            contentColor = scheme.onError,
                                        )
                                    else ButtonDefaults.buttonColors(),
                            ) {
                                Text(confirm, maxLines = 1, softWrap = false)
                            }
                    }
                }
            }
        }
    }
}

// AlertDialog 规范宽度区间与校验失败时的横向初速度
val DialogMinWidth = 280.dp
val DialogMaxWidth = 560.dp
private const val ShakeVelocity = 2600f

@Composable
fun ConfirmDialog(
    title: String,
    text: String,
    confirm: String,
    danger: Boolean = false,
    dismiss: String = "取消",
    onDismiss: () -> Unit,
    onConfirm: () -> Unit,
) {
    MiaoDialog(
        onDismiss,
        title,
        danger,
        confirm = confirm,
        dismiss = dismiss,
        onConfirm = onConfirm,
    ) {
        Text(text)
    }
}

@Composable
fun InputDialog(
    title: String,
    initial: String = "",
    label: String,
    confirm: String = "保存",
    maxLength: Int = 20,
    keyboard: KeyboardType = KeyboardType.Text,
    validate: (String) -> String? = { null },
    onDismiss: () -> Unit,
    onConfirm: (String) -> Unit,
) {
    var v by rememberSaveable { mutableStateOf(initial) }
    val focus = remember { FocusRequester() }
    MiaoDialog(
        onDismiss,
        title,
        confirm = confirm,
        check = { if (v.isBlank()) "请填写$label" else validate(v.trim()) },
        onConfirm = { onConfirm(v.trim()) },
    ) {
        LaunchedEffect(Unit) { focus.requestFocus() }
        OutlinedTextField(
            v,
            { if (it.length <= maxLength) v = it.replace("\n", "") },
            label = { Text(label) },
            singleLine = true,
            isError = LocalDialogError.current,
            shape = RoundedCornerShape(Radius.l),
            keyboardOptions = KeyboardOptions(keyboardType = keyboard),
            modifier = Modifier.fillMaxWidth().focusRequester(focus),
        )
    }
}

@Composable
fun Tag(
    text: String,
    icon: ImageVector? = null,
    modifier: Modifier = Modifier,
    tint: Color = MaterialTheme.colorScheme.onSurfaceVariant,
) {
    Row(
        modifier
            .clip(RoundedCornerShape(Radius.s))
            .background(tint.copy(alpha = 0.12f))
            .padding(horizontal = Space.s, vertical = Space.xxs),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        if (icon != null) {
            Icon(icon, null, tint = tint, modifier = Modifier.size(Dim.iconXs))
            Spacer(Modifier.size(Space.xs))
        }
        Text(text, style = MaterialTheme.typography.labelMedium, color = tint, maxLines = 1)
    }
}

@Composable
fun FadeIn(visible: Boolean, content: @Composable () -> Unit) {
    AnimatedVisibility(
        visible,
        enter = fadeIn(Motion.defaultEffects()),
        exit = fadeOut(Motion.fastEffects()),
    ) {
        content()
    }
}

// 已播放过入场动效的条目；页面重建（如从编辑页返回）时不再重播
class RiseMemory {
    val seen = HashSet<Any>()
}

val LocalRiseMemory = androidx.compose.runtime.staticCompositionLocalOf<RiseMemory?> { null }

// 入场错峰：首次出现时自下而上浮入
@Composable
fun Modifier.rise(index: Int, key: Any = Unit, step: Int = 28, cap: Int = 8): Modifier {
    val reduce = com.tomato.miaoji.ui.LocalReduceMotion.current
    val memory = LocalRiseMemory.current
    val played = key != Unit && memory?.seen?.contains(key) == true
    val a = remember(key) { Animatable(if (reduce || played) 1f else 0f) }
    LaunchedEffect(key) {
        if (reduce || played) return@LaunchedEffect
        if (key != Unit) memory?.seen?.add(key)
        kotlinx.coroutines.delay(Motion.stagger(index, step, cap).toLong())
        a.animateTo(1f, Motion.defaultSpatial())
    }
    return graphicsLayer {
        val v = a.value
        alpha = v.coerceIn(0f, 1f)
        translationY = (1f - v) * 28.dp.toPx()
    }
}

val PagePadding = PaddingValues(horizontal = Space.page)

@Composable
fun CircleBadge(text: String, modifier: Modifier = Modifier) {
    Box(
        modifier
            .popIn(text)
            .clip(CircleShape)
            .background(MaterialTheme.colorScheme.primary)
            .padding(horizontal = Space.s, vertical = Space.xxs)
    ) {
        RollingText(
            text,
            style = MaterialTheme.typography.labelMedium.centeredDigits(),
            color = MaterialTheme.colorScheme.onPrimary,
            // 与汉字并排（“已选 2”）时数字做光学下移，和汉字的视觉中线对齐；纯数字时不移
            optical = text.any { !it.isDigit() && !it.isWhitespace() },
        )
    }
}

// 筛选 chip：选中与未选中都有可辨认的底色，颜色、圆角和字重一起过渡；长按另有操作时先于点按触发
@Composable
fun Pill(
    text: String,
    count: Int?,
    selected: Boolean,
    icon: ImageVector? = null,
    feedback: Buzz? = Buzz.Segment,
    onLongClick: (() -> Unit)? = null,
    onClick: () -> Unit,
) {
    val buzz = rememberBuzz()
    val c = selectionColors(selected)
    val corner by
        animateDpAsState(
            if (selected) Radius.m else ChipHeight / 2,
            Motion.fastSpatial(),
            label = "chipc",
        )
    val source = remember { com.tomato.miaoji.ui.kit.HeldInteractionSource() }
    val shape = RoundedCornerShape(corner)
    Row(
        Modifier.pickDip(selected)
            .pressScale(source, PressedScale)
            .onLongPress(
                onLongClick?.let { long ->
                    {
                        buzz(Buzz.Select)
                        long()
                    }
                }
            )
            .heightIn(min = ChipHeight)
            .clip(shape)
            .background(c.container)
            .selectable(
                selected,
                interactionSource = source,
                indication = ripple(),
                role = Role.Tab,
            ) {
                (if (selected) Buzz.Tap else feedback)?.let(buzz)
                onClick()
            }
            .padding(start = if (icon != null) Space.s else Space.l, end = Space.l),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        if (icon != null) {
            Icon(
                icon,
                null,
                tint = c.content,
                modifier = Modifier.size(FilterChipDefaults.IconSize),
            )
            Spacer(Modifier.width(Space.s))
        }
        Row {
            Text(
                text,
                style = MaterialTheme.typography.labelLarge,
                color = c.content,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
                modifier = Modifier.alignByBaseline(),
            )
            if (count != null)
                RollingNumber(
                    count.toLong(),
                    style = MaterialTheme.typography.labelLarge,
                    color = c.content.copy(alpha = CountAlpha),
                    modifier = Modifier.alignByBaseline().padding(start = Space.s),
                )
        }
    }
}

// 可选控件的统一配色：未选中取高一级容器色，在页面和分组底色上都看得清；两态之间按效果弹簧过渡
class SelectionColors(val container: Color, val content: Color)

@Composable
fun selectionColors(selected: Boolean): SelectionColors {
    val scheme = MaterialTheme.colorScheme
    val bg by
        animateColorAsState(
            if (selected) scheme.primary else scheme.surfaceContainerHigh,
            Motion.defaultEffects(),
            label = "selbg",
        )
    val fg by
        animateColorAsState(
            if (selected) scheme.onPrimary else scheme.onSurfaceVariant,
            Motion.defaultEffects(),
            label = "selfg",
        )
    return SelectionColors(bg, fg)
}

// 动作 chip：与筛选 chip 同高同行，描边区分于可选项
@Composable
fun ActionPill(text: String, icon: ImageVector? = null, onClick: () -> Unit) {
    val buzz = rememberBuzz()
    val source = remember { com.tomato.miaoji.ui.kit.HeldInteractionSource() }
    val scheme = MaterialTheme.colorScheme
    val shape = RoundedCornerShape(pressCorner(source, ChipHeight / 2, Radius.m))
    Row(
        Modifier.pressScale(source, PressedScale)
            .heightIn(min = ChipHeight)
            .clip(shape)
            .border(1.dp, scheme.outlineVariant, shape)
            .clickable(interactionSource = source, indication = ripple(), role = Role.Button) {
                buzz(Buzz.Tap)
                onClick()
            }
            .padding(start = if (icon != null) Space.m else Space.l, end = Space.l),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        if (icon != null) {
            Icon(
                icon,
                null,
                tint = scheme.primary,
                modifier = Modifier.size(FilterChipDefaults.IconSize),
            )
            Spacer(Modifier.width(Space.s))
        }
        Text(
            text,
            style = MaterialTheme.typography.labelLarge,
            color = scheme.onSurfaceVariant,
            maxLines = 1,
        )
    }
}

private val ChipHeight = Dim.chip
private const val PressedScale = 0.92f
private const val CountAlpha = 0.64f

// 长按：在点按之前拦截，触发后吞掉本次手势，避免松手再触发一次点击
fun Modifier.onLongPress(action: (() -> Unit)?): Modifier =
    if (action == null) this
    else
        pointerInput(action) {
            awaitEachGesture {
                awaitFirstDown(requireUnconsumed = false, pass = PointerEventPass.Initial)
                val up =
                    withTimeoutOrNull(viewConfiguration.longPressTimeoutMillis) {
                        waitForUpOrCancellation(PointerEventPass.Initial)
                    }
                if (up == null) {
                    action()
                    do {
                        val e = awaitPointerEvent(PointerEventPass.Initial)
                        e.changes.forEach { it.consume() }
                    } while (e.changes.any { it.pressed })
                }
            }
        }

// 多选一切换：M3 Expressive 相连按钮组，选中项由方变圆并填充强调色；fill 时各段等宽撑满整行
@OptIn(androidx.compose.material3.ExperimentalMaterial3ExpressiveApi::class)
@Composable
fun ConnectedToggle(
    count: Int,
    selected: Int,
    onSelect: (Int) -> Unit,
    modifier: Modifier = Modifier,
    size: ToggleButtonSize = ToggleButtonDefaults.size,
    checkedColor: Color = Color.Unspecified,
    checkedContentColor: Color = Color.Unspecified,
    fill: Boolean = false,
    label: (Int) -> String,
    icon: ((Int) -> ImageVector)? = null,
) {
    val buzz = rememberBuzz()
    val scheme = MaterialTheme.colorScheme
    val compact = size == ToggleButtonSize.ExtraSmall
    val height = if (compact) Dim.chip else Dim.touch
    val colors =
        androidx.compose.material3.ToggleButtonDefaults.colors(
            containerColor = scheme.surfaceContainerHigh,
            contentColor = scheme.onSurfaceVariant,
            checkedContainerColor = checkedColor.takeOrElse { scheme.primary },
            checkedContentColor =
                checkedContentColor.takeOrElse {
                    if (checkedColor == Color.Unspecified) scheme.onPrimary
                    else scheme.contentColorFor(checkedColor)
                },
        )
    val sources = remember(count) { List(count) { com.tomato.miaoji.ui.kit.HeldInteractionSource() } }
    Row(
        modifier.then(if (fill) Modifier.fillMaxWidth() else Modifier),
        horizontalArrangement =
            Arrangement.spacedBy(
                androidx.compose.material3.ButtonGroupDefaults.ConnectedSpaceBetween
            ),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        repeat(count) { i ->
            val on = selected == i
            androidx.compose.material3.ToggleButton(
                checked = on,
                onCheckedChange = {
                    if (!on) {
                        buzz(Buzz.Segment)
                        onSelect(i)
                    } else buzz(Buzz.Tap)
                },
                shapes = connectedShapes(i, count, compact),
                interactionSource = sources[i],
                colors = colors,
                contentPadding = PaddingValues(horizontal = if (compact) Space.m else Space.l),
                modifier =
                    (if (fill) Modifier.weight(1f) else Modifier)
                        .pressScale(sources[i], ConnectedPressScale)
                        .pickDip(on)
                        .heightIn(min = height)
                        .semantics {
                        role = Role.RadioButton
                        if (icon != null) contentDescription = label(i)
                    },
            ) {
                if (icon != null) Icon(icon(i), null, modifier = Modifier.size(Dim.iconS))
                else {
                    // 选中只靠填色与由方变圆表达，不再长出对勾
                    Text(
                        label(i),
                        style = MaterialTheme.typography.labelLarge,
                        maxLines = 1,
                        softWrap = false,
                    )
                }
            }
        }
    }
}

// 相连按钮组的三态外形（M3 Expressive connected button group）：
// 静止时外侧整圆、内侧 14dp 大圆角（原 8dp），按下时整段收成 10dp 的软方块并略微压扁，
// 选中后长成完整胶囊；三态之间由 ToggleButton 用运动方案的快速空间弹簧形变，松手带回弹
private const val ConnectedPressScale = 0.92f

@OptIn(androidx.compose.material3.ExperimentalMaterial3ExpressiveApi::class)
internal fun connectedShapes(
    i: Int,
    count: Int,
    compact: Boolean,
): androidx.compose.material3.ToggleButtonShapes {
    val inner = if (compact) 10.dp else 14.dp
    val pressed = if (compact) 8.dp else 10.dp
    val full = androidx.compose.foundation.shape.CornerSize(50)
    val innerC = androidx.compose.foundation.shape.CornerSize(inner)
    val rest =
        when {
            count == 1 -> RoundedCornerShape(50)
            i == 0 -> RoundedCornerShape(full, innerC, innerC, full)
            i == count - 1 -> RoundedCornerShape(innerC, full, full, innerC)
            else -> RoundedCornerShape(inner)
        }
    return androidx.compose.material3.ToggleButtonShapes(
        shape = rest,
        pressedShape = RoundedCornerShape(pressed),
        checkedShape = RoundedCornerShape(50),
    )
}

// 宫格与列表切换：两段图标的相连按钮组
@Composable
fun LayoutToggle(grid: Boolean, onChange: (Boolean) -> Unit) {
    val modes = listOf(true to Icons.Rounded.GridView, false to Icons.Rounded.ViewAgenda)
    ConnectedToggle(
        count = 2,
        selected = if (grid) 0 else 1,
        onSelect = { onChange(modes[it].first) },
        modifier = Modifier.padding(end = Space.s),
        size = ToggleButtonSize.ExtraSmall,
        label = { if (modes[it].first) "宫格" else "列表" },
        icon = { modes[it].second },
    )
}
