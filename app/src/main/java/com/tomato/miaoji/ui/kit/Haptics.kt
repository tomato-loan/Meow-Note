package com.tomato.miaoji.ui.kit

import android.os.SystemClock
import android.view.View
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.hapticfeedback.HapticFeedback
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.platform.LocalView
import androidx.core.view.HapticFeedbackConstantsCompat as H
import androidx.core.view.ViewCompat

// 操作到震动的统一映射：普通点按为最轻的一下，状态变化、越过阈值、危险与出错各有不同手感；滚动和自动保存不震
// 低版本降级交给 ViewCompat（API<34 的新常量落到 CONTEXT_CLICK / CLOCK_TICK / LONG_PRESS，API<30 的 CONFIRM/REJECT 落到 VIRTUAL_KEY / LONG_PRESS）
enum class Buzz(val constant: Int) {
    Tap(H.CONTEXT_CLICK),                          // 普通点按：按钮、列表项、图标按钮、菜单项
    Back(H.CLOCK_TICK),                            // 返回与关闭
    Segment(H.SEGMENT_TICK),                       // 单选 chip、分段、筛选行、底部导航切换
    Tick(H.SEGMENT_FREQUENT_TICK),                 // 逐格经过：日历翻月、图表拖动、滑杆
    On(H.TOGGLE_ON),                               // 开关打开、收藏、标为重要、多选里选中一项
    Off(H.TOGGLE_OFF),                             // 开关关闭、取消收藏、多选里取消一项
    Check(H.CONFIRM),                              // 勾选待办或清单项
    Uncheck(H.TOGGLE_OFF),                         // 取消勾选
    Threshold(H.GESTURE_THRESHOLD_ACTIVATE),       // 滑动删除、下拉刷新、面板下拉越过阈值
    ThresholdBack(H.GESTURE_THRESHOLD_DEACTIVATE), // 退回阈值以内
    Undo(H.VIRTUAL_KEY),                           // Snackbar 撤销、编辑器撤销重做
    Select(H.LONG_PRESS),                          // 长按进入多选、长按弹出菜单
    DragStart(H.DRAG_START),                       // 拖拽拿起
    DragPass(H.SEGMENT_TICK),                      // 拖拽越过一个位置
    DragEnd(H.GESTURE_END),                        // 拖拽放下
    Fab(H.VIRTUAL_KEY),                            // 主按钮新建
    Open(H.CONTEXT_CLICK),                         // 打开外部链接或联系方式
    Confirm(H.CONFIRM),                            // 对话框确认、手动保存成功、操作完成
    Danger(H.LONG_PRESS),                          // 危险确认（删除、清空）：一下重击，区别于出错
    Error(H.REJECT),                               // 出错、校验失败、密码错误
    Key(H.KEYBOARD_TAP),                           // 数字键盘按键
    Handle(H.TEXT_HANDLE_MOVE),                    // 文本选择手柄移动
    Context(H.CONTEXT_CLICK),                      // 系统组件发出的轻点，应用内不主动使用
}

object Haptics {
    @Volatile var enabled = true
    private var lastTick = 0L

    fun play(view: View, kind: Buzz) {
        if (!enabled) return
        // 逐格类震动限流，快速拖过时不连成一片
        if (kind == Buzz.Tick || kind == Buzz.DragPass) {
            val now = SystemClock.uptimeMillis()
            if (now - lastTick < 45) return
            lastTick = now
        }
        played++
        ViewCompat.performHapticFeedback(view, kind.constant, H.FLAG_IGNORE_VIEW_SETTING)
    }

    // 已播放次数，用于判断回调里是否已有专门震感
    var played = 0L
        private set
}

// 给点按回调套上一次轻震，用于没有专门震感的按钮
@Composable
fun tapped(kind: Buzz = Buzz.Tap, action: () -> Unit): () -> Unit {
    val view = LocalView.current
    // 回调自己已经震过就不再补一次，避免连震两下
    return { val before = Haptics.played; action(); if (Haptics.played == before) Haptics.play(view, kind) }
}

// 受设置开关控制的震动入口
@Composable
fun rememberBuzz(): (Buzz) -> Unit {
    val view = LocalView.current
    return remember(view) { { k: Buzz -> Haptics.play(view, k) } }
}

// 替换 Compose 默认触感实现，每种类型单独映射，让既有调用也遵循开关
class GatedHaptics(private val view: View) : HapticFeedback {
    override fun performHapticFeedback(hapticFeedbackType: HapticFeedbackType) {
        val kind = when (hapticFeedbackType) {
            HapticFeedbackType.LongPress -> Buzz.Select
            HapticFeedbackType.Confirm -> Buzz.Confirm
            HapticFeedbackType.Reject -> Buzz.Error
            HapticFeedbackType.ToggleOn -> Buzz.On
            HapticFeedbackType.ToggleOff -> Buzz.Off
            HapticFeedbackType.GestureThresholdActivate -> Buzz.Threshold
            HapticFeedbackType.GestureEnd -> Buzz.DragEnd
            HapticFeedbackType.SegmentTick -> Buzz.Segment
            HapticFeedbackType.SegmentFrequentTick -> Buzz.Tick
            HapticFeedbackType.TextHandleMove -> Buzz.Handle
            HapticFeedbackType.VirtualKey -> Buzz.Undo
            HapticFeedbackType.KeyboardTap -> Buzz.Key
            HapticFeedbackType.ContextClick -> Buzz.Context
            else -> return
        }
        Haptics.play(view, kind)
    }
}
