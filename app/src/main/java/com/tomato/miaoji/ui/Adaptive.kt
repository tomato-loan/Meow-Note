package com.tomato.miaoji.ui

import android.provider.Settings
import androidx.compose.runtime.Composable
import androidx.compose.runtime.compositionLocalOf
import androidx.compose.runtime.remember
import androidx.compose.ui.platform.LocalConfiguration

// 窗口尺寸等级，断点取自 Material 3 自适应规范：宽 600dp、840dp
enum class WidthClass {
    Compact,
    Medium,
    Expanded,
}

data class WindowClass(val width: WidthClass, val shortHeight: Boolean) {
    val twoPane: Boolean
        get() = width == WidthClass.Expanded
}

val LocalWindowClass = compositionLocalOf { WindowClass(WidthClass.Compact, false) }

// 系统“移除动画”开启时为 true，转场改为直接切换
val LocalReduceMotion = compositionLocalOf { false }

@Composable
fun rememberWindowClass(): WindowClass {
    val c = LocalConfiguration.current
    return remember(c.screenWidthDp, c.screenHeightDp) {
        WindowClass(
            when {
                c.screenWidthDp >= 840 -> WidthClass.Expanded
                c.screenWidthDp >= 600 -> WidthClass.Medium
                else -> WidthClass.Compact
            },
            c.screenHeightDp < 480,
        )
    }
}

// 每次回到前台时重新读取系统动画缩放
object SystemMotion {
    val reduced = androidx.compose.runtime.mutableStateOf(false)

    fun refresh(ctx: android.content.Context) {
        reduced.value =
            runCatching {
                    Settings.Global.getFloat(
                        ctx.contentResolver,
                        Settings.Global.ANIMATOR_DURATION_SCALE,
                        1f,
                    ) == 0f
                }
                .getOrDefault(false)
    }
}
