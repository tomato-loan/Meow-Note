package com.tomato.miaoji.ui.screens

import android.Manifest
import android.content.pm.PackageManager
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.scaleIn
import androidx.compose.animation.togetherWith
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Check
import androidx.compose.material.icons.rounded.Mic
import androidx.compose.material.icons.rounded.Refresh
import androidx.compose.material.icons.rounded.Stop
import androidx.compose.material3.Button
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Text
import androidx.compose.material3.TextField
import androidx.compose.material3.TextFieldDefaults
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateListOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.unit.dp
import androidx.core.content.ContextCompat
import com.tomato.miaoji.MiaojiApp
import com.tomato.miaoji.data.ApiException
import com.tomato.miaoji.data.VoiceRecorder
import com.tomato.miaoji.ui.kit.Busy
import com.tomato.miaoji.ui.kit.Buzz
import com.tomato.miaoji.ui.kit.CookieShape
import com.tomato.miaoji.ui.kit.MiaoSheet
import com.tomato.miaoji.ui.kit.pressScale
import com.tomato.miaoji.ui.kit.rememberSheetState
import com.tomato.miaoji.ui.kit.tapped
import com.tomato.miaoji.ui.theme.Dim
import com.tomato.miaoji.ui.theme.Motion
import com.tomato.miaoji.ui.theme.Radius
import com.tomato.miaoji.ui.theme.Space
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch

private enum class VoiceStep {
    Idle,
    Recording,
    Working,
    Done,
    Failed,
}

// 云端语音输入：本机录音，服务器 SenseVoice 识别，结果可修改后插入
@Composable
fun VoiceSheet(onDismiss: () -> Unit, onInsert: (String) -> Unit) {
    val app = MiaojiApp.instance
    val ctx = LocalContext.current
    val scope = rememberCoroutineScope()
    val sheet = rememberSheetState(onDismiss)
    val rec = remember { VoiceRecorder(app.scope) }
    val level by rec.level.collectAsState()
    val millis by rec.millis.collectAsState()
    var step by remember { mutableStateOf(VoiceStep.Idle) }
    var text by remember { mutableStateOf("") }
    var error by remember { mutableStateOf("") }
    val bars = remember { mutableStateListOf<Float>() }

    fun begin() {
        text = ""
        error = ""
        bars.clear()
        if (rec.start()) step = VoiceStep.Recording
        else {
            error = "麦克风不可用，请检查是否被其他应用占用"
            step = VoiceStep.Failed
        }
    }

    fun finish() {
        val wav = rec.stop()
        if (wav == null || millis < 500) {
            error = "录音太短，请按下后说一句完整的话"
            step = VoiceStep.Failed
            return
        }
        step = VoiceStep.Working
        scope.launch {
            try {
                val r = VoiceRecorder.recognize(app.api, wav)
                if (r.isBlank()) {
                    error = "没有识别到语音，请靠近麦克风再试"
                    step = VoiceStep.Failed
                } else {
                    text = r
                    step = VoiceStep.Done
                }
                app.log("语音识别：${millis / 1000} 秒，${r.length} 字")
            } catch (e: ApiException) {
                error = e.message ?: "识别失败"
                step = VoiceStep.Failed
                app.log("语音识别失败：${e.code} ${e.message}")
            }
        }
    }

    val permission =
        rememberLauncherForActivityResult(ActivityResultContracts.RequestPermission()) { ok ->
            if (ok) begin()
            else {
                error = "需要麦克风权限才能语音输入，可在系统设置中开启"
                step = VoiceStep.Failed
            }
        }

    fun request() {
        if (
            ContextCompat.checkSelfPermission(ctx, Manifest.permission.RECORD_AUDIO) ==
                PackageManager.PERMISSION_GRANTED
        )
            begin()
        else permission.launch(Manifest.permission.RECORD_AUDIO)
    }

    LaunchedEffect(Unit) {
        delay(260)
        request()
    }
    LaunchedEffect(step) {
        while (step == VoiceStep.Recording) {
            bars.add(rec.level.value)
            if (bars.size > 42) bars.removeAt(0)
            if (rec.millis.value >= rec.maxMillis) {
                finish()
                break
            }
            delay(60)
        }
    }
    DisposableEffect(Unit) { onDispose { rec.cancel() } }

    MiaoSheet(sheet) {
        Column(
            Modifier.fillMaxWidth().padding(horizontal = Space.page).padding(bottom = Space.xl),
            horizontalAlignment = Alignment.CenterHorizontally,
        ) {
            Text(
                when (step) {
                    VoiceStep.Idle -> "准备录音"
                    VoiceStep.Recording -> "正在聆听"
                    VoiceStep.Working -> "正在识别"
                    VoiceStep.Done -> "识别结果"
                    VoiceStep.Failed -> "没能完成识别"
                },
                style = MaterialTheme.typography.titleLarge,
            )
            Text(
                "%d:%02d".format(millis / 60000, millis / 1000 % 60),
                style = MaterialTheme.typography.displaySmall,
                color = MaterialTheme.colorScheme.primary,
                modifier = Modifier.padding(top = Space.xs),
            )
            Spacer(Modifier.height(Space.l))
            AnimatedContent(
                step == VoiceStep.Done || step == VoiceStep.Failed,
                transitionSpec = {
                    (fadeIn(Motion.defaultEffects()) + scaleIn(Motion.defaultSpatial(), 0.94f))
                        .togetherWith(fadeOut(Motion.fastEffects()))
                },
                label = "voice",
            ) { result ->
                if (!result)
                    Column(horizontalAlignment = Alignment.CenterHorizontally) {
                        Wave(bars, step == VoiceStep.Recording)
                        Spacer(Modifier.height(Space.xl))
                        RecordButton(step, level) {
                            if (step == VoiceStep.Recording) finish()
                            else if (step != VoiceStep.Working) request()
                        }
                        Text(
                            if (step == VoiceStep.Recording) "说完后点按结束，最长 2 分钟"
                            else if (step == VoiceStep.Working) "识别在服务器完成，通常 1 秒内返回" else "点按开始录音",
                            style = MaterialTheme.typography.bodyMedium,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                            modifier = Modifier.padding(top = Space.l),
                        )
                    }
                else
                    Column(Modifier.fillMaxWidth()) {
                        if (step == VoiceStep.Done)
                            TextField(
                                text,
                                { text = it },
                                modifier = Modifier.fillMaxWidth().heightIn(min = 120.dp),
                                textStyle = MaterialTheme.typography.bodyLarge,
                                shape = RoundedCornerShape(Radius.l),
                                colors =
                                    TextFieldDefaults.colors(
                                        focusedIndicatorColor = Color.Transparent,
                                        unfocusedIndicatorColor = Color.Transparent,
                                        focusedContainerColor =
                                            MaterialTheme.colorScheme.surfaceContainerHighest,
                                        unfocusedContainerColor =
                                            MaterialTheme.colorScheme.surfaceContainerHighest,
                                    ),
                            )
                        else
                            Text(
                                error,
                                style = MaterialTheme.typography.bodyLarge,
                                color = MaterialTheme.colorScheme.error,
                            )
                        Row(
                            Modifier.fillMaxWidth().padding(top = Space.l),
                            horizontalArrangement = Arrangement.spacedBy(Space.m),
                        ) {
                            OutlinedButton(
                                onClick = tapped { request() },
                                modifier = Modifier.weight(1f).heightIn(min = 52.dp),
                            ) {
                                Icon(Icons.Rounded.Refresh, null, Modifier.size(18.dp))
                                Spacer(Modifier.width(Space.s))
                                Text("重录")
                            }
                            Button(
                                onClick =
                                    tapped(Buzz.Back) {
                                        val t = text.trim()
                                        sheet.close { onInsert(t) }
                                    },
                                enabled = step == VoiceStep.Done && text.isNotBlank(),
                                modifier = Modifier.weight(1f).heightIn(min = 52.dp),
                            ) {
                                Icon(Icons.Rounded.Check, null, Modifier.size(18.dp))
                                Spacer(Modifier.width(Space.s))
                                Text("插入笔记")
                            }
                        }
                    }
            }
        }
    }
}

@Composable
private fun Wave(bars: List<Float>, live: Boolean) {
    val c = MaterialTheme.colorScheme.primary
    val idle = MaterialTheme.colorScheme.outlineVariant
    Canvas(Modifier.fillMaxWidth().height(72.dp)) {
        val n = 42
        val gap = size.width / n
        val w = gap * 0.5f
        for (i in 0 until n) {
            val v = bars.getOrNull(bars.size - n + i) ?: 0f
            val h = (size.height * (0.08f + 0.92f * v)).coerceAtLeast(4.dp.toPx())
            drawRoundRect(
                if (live && v > 0.02f) c.copy(alpha = 0.35f + 0.65f * (i / n.toFloat())) else idle,
                topLeft = Offset(i * gap + (gap - w) / 2, (size.height - h) / 2),
                size = Size(w, h),
                cornerRadius = CornerRadius(w / 2, w / 2),
            )
        }
    }
}

// 录音按钮：曲奇形随音量起伏，录音中由圆形变为曲奇形
@Composable
private fun RecordButton(step: VoiceStep, level: Float, onClick: () -> Unit) {
    val scheme = MaterialTheme.colorScheme
    val recording = step == VoiceStep.Recording
    val source = remember { MutableInteractionSource() }
    val depth by
        animateFloatAsState(
            if (recording) 0.05f + level * 0.07f else 0f,
            Motion.fastSpatial(),
            label = "depth",
        )
    val grow by
        animateFloatAsState(
            if (recording) 1f + level * 0.18f else 1f,
            Motion.fastSpatial(),
            label = "grow",
        )
    val spin = remember { Animatable(0f) }
    LaunchedEffect(level) {
        if (recording) spin.animateTo(spin.value + level * 0.6f, Motion.defaultSpatial())
    }
    Box(
        Modifier.size(112.dp)
            .graphicsLayer {
                scaleX = grow
                scaleY = grow
            }
            .pressScale(source, 0.9f)
            .clip(CookieShape(lobes = 6, depth = depth, turn = spin.value))
            .background(if (recording) scheme.primary else scheme.primaryContainer)
            .clickable(
                interactionSource = source,
                indication = androidx.compose.material3.ripple(),
                enabled = step != VoiceStep.Working,
                onClick = tapped(action = onClick),
            ),
        contentAlignment = Alignment.Center,
    ) {
        when (step) {
            VoiceStep.Working -> Busy(size = Dim.touch, color = scheme.onPrimaryContainer)
            VoiceStep.Recording ->
                Icon(
                    Icons.Rounded.Stop,
                    "结束录音",
                    tint = scheme.onPrimary,
                    modifier = Modifier.size(44.dp),
                )
            else ->
                Icon(
                    Icons.Rounded.Mic,
                    "开始录音",
                    tint = scheme.onPrimaryContainer,
                    modifier = Modifier.size(44.dp),
                )
        }
    }
}
