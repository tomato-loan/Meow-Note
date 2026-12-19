package com.tomato.miaoji.quick

import android.content.Context
import android.content.Intent
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Bolt
import androidx.compose.material.icons.rounded.Checklist
import androidx.compose.material.icons.rounded.DocumentScanner
import androidx.compose.material.icons.rounded.EditNote
import androidx.compose.material.icons.rounded.Mic
import androidx.compose.material.icons.rounded.Search
import androidx.compose.material.icons.rounded.TaskAlt
import androidx.compose.material.icons.rounded.Today
import androidx.compose.ui.graphics.vector.ImageVector
import com.tomato.miaoji.data.ACTION_QUICK
import com.tomato.miaoji.ui.MainActivity

// 打开应用后直接进入某个功能的意图动作，悬浮球、桌面快捷方式共用
object Actions {
    const val NEW_NOTE = "com.tomato.miaoji.NEW_NOTE"
    const val NEW_TODO = "com.tomato.miaoji.NEW_TODO"
    const val SEARCH = "com.tomato.miaoji.SEARCH"
    const val SCAN = "com.tomato.miaoji.SCAN"
    const val DAILY = "com.tomato.miaoji.DAILY"
    const val VOICE = "com.tomato.miaoji.VOICE"
    const val CHECKLIST = "com.tomato.miaoji.CHECKLIST"
}

// 悬浮球弧形菜单上可放的快捷功能：label 为设置里的全称，short 为弧上按钮下的短名
enum class QuickAction(
    val key: String,
    val label: String,
    val short: String,
    val icon: ImageVector,
    val action: String,
) {
    Note("note", "新建笔记", "笔记", Icons.Rounded.EditNote, Actions.NEW_NOTE),
    Todo("todo", "新建待办", "待办", Icons.Rounded.TaskAlt, Actions.NEW_TODO),
    Scan("scan", "拍照识字", "识字", Icons.Rounded.DocumentScanner, Actions.SCAN),
    Quick("quick", "闪念速记", "闪念", Icons.Rounded.Bolt, ACTION_QUICK),
    Daily("daily", "今日日记", "日记", Icons.Rounded.Today, Actions.DAILY),
    Voice("voice", "语音速记", "语音", Icons.Rounded.Mic, Actions.VOICE),
    Checklist("checklist", "清单笔记", "清单", Icons.Rounded.Checklist, Actions.CHECKLIST),
    Search("search", "搜索笔记", "搜索", Icons.Rounded.Search, Actions.SEARCH);

    fun intent(ctx: Context): Intent =
        Intent(ctx, MainActivity::class.java)
            .setAction(action)
            .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_CLEAR_TOP)

    companion object {
        fun of(keys: List<String>): List<QuickAction> =
            keys.mapNotNull { k -> entries.firstOrNull { it.key == k } }.distinct()
    }
}
