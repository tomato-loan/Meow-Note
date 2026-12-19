package com.tomato.miaoji.ui.screens

import androidx.activity.compose.BackHandler
import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.slideInHorizontally
import androidx.compose.animation.slideOutHorizontally
import androidx.compose.animation.togetherWith
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.ContentCopy
import androidx.compose.material.icons.rounded.History
import androidx.compose.material.icons.rounded.Restore
import androidx.compose.material3.Button
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.tomato.miaoji.MiaojiApp
import com.tomato.miaoji.data.Diff
import com.tomato.miaoji.data.DiffKind
import com.tomato.miaoji.data.Note
import com.tomato.miaoji.data.Revision
import com.tomato.miaoji.ui.LocalNav
import com.tomato.miaoji.ui.Route
import com.tomato.miaoji.ui.kit.ConfirmDialog
import com.tomato.miaoji.ui.kit.EmptyState
import com.tomato.miaoji.ui.kit.Fmt
import com.tomato.miaoji.ui.kit.PageScaffold
import com.tomato.miaoji.ui.kit.Tag
import com.tomato.miaoji.ui.kit.rise
import com.tomato.miaoji.ui.kit.tapped
import com.tomato.miaoji.ui.theme.Dim
import com.tomato.miaoji.ui.theme.Motion
import com.tomato.miaoji.ui.theme.Radius
import com.tomato.miaoji.ui.theme.Space

// 版本历史：列出自动保存的历史版本，与当前内容逐行对比，可恢复或另存为新笔记
@Composable
fun RevisionsScreen(noteId: String) {
    val app = MiaojiApp.instance
    val nav = LocalNav.current
    val notes by app.store.notes.collectAsState()
    val current = notes.firstOrNull { it.id == noteId }
    var list by remember { mutableStateOf<List<Revision>?>(null) }
    var open by remember { mutableStateOf<Revision?>(null) }
    var confirm by remember { mutableStateOf<Revision?>(null) }

    LaunchedEffect(noteId, current?.updated) {
        list = runCatching { app.store.revisions(noteId) }.getOrDefault(emptyList())
    }
    BackHandler(open != null) { open = null }

    if (current == null) {
        PageScaffold("版本历史") { EmptyState(Icons.Rounded.History, "笔记已不存在") }
        return
    }

    AnimatedContent(
        open,
        transitionSpec = {
            val fwd = targetState != null
            (slideInHorizontally(Motion.offsetSpatial) { if (fwd) it / 4 else -it / 8 } +
                    fadeIn(Motion.defaultEffects()))
                .togetherWith(
                    slideOutHorizontally(Motion.offsetSpatial) { if (fwd) -it / 8 else it / 4 } +
                        fadeOut(Motion.fastEffects())
                )
        },
        label = "rev",
    ) { r ->
        if (r == null) RevisionList(current, list, onOpen = { open = it })
        else
            RevisionDetail(
                r,
                current,
                onRestore = { confirm = r },
                onCopy = {
                    val now = System.currentTimeMillis()
                    val copy =
                        Note(
                            title = (r.title.ifBlank { "无标题" }) + "（${Fmt.stamp(r.at)}）",
                            body = r.body,
                            folderId = current.folderId,
                            created = now,
                            updated = now,
                        )
                    app.store.saveNote(copy)
                    nav.toast("已另存为新笔记", "打开") { nav.go(Route.Editor(copy.id, "copy")) }
                },
            )
    }

    confirm?.let { r ->
        ConfirmDialog("恢复到此版本", "当前内容会先存入版本历史，随时可以再恢复回来。", "恢复", onDismiss = { confirm = null }) {
            app.store.checkpoint(current.id)
            app.store.saveNote(current.copy(title = r.title, body = r.body))
            open = null
            nav.back()
            nav.toast("已恢复到 ${Fmt.full(r.at)} 的版本")
        }
    }
}

@Composable
private fun RevisionList(current: Note, list: List<Revision>?, onOpen: (Revision) -> Unit) {
    val scheme = MaterialTheme.colorScheme
    PageScaffold("版本历史") {
        RevisionRow(
            current.title,
            current.updated,
            null,
            Modifier.rise(0),
            highlight = true,
            last = list.isNullOrEmpty(),
        ) {}
        if (list != null && list.isEmpty()) {
            EmptyState(Icons.Rounded.History, "还没有历史版本")
        } else if (list != null) {
            list.forEachIndexed { i, r ->
                val stat =
                    remember(r.id, current.body) {
                        Diff.stat(
                            Diff.lines(r.title + "\n" + r.body, current.title + "\n" + current.body)
                        )
                    }
                RevisionRow(
                    r.title,
                    r.at,
                    stat.added to stat.removed,
                    Modifier.rise(i + 1),
                    last = i == list.lastIndex,
                ) {
                    onOpen(r)
                }
            }
        }
    }
}

// 时间线行：左侧圆点与连线，右侧为时间、标题和改动量
@Composable
private fun RevisionRow(
    title: String,
    at: Long,
    change: Pair<Int, Int>?,
    modifier: Modifier,
    highlight: Boolean = false,
    last: Boolean = false,
    onClick: () -> Unit,
) {
    val scheme = MaterialTheme.colorScheme
    Row(
        modifier
            .padding(horizontal = Space.l)
            .fillMaxWidth()
            .height(androidx.compose.foundation.layout.IntrinsicSize.Min)
    ) {
        Box(Modifier.width(Space.x3).fillMaxHeight(), contentAlignment = Alignment.TopCenter) {
            if (!last)
                Box(
                    Modifier.padding(top = Space.xxl)
                        .width(2.dp)
                        .fillMaxHeight()
                        .background(scheme.outlineVariant)
                )
            Box(
                Modifier.padding(top = Space.xl)
                    .size(if (highlight) 14.dp else 10.dp)
                    .clip(CircleShape)
                    .background(if (highlight) scheme.primary else scheme.outline)
            )
        }
        Row(
            Modifier.weight(1f)
                .padding(vertical = Space.xs)
                .clip(RoundedCornerShape(Radius.lx))
                .background(if (highlight) scheme.primaryContainer else scheme.surfaceContainerLow)
                .then(
                    if (highlight) Modifier
                    else Modifier.clickable(onClick = tapped(action = onClick))
                )
                .heightIn(min = 64.dp)
                .padding(horizontal = Space.l, vertical = Space.m),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Column(Modifier.weight(1f)) {
                Text(
                    if (highlight) "当前" else Fmt.full(at),
                    style = MaterialTheme.typography.titleMedium,
                    color = if (highlight) scheme.onPrimaryContainer else scheme.onSurface,
                )
                Text(
                    title.ifBlank { "无标题" },
                    style = MaterialTheme.typography.bodyMedium,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                    color = if (highlight) scheme.onPrimaryContainer else scheme.onSurfaceVariant,
                )
            }
            if (change != null) {
                if (change.first > 0) Tag("+${change.first}", tint = scheme.primary)
                if (change.second > 0) {
                    Spacer(Modifier.width(Space.xs))
                    Tag("−${change.second}", tint = scheme.error)
                }
            }
        }
    }
}

@Composable
private fun RevisionDetail(r: Revision, current: Note, onRestore: () -> Unit, onCopy: () -> Unit) {
    val scheme = MaterialTheme.colorScheme
    val diff =
        remember(r.id, current.body, current.title) {
            Diff.lines(r.title + "\n" + r.body, current.title + "\n" + current.body)
        }
    val hunks = remember(diff) { Diff.hunks(diff) }
    val stat = remember(diff) { Diff.stat(diff) }
    PageScaffold(Fmt.full(r.at)) {
        Row(
            Modifier.padding(horizontal = Space.page),
            horizontalArrangement = Arrangement.spacedBy(Space.s),
        ) {
            Tag("+${stat.added}", tint = scheme.primary)
            Tag("−${stat.removed}", tint = scheme.error)
        }
        Spacer(Modifier.height(Space.m))
        Column(
            Modifier.padding(horizontal = Space.l)
                .fillMaxWidth()
                .clip(RoundedCornerShape(Radius.xl))
                .background(scheme.surfaceContainerLow)
                .padding(vertical = Space.m)
        ) {
            if (stat.added == 0 && stat.removed == 0)
                Text(
                    "与当前内容相同",
                    style = MaterialTheme.typography.bodyLarge,
                    modifier = Modifier.padding(Space.l),
                )
            hunks.forEach { l ->
                if (l == null)
                    Text(
                        "⋯",
                        style = MaterialTheme.typography.bodyMedium,
                        color = scheme.outline,
                        modifier = Modifier.padding(horizontal = Space.l, vertical = Space.xxs),
                    )
                else {
                    val (bg, fg, mark) =
                        when (l.kind) {
                            DiffKind.Added ->
                                Triple(DiffColors.added(scheme), scheme.onSurface, "+")
                            DiffKind.Removed ->
                                Triple(DiffColors.removed(scheme), scheme.onSurface, "−")
                            DiffKind.Same ->
                                Triple(
                                    androidx.compose.ui.graphics.Color.Transparent,
                                    scheme.onSurfaceVariant,
                                    " ",
                                )
                        }
                    Row(
                        Modifier.fillMaxWidth()
                            .background(bg)
                            .padding(horizontal = Space.l, vertical = Space.xxs)
                    ) {
                        Text(
                            mark,
                            style =
                                MaterialTheme.typography.bodyMedium.copy(
                                    fontFamily = FontFamily.Monospace
                                ),
                            color = fg,
                            modifier = Modifier.width(Space.l),
                        )
                        Text(
                            l.text.ifEmpty { " " },
                            style = MaterialTheme.typography.bodyMedium,
                            color = fg,
                            modifier = Modifier.weight(1f),
                        )
                    }
                }
            }
        }
        // 主操作恢复在上，另存为次操作，两者等宽不换行
        Column(
            Modifier.fillMaxWidth().padding(Space.l),
            verticalArrangement = Arrangement.spacedBy(Space.s),
        ) {
            Button(
                onClick = tapped(action = onRestore),
                modifier = Modifier.fillMaxWidth().heightIn(min = Dim.touch + Space.xs),
            ) {
                Icon(Icons.Rounded.Restore, null, modifier = Modifier.size(Dim.iconS))
                Spacer(Modifier.width(Space.s))
                Text("恢复到此版本", maxLines = 1)
            }
            OutlinedButton(
                onClick = tapped(action = onCopy),
                modifier = Modifier.fillMaxWidth().heightIn(min = Dim.touch + Space.xs),
            ) {
                Icon(Icons.Rounded.ContentCopy, null, modifier = Modifier.size(Dim.iconS))
                Spacer(Modifier.width(Space.s))
                Text("另存为新笔记", maxLines = 1)
            }
        }
    }
}

object DiffColors {
    fun added(s: androidx.compose.material3.ColorScheme) = s.primary.copy(alpha = 0.16f)

    fun removed(s: androidx.compose.material3.ColorScheme) = s.error.copy(alpha = 0.14f)
}
