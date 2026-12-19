package com.tomato.miaoji.ui.screens

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawing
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
import androidx.compose.material.icons.rounded.DeleteOutline
import androidx.compose.material.icons.rounded.FormatAlignCenter
import androidx.compose.material.icons.rounded.TableRows
import androidx.compose.material.icons.rounded.ViewColumn
import androidx.compose.material3.Button
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.focus.onFocusChanged
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import com.tomato.miaoji.data.TableModel
import com.tomato.miaoji.ui.kit.FullscreenLayer
import com.tomato.miaoji.ui.kit.tapped
import com.tomato.miaoji.ui.theme.Radius
import com.tomato.miaoji.ui.theme.Space

// 可视化表格编辑：逐格输入，增删行列、切换列对齐，完成后写回 Markdown 表格
@Composable
fun TableEditor(initial: TableModel, onDismiss: () -> Unit, onDone: (String) -> Unit) {
    val scheme = MaterialTheme.colorScheme
    var t by remember { mutableStateOf(initial) }
    var sel by remember { mutableStateOf(1 to 0) }
    FullscreenLayer(onBack = onDismiss) {
        Surface(color = scheme.surface, modifier = Modifier.fillMaxSize()) {
            Column(
                Modifier.fillMaxSize().windowInsetsPadding(WindowInsets.safeDrawing).imePadding()
            ) {
                Row(
                    Modifier.fillMaxWidth().heightIn(min = 64.dp).padding(horizontal = Space.xs),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    IconButton(onClick = tapped(action = onDismiss)) {
                        Icon(Icons.Rounded.Close, "放弃修改")
                    }
                    Column(Modifier.weight(1f)) {
                        Text("编辑表格", style = MaterialTheme.typography.titleLarge)
                        Text(
                            "${t.rows - 1} × ${t.cols}",
                            style = MaterialTheme.typography.bodyMedium,
                            color = scheme.onSurfaceVariant,
                        )
                    }
                    Button(
                        onClick = tapped { onDone(t.toMarkdown()) },
                        modifier = Modifier.padding(end = Space.s),
                    ) {
                        Text("完成")
                    }
                }
                Row(
                    Modifier.fillMaxWidth()
                        .horizontalScroll(rememberScrollState())
                        .padding(horizontal = Space.l, vertical = Space.xs),
                    horizontalArrangement = Arrangement.spacedBy(Space.s),
                ) {
                    SheetChip("加一行", Icons.Rounded.TableRows, false) {
                        t = t.addRow(sel.first + 1)
                        sel = (sel.first + 1).coerceAtLeast(1) to sel.second
                    }
                    SheetChip("加一列", Icons.Rounded.ViewColumn, false) {
                        t = t.addCol(sel.second + 1)
                        sel = sel.first to sel.second + 1
                    }
                    SheetChip("删除此行", Icons.Rounded.DeleteOutline, false) {
                        if (sel.first > 0 && t.rows > 2) {
                            t = t.removeRow(sel.first)
                            sel = sel.first.coerceAtMost(t.rows - 1) to sel.second
                        }
                    }
                    SheetChip("删除此列", Icons.Rounded.DeleteOutline, false) {
                        if (t.cols > 1) {
                            t = t.removeCol(sel.second)
                            sel = sel.first to sel.second.coerceAtMost(t.cols - 1)
                        }
                    }
                    val a = t.align.getOrElse(sel.second) { 0 }
                    SheetChip(
                        when (a) {
                            1 -> "居中"
                            2 -> "右对齐"
                            else -> "左对齐"
                        },
                        when (a) {
                            1 -> Icons.Rounded.FormatAlignCenter
                            2 -> Icons.AutoMirrored.Rounded.FormatAlignRight
                            else -> Icons.AutoMirrored.Rounded.FormatAlignLeft
                        },
                        true,
                    ) {
                        t = t.cycleAlign(sel.second)
                    }
                }
                Box(
                    Modifier.weight(1f)
                        .fillMaxWidth()
                        .verticalScroll(rememberScrollState())
                        .horizontalScroll(rememberScrollState())
                        .padding(Space.l)
                ) {
                    Column(
                        Modifier.clip(RoundedCornerShape(Radius.l))
                            .border(1.dp, scheme.outlineVariant, RoundedCornerShape(Radius.l))
                    ) {
                        t.cells.forEachIndexed { r, row ->
                            Row {
                                row.forEachIndexed { c, v ->
                                    val active = sel == r to c
                                    BasicTextField(
                                        v.replace("\\|", "|"),
                                        { t = t.set(r, c, it.take(200)) },
                                        textStyle =
                                            (if (r == 0) MaterialTheme.typography.titleSmall
                                                else MaterialTheme.typography.bodyLarge)
                                                .copy(
                                                    color = scheme.onSurface,
                                                    textAlign =
                                                        when (t.align.getOrElse(c) { 0 }) {
                                                            1 -> TextAlign.Center
                                                            2 -> TextAlign.End
                                                            else -> TextAlign.Start
                                                        },
                                                ),
                                        cursorBrush = SolidColor(scheme.primary),
                                        modifier =
                                            Modifier.width(140.dp)
                                                .heightIn(min = 52.dp)
                                                .background(
                                                    if (active)
                                                        scheme.primaryContainer.copy(alpha = 0.5f)
                                                    else if (r == 0) scheme.surfaceContainerHigh
                                                    else scheme.surfaceContainerLow
                                                )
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
