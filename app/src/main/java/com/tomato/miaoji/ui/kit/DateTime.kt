package com.tomato.miaoji.ui.kit

import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.SizeTransform
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.slideInHorizontally
import androidx.compose.animation.slideOutHorizontally
import androidx.compose.animation.togetherWith
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.AlertDialogDefaults
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.DatePicker
import androidx.compose.material3.DatePickerDefaults
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.SelectableDates
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.TimePicker
import androidx.compose.material3.TimePickerState
import androidx.compose.material3.rememberDatePickerState
import androidx.compose.material3.rememberTimePickerState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.unit.dp
import com.tomato.miaoji.ui.theme.Motion
import com.tomato.miaoji.ui.theme.Space
import java.util.Calendar
import java.util.TimeZone

private fun localToUtcDate(t: Long): Long {
    val c = Calendar.getInstance().apply { timeInMillis = t }
    return Calendar.getInstance(TimeZone.getTimeZone("UTC"))
        .apply {
            clear()
            set(c.get(Calendar.YEAR), c.get(Calendar.MONTH), c.get(Calendar.DAY_OF_MONTH))
        }
        .timeInMillis
}

private fun utcDateToLocal(day: Long, hour: Int, minute: Int): Long {
    val u = Calendar.getInstance(TimeZone.getTimeZone("UTC")).apply { timeInMillis = day }
    return Calendar.getInstance()
        .apply {
            clear()
            set(
                u.get(Calendar.YEAR),
                u.get(Calendar.MONTH),
                u.get(Calendar.DAY_OF_MONTH),
                hour,
                minute,
            )
        }
        .timeInMillis
}

// 日期与时间在同一张卡片内分步切换，不再先关一个窗口再开一个窗口
@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun DateTimeDialog(
    initial: Long,
    clearLabel: String?,
    onDismiss: () -> Unit,
    onClear: () -> Unit,
    onPick: (Long) -> Unit,
) {
    val overlay = rememberOverlayState(onDismiss)
    var day by rememberSaveable { mutableStateOf<Long?>(null) }
    val dates =
        rememberDatePickerState(
            initialSelectedDateMillis =
                localToUtcDate(if (initial > 0) initial else System.currentTimeMillis()),
            selectableDates =
                object : SelectableDates {
                    override fun isSelectableDate(utcTimeMillis: Long) =
                        utcTimeMillis >= localToUtcDate(System.currentTimeMillis())
                },
        )
    val base = remember {
        Calendar.getInstance().apply {
            if (initial > 0) timeInMillis = initial
            else {
                add(Calendar.HOUR_OF_DAY, 1)
                set(Calendar.MINUTE, 0)
            }
        }
    }
    val time =
        rememberTimePickerState(base.get(Calendar.HOUR_OF_DAY), base.get(Calendar.MINUTE), true)
    val picked = day
    PickerCard(overlay) {
        AnimatedContent(
            picked != null,
            transitionSpec = {
                val dir = if (targetState) 1 else -1
                (slideInHorizontally(Motion.offsetSpatial) { it / 5 * dir } +
                        fadeIn(Motion.defaultEffects()))
                    .togetherWith(
                        slideOutHorizontally(Motion.offsetSpatial) { -it / 5 * dir } +
                            fadeOut(Motion.fastEffects())
                    )
                    .using(SizeTransform(clip = false) { _, _ -> Motion.sizeSpatial })
            },
            label = "dt",
        ) { second ->
            if (!second)
                DatePicker(
                    dates,
                    showModeToggle = false,
                    title = { PickerTitle("选择日期") },
                    colors = DatePickerDefaults.colors(containerColor = Color.Transparent),
                )
            else TimeStep("选择时间", time)
        }
        PickerActions(
            start = if (picked == null) clearLabel else null,
            onStart = { overlay.close(onClear) },
            dismiss = if (picked == null) "取消" else "上一步",
            onDismiss = { if (picked == null) overlay.close() else day = null },
            confirm = if (picked == null) "下一步" else "完成",
            confirmEnabled = picked != null || dates.selectedDateMillis != null,
            onConfirm = {
                if (picked == null) day = dates.selectedDateMillis
                else {
                    onPick(utcDateToLocal(picked, time.hour, time.minute))
                    overlay.close()
                }
            },
        )
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun TimeDialog(title: String, minutes: Int, onDismiss: () -> Unit, onPick: (Int) -> Unit) {
    val overlay = rememberOverlayState(onDismiss)
    val time = rememberTimePickerState(minutes / 60, minutes % 60, true)
    PickerCard(overlay) {
        TimeStep(title, time)
        PickerActions(
            start = null,
            onStart = {},
            dismiss = "取消",
            onDismiss = { overlay.close() },
            confirm = "完成",
            confirmEnabled = true,
            onConfirm = {
                onPick(time.hour * 60 + time.minute)
                overlay.close()
            },
        )
    }
}

@Composable
private fun PickerCard(overlay: OverlayState, content: @Composable ColumnScope.() -> Unit) {
    DialogFrame(overlay, margin = Space.l) {
        Surface(
            shape = AlertDialogDefaults.shape,
            color = AlertDialogDefaults.containerColor,
            modifier =
                Modifier.widthIn(max = DialogMaxWidth).fillMaxWidth().graphicsLayer {
                    val v = overlay.progress.value
                    alpha = v.coerceIn(0f, 1f)
                    scaleX = 0.92f + 0.08f * v
                    scaleY = scaleX
                    translationY = (1f - v) * 24.dp.toPx()
                },
        ) {
            Column(
                Modifier.verticalScroll(rememberScrollState()).padding(bottom = Space.l),
                content = content,
            )
        }
    }
}

@Composable
private fun PickerTitle(text: String) {
    Text(
        text,
        style = MaterialTheme.typography.headlineSmall,
        color = MaterialTheme.colorScheme.onSurface,
        modifier =
            Modifier.padding(start = Space.xxl, end = Space.xxl, top = Space.xxl, bottom = Space.s),
    )
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun TimeStep(title: String, state: TimePickerState) {
    Column(Modifier.fillMaxWidth()) {
        PickerTitle(title)
        Box(Modifier.fillMaxWidth().padding(top = Space.l), contentAlignment = Alignment.Center) {
            TimePicker(state)
        }
    }
}

@Composable
private fun PickerActions(
    start: String?,
    onStart: () -> Unit,
    dismiss: String,
    onDismiss: () -> Unit,
    confirm: String,
    confirmEnabled: Boolean,
    onConfirm: () -> Unit,
) {
    // 最多两个按钮：有“清除”时它替代“取消”，取消交给返回键和点外部
    Row(
        Modifier.fillMaxWidth().padding(horizontal = Space.xxl),
        horizontalArrangement = Arrangement.spacedBy(Space.s, Alignment.End),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        if (start != null)
            TextButton(
                onClick = tapped(action = onStart),
                colors =
                    ButtonDefaults.textButtonColors(contentColor = MaterialTheme.colorScheme.error),
            ) {
                Text(start, maxLines = 1, softWrap = false)
            }
        else
            TextButton(onClick = tapped(action = onDismiss)) {
                Text(dismiss, maxLines = 1, softWrap = false)
            }
        Button(onClick = tapped(action = onConfirm), enabled = confirmEnabled) {
            Text(confirm, maxLines = 1, softWrap = false)
        }
    }
}
