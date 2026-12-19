package com.tomato.miaoji.ui.screens

import android.app.Activity
import android.content.Intent
import android.net.Uri
import android.view.WindowManager
import androidx.activity.compose.BackHandler
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.PickVisualMediaRequest
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.animation.*
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.foundation.ExperimentalFoundationApi
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.combinedClickable
import androidx.compose.foundation.gestures.detectTransformGestures
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.layout.union
import androidx.compose.foundation.layout.windowInsetsBottomHeight
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.ArrowBack
import androidx.compose.material.icons.automirrored.rounded.KeyboardArrowRight
import androidx.compose.material.icons.automirrored.rounded.Redo
import androidx.compose.material.icons.automirrored.rounded.Toc
import androidx.compose.material.icons.automirrored.rounded.Undo
import androidx.compose.material.icons.outlined.PushPin
import androidx.compose.material.icons.rounded.*
import androidx.compose.material.icons.rounded.AddToHomeScreen
import androidx.compose.material.icons.rounded.AutoAwesome
import androidx.compose.material.icons.rounded.BookmarkAdd
import androidx.compose.material.icons.rounded.BookmarkAdded
import androidx.compose.material.icons.rounded.Close
import androidx.compose.material.icons.rounded.History
import androidx.compose.material.icons.rounded.PictureAsPdf
import androidx.compose.material3.*
import androidx.compose.material3.ToggleButtonSize
import androidx.compose.runtime.*
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.clipToBounds
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.focus.onFocusChanged
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.layout.layout
import androidx.compose.ui.layout.onGloballyPositioned
import androidx.compose.ui.layout.positionInParent
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalSoftwareKeyboardController
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.TextRange
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardCapitalization
import androidx.compose.ui.text.input.TextFieldValue
import androidx.compose.ui.text.input.VisualTransformation
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.core.content.FileProvider
import androidx.core.content.pm.ShortcutInfoCompat
import androidx.core.content.pm.ShortcutManagerCompat
import androidx.core.graphics.drawable.IconCompat
import com.tomato.miaoji.MiaojiApp
import com.tomato.miaoji.R
import com.tomato.miaoji.data.Blocks
import com.tomato.miaoji.data.Markdown
import com.tomato.miaoji.data.Md
import com.tomato.miaoji.data.Note
import com.tomato.miaoji.data.PdfWriter
import com.tomato.miaoji.data.Related
import com.tomato.miaoji.data.Reminders
import com.tomato.miaoji.data.TableModel
import com.tomato.miaoji.data.Templates
import com.tomato.miaoji.data.Tour
import com.tomato.miaoji.data.newId
import com.tomato.miaoji.ui.LocalNav
import com.tomato.miaoji.ui.Route
import com.tomato.miaoji.ui.Session
import com.tomato.miaoji.ui.editor.*
import com.tomato.miaoji.ui.kit.*
import com.tomato.miaoji.ui.kit.Buzz
import com.tomato.miaoji.ui.kit.IconTile
import com.tomato.miaoji.ui.kit.InputDialog
import com.tomato.miaoji.ui.kit.coachTarget
import com.tomato.miaoji.ui.kit.lookaheadSized
import com.tomato.miaoji.ui.kit.tapped
import com.tomato.miaoji.ui.theme.*
import java.io.File
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.FlowPreview
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.debounce
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

@OptIn(FlowPreview::class)
@Composable
fun EditorScreen(route: Route.Editor) {
    val app = MiaojiApp.instance
    val nav = LocalNav.current
    val ctx = LocalContext.current
    val activity = ctx as? Activity
    val scope = rememberCoroutineScope()
    val keyboard = LocalSoftwareKeyboardController.current
    val density = LocalDensity.current
    val dark = LocalDark.current
    val scheme = MaterialTheme.colorScheme
    val folders by app.store.folders.collectAsState()
    val allNotes by app.store.notes.collectAsState()

    val existing = remember { app.store.note(route.id) }
    var note by remember {
        mutableStateOf(
            existing
                ?: Note(
                    id = route.id,
                    folderId = route.folder.ifEmpty { null },
                    secret = route.secret,
                    title = route.title,
                    body =
                        buildString {
                            if (route.text.isNotEmpty()) append(route.text)
                            if (route.image.isNotEmpty()) {
                                if (isNotEmpty()) append('\n')
                                append("![img](${route.image})")
                            }
                        },
                )
        )
    }
    val doc = remember { EditorDoc(note.title, note.body) }
    var saved by remember { mutableStateOf(existing != null) }
    val history = remember { ArrayDeque<Pair<String, String>>() }
    val future = remember { ArrayDeque<Pair<String, String>>() }
    var historyTick by remember { mutableIntStateOf(0) }
    var restoring by remember { mutableStateOf(false) }

    var reading by rememberSaveable {
        mutableStateOf(
            existing != null &&
                route.origin.startsWith("note-") &&
                app.prefs.settings.value.openInReader
        )
    }
    var focusMode by rememberSaveable { mutableStateOf(false) }
    var panel by remember { mutableStateOf(false) }
    var sheet by remember { mutableStateOf(false) }
    var shareSheet by remember { mutableStateOf<List<Note>?>(null) }
    var info by remember { mutableStateOf(false) }
    var sketch by remember { mutableStateOf(false) }
    var voice by remember { mutableStateOf(false) }
    var scanText by remember { mutableStateOf(false) }
    var outline by remember { mutableStateOf(false) }
    var templates by remember { mutableStateOf(false) }
    var finding by remember { mutableStateOf(false) }
    var query by remember { mutableStateOf("") }
    var viewer by remember { mutableStateOf<String?>(null) }
    var remind by remember { mutableStateOf(false) }
    var confirmDelete by remember { mutableStateOf(false) }
    var removeImage by remember { mutableStateOf<Seg?>(null) }
    var createWiki by remember { mutableStateOf<String?>(null) }
    var cameraUri by rememberSaveable { mutableStateOf<String?>(null) }
    var tableEdit by remember { mutableStateOf<Pair<Int, TableModel>?>(null) }
    var saveTemplate by remember { mutableStateOf(false) }
    var savedWords by remember { mutableIntStateOf(-1) }
    var imeMax by remember { mutableStateOf(DefaultKeyboard) }
    val tour = app.prefs.settings.collectAsState().value.tour
    val showGuide =
        tour and Tour.EDITOR == 0 &&
            !reading &&
            !focusMode &&
            !voice &&
            !templates &&
            nav.current == route
    val coach = if (showGuide) remember { CoachState() } else null
    val scroll = rememberScrollState()
    val headingY = remember { mutableStateMapOf<Int, Float>() }
    var readerTop by remember { mutableFloatStateOf(0f) }

    val imeBottom = WindowInsets.ime.getBottom(density)
    val navBottom = WindowInsets.navigationBars.getBottom(density)
    val imeOpen = imeBottom > navBottom
    // 键盘完全弹出后记下高度，格式面板与它等高；从面板切回键盘时等键盘升到位再收起面板，底栏全程不跳
    LaunchedEffect(imeBottom) {
        val h = with(density) { imeBottom.toDp() }
        if (h > MinKeyboard) {
            if (h >= imeMax - KeyboardSlack) panel = false
            if (!panel || h > imeMax) imeMax = maxOf(h, MinKeyboard)
        }
    }
    val imeNow by rememberUpdatedState(imeBottom)
    fun showKeyboard() {
        val target = doc.focused ?: doc.segs.lastOrNull { it.kind == SegKind.Text }
        target?.let { s ->
            if (doc.focused == null) doc.focus(s) else runCatching { s.focus.requestFocus() }
        }
        keyboard?.show()
        // 外接键盘或输入法不弹出时，面板也要按时收起
        if (panel)
            scope.launch {
                delay(KeyboardWait)
                if (panel && imeNow < with(density) { (imeMax - KeyboardSlack).roundToPx() })
                    panel = false
            }
    }
    fun togglePanel() {
        if (panel) showKeyboard()
        else {
            panel = true
            keyboard?.hide()
        }
    }

    var touched by rememberSaveable { mutableStateOf(false) }
    fun persist(force: Boolean = false) {
        val body = doc.body()
        val title = doc.title.text.trim()
        if (!force && title == note.title && body == note.body.trimEnd()) return
        val n = note.copy(title = title, body = body)
        note = n
        if (n.isEmpty && !saved) return
        app.store.saveNote(n)
        saved = true
        if (!touched) {
            app.prefs.touchDay()
            touched = true
        }
        val w = Blocks.wordCount(n)
        if (savedWords >= 0) app.prefs.addWords(w - savedWords)
        savedWords = w
    }

    fun commit(n: Note) {
        note = n
        if (saved || !n.isEmpty) {
            app.store.saveNote(n.copy(title = doc.title.text.trim(), body = doc.body()))
            saved = true
        }
    }

    LaunchedEffect(Unit) {
        val start = note
        savedWords = withContext(Dispatchers.Default) { Blocks.wordCount(start) }
    }
    LaunchedEffect(Unit) {
        snapshotFlow { doc.title.text to doc.body() }
            .distinctUntilChanged()
            .debounce(450)
            .collect { persist() }
    }
    LaunchedEffect(Unit) {
        var last = doc.title.text to doc.body()
        snapshotFlow { doc.title.text to doc.body() }
            .distinctUntilChanged()
            .debounce(700)
            .collect {
                if (restoring) {
                    restoring = false
                    last = it
                    return@collect
                }
                if (it != last) {
                    history.addLast(last)
                    if (history.size > 80) history.removeFirst()
                    future.clear()
                    last = it
                    historyTick++
                }
            }
    }
    LaunchedEffect(doc.pendingFocus) {
        val (key, a, b) = doc.pendingFocus ?: return@LaunchedEffect
        val s = doc.segs.firstOrNull { it.key == key } ?: return@LaunchedEffect
        s.value =
            s.value.copy(
                selection =
                    TextRange(
                        Z.length + a.coerceIn(0, s.text.length),
                        Z.length + b.coerceIn(0, s.text.length),
                    )
            )
        runCatching { s.focus.requestFocus() }
        doc.pendingFocus = null
    }
    LaunchedEffect(Unit) {
        if (existing == null && route.origin == "voice") {
            voice = true
            return@LaunchedEffect
        }
        if (existing == null && route.origin == "template") {
            templates = true
            return@LaunchedEffect
        }
        if (existing == null && route.image.isEmpty() && !reading && !showGuide) {
            kotlinx.coroutines.delay(320)
            doc.segs.firstOrNull { it.kind == SegKind.Text }?.let { doc.focus(it) }
        }
    }
    DisposableEffect(activity) {
        val owner = activity as? androidx.lifecycle.LifecycleOwner
        val observer =
            androidx.lifecycle.LifecycleEventObserver { _, event ->
                if (event == androidx.lifecycle.Lifecycle.Event.ON_PAUSE) persist()
            }
        owner?.lifecycle?.addObserver(observer)
        onDispose {
            owner?.lifecycle?.removeObserver(observer)
            persist()
            if (saved && note.isEmpty && existing == null) app.store.destroy(listOf(note.id))
        }
    }
    DisposableEffect(note.secret) {
        val w = activity?.window
        if (note.secret) w?.addFlags(WindowManager.LayoutParams.FLAG_SECURE)
        onDispose { w?.clearFlags(WindowManager.LayoutParams.FLAG_SECURE) }
    }

    fun undo(redo: Boolean) {
        val from = if (redo) future else history
        val to = if (redo) history else future
        val snap = from.removeLastOrNull() ?: return
        to.addLast(doc.title.text to doc.body())
        restoring = true
        doc.title = TextFieldValue(snap.first)
        doc.load(snap.second)
        historyTick++
    }

    val pickImage =
        rememberLauncherForActivityResult(ActivityResultContracts.PickVisualMedia()) { uri ->
            if (uri != null)
                scope.launch {
                    runCatching { app.media.import(uri) }
                        .onSuccess { doc.insertImage(it) }
                        .onFailure { nav.toast("图片无法读取，请换一张") }
                }
        }
    val takePhoto =
        rememberLauncherForActivityResult(ActivityResultContracts.TakePicture()) { ok ->
            val uri = cameraUri?.let(Uri::parse)
            if (ok && uri != null)
                scope.launch {
                    runCatching { app.media.import(uri) }
                        .onSuccess { doc.insertImage(it) }
                        .onFailure { nav.toast("照片保存失败") }
                }
        }

    val pdfOut =
        rememberLauncherForActivityResult(
            ActivityResultContracts.CreateDocument("application/pdf")
        ) { uri ->
            if (uri != null)
                scope.launch {
                    val n = note.copy(title = doc.title.text.trim(), body = doc.body())
                    runCatching {
                        withContext(Dispatchers.IO) {
                            ctx.contentResolver.openOutputStream(uri)?.use {
                                PdfWriter(app.media::file).write(n, it)
                            } ?: error("无法写入文件")
                        }
                    }
                        .onSuccess { nav.toast("已导出 PDF") }
                        .onFailure {
                            app.log("导出 PDF 失败：${it.message}")
                            nav.toast("导出 PDF 失败：${it.message ?: "未知原因"}")
                        }
                }
        }

    fun headingLevelHere(): Int =
        doc.focused?.line()?.let { l -> Regex("^(#{1,6}) ").find(l)?.groupValues?.get(1)?.length }
            ?: 0

    fun apply(t: Tool) {
        if (reading && t.id !in setOf("outline", "find", "template")) {
            reading = false
        }
        when (t.id) {
            "heading" -> {
                val c = headingLevelHere()
                doc.heading(if (c in 1..2) c + 1 else if (c == 3) 3 else 1)
            }
            "h1",
            "h2",
            "h3",
            "h4",
            "h5",
            "h6" -> doc.heading(t.id.drop(1).toInt())
            "bold" -> doc.wrap("**", "**", "粗体")
            "italic" -> doc.wrap("*", "*", "斜体")
            "strike" -> doc.wrap("~~", "~~", "删除")
            "mark" -> doc.wrap("==", "==", "高亮")
            "code" -> doc.wrap("`", "`", "code")
            "sup" -> doc.wrap("^", "^", "上标")
            "quote" -> doc.linePrefix("quote")
            "callout" -> doc.insertBlock("> [!tip] ", 9)
            "codeblock" -> doc.insertBlock("```\n\n```", 4)
            "rule" -> doc.insertBlock("---\n", 4)
            "table" -> {
                keyboard?.hide()
                tableEdit = -1 to TableModel.blank()
            }
            "bullet" -> doc.linePrefix("bullet")
            "ordered" -> doc.linePrefix("ordered")
            "task" -> doc.linePrefix("task")
            "indent" -> doc.indent(false)
            "outdent" -> doc.indent(true)
            "link" -> doc.link()
            "wiki" -> doc.wrap("[[", "]]", "笔记标题")
            "tag" -> doc.insertText("#")
            "image" ->
                pickImage.launch(
                    PickVisualMediaRequest(ActivityResultContracts.PickVisualMedia.ImageOnly)
                )
            "camera" -> {
                val f = File(ctx.cacheDir, "camera").apply { mkdirs() }.let { File(it, "shot.jpg") }
                val uri = FileProvider.getUriForFile(ctx, ctx.packageName + ".files", f)
                cameraUri = uri.toString()
                runCatching { takePhoto.launch(uri) }.onFailure { nav.toast("未找到可用的相机应用") }
            }
            "sketch" -> {
                keyboard?.hide()
                sketch = true
            }
            "voice" -> {
                keyboard?.hide()
                voice = true
            }
            "scan" -> {
                keyboard?.hide()
                scanText = true
            }
            "date" ->
                doc.insertText(SimpleDateFormat("yyyy年M月d日 EEEE", Locale.CHINA).format(Date()))
            "time" -> doc.insertText(SimpleDateFormat("HH:mm", Locale.CHINA).format(Date()))
            "template" -> {
                keyboard?.hide()
                templates = true
            }
            "find" -> {
                finding = true
                panel = false
            }
            "outline" -> {
                keyboard?.hide()
                outline = true
            }
        }
        // 从面板插入文字格式后回到键盘继续写，打开对话框或外部页面的工具保持现状
        if (
            panel &&
                t.id !in
                    setOf(
                        "image",
                        "camera",
                        "scan",
                        "sketch",
                        "voice",
                        "template",
                        "outline",
                        "find",
                        "table",
                    )
        )
            showKeyboard()
    }

    fun openWiki(title: String) {
        persist()
        val target = allNotes.firstOrNull {
            it.trashedAt == 0L &&
                it.title.trim().equals(title, true) &&
                (!it.secret || Session.secretUnlocked.value)
        }
        if (target != null) nav.go(Route.Editor(target.id, "wiki")) else createWiki = title
    }

    val editorBuzz = com.tomato.miaoji.ui.kit.rememberBuzz()
    val actions =
        remember(note.id) {
            MdActions(
                onToggleTask = { line ->
                    val wasDone = doc.body().split('\n').getOrNull(line)?.contains("[ ]") == false
                    editorBuzz(
                        if (wasDone) com.tomato.miaoji.ui.kit.Buzz.Uncheck
                        else com.tomato.miaoji.ui.kit.Buzz.Check
                    )
                    doc.load(Markdown.toggleTask(doc.body(), line))
                },
                onLink = { url -> if (!openUrl(ctx, url)) nav.toast("没有可打开链接的应用") },
                onWiki = { openWiki(it) },
                onTag = { nav.go(Route.Search("#$it")) },
                onImage = { viewer = it },
                onTable = { t -> tableEdit = t.line to TableModel.from(t) },
                onCopied = { nav.toast("已复制代码") },
            )
        }

    BackHandler(sketch || viewer != null || panel || finding || focusMode) {
        when {
            viewer != null -> viewer = null
            sketch -> sketch = false
            panel -> panel = false
            finding -> {
                finding = false
                query = ""
            }
            else -> focusMode = false
        }
    }

    val bg = noteColor(note.color, dark, scheme.surface)
    val accent = noteAccent(note.color, dark, scheme.primary)
    val base = MaterialTheme.typography.bodyLarge.fontSize
    val palette =
        MdPalette(
            text = scheme.onSurface,
            accent = accent,
            marker = scheme.outline.copy(alpha = 0.7f),
            dim = scheme.outline,
            codeBg = scheme.onSurface.copy(alpha = 0.07f),
            mark = Color(0xFFFFD54F).copy(alpha = if (dark) 0.35f else 0.55f),
            found = scheme.tertiaryContainer,
            base = base,
        )
    val bodyText = doc.body()
    // 字数和标签要扫全文，放到后台算，输入时稍作防抖
    val titleText = doc.title.text
    val words by
        produceState(-1, bodyText, titleText) {
            if (value >= 0) kotlinx.coroutines.delay(300)
            value =
                withContext(Dispatchers.Default) {
                    Blocks.wordCount(Note(title = titleText, body = bodyText))
                }
        }
    val tags by
        produceState(emptyList<String>(), bodyText) {
            if (value.isNotEmpty()) kotlinx.coroutines.delay(300)
            value = withContext(Dispatchers.Default) { Markdown.tags(bodyText).toList() }
        }
    val folderName = folders.firstOrNull { it.id == note.folderId }?.name
    val slash = if (!reading) doc.slashQuery() else null
    val chrome by
        animateFloatAsState(if (focusMode) 0f else 1f, Motion.defaultEffects(), label = "chrome")

    Box(
        Modifier.fillMaxSize()
            .sharedContainer(route.origin, RoundedCornerShape(Radius.lx))
            .background(bg)
    ) {
        if (note.bg.isNotEmpty()) {
            LocalImage(note.bg, 1440, Modifier.matchParentSize())
            Box(
                Modifier.matchParentSize()
                    .background(scheme.surface.copy(alpha = if (dark) 0.66f else 0.58f))
            )
        }
        Column(
            Modifier.lookaheadSized().fillMaxSize().windowInsetsPadding(WindowInsets.statusBars)
        ) {
            AnimatedVisibility(
                !focusMode,
                enter = expandVertically(Motion.defaultSpatial()) + fadeIn(),
                exit = shrinkVertically(Motion.calmSpatial()) + fadeOut(),
            ) {
                Row(
                    Modifier.fillMaxWidth().height(Dim.bar).padding(horizontal = Space.xs),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    IconButton(
                        onClick =
                            tapped(Buzz.Back) {
                                persist()
                                nav.back()
                            }
                    ) {
                        Icon(Icons.AutoMirrored.Rounded.ArrowBack, "返回")
                    }
                    Box(Modifier.coachTarget(coach, "mode")) {
                        ModeSwitch(reading, accent) { r ->
                            keyboard?.hide()
                            panel = false
                            reading = r
                        }
                    }
                    Spacer(Modifier.weight(1f))
                    AnimatedVisibility(
                        !reading,
                        enter = fadeIn(Motion.fastEffects()) + scaleIn(Motion.fastSpatial(), 0.7f),
                        exit = fadeOut(Motion.fastEffects()) + scaleOut(Motion.calmSpatial(), 0.7f),
                    ) {
                        Row(Modifier.coachTarget(coach, "undo")) {
                            IconButton(
                                enabled = historyTick >= 0 && history.isNotEmpty(),
                                onClick = {
                                    editorBuzz(com.tomato.miaoji.ui.kit.Buzz.Undo)
                                    undo(false)
                                },
                            ) {
                                Icon(Icons.AutoMirrored.Rounded.Undo, "撤销")
                            }
                            IconButton(
                                enabled = historyTick >= 0 && future.isNotEmpty(),
                                onClick = {
                                    editorBuzz(com.tomato.miaoji.ui.kit.Buzz.Undo)
                                    undo(true)
                                },
                            ) {
                                Icon(Icons.AutoMirrored.Rounded.Redo, "重做")
                            }
                        }
                    }
                    IconButton(
                        modifier = Modifier.testTag("editor_share_button"),
                        onClick =
                            tapped {
                                keyboard?.hide()
                                panel = false
                                persist()
                                if (requireSignIn(nav))
                                    shareSheet =
                                        shareableNotes(nav, listOf(note)).takeIf { it.isNotEmpty() }
                            },
                    ) {
                        Icon(Icons.Rounded.Share, "分享")
                    }
                    IconButton(
                        modifier = Modifier.coachTarget(coach, "more"),
                        onClick =
                            tapped {
                                keyboard?.hide()
                                panel = false
                                sheet = true
                            },
                    ) {
                        Icon(Icons.Rounded.MoreVert, "更多")
                    }
                }
            }

            AnimatedVisibility(
                finding,
                enter = expandVertically(Motion.defaultSpatial()) + fadeIn(),
                exit = shrinkVertically(Motion.calmSpatial()) + fadeOut(),
            ) {
                FindBar(
                    query,
                    { query = it },
                    count = remember(query, bodyText) { doc.count(query) },
                    onReplace = { r -> if (!doc.replaceFirst(query, r)) nav.toast("没有找到匹配内容") },
                    onReplaceAll = { r ->
                        val n = doc.replaceAll(query, r)
                        nav.toast(if (n > 0) "已替换 $n 处" else "没有找到匹配内容")
                    },
                    onClose = {
                        finding = false
                        query = ""
                    },
                )
            }

            Box(Modifier.weight(1f).fillMaxWidth(), contentAlignment = Alignment.TopCenter) {
                Column(
                    Modifier.widthIn(max = Space.readable)
                        .fillMaxWidth()
                        .verticalScroll(scroll)
                        .padding(horizontal = Space.xxl)
                        .padding(bottom = Space.x7)
                ) {
                    BasicTextField(
                        doc.title,
                        {
                            if (!it.text.contains('\n')) doc.title = it
                            else
                                doc.segs
                                    .firstOrNull { s -> s.kind == SegKind.Text }
                                    ?.let { s -> doc.focus(s, 0) }
                        },
                        readOnly = reading,
                        textStyle =
                            MaterialTheme.typography.headlineLarge.copy(
                                color = scheme.onSurface,
                                fontWeight = FontWeight.Bold,
                            ),
                        cursorBrush = SolidColor(accent),
                        keyboardOptions =
                            KeyboardOptions(capitalization = KeyboardCapitalization.Sentences),
                        modifier = Modifier.fillMaxWidth().padding(top = Space.m),
                        decorationBox = { inner ->
                            Box {
                                if (doc.title.text.isEmpty())
                                    Text(
                                        if (reading) "无标题" else "标题",
                                        style = MaterialTheme.typography.headlineLarge,
                                        fontWeight = FontWeight.Bold,
                                        color = scheme.outlineVariant,
                                    )
                                inner()
                            }
                        },
                    )
                    MetaLine(
                        note.updated,
                        words,
                        folderName,
                        tags,
                        accent,
                        onTag = { nav.go(Route.Search("#$it")) },
                    )
                    AnimatedContent(
                        reading,
                        transitionSpec = {
                            (fadeIn(Motion.defaultEffects()) +
                                    slideInVertically(Motion.defaultSpatial()) { it / 16 })
                                .togetherWith(fadeOut(Motion.fastEffects()))
                        },
                        label = "mode",
                    ) { r ->
                        if (r)
                            Column(
                                Modifier.onGloballyPositioned {
                                    readerTop = it.positionInParent().y
                                }
                            ) {
                                if (bodyText.isBlank())
                                    Text(
                                        "这条笔记还没有正文",
                                        style = MaterialTheme.typography.bodyLarge,
                                        color = scheme.outline,
                                    )
                                ProgressiveMarkdown(
                                    bodyText,
                                    accent,
                                    actions,
                                    onHeadingPlaced = { line, y -> headingY[line] = y },
                                )
                                Backlinks(note, allNotes) {
                                    nav.go(Route.Editor(it.id, "backlink"))
                                }
                                RelatedNotes(
                                    note.copy(title = doc.title.text, body = bodyText),
                                    allNotes,
                                ) {
                                    nav.go(Route.Editor(it.id, "related"))
                                }
                            }
                        else
                            Column {
                                val limit = rememberSegLimit(doc)
                                doc.segs.forEachIndexed { i, s ->
                                    // 每段独立图层：输入和光标闪烁只重绘当前段
                                    if (i < limit)
                                        key(s.key) {
                                            Box(Modifier.fillMaxWidth().graphicsLayer()) {
                                                if (s.kind == SegKind.Image)
                                                    ImageSeg(
                                                        s.image,
                                                        onOpen = { viewer = s.image },
                                                        onRemove = { removeImage = s },
                                                    )
                                                else
                                                    TextSeg(
                                                        s,
                                                        doc,
                                                        palette,
                                                        query,
                                                        accent,
                                                        placeholder = doc.segs.size == 1,
                                                    )
                                            }
                                        }
                                }
                                Spacer(
                                    Modifier.height(Space.x6).fillMaxWidth().clickable(
                                        indication = null,
                                        interactionSource = null,
                                    ) {
                                        doc.ensureTail()
                                        doc.focus(doc.segs.last())
                                    }
                                )
                            }
                    }
                }
                if (focusMode)
                    FocusExit(Modifier.align(Alignment.TopEnd).padding(Space.m)) {
                        focusMode = false
                    }
            }

            SlashPalette(slash) { t ->
                doc.consumeSlash()
                apply(t)
            }
            AnimatedVisibility(
                !reading && !focusMode,
                enter = slideInVertically(Motion.defaultSpatial()) { it } + fadeIn(),
                exit = slideOutVertically(Motion.calmSpatial()) { it } + fadeOut(),
            ) {
                Surface(
                    color = scheme.surfaceContainer,
                    shape = RoundedCornerShape(topStart = Radius.xl, topEnd = Radius.xl),
                    modifier = Modifier.graphicsLayer { alpha = chrome },
                ) {
                    Column(Modifier.fillMaxWidth()) {
                        EditorToolbar(
                            panel,
                            imeOpen,
                            Modifier.coachTarget(coach, "toolbox"),
                            onPanel = { togglePanel() },
                            onKeyboard = { if (imeOpen) keyboard?.hide() else showKeyboard() },
                            onTool = { apply(it) },
                        )
                        KeyboardSpace(panel, imeMax) { FormatPanel(panel, ::apply) }
                    }
                }
            }
            // 工具栏隐藏时（阅读、专注）正文仍需避让键盘和导航栏
            if (reading || focusMode)
                Spacer(
                    Modifier.fillMaxWidth()
                        .windowInsetsBottomHeight(
                            WindowInsets.ime.union(WindowInsets.navigationBars)
                        )
                )
        }

        if (coach != null && rememberEntered()) {
            CoachOverlay(coach, EditorTour) {
                app.prefs.update { it.copy(tour = it.tour or Tour.EDITOR) }
                if (existing == null) showKeyboard()
            }
        }

        AnimatedVisibility(
            sketch,
            enter = slideInVertically(Motion.defaultSpatial()) { it / 3 } + fadeIn(),
            exit = slideOutVertically(Motion.calmSpatial()) { it / 3 } + fadeOut(),
        ) {
            SketchPad(onClose = { sketch = false }) { bmp ->
                scope.launch {
                    val name = app.media.save(bmp, "png")
                    sketch = false
                    doc.insertImage(name)
                }
            }
        }
        AnimatedVisibility(
            viewer != null,
            enter = fadeIn(Motion.defaultEffects()) + scaleIn(Motion.defaultSpatial(), 0.9f),
            exit = fadeOut(Motion.fastEffects()) + scaleOut(Motion.calmSpatial(), 0.9f),
        ) {
            var last by remember { mutableStateOf("") }
            viewer?.let { last = it }
            ImageViewer(last) { viewer = null }
        }
    }

    if (voice)
        VoiceSheet(onDismiss = { voice = false }) { text ->
            reading = false
            doc.insertText(text)
        }
    if (scanText)
        ScanSheet(onDismiss = { scanText = false }) { text, image ->
            reading = false
            panel = false // 收起工具箱，让刚插入的文字露出来
            doc.insertText(text)
            if (image.isNotEmpty()) doc.insertImage(image)
        }

    if (outline) {
        val st = rememberSheetState { outline = false }
        val entries = remember(bodyText) { Markdown.outline(bodyText) }
        MiaoSheet(st) {
            Text(
                "大纲",
                style = MaterialTheme.typography.titleLarge,
                modifier = Modifier.padding(horizontal = Space.page, vertical = Space.s),
            )
            if (entries.isEmpty())
                Text(
                    "暂无标题",
                    style = MaterialTheme.typography.bodyLarge,
                    color = scheme.onSurfaceVariant,
                    modifier = Modifier.padding(horizontal = Space.page, vertical = Space.l),
                )
            Column(
                Modifier.fillMaxWidth()
                    .heightIn(max = 420.dp)
                    .verticalScroll(rememberScrollState())
                    .padding(bottom = Space.l)
            ) {
                entries.forEachIndexed { i, e ->
                    Row(
                        Modifier.fillMaxWidth()
                            .rise(i)
                            .clickable {
                                st.close {
                                    if (reading)
                                        scope.launch {
                                            headingY[e.line]?.let {
                                                scroll.animateScrollTo(
                                                    (readerTop + it).toInt() - 24
                                                )
                                            }
                                        }
                                    else doc.locate(e.line)?.let { (s, off) -> doc.focus(s, off) }
                                }
                            }
                            .heightIn(min = 48.dp)
                            .padding(start = Space.page + 16.dp * (e.level - 1), end = Space.page),
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        Box(
                            Modifier.size(if (e.level == 1) 10.dp else 6.dp)
                                .clip(CircleShape)
                                .background(if (e.level == 1) accent else scheme.outline)
                        )
                        Spacer(Modifier.width(Space.m))
                        Text(
                            e.text,
                            style =
                                if (e.level == 1) MaterialTheme.typography.titleMedium
                                else MaterialTheme.typography.bodyLarge,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis,
                        )
                    }
                }
            }
        }
    }

    if (templates) {
        val st = rememberSheetState { templates = false }
        MiaoSheet(st) {
            Text(
                "模板",
                style = MaterialTheme.typography.titleLarge,
                modifier = Modifier.padding(horizontal = Space.page, vertical = Space.s),
            )
            Column(
                Modifier.fillMaxWidth()
                    .heightIn(max = 520.dp)
                    .verticalScroll(rememberScrollState())
                    .padding(bottom = Space.l)
            ) {
                var mine by remember { mutableStateOf(app.prefs.customTemplates) }
                var leaving by remember { mutableStateOf(setOf<String>()) }
                val sheetScope = rememberCoroutineScope()
                val buzz = com.tomato.miaoji.ui.kit.rememberBuzz()
                mine.forEachIndexed { i, (title, body) ->
                    androidx.compose.runtime.key(title) {
                        androidx.compose.animation.AnimatedVisibility(
                            title !in leaving,
                            enter = androidx.compose.animation.EnterTransition.None,
                            exit =
                                androidx.compose.animation.slideOutHorizontally(
                                    Motion.offsetSpatial
                                ) {
                                    it / 3
                                } +
                                    androidx.compose.animation.fadeOut(Motion.fastEffects()) +
                                    androidx.compose.animation.shrinkVertically(Motion.sizeSpatial),
                        ) {
                            Row(
                                Modifier.fillMaxWidth()
                                    .rise(i)
                                    .clickable {
                                        st.close {
                                            if (doc.body().isBlank()) {
                                                if (doc.title.text.isBlank())
                                                    doc.title = TextFieldValue(title)
                                                doc.load(body)
                                            } else doc.insertBlock(body.trimEnd())
                                            reading = false
                                        }
                                    }
                                    .heightIn(min = 64.dp)
                                    .padding(start = Space.page, end = Space.s),
                                verticalAlignment = Alignment.CenterVertically,
                            ) {
                                IconTile(
                                    Icons.Rounded.BookmarkAdded,
                                    container = scheme.primaryContainer,
                                    tint = scheme.onPrimaryContainer,
                                )
                                Spacer(Modifier.width(Space.l))
                                Column(Modifier.weight(1f)) {
                                    Text(
                                        title.ifBlank { "我的模板" },
                                        style = MaterialTheme.typography.titleMedium,
                                        maxLines = 1,
                                        overflow = TextOverflow.Ellipsis,
                                    )
                                    Text(
                                        "我的模板",
                                        style = MaterialTheme.typography.bodyMedium,
                                        color = scheme.onSurfaceVariant,
                                    )
                                }
                                IconButton(
                                    onClick =
                                        tapped {
                                            buzz(com.tomato.miaoji.ui.kit.Buzz.Danger)
                                            leaving = leaving + title
                                            sheetScope.launch {
                                                kotlinx.coroutines.delay(320)
                                                val before = mine
                                                mine = mine.filterNot { it.first == title }
                                                app.prefs.customTemplates = mine
                                                leaving = leaving - title
                                                nav.toast(
                                                    "已删除模板“${title.ifBlank { "我的模板" }}”",
                                                    "撤销",
                                                ) {
                                                    app.prefs.customTemplates = before
                                                    mine = before
                                                }
                                            }
                                        }
                                ) {
                                    Icon(
                                        Icons.Rounded.Close,
                                        "删除模板",
                                        tint = scheme.onSurfaceVariant,
                                    )
                                }
                            }
                        }
                    }
                }
                Templates.all.forEachIndexed { i, t ->
                    Row(
                        Modifier.fillMaxWidth()
                            .rise(i)
                            .clickable {
                                st.close {
                                    val empty = doc.body().isBlank()
                                    if (empty) {
                                        if (doc.title.text.isBlank())
                                            doc.title = TextFieldValue(t.title())
                                        doc.load(t.body())
                                        reading = false
                                    } else {
                                        reading = false
                                        doc.insertBlock(t.body().trimEnd())
                                    }
                                }
                            }
                            .heightIn(min = 64.dp)
                            .padding(horizontal = Space.page),
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        IconTile(
                            Icons.Rounded.Dashboard,
                            container = scheme.tertiaryContainer,
                            tint = scheme.onTertiaryContainer,
                        )
                        Spacer(Modifier.width(Space.l))
                        Column(Modifier.weight(1f)) {
                            Text(t.name, style = MaterialTheme.typography.titleMedium)
                            Text(
                                Markdown.strip(t.body().lines().first { it.isNotBlank() }).take(24),
                                style = MaterialTheme.typography.bodyMedium,
                                color = scheme.onSurfaceVariant,
                                maxLines = 1,
                            )
                        }
                    }
                }
            }
        }
    }

    tableEdit?.let { (line, model) ->
        TableEditor(model, onDismiss = { tableEdit = null }) { md ->
            tableEdit = null
            if (line < 0) {
                reading = false
                doc.insertBlock(md, 0)
            } else {
                doc.load(TableModel.replaceAt(doc.body(), line, md))
                persist(force = true)
            }
            nav.toast(if (line < 0) "已插入表格" else "已更新表格")
        }
    }
    if (saveTemplate)
        InputDialog(
            "存为模板",
            initial = doc.title.text.take(20),
            label = "模板名称",
            onDismiss = { saveTemplate = false },
        ) { name ->
            app.prefs.customTemplates =
                listOf(name to doc.body()) +
                    app.prefs.customTemplates.filterNot { it.first == name }.take(19)
            nav.toast("已存为模板“$name”，新建时可在模板中选用")
        }

    shareSheet?.let { picked -> NoteShareSheet(picked) { shareSheet = null } }

    if (sheet)
        MoreSheet(
            note = note,
            dark = dark,
            accent = accent,
            folderName = folderName ?: "未分类",
            folders = folders,
            focusMode = focusMode,
            onDismiss = { sheet = false },
            commit = { commit(it) },
            persist = { persist(it) },
            doc = doc,
            onRemind = { remind = true },
            onInfo = { info = true },
            onDelete = { confirmDelete = true },
            onFocus = {
                focusMode = it
                if (it) {
                    panel = false
                    finding = false
                }
            },
            onOutline = { outline = true },
            onFind = {
                finding = true
                reading = false
            },
            onTemplates = { templates = true },
            onHistory = {
                persist()
                nav.go(Route.Revisions(note.id))
            },
            onPdf = {
                persist(force = true)
                pdfOut.launch(
                    (doc.title.text
                        .ifBlank { "喵记笔记" }
                        .replace(Regex("""[\\/:*?"<>|]"""), "_")
                        .take(40)) + ".pdf"
                )
            },
            onPin = {
                persist(force = true)
                if (!ShortcutManagerCompat.isRequestPinShortcutSupported(ctx))
                    nav.toast("当前桌面不支持添加快捷方式")
                else {
                    val label =
                        doc.title.text
                            .ifBlank { Markdown.strip(note.plain).take(12) }
                            .ifBlank { "笔记" }
                            .take(20)
                    val info =
                        ShortcutInfoCompat.Builder(ctx, "note-${note.id}")
                            .setShortLabel(label)
                            .setIcon(
                                IconCompat.createWithResource(ctx, R.drawable.ic_shortcut_note)
                            )
                            .setIntent(
                                Intent(ctx, com.tomato.miaoji.ui.MainActivity::class.java)
                                    .setAction(Intent.ACTION_VIEW)
                                    .putExtra("open_kind", "note")
                                    .putExtra("open_id", note.id)
                            )
                            .build()
                    runCatching { ShortcutManagerCompat.requestPinShortcut(ctx, info, null) }
                        .onSuccess { nav.toast("已请求添加到桌面，请在系统弹窗中确认") }
                        .onFailure { nav.toast("添加失败：${it.message ?: "桌面拒绝了请求"}") }
                }
            },
            onSaveTemplate = { saveTemplate = true },
        )

    if (info) {
        val n = note.copy(title = doc.title.text, body = bodyText)
        val chars = (n.title + n.plain).count { !it.isWhitespace() }
        val paragraphs = n.md.count { it is Md.Para }
        val back = allNotes.count {
            it.id != n.id &&
                it.trashedAt == 0L &&
                n.title.isNotBlank() &&
                it.body.contains("[[${n.title}")
        }
        MiaoDialog(onDismiss = { info = false }, title = "笔记信息", confirm = null, dismiss = "完成") {
            InfoLine("字数", "${words.coerceAtLeast(0)}")
            InfoLine("字符（不含空格）", "$chars")
            InfoLine("阅读时长", "约 ${Markdown.readMinutes(words)} 分钟")
            InfoLine("段落", "$paragraphs")
            InfoLine("清单", "${n.checkDone} / ${n.checkTotal}")
            InfoLine("图片", "${n.images.size}")
            InfoLine("反向链接", "$back")
            InfoLine("创建", Fmt.full(n.created))
            InfoLine("修改", Fmt.full(n.updated))
        }
    }

    if (remind) {
        DateTimeDialog(
            note.remindAt,
            clearLabel = if (note.remindAt > 0) "清除提醒" else null,
            onDismiss = { remind = false },
            onClear = {
                commit(note.copy(remindAt = 0))
                Reminders.cancel(app, "note", note.id)
            },
        ) { at ->
            commit(note.copy(remindAt = at))
            Reminders.set(app, "note", note.id, at)
            if (
                activity != null &&
                    !Reminders.canNotify(activity) &&
                    android.os.Build.VERSION.SDK_INT >= 33
            ) {
                activity.requestPermissions(
                    arrayOf(android.Manifest.permission.POST_NOTIFICATIONS),
                    7,
                )
            }
            nav.toast("将在 ${Fmt.due(at)} 提醒")
        }
    }
    if (confirmDelete) {
        ConfirmDialog(
            "删除笔记",
            "笔记会移入回收站，30 天后自动清除。",
            "删除",
            danger = true,
            onDismiss = { confirmDelete = false },
        ) {
            persist(force = true)
            app.store.trash(listOf(note.id))
            Reminders.cancel(app, "note", note.id)
            val id = note.id
            nav.back()
            val remindAt = note.remindAt
            nav.toast("已移入回收站", "撤销") {
                app.store.restore(listOf(id))
                if (remindAt > System.currentTimeMillis()) Reminders.set(app, "note", id, remindAt)
            }
        }
    }
    removeImage?.let { s ->
        ConfirmDialog(
            "移除图片",
            "图片将从这条笔记中移除，可用撤销找回。",
            "移除",
            danger = true,
            onDismiss = { removeImage = null },
        ) {
            doc.removeImage(s)
        }
    }
    createWiki?.let { t ->
        ConfirmDialog("新建“$t”", "还没有这个标题的笔记，新建一条并打开。", "新建", onDismiss = { createWiki = null }) {
            nav.go(Route.Editor(newId(), "wiki", folder = note.folderId ?: "", title = t))
        }
    }
}

// 编辑与阅读切换：相连按钮组，选中段用笔记强调色
@Composable
private fun ModeSwitch(reading: Boolean, accent: Color, onChange: (Boolean) -> Unit) {
    ConnectedToggle(
        count = 2,
        selected = if (reading) 1 else 0,
        onSelect = { onChange(it == 1) },
        modifier = Modifier.padding(start = Space.xs),
        size = ToggleButtonSize.ExtraSmall,
        checkedColor = accent,
        label = { if (it == 0) "编辑" else "阅读" },
    )
}

@Composable
private fun MetaLine(
    updated: Long,
    words: Int,
    folder: String?,
    tags: List<String>,
    accent: Color,
    onTag: (String) -> Unit,
) {
    val scheme = MaterialTheme.colorScheme
    Row(
        Modifier.fillMaxWidth()
            .horizontalScroll(rememberScrollState())
            .padding(top = Space.s, bottom = Space.l),
        horizontalArrangement = Arrangement.spacedBy(Space.s),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Text(
            Fmt.relative(updated),
            style = MaterialTheme.typography.bodyMedium,
            color = scheme.onSurfaceVariant,
        )
        if (words >= 0)
            Text(
                if (words == 0) "0 字" else "$words 字，约 ${Markdown.readMinutes(words)} 分钟",
                style = MaterialTheme.typography.bodyMedium,
                color = scheme.onSurfaceVariant,
            )
        if (folder != null) Tag(folder, Icons.Rounded.Folder, tint = accent)
        tags.take(6).forEach { t ->
            Box(Modifier.clip(RoundedCornerShape(Radius.s)).clickable { onTag(t) }) {
                Tag("#$t", tint = accent)
            }
        }
    }
}

@Composable
private fun TextSeg(
    s: Seg,
    doc: EditorDoc,
    palette: MdPalette,
    query: String,
    accent: Color,
    placeholder: Boolean,
) {
    val scheme = MaterialTheme.colorScheme
    val transform = remember(palette, query) { MdHighlighter(palette, query) }
    val long = s.text.length >= LONG_SEG
    // 长段落的着色在后台算，算好前先不套用，避免主线程整篇高亮
    var styled by remember(transform) { mutableStateOf(!long) }
    LaunchedEffect(transform) {
        if (!styled) {
            val text = s.value.text
            withContext(Dispatchers.Default) { transform.warm(text) }
            styled = true
        }
    }
    // 长段落在页面转场期间只画开头一屏的静态文字，转场结束且着色就绪后再挂上完整输入框，整篇只排版一次
    var mounted by remember { mutableStateOf(!long) }
    val entered = rememberEntered()
    LaunchedEffect(entered, styled) { if (entered && styled) mounted = true }
    if (!mounted) {
        val head = remember {
            s.value.text.let { it.substring(0, it.lastIndexOf('\n', LONG_SEG).coerceAtLeast(1)) }
        }
        Text(
            remember(head, transform) {
                transform.filter(androidx.compose.ui.text.AnnotatedString(head)).text
            },
            style = MaterialTheme.typography.bodyLarge.copy(color = scheme.onSurface),
            modifier = Modifier.fillMaxWidth().padding(vertical = Space.xs),
        )
        return
    }
    BasicTextField(
        s.value,
        { doc.onChange(s, it) },
        textStyle = MaterialTheme.typography.bodyLarge.copy(color = scheme.onSurface),
        cursorBrush = SolidColor(accent),
        visualTransformation = if (styled) transform else VisualTransformation.None,
        keyboardOptions = KeyboardOptions(capitalization = KeyboardCapitalization.Sentences),
        modifier =
            Modifier.fillMaxWidth()
                .padding(vertical = Space.xs)
                .focusRequester(s.focus)
                .onFocusChanged {
                    if (it.isFocused) doc.focusedKey = s.key
                    else if (doc.focusedKey == s.key) doc.focusedKey = null
                },
        decorationBox = { inner ->
            Box {
                if (placeholder && s.text.isEmpty())
                    Text(
                        "开始书写，输入 / 唤出命令",
                        style = MaterialTheme.typography.bodyLarge,
                        color = scheme.outline,
                    )
                inner()
            }
        },
    )
}

private const val LONG_SEG = 2000
private val DefaultKeyboard = 300.dp
private val MinKeyboard = 160.dp
private val KeyboardSlack = 24.dp
private const val KeyboardWait = 450L

// 键盘与格式面板共用的底部空间：高度取键盘、导航栏、面板三者最大值，在布局阶段读取 insets，键盘动画期间不重组
@Composable
private fun KeyboardSpace(
    panel: Boolean,
    panelHeight: androidx.compose.ui.unit.Dp,
    content: @Composable () -> Unit,
) {
    val ime = WindowInsets.ime
    val navBar = WindowInsets.navigationBars
    val density = LocalDensity.current
    val target = with(density) { if (panel) panelHeight.toPx() else 0f }
    val grow = remember { androidx.compose.animation.core.Animatable(target) }
    LaunchedEffect(panel, panelHeight) {
        // 键盘已在场时面板直接与键盘等高，只有从底部空白展开才走弹簧
        if (panel && ime.getBottom(density) > navBar.getBottom(density)) grow.snapTo(target)
        else grow.animateTo(target, Motion.defaultSpatial())
    }
    Box(
        Modifier.fillMaxWidth().clipToBounds().layout { m, c ->
            val h = maxOf(ime.getBottom(this), navBar.getBottom(this), grow.value.toInt())
            val p =
                m.measure(
                    androidx.compose.ui.unit.Constraints.fixed(
                        c.maxWidth,
                        maxOf(h, with(density) { panelHeight.roundToPx() }),
                    )
                )
            layout(c.maxWidth, h) { p.place(0, 0) }
        }
    ) {
        content()
    }
}

@OptIn(ExperimentalFoundationApi::class)
@Composable
private fun ImageSeg(name: String, onOpen: () -> Unit, onRemove: () -> Unit) {
    // 页面转场期间只占位，转场结束后再解码上屏，避免打开时解码大图、上传纹理挤占帧
    val entered = com.tomato.miaoji.ui.kit.rememberEntered()
    val bmp = if (entered) rememberImage(name, 1440) else null
    val ratio = bmp?.let { (it.width.toFloat() / it.height).coerceIn(0.5f, 3f) } ?: 1.5f
    Box(
        Modifier.fillMaxWidth()
            .padding(vertical = Space.s)
            .aspectRatio(ratio)
            .clip(RoundedCornerShape(Radius.lx))
            .background(MaterialTheme.colorScheme.surfaceContainerHighest)
            .combinedClickable(onClick = onOpen, onLongClick = onRemove)
    ) {
        if (bmp != null) {
            val img = remember(bmp) { bmp.asImageBitmap() }
            Image(
                img,
                "图片，点按查看，长按移除",
                contentScale = ContentScale.Crop,
                modifier = Modifier.fillMaxSize(),
            )
        }
    }
}

@Composable
private fun Backlinks(note: Note, all: List<Note>, onOpen: (Note) -> Unit) {
    val title = note.title.trim()
    val list =
        remember(all, title) {
            if (title.isEmpty()) emptyList()
            else
                all.filter {
                    it.id != note.id &&
                        it.trashedAt == 0L &&
                        !it.secret &&
                        (it.body.contains("[[$title]]") || it.body.contains("[[$title|"))
                }
        }
    if (list.isEmpty()) return
    val scheme = MaterialTheme.colorScheme
    Column(Modifier.fillMaxWidth().padding(top = Space.x4)) {
        Text(
            "反向链接 ${list.size}",
            style = MaterialTheme.typography.titleSmall,
            color = scheme.primary,
            modifier = Modifier.padding(bottom = Space.s),
        )
        list.forEach { n ->
            Row(
                Modifier.fillMaxWidth()
                    .padding(vertical = Space.xxs)
                    .clip(RoundedCornerShape(Radius.l))
                    .background(scheme.surfaceContainerLow)
                    .clickable { onOpen(n) }
                    .heightIn(min = 52.dp)
                    .padding(horizontal = Space.l),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Icon(
                    Icons.Rounded.AddLink,
                    null,
                    tint = scheme.primary,
                    modifier = Modifier.size(18.dp),
                )
                Spacer(Modifier.width(Space.m))
                Text(
                    n.title.ifBlank { n.plain.take(20) },
                    style = MaterialTheme.typography.bodyLarge,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                    modifier = Modifier.weight(1f),
                )
                Icon(Icons.AutoMirrored.Rounded.KeyboardArrowRight, null, tint = scheme.outline)
            }
        }
    }
}

@Composable
private fun FindBar(
    query: String,
    onQuery: (String) -> Unit,
    count: Int,
    onReplace: (String) -> Unit,
    onReplaceAll: (String) -> Unit,
    onClose: () -> Unit,
) {
    val scheme = MaterialTheme.colorScheme
    var replace by remember { mutableStateOf("") }
    var showReplace by remember { mutableStateOf(false) }
    Column(
        Modifier.fillMaxWidth()
            .padding(horizontal = Space.l, vertical = Space.xs)
            .clip(RoundedCornerShape(Radius.xl))
            .background(scheme.surfaceContainerHigh)
            .padding(Space.s)
    ) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            FieldBox(query, onQuery, "查找", Modifier.weight(1f))
            Text(
                if (query.isEmpty()) "" else "$count 处",
                style = MaterialTheme.typography.labelLarge,
                color = if (count > 0) scheme.primary else scheme.outline,
                modifier = Modifier.padding(horizontal = Space.s),
            )
            IconButton(onClick = tapped { showReplace = !showReplace }) {
                Icon(
                    Icons.Rounded.FindReplace,
                    "替换",
                    tint = if (showReplace) scheme.primary else scheme.onSurfaceVariant,
                )
            }
            IconButton(onClick = tapped(action = onClose)) { Icon(Icons.Rounded.Close, "关闭查找") }
        }
        AnimatedVisibility(showReplace) {
            Row(Modifier.padding(top = Space.xs), verticalAlignment = Alignment.CenterVertically) {
                FieldBox(replace, { replace = it }, "替换为", Modifier.weight(1f))
                TextButton(enabled = count > 0, onClick = tapped { onReplace(replace) }) {
                    Text("替换")
                }
                TextButton(enabled = count > 0, onClick = tapped { onReplaceAll(replace) }) {
                    Text("全部")
                }
            }
        }
    }
}

@Composable
private fun FieldBox(v: String, onChange: (String) -> Unit, hint: String, modifier: Modifier) {
    val scheme = MaterialTheme.colorScheme
    BasicTextField(
        v,
        { onChange(it.replace("\n", "")) },
        singleLine = true,
        textStyle = MaterialTheme.typography.bodyLarge.copy(color = scheme.onSurface),
        cursorBrush = SolidColor(scheme.primary),
        modifier =
            modifier
                .clip(RoundedCornerShape(Radius.l))
                .background(scheme.surfaceContainerHighest)
                .heightIn(min = 44.dp)
                .padding(horizontal = Space.m, vertical = Space.m),
        decorationBox = { inner ->
            Box {
                if (v.isEmpty())
                    Text(hint, style = MaterialTheme.typography.bodyLarge, color = scheme.outline)
                inner()
            }
        },
    )
}

@Composable
private fun FocusExit(modifier: Modifier, onClick: () -> Unit) {
    val scheme = MaterialTheme.colorScheme
    Row(
        modifier
            .clip(CircleShape)
            .background(scheme.inverseSurface.copy(alpha = 0.85f))
            .clickable(onClick = tapped(action = onClick))
            .heightIn(min = 40.dp)
            .padding(horizontal = Space.l),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Icon(
            Icons.Rounded.CenterFocusStrong,
            null,
            tint = scheme.inverseOnSurface,
            modifier = Modifier.size(18.dp),
        )
        Spacer(Modifier.width(Space.s))
        Text("退出专注", style = MaterialTheme.typography.labelLarge, color = scheme.inverseOnSurface)
    }
}

@Composable
private fun InfoLine(label: String, value: String) {
    Row(Modifier.fillMaxWidth().padding(vertical = Space.xs)) {
        Text(
            label,
            style = MaterialTheme.typography.bodyLarge,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
            modifier = Modifier.weight(1f),
        )
        Text(value, style = MaterialTheme.typography.bodyLarge)
    }
}

@Composable
private fun MoreSheet(
    note: Note,
    dark: Boolean,
    accent: Color,
    folderName: String,
    folders: List<com.tomato.miaoji.data.Folder>,
    focusMode: Boolean,
    onDismiss: () -> Unit,
    commit: (Note) -> Unit,
    persist: (Boolean) -> Unit,
    doc: EditorDoc,
    onRemind: () -> Unit,
    onInfo: () -> Unit,
    onDelete: () -> Unit,
    onFocus: (Boolean) -> Unit,
    onOutline: () -> Unit,
    onFind: () -> Unit,
    onTemplates: () -> Unit,
    onHistory: () -> Unit,
    onPdf: () -> Unit,
    onPin: () -> Unit,
    onSaveTemplate: () -> Unit,
) {
    val app = MiaojiApp.instance
    val nav = LocalNav.current
    val ctx = LocalContext.current
    val activity = ctx as? Activity
    val scope = rememberCoroutineScope()
    val scheme = MaterialTheme.colorScheme
    val st = rememberSheetState(onDismiss)
    var picking by remember { mutableStateOf(false) }
    val pickBg =
        rememberLauncherForActivityResult(ActivityResultContracts.PickVisualMedia()) { uri ->
            if (uri == null) return@rememberLauncherForActivityResult
            picking = true
            scope.launch {
                runCatching { app.media.importBackground(uri) }
                    .onSuccess { name ->
                        commit(note.copy(bg = name))
                        nav.toast("已设为笔记背景")
                    }
                    .onFailure { nav.toast("图片无法读取，请换一张") }
                picking = false
            }
        }
    val buzz = com.tomato.miaoji.ui.kit.rememberBuzz()
    var page by remember { mutableIntStateOf(0) }
    androidx.activity.compose.BackHandler(page != 0) { page = 0 }
    MiaoSheet(st) {
        AnimatedContent(
            page,
            transitionSpec = {
                val d = if (targetState > initialState) 1 else -1
                (slideInHorizontally(Motion.offsetSpatial) { it / 4 * d } +
                        fadeIn(Motion.defaultEffects()))
                    .togetherWith(
                        slideOutHorizontally(Motion.offsetSpatial) { -it / 4 * d } +
                            fadeOut(Motion.fastEffects())
                    )
                    .using(
                        androidx.compose.animation.SizeTransform(clip = false) { _, _ ->
                            Motion.sizeSpatial
                        }
                    )
            },
            label = "more",
        ) { p ->
            Column(
                Modifier.fillMaxWidth()
                    .verticalScroll(rememberScrollState())
                    .padding(bottom = Space.l)
            ) {
                when (p) {
                    0 -> {
                        Row(
                            Modifier.fillMaxWidth()
                                .padding(horizontal = Space.l, vertical = Space.s),
                            horizontalArrangement = Arrangement.spacedBy(Space.s),
                        ) {
                            // 前七种颜色，末位为自定义背景图
                            (0 until NoteColorNames.size - 1).forEach { i ->
                                ColorDot(
                                    i,
                                    note.bg.isEmpty() && note.color == i,
                                    dark,
                                    Modifier.weight(1f),
                                ) {
                                    buzz(com.tomato.miaoji.ui.kit.Buzz.Segment)
                                    commit(note.copy(color = i, bg = ""))
                                }
                            }
                            BgDot(note.bg, picking, Modifier.weight(1f)) {
                                pickBg.launch(
                                    PickVisualMediaRequest(
                                        ActivityResultContracts.PickVisualMedia.ImageOnly
                                    )
                                )
                            }
                        }
                        Row(
                            Modifier.fillMaxWidth()
                                .padding(horizontal = Space.l, vertical = Space.s),
                            horizontalArrangement = Arrangement.spacedBy(Space.s),
                        ) {
                            QuickAction(
                                if (note.pinned) Icons.Rounded.PushPin else Icons.Outlined.PushPin,
                                "置顶",
                                Modifier.weight(1f),
                                active = note.pinned,
                            ) {
                                buzz(
                                    if (note.pinned) com.tomato.miaoji.ui.kit.Buzz.Off
                                    else com.tomato.miaoji.ui.kit.Buzz.On
                                )
                                commit(note.copy(pinned = !note.pinned))
                                nav.toast(if (note.pinned) "已取消置顶" else "已置顶")
                            }
                            QuickAction(
                                if (note.starred) Icons.Rounded.Star else Icons.Rounded.StarBorder,
                                "收藏",
                                Modifier.weight(1f),
                                active = note.starred,
                            ) {
                                buzz(
                                    if (note.starred) com.tomato.miaoji.ui.kit.Buzz.Off
                                    else com.tomato.miaoji.ui.kit.Buzz.On
                                )
                                commit(note.copy(starred = !note.starred))
                            }
                            QuickAction(
                                if (note.secret) Icons.Rounded.Lock else Icons.Rounded.LockOpen,
                                "私密",
                                Modifier.weight(1f),
                                active = note.secret,
                            ) {
                                if (!note.secret)
                                    Session.verify(activity, "设为私密笔记") {
                                        Session.secretUnlocked.value = true
                                        commit(note.copy(secret = true))
                                        nav.toast("已设为私密，仅在“私密”中显示")
                                    }
                                else commit(note.copy(secret = false))
                            }
                            val reminding = note.remindAt > System.currentTimeMillis()
                            QuickAction(
                                if (reminding) Icons.Rounded.NotificationsActive
                                else Icons.Rounded.Notifications,
                                if (reminding) Fmt.due(note.remindAt).substringAfter(' ') else "提醒",
                                Modifier.weight(1f),
                                active = reminding,
                            ) {
                                st.close(onRemind)
                            }
                        }
                        Row(
                            Modifier.fillMaxWidth()
                                .padding(horizontal = Space.l, vertical = Space.s)
                                .clip(RoundedCornerShape(Radius.xl))
                                .background(scheme.surfaceContainerLow)
                        ) {
                            ToolButton(Icons.Rounded.FindReplace, "查找", Modifier.weight(1f)) {
                                st.close(onFind)
                            }
                            ToolButton(Icons.AutoMirrored.Rounded.Toc, "大纲", Modifier.weight(1f)) {
                                st.close(onOutline)
                            }
                            ToolButton(Icons.Rounded.History, "历史", Modifier.weight(1f)) {
                                st.close(onHistory)
                            }
                            ToolButton(
                                Icons.Rounded.CenterFocusStrong,
                                if (focusMode) "退出沉浸" else "沉浸",
                                Modifier.weight(1f),
                            ) {
                                st.close { onFocus(!focusMode) }
                            }
                        }
                        Spacer(Modifier.height(Space.s))
                        Group {
                            var folderMenu by remember { mutableStateOf(false) }
                            ListRow(
                                "文件夹",
                                Icons.Rounded.Folder,
                                value = folderName,
                                trailing = {
                                    Box {
                                        Icon(
                                            Icons.AutoMirrored.Rounded.KeyboardArrowRight,
                                            null,
                                            tint = scheme.outline,
                                        )
                                        DropdownMenu(
                                            folderMenu,
                                            { folderMenu = false },
                                            shape = RoundedCornerShape(Radius.l),
                                        ) {
                                            DropdownMenuItem(
                                                text = { Text("未分类") },
                                                onClick =
                                                    tapped {
                                                        commit(note.copy(folderId = null))
                                                        folderMenu = false
                                                    },
                                                trailingIcon = {
                                                    if (note.folderId == null)
                                                        Icon(
                                                            Icons.Rounded.Check,
                                                            null,
                                                            tint = accent,
                                                        )
                                                },
                                            )
                                            folders.forEach { f ->
                                                DropdownMenuItem(
                                                    text = { Text(f.name) },
                                                    onClick =
                                                        tapped {
                                                            commit(note.copy(folderId = f.id))
                                                            folderMenu = false
                                                        },
                                                    trailingIcon = {
                                                        if (note.folderId == f.id)
                                                            Icon(
                                                                Icons.Rounded.Check,
                                                                null,
                                                                tint = accent,
                                                            )
                                                    },
                                                )
                                            }
                                            HorizontalDivider()
                                            DropdownMenuItem(
                                                text = { Text("管理文件夹") },
                                                leadingIcon = {
                                                    Icon(Icons.Rounded.Settings, null)
                                                },
                                                onClick =
                                                    tapped(Buzz.Back) {
                                                        folderMenu = false
                                                        st.close { nav.go(Route.Folders) }
                                                    },
                                            )
                                        }
                                    }
                                },
                            ) {
                                folderMenu = true
                            }
                            ListRow("分享与导出", Icons.Rounded.IosShare) { page = 1 }
                            ListRow("更多操作", Icons.Rounded.MoreHoriz) { page = 2 }
                            ListRow("删除笔记", Icons.Rounded.Delete, danger = true) {
                                st.close(onDelete)
                            }
                        }
                    }
                    1 -> {
                        SubHeader("分享与导出") { page = 0 }
                        Group {
                            ListRow("分享文字", Icons.Rounded.Share) {
                                persist(false)
                                st.close {
                                    runCatching { Share.text(ctx, note) }
                                        .onFailure { nav.toast("没有可分享的应用") }
                                }
                            }
                            ListRow("分享为图片", Icons.Rounded.Image) {
                                persist(false)
                                st.close {
                                    app.scope.launch {
                                        Share.run(nav, "图片生成失败") {
                                            Share.image(ctx, note, scheme, dark)
                                        }
                                    }
                                }
                            }
                            ListRow("导出 Markdown", Icons.Rounded.Description) {
                                persist(false)
                                st.close {
                                    app.scope.launch {
                                        Share.run(nav, "导出失败") { Share.markdown(ctx, note) }
                                    }
                                }
                            }
                            ListRow("导出 PDF", Icons.Rounded.PictureAsPdf) { st.close(onPdf) }
                            ListRow("复制全文", Icons.Rounded.ContentCopy) {
                                persist(false)
                                Share.copy(ctx, note)
                                st.close { nav.toast("已复制") }
                            }
                        }
                    }
                    else -> {
                        SubHeader("更多操作") { page = 0 }
                        Group {
                            ListRow("插入模板", Icons.Rounded.Dashboard) { st.close(onTemplates) }
                            ListRow("存为模板", Icons.Rounded.BookmarkAdd) { st.close(onSaveTemplate) }
                            ListRow("创建副本", Icons.Rounded.FileCopy) {
                                persist(true)
                                val now = System.currentTimeMillis()
                                val copy =
                                    note.copy(
                                        id = newId(),
                                        title = note.title.ifBlank { "无标题" } + " 副本",
                                        created = now,
                                        updated = now,
                                        remindAt = 0,
                                        pinned = false,
                                    )
                                app.store.saveNote(copy)
                                st.close {
                                    nav.replace(Route.Editor(copy.id, "copy"))
                                    nav.toast("已创建副本")
                                }
                            }
                            ListRow("添加到桌面", Icons.Rounded.AddToHomeScreen) { st.close(onPin) }
                            ListRow("笔记信息", Icons.Rounded.Info) { st.close(onInfo) }
                        }
                    }
                }
            }
        }
    }
}

// 二级面板标题：返回箭头与标题
@Composable
private fun SubHeader(title: String, onBack: () -> Unit) {
    Row(
        Modifier.fillMaxWidth().padding(horizontal = Space.xs).padding(bottom = Space.s),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        IconButton(onClick = tapped(action = onBack)) {
            Icon(Icons.AutoMirrored.Rounded.ArrowBack, "返回")
        }
        Text(title, style = MaterialTheme.typography.titleLarge)
    }
}

// 工具按钮：同一容器内的四个等宽入口，图标在上文字在下
@Composable
private fun ToolButton(
    icon: androidx.compose.ui.graphics.vector.ImageVector,
    label: String,
    modifier: Modifier,
    onClick: () -> Unit,
) {
    val scheme = MaterialTheme.colorScheme
    val source = remember { androidx.compose.foundation.interaction.MutableInteractionSource() }
    Column(
        modifier
            .pressScale(source, 0.9f)
            .clip(RoundedCornerShape(Radius.xl))
            .clickable(
                interactionSource = source,
                indication = ripple(),
                onClick = tapped(action = onClick),
            )
            .heightIn(min = 72.dp)
            .padding(vertical = Space.m),
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.spacedBy(Space.xs, Alignment.CenterVertically),
    ) {
        Icon(icon, null, tint = scheme.onSurface)
        Text(
            label,
            style = MaterialTheme.typography.labelLarge,
            color = scheme.onSurfaceVariant,
            maxLines = 1,
        )
    }
}

@Composable
private fun QuickAction(
    icon: androidx.compose.ui.graphics.vector.ImageVector,
    label: String,
    modifier: Modifier,
    active: Boolean = false,
    onClick: () -> Unit,
) {
    val scheme = MaterialTheme.colorScheme
    val source = remember { androidx.compose.foundation.interaction.MutableInteractionSource() }
    val bg by
        androidx.compose.animation.animateColorAsState(
            if (active) scheme.primary else scheme.secondaryContainer,
            Motion.defaultEffects(),
            label = "qa",
        )
    val fg by
        androidx.compose.animation.animateColorAsState(
            if (active) scheme.onPrimary else scheme.onSecondaryContainer,
            Motion.defaultEffects(),
            label = "qaf",
        )
    Column(
        modifier
            .pressScale(source, 0.92f)
            .clip(RoundedCornerShape(Radius.lx))
            .background(bg)
            .clickable(
                interactionSource = source,
                indication = ripple(),
                onClick = tapped(action = onClick),
            )
            .heightIn(min = 72.dp)
            .padding(vertical = Space.m),
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.spacedBy(Space.xs, Alignment.CenterVertically),
    ) {
        Icon(icon, null, tint = fg)
        Text(label, style = MaterialTheme.typography.labelLarge, color = fg, maxLines = 1)
    }
}

@Composable
private fun ColorDot(
    i: Int,
    selected: Boolean,
    dark: Boolean,
    modifier: Modifier,
    onClick: () -> Unit,
) {
    val scheme = MaterialTheme.colorScheme
    val c = noteColor(i, dark, scheme.surfaceContainerHighest)
    val dot by animateFloatAsState(if (selected) 1f else 0f, Motion.bouncy(), label = "dot")
    val depth by
        animateFloatAsState(if (selected) 0.08f else 0f, Motion.fastSpatial(), label = "dotShape")
    val source = remember { androidx.compose.foundation.interaction.MutableInteractionSource() }
    Box(
        modifier
            .widthIn(max = 48.dp)
            .aspectRatio(1f)
            .pressScale(source, 0.84f)
            .clip(CookieShape(6, depth))
            .background(c)
            .border(
                if (selected) 2.dp else 1.dp,
                if (selected) noteAccent(i, dark, scheme.primary) else scheme.outlineVariant,
                CookieShape(6, depth),
            )
            .clickable(
                interactionSource = source,
                indication = ripple(),
                onClick = tapped(action = onClick),
            )
            .semantics { contentDescription = NoteColorNames[i] },
        contentAlignment = Alignment.Center,
    ) {
        Icon(
            Icons.Rounded.Check,
            null,
            tint = noteAccent(i, dark, scheme.primary),
            modifier =
                Modifier.size(18.dp).graphicsLayer {
                    scaleX = dot
                    scaleY = dot
                    alpha = dot.coerceIn(0f, 1f)
                },
        )
    }
}

// 背景图入口：未设置时为加号，设置后显示缩略图并带选中描边
@Composable
private fun BgDot(bg: String, busy: Boolean, modifier: Modifier, onClick: () -> Unit) {
    val scheme = MaterialTheme.colorScheme
    val on = bg.isNotEmpty()
    val depth by animateFloatAsState(if (on) 0.08f else 0f, Motion.fastSpatial(), label = "bgShape")
    val source = remember { androidx.compose.foundation.interaction.MutableInteractionSource() }
    val shape = CookieShape(6, depth)
    Box(
        modifier
            .widthIn(max = 48.dp)
            .aspectRatio(1f)
            .pressScale(source, 0.84f)
            .clip(shape)
            .background(scheme.surfaceContainerHighest)
            .border(
                if (on) 2.dp else 1.dp,
                if (on) scheme.primary else scheme.outlineVariant,
                shape,
            )
            .clickable(
                interactionSource = source,
                indication = ripple(),
                onClick = tapped(action = onClick),
            )
            .semantics { contentDescription = if (on) "更换背景图" else "选择背景图" },
        contentAlignment = Alignment.Center,
    ) {
        if (on) LocalImage(bg, 160, Modifier.matchParentSize())
        when {
            busy -> com.tomato.miaoji.ui.kit.Busy(size = Dim.iconS)
            !on ->
                Icon(
                    Icons.Rounded.Add,
                    null,
                    tint = scheme.onSurfaceVariant,
                    modifier = Modifier.size(20.dp),
                )
        }
    }
}

@Composable
private fun ImageViewer(name: String, onClose: () -> Unit) {
    val bmp = rememberImage(name, 2560)
    var scale by remember { mutableFloatStateOf(1f) }
    var offset by remember { mutableStateOf(androidx.compose.ui.geometry.Offset.Zero) }
    Box(Modifier.fillMaxSize().background(Color.Black)) {
        if (bmp != null) {
            val img = remember(bmp) { bmp.asImageBitmap() }
            Image(
                img,
                null,
                contentScale = ContentScale.Fit,
                modifier =
                    Modifier.fillMaxSize()
                        .pointerInput(Unit) {
                            detectTransformGestures { _, pan, zoom, _ ->
                                scale = (scale * zoom).coerceIn(1f, 5f)
                                offset =
                                    if (scale == 1f) androidx.compose.ui.geometry.Offset.Zero
                                    else offset + pan
                            }
                        }
                        .graphicsLayer {
                            scaleX = scale
                            scaleY = scale
                            translationX = offset.x
                            translationY = offset.y
                        },
            )
        }
        IconButton(
            onClick = tapped(action = onClose),
            modifier = Modifier.windowInsetsPadding(WindowInsets.safeDrawing).padding(Space.xs),
        ) {
            Icon(Icons.Rounded.Close, "关闭", tint = Color.White)
        }
    }
}

@Composable
private fun RelatedNotes(note: Note, all: List<Note>, onOpen: (Note) -> Unit) {
    val list by
        produceState(emptyList(), note.body, note.title, all) {
            value = withContext(Dispatchers.Default) { Related.find(note, all) }
        }
    if (list.isEmpty()) return
    val scheme = MaterialTheme.colorScheme
    Column(Modifier.fillMaxWidth().padding(top = Space.x3)) {
        Text(
            "相关笔记",
            style = MaterialTheme.typography.titleSmall,
            color = scheme.primary,
            modifier = Modifier.padding(bottom = Space.s),
        )
        list.forEachIndexed { i, (n, score) ->
            Row(
                Modifier.fillMaxWidth()
                    .rise(i)
                    .padding(vertical = Space.xxs)
                    .clip(RoundedCornerShape(Radius.l))
                    .background(scheme.surfaceContainerLow)
                    .clickable { onOpen(n) }
                    .heightIn(min = 56.dp)
                    .padding(horizontal = Space.l, vertical = Space.s),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Icon(
                    Icons.Rounded.AutoAwesome,
                    null,
                    tint = scheme.tertiary,
                    modifier = Modifier.size(18.dp),
                )
                Spacer(Modifier.width(Space.m))
                Text(
                    n.title.ifBlank { Markdown.strip(n.plain).take(20) },
                    style = MaterialTheme.typography.bodyLarge,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                    modifier = Modifier.weight(1f),
                )
                Icon(Icons.AutoMirrored.Rounded.KeyboardArrowRight, null, tint = scheme.outline)
            }
        }
    }
}

private val EditorTour =
    listOf(
        CoachStep("toolbox", "打开工具箱", "点左侧按钮插入清单、图片或表格。再点一次回到键盘。"),
        CoachStep("mode", "编辑和阅读", "编辑时输入 #旅行 再加空格，就能打标签。切到阅读查看排版。"),
        CoachStep("undo", "撤销和重做", "点左箭头撤销上一步，点右箭头重做。"),
        CoachStep("more", "整理和找回旧版本", "点这里收藏、设提醒或分享。想找回改动前的内容，选“历史”。"),
    )
