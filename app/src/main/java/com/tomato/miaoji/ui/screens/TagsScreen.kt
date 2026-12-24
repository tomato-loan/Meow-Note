package com.tomato.miaoji.ui.screens

import androidx.compose.animation.*
import androidx.compose.foundation.background
import androidx.compose.foundation.combinedClickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.grid.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.Sort
import androidx.compose.material.icons.outlined.PushPin
import androidx.compose.material.icons.rounded.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.input.nestedscroll.nestedScroll
import androidx.compose.ui.platform.LocalFocusManager
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.tomato.miaoji.MiaojiApp
import com.tomato.miaoji.data.*
import com.tomato.miaoji.ui.LocalNav
import com.tomato.miaoji.ui.LocalWindowClass
import com.tomato.miaoji.ui.Route
import com.tomato.miaoji.ui.Session
import com.tomato.miaoji.ui.kit.*
import com.tomato.miaoji.ui.kit.OutlinedTextField
import com.tomato.miaoji.ui.kit.Button
import com.tomato.miaoji.ui.kit.FilledTonalButton
import com.tomato.miaoji.ui.kit.IconButton
import com.tomato.miaoji.ui.kit.TextButton
import com.tomato.miaoji.ui.theme.*
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.drop
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun TagsScreen() {
    val app = MiaojiApp.instance
    val nav = LocalNav.current
    val settings by app.prefs.settings.collectAsState()
    val notes by app.store.notes.collectAsState()
    val day by app.prefs.today.collectAsState()
    val unlocked by Session.secretUnlocked
    val live =
        remember(notes, unlocked) {
            notes.filter { it.trashedAt == 0L && (!it.secret || unlocked) }
        }
    val index by
        key(unlocked) {
            produceState<TagIndex?>(null, live, day) {
                value = withContext(Dispatchers.Default) { TagIndex.build(live) }
            }
        }
    val catalog = index
    if (catalog == null) {
        Box(Modifier.fillMaxSize(), contentAlignment = Alignment.Center) { BusyBlock() }
        return
    }
    val pins = settings.pinnedTags
    var query by rememberSaveable { mutableStateOf("") }
    var sort by rememberSaveable { mutableStateOf(TagSort.Count) }
    var menu by rememberSaveable { mutableStateOf<String?>(null) }
    var editing by rememberSaveable { mutableStateOf<String?>(null) }
    var removing by rememberSaveable { mutableStateOf<String?>(null) }
    var adding by rememberSaveable { mutableStateOf(false) }
    var saving by remember { mutableStateOf(false) }
    val list = remember(catalog, query, sort, pins) { catalog.visible(query, sort, pins) }
    val state = rememberLazyGridState()
    LaunchedEffect(state) {
        snapshotFlow { query to sort }.drop(1).collect { state.scrollToItem(0) }
    }
    val scope = rememberCoroutineScope()
    val bar = TopAppBarDefaults.exitUntilCollapsedScrollBehavior()
    val focus = LocalFocusManager.current
    val compact = LocalWindowClass.current.shortHeight
    val scheme = MaterialTheme.colorScheme
    val dark = LocalDark.current
    fun write(tag: String) {
        nav.go(Route.Editor(newId(), "tag", text = "#$tag\n\n"))
    }
    fun pin(tag: String) {
        app.prefs.update {
            it.copy(
                pinnedTags = if (tag in it.pinnedTags) it.pinnedTags - tag else it.pinnedTags + tag
            )
        }
        if (tag !in pins) scope.launch { state.animateScrollToItem(0) }
    }
    fun apply(old: String, new: String?) {
        if (saving) return
        saving = true
        val before = app.prefs.settings.value.pinnedTags
        val after = TagOps.pinsAfter(before, old, new)
        app.scope.launch {
            try {
                val edits =
                    withContext(Dispatchers.Default) {
                        live.mapNotNull { note ->
                            if (
                                note.tags.none {
                                    it == old || new != null && it.startsWith("$old/")
                                }
                            )
                                return@mapNotNull null
                            val body =
                                if (new == null) TagOps.remove(note.body, old)
                                else TagOps.rename(note.body, old, new)
                            if (body != note.body) TagEdit(note, body) else null
                        }
                    }
                if (
                    edits.isEmpty() || !Session.secretUnlocked.value && edits.any { it.note.secret }
                )
                    throw TagConflict()
                app.store.editTags(edits)
                if (before != after) app.prefs.update { it.copy(pinnedTags = after) }
                query = ""
                val verb =
                    when {
                        new == null -> "已移除标签"
                        catalog.entries.any { it.name == new } -> "已合并标签"
                        else -> "已重命名"
                    }
                nav.toast("$verb，涉及 ${edits.size} 篇", "撤销") {
                    app.scope.launch {
                        try {
                            if (!Session.secretUnlocked.value && edits.any { it.note.secret })
                                throw TagConflict()
                            app.store.editTags(edits.map { it.reversed() })
                            app.prefs.update {
                                it.copy(
                                    pinnedTags =
                                        (it.pinnedTags - (after - before)) + (before - after)
                                )
                            }
                            nav.toast("已撤销")
                        } catch (_: TagConflict) {
                            nav.toast("笔记已变化或已锁定，未撤销。可在笔记历史中恢复")
                        } catch (_: android.database.SQLException) {
                            nav.toast("撤销失败，请检查存储空间后从笔记历史恢复")
                        }
                    }
                }
            } catch (_: TagConflict) {
                nav.toast("笔记已变化或已锁定，请重新选择标签")
            } catch (_: android.database.SQLException) {
                nav.toast("未能保存，请检查可用空间后重试")
            } finally {
                saving = false
            }
        }
    }
    Column(
        Modifier.fillMaxSize().background(pageColor()).nestedScroll(bar.nestedScrollConnection)
    ) {
        PageBar("标签", bar) {
            IconButton(onClick = tapped { adding = true }) { Icon(Icons.Rounded.Add, "带标签写笔记") }
        }
        if (saving) LinearProgressIndicator(modifier = Modifier.fillMaxWidth())
        LazyVerticalGrid(
            columns = GridCells.Adaptive(290.dp),
            state = state,
            modifier =
                Modifier.align(Alignment.CenterHorizontally)
                    .widthIn(max = Space.readable)
                    .fillMaxSize()
                    .windowInsetsPadding(WindowInsets.navigationBars)
                    .imePadding(),
            contentPadding =
                PaddingValues(
                    start = Space.page,
                    end = Space.page,
                    top = Space.s,
                    bottom = Space.x5,
                ),
            horizontalArrangement = Arrangement.spacedBy(Space.s),
            verticalArrangement = Arrangement.spacedBy(Space.s),
        ) {
            val full: LazyGridItemSpanScope.() -> GridItemSpan = { GridItemSpan(maxLineSpan) }
            if (catalog.entries.isEmpty()) {
                item(key = "empty", span = full, contentType = "message") {
                    EmptyState(Icons.Rounded.Tag, "还没有标签", compact = compact) {
                        Button(onClick = tapped { adding = true }) { Text("写第一篇") }
                    }
                }
                return@LazyVerticalGrid
            }
            item(key = "search", span = full, contentType = "search") {
                TagFilters(query, sort, onInput = { query = it }, onSort = { sort = it })
            }
            if (list.isEmpty())
                item(key = "noMatch", span = full, contentType = "message") {
                    EmptyState(Icons.Rounded.SearchOff, "没有匹配的标签", compact = compact) {
                        TextButton(
                            onClick =
                                tapped {
                                    query = ""
                                    focus.clearFocus()
                                }
                        ) {
                            Text("清除筛选")
                        }
                    }
                }
            items(list, key = { "tag:${it.name}" }, contentType = { "tag" }) { entry ->
                TagRow(
                    entry,
                    entry.name in pins,
                    dark,
                    Modifier.animateItem(fadeInSpec = Motion.itemFadeIn, placementSpec = Motion.offsetSpatial, fadeOutSpec = Motion.itemFadeOut),
                    onOpen = {
                        focus.clearFocus()
                        nav.go(Route.Search("#${entry.name}"))
                    },
                    onPin = { pin(entry.name) },
                    onMore = { menu = entry.name },
                    onRename = { editing = entry.name },
                )
            }
        }
    }
    menu?.let { tag ->
        val entry = catalog.entries.firstOrNull { it.name == tag }
        if (entry != null) {
            val sheet = rememberSheetState { menu = null }
            MiaoSheet(sheet) {
                Column(Modifier.verticalScroll(rememberScrollState()).padding(bottom = Space.l)) {
                    Text(
                        "#$tag",
                        Modifier.padding(horizontal = Space.xl, vertical = Space.m),
                        style = MaterialTheme.typography.headlineSmall,
                    )
                    ListRow("查看笔记", Icons.Rounded.Search) {
                        sheet.close { nav.go(Route.Search("#$tag")) }
                    }
                    ListRow("带标签写笔记", Icons.Rounded.EditNote) { sheet.close { write(tag) } }
                    ListRow("重命名或合并", Icons.Rounded.Edit) { sheet.close { editing = tag } }
                    ListRow("删除标签", Icons.Rounded.Delete, danger = true) {
                        sheet.close { removing = tag }
                    }
                }
            }
        }
    }
    if (adding)
        TagInput(null, catalog, onDismiss = { adding = false }) {
            adding = false
            write(it)
        }
    editing?.let { tag ->
        if (catalog.entries.any { it.name == tag })
            TagInput(tag, catalog, onDismiss = { editing = null }) {
                editing = null
                apply(tag, it)
            }
    }
    removing?.let { tag ->
        val entry = catalog.entries.firstOrNull { it.name == tag } ?: return@let
        ConfirmDialog(
            "删除标签？",
            "从 ${entry.count} 篇笔记中移除 #$tag。笔记和子标签会保留。",
            "删除",
            danger = true,
            onDismiss = { removing = null },
        ) {
            removing = null
            apply(tag, null)
        }
    }
}

@Composable
private fun TagFilters(
    query: String,
    sort: TagSort,
    onInput: (String) -> Unit,
    onSort: (TagSort) -> Unit,
) {
    val scheme = MaterialTheme.colorScheme
    val focus = LocalFocusManager.current
    var open by rememberSaveable { mutableStateOf(false) }
    Row(
        Modifier.fillMaxWidth().padding(vertical = Space.xs),
        horizontalArrangement = Arrangement.spacedBy(Space.s),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        BasicTextField(
            query,
            { onInput(it.take(64)) },
            singleLine = true,
            textStyle = MaterialTheme.typography.bodyLarge.copy(color = scheme.onSurface),
            cursorBrush = SolidColor(scheme.primary),
            keyboardOptions = KeyboardOptions(imeAction = ImeAction.Search),
            keyboardActions = KeyboardActions(onSearch = { focus.clearFocus() }),
            modifier =
                Modifier.weight(1f)
                    .clip(CircleShape)
                    .background(scheme.surfaceContainerHigh)
                    .heightIn(min = 52.dp)
                    .semantics { contentDescription = "筛选标签" },
            decorationBox = { field ->
                Row(
                    Modifier.padding(start = Space.l, end = Space.xs),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    Icon(Icons.Rounded.Search, null, tint = scheme.onSurfaceVariant)
                    Spacer(Modifier.width(Space.s))
                    Box(Modifier.weight(1f)) {
                        if (query.isEmpty())
                            Text(
                                "搜索标签",
                                color = scheme.onSurfaceVariant,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis,
                            )
                        field()
                    }
                    if (query.isNotEmpty())
                        IconButton(onClick = tapped { onInput("") }) {
                            Icon(Icons.Rounded.Close, "清除筛选")
                        }
                }
            },
        )
        Box {
            FilledTonalButton(
                onClick =
                    tapped {
                        focus.clearFocus()
                        open = true
                    },
                modifier = Modifier.heightIn(min = 52.dp),
                contentPadding = PaddingValues(horizontal = Space.l),
            ) {
                Icon(Icons.AutoMirrored.Rounded.Sort, "标签排序", Modifier.size(Dim.iconS))
                Spacer(Modifier.width(Space.s))
                AnimatedContent(
                    sort,
                    transitionSpec = { counter(targetState.ordinal > initialState.ordinal) },
                    label = "sort",
                ) {
                    Text(it.label)
                }
            }
            com.tomato.miaoji.ui.kit.Menu(
                open,
                onDismiss = { open = false },
                entries =
                    TagSort.entries.map { order ->
                        com.tomato.miaoji.ui.kit.MenuEntry("按${order.label}", Icons.Rounded.Sort, selected = sort == order) {
                            open = false
                            onSort(order)
                        }
                    },
            )
        }
    }
}

@Composable
private fun TagRow(
    entry: TagEntry,
    pinned: Boolean,
    dark: Boolean,
    modifier: Modifier,
    onOpen: () -> Unit,
    onPin: () -> Unit,
    onMore: () -> Unit,
    onRename: () -> Unit,
) {
    val scheme = MaterialTheme.colorScheme
    val name = entry.name
    val color = 1 + (name.substringBefore('/').hashCode() and Int.MAX_VALUE) % 7
    val paper by
        animateColorAsState(
            if (pinned) scheme.secondaryContainer else scheme.surfaceContainerLow,
            Motion.defaultEffects(),
            label = "tagPaper",
        )
    Row(
        modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(Radius.lx))
            .background(paper)
            .combinedClickable(
                onClickLabel = "查看笔记",
                onClick = onOpen,
                onLongClickLabel = "重命名",
                onLongClick = onRename,
            )
            .padding(start = Space.m, end = Space.xs)
            .heightIn(min = 84.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        IconTile(
            Icons.Rounded.Tag,
            tint = scheme.onSurface,
            container = noteColor(color, dark, scheme.primaryContainer),
            shape =
                RoundedCornerShape(
                    topStart = Radius.l,
                    bottomStart = Radius.l,
                    topEnd = Radius.s,
                    bottomEnd = Radius.l,
                ),
        )
        Column(Modifier.weight(1f).padding(horizontal = Space.m, vertical = Space.m)) {
            Text(
                name,
                style = MaterialTheme.typography.titleMedium,
                fontWeight = FontWeight.Bold,
                color = scheme.onSurface,
            )
            FlowRow(horizontalArrangement = Arrangement.spacedBy(Space.m)) {
                Text(
                    "${entry.count} 篇",
                    style = MaterialTheme.typography.bodyMedium,
                    color = scheme.onSurfaceVariant,
                )
                Text(
                    remember(entry.updated) { Fmt.relative(entry.updated) },
                    style = MaterialTheme.typography.bodyMedium,
                    color = scheme.onSurfaceVariant,
                )
            }
        }
        IconButton(onClick = tapped { onPin() }) {
            com.tomato.miaoji.ui.kit.MorphIcon(
                if (pinned) Icons.Rounded.PushPin else Icons.Outlined.PushPin,
                if (pinned) "取消置顶 $name" else "置顶 $name",
                tint = if (pinned) scheme.primary else scheme.onSurfaceVariant,
            )
        }
        IconButton(onClick = tapped { onMore() }) {
            Icon(Icons.Rounded.MoreVert, "管理 $name", tint = scheme.onSurfaceVariant)
        }
    }
}

@Composable
private fun TagInput(
    old: String?,
    index: TagIndex,
    onDismiss: () -> Unit,
    onSave: (String) -> Unit,
) {
    var input by rememberSaveable(old) { mutableStateOf(old.orEmpty()) }
    val name = input.trim()
    val names = remember(index) { index.entries.map { it.name }.toSet() }
    val children =
        remember(names, old) {
            if (old == null) emptyList() else names.filter { it.startsWith("$old/") }
        }
    val merge =
        old != null &&
            name != old &&
            (name in names || children.any { name + it.substring(old.length) in names })
    val error =
        when {
            name.isBlank() -> "请填写标签名"
            name.length > 24 -> "标签名最多 24 个字"
            !TagOps.valid(name) -> "请用文字、数字、下划线或短横线，分层用 /"
            name == old -> "请换一个新名称"
            old != null && name.startsWith("$old/") -> "不能移到自己的子标签下"
            old != null && children.any { it.length - old.length + name.length > 24 } ->
                "改名后子标签会超过 24 个字，请缩短名称"
            else -> null
        }
    val title =
        when {
            old == null -> "带标签写笔记"
            merge -> "合并标签"
            children.isNotEmpty() -> "重命名标签及子标签"
            else -> "重命名标签"
        }
    MiaoDialog(
        onDismiss,
        title,
        check = { error },
        confirm = if (old == null) "开始写" else if (merge) "合并" else "保存",
        onConfirm = { onSave(name) },
    ) {
        OutlinedTextField(
            input,
            { input = it.removePrefix("#").take(64) },
            singleLine = true,
            label = { Text("标签名") },
            prefix = { Text("#") },
            modifier = Modifier.fillMaxWidth(),
            shape = RoundedCornerShape(Radius.l),
        )
    }
}
