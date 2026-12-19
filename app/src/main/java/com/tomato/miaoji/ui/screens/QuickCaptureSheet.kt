package com.tomato.miaoji.ui.screens

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.TaskAlt
import androidx.compose.material3.Button
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Text
import androidx.compose.material3.TextField
import androidx.compose.material3.TextFieldDefaults
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.unit.dp
import com.tomato.miaoji.MiaojiApp
import com.tomato.miaoji.data.Blocks
import com.tomato.miaoji.data.Note
import com.tomato.miaoji.data.Todo
import com.tomato.miaoji.ui.LocalNav
import com.tomato.miaoji.ui.Route
import com.tomato.miaoji.ui.kit.Buzz
import com.tomato.miaoji.ui.kit.MiaoSheet
import com.tomato.miaoji.ui.kit.rememberSheetState
import com.tomato.miaoji.ui.kit.tapped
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
    LaunchedEffect(Unit) {
        delay(120)
        runCatching { focus.requestFocus() }
    }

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
                text,
                { text = it.take(5000) },
                placeholder = { Text("此刻在想什么") },
                minLines = 4,
                modifier = Modifier.fillMaxWidth().focusRequester(focus),
                shape = RoundedCornerShape(Radius.l),
                textStyle = MaterialTheme.typography.bodyLarge,
                colors =
                    TextFieldDefaults.colors(
                        focusedIndicatorColor = Color.Transparent,
                        unfocusedIndicatorColor = Color.Transparent,
                        focusedContainerColor = scheme.surfaceContainerHighest,
                        unfocusedContainerColor = scheme.surfaceContainerHighest,
                    ),
            )
            Spacer(Modifier.size(Space.l))
            Row(horizontalArrangement = Arrangement.spacedBy(Space.m)) {
                OutlinedButton(
                    onClick =
                        tapped {
                            val t = text.trim().replace('\n', ' ')
                            if (t.isNotEmpty()) {
                                app.store.saveTodo(Todo(text = t.take(500)))
                                buzz(com.tomato.miaoji.ui.kit.Buzz.Confirm)
                                st.close { nav.toast("已加入待办") }
                            }
                        },
                    enabled = text.isNotBlank(),
                    modifier = Modifier.weight(1f).heightIn(min = 52.dp),
                ) {
                    Icon(Icons.Rounded.TaskAlt, null, modifier = Modifier.size(18.dp))
                    Spacer(Modifier.width(Space.s))
                    Text("加入待办")
                }
                Button(
                    onClick = tapped { note() },
                    enabled = text.isNotBlank(),
                    modifier = Modifier.weight(1f).heightIn(min = 52.dp),
                ) {
                    Text("保存闪念", style = MaterialTheme.typography.titleMedium)
                }
            }
        }
    }
}
