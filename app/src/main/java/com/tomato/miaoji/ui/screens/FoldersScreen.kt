package com.tomato.miaoji.ui.screens

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Add
import androidx.compose.material.icons.rounded.Delete
import androidx.compose.material.icons.rounded.Edit
import androidx.compose.material.icons.rounded.Folder
import androidx.compose.material.icons.rounded.FolderOpen
import androidx.compose.material.icons.rounded.KeyboardArrowDown
import androidx.compose.material.icons.rounded.KeyboardArrowUp
import androidx.compose.material.icons.rounded.MoreVert
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.FilledTonalButton
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import com.tomato.miaoji.MiaojiApp
import com.tomato.miaoji.data.Folder
import com.tomato.miaoji.ui.LocalNav
import com.tomato.miaoji.ui.kit.ConfirmDialog
import com.tomato.miaoji.ui.kit.EmptyState
import com.tomato.miaoji.ui.kit.Group
import com.tomato.miaoji.ui.kit.InputDialog
import com.tomato.miaoji.ui.kit.ListRow
import com.tomato.miaoji.ui.kit.PageScaffold
import com.tomato.miaoji.ui.kit.tapped
import com.tomato.miaoji.ui.theme.Space

@Composable
fun FoldersScreen() {
    val app = MiaojiApp.instance
    val nav = LocalNav.current
    val folders by app.store.folders.collectAsState()
    val notes by app.store.notes.collectAsState()
    var create by remember { mutableStateOf(false) }
    var rename by remember { mutableStateOf<Folder?>(null) }
    var delete by remember { mutableStateOf<Folder?>(null) }
    val counts =
        remember(notes) {
            notes.filter { it.trashedAt == 0L && !it.secret }.groupingBy { it.folderId }.eachCount()
        }

    fun move(f: Folder, dir: Int) {
        val list = folders.toMutableList()
        val i = list.indexOf(f)
        val j = i + dir
        if (j !in list.indices) return
        list[i] = list[j].also { list[j] = list[i] }
        list.forEachIndexed { idx, x ->
            if (x.order != idx) app.store.saveFolder(x.copy(order = idx))
        }
    }

    PageScaffold("文件夹") {
        if (folders.isEmpty()) {
            EmptyState(Icons.Rounded.FolderOpen, "还没有文件夹")
        } else {
            Group {
                folders.forEachIndexed { i, f ->
                    var menu by remember { mutableStateOf(false) }
                    ListRow(
                        f.name,
                        Icons.Rounded.Folder,
                        value = "${counts[f.id] ?: 0} 条",
                        trailing = {
                            Box {
                                IconButton(onClick = tapped { menu = true }) {
                                    Icon(Icons.Rounded.MoreVert, "管理${f.name}")
                                }
                                DropdownMenu(
                                    menu,
                                    { menu = false },
                                    shape = MaterialTheme.shapes.large,
                                ) {
                                    DropdownMenuItem(
                                        text = { Text("重命名") },
                                        leadingIcon = { Icon(Icons.Rounded.Edit, null) },
                                        onClick =
                                            tapped {
                                                menu = false
                                                rename = f
                                            },
                                    )
                                    if (i > 0)
                                        DropdownMenuItem(
                                            text = { Text("上移") },
                                            leadingIcon = {
                                                Icon(Icons.Rounded.KeyboardArrowUp, null)
                                            },
                                            onClick =
                                                tapped {
                                                    menu = false
                                                    move(f, -1)
                                                },
                                        )
                                    if (i < folders.lastIndex)
                                        DropdownMenuItem(
                                            text = { Text("下移") },
                                            leadingIcon = {
                                                Icon(Icons.Rounded.KeyboardArrowDown, null)
                                            },
                                            onClick =
                                                tapped {
                                                    menu = false
                                                    move(f, 1)
                                                },
                                        )
                                    DropdownMenuItem(
                                        text = {
                                            Text("删除", color = MaterialTheme.colorScheme.error)
                                        },
                                        leadingIcon = {
                                            Icon(
                                                Icons.Rounded.Delete,
                                                null,
                                                tint = MaterialTheme.colorScheme.error,
                                            )
                                        },
                                        onClick =
                                            tapped {
                                                menu = false
                                                delete = f
                                            },
                                    )
                                }
                            }
                        },
                    )
                }
            }
            Text(
                "未分类 ${counts[null] ?: 0} 条",
                style = MaterialTheme.typography.bodyMedium,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                modifier = Modifier.padding(horizontal = Space.page, vertical = Space.l),
            )
        }
        Spacer(Modifier.height(Space.l))
        Column(
            Modifier.fillMaxWidth().padding(horizontal = Space.page),
            verticalArrangement = Arrangement.Center,
        ) {
            FilledTonalButton(
                onClick = tapped { create = true },
                modifier = Modifier.fillMaxWidth().height(52.dp),
            ) {
                Icon(Icons.Rounded.Add, null)
                Spacer(Modifier.padding(Space.xs))
                Text("新建文件夹")
            }
        }
    }

    if (create)
        InputDialog("新建文件夹", label = "名称", confirm = "创建", onDismiss = { create = false }) { name ->
            if (folders.any { it.name == name }) nav.toast("已有同名文件夹")
            else {
                app.store.saveFolder(Folder(name = name, order = folders.size))
                nav.toast("已创建“$name”")
            }
        }
    rename?.let { f ->
        InputDialog("重命名文件夹", initial = f.name, label = "名称", onDismiss = { rename = null }) {
            app.store.saveFolder(f.copy(name = it))
        }
    }
    delete?.let { f ->
        ConfirmDialog(
            "删除“${f.name}”",
            "文件夹内的笔记会保留，并移到未分类。",
            "删除",
            danger = true,
            onDismiss = { delete = null },
        ) {
            app.store.deleteFolder(f)
        }
    }
}
