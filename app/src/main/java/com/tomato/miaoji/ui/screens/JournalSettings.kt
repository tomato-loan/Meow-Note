package com.tomato.miaoji.ui.screens

import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.selection.selectable
import androidx.compose.foundation.selection.selectableGroup
import androidx.compose.foundation.selection.toggleable
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.semantics.Role
import com.tomato.miaoji.MiaojiApp
import com.tomato.miaoji.data.DiaryStyle
import com.tomato.miaoji.data.HomeCard
import com.tomato.miaoji.ui.kit.*
import com.tomato.miaoji.ui.theme.*

@Composable
fun HomeCardsSheet(onDismiss: () -> Unit) {
    val prefs = MiaojiApp.instance.prefs
    val settings by prefs.settings.collectAsState()
    val cards = remember(settings.cardOrder) { HomeCard.ordered(settings.cardOrder) }
    val sheet = rememberSheetState(onDismiss)
    val buzz = rememberBuzz()
    fun move(from: Int, to: Int) {
        val next = cards.toMutableList().apply { add(to, removeAt(from)) }
        prefs.update { it.copy(cardOrder = next.joinToString(",") { card -> card.name }) }
    }
    MiaoSheet(sheet) {
        Row(Modifier.fillMaxWidth().padding(horizontal = Space.l), verticalAlignment = Alignment.CenterVertically) {
            Text("首页卡片", style = MaterialTheme.typography.titleLarge, modifier = Modifier.weight(1f))
            TextButton(onClick = tapped { prefs.update { it.copy(cardOrder = "", hiddenCards = emptySet()) } }) { Text("恢复默认") }
        }
        LazyColumn(Modifier.fillMaxWidth().weight(1f, fill = false), contentPadding = PaddingValues(horizontal = Space.s, vertical = Space.s)) {
            itemsIndexed(cards, key = { _, card -> card.name }, contentType = { _, _ -> "card" }) { index, card ->
                val visible = card.name !in settings.hiddenCards
                Row(Modifier.fillMaxWidth().animateItem(), verticalAlignment = Alignment.CenterVertically) {
                    Row(Modifier.weight(1f).heightIn(min = Dim.row).toggleable(visible, role = Role.Checkbox) { checked ->
                        buzz(if (checked) Buzz.On else Buzz.Off)
                        prefs.update { it.copy(hiddenCards = if (checked) it.hiddenCards - card.name else it.hiddenCards + card.name) }
                    }, verticalAlignment = Alignment.CenterVertically) {
                        Checkbox(visible, onCheckedChange = null, modifier = Modifier.padding(horizontal = Space.m))
                        Text(card.label, style = MaterialTheme.typography.titleMedium, modifier = Modifier.weight(1f))
                    }
                    IconButton(enabled = index > 0, onClick = tapped { move(index, index - 1) }) { Icon(Icons.Rounded.ArrowUpward, "上移${card.label}") }
                    IconButton(enabled = index < cards.lastIndex, onClick = tapped { move(index, index + 1) }) { Icon(Icons.Rounded.ArrowDownward, "下移${card.label}") }
                }
            }
        }
        Button(onClick = tapped { sheet.close() }, modifier = Modifier.fillMaxWidth().padding(horizontal = Space.l, vertical = Space.s).heightIn(min = Dim.touch)) { Text("完成") }
    }
}

@Composable
fun DiaryStyleSheet(onDismiss: () -> Unit) {
    val prefs = MiaojiApp.instance.prefs
    val settings by prefs.settings.collectAsState()
    val sheet = rememberSheetState(onDismiss)
    MiaoSheet(sheet) {
        LazyColumn(Modifier.fillMaxWidth().selectableGroup(), contentPadding = PaddingValues(horizontal = Space.l, vertical = Space.m)) {
            item(key = "title", contentType = "heading") {
                Text("今日日记格式", style = MaterialTheme.typography.titleLarge)
            }
            itemsIndexed(DiaryStyle.entries, key = { _, style -> style.name }, contentType = { _, _ -> "style" }) { _, style ->
                val selected = settings.diaryStyle == style
                Row(Modifier.fillMaxWidth().selectable(selected, role = Role.RadioButton, onClick = tapped {
                    prefs.update { it.copy(diaryStyle = style) }
                    sheet.close()
                }).heightIn(min = Dim.row), verticalAlignment = Alignment.CenterVertically) {
                    RadioButton(selected, onClick = null, modifier = Modifier.padding(end = Space.l))
                    Text(style.label, style = MaterialTheme.typography.titleMedium)
                }
            }
        }
    }
}
