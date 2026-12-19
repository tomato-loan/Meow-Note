package com.tomato.miaoji.ui.screens

import android.graphics.Bitmap
import android.net.Uri
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.PickVisualMediaRequest
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.core.LinearEasing
import androidx.compose.animation.core.RepeatMode
import androidx.compose.animation.core.animateDpAsState
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.togetherWith
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.navigationBars
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.layout.windowInsetsPadding
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.ArrowBack
import androidx.compose.material.icons.rounded.Check
import androidx.compose.material.icons.rounded.PhotoCamera
import androidx.compose.material.icons.rounded.PhotoLibrary
import androidx.compose.material3.Button
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FilledTonalButton
import androidx.compose.material3.FilterChip
import androidx.compose.material3.FilterChipDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.material3.TextField
import androidx.compose.material3.TextFieldDefaults
import androidx.compose.material3.TopAppBarDefaults
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.produceState
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.drawWithContent
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.input.nestedscroll.nestedScroll
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.semantics.LiveRegionMode
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.liveRegion
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.core.content.FileProvider
import com.tomato.miaoji.MiaojiApp
import com.tomato.miaoji.data.Blocks
import com.tomato.miaoji.data.Note
import com.tomato.miaoji.data.Ocr
import com.tomato.miaoji.ui.LocalNav
import com.tomato.miaoji.ui.LocalReduceMotion
import com.tomato.miaoji.ui.Route
import com.tomato.miaoji.ui.kit.Busy
import com.tomato.miaoji.ui.kit.Buzz
import com.tomato.miaoji.ui.kit.MiaoSheet
import com.tomato.miaoji.ui.kit.PageBar
import com.tomato.miaoji.ui.kit.pageColor
import com.tomato.miaoji.ui.kit.pressScale
import com.tomato.miaoji.ui.kit.rememberBuzz
import com.tomato.miaoji.ui.kit.rememberSheetState
import com.tomato.miaoji.ui.kit.tapped
import com.tomato.miaoji.ui.theme.Dim
import com.tomato.miaoji.ui.theme.Duration
import com.tomato.miaoji.ui.theme.Motion
import com.tomato.miaoji.ui.theme.Radius
import com.tomato.miaoji.ui.theme.Space
import java.io.File
import kotlinx.coroutines.launch

// 识别流程的阶段：选图 → 识别中 → 结果（或没认出字、出错）
private enum class ScanPhase {
    Start,
    Busy,
    Result,
    Empty,
    Error,
}

// 拍照识字页：拍纸质笔记、白板或书页，识别成文字，校对后存成一条笔记
@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun ScanScreen(route: Route.Scan) {
    val app = MiaojiApp.instance
    val nav = LocalNav.current
    val buzz = rememberBuzz()
    val behavior = TopAppBarDefaults.pinnedScrollBehavior()
    BoxWithConstraints(Modifier.fillMaxSize()) {
        // 屏幕矮（手机横放、分屏）时用小标题栏，把高度留给照片和识别出的文字
        val short = maxHeight < ShortPage
        androidx.compose.foundation.layout.Column(
            Modifier.fillMaxSize()
                .background(pageColor())
                .nestedScroll(behavior.nestedScrollConnection)
                .testTag("scan_page")
        ) {
            if (short)
                androidx.compose.material3.TopAppBar(
                    title = { Text("拍照识字", maxLines = 1) },
                    navigationIcon = {
                        androidx.compose.material3.IconButton(
                            onClick = tapped(Buzz.Back) { nav.back() }
                        ) {
                            Icon(Icons.AutoMirrored.Rounded.ArrowBack, "返回")
                        }
                    },
                    colors = TopAppBarDefaults.topAppBarColors(containerColor = pageColor()),
                )
            else PageBar("拍照识字", behavior) {}
            ScanFlow(
                auto = route.auto,
                confirmLabel = "存为笔记",
                confirmTag = "scan_save",
                modifier = Modifier.weight(1f),
            ) { text, image, attach ->
                val first = text.lineSequence().first().trim().removePrefix("## ").trim()
                val titled = first.length <= ScanTitleMax && text.lines().size > 1
                val body = buildString {
                    append(if (titled) text.substringAfter('\n').trim() else text)
                    if (attach && image.isNotEmpty()) append("\n\n![img]($image)")
                    append("\n\n#拍照识字")
                }
                val n = Note(title = if (titled) first else "", body = body)
                app.store.saveNote(n)
                app.prefs.addWords(Blocks.wordCount(n))
                app.prefs.touchDay()
                app.log("拍照识字存入笔记 ${n.id}")
                buzz(Buzz.Confirm)
                nav.replace(Route.Editor(n.id, "scan"))
                nav.toast("已存为笔记")
            }
        }
    }
}

// 编辑器里的拍照识字：识别后把文字（可连同原图）插到光标处
@Composable
fun ScanSheet(onDismiss: () -> Unit, onInsert: (text: String, image: String) -> Unit) {
    val sheet = rememberSheetState(onDismiss)
    MiaoSheet(sheet, Modifier.testTag("scan_sheet")) {
        BoxWithConstraints(Modifier.fillMaxWidth()) {
            Column(Modifier.fillMaxWidth().height(maxHeight.coerceAtMost(SheetHeight))) {
                Text(
                    "拍照识字",
                    style = MaterialTheme.typography.titleLarge,
                    modifier =
                        Modifier.padding(horizontal = Space.page + Space.xs, vertical = Space.xs),
                )
                ScanFlow(
                    auto = false,
                    confirmLabel = "插入笔记",
                    confirmTag = "scan_insert",
                    defaultAttach = false,
                    modifier = Modifier.weight(1f),
                ) { text, image, attach ->
                    sheet.close { onInsert(text, if (attach) image else "") }
                }
            }
        }
    }
}

// 识字流程本体：页面与编辑器弹窗共用。照片框是这一页唯一的主角：选图时是取景框，识别时扫过一道光，出结果后收成一条缩略图让位给文字
@Composable
private fun ScanFlow(
    auto: Boolean,
    confirmLabel: String,
    confirmTag: String,
    modifier: Modifier = Modifier,
    defaultAttach: Boolean = true,
    onConfirm: (text: String, image: String, attach: Boolean) -> Unit,
) {
    val app = MiaojiApp.instance
    val nav = LocalNav.current
    val ctx = LocalContext.current
    val scope = rememberCoroutineScope()
    val buzz = rememberBuzz()
    var phase by rememberSaveable { mutableStateOf(ScanPhase.Start) }
    var image by rememberSaveable { mutableStateOf("") }
    var text by rememberSaveable { mutableStateOf("") }
    var error by rememberSaveable { mutableStateOf("") }
    var device by rememberSaveable { mutableStateOf(false) }
    var attach by rememberSaveable { mutableStateOf(defaultAttach) }
    var cameraUri by rememberSaveable { mutableStateOf<String?>(null) }
    var autoLaunched by rememberSaveable { mutableStateOf(false) }
    var photoOpen by rememberSaveable { mutableStateOf(false) }

    fun accept(uri: Uri) {
        image = ""
        text = ""
        photoOpen = false
        phase = ScanPhase.Busy
        scope.launch {
            runCatching { app.media.import(uri) }
                .onSuccess { image = it }
                .onFailure {
                    error = "这张图片读不出来，换一张试试"
                    phase = ScanPhase.Error
                }
        }
    }

    val takePhoto =
        rememberLauncherForActivityResult(ActivityResultContracts.TakePicture()) { ok ->
            val uri = cameraUri?.let(Uri::parse)
            if (ok && uri != null) accept(uri)
        }
    val pick =
        rememberLauncherForActivityResult(ActivityResultContracts.PickVisualMedia()) { uri ->
            if (uri != null) accept(uri)
        }

    fun camera() {
        val f = File(ctx.cacheDir, "camera").apply { mkdirs() }.let { File(it, "scan.jpg") }
        val uri = FileProvider.getUriForFile(ctx, ctx.packageName + ".files", f)
        cameraUri = uri.toString()
        runCatching { takePhoto.launch(uri) }.onFailure { nav.toast("没有找到相机应用，请从相册选一张照片") }
    }
    fun album() = runCatching {
        pick.launch(PickVisualMediaRequest(ActivityResultContracts.PickVisualMedia.ImageOnly))
    }.onFailure { nav.toast("没有找到可选照片的应用") }

    // 从悬浮球或快捷方式进来时直接打开相机，少点一下
    LaunchedEffect(Unit) {
        if (auto && !autoLaunched && phase == ScanPhase.Start) {
            autoLaunched = true
            camera()
        }
    }

    // 识别：图片已存入附件目录后在后台识别；进程被回收后回到“识别中”会重新识别
    LaunchedEffect(phase, image) {
        if (phase != ScanPhase.Busy || image.isEmpty()) return@LaunchedEffect
        val bmp = app.media.load(image, OcrMaxSide)
        if (bmp == null) {
            error = "这张图片读不出来，换一张试试"
            phase = ScanPhase.Error
            return@LaunchedEffect
        }
        val cloud = app.prefs.settings.value.cloudOcr
        runCatching { Ocr.recognize(ctx, bmp, cloud) { app.log(it) } }
            .onFailure { if (it is kotlinx.coroutines.CancellationException) throw it }
            .onSuccess { r ->
                text = r.text
                device = cloud && r.source == Ocr.Source.Device
                phase = if (r.text.isBlank()) ScanPhase.Empty else ScanPhase.Result
                buzz(if (r.text.isBlank()) Buzz.Error else Buzz.Confirm)
            }
            .onFailure {
                app.log("拍照识字失败：${it.javaClass.simpleName} ${it.message}")
                error = "识别没有完成，请再试一次"
                phase = ScanPhase.Error
            }
    }

    val scheme = MaterialTheme.colorScheme
    Column(modifier.fillMaxWidth().imePadding().windowInsetsPadding(WindowInsets.navigationBars)) {
        BoxWithConstraints(
            Modifier.weight(1f).fillMaxWidth(),
            contentAlignment = Alignment.TopCenter,
        ) {
            val full = maxHeight - Space.l
            val wide = maxWidth > maxHeight
            // 照片框高度：选图和识别时占满，出结果后收成一条（点一下展开看原图）
            val target =
                when (phase) {
                    ScanPhase.Start -> full
                    ScanPhase.Busy -> (full - BusyRow).coerceAtLeast(StripHeight)
                    ScanPhase.Result -> if (photoOpen) full else StripHeight
                    ScanPhase.Empty,
                    ScanPhase.Error -> (full * 0.55f).coerceAtLeast(StripHeight)
                }
            val reduce = LocalReduceMotion.current
            // 横屏且矮（如手机横放）：照片放左边，文字放右边，避免文字只剩一行
            val side = wide && maxHeight < SideBySideBelow
            val frameH by
                animateDpAsState(
                    if (side) full else target,
                    if (reduce) androidx.compose.animation.core.snap() else Motion.defaultSpatial(),
                    label = "frame",
                )
            val frame: @Composable () -> Unit = {
                PhotoFrame(
                    image = image,
                    scanning = phase == ScanPhase.Busy,
                    height = frameH,
                    onClick =
                        when (phase) {
                            ScanPhase.Start -> ({ camera() })
                            ScanPhase.Result -> ({ photoOpen = !photoOpen })
                            else -> null
                        },
                    clickLabel =
                        when (phase) {
                            ScanPhase.Start -> "拍照"
                            ScanPhase.Result -> if (photoOpen) "收起原图" else "查看原图"
                            else -> null
                        },
                ) {
                    if (phase == ScanPhase.Start) Shutter(wide)
                }
            }
            val body: @Composable (Modifier) -> Unit = { bodyModifier ->
                AnimatedContent(
                    targetState = phase,
                    transitionSpec = {
                        fadeIn(Motion.defaultEffects()).togetherWith(fadeOut(Motion.fastEffects()))
                    },
                    label = "scanBody",
                    modifier = bodyModifier,
                ) { p ->
                    when (p) {
                        ScanPhase.Start -> Spacer(Modifier.height(0.dp))
                        ScanPhase.Busy ->
                            Row(
                                Modifier.fillMaxWidth()
                                    .padding(horizontal = Space.content, vertical = Space.l)
                                    .semantics { liveRegion = LiveRegionMode.Polite },
                                verticalAlignment = Alignment.CenterVertically,
                            ) {
                                Busy(size = Dim.icon)
                                Spacer(Modifier.width(Space.m))
                                Text(
                                    "正在识别文字",
                                    style = MaterialTheme.typography.titleMedium,
                                    modifier = Modifier.testTag("scan_busy"),
                                )
                            }
                        ScanPhase.Result ->
                            Column(Modifier.fillMaxSize()) {
                                Text(
                                    if (device)
                                        "认出 ${Blocks.wordCount(Note(body = text))} 字，没连上网，用的本机识别"
                                    else "认出 ${Blocks.wordCount(Note(body = text))} 字",
                                    style = MaterialTheme.typography.bodyMedium,
                                    color = scheme.onSurfaceVariant,
                                    modifier =
                                        Modifier.padding(
                                                start = Space.content,
                                                end = Space.page,
                                                top = Space.l,
                                                bottom = Space.s,
                                            )
                                            .testTag("scan_count")
                                            .semantics { liveRegion = LiveRegionMode.Polite },
                                )
                                TextField(
                                    text,
                                    { text = it.take(ScanMaxChars) },
                                    textStyle = MaterialTheme.typography.bodyLarge,
                                    shape = RoundedCornerShape(Radius.l),
                                    colors =
                                        TextFieldDefaults.colors(
                                            focusedIndicatorColor = Color.Transparent,
                                            unfocusedIndicatorColor = Color.Transparent,
                                            focusedContainerColor = scheme.surfaceContainerHigh,
                                            unfocusedContainerColor = scheme.surfaceContainerHigh,
                                        ),
                                    modifier =
                                        Modifier.padding(horizontal = Space.page)
                                            .fillMaxWidth()
                                            .weight(1f)
                                            .heightIn(min = TextMin)
                                            .semantics { contentDescription = "识别出的文字，可直接修改" }
                                            .testTag("scan_text"),
                                )
                            }
                        ScanPhase.Empty,
                        ScanPhase.Error ->
                            Column(Modifier.fillMaxWidth()) {
                                Text(
                                    if (p == ScanPhase.Empty) "没认出文字" else error,
                                    style = MaterialTheme.typography.titleLarge,
                                    modifier =
                                        Modifier.padding(
                                                start = Space.content,
                                                end = Space.page,
                                                top = Space.xl,
                                            )
                                            .testTag("scan_empty"),
                                )
                                if (p == ScanPhase.Empty)
                                    Text(
                                        "让文字占满画面、光线亮一些、手机放平再拍",
                                        style = MaterialTheme.typography.bodyLarge,
                                        color = scheme.onSurfaceVariant,
                                        modifier =
                                            Modifier.padding(
                                                start = Space.content,
                                                end = Space.page,
                                                top = Space.s,
                                            ),
                                    )
                            }
                    }
                }
            }
            if (side)
                Row(
                    Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(Space.m),
                ) {
                    Box(Modifier.weight(0.42f)) { frame() }
                    Column(Modifier.weight(0.58f).height(full)) {
                        body(Modifier.weight(1f, fill = phase == ScanPhase.Result))
                    }
                }
            else
                Column(Modifier.widthIn(max = Space.readable).fillMaxWidth()) {
                    frame()
                    body(Modifier.weight(1f, fill = phase == ScanPhase.Result && !photoOpen))
                }
        }

        // 底部操作区：始终在拇指够得到的位置，键盘弹出时跟着上移
        Column(
            Modifier.widthIn(max = Space.readable)
                .fillMaxWidth()
                .align(Alignment.CenterHorizontally)
                .padding(horizontal = Space.page, vertical = Space.m)
        ) {
            when (phase) {
                ScanPhase.Start ->
                    FilledTonalButton(
                        onClick = tapped { album() },
                        modifier =
                            Modifier.fillMaxWidth().heightIn(min = Dim.dial).testTag("scan_album"),
                    ) {
                        Icon(Icons.Rounded.PhotoLibrary, null, Modifier.size(Dim.iconS))
                        Spacer(Modifier.size(Space.s))
                        Text("从相册选", style = MaterialTheme.typography.titleMedium)
                    }
                // 识别中可以随时放弃，回到拍照（识别在 LaunchedEffect 里，换了阶段就会自动停下）
                ScanPhase.Busy ->
                    FilledTonalButton(
                        onClick =
                            tapped {
                                image = ""
                                text = ""
                                phase = ScanPhase.Start
                            },
                        modifier =
                            Modifier.fillMaxWidth().heightIn(min = Dim.dial).testTag("scan_cancel"),
                    ) {
                        Text("取消识别", style = MaterialTheme.typography.titleMedium)
                    }
                ScanPhase.Result -> {
                    FilterChip(
                        selected = attach,
                        onClick = tapped(if (attach) Buzz.Off else Buzz.On) { attach = !attach },
                        label = { Text("附上原图") },
                        leadingIcon =
                            if (attach)
                                ({
                                    Icon(
                                        Icons.Rounded.Check,
                                        null,
                                        Modifier.size(FilterChipDefaults.IconSize),
                                    )
                                })
                            else null,
                        modifier =
                            Modifier.padding(bottom = Space.s)
                                .heightIn(min = Dim.touch)
                                .testTag("scan_attach"),
                    )
                    Row(horizontalArrangement = Arrangement.spacedBy(Space.m)) {
                        FilledTonalButton(
                            onClick = tapped { camera() },
                            modifier =
                                Modifier.weight(1f).heightIn(min = Dim.dial).testTag("scan_retake"),
                        ) {
                            Text("重拍", style = MaterialTheme.typography.titleMedium)
                        }
                        Button(
                            onClick =
                                tapped {
                                    text
                                        .trim()
                                        .takeIf { it.isNotEmpty() }
                                        ?.let { onConfirm(it, image, attach) }
                                },
                            enabled = text.isNotBlank(),
                            modifier =
                                Modifier.weight(1f).heightIn(min = Dim.dial).testTag(confirmTag),
                        ) {
                            Text(confirmLabel, style = MaterialTheme.typography.titleMedium)
                        }
                    }
                }
                ScanPhase.Empty,
                ScanPhase.Error ->
                    Row(horizontalArrangement = Arrangement.spacedBy(Space.m)) {
                        FilledTonalButton(
                            onClick = tapped { album() },
                            modifier =
                                Modifier.weight(1f)
                                    .heightIn(min = Dim.dial)
                                    .testTag("scan_album_again"),
                        ) {
                            Text("从相册选", style = MaterialTheme.typography.titleMedium)
                        }
                        Button(
                            onClick = tapped { camera() },
                            modifier =
                                Modifier.weight(1f).heightIn(min = Dim.dial).testTag("scan_retake"),
                        ) {
                            Text("重拍", style = MaterialTheme.typography.titleMedium)
                        }
                    }
            }
        }
    }
}

// 快门：外圈描边、内圈实心，像相机的快门键；矮屏时缩小
@Composable
private fun Shutter(compact: Boolean) {
    val scheme = MaterialTheme.colorScheme
    val d = if (compact) ShutterSize * 0.75f else ShutterSize
    Column(
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.spacedBy(Space.m),
    ) {
        Box(
            Modifier.size(d)
                .border(ShutterRing, scheme.primary, CircleShape)
                .padding(ShutterRing + Space.xs)
                .clip(CircleShape)
                .background(scheme.primary),
            contentAlignment = Alignment.Center,
        ) {
            Icon(
                Icons.Rounded.PhotoCamera,
                null,
                tint = scheme.onPrimary,
                modifier = Modifier.size(Dim.icon),
            )
        }
        Text("拍照", style = MaterialTheme.typography.titleMedium, color = scheme.onSurface)
    }
}

// 照片框：四个角是取景框的折角；有照片时铺满，识别时一道主色光带上下扫过（系统关闭动画时不扫）
@Composable
private fun PhotoFrame(
    image: String,
    scanning: Boolean,
    height: Dp,
    onClick: (() -> Unit)?,
    clickLabel: String?,
    content: @Composable () -> Unit,
) {
    val scheme = MaterialTheme.colorScheme
    val bmp by
        produceState<Bitmap?>(null, image) {
            value = if (image.isEmpty()) null else MiaojiApp.instance.media.load(image, PreviewPx)
        }
    val reduce = LocalReduceMotion.current
    val sweep =
        if (scanning && !reduce) {
            val t = rememberInfiniteTransition(label = "scanSweep")
            t.animateFloat(
                    0f,
                    1f,
                    infiniteRepeatable(
                        tween(Duration.extraLong2 * 2, easing = LinearEasing),
                        RepeatMode.Reverse,
                    ),
                    label = "sweep",
                )
                .value
        } else -1f
    val src = remember { MutableInteractionSource() }
    val corner = if (bmp == null) scheme.primary else Color.White
    Box(
        Modifier.padding(horizontal = Space.page)
            .fillMaxWidth()
            .height(height)
            .then(if (onClick != null) Modifier.pressScale(src, FramePressed) else Modifier)
            .clip(RoundedCornerShape(Radius.xxl))
            .background(scheme.surfaceContainerHigh)
            .then(
                if (onClick != null)
                    Modifier.clickable(
                        src,
                        androidx.compose.material3.ripple(),
                        role = Role.Button,
                        onClickLabel = clickLabel,
                        onClick = tapped(action = onClick),
                    )
                else Modifier
            )
            .drawWithContent {
                drawContent()
                if (sweep >= 0f) {
                    val band = size.height * ScanBand
                    val y = -band + (size.height + band) * sweep
                    drawRect(
                        Brush.verticalGradient(
                            listOf(
                                Color.Transparent,
                                scheme.primary.copy(alpha = ScanBandAlpha),
                                Color.Transparent,
                            ),
                            startY = y,
                            endY = y + band,
                        ),
                        topLeft = Offset(0f, y),
                        size = Size(size.width, band),
                    )
                }
                // 取景折角：只在还没选照片时画，表示“点这里拍”；有了照片就不压在照片上
                if (bmp == null && size.height > CornerMinHeight.toPx()) {
                    val inset = CornerInset.toPx()
                    val len = CornerLen.toPx()
                    val w = CornerStroke.toPx()
                    val st = Stroke(w, cap = StrokeCap.Round)
                    val c = corner.copy(alpha = if (bmp == null) 1f else 0.9f)
                    listOf(
                            Offset(inset, inset) to Offset(1f, 1f),
                            Offset(size.width - inset, inset) to Offset(-1f, 1f),
                            Offset(inset, size.height - inset) to Offset(1f, -1f),
                            Offset(size.width - inset, size.height - inset) to Offset(-1f, -1f),
                        )
                        .forEach { (o, d) ->
                            val path =
                                androidx.compose.ui.graphics.Path().apply {
                                    moveTo(o.x, o.y + d.y * len)
                                    lineTo(o.x, o.y)
                                    lineTo(o.x + d.x * len, o.y)
                                }
                            drawPath(path, c, style = st)
                        }
                }
            }
            .testTag("scan_photo"),
        contentAlignment = Alignment.Center,
    ) {
        bmp?.let {
            Image(
                it.asImageBitmap(),
                "要识别的照片",
                Modifier.fillMaxSize(),
                alignment = Alignment.TopCenter,
                contentScale = ContentScale.Crop,
            )
        }
        content()
    }
}

// 拍照识字令牌：识别用图的长边、预览图长边、结果页缩略条高度、取景折角、快门尺寸、扫描光带、标题与文字上限、弹窗高度
private const val OcrMaxSide = 2048
private const val PreviewPx = 1440
private val StripHeight = 112.dp
private val BusyRow = 64.dp
private val TextMin = 160.dp
private val CornerMinHeight = 160.dp
private val CornerInset = 20.dp
private val CornerLen = 28.dp
private val CornerStroke = 4.dp
private val ShutterSize = 88.dp
private val ShutterRing = 3.dp
private const val FramePressed = 0.98f
private const val ScanBand = 0.22f
private const val ScanBandAlpha = 0.35f
private const val ScanTitleMax = 30
// 页面高度低于这个值时拍照识字页用小标题栏
private val ShortPage = 480.dp
// 可用高度低于这个值且横屏时，照片和文字左右并排（手机横放时用）
private val SideBySideBelow = 420.dp
private const val ScanMaxChars = 20000
private val SheetHeight = 720.dp
