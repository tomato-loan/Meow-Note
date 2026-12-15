package com.tomato.miaoji.ui.screens

import androidx.compose.runtime.getValue
import androidx.compose.runtime.setValue

import com.tomato.miaoji.ui.kit.tapped
import com.tomato.miaoji.ui.kit.Buzz

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawing
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.windowInsetsPadding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.FormatAlignLeft
import androidx.compose.material.icons.automirrored.rounded.FormatAlignRight
import androidx.compose.material.icons.rounded.Close
import androidx.compose.material.icons.rounded.FormatAlignCenter
import androidx.compose.material.icons.rounded.TaskAlt
import androidx.compose.material.icons.rounded.ViewColumn
import androidx.compose.material.icons.rounded.TableRows
import androidx.compose.material.icons.rounded.DeleteOutline
import androidx.compose.material3.Button
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextField
import androidx.compose.material3.TextFieldDefaults
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.focus.onFocusChanged
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import com.tomato.miaoji.MiaojiApp
import com.tomato.miaoji.data.Blocks
import com.tomato.miaoji.data.Note
import com.tomato.miaoji.data.TableModel
import com.tomato.miaoji.data.Todo
import com.tomato.miaoji.ui.LocalNav
import com.tomato.miaoji.ui.Route
import com.tomato.miaoji.ui.kit.FullscreenLayer
import com.tomato.miaoji.ui.kit.MiaoSheet
import com.tomato.miaoji.ui.kit.rememberSheetState
import com.tomato.miaoji.ui.theme.Radius
import com.tomato.miaoji.ui.theme.Space
import kotlinx.coroutines.delay

// 闪念速记：从通知栏磁贴或通知进入，记完即走，不打开编辑器
@Composable
fun QuickCaptureSheet(onDismiss: () -> Unit) {
    val app = MiaojiApp.instance
    val nav = LocalNav.current
    val scheme = MaterialTheme.colorScheme
    val st = rememberSheetState(onDismiss)
    val buzz = com.tomato.miaoji.ui.kit.rememberBuzz()
    var text by rememberSaveable { mutableStateOf("") }
    val focus = remember { FocusRequester() }
    LaunchedEffect(Unit) { delay(120); runCatching { focus.requestFocus() } }

    fun note() {
        val t = text.trim()
        if (t.isEmpty()) return
        val n = Note(body = "$t\n\n#闪念")
        app.store.saveNote(n)
        app.prefs.addWords(Blocks.wordCount(Note(body = t)))
        app.prefs.touchDay()
        buzz(com.tomato.miaoji.ui.kit.Buzz.Confirm)
        st.close { nav.toast("已保存闪念", "打开") { nav.go(Route.Editor(n.id, "quick")) } }
    }

    MiaoSheet(st) {
        Column(Modifier.fillMaxWidth().padding(horizontal = Space.page).padding(bottom = Space.l)) {
            Text("闪念", style = MaterialTheme.typography.titleLarge)
            Spacer(Modifier.size(Space.l))
            TextField(
                text, { text = it.take(5000) }, placeholder = { Text("此刻在想什么") }, minLines = 4,
                modifier = Modifier.fillMaxWidth().focusRequester(focus), shape = RoundedCornerShape(Radius.l), textStyle = MaterialTheme.typography.bodyLarge,
                colors = TextFieldDefaults.colors(
                    focusedIndicatorColor = Color.Transparent, unfocusedIndicatorColor = Color.Transparent,
                    focusedContainerColor = scheme.surfaceContainerHighest, unfocusedContainerColor = scheme.surfaceContainerHighest,
                ),
            )
            Spacer(Modifier.size(Space.l))
            Row(horizontalArrangement = Arrangement.spacedBy(Space.m)) {
                OutlinedButton(onClick = tapped {
                    val t = text.trim().replace('\n', ' ')
                    if (t.isNotEmpty()) { app.store.saveTodo(Todo(text = t.take(500))); buzz(com.tomato.miaoji.ui.kit.Buzz.Confirm); st.close { nav.toast("已加入待办") } }
                }, enabled = text.isNotBlank(), modifier = Modifier.weight(1f).heightIn(min = 52.dp)) {
                    Icon(Icons.Rounded.TaskAlt, null, modifier = Modifier.size(18.dp)); Spacer(Modifier.width(Space.s)); Text("加入待办")
                }
                Button(onClick = tapped { note() }, enabled = text.isNotBlank(), modifier = Modifier.weight(1f).heightIn(min = 52.dp)) { Text("保存闪念", style = MaterialTheme.typography.titleMedium) }
            }
        }
    }
}

// 可视化表格编辑：逐格输入，增删行列、切换列对齐，完成后写回 Markdown 表格
@Composable
fun TableEditor(initial: TableModel, onDismiss: () -> Unit, onDone: (String) -> Unit) {
    val scheme = MaterialTheme.colorScheme
    var t by remember { mutableStateOf(initial) }
    var sel by remember { mutableStateOf(1 to 0) }
    FullscreenLayer(onBack = onDismiss) {
        Surface(color = scheme.surface, modifier = Modifier.fillMaxSize()) {
            Column(Modifier.fillMaxSize().windowInsetsPadding(WindowInsets.safeDrawing).imePadding()) {
                Row(Modifier.fillMaxWidth().heightIn(min = 64.dp).padding(horizontal = Space.xs), verticalAlignment = Alignment.CenterVertically) {
                    IconButton(onClick = tapped(action = onDismiss)) { Icon(Icons.Rounded.Close, "放弃修改") }
                    Column(Modifier.weight(1f)) {
                        Text("编辑表格", style = MaterialTheme.typography.titleLarge)
                        Text("${t.rows - 1} × ${t.cols}", style = MaterialTheme.typography.bodyMedium, color = scheme.onSurfaceVariant)
                    }
                    Button(onClick = tapped { onDone(t.toMarkdown()) }, modifier = Modifier.padding(end = Space.s)) { Text("完成") }
                }
                Row(Modifier.fillMaxWidth().horizontalScroll(rememberScrollState()).padding(horizontal = Space.l, vertical = Space.xs), horizontalArrangement = Arrangement.spacedBy(Space.s)) {
                    SheetChip("加一行", Icons.Rounded.TableRows, false) { t = t.addRow(sel.first + 1); sel = (sel.first + 1).coerceAtLeast(1) to sel.second }
                    SheetChip("加一列", Icons.Rounded.ViewColumn, false) { t = t.addCol(sel.second + 1); sel = sel.first to sel.second + 1 }
                    SheetChip("删除此行", Icons.Rounded.DeleteOutline, false) { if (sel.first > 0 && t.rows > 2) { t = t.removeRow(sel.first); sel = sel.first.coerceAtMost(t.rows - 1) to sel.second } }
                    SheetChip("删除此列", Icons.Rounded.DeleteOutline, false) { if (t.cols > 1) { t = t.removeCol(sel.second); sel = sel.first to sel.second.coerceAtMost(t.cols - 1) } }
                    val a = t.align.getOrElse(sel.second) { 0 }
                    SheetChip(when (a) { 1 -> "居中"; 2 -> "右对齐"; else -> "左对齐" },
                        when (a) { 1 -> Icons.Rounded.FormatAlignCenter; 2 -> Icons.AutoMirrored.Rounded.FormatAlignRight; else -> Icons.AutoMirrored.Rounded.FormatAlignLeft }, true) { t = t.cycleAlign(sel.second) }
                }
                Box(Modifier.weight(1f).fillMaxWidth().verticalScroll(rememberScrollState()).horizontalScroll(rememberScrollState()).padding(Space.l)) {
                    Column(Modifier.clip(RoundedCornerShape(Radius.l)).border(1.dp, scheme.outlineVariant, RoundedCornerShape(Radius.l))) {
                        t.cells.forEachIndexed { r, row ->
                            Row {
                                row.forEachIndexed { c, v ->
                                    val active = sel == r to c
                                    BasicTextField(
                                        v.replace("\\|", "|"), { t = t.set(r, c, it.take(200)) },
                                        textStyle = (if (r == 0) MaterialTheme.typography.titleSmall else MaterialTheme.typography.bodyLarge).copy(
                                            color = scheme.onSurface, textAlign = when (t.align.getOrElse(c) { 0 }) { 1 -> TextAlign.Center; 2 -> TextAlign.End; else -> TextAlign.Start }),
                                        cursorBrush = SolidColor(scheme.primary),
                                        modifier = Modifier.width(140.dp).heightIn(min = 52.dp)
                                            .background(if (active) scheme.primaryContainer.copy(alpha = 0.5f) else if (r == 0) scheme.surfaceContainerHigh else scheme.surfaceContainerLow)
                                            .border(0.5.dp, scheme.outlineVariant)
                                            .onFocusChanged { if (it.isFocused) sel = r to c }
                                            .padding(horizontal = Space.m, vertical = Space.m),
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
