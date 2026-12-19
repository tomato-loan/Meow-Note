package com.tomato.miaoji.ui.screens

import androidx.compose.foundation.lazy.staggeredgrid.StaggeredGridItemSpan
import androidx.compose.foundation.lazy.staggeredgrid.itemsIndexed
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.DeleteOutline
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import com.tomato.miaoji.MiaojiApp
import com.tomato.miaoji.data.Note
import com.tomato.miaoji.ui.LocalNav
import com.tomato.miaoji.ui.kit.ConfirmDialog
import com.tomato.miaoji.ui.kit.EmptyState
import com.tomato.miaoji.ui.kit.LocalRiseMemory
import com.tomato.miaoji.ui.kit.MiaoDialog
import com.tomato.miaoji.ui.kit.NoteCard
import com.tomato.miaoji.ui.kit.PageGridScaffold
import com.tomato.miaoji.ui.kit.RiseMemory
import com.tomato.miaoji.ui.kit.rise
import com.tomato.miaoji.ui.kit.tapped
import com.tomato.miaoji.ui.theme.Motion

@Composable
fun TrashScreen() {
    val app = MiaojiApp.instance
    val nav = LocalNav.current
    val notes by app.store.notes.collectAsState()
    val trashed =
        remember(notes) { notes.filter { it.trashedAt > 0 }.sortedByDescending { it.trashedAt } }
    var picked by remember { mutableStateOf<Note?>(null) }
    var emptyAll by remember { mutableStateOf(false) }

    val settings by app.prefs.settings.collectAsState()

    // 宫格与列表共用一个懒加载网格，只改列数；条目 key 稳定，切换时位移动画过渡而不是整页重建
    // 入场错峰只在首次进入时播放；切换布局后新露出的卡片直接显示，避免空白
    val rise = remember { RiseMemory() }
    CompositionLocalProvider(LocalRiseMemory provides rise) {
        PageGridScaffold(
            "回收站",
            columns = if (settings.grid) 2 else 1,
            actions = {
                if (trashed.isNotEmpty()) {
                    com.tomato.miaoji.ui.kit.LayoutToggle(settings.grid) { g ->
                        rise.seen.addAll(trashed.map { it.id })
                        app.prefs.update { it.copy(grid = g) }
                    }
                    TextButton(onClick = tapped { emptyAll = true }) {
                        Text("清空", color = MaterialTheme.colorScheme.error)
                    }
                }
            },
        ) {
            if (trashed.isEmpty())
                item(key = "empty", span = StaggeredGridItemSpan.FullLine) {
                    EmptyState(Icons.Rounded.DeleteOutline, "回收站是空的")
                }
            itemsIndexed(trashed, key = { _, n -> n.id }, contentType = { _, _ -> "note" }) { i, n
                ->
                NoteCard(
                    n,
                    compact = settings.grid,
                    selected = false,
                    showImages = settings.showPreviewImages,
                    modifier =
                        Modifier.animateItem(
                                fadeInSpec = null,
                                placementSpec = Motion.offsetSpatial,
                            )
                            .rise(i, n.id),
                    onClick = { picked = n },
                    onLongClick = { picked = n },
                )
            }
        }
    }

    picked?.let { n ->
        val left =
            if (settings.trashDays > 0)
                (settings.trashDays -
                        ((System.currentTimeMillis() - n.trashedAt) / 86_400_000L).toInt())
                    .coerceAtLeast(0)
            else -1
        MiaoDialog(
            onDismiss = { picked = null },
            title = n.title.ifBlank { "未命名笔记" },
            confirm = "恢复",
            dismiss = "彻底删除",
            dismissDanger = true,
            onDismissButton = {
                app.store.destroy(listOf(n.id))
                nav.toast("已彻底删除")
            },
            onConfirm = {
                app.store.restore(listOf(n.id))
                nav.toast("已恢复")
            },
        ) {
            Text(if (left >= 0) "$left 天后自动清除，恢复前可随时彻底删除。" else "不会自动清除，恢复前可随时彻底删除。")
        }
    }
    if (emptyAll) {
        ConfirmDialog(
            "清空回收站",
            "${trashed.size} 条笔记将被彻底删除，无法恢复。",
            "清空",
            danger = true,
            onDismiss = { emptyAll = false },
        ) {
            app.store.destroy(trashed.map { it.id })
        }
    }
}
