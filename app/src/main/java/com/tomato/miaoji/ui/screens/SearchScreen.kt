package com.tomato.miaoji.ui.screens

import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.staggeredgrid.LazyVerticalStaggeredGrid
import androidx.compose.foundation.lazy.staggeredgrid.StaggeredGridCells
import androidx.compose.foundation.lazy.staggeredgrid.StaggeredGridItemSpan
import androidx.compose.foundation.lazy.staggeredgrid.itemsIndexed
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.ArrowBack
import androidx.compose.material.icons.automirrored.rounded.HelpOutline
import androidx.compose.material.icons.rounded.*
import androidx.compose.material.icons.rounded.AutoAwesome
import androidx.compose.material.icons.rounded.Search
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.tomato.miaoji.MiaojiApp
import com.tomato.miaoji.data.Query
import com.tomato.miaoji.ui.LocalNav
import com.tomato.miaoji.ui.Route
import com.tomato.miaoji.ui.Session
import com.tomato.miaoji.ui.kit.*
import com.tomato.miaoji.ui.kit.Buzz
import com.tomato.miaoji.ui.kit.IconButton
import com.tomato.miaoji.ui.kit.TextButton
import com.tomato.miaoji.ui.kit.exitFirst
import com.tomato.miaoji.ui.kit.pressScale
import com.tomato.miaoji.ui.kit.tapped
import com.tomato.miaoji.ui.theme.Motion
import com.tomato.miaoji.ui.theme.Radius
import com.tomato.miaoji.ui.theme.Space
import kotlinx.coroutines.delay

private val scopes = listOf("全部", "笔记", "待办", "含清单", "含图片")

@OptIn(ExperimentalLayoutApi::class)
@Composable
fun SearchScreen(initial: String = "") {
    val app = MiaojiApp.instance
    val nav = LocalNav.current
    val scheme = MaterialTheme.colorScheme
    val notes by app.store.notes.collectAsState()
    val todos by app.store.todos.collectAsState()
    val settings by app.prefs.settings.collectAsState()
    var q by rememberSaveable { mutableStateOf(initial) }
    var scope by rememberSaveable { mutableIntStateOf(0) }
    var recent by remember { mutableStateOf(app.prefs.recentSearches) }
    val focus = remember { FocusRequester() }
    val secretOk = Session.secretUnlocked.value

    val exiting = rememberExiting()
    val keyboard = androidx.compose.ui.platform.LocalSoftwareKeyboardController.current
    val focusManager = androidx.compose.ui.platform.LocalFocusManager.current
    var autofocus by rememberSaveable { mutableStateOf(initial.isEmpty()) }
    LaunchedEffect(exiting) {
        if (exiting) {
            focusManager.clearFocus(force = true)
            keyboard?.hide()
        } else if (autofocus) {
            delay(300)
            focus.requestFocus()
            autofocus = false
        }
    }

    fun keep(term: String) {
        if (term.isBlank()) return
        val n = listOf(term) + recent.filterNot { it == term }
        app.prefs.recentSearches = n
        recent = n.take(8)
    }

    val key = q.trim()
    val tagQuery = key.startsWith("#") && key.length > 1 && ' ' !in key
    val tagCloud =
        remember(notes, secretOk, settings.pinnedTags) {
            notes
                .filter { it.trashedAt == 0L && (!it.secret || secretOk) }
                .flatMap { it.tags }
                .groupingBy { it }
                .eachCount()
                .entries
                .sortedWith(
                    compareByDescending<Map.Entry<String, Int>> { it.key in settings.pinnedTags }
                        .thenByDescending { it.value }
                )
                .take(30)
        }
    val folders by app.store.folders.collectAsState()
    val query = remember(key) { Query.parse(key) }
    var saveSmart by rememberSaveable { mutableStateOf(false) }
    var syntax by rememberSaveable { mutableStateOf(false) }
    val dark = com.tomato.miaoji.ui.theme.LocalDark.current
    val noteHits =
        remember(notes, key, scope, secretOk, folders) {
            if (key.isEmpty() || scope == 2 || query.isEmpty) emptyList()
            else
                notes
                    .filter { n ->
                        n.trashedAt == 0L &&
                            (!n.secret || secretOk) &&
                            query.matches(n) { id -> folders.firstOrNull { it.id == id }?.name } &&
                            when (scope) {
                                3 -> n.checkTotal > 0
                                4 -> n.images.isNotEmpty()
                                else -> true
                            }
                    }
                    .sortedWith(
                        compareByDescending<com.tomato.miaoji.data.Note> { it.pinned }
                            .thenByDescending { it.updated }
                    )
        }
    val todoHits =
        remember(todos, key, scope) {
            if (
                key.isEmpty() ||
                    tagQuery ||
                    query.hasOperators ||
                    query.words.isEmpty() ||
                    scope !in 0..2
            )
                emptyList()
            else
                todos.filter { t ->
                    query.words.all { t.text.contains(it, true) } ||
                        t.steps.any { st -> query.words.all { st.text.contains(it, true) } }
                }
        }
    val mark = query.words.firstOrNull().orEmpty()
    // 切换宫格/列表时把当前结果记为已入场，新露出的卡片不再从透明浮入
    val hitRise = remember { RiseMemory() }

    Column(
        Modifier.fillMaxSize()
            .background(com.tomato.miaoji.ui.kit.pageColor())
            .windowInsetsPadding(WindowInsets.statusBars)
            .imePadding()
    ) {
        Row(
            Modifier.fillMaxWidth()
                .padding(horizontal = Space.l, vertical = Space.s)
                .then(if (initial.isEmpty()) Modifier.sharedSearchBar() else Modifier)
                .clip(RoundedCornerShape(Radius.huge))
                .background(scheme.surfaceContainerHigh)
                .heightIn(min = 56.dp)
                .padding(horizontal = Space.xs),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            IconButton(onClick = tapped(Buzz.Back) { if (!exiting) nav.back() }) {
                Icon(Icons.AutoMirrored.Rounded.ArrowBack, "返回")
            }
            BasicTextField(
                q,
                { q = it.take(60) },
                singleLine = true,
                textStyle = MaterialTheme.typography.bodyLarge.copy(color = scheme.onSurface),
                cursorBrush = SolidColor(scheme.primary),
                keyboardOptions = KeyboardOptions(imeAction = ImeAction.Search),
                keyboardActions = KeyboardActions(onSearch = { keep(key) }),
                modifier = Modifier.weight(1f).focusRequester(focus),
                decorationBox = { inner ->
                    Box {
                        if (q.isEmpty())
                            Text(
                                "搜索笔记、待办或 #标签",
                                style = MaterialTheme.typography.bodyLarge,
                                color = scheme.onSurfaceVariant,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis,
                            )
                        inner()
                    }
                },
            )
            if (key.isNotEmpty())
                IconButton(onClick = tapped { saveSmart = true }) {
                    Icon(Icons.Rounded.AutoAwesome, "保存为智能文件夹", tint = scheme.primary)
                }
            else
                IconButton(onClick = tapped { syntax = true }) {
                    Icon(
                        Icons.AutoMirrored.Rounded.HelpOutline,
                        "搜索语法",
                        tint = scheme.onSurfaceVariant,
                    )
                }
            if (q.isNotEmpty())
                IconButton(onClick = tapped(Buzz.Back) { q = "" }) {
                    Icon(Icons.Rounded.Close, "清除")
                }
        }
        com.tomato.miaoji.ui.kit.ConnectedChoice(
            scopes,
            scope,
            onSelect = { scope = it },
            modifier =
                Modifier.exitFirst()
                    .fillMaxWidth()
                    .horizontalScroll(androidx.compose.foundation.rememberScrollState())
                    .padding(horizontal = Space.l),
            fill = false,
            tagPrefix = "search_scope",
        )
        Box(Modifier.fillMaxSize().exitFirst(), contentAlignment = Alignment.TopCenter) {
            val full = StaggeredGridItemSpan.FullLine
            CompositionLocalProvider(LocalRiseMemory provides hitRise) {
                LazyVerticalStaggeredGrid(
                    columns =
                        if (settings.grid) StaggeredGridCells.Adaptive(156.dp)
                        else StaggeredGridCells.Fixed(1),
                    modifier = Modifier.widthIn(max = Space.readable).fillMaxSize(),
                    contentPadding =
                        PaddingValues(
                            start = Space.l,
                            end = Space.l,
                            top = Space.l,
                            bottom = Space.x5,
                        ),
                    verticalItemSpacing = Space.m,
                    horizontalArrangement = Arrangement.spacedBy(Space.m),
                ) {
                    if (key.isEmpty()) {
                        val week =
                            java.text
                                .SimpleDateFormat("yyyy-MM-dd", java.util.Locale.CHINA)
                                .format(
                                    java.util.Date(System.currentTimeMillis() - 7 * 86_400_000L)
                                )
                        val quick =
                            listOf(
                                "已置顶" to "is:pinned",
                                "已收藏" to "is:starred",
                                "有提醒" to "has:remind",
                                "含链接" to "has:link",
                                "含代码" to "has:code",
                                "含表格" to "has:table",
                                "近 7 天" to "after:$week",
                            ) + folders.take(6).map { "在 ${it.name}" to "in:${it.name}" }
                        // 三段内容按出现顺序接力错峰：快捷条件、标签、最近搜索
                        item(key = "quickTitle", span = full) {
                            Text(
                                "快捷条件",
                                style = MaterialTheme.typography.titleMedium,
                                color = scheme.primary,
                                modifier = Modifier.rise(0, step = 24, cap = 40),
                            )
                        }
                        item(key = "quick", span = full) {
                            FlowRow(
                                horizontalArrangement = Arrangement.spacedBy(Space.s),
                                verticalArrangement = Arrangement.spacedBy(Space.s),
                            ) {
                                quick.forEachIndexed { i, (label, op) ->
                                    Box(Modifier.rise(i + 1, step = 24, cap = 40)) {
                                        com.tomato.miaoji.ui.kit.ActionPill(label) {
                                            q = (q.trim() + " " + op).trim()
                                        }
                                    }
                                }
                            }
                        }
                        val tagBase = quick.size + 1
                        if (tagCloud.isNotEmpty()) {
                            item(key = "tagsTitle", span = full) {
                                Text(
                                    "标签",
                                    style = MaterialTheme.typography.titleMedium,
                                    color = scheme.primary,
                                    modifier = Modifier.rise(tagBase, step = 24, cap = 40),
                                )
                            }
                            item(key = "tags", span = full) {
                                FlowRow(
                                    horizontalArrangement = Arrangement.spacedBy(Space.s),
                                    verticalArrangement = Arrangement.spacedBy(Space.s),
                                ) {
                                    tagCloud.forEachIndexed { i, (t, n) ->
                                        val c =
                                            1 +
                                                (t.substringBefore('/').hashCode() and
                                                    Int.MAX_VALUE) % 7
                                        val fg = scheme.onSurface
                                        val source = remember { com.tomato.miaoji.ui.kit.HeldInteractionSource() }
                                        Row(
                                            Modifier.rise(tagBase + 1 + i, step = 24, cap = 40)
                                                .pressScale(source, 0.92f)
                                                .clip(CircleShape)
                                                .background(
                                                    com.tomato.miaoji.ui.theme.noteColor(
                                                        c,
                                                        dark,
                                                        scheme.surfaceContainerHigh,
                                                    )
                                                )
                                                .clickable(
                                                    interactionSource = source,
                                                    indication = androidx.compose.material3.ripple(),
                                                ) {
                                                    q = "#$t"
                                                }
                                                .heightIn(min = 40.dp)
                                                .padding(horizontal = Space.l),
                                            verticalAlignment = Alignment.CenterVertically,
                                        ) {
                                            if (t in settings.pinnedTags)
                                                Icon(
                                                    Icons.Rounded.PushPin,
                                                    "置顶",
                                                    modifier = Modifier.size(16.dp),
                                                    tint = fg,
                                                )
                                            Text(
                                                "#$t",
                                                style = MaterialTheme.typography.labelLarge,
                                                color = fg,
                                                modifier = Modifier.weight(1f, fill = false),
                                            )
                                            Spacer(Modifier.width(Space.s))
                                            Text(
                                                "$n",
                                                style = MaterialTheme.typography.labelLarge,
                                                fontWeight =
                                                    androidx.compose.ui.text.font.FontWeight.Black,
                                                color = fg,
                                            )
                                        }
                                    }
                                }
                            }
                        }
                        if (recent.isNotEmpty()) {
                            val base = tagBase + tagCloud.size + 1
                            item(key = "recentTitle", span = full) {
                                Row(
                                    verticalAlignment = Alignment.CenterVertically,
                                    modifier =
                                        Modifier.padding(top = Space.m)
                                            .rise(base, step = 24, cap = 40),
                                ) {
                                    Text(
                                        "最近搜索",
                                        style = MaterialTheme.typography.titleMedium,
                                        color = scheme.primary,
                                        modifier = Modifier.weight(1f),
                                    )
                                    TextButton(
                                        onClick =
                                            tapped {
                                                app.prefs.recentSearches = emptyList()
                                                recent = emptyList()
                                            }
                                    ) {
                                        Text("清除")
                                    }
                                }
                            }
                            recent.forEachIndexed { i, r ->
                                item(key = "r$r", span = full) {
                                    Row(
                                        Modifier.fillMaxWidth()
                                            .animateItem(fadeInSpec = Motion.itemFadeIn, placementSpec = Motion.offsetSpatial, fadeOutSpec = Motion.itemFadeOut)
                                            .rise(base + 1 + i, step = 24, cap = 40)
                                            .clip(RoundedCornerShape(Radius.m))
                                            .clickable { q = r }
                                            .heightIn(min = 48.dp)
                                            .padding(horizontal = Space.xs),
                                        verticalAlignment = Alignment.CenterVertically,
                                    ) {
                                        Icon(
                                            Icons.Rounded.History,
                                            null,
                                            tint = scheme.onSurfaceVariant,
                                        )
                                        Spacer(Modifier.size(Space.l))
                                        Text(r, style = MaterialTheme.typography.bodyLarge)
                                    }
                                }
                            }
                        }
                    } else if (noteHits.isEmpty() && todoHits.isEmpty()) {
                        item(key = "empty", span = full) {
                            EmptyState(Icons.Rounded.SearchOff, "没有找到“$key”", replay = scope)
                        }
                    } else {
                        if (noteHits.isNotEmpty())
                            item(key = "nh", span = full) {
                                Row(verticalAlignment = Alignment.CenterVertically) {
                                    Text(
                                        "笔记 ${noteHits.size}",
                                        style = MaterialTheme.typography.titleMedium,
                                        color = scheme.primary,
                                        modifier = Modifier.weight(1f),
                                    )
                                    com.tomato.miaoji.ui.kit.LayoutToggle(settings.grid) { g ->
                                        hitRise.seen.addAll(noteHits.map { it.id })
                                        app.prefs.update { it.copy(grid = g) }
                                    }
                                }
                            }
                        itemsIndexed(
                            noteHits,
                            key = { _, n -> n.id },
                            contentType = { _, _ -> "note" },
                        ) { i, n ->
                            NoteCard(
                                n,
                                compact = settings.grid,
                                selected = false,
                                showImages = settings.showPreviewImages,
                                highlight = mark,
                                reveal = secretOk,
                                modifier =
                                    Modifier.animateItem(
                                            fadeInSpec = null,
                                            fadeOutSpec = null,
                                            placementSpec = Motion.offsetSpatial,
                                        )
                                        .rise(i, n.id),
                                onClick = {
                                    keep(key)
                                    nav.go(Route.Editor(n.id, "note-${n.id}"))
                                },
                                onLongClick = {},
                            )
                        }
                        if (todoHits.isNotEmpty())
                            item(key = "th", span = full) {
                                Text(
                                    "待办 ${todoHits.size}",
                                    style = MaterialTheme.typography.titleMedium,
                                    color = scheme.primary,
                                    modifier = Modifier.padding(top = Space.s),
                                )
                            }
                        todoHits.forEach { t ->
                            item(key = "t" + t.id, span = full, contentType = "todo") {
                                Row(
                                    Modifier.fillMaxWidth()
                                        .animateItem(fadeInSpec = Motion.itemFadeIn, placementSpec = Motion.offsetSpatial, fadeOutSpec = Motion.itemFadeOut)
                                        .clip(RoundedCornerShape(Radius.lx))
                                        .background(scheme.surfaceContainerLow)
                                        .heightIn(min = 60.dp)
                                        .padding(horizontal = Space.l, vertical = Space.m),
                                    verticalAlignment = Alignment.CenterVertically,
                                ) {
                                    Icon(
                                        Icons.Rounded.TaskAlt,
                                        null,
                                        tint = if (t.done) scheme.primary else scheme.outline,
                                    )
                                    Spacer(Modifier.size(Space.m))
                                    Column(Modifier.weight(1f)) {
                                        Text(
                                            highlighted(t.text, mark, scheme.primary),
                                            style = MaterialTheme.typography.bodyLarge,
                                            maxLines = 2,
                                            overflow = TextOverflow.Ellipsis,
                                        )
                                        if (t.dueAt > 0)
                                            Text(
                                                Fmt.due(t.dueAt),
                                                style = MaterialTheme.typography.bodyMedium,
                                                color = scheme.onSurfaceVariant,
                                            )
                                    }
                                }
                            }
                        }
                    }
                }
            }
        }
    }
    if (saveSmart)
        com.tomato.miaoji.ui.kit.InputDialog(
            "保存为智能文件夹",
            initial = key.take(20),
            label = "名称",
            onDismiss = { saveSmart = false },
        ) { name ->
            app.prefs.smartFolders =
                app.prefs.smartFolders +
                    com.tomato.miaoji.data.SmartFolder(com.tomato.miaoji.data.newId(), name, key)
            nav.toast("已保存到首页筛选栏")
        }
    if (syntax)
        com.tomato.miaoji.ui.kit.MiaoDialog(
            onDismiss = { syntax = false },
            title = "搜索语法",
            confirm = null,
            dismiss = "完成",
        ) {
            Query.help.forEach { (ex, desc) ->
                Row(
                    Modifier.fillMaxWidth()
                        .clip(RoundedCornerShape(Radius.m))
                        .clickable {
                            q = (q.trim() + " " + ex).trim()
                            syntax = false
                        }
                        .padding(vertical = Space.s)
                ) {
                    Text(
                        ex,
                        style = MaterialTheme.typography.titleSmall,
                        color = scheme.primary,
                        modifier = Modifier.width(140.dp),
                    )
                    Text(
                        desc,
                        style = MaterialTheme.typography.bodyLarge,
                        color = scheme.onSurfaceVariant,
                    )
                }
            }
        }
}
